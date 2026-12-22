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
        // 16. BOTGUARD_RUNTIME_UNAVAILABLE
        assertEquals(
            com.example.data.remote.StreamErrorCategory.BOTGUARD_RUNTIME_UNAVAILABLE,
            AudioStreamResolver.classifyThrowableCategory(
                com.example.data.remote.potoken.BotGuardInitException(
                    message = "BotGuard JS runtime unavailable",
                    errorKind = com.example.data.remote.potoken.PoTokenErrorKind.BOTGUARD_RUNTIME_UNAVAILABLE,
                ),
                "BotGuard JS runtime unavailable",
                tokenProviderConfigured = true,
            ),
        )
        // 17. JS_BRIDGE_UNAVAILABLE
        assertEquals(
            com.example.data.remote.StreamErrorCategory.JS_BRIDGE_UNAVAILABLE,
            AudioStreamResolver.classifyThrowableCategory(
                com.example.data.remote.potoken.BotGuardInitException(
                    message = "JS bridge AuraPoTokenBridge unavailable",
                    errorKind = com.example.data.remote.potoken.PoTokenErrorKind.JS_BRIDGE_UNAVAILABLE,
                ),
                "JS bridge AuraPoTokenBridge unavailable",
                tokenProviderConfigured = true,
            ),
        )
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

    @Test
    fun classifyFailureStage_prioritizesExecutedAttemptsOverSelectionSkips() {
        val realUnavailable = AudioStreamResolver.classifyFailureStage(
            reason = StreamResolveException.Reason.UNAVAILABLE,
            attemptOutcomes = listOf(
                "selection:player+GVS PO-token provider unavailable",
                "selection:login required+GVS PO-token provider unavailable",
                "selection:content type unsupported",
                "selection:GVS PO-token provider unavailable",
                "UNPLAYABLE: This video is not available",
                "HTTP 403",
            ),
            message = null,
        )
        assertEquals(StreamFailureStage.PLAYER_EXTRACTION, realUnavailable)

        val realCipherFailure = AudioStreamResolver.classifyFailureStage(
            reason = StreamResolveException.Reason.NO_PLAYABLE_STREAM,
            attemptOutcomes = listOf(
                "selection:player+GVS PO-token provider unavailable",
                "selection:GVS PO-token provider unavailable",
                "QuackJS signature transform failed",
            ),
            message = null,
        )
        assertEquals(StreamFailureStage.CONFIG_OR_CIPHER, realCipherFailure)

        val onlySelectionSkips = AudioStreamResolver.classifyFailureStage(
            reason = StreamResolveException.Reason.UNAVAILABLE,
            attemptOutcomes = listOf(
                "selection:player+GVS PO-token provider unavailable",
                "selection:login required+GVS PO-token provider unavailable",
                "selection:content type unsupported",
            ),
            message = null,
        )
        assertEquals(StreamFailureStage.PO_TOKEN_OR_ATTESTATION, onlySelectionSkips)
    }

    @Test
    fun diagnosticSummary_listsExecutedAttemptsBeforeSelectionSkips() {
        val summary = StreamDiagnosticSummary(
            stage = StreamFailureStage.PLAYER_EXTRACTION,
            reason = "UNAVAILABLE",
            attempts = listOf(
                "TVHTML5_SIMPLY(selection:player+GVS PO-token provider unavailable)",
                "WEB_CREATOR(selection:login required+GVS PO-token provider unavailable)",
                "WEB_KIDS(selection:content type unsupported)",
                "VISIONOS_SABR(UNPLAYABLE)",
                "WEB_REMIX_SABR(NO_STREAM)",
                "IOS_PRODUCER(HTTP 403)",
            ),
        )
        val formatted = summary.formatForUser("This track is unavailable.")
        val visionIdx = formatted.indexOf("VISIONOS_SABR(UNPLAYABLE)")
        val remixIdx = formatted.indexOf("WEB_REMIX_SABR(NO_STREAM)")
        val iosIdx = formatted.indexOf("IOS_PRODUCER(HTTP 403)")
        val skipIdx = formatted.indexOf("TVHTML5_SIMPLY(selection:")
        assertTrue(visionIdx in 0 until skipIdx)
        assertTrue(remixIdx in 0 until skipIdx)
        assertTrue(iosIdx in 0 until skipIdx)
    }

    @Test
    fun contentAwareFallbackStrategy_withoutTokenProvider_retainsTokenlessWatchClients() {
        val strategy = com.metrolist.innertubex.extraction.strategy.ContentAwareFallbackStrategy()
        val hints = com.metrolist.innertubex.extraction.ContentHints(wantVideo = false)
            .withStreamCapabilities(
                allowHls = true,
                allowSabr = true,
                allowBoundedRange = true,
                allowProgressive = true,
                allowWebmVideo = false,
            )

        val fullReq = com.metrolist.innertubex.extraction.strategy.ClientSelectionRequest(
            hints = hints,
            authenticated = false,
            premium = false,
            availablePoTokenProviders = emptySet(),
            javaScriptRuntimeAvailable = true,
            webViewAvailable = false,
            fastPathOnly = false,
            transportPreference = com.metrolist.innertubex.extraction.strategy.PlaybackTransportPreference.AUTO,
            excludedClients = emptySet(),
        )
        val fullRes = strategy.selectClients(fullReq)
        val candidateIds = fullRes.candidates.mapNotNull { it.manifest?.id }.toSet()

        assertTrue(candidateIds.contains("VISIONOS_SABR"))
        assertTrue(candidateIds.contains("WEB_REMIX_SABR"))
        assertTrue(candidateIds.contains("IOS_PRODUCER"))
    }

    @Test
    fun sanitizer_redactsEmailsSecureCookiesAndSessionFields() {
        val raw = "user=listener@example.com __Secure-3PSID=TOP_SECRET_COOKIE dataSyncId=SYNC_999 access_token=OAUTH_SECRET"
        val cleaned = InnerTubeLogSanitizer.sanitize(raw)

        assertFalse(cleaned.contains("listener@example.com"))
        assertFalse(cleaned.contains("TOP_SECRET_COOKIE"))
        assertFalse(cleaned.contains("SYNC_999"))
        assertFalse(cleaned.contains("OAUTH_SECRET"))
        assertTrue(cleaned.contains("[REDACTED_EMAIL]"))
        assertTrue(cleaned.contains("[REDACTED]"))
    }

    @Test
    fun diagnosticsReport_includesRequiredSectionsAndRedactsSecrets() {
        val initStatus = com.example.data.remote.ExtractionInitStatus(
            configStoreReady = true,
            cipherInitialized = true,
            ejsPrewarmed = false,
            ejsPrewarmError = "network timeout",
        )
        val sessionStatus = com.example.data.remote.SanitizedSessionStatus(
            locale = "ID/id",
            authenticated = false,
            hasSapCookieAuth = false,
            hasVisitorData = true,
        )
        val trace = com.example.data.remote.ExtractionTraceRecord(
            id = 1L,
            timestampMs = 1_700_000_000_000L,
            videoId = "dQw4w9WgXcQ",
            requestedQuality = "HIGH",
            success = false,
            durationMs = 412L,
            stage = StreamFailureStage.CONFIG_OR_CIPHER,
            reason = "UNAVAILABLE",
            summaryMessage = "Cipher failed on https://rr1---sn.googlevideo.com/videoplayback?sig=LEAK&pot=POTLEAK",
            cipherStatus = initStatus.cipherSummary(),
            playerConfigStatus = initStatus.playerConfigSummary(),
            authStatus = sessionStatus.toSummaryString(),
            poTokenStatus = initStatus.tokenProviderStatus,
            clientAttempts = listOf(
                com.example.data.remote.ClientAttemptRecord(
                    clientName = "WEB_REMIX_SABR",
                    profileId = "web_remix_sabr",
                    executed = true,
                    outcome = "QuackJS cipher failure",
                    cipherSignal = true,
                ),
            ),
        )
        val logs = listOf(
            com.example.data.remote.DiagnosticLogEntry(
                timestampMs = 1_700_000_000_000L,
                level = "ERROR",
                tag = "YouTubeCipherService",
                videoId = "dQw4w9WgXcQ",
                message = "Failed Cookie: SAPISID=LEAK_COOKIE",
            ),
        )

        val report = com.example.data.remote.ExtractionDiagnosticsFormatter.buildFullReport(
            initStatus = initStatus,
            sessionStatus = sessionStatus,
            history = listOf(trace),
            logs = logs,
        )

        assertTrue(report.contains("Cipher / QuackJS"))
        assertTrue(report.contains("Player Config"))
        assertTrue(report.contains("Authentication"))
        assertTrue(report.contains("PO Token"))
        assertTrue(report.contains("WEB_REMIX_SABR"))
        assertTrue(report.contains("QuackJS cipher failure"))
        assertFalse(report.contains("LEAK"))
        assertFalse(report.contains("POTLEAK"))
        assertFalse(report.contains("LEAK_COOKIE"))
    }

    @Test
    fun classifyFailureStage_mapsLoginRequiredUnderscoreToAuthRequired() {
        val stage = AudioStreamResolver.classifyFailureStage(
            reason = StreamResolveException.Reason.UNAVAILABLE,
            attemptOutcomes = listOf(
                "UNPLAYABLE",
                "LOGIN_REQUIRED",
                "LOGIN_REQUIRED",
                "LOGIN_REQUIRED",
            ),
            message = "All clients failed",
        )
        assertEquals(StreamFailureStage.AUTH_REQUIRED, stage)

        val botStage = AudioStreamResolver.classifyFailureStage(
            reason = StreamResolveException.Reason.NO_PLAYABLE_STREAM,
            attemptOutcomes = listOf(
                "UNPLAYABLE: Sign in to confirm you're not a bot",
            ),
            message = null,
        )
        assertEquals(StreamFailureStage.AUTH_REQUIRED, botStage)
    }

    @Test
    fun contentAwareFallbackStrategy_whenAuthenticated_retainsTokenlessClientsWithoutFakePoToken() {
        val strategy = com.metrolist.innertubex.extraction.strategy.ContentAwareFallbackStrategy()
        val hints = com.metrolist.innertubex.extraction.ContentHints(wantVideo = false)
            .withStreamCapabilities(
                allowHls = true,
                allowSabr = true,
                allowBoundedRange = true,
                allowProgressive = true,
                allowWebmVideo = false,
            )

        val authReq = com.metrolist.innertubex.extraction.strategy.ClientSelectionRequest(
            hints = hints,
            authenticated = true,
            premium = false,
            availablePoTokenProviders = emptySet(),
            javaScriptRuntimeAvailable = true,
            webViewAvailable = false,
            fastPathOnly = false,
            transportPreference = com.metrolist.innertubex.extraction.strategy.PlaybackTransportPreference.AUTO,
            excludedClients = emptySet(),
        )
        val authRes = strategy.selectClients(authReq)
        val candidateIds = authRes.candidates.mapNotNull { it.manifest?.id }.toSet()

        assertTrue(candidateIds.contains("WEB_REMIX_SABR"))
        assertTrue(candidateIds.contains("VISIONOS_SABR"))
        assertTrue(candidateIds.contains("IOS_PRODUCER"))
        assertFalse(candidateIds.contains("WEB_CREATOR"))
    }

    @Test
    fun classifyErrorCategory_coversAllFifteenCategories() {
        val c = com.example.data.remote.StreamErrorCategory.entries
        assertEquals(17, c.size)

        // 1. AUTHENTICATION_REQUIRED
        assertEquals(
            com.example.data.remote.StreamErrorCategory.AUTHENTICATION_REQUIRED,
            AudioStreamResolver.classifyErrorCategory(
                StreamResolveException.Reason.UNAVAILABLE,
                listOf("UNPLAYABLE", "LOGIN_REQUIRED", "LOGIN_REQUIRED"),
                null,
            ),
        )
        // 2. PO_TOKEN_UNAVAILABLE (when no provider configured)
        assertEquals(
            com.example.data.remote.StreamErrorCategory.PO_TOKEN_UNAVAILABLE,
            AudioStreamResolver.classifyErrorCategory(
                StreamResolveException.Reason.UNAVAILABLE,
                listOf("selection:GVS PO-token provider unavailable"),
                null,
                tokenProviderConfigured = false,
            ),
        )
        // 3. PO_TOKEN_REQUIRED (when provider IS configured)
        assertEquals(
            com.example.data.remote.StreamErrorCategory.PO_TOKEN_REQUIRED,
            AudioStreamResolver.classifyErrorCategory(
                StreamResolveException.Reason.UNAVAILABLE,
                listOf("PO-token required by server"),
                null,
                tokenProviderConfigured = true,
            ),
        )
        // 4. CLIENT_UNAVAILABLE
        assertEquals(
            com.example.data.remote.StreamErrorCategory.CLIENT_UNAVAILABLE,
            AudioStreamResolver.classifyErrorCategory(
                StreamResolveException.Reason.EXPLICIT_UNSUPPORTED,
                listOf("content type unsupported"),
                null,
            ),
        )
        // 5. TRACK_UNPLAYABLE
        assertEquals(
            com.example.data.remote.StreamErrorCategory.TRACK_UNPLAYABLE,
            AudioStreamResolver.classifyErrorCategory(
                StreamResolveException.Reason.UNAVAILABLE,
                listOf("UNPLAYABLE: video unavailable"),
                null,
            ),
        )
        // 6. GEO_RESTRICTED
        assertEquals(
            com.example.data.remote.StreamErrorCategory.GEO_RESTRICTED,
            AudioStreamResolver.classifyErrorCategory(
                StreamResolveException.Reason.UNAVAILABLE,
                listOf("not available in your country"),
                null,
            ),
        )
        // 7. AGE_RESTRICTED
        assertEquals(
            com.example.data.remote.StreamErrorCategory.AGE_RESTRICTED,
            AudioStreamResolver.classifyErrorCategory(
                StreamResolveException.Reason.AGE_RESTRICTED,
                emptyList(),
                null,
            ),
        )
        // 8. CONFIGURATION_ERROR
        assertEquals(
            com.example.data.remote.StreamErrorCategory.CONFIGURATION_ERROR,
            AudioStreamResolver.classifyErrorCategory(
                StreamResolveException.Reason.NO_PLAYABLE_STREAM,
                listOf("missing player config"),
                null,
            ),
        )
        // 9. CIPHER_ERROR
        assertEquals(
            com.example.data.remote.StreamErrorCategory.CIPHER_ERROR,
            AudioStreamResolver.classifyErrorCategory(
                StreamResolveException.Reason.NO_PLAYABLE_STREAM,
                listOf("QuackJS cipher compilation error"),
                null,
            ),
        )
        // 10. NETWORK_ERROR
        assertEquals(
            com.example.data.remote.StreamErrorCategory.NETWORK_ERROR,
            AudioStreamResolver.classifyErrorCategory(
                StreamResolveException.Reason.NETWORK,
                emptyList(),
                null,
            ),
        )
        // 11. STREAM_EXPIRED
        assertEquals(
            com.example.data.remote.StreamErrorCategory.STREAM_EXPIRED,
            AudioStreamResolver.classifyErrorCategory(
                StreamResolveException.Reason.UNAVAILABLE,
                listOf("HTTP 410 gone / RELOAD_PLAYER"),
                null,
            ),
        )
        // 12. AUDIO_FORMAT_UNAVAILABLE
        assertEquals(
            com.example.data.remote.StreamErrorCategory.AUDIO_FORMAT_UNAVAILABLE,
            AudioStreamResolver.classifyErrorCategory(
                StreamResolveException.Reason.NO_MUSIC_VIDEO,
                listOf("no playable audio"),
                null,
            ),
        )
        // 13. UNKNOWN_ERROR
        assertEquals(
            com.example.data.remote.StreamErrorCategory.UNKNOWN_ERROR,
            AudioStreamResolver.classifyErrorCategory(
                StreamResolveException.Reason.UNKNOWN,
                listOf("unexpected mystery state"),
                "mystery",
            ),
        )
        // 14. BOTGUARD_INIT_FAILURE
        assertEquals(
            com.example.data.remote.StreamErrorCategory.BOTGUARD_INIT_FAILURE,
            AudioStreamResolver.classifyThrowableCategory(
                com.example.data.remote.potoken.BotGuardInitException("po_token.html missing"),
                "po_token.html missing",
                tokenProviderConfigured = true,
            ),
        )
        // 15. BOTGUARD_CHALLENGE_FAILURE
        assertEquals(
            com.example.data.remote.StreamErrorCategory.BOTGUARD_CHALLENGE_FAILURE,
            AudioStreamResolver.classifyErrorCategory(
                StreamResolveException.Reason.UNAVAILABLE,
                listOf("GenerateIT integrity response invalid"),
                null,
                tokenProviderConfigured = true,
            ),
        )
    }

    @Test
    fun faradayAllowlist_acceptsTaggedReleaseAndRejectsLatestOrForeignUrls() {
        assertTrue(
            com.example.data.remote.SharedPrefsPlayerConfigRepository.isAllowlistedFaradayUrl(
                "https://github.com/MetrolistGroup/faraday/releases/download/player-acae4f3e/player_configs.json",
            ),
        )
        assertFalse(
            com.example.data.remote.SharedPrefsPlayerConfigRepository.isAllowlistedFaradayUrl(
                "https://github.com/MetrolistGroup/faraday/releases/latest/download/player_configs.json",
            ),
        )
        assertFalse(
            com.example.data.remote.SharedPrefsPlayerConfigRepository.isAllowlistedFaradayUrl(
                "http://github.com/MetrolistGroup/faraday/releases/download/player-acae4f3e/player_configs.json",
            ),
        )
        assertFalse(
            com.example.data.remote.SharedPrefsPlayerConfigRepository.isAllowlistedFaradayUrl(
                "https://evil.example/MetrolistGroup/faraday/releases/download/player-acae4f3e/player_configs.json",
            ),
        )
    }

    @Test
    fun sanitizeAndMergeCookies_deduplicatesAndPreservesPriority() {
        val merged = com.example.data.remote.YouTubeAuthManager.sanitizeAndMergeCookies(
            "Cookie: SAPISID=musicSap; SID=musicSid; ; badpair",
            "SAPISID=ytSap; HSID=ytHsid; SID=ytSid; __Secure-3PSID=sec3",
        )
        assertTrue(merged.contains("SAPISID=musicSap"))
        assertFalse(merged.contains("SAPISID=ytSap"))
        assertTrue(merged.contains("SID=musicSid"))
        assertFalse(merged.contains("SID=ytSid"))
        assertTrue(merged.contains("HSID=ytHsid"))
        assertTrue(merged.contains("__Secure-3PSID=sec3"))
        assertFalse(merged.contains("badpair"))
        assertFalse(merged.startsWith("Cookie:"))
    }

    @Test
    fun tvSamsungFallbackGuard_appliesCooldownAndResetsOnSuccess() {
        var now = 1_000_000L
        val guard = com.example.data.remote.TvSamsungFallbackGuard(
            clockMs = { now },
            failureCooldownMs = 60_000L,
            maxConsecutiveSessionFailures = 2,
        )
        assertTrue(guard.shouldAttempt("vidAAAAAAAA"))

        // Single failure puts only that video on cooldown
        guard.recordFailure("vidAAAAAAAA")
        assertFalse(guard.shouldAttempt("vidAAAAAAAA"))
        assertTrue(guard.shouldAttempt("vidBBBBBBBB"))

        // Second consecutive failure opens session cooldown
        guard.recordFailure("vidBBBBBBBB")
        assertFalse(guard.shouldAttempt("vidCCCCCCCC"))

        // Advance past cooldown -> allowed again
        now += 61_000L
        assertTrue(guard.shouldAttempt("vidCCCCCCCC"))

        // Reset clears all cooldowns immediately
        guard.recordFailure("vidCCCCCCCC")
        guard.recordFailure("vidDDDDDDDD")
        assertFalse(guard.shouldAttempt("vidEEEEEEEE"))
        guard.reset()
        assertTrue(guard.shouldAttempt("vidEEEEEEEE"))

        // Success clears session streak
        guard.recordFailure("vid11111111")
        guard.recordSuccess()
        guard.recordFailure("vid22222222")
        assertTrue(guard.shouldAttempt("vid33333333"))
    }

    @Test
    fun diagnosticsReport_includesAllEightSubsystemsAndRedactsSecrets() {
        val initStatus = com.example.data.remote.ExtractionInitStatus(
            configStoreReady = true,
            configStoreEnabled = true,
            configStoreEntryCount = 4,
            cipherInitialized = true,
            ejsPrewarmed = true,
        )
        val sessionStatus = com.example.data.remote.SanitizedSessionStatus(
            locale = "US/en",
            authenticated = false,
            hasSapCookieAuth = false,
            hasVisitorData = true,
        )
        val report = com.example.data.remote.ExtractionDiagnosticsFormatter.buildFullReport(
            initStatus = initStatus,
            sessionStatus = sessionStatus,
            history = emptyList(),
            logs = listOf(
                com.example.data.remote.DiagnosticLogEntry(
                    timestampMs = 1_700_000_000_000L,
                    level = "WARN",
                    tag = "Auth",
                    videoId = null,
                    message = "Cookie: SAPISID=SUPER_SECRET_VALUE",
                ),
            ),
            clientSelection = com.example.data.remote.ClientSelectionTelemetry(
                candidates = listOf("VISIONOS_SABR", "WEB_REMIX_SABR"),
                rejectedSummary = listOf("WEB_CREATOR(login required)"),
            ),
            audioResolutionHealth = com.example.data.remote.SubsystemHealthStatus.READY,
            playbackEngineHealth = com.example.data.remote.SubsystemHealthStatus.READY,
        )

        assertTrue(report.contains("Cipher / QuackJS"))
        assertTrue(report.contains("Player Config"))
        assertTrue(report.contains("Authentication"))
        assertTrue(report.contains("Visitor Data"))
        assertTrue(report.contains("PO Token"))
        assertTrue(report.contains("Client Selection"))
        assertTrue(report.contains("Audio Stream Resolution"))
        assertTrue(report.contains("Playback Engine"))
        assertTrue(report.contains("VISIONOS_SABR"))
        assertFalse(report.contains("SUPER_SECRET_VALUE"))
    }

    @Test
    fun classifyErrorCategory_ignoresInnerTubeXCipherMetadataWhenAuthOrPoTokenFails() {
        val authNotCipher = AudioStreamResolver.classifyErrorCategory(
            reason = StreamResolveException.Reason.UNAVAILABLE,
            attemptOutcomes = listOf(
                "VISIONOS_SABR(UNPLAYABLE; adaptive_cipher=0,progressive_cipher=0)",
                "WEB_REMIX(LOGIN_REQUIRED; cipherOnly=true)",
                "IOS_PRODUCER(LOGIN_REQUIRED)",
            ),
            message = "Player request failed",
            tokenProviderConfigured = true,
        )
        assertEquals(com.example.data.remote.StreamErrorCategory.AUTHENTICATION_REQUIRED, authNotCipher)

        val poTokenNotCipher = AudioStreamResolver.classifyErrorCategory(
            reason = StreamResolveException.Reason.UNAVAILABLE,
            attemptOutcomes = listOf(
                "WEB_REMIX(po_token_unavailable; adaptive_cipher=1,progressive_cipher=0)",
                "WEB(tokenUnavailable)",
            ),
            message = "All clients failed",
            tokenProviderConfigured = true,
            poTokenTelemetry = com.example.data.remote.potoken.PoTokenProviderTelemetry(
                runtimeStatus = com.example.data.remote.potoken.BotGuardRuntimeStatus.SERVICE_UNAVAILABLE,
                lastErrorKind = com.example.data.remote.potoken.PoTokenErrorKind.TIMEOUT,
            ),
        )
        assertEquals(com.example.data.remote.StreamErrorCategory.PO_TOKEN_UNAVAILABLE, poTokenNotCipher)

        val stagePoToken = AudioStreamResolver.classifyFailureStage(
            reason = StreamResolveException.Reason.UNAVAILABLE,
            attemptOutcomes = listOf(
                "WEB_REMIX(po_token_unavailable; adaptive_cipher=1)",
                "WEB(tokenUnavailable)",
            ),
            message = null,
        )
        assertEquals(StreamFailureStage.PO_TOKEN_OR_ATTESTATION, stagePoToken)
    }

    @Test
    fun classifyThrowableCategory_mapsPoTokenTimeoutsByStageNotNetworkOrCipher() {
        val vmTimeout = com.example.data.remote.potoken.PoTokenServiceException(
            kind = com.example.data.remote.potoken.PoTokenErrorKind.TIMEOUT,
            message = "PoTokenService timed out after 45s during BOTGUARD_VM_INIT",
            stage = com.example.data.remote.potoken.PoTokenStage.BOTGUARD_VM_INIT,
        )
        assertEquals(
            com.example.data.remote.StreamErrorCategory.BOTGUARD_INIT_FAILURE,
            AudioStreamResolver.classifyThrowableCategory(vmTimeout, vmTimeout.message!!, true),
        )

        val snapshotTimeout = com.example.data.remote.potoken.PoTokenServiceException(
            kind = com.example.data.remote.potoken.PoTokenErrorKind.TIMEOUT,
            message = "PoTokenService timed out after 45s during BOTGUARD_SNAPSHOT",
            stage = com.example.data.remote.potoken.PoTokenStage.BOTGUARD_SNAPSHOT,
        )
        assertEquals(
            com.example.data.remote.StreamErrorCategory.BOTGUARD_CHALLENGE_FAILURE,
            AudioStreamResolver.classifyThrowableCategory(snapshotTimeout, snapshotTimeout.message!!, true),
        )

        val ipcTimeout = com.example.data.remote.potoken.PoTokenServiceException(
            kind = com.example.data.remote.potoken.PoTokenErrorKind.TIMEOUT,
            message = "PoTokenService timed out after 45s during IPC_SEND",
            stage = com.example.data.remote.potoken.PoTokenStage.IPC_SEND,
        )
        assertEquals(
            com.example.data.remote.StreamErrorCategory.PO_TOKEN_UNAVAILABLE,
            AudioStreamResolver.classifyThrowableCategory(ipcTimeout, ipcTimeout.message!!, true),
        )
    }
}
