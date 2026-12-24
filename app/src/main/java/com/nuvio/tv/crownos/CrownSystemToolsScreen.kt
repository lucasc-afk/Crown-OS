package com.nuvio.tv.crownos

import android.widget.Toast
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nuvio.tv.iptv.IptvSnapshot
import kotlinx.coroutines.launch

/**
 * Real System Tools & Settings screen:
 * - Real RAM (ActivityManager) & Storage (StatFs) usage
 * - Real App Cache size & one-click cacheDir cleaner
 * - Real jump to Android native Settings (Settings.ACTION_SETTINGS)
 * - Quick shortcut to IPTV M3U Source Manager
 */
@Composable
fun CrownSystemToolsScreen(
    metrics: CrownSystemMetrics,
    networkStatus: CrownNetworkStatus,
    iptvSnapshot: IptvSnapshot,
    onRefreshMetrics: () -> Unit,
    onClearCache: suspend () -> Long,
    onClearIptvRecents: suspend () -> Unit,
    onOpenM3uManager: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var feedbackMessage by remember { mutableStateOf<String?>(null) }
    var isCleaning by remember { mutableStateOf(false) }

    val primaryButtonFocus = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        onRefreshMetrics()
        runCatching { primaryButtonFocus.requestFocus() }
    }

    val usedRam = (metrics.totalRamBytes - metrics.availRamBytes).coerceAtLeast(0L)
    val ramRatio = if (metrics.totalRamBytes > 0L) {
        (usedRam.toFloat() / metrics.totalRamBytes.toFloat()).coerceIn(0f, 1f)
    } else 0f

    val usedStorage = (metrics.totalStorageBytes - metrics.availStorageBytes).coerceAtLeast(0L)
    val storageRatio = if (metrics.totalStorageBytes > 0L) {
        (usedStorage.toFloat() / metrics.totalStorageBytes.toFloat()).coerceIn(0f, 1f)
    } else 0f

    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(start = 40.dp, end = 40.dp, top = 12.dp, bottom = 28.dp),
        horizontalArrangement = Arrangement.spacedBy(22.dp)
    ) {
        // LEFT PANEL: Real Hardware Storage, RAM & Cache Stats
        Column(
            modifier = Modifier
                .weight(1.25f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(20.dp))
                .background(CrownColors.Surface1)
                .border(1.5.dp, CrownColors.BorderSubtle, RoundedCornerShape(20.dp))
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = "系統工具與硬體狀態",
                color = CrownColors.TextPrimary,
                fontSize = 22.sp,
                fontWeight = FontWeight.ExtraBold
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                MetricStatCard(
                    label = "內部儲存空間（真實可用）",
                    value = CrownSystemRepository.formatBytes(metrics.availStorageBytes),
                    sub = "總容量 ${CrownSystemRepository.formatBytes(metrics.totalStorageBytes)}・已用 ${(storageRatio * 100).toInt()}%",
                    progress = storageRatio,
                    modifier = Modifier.weight(1f)
                )
                MetricStatCard(
                    label = "系統記憶體 RAM",
                    value = CrownSystemRepository.formatBytes(metrics.availRamBytes),
                    sub = "總記憶體 ${CrownSystemRepository.formatBytes(metrics.totalRamBytes)}・已用 ${(ramRatio * 100).toInt()}%",
                    progress = ramRatio,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                MetricStatCard(
                    label = "App 快取佔用（cacheDir）",
                    value = CrownSystemRepository.formatBytes(metrics.appCacheBytes),
                    sub = "包含圖片與串流暫存，可安全一鍵清理",
                    progress = null,
                    modifier = Modifier.weight(1f)
                )
                MetricStatCard(
                    label = "網路與 IPTV 資料庫",
                    value = networkStatus.label,
                    sub = "${iptvSnapshot.playlists.size} 個清單・${iptvSnapshot.totalChannelCount} 頻道・${iptvSnapshot.favoriteKeys.size} 收藏",
                    progress = null,
                    modifier = Modifier.weight(1f)
                )
            }

            if (feedbackMessage != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0x2410B981))
                        .border(1.dp, Color(0x5534D399), RoundedCornerShape(12.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = feedbackMessage.orEmpty(),
                        color = Color(0xFFD1FAE5),
                        fontSize = 13.5.sp
                    )
                }
            }

            Spacer(Modifier.weight(1f))

            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CrownButton(
                    text = if (isCleaning) "清理中..." else "一鍵清理 App 快取",
                    primary = true,
                    enabled = !isCleaning,
                    modifier = Modifier.focusRequester(primaryButtonFocus),
                    onClick = {
                        scope.launch {
                            isCleaning = true
                            val freed = onClearCache()
                            feedbackMessage = "快取清理完成，已真實釋放 ${CrownSystemRepository.formatBytes(freed)}"
                            isCleaning = false
                        }
                    }
                )
                CrownButton(
                    text = "重新偵測",
                    onClick = {
                        onRefreshMetrics()
                        feedbackMessage = "已重新讀取系統儲存空間與記憶體狀態"
                    }
                )
                CrownButton(
                    text = "清除觀看紀錄",
                    onClick = {
                        scope.launch {
                            onClearIptvRecents()
                            feedbackMessage = "已清除 IPTV 最近觀看紀錄"
                        }
                    }
                )
            }
        }

        // RIGHT PANEL: Real Android TV System Settings & IPTV Source Shortcut
        Column(
            modifier = Modifier
                .weight(0.95f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(20.dp))
                .background(CrownColors.Surface1)
                .border(1.5.dp, CrownColors.BorderSubtle, RoundedCornerShape(20.dp))
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = "裝置與系統設定",
                color = CrownColors.TextPrimary,
                fontSize = 22.sp,
                fontWeight = FontWeight.ExtraBold
            )

            ActionTileCard(
                title = "開啟 Android 原生系統設定",
                subtitle = "直接呼叫系統 Settings（Wi-Fi、顯示、藍牙、儲存與裝置資訊）",
                buttonText = "開啟系統設定",
                primary = true,
                onClick = {
                    val ok = CrownSystemRepository.openAndroidSystemSettings(context)
                    if (!ok) {
                        Toast.makeText(context, "此裝置無法直接開啟系統設定", Toast.LENGTH_SHORT).show()
                    }
                }
            )

            ActionTileCard(
                title = "IPTV M3U 播放清單管理",
                subtitle = "管理內建「澳洲」清單，或新增其他國家的遠端 M3U 網址與本機檔案",
                buttonText = "管理 M3U 來源",
                primary = false,
                onClick = onOpenM3uManager
            )

            Spacer(Modifier.weight(1f))

            Text(
                text = "CROWN OS · Release R8 最佳化架構\n低規電視防卡頓模式已啟用（無即時毛玻璃、按需啟動 Nuvio 服務）",
                color = CrownColors.TextMuted,
                fontSize = 12.sp,
                lineHeight = 18.sp
            )
        }
    }
}

@Composable
private fun MetricStatCard(
    label: String,
    value: String,
    sub: String,
    progress: Float?,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0x0DFFFFFF))
            .border(1.dp, CrownColors.BorderSubtle, RoundedCornerShape(14.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(text = label, color = CrownColors.TextSecondary, fontSize = 12.5.sp)
        Text(
            text = value,
            color = CrownColors.TextPrimary,
            fontSize = 22.sp,
            fontWeight = FontWeight.ExtraBold
        )
        Text(text = sub, color = CrownColors.TextMuted, fontSize = 11.5.sp, maxLines = 2)
        if (progress != null) {
            Spacer(Modifier.height(2.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color(0x18FFFFFF))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress.coerceIn(0.03f, 1f))
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(999.dp))
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(CrownColors.AccentIce, CrownColors.AccentBlue)
                            )
                        )
                )
            }
        }
    }
}

@Composable
private fun ActionTileCard(
    title: String,
    subtitle: String,
    buttonText: String,
    primary: Boolean,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0x0DFFFFFF))
            .border(1.dp, CrownColors.BorderSubtle, RoundedCornerShape(14.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = title,
            color = CrownColors.TextPrimary,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = subtitle,
            color = CrownColors.TextSecondary,
            fontSize = 12.5.sp,
            lineHeight = 18.sp
        )
        CrownButton(
            text = buttonText,
            primary = primary,
            onClick = onClick
        )
    }
}
