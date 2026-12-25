package com.streamvault.feature.playback.player

import com.streamvault.feature.playback.api.PlaybackStreamPreparer
import com.streamvault.domain.model.ContentType
import com.streamvault.domain.model.ProviderType
import com.streamvault.domain.model.Result as DomainResult
import com.streamvault.domain.model.StreamInfo
import com.streamvault.domain.settings.VodTrackPreferences
import com.streamvault.domain.settings.PlaybackQualityPreferenceScope
import com.streamvault.domain.settings.ScopedPlaybackQualityPreference
import com.streamvault.player.PlayerEngine
import com.streamvault.player.playback.ResolvedStreamType
import com.streamvault.player.playback.StreamTypeResolver
import com.streamvault.domain.model.PlaybackContentKind
import com.streamvault.player.playback.applyPlaybackTransportPolicy
import com.streamvault.player.playback.applyUnsafeTlsBypass
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request as HttpRequest
import java.net.InetSocketAddress
import java.net.Proxy
import javax.inject.Inject

/** Owns the provider/plugin preparation and player configuration boundary. */
class PlayerPreparationCoordinator @Inject constructor(
    private val streamPreparer: PlaybackStreamPreparer,
    private val playerPreferencesCoordinator: PlayerPreferencesCoordinator,
    private val providerRepository: com.streamvault.domain.repository.ProviderRepository,
    private val okHttpClient: OkHttpClient,
    private val playerEngineCoordinator: PlayerEngineCoordinator,
    private val playerContentResolver: PlayerContentResolver
) {
    internal fun stopPlayback(streamInfo: StreamInfo?) {
        streamInfo?.let(streamPreparer::stop)
    }

    internal data class Request(
        val streamInfo: StreamInfo,
        val contentType: ContentType,
        val providerId: Long,
        val currentStreamUrl: String?,
        val probePassedPlaybackKeys: Set<String>,
        val probeBeforePlayback: Boolean,
        val audioVideoOffsetMs: Int,
        val vodTrackPreferences: VodTrackPreferences? = null,
        val playbackQualityScope: PlaybackQualityPreferenceScope? = null,
        val temporaryPlaybackQualityPreference: ScopedPlaybackQualityPreference? = null,
        val requiredSourceType: ResolvedStreamType? = null,
        /** A remembered downloaded subtitle to open together with the stream. */
        val externalSubtitle: PendingExternalSubtitle? = null
    )

    internal data class PendingExternalSubtitle(
        val uri: android.net.Uri,
        val language: String,
        val label: String?
    )

    internal sealed interface Result {
        data class Success(
            val streamInfo: StreamInfo,
            val probeCacheKey: String?,
            /** True when [Request.externalSubtitle] was opened with the stream. */
            val externalSubtitleAttached: Boolean = false
        ) : Result

        data class Failure(
            val message: String,
            val recoveryType: PlayerRecoveryType
        ) : Result
    }

    internal suspend fun prepare(
        request: Request,
        isCurrent: () -> Boolean
    ): Result? {
        if (!isCurrent()) return null

        val expiry = request.streamInfo.expirationTime
        if (expiry != null && expiry > 0L && expiry < System.currentTimeMillis()) {
            return Result.Failure(
                message = "This stream's subscription has expired. Please renew your subscription with the provider.",
                recoveryType = PlayerRecoveryType.SOURCE
            )
        }

        var preparedStreamInfo = request.streamInfo
        when (val pluginPrepareResult = streamPreparer.prepare(request.streamInfo)) {
            is DomainResult.Error -> {
                return Result.Failure(
                    message = pluginPrepareResult.message,
                    recoveryType = PlayerRecoveryType.NETWORK
                )
            }

            DomainResult.Loading -> Unit
            is DomainResult.Success -> preparedStreamInfo = pluginPrepareResult.data.copy(
                playbackContentKind = request.streamInfo.playbackContentKind,
                livePlaybackIdentity = request.streamInfo.livePlaybackIdentity
            )
        }

        var probeCacheKey: String? = null
        if (request.probeBeforePlayback && shouldProbePlaybackUrl(request, preparedStreamInfo.url)) {
            probePlaybackUrl(preparedStreamInfo)?.let { failure ->
                return Result.Failure(failure.message, failure.recoveryType)
            }
            probeCacheKey = resolvePlaybackProbeCacheKey(
                currentStreamUrl = request.currentStreamUrl,
                url = preparedStreamInfo.url
            )
        }

        if (!isCurrent()) return null
        if (request.requiredSourceType != null &&
            (StreamTypeResolver.resolve(preparedStreamInfo) != request.requiredSourceType ||
                preparedStreamInfo.playbackContentKind != PlaybackContentKind.ON_DEMAND)) {
            val contentLabel = if (request.contentType == ContentType.MOVIE) "movie" else "episode"
            return Result.Failure("The compatible $contentLabel is not a progressive on-demand source.", PlayerRecoveryType.SOURCE)
        }
        applyPlaybackPreferences(
            engine = playerEngineCoordinator.currentEngine,
            contentType = request.contentType,
            providerId = request.providerId,
            playbackQualityScope = request.playbackQualityScope,
            temporaryPlaybackQualityPreference = request.temporaryPlaybackQualityPreference,
            audioVideoOffsetMs = request.audioVideoOffsetMs,
            vodTrackPreferences = request.vodTrackPreferences
        )
        if (!isCurrent()) return null

        val engine = playerEngineCoordinator.currentEngine
        // Opening the stream and then rebuilding it to add the subtitle made a second connection
        // right after the first, which providers with a one-connection limit can refuse.
        val subtitleAttached = request.externalSubtitle?.let { subtitle ->
            engine.attachExternalSubtitleOnPrepare(
                streamInfo = preparedStreamInfo,
                subtitleUri = subtitle.uri,
                language = subtitle.language,
                label = subtitle.label,
                subtitleSource = com.streamvault.player.SubtitleTrackSource.ONLINE
            )
        } ?: false
        engine.setIgnoreVideoColorInfo(
            try {
                playerPreferencesCoordinator.playerIgnoreVideoColorInfo.first()
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                false
            } catch (_: NullPointerException) {
                false
            }
        )
        engine.setIgnoreDolbyVision(
            try {
                playerPreferencesCoordinator.playerIgnoreDolbyVision.first()
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                false
            } catch (_: NullPointerException) {
                false
            }
        )
        engine.prepare(preparedStreamInfo)
        return Result.Success(
            streamInfo = preparedStreamInfo,
            probeCacheKey = probeCacheKey,
            externalSubtitleAttached = subtitleAttached
        )
    }

    /**
     * Applies provider/plugin stream preparation without touching the foreground player.
     * Preload candidates use this path so request metadata is retained while probes,
     * preference changes, and foreground preparation remain side-effect free.
     */
    internal suspend fun prepareStreamForPreload(streamInfo: StreamInfo): StreamInfo? {
        val expiry = streamInfo.expirationTime
        if (expiry != null && expiry > 0L && expiry < System.currentTimeMillis()) {
            return null
        }
        val prepared = when (val result = streamPreparer.prepare(streamInfo)) {
            is DomainResult.Error -> return null
            DomainResult.Loading -> streamInfo
            is DomainResult.Success -> result.data.copy(
                playbackContentKind = streamInfo.playbackContentKind,
                livePlaybackIdentity = streamInfo.livePlaybackIdentity
            )
        }
        val preparedExpiry = prepared.expirationTime
        if (preparedExpiry != null && preparedExpiry > 0L && preparedExpiry < System.currentTimeMillis()) {
            return null
        }
        return prepared
    }

    internal suspend fun applyPlaybackPreferences(
        engine: PlayerEngine,
        contentType: ContentType,
        audioVideoOffsetMs: Int,
        providerId: Long = -1L,
        playbackQualityScope: PlaybackQualityPreferenceScope? = null,
        temporaryPlaybackQualityPreference: ScopedPlaybackQualityPreference? = null,
        vodTrackPreferences: VodTrackPreferences? = null
    ) {
        // The saved app volume, so every stream starts at the level the viewer last chose.
        try {
            engine.setVolume(playerPreferencesCoordinator.playerAppVolumePercent.first() / 100f)
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
        } catch (_: NullPointerException) {
        }
        engine.setMuted(playerPreferencesCoordinator.playerMuted.first())
        engine.setPlaybackSpeed(
            if (contentType == ContentType.LIVE) {
                1f
            } else {
                playerPreferencesCoordinator.playerPlaybackSpeed.first()
            }
        )
        engine.setPreferredAudioLanguage(
            resolvePreferredAudioLanguage(
                preferredAudioLanguage = playerPreferencesCoordinator.preferredAudioLanguage.first(),
                appLanguage = playerPreferencesCoordinator.appLanguage.first()
            )
        )
        engine.setPinnedSubtitleLanguages(playerPreferencesCoordinator.pinnedSubtitleLanguages.first())
        engine.setVodTrackPreferences(vodTrackPreferences)
        engine.setPlaybackQualityPreferences(playerPreferencesCoordinator.playbackQualityPreferences.first())
        val providerQualityPreference = providerId.takeIf { it > 0L }
            ?.let(PlaybackQualityPreferenceScope::providerDefault)
            ?.let { scope -> playerPreferencesCoordinator.getPlaybackQualityPreference(scope).first() }
        val contentQualityPreference = playbackQualityScope
            ?.takeIf { it.providerId == providerId }
            ?.let { scope -> playerPreferencesCoordinator.getPlaybackQualityPreference(scope).first() }
        engine.setScopedPlaybackQualityPreferences(
            providerDefault = providerQualityPreference,
            contentPreference = contentQualityPreference,
            temporarySelection = temporaryPlaybackQualityPreference
        )
        engine.setSurfaceMode(playerPreferencesCoordinator.playerSurfaceMode.first())
        engine.setPlaybackBufferMode(playerPreferencesCoordinator.playerPlaybackBufferMode.first())
        engine.setVodHttpProtocolMode(playerPreferencesCoordinator.playerVodHttpProtocolMode.first())
        engine.setFastRetryOnTransientFailures(playerPreferencesCoordinator.playerFastRetryOnTransientFailures.first())
        engine.setAudioVideoOffsetMs(audioVideoOffsetMs)
    }

    internal suspend fun resolveVodTrackPreferences(
        contentType: ContentType,
        providerId: Long,
        contentId: Long,
        seriesId: Long?
    ): VodTrackPreferences? {
        val scope = buildVodTrackPreferenceScope(
            contentType = contentType,
            providerId = providerId,
            contentId = contentId,
            seriesId = seriesId
        ) ?: return null
        val base = playerPreferencesCoordinator.getVodTrackPreferences(scope).first()
            ?: playerPreferencesCoordinator.globalVodTrackPreferences.first()
        val episodeScope = buildEpisodeSubtitleScope(contentType, providerId, contentId) ?: return base
        return mergeEpisodeSubtitlePreference(
            base = base,
            episode = playerPreferencesCoordinator.getVodTrackPreferences(episodeScope).first()
        )
    }

    private suspend fun shouldProbePlaybackUrl(request: Request, url: String): Boolean {
        if (!url.startsWith("http://") && !url.startsWith("https://")) return false
        val providerId = request.providerId.takeIf { it > 0L } ?: return false
        val provider = providerRepository.getProvider(providerId) ?: return false
        val cacheKey = resolvePlaybackProbeCacheKey(
            currentStreamUrl = request.currentStreamUrl,
            url = url
        )
        val hasInternalSource =
            playerContentResolver.isInternalStreamUrl(request.currentStreamUrl) ||
                playerContentResolver.isInternalStreamUrl(url)
        return shouldProbeProviderStreamUrl(
            providerType = provider.type,
            url = url,
            hasInternalSource = hasInternalSource,
            probeAlreadyPassed = cacheKey in request.probePassedPlaybackKeys
        )
    }

    private suspend fun probePlaybackUrl(streamInfo: StreamInfo): PlaybackProbeFailure? {
        return runCatching {
            withContext(Dispatchers.IO) {
                val request = HttpRequest.Builder()
                    .url(streamInfo.url)
                    .get()
                    .header("Range", "bytes=0-0")
                    // Close the probe's connection at once. Kept open in the pool, it can still
                    // count against a one-connection account when playback connects next.
                    .header("Connection", "close")
                    .apply {
                        streamInfo.userAgent?.takeIf { it.isNotBlank() }?.let { header("User-Agent", it) }
                        streamInfo.headers.forEach { (name, value) -> header(name, value) }
                    }
                    .build()
                val probeClient = if (
                    streamInfo.playbackTransportPolicy != null ||
                    streamInfo.allowInvalidSsl ||
                    streamInfo.proxyHost.isNotBlank()
                ) {
                    okHttpClient.newBuilder()
                        .apply {
                            val transportPolicy = streamInfo.playbackTransportPolicy
                            if (transportPolicy != null) {
                                applyPlaybackTransportPolicy(transportPolicy)
                            } else if (streamInfo.allowInvalidSsl) {
                                applyUnsafeTlsBypass()
                            }
                            streamInfo.httpProxy()?.let { proxy(it) }
                        }
                        .build()
                } else {
                    okHttpClient
                }
                // The probe only catches an obviously dead link early. It must not hold the
                // start for the client's full 30 s connect + 30 s read on a slow provider.
                probeClient.newBuilder()
                    .callTimeout(PLAYBACK_PROBE_TIMEOUT_SECONDS, java.util.concurrent.TimeUnit.SECONDS)
                    .build()
                    .newCall(request).execute().use { response ->
                    resolvePlaybackProbeFailure(response.code)
                }
            }
        }.getOrNull()
    }

    private fun StreamInfo.httpProxy(): Proxy? {
        val host = proxyHost.trim().takeIf { it.isNotBlank() } ?: return null
        val port = proxyPort ?: return null
        return Proxy(Proxy.Type.HTTP, InetSocketAddress(host, port))
    }
}

/** Longest the pre-play check of a provider link may take before playback starts anyway. */
internal const val PLAYBACK_PROBE_TIMEOUT_SECONDS = 6L

