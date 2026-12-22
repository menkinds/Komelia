package snd.komelia.bookmarks

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class BookmarkStoreTest {
    private val server = mutableListOf<PageBookmark>()
    private var cache = ""
    private var failing = false
    private var offline = false
    private var account: BookmarkAccount? = BookmarkAccount("http://nas", "user1")

    private val api = object : BookmarkApi {
        override suspend fun getAll(): List<PageBookmark> {
            check(!failing)
            return server.toList()
        }

        override suspend fun add(bookmark: PageBookmark) {
            check(!failing)
            server += bookmark
        }

        override suspend fun remove(bookmarks: List<PageBookmark>) {
            check(!failing)
            server -= bookmarks.toSet()
        }
    }

    private fun store() = BookmarkStore(api, { cache }, { cache = it }, { account }, { offline })
    private fun bookmark(page: Int, book: String = "B1") = PageBookmark(book, page, "L1", "Series", "Book", page.toLong())

    @Test
    fun severalPagesOfABookNewestFirst() = runTest {
        val store = store()
        store.add(bookmark(3))
        store.add(bookmark(9))
        store.add(bookmark(5))
        assertEquals(listOf(9, 5, 3), store.bookmarks.value.map { it.page })
        store.remove(listOf(bookmark(5)))
        assertEquals(listOf(9, 3), store.bookmarks.value.map { it.page })
        assertEquals(2, server.size)
    }

    @Test
    fun removesOnlyTheSamePageOfTheSameBook() = runTest {
        val store = store()
        store.add(bookmark(3))
        store.add(bookmark(3, book = "B2"))
        store.remove(listOf(bookmark(3)))
        assertEquals(listOf("B2"), store.bookmarks.value.map { it.bookId })
    }

    @Test
    fun failedChangeIsNotShown() = runTest {
        val store = store()
        store.add(bookmark(3))
        failing = true
        assertFailsWith<IllegalStateException> { store.add(bookmark(4)) }
        assertFailsWith<IllegalStateException> { store.remove(listOf(bookmark(3))) }
        assertEquals(listOf(3), store.bookmarks.value.map { it.page })
    }

    @Test
    fun offlineShowsCacheAndRejectsChanges() = runTest {
        store().add(bookmark(3))
        offline = true
        val store = store()
        store.refresh()
        assertEquals(listOf(3), store.bookmarks.value.map { it.page })
        assertFailsWith<BookmarksOfflineException> { store.add(bookmark(4)) }
        assertEquals(1, server.size)
    }

    @Test
    fun cacheIsShownWhenServerFails() = runTest {
        store().add(bookmark(3))
        failing = true
        val store = store()
        assertFailsWith<IllegalStateException> { store.refresh() }
        assertEquals(listOf(3), store.bookmarks.value.map { it.page })
    }

    @Test
    fun otherAccountDoesNotSeeCache() = runTest {
        val store = store()
        store.add(bookmark(3))
        offline = true
        account = BookmarkAccount("http://nas", "user2")
        store.refresh()
        assertEquals(emptyList(), store.bookmarks.value)
        account = null
        store.refresh()
        assertEquals(emptyList(), store.bookmarks.value)
    }

    @Test
    fun unreadableCacheIsIgnored() = runTest {
        cache = "not json"
        offline = true
        val store = store()
        store.refresh()
        assertEquals(emptyList(), store.bookmarks.value)
    }
}
