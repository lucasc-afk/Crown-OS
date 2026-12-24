package com.nuvio.tv.iptv

import android.net.Uri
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
 * TV-optimized IPTV browse screen:
 * - Left pane: 頻道分類 (全部頻道, 我的最愛, 最近觀看, 澳洲, plus user-added groups)
 * - Right pane: Keyword search bar + "+ M3U 來源管理" + high-FPS LazyColumn channel list with Coil size-capped logos
 * - Full in-tree M3U Source Manager overlay supporting remote URLs, local SAF files, refresh, and delete.
 */
@Composable
fun IptvBrowseScreen(
    snapshot: IptvSnapshot,
    repository: IptvRepository,
    initialGroupKey: String = IptvGroups.BUILTIN_AU_GROUP,
    openM3uManagerInitially: Boolean = false,
    focusSearchInitially: Boolean = false,
    onPlayChannel: (channels: List<IptvChannel>, selected: IptvChannel) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedGroupKey by remember(initialGroupKey) {
        mutableStateOf(
            if (snapshot.groups.any { it.key == initialGroupKey }) initialGroupKey else IptvGroups.ALL
        )
    }
    var searchQuery by remember { mutableStateOf("") }
    var channels by remember { mutableStateOf<List<IptvChannel>>(emptyList()) }
    var isQuerying by remember { mutableStateOf(false) }
    var showM3uManager by remember(openM3uManagerInitially) { mutableStateOf(openM3uManagerInitially) }

    val searchFocusRequester = remember { FocusRequester() }
    val firstGroupFocusRequester = remember { FocusRequester() }

    // Ensure selectedGroupKey falls back cleanly if a group was deleted, or lands on "澳洲" once seeded
    LaunchedEffect(snapshot.groups) {
        if (snapshot.groups.none { it.key == selectedGroupKey }) {
            selectedGroupKey = if (snapshot.groups.any { it.key == IptvGroups.BUILTIN_AU_GROUP }) {
                IptvGroups.BUILTIN_AU_GROUP
            } else {
                IptvGroups.ALL
            }
        }
    }

    // Re-query SQLite on Dispatchers.IO whenever group, search, or snapshot changes
    LaunchedEffect(selectedGroupKey, searchQuery, snapshot.totalChannelCount, snapshot.favoriteKeys, snapshot.playlists) {
        isQuerying = true
        channels = repository.queryChannels(selectedGroupKey, searchQuery)
        isQuerying = false
    }

    LaunchedEffect(focusSearchInitially) {
        if (focusSearchInitially) {
            runCatching { searchFocusRequester.requestFocus() }
        } else if (!openM3uManagerInitially) {
            runCatching { firstGroupFocusRequester.requestFocus() }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Toolbar Row: Search + M3U Source Manager
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TvTextFieldBox(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = "搜尋頻道名稱或分類...",
                        modifier = Modifier
                            .width(360.dp)
                            .focusRequester(searchFocusRequester)
                    )
                    if (searchQuery.isNotBlank()) {
                        CrownButton(
                            text = "清除",
                            onClick = { searchQuery = "" },
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                        )
                    }
                }

                CrownButton(
                    text = "+ M3U 來源管理",
                    primary = true,
                    onClick = { showM3uManager = true }
                )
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
                        .width(245.dp)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(16.dp))
                        .background(CrownColors.Surface1)
                        .border(1.dp, CrownColors.BorderSubtle, RoundedCornerShape(16.dp))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 13.dp),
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
                                        .padding(horizontal = 12.dp, vertical = 11.dp),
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
                    val headingLabel = snapshot.groups.firstOrNull { it.key == selectedGroupKey }?.label ?: "頻道列表"
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 13.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = headingLabel,
                            color = CrownColors.TextPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${channels.size} 個頻道・按 OK 立即全螢幕播放",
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
                                        text = if (snapshot.totalChannelCount == 0) "目前沒有直播清單" else "此分類或搜尋無符合頻道",
                                        color = CrownColors.TextPrimary,
                                        fontSize = 17.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = if (snapshot.totalChannelCount == 0) {
                                            "請點擊「+ M3U 來源管理」新增遠端 M3U 網址或匯入本機檔案。"
                                        } else {
                                            "請切換左側分類（例如「澳洲」或「全部頻道」）或清除搜尋關鍵字。"
                                        },
                                        color = CrownColors.TextSecondary,
                                        fontSize = 13.sp
                                    )
                                    CrownButton(
                                        text = "+ M3U 來源管理",
                                        primary = true,
                                        onClick = { showM3uManager = true }
                                    )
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
                                            onClick = { onPlayChannel(channels, channel) },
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
                                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                                            ) {
                                                Text(
                                                    text = String.format("%03d", idx + 1),
                                                    color = CrownColors.TextMuted,
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.width(34.dp)
                                                )

                                                // Channel logo (size-capped Coil decode for low-RAM TVs)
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
                                            }
                                        }

                                        // Separate D-pad focusable Favorite toggle button
                                        CrownFocusableSurface(
                                            onClick = {
                                                scope.launch { repository.toggleFavorite(channel.stableKey) }
                                            },
                                            modifier = Modifier.size(width = 56.dp, height = 56.dp),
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

        // Full-Screen In-Tree M3U Source Manager Modal (100% D-pad safe)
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
            // Header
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
                        text = "輸入遠端 M3U 網址或從本機／隨身碟匯入 .m3u 檔案，自動背景解析存入 SQLite 快取。",
                        color = CrownColors.TextSecondary,
                        fontSize = 13.sp
                    )
                }
                CrownButton(
                    text = "關閉",
                    modifier = Modifier.focusRequester(closeFocusRequester),
                    onClick = onDismiss
                )
            }

            // Form Inputs
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TvTextFieldBox(
                    value = nameInput,
                    onValueChange = { nameInput = it },
                    placeholder = "清單名稱（選填，如：日本直播）",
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

            // Status Feedback Banner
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

            // Saved Playlists Header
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
                        text = "重新載入內建澳洲清單",
                        enabled = !isBusy,
                        onClick = {
                            scope.launch {
                                isBusy = true
                                repository.reimportBuiltInAu()
                                    .onSuccess { cnt ->
                                        isError = false
                                        statusMessage = "已重新載入內建「澳洲」清單（共 $cnt 個頻道）"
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

            // Playlist Rows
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
