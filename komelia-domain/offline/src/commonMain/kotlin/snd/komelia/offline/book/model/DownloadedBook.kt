package snd.komelia.offline.book.model

import snd.komga.client.book.KomgaBookId
import snd.komga.client.library.KomgaLibraryId
import snd.komga.client.series.KomgaSeriesId

/** a book stored on this device, for the list of downloads */
data class DownloadedBook(
    val id: KomgaBookId,
    val seriesId: KomgaSeriesId,
    val libraryId: KomgaLibraryId,
    val title: String,
    val seriesTitle: String,
    val sizeBytes: Long,
    val isRead: Boolean,
    /** deleted on the server, can't be downloaded again */
    val remoteUnavailable: Boolean,
)
