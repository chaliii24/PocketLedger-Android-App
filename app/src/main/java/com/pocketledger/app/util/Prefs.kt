package com.pocketledger.app.util

import android.content.Context
import android.content.SharedPreferences

/** Small wrapper around SharedPreferences for app settings. */
object Prefs {

    private const val FILE = "pocketledger_prefs"
    private const val KEY_BIOMETRIC = "biometric_enabled"
    private const val KEY_SEEN_WELCOME = "seen_welcome"
    private const val KEY_USER_NAME = "user_name"
    private const val KEY_DARK_MODE = "dark_mode"

    private fun prefs(context: Context): SharedPreferences =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun isBiometricEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_BIOMETRIC, false)

    fun setBiometricEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_BIOMETRIC, enabled).apply()
    }

    /** Null until the first-run prompt has been answered. */
    fun hasUserProfile(context: Context): Boolean =
        prefs(context).contains(KEY_USER_NAME)

    /** The name typed on first launch, or null if it was skipped/blank. */
    fun userName(context: Context): String? =
        prefs(context).getString(KEY_USER_NAME, null)?.takeIf { it.isNotBlank() }

    fun setUserName(context: Context, name: String?) {
        // Always store the key (even empty) so the prompt is shown only once.
        prefs(context).edit().putString(KEY_USER_NAME, name.orEmpty().trim()).apply()
    }

    fun isDarkMode(context: Context): Boolean =
        prefs(context).getBoolean(KEY_DARK_MODE, false)

    fun setDarkMode(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_DARK_MODE, enabled).apply()
    }

    fun isFirstRun(context: Context): Boolean {
        val first = !prefs(context).getBoolean(KEY_SEEN_WELCOME, false)
        if (first) prefs(context).edit().putBoolean(KEY_SEEN_WELCOME, true).apply()
        return first
    }
}
