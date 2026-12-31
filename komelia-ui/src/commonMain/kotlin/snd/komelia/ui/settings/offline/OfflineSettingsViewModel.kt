package snd.komelia.ui.settings.offline

import cafe.adriel.voyager.core.model.ScreenModel
import cafe.adriel.voyager.core.model.screenModelScope
import cafe.adriel.voyager.navigator.Navigator
import snd.komelia.AppNotifications
import snd.komelia.KomgaAuthenticationState
import snd.komelia.offline.server.actions.MediaServerDeleteAction
import snd.komelia.offline.server.repository.OfflineMediaServerRepository
import snd.komelia.offline.settings.OfflineSettingsRepository
import snd.komelia.offline.sync.repository.LogJournalRepository
import snd.komelia.offline.user.actions.UserDeleteAction
import snd.komelia.offline.user.repository.OfflineUserRepository
import snd.komelia.ui.settings.offline.logs.OfflineLogsState
import snd.komelia.ui.settings.offline.users.OfflineUsersState

class OfflineSettingsViewModel(
    private val authState: KomgaAuthenticationState,
    private val appNotifications: AppNotifications,
    private val offlineSettingsRepository: OfflineSettingsRepository,
    private val userRepository: OfflineUserRepository,
    private val serverRepository: OfflineMediaServerRepository,
    private val logJournalRepository: LogJournalRepository,
    private val serverDeleteAction: MediaServerDeleteAction,
    private val userDeleteAction: UserDeleteAction,
) : ScreenModel {

    val usersState = OfflineUsersState(
        authState = authState,
        appNotifications = appNotifications,
        offlineSettingsRepository = offlineSettingsRepository,
        userRepository = userRepository,
        serverRepository = serverRepository,
        coroutineScope = screenModelScope,
        userDeleteAction = userDeleteAction,
        serverDeleteAction = serverDeleteAction
    )

    val logsState = OfflineLogsState(
        logJournalRepository = logJournalRepository,
        coroutineScope = screenModelScope,
    )

    suspend fun initialize(navigator: Navigator) {
        usersState.initialize(navigator)
        logsState.initialize()
    }
}