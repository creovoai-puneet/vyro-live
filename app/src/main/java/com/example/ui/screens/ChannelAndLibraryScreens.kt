package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Architecture
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.MonetizationOn
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.WatchLater
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.Channel
import com.example.data.NotificationEntry
import com.example.data.Playlist
import com.example.data.SavedVideoRef
import com.example.data.SubscriptionEntry
import com.example.data.VideoItem
import com.example.data.VyroConstants
import com.example.ui.components.ChannelAvatar
import com.example.ui.components.EmptyArtworkState
import com.example.ui.components.VerifiedBadge
import com.example.ui.components.VideoFeedCard
import com.example.ui.components.formatCompactCount
import com.example.ui.components.formatRelativeTime
import com.example.ui.theme.VyroCrimson
import com.example.ui.theme.VyroPurple

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChannelPageScreen(
    channel: Channel?,
    isOwnChannel: Boolean,
    defaultDisplayName: String,
    channelVideos: List<VideoItem>,
    subscribed: Boolean,
    onBack: () -> Unit,
    onToggleSubscribe: (Channel) -> Unit,
    onSaveChannel: (name: String, handle: String, desc: String, avatar: String?, banner: String?, lang: String, pub: Boolean) -> Unit,
    onVideoClick: (VideoItem) -> Unit,
    onUploadClick: () -> Unit,
) {
    var activeTab by rememberSaveable { mutableIntStateOf(0) }
    var showEditDialog by remember { mutableStateOf(false) }

    val longVideos = remember(channelVideos) { channelVideos.filter { it.videoFormat != "SHORT" } }
    val shorts = remember(channelVideos) { channelVideos.filter { it.videoFormat == "SHORT" } }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("channel_back_button")) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
            }
            Text(channel?.name ?: "Creator Channel", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            if (isOwnChannel) {
                IconButton(onClick = { showEditDialog = true }, modifier = Modifier.testTag("edit_channel_button")) {
                    Icon(Icons.Rounded.Edit, contentDescription = "Edit channel")
                }
            }
        }

        // Banner
        Box(modifier = Modifier.fillMaxWidth().height(132.dp)) {
            if (!channel?.bannerUrl.isNullOrBlank()) {
                AsyncImage(
                    model = channel?.bannerUrl,
                    contentDescription = "Channel banner",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            } else {
                Image(
                    painter = painterResource(id = R.drawable.img_channel_banner_default_1798042203698),
                    contentDescription = "Default channel banner",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            ChannelAvatar(channel?.name ?: defaultDisplayName, channel?.avatarUrl, size = 64.dp)
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(channel?.name ?: "Create your channel", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    if (channel?.verified == true) VerifiedBadge()
                }
                Text(
                    text = channel?.let { "${it.handle} • ${formatCompactCount(it.subscriberCount)} subscribers" }
                        ?: "Set up your public creator identity",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (!channel?.description.isNullOrBlank()) {
                    Text(
                        text = channel?.description ?: "",
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        Box(modifier = Modifier.padding(horizontal = 16.dp)) {
            when {
                isOwnChannel -> {
                    OutlinedButton(
                        onClick = { showEditDialog = true },
                        modifier = Modifier.fillMaxWidth().testTag("manage_channel_button"),
                    ) {
                        Text(if (channel == null) "Create Channel" else "Customize Channel")
                    }
                }
                channel != null -> {
                    Button(
                        onClick = { onToggleSubscribe(channel) },
                        modifier = Modifier.fillMaxWidth(),
                        colors = if (subscribed) ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                        ) else ButtonDefaults.buttonColors(containerColor = VyroCrimson),
                    ) {
                        Text(if (subscribed) "Subscribed" else "Subscribe")
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        SecondaryTabRow(selectedTabIndex = activeTab) {
            Tab(selected = activeTab == 0, onClick = { activeTab = 0 }, text = { Text("Videos (${longVideos.size})") })
            Tab(selected = activeTab == 1, onClick = { activeTab = 1 }, text = { Text("Shorts (${shorts.size})") })
        }

        val itemsToShow = if (activeTab == 0) longVideos else shorts
        if (itemsToShow.isEmpty()) {
            EmptyArtworkState(
                title = if (activeTab == 0) "No videos yet" else "No Shorts yet",
                body = if (isOwnChannel) "Upload your first video or link an HTTPS stream." else "This channel hasn't published content here yet.",
                ctaLabel = if (isOwnChannel) "Upload Video" else null,
                onCtaClick = if (isOwnChannel) onUploadClick else null,
            )
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                items(itemsToShow, key = { it.id }) { v ->
                    VideoFeedCard(video = v, onClick = { onVideoClick(v) }, onChannelClick = {})
                }
            }
        }
    }

    if (showEditDialog) {
        EditChannelDialog(
            existing = channel,
            defaultName = defaultDisplayName,
            onDismiss = { showEditDialog = false },
            onSave = { name, handle, desc, avatar, banner, lang ->
                onSaveChannel(name, handle, desc, avatar, banner, lang, true)
                showEditDialog = false
            },
        )
    }
}

@Composable
private fun EditChannelDialog(
    existing: Channel?,
    defaultName: String,
    onDismiss: () -> Unit,
    onSave: (String, String, String, String?, String?, String) -> Unit,
) {
    var name by remember { mutableStateOf(existing?.name ?: defaultName) }
    var handle by remember {
        mutableStateOf(
            existing?.handle ?: "@${defaultName.lowercase().replace(Regex("[^a-z0-9]"), "").ifEmpty { "creator" }}"
        )
    }
    var description by remember { mutableStateOf(existing?.description ?: "") }
    var avatarUri by remember { mutableStateOf<String?>(existing?.avatarUrl) }
    var bannerUri by remember { mutableStateOf<String?>(existing?.bannerUrl) }

    val avatarPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) avatarUri = uri.toString()
    }
    val bannerPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) bannerUri = uri.toString()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Create Channel" else "Edit Channel") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it.take(60) }, label = { Text("Channel Name") }, singleLine = true)
                OutlinedTextField(value = handle, onValueChange = { handle = it.take(40) }, label = { Text("Handle (@name)") }, singleLine = true)
                OutlinedTextField(value = description, onValueChange = { description = it.take(600) }, label = { Text("Description") }, minLines = 2)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { avatarPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, modifier = Modifier.weight(1f)) {
                        Text(if (avatarUri != null) "Avatar Set" else "Photo")
                    }
                    OutlinedButton(onClick = { bannerPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, modifier = Modifier.weight(1f)) {
                        Text(if (bannerUri != null) "Banner Set" else "Banner")
                    }
                }
                Text(
                    text = "Picked images upload to Firebase Storage (max 10 MB) so other viewers see your branding across devices.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(name, handle, description, avatarUri, bannerUri, existing?.language ?: "en") },
                enabled = name.trim().length >= 2 && handle.trim().length >= 3,
                modifier = Modifier.testTag("save_channel_button"),
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
fun SubscriptionsScreen(
    subscriptions: List<SubscriptionEntry>,
    publicVideos: List<VideoItem>,
    onChannelClick: (String) -> Unit,
    onVideoClick: (VideoItem) -> Unit,
    onExploreClick: () -> Unit,
) {
    val subIds = remember(subscriptions) { subscriptions.map { it.channelId }.toSet() }
    val feed = remember(publicVideos, subIds) {
        publicVideos.filter { it.ownerId in subIds }.sortedByDescending { it.createdAt?.seconds ?: 0L }
    }
    Column(modifier = Modifier.fillMaxSize()) {
        Text(
            text = "Subscriptions",
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
        )
        if (subscriptions.isEmpty()) {
            EmptyArtworkState(
                title = "No subscriptions yet",
                body = "Subscribe to creators you enjoy to see their latest uploads right here.",
                ctaLabel = "Explore Feed",
                onCtaClick = onExploreClick,
            )
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(subscriptions, key = { it.id }) { sub ->
                    Surface(
                        modifier = Modifier.fillMaxWidth().clickable { onChannelClick(sub.channelId) },
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            ChannelAvatar(sub.channelName, sub.channelAvatarUrl, size = 44.dp)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(sub.channelName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(sub.channelHandle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Icon(Icons.Rounded.ChevronRight, contentDescription = null)
                        }
                    }
                }
                if (feed.isNotEmpty()) {
                    item {
                        Text("Latest Uploads", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 8.dp))
                    }
                    items(feed, key = { "subv_${it.id}" }) { v ->
                        VideoFeedCard(video = v, onClick = { onVideoClick(v) }, onChannelClick = { onChannelClick(v.ownerId) })
                    }
                }
            }
        }
    }
}

@Composable
fun LibraryScreen(
    displayName: String,
    email: String?,
    photoUrl: String?,
    darkTheme: Boolean,
    languageCode: String,
    onToggleTheme: (Boolean) -> Unit,
    onOpenLanguage: () -> Unit,
    onOpenMyChannel: () -> Unit,
    onOpenStudio: () -> Unit,
    onOpenMonetization: () -> Unit,
    onOpenPremium: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenWatchLater: () -> Unit,
    onOpenPlaylists: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenInfrastructure: () -> Unit,
    onOpenLegal: () -> Unit,
    onOpenAdmin: () -> Unit,
    onSignOut: () -> Unit,
) {
    val langLabel = VyroConstants.LANGUAGES.firstOrNull { it.code == languageCode }?.nativeName ?: "English"

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Surface(
                modifier = Modifier.fillMaxWidth().clickable(onClick = onOpenMyChannel),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    ChannelAvatar(displayName, photoUrl, size = 56.dp)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(displayName, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text(email ?: "Google Account", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("View channel  ›", style = MaterialTheme.typography.labelLarge, color = VyroCrimson)
                    }
                }
            }
        }

        item { Text("Creator & Platform", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 6.dp)) }
        item { LibraryRow(Icons.Rounded.Dashboard, "Creator Studio", "Analytics, uploads & watch time", onOpenStudio, "open_studio_row") }
        item { LibraryRow(Icons.Rounded.MonetizationOn, "Monetization (70/30)", "Eligibility, payouts & ledger", onOpenMonetization, "open_monetization_row") }
        item { LibraryRow(Icons.Rounded.WorkspacePremium, "VYRO Premium", "Ad-free membership & Play Billing", onOpenPremium, "open_premium_row") }

        item { Text("Your Library", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 6.dp)) }
        item { LibraryRow(Icons.Rounded.History, "Watch History", "Videos you've watched", onOpenHistory) }
        item { LibraryRow(Icons.Rounded.WatchLater, "Watch Later", "Saved videos for later", onOpenWatchLater) }
        item { LibraryRow(Icons.Rounded.PlaylistPlay, "Playlists", "Your custom collections", onOpenPlaylists) }
        item { LibraryRow(Icons.Rounded.Notifications, "Notifications", "Channel & system updates", onOpenNotifications) }

        item { Text("Settings & Governance", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 6.dp)) }
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Icon(if (darkTheme) Icons.Rounded.DarkMode else Icons.Rounded.LightMode, contentDescription = null, tint = VyroPurple)
                        Column {
                            Text("Dark Theme", style = MaterialTheme.typography.titleMedium)
                            Text(if (darkTheme) "Obsidian Dark active" else "Light Editorial active", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Switch(checked = darkTheme, onCheckedChange = onToggleTheme, modifier = Modifier.testTag("theme_toggle_switch"))
                }
            }
        }
        item { LibraryRow(Icons.Rounded.Language, "Language", langLabel, onOpenLanguage, "open_language_row") }
        item { LibraryRow(Icons.Rounded.Architecture, "Streaming & Ads Setup", "AdMob test IDs & pipeline architecture", onOpenInfrastructure) }
        item { LibraryRow(Icons.Rounded.Gavel, "Legal & Safety", "Privacy, Terms, Copyright & Account", onOpenLegal) }
        item { LibraryRow(Icons.Rounded.AdminPanelSettings, "Admin & Moderation", "Server-verified role access", onOpenAdmin) }

        item {
            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
            OutlinedButton(
                onClick = onSignOut,
                modifier = Modifier.fillMaxWidth().testTag("sign_out_button"),
            ) {
                Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Sign out")
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "VYRO • Developed by Puneet Takkar",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
            )
        }
    }
}

@Composable
private fun LibraryRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    testTag: String? = null,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = VyroCrimson, modifier = Modifier.size(20.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun SavedVideosScreen(
    title: String,
    items: List<SavedVideoRef>,
    showClear: Boolean = false,
    onBack: () -> Unit,
    onClearAll: () -> Unit = {},
    onVideoIdClick: (String) -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") }
            Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            if (showClear && items.isNotEmpty()) {
                IconButton(onClick = onClearAll) { Icon(Icons.Rounded.DeleteSweep, contentDescription = "Clear all") }
            }
        }
        if (items.isEmpty()) {
            EmptyArtworkState(title = "Nothing saved in $title", body = "Videos you interact with will appear here.")
        } else {
            LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(items.sortedByDescending { it.updatedAt?.seconds ?: 0L }, key = { it.id }) { ref ->
                    Surface(
                        modifier = Modifier.fillMaxWidth().clickable { onVideoIdClick(ref.videoId.ifEmpty { it_id(ref) }) },
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                modifier = Modifier.size(width = 88.dp, height = 52.dp).clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (!ref.thumbnailUrl.isNullOrBlank()) {
                                    AsyncImage(model = ref.thumbnailUrl, contentDescription = ref.title, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                                } else {
                                    Icon(Icons.Rounded.VideoLibrary, contentDescription = null, tint = VyroPurple)
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(ref.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${ref.channelName} • ${formatRelativeTime(ref.updatedAt)}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun it_id(ref: SavedVideoRef): String = ref.id

@Composable
fun PlaylistsScreen(
    playlists: List<Playlist>,
    onBack: () -> Unit,
    onCreatePlaylist: (String, String) -> Unit,
) {
    var showCreate by remember { mutableStateOf(false) }
    Column(modifier = Modifier.fillMaxSize()) {
        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") }
            Text("Playlists", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            IconButton(onClick = { showCreate = true }) { Icon(Icons.Rounded.Add, contentDescription = "Create playlist") }
        }
        if (playlists.isEmpty()) {
            EmptyArtworkState(title = "No playlists yet", body = "Group your favorite videos into custom playlists.", ctaLabel = "Create Playlist", onCtaClick = { showCreate = true })
        } else {
            LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(playlists, key = { it.id }) { pl ->
                    Surface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
                        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Icon(Icons.Rounded.PlaylistPlay, contentDescription = null, tint = VyroPurple, modifier = Modifier.size(32.dp))
                            Column {
                                Text(pl.title, style = MaterialTheme.typography.titleMedium)
                                Text("${pl.videoCount} videos", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
    if (showCreate) {
        var title by remember { mutableStateOf("") }
        var desc by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreate = false },
            title = { Text("New Playlist") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it.take(80) }, label = { Text("Title") }, singleLine = true)
                    OutlinedTextField(value = desc, onValueChange = { desc = it.take(400) }, label = { Text("Description") })
                }
            },
            confirmButton = {
                TextButton(onClick = { onCreatePlaylist(title, desc); showCreate = false }, enabled = title.isNotBlank()) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { showCreate = false }) { Text("Cancel") } },
        )
    }
}

@Composable
fun NotificationsScreen(
    notifications: List<NotificationEntry>,
    onBack: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") }
            Text("Notifications", style = MaterialTheme.typography.titleLarge)
        }
        if (notifications.isEmpty()) {
            EmptyArtworkState(title = "You're all caught up", body = "New subscriber, comment, and monetization updates will appear here.")
        } else {
            LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(notifications, key = { it.id }) { n ->
                    Surface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(n.title, style = MaterialTheme.typography.titleMedium)
                            Text(n.body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}
