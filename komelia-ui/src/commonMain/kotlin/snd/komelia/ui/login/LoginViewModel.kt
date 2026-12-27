package snd.komelia.ui.login

import cafe.adriel.voyager.core.model.StateScreenModel
import cafe.adriel.voyager.core.model.screenModelScope
import io.github.oshai.kotlinlogging.KotlinLogging
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.Res
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.login_cancel_error
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.login_error
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.login_invalid_credentials
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.login_offline_auto_notice
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.login_unexpected_response
import io.ktor.client.call.*
import io.ktor.client.plugins.*
import io.ktor.http.HttpStatusCode.Companion.Unauthorized
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import snd.komelia.AppNotification
import snd.komelia.AppNotifications
import snd.komelia.KomgaAuthenticationState
import snd.komelia.OfflineLoginStore
import snd.komelia.isConnectionError
import snd.komelia.isUnresolvedHostError
import snd.komelia.komga.api.KomgaLibraryApi
import snd.komelia.komga.api.KomgaUserApi
import snd.komelia.offline.settings.OfflineSettingsRepository
import snd.komelia.offline.user.model.OfflineUser
import snd.komelia.settings.CommonSettingsRepository
import snd.komelia.settings.SecretsRepository
import snd.komelia.ui.LoadState
import snd.komelia.ui.LoadState.Uninitialized
import snd.komga.client.user.KomgaUser

private val logger = KotlinLogging.logger { }

class LoginViewModel(
    private val settingsRepository: CommonSettingsRepository,
    private val secretsRepository: SecretsRepository,
    private val komgaUserApi: Flow<KomgaUserApi>,
    private val komgaLibraryApi: Flow<KomgaLibraryApi>,
    private val komgaAuthState: KomgaAuthenticationState,
    private val notifications: AppNotifications,

    private val offlineLoginStore: OfflineLoginStore?,
    private val offlineSettingsRepository: OfflineSettingsRepository?,
    /** must hide the restricted library, see [snd.komelia.adult.RestrictedKomgaApi] */
    private val offlineLibraryApi: KomgaLibraryApi?,
) : StateScreenModel<LoadState<Unit>>(Uninitialized) {

    var url = MutableStateFlow("")
    var user = MutableStateFlow("")
    var password = MutableStateFlow("")
    var cfClientId = MutableStateFlow("")
    var cfClientSecret = MutableStateFlow("")
    var userLoginError = MutableStateFlow<String?>(null)
    var autoLoginError = MutableStateFlow<String?>(null)
    val offlineIsAvailable = MutableStateFlow(false)
    private val offlineUser = MutableStateFlow<OfflineUser?>(null)
    val canGoOfflineAsCurrentUser = offlineUser.map { it != null }

    private val hasLanPermission = MutableStateFlow(false)

    fun initialize(hasLanPermission: Boolean) {
        this.hasLanPermission.value = hasLanPermission

        if (state.value !is Uninitialized) return

        screenModelScope.launch {
            url.value = settingsRepository.getServerUrl().first()
            user.value = settingsRepository.getCurrentUser().first()
            secretsRepository.getCfAccessToken(url.value)?.let { (id, secret) ->
                cfClientId.value = id
                cfClientSecret.value = secret
            }
            val cookie = secretsRepository.getCookie(url.value)
            if (cookie == null) {
                user.value = ""
                url.value = ""
            }

            refreshOfflineAvailability()
            val isOffline = offlineSettingsRepository?.getOfflineMode()?.first() ?: false

            if (isOffline || cookie != null) {
                mutableState.value = LoadState.Loading
                tryAutologin()
            } else {
                mutableState.value = LoadState.Error(RuntimeException("Not logged in"))
            }
        }
    }

    fun retryAutoLogin() {
        screenModelScope.launch {
            mutableState.value = LoadState.Loading
            tryAutologin()
        }
    }

    fun cancel() {
        screenModelScope.coroutineContext.cancelChildren()
        screenModelScope.launch {
            val message = getString(Res.string.login_cancel_error)
            mutableState.value = LoadState.Error(RuntimeException(message))
            userLoginError.value = message
        }
    }

    fun loginWithCredentials() {
        screenModelScope.launch {
            userLoginError.value = null
            settingsRepository.putServerUrl(url.value)
            settingsRepository.putCurrentUser(user.value)
            secretsRepository.setCfAccessToken(url.value, cfClientId.value, cfClientSecret.value)
            tryUserLogin(user.value, password.value)
        }
    }

    fun offlineLogin() {
        notifications.runCatchingToNotifications(screenModelScope) {
            val user = offlineUser.value ?: return@runCatchingToNotifications

            checkNotNull(offlineSettingsRepository).putOfflineMode(true)
            enterOffline(user)
        }
    }

    private suspend fun enterOffline(user: OfflineUser) {
        checkNotNull(offlineSettingsRepository).putUserId(user.id)
        komgaAuthState.setStateValues(user.toKomgaUser(), checkNotNull(offlineLibraryApi).getLibraries())
        mutableState.value = LoadState.Success(Unit)
    }

    /**
     * Reads the saved offline data again from the database (not a value computed earlier): the "Go offline"
     * button and automatic offline mode depend on it, and it may have been saved after this screen was opened.
     */
    private suspend fun refreshOfflineAvailability(): OfflineUser? {
        val store = offlineLoginStore ?: return null
        return try {
            val found = store.findCurrentUser(
                serverUrl = settingsRepository.getServerUrl().first(),
                username = settingsRepository.getCurrentUser().first(),
            )
            offlineUser.value = found
            offlineIsAvailable.value = found != null || store.hasUsers()
            found
        } catch (e: Throwable) {
            currentCoroutineContext().ensureActive()
            logger.warn(e) { "Failed to read offline login data" }
            null
        }
    }

    /** enters offline mode for this app session if the server can't be reached and the user was saved before */
    private suspend fun tryAutoOffline(error: Throwable): Boolean {
        if (!error.isConnectionError()) return false
        // without LAN permission a local server fails the same way, the permission request has to be shown.
        // A host name that doesn't resolve is not caused by it
        if (!hasLanPermission.value && !error.isUnresolvedHostError()) return false
        val settings = offlineSettingsRepository ?: return false
        val offlineUser = refreshOfflineAvailability() ?: return false

        // already offline: the request went to the server api that was still active while the switch to the
        // offline api was being applied. Offline mode is entered directly, it doesn't need that api
        val wasOffline = settings.getOfflineMode().first()
        return notifications.runCatchingToNotifications {
            if (!wasOffline) settings.putSessionOfflineMode()
            try {
                enterOffline(offlineUser)
            } catch (e: Throwable) {
                if (!wasOffline) settings.putOfflineMode(false)
                throw e
            }
            if (!wasOffline) notifications.add(AppNotification.Normal(getString(Res.string.login_offline_auto_notice)))
            true
        }.getOrDefault(false)
    }

    private suspend fun tryAutologin() {
        try {
            tryLogin()
        } catch (e: Throwable) {
            currentCoroutineContext().ensureActive()
            if (tryAutoOffline(e)) return
            refreshOfflineAvailability()
            mutableState.value = LoadState.Error(e)
            autoLoginError.value = when (e) {
                is NoTransformationFoundException -> getString(Res.string.login_unexpected_response, url)
                is ClientRequestException -> {
                    if (e.response.status == Unauthorized) null
                    else getString(Res.string.login_error, "${e::class.simpleName} ${e.message}")
                }

                else -> getString(Res.string.login_error, "${e::class.simpleName} ${e.message}")
            }
        }
    }

    private suspend fun tryUserLogin(username: String?, password: String?) {
        try {
            tryLogin(username, password)
        } catch (e: Throwable) {
            currentCoroutineContext().ensureActive()
            mutableState.value = LoadState.Error(e)
            userLoginError.value = when (e) {
                is NoTransformationFoundException -> getString(Res.string.login_unexpected_response, url)
                is ClientRequestException -> {
                    if (e.response.status == Unauthorized) getString(Res.string.login_invalid_credentials)
                    else getString(Res.string.login_error, "${e::class.simpleName} ${e.message}")
                }

                else -> getString(Res.string.login_error, "${e::class.simpleName} ${e.message}")
            }
        }
    }

    private suspend fun tryLogin(
        username: String? = null,
        password: String? = null
    ) {
        val userApi = this.komgaUserApi.first()
        val libraryApi = this.komgaLibraryApi.first()
        val user =
            if (username != null && password != null) userApi.getMe(username, password, true)
            else userApi.getMe()

        val libraries = libraryApi.getLibraries()
        rememberForOffline(user)
        komgaAuthState.setStateValues(user, libraries)
        mutableState.value = LoadState.Success(Unit)
    }

    private suspend fun rememberForOffline(user: KomgaUser) {
        val store = offlineLoginStore ?: return
        if (offlineSettingsRepository?.getOfflineMode()?.first() != false) return
        try {
            store.remember(settingsRepository.getServerUrl().first(), user)
            offlineIsAvailable.value = true
        } catch (e: Throwable) {
            currentCoroutineContext().ensureActive()
            // the online login itself succeeded
            logger.warn(e) { "Failed to save offline login data" }
        }
    }
}
