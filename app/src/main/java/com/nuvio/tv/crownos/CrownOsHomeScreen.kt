package com.nuvio.tv.crownos

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.size.Size
import com.nuvio.tv.iptv.IptvChannel
import com.nuvio.tv.iptv.IptvSnapshot
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class CrownTab(val label: String) {
    HOME("首頁"),
    IPTV("電視直播"),
    APPS("電視應用"),
    SETTINGS("系統設定")
}

@Composable
fun CrownTopHeader(
    activeTab: CrownTab,
    networkStatus: CrownNetworkStatus,
    onSelectTab: (CrownTab) -> Unit,
    onSearchClick: () -> Unit
) {
    var clockText by remember { mutableStateOf(formatCurrentClock()) }
    LaunchedEffect(Unit) {
        while (true) {
            clockText = formatCurrentClock()
            delay(15_000L)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 40.dp, end = 40.dp, top = 22.dp, bottom = 14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            // Left: Gold Crown Brand Logo + Live Clock + Real Network Status + Search
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CrownEmblemIcon(modifier = Modifier.size(30.dp))
                    Text(
                        text = "CROWN OS",
                        color = CrownColors.TextPrimary,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 1.6.sp
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = clockText,
                        color = CrownColors.TextSecondary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )

                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(12.dp)
                            .background(Color(0x33FFFFFF))
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(if (networkStatus.connected) CrownColors.Success else CrownColors.Danger)
                        )
                        Icon(
                            imageVector = if (networkStatus.connected) Icons.Default.Wifi else Icons.Default.WifiOff,
                            contentDescription = null,
                            tint = CrownColors.TextSecondary,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = networkStatus.label,
                            color = CrownColors.TextSecondary,
                            fontSize = 13.sp
                        )
                    }

                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(12.dp)
                            .background(Color(0x33FFFFFF))
                    )

                    CrownFocusableSurface(
                        onClick = onSearchClick,
                        shape = RoundedCornerShape(999.dp),
                        backgroundColor = Color(0x12FFFFFF),
                        focusedBackgroundColor = Color(0x3363C7FF),
                        unfocusedBorderColor = Color.Transparent,
                        focusScale = 1.06f
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = "搜尋頻道",
                                tint = CrownColors.TextSecondary,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = "搜尋頻道",
                                color = CrownColors.TextSecondary,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }

            // Right: 4 Top Navigation Pills
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(top = 2.dp)
            ) {
                CrownTab.entries.forEach { tab ->
                    val isActive = tab == activeTab
                    CrownFocusableSurface(
                        onClick = { onSelectTab(tab) },
                        shape = RoundedCornerShape(999.dp),
                        backgroundColor = if (isActive) Color(0x24FFFFFF) else Color.Transparent,
                        focusedBackgroundColor = Color(0x3663C7FF),
                        unfocusedBorderColor = if (isActive) Color(0x33FFFFFF) else Color.Transparent,
                        focusScale = 1.05f
                    ) { isFocused ->
                        Text(
                            text = tab.label,
                            color = if (isActive || isFocused) Color.White else Color(0xFFA9BACF),
                            fontSize = 14.5.sp,
                            fontWeight = if (isActive || isFocused) FontWeight.Bold else FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp)
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            Color(0x05FFFFFF),
                            Color(0x1EFFFFFF),
                            Color(0x1EFFFFFF),
                            Color(0x05FFFFFF)
                        )
                    )
                )
        )
    }
}

@Composable
fun CrownOsHomeScreen(
    iptvSnapshot: IptvSnapshot,
    installedApps: List<InstalledTvApp>,
    pinnedPackages: List<String>,
    metrics: CrownSystemMetrics,
    onTogglePinApp: (String) -> Unit,
    onRemovePinApp: (String) -> Unit,
    onMovePinApp: (String, Int) -> Unit,
    onOpenIptv: () -> Unit,
    onOpenFrequentChannel: (IptvChannel?) -> Unit,
    onOpenM3uManager: () -> Unit,
    onOpenApps: () -> Unit,
    onOpenSystemTools: () -> Unit
) {
    val context = LocalContext.current
    val initialFocus = remember { FocusRequester() }

    var showPinPicker by remember { mutableStateOf(false) }
    var managingShortcutApp by remember { mutableStateOf<InstalledTvApp?>(null) }

    val appsByPkg = remember(installedApps) { installedApps.associateBy { it.packageName } }
    val pinnedApps = remember(pinnedPackages, appsByPkg) {
        pinnedPackages.mapNotNull { appsByPkg[it] }
    }

    LaunchedEffect(Unit) {
        runCatching { initialFocus.requestFocus() }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 40.dp, end = 40.dp, top = 12.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            // ==================== HERO ROW: LEFT = 自訂捷徑入口, RIGHT = 電視直播 (IPTV) ====================
            Row(
                modifier = Modifier
                    .weight(1.55f)
                    .fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(22.dp)
            ) {
                // LEFT HERO PANEL — 自訂捷徑入口 (Replaces broken Nuvio card)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(22.dp))
                        .background(CrownColors.HeroNuvioGradient)
                        .border(1.5.dp, CrownColors.BorderSubtle, RoundedCornerShape(22.dp))
                        .padding(22.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "自訂捷徑入口",
                                color = Color.White,
                                fontSize = 22.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = "按「+」釘選電視 App・長按 OK 可調整順序或移除",
                                color = Color(0xFFA7BAD0),
                                fontSize = 12.5.sp
                            )
                        }
                        ShortcutBadge("${pinnedApps.size} 已釘選")
                    }

                    LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentPadding = PaddingValues(top = 4.dp, bottom = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        itemsIndexed(pinnedApps, key = { _, app -> app.packageName }) { idx, app ->
                            val mod = if (idx == 0) {
                                Modifier
                                    .fillMaxWidth()
                                    .height(104.dp)
                                    .focusRequester(initialFocus)
                            } else {
                                Modifier
                                    .fillMaxWidth()
                                    .height(104.dp)
                            }
                            CrownFocusableSurface(
                                onClick = {
                                    val ok = CrownSystemRepository.launchApp(context, app.packageName)
                                    if (!ok) {
                                        Toast.makeText(context, "無法啟動 ${app.label}", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                onLongClick = {
                                    managingShortcutApp = app
                                },
                                modifier = mod,
                                shape = RoundedCornerShape(14.dp),
                                backgroundColor = Color(0x1AFFFFFF),
                                focusedBackgroundColor = Color(0x3663C7FF),
                                unfocusedBorderColor = CrownColors.BorderSubtle,
                                focusScale = 1.05f,
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(10.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(46.dp)
                                            .clip(RoundedCornerShape(11.dp))
                                            .background(Color(0x18FFFFFF)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (app.iconBitmap != null) {
                                            Image(
                                                bitmap = app.iconBitmap.asImageBitmap(),
                                                contentDescription = app.label,
                                                contentScale = ContentScale.Fit,
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .padding(4.dp)
                                            )
                                        } else {
                                            Text(
                                                text = channelInitials(app.label),
                                                color = CrownColors.AccentIce,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.ExtraBold
                                            )
                                        }
                                    }
                                    Spacer(Modifier.height(7.dp))
                                    Text(
                                        text = app.label,
                                        color = CrownColors.TextPrimary,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }

                        // "+" Add Shortcut tile
                        item(key = "__add_shortcut_tile__") {
                            val addMod = if (pinnedApps.isEmpty()) {
                                Modifier
                                    .fillMaxWidth()
                                    .height(104.dp)
                                    .focusRequester(initialFocus)
                            } else {
                                Modifier
                                    .fillMaxWidth()
                                    .height(104.dp)
                            }
                            CrownFocusableSurface(
                                onClick = { showPinPicker = true },
                                modifier = addMod,
                                shape = RoundedCornerShape(14.dp),
                                backgroundColor = Color(0x1663C7FF),
                                focusedBackgroundColor = Color(0x3863C7FF),
                                unfocusedBorderColor = Color(0x4D63C7FF),
                                focusScale = 1.05f,
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(42.dp)
                                            .clip(CircleShape)
                                            .background(Color(0x2863C7FF)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Add,
                                            contentDescription = "新增捷徑",
                                            tint = CrownColors.AccentIce,
                                            modifier = Modifier.size(26.dp)
                                        )
                                    }
                                    Spacer(Modifier.height(7.dp))
                                    Text(
                                        text = "新增捷徑",
                                        color = CrownColors.AccentIce,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }

                // RIGHT HERO CARD — 電視直播 (IPTV)
                CrownFocusableSurface(
                    onClick = onOpenIptv,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    shape = RoundedCornerShape(22.dp),
                    backgroundBrush = CrownColors.HeroIptvGradient,
                    unfocusedBorderColor = CrownColors.BorderSubtle,
                    focusScale = 1.028f
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        IptvWallArtwork(modifier = Modifier.fillMaxSize())

                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.horizontalGradient(
                                        0.0f to Color(0xF5141E2E),
                                        0.42f to Color(0xE6111A28),
                                        0.74f to Color(0x660E1622),
                                        1.0f to Color(0x1F0C121D)
                                    )
                                )
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        0.0f to Color(0x140A101A),
                                        0.55f to Color(0x550A101A),
                                        1.0f to Color(0xEA0A101A)
                                    )
                                )
                        )

                        // Live channel count pill at top-left
                        Row(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(22.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(Color(0xB8090F19))
                                .border(1.dp, CrownColors.BorderMedium, RoundedCornerShape(999.dp))
                                .padding(horizontal = 12.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(CrownColors.Success)
                            )
                            val countLabel = if (iptvSnapshot.totalChannelCount > 0) {
                                "已載入 ${iptvSnapshot.totalChannelCount} 個純 IPv4 頻道"
                            } else if (iptvSnapshot.isLoading) {
                                "正在同步最新雲端純 IPv4 總表..."
                            } else {
                                "點擊管理 M3U 清單"
                            }
                            Text(
                                text = countLabel,
                                color = Color(0xFFD2E2F5),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(28.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(Color(0x990E1624))
                                    .border(2.dp, Color(0xFFC9D6E7), RoundedCornerShape(9.dp))
                                    .padding(horizontal = 12.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    text = "IPTV",
                                    color = Color(0xFFE8F0FA),
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 1.2.sp
                                )
                            }
                            Text(
                                text = "電視直播 (IPTV)",
                                color = Color.White,
                                fontSize = 27.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = "11 區純 IPv4 總表・一鍵測速去重・全螢幕換台",
                                color = Color(0xFFA7BAD0),
                                fontSize = 14.5.sp
                            )
                        }
                    }
                }
            }

            // ==================== BOTTOM SHORTCUT ROW (4 REAL CARDS) ====================
            Row(
                modifier = Modifier
                    .weight(0.75f)
                    .fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                // 1. 常用頻道
                val frequentList = iptvSnapshot.frequentChannels
                CrownFocusableSurface(
                    onClick = { onOpenFrequentChannel(frequentList.firstOrNull()) },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    shape = RoundedCornerShape(16.dp),
                    backgroundBrush = CrownColors.CardGradient,
                    focusScale = 1.045f
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "常用頻道",
                                color = CrownColors.TextPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                            ShortcutBadge("${frequentList.size} 頻道")
                        }

                        if (frequentList.isEmpty()) {
                            Text(
                                text = "收藏或觀看頻道後顯示於此，點擊直接開播",
                                color = CrownColors.TextSecondary,
                                fontSize = 12.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        } else {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                frequentList.take(4).forEach { ch ->
                                    Box(
                                        modifier = Modifier
                                            .size(42.dp)
                                            .clip(RoundedCornerShape(9.dp))
                                            .background(Color(0xEBFFFFFF)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (ch.logoUrl.isNotBlank()) {
                                            AsyncImage(
                                                model = ImageRequest.Builder(context)
                                                    .data(ch.logoUrl)
                                                    .size(Size(84, 84))
                                                    .crossfade(false)
                                                    .build(),
                                                contentDescription = ch.name,
                                                contentScale = ContentScale.Fit,
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .padding(3.dp)
                                            )
                                        } else {
                                            Text(
                                                text = channelInitials(ch.name),
                                                color = Color(0xFF0E1624),
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 2. 匯入 M3U
                CrownFocusableSurface(
                    onClick = onOpenM3uManager,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    shape = RoundedCornerShape(16.dp),
                    backgroundBrush = CrownColors.CardGradient,
                    focusScale = 1.045f
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "匯入 M3U",
                                color = CrownColors.TextPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                            ShortcutBadge("${iptvSnapshot.playlists.size} 清單")
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Bottom
                        ) {
                            Text(
                                text = "新增遠端網址或本機 M3U",
                                color = CrownColors.TextSecondary,
                                fontSize = 12.sp,
                                modifier = Modifier.weight(1f)
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.PlaylistPlay,
                                    contentDescription = null,
                                    tint = Color(0xFF9EB3CA),
                                    modifier = Modifier.size(30.dp)
                                )
                                Icon(
                                    imageVector = Icons.Default.Download,
                                    contentDescription = null,
                                    tint = CrownColors.AccentIce,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                }

                // 3. 電視應用
                CrownFocusableSurface(
                    onClick = onOpenApps,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    shape = RoundedCornerShape(16.dp),
                    backgroundBrush = CrownColors.CardGradient,
                    focusScale = 1.045f
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "電視應用",
                                color = CrownColors.TextPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                            ShortcutBadge("${installedApps.size} 應用")
                        }

                        if (installedApps.isEmpty()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Bottom
                            ) {
                                Text(
                                    text = "讀取電視已安裝應用程式",
                                    color = CrownColors.TextSecondary,
                                    fontSize = 12.sp
                                )
                                Icon(
                                    imageVector = Icons.Default.Apps,
                                    contentDescription = null,
                                    tint = Color(0xFF9EB3CA),
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        } else {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                installedApps.take(4).forEach { app ->
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(RoundedCornerShape(9.dp))
                                            .background(Color(0x1AFFFFFF)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (app.iconBitmap != null) {
                                            Image(
                                                bitmap = app.iconBitmap.asImageBitmap(),
                                                contentDescription = app.label,
                                                contentScale = ContentScale.Fit,
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .padding(3.dp)
                                            )
                                        } else {
                                            Text(
                                                text = channelInitials(app.label),
                                                color = CrownColors.TextPrimary,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 4. 系統工具
                CrownFocusableSurface(
                    onClick = onOpenSystemTools,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    shape = RoundedCornerShape(16.dp),
                    backgroundBrush = CrownColors.CardGradient,
                    focusScale = 1.045f
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "系統工具",
                                color = CrownColors.TextPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                            val freeTag = if (metrics.availStorageBytes > 0L) {
                                "剩餘 ${CrownSystemRepository.formatBytes(metrics.availStorageBytes)}"
                            } else {
                                "更新 / 儲存"
                            }
                            ShortcutBadge(freeTag)
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Bottom
                        ) {
                            Text(
                                text = "檢查更新、記憶體與清快取",
                                color = CrownColors.TextSecondary,
                                fontSize = 12.sp,
                                modifier = Modifier.weight(1f)
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.Settings,
                                    contentDescription = null,
                                    tint = Color(0xFFCBD5E1),
                                    modifier = Modifier.size(24.dp)
                                )
                                Icon(
                                    imageVector = Icons.Default.Speed,
                                    contentDescription = null,
                                    tint = CrownColors.AccentIce,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // ==================== PIN APPS PICKER OVERLAY ("+") ====================
        if (showPinPicker) {
            PinAppsPickerOverlay(
                installedApps = installedApps,
                pinnedPackages = pinnedPackages,
                onTogglePin = onTogglePinApp,
                onDismiss = { showPinPicker = false }
            )
        }

        // ==================== LONG-PRESS SHORTCUT MANAGER OVERLAY ====================
        val managedApp = managingShortcutApp
        if (managedApp != null) {
            val currentIdx = pinnedPackages.indexOf(managedApp.packageName)
            ShortcutManageOverlay(
                app = managedApp,
                canMoveEarlier = currentIdx > 0,
                canMoveLater = currentIdx in 0 until pinnedPackages.lastIndex,
                onMoveEarlier = { onMovePinApp(managedApp.packageName, -1) },
                onMoveLater = { onMovePinApp(managedApp.packageName, +1) },
                onRemove = {
                    onRemovePinApp(managedApp.packageName)
                    managingShortcutApp = null
                },
                onDismiss = { managingShortcutApp = null }
            )
        }
    }
}

@Composable
private fun PinAppsPickerOverlay(
    installedApps: List<InstalledTvApp>,
    pinnedPackages: List<String>,
    onTogglePin: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val closeFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { closeFocus.requestFocus() } }
    BackHandler(enabled = true) { onDismiss() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xDC04070D))
            .padding(horizontal = 46.dp, vertical = 26.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(20.dp))
                .background(CrownColors.Surface1)
                .border(1.5.dp, Color(0x5563C7FF), RoundedCornerShape(20.dp))
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "選擇要釘選至首頁的應用程式",
                        color = CrownColors.TextPrimary,
                        fontSize = 21.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "勾選裝置已安裝的 App（如 Stremio、YouTube）即自動儲存至自訂捷徑列",
                        color = CrownColors.TextSecondary,
                        fontSize = 13.sp
                    )
                }
                CrownButton(
                    text = "完成",
                    primary = true,
                    modifier = Modifier.focusRequester(closeFocus),
                    onClick = onDismiss
                )
            }

            LazyVerticalGrid(
                columns = GridCells.Fixed(4),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(installedApps, key = { it.packageName }) { app ->
                    val isPinned = pinnedPackages.contains(app.packageName)
                    CrownFocusableSurface(
                        onClick = { onTogglePin(app.packageName) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(112.dp),
                        shape = RoundedCornerShape(14.dp),
                        backgroundColor = if (isPinned) Color(0x2E3B82F6) else Color(0x0EFFFFFF),
                        focusedBackgroundColor = Color(0x3863C7FF),
                        unfocusedBorderColor = if (isPinned) Color(0x8863C7FF) else CrownColors.BorderSubtle,
                        focusScale = 1.04f
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(if (isPinned) CrownColors.Success else Color(0x1EFFFFFF))
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = if (isPinned) "✓ 已釘選" else "+ 釘選",
                                    color = if (isPinned) Color(0xFF04140D) else CrownColors.TextSecondary,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            Column(
                                modifier = Modifier.align(Alignment.CenterStart),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color(0x18FFFFFF)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (app.iconBitmap != null) {
                                        Image(
                                            bitmap = app.iconBitmap.asImageBitmap(),
                                            contentDescription = app.label,
                                            contentScale = ContentScale.Fit,
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .padding(4.dp)
                                        )
                                    } else {
                                        Text(
                                            text = channelInitials(app.label),
                                            color = CrownColors.AccentIce,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                                Text(
                                    text = app.label,
                                    color = CrownColors.TextPrimary,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ShortcutManageOverlay(
    app: InstalledTvApp,
    canMoveEarlier: Boolean,
    canMoveLater: Boolean,
    onMoveEarlier: () -> Unit,
    onMoveLater: () -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit
) {
    val firstFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { firstFocus.requestFocus() } }
    BackHandler(enabled = true) { onDismiss() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xD804070D)),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .width(460.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(CrownColors.Surface1)
                .border(1.5.dp, Color(0x6663C7FF), RoundedCornerShape(20.dp))
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "管理捷徑：${app.label}",
                color = CrownColors.TextPrimary,
                fontSize = 20.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "調整此 App 在首頁自訂捷徑列的位置，或將其移除（不會解除安裝 App）。",
                color = CrownColors.TextSecondary,
                fontSize = 13.sp
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CrownButton(
                    text = "← 往前移",
                    enabled = canMoveEarlier,
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(firstFocus),
                    onClick = onMoveEarlier
                )
                CrownButton(
                    text = "往後移 →",
                    enabled = canMoveLater,
                    modifier = Modifier.weight(1f),
                    onClick = onMoveLater
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CrownButton(
                    text = "移除捷徑",
                    danger = true,
                    modifier = Modifier.weight(1f),
                    onClick = onRemove
                )
                CrownButton(
                    text = "完成",
                    primary = true,
                    modifier = Modifier.weight(1f),
                    onClick = onDismiss
                )
            }
        }
    }
}

@Composable
private fun ShortcutBadge(text: String) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(Color(0x1F63C7FF))
            .border(1.dp, Color(0x4063C7FF), RoundedCornerShape(999.dp))
            .padding(horizontal = 8.dp, vertical = 2.dp)
    ) {
        Text(
            text = text,
            color = CrownColors.AccentIce,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@Composable
private fun CrownEmblemIcon(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val grad = Brush.linearGradient(
            colors = listOf(Color(0xFFFEF08A), Color(0xFFF59E0B), Color(0xFFB45309)),
            start = Offset(0f, 0f),
            end = Offset(w, h)
        )
        val crownPath = Path().apply {
            moveTo(w * 0.14f, h * 0.72f)
            lineTo(w * 0.08f, h * 0.30f)
            lineTo(w * 0.32f, h * 0.48f)
            lineTo(w * 0.50f, h * 0.18f)
            lineTo(w * 0.68f, h * 0.48f)
            lineTo(w * 0.92f, h * 0.30f)
            lineTo(w * 0.86f, h * 0.72f)
            close()
        }
        drawPath(crownPath, brush = grad)
        drawRoundRect(
            brush = grad,
            topLeft = Offset(w * 0.16f, h * 0.79f),
            size = androidx.compose.ui.geometry.Size(w * 0.68f, h * 0.09f),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(h * 0.045f, h * 0.045f)
        )
        drawCircle(color = Color(0xFFFEF9C3), radius = w * 0.055f, center = Offset(w * 0.50f, h * 0.12f))
        drawCircle(color = Color(0xFFFDE047), radius = w * 0.042f, center = Offset(w * 0.08f, h * 0.23f))
        drawCircle(color = Color(0xFFFDE047), radius = w * 0.042f, center = Offset(w * 0.92f, h * 0.23f))
    }
}

@Composable
private fun IptvWallArtwork(modifier: Modifier = Modifier) {
    val screens = remember {
        listOf(
            "LIVE" to listOf(Color(0xFF1D4ED8), Color(0xFF0F172A)),
            "HD" to listOf(Color(0xFF166534), Color(0xFF0B1B13)),
            "LIVE" to listOf(Color(0xFF9A3412), Color(0xFF1C1210)),
            "4K" to listOf(Color(0xFF334155), Color(0xFF0F172A)),
            "LIVE" to listOf(Color(0xFF0E7490), Color(0xFF0C1A24)),
            "HLS" to listOf(Color(0xFF5B21B6), Color(0xFF141026))
        )
    }
    Box(modifier = modifier) {
        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .fillMaxWidth(0.58f)
                .fillMaxHeight(0.66f)
                .padding(end = 22.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            for (row in 0..1) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    for (col in 0..2) {
                        val (tag, palette) = screens[row * 3 + col]
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(8.dp))
                                .background(Brush.verticalGradient(palette))
                                .border(1.dp, Color(0x26FFFFFF), RoundedCornerShape(8.dp))
                                .padding(7.dp),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(Color(0xDDE02424))
                                    .padding(horizontal = 5.dp, vertical = 1.dp)
                            ) {
                                Text(
                                    text = tag,
                                    color = Color.White,
                                    fontSize = 8.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(0.8f)
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(Color(0x55FFFFFF))
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun formatCurrentClock(): String {
    val now = Date()
    val time = SimpleDateFormat("HH:mm", Locale.getDefault()).format(now)
    val date = SimpleDateFormat("M月d日", Locale.TRADITIONAL_CHINESE).format(now)
    val weekday = SimpleDateFormat("E", Locale.TRADITIONAL_CHINESE).format(now)
    return "$time · $date $weekday"
}
