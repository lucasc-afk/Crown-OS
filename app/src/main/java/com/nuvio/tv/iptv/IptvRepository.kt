package com.nuvio.tv.iptv

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * Self-contained IPTV repository managing SQLite caching, background streaming M3U parsing,
 * automatic first-launch seeding of assets/au.m3u under group "澳洲", and remote/local M3U management.
 */
class IptvRepository private constructor(private val appContext: Context) {

    companion object {
        private const val META_AU_SEEDED = "builtin_au_seeded_v1"

        @Volatile
        private var instance: IptvRepository? = null

        fun getInstance(context: Context): IptvRepository {
            return instance ?: synchronized(this) {
                instance ?: IptvRepository(context.applicationContext).also { instance = it }
            }
        }
    }

    private val db = IptvDatabaseHelper(appContext)
    private val writeMutex = Mutex()

    private val okHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    private val _snapshot = MutableStateFlow(IptvSnapshot())
    val snapshot: StateFlow<IptvSnapshot> = _snapshot.asStateFlow()

    suspend fun initializeAndSeedBuiltInAu() = withContext(Dispatchers.IO) {
        writeMutex.withLock {
            val alreadySeeded = db.getMeta(META_AU_SEEDED) == "1"
            if (!alreadySeeded) {
                runCatching { seedBuiltInAuInternal() }
                db.setMeta(META_AU_SEEDED, "1")
            }
            refreshSnapshotInternal()
        }
    }

    suspend fun reimportBuiltInAu(): Result<Int> = withContext(Dispatchers.IO) {
        writeMutex.withLock {
            runCatching {
                val count = seedBuiltInAuInternal()
                db.setMeta(META_AU_SEEDED, "1")
                refreshSnapshotInternal()
                count
            }
        }
    }

    private fun seedBuiltInAuInternal(): Int {
        val channels = appContext.assets.open(IptvGroups.BUILTIN_AU_ASSET_PATH).use { stream ->
            M3uParser.parse(
                inputStream = stream,
                playlistId = IptvGroups.BUILTIN_AU_PLAYLIST_ID,
                forcedGroup = IptvGroups.BUILTIN_AU_GROUP
            )
        }
        val playlist = IptvPlaylist(
            id = IptvGroups.BUILTIN_AU_PLAYLIST_ID,
            name = IptvGroups.BUILTIN_AU_PLAYLIST_NAME,
            sourceType = "asset",
            sourceUri = "assets/${IptvGroups.BUILTIN_AU_ASSET_PATH}",
            forcedGroup = IptvGroups.BUILTIN_AU_GROUP,
            channelCount = channels.size,
            updatedAt = System.currentTimeMillis()
        )
        db.replacePlaylistAndChannels(playlist, channels)
        return channels.size
    }

    suspend fun importFromUrl(
        customName: String,
        url: String,
        forcedGroup: String? = null
    ): Result<IptvPlaylist> = withContext(Dispatchers.IO) {
        val trimmedUrl = url.trim()
        if (!trimmedUrl.startsWith("http://", ignoreCase = true) &&
            !trimmedUrl.startsWith("https://", ignoreCase = true)
        ) {
            return@withContext Result.failure(IllegalArgumentException("請輸入以 http:// 或 https:// 開頭的 M3U 網址"))
        }

        runCatching {
            val request = Request.Builder()
                .url(trimmedUrl)
                .header("User-Agent", "CrownOS-IPTV/1.0")
                .build()

            val playlistId = "pl_${UUID.randomUUID().toString().take(8)}"
            val resolvedForcedGroup = forcedGroup?.trim()?.takeIf { it.isNotEmpty() }

            val channels = okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IOException("下載失敗（HTTP ${response.code}）")
                }
                val body = response.body ?: throw IOException("伺服器未回傳內容")
                body.byteStream().use { input ->
                    M3uParser.parse(input, playlistId, resolvedForcedGroup)
                }
            }

            if (channels.isEmpty()) {
                throw IllegalStateException("檔案中未解析到任何有效頻道串流")
            }

            val fallbackName = runCatching {
                val parsed = Uri.parse(trimmedUrl)
                parsed.lastPathSegment?.takeIf { it.isNotBlank() } ?: parsed.host ?: "遠端 M3U"
            }.getOrDefault("遠端 M3U")

            val playlist = IptvPlaylist(
                id = playlistId,
                name = customName.trim().ifBlank { fallbackName },
                sourceType = "url",
                sourceUri = trimmedUrl,
                forcedGroup = resolvedForcedGroup,
                channelCount = channels.size,
                updatedAt = System.currentTimeMillis()
            )

            writeMutex.withLock {
                db.replacePlaylistAndChannels(playlist, channels)
                refreshSnapshotInternal()
            }
            playlist
        }
    }

    suspend fun importFromLocalUri(
        customName: String,
        uri: Uri,
        forcedGroup: String? = null
    ): Result<IptvPlaylist> = withContext(Dispatchers.IO) {
        runCatching {
            val playlistId = "pl_${UUID.randomUUID().toString().take(8)}"
            val displayFileName = queryDisplayName(uri) ?: "local.m3u"
            val resolvedForcedGroup = forcedGroup?.trim()?.takeIf { it.isNotEmpty() }

            val channels = appContext.contentResolver.openInputStream(uri)?.use { stream ->
                M3uParser.parse(stream, playlistId, resolvedForcedGroup)
            } ?: throw IOException("無法讀取選擇的本機檔案")

            if (channels.isEmpty()) {
                throw IllegalStateException("所選檔案未解析到任何有效頻道串流")
            }

            val defaultTitle = displayFileName.replace(Regex("""\.(m3u8?|txt)$""", RegexOption.IGNORE_CASE), "")
            val playlist = IptvPlaylist(
                id = playlistId,
                name = customName.trim().ifBlank { defaultTitle.ifBlank { "本機清單" } },
                sourceType = "file",
                sourceUri = "本機檔案：$displayFileName",
                forcedGroup = resolvedForcedGroup,
                channelCount = channels.size,
                updatedAt = System.currentTimeMillis()
            )

            writeMutex.withLock {
                db.replacePlaylistAndChannels(playlist, channels)
                refreshSnapshotInternal()
            }
            playlist
        }
    }

    suspend fun refreshPlaylist(playlist: IptvPlaylist): Result<Int> = withContext(Dispatchers.IO) {
        if (playlist.sourceType == "asset") {
            return@withContext reimportBuiltInAu()
        }
        if (playlist.sourceType != "url") {
            return@withContext Result.failure(IllegalStateException("本機匯入檔案無法遠端重新整理"))
        }
        runCatching {
            val request = Request.Builder()
                .url(playlist.sourceUri)
                .header("User-Agent", "CrownOS-IPTV/1.0")
                .build()

            val channels = okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) throw IOException("下載失敗（HTTP ${response.code}）")
                val body = response.body ?: throw IOException("伺服器未回傳內容")
                body.byteStream().use { input ->
                    M3uParser.parse(input, playlist.id, playlist.forcedGroup)
                }
            }
            if (channels.isEmpty()) throw IllegalStateException("重新整理後未解析到任何頻道")

            val updated = playlist.copy(
                channelCount = channels.size,
                updatedAt = System.currentTimeMillis()
            )
            writeMutex.withLock {
                db.replacePlaylistAndChannels(updated, channels)
                refreshSnapshotInternal()
            }
            channels.size
        }
    }

    suspend fun deletePlaylist(playlistId: String) = withContext(Dispatchers.IO) {
        writeMutex.withLock {
            db.deletePlaylist(playlistId)
            refreshSnapshotInternal()
        }
    }

    suspend fun queryChannels(groupKey: String, searchQuery: String): List<IptvChannel> =
        withContext(Dispatchers.IO) {
            db.queryChannels(groupKey, searchQuery)
        }

    suspend fun toggleFavorite(stableKey: String): Boolean = withContext(Dispatchers.IO) {
        writeMutex.withLock {
            val added = db.toggleFavorite(stableKey)
            refreshSnapshotInternal()
            added
        }
    }

    suspend fun recordWatch(stableKey: String) = withContext(Dispatchers.IO) {
        writeMutex.withLock {
            db.recordWatch(stableKey)
            refreshSnapshotInternal()
        }
    }

    suspend fun clearRecentHistory() = withContext(Dispatchers.IO) {
        writeMutex.withLock {
            db.clearRecents()
            refreshSnapshotInternal()
        }
    }

    private fun refreshSnapshotInternal() {
        _snapshot.value = IptvSnapshot(
            playlists = db.getAllPlaylists(),
            groups = db.getGroupSummaries(),
            favoriteKeys = db.getFavoriteKeys(),
            frequentChannels = db.getFrequentChannels(limit = 8),
            totalChannelCount = db.getTotalChannelCount(),
            isLoading = false
        )
    }

    private fun queryDisplayName(uri: Uri): String? {
        return runCatching {
            appContext.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull()
    }
}
