package com.example

import android.app.ActivityManager
import android.app.Application
import android.os.Build
import android.os.Process
import android.webkit.WebView
import com.example.data.local.AuraDatabase
import com.example.data.local.SettingsStore
import com.example.data.remote.AudioStreamResolver
import com.example.data.remote.InnerTubeXClientProvider
import com.example.data.remote.SharedPrefsPlayerConfigRepository
import com.example.data.remote.TvSamsungFallbackGuard
import com.example.data.remote.YouTubeAuthManager
import com.example.data.remote.YouTubeMusicApiService
import com.example.data.remote.YouTubeMusicRepository
import com.example.data.remote.potoken.AndroidContextProvider
import com.example.data.remote.potoken.AndroidTokenProvider
import com.example.data.remote.potoken.PlatformTokenProvider
import com.example.data.source.MusicRepository
import com.example.playback.EqualizerManager
import com.example.playback.PlayerController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import coil.ImageLoader
import coil.ImageLoaderFactory
import com.example.ui.components.buildLyvoraImageLoader

class AuraApplication : Application(), ImageLoaderFactory {

    override fun newImageLoader(): ImageLoader {
        return if (isPoTokenProcess()) {
            ImageLoader.Builder(this).build()
        } else {
            buildLyvoraImageLoader(this)
        }
    }

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    lateinit var database: AuraDatabase
        private set
    lateinit var settingsStore: SettingsStore
        private set
    lateinit var repository: MusicRepository
        private set
    lateinit var playerConfigRepository: SharedPrefsPlayerConfigRepository
        private set
    lateinit var tvSamsungFallbackGuard: TvSamsungFallbackGuard
        private set
    lateinit var tokenProvider: AndroidTokenProvider
        private set
    lateinit var innerTubeXClientProvider: InnerTubeXClientProvider
        private set
    lateinit var youTubeAuthManager: YouTubeAuthManager
        private set
    lateinit var audioStreamResolver: AudioStreamResolver
        private set
    lateinit var youTubeMusicApi: YouTubeMusicApiService
        private set
    lateinit var youTubeMusicRepository: YouTubeMusicRepository
        private set
    lateinit var equalizerManager: EqualizerManager
        private set
    lateinit var playerController: PlayerController
        private set

    override fun onCreate() {
        super.onCreate()
        AndroidContextProvider.init(this)

        // When Android boots the isolated `:potoken` process for PoTokenService,
        // skip initializing Room, ExoPlayer, InnerTubeX, and auth storage.
        if (isPoTokenProcess()) {
            ensurePoTokenDataDir()
            return
        }

        database = AuraDatabase.getInstance(this)
        settingsStore = SettingsStore(this)
        repository = MusicRepository(
            context = this,
            dao = database.auraDao(),
        )

        // Initialize official InnerTubeX v0.14.0 pipeline with persistent Faraday config store
        // and Android BotGuard PO Token provider (backed by isolated :potoken PoTokenService):
        // HttpClient -> InnerTube -> RemotePlayerConfigStore -> YouTubeCipherService
        // -> YtConfigParserImpl -> InnerTubeExtractor
        playerConfigRepository = SharedPrefsPlayerConfigRepository(this)
        tvSamsungFallbackGuard = TvSamsungFallbackGuard()

        // Deferred live reference to the active InnerTube session snapshot so AndroidTokenProvider
        // always reads the current authenticated cookie & visitorData (or anonymous visitorData).
        var liveClientProvider: InnerTubeXClientProvider? = null
        tokenProvider = PlatformTokenProvider.create(
            context = this,
            sessionCookieProvider = { liveClientProvider?.innerTube?.sessionSnapshot()?.cookie },
            visitorDataProvider = { liveClientProvider?.innerTube?.sessionSnapshot()?.visitorData },
        )

        innerTubeXClientProvider = InnerTubeXClientProvider(
            tokenProvider = tokenProvider,
            playerConfigRepository = playerConfigRepository,
            poTokenTelemetryProvider = { tokenProvider.currentTelemetry() },
        )
        liveClientProvider = innerTubeXClientProvider

        audioStreamResolver = AudioStreamResolver(
            extractor = innerTubeXClientProvider.extractor,
            initStatusProvider = { innerTubeXClientProvider.initStatus.value },
            sessionStatusProvider = { innerTubeXClientProvider.getSanitizedSessionStatus() },
            diagnosticLogSink = { level, tag, message, videoId ->
                innerTubeXClientProvider.recordDiagnosticEvent(level, tag, message, videoId)
            },
            tvSamsungFallbackGuard = tvSamsungFallbackGuard,
            onConfigRefreshed = { innerTubeXClientProvider.refreshConfigStatus() },
        )
        youTubeAuthManager = YouTubeAuthManager(
            context = this,
            clientProvider = innerTubeXClientProvider,
            onSessionChanged = {
                audioStreamResolver.clearCache()
                tvSamsungFallbackGuard.reset()
                appScope.launch { tokenProvider.invalidateAttestation() }
            },
        )
        youTubeMusicApi = YouTubeMusicApiService(innerTubeXClientProvider.innerTube)
        youTubeMusicRepository = YouTubeMusicRepository(
            api = youTubeMusicApi,
            streamResolver = audioStreamResolver,
        )

        equalizerManager = EqualizerManager()
        playerController = PlayerController(
            context = this,
            streamResolver = audioStreamResolver,
            onTrackStarted = { trackId ->
                appScope.launch { repository.recordRecentPlay(trackId) }
            },
        )

        // Serialize startup: restore encrypted session BEFORE prewarming extractor/visitorData
        // and BotGuard PO Token runtime so authenticated vs anonymous mode is consistent.
        appScope.launch {
            youTubeAuthManager.restoreSavedSession()
            innerTubeXClientProvider.prewarm()
        }
    }

    override fun onTerminate() {
        if (!isPoTokenProcess() && ::innerTubeXClientProvider.isInitialized) {
            appScope.launch { tokenProvider.close() }
            innerTubeXClientProvider.close()
        }
        super.onTerminate()
    }

    private fun isPoTokenProcess(): Boolean {
        val processName = currentProcessName()
        return processName?.endsWith(PO_TOKEN_PROCESS_SUFFIX) == true
    }

    private fun currentProcessName(): String? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            return getProcessName()
        }
        val pid = Process.myPid()
        val manager = getSystemService(ActivityManager::class.java) ?: return null
        return manager.runningAppProcesses?.firstOrNull { it.pid == pid }?.processName
    }

    companion object {
        private const val TAG = "AuraApplication"
        private const val PO_TOKEN_PROCESS_SUFFIX = ":potoken"

        @Volatile
        private var poTokenDataDirConfigured = false

        fun ensurePoTokenDataDir() {
            if (poTokenDataDirConfigured) return
            poTokenDataDirConfigured = true
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                runCatching {
                    WebView.setDataDirectorySuffix("potoken")
                    android.util.Log.i(TAG, "Configured WebView data directory suffix=potoken")
                }.onFailure { err ->
                    android.util.Log.w(TAG, "WebView.setDataDirectorySuffix(potoken) note: ${err::class.simpleName}")
                }
            }
        }
    }
}
