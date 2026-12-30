package snd.komelia.offline

import kotlinx.coroutines.flow.StateFlow
import snd.komelia.offline.mediacontainer.DivinaExtractor
import snd.komelia.offline.mediacontainer.EpubExtractor
import snd.komelia.offline.mediacontainer.divina.DivinaZipExtractor
import snd.komelia.offline.mediacontainer.divina.EpubZipExtractor
import snd.komelia.offline.mediacontainer.divina.ZipExtractor
import snd.komelia.offline.sync.BookDownloadRunner
import snd.komelia.offline.sync.DesktopDownloadManager
import snd.komelia.offline.sync.PlatformDownloadManager
import snd.komga.client.KomgaClientFactory
import snd.komga.client.user.KomgaUser

class DesktopOfflineModule(
    repositories: OfflineRepositories,
    onlineUser: StateFlow<KomgaUser?>,
    onlineServerUrl: StateFlow<String>,
    isOffline: StateFlow<Boolean>,
    komgaClientFactory: KomgaClientFactory,
) : OfflineModule(
    repositories = repositories,
    authenticatedUser = onlineUser,
    onlineServerUrl = onlineServerUrl,
    isOffline = isOffline,
    komgaClientFactory = komgaClientFactory,
) {
    private val zipExtractor = ZipExtractor()

    override fun createDivinaExtractors(): List<DivinaExtractor> {
        return listOf(DivinaZipExtractor(zipExtractor))
    }

    override fun createEpubExtractor(): EpubExtractor {
        return EpubZipExtractor(zipExtractor)
    }

    override fun createPlatformDownloadManager(downloadRunner: BookDownloadRunner): PlatformDownloadManager =
        DesktopDownloadManager(downloadRunner)
}
