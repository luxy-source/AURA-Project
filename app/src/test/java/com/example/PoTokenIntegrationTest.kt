package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.remote.potoken.AndroidContextProvider
import com.example.data.remote.potoken.AndroidTokenProvider
import com.example.data.remote.potoken.BotGuardChallengeException
import com.example.data.remote.potoken.BotGuardInitException
import com.example.data.remote.potoken.BotGuardMintResult
import com.example.data.remote.potoken.BotGuardRuntimeStatus
import com.example.data.remote.potoken.PoTokenErrorKind
import com.example.data.remote.potoken.PoTokenIpcProtocol
import com.example.data.remote.potoken.PoTokenMinterClient
import com.metrolist.innertubex.extraction.strategy.PoTokenProviderKind
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PoTokenIntegrationTest {

    private class FakePoTokenMinterClient(
        private val clockMs: () -> Long,
        private val mintDelayMs: Long = 0L,
        private val ttlMs: Long = 10 * 60_000L,
    ) : PoTokenMinterClient {
        val prewarmCalls = AtomicInteger(0)
        val mintCalls = AtomicInteger(0)
        val invalidateCalls = AtomicInteger(0)
        val closeCalls = AtomicInteger(0)

        var nextError: Throwable? = null
        var lastSessionFp: String? = null

        override suspend fun prewarm(
            visitorData: String,
            cookie: String?,
            sessionFingerprint: String,
        ): Long {
            prewarmCalls.incrementAndGet()
            lastSessionFp = sessionFingerprint
            nextError?.let { throw it }
            return clockMs() + ttlMs
        }

        override suspend fun mintTokens(
            videoId: String,
            visitorData: String,
            cookie: String?,
            sessionFingerprint: String,
        ): BotGuardMintResult {
            val call = mintCalls.incrementAndGet()
            lastSessionFp = sessionFingerprint
            if (mintDelayMs > 0L) delay(mintDelayMs)
            nextError?.let { throw it }
            return BotGuardMintResult(
                playerRequestToken = "player-tok-$call-$videoId",
                streamingDataToken = "stream-tok-$call-$videoId",
                visitorData = visitorData,
                expiresAtMs = clockMs() + ttlMs,
                userAgent = "TestUA/1.0",
            )
        }

        override suspend fun invalidate() {
            invalidateCalls.incrementAndGet()
        }

        override suspend fun reset() {
            invalidateCalls.incrementAndGet()
        }

        override suspend fun close() {
            closeCalls.incrementAndGet()
        }
    }

    @After
    fun tearDown() {
        AndroidContextProvider.resetForTesting()
    }

    @Test
    fun capabilities_declareWebBotGuardAndWebPageAttestationWithWebView() {
        val fake = FakePoTokenMinterClient(clockMs = { 1_000_000L })
        val provider = AndroidTokenProvider(minterClient = fake)

        assertTrue(provider.capabilities.usesWebView)
        assertTrue(provider.capabilities.providers.contains(PoTokenProviderKind.WEB_BOTGUARD))
        assertTrue(provider.capabilities.providers.contains(PoTokenProviderKind.WEBPAGE_ATTESTATION))
    }

    @Test
    fun sessionFingerprint_isDeterministicDiffersByCookieAndVisitorAndHidesSecrets() {
        val rawVisitor = "VISITOR_SECRET_12345"
        val rawCookie = "SAPISID=SUPER_SECRET_COOKIE; SID=XYZ"

        val anon1 = PoTokenIpcProtocol.sessionFingerprint(rawVisitor, null)
        val anon2 = PoTokenIpcProtocol.sessionFingerprint(rawVisitor, "")
        val auth1 = PoTokenIpcProtocol.sessionFingerprint(rawVisitor, rawCookie)
        val diffVisitor = PoTokenIpcProtocol.sessionFingerprint("OTHER_VISITOR", null)

        assertEquals(anon1, anon2)
        assertNotEquals(anon1, auth1)
        assertNotEquals(anon1, diffVisitor)
        assertFalse(auth1.contains("VISITOR_SECRET_12345"))
        assertFalse(auth1.contains("SUPER_SECRET_COOKIE"))
        assertFalse(auth1.contains("SAPISID"))
    }

    @Test
    fun getPoToken_cachesValidTokenAndRefreshesNearExpiry() = runBlocking {
        var now = 1_000_000L
        val fake = FakePoTokenMinterClient(clockMs = { now }, ttlMs = 5 * 60_000L)
        val provider = AndroidTokenProvider(minterClient = fake, clockMs = { now })

        val first = provider.getPoToken("dQw4w9WgXcQ", "visitorA", null)
        assertNotNull(first)
        assertEquals(1, fake.mintCalls.get())

        // Still well before expiry margin -> served from memory cache
        now += 60_000L
        val cached = provider.getPoToken("dQw4w9WgXcQ", "visitorA", null)
        assertEquals(first?.streamingDataToken, cached?.streamingDataToken)
        assertEquals(1, fake.mintCalls.get())

        // Enter the 60s expiry safety window -> refreshes automatically
        now += 4 * 60_000L
        val refreshed = provider.getPoToken("dQw4w9WgXcQ", "visitorA", null)
        assertNotEquals(first?.streamingDataToken, refreshed?.streamingDataToken)
        assertEquals(2, fake.mintCalls.get())
    }

    @Test
    fun getPoToken_deduplicatesConcurrentRequests() = runBlocking {
        val now = 2_000_000L
        val fake = FakePoTokenMinterClient(clockMs = { now }, mintDelayMs = 80L)
        val provider = AndroidTokenProvider(minterClient = fake, clockMs = { now })

        val results = (1..5).map {
            async { provider.getPoToken("dQw4w9WgXcQ", "visitorA", null) }
        }.awaitAll()

        assertEquals(1, fake.mintCalls.get())
        assertTrue(results.all { it != null && it.streamingDataToken == results.first()?.streamingDataToken })
    }

    @Test
    fun getPoToken_clearsCacheAndReMintsOnSessionChange() = runBlocking {
        val now = 3_000_000L
        val fake = FakePoTokenMinterClient(clockMs = { now })
        val provider = AndroidTokenProvider(minterClient = fake, clockMs = { now })

        val anon = provider.getPoToken("dQw4w9WgXcQ", "visitorA", null)
        val authed = provider.getPoToken("dQw4w9WgXcQ", "visitorA", "SAPISID=abc; SID=def")

        assertNotNull(anon)
        assertNotNull(authed)
        assertEquals(2, fake.mintCalls.get())
        assertNotEquals(anon?.streamingDataToken, authed?.streamingDataToken)
        assertEquals(1, provider.currentTelemetry().cachedTokenCount)
    }

    @Test
    fun getPoToken_appliesExponentialCooldownAndResetsOnInvalidate() = runBlocking {
        var now = 4_000_000L
        val fake = FakePoTokenMinterClient(clockMs = { now })
        val provider = AndroidTokenProvider(minterClient = fake, clockMs = { now })

        // First failure -> 30s cooldown
        fake.nextError = BotGuardInitException("po_token.html failed")
        assertNull(provider.getPoToken("dQw4w9WgXcQ", "visitorA", null))
        assertEquals(BotGuardRuntimeStatus.INIT_FAILED, provider.currentTelemetry().runtimeStatus)
        assertEquals(PoTokenErrorKind.BOTGUARD_INIT, provider.currentTelemetry().lastErrorKind)
        assertEquals(30_000L, provider.currentTelemetry().activeCooldownRemainingMs)
        assertEquals(1, fake.mintCalls.get())

        // During cooldown -> short-circuits without hitting minter
        now += 10_000L
        assertNull(provider.getPoToken("dQw4w9WgXcQ", "visitorA", null))
        assertEquals(BotGuardRuntimeStatus.COOLDOWN, provider.currentTelemetry().runtimeStatus)
        assertEquals(1, fake.mintCalls.get())

        // After 30s -> second failure escalates to 60s cooldown
        now += 25_000L
        fake.nextError = BotGuardChallengeException("GenerateIT failed")
        assertNull(provider.getPoToken("dQw4w9WgXcQ", "visitorA", null))
        assertEquals(PoTokenErrorKind.BOTGUARD_CHALLENGE, provider.currentTelemetry().lastErrorKind)
        assertEquals(60_000L, provider.currentTelemetry().activeCooldownRemainingMs)
        assertEquals(2, fake.mintCalls.get())

        // Invalidate resets cooldown & errors immediately
        provider.invalidateAttestation()
        assertEquals(0L, provider.currentTelemetry().activeCooldownRemainingMs)
        assertEquals(1, fake.invalidateCalls.get())

        fake.nextError = null
        val recovered = provider.getPoToken("dQw4w9WgXcQ", "visitorA", null)
        assertNotNull(recovered)
        assertEquals(BotGuardRuntimeStatus.READY, provider.currentTelemetry().runtimeStatus)
        assertEquals(3, fake.mintCalls.get())
    }

    @Test
    fun prewarm_updatesTelemetryAndNeverLeaksSecrets() = runBlocking {
        val now = 5_000_000L
        val fake = FakePoTokenMinterClient(clockMs = { now })
        val secretCookie = "SAPISID=NEVER_LOG_THIS; __Secure-3PSID=TOP_SECRET"
        val secretVisitor = "VISITOR_NEVER_LOG_THIS"
        val provider = AndroidTokenProvider(
            minterClient = fake,
            sessionCookieProvider = { secretCookie },
            visitorDataProvider = { secretVisitor },
            clockMs = { now },
        )

        provider.prewarm(null)
        val token = provider.getPoToken("dQw4w9WgXcQ", "", null)
        assertNotNull(token)
        assertEquals(1, fake.prewarmCalls.get())

        val tel = provider.currentTelemetry()
        val summary = tel.toSanitizedSummary()
        assertEquals(BotGuardRuntimeStatus.READY, tel.runtimeStatus)
        assertFalse(summary.contains("NEVER_LOG_THIS"))
        assertFalse(summary.contains("TOP_SECRET"))
        assertFalse(summary.contains(token!!.streamingDataToken))
        assertFalse(summary.contains(token.playerRequestToken))
    }

    @Test
    fun androidContextProvider_initRequireAndReset() {
        val appContext = ApplicationProvider.getApplicationContext<Context>()
        AndroidContextProvider.resetForTesting()
        assertNull(AndroidContextProvider.getContextOrNull())

        AndroidContextProvider.init(appContext)
        assertEquals(appContext.applicationContext, AndroidContextProvider.requireContext())

        AndroidContextProvider.resetForTesting()
        assertNull(AndroidContextProvider.getContextOrNull())
    }

    @Test
    fun poTokenHtmlAsset_exposesRequiredBridgeAndFunctions() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val html = context.assets.open("po_token.html").bufferedReader(Charsets.UTF_8).use { it.readText() }

        assertTrue(html.contains("AuraPoTokenBridge"))
        assertTrue(html.contains("function loadBotGuard"))
        assertTrue(html.contains("function snapshot"))
        assertTrue(html.contains("function runBotGuard"))
        assertTrue(html.contains("function createPoTokenMinter"))
        assertTrue(html.contains("function obtainPoToken"))
        assertTrue(html.contains("function resetBotGuard"))
        assertTrue(html.contains("notifyStage"))
        assertTrue(html.contains("clearTimeout"))
        assertTrue(html.contains("runEpoch"))
    }

    @Test
    fun timeoutError_preservesExactStageAndTimingsInTelemetry() = runBlocking {
        val now = 6_000_000L
        val fake = FakePoTokenMinterClient(clockMs = { now })
        val provider = AndroidTokenProvider(minterClient = fake, clockMs = { now })

        fake.nextError = com.example.data.remote.potoken.PoTokenServiceException(
            kind = PoTokenErrorKind.TIMEOUT,
            message = "PoTokenService timed out after 45s during BOTGUARD_SNAPSHOT",
            stage = com.example.data.remote.potoken.PoTokenStage.BOTGUARD_SNAPSHOT,
            stageTimings = "WEBVIEW_LOAD=310ms, ATT_GET=620ms, BOTGUARD_VM_INIT=1400ms",
        )

        assertNull(provider.getPoToken("dQw4w9WgXcQ", "visitorA", null))
        val tel = provider.currentTelemetry()
        val summary = tel.toSanitizedSummary()
        assertEquals(PoTokenErrorKind.TIMEOUT, tel.lastErrorKind)
        assertEquals(com.example.data.remote.potoken.PoTokenStage.BOTGUARD_SNAPSHOT, tel.lastStage)
        assertTrue(summary.contains("stage=BOTGUARD_SNAPSHOT"))
        assertTrue(summary.contains("WEBVIEW_LOAD=310ms"))
        assertEquals(1009, PoTokenIpcProtocol.MSG_CANCEL_REQUEST)
        assertEquals(1010, PoTokenIpcProtocol.MSG_STAGE_EVENT)
    }

    @Test
    fun poTokenHtmlAsset_exposesPingBootStatusAndGranularStages() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val html = context.assets.open("po_token.html").bufferedReader(Charsets.UTF_8).use { it.readText() }

        assertTrue(html.contains("function pingPoTokenBridge"))
        assertTrue(html.contains("function checkRuntimeStatus"))
        assertTrue(html.contains("window.__poTokenBootStatus = checkRuntimeStatus"))
        assertTrue(html.contains("bridge.onRuntimeReady"))
        assertTrue(html.contains("BOTGUARD_INTERPRETER_READY"))
        assertTrue(html.contains("BOTGUARD_VM_READY"))
        assertTrue(html.contains("BOTGUARD_SNAPSHOT_READY"))
        assertTrue(html.contains("PO_TOKEN_MINTER_READY"))
        assertTrue(html.contains("PO_TOKEN_GENERATION_SUCCESS"))
        assertTrue(html.contains("recordBootError"))
    }

    @Test
    fun poTokenJsBridge_pingReturnsPongAndInvokesCallback() {
        var pinged = false
        var readyJson = ""
        val bridge = com.example.data.remote.potoken.PoTokenJsBridge(
            onPingCallback = { pinged = true },
            onRuntimeReadyCallback = { readyJson = it },
            onStageCallback = { _, _ -> },
            onBotGuardReadyCallback = {},
            onBotGuardSnapshotCallback = { _, _ -> },
            onMinterReadyCallback = {},
            onPoTokenCallback = { _, _ -> },
            onErrorCallback = { _, _ -> },
        )

        assertEquals("PONG", bridge.ping())
        assertTrue(pinged)
        bridge.onRuntimeReady("""{"ready":true}""")
        assertEquals("""{"ready":true}""", readyJson)
    }

    @Test
    fun bridgeAndRuntimeFailures_preserveExactFirstFailingStageAndStaySeparateFromAuthAndCipher() = runBlocking {
        val now = 7_000_000L
        val fake = FakePoTokenMinterClient(clockMs = { now })
        val provider = AndroidTokenProvider(minterClient = fake, clockMs = { now })

        fake.nextError = BotGuardInitException(
            message = "JS bridge AuraPoTokenBridge unavailable",
            stage = com.example.data.remote.potoken.PoTokenStage.BRIDGE_PING_SUCCESS,
            errorKind = PoTokenErrorKind.JS_BRIDGE_UNAVAILABLE,
            stageTrace = "WEBVIEW_CREATE>WEBVIEW_CREATED>BRIDGE_REGISTERED>HTML_LOAD_STARTED>HTML_PAGE_FINISHED",
        )
        assertNull(provider.getPoToken("dQw4w9WgXcQ", "visitorA", null))
        val tel = provider.currentTelemetry()
        assertEquals(PoTokenErrorKind.JS_BRIDGE_UNAVAILABLE, tel.lastErrorKind)
        assertEquals(com.example.data.remote.potoken.PoTokenStage.BRIDGE_PING_SUCCESS, tel.firstFailingStage)
        assertTrue(tel.toSanitizedSummary().contains("firstFail=BRIDGE_PING_SUCCESS"))
        assertTrue(tel.toSanitizedSummary().contains("lastErr=JS_BRIDGE_UNAVAILABLE"))

        assertEquals(
            com.example.data.remote.StreamErrorCategory.JS_BRIDGE_UNAVAILABLE,
            com.example.data.remote.AudioStreamResolver.classifyThrowableCategory(
                fake.nextError!!,
                fake.nextError!!.message!!,
                true,
            ),
        )

        val runtimeErr = BotGuardInitException(
            message = "BotGuard JS runtime unavailable",
            stage = com.example.data.remote.potoken.PoTokenStage.JS_RUNTIME_READY,
            errorKind = PoTokenErrorKind.BOTGUARD_RUNTIME_UNAVAILABLE,
        )
        assertEquals(
            com.example.data.remote.StreamErrorCategory.BOTGUARD_RUNTIME_UNAVAILABLE,
            com.example.data.remote.AudioStreamResolver.classifyThrowableCategory(
                runtimeErr,
                runtimeErr.message!!,
                true,
            ),
        )
    }

    @Test
    fun poTokenHtmlAsset_passesUnboundSnapshotArgsWithoutForcedObjectOrRestrictiveCsp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val html = context.assets.open("po_token.html").bufferedReader(Charsets.UTF_8).use { it.readText() }

        assertFalse(html.contains("default-src 'none'"))
        assertFalse(html.contains("contentBinding: {}"))
        assertFalse(html.contains("skipPrivacyBuffer: true"))
        assertFalse(html.contains("signedTimestamp: null"))

        val snapshotFnBody = html.substringAfter("function snapshot(epoch)").substringBefore("function runBotGuard")
        assertTrue(snapshotFnBody.contains("asyncSnapshotFn"))
        assertTrue(
            Regex("""asyncSnapshotFn\s*\(\s*function\s*\(\s*resp\s*\)\s*\{[^}]*\}\s*,\s*\[\s*undefined\s*,\s*undefined\s*,\s*signalOutput\s*,\s*undefined\s*\]\s*\)""")
                .containsMatchIn(snapshotFnBody),
        )
    }

    @Test
    fun botGuardMinter_usesBundledWebRemixVersionAndConsistentSapisidOrigin() {
        val expectedVersion = com.metrolist.innertubex.models.YouTubeClient.WEB_REMIX.clientVersion
        assertEquals(expectedVersion, com.example.data.remote.potoken.BotGuardPoTokenMinter.resolveAttGetClientVersion())
        assertNotEquals("1.20250101.01.00", expectedVersion)
        assertEquals("https://www.youtube.com", com.example.data.remote.potoken.BotGuardPoTokenMinter.ATT_GET_ORIGIN)

        val cookie = "__Secure-3PAPISID=test_secret_sapisid_val; SID=test_sid_val"
        val ts = 1_700_000_000L
        val hashForAttOrigin = com.example.data.remote.potoken.BotGuardPoTokenMinter.computeSapisidHash(
            cookie = cookie,
            origin = com.example.data.remote.potoken.BotGuardPoTokenMinter.ATT_GET_ORIGIN,
            timestampSec = ts,
        )
        val hashForMusicOrigin = com.example.data.remote.potoken.BotGuardPoTokenMinter.computeSapisidHash(
            cookie = cookie,
            origin = "https://music.youtube.com",
            timestampSec = ts,
        )
        assertNotNull(hashForAttOrigin)
        assertTrue(hashForAttOrigin!!.startsWith("SAPISIDHASH ${ts}_"))
        assertNotEquals(hashForAttOrigin, hashForMusicOrigin)
    }

    @Test
    fun formatSanitizedHttpError_identifiesFormatsAndRedactsAllSecrets() {
        val rawToken = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789_-"
        val json403 = com.example.data.remote.potoken.BotGuardPoTokenMinter.formatSanitizedHttpError(
            endpoint = "att/get",
            statusCode = 403,
            contentType = "application/json; charset=UTF-8",
            rawBody = """{"error":{"code":403,"status":"PERMISSION_DENIED","message":"Rejected Cookie: SAPISID=SUPER_SECRET_SAP key=AIzaSyDummyKey12345678901234567890 visitorData=VIS_SECRET token=$rawToken"}}""",
        )
        assertTrue(json403.contains("YouTube att/get returned HTTP 403"))
        assertTrue(json403.contains("format=JSON"))
        assertTrue(json403.contains("PERMISSION_DENIED"))
        assertFalse(json403.contains("SUPER_SECRET_SAP"))
        assertFalse(json403.contains("AIzaSyDummyKey"))
        assertFalse(json403.contains("VIS_SECRET"))
        assertFalse(json403.contains(rawToken))

        val proto403 = com.example.data.remote.potoken.BotGuardPoTokenMinter.formatSanitizedHttpError(
            endpoint = "GenerateIT",
            statusCode = 403,
            contentType = "application/json+protobuf",
            rawBody = """[7,"PERMISSION_DENIED","Authorization: SAPISIDHASH 123_abcdef X-Goog-Api-Key: AIzaSySecretKey12345678901234567890 $rawToken"]""",
        )
        assertTrue(proto403.contains("YouTube GenerateIT returned HTTP 403"))
        assertTrue(proto403.contains("format=PROTOBUF_JSON"))
        assertTrue(proto403.contains("contentType=application/json+protobuf"))
        assertFalse(proto403.contains("123_abcdef"))
        assertFalse(proto403.contains("AIzaSySecretKey"))
        assertFalse(proto403.contains(rawToken))

        val html403 = com.example.data.remote.potoken.BotGuardPoTokenMinter.formatSanitizedHttpError(
            endpoint = "GenerateIT",
            statusCode = 403,
            contentType = "text/html; charset=utf-8",
            rawBody = "<html><head><title>Error 403 (Forbidden)!!1</title></head><body>Blocked __Secure-3PSID=SECRET_HTML_COOKIE</body></html>",
        )
        assertTrue(html403.contains("format=HTML"))
        assertTrue(html403.contains("Error 403 (Forbidden)!!1"))
        assertFalse(html403.contains("SECRET_HTML_COOKIE"))

        val err = BotGuardChallengeException(
            message = proto403,
            stage = com.example.data.remote.potoken.PoTokenStage.GENERATE_IT,
        )
        assertEquals(
            com.example.data.remote.StreamErrorCategory.BOTGUARD_CHALLENGE_FAILURE,
            com.example.data.remote.AudioStreamResolver.classifyThrowableCategory(err, err.message!!, true),
        )
    }
}
