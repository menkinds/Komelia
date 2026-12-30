package snd.komelia

import android.content.Context
import androidx.work.ListenableWorker
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import snd.komelia.offline.sync.DownloadWorker

class MyWorkerFactory : WorkerFactory() {

    override fun createWorker(
        appContext: Context,
        workerClassName: String,
        workerParameters: WorkerParameters
    ): ListenableWorker? {
        if (workerClassName != DownloadWorker::class.java.name) return null

        return DownloadWorker(
            context = appContext,
            workerParams = workerParameters,
            getRunner = { initAppDependencies(appContext).offlineDependencies?.downloadRunner },
        )
    }
}
