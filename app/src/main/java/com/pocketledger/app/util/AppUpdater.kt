package com.pocketledger.app.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.pocketledger.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** GitHub repository the in-app updater pulls releases from. */
object AppUpdateConfig {
    const val GITHUB_OWNER: String = BuildConfig.GITHUB_OWNER
    const val GITHUB_REPO: String = BuildConfig.GITHUB_REPO

    const val LATEST_RELEASE_URL: String =
        "https://api.github.com/repos/$GITHUB_OWNER/$GITHUB_REPO/releases/latest"

    const val APK_NAME: String = "app-update.apk"
}

/** A parsed GitHub release that carries an APK asset. */
data class AppUpdateInfo(
    /** Raw release tag, e.g. "v1.2.0". */
    val tag: String,
    /** Tag with any leading "v" stripped, e.g. "1.2.0". */
    val version: String,
    /** Release body / changelog notes. */
    val notes: String,
    /** Direct download URL of the first `.apk` asset. */
    val apkUrl: String
)

/**
 * Self-contained GitHub Releases updater: checks `releases/latest`,
 * compares semantic versions against [BuildConfig.VERSION_NAME] and
 * streams the APK to `cacheDir/updates/` for the system installer.
 */
object AppUpdater {

    /** Thrown for any network / parse failure; carries a user-facing message. */
    class UpdateException(message: String, cause: Throwable? = null) :
        Exception(message, cause)

    /** Queries the latest GitHub release. Runs on [Dispatchers.IO]. */
    suspend fun check(): AppUpdateInfo = withContext(Dispatchers.IO) {
        val connection = URL(AppUpdateConfig.LATEST_RELEASE_URL)
            .openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 15_000
            connection.readTimeout = 15_000
            connection.setRequestProperty("Accept", "application/vnd.github+json")
            connection.setRequestProperty("User-Agent", "PocketLedger-Updater")

            val code = connection.responseCode
            if (code == 404) {
                throw UpdateException("No releases found yet — check back soon")
            }
            if (code == 403 || code == 429) {
                throw UpdateException(
                    "GitHub's rate limit was reached — try again in a few minutes"
                )
            }
            if (code !in 200..299) {
                throw UpdateException("GitHub returned HTTP $code")
            }

            val body = connection.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(body)

            val tag = json.optString("tag_name").trim()
            if (tag.isEmpty()) throw UpdateException("Release has no version tag")

            val assets = json.optJSONArray("assets")
            var apkUrl: String? = null
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val asset = assets.optJSONObject(i) ?: continue
                    val name = asset.optString("name")
                    if (name.endsWith(".apk", ignoreCase = true)) {
                        apkUrl = asset.optString("browser_download_url")
                        if (!apkUrl.isNullOrEmpty()) break
                    }
                }
            }
            if (apkUrl.isNullOrEmpty()) {
                throw UpdateException("Release $tag has no APK attached")
            }

            AppUpdateInfo(
                tag = tag,
                version = tag.removePrefix("v").removePrefix("V"),
                notes = json.optString("body").trim(),
                apkUrl = apkUrl
            )
        } catch (e: UpdateException) {
            throw e
        } catch (e: Exception) {
            throw UpdateException("Could not reach GitHub: ${e.message ?: "network error"}", e)
        } finally {
            connection.disconnect()
        }
    }

    /** `true` when [remote] (e.g. "1.2.0") is newer than the installed version. */
    fun isNewer(remote: String, current: String = BuildConfig.VERSION_NAME): Boolean {
        val a = remote.split('.', '-', '+').map { it.toIntOrNull() ?: 0 }
        val b = current.split('.', '-', '+').map { it.toIntOrNull() ?: 0 }
        val len = maxOf(a.size, b.size)
        for (i in 0 until len) {
            val left = a.getOrElse(i) { 0 }
            val right = b.getOrElse(i) { 0 }
            if (left != right) return left > right
        }
        return false
    }

    /**
     * Streams the APK to `cacheDir/updates/app-update.apk`, reporting live
     * progress as `0f..1f`. Runs on [Dispatchers.IO].
     */
    suspend fun download(
        context: Context,
        apkUrl: String,
        onProgress: (Float) -> Unit
    ): File = withContext(Dispatchers.IO) {
        val target = File(context.cacheDir, "updates").apply { mkdirs() }
        val file = File(target, AppUpdateConfig.APK_NAME)

        val connection = URL(apkUrl).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 15_000
            connection.readTimeout = 30_000
            connection.setRequestProperty("User-Agent", "PocketLedger-Updater")

            if (connection.responseCode !in 200..299) {
                throw UpdateException("Download failed (HTTP ${connection.responseCode})")
            }

            val total = connection.contentLength.toLong()
            var downloaded = 0L
            val buffer = ByteArray(8 * 1024)

            connection.inputStream.use { input ->
                file.outputStream().use { output ->
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        if (total > 0) {
                            onProgress((downloaded.toFloat() / total).coerceIn(0f, 1f))
                        }
                    }
                }
            }
            onProgress(1f)
            file
        } catch (e: UpdateException) {
            file.delete()
            throw e
        } catch (e: IOException) {
            file.delete()
            throw UpdateException("Download interrupted", e)
        } finally {
            connection.disconnect()
        }
    }

    /** `true` when the user already granted "install unknown apps" for this package. */
    fun canInstall(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
            context.packageManager.canRequestPackageInstalls()

    /** Opens the "install unknown apps" system screen for this package. */
    fun requestInstallPermission(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.startActivity(
                Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}")
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    /** Hands the downloaded APK to the system package installer. */
    fun install(context: Context, apk: File) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apk
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}
