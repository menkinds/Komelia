package snd.komelia.db.offline

import io.github.vinceglb.filekit.PlatformFile
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import snd.komelia.db.ExposedTransactionTemplate
import snd.komelia.db.KomeliaDatabase
import snd.komelia.offline.book.actions.BookKomgaImportAction
import snd.komelia.offline.sync.DownloadQueue
import snd.komelia.offline.sync.PlatformDownloadManager
import snd.komelia.offline.tasks.OfflineTaskEmitter
import snd.komelia.offline.tasks.model.TaskData
import snd.komelia.offline.tasks.model.TaskData.DownloadBook
import snd.komelia.offline.tasks.model.TaskEntry
import snd.komga.client.book.KomgaBook
import snd.komga.client.book.KomgaBookClient
import snd.komga.client.book.KomgaBookId
import java.io.File
import java.lang.reflect.Proxy
import java.nio.file.Files
import java.util.Collections
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.intrinsics.COROUTINE_SUSPENDED
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.measureTime

class DownloadQueueDatabaseTest {
    private val dir = Files.createTempDirectory("komelia-db-queue-test").toFile()
    private val db = KomeliaDatabase(dir.absolutePath)
    private val tasks = ExposedOfflineTasksRepository(db.offline)

    /**
     * The offline database has a single write connection. A finished download used to ask the server for thumbnails
     * and pages inside its transaction, and nothing could be added to the queue until the server answered.
     */
    @Test
    fun slowServerDuringImportDoesNotBlockTheQueue() = runBlocking {
        val serverAsked = CompletableDeferred<Unit>()
        // answers nothing, like a very slow server
        val client = Proxy.newProxyInstance(
            javaClass.classLoader, arrayOf(KomgaBookClient::class.java)
        ) { _, _, _ ->
            serverAsked.complete(Unit)
            COROUTINE_SUSPENDED
        } as KomgaBookClient

        val import = BookKomgaImportAction(
            bookRepository = ExposedOfflineBookRepository(db.offline),
            bookMetadataRepository = ExposedOfflineBookMetadataRepository(db.offline),
            thumbnailBookRepository = ExposedOfflineThumbnailBookRepository(db.offline),
            readProgressRepository = ExposedOfflineReadProgressRepository(db.offline),
            mediaRepository = ExposedMediaRepository(db.offline),
            logJournalRepository = ExposedLogJournalRepository(db.offline),
            bookClient = client,
            taskEmitter = OfflineTaskEmitter(tasks, MutableSharedFlow(), DownloadQueue(tasks)),
            transactionTemplate = ExposedTransactionTemplate(db.offline),
            komgaEvents = MutableSharedFlow(),
        )
        val book = Json { ignoreUnknownKeys = true }.decodeFromString<KomgaBook>(bookJson)
        // not a child of runBlocking: the request never ends and would hang the test
        CoroutineScope(Dispatchers.IO).launch {
            import.execute(book, PlatformFile(File(dir, "book.cbz")), null, book.fileLastModified)
        }
        withTimeout(10_000) { serverAsked.await() }

        withTimeout(3_000) {
            CoroutineScope(Dispatchers.IO).launch {
                tasks.save(TaskEntry(TaskData.DownloadBook(KomgaBookId("B2"))))
            }.join()
        }
    }

    private class TestDownloadManager : PlatformDownloadManager {
        val starts = mutableListOf<Boolean>()
        override fun startDownloads(restart: Boolean) {
            starts.add(restart)
        }
    }

    private fun books(ids: IntRange) = ids.map { DownloadBook(KomgaBookId("B$it"), "Book $it") }
    private fun DownloadQueue.ids() = entries.value.map { it.bookId.value }

    @Test
    fun booksAreAddedOnceAndKeepTheirOrderAfterRestart() = runBlocking {
        val manager = TestDownloadManager()
        val queue = DownloadQueue(tasks).apply { initialize(manager) }
        assertEquals(emptyList(), manager.starts)

        val time = measureTime { assertEquals(500, queue.add(books(1..500))) }
        assertTrue(time < 3.seconds, "adding 500 books took $time")
        // the same book in one selection and in the next one
        assertEquals(1, queue.add(books(1..500) + books(501..501) + books(501..501)))
        assertEquals(0, queue.add(books(1..501)))
        assertEquals(listOf(true, true), manager.starts)

        // ordinary task processing doesn't take books out of the queue
        assertNull(tasks.takeNew())
        assertEquals(0, tasks.resetAllRunning())

        val nextLaunch = TestDownloadManager()
        val restored = DownloadQueue(tasks).apply { initialize(nextLaunch) }
        assertEquals((1..501).map { "B$it" }, restored.ids())
        assertEquals("Book 501", restored.entries.value.last().title)
        assertEquals(listOf(false), nextLaunch.starts)
    }

    @Test
    fun downloadsInParallelAndTakesBooksAddedWhileRunning() = runBlocking {
        val manager = TestDownloadManager()
        val queue = DownloadQueue(tasks).apply { initialize(manager) }
        queue.add(books(1..7))
        manager.starts.clear()

        val current = AtomicInteger()
        val max = AtomicInteger()
        val done = Collections.synchronizedList(mutableListOf<String>())
        val isEmpty = withTimeout(20_000) {
            queue.run(3) { book ->
                max.accumulateAndGet(current.incrementAndGet(), ::maxOf)
                if (book.bookId.value == "B2") queue.add(books(8..9))
                delay(50)
                current.decrementAndGet()
                done.add(book.bookId.value)
                true
            }
        }
        assertTrue(isEmpty)
        assertEquals(3, max.get())
        assertEquals((1..9).map { "B$it" }.toSet(), done.toSet())
        assertEquals(emptyList(), manager.starts, "no second job while the first one is running")
        assertEquals(emptyList(), tasks.findDownloads())

        queue.add(books(1..1))
        assertEquals(listOf(true), manager.starts, "finished queue starts again")
    }

    @Test
    fun lostConnectionAndStoppedJobKeepBooksInTheQueue() = runBlocking {
        val queue = DownloadQueue(tasks).apply { initialize(TestDownloadManager()) }
        queue.add(books(1..5))

        val started = AtomicInteger()
        assertFalse(withTimeout(10_000) { queue.run(1) { started.incrementAndGet(); false } })
        assertEquals(1, started.get(), "no new downloads after connection was lost")
        assertEquals(5, tasks.findDownloads().size)

        // stopped by Android in the middle of a download
        val running = CompletableDeferred<Unit>()
        val job = CoroutineScope(Dispatchers.IO).launch { queue.run(3) { running.complete(Unit); awaitCancellation() } }
        withTimeout(10_000) { running.await() }
        withTimeout(10_000) { job.cancelAndJoin() }
        assertTrue(queue.entries.value.none { it.running })
        assertEquals(5, tasks.findDownloads().size)

        assertTrue(withTimeout(10_000) { queue.run(3) { true } })
        assertEquals(emptyList(), queue.ids())
    }

    @Test
    fun cancelStopsRunningAndRemovesWaitingBooks() = runBlocking {
        val queue = DownloadQueue(tasks).apply { initialize(TestDownloadManager()) }
        queue.add(books(1..4))
        val done = Collections.synchronizedList(mutableListOf<String>())
        val running = CompletableDeferred<Unit>()
        val job = CoroutineScope(Dispatchers.IO).async {
            queue.run(1) {
                if (it.bookId.value == "B1") {
                    running.complete(Unit)
                    awaitCancellation()
                }
                done.add(it.bookId.value)
                true
            }
        }
        withTimeout(10_000) {
            running.await()
            queue.cancel(listOf(KomgaBookId("B1"), KomgaBookId("B3")))
            assertTrue(job.await())
        }
        assertEquals(listOf("B2", "B4"), done.toList())
        assertEquals(emptyList(), tasks.findDownloads())
    }

    private val bookJson = """
        {"id":"B1","seriesId":"S1","seriesTitle":"S","libraryId":"L1","name":"b","url":"/b.cbz","number":1,
        "created":"2026-01-01T00:00:00Z","lastModified":"2026-01-01T00:00:00Z","fileLastModified":"2026-01-01T00:00:00Z",
        "sizeBytes":5,"size":"5 B","deleted":false,"fileHash":"","oneshot":false,"readProgress":null,
        "media":{"status":"READY","mediaType":"application/zip","pagesCount":1,"comment":"","mediaProfile":"DIVINA",
        "epubDivinaCompatible":false,"epubIsKepub":false},
        "metadata":{"title":"b","titleLock":false,"summary":"","summaryLock":false,"number":"1","numberLock":false,
        "numberSort":1.0,"numberSortLock":false,"releaseDate":null,"releaseDateLock":false,"authors":[],
        "authorsLock":false,"tags":[],"tagsLock":false,"isbn":"","isbnLock":false,"links":[],"linksLock":false,
        "created":"2026-01-01T00:00:00Z","lastModified":"2026-01-01T00:00:00Z"}}
    """.trimIndent()
}
