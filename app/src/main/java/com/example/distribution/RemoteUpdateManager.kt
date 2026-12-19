package com.example.distribution

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URL
import java.security.MessageDigest

data class RemoteUpdateManifest(
    val versionCode: Int,
    val versionName: String,
    val apkUrl: String,
    val sha256: String,
    val notes: String,
    val expectedPackageName: String = "",
    val expectedSignerSha256: String = ""
)

sealed interface ManifestCheckState {
    data object Idle : ManifestCheckState
    data object Checking : ManifestCheckState
    data class UpToDate(val currentVersion: String, val currentCode: Int) : ManifestCheckState
    data class UpdateAvailable(val manifest: RemoteUpdateManifest) : ManifestCheckState
    data class Downloading(val manifest: RemoteUpdateManifest, val progress: Float) : ManifestCheckState
    data class Verified(val manifest: RemoteUpdateManifest, val file: File, val computedSha256: String) : ManifestCheckState
    data class Error(val message: String) : ManifestCheckState
}

/**
 * Fetches and verifies remote APK update manifests over HTTPS and validates downloaded APKs
 * via SHA-256 in app-specific storage.
 *
 * Uses zero-permission external handoff (Intent.ACTION_VIEW) rather than REQUEST_INSTALL_PACKAGES
 * or ACTION_INSTALL_PACKAGE to preserve Google Play Creator Program eligibility.
 */
object RemoteUpdateManager {

    private const val MAX_MANIFEST_BYTES = 64 * 1024 // 64 KB
    private const val MAX_APK_BYTES = 200L * 1024L * 1024L // 200 MB
    private const val MAX_REDIRECTS = 3
    private val SHA256_REGEX = Regex("^[a-fA-F0-9]{64}$")

    fun validateSafeHttpsUrl(rawUrl: String): String? {
        val clean = rawUrl.trim()
        val parsed = runCatching { URL(clean) }.getOrNull() ?: return null
        if (!parsed.protocol.equals("https", ignoreCase = true)) return null
        val host = parsed.host?.lowercase()?.trim().orEmpty()
        if (host.isEmpty()) return null
        if (host == "localhost" || host.endsWith(".local") || host == "::1" || host == "[::1]") {
            return null
        }
        // Block literal loopback/private/link-local IP addresses to prevent SSRF
        if (isDisallowedIpLiteral(host)) return null
        return clean
    }

    private fun isDisallowedIpLiteral(host: String): Boolean {
        val ipv4Match = Regex("^(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})$").matchEntire(host)
        if (ipv4Match != null) {
            val parts = ipv4Match.groupValues.drop(1).mapNotNull { it.toIntOrNull() }
            if (parts.size != 4 || parts.any { it !in 0..255 }) return true
            val (a, b) = parts[0] to parts[1]
            return a == 127 || a == 10 || a == 0 ||
                (a == 169 && b == 254) ||
                (a == 172 && b in 16..31) ||
                (a == 192 && b == 168)
        }
        return if (host.contains(':')) {
            runCatching {
                val addr = InetAddress.getByName(host)
                addr.isLoopbackAddress || addr.isSiteLocalAddress || addr.isLinkLocalAddress || addr.isAnyLocalAddress
            }.getOrDefault(true)
        } else false
    }

    fun isValidSha256Hex(sha256: String): Boolean =
        sha256.trim().isEmpty() || SHA256_REGEX.matches(sha256.trim())

    fun parseManifestJson(rawJson: String): Result<RemoteUpdateManifest> = runCatching {
        require(rawJson.length <= MAX_MANIFEST_BYTES) { "Update manifest is too large." }
        val json = JSONObject(rawJson)
        val versionCode = json.optInt("versionCode", -1)
        require(versionCode > 0) { "Manifest is missing a valid positive versionCode." }
        val versionName = json.optString("versionName", "").trim().take(24)
        require(versionName.isNotEmpty()) { "Manifest is missing versionName." }
        val rawApkUrl = json.optString("apkUrl", "").trim()
        val safeApkUrl = requireNotNull(validateSafeHttpsUrl(rawApkUrl)) {
            "Manifest apkUrl must be a valid public HTTPS URL."
        }
        val sha256 = json.optString("sha256", "").trim().lowercase()
        require(isValidSha256Hex(sha256)) {
            "Manifest sha256 must be 64 hexadecimal characters."
        }
        val notes = json.optString("notes", "").trim().take(500)
        val expectedPackageName = json.optString("expectedPackageName", "").trim().take(120)
        val expectedSignerSha256 = json.optString("expectedSignerSha256", "").trim().lowercase()
        require(isValidSha256Hex(expectedSignerSha256)) {
            "Manifest expectedSignerSha256 must be 64 hexadecimal characters."
        }
        RemoteUpdateManifest(
            versionCode = versionCode,
            versionName = versionName,
            apkUrl = safeApkUrl,
            sha256 = sha256,
            notes = notes,
            expectedPackageName = expectedPackageName,
            expectedSignerSha256 = expectedSignerSha256
        )
    }

    fun isNewerBuild(manifest: RemoteUpdateManifest, currentVersionCode: Int = BuildConfig.VERSION_CODE): Boolean =
        manifest.versionCode > currentVersionCode

    suspend fun fetchManifest(manifestUrl: String): Result<RemoteUpdateManifest> = withContext(Dispatchers.IO) {
        runCatching {
            val safeUrl = requireNotNull(validateSafeHttpsUrl(manifestUrl)) {
                "Enter a valid public https:// manifest URL."
            }
            val conn = openSafeHttpsConnection(safeUrl)
            try {
                val code = conn.responseCode
                require(code in 200..299) { "Server returned HTTP $code for update manifest." }
                val body = conn.inputStream.buffered().use { input ->
                    val buffer = ByteArray(4096)
                    val out = StringBuilder()
                    var total = 0
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        total += read
                        require(total <= MAX_MANIFEST_BYTES) { "Manifest exceeded 64 KB limit." }
                        out.append(String(buffer, 0, read, Charsets.UTF_8))
                    }
                    out.toString()
                }
                parseManifestJson(body).getOrThrow()
            } finally {
                conn.disconnect()
            }
        }
    }

    suspend fun downloadAndVerifyApk(
        context: Context,
        manifest: RemoteUpdateManifest,
        onProgress: (Float) -> Unit
    ): Result<Pair<File, String>> = withContext(Dispatchers.IO) {
        runCatching {
            val safeUrl = requireNotNull(validateSafeHttpsUrl(manifest.apkUrl)) {
                "APK download URL must use public HTTPS."
            }
            val updatesDir = (context.getExternalFilesDir("updates") ?: File(context.cacheDir, "updates")).apply {
                mkdirs()
            }
            val safeVersion = manifest.versionCode.coerceAtLeast(1)
            val destFile = File(updatesDir, "snakes-ladders-build-$safeVersion.apk")
            // Ensure canonical destination stays strictly inside updatesDir
            require(destFile.canonicalPath.startsWith(updatesDir.canonicalPath + File.separator)) {
                "Invalid destination path."
            }

            val conn = openSafeHttpsConnection(safeUrl)
            try {
                val code = conn.responseCode
                require(code in 200..299) { "APK download failed with HTTP $code." }
                val totalLen = conn.contentLengthLong.takeIf { it in 1..MAX_APK_BYTES } ?: -1L
                val digest = MessageDigest.getInstance("SHA-256")

                var downloaded = 0L
                conn.inputStream.buffered().use { input ->
                    FileOutputStream(destFile).use { output ->
                        val buffer = ByteArray(8192)
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            downloaded += read
                            if (downloaded > MAX_APK_BYTES) {
                                destFile.delete()
                                throw IllegalStateException("APK exceeded maximum allowed size (200 MB).")
                            }
                            digest.update(buffer, 0, read)
                            output.write(buffer, 0, read)
                            if (totalLen > 0) {
                                onProgress((downloaded.toFloat() / totalLen.toFloat()).coerceIn(0f, 1f))
                            }
                        }
                    }
                }
                require(downloaded > 0L) {
                    destFile.delete()
                    "Downloaded APK file was empty."
                }
                val computedHex = digest.digest().joinToString("") { "%02x".format(it) }
                if (manifest.sha256.isNotEmpty() && !MessageDigest.isEqual(
                        computedHex.lowercase().toByteArray(Charsets.US_ASCII),
                        manifest.sha256.lowercase().toByteArray(Charsets.US_ASCII)
                    )
                ) {
                    destFile.delete()
                    throw SecurityException("SHA-256 mismatch! File deleted for safety.")
                }
                verifyApkArchiveMetadata(context, destFile, manifest)
                onProgress(1f)
                destFile to computedHex
            } finally {
                conn.disconnect()
            }
        }
    }

    /**
     * Validates downloaded APK package identity and optional signer SHA-256 fingerprint.
     * Deletes the file immediately if verification fails.
     */
    private fun verifyApkArchiveMetadata(context: Context, apkFile: File, manifest: RemoteUpdateManifest) {
        if (manifest.expectedPackageName.isEmpty() && manifest.expectedSignerSha256.isEmpty()) return
        val pm = context.packageManager
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            @Suppress("DEPRECATION")
            PackageManager.GET_SIGNATURES
        }
        val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageArchiveInfo(
                apkFile.absolutePath,
                PackageManager.PackageInfoFlags.of(flags.toLong())
            )
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageArchiveInfo(apkFile.absolutePath, flags)
        } ?: run {
            apkFile.delete()
            throw SecurityException("Downloaded file is not a valid Android APK archive.")
        }
        val expectedPkg = manifest.expectedPackageName.ifEmpty { context.packageName }
        if (info.packageName != expectedPkg) {
            apkFile.delete()
            throw SecurityException("APK package mismatch (found ${info.packageName}, expected $expectedPkg).")
        }
        if (manifest.expectedSignerSha256.isNotEmpty()) {
            val signerBytes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val signingInfo = info.signingInfo
                when {
                    signingInfo == null -> null
                    signingInfo.hasMultipleSigners() -> signingInfo.apkContentsSigners?.firstOrNull()?.toByteArray()
                    else -> signingInfo.signingCertificateHistory?.firstOrNull()?.toByteArray()
                        ?: signingInfo.apkContentsSigners?.firstOrNull()?.toByteArray()
                }
            } else {
                @Suppress("DEPRECATION")
                info.signatures?.firstOrNull()?.toByteArray()
            }
            if (signerBytes == null) {
                apkFile.delete()
                throw SecurityException("APK signature missing; file deleted for safety.")
            }
            val actualSignerHex = MessageDigest.getInstance("SHA-256")
                .digest(signerBytes)
                .joinToString("") { "%02x".format(it) }
            if (!MessageDigest.isEqual(
                    actualSignerHex.lowercase().toByteArray(Charsets.US_ASCII),
                    manifest.expectedSignerSha256.lowercase().toByteArray(Charsets.US_ASCII)
                )
            ) {
                apkFile.delete()
                throw SecurityException("APK signing certificate does not match trusted release key.")
            }
        }
    }

    /**
     * Zero-permission Creator Program-compliant share of a verified APK file via FileProvider chooser.
     */
    fun shareVerifiedApk(context: Context, apkFile: File, versionName: String): Boolean {
        return runCatching {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "application/vnd.android.package-archive"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "Snakes & Ladders Ultimate v$versionName (Verified APK)")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(
                Intent.createChooser(intent, "Open or Share Verified APK").apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
            true
        }.getOrDefault(false)
    }

    /**
     * Zero-permission Creator Program-compliant handoff to open a verified APK file via
     * Intent.ACTION_VIEW + FileProvider (does not use REQUEST_INSTALL_PACKAGES,
     * ACTION_INSTALL_PACKAGE, or PackageInstaller).
     */
    fun openVerifiedApkWithViewer(context: Context, apkFile: File): Boolean {
        return runCatching {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    /**
     * Zero-permission external browser handoff for downloading/installing updates.
     */
    fun openVerifiedReleaseInBrowser(context: Context, apkUrl: String): Boolean {
        val safe = validateSafeHttpsUrl(apkUrl) ?: return false
        return runCatching {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(safe)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
            true
        }.getOrDefault(false)
    }

    private fun openSafeHttpsConnection(startUrl: String): HttpURLConnection {
        var currentUrl = startUrl
        repeat(MAX_REDIRECTS + 1) {
            val validated = requireNotNull(validateSafeHttpsUrl(currentUrl)) {
                "Redirect target must use public HTTPS."
            }
            val conn = (URL(validated).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 10_000
                readTimeout = 15_000
                requestMethod = "GET"
                setRequestProperty("Accept", "application/json, application/vnd.android.package-archive, */*")
            }
            val status = conn.responseCode
            if (status in listOf(301, 302, 303, 307, 308)) {
                val loc = conn.getHeaderField("Location")
                conn.disconnect()
                require(!loc.isNullOrBlank()) { "Redirect missing Location header." }
                currentUrl = URL(URL(validated), loc).toString()
            } else {
                return conn
            }
        }
        throw IllegalStateException("Too many redirects while checking update.")
    }
}
