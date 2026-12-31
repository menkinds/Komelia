package snd.komelia.ui.settings.offline.downloads

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TriStateCheckbox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.Res
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.downloads_book_count
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.downloads_clear_selection
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.downloads_delete
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.downloads_delete_confirm
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.downloads_delete_confirm_offline
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.downloads_delete_confirm_title
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.downloads_delete_confirm_unavailable
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.downloads_empty
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.downloads_not_on_server
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.downloads_read
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.downloads_select_all
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.downloads_select_read
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.downloads_sort_size
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.downloads_sort_title
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.downloads_total
import org.jetbrains.compose.resources.stringResource
import snd.komelia.offline.book.model.DownloadedBook
import snd.komelia.ui.dialogs.ConfirmationDialog
import snd.komga.client.series.KomgaSeriesId

@Composable
fun DownloadedBooksContent(
    series: List<DownloadedSeries>?,
    selection: List<DownloadedBook>,
    sort: DownloadsSort,
    isOffline: Boolean,
    onSortChange: (DownloadsSort) -> Unit,
    onSelect: (List<DownloadedBook>, Boolean) -> Unit,
    onSelectAll: () -> Unit,
    onSelectRead: () -> Unit,
    onClearSelection: () -> Unit,
    onDelete: (List<DownloadedBook>) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (series == null) {
        LinearProgressIndicator(modifier.fillMaxWidth())
        return
    }
    if (series.isEmpty()) {
        Text(stringResource(Res.string.downloads_empty), modifier.padding(vertical = 20.dp))
        return
    }

    val selectedIds = remember(selection) { selection.mapTo(mutableSetOf()) { it.id } }
    var expanded by remember { mutableStateOf(emptySet<KomgaSeriesId>()) }

    Column(modifier) {
        LazyColumn(Modifier.weight(1f)) {
            item {
                Text(
                    stringResource(
                        Res.string.downloads_total,
                        series.sumOf { it.books.size },
                        formatFileSize(series.sumOf { it.sizeBytes })
                    ),
                    style = MaterialTheme.typography.titleMedium,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FilterChip(
                        selected = sort == DownloadsSort.TITLE,
                        onClick = { onSortChange(DownloadsSort.TITLE) },
                        label = { Text(stringResource(Res.string.downloads_sort_title)) }
                    )
                    FilterChip(
                        selected = sort == DownloadsSort.SIZE,
                        onClick = { onSortChange(DownloadsSort.SIZE) },
                        label = { Text(stringResource(Res.string.downloads_sort_size)) }
                    )
                    TextButton(onClick = onSelectAll) { Text(stringResource(Res.string.downloads_select_all)) }
                    TextButton(onClick = onSelectRead) { Text(stringResource(Res.string.downloads_select_read)) }
                }
            }

            series.forEach { entry ->
                val isExpanded = entry.id in expanded
                item(key = "series_${entry.id.value}") {
                    SeriesRow(
                        series = entry,
                        selectedCount = entry.books.count { it.id in selectedIds },
                        expanded = isExpanded,
                        onExpand = { expanded = if (isExpanded) expanded - entry.id else expanded + entry.id },
                        onSelect = { onSelect(entry.books, it) }
                    )
                }
                if (isExpanded) items(entry.books, key = { "book_${it.id.value}" }) { book ->
                    BookRow(book, book.id in selectedIds) { onSelect(listOf(book), it) }
                }
            }
        }

        if (selection.isNotEmpty()) {
            HorizontalDivider()
            SelectionBar(selection, isOffline, onClearSelection, onDelete)
        }
    }
}

@Composable
private fun SeriesRow(
    series: DownloadedSeries,
    selectedCount: Int,
    expanded: Boolean,
    onExpand: () -> Unit,
    onSelect: (Boolean) -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onExpand),
    ) {
        TriStateCheckbox(
            state = when (selectedCount) {
                0 -> ToggleableState.Off
                series.books.size -> ToggleableState.On
                else -> ToggleableState.Indeterminate
            },
            onClick = { onSelect(selectedCount != series.books.size) }
        )
        Column(Modifier.weight(1f)) {
            Text(series.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                stringResource(Res.string.downloads_book_count, series.books.size) +
                        " · " + formatFileSize(series.sizeBytes),
                style = MaterialTheme.typography.labelMedium
            )
        }
        Icon(if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore, null)
    }
}

@Composable
private fun BookRow(
    book: DownloadedBook,
    selected: Boolean,
    onSelect: (Boolean) -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().clickable { onSelect(!selected) }.padding(start = 24.dp),
    ) {
        Checkbox(checked = selected, onCheckedChange = onSelect)
        Column(Modifier.weight(1f)) {
            Text(book.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val details = listOfNotNull(
                formatFileSize(book.sizeBytes),
                if (book.isRead) stringResource(Res.string.downloads_read) else null,
                if (book.remoteUnavailable) stringResource(Res.string.downloads_not_on_server) else null,
            )
            Text(details.joinToString(" · "), style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun SelectionBar(
    selection: List<DownloadedBook>,
    isOffline: Boolean,
    onClearSelection: () -> Unit,
    onDelete: (List<DownloadedBook>) -> Unit,
) {
    // the books that are shown in the dialog, the selection can change while it is open
    var confirmDelete by remember { mutableStateOf<List<DownloadedBook>?>(null) }
    val size = formatFileSize(selection.sumOf { it.sizeBytes })
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 5.dp)) {
        Text(
            stringResource(Res.string.downloads_book_count, selection.size) + " · " + size,
            modifier = Modifier.weight(1f)
        )
        TextButton(onClick = onClearSelection) { Text(stringResource(Res.string.downloads_clear_selection)) }
        Button(
            onClick = { confirmDelete = selection },
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer,
            )
        ) {
            Icon(Icons.Default.Delete, null)
            Text(stringResource(Res.string.downloads_delete))
        }
    }

    confirmDelete?.let { books ->
        val unavailable = books.count { it.remoteUnavailable }
        val body = listOfNotNull(
            stringResource(Res.string.downloads_delete_confirm, books.size, formatFileSize(books.sumOf { it.sizeBytes })),
            if (unavailable > 0) stringResource(Res.string.downloads_delete_confirm_unavailable, unavailable) else null,
            if (isOffline) stringResource(Res.string.downloads_delete_confirm_offline) else null,
        ).joinToString("\n\n")
        ConfirmationDialog(
            title = stringResource(Res.string.downloads_delete_confirm_title),
            body = body,
            buttonConfirm = stringResource(Res.string.downloads_delete),
            buttonConfirmColor = MaterialTheme.colorScheme.errorContainer,
            onDialogConfirm = { onDelete(books) },
            onDialogDismiss = { confirmDelete = null }
        )
    }
}
