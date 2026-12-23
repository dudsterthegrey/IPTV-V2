package com.streamvault.feature.playback.player

import androidx.lifecycle.viewModelScope
import com.streamvault.domain.model.ContentType
import com.streamvault.domain.model.Episode
import com.streamvault.domain.model.Movie
import com.streamvault.domain.model.Series
import com.streamvault.feature.playback.R
import java.text.Normalizer
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** One copy of the playing movie or episode that the viewer can switch to. */
data class PlayerStreamOption(
    val key: String,
    /** The provider's own name for this copy, shown as is. */
    val title: String,
    val qualityHeight: Int?,
    val codecLabel: String?,
    val formatLabel: String?,
    val durationSeconds: Int,
    val isCurrent: Boolean,
    val failed: Boolean,
    /** Part of the library's duplicate group, so the choice can be remembered. */
    val rememberable: Boolean,
    /** Position in the library, used by the "as in library" order. */
    val libraryIndex: Int,
)

enum class PlayerStreamSort { QUALITY, LIBRARY }

data class PlayerStreamPickerState(
    val loading: Boolean = false,
    val options: List<PlayerStreamOption> = emptyList(),
    val switchingKey: String? = null,
    val resumeFromPosition: Boolean = true,
    val rememberChoice: Boolean = false,
    val sort: PlayerStreamSort = PlayerStreamSort.QUALITY,
) {
    val orderedOptions: List<PlayerStreamOption> get() = orderedStreamOptions(options, sort)
    val nextOption: PlayerStreamOption? get() = nextStreamOption(orderedOptions)
    val canRemember: Boolean get() = options.any { it.rememberable && !it.isCurrent }
}

internal sealed interface PlayerStreamTarget {
    data class MovieCopy(val rawMovieId: Long) : PlayerStreamTarget
    data class EpisodeCopy(val series: Series, val episode: Episode, val isLogical: Boolean) : PlayerStreamTarget
}

internal class PlayerStreamCatalog(
    val contentKey: String,
    val providerId: Long,
    val logicalGroupId: String?,
    val targets: Map<String, PlayerStreamTarget>,
    val failedKeys: MutableSet<String> = mutableSetOf(),
)

// ---- Pure helpers -------------------------------------------------------------------------------

private val STREAM_QUALITY_TOKENS = Regex(
    """(?i)(?<![\p{L}\p{N}])(?:8k|4320p|uhd|ultra\s*hd|4k|2160[pi]?|2k|qhd|1440p|full\s*hd|fhd|1080[pi]?|720p|576p|540p|480p|360p|hd|hq|sd|dolby\s*vision|dovi|hdr10\+?|hdr|sdr|hevc|h[ ._-]?265|x265|avc|h[ ._-]?264|x264|10\s*bit|web[ ._-]?dl|web[ ._-]?rip|blu[ ._-]?ray|remux|multi|vost(?:fr)?|subbed|dubbed)(?![\p{L}\p{N}])"""
)
// Android's ICU regex rejects a bare "]" or "}", so both are escaped.
private val STREAM_BRACKETS = Regex("""\[[^\]]*\]|\([^)]*\)|\{[^}]*\}""")
private val STREAM_LEADING_TAG = Regex("""^\s*(?:[|\[]?[\p{Lu}\p{N}+]{1,6}[|\]]?\s*[-:|]\s*)+""")
private val STREAM_YEAR = Regex("""(?<!\d)(19\d{2}|20\d{2})(?!\d)""")
private val STREAM_NON_ALNUM = Regex("""[^\p{L}\p{N}]+""")
private val STREAM_MARKS = Regex("""\p{M}+""")

/** Comparable title: no provider tags, quality words, years, brackets or punctuation. */
internal fun streamTitleKey(name: String): String {
    val withoutTags = name.replace(STREAM_LEADING_TAG, " ")
    val stripped = withoutTags
        .replace(STREAM_BRACKETS, " ")
        .replace(STREAM_QUALITY_TOKENS, " ")
        .replace(STREAM_YEAR, " ")
    return Normalizer.normalize(stripped, Normalizer.Form.NFD)
        .replace(STREAM_MARKS, "")
        .lowercase(Locale.ROOT)
        .replace(STREAM_NON_ALNUM, " ")
        .trim()
        .replace(Regex("""\s+"""), " ")
}

/** Words to search the library with: the title key, which full-text search matches as prefixes. */
internal fun streamSearchQuery(name: String): String = streamTitleKey(name)

internal fun streamYear(name: String, explicitYear: String? = null): Int? =
    explicitYear?.let { STREAM_YEAR.find(it)?.value?.toIntOrNull() }
        ?: STREAM_YEAR.findAll(name).lastOrNull()?.value?.toIntOrNull()

internal fun streamYearsCompatible(a: Int?, b: Int?): Boolean = a == null || b == null || kotlin.math.abs(a - b) <= 1

internal fun streamQualityHeight(name: String): Int? {
    val text = name.lowercase(Locale.ROOT)
    fun has(pattern: String) = Regex("""(?<![\p{L}\p{N}])(?:$pattern)(?![\p{L}\p{N}])""").containsMatchIn(text)
    return when {
        has("""8k|4320p""") -> 4320
        has("""uhd|ultra\s*hd|4k|2160[pi]?""") -> 2160
        has("""2k|qhd|1440p""") -> 1440
        has("""full\s*hd|fhd|1080[pi]?""") -> 1080
        has("""720p|hd""") -> 720
        has("""576p|540p|sd|hq""") -> 576
        has("""480p""") -> 480
        has("""360p""") -> 360
        else -> null
    }
}

internal fun streamCodecLabel(name: String): String? {
    val text = name.lowercase(Locale.ROOT)
    fun has(pattern: String) = Regex("""(?<![\p{L}\p{N}])(?:$pattern)(?![\p{L}\p{N}])""").containsMatchIn(text)
    val parts = buildList {
        when {
            has("""hevc|h[ ._-]?265|x265""") -> add("HEVC")
            has("""avc|h[ ._-]?264|x264""") -> add("H.264")
        }
        when {
            has("""dolby\s*vision|dovi|dv""") -> add("Dolby Vision")
            has("""hdr10\+?|hdr""") -> add("HDR")
        }
    }
    return parts.takeIf { it.isNotEmpty() }?.joinToString(" · ")
}

internal fun streamQualityLabel(height: Int?): String? = when {
    height == null -> null
    height >= 4320 -> "8K"
    height >= 2160 -> "4K"
    else -> "${height}p"
}

internal fun orderedStreamOptions(options: List<PlayerStreamOption>, sort: PlayerStreamSort): List<PlayerStreamOption> =
    when (sort) {
        PlayerStreamSort.LIBRARY -> options.sortedBy { it.libraryIndex }
        // Best picture first. H.264 before HEVC at the same height: it plays on more devices.
        PlayerStreamSort.QUALITY -> options.sortedWith(
            compareByDescending<PlayerStreamOption> { it.qualityHeight ?: 0 }
                .thenBy { if (it.codecLabel?.startsWith("HEVC") == true) 1 else 0 }
                .thenBy { it.libraryIndex }
        )
    }

/** The option after the playing one, skipping copies that already failed; wraps around. */
internal fun nextStreamOption(ordered: List<PlayerStreamOption>): PlayerStreamOption? {
    if (ordered.size < 2) return null
    val currentIndex = ordered.indexOfFirst { it.isCurrent }
    for (step in 1 until ordered.size) {
        val candidate = ordered[(currentIndex.coerceAtLeast(0) + step) % ordered.size]
        if (!candidate.isCurrent && !candidate.failed) return candidate
    }
    return null
}

// ---- Discovery ----------------------------------------------------------------------------------

private const val MAX_SERIES_CANDIDATES = 8
private const val SERIES_DETAILS_TIMEOUT_MS = 12_000L

internal fun PlayerViewModel.streamContentKey(): String? = when (currentContentType) {
    ContentType.MOVIE -> currentContentId.takeIf { it > 0 }?.let { "movie" }
    ContentType.SERIES_EPISODE -> currentEpisode.value?.id?.let { "episode:$it" }
    else -> null
}

internal fun PlayerViewModel.currentStreamKey(): String? = when (currentContentType) {
    ContentType.MOVIE -> "movie:$currentContentId"
    ContentType.SERIES_EPISODE -> {
        val physical = episodeSourceState.source(episodeSourceState.token)
        val episode = physical?.episode ?: currentEpisode.value
        episode?.let { "episode:${it.id}" }
    }
    else -> null
}

/** Whether the Streams button and menu apply to what is playing. */
fun PlayerViewModel.supportsStreamChoice(): Boolean =
    currentContentType == ContentType.MOVIE || currentContentType == ContentType.SERIES_EPISODE

/** Loads the other copies of the playing title. Keeps the last result unless [force]. */
fun PlayerViewModel.loadStreamOptions(force: Boolean = false) {
    if (!supportsStreamChoice()) return
    val catalog = streamCatalog
    val currentKey = currentStreamKey()
    val sameContent = catalog != null && currentKey != null && currentKey in catalog.targets &&
        (currentContentType != ContentType.SERIES_EPISODE || catalog.contentKey == streamContentKey())
    if (!force && sameContent) {
        refreshStreamOptionFlags()
        return
    }
    streamCatalogJob?.cancel()
    streamPickerStateFlow.value = streamPickerStateFlow.value.copy(loading = true, options = emptyList())
    streamCatalogJob = viewModelScope.launch {
        try {
            val built = when (currentContentType) {
                ContentType.MOVIE -> buildMovieStreamCatalog()
                ContentType.SERIES_EPISODE -> buildEpisodeStreamCatalog()
                else -> null
            }
            if (built == null) {
                streamCatalog = null
                streamPickerStateFlow.value = streamPickerStateFlow.value.copy(loading = false, options = emptyList())
                return@launch
            }
            streamCatalog = built.first
            streamPickerStateFlow.value = streamPickerStateFlow.value.copy(loading = false, options = built.second)
            refreshStreamOptionFlags()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            android.util.Log.w("PlayerStreams", "Could not list streams: ${error.javaClass.simpleName}")
            streamPickerStateFlow.value = streamPickerStateFlow.value.copy(loading = false, options = emptyList())
        }
    }
}

private fun PlayerViewModel.refreshStreamOptionFlags() {
    val catalog = streamCatalog ?: return
    val currentKey = currentStreamKey()
    streamPickerStateFlow.value = streamPickerStateFlow.value.let { state ->
        state.copy(options = state.options.map { option ->
            option.copy(isCurrent = option.key == currentKey, failed = option.key in catalog.failedKeys)
        })
    }
}

private suspend fun PlayerViewModel.buildMovieStreamCatalog(): Pair<PlayerStreamCatalog, List<PlayerStreamOption>>? {
    val current = playerContentResolver.getMovie(currentContentId) ?: return null
    val providerId = current.providerId
    val currentYear = streamYear(current.name, current.year)
    val titleKey = streamTitleKey(current.name)
    data class Candidate(val id: Long, val name: String, val ext: String?, val durationSeconds: Int, val grouped: Boolean)
    val candidates = LinkedHashMap<Long, Candidate>()
    candidates[current.id] = Candidate(current.id, current.name, current.containerExtension, current.durationSeconds, true)
    playerContentResolver.getMovieVariants(current.id).forEach { variant ->
        candidates.putIfAbsent(
            variant.rawMovieId,
            Candidate(variant.rawMovieId, variant.name, variant.containerExtension, variant.durationSeconds, true)
        )
    }
    val query = streamSearchQuery(current.name)
    if (query.length >= 2 && titleKey.isNotBlank()) {
        val results = try { playerContentResolver.searchMovies(providerId, query) } catch (c: CancellationException) { throw c } catch (_: Exception) { emptyList() }
        fun accept(id: Long, name: String, year: String?, ext: String?, duration: Int, provider: Long) {
            if (provider != providerId || id in candidates) return
            if (streamTitleKey(name) != titleKey) return
            if (!streamYearsCompatible(currentYear, streamYear(name, year))) return
            candidates[id] = Candidate(id, name, ext, duration, false)
        }
        results.forEach { movie: Movie ->
            accept(movie.id, movie.name, movie.year, movie.containerExtension, movie.durationSeconds, movie.providerId)
            movie.variants.forEach { variant ->
                accept(variant.rawMovieId, variant.name, variant.year, variant.containerExtension, variant.durationSeconds, movie.providerId)
            }
        }
    }
    val options = candidates.values.mapIndexed { index, candidate ->
        val height = streamQualityHeight(candidate.name)
        PlayerStreamOption(
            key = "movie:${candidate.id}",
            title = candidate.name,
            qualityHeight = height,
            codecLabel = streamCodecLabel(candidate.name),
            formatLabel = candidate.ext?.takeIf { it.isNotBlank() }?.uppercase(Locale.ROOT),
            durationSeconds = candidate.durationSeconds,
            isCurrent = candidate.id == current.id,
            failed = false,
            rememberable = candidate.grouped && !current.logicalGroupId.isNullOrBlank(),
            libraryIndex = index,
        )
    }
    val catalog = PlayerStreamCatalog(
        contentKey = "movie",
        providerId = providerId,
        logicalGroupId = current.logicalGroupId?.takeIf { it.isNotBlank() },
        targets = candidates.keys.associate { "movie:$it" to PlayerStreamTarget.MovieCopy(it) },
    )
    return catalog to options
}

private suspend fun PlayerViewModel.buildEpisodeStreamCatalog(): Pair<PlayerStreamCatalog, List<PlayerStreamOption>>? {
    val logicalSeries = currentSeries.value ?: return null
    val logicalEpisode = currentEpisode.value ?: return null
    val providerId = logicalSeries.providerId
    val season = logicalEpisode.seasonNumber
    val number = logicalEpisode.episodeNumber
    val titleKey = streamTitleKey(logicalSeries.name)
    val seriesYear = streamYear(logicalSeries.name, logicalSeries.releaseDate)

    val candidateSeries = LinkedHashMap<Long, Pair<String, Boolean>>()
    playerContentResolver.getSeriesVariants(logicalSeries.id).forEach { variant ->
        if (variant.rawSeriesId != logicalSeries.id) candidateSeries.putIfAbsent(variant.rawSeriesId, variant.name to true)
    }
    val query = streamSearchQuery(logicalSeries.name)
    if (query.length >= 2 && titleKey.isNotBlank()) {
        val results = try { playerContentResolver.searchSeries(providerId, query) } catch (c: CancellationException) { throw c } catch (_: Exception) { emptyList() }
        fun accept(id: Long, name: String, releaseDate: String?, provider: Long) {
            if (provider != providerId || id == logicalSeries.id || id in candidateSeries) return
            if (streamTitleKey(name) != titleKey) return
            if (!streamYearsCompatible(seriesYear, streamYear(name, releaseDate))) return
            candidateSeries[id] = name to false
        }
        results.forEach { series ->
            accept(series.id, series.name, series.releaseDate, series.providerId)
            series.variants.forEach { variant -> accept(variant.rawSeriesId, variant.name, variant.releaseDate, series.providerId) }
        }
    }

    val logicalTarget = PlayerStreamTarget.EpisodeCopy(logicalSeries, logicalEpisode, isLogical = true)
    val found: List<Triple<Series, Episode, Boolean>> = coroutineScope {
        candidateSeries.entries.take(MAX_SERIES_CANDIDATES).map { (seriesId, info) ->
            async {
                val details = withTimeoutOrNull(SERIES_DETAILS_TIMEOUT_MS) {
                    try {
                        playerContentResolver.getSeriesDetails(providerId, seriesId).getOrNull()
                    } catch (c: CancellationException) {
                        throw c
                    } catch (_: Exception) {
                        null
                    }
                } ?: return@async null
                val episode = details.seasons.flatMap { it.episodes }
                    .filter { it.seasonNumber == season && it.episodeNumber == number }
                    .singleOrNull() ?: return@async null
                Triple(details.copy(name = details.name.ifBlank { info.first }), episode, info.second)
            }
        }.awaitAll().filterNotNull()
    }

    val entries = buildList {
        add(Triple(logicalSeries, logicalEpisode, true) to logicalTarget)
        found.forEach { (series, episode, grouped) ->
            add(Triple(series, episode, grouped) to PlayerStreamTarget.EpisodeCopy(series, episode, isLogical = false))
        }
    }
    val options = entries.mapIndexed { index, (info, _) ->
        val (series, episode, grouped) = info
        val name = series.name
        val ext = episode.containerExtension
        PlayerStreamOption(
            key = "episode:${episode.id}",
            title = name,
            qualityHeight = streamQualityHeight(name),
            codecLabel = streamCodecLabel(name),
            formatLabel = ext?.takeIf { it.isNotBlank() }?.uppercase(Locale.ROOT),
            durationSeconds = episode.durationSeconds,
            isCurrent = false,
            failed = false,
            rememberable = grouped && logicalSeries.logicalGroupId.isNotBlank(),
            libraryIndex = index,
        )
    }
    val catalog = PlayerStreamCatalog(
        contentKey = "episode:${logicalEpisode.id}",
        providerId = providerId,
        logicalGroupId = logicalSeries.logicalGroupId.takeIf { it.isNotBlank() },
        targets = entries.associate { (info, target) -> "episode:${info.second.id}" to target },
    )
    return catalog to options
}

// ---- Options ------------------------------------------------------------------------------------

fun PlayerViewModel.toggleStreamResume() {
    notifyUserActivity()
    streamPickerStateFlow.value = streamPickerStateFlow.value.let { it.copy(resumeFromPosition = !it.resumeFromPosition) }
}

fun PlayerViewModel.toggleStreamRemember() {
    notifyUserActivity()
    streamPickerStateFlow.value = streamPickerStateFlow.value.let { it.copy(rememberChoice = !it.rememberChoice) }
}

fun PlayerViewModel.toggleStreamSort() {
    notifyUserActivity()
    streamPickerStateFlow.value = streamPickerStateFlow.value.let {
        it.copy(sort = if (it.sort == PlayerStreamSort.QUALITY) PlayerStreamSort.LIBRARY else PlayerStreamSort.QUALITY)
    }
}

// ---- Switching ----------------------------------------------------------------------------------

/** Plays the next copy in the menu's order. Returns false when there is none. */
fun PlayerViewModel.playNextStream(): Boolean {
    val next = streamPickerStateFlow.value.nextOption ?: return false
    selectStreamOption(next.key)
    return true
}

fun PlayerViewModel.selectStreamOption(key: String) {
    notifyUserActivity()
    val catalog = streamCatalog ?: return
    val target = catalog.targets[key] ?: return
    if (key == currentStreamKey()) return
    val state = streamPickerStateFlow.value
    val option = state.options.firstOrNull { it.key == key } ?: return
    val resumeMs = if (state.resumeFromPosition) playerEngine.currentPosition.value.coerceAtLeast(0L) else 0L
    val durationMs = playerEngine.duration.value.takeIf { it > 0L }
        ?: option.durationSeconds.takeIf { it > 0 }?.times(1_000L)
        ?: 1L
    val remember = state.rememberChoice && option.rememberable
    streamPickerStateFlow.value = state.copy(switchingKey = key)
    showPlayerNotice(appContext.getString(R.string.player_streams_switching, option.title))

    // Free the provider connection before opening the new copy (many accounts allow only one).
    clearPreloadWindow()
    playerEngine.stop()
    val requestVersion = beginPlaybackSession()
    val scope = playbackSessionScope(requestVersion) ?: run {
        streamPickerStateFlow.value = streamPickerStateFlow.value.copy(switchingKey = null)
        return
    }
    scope.launch {
        val ok = try {
            when (target) {
                is PlayerStreamTarget.MovieCopy -> switchToMovieCopy(target, requestVersion)
                is PlayerStreamTarget.EpisodeCopy -> switchToEpisodeCopy(target, requestVersion, resumeMs, durationMs)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            android.util.Log.w("PlayerStreams", "Stream switch failed: ${error.javaClass.simpleName}")
            false
        }
        if (!isActivePlaybackSession(requestVersion)) return@launch
        if (ok) {
            if (resumeMs > 0L) playerEngine.seekTo(resumeMs)
            playerEngine.play()
            catalog.failedKeys.remove(key)
            if (remember) {
                catalog.logicalGroupId?.let { groupId ->
                    val rawId = when (target) {
                        is PlayerStreamTarget.MovieCopy -> target.rawMovieId
                        is PlayerStreamTarget.EpisodeCopy -> target.series.id
                    }
                    try {
                        playerPreferencesCoordinator.setPreferredVodVariant(catalog.providerId, groupId, rawId)
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                    }
                }
            }
        } else {
            catalog.failedKeys += key
            showPlayerNotice(appContext.getString(R.string.player_streams_failed))
        }
        streamPickerStateFlow.value = streamPickerStateFlow.value.copy(switchingKey = null)
        refreshStreamOptionFlags()
    }
}

private suspend fun PlayerViewModel.switchToMovieCopy(target: PlayerStreamTarget.MovieCopy, requestVersion: Long): Boolean {
    val movie = playerContentResolver.getMovie(target.rawMovieId) ?: return false
    if (!isActivePlaybackSession(requestVersion)) return false
    val info = playerContentResolver.getMovieStreamInfo(movie).getOrNull() ?: return false
    if (!isActivePlaybackSession(requestVersion)) return false
    currentContentId = movie.id
    currentStreamUrl = movie.streamUrl
    currentRemoteContentId = null
    return preparePlayer(info.copy(title = currentTitle.ifBlank { movie.name }), requestVersion, preserveVodTrackPreferences = true)
}

private suspend fun PlayerViewModel.switchToEpisodeCopy(
    target: PlayerStreamTarget.EpisodeCopy,
    requestVersion: Long,
    resumeMs: Long,
    durationMs: Long,
): Boolean {
    val initialToken = episodeSourceState.token
    val token = if (target.isLogical) {
        initialToken
    } else {
        // Same machinery as automatic episode recovery: progress stays with the logical episode.
        episodeSourceState.reserveFallback(initialToken, resumeMs, durationMs) ?: return false
    }
    if (!target.isLogical && !episodeSourceState.stage(token, target.series, target.episode)) return false
    val resolved = playerContentResolver.resolvePhysicalEpisodeStream(
        PhysicalEpisodeSource(token, target.series, target.episode),
        currentTitle
    )
    if (!isActivePlaybackSession(requestVersion) || !episodeSourceState.isCurrent(token)) return false
    val info = resolved.streamInfo ?: return false
    return preparePlayer(info, requestVersion, preserveVodTrackPreferences = true, episodeToken = token)
}
