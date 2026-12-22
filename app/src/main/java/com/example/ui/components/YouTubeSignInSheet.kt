package com.example.ui.components

import android.annotation.SuppressLint
import android.net.Uri
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.remote.YouTubeAccountUiState
import com.example.ui.theme.AuraTheme
import com.example.ui.theme.DeepCharcoal
import com.example.ui.theme.EmeraldAurora
import com.example.ui.theme.SubtleCyan
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VelvetRose
import com.example.ui.theme.VoidBlack

private const val YOUTUBE_MUSIC_LOGIN_URL =
    "https://accounts.google.com/ServiceLogin?ltmpl=music&service=youtube&uilel=3&passive=true&continue=https%3A%2F%2Fmusic.youtube.com%2F"

private fun isLikelyEmulator(): Boolean {
    val fingerprint = Build.FINGERPRINT.lowercase()
    val model = Build.MODEL.lowercase()
    val hardware = Build.HARDWARE.lowercase()
    val product = Build.PRODUCT.lowercase()
    val manufacturer = Build.MANUFACTURER.lowercase()
    val brand = Build.BRAND.lowercase()
    val device = Build.DEVICE.lowercase()
    val board = Build.BOARD.lowercase()
    val bootloader = Build.BOOTLOADER.lowercase()
    val soc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        Build.SOC_MODEL.orEmpty().lowercase()
    } else {
        ""
    }
    val combined = "$fingerprint $model $hardware $product $manufacturer $brand $device $board $bootloader $soc"
    return fingerprint.startsWith("generic") ||
        (brand.startsWith("generic") && device.startsWith("generic")) ||
        listOf(
            "emulator",
            "simulator",
            "android sdk built for",
            "goldfish",
            "ranchu",
            "cuttlefish",
            "vsoc",
            "cf_",
            "crosvm",
            "qemu",
            "kvm",
            "gce",
            "swiftshader",
            "virtio",
            "vbox",
            "genymotion",
        ).any { combined.contains(it) } ||
        model.contains("sdk") ||
        product.contains("sdk")
}

private fun isAllowedGoogleAuthUrl(url: String?): Boolean {
    val parsed = url?.let { runCatching { Uri.parse(it) }.getOrNull() } ?: return false
    if (!parsed.scheme.equals("https", ignoreCase = true)) return false
    val host = parsed.host?.lowercase() ?: return false
    return host == "google.com" ||
        host.endsWith(".google.com") ||
        host == "youtube.com" ||
        host.endsWith(".youtube.com") ||
        host == "gstatic.com" ||
        host.endsWith(".gstatic.com") ||
        host == "googleusercontent.com" ||
        host.endsWith(".googleusercontent.com")
}

private fun readYouTubeMusicCookies(): String = runCatching {
    val manager = CookieManager.getInstance()
    manager.flush()
    val musicCookies = manager.getCookie("https://music.youtube.com").orEmpty()
    val youtubeCookies = manager.getCookie("https://www.youtube.com").orEmpty()
    com.example.data.remote.YouTubeAuthManager.sanitizeAndMergeCookies(musicCookies, youtubeCookies)
}.getOrDefault("")

private fun hasSapCookie(cookieHeader: String): Boolean =
    cookieHeader.contains("SAPISID=", ignoreCase = true) ||
        cookieHeader.contains("__Secure-3PAPISID=", ignoreCase = true) ||
        cookieHeader.contains("__Secure-1PAPISID=", ignoreCase = true)

private object SafeSignInTeardownClient : WebViewClient() {
    override fun onRenderProcessGone(
        view: WebView?,
        detail: RenderProcessGoneDetail?,
    ): Boolean = true
}

private val destroyedSignInWebViews: MutableSet<WebView> =
    java.util.Collections.synchronizedSet(
        java.util.Collections.newSetFromMap(java.util.WeakHashMap<WebView, Boolean>()),
    )

private fun safelyDestroyWebView(view: WebView?) {
    if (view == null) return
    if (!destroyedSignInWebViews.add(view)) return
    runCatching {
        view.stopLoading()
        view.webChromeClient = null
        view.webViewClient = SafeSignInTeardownClient
        (view.parent as? ViewGroup)?.removeView(view)
        // Defer destroy() onto the next main-loop turn so teardown never re-enters onRenderProcessGone.
        val posted = view.post {
            runCatching { view.destroy() }
        }
        if (!posted) {
            view.destroy()
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun YouTubeSignInBottomSheet(
    accountState: YouTubeAccountUiState,
    onSubmitCookies: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val palette = AuraTheme.glass.palette
    var isLoadingPage by remember { mutableStateOf(true) }
    var detectedSessionReady by remember { mutableStateOf(false) }
    var autoSubmittedOnce by remember { mutableStateOf(false) }
    var useSoftwareLayer by remember { mutableStateOf(isLikelyEmulator()) }
    var webViewSessionKey by remember { mutableIntStateOf(0) }
    var rendererCrashCount by remember { mutableIntStateOf(0) }
    var rendererErrorMessage by remember { mutableStateOf<String?>(null) }
    var showManualFallback by remember { mutableStateOf(false) }
    var manualCookieInput by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = DeepCharcoal,
        contentColor = TextPrimary,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.90f)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .testTag("youtube_signin_sheet"),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.AccountCircle,
                    contentDescription = null,
                    tint = palette.tertiary,
                    modifier = Modifier.size(24.dp),
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "YouTube Music Sign-In",
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = EmeraldAurora,
                            modifier = Modifier.size(12.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "Official Google login · Encrypted on device",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary,
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("youtube_signin_close_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close sign-in",
                        tint = TextSecondary,
                    )
                }
            }

            if ((isLoadingPage && rendererErrorMessage == null) || accountState.isVerifying) {
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(
                    color = palette.tertiary,
                    trackColor = Color.White.copy(alpha = 0.12f),
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            if (!accountState.errorMessage.isNullOrBlank()) {
                Spacer(Modifier.height(8.dp))
                LiquidGlassCard(
                    shape = RoundedCornerShape(14.dp),
                    tintColor = VelvetRose.copy(alpha = 0.18f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = accountState.errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextPrimary,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp)),
            ) {
                if (rendererErrorMessage != null) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        LiquidGlassCard(
                            shape = RoundedCornerShape(20.dp),
                            tintColor = VelvetRose.copy(alpha = 0.14f),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Rounded.WarningAmber,
                                        contentDescription = null,
                                        tint = VelvetRose,
                                        modifier = Modifier.size(22.dp),
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = "WebView Renderer Stopped",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = TextPrimary,
                                    )
                                }
                                Text(
                                    text = rendererErrorMessage.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary,
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Button(
                                        onClick = {
                                            rendererErrorMessage = null
                                            useSoftwareLayer = true
                                            isLoadingPage = true
                                            webViewSessionKey += 1
                                        },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = SubtleCyan,
                                            contentColor = VoidBlack,
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("youtube_signin_reload_webview"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Refresh,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text("Reload WebView")
                                    }
                                    OutlinedButton(
                                        onClick = { showManualFallback = !showManualFallback },
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Text(
                                            text = if (showManualFallback) "Hide Fallback" else "Paste Cookie",
                                            color = TextPrimary,
                                        )
                                    }
                                }

                                if (showManualFallback) {
                                    Text(
                                        text = "If this virtual device's Chromium renderer cannot run, copy your authenticated Cookie header from music.youtube.com in a desktop browser and paste it below. It will be encrypted immediately on device.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary,
                                    )
                                    OutlinedTextField(
                                        value = manualCookieInput,
                                        onValueChange = { manualCookieInput = it },
                                        label = { Text("YouTube Music Cookie Header") },
                                        visualTransformation = PasswordVisualTransformation(),
                                        singleLine = true,
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedTextColor = TextPrimary,
                                            unfocusedTextColor = TextPrimary,
                                            focusedBorderColor = SubtleCyan,
                                            unfocusedBorderColor = Color.White.copy(alpha = 0.24f),
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("youtube_signin_manual_cookie_input"),
                                    )
                                    Button(
                                        onClick = {
                                            val header = manualCookieInput.trim()
                                            manualCookieInput = ""
                                            onSubmitCookies(header)
                                        },
                                        enabled = manualCookieInput.isNotBlank() && !accountState.isVerifying,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = EmeraldAurora,
                                            contentColor = VoidBlack,
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("youtube_signin_manual_submit"),
                                    ) {
                                        Text("Verify & Encrypt Session")
                                    }
                                }
                            }
                        }
                    }
                } else {
                    key(webViewSessionKey, useSoftwareLayer) {
                        AndroidView(
                            factory = { ctx ->
                                runCatching { CookieManager.getInstance().setAcceptCookie(true) }
                                WebView(ctx).apply {
                                    // Software layer avoids hardware DRM rendernode crashes on virtualized devices.
                                    if (useSoftwareLayer) {
                                        setLayerType(View.LAYER_TYPE_SOFTWARE, null)
                                    }
                                    overScrollMode = View.OVER_SCROLL_NEVER
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                        setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false)
                                    }
                                    runCatching { CookieManager.getInstance().setAcceptThirdPartyCookies(this, true) }
                                    settings.apply {
                                        javaScriptEnabled = true
                                        domStorageEnabled = true
                                        allowFileAccess = false
                                        allowContentAccess = false
                                        mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                                        useWideViewPort = true
                                        loadWithOverviewMode = true
                                        mediaPlaybackRequiresUserGesture = true
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                            safeBrowsingEnabled = false
                                        }
                                    }
                                    webViewClient = object : WebViewClient() {
                                        override fun shouldOverrideUrlLoading(
                                            view: WebView?,
                                            request: WebResourceRequest?,
                                        ): Boolean {
                                            val target = request?.url?.toString()
                                            return !isAllowedGoogleAuthUrl(target)
                                        }

                                        override fun onPageStarted(
                                            view: WebView?,
                                            url: String?,
                                            favicon: android.graphics.Bitmap?,
                                        ) {
                                            isLoadingPage = true
                                        }

                                        override fun onPageFinished(view: WebView?, url: String?) {
                                            isLoadingPage = false
                                            val host = url?.let { runCatching { Uri.parse(it).host?.lowercase() }.getOrNull() }
                                            if (host == "music.youtube.com" || host == "www.youtube.com") {
                                                val cookies = readYouTubeMusicCookies()
                                                if (hasSapCookie(cookies)) {
                                                    detectedSessionReady = true
                                                    if (!autoSubmittedOnce && host == "music.youtube.com") {
                                                        autoSubmittedOnce = true
                                                        onSubmitCookies(cookies)
                                                    }
                                                }
                                            }
                                        }

                                        @RequiresApi(Build.VERSION_CODES.O)
                                        override fun onRenderProcessGone(
                                            view: WebView?,
                                            detail: RenderProcessGoneDetail?,
                                        ): Boolean {
                                            safelyDestroyWebView(view)
                                            isLoadingPage = false
                                            val previousCrashes = rendererCrashCount
                                            rendererCrashCount = previousCrashes + 1
                                            if (!useSoftwareLayer && previousCrashes == 0) {
                                                useSoftwareLayer = true
                                                webViewSessionKey += 1
                                            } else {
                                                showManualFallback = true
                                                rendererErrorMessage =
                                                    "This device's Chromium WebView renderer exited unexpectedly" +
                                                    (if (detail?.didCrash() == true) " (renderer crash)." else " (system reclaimed).") +
                                                    " Use the encrypted cookie fallback below to sign in safely."
                                            }
                                            // Returning true prevents the host app from crashing when the renderer exits.
                                            return true
                                        }
                                    }
                                    loadUrl(YOUTUBE_MUSIC_LOGIN_URL)
                                }
                            },
                            onRelease = { view ->
                                safelyDestroyWebView(view)
                            },
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = when {
                        rendererErrorMessage != null -> "WebView paused safely without crashing LYVORA."
                        detectedSessionReady -> "Session detected on YouTube Music."
                        else -> "Sign in above, then tap Verify Session if not auto-detected."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (detectedSessionReady) EmeraldAurora else TextSecondary,
                    modifier = Modifier.weight(1f),
                )
                Button(
                    onClick = {
                        val cookies = readYouTubeMusicCookies()
                        onSubmitCookies(cookies)
                    },
                    enabled = !accountState.isVerifying && rendererErrorMessage == null,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (detectedSessionReady) EmeraldAurora else SubtleCyan,
                        contentColor = VoidBlack,
                    ),
                    modifier = Modifier.testTag("youtube_signin_verify_button"),
                ) {
                    if (accountState.isVerifying) {
                        CircularProgressIndicator(
                            color = VoidBlack,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                    } else if (detectedSessionReady) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(if (accountState.isVerifying) "Verifying…" else "Verify Session")
                }
            }
        }
    }
}
