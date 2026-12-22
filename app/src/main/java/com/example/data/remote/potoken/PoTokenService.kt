package com.example.data.remote.potoken

import android.app.Service
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger
import android.util.Log
import com.example.data.remote.InnerTubeLogSanitizer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

/**
 * Dedicated background service running in the isolated `:potoken` process so the BotGuard
 * WebView runtime never shares heap/renderer failure domains with the main playback process.
 *
 * Reliability & security:
 * - Registered with `android:exported="false"` in `AndroidManifest.xml`.
 * - Communicates strictly via in-app Messenger IPC.
 * - Supports `MSG_CANCEL_REQUEST` so a client timeout immediately cancels the orphaned
 *   coroutine and frees `BotGuardPoTokenMinter`'s mutex for subsequent requests.
 * - Streams sanitized `MSG_STAGE_EVENT` progress updates back to the caller.
 * - Never logs raw cookies, SAPISID, integrity tokens, or minted PO tokens.
 */
class PoTokenService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeJobs = ConcurrentHashMap<Long, Job>()
    private lateinit var minter: BotGuardPoTokenMinter
    private lateinit var incomingMessenger: Messenger

    override fun onCreate() {
        super.onCreate()
        AndroidContextProvider.init(applicationContext)
        com.example.AuraApplication.ensurePoTokenDataDir()
        minter = BotGuardPoTokenMinter(applicationContext)
        incomingMessenger = Messenger(IncomingHandler(Looper.getMainLooper()))
        Log.i(TAG, "PoTokenService started in isolated :potoken process")
    }

    override fun onBind(intent: Intent?): IBinder {
        Log.d(TAG, "PoTokenService onBind()")
        return incomingMessenger.binder
    }

    override fun onDestroy() {
        activeJobs.entries.removeIf { (_, job) ->
            job.cancel()
            true
        }
        val toClose = minter
        serviceScope.launch {
            runCatching { toClose.close() }
        }.invokeOnCompletion {
            serviceScope.cancel()
        }
        Log.i(TAG, "PoTokenService destroyed")
        super.onDestroy()
    }

    private inner class IncomingHandler(looper: Looper) : Handler(looper) {
        override fun handleMessage(msg: Message) {
            val data = msg.data ?: Bundle.EMPTY
            val requestId = data.getLong(PoTokenIpcProtocol.KEY_REQUEST_ID, -1L)

            if (msg.what == PoTokenIpcProtocol.MSG_CANCEL_REQUEST) {
                val cancelTarget = data.getLong(PoTokenIpcProtocol.KEY_CANCEL_REQUEST_ID, -1L)
                if (cancelTarget >= 0L) {
                    val canceled = activeJobs.remove(cancelTarget)
                    if (canceled != null) {
                        canceled.cancel()
                        Log.i(TAG, "Canceled in-flight PO token request id=$cancelTarget")
                    }
                }
                return
            }

            val replyTo = msg.replyTo ?: return
            when (msg.what) {
                PoTokenIpcProtocol.MSG_PREWARM_REQUEST -> handlePrewarm(replyTo, requestId, data)
                PoTokenIpcProtocol.MSG_MINT_REQUEST -> handleMint(replyTo, requestId, data)
                PoTokenIpcProtocol.MSG_INVALIDATE_REQUEST -> handleInvalidate(replyTo, requestId)
                PoTokenIpcProtocol.MSG_RESET_REQUEST -> handleReset(replyTo, requestId)
                else -> super.handleMessage(msg)
            }
        }
    }

    private fun handlePrewarm(replyTo: Messenger, requestId: Long, data: Bundle) {
        val visitorData = data.getString(PoTokenIpcProtocol.KEY_VISITOR_DATA).orEmpty()
        val cookie = data.getString(PoTokenIpcProtocol.KEY_COOKIE)
        val sessionFp = data.getString(PoTokenIpcProtocol.KEY_SESSION_FINGERPRINT).orEmpty()
        Log.d(TAG, "IPC recv PREWARM id=$requestId auth=${!cookie.isNullOrBlank()}")

        val job = serviceScope.launch {
            val bundle = Bundle().apply {
                putLong(PoTokenIpcProtocol.KEY_REQUEST_ID, requestId)
            }
            try {
                val (expiresAt, timings) = minter.prewarm(
                    visitorData = visitorData,
                    cookie = cookie,
                    sessionFingerprint = sessionFp,
                    onStage = { stage, stageTimings, stageTrace ->
                        sendStageEvent(replyTo, requestId, stage, stageTimings, stageTrace)
                    },
                )
                bundle.putBoolean(PoTokenIpcProtocol.KEY_OK, true)
                bundle.putLong(PoTokenIpcProtocol.KEY_EXPIRES_AT_MS, expiresAt)
                bundle.putString(PoTokenIpcProtocol.KEY_STAGE, PoTokenStage.IPC_REPLY.label)
                bundle.putString(PoTokenIpcProtocol.KEY_STAGE_TIMINGS, timings)
                bundle.putBoolean(PoTokenIpcProtocol.KEY_MINTER_WARM, true)
                sendReply(replyTo, PoTokenIpcProtocol.MSG_PREWARM_RESPONSE, bundle)
            } catch (_: CancellationException) {
                Log.d(TAG, "PREWARM id=$requestId canceled")
            } catch (e: Throwable) {
                populateError(bundle, e)
                sendReply(replyTo, PoTokenIpcProtocol.MSG_PREWARM_RESPONSE, bundle)
            } finally {
                activeJobs.remove(requestId)
            }
        }
        activeJobs[requestId] = job
    }

    private fun handleMint(replyTo: Messenger, requestId: Long, data: Bundle) {
        val videoId = data.getString(PoTokenIpcProtocol.KEY_VIDEO_ID).orEmpty()
        val visitorData = data.getString(PoTokenIpcProtocol.KEY_VISITOR_DATA).orEmpty()
        val cookie = data.getString(PoTokenIpcProtocol.KEY_COOKIE)
        val sessionFp = data.getString(PoTokenIpcProtocol.KEY_SESSION_FINGERPRINT).orEmpty()
        val warm = minter.isMinterWarmFor(sessionFp)
        Log.d(TAG, "IPC recv MINT id=$requestId warm=$warm auth=${!cookie.isNullOrBlank()}")

        val job = serviceScope.launch {
            val bundle = Bundle().apply {
                putLong(PoTokenIpcProtocol.KEY_REQUEST_ID, requestId)
            }
            try {
                val result = minter.mintTokens(
                    videoId = videoId,
                    visitorData = visitorData,
                    cookie = cookie,
                    sessionFingerprint = sessionFp,
                    onStage = { stage, stageTimings, stageTrace ->
                        sendStageEvent(replyTo, requestId, stage, stageTimings, stageTrace)
                    },
                )
                bundle.putBoolean(PoTokenIpcProtocol.KEY_OK, true)
                bundle.putString(PoTokenIpcProtocol.KEY_PLAYER_TOKEN, result.playerRequestToken)
                bundle.putString(PoTokenIpcProtocol.KEY_STREAMING_TOKEN, result.streamingDataToken)
                bundle.putString(PoTokenIpcProtocol.KEY_VISITOR_DATA, result.visitorData)
                bundle.putLong(PoTokenIpcProtocol.KEY_EXPIRES_AT_MS, result.expiresAtMs)
                bundle.putString(PoTokenIpcProtocol.KEY_USER_AGENT, result.userAgent)
                bundle.putString(PoTokenIpcProtocol.KEY_STAGE, PoTokenStage.IPC_REPLY.label)
                bundle.putString(PoTokenIpcProtocol.KEY_STAGE_TIMINGS, result.stageTimings)
                bundle.putString(PoTokenIpcProtocol.KEY_STAGE_TRACE, result.stageTrace)
                bundle.putBoolean(PoTokenIpcProtocol.KEY_MINTER_WARM, true)
                sendReply(replyTo, PoTokenIpcProtocol.MSG_MINT_RESPONSE, bundle)
            } catch (_: CancellationException) {
                Log.d(TAG, "MINT id=$requestId canceled")
            } catch (e: Throwable) {
                populateError(bundle, e)
                sendReply(replyTo, PoTokenIpcProtocol.MSG_MINT_RESPONSE, bundle)
            } finally {
                activeJobs.remove(requestId)
            }
        }
        activeJobs[requestId] = job
    }

    private fun handleInvalidate(replyTo: Messenger, requestId: Long) {
        serviceScope.launch {
            runCatching { minter.invalidate() }
            val bundle = Bundle().apply {
                putLong(PoTokenIpcProtocol.KEY_REQUEST_ID, requestId)
                putBoolean(PoTokenIpcProtocol.KEY_OK, true)
                putBoolean(PoTokenIpcProtocol.KEY_MINTER_WARM, false)
            }
            sendReply(replyTo, PoTokenIpcProtocol.MSG_INVALIDATE_RESPONSE, bundle)
        }
    }

    private fun handleReset(replyTo: Messenger, requestId: Long) {
        activeJobs.entries.removeIf { (_, job) ->
            job.cancel()
            true
        }
        serviceScope.launch {
            runCatching { minter.reset() }
            val bundle = Bundle().apply {
                putLong(PoTokenIpcProtocol.KEY_REQUEST_ID, requestId)
                putBoolean(PoTokenIpcProtocol.KEY_OK, true)
                putBoolean(PoTokenIpcProtocol.KEY_MINTER_WARM, false)
            }
            sendReply(replyTo, PoTokenIpcProtocol.MSG_RESET_RESPONSE, bundle)
        }
    }

    private fun populateError(bundle: Bundle, error: Throwable) {
        val kind = when (error) {
            is BotGuardInitException -> error.errorKind
            is BotGuardChallengeException -> PoTokenErrorKind.BOTGUARD_CHALLENGE
            is PoTokenServiceException -> error.kind
            else -> PoTokenErrorKind.UNAVAILABLE
        }
        val stage = when (error) {
            is BotGuardInitException -> error.stage
            is BotGuardChallengeException -> error.stage
            is PoTokenServiceException -> error.stage
            else -> PoTokenStage.IDLE
        }
        val timings = when (error) {
            is BotGuardInitException -> error.stageTimings
            is BotGuardChallengeException -> error.stageTimings
            is PoTokenServiceException -> error.stageTimings
            else -> ""
        }
        val trace = when (error) {
            is BotGuardInitException -> error.stageTrace
            is BotGuardChallengeException -> error.stageTrace
            is PoTokenServiceException -> error.stageTrace
            else -> ""
        }
        val safeMsg = InnerTubeLogSanitizer.sanitize(error.message, maxLength = 240)
            .ifBlank { error::class.simpleName ?: "BotGuard error" }
        bundle.putBoolean(PoTokenIpcProtocol.KEY_OK, false)
        bundle.putString(PoTokenIpcProtocol.KEY_ERROR_KIND, kind.code)
        bundle.putString(PoTokenIpcProtocol.KEY_ERROR_MESSAGE, safeMsg)
        bundle.putString(PoTokenIpcProtocol.KEY_STAGE, stage.label)
        bundle.putString(PoTokenIpcProtocol.KEY_FIRST_FAILING_STAGE, stage.label)
        bundle.putString(PoTokenIpcProtocol.KEY_STAGE_TIMINGS, timings)
        bundle.putString(PoTokenIpcProtocol.KEY_STAGE_TRACE, trace)
        bundle.putBoolean(PoTokenIpcProtocol.KEY_MINTER_WARM, false)
        Log.w(TAG, "PoTokenService error kind=${kind.code} firstFail=${stage.label}: $safeMsg [$timings] trace=[$trace]")
    }

    private fun sendStageEvent(
        replyTo: Messenger,
        requestId: Long,
        stage: PoTokenStage,
        timings: String,
        trace: String,
    ) {
        val bundle = Bundle().apply {
            putLong(PoTokenIpcProtocol.KEY_REQUEST_ID, requestId)
            putString(PoTokenIpcProtocol.KEY_STAGE, stage.label)
            putString(PoTokenIpcProtocol.KEY_STAGE_TIMINGS, timings)
            putString(PoTokenIpcProtocol.KEY_STAGE_TRACE, trace)
        }
        sendReply(replyTo, PoTokenIpcProtocol.MSG_STAGE_EVENT, bundle)
    }

    private fun sendReply(replyTo: Messenger, what: Int, data: Bundle) {
        runCatching {
            val reply = Message.obtain(null, what).apply {
                this.data = data
            }
            replyTo.send(reply)
        }.onFailure {
            Log.d(TAG, "Failed to send IPC reply what=$what (client disconnected)")
        }
    }

    companion object {
        private const val TAG = "PoTokenService"
    }
}
