package snd.komelia.ui.settings.offline.downloads

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import snd.komelia.AppNotifications
import snd.komelia.formatDecimal
import snd.komelia.offline.book.model.DownloadedBook
import snd.komelia.offline.tasks.OfflineTaskEmitter
import snd.komga.client.book.KomgaBookId
import snd.komga.client.series.KomgaSeriesId

enum class DownloadsSort { TITLE, SIZE }

data class DownloadedSeries(
    val id: KomgaSeriesId,
    val title: String,
    val books: List<DownloadedBook>,
) {
    val sizeBytes = books.sumOf { it.sizeBytes }
}

class DownloadedBooksState(
    private val loadBooks: suspend () -> List<DownloadedBook>,
    /** emits when books on this device might have changed */
    private val changes: Flow<*>,
    /** 19+ libraries that are locked right now */
    private val hiddenLibraryIds: Flow<Set<String>>,
    private val taskEmitter: OfflineTaskEmitter,
    private val appNotifications: AppNotifications,
    private val coroutineScope: CoroutineScope,
) {
    // null until loaded
    private val allBooks = MutableStateFlow<List<DownloadedBook>?>(null)
    private val selectedIds = MutableStateFlow<Set<KomgaBookId>>(emptySet())
    val sort = MutableStateFlow(DownloadsSort.TITLE)

    val series: StateFlow<List<DownloadedSeries>?> = combine(allBooks, hiddenLibraryIds, sort) { books, hidden, sort ->
        books?.filter { it.libraryId.value !in hidden }?.groupedBySeries(sort)
    }.stateIn(coroutineScope, SharingStarted.Eagerly, null)

    /** only books that are on the screen: never a book that was deleted or locked after it was selected */
    val selection: StateFlow<List<DownloadedBook>> = combine(series, selectedIds) { series, ids ->
        series.orEmpty().flatMap { it.books }.filter { it.id in ids }
    }.stateIn(coroutineScope, SharingStarted.Eagerly, emptyList())

    fun initialize() {
        coroutineScope.launch {
            // subscribed before the first load, nothing is missed in between
            launch {
                changes.conflate().collect {
                    // many books can be deleted at once
                    delay(200)
                    reload()
                }
            }
            reload()
        }
    }

    private suspend fun reload() {
        appNotifications.runCatchingToNotifications { allBooks.value = loadBooks() }
    }

    fun onSortChange(sort: DownloadsSort) {
        this.sort.value = sort
    }

    fun onSelect(books: List<DownloadedBook>, selected: Boolean) {
        val ids = books.map { it.id }.toSet()
        selectedIds.value = if (selected) selectedIds.value + ids else selectedIds.value - ids
    }

    fun onSelectAll() {
        selectedIds.value = visibleBooks().map { it.id }.toSet()
    }

    fun onSelectRead() {
        selectedIds.value = visibleBooks().filter { it.isRead }.map { it.id }.toSet()
    }

    fun onClearSelection() {
        selectedIds.value = emptySet()
    }

    private fun visibleBooks() = series.value.orEmpty().flatMap { it.books }

    /** [books] are the ones that were shown in the confirmation */
    fun onDelete(books: List<DownloadedBook>) {
        onClearSelection()
        appNotifications.runCatchingToNotifications(coroutineScope) {
            val (seriesIds, bookIds) = planDeletion(loadBooks(), books.map { it.id }.toSet())
            seriesIds.forEach { taskEmitter.deleteSeries(it) }
            bookIds.forEach { taskEmitter.deleteBook(it) }
        }
    }
}

internal fun List<DownloadedBook>.groupedBySeries(sort: DownloadsSort): List<DownloadedSeries> {
    val series = groupBy { it.seriesId }.map { (id, books) -> DownloadedSeries(id, books.first().seriesTitle, books) }
    return when (sort) {
        DownloadsSort.TITLE -> series.sortedBy { it.title.lowercase() }
        DownloadsSort.SIZE -> series.sortedByDescending { it.sizeBytes }
    }
}

/** a series is deleted as a whole only if all of its books are selected, otherwise an empty series would be left */
internal fun planDeletion(
    downloaded: List<DownloadedBook>,
    selected: Set<KomgaBookId>,
): Pair<List<KomgaSeriesId>, List<KomgaBookId>> {
    val (whole, partial) = downloaded.groupBy { it.seriesId }.entries
        .partition { (_, books) -> books.all { it.id in selected } }
    return whole.map { it.key } to partial.flatMap { it.value }.map { it.id }.filter { it in selected }
}

internal fun formatFileSize(bytes: Long): String {
    val mib = bytes / 1024.0 / 1024.0
    return if (mib >= 1024) "${(mib / 1024).formatDecimal(2)} GiB" else "${mib.formatDecimal(1)} MiB"
}
