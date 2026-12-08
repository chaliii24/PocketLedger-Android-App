package com.pocketledger.app.util

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.pocketledger.app.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** GitHub repository the in-app updater pulls releases from. */
object AppUpdateConfig {
    const val GITHUB_OWNER: String = BuildConfig.GITHUB_OWNER
    const val GITHUB_REPO: String = BuildConfig.GITHUB_REPO

    const val LATEST_RELEASE_URL: String =
        "https://api.github.com/repos/$GITHUB_OWNER/$GITHUB_REPO/releases/latest"

    const val APK_NAME: String = "app-update.apk"

    /** Suffix used while a download is still in flight. */
    const val PART_SUFFIX: String = ".part"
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
    val apkUrl: String,
    /** SHA-256 hex of the APK asset as published by GitHub, when provided. */
    val sha256: String? = null
)

/**
 * Self-contained GitHub Releases updater: checks `releases/latest`,
 * compares versions against [BuildConfig.VERSION_NAME] and streams the APK to
 * `cacheDir/updates/` for the system installer.
 *
 * Downloads go to a `.part` file first and are only promoted once they have
 * been checked (size, ZIP header, package name, version code and signing key),
 * so a cancelled or truncated download can never reach the installer.
 */
object AppUpdater {

    /** Thrown for any network / parse / verification failure; user-facing message. */
    open class UpdateException(message: String, cause: Throwable? = null) :
        Exception(message, cause)

    /**
     * The downloaded APK cannot be installed *over* the installed app because
     * the signing keys differ. Android blocks this permanently for that pair of
     * builds, so the UI turns this into a guided backup → reinstall → restore
     * flow instead of a bare error.
     */
    class SignatureMismatchException(message: String) : UpdateException(message)

    private const val CONNECT_TIMEOUT_MS = 15_000
    private const val READ_TIMEOUT_MS = 30_000
    private const val BUFFER_SIZE = 16 * 1024

    /** Anything smaller than this cannot be a real APK. */
    private const val MIN_APK_BYTES = 128 * 1024L

    /** Matches an optional "v" prefix, then up to four dotted numbers. */
    private val SEMVER_TAG = Regex("""^[vV]\s*(\d+(?:\.\d+){0,3})""")

    /** Fallback: the first dotted-number run anywhere in the string. */
    private val FIRST_VERSION = Regex("""\d+(?:\.\d+){0,3}""")

    /** GitHub reports asset digests as `sha256:<hex>`; returns the hex or null. */
    private fun String?.sha256HexOrNull(): String? {
        val value = this?.trim() ?: return null
        if (!value.startsWith("sha256:", ignoreCase = true)) return null
        val hex = value.substringAfter(':').trim().lowercase()
        return hex.takeIf { candidate ->
            candidate.length == 64 && candidate.all { it in "0123456789abcdef" }
        }
    }

    /** Queries the latest GitHub release. Runs on [Dispatchers.IO]. */
    suspend fun check(): AppUpdateInfo = withContext(Dispatchers.IO) {
        val connection = URL(AppUpdateConfig.LATEST_RELEASE_URL)
            .openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = CONNECT_TIMEOUT_MS
            connection.readTimeout = READ_TIMEOUT_MS
            connection.instanceFollowRedirects = true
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
            var apkSha256: String? = null
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val asset = assets.optJSONObject(i) ?: continue
                    val name = asset.optString("name")
                    if (name.endsWith(".apk", ignoreCase = true)) {
                        apkUrl = asset.optString("browser_download_url")
                        if (!apkUrl.isNullOrEmpty()) {
                            // Optional integrity data: "digest": "sha256:<hex>".
                            apkSha256 = asset.optString("digest").sha256HexOrNull()
                            break
                        }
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
                apkUrl = apkUrl,
                sha256 = apkSha256
            )
        } catch (e: UpdateException) {
            throw e
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw UpdateException("Could not reach GitHub: ${e.message ?: "network error"}", e)
        } finally {
            connection.disconnect()
        }
    }

    /**
     * Splits a version string into numeric segments, e.g. "v1.2.10" -> [1, 2, 10].
     * Tags with extra text ("release-1.2.0", "PocketLedger v1.2.0") still work.
     */
    fun parseVersion(raw: String): List<Int> {
        val text = raw.trim()
        if (text.isEmpty()) return emptyList()
        val tagMatch = SEMVER_TAG.find(text)
        val digits = when {
            tagMatch != null && tagMatch.groupValues[1].isNotEmpty() -> tagMatch.groupValues[1]
            else -> FIRST_VERSION.find(text)?.value ?: return emptyList()
        }
        return digits.split('.').map { it.toIntOrNull() ?: 0 }
    }

    /** `true` when [remote] (e.g. "1.2.0") is newer than the installed version. */
    fun isNewer(remote: String, current: String = BuildConfig.VERSION_NAME): Boolean {
        val a = parseVersion(remote)
        if (a.isEmpty()) return false
        val b = parseVersion(current)
        for (i in 0 until maxOf(a.size, b.size)) {
            val left = a.getOrElse(i) { 0 }
            val right = b.getOrElse(i) { 0 }
            if (left != right) return left > right
        }
        return false
    }

    /**
     * Streams the APK to `cacheDir/updates/`, reporting progress as `0f..1f`.
     * The file is verified (size, ZIP header, package, version, signature and
     * [expectedSha256] when known) before it is handed back. Runs on [Dispatchers.IO].
     */
    suspend fun download(
        context: Context,
        apkUrl: String,
        expectedSha256: String? = null,
        onProgress: (Float) -> Unit
    ): File = withContext(Dispatchers.IO) {
        val directory = File(context.cacheDir, "updates").apply { mkdirs() }
        val target = File(directory, AppUpdateConfig.APK_NAME)
        val part = File(directory, AppUpdateConfig.APK_NAME + AppUpdateConfig.PART_SUFFIX)

        // Never leave a previous attempt's bytes in place.
        part.delete()

        var connection: HttpURLConnection? = null
        try {
            connection = (URL(apkUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = true
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("User-Agent", "PocketLedger-Updater")
                setRequestProperty("Accept", "application/octet-stream")
            }

            val code = connection.responseCode
            if (code !in 200..299) {
                throw UpdateException("Download failed (HTTP $code)")
            }

            // -1 when GitHub does not send a length; progress is then reported
            // as a spinner rather than a bar.
            val total = connection.contentLengthLong
            var downloaded = 0L
            val buffer = ByteArray(BUFFER_SIZE)

            connection.inputStream.use { input ->
                part.outputStream().use { output ->
                    while (true) {
                        currentCoroutineContext().ensureActive()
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

            if (total > 0 && downloaded != total) {
                throw UpdateException(
                    "Download stopped early ($downloaded of $total bytes) — try again"
                )
            }

            verify(context, part, total)

            expectedSha256?.let { expected ->
                if (!sha256Of(part).equals(expected, ignoreCase = true)) {
                    throw UpdateException(
                        "The download did not match GitHub's published checksum — try again"
                    )
                }
            }

            if (target.exists() && !target.delete()) {
                throw UpdateException("Could not replace the previous download")
            }
            if (!part.renameTo(target)) {
                throw UpdateException("Could not save the downloaded update")
            }
            onProgress(1f)
            target
        } catch (e: UpdateException) {
            part.delete()
            throw e
        } catch (e: CancellationException) {
            part.delete()
            throw e
        } catch (e: IOException) {
            part.delete()
            throw UpdateException(
                "Download interrupted — check your connection and try again",
                e
            )
        } catch (e: Exception) {
            part.delete()
            throw UpdateException(e.message ?: "Download failed", e)
        } finally {
            connection?.disconnect()
        }
    }

    /**
     * Rejects anything the system installer would refuse, so the user gets a
     * readable reason instead of a bare "App not installed" dialog.
     */
    private fun verify(context: Context, apk: File, expectedBytes: Long) {
        if (!apk.isFile || apk.length() < MIN_APK_BYTES) {
            throw UpdateException("The downloaded file is not a complete APK — try again")
        }
        if (expectedBytes > 0 && apk.length() != expectedBytes) {
            throw UpdateException("The downloaded APK is incomplete — try again")
        }

        val header = ByteArray(2)
        val headerRead = apk.inputStream().use { it.read(header) }
        if (headerRead < 2 ||
            header[0] != 'P'.code.toByte() ||
            header[1] != 'K'.code.toByte()
        ) {
            throw UpdateException(
                "GitHub sent a web page instead of the APK — try again in a few minutes"
            )
        }

        val archive = runCatching { archiveInfo(context, apk) }.getOrNull()
            ?: throw UpdateException("The downloaded file is not a valid APK")
        if (archive.packageName != context.packageName) {
            throw UpdateException(
                "That file is ${archive.packageName}, not ${context.packageName}"
            )
        }

        val installed = runCatching { installedInfo(context) }.getOrNull() ?: return

        val remoteCode = versionCodeOf(archive)
        val localCode = versionCodeOf(installed)
        if (remoteCode in 1 until localCode) {
            throw UpdateException(
                "This build (versionCode $remoteCode) is older than the installed " +
                    "one ($localCode) — pick the newest release instead"
            )
        }

        val remoteSigners = signerDigests(archive, includeHistory = false)
        val installedSigners = signerDigests(installed, includeHistory = true)
        if (remoteSigners.isNotEmpty() && installedSigners.isNotEmpty() &&
            remoteSigners.none { it in installedSigners }
        ) {
            throw SignatureMismatchException(
                "This update is signed with a different key than the copy of " +
                    "PocketLedger you have installed, so Android refuses to install it " +
                    "over the top. Back up your data, uninstall PocketLedger and install " +
                    "this version once — every future update will then install normally."
            )
        }
    }

    /** SHA-256 of a whole file, as lowercase hex. */
    private fun sha256Of(file: File): String = file.inputStream().use { input ->
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(BUFFER_SIZE)
        while (true) {
            val read = input.read(buffer)
            if (read == -1) break
            digest.update(buffer, 0, read)
        }
        digest.digest().joinToString(separator = "") { byte -> "%02x".format(byte) }
    }

    private fun signatureFlags(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            @Suppress("DEPRECATION")
            PackageManager.GET_SIGNATURES
        }

    private fun archiveInfo(context: Context, apk: File): PackageInfo? =
        context.packageManager.getPackageArchiveInfo(apk.absolutePath, signatureFlags())

    private fun installedInfo(context: Context): PackageInfo =
        context.packageManager.getPackageInfo(context.packageName, signatureFlags())

    private fun versionCodeOf(info: PackageInfo): Long =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            info.versionCode.toLong()
        }

    /** SHA-256 digests of the certificates that signed [info]. */
    private fun signerDigests(info: PackageInfo, includeHistory: Boolean): Set<String> {
        val signatures: Array<Signature> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val signing = info.signingInfo ?: return emptySet()
            when {
                signing.hasMultipleSigners() -> signing.apkContentsSigners
                includeHistory && signing.signingCertificateHistory.isNotEmpty() ->
                    signing.signingCertificateHistory
                else -> signing.apkContentsSigners
            }
        } else {
            @Suppress("DEPRECATION")
            info.signatures ?: return emptySet()
        }
        return signatures.mapNotNull { it.sha256() }.toSet()
    }

    private fun Signature.sha256(): String? = runCatching {
        MessageDigest.getInstance("SHA-256")
            .digest(toByteArray())
            .joinToString(separator = "") { byte -> "%02x".format(byte) }
    }.getOrNull()

    /** `true` when the user already granted "install unknown apps" for this package. */
    fun canInstall(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
            context.packageManager.canRequestPackageInstalls()

    /** Opens the "install unknown apps" system screen for this package. */
    fun requestInstallPermission(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching {
                context.startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:${context.packageName}")
                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        }
    }

    /** Hands a verified APK to the system package installer. */
    fun install(context: Context, apk: File) {
        if (!apk.isFile || apk.length() == 0L) {
            throw UpdateException("The downloaded update is missing — download it again")
        }
        val uri = try {
            FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apk
            )
        } catch (e: IllegalArgumentException) {
            throw UpdateException("Could not hand the update to the system installer", e)
        }
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(intent)
        } catch (e: Exception) {
            throw UpdateException(
                "No app installer is available on this device — install the APK " +
                    "from the release page instead",
                e
            )
        }
    }
}
