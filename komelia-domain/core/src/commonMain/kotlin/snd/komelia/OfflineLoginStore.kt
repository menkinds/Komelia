package snd.komelia

import kotlinx.coroutines.flow.first
import kotlinx.io.IOException
import snd.komelia.db.TransactionTemplate
import snd.komelia.offline.server.model.OfflineMediaServer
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
        transactionTemplate.execute {
            // the same account under a new address: move the saved server so its downloads stay with it
            val server = serverRepository.findByUrl(serverUrl)
                ?: userRepository.find(user.id)?.serverId
                    ?.let { serverRepository.find(it) }
                    ?.copy(url = serverUrl)
                    ?.also { serverRepository.save(it) }
                ?: OfflineMediaServer(url = serverUrl).also { serverRepository.save(it) }

            userRepository.save(user.toOfflineUser(server.id))
        }
        settingsRepository.putUserId(user.id)
    }

    suspend fun hasUsers(): Boolean = userRepository.findAll().any { it.id != OfflineUser.ROOT }

    /** saved user of [serverUrl] that is the one last logged in, or has the name [username] */
    suspend fun findCurrentUser(serverUrl: String, username: String): OfflineUser? {
        val users = findUsers(serverUrl)
        val lastUserId = settingsRepository.getUserId().first()
        return users.firstOrNull { it.id == lastUserId }
            ?: users.firstOrNull { it.email.equals(username, ignoreCase = true) }
    }

    suspend fun findUsers(serverUrl: String): List<OfflineUser> {
        val server = serverRepository.findByUrl(serverUrl) ?: return emptyList()
        return userRepository.findAllByServer(server.id)
    }
}

// a rejected certificate is a server problem that has to stay visible
private val certificateErrors = setOf("SSLHandshakeException", "SSLPeerUnverifiedException")

/** true if the server could not be reached. Error responses (401, 403 and so on) are not IO errors. */
fun Throwable.isConnectionError(): Boolean = this is IOException && this::class.simpleName !in certificateErrors
