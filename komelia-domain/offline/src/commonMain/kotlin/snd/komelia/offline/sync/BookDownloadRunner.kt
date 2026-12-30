package snd.komelia.offline.sync

import io.github.oshai.kotlinlogging.KotlinLogging
import io.ktor.client.plugins.ServerResponseException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.io.IOException
import snd.komelia.offline.sync.model.DownloadEvent
import snd.komelia.offline.sync.model.DownloadEvent.BookDownloadCompleted
import snd.komelia.offline.sync.model.DownloadEvent.BookDownloadError
import snd.komelia.offline.sync.model.DownloadEvent.BookDownloadProgress
import snd.komelia.offline.sync.model.OfflineLogEntry.Companion.logError
import snd.komelia.offline.sync.model.OfflineLogEntry.Companion.logInfo
import snd.komelia.offline.sync.repository.LogJournalRepository
import snd.komga.client.book.KomgaBookId

private val logger = KotlinLogging.logger { }

/**
 * Books downloaded at the same time. More of them share the same connection and disk:
 * every book takes longer to finish and more is lost when the download is interrupted.
 */
private const val PARALLEL_DOWNLOADS = 3
private const val MAX_ATTEMPTS = 5

/** Downloads everything in the [queue], shared by all platforms */
class BookDownloadRunner(
    val queue: DownloadQueue,
    private val downloadService: BookDownloadService,
    private val logJournalRepository: LogJournalRepository,
    private val events: MutableSharedFlow<DownloadEvent>,
) {
    // accessed by parallel downloads
    private val attempts = MutableStateFlow<Map<KomgaBookId, Int>>(emptyMap())

    /** returns false if server can't be reached and it has to be run again later */
    suspend fun run(onEvent: suspend (DownloadEvent) -> Unit = {}): Boolean =
        queue.run(PARALLEL_DOWNLOADS) { downloadBook(it, onEvent) }

    private suspend fun downloadBook(entry: QueuedDownload, onEvent: suspend (DownloadEvent) -> Unit): Boolean {
        val bookId = entry.bookId
        var failure: BookDownloadError? = null
        try {
            downloadService.downloadBook(bookId).collect { event ->
                when (event) {
                    is BookDownloadError -> failure = event
                    is BookDownloadProgress -> {
                        events.emit(event)
                        onEvent(event)
                    }

                    is BookDownloadCompleted -> {
                        logJournalRepository.logInfo { "Book downloaded ${event.book.metadata.title}" }
                        events.emit(event)
                        onEvent(event)
                    }
                }
            }
        } catch (e: Exception) {
            currentCoroutineContext().ensureActive()
            failure = BookDownloadError(bookId = bookId, error = e)
        }

        val error = failure
        if (error == null) {
            attempts.update { it - bookId }
            return true
        }

        logger.warn(error.error) { "Failed to download book $bookId" }
        val attempt = (attempts.value[bookId] ?: 0) + 1
        if (error.error.isTemporary() && attempt < MAX_ATTEMPTS) {
            attempts.update { it + (bookId to attempt) }
            return false
        }

        attempts.update { it - bookId }
        logJournalRepository.logError(error.error) {
            "Book downloaded error ${error.book?.metadata?.title ?: entry.title.ifBlank { bookId.value }}"
        }
        events.emit(error)
        onEvent(error)
        return true
    }
}

/** connection was lost or the server is restarting. Missing books, denied access and so on are not repeated */
internal fun Throwable.isTemporary(): Boolean =
    generateSequence(this) { it.cause }.take(10).any {
        it is IOException || it is ServerResponseException || it::class.simpleName == "UnresolvedAddressException"
    }
