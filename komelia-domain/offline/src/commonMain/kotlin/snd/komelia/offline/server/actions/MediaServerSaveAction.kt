package snd.komelia.offline.server.actions

import snd.komelia.db.TransactionTemplate
import snd.komelia.offline.action.OfflineAction
import snd.komelia.offline.server.model.OfflineMediaServer
import snd.komelia.offline.server.model.sameServerUrl
import snd.komelia.offline.server.repository.OfflineMediaServerRepository

class MediaServerSaveAction(
    private val mediaServerRepository: OfflineMediaServerRepository,
    private val transactionTemplate: TransactionTemplate
) : OfflineAction {
    suspend fun execute(serverUrl: String): OfflineMediaServer {
        return transactionTemplate.execute {
            // the same server under a slightly different address (trailing slash, letter case) keeps its downloads
            val existing = mediaServerRepository.findByUrl(serverUrl)
                ?: mediaServerRepository.findAll().firstOrNull { sameServerUrl(it.url, serverUrl) }
            if (existing != null) return@execute existing

            val mediaServer = OfflineMediaServer(url = serverUrl)
            mediaServerRepository.save(mediaServer)
            return@execute mediaServer
        }
    }
}