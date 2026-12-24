package com.nuvio.tv.iptv

import androidx.compose.runtime.Immutable

object IptvGroups {
    const val ALL = "__ALL__"
    const val FAVORITES = "__FAV__"
    const val RECENT = "__RECENT__"
    const val BUILTIN_AU_GROUP = "澳洲"
    const val BUILTIN_AU_PLAYLIST_ID = "builtin_au_m3u"
    const val BUILTIN_AU_PLAYLIST_NAME = "澳洲內建直播 (au.m3u)"
    const val BUILTIN_AU_ASSET_PATH = "au.m3u"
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
    val referrer: String
)

@Immutable
data class IptvGroupSummary(
    val key: String,
    val label: String,
    val count: Int
)

@Immutable
data class IptvSnapshot(
    val playlists: List<IptvPlaylist> = emptyList(),
    val groups: List<IptvGroupSummary> = emptyList(),
    val favoriteKeys: Set<String> = emptySet(),
    val frequentChannels: List<IptvChannel> = emptyList(),
    val totalChannelCount: Int = 0,
    val isLoading: Boolean = true
)
