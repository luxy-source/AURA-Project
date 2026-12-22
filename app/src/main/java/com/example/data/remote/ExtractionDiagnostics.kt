package com.example.data.remote

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ClientAttemptRecord(
    val clientName: String,
    val profileId: String,
    val executed: Boolean,
    val outcome: String,
    val userAgentSummary: String? = null,
    val cipherSignal: Boolean = false,
    val configSignal: Boolean = false,
    val authSignal: Boolean = false,
    val poTokenSignal: Boolean = false,
)

data class ExtractionTraceRecord(
    val id: Long,
    val timestampMs: Long,
    val videoId: String,
    val requestedQuality: String,
    val success: Boolean,
    val durationMs: Long,
    val stage: StreamFailureStage?,
    val reason: String,
    val summaryMessage: String,
    val transport: StreamTransport? = null,
    val winningClient: String? = null,
    val winningProfile: String? = null,
    val winningItag: Int? = null,
    val usedAuthenticatedWatchPage: Boolean = false,
    val cipherStatus: String,
    val playerConfigStatus: String,
    val authStatus: String,
    val poTokenStatus: String,
    val clientAttempts: List<ClientAttemptRecord> = emptyList(),
    val errorCategory: StreamErrorCategory? = null,
)

object ExtractionDiagnosticsFormatter {

    fun formatTimestamp(ms: Long): String =
        SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(Date(ms))

    fun buildFullReport(
        initStatus: ExtractionInitStatus,
        sessionStatus: SanitizedSessionStatus,
        history: List<ExtractionTraceRecord>,
        logs: List<DiagnosticLogEntry>,
        clientSelection: ClientSelectionTelemetry = ClientSelectionTelemetry(),
        audioResolutionHealth: SubsystemHealthStatus = SubsystemHealthStatus.NOT_REQUIRED,
        playbackEngineHealth: SubsystemHealthStatus = SubsystemHealthStatus.UNAVAILABLE,
        lastPlaybackErrorCode: String? = null,
    ): String = buildString {
        appendLine("=== LYVORA PLAYBACK DIAGNOSTICS (SANITIZED) ===")
        appendLine("Generated: ${SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())}")
        appendLine()
        appendLine("[PIPELINE & SECURITY STATUS]")
        val authHealth = if (sessionStatus.authenticated) SubsystemHealthStatus.READY else SubsystemHealthStatus.NOT_REQUIRED
        val visitorHealth = if (sessionStatus.hasVisitorData) SubsystemHealthStatus.READY else SubsystemHealthStatus.UNAVAILABLE
        val clientSelHealth = if (clientSelection.candidates.isNotEmpty()) SubsystemHealthStatus.READY else SubsystemHealthStatus.NOT_REQUIRED
        val clientSelSummary = if (clientSelection.candidates.isNotEmpty()) {
            "${clientSelHealth.label} (candidates=${clientSelection.candidates.joinToString(",")}; rejected=${clientSelection.rejectedSummary.size})"
        } else {
            "${clientSelHealth.label} (no selection pass yet)"
        }
        val engineSummary = if (lastPlaybackErrorCode != null) {
            "${playbackEngineHealth.label} (lastError=$lastPlaybackErrorCode)"
        } else {
            playbackEngineHealth.label
        }

        appendLine("Cipher / QuackJS        : [${initStatus.cipherHealth().label}] ${initStatus.cipherSummary()}")
        appendLine("Player Config           : [${initStatus.playerConfigHealth().label}] ${initStatus.playerConfigSummary()}")
        appendLine("Authentication          : [${authHealth.label}] ${sessionStatus.toSummaryString()}")
        appendLine("Visitor Data            : [${visitorHealth.label}] ${if (sessionStatus.hasVisitorData) "PRESENT" else "UNAVAILABLE"}")
        appendLine("PO Token                : [${initStatus.poTokenHealth().label}] ${initStatus.tokenProviderStatus}")
        appendLine("PO Token Prewarm        : ${if (initStatus.tokenProviderPrewarmed) "OK" else initStatus.tokenProviderPrewarmError ?: "NOT_CONFIGURED"}")
        initStatus.poTokenTelemetry?.let { tel ->
            appendLine("BotGuard Telemetry      : ${InnerTubeLogSanitizer.sanitize(tel.toSanitizedSummary(), maxLength = 400)}")
            if (tel.firstFailingStage != com.example.data.remote.potoken.PoTokenStage.IDLE) {
                appendLine("First Failing Stage     : ${tel.firstFailingStage.label}")
            }
            if (tel.lastStageTrace.isNotBlank()) {
                appendLine("BotGuard Stage Trace    : ${InnerTubeLogSanitizer.sanitize(tel.lastStageTrace, maxLength = 360)}")
            }
            tel.lastErrorMessage?.takeIf { it.isNotBlank() }?.let { err ->
                appendLine("BotGuard Last Error     : ${InnerTubeLogSanitizer.sanitize(err, maxLength = 240)}")
            }
        }
        appendLine("Client Selection        : $clientSelSummary")
        appendLine("Audio Stream Resolution : [${audioResolutionHealth.label}]")
        appendLine("Playback Engine         : $engineSummary")
        if (!initStatus.lastInitError.isNullOrBlank()) {
            appendLine("Last Init Note          : ${InnerTubeLogSanitizer.sanitize(initStatus.lastInitError)}")
        }
        appendLine()
        appendLine("[RECENT PLAYBACK EXTRACTIONS (${history.size})]")
        if (history.isEmpty()) {
            appendLine("No extraction attempts recorded yet.")
        } else {
            history.forEachIndexed { idx, trace ->
                val catLabel = trace.errorCategory?.name ?: trace.stage?.name ?: "ERROR"
                val statusTag = if (trace.success) "SUCCESS" else "FAILED($catLabel:${trace.reason})"
                appendLine("#${idx + 1} [${formatTimestamp(trace.timestampMs)}] videoId=${trace.videoId} quality=${trace.requestedQuality} ${trace.durationMs}ms -> $statusTag")
                if (trace.success) {
                    appendLine("  Stream  : transport=${trace.transport} client=${trace.winningClient} profile=${trace.winningProfile} itag=${trace.winningItag}")
                } else {
                    appendLine("  Message : ${InnerTubeLogSanitizer.sanitize(trace.summaryMessage, maxLength = 400)}")
                }
                appendLine("  Cipher  : ${trace.cipherStatus}")
                appendLine("  Config  : ${trace.playerConfigStatus} (authWatch=${trace.usedAuthenticatedWatchPage})")
                appendLine("  Auth    : ${trace.authStatus}")
                appendLine("  PO Token: ${trace.poTokenStatus}")
                if (trace.clientAttempts.isEmpty()) {
                    appendLine("  Clients : none recorded")
                } else {
                    appendLine("  Clients (${trace.clientAttempts.size}):")
                    trace.clientAttempts.forEach { attempt ->
                        val mode = if (attempt.executed) "EXECUTED" else "SKIPPED"
                        val flags = buildList {
                            if (attempt.cipherSignal) add("CIPHER")
                            if (attempt.configSignal) add("CONFIG")
                            if (attempt.authSignal) add("AUTH")
                            if (attempt.poTokenSignal) add("PO_TOKEN")
                        }.joinToString(",").ifEmpty { "NONE" }
                        appendLine("    - ${attempt.clientName} [${attempt.profileId}] $mode flags=[$flags] -> ${InnerTubeLogSanitizer.sanitize(attempt.outcome, maxLength = 240)}")
                    }
                }
            }
        }
        appendLine()
        appendLine("[SANITIZED INNERTUBEX LOGS (${logs.size})]")
        if (logs.isEmpty()) {
            appendLine("No log events captured yet.")
        } else {
            logs.take(80).forEach { log ->
                val vid = log.videoId?.let { " videoId=$it" }.orEmpty()
                appendLine("${formatTimestamp(log.timestampMs)} ${log.level}/${log.tag}$vid: ${InnerTubeLogSanitizer.sanitize(log.message, maxLength = 400)}")
            }
        }
    }
}
