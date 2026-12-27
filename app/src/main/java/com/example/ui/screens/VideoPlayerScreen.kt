package com.example.ui.screens

import android.content.pm.ActivityInfo
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.BookmarkAdded
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.ThumbDown
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material.icons.rounded.WatchLater
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.example.auth.findActivity
import com.example.data.Channel
import com.example.data.Playlist
import com.example.data.ResolvedPlaybackMedia
import com.example.data.VideoComment
import com.example.data.VideoItem
import com.example.ui.components.ChannelAvatar
import com.example.ui.components.ReportDialog
import com.example.ui.components.VerifiedBadge
import com.example.ui.components.VideoFeedCard
import com.example.ui.components.buildVyroMediaSource
import com.example.ui.components.formatCompactCount
import com.example.ui.components.formatRelativeTime
import com.example.ui.components.isPlaybackAuthError
import com.example.ui.components.shareVideoIntent
import com.example.ui.theme.VyroCrimson
import com.example.ui.theme.VyroPurple

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun VideoPlayerScreen(
    video: VideoItem,
    channel: Channel?,
    relatedVideos: List<VideoItem>,
    comments: List<VideoComment>,
    currentUserId: String,
    currentReaction: String?,
    subscribed: Boolean,
    savedWatchLater: Boolean,
    playlists: List<Playlist>,
    onBack: () -> Unit,
    onWatchRecorded: () -> Unit,
    onToggleReaction: (String) -> Unit,
    onToggleSubscribe: (Channel) -> Unit,
    onToggleWatchLater: () -> Unit,
    onCreatePlaylist: (String, String) -> Unit,
    onAddToPlaylist: (String) -> Unit,
    onAddComment: (text: String, parentId: String?) -> Unit,
    onDeleteComment: (String) -> Unit,
    onReport: (reason: String, details: String) -> Unit,
    onBlockCreator: (String, String) -> Unit,
    onChannelClick: (String) -> Unit,
    onRelatedVideoClick: (VideoItem) -> Unit,
    resolvePlaybackMedia: suspend (VideoItem) -> Result<ResolvedPlaybackMedia> = { item ->
        item.playableUri?.let { Result.success(ResolvedPlaybackMedia(it)) }
            ?: Result.failure(IllegalStateException("No playable media stream attached."))
    },
) {
    val context = LocalContext.current
    val view = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var isFullscreen by remember { mutableStateOf(false) }
    var playbackSpeed by remember { mutableFloatStateOf(1.0f) }
    var showSpeedMenu by remember { mutableStateOf(false) }
    var showQualityMenu by remember { mutableStateOf(false) }
    var captionsEnabled by remember { mutableStateOf(false) }
    var currentTracks by remember { mutableStateOf(Tracks.EMPTY) }
    var selectedQualityLabel by remember { mutableStateOf("Auto") }
    var playerError by remember { mutableStateOf<String?>(null) }

    var showPlaylistDialog by remember { mutableStateOf(false) }
    var showReportDialog by remember { mutableStateOf(false) }
    var showBlockDialog by remember { mutableStateOf(false) }
    var newCommentText by remember { mutableStateOf("") }
    var replyTarget by remember { mutableStateOf<VideoComment?>(null) }

    LaunchedEffect(video.id) { onWatchRecorded() }

    val mediaUri = video.playableUri
    var resolvedMedia by remember(video.id, mediaUri) { mutableStateOf<ResolvedPlaybackMedia?>(null) }
    var refreshNonce by remember(video.id, mediaUri) { mutableStateOf(0) }
    var resumePositionMs by remember(video.id, mediaUri) { mutableStateOf(0L) }

    LaunchedEffect(video.id, mediaUri, refreshNonce) {
        if (mediaUri.isNullOrBlank()) {
            resolvedMedia = null
            return@LaunchedEffect
        }
        playerError = null
        resolvePlaybackMedia(video)
            .onSuccess { resolvedMedia = it }
            .onFailure { err ->
                resolvedMedia = null
                playerError = err.localizedMessage ?: "Unable to authorize media playback."
            }
    }

    val exoPlayer = remember(video.id, mediaUri) {
        ExoPlayer.Builder(context).build()
    }

    LaunchedEffect(exoPlayer, resolvedMedia) {
        val target = resolvedMedia ?: return@LaunchedEffect
        try {
            val source = buildVyroMediaSource(context, target)
            exoPlayer.setMediaSource(source)
            if (resumePositionMs > 0L) {
                exoPlayer.seekTo(resumePositionMs)
            }
            exoPlayer.prepare()
            exoPlayer.playWhenReady = true
        } catch (e: Exception) {
            playerError = e.localizedMessage ?: "Unable to open media stream."
        }
    }

    DisposableEffect(exoPlayer, refreshNonce) {
        val listener = object : Player.Listener {
            override fun onTracksChanged(tracks: Tracks) {
                currentTracks = tracks
            }
            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                if (isPlaybackAuthError(error) && refreshNonce < 1) {
                    resumePositionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                    refreshNonce += 1
                } else {
                    playerError = error.localizedMessage ?: "Playback failed. Check stream URL or network."
                }
            }
        }
        exoPlayer.addListener(listener)
        val lifecycleObserver = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                exoPlayer.pause()
            }
        }
        lifecycleOwner.lifecycle.addObserver(lifecycleObserver)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(lifecycleObserver)
            exoPlayer.removeListener(listener)
        }
    }

    DisposableEffect(exoPlayer) {
        onDispose { exoPlayer.release() }
    }

    // Handle fullscreen orientation & system bars
    DisposableEffect(isFullscreen) {
        val activity = context.findActivity()
        val window = activity?.window
        if (window != null) {
            val controller = WindowCompat.getInsetsController(window, view)
            if (isFullscreen) {
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                controller.systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                controller.hide(WindowInsetsCompat.Type.systemBars())
            } else {
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                controller.show(WindowInsetsCompat.Type.systemBars())
            }
        }
        onDispose {
            val act = context.findActivity()
            act?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            act?.window?.let { WindowCompat.getInsetsController(it, view).show(WindowInsetsCompat.Type.systemBars()) }
        }
    }

    val videoTrackOptions = remember(currentTracks) {
        val list = mutableListOf<Pair<String, TrackSelectionOverride?>>()
        list.add("Auto" to null)
        currentTracks.groups.forEach { group ->
            if (group.type == C.TRACK_TYPE_VIDEO) {
                for (i in 0 until group.length) {
                    val fmt = group.getTrackFormat(i)
                    val label = if (fmt.height > 0) "${fmt.height}p" else "Track ${i + 1}"
                    if (list.none { it.first == label }) {
                        list.add(label to TrackSelectionOverride(group.mediaTrackGroup, i))
                    }
                }
            }
        }
        list
    }

    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        // Player Surface
        Box(
            modifier = if (isFullscreen) {
                Modifier.fillMaxSize().background(Color.Black)
            } else {
                Modifier.fillMaxWidth().aspectRatio(16f / 9f).background(Color.Black)
            }
        ) {
            if (mediaUri != null && playerError == null) {
                AndroidView(
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            player = exoPlayer
                            useController = true
                            setShowSubtitleButton(true)
                        }
                    },
                    update = { pv ->
                        if (pv.player !== exoPlayer) pv.player = exoPlayer
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Box(
                    modifier = Modifier.fillMaxSize().padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = playerError ?: "No playable media stream attached.",
                            color = Color.White,
                            style = MaterialTheme.typography.titleMedium,
                        )
                        if (video.processingStatus == "LOCAL_DRAFT") {
                            Text(
                                text = "Local device URIs play only on the originating device until Firebase Storage is connected.",
                                color = Color.White.copy(alpha = 0.7f),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                }
            }

            // Caption overlay when toggled and creator supplied transcript text
            if (captionsEnabled && !video.captionText.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 48.dp, start = 20.dp, end = 20.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.Black.copy(alpha = 0.75f))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    Text(
                        text = video.captionText.take(180),
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // Overlay back & fullscreen controls
            IconButton(
                onClick = { if (isFullscreen) isFullscreen = false else onBack() },
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp)
                    .background(Color.Black.copy(alpha = 0.5f), RoundedCornerShape(50))
                    .testTag("player_back_button"),
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White)
            }

            IconButton(
                onClick = { isFullscreen = !isFullscreen },
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
                    .background(Color.Black.copy(alpha = 0.5f), RoundedCornerShape(50))
                    .testTag("player_fullscreen_button"),
            ) {
                Icon(
                    if (isFullscreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                    contentDescription = if (isFullscreen) "Exit fullscreen" else "Fullscreen",
                    tint = Color.White,
                )
            }
        }

        if (!isFullscreen) {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(bottom = 28.dp),
            ) {
                // Playback Controls Strip (Speed, Quality, Captions)
                item {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        item {
                            Box {
                                OutlinedButton(
                                    onClick = { showSpeedMenu = true },
                                    modifier = Modifier.testTag("speed_selector_button"),
                                ) {
                                    Icon(Icons.Rounded.Speed, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("${playbackSpeed}x")
                                }
                                DropdownMenu(
                                    expanded = showSpeedMenu,
                                    onDismissRequest = { showSpeedMenu = false },
                                ) {
                                    listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { spd ->
                                        DropdownMenuItem(
                                            text = { Text("${spd}x") },
                                            onClick = {
                                                playbackSpeed = spd
                                                exoPlayer.setPlaybackSpeed(spd)
                                                showSpeedMenu = false
                                            },
                                        )
                                    }
                                }
                            }
                        }
                        item {
                            Box {
                                OutlinedButton(
                                    onClick = { showQualityMenu = true },
                                    modifier = Modifier.testTag("quality_selector_button"),
                                ) {
                                    Icon(Icons.Rounded.HighQuality, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(selectedQualityLabel)
                                }
                                DropdownMenu(
                                    expanded = showQualityMenu,
                                    onDismissRequest = { showQualityMenu = false },
                                ) {
                                    videoTrackOptions.forEach { (label, override) ->
                                        DropdownMenuItem(
                                            text = { Text(label) },
                                            onClick = {
                                                selectedQualityLabel = label
                                                val builder = exoPlayer.trackSelectionParameters.buildUpon()
                                                builder.clearOverridesOfType(C.TRACK_TYPE_VIDEO)
                                                if (override != null) builder.addOverride(override)
                                                exoPlayer.trackSelectionParameters = builder.build()
                                                showQualityMenu = false
                                            },
                                        )
                                    }
                                }
                            }
                        }
                        item {
                            OutlinedButton(
                                onClick = {
                                    captionsEnabled = !captionsEnabled
                                    val builder = exoPlayer.trackSelectionParameters.buildUpon()
                                    builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !captionsEnabled)
                                    exoPlayer.trackSelectionParameters = builder.build()
                                },
                                colors = if (captionsEnabled) {
                                    ButtonDefaults.outlinedButtonColors(
                                        containerColor = VyroPurple.copy(alpha = 0.2f),
                                        contentColor = VyroPurple,
                                    )
                                } else {
                                    ButtonDefaults.outlinedButtonColors()
                                },
                                modifier = Modifier.testTag("captions_toggle_button"),
                            ) {
                                Icon(Icons.Rounded.ClosedCaption, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (captionsEnabled) "CC On" else "CC Off")
                            }
                        }
                    }
                }

                // Title & Stats
                item {
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                        Text(video.title, style = MaterialTheme.typography.headlineMedium)
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "${formatCompactCount(video.viewCount)} views  •  ${video.category}  •  ${formatRelativeTime(video.createdAt)}  •  ${video.processingStatus}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (video.description.isNotBlank()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = video.description,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                            )
                        }
                    }
                }

                // Action Row
                item {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        item {
                            val liked = currentReaction == "LIKE"
                            OutlinedButton(
                                onClick = { onToggleReaction("LIKE") },
                                colors = if (liked) ButtonDefaults.outlinedButtonColors(
                                    containerColor = VyroCrimson.copy(alpha = 0.18f),
                                    contentColor = VyroCrimson,
                                ) else ButtonDefaults.outlinedButtonColors(),
                                modifier = Modifier.testTag("like_button"),
                            ) {
                                Icon(Icons.Rounded.ThumbUp, contentDescription = "Like", modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(formatCompactCount(video.likeCount))
                            }
                        }
                        item {
                            val disliked = currentReaction == "DISLIKE"
                            OutlinedButton(
                                onClick = { onToggleReaction("DISLIKE") },
                                colors = if (disliked) ButtonDefaults.outlinedButtonColors(
                                    containerColor = VyroPurple.copy(alpha = 0.18f),
                                    contentColor = VyroPurple,
                                ) else ButtonDefaults.outlinedButtonColors(),
                                modifier = Modifier.testTag("dislike_button"),
                            ) {
                                Icon(Icons.Rounded.ThumbDown, contentDescription = "Dislike", modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(formatCompactCount(video.dislikeCount))
                            }
                        }
                        item {
                            OutlinedButton(
                                onClick = { shareVideoIntent(context, video) },
                                modifier = Modifier.testTag("share_button"),
                            ) {
                                Icon(Icons.Rounded.Share, contentDescription = "Share", modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Share")
                            }
                        }
                        item {
                            OutlinedButton(
                                onClick = onToggleWatchLater,
                                modifier = Modifier.testTag("watch_later_button"),
                            ) {
                                Icon(
                                    if (savedWatchLater) Icons.Rounded.BookmarkAdded else Icons.Rounded.WatchLater,
                                    contentDescription = "Watch later",
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (savedWatchLater) "Saved" else "Later")
                            }
                        }
                        item {
                            OutlinedButton(
                                onClick = { showPlaylistDialog = true },
                                modifier = Modifier.testTag("save_playlist_button"),
                            ) {
                                Icon(Icons.Rounded.PlaylistAdd, contentDescription = "Save to playlist", modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Playlist")
                            }
                        }
                        item {
                            OutlinedButton(
                                onClick = { showReportDialog = true },
                                modifier = Modifier.testTag("report_video_button"),
                            ) {
                                Icon(Icons.Rounded.Flag, contentDescription = "Report", modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Report")
                            }
                        }
                        if (video.ownerId != currentUserId) {
                            item {
                                OutlinedButton(onClick = { showBlockDialog = true }) {
                                    Icon(Icons.Rounded.Block, contentDescription = "Block creator", modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Block")
                                }
                            }
                        }
                    }
                }

                // Channel Strip
                item {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                            .clickable { onChannelClick(video.ownerId) },
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            ChannelAvatar(video.channelName, video.channelAvatarUrl, size = 44.dp)
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = channel?.name ?: video.channelName,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    if (channel?.verified == true) VerifiedBadge()
                                }
                                Text(
                                    text = "${formatCompactCount(channel?.subscriberCount ?: 0L)} subscribers",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (channel != null && video.ownerId != currentUserId) {
                                Button(
                                    onClick = { onToggleSubscribe(channel) },
                                    colors = if (subscribed) {
                                        ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                            contentColor = MaterialTheme.colorScheme.onSurface,
                                        )
                                    } else {
                                        ButtonDefaults.buttonColors(containerColor = VyroCrimson)
                                    },
                                    modifier = Modifier.testTag("subscribe_button"),
                                ) {
                                    Text(if (subscribed) "Subscribed" else "Subscribe")
                                }
                            }
                        }
                    }
                }

                // Comments Section
                item {
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp))
                    Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                        Text(
                            text = "Comments (${comments.size})",
                            style = MaterialTheme.typography.titleLarge,
                        )
                        if (replyTarget != null) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = VyroPurple.copy(alpha = 0.14f),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        "Replying to ${replyTarget!!.authorName}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = VyroPurple,
                                    )
                                    TextButton(onClick = { replyTarget = null }) { Text("Cancel") }
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedTextField(
                                value = newCommentText,
                                onValueChange = { newCommentText = it.take(1000) },
                                placeholder = { Text(if (replyTarget != null) "Add a reply..." else "Add a comment...") },
                                singleLine = false,
                                maxLines = 3,
                                modifier = Modifier.weight(1f).testTag("comment_input"),
                            )
                            IconButton(
                                onClick = {
                                    if (newCommentText.isNotBlank()) {
                                        onAddComment(newCommentText.trim(), replyTarget?.id)
                                        newCommentText = ""
                                        replyTarget = null
                                    }
                                },
                                modifier = Modifier.testTag("send_comment_button"),
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Post comment", tint = VyroCrimson)
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                    }
                }

                val sortedComments = comments.sortedByDescending { it.createdAt?.seconds ?: 0L }
                items(sortedComments, key = { it.id }) { comment ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                start = if (comment.parentCommentId != null) 44.dp else 16.dp,
                                end = 16.dp,
                                top = 6.dp,
                                bottom = 6.dp,
                            ),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        ChannelAvatar(comment.authorName, comment.authorAvatarUrl, size = 32.dp)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${comment.authorName}  •  ${formatRelativeTime(comment.createdAt)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(comment.text, style = MaterialTheme.typography.bodyMedium)
                            Row {
                                TextButton(onClick = { replyTarget = comment }) {
                                    Icon(Icons.AutoMirrored.Rounded.Reply, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Reply", style = MaterialTheme.typography.labelMedium)
                                }
                                if (comment.authorId == currentUserId || video.ownerId == currentUserId) {
                                    IconButton(onClick = { onDeleteComment(comment.id) }) {
                                        Icon(Icons.Rounded.Delete, contentDescription = "Delete comment", modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                }

                // Related Videos
                if (relatedVideos.isNotEmpty()) {
                    item {
                        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp))
                        Text(
                            text = "Related Videos",
                            style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                    }
                    items(relatedVideos, key = { "rel_${it.id}" }) { rel ->
                        VideoFeedCard(
                            video = rel,
                            onClick = { onRelatedVideoClick(rel) },
                            onChannelClick = { onChannelClick(rel.ownerId) },
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                        )
                    }
                }
            }
        }
    }

    if (showPlaylistDialog) {
        var newPlTitle by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showPlaylistDialog = false },
            title = { Text("Save to Playlist") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    playlists.forEach { pl ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onAddToPlaylist(pl.id)
                                    showPlaylistDialog = false
                                },
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(Icons.Rounded.BookmarkAdd, contentDescription = null)
                                Column {
                                    Text(pl.title, style = MaterialTheme.typography.titleMedium)
                                    Text("${pl.videoCount} videos", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                    OutlinedTextField(
                        value = newPlTitle,
                        onValueChange = { newPlTitle = it.take(80) },
                        label = { Text("Create new playlist") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (newPlTitle.isNotBlank()) {
                            onCreatePlaylist(newPlTitle.trim(), "")
                            newPlTitle = ""
                        }
                        showPlaylistDialog = false
                    }
                ) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { showPlaylistDialog = false }) { Text("Close") } },
        )
    }

    if (showReportDialog) {
        ReportDialog(
            targetType = "VIDEO",
            targetId = video.id,
            onDismiss = { showReportDialog = false },
            onSubmit = { reason, details ->
                onReport(reason, details)
                showReportDialog = false
            },
        )
    }

    if (showBlockDialog) {
        AlertDialog(
            onDismissRequest = { showBlockDialog = false },
            title = { Text("Block ${video.channelName}?") },
            text = { Text("Videos from this creator will be hidden from your feed. You can unblock them anytime in Legal & Safety settings.") },
            confirmButton = {
                TextButton(onClick = {
                    onBlockCreator(video.ownerId, video.channelName)
                    showBlockDialog = false
                    onBack()
                }) { Text("Block", color = VyroCrimson) }
            },
            dismissButton = { TextButton(onClick = { showBlockDialog = false }) { Text("Cancel") } },
        )
    }
}
