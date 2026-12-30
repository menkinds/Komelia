package snd.komelia.offline.sync

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

private const val DOWNLOADS_WORK_NAME = "book_downloads"

/**
 *  recommended way to manage long-running download tasks
 *  should be able to execute and reschedule the work even if app is killed in background
 *  https://developer.android.com/reference/androidx/work/WorkManager
 *
 *  A single worker downloads the whole [DownloadQueue]. With one worker per book, waiting workers used up
 *  the 10 minutes that Android gives to background work before their download was started
 */
class AndroidDownloadManager(
    private val context: Context,
) : PlatformDownloadManager {

    override fun startDownloads(restart: Boolean) {
        val request = OneTimeWorkRequestBuilder<DownloadWorker>()
            // stopped when connection is lost and started again when it's back
            .setConstraints(Constraints(requiredNetworkType = NetworkType.CONNECTED))
            .setBackoffCriteria(BackoffPolicy.LINEAR, 1, TimeUnit.MINUTES)
            .build()

        WorkManager.getInstance(context).enqueueUniqueWork(
            DOWNLOADS_WORK_NAME,
            if (restart) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP,
            request
        )
    }
}
