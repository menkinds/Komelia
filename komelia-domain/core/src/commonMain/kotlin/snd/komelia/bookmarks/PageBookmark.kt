package snd.komelia.bookmarks

import kotlinx.serialization.Serializable
import snd.komelia.komga.api.model.KomeliaBook

/** A bookmarked page. Titles are stored too, so the list needs no request per book and works offline. */
@Serializable
data class PageBookmark(
    val bookId: String,
    val page: Int,
    val libraryId: String,
    val seriesTitle: String,
    val bookTitle: String,
    val createdAt: Long,
)

fun KomeliaBook.toPageBookmark(page: Int, createdAt: Long) = PageBookmark(
    bookId = id.value,
    page = page,
    libraryId = libraryId.value,
    seriesTitle = seriesTitle,
    bookTitle = metadata.title,
    createdAt = createdAt,
)
