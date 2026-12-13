package com.phigros.query.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.Locale

data class UpdateInfo(
    val versionName: String,
    val versionCode: Int,
    val tag: String,
    val apkName: String,
    val apkUrl: String,
    val changelog: String,
    val publishedAt: String,
    val releaseUrl: String,
)

sealed interface UpdateState {
    data object Hidden : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class Available(val info: UpdateInfo) : UpdateState
    data class Downloading(val info: UpdateInfo, val progress: Float) : UpdateState
    data class Ready(val info: UpdateInfo, val file: File) : UpdateState
    data class Failed(val message: String) : UpdateState
}

/**
 * Checks releases on GitHub and downloads the published APK. Only public GitHub
 * REST endpoints are used; no token is required.
 */
object UpdateChecker {

    private const val API_URL =
        "https://api.github.com/repos/fwzjszd/PhiView/releases/latest"

    suspend fun fetchLatest(): UpdateInfo = withContext(Dispatchers.IO) {
        val connection = openConnection(API_URL).apply {
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
        }
        try {
            val code = connection.responseCode
            if (code == 403) {
                throw IOException("GitHub 接口访问受限（可能触发限流），请稍后重试")
            }
            if (code != HttpURLConnection.HTTP_OK) {
                throw IOException("GitHub 返回 HTTP $code，无法获取版本信息")
            }
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            parseRelease(JSONObject(body))
        } finally {
            connection.disconnect()
        }
    }

    private fun parseRelease(json: JSONObject): UpdateInfo {
        val tag = json.optString("tag_name")
        val assets = json.optJSONArray("assets")
        var apkName = ""
        var apkUrl = ""
        if (assets != null) {
            for (index in 0 until assets.length()) {
                val asset = assets.optJSONObject(index) ?: continue
                val name = asset.optString("name")
                if (name.endsWith(".apk", ignoreCase = true)) {
                    apkName = name
                    apkUrl = asset.optString("browser_download_url")
                    break
                }
            }
        }
        if (apkUrl.isBlank()) {
            throw IOException("最新 Release 中没有找到 APK 安装包")
        }
        val versionName = tag.removePrefix("v").substringBefore("-").ifBlank { tag }
        val versionCode = Regex("-b(\\d+)").find(tag)?.groupValues?.get(1)?.toIntOrNull() ?: 0
        return UpdateInfo(
            versionName = versionName,
            versionCode = versionCode,
            tag = tag,
            apkName = apkName,
            apkUrl = apkUrl,
            changelog = json.optString("body").ifBlank { "该版本未提供更新说明。" },
            publishedAt = json.optString("published_at").take(10),
            releaseUrl = json.optString("html_url"),
        )
    }

    fun isNewer(info: UpdateInfo, currentCode: Int, currentName: String): Boolean {
        if (info.versionCode > 0 && currentCode > 0) {
            if (info.versionCode != currentCode) return info.versionCode > currentCode
        }
        return compareVersionNames(info.versionName, currentName) > 0
    }

    private fun compareVersionNames(left: String, right: String): Int {
        val a = left.split('.').map { it.toIntOrNull() ?: 0 }
        val b = right.split('.').map { it.toIntOrNull() ?: 0 }
        for (index in 0 until maxOf(a.size, b.size)) {
            val diff = (a.getOrNull(index) ?: 0) - (b.getOrNull(index) ?: 0)
            if (diff != 0) return diff
        }
        return 0
    }

    suspend fun download(
        context: Context,
        info: UpdateInfo,
        onProgress: (Float) -> Unit,
    ): File = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        val safeName = File(info.apkName).name.takeIf { it.endsWith(".apk", true) } ?: "update.apk"
        val target = File(dir, safeName)
        val part = File(dir, "$safeName.part")
        val connection = openConnection(info.apkUrl).apply {
            setRequestProperty("Accept", "application/octet-stream")
        }
        try {
            val code = connection.responseCode
            if (code != HttpURLConnection.HTTP_OK) {
                throw IOException("下载安装包失败（HTTP $code）")
            }
            val total = connection.contentLengthLong
            part.delete()
            var downloaded = 0L
            var lastPercent = -1
            connection.inputStream.use { input ->
                part.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        if (total > 0) {
                            val percent = (downloaded * 100 / total).toInt().coerceIn(0, 100)
                            if (percent != lastPercent) {
                                lastPercent = percent
                                onProgress(percent / 100f)
                            }
                        }
                    }
                }
            }
            if (total > 0 && downloaded != total) {
                part.delete()
                throw IOException("安装包下载不完整，请重试")
            }
            target.delete()
            if (!part.renameTo(target)) {
                part.copyTo(target, overwrite = true)
                part.delete()
            }
            onProgress(1f)
            target
        } finally {
            connection.disconnect()
        }
    }

    fun verifySignature(context: Context, apk: File): Boolean {
        val pm = context.packageManager
        val flags = signatureFlags()
        val archive = pm.getPackageArchiveInfo(apk.absolutePath, flags) ?: return false
        if (archive.packageName != context.packageName) return false
        val current = runCatching { pm.getPackageInfo(context.packageName, flags) }.getOrNull() ?: return false
        val archiveSignatures = signaturesOf(archive) ?: return false
        val currentSignatures = signaturesOf(current) ?: return false
        return archiveSignatures == currentSignatures
    }

    fun install(context: Context, apk: File) {
        val authority = "${context.packageName}.fileprovider"
        val uri: Uri = FileProvider.getUriForFile(context, authority, apk)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    /**
     * Deletes cached installers that are already installed or unusable, so a
     * successful update does not leave the old APK occupying storage. Called on
     * every launch: right after an update the running versionCode matches the
     * downloaded package, which makes it eligible for removal.
     */
    @Suppress("DEPRECATION")
    fun clearInstalledDownloads(context: Context) {
        val dir = File(context.cacheDir, "updates")
        val files = dir.listFiles() ?: return
        val pm = context.packageManager
        val currentCode = runCatching {
            pm.getPackageInfo(context.packageName, 0).versionCode
        }.getOrNull() ?: return
        files.forEach { file ->
            if (file.isDirectory) return@forEach
            if (file.name.endsWith(".part", ignoreCase = true)) {
                file.delete()
                return@forEach
            }
            val apkCode = runCatching {
                pm.getPackageArchiveInfo(file.absolutePath, 0)?.versionCode
            }.getOrNull()
            if (apkCode == null || apkCode <= currentCode) {
                file.delete()
            }
        }
    }

    private fun openConnection(url: String): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "PhiView-Android")
        }

    private fun signatureFlags(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            @Suppress("DEPRECATION")
            PackageManager.GET_SIGNATURES
        }

    @Suppress("DEPRECATION")
    private fun signaturesOf(info: PackageInfo): Set<String>? {
        val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.signingInfo?.apkContentsSigners
        } else {
            info.signatures
        } ?: return null
        if (signatures.isEmpty()) return null
        return signatures.mapTo(HashSet()) { signature ->
            MessageDigest.getInstance("SHA-256")
                .digest(signature.toByteArray())
                .joinToString("") { byte -> String.format(Locale.US, "%02x", byte) }
        }
    }
}
