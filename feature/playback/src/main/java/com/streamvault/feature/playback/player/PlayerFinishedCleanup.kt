package com.streamvault.feature.playback.player

import androidx.lifecycle.viewModelScope
import com.streamvault.domain.model.DownloadContentType
import com.streamvault.domain.model.DownloadStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** What a finished movie left on the device. */
data class FinishedCleanupPrompt(
    val title: String,
    /** OpenSubtitles download id of the saved subtitle file, if one is cached. */
    val subtitleDownloadId: String? = null,
    val subtitleBytes: Long = 0L,
    /** Completed offline downloads of this movie. */
    val downloadIds: List<String> = emptyList(),
    val downloadBytes: Long = 0L,
) {
    val hasFiles: Boolean get() = subtitleDownloadId != null || downloadIds.isNotEmpty()
}

/** Looks for files the movie left behind and, if any, asks whether to delete them. */
internal suspend fun PlayerViewModel.offerFinishedCleanup() {
    val prompt = try {
        buildFinishedCleanupPrompt()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Exception) {
        android.util.Log.w("FinishedCleanup", "Could not check downloaded files: ${error.javaClass.simpleName}")
        null
    }
    if (prompt?.hasFiles == true) finishedCleanupPromptFlow.value = prompt
}

private suspend fun PlayerViewModel.buildFinishedCleanupPrompt(): FinishedCleanupPrompt {
    val subtitleId = activeVodTrackPreferences?.subtitle?.externalSubtitleDownloadId
    val subtitleFile = subtitleId?.let { downloadExternalSubtitleUseCase.cachedSubtitleFile(it) }
    val downloads = downloadManager.observeAllDownloads().first().filter { item ->
        item.providerId == currentProviderId &&
            item.contentType == DownloadContentType.MOVIE &&
            item.contentId == currentContentId &&
            item.status == DownloadStatus.COMPLETED
    }
    return FinishedCleanupPrompt(
        title = currentTitle,
        subtitleDownloadId = subtitleId?.takeIf { subtitleFile != null },
        subtitleBytes = subtitleFile?.length() ?: 0L,
        downloadIds = downloads.map { it.id },
        downloadBytes = downloads.sumOf { it.totalBytes ?: it.bytesWritten },
    )
}

/** Deletes what the prompt listed. Returns through [onDone] with whether everything went. */
internal fun PlayerViewModel.deleteFinishedCleanupFiles(onDone: (Boolean) -> Unit) {
    val prompt = finishedCleanupPromptFlow.value ?: return
    finishedCleanupPromptFlow.value = null
    viewModelScope.launch {
        var allDeleted = true
        try {
            if (prompt.subtitleDownloadId != null) {
                // Also forgets the subtitle choice, so a replay does not look for the file.
                clearRememberedOpenSubtitleForCurrentContent()
                downloadExternalSubtitleUseCase.deleteCachedSubtitle(prompt.subtitleDownloadId)
            }
            prompt.downloadIds.forEach { id ->
                if (downloadManager.deleteDownload(id) !is com.streamvault.domain.model.Result.Success) {
                    allDeleted = false
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            allDeleted = false
        }
        onDone(allDeleted)
    }
}

internal fun PlayerViewModel.keepFinishedCleanupFiles() {
    finishedCleanupPromptFlow.value = null
}
