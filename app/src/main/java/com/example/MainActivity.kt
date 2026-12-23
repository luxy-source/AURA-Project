package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.model.NavTab
import com.example.data.model.Playlist
import com.example.data.model.Track
import com.example.data.remote.UiResource
import com.example.ui.AuraViewModel
import com.example.ui.components.AboutAuraDialog
import com.example.ui.components.AddToPlaylistBottomSheet
import com.example.ui.components.AmbientGlowBackground
import com.example.ui.components.EqualizerBottomSheet
import com.example.ui.components.FloatingGlassNavigationBar
import com.example.ui.components.FloatingMiniPlayer
import com.example.ui.components.FullScreenPlayerSheet
import com.example.ui.components.GlassNavigationRail
import com.example.ui.components.LiquidGlassSurface
import com.example.ui.components.LyricsEditorBottomSheet
import com.example.ui.components.PlaybackDiagnosticsBottomSheet
import com.example.ui.components.PlaylistEditDialog
import com.example.ui.components.QueueBottomSheet
import com.example.ui.components.SleepTimerBottomSheet
import com.example.ui.components.StreamingProvidersBottomSheet
import com.example.ui.components.YouTubeSignInBottomSheet
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.RemoteAlbumDetailOverlay
import com.example.ui.screens.RemoteArtistDetailOverlay
import com.example.ui.screens.RemotePlaylistDetailOverlay
import com.example.ui.screens.SearchScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.AuraTheme
import com.example.ui.theme.GlassFillElevated
import com.example.ui.theme.TextPrimary

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        setContent {
            val viewModel: AuraViewModel = viewModel()
            AuraAppRoot(viewModel = viewModel)
        }
    }
}

@Composable
fun AuraAppRoot(viewModel: AuraViewModel) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val selectedLibraryTab by viewModel.selectedLibraryTab.collectAsStateWithLifecycle()
    val isPlayerExpanded by viewModel.isPlayerExpanded.collectAsStateWithLifecycle()
    val showLyricsInPlayer by viewModel.showLyricsInPlayer.collectAsStateWithLifecycle()
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val currentLyrics by viewModel.currentLyrics.collectAsStateWithLifecycle()
    val eqState by viewModel.equalizerState.collectAsStateWithLifecycle()
    val allTracks by viewModel.allTracks.collectAsStateWithLifecycle()
    val recentTracks by viewModel.recentTracks.collectAsStateWithLifecycle()
    val favoriteTracks by viewModel.favoriteTracks.collectAsStateWithLifecycle()
    val localTracks by viewModel.localTracks.collectAsStateWithLifecycle()
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    val albums by viewModel.albums.collectAsStateWithLifecycle()
    val artists by viewModel.artists.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val remoteSearchTab by viewModel.remoteSearchTab.collectAsStateWithLifecycle()
    val remoteSearchState by viewModel.remoteSearchState.collectAsStateWithLifecycle()
    val remoteHomeState by viewModel.remoteHomeState.collectAsStateWithLifecycle()
    val selectedHomeChipParams by viewModel.selectedHomeChipParams.collectAsStateWithLifecycle()
    val remoteAlbumDetail by viewModel.remoteAlbumDetail.collectAsStateWithLifecycle()
    val remoteArtistDetail by viewModel.remoteArtistDetail.collectAsStateWithLifecycle()
    val remotePlaylistDetail by viewModel.remotePlaylistDetail.collectAsStateWithLifecycle()
    val searchHistory by viewModel.searchHistory.collectAsStateWithLifecycle()
    val isScanning by viewModel.isScanning.collectAsStateWithLifecycle()
    val audioPermissionGranted by viewModel.audioPermissionGranted.collectAsStateWithLifecycle()
    val cacheSizeBytes by viewModel.cacheSizeBytes.collectAsStateWithLifecycle()
    val selectedPlaylistId by viewModel.selectedPlaylistId.collectAsStateWithLifecycle()
    val selectedAlbumId by viewModel.selectedAlbumId.collectAsStateWithLifecycle()
    val selectedArtistId by viewModel.selectedArtistId.collectAsStateWithLifecycle()
    val extractionInitStatus by viewModel.extractionInitStatus.collectAsStateWithLifecycle()
    val extractionHistory by viewModel.extractionHistory.collectAsStateWithLifecycle()
    val audioResolutionHealth by viewModel.audioResolutionHealth.collectAsStateWithLifecycle()
    val diagnosticLogs by viewModel.diagnosticLogs.collectAsStateWithLifecycle()
    val youtubeAccountState by viewModel.youtubeAccountState.collectAsStateWithLifecycle()

    // Modal state
    var showQueueSheet by remember { mutableStateOf(false) }
    var showEqSheet by remember { mutableStateOf(false) }
    var showSleepSheet by remember { mutableStateOf(false) }
    var showLyricsEditor by remember { mutableStateOf(false) }
    var showCreatePlaylist by remember { mutableStateOf(false) }
    var renamePlaylistTarget by remember { mutableStateOf<Playlist?>(null) }
    var addToPlaylistTrack by remember { mutableStateOf<Track?>(null) }
    var showStreamingProviders by remember { mutableStateOf(false) }
    var showDiagnosticsSheet by remember { mutableStateOf(false) }
    var showYouTubeSignInSheet by remember { mutableStateOf(false) }
    var showAboutDialog by remember { mutableStateOf(false) }

    val audioPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted -> viewModel.onAudioPermissionResult(granted) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { /* Graceful handling */ }

    LaunchedEffect(Unit) {
        val hasAudio = ContextCompat.checkSelfPermission(context, audioPermission) == PackageManager.PERMISSION_GRANTED
        viewModel.onAudioPermissionResult(hasAudio)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val hasNotif = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!hasNotif) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    val importAudioLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        if (uris.isNotEmpty()) viewModel.importAudioUris(uris)
    }

    val importLyricsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri -> uri?.let { viewModel.importLyricsFromUri(it) } }

    LaunchedEffect(Unit) {
        viewModel.toastMessage.collect { msg -> snackbarHostState.showSnackbar(msg) }
    }
    LaunchedEffect(playbackState.errorMessage, playbackState.errorStage) {
        val err = playbackState.errorMessage
        if (err != null) {
            val stage = playbackState.errorStage
            val alreadyLabeled = stage != null && (
                err.contains("[$stage:", ignoreCase = true) ||
                    err.contains("[$stage]", ignoreCase = true)
                )
            val prefix = if (stage != null && !alreadyLabeled) "[$stage] " else ""
            snackbarHostState.showSnackbar("$prefix$err")
        }
    }

    val requestMediaScan = {
        val granted = ContextCompat.checkSelfPermission(context, audioPermission) == PackageManager.PERMISSION_GRANTED
        if (granted) viewModel.onAudioPermissionResult(true) else audioPermissionLauncher.launch(audioPermission)
    }

    AuraTheme(
        themePreset = settings.themePreset,
        glassIntensity = settings.glassIntensity,
    ) {
        val activeTrack = playbackState.currentTrack
        val glowA = activeTrack?.primaryColor?.copy(alpha = 0.72f) ?: AuraTheme.glass.palette.glowPrimary
        val glowB = activeTrack?.secondaryColor?.copy(alpha = 0.65f) ?: AuraTheme.glass.palette.glowSecondary

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 720.dp
            val bottomOverlayHeight = if (useRail) {
                if (activeTrack != null) 96.dp else 20.dp
            } else {
                if (activeTrack != null) 172.dp else 96.dp
            }
            val contentBottomPadding = PaddingValues(bottom = bottomOverlayHeight)

            AmbientGlowBackground(
                accentPrimary = glowA,
                accentSecondary = glowB,
                intensity = 0.22f,
                animated = false,
            ) {
                Row(modifier = Modifier.fillMaxSize()) {
                    if (useRail) {
                        GlassNavigationRail(
                            selectedTab = selectedTab,
                            onSelectTab = viewModel::selectTab,
                        )
                    }

                    Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                        AnimatedContent(
                            targetState = selectedTab,
                            transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(180)) },
                            label = "tabContent",
                        ) { tab ->
                            when (tab) {
                                NavTab.HOME -> HomeScreen(
                                    userName = settings.userName,
                                    remoteHomeState = remoteHomeState,
                                    selectedHomeChipParams = selectedHomeChipParams,
                                    allTracks = allTracks,
                                    recentTracks = recentTracks,
                                    albums = albums,
                                    playlists = playlists,
                                    artists = artists,
                                    currentTrackId = activeTrack?.id,
                                    isPlaying = playbackState.isPlaying,
                                    bottomContentPadding = contentBottomPadding,
                                    onSelectHomeChip = { viewModel.loadRemoteHome(it) },
                                    onRetryRemoteHome = { viewModel.loadRemoteHome() },
                                    onPlayTrack = viewModel::playRemoteTrackWithRadio,
                                    onOpenRemoteAlbum = viewModel::openRemoteAlbum,
                                    onOpenRemoteArtist = viewModel::openRemoteArtist,
                                    onOpenRemotePlaylist = viewModel::openRemotePlaylist,
                                    onOpenAlbum = { alb ->
                                        viewModel.openAlbumDetail(alb.id)
                                        viewModel.selectTab(NavTab.LIBRARY)
                                    },
                                    onOpenPlaylist = { pl ->
                                        viewModel.openPlaylistDetail(pl.id)
                                        viewModel.selectTab(NavTab.LIBRARY)
                                    },
                                    onOpenArtist = { art ->
                                        viewModel.openArtistDetail(art.id)
                                        viewModel.selectTab(NavTab.LIBRARY)
                                    },
                                    onPlayPlaylist = viewModel::playPlaylist,
                                    onToggleFavorite = viewModel::toggleFavorite,
                                    onAddToPlaylist = { addToPlaylistTrack = it },
                                    onOpenLyricsForCurrent = {
                                        viewModel.setShowLyricsInPlayer(true)
                                        viewModel.setPlayerExpanded(true)
                                    },
                                    onImportAudio = { importAudioLauncher.launch(arrayOf("audio/*")) },
                                )

                                NavTab.SEARCH -> SearchScreen(
                                    query = searchQuery,
                                    selectedSearchTab = remoteSearchTab,
                                    remoteSearchState = remoteSearchState,
                                    localTracks = allTracks,
                                    searchHistory = searchHistory,
                                    currentTrackId = activeTrack?.id,
                                    isPlaying = playbackState.isPlaying,
                                    bottomContentPadding = contentBottomPadding,
                                    onQueryChange = viewModel::updateSearchQuery,
                                    onSubmitQuery = viewModel::submitSearchQuery,
                                    onSelectSearchTab = viewModel::selectRemoteSearchTab,
                                    onRetrySearch = viewModel::retrySearch,
                                    onDeleteHistory = viewModel::deleteSearchHistoryItem,
                                    onClearHistory = viewModel::clearSearchHistory,
                                    onPlayRemoteTrack = viewModel::playRemoteTrackWithRadio,
                                    onPlayLocalTrack = viewModel::playTrack,
                                    onOpenRemoteAlbum = viewModel::openRemoteAlbum,
                                    onOpenRemoteArtist = viewModel::openRemoteArtist,
                                    onOpenRemotePlaylist = viewModel::openRemotePlaylist,
                                    onToggleFavorite = viewModel::toggleFavorite,
                                    onAddToPlaylist = { addToPlaylistTrack = it },
                                )

                                NavTab.LIBRARY -> LibraryScreen(
                                    selectedTab = selectedLibraryTab,
                                    allTracks = allTracks,
                                    favoriteTracks = favoriteTracks,
                                    recentTracks = recentTracks,
                                    localTracks = localTracks,
                                    playlists = playlists,
                                    albums = albums,
                                    artists = artists,
                                    selectedPlaylist = playlists.find { it.id == selectedPlaylistId },
                                    selectedAlbum = albums.find { it.id == selectedAlbumId },
                                    selectedArtist = artists.find { it.id == selectedArtistId },
                                    isScanning = isScanning,
                                    audioPermissionGranted = audioPermissionGranted,
                                    currentTrackId = activeTrack?.id,
                                    isPlaying = playbackState.isPlaying,
                                    bottomContentPadding = contentBottomPadding,
                                    onSelectTab = viewModel::selectLibraryTab,
                                    onPlayTrack = viewModel::playTrack,
                                    onToggleFavorite = viewModel::toggleFavorite,
                                    onAddToPlaylist = { addToPlaylistTrack = it },
                                    onOpenPlaylist = viewModel::openPlaylistDetail,
                                    onOpenAlbum = viewModel::openAlbumDetail,
                                    onOpenArtist = viewModel::openArtistDetail,
                                    onCreatePlaylist = { showCreatePlaylist = true },
                                    onRenamePlaylist = { renamePlaylistTarget = it },
                                    onDeletePlaylist = { viewModel.deletePlaylist(it.id) },
                                    onPlayPlaylist = viewModel::playPlaylist,
                                    onRemoveFromPlaylist = viewModel::removeTrackFromPlaylist,
                                    onMoveInPlaylist = viewModel::moveTrackInPlaylist,
                                    onRequestScanMedia = requestMediaScan,
                                    onImportAudio = { importAudioLauncher.launch(arrayOf("audio/*")) },
                                )

                                NavTab.SETTINGS -> SettingsScreen(
                                    settings = settings,
                                    cacheSizeBytes = cacheSizeBytes,
                                    localTrackCount = localTracks.size,
                                    sleepTimerOption = playbackState.sleepTimerOption,
                                    sleepTimerRemainingMs = playbackState.sleepTimerRemainingMs,
                                    bottomContentPadding = contentBottomPadding,
                                    onSelectTheme = viewModel::setThemePreset,
                                    onGlassIntensityChange = viewModel::setGlassIntensity,
                                    onSelectAudioQuality = viewModel::setAudioQuality,
                                    onToggleGapless = viewModel::setGaplessEnabled,
                                    onToggleSkipSilence = viewModel::setSkipSilenceEnabled,
                                    onToggleAutoplay = viewModel::setAutoplayEnabled,
                                    onToggleLyricsAutoScroll = viewModel::setLyricsAutoScroll,
                                    onOpenEqualizer = { showEqSheet = true },
                                    onOpenSleepTimer = { showSleepSheet = true },
                                    onScanDevice = requestMediaScan,
                                    onImportAudio = { importAudioLauncher.launch(arrayOf("audio/*")) },
                                    onClearCache = viewModel::clearStreamAndAppCache,
                                    onOpenStreamingProviders = { showStreamingProviders = true },
                                    youtubeAccount = youtubeAccountState,
                                    onOpenYouTubeSignIn = { showYouTubeSignInSheet = true },
                                    onSignOutYouTube = viewModel::signOutYouTube,
                                    onOpenDiagnostics = { showDiagnosticsSheet = true },
                                    diagnosticsSummary = buildString {
                                        val latest = extractionHistory.firstOrNull()
                                        if (latest != null && !latest.success) {
                                            append("Last failed: ${latest.stage?.label ?: latest.reason}")
                                        } else {
                                            append("Cipher=${if (extractionInitStatus.cipherInitialized) "Ready" else "Pending"}")
                                            append(" · ${extractionHistory.size} traces · ${diagnosticLogs.size} logs")
                                        }
                                    },
                                    onOpenAbout = { showAboutDialog = true },
                                )
                            }
                        }

                        // Remote InnerTubeX Detail Overlays (stacked cleanly beneath Mini-Player & Nav Bar)
                        if (remoteAlbumDetail !is UiResource.Idle) {
                            RemoteAlbumDetailOverlay(
                                resource = remoteAlbumDetail,
                                currentTrackId = activeTrack?.id,
                                isPlaying = playbackState.isPlaying,
                                bottomPadding = contentBottomPadding,
                                onBack = viewModel::closeRemoteAlbum,
                                onPlayTrack = viewModel::playTrack,
                                onToggleFavorite = viewModel::toggleFavorite,
                                onAddToPlaylist = { addToPlaylistTrack = it },
                            )
                        } else if (remotePlaylistDetail !is UiResource.Idle) {
                            RemotePlaylistDetailOverlay(
                                resource = remotePlaylistDetail,
                                currentTrackId = activeTrack?.id,
                                isPlaying = playbackState.isPlaying,
                                bottomPadding = contentBottomPadding,
                                onBack = viewModel::closeRemotePlaylist,
                                onPlayTrack = viewModel::playTrack,
                                onToggleFavorite = viewModel::toggleFavorite,
                                onAddToPlaylist = { addToPlaylistTrack = it },
                            )
                        } else if (remoteArtistDetail !is UiResource.Idle) {
                            RemoteArtistDetailOverlay(
                                resource = remoteArtistDetail,
                                currentTrackId = activeTrack?.id,
                                isPlaying = playbackState.isPlaying,
                                bottomPadding = contentBottomPadding,
                                onBack = viewModel::closeRemoteArtist,
                                onPlayTrack = viewModel::playTrack,
                                onOpenAlbum = { id ->
                                    viewModel.openRemoteAlbum(id)
                                },
                                onOpenPlaylist = { id ->
                                    viewModel.openRemotePlaylist(id)
                                },
                                onToggleFavorite = viewModel::toggleFavorite,
                                onAddToPlaylist = { addToPlaylistTrack = it },
                            )
                        }

                        // Floating Mini-Player + Bottom Nav Bar overlay
                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth(),
                        ) {
                            FloatingMiniPlayer(
                                playbackState = playbackState,
                                onExpand = { viewModel.setPlayerExpanded(true) },
                                onOpenLyrics = {
                                    viewModel.setShowLyricsInPlayer(true)
                                    viewModel.setPlayerExpanded(true)
                                },
                                onTogglePlayPause = viewModel::togglePlayPause,
                                onNext = viewModel::seekToNext,
                                modifier = if (useRail) Modifier.navigationBarsPadding().padding(bottom = 14.dp) else Modifier,
                            )
                            if (!useRail) {
                                Spacer(Modifier.height(6.dp))
                                FloatingGlassNavigationBar(
                                    selectedTab = selectedTab,
                                    onSelectTab = { tab ->
                                        viewModel.closeRemoteAlbum()
                                        viewModel.closeRemotePlaylist()
                                        viewModel.closeRemoteArtist()
                                        viewModel.selectTab(tab)
                                    },
                                )
                            }
                        }
                    }
                }

                // Full-Screen Immersive Player Overlay with Real-Time Synchronized Lyrics
                AnimatedVisibility(
                    visible = isPlayerExpanded && activeTrack != null,
                    enter = slideInVertically(tween(340)) { it / 2 } + fadeIn(tween(260)),
                    exit = slideOutVertically(tween(280)) { it / 2 } + fadeOut(tween(200)),
                ) {
                    FullScreenPlayerSheet(
                        playbackState = playbackState,
                        lyricsData = currentLyrics,
                        showLyrics = showLyricsInPlayer,
                        autoScrollLyrics = settings.lyricsAutoScroll,
                        audioQuality = settings.audioQuality,
                        onToggleShowLyrics = viewModel::setShowLyricsInPlayer,
                        onCollapse = { viewModel.setPlayerExpanded(false) },
                        onTogglePlayPause = viewModel::togglePlayPause,
                        onSeekTo = viewModel::seekTo,
                        onPrevious = viewModel::seekToPrevious,
                        onNext = viewModel::seekToNext,
                        onToggleShuffle = viewModel::toggleShuffle,
                        onCycleRepeat = viewModel::cycleRepeatMode,
                        onToggleFavorite = viewModel::toggleFavorite,
                        onOpenQueue = { showQueueSheet = true },
                        onOpenEqualizer = { showEqSheet = true },
                        onOpenSleepTimer = { showSleepSheet = true },
                        onOpenAddToPlaylist = { addToPlaylistTrack = it },
                        onImportLyrics = { importLyricsLauncher.launch(arrayOf("text/*", "application/octet-stream", "*/*")) },
                        onEditLyrics = { showLyricsEditor = true },
                        onRetry = viewModel::retryCurrentTrack,
                        onDismissError = viewModel::clearPlaybackError,
                        onOpenDiagnostics = { showDiagnosticsSheet = true },
                        isYouTubeSignedIn = youtubeAccountState.isSignedIn,
                        onOpenYouTubeSignIn = { showYouTubeSignInSheet = true },
                    )
                }

                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(top = 12.dp, start = 18.dp, end = 18.dp),
                ) { data ->
                    LiquidGlassSurface(
                        shape = RoundedCornerShape(18.dp),
                        elevated = true,
                        tintColor = GlassFillElevated,
                        borderStrength = 1.2f,
                    ) {
                        Text(
                            text = data.visuals.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextPrimary,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                        )
                    }
                }
            }
        }

        // Modals
        if (showQueueSheet) {
            QueueBottomSheet(
                queue = playbackState.queue,
                currentIndex = playbackState.currentIndex,
                isPlaying = playbackState.isPlaying,
                onJumpToIndex = viewModel::jumpToQueueIndex,
                onMoveItem = viewModel::moveQueueItem,
                onRemoveItem = viewModel::removeFromQueue,
                onDismiss = { showQueueSheet = false },
            )
        }

        if (showEqSheet) {
            EqualizerBottomSheet(
                eqState = eqState,
                onToggleEnabled = viewModel::setEqEnabled,
                onSelectPreset = viewModel::setEqPreset,
                onBandChange = viewModel::setEqBandLevel,
                onBassBoostChange = viewModel::setBassBoost,
                onDismiss = { showEqSheet = false },
            )
        }

        if (showSleepSheet) {
            SleepTimerBottomSheet(
                currentOption = playbackState.sleepTimerOption,
                remainingMs = playbackState.sleepTimerRemainingMs,
                onSelectOption = viewModel::setSleepTimer,
                onDismiss = { showSleepSheet = false },
            )
        }

        if (showLyricsEditor && activeTrack != null) {
            LyricsEditorBottomSheet(
                track = activeTrack,
                existingLyrics = currentLyrics,
                onSave = { raw -> viewModel.saveCustomLyrics(activeTrack.id, raw) },
                onReset = { viewModel.resetLyricsToDefault(activeTrack.id) },
                onImportFile = {
                    showLyricsEditor = false
                    importLyricsLauncher.launch(arrayOf("text/*", "application/octet-stream", "*/*"))
                },
                onDismiss = { showLyricsEditor = false },
            )
        }

        addToPlaylistTrack?.let { track ->
            AddToPlaylistBottomSheet(
                track = track,
                playlists = playlists,
                onAddToPlaylist = { pl -> viewModel.addTrackToPlaylist(pl, track.id) },
                onCreateNew = { showCreatePlaylist = true },
                onDismiss = { addToPlaylistTrack = null },
            )
        }

        if (showCreatePlaylist) {
            PlaylistEditDialog(
                title = "New Playlist",
                confirmLabel = "Create",
                onConfirm = viewModel::createPlaylist,
                onDismiss = { showCreatePlaylist = false },
            )
        }

        renamePlaylistTarget?.let { playlist ->
            PlaylistEditDialog(
                title = "Edit Playlist",
                initialName = playlist.name,
                initialDescription = playlist.description,
                confirmLabel = "Save",
                onConfirm = { name, desc -> viewModel.renamePlaylist(playlist.id, name, desc) },
                onDismiss = { renamePlaylistTarget = null },
            )
        }

        if (showStreamingProviders) {
            StreamingProvidersBottomSheet(
                providers = viewModel.streamingProviders,
                onDismiss = { showStreamingProviders = false },
            )
        }

        if (showDiagnosticsSheet) {
            PlaybackDiagnosticsBottomSheet(
                initStatus = extractionInitStatus,
                sessionStatus = viewModel.getSanitizedSessionStatus(),
                extractionHistory = extractionHistory,
                diagnosticLogs = diagnosticLogs,
                onBuildCopyReport = viewModel::buildFullDiagnosticsReport,
                onCopiedReport = { viewModel.showToast("Sanitized diagnostics copied to clipboard") },
                onClearDiagnostics = viewModel::clearDiagnostics,
                onDismiss = { showDiagnosticsSheet = false },
                clientSelection = viewModel.getLastClientSelectionTelemetry(),
                audioResolutionHealth = audioResolutionHealth,
                playbackEngineHealth = playbackState.engineHealth,
                lastPlaybackErrorCode = playbackState.lastPlaybackErrorCode,
            )
        }

        if (showYouTubeSignInSheet) {
            YouTubeSignInBottomSheet(
                accountState = youtubeAccountState,
                onSubmitCookies = { cookieHeader ->
                    viewModel.signInWithYouTubeCookies(
                        cookieHeader = cookieHeader,
                        onVerified = { showYouTubeSignInSheet = false },
                    )
                },
                onDismiss = { showYouTubeSignInSheet = false },
            )
        }

        if (showAboutDialog) {
            AboutAuraDialog(onDismiss = { showAboutDialog = false })
        }
    }
}
