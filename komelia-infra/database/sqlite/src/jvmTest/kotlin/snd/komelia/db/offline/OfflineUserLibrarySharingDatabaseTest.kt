package snd.komelia.db.offline

import io.github.vinceglb.filekit.PlatformFile
import kotlinx.coroutines.runBlocking
import org.flywaydb.core.Flyway
import org.sqlite.SQLiteConfig
import org.sqlite.SQLiteDataSource
import snd.komelia.OfflineLoginStore
import snd.komelia.db.ExposedTransactionTemplate
import snd.komelia.db.KomeliaDatabase
import snd.komelia.db.OfflineSettings
import snd.komelia.db.SettingsStateWrapper
import snd.komelia.db.migrations.OfflineMigrations
import snd.komelia.db.repository.OfflineSettingsRepositoryWrapper
import snd.komelia.offline.book.model.OfflineBook
import snd.komelia.offline.library.model.OfflineLibrary
import snd.komelia.offline.server.actions.MediaServerSaveAction
import snd.komelia.offline.series.model.OfflineSeries
import snd.komelia.offline.user.actions.UserKomgaImportAction
import snd.komga.client.book.KomgaBookId
import snd.komga.client.library.KomgaLibraryId
import snd.komga.client.library.ScanInterval
import snd.komga.client.library.SeriesCover
import snd.komga.client.series.KomgaSeriesId
import snd.komga.client.user.KomgaUser
import snd.komga.client.user.KomgaUserId
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Clock

/**
 * Real device v0.2.26: a user with sharedAllLibraries = false and several shared libraries failed every save with
 * SQLITE_CONSTRAINT_FOREIGNKEY on USER_LIBRARY_SHARING, because only downloaded libraries have a LIBRARY row.
 * Book downloads rolled back and no offline user was saved, so airplane mode could not go offline.
 */
class OfflineUserLibrarySharingDatabaseTest {
    private val dir = Files.createTempDirectory("komelia-db-sharing-test").toFile()
    private val url = "https://k.example.com"

    // 10 libraries shared by the server, only the first one ever gets a download
    private val sharedLibraries = (1..10).map { KomgaLibraryId("LIB$it") }.toSet()
    private val user = KomgaUser(
        KomgaUserId("0USER"), "me@example.com", setOf("USER"), false, sharedLibraries, emptySet(), emptySet(), null
    )

    private class Repos(dir: File) {
        val db = KomeliaDatabase(dir.absolutePath)
        val servers = ExposedOfflineMediaServerRepository(db.offline)
        val users = ExposedOfflineUserRepository(db.offline)
        val libraries = ExposedOfflineLibraryRepository(db.offline)
        val series = ExposedOfflineSeriesRepository(db.offline)
        val books = ExposedOfflineBookRepository(db.offline)
        val tx = ExposedTransactionTemplate(db.offline)
        private val settingsRepo = ExposedOfflineSettingsRepository(db.offline)
        private val downloadDir = dir

        fun loginStore() = runBlocking {
            OfflineLoginStore(
                servers, users,
                OfflineSettingsRepositoryWrapper(
                    SettingsStateWrapper(
                        settings = settingsRepo.get() ?: OfflineSettings(downloadDirectory = PlatformFile(downloadDir)),
                        saveSettings = settingsRepo::save
                    )
                ),
                tx
            )
        }
    }

    private fun library(id: KomgaLibraryId, serverId: snd.komelia.offline.server.model.OfflineMediaServerId) =
        OfflineLibrary(
            id = id, mediaServerId = serverId, name = "Manga", root = "/manga",
            importComicInfoBook = true, importComicInfoSeries = true, importComicInfoCollection = true,
            importComicInfoReadList = true, importComicInfoSeriesAppendVolume = true, importEpubBook = true,
            importEpubSeries = true, importMylarSeries = true, importLocalArtwork = true, importBarcodeIsbn = true,
            scanForceModifiedTime = false, scanInterval = ScanInterval.entries.first(), scanOnStartup = false,
            scanCbx = true, scanPdf = true, scanEpub = true, scanDirectoryExclusions = emptyList(),
            repairExtensions = false, convertToCbz = false, emptyTrashAfterScan = false,
            seriesCover = SeriesCover.entries.first(), hashFiles = true, hashPages = false, hashKoreader = false,
            analyzeDimensions = true, oneshotsDirectory = null, unavailable = false,
        )

    @Test
    fun loginDownloadAndColdStartWithLibrariesThatAreNotDownloaded() = runBlocking {
        val repos = Repos(dir)

        // 1. online login with 0 downloads saves the user and all 10 shared library ids
        repos.loginStore().remember(url, user)
        assertEquals(sharedLibraries, repos.users.get(user.id).sharedLibrariesIds)

        // 2. downloading a book from one of the 10 libraries, in the order of BookDownloadService
        val now = Clock.System.now()
        val server = MediaServerSaveAction(repos.servers, repos.tx).execute(url)
        repos.libraries.save(library(KomgaLibraryId("LIB1"), server.id))
        val series = OfflineSeries(KomgaSeriesId("S1"), KomgaLibraryId("LIB1"), "フールナイト", "/manga/s1", false, 1, false, now, now, now)
        repos.series.save(series)
        val offlineUser = UserKomgaImportAction(repos.users, repos.tx).execute(user, server.id)
        val bookFile = File(dir, "book.cbz").apply { writeText("pages") }
        repos.books.save(
            OfflineBook(
                id = KomgaBookId("B3"), seriesId = series.id, libraryId = series.libraryId, name = "第03巻", number = 3,
                deleted = false, fileHash = "", oneshot = false, url = "/manga/s1/b3.cbz", size = "5 B", sizeBytes = 5,
                created = now, lastModified = now, remoteFileLastModified = now, localFileLastModified = now,
                remoteUnavailable = false, fileDownloadPath = PlatformFile(bookFile),
            )
        )
        assertEquals(user.id, offlineUser.id)

        // 3. cold start in airplane mode: a new process finds the user and the downloaded book
        val cold = Repos(dir)
        val found = assertNotNull(cold.loginStore().findCurrentUser(url, ""))
        assertEquals(user.id, found.id)
        assertEquals(false, found.sharedAllLibraries)
        assertEquals(sharedLibraries, found.sharedLibrariesIds)
        val book = assertNotNull(cold.books.find(KomgaBookId("B3")))
        assertTrue(File(book.fileDownloadPath.toString()).exists())
        assertEquals(listOf(KomgaLibraryId("LIB1")), cold.libraries.findAll().map { it.id })

        // deleting the downloaded library is not blocked by the sharing rows either
        cold.books.delete(KomgaBookId("B3"))
        cold.series.delete(series.id)
        cold.libraries.delete(KomgaLibraryId("LIB1"))
        assertEquals(sharedLibraries, cold.users.get(user.id).sharedLibrariesIds)
    }

    @Test
    fun existingVersion1DatabaseIsUpgradedAndKeepsItsRows() = runBlocking {
        // the database of an installed v0.2.26: only V1 applied, with a user and a sharing row
        // (inserted without foreign key checks to keep the test short, V2 copies rows as they are)
        val config = SQLiteConfig().apply { enforceForeignKeys(false) }
        val v1 = SQLiteDataSource(config).apply { setUrl("jdbc:sqlite:${dir.absolutePath}/offline.sqlite") }
        val migrations = OfflineMigrations()
        Flyway(
            Flyway.configure().dataSource(v1).resourceProvider(migrations)
                .javaMigrationClassProvider(migrations).target("1")
        ).migrate()
        v1.connection.use { c ->
            c.createStatement().use { s ->
                s.execute("INSERT INTO USER (id, server_id, email, shared_all_libraries, age_restriction, age_restriction_allow_only) VALUES ('0OLD', NULL, 'old@example.com', 0, NULL, NULL)")
                s.execute("INSERT INTO USER_LIBRARY_SHARING (user_id, library_id) VALUES ('0OLD', 'LIB1')")
            }
        }
        val old = Repos(dir) // applies V2
        assertEquals(setOf(KomgaLibraryId("LIB1")), old.users.get(KomgaUserId("0OLD")).sharedLibrariesIds)
        old.users.save(old.users.get(KomgaUserId("0OLD")).copy(sharedLibrariesIds = sharedLibraries))

        val cold = Repos(dir)
        assertEquals(sharedLibraries, cold.users.get(KomgaUserId("0OLD")).sharedLibrariesIds)
        cold.loginStore().remember(url, user)
        assertEquals(sharedLibraries, cold.users.get(user.id).sharedLibrariesIds)
    }
}
