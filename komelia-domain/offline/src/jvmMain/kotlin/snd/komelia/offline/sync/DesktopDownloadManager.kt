package snd.komelia.offline.sync

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.minutes

class DesktopDownloadManager(private val downloadRunner: BookDownloadRunner) : PlatformDownloadManager {
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private var job: Job? = null

    // only called by DownloadQueue under its lock
    override fun startDownloads(restart: Boolean) {
        if (!restart && job?.isActive == true) return
        job?.cancel()
        job = scope.launch { while (!downloadRunner.run()) delay(1.minutes) }
    }
}
