package com.example.data.remote.potoken

import android.content.Context

/**
 * Android-only platform factory creating AURA's [AndroidTokenProvider] backed by the isolated
 * `:potoken` [PoTokenService] via [RemotePoTokenMinter].
 */
object PlatformTokenProvider {

    fun create(
        context: Context? = null,
        sessionCookieProvider: () -> String? = { null },
        visitorDataProvider: () -> String? = { null },
    ): AndroidTokenProvider {
        val resolvedContext = context?.applicationContext ?: AndroidContextProvider.requireContext()
        AndroidContextProvider.init(resolvedContext)
        val remoteMinter = RemotePoTokenMinter(resolvedContext)
        return AndroidTokenProvider(
            minterClient = remoteMinter,
            sessionCookieProvider = sessionCookieProvider,
            visitorDataProvider = visitorDataProvider,
            usesRemoteProcess = true,
        )
    }
}
