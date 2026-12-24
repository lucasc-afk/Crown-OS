package com.nuvio.tv.iptv

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.size.Size
import com.nuvio.tv.crownos.CrownButton
import com.nuvio.tv.crownos.CrownColors
import com.nuvio.tv.crownos.CrownFocusableSurface
import com.nuvio.tv.crownos.channelInitials
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * TV-optimized IPTV browse screen with:
 * - Left pane: 頻道分類 (全部頻道, 我的最愛, 最近觀看, 中國大陸, 台灣, 澳洲, 紐西蘭, 美國, 英國, 加拿大, 日本, 韓國, 以色列, 體育／網球...)
 * - Top toolbar: Keyword search + "偵測有效頻道" (7 concurrent, 7s timeout + smart dedup) + "只顯示有效" toggle + "刪除失效" + "+ M3U 來源管理"
 * - Live probe progress bar showing real-time valid / invalid / dedup counts
 * - Channel rows with health status & latency badges
 */
@Composable
fun IptvBrowseScreen(
    snapshot: IptvSnapshot,
    repository: IptvRepository,
    initialGroupKey: String = IptvGroups.ALL,
    openM3uManagerInitially: Boolean = false,
    focusSearchInitially: Boolean = false,
    onPlayChannel: (channels: List<IptvChannel>, selected: IptvChannel, selectedGroupKey: String, onlyValid: Boolean) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val probeProgress by repository.probeProgress.collectAsState()

    var selectedGroupKey by remember(initialGroupKey) {
        mutableStateOf(
            if (snapshot.groups.any { it.key == initialGroupKey }) initialGroupKey else IptvGroups.ALL
        )
    }
    var searchQuery by remember { mutableStateOf("") }
    var onlyValidEnabled by remember { mutableStateOf(false) }
    var channels by remember { mutableStateOf<List<IptvChannel>>(emptyList()) }
    var isQuerying by remember { mutableStateOf(false) }
    var showM3uManager by remember(openM3uManagerInitially) { mutableStateOf(openM3uManagerInitially) }

    val searchFocusRequester = remember { FocusRequester() }
    val firstGroupFocusRequester = remember { FocusRequester() }

    LaunchedEffect(snapshot.groups) {
        if (snapshot.groups.none { it.key == selectedGroupKey }) {
            selectedGroupKey = IptvGroups.ALL
        }
    }

    LaunchedEffect(
        selectedGroupKey,
        searchQuery,
        onlyValidEnabled,
        snapshot.totalChannelCount,
        snapshot.validChannelCount,
        snapshot.invalidChannelCount,
        snapshot.favoriteKeys,
        snapshot.playlists
    ) {
        isQuerying = true
        channels = repository.queryChannels(selectedGroupKey, searchQuery, onlyValid = onlyValidEnabled)
        isQuerying = false
    }

    LaunchedEffect(focusSearchInitially) {
        if (focusSearchInitially) {
            runCatching { searchFocusRequester.requestFocus() }
        } else if (!openM3uManagerInitially) {
            runCatching { firstGroupFocusRequester.requestFocus() }
        }
    }

    val selectedGroupLabel = snapshot.groups.firstOrNull { it.key == selectedGroupKey }?.label ?: "全部頻道"

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Toolbar Row: Search + Probe + Valid-Only Toggle + Delete Invalid + M3U Source Manager
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TvTextFieldBox(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = "搜尋頻道名稱或分類...",
                        modifier = Modifier
                            .width(240.dp)
                            .focusRequester(searchFocusRequester)
                    )
                    if (searchQuery.isNotBlank()) {
                        CrownButton(
                            text = "清除",
                            onClick = { searchQuery = "" },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                        )
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CrownButton(
                        text = if (probeProgress.isRunning) "停止偵測" else "偵測有效頻道",
                        primary = !probeProgress.isRunning,
                        danger = probeProgress.isRunning,
                        onClick = {
                            if (probeProgress.isRunning) {
                                repository.stopChannelProbe()
                            } else {
                                repository.startChannelProbe(selectedGroupKey, selectedGroupLabel)
                            }
                        },
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                    )

                    CrownFocusableSurface(
                        onClick = { onlyValidEnabled = !onlyValidEnabled },
                        shape = RoundedCornerShape(12.dp),
                        backgroundColor = if (onlyValidEnabled) Color(0x3334D399) else CrownColors.Surface2,
                        focusedBackgroundColor = Color(0x3863C7FF),
                        unfocusedBorderColor = if (onlyValidEnabled) Color(0x8834D399) else CrownColors.BorderMedium,
                        focusScale = 1.05f,
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (onlyValidEnabled) "✓ 只顯示有效" else "只顯示有效",
                            color = if (onlyValidEnabled) Color(0xFFA7F3D0) else CrownColors.TextPrimary,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                        )
                    }

                    if (snapshot.invalidChannelCount > 0 || snapshot.duplicateHiddenCount > 0) {
                        CrownButton(
                            text = "刪除失效 (${snapshot.invalidChannelCount})",
                            danger = true,
                            enabled = !probeProgress.isRunning,
                            onClick = {
                                scope.launch {
                                    val removed = repository.deleteInvalidChannels()
                                    Toast.makeText(
                                        context,
                                        "已清除 $removed 條失效／重複頻道",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 13.dp, vertical = 10.dp)
                        )
                    }

                    CrownButton(
                        text = "+ M3U 管理",
                        onClick = { showM3uManager = true },
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                    )
                }
            }

            // Live Probe Progress Bar (visible while running or right after completion)
            if (probeProgress.total > 0 && (probeProgress.isRunning || probeProgress.checked == probeProgress.total)) {
                val pct = (probeProgress.checked.toFloat() / probeProgress.total.coerceAtLeast(1).toFloat())
                    .coerceIn(0f, 1f)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0x1E1E3A5F))
                        .border(1.dp, Color(0x4463C7FF), RoundedCornerShape(12.dp))
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val stateTitle = if (probeProgress.isRunning) {
                            "正在偵測「${probeProgress.scopeLabel}」有效頻道（7 並發 · 7 秒逾時）"
                        } else {
                            "「${probeProgress.scopeLabel}」偵測與智慧去重完成"
                        }
                        Text(
                            text = stateTitle,
                            color = CrownColors.TextPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${probeProgress.checked}/${probeProgress.total} (${(pct * 100).toInt()}%) · 有效 ${probeProgress.validCount} · 失效 ${probeProgress.invalidCount} · 去重隱藏 ${probeProgress.duplicateHiddenCount}",
                            color = CrownColors.AccentIce,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color(0x22FFFFFF))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(pct.coerceAtLeast(0.02f))
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(999.dp))
                                .background(
                                    Brush.horizontalGradient(
                                        colors = listOf(CrownColors.AccentIce, CrownColors.Success)
                                    )
                                )
                        )
                    }
                }
            }

            // Two-Pane Workspace: Groups (Left) + Channels (Right)
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                // LEFT: 頻道分類
                Column(
                    modifier = Modifier
                        .width(235.dp)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(16.dp))
                        .background(CrownColors.Surface1)
                        .border(1.dp, CrownColors.BorderSubtle, RoundedCornerShape(16.dp))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "頻道分類",
                            color = CrownColors.TextSecondary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${snapshot.groups.size} 項",
                            color = CrownColors.TextMuted,
                            fontSize = 12.sp
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(CrownColors.BorderSubtle)
                    )

                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentPadding = PaddingValues(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        itemsIndexed(snapshot.groups, key = { _, g -> g.key }) { index, group ->
                            val isSelected = group.key == selectedGroupKey
                            val itemMod = if (index == 0) {
                                Modifier
                                    .fillMaxWidth()
                                    .focusRequester(firstGroupFocusRequester)
                            } else {
                                Modifier.fillMaxWidth()
                            }
                            CrownFocusableSurface(
                                onClick = { selectedGroupKey = group.key },
                                modifier = itemMod,
                                shape = RoundedCornerShape(10.dp),
                                backgroundColor = if (isSelected) CrownColors.AccentSoftBg else Color.Transparent,
                                focusedBackgroundColor = Color(0x3363C7FF),
                                unfocusedBorderColor = if (isSelected) Color(0x5563C7FF) else Color.Transparent,
                                focusScale = 1.03f
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    val prefix = when (group.key) {
                                        IptvGroups.FAVORITES -> "★ "
                                        IptvGroups.RECENT -> "⏱ "
                                        else -> ""
                                    }
                                    Text(
                                        text = "$prefix${group.label}",
                                        color = if (isSelected) CrownColors.TextPrimary else CrownColors.TextSecondary,
                                        fontSize = 14.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(Color(0x18FFFFFF))
                                            .padding(horizontal = 8.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = group.count.toString(),
                                            color = if (isSelected) CrownColors.AccentIce else CrownColors.TextMuted,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // RIGHT: 頻道列表
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(16.dp))
                        .background(CrownColors.Surface1)
                        .border(1.dp, CrownColors.BorderSubtle, RoundedCornerShape(16.dp))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = selectedGroupLabel + if (onlyValidEnabled) "（僅有效頻道）" else "",
                            color = CrownColors.TextPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${channels.size} 台 · 有效 ${snapshot.validChannelCount} · 失效 ${snapshot.invalidChannelCount}",
                            color = CrownColors.TextSecondary,
                            fontSize = 12.5.sp
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(CrownColors.BorderSubtle)
                    )

                    when {
                        snapshot.isLoading || isQuerying -> {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(color = CrownColors.AccentIce)
                            }
                        }

                        channels.isEmpty() -> {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Text(
                                        text = when {
                                            snapshot.totalChannelCount == 0 -> "目前沒有直播清單"
                                            onlyValidEnabled && snapshot.validChannelCount == 0 -> "尚未偵測到有效頻道"
                                            else -> "此分類或搜尋無符合頻道"
                                        },
                                        color = CrownColors.TextPrimary,
                                        fontSize = 17.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = when {
                                            snapshot.totalChannelCount == 0 -> "請點擊「+ M3U 管理」同步雲端純 IPv4 總表或新增自訂 M3U。"
                                            onlyValidEnabled && snapshot.validChannelCount == 0 -> "請先點擊上方「偵測有效頻道」，或先關閉「只顯示有效」開關。"
                                            else -> "請切換左側分類或清除搜尋關鍵字。"
                                        },
                                        color = CrownColors.TextSecondary,
                                        fontSize = 13.sp
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        if (onlyValidEnabled) {
                                            CrownButton(
                                                text = "顯示全部頻道",
                                                onClick = { onlyValidEnabled = false }
                                            )
                                        }
                                        CrownButton(
                                            text = "+ M3U 管理",
                                            primary = true,
                                            onClick = { showM3uManager = true }
                                        )
                                    }
                                }
                            }
                        }

                        else -> {
                            LazyColumn(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth(),
                                contentPadding = PaddingValues(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                itemsIndexed(channels, key = { _, ch -> ch.id }) { idx, channel ->
                                    val isFav = snapshot.favoriteKeys.contains(channel.stableKey)
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        CrownFocusableSurface(
                                            onClick = {
                                                onPlayChannel(channels, channel, selectedGroupKey, onlyValidEnabled)
                                            },
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(12.dp),
                                            backgroundColor = Color(0x0DFFFFFF),
                                            focusedBackgroundColor = Color(0x2E63C7FF),
                                            unfocusedBorderColor = CrownColors.BorderSubtle,
                                            focusScale = 1.018f
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                                            ) {
                                                Text(
                                                    text = String.format("%03d", idx + 1),
                                                    color = CrownColors.TextMuted,
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.width(34.dp)
                                                )

                                                Box(
                                                    modifier = Modifier
                                                        .size(width = 48.dp, height = 36.dp)
                                                        .clip(RoundedCornerShape(8.dp))
                                                        .background(Color(0x16FFFFFF)),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    if (channel.logoUrl.isNotBlank()) {
                                                        AsyncImage(
                                                            model = ImageRequest.Builder(context)
                                                                .data(channel.logoUrl)
                                                                .size(Size(96, 72))
                                                                .crossfade(false)
                                                                .build(),
                                                            contentDescription = channel.name,
                                                            contentScale = ContentScale.Fit,
                                                            modifier = Modifier
                                                                .fillMaxSize()
                                                                .padding(3.dp)
                                                        )
                                                    } else {
                                                        Text(
                                                            text = channelInitials(channel.name),
                                                            color = CrownColors.AccentIce,
                                                            fontSize = 11.sp,
                                                            fontWeight = FontWeight.ExtraBold
                                                        )
                                                    }
                                                }

                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = channel.name,
                                                        color = CrownColors.TextPrimary,
                                                        fontSize = 15.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Text(
                                                        text = channel.groupName,
                                                        color = CrownColors.TextMuted,
                                                        fontSize = 12.sp,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }

                                                // Health Status Badge
                                                when (channel.healthStatus) {
                                                    ChannelHealth.VALID -> {
                                                        val latTxt = if (channel.latencyMs > 0L) "✓ ${channel.latencyMs}ms" else "✓ 有效"
                                                        Box(
                                                            modifier = Modifier
                                                                .clip(RoundedCornerShape(6.dp))
                                                                .background(Color(0x2634D399))
                                                                .padding(horizontal = 8.dp, vertical = 3.dp)
                                                        ) {
                                                            Text(
                                                                text = latTxt,
                                                                color = CrownColors.Success,
                                                                fontSize = 11.sp,
                                                                fontWeight = FontWeight.Bold
                                                            )
                                                        }
                                                    }

                                                    ChannelHealth.INVALID -> {
                                                        val reason = when (channel.httpCode) {
                                                            403, 451 -> "地區限制"
                                                            404 -> "404 失效"
                                                            in 500..599 -> "${channel.httpCode} 錯誤"
                                                            else -> "逾時/失效"
                                                        }
                                                        Box(
                                                            modifier = Modifier
                                                                .clip(RoundedCornerShape(6.dp))
                                                                .background(Color(0x28F87171))
                                                                .padding(horizontal = 8.dp, vertical = 3.dp)
                                                        ) {
                                                            Text(
                                                                text = "✕ $reason",
                                                                color = CrownColors.Danger,
                                                                fontSize = 11.sp,
                                                                fontWeight = FontWeight.Bold
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }

                                        CrownFocusableSurface(
                                            onClick = {
                                                scope.launch { repository.toggleFavorite(channel.stableKey) }
                                            },
                                            modifier = Modifier.size(width = 54.dp, height = 54.dp),
                                            shape = RoundedCornerShape(12.dp),
                                            backgroundColor = if (isFav) Color(0x28FBBF24) else Color(0x0DFFFFFF),
                                            focusedBackgroundColor = Color(0x3863C7FF),
                                            unfocusedBorderColor = if (isFav) Color(0x55FBBF24) else CrownColors.BorderSubtle,
                                            focusScale = 1.06f,
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = if (isFav) "★" else "☆",
                                                color = if (isFav) CrownColors.Warning else CrownColors.TextSecondary,
                                                fontSize = 20.sp
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (showM3uManager) {
            M3uSourceManagerOverlay(
                playlists = snapshot.playlists,
                repository = repository,
                onDismiss = { showM3uManager = false }
            )
        }
    }
}

@Composable
fun M3uSourceManagerOverlay(
    playlists: List<IptvPlaylist>,
    repository: IptvRepository,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var nameInput by remember { mutableStateOf("") }
    var urlInput by remember { mutableStateOf("") }
    var groupInput by remember { mutableStateOf("") }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }
    var isBusy by remember { mutableStateOf(false) }

    val closeFocusRequester = remember { FocusRequester() }
    val dateFormatter = remember { SimpleDateFormat("MM/dd HH:mm", Locale.getDefault()) }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                isBusy = true
                isError = false
                statusMessage = "正在解析本機 M3U 檔案..."
                repository.importFromLocalUri(nameInput, uri, groupInput.takeIf { it.isNotBlank() })
                    .onSuccess { pl ->
                        nameInput = ""
                        groupInput = ""
                        statusMessage = "匯入成功：「${pl.name}」共 ${pl.channelCount} 個頻道"
                    }
                    .onFailure { err ->
                        isError = true
                        statusMessage = err.message ?: "本機檔案匯入失敗"
                    }
                isBusy = false
            }
        }
    }

    LaunchedEffect(Unit) {
        runCatching { closeFocusRequester.requestFocus() }
    }

    BackHandler(enabled = true) {
        onDismiss()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xDC04070D))
            .padding(horizontal = 42.dp, vertical = 24.dp),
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
                        text = "M3U 直播來源管理",
                        color = CrownColors.TextPrimary,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "預設同步 CROWN OS 雲端純 IPv4 總表，也可新增遠端 M3U 網址或匯入本機檔案。",
                        color = CrownColors.TextSecondary,
                        fontSize = 13.sp
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CrownButton(
                        text = if (isBusy) "同步中..." else "同步雲端純 IPv4 總表",
                        primary = true,
                        enabled = !isBusy,
                        onClick = {
                            scope.launch {
                                isBusy = true
                                isError = false
                                statusMessage = "正在同步 GitHub 雲端純 IPv4 總表..."
                                repository.syncDefaultCloudPlaylist()
                                    .onSuccess { cnt ->
                                        statusMessage = "雲端純 IPv4 總表同步完成！共載入 $cnt 個頻道"
                                    }
                                    .onFailure { err ->
                                        isError = true
                                        statusMessage = err.message ?: "同步失敗"
                                    }
                                isBusy = false
                            }
                        }
                    )
                    CrownButton(
                        text = "關閉",
                        modifier = Modifier.focusRequester(closeFocusRequester),
                        onClick = onDismiss
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TvTextFieldBox(
                    value = nameInput,
                    onValueChange = { nameInput = it },
                    placeholder = "清單名稱（選填，如：自訂清單）",
                    modifier = Modifier.weight(1f)
                )
                TvTextFieldBox(
                    value = groupInput,
                    onValueChange = { groupInput = it },
                    placeholder = "歸類資料夾（選填，留空依原分類）",
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TvTextFieldBox(
                    value = urlInput,
                    onValueChange = { urlInput = it },
                    placeholder = "https://example.com/playlist.m3u",
                    modifier = Modifier.weight(1f)
                )
                CrownButton(
                    text = if (isBusy) "處理中..." else "下載網址匯入",
                    primary = true,
                    enabled = !isBusy,
                    onClick = {
                        scope.launch {
                            isBusy = true
                            isError = false
                            statusMessage = "正在下載並串流解析 M3U..."
                            repository.importFromUrl(nameInput, urlInput, groupInput.takeIf { it.isNotBlank() })
                                .onSuccess { pl ->
                                    nameInput = ""
                                    urlInput = ""
                                    groupInput = ""
                                    statusMessage = "匯入成功：「${pl.name}」共 ${pl.channelCount} 個頻道"
                                }
                                .onFailure { err ->
                                    isError = true
                                    statusMessage = err.message ?: "匯入失敗"
                                }
                            isBusy = false
                        }
                    }
                )
                CrownButton(
                    text = "選取本機檔案",
                    enabled = !isBusy,
                    onClick = {
                        runCatching {
                            filePickerLauncher.launch(arrayOf("*/*"))
                        }.onFailure {
                            isError = true
                            statusMessage = "此裝置未安裝系統檔案選擇器，請改用遠端 M3U 網址匯入。"
                        }
                    }
                )
            }

            if (statusMessage != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isError) CrownColors.DangerBg else Color(0x263B82F6))
                        .border(
                            1.dp,
                            if (isError) Color(0x66F87171) else Color(0x6663C7FF),
                            RoundedCornerShape(10.dp)
                        )
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = statusMessage.orEmpty(),
                        color = if (isError) Color(0xFFFEE2E2) else Color(0xFFDBEAFE),
                        fontSize = 13.sp
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "已匯入的播放清單（${playlists.size}）",
                    color = CrownColors.TextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
                if (playlists.none { it.id == IptvGroups.BUILTIN_AU_PLAYLIST_ID }) {
                    CrownButton(
                        text = "載入內建離線澳洲備援",
                        enabled = !isBusy,
                        onClick = {
                            scope.launch {
                                isBusy = true
                                repository.reimportBuiltInAu()
                                    .onSuccess { cnt ->
                                        isError = false
                                        statusMessage = "已載入內建離線「澳洲」備援（共 $cnt 個頻道）"
                                    }
                                    .onFailure { err ->
                                        isError = true
                                        statusMessage = err.message ?: "載入失敗"
                                    }
                                isBusy = false
                            }
                        },
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                    )
                }
            }

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(playlists, key = { it.id }) { pl ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0x0DFFFFFF))
                            .border(1.dp, CrownColors.BorderSubtle, RoundedCornerShape(12.dp))
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = pl.name,
                                color = CrownColors.TextPrimary,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val groupNote = pl.forcedGroup?.let { " · 歸類：$it" }.orEmpty()
                            Text(
                                text = "${pl.channelCount} 個頻道$groupNote · ${pl.sourceUri} · 更新 ${dateFormatter.format(Date(pl.updatedAt))}",
                                color = CrownColors.TextSecondary,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (pl.sourceType == "url" || pl.sourceType == "asset") {
                            CrownButton(
                                text = "重新整理",
                                enabled = !isBusy,
                                onClick = {
                                    scope.launch {
                                        isBusy = true
                                        isError = false
                                        statusMessage = "正在重新整理「${pl.name}」..."
                                        repository.refreshPlaylist(pl)
                                            .onSuccess { cnt ->
                                                statusMessage = "「${pl.name}」更新完成（$cnt 個頻道）"
                                            }
                                            .onFailure { err ->
                                                isError = true
                                                statusMessage = err.message ?: "更新失敗"
                                            }
                                        isBusy = false
                                    }
                                },
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                            )
                        }
                        CrownButton(
                            text = "刪除",
                            danger = true,
                            enabled = !isBusy,
                            onClick = {
                                scope.launch {
                                    repository.deletePlaylist(pl.id)
                                    isError = false
                                    statusMessage = "已刪除清單「${pl.name}」"
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun TvTextFieldBox(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier
) {
    val textFieldFocus = remember { FocusRequester() }
    CrownFocusableSurface(
        onClick = { runCatching { textFieldFocus.requestFocus() } },
        modifier = modifier.height(44.dp),
        shape = RoundedCornerShape(11.dp),
        backgroundColor = CrownColors.SurfaceDark,
        focusedBackgroundColor = Color(0xFF101929),
        unfocusedBorderColor = CrownColors.BorderMedium,
        focusScale = 1.02f,
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            if (value.isEmpty()) {
                Text(
                    text = placeholder,
                    color = CrownColors.TextMuted,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = TextStyle(
                    color = CrownColors.TextPrimary,
                    fontSize = 14.sp
                ),
                cursorBrush = SolidColor(CrownColors.AccentIce),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(textFieldFocus)
            )
        }
    }
}
