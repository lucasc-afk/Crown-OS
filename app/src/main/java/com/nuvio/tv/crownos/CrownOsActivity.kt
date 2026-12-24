package com.nuvio.tv.crownos

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.nuvio.tv.iptv.IptvBrowseScreen
import com.nuvio.tv.iptv.IptvChannel
import com.nuvio.tv.iptv.IptvGroups
import com.nuvio.tv.iptv.IptvPlayerScreen
import com.nuvio.tv.iptv.IptvRepository
import kotlinx.coroutines.launch

/**
 * CROWN OS v1.1.0 Main Launcher Entry Point for Android TV.
 * Lightweight, 100% D-pad optimized, zero heavy background services on Home.
 */
class CrownOsActivity : ComponentActivity() {

    companion object {
        const val EXTRA_FROM_CROWN_OS = "com.nuvio.tv.crownos.EXTRA_FROM_CROWN_OS"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val repository = IptvRepository.getInstance(applicationContext)

        setContent {
            CrownOsRoot(repository = repository)
        }
    }
}

private data class ActivePlaybackSession(
    val channels: List<IptvChannel>,
    val initialChannelId: String,
    val groupKey: String,
    val onlyValid: Boolean
)

@Composable
private fun CrownOsRoot(
    repository: IptvRepository
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val iptvSnapshot by repository.snapshot.collectAsState()
    val networkStatus by remember(context) {
        CrownSystemRepository.observeNetworkStatus(context)
    }.collectAsState(initial = CrownNetworkStatus(true, "偵測中"))

    var activeTab by remember { mutableStateOf(CrownTab.HOME) }
    var iptvInitialGroup by remember { mutableStateOf(IptvGroups.ALL) }
    var iptvOpenM3uManager by remember { mutableStateOf(false) }
    var iptvFocusSearch by remember { mutableStateOf(false) }
    var playbackSession by remember { mutableStateOf<ActivePlaybackSession?>(null) }

    var installedApps by remember { mutableStateOf<List<InstalledTvApp>>(emptyList()) }
    var isLoadingApps by remember { mutableStateOf(true) }
    var pinnedPackages by remember { mutableStateOf(CrownShortcutsStore.load(context)) }
    var systemMetrics by remember { mutableStateOf(CrownSystemMetrics()) }

    // Sync default pure-IPv4 cloud playlist (with offline au.m3u fallback) + load installed TV apps & metrics on IO
    LaunchedEffect(Unit) {
        launch { repository.initializeDefaultPlaylists() }
        launch {
            isLoadingApps = true
            installedApps = CrownSystemRepository.loadInstalledTvApps(context)
            isLoadingApps = false
        }
        launch {
            systemMetrics = CrownSystemRepository.readSystemMetrics(context)
        }
    }

    BackHandler(enabled = playbackSession == null && activeTab != CrownTab.HOME) {
        activeTab = CrownTab.HOME
        iptvOpenM3uManager = false
        iptvFocusSearch = false
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(CrownColors.ScreenBackgroundBrush)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            CrownTopHeader(
                activeTab = activeTab,
                networkStatus = networkStatus,
                onSelectTab = { tab ->
                    when (tab) {
                        CrownTab.IPTV -> {
                            iptvInitialGroup = IptvGroups.ALL
                            iptvOpenM3uManager = false
                            iptvFocusSearch = false
                            activeTab = CrownTab.IPTV
                        }
                        else -> {
                            iptvOpenM3uManager = false
                            iptvFocusSearch = false
                            activeTab = tab
                        }
                    }
                },
                onSearchClick = {
                    iptvInitialGroup = IptvGroups.ALL
                    iptvOpenM3uManager = false
                    iptvFocusSearch = true
                    activeTab = CrownTab.IPTV
                }
            )

            Box(modifier = Modifier.weight(1f)) {
                when (activeTab) {
                    CrownTab.HOME -> {
                        CrownOsHomeScreen(
                            iptvSnapshot = iptvSnapshot,
                            installedApps = installedApps,
                            pinnedPackages = pinnedPackages,
                            metrics = systemMetrics,
                            onTogglePinApp = { pkg ->
                                pinnedPackages = CrownShortcutsStore.toggle(context, pkg)
                            },
                            onRemovePinApp = { pkg ->
                                pinnedPackages = CrownShortcutsStore.remove(context, pkg)
                            },
                            onMovePinApp = { pkg, delta ->
                                pinnedPackages = CrownShortcutsStore.move(context, pkg, delta)
                            },
                            onOpenIptv = {
                                iptvInitialGroup = IptvGroups.ALL
                                iptvOpenM3uManager = false
                                iptvFocusSearch = false
                                activeTab = CrownTab.IPTV
                            },
                            onOpenFrequentChannel = { topChannel ->
                                if (topChannel != null) {
                                    val list = iptvSnapshot.frequentChannels.ifEmpty { listOf(topChannel) }
                                    playbackSession = ActivePlaybackSession(
                                        channels = list,
                                        initialChannelId = topChannel.id,
                                        groupKey = IptvGroups.FAVORITES,
                                        onlyValid = false
                                    )
                                } else {
                                    iptvInitialGroup = IptvGroups.FAVORITES
                                    iptvOpenM3uManager = false
                                    iptvFocusSearch = false
                                    activeTab = CrownTab.IPTV
                                }
                            },
                            onOpenM3uManager = {
                                iptvInitialGroup = IptvGroups.ALL
                                iptvOpenM3uManager = true
                                iptvFocusSearch = false
                                activeTab = CrownTab.IPTV
                            },
                            onOpenApps = {
                                activeTab = CrownTab.APPS
                            },
                            onOpenSystemTools = {
                                activeTab = CrownTab.SETTINGS
                            }
                        )
                    }

                    CrownTab.IPTV -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(start = 40.dp, end = 40.dp, top = 8.dp, bottom = 24.dp)
                        ) {
                            IptvBrowseScreen(
                                snapshot = iptvSnapshot,
                                repository = repository,
                                initialGroupKey = iptvInitialGroup,
                                openM3uManagerInitially = iptvOpenM3uManager,
                                focusSearchInitially = iptvFocusSearch,
                                onPlayChannel = { channels, selected, groupKey, onlyValid ->
                                    playbackSession = ActivePlaybackSession(
                                        channels = channels,
                                        initialChannelId = selected.id,
                                        groupKey = groupKey,
                                        onlyValid = onlyValid
                                    )
                                }
                            )
                        }
                    }

                    CrownTab.APPS -> {
                        CrownAppsScreen(
                            apps = installedApps,
                            isLoading = isLoadingApps,
                            onRefresh = {
                                scope.launch {
                                    isLoadingApps = true
                                    installedApps = CrownSystemRepository.loadInstalledTvApps(context)
                                    isLoadingApps = false
                                }
                            }
                        )
                    }

                    CrownTab.SETTINGS -> {
                        CrownSystemToolsScreen(
                            metrics = systemMetrics,
                            networkStatus = networkStatus,
                            iptvSnapshot = iptvSnapshot,
                            onRefreshMetrics = {
                                scope.launch {
                                    systemMetrics = CrownSystemRepository.readSystemMetrics(context)
                                }
                            },
                            onClearCache = {
                                val freed = CrownSystemRepository.clearAppCache(context)
                                systemMetrics = CrownSystemRepository.readSystemMetrics(context)
                                freed
                            },
                            onClearIptvRecents = {
                                repository.clearRecentHistory()
                            },
                            onOpenM3uManager = {
                                iptvInitialGroup = IptvGroups.ALL
                                iptvOpenM3uManager = true
                                iptvFocusSearch = false
                                activeTab = CrownTab.IPTV
                            }
                        )
                    }
                }
            }
        }

        // Fullscreen Media3 Live TV Player Overlay with Region Tabs & Search
        val activePlayback = playbackSession
        if (activePlayback != null) {
            IptvPlayerScreen(
                initialChannels = activePlayback.channels,
                initialChannelId = activePlayback.initialChannelId,
                initialGroupKey = activePlayback.groupKey,
                onlyValid = activePlayback.onlyValid,
                allGroups = iptvSnapshot.groups,
                repository = repository,
                favoriteKeys = iptvSnapshot.favoriteKeys,
                onToggleFavorite = { ch ->
                    scope.launch { repository.toggleFavorite(ch.stableKey) }
                },
                onChannelWatched = { ch ->
                    scope.launch { repository.recordWatch(ch.stableKey) }
                },
                onExit = {
                    playbackSession = null
                }
            )
        }
    }
}
