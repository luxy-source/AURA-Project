package com.example

import com.example.data.remote.AudioStreamResolver
import com.example.data.remote.InnerTubeLogSanitizer
import com.example.data.remote.StreamDiagnosticSummary
import com.example.data.remote.StreamFailureStage
import com.example.data.remote.StreamTransport
import com.metrolist.innertubex.extraction.StreamResolveException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InnerTubeExtractionSafetyTest {

    @Test
    fun sanitizer_redactsSignedUrlsCookiesAndTokens() {
        val raw = "Failed GET https://rr4---sn-abc.googlevideo.com/videoplayback?expire=123&sig=SECRET123&n=NPARAM&pot=MYPOTOKEN&po-token=HYPHENPOT " +
            "Cookie: SAPISID=abc123; SID=xyz Bearer my.jwt.token poToken=VERYSECRET visitor_data=VISIT123"
        val cleaned = InnerTubeLogSanitizer.sanitize(raw)

        assertFalse(cleaned.contains("SECRET123"))
        assertFalse(cleaned.contains("NPARAM"))
        assertFalse(cleaned.contains("MYPOTOKEN"))
        assertFalse(cleaned.contains("HYPHENPOT"))
        assertFalse(cleaned.contains("SAPISID=abc123"))
        assertFalse(cleaned.contains("my.jwt.token"))
        assertFalse(cleaned.contains("VERYSECRET"))
        assertFalse(cleaned.contains("VISIT123"))
        assertTrue(cleaned.contains("[REDACTED]"))
    }

    @Test
    fun videoIdValidation_acceptsOnlyValidElevenCharIds() {
        assertTrue(AudioStreamResolver.isValidVideoId("dQw4w9WgXcQ"))
        assertTrue(AudioStreamResolver.isValidVideoId("abc_DEF-123"))

        assertFalse(AudioStreamResolver.isValidVideoId(""))
        assertFalse(AudioStreamResolver.isValidVideoId("aura_01"))
        assertFalse(AudioStreamResolver.isValidVideoId("MPREb_1234567890"))
        assertFalse(AudioStreamResolver.isValidVideoId("VLPL123456789"))
        assertFalse(AudioStreamResolver.isValidVideoId("bad id!@#$%"))
    }

    @Test
    fun transportUriRoundTrip_extractsVideoIdAcrossAllSchemes() {
        val id = "dQw4w9WgXcQ"
        assertEquals(id, AudioStreamResolver.extractVideoId(AudioStreamResolver.buildTransportUri(id, StreamTransport.DIRECT_PROGRESSIVE)))
        assertEquals(id, AudioStreamResolver.extractVideoId(AudioStreamResolver.buildTransportUri(id, StreamTransport.BOUNDED_RANGE)))
        assertEquals(id, AudioStreamResolver.extractVideoId(AudioStreamResolver.buildTransportUri(id, StreamTransport.HLS)))
        assertEquals(id, AudioStreamResolver.extractVideoId(AudioStreamResolver.buildTransportUri(id, StreamTransport.SABR)))
        assertEquals(null, AudioStreamResolver.extractVideoId("content://media/external/audio/media/42"))
    }

    @Test
    fun classifyFailureStage_distinguishesPoTokenFromCipherAuthAndContent() {
        val poTokenStage = AudioStreamResolver.classifyFailureStage(
            reason = StreamResolveException.Reason.UNAVAILABLE,
            attemptOutcomes = listOf(
                "GVS PO-token provider unavailable",
                "login required; GVS PO-token provider unavailable",
                "content type unsupported",
                "PO-token related failure",
                "signature transform unavailable",
            ),
            message = null,
        )
        assertEquals(StreamFailureStage.PO_TOKEN_OR_ATTESTATION, poTokenStage)

        val cipherStage = AudioStreamResolver.classifyFailureStage(
            reason = StreamResolveException.Reason.NO_PLAYABLE_STREAM,
            attemptOutcomes = listOf("signature transform unavailable", "QuackJS cipher compilation error"),
            message = null,
        )
        assertEquals(StreamFailureStage.CONFIG_OR_CIPHER, cipherStage)

        val authStage = AudioStreamResolver.classifyFailureStage(
            reason = StreamResolveException.Reason.NO_PLAYABLE_STREAM,
            attemptOutcomes = listOf("login required"),
            message = null,
        )
        assertEquals(StreamFailureStage.AUTH_REQUIRED, authStage)

        val contentStage = AudioStreamResolver.classifyFailureStage(
            reason = StreamResolveException.Reason.NO_PLAYABLE_STREAM,
            attemptOutcomes = listOf("content type unsupported"),
            message = null,
        )
        assertEquals(StreamFailureStage.CONTENT_UNSUPPORTED, contentStage)
    }

    @Test
    fun diagnosticSummary_showsMoreThanFourAttempts() {
        val summary = StreamDiagnosticSummary(
            stage = StreamFailureStage.PO_TOKEN_OR_ATTESTATION,
            reason = "NO_PLAYABLE_STREAM",
            attempts = listOf(
                "TVHTML5_SIMPLY(GVS PO-token provider unavailable)",
                "WEB_CREATOR(login required)",
                "WEB_KIDS(content type unsupported)",
                "WEB_REMIX(PO-token required)",
                "WEB_REMIX_SABR(no stream)",
                "VISIONOS_SABR(no stream)",
                "IOS_PRODUCER(no stream)",
                "TVHTML5_SIMPLY_SABR(GVS PO-token provider unavailable)",
                "WEB_SABR(GVS PO-token provider unavailable)",
            ),
        )
        val formatted = summary.formatForUser("Failed")
        assertTrue(formatted.contains("WEB_REMIX_SABR"))
        assertTrue(formatted.contains("VISIONOS_SABR"))
        assertTrue(formatted.contains("IOS_PRODUCER"))
        assertTrue(formatted.contains("(+1 more)"))
    }
}
