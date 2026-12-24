package com.nuvio.tv.crownos

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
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
import androidx.compose.ui.draw.rotate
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
    NUVIO("影視點播"),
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
            // Left: Brand Logo + Live Clock + Real Network Status + Search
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

            // Right: 5 Top Navigation Pills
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

        // Subtle divider matching the reference UI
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
    metrics: CrownSystemMetrics,
    onOpenNuvio: () -> Unit,
    onOpenIptv: () -> Unit,
    onOpenFrequentChannel: (IptvChannel?) -> Unit,
    onOpenM3uManager: () -> Unit,
    onOpenApps: () -> Unit,
    onOpenSystemTools: () -> Unit
) {
    val context = LocalContext.current
    val initialHeroFocus = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        runCatching { initialHeroFocus.requestFocus() }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(start = 40.dp, end = 40.dp, top = 12.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        // ==================== HERO ROW (2 LARGE CARDS) ====================
        Row(
            modifier = Modifier
                .weight(1.55f)
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(22.dp)
        ) {
            // LEFT HERO CARD — 影視點播 (Nuvio)
            CrownFocusableSurface(
                onClick = onOpenNuvio,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .focusRequester(initialHeroFocus),
                shape = RoundedCornerShape(22.dp),
                backgroundBrush = CrownColors.HeroNuvioGradient,
                unfocusedBorderColor = CrownColors.BorderSubtle,
                focusScale = 1.028f
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    // Pure Compose angled poster collage (zero blur, ultra-fast)
                    NuvioCollageArtwork(modifier = Modifier.fillMaxSize())

                    // Smooth dark readability mask on left & bottom
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.horizontalGradient(
                                    0.0f to Color(0xF5122034),
                                    0.42f to Color(0xE8101C2E),
                                    0.72f to Color(0x700E1828),
                                    1.0f to Color(0x220C1421)
                                )
                            )
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    0.0f to Color(0x140A111D),
                                    0.55f to Color(0x550A111D),
                                    1.0f to Color(0xE80A111D)
                                )
                            )
                    )

                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(28.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        NuvioRibbonLogo(modifier = Modifier.size(42.dp))
                        Text(
                            text = "影視點播 (Nuvio)",
                            color = Color.White,
                            fontSize = 27.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "進入 Nuvio 影視系統・電影、劇集、動漫",
                            color = Color(0xFFA7BAD0),
                            fontSize = 14.5.sp
                        )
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
                    // Stylized multi-screen broadcast wall artwork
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
                            "已載入 ${iptvSnapshot.totalChannelCount} 個頻道（含澳洲）"
                        } else if (iptvSnapshot.isLoading) {
                            "正在載入內建澳洲清單..."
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
                            text = "進入 IPTV 直播系統・支援 M3U 播放與上下鍵換台",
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
            // 1. 常用頻道 (Real Favorites / Recents from SQLite)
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

            // 3. 電視應用 (Real Installed TV App Icons)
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

            // 4. 系統工具 (Real Free Storage + Tools Icon)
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
                            "儲存 / RAM"
                        }
                        ShortcutBadge(freeTag)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Text(
                            text = "記憶體、清快取與系統設定",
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
            colors = listOf(Color(0xFF8CE0FF), Color(0xFF38BDF8), Color(0xFF2563EB)),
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
        drawCircle(color = Color(0xFFB8ECFF), radius = w * 0.055f, center = Offset(w * 0.50f, h * 0.12f))
        drawCircle(color = Color(0xFF7DD3FC), radius = w * 0.042f, center = Offset(w * 0.08f, h * 0.23f))
        drawCircle(color = Color(0xFF7DD3FC), radius = w * 0.042f, center = Offset(w * 0.92f, h * 0.23f))
    }
}

@Composable
private fun NuvioRibbonLogo(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val brush = Brush.linearGradient(
            colors = listOf(Color(0xFF8BE0FF), Color(0xFF3B82F6), Color(0xFF1D4ED8)),
            start = Offset(0f, 0f),
            end = Offset(w, h)
        )
        val path = Path().apply {
            moveTo(w * 0.18f, h * 0.86f)
            lineTo(w * 0.18f, h * 0.16f)
            lineTo(w * 0.34f, h * 0.16f)
            lineTo(w * 0.68f, h * 0.62f)
            lineTo(w * 0.68f, h * 0.16f)
            lineTo(w * 0.84f, h * 0.16f)
            lineTo(w * 0.84f, h * 0.86f)
            lineTo(w * 0.68f, h * 0.86f)
            lineTo(w * 0.34f, h * 0.40f)
            lineTo(w * 0.34f, h * 0.86f)
            close()
        }
        drawPath(path, brush = brush)
    }
}

@Composable
private fun NuvioCollageArtwork(modifier: Modifier = Modifier) {
    val tileColors = remember {
        listOf(
            listOf(Color(0xFF2B4C7E), Color(0xFF101B30)),
            listOf(Color(0xFF7C3F2C), Color(0xFF231114)),
            listOf(Color(0xFF2B6B64), Color(0xFF0D2224)),
            listOf(Color(0xFF3C346E), Color(0xFF131126)),
            listOf(Color(0xFF9A652E), Color(0xFF28190D)),
            listOf(Color(0xFF6D2C3B), Color(0xFF1D0D14)),
            listOf(Color(0xFF1F5578), Color(0xFF0D1C2B)),
            listOf(Color(0xFF4B5563), Color(0xFF141922)),
            listOf(Color(0xFF2D5D43), Color(0xFF0F2018))
        )
    }
    Box(modifier = modifier) {
        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .fillMaxWidth(0.64f)
                .fillMaxHeight(1.22f)
                .rotate(-9f)
                .padding(end = 4.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            for (row in 0..2) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    for (col in 0..2) {
                        val palette = tileColors[row * 3 + col]
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(9.dp))
                                .background(Brush.verticalGradient(palette))
                                .border(1.dp, Color(0x24FFFFFF), RoundedCornerShape(9.dp))
                                .padding(8.dp),
                            contentAlignment = Alignment.BottomStart
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(0.7f)
                                        .height(5.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                        .background(Color(0x70FFFFFF))
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(0.45f)
                                        .height(4.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                        .background(Color(0x40FFFFFF))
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
