package snd.komelia

import kotlinx.coroutines.flow.first
import kotlinx.io.IOException
import snd.komelia.db.TransactionTemplate
import snd.komelia.offline.server.model.OfflineMediaServer
import snd.komelia.offline.server.model.sameServerUrl
import snd.komelia.offline.server.repository.OfflineMediaServerRepository
import snd.komelia.offline.settings.OfflineSettingsRepository
import snd.komelia.offline.user.model.OfflineUser
import snd.komelia.offline.user.model.toOfflineUser
import snd.komelia.offline.user.repository.OfflineUserRepository
import snd.komga.client.user.KomgaUser

/** The locally saved server and user that are needed to enter offline mode without a connection. */
class OfflineLoginStore(
    private val serverRepository: OfflineMediaServerRepository,
    private val userRepository: OfflineUserRepository,
    private val settingsRepository: OfflineSettingsRepository,
    private val transactionTemplate: TransactionTemplate,
) {

    /** called after every successful online login, so that no download or manual switch is required */
    suspend fun remember(serverUrl: String, user: KomgaUser) {
        if (user.id == OfflineUser.ROOT) return
        transactionTemplate.execute {
            val server = findServer(serverUrl)
                // the same account under a new address: move the saved server so its downloads stay with it
                ?: userRepository.find(user.id)?.serverId?.let { serverRepository.find(it) }
                ?: OfflineMediaServer(url = serverUrl)
            // saved with the current spelling, the download code looks it up by the exact address
            val current = if (server.url == serverUrl) server else server.copy(url = serverUrl)
            serverRepository.save(current)

            userRepository.save(user.toOfflineUser(current.id))
        }
        settingsRepository.putUserId(user.id)
    }

    suspend fun hasUsers(): Boolean = userRepository.findAll().any { it.id != OfflineUser.ROOT }

    /**
     * The saved user to use offline for [serverUrl]: the one last logged in, or the one named [username].
     * Without a match on that server (address changed, saved by an older version) the last logged in
     * user of any server, or the only saved one, so that saved data never leaves the user stuck online.
     */
    suspend fun findCurrentUser(serverUrl: String, username: String): OfflineUser? {
        val users = userRepository.findAll().filter { it.id != OfflineUser.ROOT }
        if (users.isEmpty()) return null
        val lastUserId = settingsRepository.getUserId().first()
        val server = findServer(serverUrl)
        val serverUsers = if (server == null) emptyList() else users.filter { it.serverId == server.id }

        fun List<OfflineUser>.pick() = firstOrNull { it.id == lastUserId }
            ?: firstOrNull { username.isNotBlank() && it.email.equals(username.trim(), ignoreCase = true) }

        return serverUsers.pick()
            ?: serverUsers.singleOrNull()
            ?: users.pick()
            ?: users.singleOrNull()
    }

    suspend fun findUsers(serverUrl: String): List<OfflineUser> {
        val server = findServer(serverUrl) ?: return emptyList()
        return userRepository.findAllByServer(server.id)
    }

    private suspend fun findServer(serverUrl: String): OfflineMediaServer? {
        if (serverUrl.isBlank()) return null
        return serverRepository.findByUrl(serverUrl)
            ?: serverRepository.findAll().firstOrNull { sameServerUrl(it.url, serverUrl) }
    }
}

// a rejected certificate is a server problem that has to stay visible
private val certificateErrors = setOf(
    "SSLHandshakeException",
    "SSLPeerUnverifiedException",
    "CertificateException",
    "CertificateExpiredException",
    "CertificateNotYetValidException",
    "CertPathValidatorException",
)

// not IOExceptions, but the server could not be reached either (java.nio, ktor engines)
private val otherConnectionErrors = setOf(
    "UnresolvedAddressException",
    "UnknownHostException",
    "ConnectTimeoutException",
    "HttpRequestTimeoutException",
    "SocketTimeoutException",
)

private val unresolvedHostErrors = setOf("UnknownHostException", "UnresolvedAddressException")

/** the exception and its causes, as engines and clients wrap the original network error */
private fun Throwable.causes(): List<Throwable> {
    val result = mutableListOf<Throwable>()
    var current: Throwable? = this
    while (current != null && result.size < 10 && result.none { it === current }) {
        result.add(current)
        current = current.cause
    }
    return result
}

/**
 * true if the server could not be reached, also when the network error is wrapped by another exception.
 * Error responses (401, 403 and so on) are not connection errors, certificate errors are reported as they are.
 */
fun Throwable.isConnectionError(): Boolean {
    val causes = causes()
    if (causes.any { it is io.ktor.client.plugins.ResponseException }) return false
    if (causes.any { it::class.simpleName in certificateErrors }) return false
    return causes.any { it is IOException || it::class.simpleName in otherConnectionErrors }
}

/** true if the host name of the server could not be resolved (no network, airplane mode, DNS) */
fun Throwable.isUnresolvedHostError(): Boolean = causes().any { it::class.simpleName in unresolvedHostErrors }
