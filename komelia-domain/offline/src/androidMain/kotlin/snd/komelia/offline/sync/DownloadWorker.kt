package snd.komelia.offline.sync

import android.Manifest
import android.app.Notification
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.PermissionChecker
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import io.github.oshai.kotlinlogging.KotlinLogging
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import snd.komelia.offline.sync.model.DownloadEvent.BookDownloadCompleted
import snd.komelia.offline.sync.model.DownloadEvent.BookDownloadError
import snd.komelia.offline.sync.model.DownloadEvent.BookDownloadProgress
import snd.komelia.offline.tasks.model.TaskData
import snd.komga.client.book.KomgaBookId
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.roundToInt

// used by one worker per book in the older app versions
private const val bookIdDataKey = "bookId"
const val downloadChannelId = "downloads_channel"
private const val PROGRESS_NOTIFICATION_ID = 1

private val logger = KotlinLogging.logger { }

/**
 * Downloads all books in the [DownloadQueue].
 * Runs as a foreground service, so that Android doesn't stop it when the app is in background.
 */
class DownloadWorker(
    context: Context,
    workerParams: WorkerParameters,
    /** app may be not initialized yet if it was started by the system to continue downloads */
    private val getRunner: suspend () -> BookDownloadRunner?,
) : CoroutineWorker(context, workerParams) {
    private val lastProgressUpdate = AtomicLong(0)

    override suspend fun getForegroundInfo() = foregroundInfo(createProgressNotification().build())

    override suspend fun doWork(): Result {
        inputData.getString(bookIdDataKey)?.let {
            val queue = getRunner()?.queue ?: return Result.failure()
            queue.add(listOf(TaskData.DownloadBook(KomgaBookId(it))))
            return Result.success()
        }

        try {
            setForeground(getForegroundInfo())
        } catch (e: IllegalStateException) {
            // not allowed if the work was started again in background.
            // Continue without it, Android stops the worker after 10 minutes and schedules it again
            currentCoroutineContext().ensureActive()
            logger.warn(e) { "Can't download in foreground service" }
        }

        try {
            return runDownloads(getRunner() ?: return Result.failure())
        } finally {
            NotificationManagerCompat.from(applicationContext).cancel(PROGRESS_NOTIFICATION_ID)
        }
    }

    private suspend fun runDownloads(runner: BookDownloadRunner): Result {
        val isFinished = runner.run { event ->
            when (event) {
                is BookDownloadProgress -> updateProgress(event, runner.queue.entries.value.size)
                is BookDownloadCompleted -> {}
                is BookDownloadError -> showError(event)
            }
        }
        return if (isFinished) Result.success() else Result.retry()
    }

    private fun showError(event: BookDownloadError) {
        val notification = createBaseNotification()
            .setContentTitle(event.book?.metadata?.title ?: event.bookId.value)
            .setContentText(event.error.message ?: event.error::class.simpleName)
        // tag keeps it when the progress notification is removed
        applicationContext.notify(event.bookId.value, PROGRESS_NOTIFICATION_ID, notification.build())
    }

    private fun updateProgress(progress: BookDownloadProgress, booksLeft: Int) {
        // Android drops notification updates that are too frequent
        val now = SystemClock.elapsedRealtime()
        val last = lastProgressUpdate.get()
        if (now - last < 1000 || !lastProgressUpdate.compareAndSet(last, now)) return

        // can't use long for progress
        // normalize to int range 0..1000
        val total = if (progress.total == 0L) 0 else 1000
        val completed =
            if (progress.total == 0L || progress.completed == 0L) 0
            else ((progress.completed.toFloat() / progress.total) * 1000).roundToInt()

        val notification = createProgressNotification()
            .setContentTitle(progress.book.metadata.title)
            .setSubText(booksLeft.toString())
            .setProgress(total, completed, total == 0)
        applicationContext.notify(null, PROGRESS_NOTIFICATION_ID, notification.build())
    }

    private fun foregroundInfo(notification: Notification) = ForegroundInfo(
        PROGRESS_NOTIFICATION_ID,
        notification,
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0,
    )

    private fun Context.notify(tag: String?, id: Int, notification: Notification) {
        if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            PermissionChecker.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS,
            ) != PermissionChecker.PERMISSION_GRANTED
        ) {
            return
        }

        NotificationManagerCompat.from(this).notify(tag, id, notification)
    }

    private fun createProgressNotification() = createBaseNotification().setOngoing(true).setOnlyAlertOnce(true)

    private fun createBaseNotification(): NotificationCompat.Builder {
        return NotificationCompat.Builder(applicationContext, downloadChannelId)
            .setContentTitle("Downloading")
            .setSmallIcon(android.R.drawable.stat_sys_download)
    }
}
