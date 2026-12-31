package snd.komelia.ui.settings.offline.downloads

import cafe.adriel.voyager.core.model.ScreenModel
import cafe.adriel.voyager.core.model.screenModelScope
import coil3.PlatformContext
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.merge
import snd.komelia.AppNotifications
import snd.komelia.KomgaAuthenticationState
import snd.komelia.adult.AdultLockState
import snd.komelia.offline.book.repository.OfflineBookRepository
import snd.komelia.offline.settings.OfflineSettingsRepository
import snd.komelia.offline.sync.QueuedDownload
import snd.komelia.offline.sync.model.DownloadEvent
import snd.komelia.offline.tasks.OfflineTaskEmitter
import snd.komga.client.sse.KomgaEvent

class DownloadsViewModel(
    authState: KomgaAuthenticationState,
    appNotifications: AppNotifications,
    bookRepository: OfflineBookRepository,
    settingsRepository: OfflineSettingsRepository,
    adultLockState: AdultLockState,
    taskEmitter: OfflineTaskEmitter,
    offlineEvents: SharedFlow<KomgaEvent>,
    downloadEvents: SharedFlow<DownloadEvent>,
    downloadQueue: StateFlow<List<QueuedDownload>>,
    platformContext: PlatformContext,
) : ScreenModel {
    val booksState = DownloadedBooksState(
        loadBooks = {
            val userId = authState.authenticatedUser.value?.id ?: settingsRepository.getUserId().first()
            bookRepository.findAllDownloaded(userId)
        },
        changes = merge(offlineEvents, downloadEvents.filterIsInstance<DownloadEvent.BookDownloadCompleted>()),
        hiddenLibraryIds = adultLockState.hiddenLibraryIds,
        taskEmitter = taskEmitter,
        appNotifications = appNotifications,
        coroutineScope = screenModelScope,
    )

    val queueState = OfflineDownloadsState(
        downloadEvents = downloadEvents,
        allQueued = downloadQueue,
        hiddenLibraryIds = adultLockState.hiddenLibraryIds,
        taskEmitter = taskEmitter,
        settingsRepository = settingsRepository,
        platformContext = platformContext,
        coroutineScope = screenModelScope,
    )

    init {
        booksState.initialize()
    }
}
