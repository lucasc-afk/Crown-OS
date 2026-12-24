package com.nuvio.tv.crownos

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.Settings
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.withContext
import java.io.File

@Immutable
data class CrownNetworkStatus(
    val connected: Boolean,
    val label: String,
    val isEthernet: Boolean = false,
    val isWifi: Boolean = false
)

@Immutable
data class InstalledTvApp(
    val packageName: String,
    val label: String,
    val iconBitmap: Bitmap?,
    val isLeanback: Boolean
)

@Immutable
data class CrownSystemMetrics(
    val totalRamBytes: Long = 0L,
    val availRamBytes: Long = 0L,
    val totalStorageBytes: Long = 0L,
    val availStorageBytes: Long = 0L,
    val appCacheBytes: Long = 0L
)

object CrownSystemRepository {

    fun observeNetworkStatus(context: Context): Flow<CrownNetworkStatus> = callbackFlow {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

        fun currentStatus(): CrownNetworkStatus {
            val active = cm.activeNetwork ?: return CrownNetworkStatus(false, "未連線")
            val caps = cm.getNetworkCapabilities(active) ?: return CrownNetworkStatus(false, "未連線")
            val hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            if (!hasInternet) return CrownNetworkStatus(false, "未連線")
            return when {
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ->
                    CrownNetworkStatus(true, "有線網路", isEthernet = true)
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ->
                    CrownNetworkStatus(true, "Wi-Fi", isWifi = true)
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ->
                    CrownNetworkStatus(true, "行動網路")
                else ->
                    CrownNetworkStatus(true, "已連線")
            }
        }

        trySend(currentStatus())

        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                trySend(currentStatus())
            }

            override fun onLost(network: Network) {
                trySend(currentStatus())
            }

            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                trySend(currentStatus())
            }
        }

        val registered = runCatching {
            val request = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            cm.registerNetworkCallback(request, callback)
            true
        }.getOrDefault(false)

        awaitClose {
            if (registered) {
                runCatching { cm.unregisterNetworkCallback(callback) }
            }
        }
    }

    suspend fun loadInstalledTvApps(context: Context): List<InstalledTvApp> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val selfPackage = context.packageName
        val seen = LinkedHashMap<String, InstalledTvApp>()

        fun queryCategory(category: String, isLeanback: Boolean) {
            val intent = Intent(Intent.ACTION_MAIN).apply { addCategory(category) }
            val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(intent, 0)
            }
            for (info in resolved) {
                val pkg = info.activityInfo?.packageName ?: continue
                if (pkg == selfPackage || seen.containsKey(pkg)) continue
                val label = runCatching { info.loadLabel(pm).toString() }.getOrDefault(pkg)
                val drawable = runCatching {
                    info.activityInfo.loadIcon(pm)
                }.getOrNull()
                val bitmap = drawable?.let { drawableToScaledBitmap(it, 128, 128) }
                seen[pkg] = InstalledTvApp(
                    packageName = pkg,
                    label = label.ifBlank { pkg },
                    iconBitmap = bitmap,
                    isLeanback = isLeanback
                )
            }
        }

        // Prioritize Android TV Leanback apps first, then standard launcher apps installed on the TV
        queryCategory(Intent.CATEGORY_LEANBACK_LAUNCHER, isLeanback = true)
        queryCategory(Intent.CATEGORY_LAUNCHER, isLeanback = false)

        seen.values.sortedWith(
            compareByDescending<InstalledTvApp> { it.isLeanback }
                .thenBy { it.label.lowercase() }
        )
    }

    fun launchApp(context: Context, packageName: String): Boolean {
        val pm = context.packageManager
        val intent = pm.getLeanbackLaunchIntentForPackage(packageName)
            ?: pm.getLaunchIntentForPackage(packageName)
            ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun openAndroidSystemSettings(context: Context): Boolean {
        val intent = Intent(Settings.ACTION_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    suspend fun readSystemMetrics(context: Context): CrownSystemMetrics = withContext(Dispatchers.IO) {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am.getMemoryInfo(memInfo)

        val statFs = StatFs(Environment.getDataDirectory().path)
        val totalStorage = statFs.totalBytes
        val availStorage = statFs.availableBytes

        val cacheSize = dirSizeBytes(context.cacheDir) +
            (context.externalCacheDir?.let { dirSizeBytes(it) } ?: 0L)

        CrownSystemMetrics(
            totalRamBytes = memInfo.totalMem,
            availRamBytes = memInfo.availMem,
            totalStorageBytes = totalStorage,
            availStorageBytes = availStorage,
            appCacheBytes = cacheSize
        )
    }

    suspend fun clearAppCache(context: Context): Long = withContext(Dispatchers.IO) {
        val before = dirSizeBytes(context.cacheDir) +
            (context.externalCacheDir?.let { dirSizeBytes(it) } ?: 0L)
        deleteDirectoryChildren(context.cacheDir)
        context.externalCacheDir?.let { deleteDirectoryChildren(it) }
        val after = dirSizeBytes(context.cacheDir) +
            (context.externalCacheDir?.let { dirSizeBytes(it) } ?: 0L)
        (before - after).coerceAtLeast(0L)
    }

    private fun dirSizeBytes(dir: File?): Long {
        if (dir == null || !dir.exists()) return 0L
        var total = 0L
        val stack = ArrayDeque<File>()
        stack.add(dir)
        while (stack.isNotEmpty()) {
            val current = stack.removeLast()
            if (current.isFile) {
                total += current.length()
            } else if (current.isDirectory) {
                current.listFiles()?.forEach { stack.add(it) }
            }
        }
        return total
    }

    private fun deleteDirectoryChildren(dir: File?) {
        if (dir == null || !dir.exists() || !dir.isDirectory) return
        dir.listFiles()?.forEach { child ->
            runCatching { child.deleteRecursively() }
        }
    }

    private fun drawableToScaledBitmap(drawable: Drawable, maxWidth: Int, maxHeight: Int): Bitmap? {
        return runCatching {
            if (drawable is BitmapDrawable && drawable.bitmap != null) {
                val src = drawable.bitmap
                if (src.width <= maxWidth && src.height <= maxHeight) {
                    return src
                }
                val ratio = minOf(maxWidth.toFloat() / src.width, maxHeight.toFloat() / src.height)
                val w = (src.width * ratio).toInt().coerceAtLeast(1)
                val h = (src.height * ratio).toInt().coerceAtLeast(1)
                return Bitmap.createScaledBitmap(src, w, h, true)
            }
            val intrinsicW = drawable.intrinsicWidth.takeIf { it > 0 } ?: maxWidth
            val intrinsicH = drawable.intrinsicHeight.takeIf { it > 0 } ?: maxHeight
            val ratio = minOf(maxWidth.toFloat() / intrinsicW, maxHeight.toFloat() / intrinsicH, 1f)
            val w = (intrinsicW * ratio).toInt().coerceAtLeast(1)
            val h = (intrinsicH * ratio).toInt().coerceAtLeast(1)
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            drawable.setBounds(0, 0, canvas.width, canvas.height)
            drawable.draw(canvas)
            bmp
        }.getOrNull()
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        val kb = 1024.0
        val mb = kb * 1024.0
        val gb = mb * 1024.0
        return when {
            bytes >= gb -> String.format("%.2f GB", bytes / gb)
            bytes >= mb -> String.format("%.1f MB", bytes / mb)
            bytes >= kb -> String.format("%.0f KB", bytes / kb)
            else -> "$bytes B"
        }
    }
}
