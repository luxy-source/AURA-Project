package com.example.data.remote.potoken

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger
import android.util.Log
import com.example.data.remote.InnerTubeLogSanitizer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/**
 * Main-process Messenger IPC client communicating with [PoTokenService] in the dedicated
 * `:potoken` process.
 *
 * Key guarantees:
 * - Uses separate cold-init vs warm-mint IPC timeouts justified by real BotGuard stage budgets.
 * - Tracks live `MSG_STAGE_EVENT` updates so timeouts pinpoint the exact hung stage and timings.
 * - Sends `MSG_CANCEL_REQUEST` on timeout or caller cancellation so the remote `:potoken`
 *   service immediately releases its minter mutex instead of stalling subsequent requests.
 * - Never logs raw cookies, visitorData, integrity tokens, or minted PO tokens.
 */
class RemotePoTokenMinter(
    context: Context,
) : PoTokenMinterClient {

    private val appContext = context.applicationContext
    private val bindMutex = Mutex()
    private val requestIdCounter = AtomicLong(0L)
    private val pendingReplies = ConcurrentHashMap<Long, CompletableDeferred<Bundle>>()
    private val requestStages = ConcurrentHashMap<Long, Pair<PoTokenStage, String>>()

    @Volatile
    private var serviceMessenger: Messenger? = null

    @Volatile
    private var isBound: Boolean = false

    @Volatile
    private var isMinterWarm: Boolean = false

    @Volatile
    private var connectDeferred: CompletableDeferred<Messenger>? = null

    @Volatile
    var stageListener: ((stage: PoTokenStage, timings: String, ipcConnected: Boolean) -> Unit)? = null

    @Volatile
    var stageTraceListener: ((trace: String) -> Unit)? = null

    private val replyMessenger = Messenger(
        object : Handler(Looper.getMainLooper()) {
            override fun handleMessage(msg: Message) {
                val bundle = msg.data ?: return
                val reqId = bundle.getLong(PoTokenIpcProtocol.KEY_REQUEST_ID, -1L)
                if (reqId < 0L) return

                if (msg.what == PoTokenIpcProtocol.MSG_STAGE_EVENT) {
                    val stageLabel = bundle.getString(PoTokenIpcProtocol.KEY_STAGE).orEmpty()
                    val stage = PoTokenStage.entries.firstOrNull { it.label == stageLabel } ?: PoTokenStage.IDLE
                    val timings = bundle.getString(PoTokenIpcProtocol.KEY_STAGE_TIMINGS).orEmpty()
                    val trace = bundle.getString(PoTokenIpcProtocol.KEY_STAGE_TRACE).orEmpty()
                    if (pendingReplies.containsKey(reqId)) {
                        requestStages[reqId] = stage to timings
                        if (trace.isNotBlank()) {
                            stageTraceListener?.invoke(trace)
                        }
                        stageListener?.invoke(stage, timings, serviceMessenger != null)
                    }
                    return
                }

                pendingReplies.remove(reqId)?.complete(bundle)
            }
        },
    )

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            val messenger = service?.let { Messenger(it) }
            serviceMessenger = messenger
            if (messenger != null) {
                connectDeferred?.complete(messenger)
                stageListener?.invoke(PoTokenStage.IPC_SEND, "", true)
                Log.i(TAG, "Connected to PoTokenService (:potoken)")
            } else {
                connectDeferred?.completeExceptionally(
                    PoTokenServiceException(
                        kind = PoTokenErrorKind.SERVICE_DISCONNECTED,
                        message = "PoTokenService binder was null",
                        stage = PoTokenStage.IPC_CONNECT,
                    ),
                )
            }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            Log.w(TAG, "PoTokenService disconnected (:potoken)")
            handleDisconnect("PoTokenService disconnected")
        }

        override fun onBindingDied(name: ComponentName?) {
            Log.w(TAG, "PoTokenService binding died (:potoken)")
            handleDisconnect("PoTokenService binding died")
            unbindQuietly()
        }

        override fun onNullBinding(name: ComponentName?) {
            handleDisconnect("PoTokenService returned null binding")
            unbindQuietly()
        }
    }

    override suspend fun prewarm(
        visitorData: String,
        cookie: String?,
        sessionFingerprint: String,
    ): Long {
        val args = Bundle().apply {
            putString(PoTokenIpcProtocol.KEY_VISITOR_DATA, visitorData)
            if (!cookie.isNullOrBlank()) {
                putString(PoTokenIpcProtocol.KEY_COOKIE, cookie)
            }
            putString(PoTokenIpcProtocol.KEY_SESSION_FINGERPRINT, sessionFingerprint)
        }
        val reply = sendRequest(
            what = PoTokenIpcProtocol.MSG_PREWARM_REQUEST,
            args = args,
            timeoutMs = PREWARM_TIMEOUT_MS,
        )
        isMinterWarm = reply.getBoolean(PoTokenIpcProtocol.KEY_MINTER_WARM, false)
        throwIfError(reply)
        stageListener?.invoke(
            PoTokenStage.IPC_REPLY,
            reply.getString(PoTokenIpcProtocol.KEY_STAGE_TIMINGS).orEmpty(),
            serviceMessenger != null,
        )
        return reply.getLong(PoTokenIpcProtocol.KEY_EXPIRES_AT_MS, 0L)
    }

    override suspend fun mintTokens(
        videoId: String,
        visitorData: String,
        cookie: String?,
        sessionFingerprint: String,
    ): BotGuardMintResult {
        val args = Bundle().apply {
            putString(PoTokenIpcProtocol.KEY_VIDEO_ID, videoId)
            putString(PoTokenIpcProtocol.KEY_VISITOR_DATA, visitorData)
            if (!cookie.isNullOrBlank()) {
                putString(PoTokenIpcProtocol.KEY_COOKIE, cookie)
            }
            putString(PoTokenIpcProtocol.KEY_SESSION_FINGERPRINT, sessionFingerprint)
        }
        val timeoutMs = if (isMinterWarm) MINT_WARM_TIMEOUT_MS else MINT_COLD_TIMEOUT_MS
        val reply = sendRequest(
            what = PoTokenIpcProtocol.MSG_MINT_REQUEST,
            args = args,
            timeoutMs = timeoutMs,
        )
        isMinterWarm = reply.getBoolean(PoTokenIpcProtocol.KEY_MINTER_WARM, false)
        throwIfError(reply)
        val timings = reply.getString(PoTokenIpcProtocol.KEY_STAGE_TIMINGS).orEmpty()
        val trace = reply.getString(PoTokenIpcProtocol.KEY_STAGE_TRACE).orEmpty()
        if (trace.isNotBlank()) {
            stageTraceListener?.invoke(trace)
        }
        stageListener?.invoke(PoTokenStage.IPC_REPLY, timings, serviceMessenger != null)
        return BotGuardMintResult(
            playerRequestToken = reply.getString(PoTokenIpcProtocol.KEY_PLAYER_TOKEN)?.takeIf { it.isNotBlank() },
            streamingDataToken = reply.getString(PoTokenIpcProtocol.KEY_STREAMING_TOKEN)?.takeIf { it.isNotBlank() },
            visitorData = reply.getString(PoTokenIpcProtocol.KEY_VISITOR_DATA) ?: visitorData,
            expiresAtMs = reply.getLong(PoTokenIpcProtocol.KEY_EXPIRES_AT_MS, 0L),
            userAgent = reply.getString(PoTokenIpcProtocol.KEY_USER_AGENT),
            stageTimings = timings,
            stageTrace = trace,
        )
    }

    override suspend fun invalidate() {
        isMinterWarm = false
        val messenger = serviceMessenger ?: return
        val reqId = requestIdCounter.incrementAndGet()
        val deferred = CompletableDeferred<Bundle>()
        pendingReplies[reqId] = deferred
        val msg = Message.obtain(null, PoTokenIpcProtocol.MSG_INVALIDATE_REQUEST).apply {
            replyTo = replyMessenger
            data = Bundle().apply {
                putLong(PoTokenIpcProtocol.KEY_REQUEST_ID, reqId)
            }
        }
        runCatching {
            messenger.send(msg)
            withTimeout(CONTROL_TIMEOUT_MS) { deferred.await() }
        }.onFailure {
            pendingReplies.remove(reqId)
        }
    }

    override suspend fun reset() {
        isMinterWarm = false
        val messenger = serviceMessenger ?: return
        val reqId = requestIdCounter.incrementAndGet()
        val deferred = CompletableDeferred<Bundle>()
        pendingReplies[reqId] = deferred
        val msg = Message.obtain(null, PoTokenIpcProtocol.MSG_RESET_REQUEST).apply {
            replyTo = replyMessenger
            data = Bundle().apply {
                putLong(PoTokenIpcProtocol.KEY_REQUEST_ID, reqId)
            }
        }
        runCatching {
            messenger.send(msg)
            withTimeout(CONTROL_TIMEOUT_MS) { deferred.await() }
        }.onFailure {
            pendingReplies.remove(reqId)
        }
    }

    override suspend fun close() {
        isMinterWarm = false
        handleDisconnect("RemotePoTokenMinter closed")
        withContext(Dispatchers.Main.immediate) {
            unbindQuietly()
        }
    }

    private suspend fun sendRequest(
        what: Int,
        args: Bundle,
        timeoutMs: Long,
    ): Bundle {
        stageListener?.invoke(PoTokenStage.IPC_CONNECT, "", serviceMessenger != null)
        val messenger = ensureConnected()
        val reqId = requestIdCounter.incrementAndGet()
        val deferred = CompletableDeferred<Bundle>()
        pendingReplies[reqId] = deferred
        requestStages[reqId] = PoTokenStage.IPC_SEND to ""
        args.putLong(PoTokenIpcProtocol.KEY_REQUEST_ID, reqId)

        deferred.invokeOnCompletion {
            pendingReplies.remove(reqId)
            requestStages.remove(reqId)
        }

        val message = Message.obtain(null, what).apply {
            replyTo = replyMessenger
            data = args
        }

        stageListener?.invoke(PoTokenStage.IPC_SEND, "", true)
        try {
            messenger.send(message)
        } catch (e: Throwable) {
            pendingReplies.remove(reqId)
            requestStages.remove(reqId)
            handleDisconnect("Failed to send message to PoTokenService")
            unbindQuietly()
            throw PoTokenServiceException(
                kind = PoTokenErrorKind.SERVICE_DISCONNECTED,
                message = "Could not send request to PoTokenService: ${InnerTubeLogSanitizer.sanitize(e.message)}",
                cause = e,
                stage = PoTokenStage.IPC_SEND,
            )
        }

        return try {
            withTimeout(timeoutMs) {
                deferred.await()
            }
        } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
            val (lastStage, lastTimings) = requestStages.remove(reqId) ?: (PoTokenStage.IPC_SEND to "")
            pendingReplies.remove(reqId)
            sendCancelQuietly(messenger, reqId)
            isMinterWarm = false
            val timingSuffix = if (lastTimings.isNotBlank()) " [$lastTimings]" else ""
            Log.w(TAG, "IPC request id=$reqId timed out after ${timeoutMs / 1000L}s at stage=${lastStage.label}$timingSuffix")
            throw PoTokenServiceException(
                kind = PoTokenErrorKind.TIMEOUT,
                message = "PoTokenService timed out after ${timeoutMs / 1000L}s during ${lastStage.label}$timingSuffix",
                cause = e,
                stage = lastStage,
                stageTimings = lastTimings,
            )
        } catch (ce: CancellationException) {
            pendingReplies.remove(reqId)
            requestStages.remove(reqId)
            sendCancelQuietly(messenger, reqId)
            throw ce
        } catch (e: Throwable) {
            pendingReplies.remove(reqId)
            requestStages.remove(reqId)
            throw e
        }
    }

    private fun sendCancelQuietly(messenger: Messenger, targetReqId: Long) {
        runCatching {
            val cancelMsg = Message.obtain(null, PoTokenIpcProtocol.MSG_CANCEL_REQUEST).apply {
                data = Bundle().apply {
                    putLong(PoTokenIpcProtocol.KEY_CANCEL_REQUEST_ID, targetReqId)
                }
            }
            messenger.send(cancelMsg)
        }
    }

    private suspend fun ensureConnected(): Messenger = bindMutex.withLock {
        serviceMessenger?.let { return@withLock it }

        val deferred = CompletableDeferred<Messenger>()
        connectDeferred = deferred

        val bound = withContext(Dispatchers.Main.immediate) {
            runCatching {
                val intent = Intent(appContext, PoTokenService::class.java)
                val ok = appContext.bindService(intent, serviceConnection, Context.BIND_AUTO_CREATE)
                isBound = ok
                ok
            }.getOrElse { err ->
                Log.w(TAG, "bindService failed: ${InnerTubeLogSanitizer.sanitize(err.message)}")
                false
            }
        }

        if (!bound) {
            connectDeferred = null
            throw PoTokenServiceException(
                kind = PoTokenErrorKind.SERVICE_DISCONNECTED,
                message = "Unable to bind to PoTokenService (:potoken)",
                stage = PoTokenStage.IPC_CONNECT,
            )
        }

        try {
            withTimeout(CONNECT_TIMEOUT_MS) {
                deferred.await()
            }
        } catch (e: Throwable) {
            connectDeferred = null
            withContext(Dispatchers.Main.immediate) { unbindQuietly() }
            throw if (e is PoTokenServiceException) {
                e
            } else {
                PoTokenServiceException(
                    kind = PoTokenErrorKind.TIMEOUT,
                    message = "Timed out connecting to PoTokenService (:potoken)",
                    cause = e,
                    stage = PoTokenStage.IPC_CONNECT,
                )
            }
        }
    }

    private fun handleDisconnect(reason: String) {
        isMinterWarm = false
        val err = PoTokenServiceException(
            kind = PoTokenErrorKind.SERVICE_DISCONNECTED,
            message = reason,
            stage = PoTokenStage.IPC_CONNECT,
        )
        serviceMessenger = null
        connectDeferred?.completeExceptionally(err)
        connectDeferred = null
        requestStages.clear()
        pendingReplies.entries.removeIf { (_, deferred) ->
            deferred.completeExceptionally(err)
            true
        }
        stageListener?.invoke(PoTokenStage.IDLE, "", false)
    }

    private fun unbindQuietly() {
        if (isBound) {
            isBound = false
            runCatching { appContext.unbindService(serviceConnection) }
        }
        serviceMessenger = null
        connectDeferred = null
    }

    private fun throwIfError(reply: Bundle) {
        if (reply.getBoolean(PoTokenIpcProtocol.KEY_OK, false)) return
        val kindCode = reply.getString(PoTokenIpcProtocol.KEY_ERROR_KIND)
        val kind = PoTokenErrorKind.entries.firstOrNull { it.code == kindCode }
            ?: PoTokenErrorKind.UNAVAILABLE
        val stageLabel = reply.getString(PoTokenIpcProtocol.KEY_FIRST_FAILING_STAGE)
            ?.takeIf { it.isNotBlank() }
            ?: reply.getString(PoTokenIpcProtocol.KEY_STAGE).orEmpty()
        val stage = PoTokenStage.entries.firstOrNull { it.label == stageLabel } ?: PoTokenStage.IDLE
        val timings = reply.getString(PoTokenIpcProtocol.KEY_STAGE_TIMINGS).orEmpty()
        val trace = reply.getString(PoTokenIpcProtocol.KEY_STAGE_TRACE).orEmpty()
        if (trace.isNotBlank()) {
            stageTraceListener?.invoke(trace)
        }
        val safeMessage = InnerTubeLogSanitizer.sanitize(
            reply.getString(PoTokenIpcProtocol.KEY_ERROR_MESSAGE),
            maxLength = 240,
        ).ifBlank { "PoTokenService returned error (${kind.code})" }
        throw when (kind) {
            PoTokenErrorKind.BOTGUARD_INIT,
            PoTokenErrorKind.BOTGUARD_RUNTIME_UNAVAILABLE,
            PoTokenErrorKind.JS_BRIDGE_UNAVAILABLE,
            -> BotGuardInitException(
                message = safeMessage,
                stage = stage,
                stageTimings = timings,
                errorKind = kind,
                stageTrace = trace,
            )
            PoTokenErrorKind.BOTGUARD_CHALLENGE -> BotGuardChallengeException(
                message = safeMessage,
                stage = stage,
                stageTimings = timings,
                stageTrace = trace,
            )
            else -> PoTokenServiceException(
                kind = kind,
                message = safeMessage,
                stage = stage,
                stageTimings = timings,
                stageTrace = trace,
            )
        }
    }

    companion object {
        private const val TAG = "RemotePoTokenMinter"

        // Separate IPC budgets justified by real stage limits (cold init vs warm local mint).
        private const val CONNECT_TIMEOUT_MS = 10_000L
        private const val PREWARM_TIMEOUT_MS = 45_000L
        private const val MINT_COLD_TIMEOUT_MS = 50_000L
        private const val MINT_WARM_TIMEOUT_MS = 18_000L
        private const val CONTROL_TIMEOUT_MS = 5_000L
    }
}
