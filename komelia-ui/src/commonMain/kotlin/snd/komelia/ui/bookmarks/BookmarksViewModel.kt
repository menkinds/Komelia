package snd.komelia.ui.bookmarks

import cafe.adriel.voyager.core.model.StateScreenModel
import cafe.adriel.voyager.core.model.screenModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import snd.komelia.AppNotifications
import snd.komelia.adult.AdultLockState
import snd.komelia.bookmarks.BookmarkStore
import snd.komelia.bookmarks.PageBookmark
import snd.komelia.ui.LoadState

class BookmarksViewModel(
    private val store: BookmarkStore,
    private val appNotifications: AppNotifications,
    lockState: AdultLockState,
) : StateScreenModel<LoadState<Unit>>(LoadState.Uninitialized) {

    /** without the libraries that are hidden right now */
    val bookmarks: StateFlow<List<PageBookmark>> =
        combine(store.bookmarks, lockState.hiddenLibraryIds) { bookmarks, hidden -> bookmarks.visible(hidden) }
            .stateIn(
                screenModelScope,
                SharingStarted.Eagerly,
                store.bookmarks.value.visible(lockState.currentHiddenLibraryIds())
            )

    fun reload() {
        screenModelScope.launch {
            mutableState.value = LoadState.Loading
            mutableState.value = try {
                store.refresh()
                LoadState.Success(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                appNotifications.addBookmarkError(e)
                LoadState.Error(e)
            }
        }
    }

    fun remove(bookmark: PageBookmark) {
        screenModelScope.launch {
            try {
                store.remove(listOf(bookmark))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                appNotifications.addBookmarkError(e)
            }
        }
    }
}

internal fun List<PageBookmark>.visible(hiddenLibraryIds: Set<String>) = filter { it.libraryId !in hiddenLibraryIds }
