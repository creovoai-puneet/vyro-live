package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MonetizationOn
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.Channel
import com.example.data.MonetizationApplication
import com.example.data.PayoutProfile
import com.example.data.VideoItem
import com.example.data.VyroConstants
import com.example.ui.components.VyroGradientButton
import com.example.ui.components.formatCompactCount
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.VyroCrimson
import com.example.ui.theme.VyroEmerald
import com.example.ui.theme.VyroPurple
import java.util.Locale

@Composable
fun CreatorStudioScreen(
    channel: Channel?,
    myVideos: List<VideoItem>,
    onBack: () -> Unit,
    onUploadClick: () -> Unit,
    onMonetizationClick: () -> Unit,
    onVideoClick: (VideoItem) -> Unit,
    onDeleteVideo: (VideoItem) -> Unit,
) {
    val totalViews = remember(myVideos) { myVideos.sumOf { it.viewCount } }
    val shortsCount = remember(myVideos) { myVideos.count { it.videoFormat == "SHORT" } }
    val watchHours = (channel?.totalWatchMinutes ?: 0L) / 60L
    val subscribers = channel?.subscriberCount ?: 0L
    var pendingDelete by remember { mutableStateOf<VideoItem?>(null) }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") }
            Text("Creator Studio", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            IconButton(onClick = onUploadClick) { Icon(Icons.Rounded.Upload, contentDescription = "Upload") }
        }

        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Text(channel?.name ?: "Your Studio", style = MaterialTheme.typography.headlineMedium)
                Text(
                    "Live metrics aggregated strictly from your real Firestore documents.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    StudioMetricCard("Total Views", formatCompactCount(totalViews), Modifier.weight(1f))
                    StudioMetricCard("Subscribers", formatCompactCount(subscribers), Modifier.weight(1f))
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    StudioMetricCard("Watch Hours", watchHours.toString(), Modifier.weight(1f))
                    StudioMetricCard("Uploads / Shorts", "${myVideos.size} / $shortsCount", Modifier.weight(1f))
                }
            }
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.MonetizationOn, contentDescription = null, tint = VyroEmerald)
                            Text("Estimated Earnings", style = MaterialTheme.typography.titleMedium)
                        }
                        Text(
                            text = "$0.00",
                            style = MaterialTheme.typography.displayMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = VyroEmerald,
                        )
                        Text(
                            text = "Status: ${channel?.monetizationStatus ?: "NOT_APPLIED"} • Revenue updates only after verified Google AdMob payouts are received server-side (70% creator / 30% platform).",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        VyroGradientButton(
                            text = "Open Monetization",
                            onClick = onMonetizationClick,
                            modifier = Modifier.fillMaxWidth().testTag("studio_monetization_button"),
                        )
                    }
                }
            }

            item {
                Text("Payment History", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 6.dp))
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                ) {
                    Text(
                        "No verified payouts recorded yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }

            item {
                Text("Your Content (${myVideos.size})", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 6.dp))
            }
            items(myVideos.sortedByDescending { it.createdAt?.seconds ?: 0L }, key = { it.id }) { v ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(v.title, style = MaterialTheme.typography.titleMedium)
                            val sizeNote = if (v.fileSizeBytes > 0L) {
                                " • ${String.format(Locale.US, "%.1f MB", v.fileSizeBytes / (1024.0 * 1024.0))}"
                            } else ""
                            Text(
                                "${v.videoFormat} • ${v.processingStatus} • ${v.visibility} • ${formatCompactCount(v.viewCount)} views$sizeNote",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Row {
                            TextButton(onClick = { onVideoClick(v) }) { Text("Open") }
                            IconButton(onClick = { pendingDelete = v }) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Delete video", tint = VyroCrimson)
                            }
                        }
                    }
                }
            }
        }
    }

    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Delete \"${target.title}\"?") },
            text = { Text("This removes the video metadata record and any linked cloud media from Firebase Storage.") },
            confirmButton = {
                TextButton(onClick = { onDeleteVideo(target); pendingDelete = null }) {
                    Text("Delete", color = VyroCrimson)
                }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("Cancel") } },
        )
    }
}

@Composable
fun MonetizationScreen(
    channel: Channel?,
    application: MonetizationApplication?,
    payoutProfile: PayoutProfile?,
    onBack: () -> Unit,
    onSubmitApplication: (
        payoutType: String,
        holderName: String,
        upiId: String?,
        bankName: String?,
        accountLast4: String?,
        ifscOrSwift: String?,
        country: String,
    ) -> Unit,
) {
    val subs = channel?.subscriberCount ?: 0L
    val watchHours = (channel?.totalWatchMinutes ?: 0L) / 60L
    val subProgress = (subs.toFloat() / VyroConstants.ELIGIBILITY_SUBSCRIBERS.toFloat()).coerceIn(0f, 1f)
    val hourProgress = (watchHours.toFloat() / VyroConstants.ELIGIBILITY_WATCH_HOURS.toFloat()).coerceIn(0f, 1f)

    var payoutType by remember(payoutProfile) { mutableStateOf(payoutProfile?.payoutType ?: "UPI") }
    var holderName by remember(payoutProfile) { mutableStateOf(payoutProfile?.accountHolderName ?: "") }
    var upiId by remember(payoutProfile) { mutableStateOf(payoutProfile?.upiId ?: "") }
    var bankName by remember(payoutProfile) { mutableStateOf(payoutProfile?.bankName ?: "") }
    var accountLast4 by remember(payoutProfile) { mutableStateOf(payoutProfile?.accountLast4 ?: "") }
    var ifsc by remember(payoutProfile) { mutableStateOf(payoutProfile?.ifscOrSwift ?: "") }
    var country by remember(payoutProfile) { mutableStateOf(payoutProfile?.country ?: "India") }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") }
            Text("Creator Monetization", style = MaterialTheme.typography.titleLarge)
        }

        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            item {
                Column(modifier = Modifier.fillMaxWidth().widthIn(max = 600.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Revenue Sharing Model", style = MaterialTheme.typography.titleLarge)
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Eligible Creator Share", style = MaterialTheme.typography.bodyLarge)
                                Text("70%", style = MaterialTheme.typography.titleLarge.copy(fontFamily = JetBrainsMonoFontFamily), color = VyroEmerald)
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Platform Share", style = MaterialTheme.typography.bodyLarge)
                                Text("30%", style = MaterialTheme.typography.titleLarge.copy(fontFamily = JetBrainsMonoFontFamily), color = VyroPurple)
                            }
                            Text(
                                "Creators do not accrue earnings until monetization is approved by an admin and verified ad revenue is settled.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Eligibility Progress", style = MaterialTheme.typography.titleLarge)
                            Text("Subscribers: $subs / ${VyroConstants.ELIGIBILITY_SUBSCRIBERS}", style = MaterialTheme.typography.bodyMedium)
                            LinearProgressIndicator(progress = { subProgress }, modifier = Modifier.fillMaxWidth(), color = VyroCrimson)
                            Text("Public Watch Hours: $watchHours / ${VyroConstants.ELIGIBILITY_WATCH_HOURS}", style = MaterialTheme.typography.bodyMedium)
                            LinearProgressIndicator(progress = { hourProgress }, modifier = Modifier.fillMaxWidth(), color = VyroPurple)
                            Text(
                                "Application Status: ${application?.status ?: "NOT_APPLIED"}",
                                style = MaterialTheme.typography.labelLarge,
                                color = VyroEmerald,
                            )
                        }
                    }

                    Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Rounded.AccountBalance, contentDescription = null, tint = VyroPurple)
                                Text("Payout Details (Owner-Only PII)", style = MaterialTheme.typography.titleMedium)
                            }
                            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                listOf("UPI", "BANK").forEachIndexed { i, type ->
                                    SegmentedButton(
                                        selected = payoutType == type,
                                        onClick = { payoutType = type },
                                        shape = SegmentedButtonDefaults.itemShape(i, 2),
                                    ) { Text(type) }
                                }
                            }
                            OutlinedTextField(value = holderName, onValueChange = { holderName = it.take(80) }, label = { Text("Account Holder Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(value = country, onValueChange = { country = it.take(60) }, label = { Text("Country") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            if (payoutType == "UPI") {
                                OutlinedTextField(value = upiId, onValueChange = { upiId = it.take(120) }, label = { Text("UPI ID (e.g. name@bank)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            } else {
                                OutlinedTextField(value = bankName, onValueChange = { bankName = it.take(100) }, label = { Text("Bank Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                                OutlinedTextField(value = accountLast4, onValueChange = { accountLast4 = it.filter { c -> c.isDigit() }.take(4) }, label = { Text("Account Last 4 Digits (never enter full number)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                                OutlinedTextField(value = ifsc, onValueChange = { ifsc = it.take(30) }, label = { Text("IFSC / SWIFT Code") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            }
                            VyroGradientButton(
                                text = if (application == null) "Submit Monetization Application" else "Update Payout Profile",
                                enabled = holderName.trim().length >= 2 && country.trim().length >= 2,
                                onClick = {
                                    onSubmitApplication(
                                        payoutType,
                                        holderName,
                                        upiId.takeIf { payoutType == "UPI" },
                                        bankName.takeIf { payoutType == "BANK" },
                                        accountLast4.takeIf { payoutType == "BANK" },
                                        ifsc.takeIf { payoutType == "BANK" },
                                        country,
                                    )
                                },
                                modifier = Modifier.fillMaxWidth().testTag("apply_monetization_button"),
                            )
                        }
                    }

                    // Withdrawal gate
                    Surface(shape = RoundedCornerShape(16.dp), color = VyroPurple.copy(alpha = 0.12f), modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Rounded.Info, contentDescription = null, tint = VyroPurple)
                                Text(
                                    "Minimum Withdrawal: $${String.format(Locale.US, "%.2f", VyroConstants.MIN_WITHDRAWAL_USD)}",
                                    style = MaterialTheme.typography.titleMedium,
                                )
                            }
                            Text("Verified Balance: $0.00. Withdrawals remain disabled until verified AdMob earnings meet the threshold.", style = MaterialTheme.typography.bodyMedium)
                            OutlinedButton(onClick = {}, enabled = false, modifier = Modifier.fillMaxWidth()) {
                                Text("Withdraw Funds (Threshold Not Met)")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StudioMetricCard(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.headlineMedium.copy(fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold))
        }
    }
}
