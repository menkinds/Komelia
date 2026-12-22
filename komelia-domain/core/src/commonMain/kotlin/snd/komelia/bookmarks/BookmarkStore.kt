package snd.komelia.bookmarks

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import snd.komelia.offline.user.model.OfflineUser

/** Bookmarks can only be changed while connected to the server */
class BookmarksOfflineException : RuntimeException("Bookmarks can't be changed offline")

data class BookmarkAccount(val serverUrl: String, val userId: String)

/**
 * Bookmarks of the current [account]. The server is the source of truth, the last loaded list is cached
 * on the device and is shown while offline or until the server answers.
 */
class BookmarkStore(
    private val api: BookmarkApi,
    private val readCache: suspend () -> String,
    private val writeCache: suspend (String) -> Unit,
    /** null = not logged in */
    private val account: () -> BookmarkAccount?,
    private val isOffline: () -> Boolean,
) {
    private val mutex = Mutex()
    private var loadedAccount: BookmarkAccount? = null
    private val mutableBookmarks = MutableStateFlow<List<PageBookmark>>(emptyList())

    /** newest first */
    val bookmarks: StateFlow<List<PageBookmark>> = mutableBookmarks.asStateFlow()

    /** Shows the cached list at once, then loads from the server unless offline. Throws if that fails. */
    suspend fun refresh() = mutex.withLock {
        val account = switchAccount() ?: return@withLock
        if (isOffline()) return@withLock
        update(account, api.getAll())
    }

    suspend fun add(bookmark: PageBookmark) = change { current ->
        api.add(bookmark)
        current.filterNot { it.isSamePage(bookmark) } + bookmark
    }

    suspend fun remove(bookmarks: List<PageBookmark>) = change { current ->
        api.remove(bookmarks)
        current.filterNot { saved -> bookmarks.any { it.isSamePage(saved) } }
    }

    private suspend fun change(block: suspend (List<PageBookmark>) -> List<PageBookmark>) = mutex.withLock {
        val account = switchAccount()
        if (account == null || isOffline()) throw BookmarksOfflineException()
        update(account, block(mutableBookmarks.value))
    }

    private suspend fun switchAccount(): BookmarkAccount? {
        val current = account()
        if (current != loadedAccount) {
            mutableBookmarks.value = current?.let { cachedFor(it) }.orEmpty()
            loadedAccount = current
        }
        return current
    }

    private suspend fun cachedFor(account: BookmarkAccount): List<PageBookmark> {
        val cache = runCatching { Json.decodeFromString<Cache>(readCache()) }.getOrNull() ?: return emptyList()
        // offline mode without a selected user shows the downloads of everyone
        val sameUser = cache.userId == account.userId || account.userId == OfflineUser.ROOT.value
        return if (sameUser && cache.serverUrl == account.serverUrl) cache.bookmarks else emptyList()
    }

    private suspend fun update(account: BookmarkAccount, bookmarks: List<PageBookmark>) {
        val sorted = bookmarks.sortedByDescending { it.createdAt }
        mutableBookmarks.value = sorted
        writeCache(Json.encodeToString(Cache(account.serverUrl, account.userId, sorted)))
    }

    private fun PageBookmark.isSamePage(other: PageBookmark) = bookId == other.bookId && page == other.page

    @Serializable
    private data class Cache(val serverUrl: String, val userId: String, val bookmarks: List<PageBookmark>)
}
