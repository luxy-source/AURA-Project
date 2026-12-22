package com.example

import android.app.Application
import com.example.data.local.AuraDatabase
import com.example.data.local.SettingsStore
import com.example.data.remote.AudioStreamResolver
import com.example.data.remote.InnerTubeXClientProvider
import com.example.data.remote.YouTubeMusicApiService
import com.example.data.remote.YouTubeMusicRepository
import com.example.data.source.MusicRepository
import com.example.playback.EqualizerManager
import com.example.playback.PlayerController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AuraApplication : Application() {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    lateinit var database: AuraDatabase
        private set
    lateinit var settingsStore: SettingsStore
        private set
    lateinit var repository: MusicRepository
        private set
    lateinit var innerTubeXClientProvider: InnerTubeXClientProvider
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
        database = AuraDatabase.getInstance(this)
        settingsStore = SettingsStore(this)
        repository = MusicRepository(
            context = this,
            dao = database.auraDao(),
        )

        // Initialize official InnerTubeX v0.14.0 pipeline:
        // HttpClient -> InnerTube -> RemotePlayerConfigStore -> YouTubeCipherService
        // -> YtConfigParserImpl -> InnerTubeExtractor
        innerTubeXClientProvider = InnerTubeXClientProvider()
        audioStreamResolver = AudioStreamResolver(
            extractor = innerTubeXClientProvider.extractor,
            initStatusProvider = { innerTubeXClientProvider.initStatus.value },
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

        appScope.launch {
            innerTubeXClientProvider.prewarm()
        }
    }

    override fun onTerminate() {
        innerTubeXClientProvider.close()
        super.onTerminate()
    }
}
