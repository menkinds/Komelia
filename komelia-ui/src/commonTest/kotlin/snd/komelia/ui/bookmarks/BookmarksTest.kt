package snd.komelia.ui.bookmarks

import snd.komelia.bookmarks.PageBookmark
import kotlin.test.Test
import kotlin.test.assertEquals

class BookmarksTest {
    private fun bookmark(library: String) = PageBookmark("B$library", 1, library, "Series", "Book", 0)

    @Test
    fun hiddenLibrariesAreLeftOut() {
        val all = listOf(bookmark("1"), bookmark("2"))
        assertEquals(listOf(bookmark("2")), all.visible(setOf("1")))
        assertEquals(all, all.visible(emptySet()))
    }

    @Test
    fun visiblePagesAreTheWholeSpread() {
        val spreads = listOf(listOf(1), listOf(2, 3))
        assertEquals(listOf(2, 3), visiblePages(3, spreads))
        assertEquals(listOf(1), visiblePages(1, spreads))
        // continuous mode or a spread map that is not built yet
        assertEquals(listOf(4), visiblePages(4, emptyList()))
    }
}
