package com.campus.network.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

data class RemoteAppVersion(
    val versionCode: Int,
    val versionName: String,
    val minSupportedVersionCode: Int,
    val forceUpdate: Boolean,
    val apkUrl: String,
    val sha256: String? = null
)

enum class ApkInstallLaunchResult {
    LAUNCHED_INSTALLER,
    NEEDS_UNKNOWN_SOURCES_PERMISSION,
    FAILED
}

/**
 * Pure JVM-testable version comparison and manifest parsing policy (zero reflection/org.json).
 */
object AppUpdatePolicy {

    fun parseManifestJson(rawJson: String, fallbackApkUrl: String): RemoteAppVersion? {
        val trimmed = rawJson.trim()
        if (!trimmed.startsWith("{") || !trimmed.endsWith("}")) return null

        val versionCode = extractIntField(trimmed, "versionCode") ?: return null
        val versionName = extractStringField(trimmed, "versionName")?.takeIf { it.isNotBlank() } ?: return null
        val minSupported = extractIntField(trimmed, "minSupportedVersionCode") ?: versionCode
        val forceUpdate = extractBooleanField(trimmed, "forceUpdate") ?: true
        val rawUrl = extractStringField(trimmed, "apkUrl")?.trim().orEmpty()
        val resolvedUrl = rawUrl.ifBlank { fallbackApkUrl.trim() }
        if (!resolvedUrl.startsWith("https://")) return null
        val sha256 = extractStringField(trimmed, "sha256")?.trim()?.takeIf { it.isNotBlank() }

        return RemoteAppVersion(
            versionCode = versionCode,
            versionName = versionName,
            minSupportedVersionCode = minSupported,
            forceUpdate = forceUpdate,
            apkUrl = resolvedUrl,
            sha256 = sha256
        )
    }

    fun compareSemVer(remoteVersion: String, localVersion: String): Int {
        val rParts = parseVersionParts(remoteVersion)
        val lParts = parseVersionParts(localVersion)
        val count = maxOf(rParts.size, lParts.size)
        for (i in 0 until count) {
            val r = rParts.getOrElse(i) { 0 }
            val l = lParts.getOrElse(i) { 0 }
            if (r != l) return r.compareTo(l)
        }
        return 0
    }

    fun isUpdateRequired(
        localVersionCode: Int,
        localVersionName: String,
        remote: RemoteAppVersion
    ): Boolean {
        if (!remote.apkUrl.startsWith("https://")) return false
        if (remote.versionCode > localVersionCode) return true
        if (remote.minSupportedVersionCode > localVersionCode) return true
        return compareSemVer(remote.versionName, localVersionName) > 0
    }

    private fun parseVersionParts(version: String): List<Int> =
        version.trim()
            .substringBefore('-')
            .substringBefore('+')
            .split('.')
            .map { token -> token.filter { it.isDigit() }.toIntOrNull() ?: 0 }

    private fun extractStringField(json: String, key: String): String? {
        val pattern = Regex(""""${Regex.escape(key)}"\s*:\s*"([^"\\]*(?:\\.[^"\\]*)*)"""")
        val raw = pattern.find(json)?.groupValues?.getOrNull(1) ?: return null
        return raw.replace("\\/", "/").replace("\\\"", "\"")
    }

    private fun extractIntField(json: String, key: String): Int? {
        val pattern = Regex(""""${Regex.escape(key)}"\s*:\s*(-?\d+)""")
        return pattern.find(json)?.groupValues?.getOrNull(1)?.toIntOrNull()
    }

    private fun extractBooleanField(json: String, key: String): Boolean? {
        val pattern = Regex(""""${Regex.escape(key)}"\s*:\s*(true|false)""")
        return pattern.find(json)?.groupValues?.getOrNull(1)?.toBooleanStrictOrNull()
    }
}

/**
 * Checks the hosted Firebase version manifest (`version.json`), downloads the signed release APK
 * with HTTPS redirect & optional SHA-256 verification, and launches Android's package installer.
 */
object AppUpdateManager {
    private const val CONNECT_TIMEOUT_MS = 8_000
    private const val READ_TIMEOUT_MS = 20_000
    private const val MAX_REDIRECT_HOPS = 5

    suspend fun checkForUpdate(
        manifestUrl: String,
        fallbackApkUrl: String,
        localVersionCode: Int,
        localVersionName: String
    ): RemoteAppVersion? = withContext(Dispatchers.IO) {
        if (!manifestUrl.startsWith("https://")) return@withContext null
        runCatching {
            val cacheBustedUrl = if (manifestUrl.contains('?')) {
                "$manifestUrl&t=${System.currentTimeMillis()}"
            } else {
                "$manifestUrl?t=${System.currentTimeMillis()}"
            }
            val conn = openHttpsConnection(cacheBustedUrl)
            try {
                if (conn.responseCode !in 200..299) return@runCatching null
                val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                val remote = AppUpdatePolicy.parseManifestJson(body, fallbackApkUrl) ?: return@runCatching null
                if (AppUpdatePolicy.isUpdateRequired(localVersionCode, localVersionName, remote)) {
                    remote
                } else {
                    null
                }
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }

    suspend fun downloadApk(
        context: Context,
        remote: RemoteAppVersion,
        onProgress: (Int) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val updatesDir = File(context.applicationContext.cacheDir, "apk_updates").apply { mkdirs() }
            val tempFile = File(updatesDir, "patriarch-update.apk.part")
            val finalFile = File(updatesDir, "patriarch-update.apk")
            if (tempFile.exists()) tempFile.delete()

            val conn = openHttpsConnectionFollowingRedirects(remote.apkUrl)
            try {
                if (conn.responseCode !in 200..299) {
                    error("Server returned HTTP ${conn.responseCode}")
                }
                val totalBytes = conn.contentLengthLong
                val digest = MessageDigest.getInstance("SHA-256")
                var downloaded = 0L
                var lastPct = -1

                conn.inputStream.use { input ->
                    FileOutputStream(tempFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            digest.update(buffer, 0, read)
                            downloaded += read
                            if (totalBytes > 0L) {
                                val pct = ((downloaded * 100L) / totalBytes).toInt().coerceIn(0, 100)
                                if (pct != lastPct) {
                                    lastPct = pct
                                    onProgress(pct)
                                }
                            }
                        }
                        output.fd.sync()
                    }
                }

                val expectedSha = remote.sha256?.trim()?.lowercase()
                if (!expectedSha.isNullOrBlank()) {
                    val actualSha = digest.digest().joinToString("") { "%02x".format(it) }
                    if (actualSha != expectedSha) {
                        tempFile.delete()
                        error("Downloaded package verification failed. Please retry.")
                    }
                }

                if (finalFile.exists()) finalFile.delete()
                if (!tempFile.renameTo(finalFile)) {
                    tempFile.copyTo(finalFile, overwrite = true)
                    tempFile.delete()
                }
                onProgress(100)
                finalFile
            } finally {
                conn.disconnect()
            }
        }
    }

    fun launchApkInstaller(context: Context, apkFile: File): ApkInstallLaunchResult {
        val appContext = context.applicationContext
        if (!apkFile.exists()) return ApkInstallLaunchResult.FAILED

        if (!appContext.packageManager.canRequestPackageInstalls()) {
            val permissionIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${appContext.packageName}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            return if (runCatching { appContext.startActivity(permissionIntent) }.isSuccess) {
                ApkInstallLaunchResult.NEEDS_UNKNOWN_SOURCES_PERMISSION
            } else {
                ApkInstallLaunchResult.FAILED
            }
        }

        val apkUri = runCatching {
            FileProvider.getUriForFile(
                appContext,
                "${appContext.packageName}.update.fileprovider",
                apkFile
            )
        }.getOrNull() ?: return ApkInstallLaunchResult.FAILED

        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(apkUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return if (runCatching { appContext.startActivity(installIntent) }.isSuccess) {
            ApkInstallLaunchResult.LAUNCHED_INSTALLER
        } else {
            ApkInstallLaunchResult.FAILED
        }
    }

    fun openDownloadInBrowser(context: Context, apkUrl: String) {
        if (!apkUrl.startsWith("https://")) return
        runCatching {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(apkUrl)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
        }
    }

    private fun openHttpsConnectionFollowingRedirects(initialUrl: String): HttpURLConnection {
        var currentUrl = initialUrl
        repeat(MAX_REDIRECT_HOPS + 1) {
            if (!currentUrl.startsWith("https://")) {
                error("Refused non-HTTPS update URL")
            }
            val conn = openHttpsConnection(currentUrl)
            conn.instanceFollowRedirects = false
            val code = conn.responseCode
            if (code in listOf(301, 302, 303, 307, 308)) {
                val location = conn.getHeaderField("Location").orEmpty().trim()
                conn.disconnect()
                if (location.isBlank()) error("Missing redirect target")
                currentUrl = URL(URL(currentUrl), location).toString()
            } else {
                return conn
            }
        }
        error("Too many redirects while downloading update")
    }

    private fun openHttpsConnection(urlString: String): HttpURLConnection {
        return (URL(urlString).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            useCaches = false
            setRequestProperty("Cache-Control", "no-cache")
            setRequestProperty("Accept", "application/json, application/vnd.android.package-archive, */*")
        }
    }
}
