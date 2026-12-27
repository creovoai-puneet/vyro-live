package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.collectAsState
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
import com.example.data.BlockedUserEntry
import com.example.data.ContentReport
import com.example.data.VyroConstants
import com.example.ui.components.ReportDialog
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.VyroCrimson
import com.example.ui.theme.VyroEmerald
import com.example.ui.theme.VyroPurple

@Composable
fun PremiumScreen(onBack: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val activity = context as? android.app.Activity
    val billingManager = remember { com.example.billing.VyroBillingManager(context) }
    val billingState by billingManager.state.collectAsState()

    androidx.compose.runtime.DisposableEffect(Unit) {
        billingManager.startConnection()
        onDispose { billingManager.endConnection() }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") }
            Text("VYRO Premium", style = MaterialTheme.typography.titleLarge)
        }
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.WorkspacePremium, contentDescription = null, tint = VyroPurple)
                            Text(
                                if (VyroConstants.LIVE_PAYMENTS_ENABLED && !VyroConstants.TEST_MODE) "LIVE BILLING • TEST MODE OFF" else "BILLING SETUP",
                                style = MaterialTheme.typography.labelSmall,
                                color = VyroEmerald,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Text("Ad-Free Global Streaming", style = MaterialTheme.typography.headlineMedium)
                        listOf(
                            "Ad-free viewing across videos and Shorts",
                            "Background audio & PiP-ready Media3 architecture",
                            "Priority HD adaptive streaming profiles",
                            "Manage or cancel anytime via Google Play",
                        ).forEach { benefit ->
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = VyroEmerald)
                                Text(benefit, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            }
            item {
                Surface(shape = RoundedCornerShape(16.dp), color = VyroPurple.copy(alpha = 0.14f), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            billingState.livePriceLabel?.let { "Google Play Subscription — $it / month" }
                                ?: "Google Play Subscription (${VyroConstants.PREMIUM_PRODUCT_ID})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(billingState.statusMessage, style = MaterialTheme.typography.bodyMedium)
                        Button(
                            onClick = {
                                if (activity != null) {
                                    billingManager.launchSubscriptionFlow(activity)
                                }
                            },
                            enabled = !billingState.isSubscribed,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                when {
                                    billingState.isSubscribed -> "VYRO Premium Active"
                                    billingState.livePriceLabel != null -> "Subscribe (${billingState.livePriceLabel})"
                                    else -> "Subscribe via Google Play"
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun InfrastructureAndAdsScreen(onBack: () -> Unit) {
    Column(modifier = Modifier.fillMaxSize()) {
        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") }
            Text("Streaming & Ads Setup", style = MaterialTheme.typography.titleLarge)
        }
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                InfoSectionCard(
                    title = "Production Payment & Ad Status",
                    lines = listOf(
                        "Live Payments: ${if (VyroConstants.LIVE_PAYMENTS_ENABLED) "ENABLED (Google Play Billing v7)" else "DISABLED"}",
                        "Test Mode: ${if (VyroConstants.TEST_MODE) "ON" else "OFF (Production Build)"}",
                        "Test Ad Units: ${if (VyroConstants.USE_TEST_AD_UNITS) "ON" else "OFF — Real AdMob IDs required before enabling ads"}",
                        "Subscription Product ID: ${VyroConstants.PREMIUM_PRODUCT_ID}",
                    ),
                )
            }
            item {
                InfoSectionCard(
                    title = "Global Video Pipeline Architecture",
                    lines = listOf(
                        "1. Upload: Resumable Firebase Storage / Cloudflare R2 & B2 signed URL upload.",
                        "2. Transcoding: Cloud Run / FFmpeg worker producing multi-bitrate HLS (.m3u8) & DASH (.mpd).",
                        "3. Thumbnails: Automated frame extraction + WebP optimization.",
                        "4. Delivery: Global CDN edge caching with signed URLs.",
                        "5. Security & Anti-Fraud: Firebase App Check + server-side view deduplication & rate limits.",
                    ),
                )
            }
        }
    }
}

@Composable
private fun InfoSectionCard(title: String, lines: List<String>) {
    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            lines.forEach { line ->
                Text(line, style = MaterialTheme.typography.bodyMedium.copy(fontFamily = if (line.contains("ca-app-pub")) JetBrainsMonoFontFamily else MaterialTheme.typography.bodyMedium.fontFamily))
            }
        }
    }
}

@Composable
fun AdminModerationScreen(
    isAdmin: Boolean,
    reports: List<ContentReport>,
    onBack: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") }
            Text("Admin & Moderation", style = MaterialTheme.typography.titleLarge)
        }
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.AdminPanelSettings, contentDescription = null, tint = if (isAdmin) VyroEmerald else VyroPurple)
                            Text(
                                if (isAdmin) "Verified Admin Role Active" else "Restricted — Server Role Required",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Text(
                            if (isAdmin) {
                                "Your verified session matches server-side admin access rules. Full user suspension, copyright takedown, and payout approval workflows should execute via secured Admin SDK / Cloud Functions."
                            } else {
                                "Admin privileges are verified strictly by Firestore Security Rules (/admins/{uid} or verified owner account) — never by client-side flags."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            item { Text("Submitted Reports (${reports.size})", style = MaterialTheme.typography.titleLarge) }
            if (reports.isEmpty()) {
                item { Text("No reports filed yet.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            } else {
                items(reports, key = { it.id }) { rep ->
                    Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text("${rep.targetType} • ${rep.status}", style = MaterialTheme.typography.labelSmall, color = VyroCrimson)
                            Text(rep.reason, style = MaterialTheme.typography.titleMedium)
                            if (rep.details.isNotBlank()) Text(rep.details, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun LegalAndSafetyScreen(
    restrictedMode: Boolean,
    blockedUsers: List<BlockedUserEntry>,
    onBack: () -> Unit,
    onToggleRestricted: (Boolean) -> Unit,
    onUnblockUser: (String) -> Unit,
    onSubmitCopyright: (targetId: String, reason: String, details: String) -> Unit,
    onDeleteAccount: () -> Unit,
) {
    var showCopyright by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var copyrightTarget by remember { mutableStateOf("") }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") }
            Text("Legal & Safety", style = MaterialTheme.typography.titleLarge)
        }
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Restricted Mode", style = MaterialTheme.typography.titleMedium)
                            Text("Age-appropriate content filtering preference", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = restrictedMode, onCheckedChange = onToggleRestricted)
                    }
                }
            }
            item {
                InfoSectionCard(
                    title = "Policies & Developer",
                    lines = listOf(
                        "Developer: ${VyroConstants.DEVELOPER_NAME}",
                        "Privacy Policy: ${VyroConstants.PRIVACY_POLICY_URL}",
                        "Terms of Service: ${VyroConstants.TERMS_URL}",
                        "Support: ${VyroConstants.SUPPORT_EMAIL}",
                    ),
                )
            }
            item {
                OutlinedButton(
                    onClick = { showCopyright = true },
                    modifier = Modifier.fillMaxWidth().testTag("copyright_complaint_button"),
                ) {
                    Icon(Icons.Rounded.Security, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("File Copyright Complaint")
                }
            }
            item { Text("Blocked Users (${blockedUsers.size})", style = MaterialTheme.typography.titleMedium) }
            items(blockedUsers, key = { it.id }) { b ->
                Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(b.blockedName.ifEmpty { b.blockedUid }, style = MaterialTheme.typography.titleMedium)
                        TextButton(onClick = { onUnblockUser(b.blockedUid) }) { Text("Unblock") }
                    }
                }
            }
            item {
                Spacer(modifier = Modifier.height(6.dp))
                Button(
                    onClick = { showDeleteConfirm = true },
                    colors = ButtonDefaults.buttonColors(containerColor = VyroCrimson),
                    modifier = Modifier.fillMaxWidth().testTag("delete_account_button"),
                ) {
                    Icon(Icons.Rounded.DeleteForever, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Delete Account Data")
                }
            }
        }
    }

    if (showCopyright) {
        AlertDialog(
            onDismissRequest = { showCopyright = false },
            title = { Text("Copyright Complaint") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = copyrightTarget, onValueChange = { copyrightTarget = it.take(128) }, label = { Text("Video or Channel ID") })
                    Text("Submit a formal takedown notice for moderation review.", style = MaterialTheme.typography.bodyMedium)
                }
            },
            confirmButton = {
                TextButton(
                    enabled = copyrightTarget.isNotBlank(),
                    onClick = {
                        onSubmitCopyright(copyrightTarget.trim(), "Copyright infringement", "Submitted via VYRO Legal & Safety")
                        copyrightTarget = ""
                        showCopyright = false
                    },
                ) { Text("Submit") }
            },
            dismissButton = { TextButton(onClick = { showCopyright = false }) { Text("Cancel") } },
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete your VYRO data?") },
            text = { Text("This deletes your Firestore profile and channel metadata and signs you out. Complete Firebase Auth account deletion may require re-authentication in production.") },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteConfirm = false
                    onDeleteAccount()
                }) { Text("Delete", color = VyroCrimson) }
            },
            dismissButton = { TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") } },
        )
    }
}

@Composable
fun LanguagePickerDialog(
    selectedCode: String,
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Select Language") },
        text = {
            Column {
                VyroConstants.LANGUAGES.forEach { lang ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(lang.code) }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = selectedCode == lang.code, onClick = { onSelect(lang.code) })
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(lang.nativeName, style = MaterialTheme.typography.titleMedium)
                            Text(lang.englishName, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}
