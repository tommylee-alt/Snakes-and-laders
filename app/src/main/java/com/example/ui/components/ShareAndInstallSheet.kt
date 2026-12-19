package com.example.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.example.data.remote.AppReleaseConfigDoc
import com.example.distribution.AppDistributionHelper
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CoralCrimson
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldMint
import com.example.ui.theme.MidnightObsidian
import com.example.ui.theme.RoyalIndigo
import com.example.ui.theme.SlateElevated
import com.example.ui.theme.SlateSurface
import com.example.ui.viewmodel.CloudSessionViewModel
import kotlinx.coroutines.launch

@Composable
fun PrivateDistributionContent(
    cloudVm: CloudSessionViewModel?,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val latestRelease: AppReleaseConfigDoc? = cloudVm?.latestRelease?.collectAsStateWithLifecycle()?.value
    val cloudBanner = cloudVm?.statusBanner?.collectAsStateWithLifecycle()?.value

    var statusMsg by remember { mutableStateOf<String?>(null) }
    var versionCodeInput by remember(latestRelease?.versionCode) {
        mutableStateOf((latestRelease?.versionCode ?: BuildConfig.VERSION_CODE.toLong()).toString())
    }
    var versionNameInput by remember(latestRelease?.versionName) {
        mutableStateOf(latestRelease?.versionName ?: BuildConfig.VERSION_NAME)
    }
    var apkUrlInput by remember(latestRelease?.apkUrl) {
        mutableStateOf(latestRelease?.apkUrl.orEmpty())
    }
    var releaseNotesInput by remember(latestRelease?.releaseNotes) {
        mutableStateOf(latestRelease?.releaseNotes.orEmpty())
    }

    val hasHostedLink = latestRelease != null && latestRelease.apkUrl.startsWith("https://")
    val updateAvailable = latestRelease != null && latestRelease.versionCode > BuildConfig.VERSION_CODE && hasHostedLink
    val canEditReleaseLink = cloudVm != null && (latestRelease == null || latestRelease.ownerUid == cloudVm.currentUserId)

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = "Private APK Share & Install",
            style = MaterialTheme.typography.headlineSmall,
            color = AmberGold
        )
        Text(
            text = "Installed Version: v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE}) • No Google Play Store required.",
            style = MaterialTheme.typography.labelSmall,
            color = ElectricCyan
        )

        val displayNotice = statusMsg ?: cloudBanner
        if (!displayNotice.isNullOrBlank()) {
            Surface(color = SlateSurface, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                Text(displayNotice, color = AmberGold, modifier = Modifier.padding(12.dp))
            }
        }

        // 1. Direct APK File Sharing (Offline / Bluetooth / Telegram / WhatsApp / Nearby Share)
        Card(
            colors = CardDefaults.cardColors(containerColor = SlateElevated),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, EmeraldMint.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.Android, contentDescription = null, tint = EmeraldMint)
                    Text("Send Standalone APK Directly", style = MaterialTheme.typography.titleMedium, color = EmeraldMint)
                }
                Text(
                    "Export & send the actual APK from this phone via WhatsApp, Telegram, Bluetooth, Nearby Share, or Email. Works completely offline.",
                    style = MaterialTheme.typography.bodyMedium
                )
                Button(
                    onClick = {
                        scope.launch {
                            val res = AppDistributionHelper.shareInstalledApk(context)
                            res.onFailure { statusMsg = it.localizedMessage ?: "Could not prepare APK file" }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldMint),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("share_apk_file_button")
                ) {
                    Icon(Icons.Default.Share, contentDescription = null, tint = MidnightObsidian)
                    Spacer(Modifier.width(8.dp))
                    Text("Share APK File Now", color = MidnightObsidian, fontWeight = FontWeight.Bold)
                }
            }
        }

        // 2. Cloud Hosted Private Download Link & Update Checker
        Card(
            colors = CardDefaults.cardColors(containerColor = RoyalIndigo),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(
                    1.dp,
                    if (updateAvailable) AmberGold else ElectricCyan.copy(alpha = 0.35f),
                    RoundedCornerShape(18.dp)
                )
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(
                        imageVector = if (updateAvailable) Icons.Default.SystemUpdate else Icons.Default.Download,
                        contentDescription = null,
                        tint = if (updateAvailable) AmberGold else ElectricCyan
                    )
                    Text(
                        text = if (latestRelease != null && updateAvailable) "Newer APK Update Available (v${latestRelease.versionName})" else "Private Download Link",
                        style = MaterialTheme.typography.titleMedium,
                        color = if (updateAvailable) AmberGold else ElectricCyan
                    )
                }

                if (latestRelease != null && hasHostedLink) {
                    val url = latestRelease.apkUrl
                    if (latestRelease.releaseNotes.isNotBlank()) {
                        Text(latestRelease.releaseNotes, style = MaterialTheme.typography.bodyMedium)
                    }
                    Text(
                        text = url,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                if (!AppDistributionHelper.openHttpsUrl(context, url)) {
                                    statusMsg = "Invalid download URL."
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("download_apk_link_button")
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (updateAvailable) "Download Update" else "Open Link")
                        }
                        OutlinedButton(
                            onClick = {
                                AppDistributionHelper.shareInviteText(context, apkUrl = url)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("share_apk_link_button")
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Share Link")
                        }
                        IconButton(onClick = {
                            AppDistributionHelper.copyToClipboard(context, "APK Download Link", url)
                            statusMsg = "Download link copied!"
                        }) {
                            Icon(Icons.Default.ContentCopy, contentDescription = "Copy APK download link")
                        }
                    }
                } else {
                    Text(
                        "No private download URL is saved yet. Upload your release APK to Firebase Storage (or Google Drive / private host) and paste the HTTPS download link below to share & push updates to friends.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (canEditReleaseLink) {
                    Text("Publish / Update Private APK Link (Host Only)", style = MaterialTheme.typography.labelLarge, color = AmberGold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = versionCodeInput,
                            onValueChange = { versionCodeInput = it.filter(Char::isDigit).take(6) },
                            label = { Text("Build Code") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = versionNameInput,
                            onValueChange = { versionNameInput = it.take(16) },
                            label = { Text("Version (e.g. 2.1)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(
                        value = apkUrlInput,
                        onValueChange = { apkUrlInput = it.take(500) },
                        label = { Text("HTTPS APK Download URL (Firebase Storage / Drive)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = releaseNotesInput,
                        onValueChange = { releaseNotesInput = it.take(300) },
                        label = { Text("What's new (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            val code = versionCodeInput.toIntOrNull() ?: BuildConfig.VERSION_CODE
                            if (!apkUrlInput.trim().startsWith("https://")) {
                                statusMsg = "Please enter a valid https:// download link."
                            } else {
                                cloudVm.publishReleaseLink(code, versionNameInput, apkUrlInput, releaseNotesInput)
                                statusMsg = null
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Save Private Release Link")
                    }
                } else if (cloudVm == null) {
                    Text(
                        "Sign in with Google to sync or publish private APK update links.",
                        style = MaterialTheme.typography.labelSmall,
                        color = CoralCrimson
                    )
                }
            }
        }

        // 3. Installation Guide for Friends
        Card(
            colors = CardDefaults.cardColors(containerColor = SlateSurface),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Friend Installation Guide (Android)", style = MaterialTheme.typography.titleMedium, color = AmberGold)
                Text("1. Send your friend the APK file (Bluetooth / Telegram / WhatsApp) or your private download link.")
                Text("2. On their phone, tap the downloaded .apk file in Chrome, WhatsApp, or Files.")
                Text("3. If Android asks 'For your security, your phone isn't allowed to install unknown apps', tap Settings -> Enable 'Allow from this source'.")
                Text("4. Tap Install. Updates using the same signing key install right over the existing app without losing saved data.")
                Text("5. Open the app: play AI Offline anytime, or Sign in with Google and enter your 6-char Room Code to play together!", color = EmeraldMint)
            }
        }
    }
}
