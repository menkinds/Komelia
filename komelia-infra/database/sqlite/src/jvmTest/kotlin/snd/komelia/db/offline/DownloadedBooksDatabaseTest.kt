package snd.komelia.db.offline

import io.github.vinceglb.filekit.PlatformFile
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import snd.komelia.db.ExposedTransactionTemplate
import snd.komelia.db.KomeliaDatabase
import snd.komelia.offline.book.actions.BookDeleteAction
import snd.komelia.offline.book.actions.BookDeleteManyAction
import snd.komelia.offline.book.model.OfflineBook
import snd.komelia.offline.book.model.OfflineBookMetadata
import snd.komelia.offline.library.model.OfflineLibrary
import snd.komelia.offline.readprogress.OfflineReadProgress
import snd.komelia.offline.series.actions.SeriesDeleteAction
import snd.komelia.offline.series.model.OfflineSeries
import snd.komelia.offline.server.actions.MediaServerSaveAction
import snd.komelia.offline.sync.DownloadQueue
import snd.komelia.offline.tasks.OfflineTaskEmitter
import snd.komelia.offline.tasks.model.TaskData
import snd.komelia.offline.user.actions.UserKomgaImportAction
import snd.komga.client.book.KomgaBookId
import snd.komga.client.library.KomgaLibraryId
import snd.komga.client.library.ScanInterval
import snd.komga.client.library.SeriesCover
import snd.komga.client.series.KomgaSeriesId
import snd.komga.client.sse.KomgaEvent
import snd.komga.client.user.KomgaUser
import snd.komga.client.user.KomgaUserId
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.time.Clock

/** settings > downloads: the list of books on the device and what is left after they are deleted */
class DownloadedBooksDatabaseTest {
    private val dir = Files.createTempDirectory("komelia-db-downloads-test").toFile()
    private val db = KomeliaDatabase(dir.absolutePath)
    private val tx = ExposedTransactionTemplate(db.offline)
    private val books = ExposedOfflineBookRepository(db.offline)
    private val bookMetadata = ExposedOfflineBookMetadataRepository(db.offline)
    private val series = ExposedOfflineSeriesRepository(db.offline)
    private val progress = ExposedOfflineReadProgressRepository(db.offline)
    private val tasks = ExposedOfflineTasksRepository(db.offline)
    private val libraryId = KomgaLibraryId("L1")
    private val userId = KomgaUserId("U1")
    private val now = Clock.System.now()

    private fun user(id: KomgaUserId) =
        KomgaUser(id, "${id.value}@example.com", setOf("USER"), true, emptySet(), emptySet(), emptySet(), null)

    private suspend fun prepare() {
        val users = ExposedOfflineUserRepository(db.offline)
        val server = MediaServerSaveAction(ExposedOfflineMediaServerRepository(db.offline), tx).execute("https://k.example.com")
        listOf(userId, KomgaUserId("U2")).forEach { UserKomgaImportAction(users, tx).execute(user(it), server.id) }
        ExposedOfflineLibraryRepository(db.offline).save(
            OfflineLibrary(
                id = libraryId, mediaServerId = server.id, name = "Manga", root = "/manga",
                importComicInfoBook = true, importComicInfoSeries = true, importComicInfoCollection = true,
                importComicInfoReadList = true, importComicInfoSeriesAppendVolume = true, importEpubBook = true,
                importEpubSeries = true, importMylarSeries = true, importLocalArtwork = true, importBarcodeIsbn = true,
                scanForceModifiedTime = false, scanInterval = ScanInterval.entries.first(), scanOnStartup = false,
                scanCbx = true, scanPdf = true, scanEpub = true, scanDirectoryExclusions = emptyList(),
                repairExtensions = false, convertToCbz = false, emptyTrashAfterScan = false,
                seriesCover = SeriesCover.entries.first(), hashFiles = true, hashPages = false, hashKoreader = false,
                analyzeDimensions = true, oneshotsDirectory = null, unavailable = false,
            )
        )
        listOf("S1", "S2").forEach {
            series.save(OfflineSeries(KomgaSeriesId(it), libraryId, "series $it", "/$it", false, 2, false, now, now, now))
        }
        // saved in reverse, listed in reading order
        saveBook("S1", 2)
        saveBook("S1", 1)
        saveBook("S2", 1)
        progress.save(OfflineReadProgress(KomgaBookId("S1-1"), userId, 10, true))
        progress.save(OfflineReadProgress(KomgaBookId("S1-2"), userId, 3, false))
        // another user of this device
        progress.save(OfflineReadProgress(KomgaBookId("S1-1"), KomgaUserId("U2"), 1, false))
        progress.save(OfflineReadProgress(KomgaBookId("S2-1"), KomgaUserId("U2"), 10, true))
    }

    private suspend fun saveBook(seriesId: String, number: Int) {
        val id = KomgaBookId("$seriesId-$number")
        books.save(
            OfflineBook(
                id = id, seriesId = KomgaSeriesId(seriesId), libraryId = libraryId, name = "file $number",
                number = number, deleted = false, fileHash = "", oneshot = false, url = "/$id", size = "", created = now,
                sizeBytes = number * 100L, lastModified = now, remoteFileLastModified = now, localFileLastModified = now,
                remoteUnavailable = seriesId == "S2", fileDownloadPath = PlatformFile(File(dir, "${id.value}.cbz")),
            )
        )
        // S2 has no metadata row
        if (seriesId == "S1") bookMetadata.save(
            OfflineBookMetadata(
                bookId = id, title = "Volume $number", summary = "", number = "$number", numberSort = number.toFloat(),
                releaseDate = null, authors = emptyList(), tags = emptyList(), isbn = "", links = emptyList(),
                titleLock = false, summaryLock = false, numberLock = false, numberSortLock = false,
                releaseDateLock = false, authorsLock = false, tagsLock = false, isbnLock = false, linksLock = false,
                created = now, lastModified = now,
            )
        )
    }

    @Test
    fun listsEveryBookOnceWithReadStatusOfTheUser() = runBlocking {
        prepare()
        val all = books.findAllDownloaded(userId)
        assertEquals(3, all.size)

        val first = all.filter { it.seriesId.value == "S1" }
        assertEquals(listOf("Volume 1", "Volume 2"), first.map { it.title })
        assertEquals(listOf(true, false), first.map { it.isRead })
        assertEquals(listOf(100L, 200L), first.map { it.sizeBytes })
        assertEquals("series S1", first[0].seriesTitle)

        val second = all.single { it.seriesId.value == "S2" }
        assertEquals("file 1", second.title)
        assertEquals(false, second.isRead)
        assertEquals(true, second.remoteUnavailable)
    }

    @Test
    fun deletedBooksAndSeriesDisappearAndTheirFilesAreQueuedForDeletion() = runBlocking {
        prepare()
        val events = MutableSharedFlow<KomgaEvent>(extraBufferCapacity = 100)
        val emitter = OfflineTaskEmitter(tasks, MutableSharedFlow(extraBufferCapacity = 100), DownloadQueue(tasks))
        val thumbnails = ExposedOfflineThumbnailBookRepository(db.offline)
        val media = ExposedMediaRepository(db.offline)
        val isOffline = MutableStateFlow(false)

        BookDeleteAction(books, bookMetadata, thumbnails, media, progress, tx, events, emitter, isOffline)
            .execute(KomgaBookId("S1-1"))
        assertEquals(setOf("S1-2", "S2-1"), books.findAllDownloaded(userId).map { it.id.value }.toSet())

        SeriesDeleteAction(
            series, ExposedOfflineSeriesMetadataRepository(db.offline),
            ExposedOfflineThumbnailSeriesRepository(db.offline),
            ExposedOfflineBookMetadataAggregationRepository(db.offline), books,
            BookDeleteManyAction(books, bookMetadata, thumbnails, media, progress, tx, events, emitter),
            tx, events, isOffline
        ).execute(KomgaSeriesId("S2"))
        assertEquals(listOf("S1-2"), books.findAllDownloaded(userId).map { it.id.value })
        assertNull(series.find(KomgaSeriesId("S2")))

        val files = generateSequence { runBlocking { tasks.takeNew() } }.map { assertIs<TaskData.DeleteBookFiles>(it.task) }
        assertEquals(setOf("S1-1.cbz", "S2-1.cbz"), files.map { File(it.file.toString()).name }.toSet())
    }
}
