package com.nuvio.tv.iptv

import androidx.compose.runtime.Immutable

object IptvGroups {
    const val ALL = "__ALL__"
    const val FAVORITES = "__FAV__"
    const val RECENT = "__RECENT__"
    const val BUILTIN_AU_GROUP = "澳洲"
    const val BUILTIN_AU_PLAYLIST_ID = "builtin_au_m3u"
    const val BUILTIN_AU_PLAYLIST_NAME = "澳洲離線備援 (au.m3u)"
    const val BUILTIN_AU_ASSET_PATH = "au.m3u"

    const val CLOUD_IPV4_PLAYLIST_ID = "crown_cloud_ipv4"
    const val CLOUD_IPV4_PLAYLIST_NAME = "CROWN OS 全球純 IPv4 總表"
    const val CLOUD_IPV4_PLAYLIST_URL =
        "https://raw.githubusercontent.com/lucasc-afk/Crown-OS/main/playlists/crown_ipv4.m3u8"

    val PREFERRED_REGION_ORDER = listOf(
        "中國大陸",
        "台灣",
        "澳洲",
        "紐西蘭",
        "美國",
        "英國",
        "加拿大",
        "日本",
        "韓國",
        "以色列",
        "體育／網球"
    )
}

object ChannelHealth {
    const val UNKNOWN = 0
    const val VALID = 1
    const val INVALID = 2
    const val DUPLICATE_HIDDEN = 3
}

@Immutable
data class IptvPlaylist(
    val id: String,
    val name: String,
    val sourceType: String, // "asset" | "url" | "file"
    val sourceUri: String,
    val forcedGroup: String?,
    val channelCount: Int,
    val updatedAt: Long
)

@Immutable
data class IptvChannel(
    val id: String,
    val stableKey: String,
    val playlistId: String,
    val orderIndex: Int,
    val name: String,
    val logoUrl: String,
    val groupName: String,
    val tvgId: String,
    val streamUrl: String,
    val userAgent: String,
    val referrer: String,
    val healthStatus: Int = ChannelHealth.UNKNOWN,
    val latencyMs: Long = -1L,
    val httpCode: Int = 0,
    val checkedAt: Long = 0L
)

@Immutable
data class IptvGroupSummary(
    val key: String,
    val label: String,
    val count: Int
)

@Immutable
data class ChannelHealthUpdate(
    val channelId: String,
    val healthStatus: Int,
    val latencyMs: Long,
    val httpCode: Int,
    val checkedAt: Long
)

@Immutable
data class ProbeProgress(
    val isRunning: Boolean = false,
    val scopeLabel: String = "",
    val checked: Int = 0,
    val total: Int = 0,
    val validCount: Int = 0,
    val invalidCount: Int = 0,
    val duplicateHiddenCount: Int = 0
)

@Immutable
data class IptvSnapshot(
    val playlists: List<IptvPlaylist> = emptyList(),
    val groups: List<IptvGroupSummary> = emptyList(),
    val favoriteKeys: Set<String> = emptySet(),
    val frequentChannels: List<IptvChannel> = emptyList(),
    val totalChannelCount: Int = 0,
    val validChannelCount: Int = 0,
    val invalidChannelCount: Int = 0,
    val duplicateHiddenCount: Int = 0,
    val isLoading: Boolean = true
)
