package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.MediaUploadState
import com.example.data.VideoUploadRequest
import com.example.data.VyroConstants
import com.example.ui.components.VyroGradientButton
import com.example.ui.theme.VyroCrimson
import com.example.ui.theme.VyroEmerald
import com.example.ui.theme.VyroPurple
import java.util.Locale

private fun formatMegabytes(bytes: Long): String =
    String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UploadScreen(
    initialFormat: String = "LONG",
    uploadState: MediaUploadState,
    onStartUpload: (VideoUploadRequest, (String) -> Unit) -> Unit,
    onCancelUpload: () -> Unit,
    onResetUploadState: () -> Unit,
    onSaveDraft: (VideoUploadRequest, (Result<String>) -> Unit) -> Unit,
    onUploadSuccess: (String) -> Unit,
) {
    var videoFormat by rememberSaveable { mutableStateOf(initialFormat) }
    var title by rememberSaveable { mutableStateOf("") }
    var description by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf(VyroConstants.CATEGORIES.first()) }
    var visibility by rememberSaveable { mutableStateOf("PUBLIC") }
    var tagsInput by rememberSaveable { mutableStateOf("") }
    var httpsStreamUrl by rememberSaveable { mutableStateOf("") }
    var httpsThumbnailUrl by rememberSaveable { mutableStateOf("") }
    var captionText by rememberSaveable { mutableStateOf("") }
    var durationInput by rememberSaveable { mutableStateOf("0") }
    var languageCode by rememberSaveable { mutableStateOf("en") }

    var pickedVideoUri by remember { mutableStateOf<Uri?>(null) }
    var pickedThumbUri by remember { mutableStateOf<Uri?>(null) }
    var categoryExpanded by remember { mutableStateOf(false) }

    var isSavingDraft by remember { mutableStateOf(false) }
    var draftError by remember { mutableStateOf<String?>(null) }

    val uploadingState = uploadState as? MediaUploadState.Uploading
    val errorState = uploadState as? MediaUploadState.Error
    val isBusy = uploadingState != null || isSavingDraft

    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            pickedVideoUri = uri
            onResetUploadState()
        }
    }

    val thumbnailPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            pickedThumbUri = uri
            onResetUploadState()
        }
    }

    fun buildRequest() = VideoUploadRequest(
        title = title,
        description = description,
        category = category,
        visibility = visibility,
        videoFormat = videoFormat,
        tags = tagsInput.split(",").map { it.trim() }.filter { it.isNotEmpty() },
        videoUrl = httpsStreamUrl.trim().takeIf { it.isNotEmpty() },
        thumbnailUrl = httpsThumbnailUrl.trim().takeIf { it.isNotEmpty() },
        localVideoUri = pickedVideoUri?.toString(),
        localThumbnailUri = pickedThumbUri?.toString(),
        captionText = captionText.trim().takeIf { it.isNotEmpty() },
        durationSec = durationInput.toLongOrNull() ?: 0L,
        language = languageCode,
    )

    fun startUpload() {
        draftError = null
        onStartUpload(buildRequest()) { publishedId ->
            onUploadSuccess(publishedId)
        }
    }

    fun saveOfflineDraft() {
        draftError = null
        isSavingDraft = true
        onSaveDraft(buildRequest()) { result ->
            isSavingDraft = false
            result.onSuccess { id ->
                onUploadSuccess(id)
            }.onFailure { err ->
                draftError = err.message ?: "Could not save draft."
            }
        }
    }

    val hasValidMedia = pickedVideoUri != null || httpsStreamUrl.trim().startsWith("https://")
    val hasExplicitHttps = httpsStreamUrl.trim().startsWith("https://")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().widthIn(max = 600.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(Icons.Rounded.CloudUpload, contentDescription = null, tint = VyroCrimson, modifier = Modifier.size(28.dp))
                Column {
                    Text("Upload to VYRO", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        "Long videos, Shorts & custom thumbnails",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Firebase Storage guidance banner
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = VyroPurple.copy(alpha = 0.14f),
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Icon(Icons.Rounded.Info, contentDescription = null, tint = VyroPurple, modifier = Modifier.size(20.dp))
                    Text(
                        text = "Selected videos & thumbnails upload directly to Firebase Storage (up to 250 MB / 10 MB). A video is marked PUBLISHED only after upload succeeds and a verified HTTPS download URL is stored in Cloud Firestore. Private videos stay owner-only; Unlisted videos are hidden from feeds.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }

            // Format toggle
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                listOf("LONG" to "Long Video", "SHORT" to "Short").forEachIndexed { idx, (code, label) ->
                    SegmentedButton(
                        selected = videoFormat == code,
                        onClick = { if (!isBusy) videoFormat = code },
                        shape = SegmentedButtonDefaults.itemShape(idx, 2),
                        modifier = Modifier.testTag("format_${code.lowercase()}"),
                    ) { Text(label) }
                }
            }

            // Media Pickers (Zero-permission Android Photo Picker)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = {
                        videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                    },
                    enabled = !isBusy,
                    modifier = Modifier.weight(1f).testTag("pick_video_button"),
                ) {
                    Icon(Icons.Rounded.VideoFile, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (pickedVideoUri != null) "Video Selected" else "Pick Video")
                }
                OutlinedButton(
                    onClick = {
                        thumbnailPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    enabled = !isBusy,
                    modifier = Modifier.weight(1f).testTag("pick_thumbnail_button"),
                ) {
                    Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (pickedThumbUri != null) "Thumb Selected" else "Thumbnail")
                }
            }

            if (pickedThumbUri != null) {
                AsyncImage(
                    model = pickedThumbUri,
                    contentDescription = "Selected thumbnail preview",
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(170.dp)
                        .clip(RoundedCornerShape(14.dp)),
                    contentScale = ContentScale.Crop,
                )
            }

            if (pickedVideoUri != null) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "Ready to upload: ${pickedVideoUri?.lastPathSegment ?: "Selected video"}",
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.weight(1f),
                        )
                        if (!isBusy) {
                            IconButton(onClick = { pickedVideoUri = null; onResetUploadState() }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear selected video", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }

            OutlinedTextField(
                value = httpsStreamUrl,
                onValueChange = { httpsStreamUrl = it.take(2000) },
                enabled = !isBusy,
                label = { Text("HTTPS Stream URL (optional override: .mp4, .m3u8, .mpd)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("upload_stream_url_input"),
            )

            OutlinedTextField(
                value = httpsThumbnailUrl,
                onValueChange = { httpsThumbnailUrl = it.take(2000) },
                enabled = !isBusy,
                label = { Text("HTTPS Thumbnail URL (optional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = title,
                onValueChange = { title = it.take(120) },
                enabled = !isBusy,
                label = { Text("Title *") },
                singleLine = true,
                supportingText = { Text("${title.length}/120") },
                modifier = Modifier.fillMaxWidth().testTag("upload_title_input"),
            )

            OutlinedTextField(
                value = description,
                onValueChange = { description = it.take(2000) },
                enabled = !isBusy,
                label = { Text("Description") },
                minLines = 3,
                maxLines = 5,
                modifier = Modifier.fillMaxWidth().testTag("upload_description_input"),
            )

            ExposedDropdownMenuBox(
                expanded = categoryExpanded,
                onExpandedChange = { if (!isBusy) categoryExpanded = !categoryExpanded },
            ) {
                OutlinedTextField(
                    value = category,
                    onValueChange = {},
                    readOnly = true,
                    enabled = !isBusy,
                    label = { Text("Category") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = categoryExpanded) },
                    modifier = Modifier.menuAnchor().fillMaxWidth().testTag("upload_category_dropdown"),
                )
                ExposedDropdownMenu(
                    expanded = categoryExpanded,
                    onDismissRequest = { categoryExpanded = false },
                ) {
                    VyroConstants.CATEGORIES.forEach { cat ->
                        DropdownMenuItem(
                            text = { Text(cat) },
                            onClick = {
                                category = cat
                                categoryExpanded = false
                            },
                        )
                    }
                }
            }

            OutlinedTextField(
                value = tagsInput,
                onValueChange = { tagsInput = it.take(300) },
                enabled = !isBusy,
                label = { Text("Tags (comma separated, max 10)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Visibility", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("PUBLIC", "UNLISTED", "PRIVATE").forEach { vis ->
                        FilterChip(
                            selected = visibility == vis,
                            enabled = !isBusy,
                            onClick = { visibility = vis },
                            label = { Text(vis.lowercase().replaceFirstChar { it.uppercase() }) },
                            modifier = Modifier.testTag("visibility_${vis.lowercase()}"),
                        )
                    }
                }
                Text(
                    text = when (visibility) {
                        "PUBLIC" -> "Visible in Home, Shorts, Search, and channel pages to signed-in users."
                        "UNLISTED" -> "Hidden from feeds and search; accessible only by direct share link."
                        else -> "Strictly private to your account in both Firestore and Storage."
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            OutlinedTextField(
                value = durationInput,
                onValueChange = { durationInput = it.filter { ch -> ch.isDigit() }.take(5) },
                enabled = !isBusy,
                label = { Text("Duration (seconds)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = captionText,
                onValueChange = { captionText = it.take(5000) },
                enabled = !isBusy,
                label = { Text("Optional Captions / Subtitles text") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth(),
            )

            // Live Upload Progress
            if (uploadingState != null) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = uploadingState.stage,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = "${uploadingState.percent}%",
                                style = MaterialTheme.typography.titleSmall,
                                color = VyroEmerald,
                            )
                        }
                        if (uploadingState.totalBytes > 0L) {
                            LinearProgressIndicator(
                                progress = { (uploadingState.percent / 100f).coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                                color = VyroCrimson,
                            )
                            Text(
                                text = "${formatMegabytes(uploadingState.bytesTransferred)} / ${formatMegabytes(uploadingState.totalBytes)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else {
                            LinearProgressIndicator(
                                modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                                color = VyroCrimson,
                            )
                        }
                        OutlinedButton(
                            onClick = onCancelUpload,
                            modifier = Modifier.align(Alignment.End).testTag("cancel_upload_button"),
                        ) {
                            Text("Cancel Upload")
                        }
                    }
                }
            }

            if (isSavingDraft) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = VyroPurple)
            }

            // Error + Retry Banner
            val activeError = errorState?.message ?: draftError
            if (activeError != null) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = VyroCrimson.copy(alpha = 0.14f),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = activeError,
                            color = VyroCrimson,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            OutlinedButton(
                                onClick = { startUpload() },
                                modifier = Modifier.testTag("retry_upload_button"),
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = "Retry", modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Retry Upload")
                            }
                            if (errorState?.bucketMissing == true && pickedVideoUri != null) {
                                OutlinedButton(
                                    onClick = { saveOfflineDraft() },
                                    modifier = Modifier.testTag("save_draft_fallback_button"),
                                ) {
                                    Text("Save Private Draft")
                                }
                            }
                        }
                    }
                }
            }

            VyroGradientButton(
                text = when {
                    uploadingState != null -> "Uploading (${uploadingState.percent}%)..."
                    isSavingDraft -> "Saving Draft..."
                    hasExplicitHttps -> "Publish Stream"
                    pickedVideoUri != null -> "Upload & Publish"
                    else -> "Pick Video or Add URL"
                },
                enabled = !isBusy && title.trim().length >= 2 && hasValidMedia,
                onClick = { startUpload() },
                modifier = Modifier.fillMaxWidth().testTag("submit_upload_button"),
            )

            if (pickedVideoUri != null && !hasExplicitHttps && !isBusy) {
                OutlinedButton(
                    onClick = { saveOfflineDraft() },
                    enabled = title.trim().length >= 2,
                    modifier = Modifier.fillMaxWidth().testTag("save_local_draft_button"),
                ) {
                    Text("Save as Private Local Draft Instead")
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}
