package com.example.data.lyrics

import com.example.data.model.LyricLine
import com.example.data.model.LyricsData

/**
 * Parses standard timed LRC files (including multi-tag chorus lines, [offset:+/-ms],
 * [ar:], [ti:], and instrumental breaks) and automatically falls back to static lyrics
 * when no valid timestamps are present.
 */
object LrcParser {

    private val TIME_TAG_REGEX = Regex("""\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?]""")
    private val OFFSET_REGEX = Regex("""\[offset:\s*([+-]?\d+)\s*]""", RegexOption.IGNORE_CASE)
    private val ARTIST_REGEX = Regex("""\[ar:\s*([^]]+)\s*]""", RegexOption.IGNORE_CASE)
    private val TITLE_REGEX = Regex("""\[ti:\s*([^]]+)\s*]""", RegexOption.IGNORE_CASE)
    private val META_TAG_REGEX = Regex("""^\[[a-zA-Z]{2,}:[^]]*]$""")

    fun parse(
        trackId: String,
        rawText: String,
        sourceLabel: String = "LRC",
    ): LyricsData {
        val trimmed = rawText.trim()
        if (trimmed.isEmpty()) {
            return LyricsData(
                trackId = trackId,
                lines = emptyList(),
                isSynchronized = false,
                sourceLabel = sourceLabel,
                rawText = "",
            )
        }

        var offsetMs = 0L
        var artistMeta: String? = null
        var titleMeta: String? = null

        val timedLines = mutableListOf<LyricLine>()
        val rawStaticLines = mutableListOf<String>()

        trimmed.lineSequence().forEach { lineRaw ->
            val line = lineRaw.trim()
            if (line.isEmpty()) {
                rawStaticLines.add("")
                return@forEach
            }

            OFFSET_REGEX.matchEntire(line)?.let { match ->
                offsetMs = match.groupValues[1].toLongOrNull() ?: 0L
                return@forEach
            }
            ARTIST_REGEX.matchEntire(line)?.let { match ->
                artistMeta = match.groupValues[1].trim()
                return@forEach
            }
            TITLE_REGEX.matchEntire(line)?.let { match ->
                titleMeta = match.groupValues[1].trim()
                return@forEach
            }
            if (META_TAG_REGEX.matches(line)) {
                return@forEach
            }

            val timeMatches = TIME_TAG_REGEX.findAll(line).toList()
            if (timeMatches.isNotEmpty()) {
                val cleanText = TIME_TAG_REGEX.replace(line, "").trim()
                val isInstrumental = cleanText.isEmpty() || cleanText == "♪" || cleanText == "•••"
                val displayText = if (isInstrumental) "♪  ♪  ♪" else cleanText

                timeMatches.forEach { match ->
                    val minutes = match.groupValues[1].toLongOrNull() ?: 0L
                    val seconds = match.groupValues[2].toLongOrNull() ?: 0L
                    val fractionRaw = match.groupValues[3]
                    val millis = when (fractionRaw.length) {
                        0 -> 0L
                        1 -> (fractionRaw.toLongOrNull() ?: 0L) * 100L
                        2 -> (fractionRaw.toLongOrNull() ?: 0L) * 10L
                        else -> fractionRaw.take(3).toLongOrNull() ?: 0L
                    }
                    val totalMs = (minutes * 60_000L + seconds * 1_000L + millis - offsetMs)
                        .coerceAtLeast(0L)
                    timedLines.add(
                        LyricLine(
                            timestampMs = totalMs,
                            text = displayText,
                            isInstrumental = isInstrumental,
                        ),
                    )
                }
            } else {
                rawStaticLines.add(line)
            }
        }

        return if (timedLines.isNotEmpty()) {
            val sorted = timedLines.sortedBy { it.timestampMs ?: 0L }
            LyricsData(
                trackId = trackId,
                lines = sorted,
                isSynchronized = true,
                sourceLabel = sourceLabel,
                rawText = trimmed,
                artistMeta = artistMeta,
                titleMeta = titleMeta,
            )
        } else {
            // Trim leading/trailing blank lines and collapse consecutive blanks
            val cleaned = mutableListOf<LyricLine>()
            var lastWasBlank = true
            rawStaticLines.forEach { text ->
                if (text.isBlank()) {
                    if (!lastWasBlank) {
                        cleaned.add(LyricLine(timestampMs = null, text = "", isInstrumental = true))
                        lastWasBlank = true
                    }
                } else {
                    cleaned.add(LyricLine(timestampMs = null, text = text, isInstrumental = false))
                    lastWasBlank = false
                }
            }
            if (cleaned.lastOrNull()?.isInstrumental == true) {
                cleaned.removeAt(cleaned.lastIndex)
            }
            LyricsData(
                trackId = trackId,
                lines = cleaned,
                isSynchronized = false,
                sourceLabel = "Static Lyrics",
                rawText = trimmed,
                artistMeta = artistMeta,
                titleMeta = titleMeta,
            )
        }
    }

    /**
     * Binary search for the active lyric line at [positionMs].
     * Returns -1 if playback hasn't reached the first timestamp yet.
     */
    fun findActiveLineIndex(lines: List<LyricLine>, positionMs: Long): Int {
        if (lines.isEmpty()) return -1
        val firstTs = lines.first().timestampMs ?: return -1
        if (positionMs < firstTs) return -1

        var low = 0
        var high = lines.lastIndex
        var result = 0
        while (low <= high) {
            val mid = (low + high) ushr 1
            val ts = lines[mid].timestampMs ?: 0L
            if (ts <= positionMs) {
                result = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        return result
    }

    /**
     * Progress fraction [0f..1f] across the active lyric line window, used for smooth
     * horizontal color sweep typography animations.
     */
    fun lineProgress(
        lines: List<LyricLine>,
        activeIndex: Int,
        positionMs: Long,
        trackDurationMs: Long,
    ): Float {
        if (activeIndex < 0 || activeIndex >= lines.size) return 0f
        val startMs = lines[activeIndex].timestampMs ?: return 0f
        val endMs = if (activeIndex + 1 < lines.size) {
            lines[activeIndex + 1].timestampMs ?: trackDurationMs
        } else {
            trackDurationMs.coerceAtLeast(startMs + 4_000L)
        }
        val span = (endMs - startMs).coerceAtLeast(400L)
        return ((positionMs - startMs).toFloat() / span.toFloat()).coerceIn(0f, 1f)
    }
}
