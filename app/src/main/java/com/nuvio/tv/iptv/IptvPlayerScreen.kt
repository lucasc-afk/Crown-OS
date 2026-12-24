package com.nuvio.tv.iptv

import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.size.Size
import com.nuvio.tv.crownos.CrownButton
import com.nuvio.tv.crownos.CrownColors
import com.nuvio.tv.crownos.CrownFocusableSurface
import com.nuvio.tv.crownos.channelInitials
import kotlinx.coroutines.delay
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/**
 * Fullscreen Live TV player built directly on NuvioTV's existing Media3 (ExoPlayer) stack.
 * - D-pad Up / Down (or Channel Up / Down): instant channel zapping
 * - D-pad OK / Enter: opens quick channel switcher drawer on the left
 * - D-pad Left / Right: shows bottom OSD quick actions (Channel List, Favorite, Retry, Back)
 * - Strictly calls player.release() on exit/dispose to free hardware decoders on Android TV.
 */
@OptIn(UnstableApi::class)
@Composable
fun IptvPlayerScreen(
    channels: List<IptvChannel>,
    initialChannelId: String,
    favoriteKeys: Set<String>,
    onToggleFavorite: (IptvChannel) -> Unit,
    onChannelWatched: (IptvChannel) -> Unit,
    onExit: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    if (channels.isEmpty()) {
        LaunchedEffect(Unit) { onExit() }
        return
    }

    var currentIndex by remember(channels, initialChannelId) {
        mutableIntStateOf(channels.indexOfFirst { it.id == initialChannelId }.coerceAtLeast(0))
    }
    val currentChannel = channels[currentIndex.coerceIn(0, channels.lastIndex)]

    var isBuffering by remember { mutableStateOf(true) }
    var playbackError by remember { mutableStateOf<String?>(null) }
    var videoResolution by remember { mutableStateOf("") }
    var showOsd by remember { mutableStateOf(true) }
    var showDrawer by remember { mutableStateOf(false) }
    var isRootFocused by remember { mutableStateOf(true) }
    var osdTrigger by remember { mutableIntStateOf(0) }
    var reloadTrigger by remember { mutableIntStateOf(0) }

    val playerRootFocus = remember { FocusRequester() }
    val osdActionFocus = remember { FocusRequester() }
    val drawerItemFocus = remember { FocusRequester() }
    val drawerListState = rememberLazyListState()

    val okHttpClient = remember {
        OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    val exoPlayer = remember(context) {
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                10_000, // minBufferMs
                30_000, // maxBufferMs
                1_500,  // bufferForPlaybackMs
                3_000   // bufferForPlaybackAfterRebufferMs
            )
            .build()

        ExoPlayer.Builder(context)
            .setLoadControl(loadControl)
            .build()
            .apply {
                playWhenReady = true
                videoScalingMode = C.VIDEO_SCALING_MODE_SCALE_TO_FIT
            }
    }

    // Listen to Media3 playback state, video resolution, and errors
    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                when (playbackState) {
                    Player.STATE_BUFFERING -> {
                        isBuffering = true
                    }
                    Player.STATE_READY -> {
                        isBuffering = false
                        playbackError = null
                    }
                    Player.STATE_ENDED -> {
                        isBuffering = false
                    }
                    Player.STATE_IDLE -> {
                        // no-op
                    }
                }
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    videoResolution = "${videoSize.width}×${videoSize.height}"
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                isBuffering = false
                playbackError = "無法播放串流（${error.errorCodeName}）：可能為來源離線或地區限制（Geo-blocked）"
                showOsd = true
            }
        }
        exoPlayer.addListener(listener)

        val lifecycleObserver = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> {
                    exoPlayer.playWhenReady = false
                    exoPlayer.pause()
                }
                Lifecycle.Event.ON_START -> {
                    exoPlayer.playWhenReady = true
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(lifecycleObserver)

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(lifecycleObserver)
            exoPlayer.removeListener(listener)
            runCatching {
                exoPlayer.stop()
                exoPlayer.clearMediaItems()
                exoPlayer.release()
            }
        }
    }

    // Load channel stream with per-channel #EXTVLCOPT headers (User-Agent / Referer)
    LaunchedEffect(currentChannel.id, reloadTrigger) {
        isBuffering = true
        playbackError = null
        videoResolution = ""
        showOsd = true
        osdTrigger++
        onChannelWatched(currentChannel)

        val headers = HashMap<String, String>()
        if (currentChannel.referrer.isNotBlank()) {
            headers["Referer"] = currentChannel.referrer
        }
        val dsFactory = OkHttpDataSource.Factory(okHttpClient).apply {
            setUserAgent(currentChannel.userAgent.ifBlank { "CrownOS-IPTV/1.0 (AndroidTV)" })
            if (headers.isNotEmpty()) {
                setDefaultRequestProperties(headers)
            }
        }
        val mediaSourceFactory = DefaultMediaSourceFactory(dsFactory)
        val mediaItem = MediaItem.fromUri(currentChannel.streamUrl)
        val mediaSource = mediaSourceFactory.createMediaSource(mediaItem)

        exoPlayer.stop()
        exoPlayer.setMediaSource(mediaSource)
        exoPlayer.prepare()
        exoPlayer.playWhenReady = true
    }

    // Auto-hide OSD after 4.5s when playing cleanly and drawer is closed
    LaunchedEffect(osdTrigger, showDrawer, playbackError) {
        if (!showDrawer && playbackError == null) {
            delay(4500L)
            showOsd = false
            runCatching { playerRootFocus.requestFocus() }
        }
    }

    // Keep root focusable focused when drawer closes
    LaunchedEffect(showDrawer) {
        if (showDrawer) {
            drawerListState.scrollToItem((currentIndex - 2).coerceAtLeast(0))
            delay(40)
            runCatching { drawerItemFocus.requestFocus() }
        } else {
            delay(40)
            runCatching { playerRootFocus.requestFocus() }
        }
    }

    LaunchedEffect(Unit) {
        runCatching { playerRootFocus.requestFocus() }
    }

    BackHandler(enabled = true) {
        if (showDrawer) {
            showDrawer = false
        } else {
            onExit()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(playerRootFocus)
            .onFocusChanged { isRootFocused = it.isFocused }
            .focusable()
            .onPreviewKeyEvent { keyEvent ->
                if (keyEvent.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false

                when (keyEvent.key) {
                    Key.Back, Key.Escape -> {
                        if (showDrawer) {
                            showDrawer = false
                            true
                        } else {
                            onExit()
                            true
                        }
                    }

                    Key.DirectionUp, Key.ChannelUp -> {
                        if (!showDrawer) {
                            currentIndex = (currentIndex - 1 + channels.size) % channels.size
                            true
                        } else {
                            false
                        }
                    }

                    Key.DirectionDown, Key.ChannelDown -> {
                        if (!showDrawer) {
                            currentIndex = (currentIndex + 1) % channels.size
                            true
                        } else {
                            false
                        }
                    }

                    Key.DirectionCenter, Key.Enter -> {
                        if (!showDrawer && (!showOsd || isRootFocused)) {
                            showDrawer = true
                            showOsd = true
                            true
                        } else {
                            false
                        }
                    }

                    Key.DirectionRight -> {
                        if (showDrawer) {
                            showDrawer = false
                            true
                        } else {
                            showOsd = true
                            osdTrigger++
                            runCatching { osdActionFocus.requestFocus() }
                            false
                        }
                    }

                    Key.DirectionLeft -> {
                        if (!showDrawer) {
                            showOsd = true
                            osdTrigger++
                            runCatching { osdActionFocus.requestFocus() }
                            false
                        } else {
                            false
                        }
                    }

                    else -> false
                }
            }
    ) {
        // Video Surface (Media3 PlayerView with built-in controller disabled; we use our TV OSD)
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = false
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    keepScreenOn = true
                    isFocusable = false
                    isFocusableInTouchMode = false
                    layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    player = exoPlayer
                }
            },
            update = { view ->
                if (view.player !== exoPlayer) {
                    view.player = exoPlayer
                }
            }
        )

        // Buffering Spinner
        if (isBuffering && playbackError == null) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xC8090F1A))
                    .border(1.dp, CrownColors.BorderMedium, RoundedCornerShape(16.dp))
                    .padding(horizontal = 26.dp, vertical = 20.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(28.dp),
                        color = CrownColors.AccentIce,
                        strokeWidth = 3.dp
                    )
                    Column {
                        Text(
                            text = "連線中：${currentChannel.name}",
                            color = CrownColors.TextPrimary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "正在透過 Media3 緩衝直播串流...",
                            color = CrownColors.TextSecondary,
                            fontSize = 13.sp
                        )
                    }
                }
            }
        }

        // Error Overlay
        val errorMsg = playbackError
        if (errorMsg != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color(0xE60B111D))
                    .border(1.5.dp, Color(0x88F87171), RoundedCornerShape(18.dp))
                    .padding(horizontal = 28.dp, vertical = 22.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = currentChannel.name,
                        color = CrownColors.TextPrimary,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = errorMsg,
                        color = Color(0xFFFECACA),
                        fontSize = 14.sp
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        CrownButton(
                            text = "重新連線",
                            primary = true,
                            onClick = { reloadTrigger++ }
                        )
                        CrownButton(
                            text = "切換下一台",
                            onClick = { currentIndex = (currentIndex + 1) % channels.size }
                        )
                    }
                }
            }
        }

        // Left Quick Channel Switcher Drawer (OK / Enter)
        if (showDrawer) {
            Column(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .fillMaxHeight()
                    .width(370.dp)
                    .background(Color(0xF20A101C))
                    .border(1.dp, CrownColors.BorderMedium)
                    .padding(18.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "選台列表",
                            color = CrownColors.TextPrimary,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "共 ${channels.size} 台・方向鍵選擇・OK 切台",
                            color = CrownColors.TextSecondary,
                            fontSize = 12.sp
                        )
                    }
                    CrownButton(
                        text = "關閉",
                        onClick = { showDrawer = false },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp)
                    )
                }

                Spacer(Modifier.height(12.dp))

                LazyColumn(
                    state = drawerListState,
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    itemsIndexed(channels, key = { _, ch -> ch.id }) { idx, ch ->
                        val isPlaying = idx == currentIndex
                        val isFav = favoriteKeys.contains(ch.stableKey)
                        val rowModifier = if (isPlaying) {
                            Modifier
                                .fillMaxWidth()
                                .focusRequester(drawerItemFocus)
                        } else {
                            Modifier.fillMaxWidth()
                        }
                        CrownFocusableSurface(
                            onClick = {
                                currentIndex = idx
                                showDrawer = false
                            },
                            modifier = rowModifier,
                            shape = RoundedCornerShape(10.dp),
                            backgroundColor = if (isPlaying) Color(0x333B82F6) else Color(0x14FFFFFF),
                            focusedBackgroundColor = Color(0x3863C7FF),
                            unfocusedBorderColor = if (isPlaying) Color(0x6663C7FF) else Color.Transparent,
                            focusScale = 1.02f
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = String.format("%03d", idx + 1),
                                    color = if (isPlaying) CrownColors.AccentIce else CrownColors.TextMuted,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = ch.name,
                                        color = CrownColors.TextPrimary,
                                        fontSize = 14.sp,
                                        fontWeight = if (isPlaying) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = ch.groupName,
                                        color = CrownColors.TextMuted,
                                        fontSize = 11.sp,
                                        maxLines = 1
                                    )
                                }
                                if (isFav) {
                                    Text(text = "★", color = CrownColors.Warning, fontSize = 14.sp)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Bottom Live OSD Banner
        if (showOsd) {
            val isFav = favoriteKeys.contains(currentChannel.stableKey)
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color(0xCC060A11), Color(0xF005080F))
                        )
                    )
                    .padding(horizontal = 40.dp, vertical = 26.dp),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 68.dp, height = 50.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0x1FFFFFFF))
                            .border(1.dp, CrownColors.BorderMedium, RoundedCornerShape(10.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (currentChannel.logoUrl.isNotBlank()) {
                            AsyncImage(
                                model = ImageRequest.Builder(context)
                                    .data(currentChannel.logoUrl)
                                    .size(Size(136, 100))
                                    .crossfade(false)
                                    .build(),
                                contentDescription = currentChannel.name,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(4.dp)
                            )
                        } else {
                            Text(
                                text = channelInitials(currentChannel.name),
                                color = CrownColors.TextPrimary,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = currentChannel.name,
                            color = CrownColors.TextPrimary,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "#${String.format("%03d", currentIndex + 1)}",
                                color = CrownColors.AccentIce,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(text = "·", color = CrownColors.TextMuted, fontSize = 13.sp)
                            Text(
                                text = currentChannel.groupName,
                                color = CrownColors.TextSecondary,
                                fontSize = 13.sp
                            )
                            if (videoResolution.isNotBlank()) {
                                Text(text = "·", color = CrownColors.TextMuted, fontSize = 13.sp)
                                Text(
                                    text = videoResolution,
                                    color = CrownColors.Success,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Text(text = "·", color = CrownColors.TextMuted, fontSize = 13.sp)
                            Text(
                                text = "↑↓ 換台 · OK 選台 · 返回離開",
                                color = CrownColors.TextMuted,
                                fontSize = 12.sp
                            )
                        }
                    }
                }

                Spacer(Modifier.width(16.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CrownButton(
                        text = "選台列表",
                        primary = true,
                        modifier = Modifier.focusRequester(osdActionFocus),
                        onClick = { showDrawer = true }
                    )
                    CrownButton(
                        text = if (isFav) "★ 已收藏" else "☆ 收藏",
                        onClick = {
                            onToggleFavorite(currentChannel)
                            osdTrigger++
                        }
                    )
                    CrownButton(
                        text = "重載",
                        onClick = { reloadTrigger++ }
                    )
                    CrownButton(
                        text = "返回",
                        onClick = onExit
                    )
                }
            }
        }
    }
}
