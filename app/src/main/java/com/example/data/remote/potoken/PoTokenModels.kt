package com.example.data.remote.potoken

import java.security.MessageDigest

/**
 * Fine-grained stage markers for every step of the Android BotGuard / PO Token pipeline.
 * Contains zero cookies, tokens, challenge payloads, or user data.
 */
enum class PoTokenStage(val label: String) {
    IDLE("IDLE"),
    IPC_CONNECT("IPC_CONNECT"),
    IPC_SEND("IPC_SEND"),
    WEBVIEW_CREATE("WEBVIEW_CREATE"),
    WEBVIEW_CREATED("WEBVIEW_CREATED"),
    BRIDGE_REGISTERED("BRIDGE_REGISTERED"),
    HTML_LOAD_STARTED("HTML_LOAD_STARTED"),
    HTML_PAGE_FINISHED("HTML_PAGE_FINISHED"),
    BRIDGE_PING_SUCCESS("BRIDGE_PING_SUCCESS"),
    JS_RUNTIME_READY("JS_RUNTIME_READY"),
    WEBVIEW_LOAD("WEBVIEW_LOAD"),
    WATCH_PAGE_FETCH("WATCH_PAGE_FETCH"),
    ATT_GET("ATT_GET"),
    INTERPRETER_FETCH("INTERPRETER_FETCH"),
    CHALLENGE_PARSE("CHALLENGE_PARSE"),
    BOTGUARD_INTERPRETER_READY("BOTGUARD_INTERPRETER_READY"),
    BOTGUARD_VM_INIT("BOTGUARD_VM_INIT"),
    BOTGUARD_VM_READY("BOTGUARD_VM_READY"),
    BOTGUARD_SNAPSHOT("BOTGUARD_SNAPSHOT"),
    BOTGUARD_SNAPSHOT_READY("BOTGUARD_SNAPSHOT_READY"),
    GENERATE_IT("GENERATE_IT"),
    GENERATE_IT_SUCCESS("GENERATE_IT_SUCCESS"),
    INTEGRITY_PARSE("INTEGRITY_PARSE"),
    INTEGRITY_TOKEN_READY("INTEGRITY_TOKEN_READY"),
    MINTER_INIT("MINTER_INIT"),
    PO_TOKEN_MINTER_READY("PO_TOKEN_MINTER_READY"),
    TOKEN_MINT_PLAYER("TOKEN_MINT_PLAYER"),
    TOKEN_MINT_STREAM("TOKEN_MINT_STREAM"),
    PO_TOKEN_GENERATION_SUCCESS("PO_TOKEN_GENERATION_SUCCESS"),
    IPC_REPLY("IPC_REPLY"),
}

/**
 * Lifecycle & health state reported by the Android BotGuard PO Token pipeline.
 * Never contains raw tokens, cookies, SAPISID, or challenge payloads.
 */
enum class BotGuardRuntimeStatus(val label: String) {
    UNINITIALIZED("UNINITIALIZED"),
    PREWARMING("PREWARMING"),
    READY("READY"),
    CHALLENGE_FAILED("CHALLENGE_FAILED"),
    INIT_FAILED("INIT_FAILED"),
    WEBVIEW_ERROR("WEBVIEW_ERROR"),
    SERVICE_UNAVAILABLE("SERVICE_UNAVAILABLE"),
    COOLDOWN("COOLDOWN"),
    CLOSED("CLOSED"),
}

/**
 * Sanitized error categories returned by [BotGuardPoTokenMinter] and [PoTokenService]
 * over Messenger IPC so [com.example.data.remote.AudioStreamResolver] can classify
 * BotGuard failures accurately without confusing them with player cipher or auth failures.
 */
enum class PoTokenErrorKind(val code: String) {
    NONE("NONE"),
    BOTGUARD_INIT("BOTGUARD_INIT"),
    BOTGUARD_RUNTIME_UNAVAILABLE("BOTGUARD_RUNTIME_UNAVAILABLE"),
    JS_BRIDGE_UNAVAILABLE("JS_BRIDGE_UNAVAILABLE"),
    BOTGUARD_CHALLENGE("BOTGUARD_CHALLENGE"),
    WEBVIEW_CRASH("WEBVIEW_CRASH"),
    SERVICE_DISCONNECTED("SERVICE_DISCONNECTED"),
    NETWORK("NETWORK"),
    TIMEOUT("TIMEOUT"),
    UNAVAILABLE("UNAVAILABLE"),
}

class BotGuardInitException(
    message: String,
    cause: Throwable? = null,
    val stage: PoTokenStage = PoTokenStage.WEBVIEW_LOAD,
    val stageTimings: String = "",
    val errorKind: PoTokenErrorKind = PoTokenErrorKind.BOTGUARD_INIT,
    val stageTrace: String = "",
) : IllegalStateException(message, cause)

class BotGuardChallengeException(
    message: String,
    cause: Throwable? = null,
    val stage: PoTokenStage = PoTokenStage.BOTGUARD_SNAPSHOT,
    val stageTimings: String = "",
    val stageTrace: String = "",
) : IllegalStateException(message, cause)

class PoTokenServiceException(
    val kind: PoTokenErrorKind,
    message: String,
    cause: Throwable? = null,
    val stage: PoTokenStage = PoTokenStage.IDLE,
    val stageTimings: String = "",
    val stageTrace: String = "",
) : IllegalStateException(message, cause)

data class BotGuardMintResult(
    val playerRequestToken: String?,
    val streamingDataToken: String?,
    val visitorData: String,
    val expiresAtMs: Long,
    val userAgent: String? = null,
    val stageTimings: String = "",
    val stageTrace: String = "",
)

/**
 * Sanitized diagnostics snapshot exported to [com.example.data.remote.ExtractionInitStatus]
 * and the Diagnostics bottom sheet.
 */
data class PoTokenProviderTelemetry(
    val runtimeStatus: BotGuardRuntimeStatus = BotGuardRuntimeStatus.UNINITIALIZED,
    val lastErrorKind: PoTokenErrorKind = PoTokenErrorKind.NONE,
    val lastErrorMessage: String? = null,
    val cachedTokenCount: Int = 0,
    val activeCooldownRemainingMs: Long = 0L,
    val integrityExpiresAtMs: Long = 0L,
    val mintSuccessCount: Int = 0,
    val mintFailureCount: Int = 0,
    val usesRemoteProcess: Boolean = true,
    val lastStage: PoTokenStage = PoTokenStage.IDLE,
    val firstFailingStage: PoTokenStage = PoTokenStage.IDLE,
    val lastStageTimings: String = "",
    val lastStageTrace: String = "",
    val ipcConnected: Boolean = false,
) {
    fun toSanitizedSummary(): String = buildString {
        append(runtimeStatus.label)
        append(" (remoteProcess=")
        append(usesRemoteProcess)
        append(", ipc=")
        append(if (ipcConnected) "CONNECTED" else "IDLE")
        append(", stage=")
        append(lastStage.label)
        if (firstFailingStage != PoTokenStage.IDLE) {
            append(", firstFail=")
            append(firstFailingStage.label)
        }
        append(", cached=")
        append(cachedTokenCount)
        append(", ok=")
        append(mintSuccessCount)
        append(", fail=")
        append(mintFailureCount)
        if (activeCooldownRemainingMs > 0L) {
            append(", cooldown=${activeCooldownRemainingMs / 1000L}s")
        }
        if (integrityExpiresAtMs > 0L) {
            val remainSec = ((integrityExpiresAtMs - System.currentTimeMillis()) / 1000L).coerceAtLeast(0L)
            append(", integrityTtl=${remainSec}s")
        }
        if (lastErrorKind != PoTokenErrorKind.NONE) {
            append(", lastErr=${lastErrorKind.code}")
        }
        if (lastStageTimings.isNotBlank()) {
            append(", timings=[$lastStageTimings]")
        }
        if (lastStageTrace.isNotBlank()) {
            append(", trace=[$lastStageTrace]")
        }
        append(')')
    }
}

/**
 * Shared Messenger IPC protocol constants between [RemotePoTokenMinter] and [PoTokenService].
 */
object PoTokenIpcProtocol {
    const val MSG_MINT_REQUEST = 1001
    const val MSG_MINT_RESPONSE = 1002
    const val MSG_PREWARM_REQUEST = 1003
    const val MSG_PREWARM_RESPONSE = 1004
    const val MSG_INVALIDATE_REQUEST = 1005
    const val MSG_INVALIDATE_RESPONSE = 1006
    const val MSG_RESET_REQUEST = 1007
    const val MSG_RESET_RESPONSE = 1008
    const val MSG_CANCEL_REQUEST = 1009
    const val MSG_STAGE_EVENT = 1010

    const val KEY_REQUEST_ID = "req_id"
    const val KEY_CANCEL_REQUEST_ID = "cancel_req_id"
    const val KEY_VIDEO_ID = "video_id"
    const val KEY_VISITOR_DATA = "visitor_data"
    const val KEY_COOKIE = "cookie"
    const val KEY_SESSION_FINGERPRINT = "session_fp"

    const val KEY_OK = "ok"
    const val KEY_PLAYER_TOKEN = "player_token"
    const val KEY_STREAMING_TOKEN = "streaming_token"
    const val KEY_EXPIRES_AT_MS = "expires_at_ms"
    const val KEY_USER_AGENT = "user_agent"
    const val KEY_ERROR_KIND = "error_kind"
    const val KEY_ERROR_MESSAGE = "error_message"
    const val KEY_STAGE = "stage"
    const val KEY_FIRST_FAILING_STAGE = "first_failing_stage"
    const val KEY_STAGE_TIMINGS = "stage_timings"
    const val KEY_STAGE_TRACE = "stage_trace"
    const val KEY_MINTER_WARM = "minter_warm"

    /**
     * Computes a non-reversible SHA-256 fingerprint for session isolation and cache keys
     * so raw cookies / visitorData never appear in logs or map debug strings.
     */
    fun sessionFingerprint(visitorData: String, cookie: String?): String {
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update(visitorData.toByteArray(Charsets.UTF_8))
        digest.update(0)
        if (!cookie.isNullOrBlank()) {
            digest.update(cookie.toByteArray(Charsets.UTF_8))
        }
        return digest.digest().take(8).joinToString("") { "%02x".format(it) }
    }
}

/**
 * Internal minter contract allowing [AndroidTokenProvider] to run against [RemotePoTokenMinter]
 * in production and a deterministic fake minter in JVM unit tests.
 */
interface PoTokenMinterClient {
    suspend fun prewarm(
        visitorData: String,
        cookie: String?,
        sessionFingerprint: String,
    ): Long

    suspend fun mintTokens(
        videoId: String,
        visitorData: String,
        cookie: String?,
        sessionFingerprint: String,
    ): BotGuardMintResult

    suspend fun invalidate()

    suspend fun reset()

    suspend fun close()
}
