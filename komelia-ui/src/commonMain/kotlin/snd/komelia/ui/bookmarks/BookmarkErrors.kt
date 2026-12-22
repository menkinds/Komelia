package snd.komelia.ui.bookmarks

import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.Res
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.bookmarks_offline
import io.github.snd_r.komelia.ui.komelia_ui.generated.resources.bookmarks_unsupported
import org.jetbrains.compose.resources.getString
import snd.komelia.AppNotification
import snd.komelia.AppNotifications
import snd.komelia.bookmarks.BookmarksOfflineException
import snd.komelia.bookmarks.BookmarksUnsupportedException

suspend fun AppNotifications.addBookmarkError(exception: Throwable) {
    when (exception) {
        is BookmarksOfflineException -> add(AppNotification.Error(getString(Res.string.bookmarks_offline)))
        is BookmarksUnsupportedException -> add(AppNotification.Error(getString(Res.string.bookmarks_unsupported)))
        else -> addErrorNotification(exception)
    }
}
