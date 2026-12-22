package com.example.data.remote.potoken

import android.content.Context

/**
 * Safely exposes the Android application [Context] to the PO Token runtime across
 * both the main application process and the dedicated `:potoken` service process.
 * Always stores `applicationContext` to prevent Activity/View memory leaks.
 */
object AndroidContextProvider {

    @Volatile
    private var appContext: Context? = null

    fun init(context: Context) {
        if (appContext == null) {
            synchronized(this) {
                if (appContext == null) {
                    appContext = context.applicationContext ?: context
                }
            }
        }
    }

    fun getContextOrNull(): Context? = appContext

    fun requireContext(): Context =
        appContext ?: error("AndroidContextProvider has not been initialized.")

    /**
     * Used exclusively in unit tests to clear state between test runs.
     */
    internal fun resetForTesting() {
        appContext = null
    }
}
