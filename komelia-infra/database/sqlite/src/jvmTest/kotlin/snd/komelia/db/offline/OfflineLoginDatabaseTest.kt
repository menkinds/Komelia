package snd.komelia.db.offline

import io.github.vinceglb.filekit.PlatformFile
import kotlinx.coroutines.runBlocking
import snd.komelia.OfflineLoginStore
import snd.komelia.db.ExposedTransactionTemplate
import snd.komelia.db.KomeliaDatabase
import snd.komelia.db.OfflineSettings
import snd.komelia.db.SettingsStateWrapper
import snd.komelia.db.repository.OfflineSettingsRepositoryWrapper
import snd.komelia.offline.server.actions.MediaServerSaveAction
import snd.komelia.offline.user.actions.UserKomgaImportAction
import snd.komga.client.user.KomgaUser
import snd.komga.client.user.KomgaUserId
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals

class OfflineLoginDatabaseTest {
    private val dir = Files.createTempDirectory("komelia-db-test").toFile()
    private val db = KomeliaDatabase(dir.absolutePath)
    private val servers = ExposedOfflineMediaServerRepository(db.offline)
    private val users = ExposedOfflineUserRepository(db.offline)
    private val tx = ExposedTransactionTemplate(db.offline)
    private val settingsRepo = ExposedOfflineSettingsRepository(db.offline)

    private fun settings() = runBlocking {
        OfflineSettingsRepositoryWrapper(
            SettingsStateWrapper(
                settings = settingsRepo.get() ?: OfflineSettings(downloadDirectory = PlatformFile(dir)),
                saveSettings = settingsRepo::save
            )
        )
    }

    private val user = KomgaUser(
        KomgaUserId("0ABC"), "me@example.com", setOf("ADMIN"), true, emptySet(), emptySet(), emptySet(), null
    )

    // the real repositories and transactions: online login, then downloads, then a new app process
    @Test
    fun loginThenDownloadThenColdStart() = runBlocking {
        val url = "https://k.example.com"
        OfflineLoginStore(servers, users, settings(), tx).remember(url, user)
        val server = MediaServerSaveAction(servers, tx).execute(url)
        UserKomgaImportAction(users, tx).execute(user, server.id)

        val store = OfflineLoginStore(servers, users, settings(), tx)
        assertEquals(user.id, store.findCurrentUser(url, "me@example.com")?.id)
        assertEquals(1, servers.findAll().size)
    }

    @Test
    fun downloadSavedWithAnotherSpellingIsFoundAndReused() = runBlocking {
        // an older version saved the server only on download, with a trailing slash
        val server = MediaServerSaveAction(servers, tx).execute("https://k.example.com/")
        UserKomgaImportAction(users, tx).execute(user, server.id)

        val store = OfflineLoginStore(servers, users, settings(), tx)
        assertEquals(user.id, store.findCurrentUser("https://k.example.com", "")?.id)

        store.remember("https://k.example.com", user)
        MediaServerSaveAction(servers, tx).execute("https://K.example.com")
        assertEquals(listOf(server.id), servers.findAll().map { it.id })
        assertEquals(user.id, OfflineLoginStore(servers, users, settings(), tx).findCurrentUser("https://k.example.com", "")?.id)
    }
}
