package snd.komelia.ui.settings.offline.downloads

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.core.model.rememberScreenModel
import cafe.adriel.voyager.core.screen.Screen
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.Res
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.downloads_tab_books
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.downloads_tab_queue
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.settings_navigation_downloads
import org.jetbrains.compose.resources.stringResource
import snd.komelia.ui.LocalOfflineMode
import snd.komelia.ui.LocalViewModelFactory
import snd.komelia.ui.platform.cursorForHand
import snd.komelia.ui.settings.SettingsScreenContainer

class DownloadsScreen : Screen {

    @Composable
    override fun Content() {
        val viewModelFactory = LocalViewModelFactory.current
        val vm = rememberScreenModel { viewModelFactory.getDownloadsViewModel() }

        val books = vm.booksState
        val queue = vm.queueState
        val queued = queue.queue.collectAsState().value

        SettingsScreenContainer(
            title = stringResource(Res.string.settings_navigation_downloads),
            scrollable = false
        ) {
            var selectedTab by rememberSaveable { mutableStateOf(0) }
            SecondaryTabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    modifier = Modifier.heightIn(min = 40.dp).cursorForHand(),
                ) { Text(stringResource(Res.string.downloads_tab_books)) }
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    modifier = Modifier.heightIn(min = 40.dp).cursorForHand(),
                ) {
                    val label = stringResource(Res.string.downloads_tab_queue)
                    Text(if (queued.isEmpty()) label else "$label (${queued.size})")
                }
            }

            if (selectedTab == 0) DownloadedBooksContent(
                series = books.series.collectAsState().value,
                selection = books.selection.collectAsState().value,
                sort = books.sort.collectAsState().value,
                isOffline = LocalOfflineMode.current.collectAsState().value,
                onSortChange = books::onSortChange,
                onSelect = books::onSelect,
                onSelectAll = books::onSelectAll,
                onSelectRead = books::onSelectRead,
                onClearSelection = books::onClearSelection,
                onDelete = books::onDelete,
                modifier = Modifier.weight(1f, false),
            )
            else Column(Modifier.weight(1f, false).verticalScroll(rememberScrollState()).padding(bottom = 10.dp)) {
                OfflineDownloadsContent(
                    storageLocation = queue.storageLocation.collectAsState().value,
                    onStorageLocationChange = queue::onStorageLocationChange,
                    onStorageLocationReset = queue::onStorageLocationReset,
                    downloads = queue.downloads.collectAsState().value,
                    queue = queued,
                    onCancelAll = queue::onCancelAll,
                    onDownloadCancel = queue::onDownloadCancel
                )
            }
        }
    }
}
