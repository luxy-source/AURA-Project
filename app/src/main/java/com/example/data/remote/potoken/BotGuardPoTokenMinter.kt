package com.example.data.remote.potoken

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.webkit.ConsoleMessage
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.annotation.Keep
import com.example.data.remote.InnerTubeLogSanitizer
import com.metrolist.innertubex.extraction.potoken.PoTokenException
import com.metrolist.innertubex.extraction.potoken.parseAttestationChallengeData
import com.metrolist.innertubex.extraction.potoken.parseAttestationInterpreterUrl
import com.metrolist.innertubex.extraction.potoken.parseIntegrityTokenData
import com.metrolist.innertubex.extraction.potoken.parseWebPageAttestationContext
import com.metrolist.innertubex.extraction.potoken.requireTrustedAttestationInterpreterUrl
import com.metrolist.innertubex.extraction.potoken.stringToU8
import com.metrolist.innertubex.extraction.potoken.u8ToBase64
import com.metrolist.innertubex.models.YouTubeClient
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.timeout
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.ByteArrayInputStream
import java.io.IOException
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * Public, R8-safe JavaScript interface registered on the BotGuard WebView under
 * `"AuraPoTokenBridge"`. Kept as a top-level non-inner class so Android's JavaBridge
 * always exposes all `@JavascriptInterface` methods reliably across API levels and builds.
 */
@Keep
class PoTokenJsBridge(
    private val onPingCallback: () -> Unit,
    private val onRuntimeReadyCallback: (String) -> Unit,
    private val onStageCallback: (String, String) -> Unit,
    private val onBotGuardReadyCallback: (String) -> Unit,
    private val onBotGuardSnapshotCallback: (String, String) -> Unit,
    private val onMinterReadyCallback: (String) -> Unit,
    private val onPoTokenCallback: (String, String) -> Unit,
    private val onErrorCallback: (String, String) -> Unit,
) {
    @JavascriptInterface
    fun ping(): String {
        onPingCallback()
        return PING_RESPONSE
    }

    @JavascriptInterface
    fun onRuntimeReady(statusJson: String) {
        onRuntimeReadyCallback(statusJson)
    }

    @JavascriptInterface
    fun onStage(requestId: String, stageName: String) {
        onStageCallback(requestId, stageName)
    }

    @JavascriptInterface
    fun onBotGuardReady(requestId: String) {
        onBotGuardReadyCallback(requestId)
    }

    @JavascriptInterface
    fun onBotGuardSnapshot(requestId: String, response: String) {
        onBotGuardSnapshotCallback(requestId, response)
    }

    @JavascriptInterface
    fun onMinterReady(requestId: String) {
        onMinterReadyCallback(requestId)
    }

    @JavascriptInterface
    fun onPoToken(requestId: String, u8BytesCsv: String) {
        onPoTokenCallback(requestId, u8BytesCsv)
    }

    @JavascriptInterface
    fun onError(requestId: String, message: String) {
        onErrorCallback(requestId, message)
    }

    companion object {
        const val PING_RESPONSE = "PONG"
    }
}

/**
 * Hardened Android WebView-based BotGuard & PO Token minter adapted from the Metrolist
 * reference architecture and wired directly to InnerTubeX v0.14.0's official
 * `PoTokenJavaScriptKt` parsing/validation utilities.
 *
 * Security & reliability guarantees:
 * - Loads only bundled `assets/po_token.html` under origin `https://www.youtube.com/`
 *   with explicit `historyUrl` so `about:blank` commits never trigger premature probes.
 * - Enables DOM storage for BotGuard runtime probes while disabling file access,
 *   content access, legacy WebSQL database storage, and SafeBrowsing IPC.
 * - Blocks all external WebView network loads; interpreter scripts are fetched natively via
 *   Ktor only after passing `requireTrustedAttestationInterpreterUrl(...)` (`www.google.com`
 *   / `www.gstatic.com`, HTTPS only, capped at 4 MiB).
 * - Uses a top-level `@Keep` [PoTokenJsBridge], verifies two-way `ping()` + full JS runtime
 *   status with bounded retries, captures boot-time JS errors, and records sanitized
 *   stage-level diagnostics without logging any secrets.
 */
class BotGuardPoTokenMinter(
    private val context: Context,
) {
    private val mutex = Mutex()
    private val json = Json { ignoreUnknownKeys = true }
    private val requestCounter = AtomicLong(0L)

    private val httpClient = HttpClient(OkHttp) {
        expectSuccess = false
        followRedirects = true
        engine {
            config {
                connectTimeout(8, TimeUnit.SECONDS)
                readTimeout(12, TimeUnit.SECONDS)
                writeTimeout(8, TimeUnit.SECONDS)
                retryOnConnectionFailure(true)
            }
        }
        install(HttpTimeout) {
            requestTimeoutMillis = ATT_GET_TIMEOUT_MS
            connectTimeoutMillis = 5_000L
            socketTimeoutMillis = 10_000L
        }
    }

    private var webView: WebView? = null
    private var webViewUserAgent: String? = null
    private var pageLoaded: Boolean = false
    private var minterInitialized: Boolean = false
    private var activeSessionFingerprint: String? = null
    private var integrityExpiresAtMs: Long = 0L

    @Volatile
    private var activeStageObserver: ((PoTokenStage, String, String) -> Unit)? = null

    @Volatile
    private var activeTracker: StageTracker? = null

    @Volatile
    private var bridgePingObserved = AtomicBoolean(false)

    @Volatile
    private var activeRuntimeReadyDeferred: CompletableDeferred<String>? = null

    private val pendingVmReady = ConcurrentHashMap<String, CompletableDeferred<Unit>>()
    private val pendingSnapshots = ConcurrentHashMap<String, CompletableDeferred<String>>()
    private val pendingMinterReady = ConcurrentHashMap<String, CompletableDeferred<Unit>>()
    private val pendingPoTokens = ConcurrentHashMap<String, CompletableDeferred<String>>()

    private val bridge = PoTokenJsBridge(
        onPingCallback = {
            bridgePingObserved.set(true)
        },
        onRuntimeReadyCallback = { statusJson ->
            bridgePingObserved.set(true)
            activeRuntimeReadyDeferred?.complete(statusJson)
            Log.d(TAG, "JS runtime handshake reported ready")
        },
        onStageCallback = { requestId, stageName ->
            val stage = PoTokenStage.entries.firstOrNull { it.label == stageName } ?: return@PoTokenJsBridge
            if (requestId.isBlank() || isKnownPending(requestId)) {
                activeTracker?.mark(stage)
                Log.d(TAG, "JS stage=${stage.label} (req=${requestId.ifBlank { "boot" }})")
            }
        },
        onBotGuardReadyCallback = { requestId ->
            val ready = pendingVmReady.remove(requestId)
            if (ready != null) {
                activeTracker?.mark(PoTokenStage.BOTGUARD_VM_READY)
                ready.complete(Unit)
                Log.d(TAG, "BotGuard VM ready (req=$requestId)")
            } else {
                Log.d(TAG, "Ignoring stale onBotGuardReady (req=$requestId)")
            }
        },
        onBotGuardSnapshotCallback = { requestId, response ->
            val deferred = pendingSnapshots.remove(requestId) ?: run {
                Log.d(TAG, "Ignoring stale onBotGuardSnapshot (req=$requestId)")
                return@PoTokenJsBridge
            }
            pendingVmReady.remove(requestId)?.complete(Unit)
            if (response.isBlank()) {
                deferred.completeExceptionally(
                    BotGuardChallengeException(
                        message = "BotGuard snapshot returned empty payload",
                        stage = PoTokenStage.BOTGUARD_SNAPSHOT,
                    ),
                )
            } else {
                activeTracker?.mark(PoTokenStage.BOTGUARD_SNAPSHOT_READY)
                deferred.complete(response)
            }
        },
        onMinterReadyCallback = { requestId ->
            val deferred = pendingMinterReady.remove(requestId)
            if (deferred != null) {
                activeTracker?.mark(PoTokenStage.PO_TOKEN_MINTER_READY)
                deferred.complete(Unit)
            } else {
                Log.d(TAG, "Ignoring stale onMinterReady (req=$requestId)")
            }
        },
        onPoTokenCallback = { requestId, u8BytesCsv ->
            val deferred = pendingPoTokens.remove(requestId) ?: run {
                Log.d(TAG, "Ignoring stale onPoToken (req=$requestId)")
                return@PoTokenJsBridge
            }
            if (u8BytesCsv.isBlank()) {
                deferred.completeExceptionally(
                    BotGuardChallengeException(
                        message = "PO token mint returned empty byte array",
                        stage = PoTokenStage.TOKEN_MINT_PLAYER,
                    ),
                )
            } else {
                activeTracker?.mark(PoTokenStage.PO_TOKEN_GENERATION_SUCCESS)
                deferred.complete(u8BytesCsv)
            }
        },
        onErrorCallback = { requestId, message ->
            val safeMsg = InnerTubeLogSanitizer.sanitize(message, maxLength = 200)
                .ifBlank { "BotGuard JS execution failed" }
            val vmPending = pendingVmReady.remove(requestId)
            val snapPending = pendingSnapshots.remove(requestId)
            val minterPending = pendingMinterReady.remove(requestId)
            val tokPending = pendingPoTokens.remove(requestId)
            val stage = when {
                vmPending != null -> PoTokenStage.BOTGUARD_VM_INIT
                snapPending != null -> PoTokenStage.BOTGUARD_SNAPSHOT
                minterPending != null -> PoTokenStage.MINTER_INIT
                tokPending != null -> PoTokenStage.TOKEN_MINT_PLAYER
                else -> PoTokenStage.IDLE
            }
            if (stage == PoTokenStage.IDLE) {
                Log.d(TAG, "Ignoring stale JS error (req=$requestId): $safeMsg")
                return@PoTokenJsBridge
            }
            val err = if (stage == PoTokenStage.BOTGUARD_VM_INIT) {
                BotGuardInitException(message = safeMsg, stage = stage)
            } else {
                BotGuardChallengeException(message = safeMsg, stage = stage)
            }
            vmPending?.completeExceptionally(err)
            snapPending?.completeExceptionally(err)
            minterPending?.completeExceptionally(err)
            tokPending?.completeExceptionally(err)
        },
    )

    private class StageTracker(
        private val onStageChanged: ((PoTokenStage, String, String) -> Unit)?,
    ) {
        private val entries = ArrayList<String>(16)
        private val traceOrder = ArrayList<String>(24)
        private val lock = Any()
        private var currentStage: PoTokenStage = PoTokenStage.IDLE
        private var currentStartMs: Long = 0L

        fun enter(stage: PoTokenStage) {
            val (timings, trace) = synchronized(lock) {
                val now = System.currentTimeMillis()
                if (currentStage != PoTokenStage.IDLE && currentStartMs > 0L) {
                    entries.add("${currentStage.label}=${now - currentStartMs}ms")
                }
                currentStage = stage
                currentStartMs = now
                if (traceOrder.lastOrNull() != stage.label) {
                    traceOrder.add(stage.label)
                }
                snapshotUnlocked() to traceUnlocked()
            }
            onStageChanged?.invoke(stage, timings, trace)
        }

        fun mark(stage: PoTokenStage) {
            val (timings, trace) = synchronized(lock) {
                if (traceOrder.lastOrNull() != stage.label) {
                    traceOrder.add(stage.label)
                }
                snapshotUnlocked() to traceUnlocked()
            }
            onStageChanged?.invoke(stage, timings, trace)
        }

        fun finishCurrent() {
            synchronized(lock) {
                val now = System.currentTimeMillis()
                if (currentStage != PoTokenStage.IDLE && currentStartMs > 0L) {
                    entries.add("${currentStage.label}=${now - currentStartMs}ms")
                    currentStage = PoTokenStage.IDLE
                    currentStartMs = 0L
                }
            }
        }

        fun current(): PoTokenStage = synchronized(lock) { currentStage }

        fun snapshot(): String = synchronized(lock) { snapshotUnlocked() }

        fun trace(): String = synchronized(lock) { traceUnlocked() }

        private fun snapshotUnlocked(): String {
            val active = if (currentStage != PoTokenStage.IDLE && currentStartMs > 0L) {
                val elapsed = (System.currentTimeMillis() - currentStartMs).coerceAtLeast(0L)
                "${currentStage.label}=${elapsed}ms*"
            } else {
                null
            }
            return buildList {
                addAll(entries)
                if (active != null) add(active)
            }.joinToString(", ")
        }

        private fun traceUnlocked(): String = traceOrder.joinToString(">")
    }

    private fun isKnownPending(requestId: String): Boolean =
        pendingVmReady.containsKey(requestId) ||
            pendingSnapshots.containsKey(requestId) ||
            pendingMinterReady.containsKey(requestId) ||
            pendingPoTokens.containsKey(requestId)

    fun isMinterWarmFor(sessionFingerprint: String): Boolean {
        val now = System.currentTimeMillis()
        return minterInitialized &&
            pageLoaded &&
            webView != null &&
            activeSessionFingerprint == sessionFingerprint &&
            integrityExpiresAtMs > now + INTEGRITY_REFRESH_BUFFER_MS
    }

    suspend fun prewarm(
        visitorData: String,
        cookie: String?,
        sessionFingerprint: String,
        onStage: ((PoTokenStage, String, String) -> Unit)? = null,
    ): Pair<Long, String> = mutex.withLock {
        val tracker = StageTracker(onStage)
        activeTracker = tracker
        activeStageObserver = onStage
        try {
            ensureMinterReadyLocked(
                videoIdForChallenge = null,
                visitorData = visitorData,
                cookie = cookie,
                sessionFingerprint = sessionFingerprint,
                tracker = tracker,
            )
            tracker.finishCurrent()
            val timings = tracker.snapshot()
            Log.i(TAG, "BotGuard prewarm complete [$timings] trace=[${tracker.trace()}]")
            integrityExpiresAtMs to timings
        } catch (ce: CancellationException) {
            tracker.finishCurrent()
            Log.w(TAG, "BotGuard prewarm canceled at ${tracker.current().label} [${tracker.snapshot()}]")
            resetJsStateLocked()
            throw ce
        } catch (e: Throwable) {
            throw attachStageContext(e, tracker)
        } finally {
            activeTracker = null
            activeStageObserver = null
        }
    }

    suspend fun mintTokens(
        videoId: String,
        visitorData: String,
        cookie: String?,
        sessionFingerprint: String,
        onStage: ((PoTokenStage, String, String) -> Unit)? = null,
    ): BotGuardMintResult = mutex.withLock {
        val tracker = StageTracker(onStage)
        activeTracker = tracker
        activeStageObserver = onStage
        try {
            if (visitorData.isBlank()) {
                throw BotGuardChallengeException(
                    message = "visitorData is required for PO token minting",
                    stage = PoTokenStage.ATT_GET,
                )
            }
            ensureMinterReadyLocked(
                videoIdForChallenge = videoId.takeIf { it.isNotBlank() },
                visitorData = visitorData,
                cookie = cookie,
                sessionFingerprint = sessionFingerprint,
                tracker = tracker,
            )

            tracker.enter(PoTokenStage.TOKEN_MINT_PLAYER)
            val playerToken = obtainSingleTokenLocked(visitorData, PoTokenStage.TOKEN_MINT_PLAYER)

            val streamingToken = if (videoId.isNotBlank()) {
                tracker.enter(PoTokenStage.TOKEN_MINT_STREAM)
                obtainSingleTokenLocked(videoId, PoTokenStage.TOKEN_MINT_STREAM)
            } else {
                null
            }

            tracker.mark(PoTokenStage.PO_TOKEN_GENERATION_SUCCESS)
            tracker.finishCurrent()
            val timings = tracker.snapshot()
            val trace = tracker.trace()
            Log.i(TAG, "BotGuard mint complete (auth=${!cookie.isNullOrBlank()}) [$timings] trace=[$trace]")
            BotGuardMintResult(
                playerRequestToken = playerToken,
                streamingDataToken = streamingToken,
                visitorData = visitorData,
                expiresAtMs = integrityExpiresAtMs,
                userAgent = webViewUserAgent,
                stageTimings = timings,
                stageTrace = trace,
            )
        } catch (ce: CancellationException) {
            tracker.finishCurrent()
            Log.w(TAG, "BotGuard mint canceled at ${tracker.current().label} [${tracker.snapshot()}]")
            if (!minterInitialized) {
                resetJsStateLocked()
            }
            throw ce
        } catch (e: Throwable) {
            throw attachStageContext(e, tracker)
        } finally {
            activeTracker = null
            activeStageObserver = null
        }
    }

    suspend fun invalidate() = mutex.withLock {
        minterInitialized = false
        integrityExpiresAtMs = 0L
        activeSessionFingerprint = null
        resetJsStateLocked()
    }

    suspend fun reset() = mutex.withLock {
        destroyWebViewLocked()
    }

    suspend fun close() = mutex.withLock {
        destroyWebViewLocked()
        runCatching { httpClient.close() }
    }

    private suspend fun ensureMinterReadyLocked(
        videoIdForChallenge: String?,
        visitorData: String,
        cookie: String?,
        sessionFingerprint: String,
        tracker: StageTracker,
    ) {
        val now = System.currentTimeMillis()
        val compatibleSession = activeSessionFingerprint == sessionFingerprint
        val stillFresh = integrityExpiresAtMs > now + INTEGRITY_REFRESH_BUFFER_MS
        if (minterInitialized && pageLoaded && webView != null && compatibleSession && stillFresh) {
            return
        }

        if (!compatibleSession) {
            activeSessionFingerprint = null
        }
        minterInitialized = false
        integrityExpiresAtMs = 0L

        val ua = ensureWebViewReadyLocked(tracker)
        val challengeDataJson = fetchVerifiedChallengeData(
            videoId = videoIdForChallenge,
            visitorData = visitorData,
            cookie = cookie,
            userAgent = ua,
            tracker = tracker,
        )

        val bgResponse = runBotGuardSnapshotLocked(challengeDataJson, tracker)
        val rawIntegrity = exchangeGenerateIntegrityToken(
            botguardResponse = bgResponse,
            cookie = cookie,
            userAgent = ua,
            tracker = tracker,
        )
        tracker.mark(PoTokenStage.GENERATE_IT_SUCCESS)
        tracker.enter(PoTokenStage.INTEGRITY_PARSE)
        val integrityData = try {
            parseIntegrityTokenData(rawIntegrity)
        } catch (e: PoTokenException) {
            throw BotGuardChallengeException(
                message = "Malformed BotGuard integrity response: ${InnerTubeLogSanitizer.sanitize(e.message)}",
                cause = e,
                stage = PoTokenStage.INTEGRITY_PARSE,
            )
        }
        tracker.mark(PoTokenStage.INTEGRITY_TOKEN_READY)

        tracker.enter(PoTokenStage.MINTER_INIT)
        initializeJsMinterLocked(integrityData.tokenJavaScript)
        tracker.mark(PoTokenStage.PO_TOKEN_MINTER_READY)

        val ttlMs = integrityData.lifetimeSeconds
            .coerceIn(MIN_INTEGRITY_TTL_SECONDS, MAX_INTEGRITY_TTL_SECONDS) * 1_000L
        minterInitialized = true
        activeSessionFingerprint = sessionFingerprint
        integrityExpiresAtMs = System.currentTimeMillis() + ttlMs
        Log.i(TAG, "BotGuard minter initialized (ttl=${ttlMs / 1000L}s, auth=${!cookie.isNullOrBlank()})")
    }

    @SuppressLint("SetJavaScriptEnabled")
    private suspend fun ensureWebViewReadyLocked(tracker: StageTracker): String =
        withContext(Dispatchers.Main.immediate) {
            val existing = webView
            if (existing != null && pageLoaded) {
                return@withContext webViewUserAgent ?: existing.settings.userAgentString.orEmpty()
            }

            destroyWebViewOnMain()
            tracker.enter(PoTokenStage.WEBVIEW_CREATE)

            val assetHtml = try {
                context.assets.open(PO_TOKEN_ASSET).bufferedReader(Charsets.UTF_8).use { it.readText() }
            } catch (e: IOException) {
                throw BotGuardInitException(
                    message = "Missing bundled asset $PO_TOKEN_ASSET",
                    cause = e,
                    stage = PoTokenStage.WEBVIEW_CREATE,
                    errorKind = PoTokenErrorKind.BOTGUARD_RUNTIME_UNAVAILABLE,
                )
            }

            if (assetHtml.isBlank() || !assetHtml.contains(BRIDGE_NAME)) {
                throw BotGuardInitException(
                    message = "Bundled $PO_TOKEN_ASSET asset is empty or missing $BRIDGE_NAME reference",
                    stage = PoTokenStage.WEBVIEW_CREATE,
                    errorKind = PoTokenErrorKind.BOTGUARD_RUNTIME_UNAVAILABLE,
                )
            }

            val pageReady = CompletableDeferred<String>()
            val runtimeReadySignal = CompletableDeferred<String>()
            activeRuntimeReadyDeferred = runtimeReadySignal
            bridgePingObserved.set(false)

            val view = try {
                WebView(context.applicationContext)
            } catch (e: Throwable) {
                activeRuntimeReadyDeferred = null
                throw BotGuardInitException(
                    message = "Android WebView unavailable: ${InnerTubeLogSanitizer.sanitize(e.message)}",
                    cause = e,
                    stage = PoTokenStage.WEBVIEW_CREATE,
                )
            }

            // Offscreen headless WebView never renders to screen; software layer prevents GPU/rendernode
            // crashes on virtualized devices, and IMPORTANT priority reduces renderer kills.
            view.setLayerType(View.LAYER_TYPE_SOFTWARE, null)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                view.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false)
            }

            val settings = view.settings
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            @Suppress("DEPRECATION")
            settings.databaseEnabled = false
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            @Suppress("DEPRECATION")
            settings.allowFileAccessFromFileURLs = false
            @Suppress("DEPRECATION")
            settings.allowUniversalAccessFromFileURLs = false
            settings.blockNetworkLoads = true
            settings.blockNetworkImage = true
            settings.cacheMode = WebSettings.LOAD_NO_CACHE
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            settings.javaScriptCanOpenWindowsAutomatically = false
            settings.setSupportMultipleWindows(false)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                settings.safeBrowsingEnabled = false
            }
            val ua = settings.userAgentString.orEmpty()
            webViewUserAgent = ua
            tracker.mark(PoTokenStage.WEBVIEW_CREATED)

            // Register bridge on this exact WebView instance BEFORE loading po_token.html.
            view.addJavascriptInterface(bridge, BRIDGE_NAME)
            tracker.mark(PoTokenStage.BRIDGE_REGISTERED)

            view.webChromeClient = object : WebChromeClient() {
                override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
                    val msg = consoleMessage?.message() ?: return true
                    val level = consoleMessage.messageLevel()
                    val line = consoleMessage.lineNumber()
                    if (level == ConsoleMessage.MessageLevel.ERROR || level == ConsoleMessage.MessageLevel.WARNING) {
                        Log.w(TAG, "WebView[$level L$line]: ${InnerTubeLogSanitizer.sanitize(msg, maxLength = 200)}")
                    }
                    return true
                }
            }
            view.webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, url: String?) {
                    val safeUrl = InnerTubeLogSanitizer.sanitize(url, maxLength = 120)
                    Log.d(TAG, "onPageFinished url=$safeUrl")
                    // Ignore initial blank page commits so we never probe before po_token.html loads.
                    val isExpectedOrigin = url != null && (
                        url.startsWith(YOUTUBE_ORIGIN_URL) ||
                            url.startsWith("data:")
                        )
                    if (!isExpectedOrigin) {
                        Log.d(TAG, "Ignoring non-runtime onPageFinished url=$safeUrl")
                        return
                    }
                    if (!pageReady.isCompleted) {
                        pageReady.complete(safeUrl)
                    }
                }

                override fun onReceivedError(
                    view: WebView?,
                    request: WebResourceRequest?,
                    error: WebResourceError?,
                ) {
                    if (request?.isForMainFrame == true && !pageReady.isCompleted) {
                        val code = error?.errorCode ?: -1
                        val desc = InnerTubeLogSanitizer.sanitize(error?.description?.toString())
                        val url = InnerTubeLogSanitizer.sanitize(request.url?.toString(), maxLength = 120)
                        Log.w(TAG, "WebView main frame error code=$code desc=$desc url=$url")
                        pageReady.completeExceptionally(
                            BotGuardInitException(
                                message = "WebView main frame error ($code): ${desc.ifBlank { "LOAD_ERROR" }}",
                                stage = PoTokenStage.HTML_LOAD_STARTED,
                            ),
                        )
                    }
                }

                override fun shouldInterceptRequest(
                    view: WebView?,
                    request: WebResourceRequest?,
                ): WebResourceResponse? {
                    val url = request?.url?.toString().orEmpty()
                    if (url == YOUTUBE_ORIGIN_URL ||
                        url == YOUTUBE_ORIGIN_URL_SLASH ||
                        url == "about:blank" ||
                        url.startsWith("data:")
                    ) {
                        return null
                    }
                    if (url.startsWith("$YOUTUBE_ORIGIN_URL_SLASH" + "favicon.ico")) {
                        return WebResourceResponse(
                            "image/x-icon",
                            null,
                            204,
                            "No Content",
                            emptyMap(),
                            ByteArrayInputStream(ByteArray(0)),
                        )
                    }
                    return WebResourceResponse(
                        "text/plain",
                        "utf-8",
                        403,
                        "Forbidden",
                        emptyMap(),
                        ByteArrayInputStream(ByteArray(0)),
                    )
                }

                override fun onRenderProcessGone(
                    view: WebView?,
                    detail: RenderProcessGoneDetail?,
                ): Boolean {
                    Log.w(TAG, "BotGuard WebView render process gone (didCrash=${detail?.didCrash() == true})")
                    val err = PoTokenServiceException(
                        kind = PoTokenErrorKind.WEBVIEW_CRASH,
                        message = "BotGuard WebView renderer process terminated (didCrash=${detail?.didCrash() == true})",
                        stage = tracker.current().takeIf { it != PoTokenStage.IDLE } ?: PoTokenStage.HTML_LOAD_STARTED,
                    )
                    failAllPending(err)
                    activeRuntimeReadyDeferred?.completeExceptionally(err)
                    activeRuntimeReadyDeferred = null
                    minterInitialized = false
                    pageLoaded = false
                    integrityExpiresAtMs = 0L
                    activeSessionFingerprint = null
                    safelyDestroyWebViewInstance(view)
                    if (webView === view) {
                        webView = null
                    }
                    if (!pageReady.isCompleted) {
                        pageReady.completeExceptionally(err)
                    }
                    return true
                }
            }

            tracker.enter(PoTokenStage.HTML_LOAD_STARTED)
            webView = view
            // Pass explicit historyUrl matching baseUrl so Chromium does not commit about:blank.
            view.loadDataWithBaseURL(
                YOUTUBE_ORIGIN_URL_SLASH,
                assetHtml,
                "text/html",
                "utf-8",
                YOUTUBE_ORIGIN_URL_SLASH,
            )

            try {
                // Wait until onPageFinished fires for the real origin OR the JS bridge handshake arrives.
                val loadedUrl = withTimeout(WEBVIEW_LOAD_TIMEOUT_MS) {
                    awaitPageOrRuntimeReady(pageReady, runtimeReadySignal)
                }
                tracker.mark(PoTokenStage.HTML_PAGE_FINISHED)
                Log.d(TAG, "HTML page ready url=$loadedUrl handshake=${runtimeReadySignal.isCompleted}")

                // Poll runtime & bridge status with short intervals to eliminate post-commit races.
                verifyBridgeAndRuntimeLocked(view, loadedUrl, tracker)
            } catch (ce: CancellationException) {
                activeRuntimeReadyDeferred = null
                if (webView === view && !pageLoaded) {
                    destroyWebViewOnMain()
                }
                throw ce
            } catch (e: Throwable) {
                activeRuntimeReadyDeferred = null
                destroyWebViewOnMain()
                throw if (e is BotGuardInitException || e is PoTokenServiceException) {
                    e
                } else {
                    BotGuardInitException(
                        message = "Timed out loading BotGuard WebView runtime: ${InnerTubeLogSanitizer.sanitize(e.message)}",
                        cause = e,
                        stage = tracker.current().takeIf { it != PoTokenStage.IDLE } ?: PoTokenStage.WEBVIEW_LOAD,
                    )
                }
            }

            activeRuntimeReadyDeferred = null
            pageLoaded = true
            ua
        }

    private suspend fun awaitPageOrRuntimeReady(
        pageReady: CompletableDeferred<String>,
        runtimeReadySignal: CompletableDeferred<String>,
    ): String {
        val winner = CompletableDeferred<String>()
        pageReady.invokeOnCompletion { cause ->
            if (!winner.isCompleted) {
                if (cause != null) {
                    winner.completeExceptionally(cause)
                } else {
                    winner.complete(pageReady.getCompleted())
                }
            }
        }
        runtimeReadySignal.invokeOnCompletion { cause ->
            if (!winner.isCompleted && cause == null) {
                winner.complete("$YOUTUBE_ORIGIN_URL_SLASH (bridge-handshake)")
            } else if (!winner.isCompleted && cause is PoTokenServiceException) {
                winner.completeExceptionally(cause)
            }
        }
        return winner.await()
    }

    private suspend fun verifyBridgeAndRuntimeLocked(
        view: WebView,
        loadedUrl: String,
        tracker: StageTracker,
    ) {
        val deadline = System.currentTimeMillis() + RUNTIME_PROBE_TIMEOUT_MS
        var lastRawResult = "unprobed"
        var lastStatus: JsonObject? = null
        var attempt = 0

        while (true) {
            attempt++
            val evalResult = CompletableDeferred<String?>()
            view.evaluateJavascript(RUNTIME_PROBE_JS) { raw ->
                evalResult.complete(raw)
            }
            val raw = withTimeout(SINGLE_EVAL_TIMEOUT_MS) { evalResult.await() }
            lastRawResult = raw?.trim().orEmpty()

            val parsed = parseEvaluateJsonObject(lastRawResult)
            if (parsed != null) {
                lastStatus = parsed
                val hasBridge = parsed["hasBridge"]?.jsonPrimitive?.booleanOrNull == true
                val allBridgeFns = parsed["allBridgeFns"]?.jsonPrimitive?.booleanOrNull == true
                val bridgePingOk = parsed["bridgePingOk"]?.jsonPrimitive?.booleanOrNull == true
                val allRuntimeFns = parsed["allRuntimeFns"]?.jsonPrimitive?.booleanOrNull == true
                val ready = parsed["ready"]?.jsonPrimitive?.booleanOrNull == true

                if (bridgePingOk || bridgePingObserved.get()) {
                    tracker.mark(PoTokenStage.BRIDGE_PING_SUCCESS)
                }
                if (ready && hasBridge && allBridgeFns && allRuntimeFns && bridgePingOk) {
                    tracker.mark(PoTokenStage.JS_RUNTIME_READY)
                    Log.i(
                        TAG,
                        "BotGuard WebView bridge & JS runtime verified in $attempt probe(s) (ping=$bridgePingOk, origin=${parsed["origin"]?.jsonPrimitive?.content.orEmpty()})",
                    )
                    return
                }
            }

            if (System.currentTimeMillis() >= deadline) {
                break
            }
            delay(RUNTIME_POLL_INTERVAL_MS)
        }

        // Probe failed after bounded retries — diagnose the EXACT first failing cause without secrets.
        val status = lastStatus
        if (status == null) {
            throw BotGuardInitException(
                message = "WebView evaluateJavascript probe returned invalid result after $attempt attempts (raw=${InnerTubeLogSanitizer.sanitize(lastRawResult, maxLength = 80)}, url=$loadedUrl)",
                stage = PoTokenStage.HTML_PAGE_FINISHED,
                errorKind = PoTokenErrorKind.BOTGUARD_INIT,
            )
        }

        val hasBridge = status["hasBridge"]?.jsonPrimitive?.booleanOrNull == true
        val bridgeType = status["bridgeType"]?.jsonPrimitive?.content.orEmpty()
        val pingOk = status["bridgePingOk"]?.jsonPrimitive?.booleanOrNull == true
        val allBridgeFns = status["allBridgeFns"]?.jsonPrimitive?.booleanOrNull == true
        val allRuntimeFns = status["allRuntimeFns"]?.jsonPrimitive?.booleanOrNull == true
        val readyState = status["readyState"]?.jsonPrimitive?.content.orEmpty()
        val origin = status["origin"]?.jsonPrimitive?.content.orEmpty()
        val bootErrors = status["bootErrors"]?.jsonArray
            ?.mapNotNull { runCatching { it.jsonPrimitive.content }.getOrNull() }
            ?.joinToString("; ")
            .orEmpty()
        val missingRuntimeFns = buildList {
            if (status["hasLoadBotGuard"]?.jsonPrimitive?.booleanOrNull != true) add("loadBotGuard")
            if (status["hasSnapshot"]?.jsonPrimitive?.booleanOrNull != true) add("snapshot")
            if (status["hasRunBotGuard"]?.jsonPrimitive?.booleanOrNull != true) add("runBotGuard")
            if (status["hasCreatePoTokenMinter"]?.jsonPrimitive?.booleanOrNull != true) add("createPoTokenMinter")
            if (status["hasObtainPoToken"]?.jsonPrimitive?.booleanOrNull != true) add("obtainPoToken")
            if (status["hasResetBotGuard"]?.jsonPrimitive?.booleanOrNull != true) add("resetBotGuard")
        }
        val missingBridgeFns = buildList {
            if (status["hasPingFn"]?.jsonPrimitive?.booleanOrNull != true) add("ping")
            if (status["hasOnReadyFn"]?.jsonPrimitive?.booleanOrNull != true) add("onBotGuardReady")
            if (status["hasOnSnapshotFn"]?.jsonPrimitive?.booleanOrNull != true) add("onBotGuardSnapshot")
            if (status["hasOnMinterReadyFn"]?.jsonPrimitive?.booleanOrNull != true) add("onMinterReady")
            if (status["hasOnPoTokenFn"]?.jsonPrimitive?.booleanOrNull != true) add("onPoToken")
            if (status["hasOnErrorFn"]?.jsonPrimitive?.booleanOrNull != true) add("onError")
        }

        val errNote = if (bootErrors.isNotBlank()) " bootErr=[${InnerTubeLogSanitizer.sanitize(bootErrors, maxLength = 120)}]" else ""
        if (!allRuntimeFns) {
            throw BotGuardInitException(
                message = "BotGuard JS runtime unavailable (missing=[${missingRuntimeFns.joinToString(",")}], readyState=$readyState, origin=$origin, hasBridge=$hasBridge)$errNote",
                stage = PoTokenStage.JS_RUNTIME_READY,
                errorKind = PoTokenErrorKind.BOTGUARD_RUNTIME_UNAVAILABLE,
            )
        }
        if (!hasBridge || !allBridgeFns || !pingOk) {
            throw BotGuardInitException(
                message = "JS bridge $BRIDGE_NAME unavailable (type=$bridgeType, pingOk=$pingOk, missing=[${missingBridgeFns.joinToString(",")}], readyState=$readyState, origin=$origin)$errNote",
                stage = PoTokenStage.BRIDGE_PING_SUCCESS,
                errorKind = PoTokenErrorKind.JS_BRIDGE_UNAVAILABLE,
            )
        }
        throw BotGuardInitException(
            message = "BotGuard runtime check failed unexpectedly (readyState=$readyState, origin=$origin)$errNote",
            stage = PoTokenStage.JS_RUNTIME_READY,
            errorKind = PoTokenErrorKind.BOTGUARD_INIT,
        )
    }

    private fun parseEvaluateJsonObject(raw: String): JsonObject? {
        if (raw.isBlank() || raw == "null" || raw == "undefined") return null
        return runCatching {
            val unquoted = if (raw.startsWith("\"") && raw.endsWith("\"")) {
                json.parseToJsonElement(raw).jsonPrimitive.content
            } else {
                raw
            }
            json.parseToJsonElement(unquoted).jsonObject
        }.getOrNull()
    }

    private suspend fun fetchVerifiedChallengeData(
        videoId: String?,
        visitorData: String,
        cookie: String?,
        userAgent: String,
        tracker: StageTracker,
    ): String = withContext(Dispatchers.IO) {
        val pageAttestation = if (!videoId.isNullOrBlank()) {
            tracker.enter(PoTokenStage.WATCH_PAGE_FETCH)
            fetchWebPageAttestationContextQuietly(videoId, cookie, userAgent)
        } else {
            null
        }

        val deviceLocale = Locale.getDefault()
        val hl = deviceLocale.language.takeIf { it.length == 2 } ?: "en"
        val gl = deviceLocale.country.takeIf { it.length == 2 } ?: "US"

        val webRemixClient = YouTubeClient.WEB_REMIX
        val requestBody = buildJsonObject {
            put("context", buildJsonObject {
                put("client", buildJsonObject {
                    put("clientName", webRemixClient.clientName)
                    put("clientVersion", webRemixClient.clientVersion)
                    put("hl", hl)
                    put("gl", gl)
                    if (visitorData.isNotBlank()) {
                        put("visitorData", visitorData)
                    }
                    if (userAgent.isNotBlank()) {
                        put("userAgent", userAgent)
                    }
                })
            })
            put("engagementType", "ENGAGEMENT_TYPE_UNBOUND")
            if (pageAttestation != null) {
                put("challenges", buildJsonArray {
                    add(pageAttestation.challenge)
                })
            }
        }

        val attGetOrigin = ATT_GET_ORIGIN
        tracker.enter(PoTokenStage.ATT_GET)
        val rawAttestation = try {
            val response = httpClient.post(ATT_GET_URL) {
                timeout {
                    requestTimeoutMillis = ATT_GET_TIMEOUT_MS
                    connectTimeoutMillis = 5_000L
                    socketTimeoutMillis = ATT_GET_TIMEOUT_MS
                }
                contentType(ContentType.Application.Json)
                header(HttpHeaders.Origin, attGetOrigin)
                header(HttpHeaders.Referrer, "$attGetOrigin/")
                if (userAgent.isNotBlank()) {
                    header(HttpHeaders.UserAgent, userAgent)
                }
                if (visitorData.isNotBlank()) {
                    header("X-Goog-Visitor-Id", visitorData)
                }
                if (!cookie.isNullOrBlank()) {
                    header(HttpHeaders.Cookie, cookie)
                    buildSapisidHash(cookie, attGetOrigin)?.let { authHeader ->
                        header(HttpHeaders.Authorization, authHeader)
                    }
                }
                setBody(json.encodeToString(requestBody))
            }
            if (response.status != HttpStatusCode.OK) {
                val contentType = response.contentType()?.withoutParameters()?.toString()
                    ?: response.headers[HttpHeaders.ContentType]
                val rawBody = runCatching { response.bodyAsText() }.getOrDefault("")
                val diagnosticMessage = formatSanitizedHttpError(
                    endpoint = "att/get",
                    statusCode = response.status.value,
                    contentType = contentType,
                    rawBody = rawBody,
                )
                Log.w(TAG, diagnosticMessage)
                throw BotGuardChallengeException(
                    message = diagnosticMessage,
                    stage = PoTokenStage.ATT_GET,
                )
            }
            response.bodyAsText()
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: BotGuardChallengeException) {
            throw e
        } catch (e: IOException) {
            throw PoTokenServiceException(
                kind = PoTokenErrorKind.NETWORK,
                message = "Network error contacting YouTube attestation endpoint",
                cause = e,
                stage = PoTokenStage.ATT_GET,
            )
        } catch (e: Exception) {
            throw BotGuardChallengeException(
                message = "Failed to fetch YouTube attestation challenge: ${InnerTubeLogSanitizer.sanitize(e.message)}",
                cause = e,
                stage = PoTokenStage.ATT_GET,
            )
        }

        tracker.enter(PoTokenStage.INTERPRETER_FETCH)
        val interpreterUrl = try {
            val parsed = parseAttestationInterpreterUrl(rawAttestation)
            val normalized = if (parsed.startsWith("//")) "https:$parsed" else parsed
            requireTrustedAttestationInterpreterUrl(normalized)
        } catch (e: PoTokenException) {
            throw BotGuardChallengeException(
                message = "Untrusted or invalid BotGuard interpreter URL: ${InnerTubeLogSanitizer.sanitize(e.message)}",
                cause = e,
                stage = PoTokenStage.INTERPRETER_FETCH,
            )
        }

        val interpreterJs = try {
            val resp = httpClient.get(interpreterUrl) {
                timeout {
                    requestTimeoutMillis = INTERPRETER_FETCH_TIMEOUT_MS
                    connectTimeoutMillis = 5_000L
                    socketTimeoutMillis = INTERPRETER_FETCH_TIMEOUT_MS
                }
                if (userAgent.isNotBlank()) {
                    header(HttpHeaders.UserAgent, userAgent)
                }
            }
            if (resp.status != HttpStatusCode.OK) {
                throw BotGuardChallengeException(
                    message = "BotGuard interpreter download returned HTTP ${resp.status.value}",
                    stage = PoTokenStage.INTERPRETER_FETCH,
                )
            }
            val body = resp.bodyAsText()
            if (body.length > MAX_INTERPRETER_BYTES || body.isBlank()) {
                throw BotGuardChallengeException(
                    message = "BotGuard interpreter script size out of bounds",
                    stage = PoTokenStage.INTERPRETER_FETCH,
                )
            }
            body
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: BotGuardChallengeException) {
            throw e
        } catch (e: IOException) {
            throw PoTokenServiceException(
                kind = PoTokenErrorKind.NETWORK,
                message = "Network error downloading BotGuard interpreter script",
                cause = e,
                stage = PoTokenStage.INTERPRETER_FETCH,
            )
        }

        tracker.enter(PoTokenStage.CHALLENGE_PARSE)
        try {
            parseAttestationChallengeData(rawAttestation, interpreterJs)
        } catch (e: PoTokenException) {
            throw BotGuardChallengeException(
                message = "Invalid BotGuard challenge payload: ${InnerTubeLogSanitizer.sanitize(e.message)}",
                cause = e,
                stage = PoTokenStage.CHALLENGE_PARSE,
            )
        }
    }

    private suspend fun fetchWebPageAttestationContextQuietly(
        videoId: String,
        cookie: String?,
        userAgent: String,
    ) = try {
        val resp = httpClient.get("$YOUTUBE_ORIGIN_URL/watch?v=$videoId") {
            timeout {
                requestTimeoutMillis = WATCH_PAGE_TIMEOUT_MS
                connectTimeoutMillis = 3_000L
                socketTimeoutMillis = WATCH_PAGE_TIMEOUT_MS
            }
            if (userAgent.isNotBlank()) header(HttpHeaders.UserAgent, userAgent)
            if (!cookie.isNullOrBlank()) header(HttpHeaders.Cookie, cookie)
        }
        if (resp.status != HttpStatusCode.OK) {
            null
        } else {
            val html = resp.bodyAsText()
            if (html.length > MAX_WEBPAGE_BYTES) null else parseWebPageAttestationContext(html)
        }
    } catch (ce: CancellationException) {
        throw ce
    } catch (_: Throwable) {
        null
    }

    private suspend fun exchangeGenerateIntegrityToken(
        botguardResponse: String,
        cookie: String?,
        userAgent: String,
        tracker: StageTracker,
    ): String = withContext(Dispatchers.IO) {
        tracker.enter(PoTokenStage.GENERATE_IT)
        val payload = buildJsonArray {
            add(BOTGUARD_REQUEST_KEY)
            add(botguardResponse)
        }
        try {
            val response = httpClient.post(GENERATE_IT_URL) {
                timeout {
                    requestTimeoutMillis = GENERATE_IT_TIMEOUT_MS
                    connectTimeoutMillis = 5_000L
                    socketTimeoutMillis = GENERATE_IT_TIMEOUT_MS
                }
                header(HttpHeaders.ContentType, "application/json+protobuf")
                header(HttpHeaders.Origin, YOUTUBE_ORIGIN_URL)
                header(HttpHeaders.Referrer, "$YOUTUBE_ORIGIN_URL/")
                if (userAgent.isNotBlank()) {
                    header(HttpHeaders.UserAgent, userAgent)
                }
                if (!cookie.isNullOrBlank()) {
                    header(HttpHeaders.Cookie, cookie)
                }
                setBody(json.encodeToString(payload))
            }
            if (response.status != HttpStatusCode.OK) {
                val contentType = response.contentType()?.withoutParameters()?.toString()
                    ?: response.headers[HttpHeaders.ContentType]
                val rawBody = runCatching { response.bodyAsText() }.getOrDefault("")
                val diagnosticMessage = formatSanitizedHttpError(
                    endpoint = "GenerateIT",
                    statusCode = response.status.value,
                    contentType = contentType,
                    rawBody = rawBody,
                )
                Log.w(TAG, diagnosticMessage)
                throw BotGuardChallengeException(
                    message = diagnosticMessage,
                    stage = PoTokenStage.GENERATE_IT,
                )
            }
            response.bodyAsText()
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: BotGuardChallengeException) {
            throw e
        } catch (e: IOException) {
            throw PoTokenServiceException(
                kind = PoTokenErrorKind.NETWORK,
                message = "Network error calling BotGuard GenerateIT endpoint",
                cause = e,
                stage = PoTokenStage.GENERATE_IT,
            )
        }
    }

    private suspend fun runBotGuardSnapshotLocked(
        challengeDataJson: String,
        tracker: StageTracker,
    ): String {
        val view = webView ?: throw BotGuardInitException(
            message = "BotGuard WebView not initialized",
            stage = PoTokenStage.BOTGUARD_VM_INIT,
        )
        val reqId = "bg_${requestCounter.incrementAndGet()}"
        val vmReady = CompletableDeferred<Unit>()
        val snapshotDeferred = CompletableDeferred<String>()
        pendingVmReady[reqId] = vmReady
        pendingSnapshots[reqId] = snapshotDeferred
        val escapedJson = json.encodeToString(challengeDataJson)

        tracker.enter(PoTokenStage.BOTGUARD_VM_INIT)
        withContext(Dispatchers.Main.immediate) {
            view.evaluateJavascript("window.runBotGuard($escapedJson, '$reqId');", null)
        }

        // Phase 1: BotGuard VM initialization
        try {
            withTimeout(BOTGUARD_VM_INIT_TIMEOUT_MS) {
                vmReady.await()
            }
        } catch (ce: CancellationException) {
            pendingVmReady.remove(reqId)
            pendingSnapshots.remove(reqId)
            if (ce !is kotlinx.coroutines.TimeoutCancellationException) {
                throw ce
            }
            throw BotGuardInitException(
                message = "Timed out initializing BotGuard VM after ${BOTGUARD_VM_INIT_TIMEOUT_MS / 1000L}s",
                cause = ce,
                stage = PoTokenStage.BOTGUARD_VM_INIT,
            )
        } catch (e: Throwable) {
            pendingVmReady.remove(reqId)
            pendingSnapshots.remove(reqId)
            throw e.toBotGuardError(PoTokenStage.BOTGUARD_VM_INIT, "BotGuard VM initialization failed")
        }

        // Phase 2: BotGuard snapshot execution
        tracker.enter(PoTokenStage.BOTGUARD_SNAPSHOT)
        return try {
            withTimeout(BOTGUARD_SNAPSHOT_TIMEOUT_MS) {
                snapshotDeferred.await()
            }
        } catch (ce: CancellationException) {
            pendingSnapshots.remove(reqId)
            if (ce !is kotlinx.coroutines.TimeoutCancellationException) {
                throw ce
            }
            throw BotGuardChallengeException(
                message = "Timed out generating BotGuard snapshot after ${BOTGUARD_SNAPSHOT_TIMEOUT_MS / 1000L}s",
                cause = ce,
                stage = PoTokenStage.BOTGUARD_SNAPSHOT,
            )
        } catch (e: Throwable) {
            pendingSnapshots.remove(reqId)
            throw e.toBotGuardError(PoTokenStage.BOTGUARD_SNAPSHOT, "BotGuard snapshot failed")
        }
    }

    private suspend fun initializeJsMinterLocked(integrityTokenJs: String) {
        val view = webView ?: throw BotGuardInitException(
            message = "BotGuard WebView not initialized",
            stage = PoTokenStage.MINTER_INIT,
        )
        val reqId = "init_${requestCounter.incrementAndGet()}"
        val deferred = CompletableDeferred<Unit>()
        pendingMinterReady[reqId] = deferred

        withContext(Dispatchers.Main.immediate) {
            view.evaluateJavascript("window.createPoTokenMinter(null, $integrityTokenJs, '$reqId');", null)
        }
        try {
            withTimeout(MINTER_OP_TIMEOUT_MS) {
                deferred.await()
            }
        } catch (ce: CancellationException) {
            pendingMinterReady.remove(reqId)
            if (ce !is kotlinx.coroutines.TimeoutCancellationException) {
                throw ce
            }
            throw BotGuardChallengeException(
                message = "BotGuard minter initialization timed out after ${MINTER_OP_TIMEOUT_MS / 1000L}s",
                cause = ce,
                stage = PoTokenStage.MINTER_INIT,
            )
        } catch (e: Throwable) {
            pendingMinterReady.remove(reqId)
            throw e.toBotGuardError(PoTokenStage.MINTER_INIT, "BotGuard minter initialization failed")
        }
    }

    private suspend fun obtainSingleTokenLocked(
        identifier: String,
        stage: PoTokenStage,
    ): String {
        val view = webView ?: throw BotGuardInitException(
            message = "BotGuard WebView not initialized",
            stage = stage,
        )
        val idU8Js = try {
            stringToU8(identifier)
        } catch (e: PoTokenException) {
            throw BotGuardChallengeException(
                message = "Invalid PO token identifier",
                cause = e,
                stage = stage,
            )
        }
        val reqId = "tok_${requestCounter.incrementAndGet()}"
        val deferred = CompletableDeferred<String>()
        pendingPoTokens[reqId] = deferred

        withContext(Dispatchers.Main.immediate) {
            view.evaluateJavascript("window.obtainPoToken($idU8Js, '$reqId');", null)
        }
        val u8Csv = try {
            withTimeout(MINTER_OP_TIMEOUT_MS) {
                deferred.await()
            }
        } catch (ce: CancellationException) {
            pendingPoTokens.remove(reqId)
            if (ce !is kotlinx.coroutines.TimeoutCancellationException) {
                throw ce
            }
            throw BotGuardChallengeException(
                message = "PO token generation timed out during ${stage.label} after ${MINTER_OP_TIMEOUT_MS / 1000L}s",
                cause = ce,
                stage = stage,
            )
        } catch (e: Throwable) {
            pendingPoTokens.remove(reqId)
            throw e.toBotGuardError(stage, "PO token generation failed during ${stage.label}")
        }

        return try {
            u8ToBase64(u8Csv)
        } catch (e: PoTokenException) {
            throw BotGuardChallengeException(
                message = "Failed to encode minted PO token bytes",
                cause = e,
                stage = stage,
            )
        }
    }

    private suspend fun resetJsStateLocked() {
        failAllPending(
            PoTokenServiceException(
                kind = PoTokenErrorKind.SERVICE_DISCONNECTED,
                message = "BotGuard JS state reset",
                stage = PoTokenStage.IDLE,
            ),
        )
        val view = webView ?: return
        withContext(Dispatchers.Main.immediate) {
            runCatching { view.evaluateJavascript("window.resetBotGuard && window.resetBotGuard();", null) }
        }
    }

    private suspend fun destroyWebViewLocked() = withContext(Dispatchers.Main.immediate) {
        destroyWebViewOnMain()
    }

    private fun destroyWebViewOnMain() {
        failAllPending(
            PoTokenServiceException(
                kind = PoTokenErrorKind.SERVICE_DISCONNECTED,
                message = "BotGuard WebView reset",
                stage = PoTokenStage.WEBVIEW_LOAD,
            ),
        )
        activeRuntimeReadyDeferred = null
        minterInitialized = false
        pageLoaded = false
        integrityExpiresAtMs = 0L
        activeSessionFingerprint = null
        val view = webView
        webView = null
        safelyDestroyWebViewInstance(view)
    }

    private val destroyedWebViews: MutableSet<WebView> =
        java.util.Collections.synchronizedSet(
            java.util.Collections.newSetFromMap(java.util.WeakHashMap<WebView, Boolean>()),
        )

    private fun safelyDestroyWebViewInstance(view: WebView?) {
        if (view == null) return
        if (!destroyedWebViews.add(view)) return
        runCatching {
            view.stopLoading()
            view.webChromeClient = null
            // Keep a render-process-safe client during destroy so late teardown exits never crash :potoken.
            view.webViewClient = SafeTeardownWebViewClient
            view.removeJavascriptInterface(BRIDGE_NAME)
            (view.parent as? ViewGroup)?.removeView(view)
            val posted = view.post {
                runCatching { view.destroy() }
            }
            if (!posted) {
                view.destroy()
            }
        }
    }

    private fun failAllPending(error: Throwable) {
        pendingVmReady.entries.removeIf { (_, deferred) ->
            deferred.completeExceptionally(error)
            true
        }
        pendingSnapshots.entries.removeIf { (_, deferred) ->
            deferred.completeExceptionally(error)
            true
        }
        pendingMinterReady.entries.removeIf { (_, deferred) ->
            deferred.completeExceptionally(error)
            true
        }
        pendingPoTokens.entries.removeIf { (_, deferred) ->
            deferred.completeExceptionally(error)
            true
        }
    }

    private fun attachStageContext(error: Throwable, tracker: StageTracker): Throwable {
        tracker.finishCurrent()
        val timings = tracker.snapshot()
        val trace = tracker.trace()
        return when (error) {
            is BotGuardInitException -> BotGuardInitException(
                message = error.message ?: "BotGuard init failed",
                cause = error.cause ?: error,
                stage = error.stage,
                stageTimings = timings,
                errorKind = error.errorKind,
                stageTrace = trace,
            )
            is BotGuardChallengeException -> BotGuardChallengeException(
                message = error.message ?: "BotGuard challenge failed",
                cause = error.cause ?: error,
                stage = error.stage,
                stageTimings = timings,
                stageTrace = trace,
            )
            is PoTokenServiceException -> PoTokenServiceException(
                kind = error.kind,
                message = error.message ?: "PO token service error",
                cause = error.cause ?: error,
                stage = if (error.stage == PoTokenStage.IDLE) tracker.current() else error.stage,
                stageTimings = timings,
                stageTrace = trace,
            )
            else -> BotGuardChallengeException(
                message = InnerTubeLogSanitizer.sanitize(error.message).ifBlank { "BotGuard execution failed" },
                cause = error,
                stage = tracker.current(),
                stageTimings = timings,
                stageTrace = trace,
            )
        }
    }

    private fun buildSapisidHash(cookie: String, origin: String): String? =
        computeSapisidHash(cookie = cookie, origin = origin)

    private fun Throwable.toBotGuardError(stage: PoTokenStage, fallback: String): Throwable = when (this) {
        is BotGuardInitException,
        is BotGuardChallengeException,
        is PoTokenServiceException,
        -> this
        else -> BotGuardChallengeException(
            message = InnerTubeLogSanitizer.sanitize(message).ifBlank { fallback },
            cause = this,
            stage = stage,
        )
    }

    private object SafeTeardownWebViewClient : WebViewClient() {
        override fun onRenderProcessGone(
            view: WebView?,
            detail: RenderProcessGoneDetail?,
        ): Boolean = true
    }

    companion object {
        private const val TAG = "BotGuardMinter"
        const val BRIDGE_NAME = "AuraPoTokenBridge"
        private const val PO_TOKEN_ASSET = "po_token.html"
        private const val YOUTUBE_ORIGIN_URL = "https://www.youtube.com"
        private const val YOUTUBE_ORIGIN_URL_SLASH = "https://www.youtube.com/"
        internal const val ATT_GET_ORIGIN = YOUTUBE_ORIGIN_URL
        private const val ATT_GET_URL = "https://www.youtube.com/youtubei/v1/att/get"
        private const val GENERATE_IT_URL = "https://www.youtube.com/api/jnn/v1/GenerateIT"
        private const val BOTGUARD_REQUEST_KEY = "O43z0dpjhgX20SCx4KAo"

        private const val MAX_INTERPRETER_BYTES = 4 * 1024 * 1024
        private const val MAX_WEBPAGE_BYTES = 4 * 1024 * 1024
        private const val MAX_ERROR_BODY_SCAN_CHARS = 2048

        private val API_KEY_REGEX = Regex("""AIza[0-9A-Za-z_-]{20,}""")
        private val API_KEY_HEADER_REGEX = Regex("""(?i)\bX-Goog-Api-Key\s*[:=]\s*[^\r\n,;]+""")
        private val LONG_OPAQUE_TOKEN_REGEX = Regex("""[A-Za-z0-9+/_-]{48,}={0,2}""")
        private val HTML_TITLE_REGEX = Regex("""(?is)<title[^>]*>(.*?)</title>""")
        private val HTML_TAG_REGEX = Regex("""<[^>]+>""")
        private val diagnosticJson = Json { ignoreUnknownKeys = true }

        internal fun resolveAttGetClientVersion(): String = YouTubeClient.WEB_REMIX.clientVersion

        internal fun computeSapisidHash(
            cookie: String,
            origin: String,
            timestampSec: Long = System.currentTimeMillis() / 1000L,
        ): String? {
            val sapisid = cookie.split(';')
                .map { it.trim() }
                .firstNotNullOfOrNull { pair ->
                    when {
                        pair.startsWith("__Secure-3PAPISID=") -> pair.removePrefix("__Secure-3PAPISID=")
                        pair.startsWith("SAPISID=") -> pair.removePrefix("SAPISID=")
                        pair.startsWith("APISID=") -> pair.removePrefix("APISID=")
                        else -> null
                    }?.takeIf { it.isNotBlank() }
                } ?: return null

            val digest = MessageDigest.getInstance("SHA-1")
                .digest("$timestampSec $sapisid $origin".toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(it) }
            return "SAPISIDHASH ${timestampSec}_$digest"
        }

        internal fun formatSanitizedHttpError(
            endpoint: String,
            statusCode: Int,
            contentType: String?,
            rawBody: String?,
        ): String {
            val safeContentType = InnerTubeLogSanitizer.sanitize(contentType, maxLength = 64)
                .ifBlank { "none" }
            val bounded = rawBody?.take(MAX_ERROR_BODY_SCAN_CHARS).orEmpty().trim()
            val format = when {
                bounded.isEmpty() -> "EMPTY"
                safeContentType.contains("html", ignoreCase = true) || bounded.startsWith("<") -> "HTML"
                safeContentType.contains("json+protobuf", ignoreCase = true) || bounded.startsWith("[") -> "PROTOBUF_JSON"
                safeContentType.contains("json", ignoreCase = true) || bounded.startsWith("{") -> "JSON"
                else -> "TEXT"
            }

            val rawSummary = when (format) {
                "EMPTY" -> ""
                "HTML" -> {
                    val title = HTML_TITLE_REGEX.find(bounded)?.groupValues?.getOrNull(1)?.trim().orEmpty()
                    val plain = HTML_TAG_REGEX.replace(if (title.isNotBlank()) title else bounded, " ")
                    plain
                }
                "JSON" -> extractSafeJsonErrorSummary(bounded) ?: bounded
                "PROTOBUF_JSON" -> bounded
                else -> bounded
            }

            val scrubbed = scrubBotGuardSecrets(rawSummary)
            val safeDetail = InnerTubeLogSanitizer.sanitize(scrubbed, maxLength = 180)
            return buildString {
                append("YouTube ")
                append(endpoint)
                append(" returned HTTP ")
                append(statusCode)
                append(" (format=")
                append(format)
                append(", contentType=")
                append(safeContentType)
                if (safeDetail.isNotBlank()) {
                    append(", detail=")
                    append(safeDetail)
                }
                append(')')
            }
        }

        private fun extractSafeJsonErrorSummary(rawJson: String): String? = runCatching {
            val root = diagnosticJson.parseToJsonElement(rawJson).jsonObject
            val errObj = root["error"]?.let { runCatching { it.jsonObject }.getOrNull() } ?: root
            val code = errObj["code"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }
            val status = errObj["status"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }
            val msg = errObj["message"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }
            listOfNotNull(
                code?.let { "code=$it" },
                status?.let { "status=$it" },
                msg?.let { "message=$it" },
            ).takeIf { it.isNotEmpty() }?.joinToString(" ")
        }.getOrNull()

        private fun scrubBotGuardSecrets(text: String): String {
            if (text.isBlank()) return ""
            var result = API_KEY_HEADER_REGEX.replace(text, "X-Goog-Api-Key: [REDACTED]")
            result = API_KEY_REGEX.replace(result, "[REDACTED_API_KEY]")
            result = LONG_OPAQUE_TOKEN_REGEX.replace(result, "[REDACTED_TOKEN]")
            return result
        }

        // Evaluates the full runtime/bridge status JSON exposed by po_token.html.
        private const val RUNTIME_PROBE_JS =
            "(function(){try{if(typeof window.__poTokenBootStatus==='function'){return JSON.stringify(window.__poTokenBootStatus());}var b=window.$BRIDGE_NAME;var bt=typeof b;var hasB=b!==null&&b!==undefined&&(bt==='object'||bt==='function');var pingOk=false;if(hasB&&typeof b.ping==='function'){try{pingOk=b.ping()==='PONG';}catch(e){}}return JSON.stringify({ready:false,hasBridge:hasB,bridgeType:bt,bridgePingOk:pingOk,hasPingFn:hasB&&typeof b.ping==='function',hasOnReadyFn:hasB&&typeof b.onBotGuardReady==='function',hasOnSnapshotFn:hasB&&typeof b.onBotGuardSnapshot==='function',hasOnMinterReadyFn:hasB&&typeof b.onMinterReady==='function',hasOnPoTokenFn:hasB&&typeof b.onPoToken==='function',hasOnErrorFn:hasB&&typeof b.onError==='function',hasLoadBotGuard:typeof window.loadBotGuard==='function',hasSnapshot:typeof window.snapshot==='function',hasRunBotGuard:typeof window.runBotGuard==='function',hasCreatePoTokenMinter:typeof window.createPoTokenMinter==='function',hasObtainPoToken:typeof window.obtainPoToken==='function',hasResetBotGuard:typeof window.resetBotGuard==='function',allBridgeFns:false,allRuntimeFns:false,readyState:document?String(document.readyState||''):'',origin:window.location?String(window.location.origin||''):'',bootErrors:['__poTokenBootStatus missing']});}catch(err){return JSON.stringify({ready:false,hasBridge:false,bridgeType:'error',bridgePingOk:false,allBridgeFns:false,allRuntimeFns:false,bootErrors:[String(err&&err.message?err.message:err)]});}})()"

        // Stage-specific timeouts aligned with po_token.html JS timers and real network latency.
        private const val WEBVIEW_LOAD_TIMEOUT_MS = 10_000L
        private const val RUNTIME_PROBE_TIMEOUT_MS = 4_000L
        private const val RUNTIME_POLL_INTERVAL_MS = 120L
        private const val SINGLE_EVAL_TIMEOUT_MS = 2_000L
        private const val WATCH_PAGE_TIMEOUT_MS = 4_000L
        private const val ATT_GET_TIMEOUT_MS = 8_000L
        private const val INTERPRETER_FETCH_TIMEOUT_MS = 10_000L
        private const val BOTGUARD_VM_INIT_TIMEOUT_MS = 12_000L
        private const val BOTGUARD_SNAPSHOT_TIMEOUT_MS = 14_000L
        private const val GENERATE_IT_TIMEOUT_MS = 8_000L
        private const val MINTER_OP_TIMEOUT_MS = 10_000L

        private const val INTEGRITY_REFRESH_BUFFER_MS = 5 * 60_000L
        private const val MIN_INTEGRITY_TTL_SECONDS = 60L
        private const val MAX_INTEGRITY_TTL_SECONDS = 12 * 3600L
    }
}
