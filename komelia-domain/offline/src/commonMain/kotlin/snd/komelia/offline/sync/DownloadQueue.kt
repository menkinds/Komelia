package snd.komelia.offline.sync

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import snd.komelia.offline.tasks.model.TaskData
import snd.komelia.offline.tasks.repository.OfflineTasksRepository
import snd.komga.client.book.KomgaBookId
import snd.komga.client.library.KomgaLibraryId

data class QueuedDownload(
    val bookId: KomgaBookId,
    val title: String,
    /** unknown for books that were added by an older app version */
    val libraryId: KomgaLibraryId? = null,
    val running: Boolean = false,
)

private fun TaskData.DownloadBook.toQueued() = QueuedDownload(bookId, title, libraryId)

/**
 * Books waiting for a download or being downloaded, in download order. A book can be in the queue only once.
 *
 * Every book is stored in the database until its download is finished,
 * the queue continues after the app was closed or killed by the system.
 */
class DownloadQueue(private val repository: OfflineTasksRepository) {
    private val mutableEntries = MutableStateFlow<List<QueuedDownload>>(emptyList())
    val entries: StateFlow<List<QueuedDownload>> = mutableEntries.asStateFlow()

    // guards everything below and all writes to mutableEntries
    private val mutex = Mutex()
    private val jobs = mutableMapOf<KomgaBookId, Job>()
    private val cancelling = mutableSetOf<KomgaBookId>()
    private var loaded = false
    private var active = false
    private var downloadManager: PlatformDownloadManager? = null

    private val runMutex = Mutex()
    private val changes = Channel<Unit>(Channel.CONFLATED)

    /** continues downloads that were left from the previous app launch */
    suspend fun initialize(downloadManager: PlatformDownloadManager) = mutex.withLock {
        this.downloadManager = downloadManager
        load()
        if (entries.value.isNotEmpty() && !active) downloadManager.startDownloads(restart = false)
    }

    /** returns number of added books, books that are already in the queue are skipped */
    suspend fun add(books: Collection<TaskData.DownloadBook>): Int {
        val added = mutex.withLock {
            load()
            val queuedIds = entries.value.mapTo(mutableSetOf()) { it.bookId }
            val newBooks = books.filter { queuedIds.add(it.bookId) }
            if (newBooks.isEmpty()) return 0

            repository.addDownloads(newBooks)
            mutableEntries.update { current -> current + newBooks.map { it.toQueued() } }
            if (!active) downloadManager?.startDownloads(restart = true)
            newBooks.size
        }
        changes.trySend(Unit)
        return added
    }

    suspend fun cancel(bookIds: Collection<KomgaBookId>) {
        val ids = bookIds.toSet()
        val running = mutex.withLock {
            load()
            cancelling.addAll(ids)
            ids.mapNotNull { jobs[it] }
        }
        withContext(NonCancellable) {
            // a file of a stopped download is deleted before the same book can be added again
            running.forEach { it.cancel() }
            running.joinAll()
            mutex.withLock {
                repository.deleteDownloads(ids)
                mutableEntries.update { current -> current.filter { it.bookId !in ids } }
                ids.forEach { jobs.remove(it) }
                cancelling.removeAll(ids)
            }
            changes.trySend(Unit)
        }
    }

    /**
     * Downloads queued books, also those that are added while it is running.
     * [download] returns false if the book has to stay in the queue and be downloaded later.
     * In that case no new downloads are started.
     *
     * @return true if the queue is empty, false if it has to be run again later
     */
    suspend fun run(
        parallelDownloads: Int,
        download: suspend (QueuedDownload) -> Boolean,
    ): Boolean = runMutex.withLock {
        mutex.withLock {
            load()
            active = true
        }
        try {
            coroutineScope { processQueue(parallelDownloads, download) }
        } finally {
            withContext(NonCancellable) {
                mutex.withLock {
                    active = false
                    jobs.clear()
                    mutableEntries.update { current -> current.map { it.copy(running = false) } }
                }
            }
        }
    }

    private suspend fun CoroutineScope.processQueue(
        parallelDownloads: Int,
        download: suspend (QueuedDownload) -> Boolean,
    ): Boolean {
        var postponed = false
        while (true) {
            val isStarted = mutex.withLock {
                val next =
                    if (postponed || jobs.size >= parallelDownloads) null
                    else entries.value.firstOrNull { !it.running && it.bookId !in cancelling }

                if (next != null) {
                    updateRunning(next.bookId, true)
                    jobs[next.bookId] = launch {
                        var isDone: Boolean? = null
                        try {
                            isDone = download(next)
                        } finally {
                            withContext(NonCancellable) {
                                mutex.withLock {
                                    if (isDone == false) postponed = true
                                    onDownloadEnd(next.bookId, isDone == true)
                                }
                            }
                            changes.trySend(Unit)
                        }
                    }
                } else if (jobs.isEmpty() && cancelling.isEmpty()) {
                    // decided under the same lock as add(): a book added later starts a new run
                    active = false
                    return !postponed
                }
                next != null
            }
            if (!isStarted) changes.receive()
        }
    }

    private suspend fun onDownloadEnd(bookId: KomgaBookId, isDone: Boolean) {
        jobs.remove(bookId)
        if (isDone) {
            repository.deleteDownloads(listOf(bookId))
            mutableEntries.update { current -> current.filter { it.bookId != bookId } }
        } else updateRunning(bookId, false)
    }

    private fun updateRunning(bookId: KomgaBookId, running: Boolean) = mutableEntries.update { current ->
        current.map { if (it.bookId == bookId) it.copy(running = running) else it }
    }

    private suspend fun load() {
        if (loaded) return
        mutableEntries.value = repository.findDownloads().map { it.toQueued() }
        loaded = true
    }
}
