package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.example.data.remote.ClientAttemptRecord
import com.example.data.remote.ClientSelectionTelemetry
import com.example.data.remote.DiagnosticLogEntry
import com.example.data.remote.ExtractionDiagnosticsFormatter
import com.example.data.remote.ExtractionInitStatus
import com.example.data.remote.ExtractionTraceRecord
import com.example.data.remote.SanitizedSessionStatus
import com.example.data.remote.SubsystemHealthStatus
import com.example.ui.theme.AuraTheme
import com.example.ui.theme.DeepCharcoal
import com.example.ui.theme.EmeraldAurora
import com.example.ui.theme.SubtleCyan
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary
import com.example.ui.theme.VelvetRose

private enum class DiagnosticsFilter { ALL, ATTEMPTS, LOGS }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaybackDiagnosticsBottomSheet(
    initStatus: ExtractionInitStatus,
    sessionStatus: SanitizedSessionStatus,
    extractionHistory: List<ExtractionTraceRecord>,
    diagnosticLogs: List<DiagnosticLogEntry>,
    onBuildCopyReport: () -> String,
    onCopiedReport: () -> Unit,
    onClearDiagnostics: () -> Unit,
    onDismiss: () -> Unit,
    clientSelection: ClientSelectionTelemetry = ClientSelectionTelemetry(),
    audioResolutionHealth: SubsystemHealthStatus = SubsystemHealthStatus.NOT_REQUIRED,
    playbackEngineHealth: SubsystemHealthStatus = SubsystemHealthStatus.UNAVAILABLE,
    lastPlaybackErrorCode: String? = null,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val clipboard = LocalClipboardManager.current
    val palette = AuraTheme.glass.palette
    var filter by remember { mutableStateOf(DiagnosticsFilter.ALL) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = DeepCharcoal,
        contentColor = TextPrimary,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.88f)
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .testTag("playback_diagnostics_sheet"),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.BugReport,
                    contentDescription = null,
                    tint = palette.tertiary,
                    modifier = Modifier.size(24.dp),
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Playback Diagnostics",
                        style = MaterialTheme.typography.headlineMedium,
                        color = TextPrimary,
                    )
                    Text(
                        text = "Sanitized extraction, cipher, config & PO-token telemetry",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                }
                IconButton(
                    onClick = {
                        clipboard.setText(AnnotatedString(onBuildCopyReport()))
                        onCopiedReport()
                    },
                    modifier = Modifier.testTag("diagnostics_copy_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ContentCopy,
                        contentDescription = "Copy sanitized diagnostic report",
                        tint = SubtleCyan,
                        modifier = Modifier.size(20.dp),
                    )
                }
                IconButton(
                    onClick = onClearDiagnostics,
                    modifier = Modifier.testTag("diagnostics_clear_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteSweep,
                        contentDescription = "Clear diagnostic history",
                        tint = TextSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                LiquidGlassPill(
                    text = "Overview (${extractionHistory.size})",
                    selected = filter == DiagnosticsFilter.ALL,
                    onClick = { filter = DiagnosticsFilter.ALL },
                )
                LiquidGlassPill(
                    text = "Clients (${extractionHistory.sumOf { it.clientAttempts.size }})",
                    selected = filter == DiagnosticsFilter.ATTEMPTS,
                    onClick = { filter = DiagnosticsFilter.ATTEMPTS },
                )
                LiquidGlassPill(
                    text = "Logs (${diagnosticLogs.size})",
                    selected = filter == DiagnosticsFilter.LOGS,
                    onClick = { filter = DiagnosticsFilter.LOGS },
                )
            }

            Spacer(Modifier.height(12.dp))

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                // Sanitization Guarantee & Pipeline Status Card
                if (filter == DiagnosticsFilter.ALL) {
                    item(key = "pipeline_status") {
                        PipelineStatusCard(
                            initStatus = initStatus,
                            sessionStatus = sessionStatus,
                            clientSelection = clientSelection,
                            audioResolutionHealth = audioResolutionHealth,
                            playbackEngineHealth = playbackEngineHealth,
                            lastPlaybackErrorCode = lastPlaybackErrorCode,
                        )
                    }
                }

                // Extraction Attempts Section
                if (filter == DiagnosticsFilter.ALL || filter == DiagnosticsFilter.ATTEMPTS) {
                    if (extractionHistory.isEmpty()) {
                        item(key = "empty_attempts") {
                            EmptyDiagnosticCard(
                                title = "No Playback Attempts Recorded",
                                body = "Play any YouTube Music track to capture per-client extraction diagnostics, cipher checks, player config status, and PO-token behavior.",
                            )
                        }
                    } else {
                        items(
                            items = extractionHistory,
                            key = { "trace_${it.id}" },
                        ) { trace ->
                            ExtractionTraceCard(
                                trace = trace,
                                defaultExpanded = trace.id == extractionHistory.firstOrNull()?.id,
                            )
                        }
                    }
                }

                // Sanitized InnerTubeX Internal Log Stream
                if (filter == DiagnosticsFilter.ALL || filter == DiagnosticsFilter.LOGS) {
                    item(key = "logs_header") {
                        Text(
                            text = "Sanitized Runtime Logs (${diagnosticLogs.size})",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                    if (diagnosticLogs.isEmpty()) {
                        item(key = "empty_logs") {
                            EmptyDiagnosticCard(
                                title = "No Runtime Logs Yet",
                                body = "InnerTubeX cipher, config parser, and extraction events will appear here automatically.",
                            )
                        }
                    } else {
                        itemsIndexed(
                            items = diagnosticLogs.take(80),
                            key = { idx, log -> "log_${idx}_${log.timestampMs}_${log.tag}" },
                        ) { _, log ->
                            DiagnosticLogRow(log = log)
                        }
                    }
                }

                item(key = "bottom_spacer") {
                    Spacer(Modifier.height(20.dp))
                }
            }
        }
    }
}

@Composable
private fun PipelineStatusCard(
    initStatus: ExtractionInitStatus,
    sessionStatus: SanitizedSessionStatus,
    clientSelection: ClientSelectionTelemetry,
    audioResolutionHealth: SubsystemHealthStatus,
    playbackEngineHealth: SubsystemHealthStatus,
    lastPlaybackErrorCode: String?,
) {
    val authHealth = if (sessionStatus.authenticated) SubsystemHealthStatus.READY else SubsystemHealthStatus.NOT_REQUIRED
    val visitorHealth = if (sessionStatus.hasVisitorData) SubsystemHealthStatus.READY else SubsystemHealthStatus.UNAVAILABLE
    val clientSelHealth = if (clientSelection.candidates.isNotEmpty()) SubsystemHealthStatus.READY else SubsystemHealthStatus.NOT_REQUIRED
    val clientSelValue = if (clientSelection.candidates.isNotEmpty()) {
        "candidates=${clientSelection.candidates.joinToString(", ")} (rejected=${clientSelection.rejectedSummary.size})"
    } else {
        "Waiting for first extraction"
    }
    val engineValue = if (lastPlaybackErrorCode != null) {
        "Last error: $lastPlaybackErrorCode"
    } else if (playbackEngineHealth == SubsystemHealthStatus.READY) {
        "Media3 ExoPlayer connected"
    } else {
        "Service not connected yet"
    }

    LiquidGlassCard(
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.Shield,
                    contentDescription = null,
                    tint = EmeraldAurora,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Pipeline & Security Status (Redacted)",
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary,
                )
            }
            SubsystemStatusRow("Cipher", initStatus.cipherHealth(), initStatus.cipherSummary())
            SubsystemStatusRow("Player Config", initStatus.playerConfigHealth(), initStatus.playerConfigSummary())
            SubsystemStatusRow("Authentication", authHealth, sessionStatus.toSummaryString())
            SubsystemStatusRow("Visitor Data", visitorHealth, if (sessionStatus.hasVisitorData) "PRESENT" else "UNAVAILABLE")
            val poTokenDetail = initStatus.poTokenTelemetry?.let { tel ->
                buildString {
                    append(initStatus.tokenProviderStatus)
                    append("\nBotGuard: ")
                    append(tel.toSanitizedSummary())
                    tel.lastErrorMessage?.takeIf { it.isNotBlank() }?.let { err ->
                        append("\nLast error: ")
                        append(com.example.data.remote.InnerTubeLogSanitizer.sanitize(err, maxLength = 180))
                    }
                }
            } ?: initStatus.tokenProviderStatus
            SubsystemStatusRow("PO Token", initStatus.poTokenHealth(), poTokenDetail)
            SubsystemStatusRow("Client Selection", clientSelHealth, clientSelValue)
            SubsystemStatusRow("Stream Resolution", audioResolutionHealth, "Last InnerTubeX extract result")
            SubsystemStatusRow("Playback Engine", playbackEngineHealth, engineValue)
            if (!initStatus.lastInitError.isNullOrBlank()) {
                Text(
                    text = "Init note: ${initStatus.lastInitError}",
                    style = MaterialTheme.typography.bodySmall,
                    color = VelvetRose,
                )
            }
        }
    }
}

@Composable
private fun SubsystemStatusRow(
    label: String,
    status: SubsystemHealthStatus,
    detail: String,
) {
    val badgeColor = when (status) {
        SubsystemHealthStatus.READY -> EmeraldAurora
        SubsystemHealthStatus.NOT_REQUIRED -> SubtleCyan
        SubsystemHealthStatus.NOT_CONFIGURED -> TextSecondary
        SubsystemHealthStatus.UNAVAILABLE,
        SubsystemHealthStatus.AUTHENTICATION_REQUIRED,
        SubsystemHealthStatus.FAILED,
        -> VelvetRose
    }
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = TextSecondary,
            )
            Text(
                text = status.label,
                style = MaterialTheme.typography.labelSmall,
                color = badgeColor,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(badgeColor.copy(alpha = 0.14f))
                    .padding(horizontal = 8.dp, vertical = 2.dp),
            )
        }
        Text(
            text = detail,
            style = MaterialTheme.typography.bodySmall,
            color = TextPrimary,
        )
    }
}

@Composable
private fun StatusKeyValueRow(
    label: String,
    value: String,
    ok: Boolean,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = TextSecondary,
            modifier = Modifier.width(116.dp),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = if (ok) TextPrimary else VelvetRose,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun ExtractionTraceCard(
    trace: ExtractionTraceRecord,
    defaultExpanded: Boolean,
) {
    var expanded by remember(trace.id) { mutableStateOf(defaultExpanded) }
    val statusColor = if (trace.success) EmeraldAurora else VelvetRose
    val executedCount = trace.clientAttempts.count { it.executed }
    val skippedCount = trace.clientAttempts.count { !it.executed }

    LiquidGlassCard(
        shape = RoundedCornerShape(18.dp),
        tintColor = if (trace.success) EmeraldAurora.copy(alpha = 0.08f) else VelvetRose.copy(alpha = 0.14f),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = if (trace.success) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                    contentDescription = null,
                    tint = statusColor,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (trace.success) {
                            "${trace.videoId} · ${trace.transport?.badge ?: "STREAM"} (${trace.winningClient})"
                        } else {
                            val cat = trace.errorCategory?.name ?: trace.stage?.label ?: "ERROR"
                            "${trace.videoId} · $cat (${trace.reason})"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        color = TextPrimary,
                    )
                    Text(
                        text = "${ExtractionDiagnosticsFormatter.formatTimestamp(trace.timestampMs)} · " +
                            "${trace.durationMs}ms · Executed $executedCount · Skipped $skippedCount",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = if (expanded) "Collapse trace" else "Expand trace",
                    tint = TextSecondary,
                )
            }

            Spacer(Modifier.height(6.dp))
            Text(
                text = trace.summaryMessage,
                style = MaterialTheme.typography.bodySmall,
                color = if (trace.success) TextSecondary else TextPrimary,
            )

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier.padding(top = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    StatusKeyValueRow("Cipher", trace.cipherStatus, ok = !trace.cipherStatus.startsWith("FAILED"))
                    StatusKeyValueRow("Config", "${trace.playerConfigStatus} (authWatch=${trace.usedAuthenticatedWatchPage})", ok = true)
                    StatusKeyValueRow("Auth", trace.authStatus, ok = true)
                    StatusKeyValueRow("PO Token", trace.poTokenStatus, ok = !trace.poTokenStatus.contains("not configured"))

                    if (trace.clientAttempts.isNotEmpty()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Playback Client Attempts (${trace.clientAttempts.size})",
                            style = MaterialTheme.typography.labelLarge,
                            color = SubtleCyan,
                        )
                        trace.clientAttempts.forEach { attempt ->
                            ClientAttemptRow(attempt)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ClientAttemptRow(attempt: ClientAttemptRecord) {
    val badgeBg = if (attempt.executed) {
        SubtleCyan.copy(alpha = 0.16f)
    } else {
        Color.White.copy(alpha = 0.08f)
    }
    val badgeTint = if (attempt.executed) SubtleCyan else TextTertiary

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Color.White.copy(alpha = 0.05f))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = attempt.clientName,
                style = MaterialTheme.typography.labelLarge,
                color = TextPrimary,
            )
            Text(
                text = if (attempt.executed) "EXECUTED" else "SKIPPED",
                style = MaterialTheme.typography.labelSmall,
                color = badgeTint,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(badgeBg)
                    .padding(horizontal = 8.dp, vertical = 2.dp),
            )
        }
        Text(
            text = "profile=${attempt.profileId}",
            style = MaterialTheme.typography.labelSmall,
            color = TextTertiary,
        )
        Text(
            text = attempt.outcome,
            style = MaterialTheme.typography.bodySmall,
            color = if (attempt.executed) TextPrimary else TextSecondary,
        )
        val flags = buildList {
            if (attempt.cipherSignal) add("CIPHER")
            if (attempt.configSignal) add("CONFIG")
            if (attempt.authSignal) add("AUTH")
            if (attempt.poTokenSignal) add("PO_TOKEN")
        }
        if (flags.isNotEmpty()) {
            Text(
                text = "Signals: ${flags.joinToString(" · ")}",
                style = MaterialTheme.typography.labelSmall,
                color = VelvetRose,
            )
        }
    }
}

@Composable
private fun DiagnosticLogRow(log: DiagnosticLogEntry) {
    val levelColor = when (log.level) {
        "ERROR" -> VelvetRose
        "WARN" -> SubtleCyan
        else -> EmeraldAurora
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Color.White.copy(alpha = 0.05f))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "${log.level}/${log.tag}${log.videoId?.let { " ($it)" }.orEmpty()}",
                style = MaterialTheme.typography.labelSmall,
                color = levelColor,
            )
            Text(
                text = ExtractionDiagnosticsFormatter.formatTimestamp(log.timestampMs),
                style = MaterialTheme.typography.labelSmall,
                color = TextTertiary,
            )
        }
        Text(
            text = log.message,
            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
            color = TextPrimary,
        )
    }
}

@Composable
private fun EmptyDiagnosticCard(title: String, body: String) {
    LiquidGlassCard(shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
            Text(body, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        }
    }
}
