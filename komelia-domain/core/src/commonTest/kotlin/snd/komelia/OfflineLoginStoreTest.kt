package snd.komelia

import io.github.vinceglb.filekit.PlatformFile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import snd.komelia.db.TransactionTemplate
import snd.komelia.offline.server.model.OfflineMediaServer
import snd.komelia.offline.server.model.OfflineMediaServerId
import snd.komelia.offline.server.repository.OfflineMediaServerRepository
import snd.komelia.offline.settings.OfflineSettingsRepository
import snd.komelia.offline.user.model.OfflineUser
import snd.komelia.offline.user.repository.OfflineUserRepository
import snd.komga.client.user.KomgaUser
import snd.komga.client.user.KomgaUserId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

private const val URL = "https://komga.example"

class OfflineLoginStoreTest {
    private val servers = Servers()
    private val users = Users()
    private val settings = Settings()
    private val store = OfflineLoginStore(servers, users, settings, object : TransactionTemplate {
        override suspend fun <T> execute(statement: suspend () -> T): T = statement()
    })

    private fun user(id: String, email: String = "$id@example.com") =
        KomgaUser(KomgaUserId(id), email, emptySet(), true, emptySet(), emptySet(), emptySet(), null)

    @Test
    fun onlineLoginIsEnoughForOfflineLogin() = runTest {
        assertFalse(store.hasUsers())

        store.remember(URL, user("a"))

        assertTrue(store.hasUsers())
        assertEquals(KomgaUserId("a"), store.findCurrentUser(URL, "a@example.com")?.id)
        assertEquals(KomgaUserId("a"), settings.userId.value)
    }

    @Test
    fun repeatedLoginKeepsOneServerAndPicksTheLastUser() = runTest {
        store.remember(URL, user("a"))
        store.remember(URL, user("b"))

        assertEquals(1, servers.findAll().size)
        // a failed login as "a" may have changed the saved user name, the last successful one wins
        assertEquals(KomgaUserId("b"), store.findCurrentUser(URL, "a@example.com")?.id)
    }

    @Test
    fun userNameIsUsedWhenNoLoginWasRecorded() = runTest {
        store.remember(URL, user("a"))
        store.remember(URL, user("b"))
        settings.userId.value = OfflineUser.ROOT

        assertEquals(KomgaUserId("a"), store.findCurrentUser(URL, "A@Example.com")?.id)
        assertNull(store.findCurrentUser(URL, "someone@example.com"))
    }

    @Test
    fun otherServerAddressFallsBackToTheLastLoggedInUser() = runTest {
        store.remember(URL, user("a"))

        // the saved data must not leave the user stuck on the login screen when the address changed
        assertEquals(KomgaUserId("a"), store.findCurrentUser("https://other.example", "")?.id)
        assertTrue(store.findUsers("https://other.example").isEmpty())
    }

    @Test
    fun noSavedUserHasNoOfflineUser() = runTest {
        assertNull(store.findCurrentUser(URL, "a@example.com"))
        assertNull(store.findCurrentUser("", ""))
    }

    @Test
    fun savedAddressMatchesWithTrailingSlashLetterCaseAndDefaultPort() = runTest {
        store.remember("https://K.Example.com/", user("a"))

        for (url in listOf("https://k.example.com", "https://k.example.com/", " https://k.example.com:443 ")) {
            assertEquals(KomgaUserId("a"), store.findCurrentUser(url, "")?.id, url)
            assertEquals(1, store.findUsers(url).size, url)
        }

        // the same server is updated to the current spelling, not saved a second time
        store.remember("https://k.example.com", user("a"))
        assertEquals(listOf("https://k.example.com"), servers.findAll().map { it.url })
    }

    @Test
    fun dataSavedOnlyByABookDownloadIsFound() = runTest {
        // what an older version saved: a server and a user from the download, no last user id
        val server = OfflineMediaServer(url = "$URL/")
        servers.save(server)
        users.save(OfflineUser(KomgaUserId("a"), server.id, "a@example.com", emptySet(), true, emptySet(), emptySet(), emptySet(), null))

        assertEquals(KomgaUserId("a"), store.findCurrentUser(URL, "")?.id)
        assertEquals(KomgaUserId("a"), store.findCurrentUser("https://other.example", "someone")?.id)
    }

    @Test
    fun severalUsersWithoutAMatchAreNotGuessed() = runTest {
        store.remember(URL, user("a"))
        store.remember("https://other.example", user("b"))
        settings.userId.value = OfflineUser.ROOT

        assertNull(store.findCurrentUser("https://third.example", "someone@example.com"))
        assertTrue(store.hasUsers())
    }

    @Test
    fun newAddressOfTheSameAccountKeepsTheSavedServer() = runTest {
        store.remember("http://192.168.0.2:25600", user("a"))
        val serverId = servers.findAll().single().id

        store.remember(URL, user("a"))

        assertEquals(listOf(OfflineMediaServer(serverId, URL)), servers.findAll())
        assertEquals(serverId, users.get(KomgaUserId("a")).serverId)
    }

    @Test
    fun onlyUnreachableServerIsAConnectionError() {
        assertTrue(IOException("Unable to resolve host").isConnectionError())
        assertFalse(IllegalStateException("401").isConnectionError())
        assertTrue(IllegalStateException("wrapped", IOException("Unable to resolve host")).isConnectionError())
    }

    private class Servers : OfflineMediaServerRepository {
        private val data = LinkedHashMap<OfflineMediaServerId, OfflineMediaServer>()
        override suspend fun save(server: OfflineMediaServer) {
            data[server.id] = server
        }

        override suspend fun get(id: OfflineMediaServerId) = data.getValue(id)
        override suspend fun find(id: OfflineMediaServerId) = data[id]
        override suspend fun findAll() = data.values.toList()
        override suspend fun findByUrl(url: String) = data.values.firstOrNull { it.url == url }
        override suspend fun findByUserId(userId: KomgaUserId): OfflineMediaServer? = null
        override suspend fun delete(id: OfflineMediaServerId) {
            data.remove(id)
        }
    }

    private class Users : OfflineUserRepository {
        private val data = LinkedHashMap<KomgaUserId, OfflineUser>()
        override suspend fun save(user: OfflineUser) {
            data[user.id] = user
        }

        override suspend fun get(id: KomgaUserId) = data.getValue(id)
        override suspend fun find(id: KomgaUserId) = data[id]
        override suspend fun findAll() = data.values.toList()
        override suspend fun findAllByServer(serverId: OfflineMediaServerId) =
            data.values.filter { it.serverId == serverId }

        override suspend fun delete(id: KomgaUserId) {
            data.remove(id)
        }
    }

    private class Settings : OfflineSettingsRepository {
        val userId = MutableStateFlow(OfflineUser.ROOT)
        override fun getUserId(): Flow<KomgaUserId> = userId
        override suspend fun putUserId(userId: KomgaUserId) {
            this.userId.value = userId
        }

        override fun getOfflineMode(): Flow<Boolean> = error("unused")
        override suspend fun putOfflineMode(offline: Boolean) = error("unused")
        override suspend fun putSessionOfflineMode() = error("unused")
        override fun getReadProgressSyncDate(): Flow<Instant?> = error("unused")
        override suspend fun putReadProgressSyncDate(timestamp: Instant) = error("unused")
        override fun getDataSyncDate(): Flow<Instant?> = error("unused")
        override suspend fun putDataSyncDate(timestamp: Instant) = error("unused")
        override fun getDownloadDirectory(): Flow<PlatformFile> = error("unused")
        override suspend fun putDownloadDirectory(path: PlatformFile) = error("unused")
    }
}
