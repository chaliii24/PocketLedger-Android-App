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
import java.net.URLDecoder
import java.security.MessageDigest

/** GitHub repository the in-app updater pulls releases from. */
object AppUpdateConfig {
    const val GITHUB_OWNER: String = BuildConfig.GITHUB_OWNER
    const val GITHUB_REPO: String = BuildConfig.GITHUB_REPO

    private const val WEB_ROOT: String = "https://github.com"

    /**
     * The web page for the newest published release. It answers with a redirect
     * to `…/releases/tag/<tag>`, and that landing URL is where the tag is read
     * from. Plain github.com traffic is NOT counted against the unauthenticated
     * `api.github.com` quota (60 requests/hour), so update checks no longer die
     * with a rate-limit error.
     */
    const val LATEST_RELEASE_URL: String =
        "$WEB_ROOT/$GITHUB_OWNER/$GITHUB_REPO/releases/latest"

    /**
     * Static manifest attached to every release by
     * `.github/workflows/build-apk.yml`:
     * `{"tag": "v1.0.10", "version": "1.0.10", "apk": "PocketLedger.apk",
     *  "sha256": "…", "notes": "…"}`.
     *
     * Fetched first because one request answers the tag, the APK name, the
     * checksum and the changelog. Releases published before the manifest
     * existed simply404 here and fall back to [LATEST_RELEASE_URL].
     */
    const val VERSION_JSON_URL: String =
        "$WEB_ROOT/$GITHUB_OWNER/$GITHUB_REPO/releases/latest/download/version.json"

    /** Name the APK asset is published under in every release. */
    const val RELEASE_APK_NAME: String = "PocketLedger.apk"

    /** Local filename an update is streamed to — never GitHub's asset name. */
    const val APK_NAME: String = "app-update.apk"

    /** Suffix used while a download is still in flight. */
    const val PART_SUFFIX: String = ".part"

    /** Human-facing page for one release, used by the "open release page" flow. */
    fun releasePageUrl(tag: String): String =
        "$WEB_ROOT/$GITHUB_OWNER/$GITHUB_REPO/releases/tag/$tag"

    /**
     * Direct download link of a release's APK. Built from the tag alone, so no
     * API round trip (and no asset listing) is needed to fetch it.
     */
    fun apkDownloadUrl(tag: String, apkName: String = RELEASE_APK_NAME): String =
        "$WEB_ROOT/$GITHUB_OWNER/$GITHUB_REPO/releases/download/$tag/$apkName"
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
 * Self-contained GitHub Releases updater: resolves the newest release tag
 * without touching `api.github.com` (either from the static `version.json`
 * manifest or from the redirect behind `releases/latest`), compares versions
 * against [BuildConfig.VERSION_NAME] and streams the APK to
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

    private const val USER_AGENT = "PocketLedger-Updater"

    /**
     * A check inside this window is answered from the timestamped result in
     * [Prefs] instead of the network, so hammering the Check button can never
     * turn into a stream of requests.
     */
    private const val CHECK_COOLDOWN_MS = 5 * 60_000L

    /** Safety net for a redirect loop. */
    private const val MAX_REDIRECTS = 6

    /** Anything smaller than this cannot be a real APK. */
    private const val MIN_APK_BYTES = 128 * 1024L

    /** Matches an optional "v" prefix, then up to four dotted numbers. */
    private val SEMVER_TAG = Regex("""^[vV]\s*(\d+(?:\.\d+){0,3})""")

    /** Fallback: the first dotted-number run anywhere in the string. */
    private val FIRST_VERSION = Regex("""\d+(?:\.\d+){0,3}""")

    /**
     * Normalises a SHA-256 checksum to lowercase hex, accepting both GitHub's
     * API form (`sha256:<hex>`) and the bare hex written into `version.json`.
     * Returns null when the value is not a real 64-character digest.
     */
    private fun String?.sha256HexOrNull(): String? {
        val value = this?.trim() ?: return null
        val hex = if (value.startsWith("sha256:", ignoreCase = true)) {
            value.substringAfter(':').trim()
        } else {
            value
        }.lowercase()
        return hex.takeIf { candidate ->
            candidate.length == 64 && candidate.all { it in "0123456789abcdef" }
        }
    }

    /** One parsed `version.json` manifest; every field is optional in practice. */
    private data class VersionManifest(
        val tag: String,
        val apkName: String,
        val notes: String,
        val sha256: String?
    )

    /** A response body plus the URL that finally served it (after redirects). */
    private class Landing(val connection: HttpURLConnection, val url: URL)

    /**
     * Resolves the newest release. Runs on [Dispatchers.IO].
     *
     * The result (and the moment it was fetched) is written to [Prefs], so a
     * re-check inside [CHECK_COOLDOWN_MS] is served straight from there and a
     * failed check is never cached — the user can always retry immediately.
     */
    suspend fun check(context: Context): AppUpdateInfo = withContext(Dispatchers.IO) {
        val cachedAt = Prefs.lastUpdateCheckAt(context)
        val cached = Prefs.lastUpdateCheck(context)
        val age = System.currentTimeMillis() - cachedAt
        if (cached != null && age in 0 until CHECK_COOLDOWN_MS) {
            return@withContext cached
        }

        val info = try {
            fetchLatestRelease()
        } catch (e: UpdateException) {
            throw e
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw UpdateException("Could not reach GitHub: ${e.message ?: "network error"}", e)
        }
        Prefs.recordUpdateCheck(context, info)
        info
    }

    /**
     * Resolves tag, APK URL, checksum and changelog of the newest release.
     *
     * The static manifest is tried first (one request for everything); when it
     * is absent the tag comes from the redirect behind `releases/latest`.
     * Neither path ever calls `api.github.com`.
     */
    private fun fetchLatestRelease(): AppUpdateInfo {
        val manifest = fetchManifest()
        val tag = manifest?.tag?.takeIf { it.isNotEmpty() } ?: resolveLatestTag()
        val apkName = manifest?.apkName?.takeIf { it.isNotEmpty() }
            ?: AppUpdateConfig.RELEASE_APK_NAME

        return AppUpdateInfo(
            tag = tag,
            version = tag.removePrefix("v").removePrefix("V"),
            notes = manifest?.notes.orEmpty(),
            apkUrl = AppUpdateConfig.apkDownloadUrl(tag, apkName),
            sha256 = manifest?.sha256
        )
    }

    /** Reads `version.json` when the release ships one; null when it does not. */
    private fun fetchManifest(): VersionManifest? {
        val landing = try {
            openFollowing(AppUpdateConfig.VERSION_JSON_URL, "application/json")
        } catch (e: UpdateException) {
            throw e // a rate limit must surface, not silently fall through
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        } ?: return null

        return try {
            val body = landing.connection.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(body)
            VersionManifest(
                tag = json.optString("tag").trim(),
                apkName = json.optString("apk").trim(),
                notes = json.optString("notes").trim(),
                sha256 = json.optString("sha256").sha256HexOrNull()
            )
        } catch (e: Exception) {
            null // missing or malformed manifest → fall back to the redirect
        } finally {
            landing.connection.disconnect()
        }
    }

    /**
     * Follows the redirect behind `releases/latest` and reads the tag out of
     * the `…/releases/tag/<tag>` URL it lands on.
     */
    private fun resolveLatestTag(): String {
        val landing = openFollowing(AppUpdateConfig.LATEST_RELEASE_URL, "text/html")
            ?: throw UpdateException("No releases found yet — check back soon")
        landing.connection.disconnect()

        val path = landing.url.path
        val marker = "/releases/tag/"
        val start = path.indexOf(marker)
        if (start < 0) throw UpdateException("Could not read the latest release tag")

        val tag = URLDecoder
            .decode(path.substring(start + marker.length).substringBefore('/'), "UTF-8")
            .trim()
        if (tag.isEmpty()) throw UpdateException("Could not read the latest release tag")
        return tag
    }

    /**
     * Opens [url] with redirects followed by hand — `HttpURLConnection` follows
     * them internally and hides the landing URL, which is exactly the part the
     * tag is read from. Returns null on404 (no release / no manifest) and
     * throws [UpdateException] on a rate limit (403/429) or anything else.
     */
    private fun openFollowing(url: String, accept: String): Landing? {
        var current = URL(url)
        var hops = 0
        while (true) {
            val connection = (current.openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false // followed below, so the URL stays readable
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Accept", accept)
            }

            val code = try {
                connection.responseCode
            } catch (e: IOException) {
                connection.disconnect()
                throw UpdateException(
                    "Could not reach GitHub: ${e.message ?: "network error"}", e
                )
            }

            if (code in 300..399) {
                val location = connection.getHeaderField("Location")
                connection.disconnect()
                if (location.isNullOrBlank()) {
                    throw UpdateException("GitHub sent a redirect with no destination")
                }
                if (++hops > MAX_REDIRECTS) {
                    throw UpdateException(
                        "GitHub kept redirecting the update check — try again later"
                    )
                }
                current = URL(current, location) // resolves relative Location headers
                continue
            }
            if (code == 404) {
                connection.disconnect()
                return null
            }
            if (code == 403 || code == 429) {
                val retryAfter = connection.getHeaderField("Retry-After")
                connection.disconnect()
                throw UpdateException(rateLimitMessage(code, retryAfter))
            }
            if (code !in 200..299) {
                connection.disconnect()
                throw UpdateException("GitHub returned HTTP $code")
            }
            return Landing(connection, current)
        }
    }

    /**
     * Wording for403/429: never a dead end — it always says when to try again,
     * using GitHub's own `Retry-After` when the header is there.
     */
    private fun rateLimitMessage(code: Int, retryAfter: String?): String {
        val seconds = retryAfter?.trim()?.toLongOrNull()?.takeIf { it in 1..86_400 }
        val hint = if (seconds != null) {
            "try again in about ${formatDuration(seconds)}"
        } else {
            "wait a few minutes, then tap Check again"
        }
        return "GitHub is limiting how often update checks can run (HTTP $code) — $hint."
    }

    private fun formatDuration(seconds: Long): String = when {
        seconds < 90 -> "$seconds seconds"
        seconds < 5_400 -> "${(seconds + 59) / 60} minutes"
        else -> "${(seconds + 3_599) / 3_600} hours"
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
            if (code == 404) {
                throw UpdateException(
                    "That update is no longer on GitHub — tap Check for updates again"
                )
            }
            if (code == 403 || code == 429) {
                throw UpdateException(
                    rateLimitMessage(code, connection.getHeaderField("Retry-After"))
                )
            }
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
