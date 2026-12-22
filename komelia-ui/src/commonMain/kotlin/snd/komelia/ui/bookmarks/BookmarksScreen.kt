package snd.komelia.ui.bookmarks

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.core.model.rememberScreenModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.Res
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.bookmarks_empty
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.bookmarks_load_failed
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.bookmarks_page
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.bookmarks_remove
import org.jetbrains.compose.resources.stringResource
import snd.komelia.bookmarks.PageBookmark
import snd.komelia.ui.BookSiblingsContext
import snd.komelia.ui.LoadState
import snd.komelia.ui.LocalReloadEvents
import snd.komelia.ui.LocalViewModelFactory
import snd.komelia.ui.ReloadableScreen
import snd.komelia.ui.common.components.LoadingMaxSizeIndicator
import snd.komelia.ui.common.images.BookThumbnail
import snd.komelia.ui.platform.AdultLockScreenTag
import snd.komelia.ui.platform.BackPressHandler
import snd.komelia.ui.platform.ScreenPullToRefreshBox
import snd.komelia.ui.platform.cursorForHand
import snd.komelia.ui.reader.ImageReaderScreen
import snd.komga.client.book.KomgaBookId
import snd.komga.client.library.KomgaLibraryId

class BookmarksScreen : ReloadableScreen {

    @Composable
    override fun Content() {
        val viewModelFactory = LocalViewModelFactory.current
        val vm = rememberScreenModel { viewModelFactory.getBookmarksViewModel() }
        val navigator = LocalNavigator.currentOrThrow
        val reloadEvents = LocalReloadEvents.current
        LaunchedEffect(Unit) {
            vm.reload()
            reloadEvents.collect { vm.reload() }
        }

        val bookmarks = vm.bookmarks.collectAsState().value
        val state = vm.state.collectAsState().value
        AdultLockScreenTag(bookmarks.map { KomgaLibraryId(it.libraryId) })

        ScreenPullToRefreshBox(screenState = vm.state, onRefresh = vm::reload) {
            when {
                bookmarks.isEmpty() && (state is LoadState.Loading || state is LoadState.Uninitialized) ->
                    LoadingMaxSizeIndicator()

                else -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(10.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    // an item of the list, so that pull to refresh still works
                    if (bookmarks.isEmpty()) item {
                        Box(Modifier.fillParentMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                stringResource(
                                    if (state is LoadState.Error) Res.string.bookmarks_load_failed
                                    else Res.string.bookmarks_empty
                                )
                            )
                        }
                    }
                    items(bookmarks, key = { "${it.bookId}.${it.page}" }) { bookmark ->
                        BookmarkRow(
                            bookmark = bookmark,
                            onClick = {
                                navigator.parent?.push(
                                    ImageReaderScreen(
                                        bookId = KomgaBookId(bookmark.bookId),
                                        bookSiblingsContext = BookSiblingsContext.Series,
                                        libraryIdHint = KomgaLibraryId(bookmark.libraryId),
                                        startPage = bookmark.page,
                                    )
                                )
                            },
                            onRemove = { vm.remove(bookmark) },
                        )
                    }
                }
            }
        }
        BackPressHandler { navigator.pop() }
    }
}

@Composable
private fun BookmarkRow(
    bookmark: PageBookmark,
    onClick: () -> Unit,
    onRemove: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(5.dp))
            .clickable(onClick = onClick)
            .cursorForHand(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        BookThumbnail(
            bookId = KomgaBookId(bookmark.bookId),
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(width = 70.dp, height = 100.dp).clip(RoundedCornerShape(5.dp))
        )
        Column(Modifier.weight(1f)) {
            Text(
                bookmark.seriesTitle,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                bookmark.bookTitle,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                stringResource(Res.string.bookmarks_page, bookmark.page),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.padding(top = 5.dp)
            )
        }
        IconButton(onClick = onRemove) {
            Icon(Icons.Default.Delete, stringResource(Res.string.bookmarks_remove))
        }
    }
}
