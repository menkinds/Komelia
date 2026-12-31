package snd.komelia.ui.settings

import snd.komelia.offline.book.model.DownloadedBook
import snd.komelia.ui.settings.offline.downloads.DownloadsSort
import snd.komelia.ui.settings.offline.downloads.groupedBySeries
import snd.komelia.ui.settings.offline.downloads.planDeletion
import snd.komga.client.book.KomgaBookId
import snd.komga.client.library.KomgaLibraryId
import snd.komga.client.series.KomgaSeriesId
import kotlin.test.Test
import kotlin.test.assertEquals

class DownloadedBooksTest {
    private fun book(id: String, series: String, size: Long = 1) = DownloadedBook(
        KomgaBookId(id), KomgaSeriesId(series), KomgaLibraryId("L"), id, "title $series", size, false, false
    )

    private val books = listOf(book("a1", "a"), book("a2", "a"), book("b1", "b", 10), book("b2", "b"))
    private fun ids(vararg ids: String) = ids.map { KomgaBookId(it) }

    @Test
    fun onlyFullySelectedSeriesIsDeletedAsAWhole() {
        assertEquals(
            listOf(KomgaSeriesId("a")) to ids("b2"),
            planDeletion(books, ids("a1", "a2", "b2").toSet())
        )
        // a book of the series was downloaded after the selection was made
        assertEquals(
            emptyList<KomgaSeriesId>() to ids("a1", "a2"),
            planDeletion(books + book("a3", "a"), ids("a1", "a2").toSet())
        )
        assertEquals(emptyList<KomgaSeriesId>() to emptyList(), planDeletion(books, emptySet()))
    }

    @Test
    fun seriesAreSortedByTitleOrSize() {
        assertEquals(listOf("a", "b"), books.groupedBySeries(DownloadsSort.TITLE).map { it.id.value })
        assertEquals(listOf("b", "a"), books.groupedBySeries(DownloadsSort.SIZE).map { it.id.value })
    }
}
