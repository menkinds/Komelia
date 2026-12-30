package snd.komelia.ui.settings.offline.downloads

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.Res
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.settings_offline_mode_download_cancel_all
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.settings_offline_mode_download_canceled
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.settings_offline_mode_download_queue
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.settings_offline_mode_download_waiting
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.settings_offline_mode_download_complete
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.settings_offline_mode_storage_location
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.settings_offline_mode_storage_location_change
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.settings_offline_mode_storage_location_reset
import io.github.vinceglb.filekit.PlatformFile
import org.jetbrains.compose.resources.stringResource
import snd.komelia.formatDecimal
import snd.komelia.offline.sync.QueuedDownload
import snd.komelia.offline.sync.model.DownloadEvent
import snd.komelia.ui.dialogs.permissions.StoragePermissionRequestDialog
import snd.komga.client.book.KomgaBookId
import kotlin.coroutines.cancellation.CancellationException

@Composable
fun OfflineDownloadsContent(
    storageLocation: PlatformFile?,

    onStorageLocationChange: (PlatformFile) -> Unit,
    onStorageLocationReset: () -> Unit,
    downloads: Collection<DownloadEvent>,
    queue: List<QueuedDownload>,
    onCancelAll: () -> Unit,
    onDownloadCancel: (KomgaBookId) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (storageLocation != null) {
            Column {
                Text(stringResource(Res.string.settings_offline_mode_storage_location))
                Text(
                    rememberStorageLabel(storageLocation),
                    modifier = Modifier.padding(start = 10.dp),
                )
            }
        }

        var showDirectoryPickerDialog by remember { mutableStateOf(false) }
        if (showDirectoryPickerDialog) {
            StoragePermissionRequestDialog { directory ->
                if (directory != null) {
                    onStorageLocationChange(directory)
                }
                showDirectoryPickerDialog = false
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(onClick = { showDirectoryPickerDialog = true }) {
                Text(
                    stringResource(Res.string.settings_offline_mode_storage_location_change)
                )
            }
            Button(onClick = onStorageLocationReset) { Text(stringResource(Res.string.settings_offline_mode_storage_location_reset)) }
        }

        HorizontalDivider()
        if (queue.isNotEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(Res.string.settings_offline_mode_download_queue, queue.size),
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = onCancelAll) {
                    Text(stringResource(Res.string.settings_offline_mode_download_cancel_all))
                }
            }
        }

        val (running, waiting) = remember(queue) { queue.partition { it.running } }
        val events = remember(downloads) { downloads.associateBy { it.bookId } }
        for (book in running) {
            DownloadEntry {
                val event = events[book.bookId]
                if (event is DownloadEvent.BookDownloadProgress) DownloadProgress(event, onDownloadCancel)
                else QueuedBook(book, onDownloadCancel)
            }
        }
        // the column is not lazy
        for (book in waiting.take(MAX_WAITING_BOOKS)) {
            DownloadEntry { QueuedBook(book, onDownloadCancel) }
        }
        if (waiting.size > MAX_WAITING_BOOKS) Text("+${waiting.size - MAX_WAITING_BOOKS}")

        for (event in downloads) {
            when (event) {
                is DownloadEvent.BookDownloadProgress -> {}
                is DownloadEvent.BookDownloadCompleted -> DownloadEntry { DownloadCompleted(event) }
                is DownloadEvent.BookDownloadError -> DownloadEntry { DownloadError(event) }
            }
        }
    }
}

private const val MAX_WAITING_BOOKS = 50

@Composable
private fun DownloadEntry(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(5.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(5.dp)
            .fillMaxWidth()
    ) { content() }
}

@Composable
private fun QueuedBook(book: QueuedDownload, onCancel: (KomgaBookId) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text(book.title.ifBlank { book.bookId.value })
            if (book.running) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            else Text(
                stringResource(Res.string.settings_offline_mode_download_waiting),
                style = MaterialTheme.typography.labelMedium
            )
        }
        IconButton(onClick = { onCancel(book.bookId) }) { Icon(Icons.Default.Cancel, null) }
    }
}

@Composable
private fun DownloadProgress(
    event: DownloadEvent.BookDownloadProgress,
    onCancel: (KomgaBookId) -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        DownloadProgressIndicator(event)
        IconButton(onClick = { onCancel(event.book.id) }) { Icon(Icons.Default.Cancel, null) }
    }
}

@Composable
private fun RowScope.DownloadProgressIndicator(
    event: DownloadEvent.BookDownloadProgress,
) {
    Column(modifier = Modifier.weight(1f)) {
        Text(event.book.metadata.title)
        if (event.total == 0L) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        } else {
            LinearProgressIndicator(
                progress = { event.completed / event.total.toFloat() },
                modifier = Modifier.fillMaxWidth()
            )

            val totalMiB = remember(event.total) {
                (event.total.toFloat() / 1024 / 1024).formatDecimal(2)
            }
            val completedMiB = remember(event.completed) {
                (event.completed.toFloat() / 1024 / 1024).formatDecimal(2)
            }
            Text("${completedMiB}MiB / ${totalMiB}MiB")
        }
    }
}

@Composable
private fun DownloadCompleted(event: DownloadEvent.BookDownloadCompleted) {
    Column {
        Text(event.book.metadata.title)
        Text(stringResource(Res.string.settings_offline_mode_download_complete))
    }
}

@Composable
private fun DownloadError(event: DownloadEvent.BookDownloadError) {
    Column {
        Text(event.book?.metadata?.title ?: event.bookId.value)
        val errorMessage =
            if (event.error is CancellationException) stringResource(Res.string.settings_offline_mode_download_canceled)
            else "${event.error::class.simpleName}: ${event.error.message}"

        Text(errorMessage, color = MaterialTheme.colorScheme.error)
    }
}

@Composable
internal expect fun rememberStorageLabel(file: PlatformFile): String