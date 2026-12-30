package snd.komelia

import android.app.Activity
import android.app.Application
import android.content.Context
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.NotificationManagerCompat.IMPORTANCE_LOW
import androidx.work.Configuration
import androidx.work.WorkManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import snd.komelia.offline.sync.downloadChannelId
import snd.komelia.ui.DependencyContainer
import snd.komelia.updates.AppVersion
import snd.komelia.updates.parseReleaseTag

val dependencies = MutableStateFlow<DependencyContainer?>(null)
internal val mainActivity = MutableStateFlow<Activity?>(null)
private val initMutex = Mutex()

/** called by the activity or by a download that Android continues without opening the app */
suspend fun initAppDependencies(context: Context): DependencyContainer = withContext(Dispatchers.Default) {
    initMutex.withLock {
        dependencies.value ?: AndroidAppModule(
            context = context.applicationContext,
            mainActivity = mainActivity
        ).initDependencies().also { dependencies.value = it }
    }
}

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        GlobalExceptionHandler.initialize(applicationContext)
        // update checks compare against the installed versionName, not the hardcoded upstream constant
        parseReleaseTag(packageManager.getPackageInfo(packageName, 0).versionName.orEmpty())
            ?.let { AppVersion.current = it }
        setupNotificationChannels()
        initWorkManager()
    }

    private fun setupNotificationChannels() {
        val notificationManager = NotificationManagerCompat.from(this)
        notificationManager.createNotificationChannelsCompat(
            listOf(
                NotificationChannelCompat
                    .Builder(downloadChannelId, IMPORTANCE_LOW)
                    .setName("downloads")
                    .setShowBadge(false)
                    .build()
            )
        )
    }

    private fun initWorkManager() {
        val config = Configuration.Builder()
            .setMinimumLoggingLevel(android.util.Log.DEBUG)
            .setWorkerFactory(MyWorkerFactory())
            .setWorkerCoroutineContext(Dispatchers.IO)
            .build()
        WorkManager.initialize(this, config)
    }
}