package snd.komelia.ui.bookmarks

import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.Res
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.bookmarks_add
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.bookmarks_remove
import org.jetbrains.compose.resources.stringResource
import snd.komelia.settings.model.ReaderType
import snd.komelia.ui.reader.image.ReaderState
import snd.komelia.ui.reader.image.paged.PagedReaderState

/** Bookmarks the current page. In a two page spread it is on if any of the visible pages is bookmarked. */
@Composable
fun ReaderBookmarkButton(readerState: ReaderState, pagedReaderState: PagedReaderState) {
    val book = readerState.booksState.collectAsState().value?.currentBook ?: return
    val currentPage = readerState.readProgressPage.collectAsState().value
    val spreads = pagedReaderState.pageSpreads.collectAsState().value
    val isPaged = readerState.readerType.collectAsState().value == ReaderType.PAGED
    val visiblePages = visiblePages(currentPage, if (isPaged) spreads.map { s -> s.map { it.pageNumber } } else emptyList())

    val saved = readerState.bookmarkStore.bookmarks.collectAsState().value
        .filter { it.bookId == book.id.value && it.page in visiblePages }
    IconButton(
        onClick = { readerState.onBookmarkToggle(book, currentPage, saved) },
        enabled = !readerState.bookmarkSaving.collectAsState().value,
        modifier = Modifier.size(46.dp)
    ) {
        if (saved.isEmpty()) Icon(Icons.Default.BookmarkBorder, stringResource(Res.string.bookmarks_add))
        else Icon(Icons.Default.Bookmark, stringResource(Res.string.bookmarks_remove))
    }
}

internal fun visiblePages(currentPage: Int, spreads: List<List<Int>>): List<Int> =
    spreads.firstOrNull { currentPage in it } ?: listOf(currentPage)
