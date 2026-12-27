package com.example.ui.screens

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Comment
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.example.data.ResolvedPlaybackMedia
import com.example.data.VideoItem
import com.example.ui.components.ChannelAvatar
import com.example.ui.components.EmptyArtworkState
import com.example.ui.components.ReportDialog
import com.example.ui.components.buildVyroMediaSource
import com.example.ui.components.formatCompactCount
import com.example.ui.components.isPlaybackAuthError
import com.example.ui.components.shareVideoIntent
import com.example.ui.theme.VyroCrimson

@Composable
fun ShortsScreen(
    shorts: List<VideoItem>,
    reactions: Map<String, String>,
    onWatchRecorded: (VideoItem) -> Unit,
    onLikeShort: (VideoItem) -> Unit,
    onOpenComments: (VideoItem) -> Unit,
    onChannelClick: (String) -> Unit,
    onReportShort: (VideoItem, String, String) -> Unit,
    onUploadShortClick: () -> Unit,
    resolvePlaybackMedia: suspend (VideoItem) -> Result<ResolvedPlaybackMedia> = { item ->
        item.playableUri?.let { Result.success(ResolvedPlaybackMedia(it)) }
            ?: Result.failure(IllegalStateException("No playable media stream attached."))
    },
) {
    if (shorts.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background), contentAlignment = Alignment.Center) {
            EmptyArtworkState(
                title = "No Shorts available yet",
                body = "Upload a vertical Short or link an HTTPS stream to launch the Shorts feed.",
                ctaLabel = "Upload Short",
                onCtaClick = onUploadShortClick,
            )
        }
        return
    }

    val pagerState = rememberPagerState(pageCount = { shorts.size })
    val context = LocalContext.current
    var reportTarget by remember { mutableStateOf<VideoItem?>(null) }

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        VerticalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize(),
        ) { page ->
            val shortItem = shorts[page]
            val isCurrentPage = pagerState.settledPage == page
            LaunchedEffect(isCurrentPage, shortItem.id) {
                if (isCurrentPage) onWatchRecorded(shortItem)
            }

            ShortVideoPage(
                video = shortItem,
                isActive = isCurrentPage,
                liked = reactions[shortItem.id] == "LIKE",
                onLike = { onLikeShort(shortItem) },
                onComments = { onOpenComments(shortItem) },
                onShare = { shareVideoIntent(context, shortItem) },
                onReport = { reportTarget = shortItem },
                onChannelClick = { onChannelClick(shortItem.ownerId) },
                resolvePlaybackMedia = resolvePlaybackMedia,
            )
        }

        // Top Shorts header + upload button
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .align(Alignment.TopCenter),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Shorts",
                style = MaterialTheme.typography.headlineMedium,
                color = Color.White,
                fontWeight = FontWeight.Bold,
            )
            IconButton(
                onClick = onUploadShortClick,
                modifier = Modifier
                    .background(Color.Black.copy(alpha = 0.45f), CircleShape)
                    .testTag("shorts_upload_button"),
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Upload Short", tint = Color.White)
            }
        }
    }

    reportTarget?.let { target ->
        ReportDialog(
            targetType = "VIDEO",
            targetId = target.id,
            onDismiss = { reportTarget = null },
            onSubmit = { reason, details ->
                onReportShort(target, reason, details)
                reportTarget = null
            },
        )
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
private fun ShortVideoPage(
    video: VideoItem,
    isActive: Boolean,
    liked: Boolean,
    onLike: () -> Unit,
    onComments: () -> Unit,
    onShare: () -> Unit,
    onReport: () -> Unit,
    onChannelClick: () -> Unit,
    resolvePlaybackMedia: suspend (VideoItem) -> Result<ResolvedPlaybackMedia>,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val uri = video.playableUri
    var resolvedMedia by remember(video.id, uri) { mutableStateOf<ResolvedPlaybackMedia?>(null) }
    var refreshNonce by remember(video.id, uri) { mutableStateOf(0) }
    var resumePositionMs by remember(video.id, uri) { mutableStateOf(0L) }

    LaunchedEffect(video.id, uri, refreshNonce) {
        if (uri.isNullOrBlank()) {
            resolvedMedia = null
            return@LaunchedEffect
        }
        resolvePlaybackMedia(video)
            .onSuccess { resolvedMedia = it }
            .onFailure { resolvedMedia = null }
    }

    val exoPlayer = remember(video.id, uri) {
        if (uri.isNullOrBlank()) null
        else ExoPlayer.Builder(context).build().apply {
            repeatMode = Player.REPEAT_MODE_ONE
        }
    }

    LaunchedEffect(exoPlayer, resolvedMedia) {
        val player = exoPlayer ?: return@LaunchedEffect
        val target = resolvedMedia ?: return@LaunchedEffect
        player.setMediaSource(buildVyroMediaSource(context, target))
        if (resumePositionMs > 0L) {
            player.seekTo(resumePositionMs)
        }
        player.prepare()
        player.playWhenReady = isActive
    }

    LaunchedEffect(exoPlayer, isActive) {
        exoPlayer?.playWhenReady = isActive
    }

    DisposableEffect(exoPlayer, refreshNonce) {
        val player = exoPlayer
        val listener = object : Player.Listener {
            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                if (player != null && isPlaybackAuthError(error) && refreshNonce < 1) {
                    resumePositionMs = player.currentPosition.coerceAtLeast(0L)
                    refreshNonce += 1
                }
            }
        }
        player?.addListener(listener)
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                player?.pause()
            } else if (event == Lifecycle.Event.ON_RESUME && isActive) {
                player?.play()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            player?.removeListener(listener)
        }
    }

    DisposableEffect(exoPlayer) {
        onDispose { exoPlayer?.release() }
    }

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        if (exoPlayer != null) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        player = exoPlayer
                        useController = false
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                    }
                },
                update = { pv -> if (pv.player !== exoPlayer) pv.player = exoPlayer },
                modifier = Modifier
                    .fillMaxSize()
                    .clickable {
                        if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                    },
            )
        } else {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Stream unavailable", color = Color.White.copy(alpha = 0.7f))
            }
        }

        // Bottom readability scrim
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(260.dp)
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f)))
                )
        )

        // Creator info
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 16.dp, end = 84.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.clickable(onClick = onChannelClick),
            ) {
                ChannelAvatar(video.channelName, video.channelAvatarUrl, size = 40.dp)
                Text(
                    text = video.channelName,
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                )
            }
            Text(
                text = video.title,
                style = MaterialTheme.typography.bodyLarge,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "${formatCompactCount(video.viewCount)} views  •  ${video.category}",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.78f),
            )
        }

        // Right action rail
        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 10.dp, bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                IconButton(onClick = onLike) {
                    Icon(
                        Icons.Rounded.ThumbUp,
                        contentDescription = "Like Short",
                        tint = if (liked) VyroCrimson else Color.White,
                        modifier = Modifier.size(28.dp),
                    )
                }
                Text(formatCompactCount(video.likeCount), style = MaterialTheme.typography.labelSmall, color = Color.White)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                IconButton(onClick = onComments) {
                    Icon(Icons.Rounded.Comment, contentDescription = "Comments", tint = Color.White, modifier = Modifier.size(28.dp))
                }
                Text(formatCompactCount(video.commentCount), style = MaterialTheme.typography.labelSmall, color = Color.White)
            }
            IconButton(onClick = onShare) {
                Icon(Icons.Rounded.Share, contentDescription = "Share Short", tint = Color.White, modifier = Modifier.size(26.dp))
            }
            IconButton(onClick = onReport) {
                Icon(Icons.Rounded.Flag, contentDescription = "Report Short", tint = Color.White, modifier = Modifier.size(24.dp))
            }
        }
    }
}
