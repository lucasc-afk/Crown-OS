package com.nuvio.tv.iptv

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/**
 * Local SQLite cache (v2) for CROWN OS IPTV playlists, channels, health probe results,
 * smart deduplication flags, favorites, and watch history.
 */
class IptvDatabaseHelper(context: Context) : SQLiteOpenHelper(
    context.applicationContext,
    DB_NAME,
    null,
    DB_VERSION
) {
    companion object {
        private const val DB_NAME = "crown_os_iptv.db"
        private const val DB_VERSION = 2

        private const val TBL_PLAYLISTS = "iptv_playlists"
        private const val TBL_CHANNELS = "iptv_channels"
        private const val TBL_FAVORITES = "iptv_favorites"
        private const val TBL_RECENTS = "iptv_recents"
        private const val TBL_META = "iptv_meta"

        private const val CHANNEL_COLS =
            "id, stable_key, playlist_id, order_index, name, logo_url, group_name, tvg_id, stream_url, user_agent, referrer, health_status, latency_ms, http_code, checked_at"
        private const val CHANNEL_COLS_ALIAS_C =
            "c.id, c.stable_key, c.playlist_id, c.order_index, c.name, c.logo_url, c.group_name, c.tvg_id, c.stream_url, c.user_agent, c.referrer, c.health_status, c.latency_ms, c.http_code, c.checked_at"
    }

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.enableWriteAheadLogging()
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TBL_PLAYLISTS (
                id TEXT PRIMARY KEY,
                name TEXT NOT NULL,
                source_type TEXT NOT NULL,
                source_uri TEXT NOT NULL,
                forced_group TEXT,
                channel_count INTEGER NOT NULL DEFAULT 0,
                updated_at INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TBL_CHANNELS (
                id TEXT PRIMARY KEY,
                stable_key TEXT NOT NULL,
                playlist_id TEXT NOT NULL,
                order_index INTEGER NOT NULL,
                name TEXT NOT NULL,
                logo_url TEXT NOT NULL DEFAULT '',
                group_name TEXT NOT NULL DEFAULT '未分類',
                tvg_id TEXT NOT NULL DEFAULT '',
                stream_url TEXT NOT NULL,
                user_agent TEXT NOT NULL DEFAULT '',
                referrer TEXT NOT NULL DEFAULT '',
                health_status INTEGER NOT NULL DEFAULT 0,
                latency_ms INTEGER NOT NULL DEFAULT -1,
                http_code INTEGER NOT NULL DEFAULT 0,
                checked_at INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_channels_playlist ON $TBL_CHANNELS(playlist_id)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_channels_group ON $TBL_CHANNELS(group_name)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_channels_stable ON $TBL_CHANNELS(stable_key)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_channels_health ON $TBL_CHANNELS(health_status)")

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TBL_FAVORITES (
                stable_key TEXT PRIMARY KEY,
                added_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TBL_RECENTS (
                stable_key TEXT PRIMARY KEY,
                watched_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TBL_META (
                meta_key TEXT PRIMARY KEY,
                meta_val TEXT NOT NULL
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            runCatching { db.execSQL("ALTER TABLE $TBL_CHANNELS ADD COLUMN health_status INTEGER NOT NULL DEFAULT 0") }
            runCatching { db.execSQL("ALTER TABLE $TBL_CHANNELS ADD COLUMN latency_ms INTEGER NOT NULL DEFAULT -1") }
            runCatching { db.execSQL("ALTER TABLE $TBL_CHANNELS ADD COLUMN http_code INTEGER NOT NULL DEFAULT 0") }
            runCatching { db.execSQL("ALTER TABLE $TBL_CHANNELS ADD COLUMN checked_at INTEGER NOT NULL DEFAULT 0") }
            runCatching { db.execSQL("CREATE INDEX IF NOT EXISTS idx_channels_health ON $TBL_CHANNELS(health_status)") }
        }
    }

    fun getMeta(key: String): String? {
        readableDatabase.rawQuery(
            "SELECT meta_val FROM $TBL_META WHERE meta_key = ? LIMIT 1",
            arrayOf(key)
        ).use { cursor ->
            return if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }

    fun setMeta(key: String, value: String) {
        val cv = ContentValues().apply {
            put("meta_key", key)
            put("meta_val", value)
        }
        writableDatabase.insertWithOnConflict(TBL_META, null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun replacePlaylistAndChannels(playlist: IptvPlaylist, channels: List<IptvChannel>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            // Preserve existing health probe results by stable_key so refreshes don't discard cached health!
            val cachedHealth = HashMap<String, Triple<Int, Long, Int>>()
            db.rawQuery(
                "SELECT stable_key, health_status, latency_ms, http_code FROM $TBL_CHANNELS WHERE playlist_id = ? AND health_status != 0",
                arrayOf(playlist.id)
            ).use { c ->
                while (c.moveToNext()) {
                    cachedHealth[c.getString(0)] = Triple(c.getInt(1), c.getLong(2), c.getInt(3))
                }
            }

            db.delete(TBL_CHANNELS, "playlist_id = ?", arrayOf(playlist.id))

            val pValues = ContentValues().apply {
                put("id", playlist.id)
                put("name", playlist.name)
                put("source_type", playlist.sourceType)
                put("source_uri", playlist.sourceUri)
                put("forced_group", playlist.forcedGroup)
                put("channel_count", channels.size)
                put("updated_at", playlist.updatedAt)
            }
            db.insertWithOnConflict(TBL_PLAYLISTS, null, pValues, SQLiteDatabase.CONFLICT_REPLACE)

            val stmt = db.compileStatement(
                """
                INSERT OR REPLACE INTO $TBL_CHANNELS
                ($CHANNEL_COLS)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """.trimIndent()
            )
            stmt.use { compiled ->
                for (ch in channels) {
                    val prev = cachedHealth[ch.stableKey]
                    val status = prev?.first ?: ch.healthStatus
                    val latency = prev?.second ?: ch.latencyMs
                    val code = prev?.third ?: ch.httpCode
                    compiled.clearBindings()
                    compiled.bindString(1, ch.id)
                    compiled.bindString(2, ch.stableKey)
                    compiled.bindString(3, ch.playlistId)
                    compiled.bindLong(4, ch.orderIndex.toLong())
                    compiled.bindString(5, ch.name)
                    compiled.bindString(6, ch.logoUrl)
                    compiled.bindString(7, ch.groupName)
                    compiled.bindString(8, ch.tvgId)
                    compiled.bindString(9, ch.streamUrl)
                    compiled.bindString(10, ch.userAgent)
                    compiled.bindString(11, ch.referrer)
                    compiled.bindLong(12, status.toLong())
                    compiled.bindLong(13, latency)
                    compiled.bindLong(14, code.toLong())
                    compiled.bindLong(15, ch.checkedAt)
                    compiled.executeInsert()
                }
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun updateChannelHealthBatch(updates: List<ChannelHealthUpdate>) {
        if (updates.isEmpty()) return
        val db = writableDatabase
        db.beginTransaction()
        try {
            val stmt = db.compileStatement(
                "UPDATE $TBL_CHANNELS SET health_status = ?, latency_ms = ?, http_code = ?, checked_at = ? WHERE id = ?"
            )
            stmt.use { compiled ->
                for (u in updates) {
                    compiled.clearBindings()
                    compiled.bindLong(1, u.healthStatus.toLong())
                    compiled.bindLong(2, u.latencyMs)
                    compiled.bindLong(3, u.httpCode.toLong())
                    compiled.bindLong(4, u.checkedAt)
                    compiled.bindString(5, u.channelId)
                    compiled.executeUpdateDelete()
                }
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun deleteInvalidAndDuplicateChannels(): Int {
        val db = writableDatabase
        var removed = 0
        db.beginTransaction()
        try {
            removed = db.delete(
                TBL_CHANNELS,
                "health_status = ? OR health_status = ?",
                arrayOf(ChannelHealth.INVALID.toString(), ChannelHealth.DUPLICATE_HIDDEN.toString())
            )
            // Refresh channel_count per playlist
            db.execSQL(
                """
                UPDATE $TBL_PLAYLISTS
                SET channel_count = (
                    SELECT COUNT(*) FROM $TBL_CHANNELS WHERE $TBL_CHANNELS.playlist_id = $TBL_PLAYLISTS.id
                )
                """.trimIndent()
            )
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return removed
    }

    fun deletePlaylist(playlistId: String) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete(TBL_CHANNELS, "playlist_id = ?", arrayOf(playlistId))
            db.delete(TBL_PLAYLISTS, "id = ?", arrayOf(playlistId))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun getAllPlaylists(): List<IptvPlaylist> {
        val list = ArrayList<IptvPlaylist>()
        readableDatabase.rawQuery(
            "SELECT id, name, source_type, source_uri, forced_group, channel_count, updated_at FROM $TBL_PLAYLISTS ORDER BY updated_at DESC",
            null
        ).use { c ->
            while (c.moveToNext()) {
                list.add(
                    IptvPlaylist(
                        id = c.getString(0),
                        name = c.getString(1),
                        sourceType = c.getString(2),
                        sourceUri = c.getString(3),
                        forcedGroup = if (c.isNull(4)) null else c.getString(4),
                        channelCount = c.getInt(5),
                        updatedAt = c.getLong(6)
                    )
                )
            }
        }
        return list
    }

    fun getHealthCounts(): IntArray {
        // [totalVisible, valid, invalid, duplicateHidden]
        val counts = IntArray(4)
        readableDatabase.rawQuery(
            """
            SELECT
                SUM(CASE WHEN health_status != ${ChannelHealth.DUPLICATE_HIDDEN} THEN 1 ELSE 0 END),
                SUM(CASE WHEN health_status = ${ChannelHealth.VALID} THEN 1 ELSE 0 END),
                SUM(CASE WHEN health_status = ${ChannelHealth.INVALID} THEN 1 ELSE 0 END),
                SUM(CASE WHEN health_status = ${ChannelHealth.DUPLICATE_HIDDEN} THEN 1 ELSE 0 END)
            FROM $TBL_CHANNELS
            """.trimIndent(),
            null
        ).use { c ->
            if (c.moveToFirst()) {
                for (i in 0..3) counts[i] = if (c.isNull(i)) 0 else c.getInt(i)
            }
        }
        return counts
    }

    fun getFavoriteKeys(): Set<String> {
        val set = LinkedHashSet<String>()
        readableDatabase.rawQuery("SELECT stable_key FROM $TBL_FAVORITES ORDER BY added_at DESC", null).use { c ->
            while (c.moveToNext()) {
                set.add(c.getString(0))
            }
        }
        return set
    }

    fun toggleFavorite(stableKey: String): Boolean {
        val db = writableDatabase
        val exists = readableDatabase.rawQuery(
            "SELECT 1 FROM $TBL_FAVORITES WHERE stable_key = ? LIMIT 1",
            arrayOf(stableKey)
        ).use { it.moveToFirst() }
        return if (exists) {
            db.delete(TBL_FAVORITES, "stable_key = ?", arrayOf(stableKey))
            false
        } else {
            val cv = ContentValues().apply {
                put("stable_key", stableKey)
                put("added_at", System.currentTimeMillis())
            }
            db.insertWithOnConflict(TBL_FAVORITES, null, cv, SQLiteDatabase.CONFLICT_REPLACE)
            true
        }
    }

    fun recordWatch(stableKey: String) {
        val cv = ContentValues().apply {
            put("stable_key", stableKey)
            put("watched_at", System.currentTimeMillis())
        }
        writableDatabase.insertWithOnConflict(TBL_RECENTS, null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun clearRecents() {
        writableDatabase.delete(TBL_RECENTS, null, null)
    }

    fun getGroupSummaries(onlyValid: Boolean = false): List<IptvGroupSummary> {
        val filterClause = if (onlyValid) {
            "health_status = ${ChannelHealth.VALID}"
        } else {
            "health_status != ${ChannelHealth.DUPLICATE_HIDDEN}"
        }
        val filterClauseC = if (onlyValid) {
            "c.health_status = ${ChannelHealth.VALID}"
        } else {
            "c.health_status != ${ChannelHealth.DUPLICATE_HIDDEN}"
        }

        val total = readableDatabase.rawQuery("SELECT COUNT(*) FROM $TBL_CHANNELS WHERE $filterClause", null)
            .use { if (it.moveToFirst()) it.getInt(0) else 0 }
        val favCount = readableDatabase.rawQuery(
            "SELECT COUNT(DISTINCT c.id) FROM $TBL_CHANNELS c INNER JOIN $TBL_FAVORITES f ON c.stable_key = f.stable_key WHERE $filterClauseC",
            null
        ).use { if (it.moveToFirst()) it.getInt(0) else 0 }
        val recentCount = readableDatabase.rawQuery(
            "SELECT COUNT(DISTINCT c.id) FROM $TBL_CHANNELS c INNER JOIN $TBL_RECENTS r ON c.stable_key = r.stable_key WHERE $filterClauseC",
            null
        ).use { if (it.moveToFirst()) it.getInt(0) else 0 }

        val result = ArrayList<IptvGroupSummary>()
        result.add(IptvGroupSummary(IptvGroups.ALL, "全部頻道", total))
        result.add(IptvGroupSummary(IptvGroups.FAVORITES, "我的最愛", favCount))
        result.add(IptvGroupSummary(IptvGroups.RECENT, "最近觀看", recentCount))

        val rawGroups = ArrayList<IptvGroupSummary>()
        readableDatabase.rawQuery(
            "SELECT group_name, COUNT(*) FROM $TBL_CHANNELS WHERE $filterClause GROUP BY group_name",
            null
        ).use { c ->
            while (c.moveToNext()) {
                val grpName = c.getString(0).ifBlank { "未分類" }
                rawGroups.add(IptvGroupSummary(grpName, grpName, c.getInt(1)))
            }
        }

        val orderMap = IptvGroups.PREFERRED_REGION_ORDER.withIndex().associate { it.value to it.index }
        rawGroups.sortWith(
            compareBy<IptvGroupSummary> { orderMap[it.key] ?: Int.MAX_VALUE }
                .thenBy { it.label.lowercase() }
        )
        result.addAll(rawGroups)
        return result
    }

    fun queryChannels(
        groupKey: String,
        searchQuery: String,
        onlyValid: Boolean = false,
        includeDuplicateHidden: Boolean = false
    ): List<IptvChannel> {
        val trimmed = searchQuery.trim()
        val likeArg = "%$trimmed%"
        val list = ArrayList<IptvChannel>()

        val healthCond = when {
            onlyValid -> "health_status = ${ChannelHealth.VALID}"
            includeDuplicateHidden -> "1 = 1"
            else -> "health_status != ${ChannelHealth.DUPLICATE_HIDDEN}"
        }
        val healthCondC = when {
            onlyValid -> "c.health_status = ${ChannelHealth.VALID}"
            includeDuplicateHidden -> "1 = 1"
            else -> "c.health_status != ${ChannelHealth.DUPLICATE_HIDDEN}"
        }

        val cursor: Cursor = when (groupKey) {
            IptvGroups.FAVORITES -> {
                if (trimmed.isEmpty()) {
                    readableDatabase.rawQuery(
                        """
                        SELECT $CHANNEL_COLS_ALIAS_C
                        FROM $TBL_CHANNELS c
                        INNER JOIN $TBL_FAVORITES f ON c.stable_key = f.stable_key
                        WHERE $healthCondC
                        ORDER BY f.added_at DESC, c.order_index ASC
                        """.trimIndent(),
                        null
                    )
                } else {
                    readableDatabase.rawQuery(
                        """
                        SELECT $CHANNEL_COLS_ALIAS_C
                        FROM $TBL_CHANNELS c
                        INNER JOIN $TBL_FAVORITES f ON c.stable_key = f.stable_key
                        WHERE $healthCondC AND (c.name LIKE ? OR c.group_name LIKE ?)
                        ORDER BY f.added_at DESC, c.order_index ASC
                        """.trimIndent(),
                        arrayOf(likeArg, likeArg)
                    )
                }
            }

            IptvGroups.RECENT -> {
                if (trimmed.isEmpty()) {
                    readableDatabase.rawQuery(
                        """
                        SELECT $CHANNEL_COLS_ALIAS_C
                        FROM $TBL_CHANNELS c
                        INNER JOIN $TBL_RECENTS r ON c.stable_key = r.stable_key
                        WHERE $healthCondC
                        ORDER BY r.watched_at DESC
                        LIMIT 100
                        """.trimIndent(),
                        null
                    )
                } else {
                    readableDatabase.rawQuery(
                        """
                        SELECT $CHANNEL_COLS_ALIAS_C
                        FROM $TBL_CHANNELS c
                        INNER JOIN $TBL_RECENTS r ON c.stable_key = r.stable_key
                        WHERE $healthCondC AND (c.name LIKE ? OR c.group_name LIKE ?)
                        ORDER BY r.watched_at DESC
                        LIMIT 100
                        """.trimIndent(),
                        arrayOf(likeArg, likeArg)
                    )
                }
            }

            IptvGroups.ALL -> {
                if (trimmed.isEmpty()) {
                    readableDatabase.rawQuery(
                        """
                        SELECT $CHANNEL_COLS
                        FROM $TBL_CHANNELS
                        WHERE $healthCond
                        ORDER BY playlist_id ASC, order_index ASC
                        """.trimIndent(),
                        null
                    )
                } else {
                    readableDatabase.rawQuery(
                        """
                        SELECT $CHANNEL_COLS
                        FROM $TBL_CHANNELS
                        WHERE $healthCond AND (name LIKE ? OR group_name LIKE ?)
                        ORDER BY order_index ASC
                        """.trimIndent(),
                        arrayOf(likeArg, likeArg)
                    )
                }
            }

            else -> {
                if (trimmed.isEmpty()) {
                    readableDatabase.rawQuery(
                        """
                        SELECT $CHANNEL_COLS
                        FROM $TBL_CHANNELS
                        WHERE $healthCond AND group_name = ?
                        ORDER BY order_index ASC
                        """.trimIndent(),
                        arrayOf(groupKey)
                    )
                } else {
                    readableDatabase.rawQuery(
                        """
                        SELECT $CHANNEL_COLS
                        FROM $TBL_CHANNELS
                        WHERE $healthCond AND group_name = ? AND name LIKE ?
                        ORDER BY order_index ASC
                        """.trimIndent(),
                        arrayOf(groupKey, likeArg)
                    )
                }
            }
        }

        cursor.use { c ->
            while (c.moveToNext()) {
                list.add(readChannel(c))
            }
        }
        return list
    }

    fun getFrequentChannels(limit: Int = 8): List<IptvChannel> {
        val seenKeys = HashSet<String>()
        val result = ArrayList<IptvChannel>(limit)

        val favs = queryChannels(IptvGroups.FAVORITES, "")
        for (ch in favs) {
            if (seenKeys.add(ch.stableKey)) {
                result.add(ch)
                if (result.size >= limit) return result
            }
        }

        val recents = queryChannels(IptvGroups.RECENT, "")
        for (ch in recents) {
            if (seenKeys.add(ch.stableKey)) {
                result.add(ch)
                if (result.size >= limit) return result
            }
        }
        return result
    }

    private fun readChannel(c: Cursor): IptvChannel {
        return IptvChannel(
            id = c.getString(0),
            stableKey = c.getString(1),
            playlistId = c.getString(2),
            orderIndex = c.getInt(3),
            name = c.getString(4),
            logoUrl = c.getString(5),
            groupName = c.getString(6),
            tvgId = c.getString(7),
            streamUrl = c.getString(8),
            userAgent = c.getString(9),
            referrer = c.getString(10),
            healthStatus = c.getInt(11),
            latencyMs = c.getLong(12),
            httpCode = c.getInt(13),
            checkedAt = c.getLong(14)
        )
    }
}
