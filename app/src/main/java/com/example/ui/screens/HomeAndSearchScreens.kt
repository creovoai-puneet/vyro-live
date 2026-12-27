package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.Channel
import com.example.data.SearchHistoryEntry
import com.example.data.UiState
import com.example.data.VideoItem
import com.example.data.VyroConstants
import com.example.ui.components.ChannelAvatar
import com.example.ui.components.EmptyArtworkState
import com.example.ui.components.ShortPreviewCard
import com.example.ui.components.VerifiedBadge
import com.example.ui.components.VideoFeedCard
import com.example.ui.components.VyroWordmark
import com.example.ui.components.formatCompactCount

@Composable
fun HomeFeedScreen(
    videosState: UiState<List<VideoItem>>,
    blockedUserIds: Set<String>,
    onOpenDrawer: () -> Unit,
    onSearchClick: () -> Unit,
    onNotificationsClick: () -> Unit,
    onVideoClick: (VideoItem) -> Unit,
    onShortClick: (VideoItem) -> Unit,
    onChannelClick: (String) -> Unit,
    onUploadClick: () -> Unit,
) {
    var selectedCategory by rememberSaveable { mutableStateOf("All") }
    var trendingOnly by rememberSaveable { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize()) {
        // Top App Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onOpenDrawer,
                modifier = Modifier.testTag("open_drawer_button"),
            ) {
                Icon(Icons.Rounded.Menu, contentDescription = "Open menu")
            }
            VyroWordmark(iconSize = 28.dp)
            Spacer(modifier = Modifier.weight(1f))
            IconButton(
                onClick = onSearchClick,
                modifier = Modifier.testTag("home_search_button"),
            ) {
                Icon(Icons.Rounded.Search, contentDescription = "Search")
            }
            IconButton(
                onClick = onNotificationsClick,
                modifier = Modifier.testTag("home_notifications_button"),
            ) {
                Icon(Icons.Rounded.Notifications, contentDescription = "Notifications")
            }
        }

        // Category filter strip + Trending pill
        val categories = remember { listOf("All") + VyroConstants.CATEGORIES }
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                FilterChip(
                    selected = trendingOnly,
                    onClick = { trendingOnly = !trendingOnly },
                    label = { Text("Trending") },
                    leadingIcon = {
                        Icon(
                            Icons.Rounded.LocalFireDepartment,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                        selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    modifier = Modifier.testTag("trending_filter_chip"),
                )
            }
            items(categories) { category ->
                FilterChip(
                    selected = selectedCategory == category,
                    onClick = { selectedCategory = category },
                    label = { Text(category) },
                    modifier = Modifier.testTag("category_chip_${category.lowercase()}"),
                )
            }
        }

        when (videosState) {
            is UiState.Loading -> {
                BoxWithConstraints(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
            }
            is UiState.Error -> {
                EmptyArtworkState(
                    title = "Couldn't load feed",
                    body = videosState.message,
                    ctaLabel = "Upload a Video",
                    onCtaClick = onUploadClick,
                )
            }
            is UiState.Success -> {
                val visibleVideos = remember(videosState.data, selectedCategory, trendingOnly, blockedUserIds) {
                    val base = videosState.data.filter { v ->
                        v.ownerId !in blockedUserIds &&
                            (selectedCategory == "All" || v.category == selectedCategory)
                    }
                    if (trendingOnly) base.sortedByDescending { it.viewCount + it.likeCount * 3L }
                    else base.sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                val longVideos = remember(visibleVideos) { visibleVideos.filter { it.videoFormat != "SHORT" } }
                val shorts = remember(visibleVideos) { visibleVideos.filter { it.videoFormat == "SHORT" } }

                if (visibleVideos.isEmpty()) {
                    EmptyArtworkState(
                        title = if (selectedCategory == "All") "No videos published yet" else "No $selectedCategory videos yet",
                        body = "Upload a video file (saved locally until Cloud Storage is configured) or link an HTTPS stream (.mp4, .m3u8, .mpd) to publish to VYRO.",
                        ctaLabel = "Create First Video",
                        onCtaClick = onUploadClick,
                    )
                } else {
                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        val columns = if (maxWidth >= 840.dp) 2 else 1
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(columns),
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            if (shorts.isNotEmpty()) {
                                item(span = { GridItemSpan(columns) }) {
                                    Column {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            modifier = Modifier.padding(bottom = 10.dp),
                                        ) {
                                            Icon(
                                                Icons.Rounded.Bolt,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                            )
                                            Text("Shorts", style = MaterialTheme.typography.titleLarge)
                                        }
                                        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                            items(shorts, key = { it.id }) { shortItem ->
                                                ShortPreviewCard(
                                                    video = shortItem,
                                                    onClick = { onShortClick(shortItem) },
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(6.dp))
                                    }
                                }
                            }
                            items(longVideos.ifEmpty { shorts }, key = { "v_${it.id}" }) { video ->
                                VideoFeedCard(
                                    video = video,
                                    onClick = { onVideoClick(video) },
                                    onChannelClick = { onChannelClick(video.ownerId) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(
    videosState: UiState<List<VideoItem>>,
    channelsState: UiState<List<Channel>>,
    searchHistory: List<SearchHistoryEntry>,
    onBack: () -> Unit,
    onSubmitQuery: (String) -> Unit,
    onClearHistory: () -> Unit,
    onVideoClick: (VideoItem) -> Unit,
    onChannelClick: (String) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var activeTab by rememberSaveable { mutableIntStateOf(0) }

    val allVideos = (videosState as? UiState.Success)?.data ?: emptyList()
    val allChannels = (channelsState as? UiState.Success)?.data ?: emptyList()

    val trimmed = query.trim().lowercase()
    val filteredVideos = remember(allVideos, trimmed) {
        if (trimmed.isEmpty()) emptyList()
        else allVideos.filter { v ->
            v.title.lowercase().contains(trimmed) ||
                v.category.lowercase().contains(trimmed) ||
                v.channelName.lowercase().contains(trimmed) ||
                v.tags.any { it.lowercase().contains(trimmed) }
        }
    }
    val filteredChannels = remember(allChannels, trimmed) {
        if (trimmed.isEmpty()) emptyList()
        else allChannels.filter { c ->
            c.name.lowercase().contains(trimmed) ||
                c.handle.lowercase().contains(trimmed) ||
                c.description.lowercase().contains(trimmed)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("search_back_button")) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
            }
            OutlinedTextField(
                value = query,
                onValueChange = { query = it.take(100) },
                placeholder = { Text("Search videos, Shorts, channels") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                trailingIcon = {
                    Row {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }) {
                                Icon(Icons.Rounded.Clear, contentDescription = "Clear search")
                            }
                        }
                        IconButton(
                            onClick = { if (query.isNotBlank()) onSubmitQuery(query.trim()) },
                            modifier = Modifier.testTag("search_execute_button"),
                        ) {
                            Icon(Icons.Rounded.Search, contentDescription = "Run search")
                        }
                    }
                },
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp)
                    .testTag("search_input"),
            )
        }

        if (trimmed.isEmpty()) {
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item {
                    Text(
                        text = "Explore Categories",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(vertical = 4.dp),
                    )
                }
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(VyroConstants.CATEGORIES) { cat ->
                            FilterChip(
                                selected = false,
                                onClick = {
                                    query = cat
                                    onSubmitQuery(cat)
                                },
                                label = { Text(cat) },
                            )
                        }
                    }
                }
                if (searchHistory.isNotEmpty()) {
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Recent Searches", style = MaterialTheme.typography.titleMedium)
                            TextButton(onClick = onClearHistory) {
                                Icon(Icons.Rounded.DeleteSweep, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Clear")
                            }
                        }
                    }
                    items(searchHistory.sortedByDescending { it.updatedAt?.seconds ?: 0L }) { entry ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    query = entry.query
                                    onSubmitQuery(entry.query)
                                },
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Icon(Icons.Rounded.History, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(entry.query, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        } else {
            SecondaryTabRow(selectedTabIndex = activeTab) {
                Tab(
                    selected = activeTab == 0,
                    onClick = { activeTab = 0 },
                    text = { Text("Videos (${filteredVideos.size})") },
                )
                Tab(
                    selected = activeTab == 1,
                    onClick = { activeTab = 1 },
                    text = { Text("Channels (${filteredChannels.size})") },
                )
            }
            if (activeTab == 0) {
                if (filteredVideos.isEmpty()) {
                    EmptyArtworkState(
                        title = "No matching videos",
                        body = "Try another keyword or category.",
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        items(filteredVideos, key = { it.id }) { v ->
                            VideoFeedCard(
                                video = v,
                                onClick = {
                                    onSubmitQuery(query.trim())
                                    onVideoClick(v)
                                },
                                onChannelClick = { onChannelClick(v.ownerId) },
                            )
                        }
                    }
                }
            } else {
                if (filteredChannels.isEmpty()) {
                    EmptyArtworkState(
                        title = "No matching channels",
                        body = "Try searching by channel name or @handle.",
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(filteredChannels, key = { it.id }) { ch ->
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onChannelClick(ch.id) },
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    ChannelAvatar(ch.name, ch.avatarUrl, size = 48.dp)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Text(ch.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                            if (ch.verified) VerifiedBadge()
                                        }
                                        Text(
                                            text = "${ch.handle} • ${formatCompactCount(ch.subscriberCount)} subscribers",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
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
}
