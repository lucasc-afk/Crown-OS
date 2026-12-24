package com.nuvio.tv.iptv

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/**
 * Local SQLite cache for CROWN OS IPTV playlists, channels, favorites, and watch history.
 * Uses WAL mode and compiled batch insert statements for fast performance on low-end TVs.
 */
class IptvDatabaseHelper(context: Context) : SQLiteOpenHelper(
    context.applicationContext,
    DB_NAME,
    null,
    DB_VERSION
) {
    companion object {
        private const val DB_NAME = "crown_os_iptv.db"
        private const val DB_VERSION = 1

        private const val TBL_PLAYLISTS = "iptv_playlists"
        private const val TBL_CHANNELS = "iptv_channels"
        private const val TBL_FAVORITES = "iptv_favorites"
        private const val TBL_RECENTS = "iptv_recents"
        private const val TBL_META = "iptv_meta"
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
                referrer TEXT NOT NULL DEFAULT ''
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_channels_playlist ON $TBL_CHANNELS(playlist_id)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_channels_group ON $TBL_CHANNELS(group_name)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_channels_stable ON $TBL_CHANNELS(stable_key)")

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
        // Initial schema version 1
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
                (id, stable_key, playlist_id, order_index, name, logo_url, group_name, tvg_id, stream_url, user_agent, referrer)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """.trimIndent()
            )
            stmt.use { compiled ->
                for (ch in channels) {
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
                    compiled.executeInsert()
                }
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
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

    fun getTotalChannelCount(): Int {
        readableDatabase.rawQuery("SELECT COUNT(*) FROM $TBL_CHANNELS", null).use { c ->
            return if (c.moveToFirst()) c.getInt(0) else 0
        }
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

    fun getGroupSummaries(): List<IptvGroupSummary> {
        val total = getTotalChannelCount()
        val favCount = readableDatabase.rawQuery(
            "SELECT COUNT(DISTINCT c.id) FROM $TBL_CHANNELS c INNER JOIN $TBL_FAVORITES f ON c.stable_key = f.stable_key",
            null
        ).use { if (it.moveToFirst()) it.getInt(0) else 0 }
        val recentCount = readableDatabase.rawQuery(
            "SELECT COUNT(DISTINCT c.id) FROM $TBL_CHANNELS c INNER JOIN $TBL_RECENTS r ON c.stable_key = r.stable_key",
            null
        ).use { if (it.moveToFirst()) it.getInt(0) else 0 }

        val result = ArrayList<IptvGroupSummary>()
        result.add(IptvGroupSummary(IptvGroups.ALL, "全部頻道", total))
        result.add(IptvGroupSummary(IptvGroups.FAVORITES, "我的最愛", favCount))
        result.add(IptvGroupSummary(IptvGroups.RECENT, "最近觀看", recentCount))

        // Place "澳洲" directly underneath 全部頻道 / 我的最愛 / 最近觀看, followed by all other groups alphabetically
        val customGroups = ArrayList<IptvGroupSummary>()
        readableDatabase.rawQuery(
            "SELECT group_name, COUNT(*) FROM $TBL_CHANNELS GROUP BY group_name ORDER BY CASE WHEN group_name = ? THEN 0 ELSE 1 END, group_name COLLATE NOCASE ASC",
            arrayOf(IptvGroups.BUILTIN_AU_GROUP)
        ).use { c ->
            while (c.moveToNext()) {
                val grpName = c.getString(0).ifBlank { "未分類" }
                val count = c.getInt(1)
                customGroups.add(IptvGroupSummary(grpName, grpName, count))
            }
        }
        result.addAll(customGroups)
        return result
    }

    fun queryChannels(groupKey: String, searchQuery: String): List<IptvChannel> {
        val trimmed = searchQuery.trim()
        val likeArg = "%$trimmed%"
        val list = ArrayList<IptvChannel>()

        val cursor: Cursor = when (groupKey) {
            IptvGroups.FAVORITES -> {
                if (trimmed.isEmpty()) {
                    readableDatabase.rawQuery(
                        """
                        SELECT c.id, c.stable_key, c.playlist_id, c.order_index, c.name, c.logo_url, c.group_name, c.tvg_id, c.stream_url, c.user_agent, c.referrer
                        FROM $TBL_CHANNELS c
                        INNER JOIN $TBL_FAVORITES f ON c.stable_key = f.stable_key
                        ORDER BY f.added_at DESC, c.order_index ASC
                        """.trimIndent(),
                        null
                    )
                } else {
                    readableDatabase.rawQuery(
                        """
                        SELECT c.id, c.stable_key, c.playlist_id, c.order_index, c.name, c.logo_url, c.group_name, c.tvg_id, c.stream_url, c.user_agent, c.referrer
                        FROM $TBL_CHANNELS c
                        INNER JOIN $TBL_FAVORITES f ON c.stable_key = f.stable_key
                        WHERE c.name LIKE ? OR c.group_name LIKE ?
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
                        SELECT c.id, c.stable_key, c.playlist_id, c.order_index, c.name, c.logo_url, c.group_name, c.tvg_id, c.stream_url, c.user_agent, c.referrer
                        FROM $TBL_CHANNELS c
                        INNER JOIN $TBL_RECENTS r ON c.stable_key = r.stable_key
                        ORDER BY r.watched_at DESC
                        LIMIT 100
                        """.trimIndent(),
                        null
                    )
                } else {
                    readableDatabase.rawQuery(
                        """
                        SELECT c.id, c.stable_key, c.playlist_id, c.order_index, c.name, c.logo_url, c.group_name, c.tvg_id, c.stream_url, c.user_agent, c.referrer
                        FROM $TBL_CHANNELS c
                        INNER JOIN $TBL_RECENTS r ON c.stable_key = r.stable_key
                        WHERE c.name LIKE ? OR c.group_name LIKE ?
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
                        SELECT id, stable_key, playlist_id, order_index, name, logo_url, group_name, tvg_id, stream_url, user_agent, referrer
                        FROM $TBL_CHANNELS
                        ORDER BY CASE WHEN group_name = ? THEN 0 ELSE 1 END, playlist_id ASC, order_index ASC
                        """.trimIndent(),
                        arrayOf(IptvGroups.BUILTIN_AU_GROUP)
                    )
                } else {
                    readableDatabase.rawQuery(
                        """
                        SELECT id, stable_key, playlist_id, order_index, name, logo_url, group_name, tvg_id, stream_url, user_agent, referrer
                        FROM $TBL_CHANNELS
                        WHERE name LIKE ? OR group_name LIKE ?
                        ORDER BY CASE WHEN group_name = ? THEN 0 ELSE 1 END, order_index ASC
                        """.trimIndent(),
                        arrayOf(likeArg, likeArg, IptvGroups.BUILTIN_AU_GROUP)
                    )
                }
            }

            else -> {
                if (trimmed.isEmpty()) {
                    readableDatabase.rawQuery(
                        """
                        SELECT id, stable_key, playlist_id, order_index, name, logo_url, group_name, tvg_id, stream_url, user_agent, referrer
                        FROM $TBL_CHANNELS
                        WHERE group_name = ?
                        ORDER BY order_index ASC
                        """.trimIndent(),
                        arrayOf(groupKey)
                    )
                } else {
                    readableDatabase.rawQuery(
                        """
                        SELECT id, stable_key, playlist_id, order_index, name, logo_url, group_name, tvg_id, stream_url, user_agent, referrer
                        FROM $TBL_CHANNELS
                        WHERE group_name = ? AND name LIKE ?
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
            referrer = c.getString(10)
        )
    }
}
