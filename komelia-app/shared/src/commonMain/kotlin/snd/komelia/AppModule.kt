package snd.komelia

import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.memory.MemoryCache
import io.github.oshai.kotlinlogging.KotlinLogging
import io.ktor.client.*
import io.ktor.client.plugins.contentnegotiation.*
import io.ktor.http.*
import io.ktor.serialization.kotlinx.json.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.io.files.Path
import kotlinx.serialization.json.Json
import okio.Path.Companion.toPath
import snd.komelia.adult.AdultLockState
import snd.komelia.adult.RestrictedKomgaApi
import snd.komelia.api.RemoteActuatorApi
import snd.komelia.api.RemoteApi
import snd.komelia.api.RemoteBookApi
import snd.komelia.api.RemoteCollectionsApi
import snd.komelia.api.RemoteFileSystemApi
import snd.komelia.api.RemoteLibraryApi
import snd.komelia.api.RemoteReadListApi
import snd.komelia.api.RemoteReferentialApi
import snd.komelia.api.RemoteSeriesApi
import snd.komelia.api.RemoteSettingsApi
import snd.komelia.api.RemoteTaskApi
import snd.komelia.api.RemoteUserApi
import snd.komelia.bookmarks.BookmarkAccount
import snd.komelia.bookmarks.BookmarkStore
import snd.komelia.bookmarks.KomgaBookmarkApi
import snd.komelia.http.ApiKeyStore
import snd.komelia.http.RememberMePersistingCookieStore
import snd.komelia.image.BookImageLoader
import snd.komelia.image.KomeliaImageDecoder
import snd.komelia.image.KomeliaUpscaler
import snd.komelia.image.ReaderImageFactory
import snd.komelia.image.coil.CoilAwareDecoder
import snd.komelia.image.coil.CoilDecoder
import snd.komelia.image.coil.FileMapper
import snd.komelia.image.coil.KomeliaFetcherFactory
import snd.komelia.image.processing.ColorCorrectionStep
import snd.komelia.image.processing.CropBordersStep
import snd.komelia.image.processing.ImageProcessingPipeline
import snd.komelia.komga.api.KomgaApi
import snd.komelia.komga.api.KomgaBookApi
import snd.komelia.offline.OfflineDependencies
import snd.komelia.offline.OfflineModule
import snd.komelia.offline.OfflineRepositories
import snd.komelia.offline.sync.model.OfflineLogEntry
import snd.komelia.offline.user.model.OfflineUser
import snd.komelia.onnxruntime.OnnxRuntime
import snd.komelia.settings.ImageReaderSettingsRepository
import snd.komelia.ui.DependencyContainer
import snd.komelia.updates.AppUpdater
import snd.komelia.updates.OnnxModelDownloader
import snd.komelia.updates.OnnxRuntimeInstaller
import snd.komelia.updates.UpdateClient
import snd.komga.client.KomgaClientFactory
import snd.komga.client.sse.KomgaEvent
import snd.komga.client.user.KomgaUser
import kotlin.time.measureTimedValue

private val logger = KotlinLogging.logger { }

abstract class AppModule {
    protected val initScope = CoroutineScope(Dispatchers.Default + SupervisorJob())
    protected val appNotifications = AppNotifications()

    suspend fun initDependencies(): DependencyContainer {
        beforeInit()
        val appRepositories = createAppRepositories()
        val offlineRepositories = createOfflineRepositories()
        val ktor = createKtorClient()
        val ktorWithoutCache = createKtorClientWithoutCache()

        val updateClient = UpdateClient(
            ktor = ktor.config {
                install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
            },
            ktorWithoutCache = ktorWithoutCache.config {
                install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
            }
        )

        val baseUrl = appRepositories.settingsRepository.getServerUrl().stateIn(initScope)

        val cookiesStorage = RememberMePersistingCookieStore(
            baseUrl.map { Url(it) }.stateIn(initScope),
            appRepositories.secretsRepository
        )
        cookiesStorage.loadRememberMeCookie()
        val apiKeyStore = ApiKeyStore(
            baseUrl.map { Url(it) }.stateIn(initScope),
            appRepositories.secretsRepository
        )
        apiKeyStore.loadStoredApiKey()

        val komgaClientFactory = KomgaClientFactory.Builder()
            .ktor(ktor)
            .baseUrl { baseUrl.value }
            .cookieStorage(cookiesStorage)
            .apiKey { apiKeyStore.apiKey }
            .build()

        val komgaClientFactoryNoCache = KomgaClientFactory.Builder()
            .ktor(ktorWithoutCache)
            .baseUrl { baseUrl.value }
            .cookieStorage(cookiesStorage)
            .apiKey { apiKeyStore.apiKey }
            .build()

        val imageDecoder = createImageDecoder()

        val isOffline = offlineRepositories?.offlineSettingsRepository?.getOfflineMode()?.stateIn(initScope)
            ?: MutableStateFlow(false)
        val currentUserFlow = MutableStateFlow<KomgaUser?>(null)
        val currentServerUrl = appRepositories.settingsRepository.getServerUrl().stateIn(initScope)

        val androidContext = createCoilContext()
        val offlineModule: OfflineDependencies? = offlineRepositories?.let {
            createOfflineModule(
                repositories = offlineRepositories,
                komgaClientFactory = komgaClientFactory,
                onlineUser = currentUserFlow
                    .combine(isOffline) { user, isOffline -> if (isOffline) null else user }
                    .stateIn(initScope),
                onlineServerUrl = appRepositories.settingsRepository.getServerUrl().stateIn(initScope),
                isOffline = isOffline,
            )?.initDependencies()
        }

        val adultLockState = AdultLockState(
            appRepositories.settingsRepository.getRestrictedLibraryIds().stateIn(initScope)
        )

        val komgaApi = isOffline.map { offline ->
            val api: KomgaApi =
                if (offline && offlineModule != null) offlineModule.komgaApi
                else createRemoteApi(
                    komgaClientFactory = komgaClientFactory,
                    offlineRepositories = offlineRepositories,
                    offlineEvents = offlineModule?.komgaEvents,
                )
            RestrictedKomgaApi(api, adultLockState) as KomgaApi
        }.stateIn(initScope)

        val komgaNoRemoteCacheApi = isOffline.map { offline ->
            if (offline && offlineModule != null) offlineModule.komgaApi
            else createRemoteApi(
                komgaClientFactory = komgaClientFactoryNoCache,
                offlineRepositories = offlineRepositories,
                offlineEvents = offlineModule?.komgaEvents,
            )
        }.stateIn(initScope)

        val komgaSharedState = KomgaAuthenticationState(
            userApi = komgaApi.map { it.userApi }.stateIn(initScope),
            libraryApi = komgaApi.map { it.libraryApi }.stateIn(initScope),
            currentUserFlow = currentUserFlow,
            serverUrl = currentServerUrl
        )
        initScope.launch {
            // lock or setting change: library list has to be fetched again
            adultLockState.hiddenLibraryIds.drop(1).collect { komgaSharedState.reloadLibraries() }
        }
        offlineRepositories?.let { repositories ->
            val offlineLoginStore = OfflineLoginStore(
                serverRepository = repositories.mediaServerRepository,
                userRepository = repositories.userRepository,
                settingsRepository = repositories.offlineSettingsRepository,
                transactionTemplate = repositories.transactionTemplate,
            )
            initScope.launch {
                // every online login saves what offline mode needs, also the ones that don't go through the login
                // screen (session restored after Android stopped the app). Offline mode is set before an offline
                // user is set, it is read from the repository and not from the stateIn copy that may lag behind
                currentUserFlow.collect { user ->
                    if (user == null || user.id == OfflineUser.ROOT) return@collect
                    if (repositories.offlineSettingsRepository.getOfflineMode().first()) return@collect
                    try {
                        offlineLoginStore.remember(appRepositories.settingsRepository.getServerUrl().first(), user)
                    } catch (e: Exception) {
                        currentCoroutineContext().ensureActive()
                        logger.warn(e) { "Failed to save offline login data" }
                        // shown in Settings > Offline > Logs, without it a failed save is only visible as a
                        // missing offline login in airplane mode
                        runCatching {
                            repositories.logJournalRepository.save(
                                OfflineLogEntry(
                                    message = "Saving offline login failed (${user.email})\n$e",
                                    type = OfflineLogEntry.Type.ERROR,
                                )
                            )
                        }
                    }
                }
            }
        }


        val bookmarkStore = BookmarkStore(
            api = KomgaBookmarkApi(komgaClientFactoryNoCache.ktor()),
            readCache = { appRepositories.settingsRepository.getBookmarksCache().first() },
            writeCache = appRepositories.settingsRepository::putBookmarksCache,
            account = { currentUserFlow.value?.let { BookmarkAccount(currentServerUrl.value, it.id.value) } },
            isOffline = { isOffline.value },
        )
        initScope.launch {
            // errors are reported when the bookmarks are opened or changed
            combine(currentUserFlow.map { it?.id }, currentServerUrl, isOffline) { user, url, offline ->
                Triple(user, url, offline)
            }.distinctUntilChanged().collect { runCatching { bookmarkStore.refresh() } }
        }

        val colorCorrectionStep = ColorCorrectionStep(appRepositories.bookColorCorrectionRepository)
        val imagePipeline = createImagePipeline(
            cropBorders = appRepositories.imageReaderSettingsRepository.getCropBorders().stateIn(initScope),
            colorCorrectionStep = colorCorrectionStep
        )
        val onnxRuntimeInstaller = createOnnxRuntimeInstaller(updateClient)
        val onnxModelDownloader = createOnnxModelDownloader(updateClient)
        val onnxRuntime = createOnnxRuntime()

        val upscaler = if (onnxRuntime != null && onnxModelDownloader != null) {
            createUpscaler(
                onnxRuntime,
                onnxModelDownloader,
                appRepositories.imageReaderSettingsRepository
            )
        } else null

        val coil = createCoil(
            komgaApi = komgaApi,
            context = androidContext,
            decoder = imageDecoder,
        )

        val komgaEvents = ManagedKomgaEvents(
            komgaApi = komgaApi,
            memoryCache = coil.memoryCache,
            diskCache = coil.diskCache,
            libraryApi = komgaApi.map { it.libraryApi },
            komgaSharedState = komgaSharedState
        )

        val readerImageFactory = createReaderImageFactory(
            imageDecoder = imageDecoder,
            pipeline = imagePipeline,
            settings = appRepositories.imageReaderSettingsRepository,
            onnxRuntimeUpscaler = upscaler,
        )

        val dependencies = DependencyContainer(
            appRepositories = appRepositories,
            apiKeyStore = apiKeyStore,

            komgaApi = komgaApi,
            isOffline = isOffline,
            appNotifications = appNotifications,
            komgaSharedState = komgaSharedState,
            komgaEvents = komgaEvents,
            appUpdater = createAppUpdater(updateClient),

            coilContext = androidContext,
            coilImageLoader = coil,
            imageDecoder = imageDecoder,
            bookImageLoader = createReaderImageLoader(
                bookApi = komgaNoRemoteCacheApi.map { it.bookApi }.stateIn(initScope),
                imageFactory = readerImageFactory,
                imageDecoder = createImageDecoder()
            ),
            readerImageFactory = readerImageFactory,
            windowState = createWindowState(),
            colorCorrectionStep = colorCorrectionStep,
            onnxRuntimeInstaller = onnxRuntimeInstaller,
            onnxModelDownloader = onnxModelDownloader,
            onnxRuntime = onnxRuntime,
            upscaler = upscaler,
            offlineDependencies = offlineModule,
            adultLockState = adultLockState,
            bookmarkStore = bookmarkStore,
        )
        afterInit(dependencies)
        return dependencies
    }

    protected open suspend fun beforeInit() = Unit
    protected open suspend fun afterInit(dependencies: DependencyContainer) = Unit

    protected fun createRemoteApi(
        komgaClientFactory: KomgaClientFactory,
        offlineRepositories: OfflineRepositories?,
        offlineEvents: SharedFlow<KomgaEvent>?,
    ) = RemoteApi(
        actuatorApi = RemoteActuatorApi(komgaClientFactory.actuatorClient()),
        bookApi = RemoteBookApi(
            bookClient = komgaClientFactory.bookClient(),
            offlineBookRepository = offlineRepositories?.bookRepository
        ),
        collectionsApi = RemoteCollectionsApi(komgaClientFactory.collectionClient()),
        fileSystemApi = RemoteFileSystemApi(komgaClientFactory.fileSystemClient()),
        libraryApi = RemoteLibraryApi(komgaClientFactory.libraryClient()),
        readListApi = RemoteReadListApi(
            readListClient = komgaClientFactory.readListClient(),
            offlineBookRepository = offlineRepositories?.bookRepository
        ),
        referentialApi = RemoteReferentialApi(komgaClientFactory.referentialClient()),
        seriesApi = RemoteSeriesApi(komgaClientFactory.seriesClient()),
        settingsApi = RemoteSettingsApi(komgaClientFactory.settingsClient()),
        tasksApi = RemoteTaskApi(komgaClientFactory.taskClient()),
        userApi = RemoteUserApi(komgaClientFactory.userClient()),
        komgaClientFactory = komgaClientFactory,
        offlineEvents = offlineEvents ?: MutableSharedFlow()
    )

    protected fun createCoil(
        komgaApi: StateFlow<KomgaApi>,
        context: PlatformContext,
        decoder: KomeliaImageDecoder,
    ): ImageLoader {

        val timed = measureTimedValue {
            val diskCache = getCoilCacheDirectory()?.let { kotlinxPath ->
                DiskCache.Builder()
                    // kotlinx -> okio path
                    .directory(kotlinxPath.toString().toPath())
                    .build()
            }
            diskCache?.clear()
            val coilAwareDecoder = CoilAwareDecoder(decoder)

            ImageLoader.Builder(context)
                .components {
                    add(FileMapper())
                    add(CoilDecoder.Factory(coilAwareDecoder))
                    add(KomeliaFetcherFactory(komgaApi, coilAwareDecoder))
                }
                .memoryCache(createCoilMemoryCache())
                .diskCache { diskCache }
                .build()
                .also { loader -> SingletonImageLoader.setSafe { loader } }
        }
        logger.info { "initialized Coil in ${timed.duration}" }
        return timed.value
    }

    protected fun createReaderImageLoader(
        bookApi: StateFlow<KomgaBookApi>,
        imageFactory: ReaderImageFactory,
        imageDecoder: KomeliaImageDecoder
    ): BookImageLoader {
        val diskCache = getReaderCacheDirectory()?.let { kotlinxPath ->
            DiskCache.Builder()
                .directory(kotlinxPath.toString().toPath())
                .build()
        }
        return BookImageLoader(
            bookClient = bookApi,
            readerImageFactory = imageFactory,
            imageDecoder = imageDecoder,
            diskCache = diskCache
        )
    }

    protected fun createImagePipeline(
        cropBorders: StateFlow<Boolean>,
        colorCorrectionStep: ColorCorrectionStep,
    ): ImageProcessingPipeline {
        val pipeline = ImageProcessingPipeline()
        pipeline.addStep(colorCorrectionStep)

        pipeline.addStep(CropBordersStep(cropBorders))
        return pipeline
    }


    protected abstract suspend fun createAppRepositories(): AppRepositories
    protected abstract suspend fun createOfflineRepositories(): OfflineRepositories?
    protected abstract fun createKtorClient(): HttpClient
    protected abstract fun createKtorClientWithoutCache(): HttpClient

    protected abstract fun createAppUpdater(updateClient: UpdateClient): AppUpdater?

    protected abstract suspend fun createImageDecoder(): KomeliaImageDecoder
    protected abstract suspend fun createReaderImageFactory(
        imageDecoder: KomeliaImageDecoder,
        pipeline: ImageProcessingPipeline,
        settings: ImageReaderSettingsRepository,
        onnxRuntimeUpscaler: KomeliaUpscaler?,
    ): ReaderImageFactory

    protected abstract fun createWindowState(): AppWindowState
    protected abstract fun createCoilContext(): PlatformContext
    protected abstract fun createOnnxRuntimeInstaller(updateClient: UpdateClient): OnnxRuntimeInstaller?
    protected abstract fun createOnnxModelDownloader(updateClient: UpdateClient): OnnxModelDownloader?
    protected abstract fun createOnnxRuntime(): OnnxRuntime?
    protected abstract suspend fun createUpscaler(
        onnxRuntime: OnnxRuntime,
        modelDownloader: OnnxModelDownloader,
        settings: ImageReaderSettingsRepository,
    ): KomeliaUpscaler?

    protected abstract fun getCoilCacheDirectory(): Path?
    protected abstract fun createCoilMemoryCache(): MemoryCache?
    protected abstract fun getReaderCacheDirectory(): Path?

    protected abstract fun createOfflineModule(
        repositories: OfflineRepositories,
        onlineUser: StateFlow<KomgaUser?>,
        onlineServerUrl: StateFlow<String>,
        isOffline: StateFlow<Boolean>,
        komgaClientFactory: KomgaClientFactory,
    ): OfflineModule?
}
