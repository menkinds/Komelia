package snd.komelia.ui.login

import io.github.vinceglb.filekit.PlatformFile
import io.ktor.client.*
import io.ktor.client.engine.mock.*
import io.ktor.client.request.*
import io.ktor.http.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import snd.komelia.AppNotification
import snd.komelia.AppNotifications
import snd.komelia.KomgaAuthenticationState
import snd.komelia.OfflineLoginStore
import snd.komelia.db.OfflineSettings
import snd.komelia.db.SettingsStateWrapper
import snd.komelia.db.TransactionTemplate
import snd.komelia.db.repository.OfflineSettingsRepositoryWrapper
import snd.komelia.komga.api.KomgaLibraryApi
import snd.komelia.komga.api.KomgaUserApi
import snd.komelia.offline.server.model.OfflineMediaServer
import snd.komelia.offline.server.model.OfflineMediaServerId
import snd.komelia.offline.server.repository.OfflineMediaServerRepository
import snd.komelia.offline.user.model.OfflineUser
import snd.komelia.offline.user.model.toOfflineUser
import snd.komelia.offline.user.repository.OfflineUserRepository
import snd.komelia.settings.CommonSettingsRepository
import snd.komelia.settings.SecretsRepository
import snd.komelia.ui.LoadState
import snd.komga.client.library.KomgaLibrary
import snd.komga.client.user.KomgaUser
import snd.komga.client.user.KomgaUserId
import java.lang.reflect.Proxy
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.nio.channels.UnresolvedAddressException
import javax.net.ssl.SSLHandshakeException
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

private const val URL = "https://komga.example"
private const val EMAIL = "user@example.com"

@OptIn(ExperimentalCoroutinesApi::class)
class LoginViewModelOfflineTest {
    private val user = KomgaUser(KomgaUserId("a"), EMAIL, emptySet(), true, emptySet(), emptySet(), emptySet(), null)

    private val servers = Servers()
    private val users = Users()
    private var savedOfflineSettings = OfflineSettings(downloadDirectory = PlatformFile("unused"))

    // a new instance is what a new app process sees: only the saved values
    private fun offlineSettings() = OfflineSettingsRepositoryWrapper(
        SettingsStateWrapper(savedOfflineSettings) { savedOfflineSettings = it }
    )

    private var offlineSettings = offlineSettings()

    private var serverError: Throwable? = null
    private val notifications = AppNotifications()
    private lateinit var authState: KomgaAuthenticationState

    @BeforeTest
    fun setUp() = Dispatchers.setMain(Dispatchers.Unconfined)

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun onlineLoginSavesOfflineDataWithoutSwitchingToOffline() = runBlocking<Unit> {
        val vm = startApp()

        assertIs<LoadState.Success<Unit>>(vm.state.value)
        assertEquals(listOf(URL), servers.findAll().map { it.url })
        assertEquals(listOf(user.id), users.findAll().map { it.id })
        assertEquals(user.id, savedOfflineSettings.userId)
        assertFalse(offlineSettings.getOfflineMode().first())
    }

    @Test
    fun networkFailureEntersOfflineModeAfterOnlyAnOnlineLogin() = runBlocking<Unit> {
        startApp()

        val errors = listOf(
            UnknownHostException("Unable to resolve host"),
            ConnectException(),
            SocketTimeoutException(),
            NoRouteToHostException(),
            java.io.IOException(),
        )
        for (error in errors) {
            serverError = error
            offlineSettings = offlineSettings()
            notifications.clear()

            val vm = startApp()

            assertIs<LoadState.Success<Unit>>(vm.state.value, "$error")
            assertTrue(offlineSettings.getOfflineMode().first())
            assertEquals(user.id, authState.authenticatedUser.value?.id)
            assertEquals(1, notifications.getNotifications().first().filterIsInstance<AppNotification.Normal>().size)
        }
    }

    @Test
    fun automaticOfflineModeIsNotKeptForTheNextStart() = runBlocking<Unit> {
        startApp()
        serverError = UnknownHostException()
        startApp()
        assertFalse(savedOfflineSettings.isOfflineModeEnabled)

        serverError = null
        offlineSettings = offlineSettings()
        val vm = startApp()

        assertIs<LoadState.Success<Unit>>(vm.state.value)
        assertFalse(offlineSettings.getOfflineMode().first())
    }

    @Test
    fun goingOnlineEndsAutomaticOfflineMode() = runBlocking<Unit> {
        startApp()
        serverError = UnknownHostException()
        startApp()

        offlineSettings.putOfflineMode(false)

        assertFalse(offlineSettings.getOfflineMode().first())
    }

    @Test
    fun authErrorStaysOnErrorScreen() = runBlocking<Unit> {
        startApp()
        for (status in listOf(HttpStatusCode.Unauthorized, HttpStatusCode.Forbidden)) {
            serverError = responseError(status)

            val vm = startApp()

            assertIs<LoadState.Error>(vm.state.value)
            assertFalse(offlineSettings.getOfflineMode().first())
        }
    }

    @Test
    fun otherErrorsKeepTheGoOfflineButton() = runBlocking<Unit> {
        startApp()
        for (error in listOf(responseError(HttpStatusCode.BadGateway), SSLHandshakeException("certificate"))) {
            serverError = error

            val vm = startApp()

            assertIs<LoadState.Error>(vm.state.value)
            assertTrue(vm.canGoOfflineAsCurrentUser.first())
            assertFalse(offlineSettings.getOfflineMode().first())
        }
    }

    @Test
    fun networkFailureWithoutOfflineDataStaysOnErrorScreen() = runBlocking<Unit> {
        serverError = UnknownHostException()

        val vm = startApp()

        assertIs<LoadState.Error>(vm.state.value)
        assertFalse(vm.canGoOfflineAsCurrentUser.first())
        assertFalse(offlineSettings.getOfflineMode().first())
    }

    @Test
    fun missingLanPermissionStillShowsTheErrorScreenForLocalServerFailures() = runBlocking<Unit> {
        startApp()
        serverError = ConnectException()

        val vm = startApp(hasLanPermission = false)

        assertIs<LoadState.Error>(vm.state.value)
    }

    // 2026-12-28 device report (v0.2.25): airplane mode after an online login and downloads still showed
    // "Login error: UnknownHostException" with only "Login with another account" and "Retry"

    @Test
    fun alreadyOfflineWhileTheServerApiIsStillActiveEntersOffline() = runBlocking<Unit> {
        startApp()
        serverError = UnknownHostException("Unable to resolve host")
        // automatic offline mode was switched on, but the login request still went to the server api
        offlineSettings.putSessionOfflineMode()

        val vm = startApp()

        assertIs<LoadState.Success<Unit>>(vm.state.value)
        assertEquals(user.id, authState.authenticatedUser.value?.id)
        assertFalse(savedOfflineSettings.isOfflineModeEnabled)
    }

    @Test
    fun wrappedNetworkErrorsEnterOfflineMode() = runBlocking<Unit> {
        startApp()
        val errors = listOf(
            RuntimeException(UnknownHostException("Unable to resolve host")),
            IllegalStateException("request failed", ConnectException()),
            UnresolvedAddressException(),
        )
        for (error in errors) {
            serverError = error
            offlineSettings = offlineSettings()

            val vm = startApp()

            assertIs<LoadState.Success<Unit>>(vm.state.value, "$error")
            assertTrue(offlineSettings.getOfflineMode().first())
        }
    }

    @Test
    fun wrappedUnknownHostWithoutLanPermissionEntersOfflineMode() = runBlocking<Unit> {
        startApp()
        serverError = RuntimeException(UnknownHostException("Unable to resolve host"))

        val vm = startApp(hasLanPermission = false)

        assertIs<LoadState.Success<Unit>>(vm.state.value)
    }

    @Test
    fun dataSavedByAnOlderDownloadWithAnotherSpellingEntersOfflineMode() = runBlocking<Unit> {
        // no online login with this version yet: only the download rows, address with a trailing slash
        val server = OfflineMediaServer(url = "$URL/")
        servers.save(server)
        users.save(user.toOfflineUser(server.id))
        serverError = UnknownHostException("Unable to resolve host")

        val vm = startApp()

        assertIs<LoadState.Success<Unit>>(vm.state.value)
        assertEquals(user.id, authState.authenticatedUser.value?.id)
    }

    @Test
    fun savedUsersWithoutACurrentOneStillOfferOfflineMode() = runBlocking<Unit> {
        for (id in listOf("x", "y")) {
            val server = OfflineMediaServer(url = "https://$id.example")
            servers.save(server)
            users.save(user.copy(id = KomgaUserId(id), email = "$id@example.com").toOfflineUser(server.id))
        }
        serverError = UnknownHostException("Unable to resolve host")

        val vm = startApp()

        assertIs<LoadState.Error>(vm.state.value)
        assertFalse(vm.canGoOfflineAsCurrentUser.first())
        // the error screen shows "Go offline" that opens the offline user list
        assertTrue(vm.offlineIsAvailable.value)
    }

    private fun AppNotifications.clear() = runBlocking<Unit> {
        getNotifications().first().toList().forEach { remove(it.id) }
    }

    private suspend fun startApp(hasLanPermission: Boolean = true): LoginViewModel {
        // not done with the proxy: it would wrap checked exceptions like UnknownHostException
        val unused = fake<KomgaUserApi> { method, _ -> error("unexpected $method") }
        val userApi = object : KomgaUserApi by unused {
            override suspend fun getMe(): KomgaUser {
                serverError?.let { throw it }
                return user
            }
        }
        val libraryApi = fake<KomgaLibraryApi> { _, _ -> emptyList<KomgaLibrary>() }
        authState = KomgaAuthenticationState(
            userApi = MutableStateFlow(userApi),
            libraryApi = MutableStateFlow(libraryApi),
            currentUserFlow = MutableStateFlow(null),
            serverUrl = MutableStateFlow(URL),
        )
        val vm = LoginViewModel(
            settingsRepository = fake<CommonSettingsRepository> { method, _ ->
                when (method) {
                    "getServerUrl" -> flowOf(URL)
                    "getCurrentUser" -> flowOf(EMAIL)
                    else -> error("unexpected $method")
                }
            },
            secretsRepository = Secrets(),
            komgaUserApi = flowOf(userApi),
            komgaLibraryApi = flowOf(libraryApi),
            komgaAuthState = authState,
            notifications = notifications,
            offlineLoginStore = OfflineLoginStore(servers, users, offlineSettings, object : TransactionTemplate {
                override suspend fun <T> execute(statement: suspend () -> T): T = statement()
            }),
            offlineSettingsRepository = offlineSettings,
            offlineLibraryApi = libraryApi,
        )
        vm.initialize(hasLanPermission)
        withTimeout(10_000) {
            vm.state.first { it is LoadState.Success || it is LoadState.Error }
        }
        return vm
    }

    // suspend functions return their value directly from the proxy, which is enough for non suspending fakes
    private inline fun <reified T> fake(crossinline handler: (method: String, args: Array<Any?>) -> Any?): T =
        Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, method, args ->
            handler(method.name.substringBefore('-'), args ?: emptyArray())
        } as T

    private suspend fun responseError(status: HttpStatusCode): Throwable {
        val client = HttpClient(MockEngine { respond("", status) }) { expectSuccess = true }
        return runCatching { client.get(URL) }.exceptionOrNull()!!
    }

    private class Secrets : SecretsRepository {
        override suspend fun getCookie(url: String) = "remember-me"
        override suspend fun setCookie(url: String, cookie: String) {}
        override suspend fun deleteCookie(url: String) {}
        override suspend fun getApiKey(url: String): String? = null
        override suspend fun setApiKey(url: String, apiKey: String) {}
        override suspend fun deleteApiKey(url: String) {}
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
}
