package com.nuvio.tv.crownos

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.runtime.Immutable
import androidx.core.content.FileProvider
import com.nuvio.tv.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit

@Immutable
data class CrownReleaseInfo(
    val tagName: String,
    val title: String,
    val changelog: String,
    val apkName: String,
    val apkDownloadUrl: String,
    val apkSizeBytes: Long,
    val isNewer: Boolean
)

/**
 * In-app updater connecting directly to GitHub Releases (lucasc-afk/Crown-OS).
 * Checks latest release tag vs BuildConfig.VERSION_NAME, downloads the APK with live progress,
 * and triggers Android TV's package installer via FileProvider.
 */
object CrownUpdater {

    private const val LATEST_RELEASE_API =
        "https://api.github.com/repos/lucasc-afk/Crown-OS/releases/latest"

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    fun currentVersionName(): String = BuildConfig.VERSION_NAME

    suspend fun checkForUpdate(): Result<CrownReleaseInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url(LATEST_RELEASE_API)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "CrownOS/${BuildConfig.VERSION_NAME}")
                .build()

            val bodyText = client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IOException("GitHub API 回應錯誤（HTTP ${resp.code}）")
                }
                resp.body?.string() ?: throw IOException("GitHub API 回傳空內容")
            }

            val json = JSONObject(bodyText)
            val tagName = json.optString("tag_name", "").trim()
            val title = json.optString("name", tagName).trim().ifBlank { tagName }
            val changelog = json.optString("body", "").trim()
            val assets = json.optJSONArray("assets")

            var apkName = ""
            var apkUrl = ""
            var apkSize = 0L

            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val item = assets.optJSONObject(i) ?: continue
                    val name = item.optString("name", "")
                    if (name.endsWith(".apk", ignoreCase = true)) {
                        apkName = name
                        apkUrl = item.optString("browser_download_url", "")
                        apkSize = item.optLong("size", 0L)
                        if (name.contains("CROWN-OS", ignoreCase = true) || name.contains("universal", ignoreCase = true)) {
                            break
                        }
                    }
                }
            }

            if (tagName.isBlank()) {
                throw IllegalStateException("找不到有效的 Release 版本號")
            }

            CrownReleaseInfo(
                tagName = tagName,
                title = title,
                changelog = changelog,
                apkName = apkName,
                apkDownloadUrl = apkUrl,
                apkSizeBytes = apkSize,
                isNewer = isRemoteVersionNewer(remoteTag = tagName, localVersion = BuildConfig.VERSION_NAME)
            )
        }
    }

    suspend fun downloadApk(
        context: Context,
        release: CrownReleaseInfo,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            if (release.apkDownloadUrl.isBlank()) {
                throw IllegalStateException("此 Release 未包含可下載的 APK 檔案")
            }
            val updatesDir = File(context.filesDir, "updates").apply { mkdirs() }
            val targetFile = File(updatesDir, "crown-os-${release.tagName}.apk")
            val tempFile = File(updatesDir, "crown-os-${release.tagName}.apk.part")

            val req = Request.Builder()
                .url(release.apkDownloadUrl)
                .header("User-Agent", "CrownOS/${BuildConfig.VERSION_NAME}")
                .build()

            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IOException("下載 APK 失敗（HTTP ${resp.code}）")
                }
                val body = resp.body ?: throw IOException("伺服器未回傳 APK 檔案")
                val totalBytes = body.contentLength().takeIf { it > 0L } ?: release.apkSizeBytes

                body.byteStream().use { input ->
                    FileOutputStream(tempFile).use { output ->
                        val buffer = ByteArray(32 * 1024)
                        var downloaded = 0L
                        var lastEmit = 0L
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            val now = System.currentTimeMillis()
                            if (now - lastEmit >= 120L || downloaded == totalBytes) {
                                lastEmit = now
                                onProgress(downloaded, totalBytes)
                            }
                        }
                        output.flush()
                    }
                }
            }

            if (targetFile.exists()) targetFile.delete()
            if (!tempFile.renameTo(targetFile)) {
                tempFile.copyTo(targetFile, overwrite = true)
                tempFile.delete()
            }
            targetFile
        }
    }

    fun needsUnknownSourcesPermission(context: Context): Boolean {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
    }

    fun openUnknownSourcesSettings(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
        val intent = Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}")
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun installDownloadedApk(context: Context, apkFile: File): Result<Unit> {
        return runCatching {
            val contentUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(contentUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(installIntent)
        }
    }

    fun isRemoteVersionNewer(remoteTag: String, localVersion: String): Boolean {
        val remoteParts = parseSemVer(remoteTag)
        val localParts = parseSemVer(localVersion)
        val len = maxOf(remoteParts.size, localParts.size)
        for (i in 0 until len) {
            val r = remoteParts.getOrElse(i) { 0 }
            val l = localParts.getOrElse(i) { 0 }
            if (r != l) return r > l
        }
        return false
    }

    private fun parseSemVer(raw: String): List<Int> {
        val cleaned = raw.trim().removePrefix("v").removePrefix("V").substringBefore('-')
        return cleaned.split('.').map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
    }
}
