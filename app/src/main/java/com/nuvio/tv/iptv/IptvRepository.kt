package com.nuvio.tv.iptv

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.UUID
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * Self-contained IPTV repository managing:
 * - Default cloud pure-IPv4 playlist (GitHub Raw) with offline bundled assets/au.m3u fallback
 * - Multi-threaded (7 concurrent) HTTP/HLS health prober with 7s timeout & local SQLite caching
 * - Anti-false-positive smart deduplication keeping the single fastest working stream per channel
 * - Remote URL & local SAF file M3U source management
 */
class IptvRepository private constructor(private val appContext: Context) {

    companion object {
        private const val META_CLOUD_SEEDED = "cloud_ipv4_seeded_v1_1"
        private const val META_AU_FALLBACK_SEEDED = "builtin_au_seeded_v1"
        private const val PROBE_CONCURRENCY = 7
        private const val PROBE_TIMEOUT_SEC = 7L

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
    private val repoScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val okHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    private val probeHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(PROBE_TIMEOUT_SEC, TimeUnit.SECONDS)
            .readTimeout(PROBE_TIMEOUT_SEC, TimeUnit.SECONDS)
            .callTimeout(PROBE_TIMEOUT_SEC, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    private val _snapshot = MutableStateFlow(IptvSnapshot())
    val snapshot: StateFlow<IptvSnapshot> = _snapshot.asStateFlow()

    private val _probeProgress = MutableStateFlow(ProbeProgress())
    val probeProgress: StateFlow<ProbeProgress> = _probeProgress.asStateFlow()

    @Volatile
    private var activeProbeJob: Job? = null

    /**
     * Loads cached SQLite state immediately, then syncs the default cloud pure-IPv4 playlist
     * if not yet downloaded (falling back to bundled assets/au.m3u if offline).
     */
    suspend fun initializeDefaultPlaylists() = withContext(Dispatchers.IO) {
        writeMutex.withLock {
            refreshSnapshotInternal()
        }

        val cloudSeeded = db.getMeta(META_CLOUD_SEEDED) == "1"
        if (!cloudSeeded) {
            val cloudResult = syncDefaultCloudPlaylist()
            if (cloudResult.isSuccess) {
                db.setMeta(META_CLOUD_SEEDED, "1")
                // Remove old offline-only AU fallback if cloud playlist now covers Australia + 10 more regions
                writeMutex.withLock {
                    if (db.getAllPlaylists().any { it.id == IptvGroups.BUILTIN_AU_PLAYLIST_ID }) {
                        db.deletePlaylist(IptvGroups.BUILTIN_AU_PLAYLIST_ID)
                        refreshSnapshotInternal()
                    }
                }
            } else {
                // Offline fallback: ensure bundled assets/au.m3u is available immediately
                writeMutex.withLock {
                    if (db.getMeta(META_AU_FALLBACK_SEEDED) != "1" || db.getHealthCounts()[0] == 0) {
                        runCatching { seedBuiltInAuInternal() }
                        db.setMeta(META_AU_FALLBACK_SEEDED, "1")
                        refreshSnapshotInternal()
                    }
                }
            }
        }
    }

    suspend fun syncDefaultCloudPlaylist(): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder()
                .url(IptvGroups.CLOUD_IPV4_PLAYLIST_URL)
                .header("User-Agent", "CrownOS-IPTV/1.1")
                .build()

            val channels = okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IOException("雲端總表下載失敗（HTTP ${response.code}）")
                }
                val body = response.body ?: throw IOException("伺服器未回傳內容")
                body.byteStream().use { input ->
                    M3uParser.parse(input, IptvGroups.CLOUD_IPV4_PLAYLIST_ID, forcedGroup = null)
                }
            }

            if (channels.isEmpty()) {
                throw IllegalStateException("雲端總表未解析到任何有效頻道")
            }

            val playlist = IptvPlaylist(
                id = IptvGroups.CLOUD_IPV4_PLAYLIST_ID,
                name = IptvGroups.CLOUD_IPV4_PLAYLIST_NAME,
                sourceType = "url",
                sourceUri = IptvGroups.CLOUD_IPV4_PLAYLIST_URL,
                forcedGroup = null,
                channelCount = channels.size,
                updatedAt = System.currentTimeMillis()
            )
            writeMutex.withLock {
                db.replacePlaylistAndChannels(playlist, channels)
                db.setMeta(META_CLOUD_SEEDED, "1")
                refreshSnapshotInternal()
            }
            channels.size
        }
    }

    suspend fun reimportBuiltInAu(): Result<Int> = withContext(Dispatchers.IO) {
        writeMutex.withLock {
            runCatching {
                val count = seedBuiltInAuInternal()
                db.setMeta(META_AU_FALLBACK_SEEDED, "1")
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

    /**
     * Multi-threaded (7 concurrent, 7s timeout) channel health prober + anti-false-positive smart deduplication.
     * Probing targets the currently selected group (or all channels when ALL is selected).
     */
    fun startChannelProbe(groupKey: String, scopeLabel: String) {
        activeProbeJob?.cancel()
        activeProbeJob = repoScope.launch {
            val targets = db.queryChannels(
                groupKey = groupKey,
                searchQuery = "",
                onlyValid = false,
                includeDuplicateHidden = true
            )
            if (targets.isEmpty()) {
                _probeProgress.value = ProbeProgress(isRunning = false)
                return@launch
            }

            val total = targets.size
            val checkedCounter = AtomicInteger(0)
            val validCounter = AtomicInteger(0)
            val invalidCounter = AtomicInteger(0)
            val pendingBatch = ArrayList<ChannelHealthUpdate>(32)
            val batchMutex = Mutex()
            val allUpdates = ArrayList<ChannelHealthUpdate>(total)

            _probeProgress.value = ProbeProgress(
                isRunning = true,
                scopeLabel = scopeLabel,
                checked = 0,
                total = total
            )

            try {
                val semaphore = Semaphore(PROBE_CONCURRENCY)
                coroutineScope {
                    targets.map { ch ->
                        async(Dispatchers.IO) {
                            semaphore.withPermit {
                                val result = probeSingleChannel(ch)
                                if (result.healthStatus == ChannelHealth.VALID) {
                                    validCounter.incrementAndGet()
                                } else {
                                    invalidCounter.incrementAndGet()
                                }
                                val done = checkedCounter.incrementAndGet()

                                var flushList: List<ChannelHealthUpdate>? = null
                                batchMutex.withLock {
                                    pendingBatch.add(result)
                                    allUpdates.add(result)
                                    if (pendingBatch.size >= 20 || done == total) {
                                        flushList = ArrayList(pendingBatch)
                                        pendingBatch.clear()
                                    }
                                }
                                flushList?.let { batch ->
                                    writeMutex.withLock {
                                        db.updateChannelHealthBatch(batch)
                                        refreshSnapshotInternal()
                                    }
                                }

                                _probeProgress.value = ProbeProgress(
                                    isRunning = true,
                                    scopeLabel = scopeLabel,
                                    checked = done,
                                    total = total,
                                    validCount = validCounter.get(),
                                    invalidCount = invalidCounter.get()
                                )
                            }
                        }
                    }.awaitAll()
                }

                // Smart anti-false-positive deduplication:
                // Group VALID channels by (groupName, ChannelNameNormalizer.normalize(name)),
                // keep the single fastest VALID channel, mark slower duplicates DUPLICATE_HIDDEN.
                val updateById = allUpdates.associateBy { it.channelId }
                val validChannelsByKey = LinkedHashMap<String, MutableList<Pair<IptvChannel, ChannelHealthUpdate>>>()

                for (ch in targets) {
                    val upd = updateById[ch.id] ?: continue
                    if (upd.healthStatus != ChannelHealth.VALID) continue
                    val norm = ChannelNameNormalizer.normalize(ch.name)
                    if (norm.isBlank()) continue
                    val dedupKey = "${ch.groupName}||$norm"
                    validChannelsByKey.getOrPut(dedupKey) { ArrayList() }.add(ch to upd)
                }

                val dedupUpdates = ArrayList<ChannelHealthUpdate>()
                for ((_, groupList) in validChannelsByKey) {
                    if (groupList.size <= 1) continue
                    groupList.sortWith(
                        compareBy<Pair<IptvChannel, ChannelHealthUpdate>> {
                            val lat = it.second.latencyMs
                            if (lat > 0L) lat else Long.MAX_VALUE
                        }.thenBy { it.first.orderIndex }
                    )
                    // Index 0 is the fastest VALID stream -> keep VALID; mark index 1..N as DUPLICATE_HIDDEN
                    for (i in 1 until groupList.size) {
                        val (_, oldUpd) = groupList[i]
                        dedupUpdates.add(oldUpd.copy(healthStatus = ChannelHealth.DUPLICATE_HIDDEN))
                    }
                }

                if (dedupUpdates.isNotEmpty()) {
                    writeMutex.withLock {
                        db.updateChannelHealthBatch(dedupUpdates)
                        refreshSnapshotInternal()
                    }
                }

                _probeProgress.value = ProbeProgress(
                    isRunning = false,
                    scopeLabel = scopeLabel,
                    checked = total,
                    total = total,
                    validCount = (validCounter.get() - dedupUpdates.size).coerceAtLeast(0),
                    invalidCount = invalidCounter.get(),
                    duplicateHiddenCount = dedupUpdates.size
                )
            } catch (e: CancellationException) {
                // Persist any already-checked items before stopping
                val leftover = batchMutex.withLock {
                    ArrayList(pendingBatch).also { pendingBatch.clear() }
                }
                if (leftover.isNotEmpty()) {
                    writeMutex.withLock {
                        db.updateChannelHealthBatch(leftover)
                        refreshSnapshotInternal()
                    }
                }
                _probeProgress.value = _probeProgress.value.copy(isRunning = false)
                throw e
            }
        }
    }

    fun stopChannelProbe() {
        activeProbeJob?.cancel()
        activeProbeJob = null
        _probeProgress.value = _probeProgress.value.copy(isRunning = false)
    }

    private fun probeSingleChannel(ch: IptvChannel): ChannelHealthUpdate {
        val now = System.currentTimeMillis()
        val startNanos = System.nanoTime()
        val url = ch.streamUrl.trim()

        if (!url.startsWith("http://", ignoreCase = true) && !url.startsWith("https://", ignoreCase = true)) {
            return ChannelHealthUpdate(ch.id, ChannelHealth.INVALID, -1L, 0, now)
        }

        return try {
            val reqBuilder = Request.Builder()
                .url(url)
                .get()
                .header("User-Agent", ch.userAgent.ifBlank { "CrownOS-IPTV/1.1 (AndroidTV)" })
                .header("Accept", "*/*")
            if (ch.referrer.isNotBlank()) {
                reqBuilder.header("Referer", ch.referrer)
            }

            probeHttpClient.newCall(reqBuilder.build()).execute().use { resp ->
                val elapsedMs = ((System.nanoTime() - startNanos) / 1_000_000L).coerceAtLeast(1L)
                val code = resp.code

                // Explicit 403 / 451 (geo-blocked), 404, 5xx -> INVALID
                if (code !in 200..299) {
                    return ChannelHealthUpdate(ch.id, ChannelHealth.INVALID, elapsedMs, code, now)
                }

                val contentType = resp.header("Content-Type").orEmpty().lowercase()
                val body = resp.body
                val headerSample = if (body != null) {
                    val buf = ByteArray(512)
                    val read = runCatching { body.byteStream().read(buf) }.getOrDefault(-1)
                    if (read > 0) String(buf, 0, read, Charsets.UTF_8).trim() else ""
                } else ""

                // Reject HTML error / login / geo-block pages masquerading as 200 OK
                val lowerSample = headerSample.lowercase()
                val looksLikeHtml = contentType.contains("text/html") ||
                    lowerSample.startsWith("<!doctype html") ||
                    lowerSample.startsWith("<html")

                val validStream = when {
                    looksLikeHtml -> false
                    headerSample.contains("#EXTM3U") -> true
                    contentType.contains("mpegurl") ||
                        contentType.contains("video/") ||
                        contentType.contains("audio/") ||
                        contentType.contains("mp2t") ||
                        contentType.contains("octet-stream") ||
                        contentType.contains("dash+xml") -> true
                    headerSample.isNotEmpty() -> true
                    else -> false
                }

                val status = if (validStream) ChannelHealth.VALID else ChannelHealth.INVALID
                ChannelHealthUpdate(ch.id, status, elapsedMs, code, now)
            }
        } catch (_: Exception) {
            val elapsedMs = ((System.nanoTime() - startNanos) / 1_000_000L).coerceAtLeast(1L)
            ChannelHealthUpdate(ch.id, ChannelHealth.INVALID, elapsedMs, 0, now)
        }
    }

    suspend fun deleteInvalidChannels(): Int = withContext(Dispatchers.IO) {
        writeMutex.withLock {
            val removed = db.deleteInvalidAndDuplicateChannels()
            refreshSnapshotInternal()
            removed
        }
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
                .header("User-Agent", "CrownOS-IPTV/1.1")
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
        if (playlist.id == IptvGroups.CLOUD_IPV4_PLAYLIST_ID) {
            return@withContext syncDefaultCloudPlaylist()
        }
        if (playlist.sourceType == "asset") {
            return@withContext reimportBuiltInAu()
        }
        if (playlist.sourceType != "url") {
            return@withContext Result.failure(IllegalStateException("本機匯入檔案無法遠端重新整理"))
        }
        runCatching {
            val request = Request.Builder()
                .url(playlist.sourceUri)
                .header("User-Agent", "CrownOS-IPTV/1.1")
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

    suspend fun queryChannels(
        groupKey: String,
        searchQuery: String,
        onlyValid: Boolean = false
    ): List<IptvChannel> = withContext(Dispatchers.IO) {
        db.queryChannels(groupKey, searchQuery, onlyValid = onlyValid)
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
        val counts = db.getHealthCounts()
        _snapshot.value = IptvSnapshot(
            playlists = db.getAllPlaylists(),
            groups = db.getGroupSummaries(onlyValid = false),
            favoriteKeys = db.getFavoriteKeys(),
            frequentChannels = db.getFrequentChannels(limit = 8),
            totalChannelCount = counts[0],
            validChannelCount = counts[1],
            invalidChannelCount = counts[2],
            duplicateHiddenCount = counts[3],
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
