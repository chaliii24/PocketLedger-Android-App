package com.pocketledger.app.util

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONObject

/** Small wrapper around SharedPreferences for app settings. */
object Prefs {

    private const val FILE = "pocketledger_prefs"
    private const val KEY_BIOMETRIC = "biometric_enabled"
    private const val KEY_SEEN_WELCOME = "seen_welcome"
    private const val KEY_USER_NAME = "user_name"
    private const val KEY_DARK_MODE = "dark_mode"
    private const val KEY_UPDATE_CHECK_AT = "update_check_at"
    private const val KEY_UPDATE_CHECK_CACHE = "update_check_cache"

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

    // ---------- Update checks ----------

    /** Epoch millis of the last *successful* update check, or 0 when never checked. */
    fun lastUpdateCheckAt(context: Context): Long =
        prefs(context).getLong(KEY_UPDATE_CHECK_AT, 0L)

    /**
     * The result of the last successful check, so a re-check inside the
     * updater's cooldown window needs no network request at all. Returns null
     * when nothing was ever checked or the stored blob cannot be read.
     */
    fun lastUpdateCheck(context: Context): AppUpdateInfo? {
        val raw = prefs(context).getString(KEY_UPDATE_CHECK_CACHE, null) ?: return null
        return try {
            val json = JSONObject(raw)
            AppUpdateInfo(
                tag = json.getString("tag"),
                version = json.getString("version"),
                notes = json.optString("notes"),
                apkUrl = json.getString("apkUrl"),
                sha256 = json.optString("sha256").takeIf { it.isNotBlank() }
            )
        } catch (e: Exception) {
            null
        }
    }

    /** Remembers when the last check ran and what it found. */
    fun recordUpdateCheck(
        context: Context,
        info: AppUpdateInfo,
        at: Long = System.currentTimeMillis()
    ) {
        val json = JSONObject()
            .put("tag", info.tag)
            .put("version", info.version)
            .put("notes", info.notes)
            .put("apkUrl", info.apkUrl)
            .put("sha256", info.sha256.orEmpty())
        prefs(context).edit()
            .putLong(KEY_UPDATE_CHECK_AT, at)
            .putString(KEY_UPDATE_CHECK_CACHE, json.toString())
            .apply()
    }
}
