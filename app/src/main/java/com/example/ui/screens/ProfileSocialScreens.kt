package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.example.data.local.GameSpeed
import com.example.data.local.GraphicsQuality
import com.example.data.remote.AuthHelper
import com.example.data.remote.UiState
import com.example.distribution.AppDistributionHelper
import com.example.distribution.ManifestCheckState
import com.example.distribution.RemoteUpdateManager
import com.example.game.audio.SoundTheme
import com.example.game.engine.BoardTheme
import com.example.ui.components.GameStatusBadge
import com.example.ui.components.GoogleSignInCard
import com.example.ui.components.ObsidianBoardCard
import com.example.ui.components.PrivateDistributionContent
import com.example.ui.theme.AmberGold
import com.example.ui.theme.BrassBorder
import com.example.ui.theme.CoralCrimson
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldMint
import com.example.ui.theme.MidnightObsidian
import com.example.ui.theme.RoyalIndigo
import com.example.ui.theme.SlateElevated
import com.example.ui.theme.SlateSurface
import com.example.ui.viewmodel.CloudSessionViewModel
import com.example.ui.viewmodel.OfflineAppViewModel
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
fun ProfileScreen(
    offlineVm: OfflineAppViewModel,
    cloudVm: CloudSessionViewModel?,
    onBack: () -> Unit
) {
    Scaffold(
        containerColor = MidnightObsidian,
        topBar = { SimpleTopBar("Player Profile & Stats", onBack) }
    ) { padding ->
        ProfileContent(
            offlineVm = offlineVm,
            cloudVm = cloudVm,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .navigationBarsPadding()
        )
    }
}

@Composable
fun ProfileContent(
    offlineVm: OfflineAppViewModel,
    cloudVm: CloudSessionViewModel?,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val guest by offlineVm.guestProfile.collectAsStateWithLifecycle()
    val localMatches by offlineVm.localMatches.collectAsStateWithLifecycle()

    val cloudProfileState = cloudVm?.userProfile?.collectAsStateWithLifecycle()?.value
    val cloudProfile = (cloudProfileState as? UiState.Success)?.data
    val cloudBanner = cloudVm?.statusBanner?.collectAsStateWithLifecycle()?.value

    var editingName by remember(cloudProfile?.username, guest?.username) {
        mutableStateOf(cloudProfile?.username ?: guest?.username ?: "Guest Adventurer")
    }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (!cloudBanner.isNullOrBlank()) {
            Surface(color = SlateSurface, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                Text(cloudBanner, color = AmberGold, modifier = Modifier.padding(12.dp))
            }
        }

        if (cloudVm == null) {
            GoogleSignInCard(
                title = "Link Account & Claim Unique Player ID",
                subtitle = "Sign in with Google to receive your permanent SNL-XXXXXXXX Player ID, back up guest progress, and unlock online ranked play."
            )
        } else if (cloudProfile != null) {
            ObsidianBoardCard(accent = EmeraldMint, elevated = true) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Verified Cloud Account", style = MaterialTheme.typography.titleMedium, color = EmeraldMint)
                    GameStatusBadge("CLOUD SYNCED", accent = EmeraldMint)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                        Column {
                            Text("Public Player ID", style = MaterialTheme.typography.labelSmall)
                            Text(cloudProfile.publicPlayerId, style = MaterialTheme.typography.headlineSmall, color = AmberGold)
                        }
                        Row {
                            IconButton(onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("Player ID", cloudProfile.publicPlayerId))
                            }) {
                                Icon(Icons.Default.ContentCopy, contentDescription = "Copy public ID")
                            }
                            IconButton(onClick = {
                                val share = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, "Add me in Snakes & Ladders! My ID: ${cloudProfile.publicPlayerId}")
                                }
                                context.startActivity(Intent.createChooser(share, "Share Player ID"))
                            }) {
                                Icon(Icons.Default.Share, contentDescription = "Share public ID")
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { cloudVm.syncOfflineQueue() }, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Sync Offline")
                        }
                        OutlinedButton(
                            onClick = { showDeleteConfirm = true },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Delete Account", color = CoralCrimson)
                        }
                    }
            }
        }

        ObsidianBoardCard(accent = BrassBorder) {
                Text("Display Name", style = MaterialTheme.typography.titleMedium, color = AmberGold)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = editingName,
                        onValueChange = { editingName = it.take(30) },
                        label = { Text("Player Name") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(onClick = {
                        offlineVm.updateGuestCustomization(username = editingName)
                        if (cloudVm != null && cloudProfile != null) {
                            cloudVm.updateCloudProfile(
                                username = editingName,
                                avatarId = guest?.avatarId ?: cloudProfile.avatarId,
                                titleId = guest?.titleId ?: cloudProfile.titleId,
                                themeId = guest?.selectedTheme ?: cloudProfile.selectedTheme,
                                pieceId = guest?.selectedPiece ?: cloudProfile.selectedPiece,
                                diceSkinId = guest?.selectedDiceSkin ?: cloudProfile.selectedDiceSkin
                            )
                        }
                    }) {
                        Text("Save")
                    }
                }
        }

        val g = guest
        val totalGames = g?.totalGames ?: 0
        val wins = g?.wins ?: 0
        val winRate = if (totalGames > 0) (wins * 100) / totalGames else 0
        val avgRoll = if ((g?.totalDiceRolls ?: 0) > 0) {
            String.format(Locale.US, "%.2f", (g!!.sumDiceRolls.toFloat() / g.totalDiceRolls))
        } else "0.00"

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatTile("Matches", "$totalGames", ElectricCyan, Modifier.weight(1f))
            StatTile("Win Rate", "$winRate%", EmeraldMint, Modifier.weight(1f))
            StatTile("Coins", "${g?.coins ?: 0}", AmberGold, Modifier.weight(1f))
        }

        ObsidianBoardCard(accent = ElectricCyan) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Career Details", style = MaterialTheme.typography.titleMedium, color = ElectricCyan)
                GameStatusBadge("LVL ${g?.playerLevel ?: 1}", accent = AmberGold)
            }
            Text("Total Dice Rolls: ${g?.totalDiceRolls ?: 0} • Avg Roll: $avgRoll", style = MaterialTheme.typography.bodyMedium)
            Text("Best Streak: ${g?.longestWinStreak ?: 0} • Current: ${g?.currentWinStreak ?: 0}", style = MaterialTheme.typography.bodyMedium)
            Text("Best Comeback: ${g?.bestComeback ?: 0} tiles • Favorite: ${g?.favoriteMode ?: "OFFLINE_AI"}", style = MaterialTheme.typography.bodyMedium)
        }

        Text("Recent Match History", style = MaterialTheme.typography.titleMedium)
        if (localMatches.isEmpty()) {
            Text("No completed matches yet. Play a match to build your history!", color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            localMatches.take(15).forEach { m ->
                Card(colors = CardDefaults.cardColors(containerColor = RoyalIndigo), modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "${m.result} • ${m.gameMode} (${m.boardSize} tiles)",
                                fontWeight = FontWeight.Bold,
                                color = if (m.result == "WIN") EmeraldMint else CoralCrimson
                            )
                            Text("${m.playersSummary} • ${m.turns} turns", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                text = if (m.verifiedRanked) "Verified Online Ranked" else "Local Match" + if (m.syncedToCloud) " • Synced" else "",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (m.verifiedRanked) ElectricCyan else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text("+${m.rewardsEarned} XP", color = AmberGold, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    if (showDeleteConfirm && cloudVm != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete Cloud Account?") },
            text = { Text("This permanently deletes your cloud profile, leaderboard entry, and friend records. Local offline stats remain on device.") },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        cloudVm.deleteAccount {
                            AuthHelper.signOut(credentialManager, scope)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CoralCrimson)
                ) { Text("Delete Permanently") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun StatTile(label: String, value: String, accent: Color, modifier: Modifier = Modifier) {
    Card(
        colors = CardDefaults.cardColors(containerColor = SlateElevated),
        shape = RoundedCornerShape(16.dp),
        modifier = modifier.border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(value, style = MaterialTheme.typography.headlineSmall, color = accent, fontWeight = FontWeight.Bold)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun LockerContent(
    offlineVm: OfflineAppViewModel,
    cloudVm: CloudSessionViewModel?,
    modifier: Modifier = Modifier,
    initialShowQuests: Boolean = false,
    showSectionTabs: Boolean = true
) {
    val guest by offlineVm.guestProfile.collectAsStateWithLifecycle()
    val cosmetics by offlineVm.cosmetics.collectAsStateWithLifecycle()
    val achievements by offlineVm.achievements.collectAsStateWithLifecycle()
    val missions by offlineVm.missions.collectAsStateWithLifecycle()
    val banner by offlineVm.bannerMessage.collectAsStateWithLifecycle()
    val cloudProfileState = cloudVm?.userProfile?.collectAsStateWithLifecycle()?.value
    val cloudProfile = (cloudProfileState as? UiState.Success)?.data
    var showQuestsTab by remember(initialShowQuests) { mutableStateOf(initialShowQuests) }

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (showSectionTabs) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = !showQuestsTab,
                    onClick = { showQuestsTab = false },
                    label = { Text("Themes & Skins") }
                )
                FilterChip(
                    selected = showQuestsTab,
                    onClick = { showQuestsTab = true },
                    label = { Text("Quests & Badges") }
                )
            }
        }

        if (!banner.isNullOrBlank()) {
            Surface(color = SlateSurface, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                Text(banner.orEmpty(), color = EmeraldMint, modifier = Modifier.padding(12.dp))
            }
        }

        if (!showQuestsTab) {
            var previewItem by remember { mutableStateOf<com.example.data.local.CosmeticItemEntity?>(null) }
            val currentCoins = guest?.coins ?: 0
            Surface(color = SlateSurface, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Earned Coins Balance", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    GameStatusBadge("$currentCoins COINS", accent = AmberGold)
                }
            }
            previewItem?.let { item ->
                val rarityColor = when (item.rarity) {
                    "LEGENDARY" -> AmberGold
                    "EPIC" -> Color(0xFFC084FC)
                    "RARE" -> ElectricCyan
                    else -> EmeraldMint
                }
                ObsidianBoardCard(accent = rarityColor, elevated = true) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.name, style = MaterialTheme.typography.titleMedium, color = rarityColor)
                            Text("${item.itemType.replace('_', ' ')} • ${item.rarity}", style = MaterialTheme.typography.labelSmall)
                        }
                        GameStatusBadge(item.rarity, accent = rarityColor)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (item.unlocked) {
                            Button(onClick = {
                                when (item.itemType) {
                                    "DICE_SKIN" -> offlineVm.updateGuestCustomization(diceSkinId = item.itemId)
                                    "PIECE_SKIN" -> offlineVm.updateGuestCustomization(pieceId = item.itemId)
                                    "AVATAR" -> offlineVm.updateGuestCustomization(avatarId = item.itemId)
                                    "TITLE" -> offlineVm.updateGuestCustomization(titleId = item.itemId)
                                    "PROFILE_FRAME" -> offlineVm.updateGuestCustomization(frameId = item.itemId)
                                    "MOVEMENT_TRAIL" -> offlineVm.updateGuestCustomization(trailId = item.itemId)
                                }
                                previewItem = null
                            }) { Text(if (item.selected) "Equipped" else "Equip Now") }
                        } else if (item.coinCost > 0) {
                            Button(
                                enabled = currentCoins >= item.coinCost,
                                onClick = {
                                    offlineVm.unlockCosmeticWithCoins(item.itemId)
                                    previewItem = null
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = AmberGold)
                            ) { Text("Unlock (${item.coinCost} Coins)", color = MidnightObsidian, fontWeight = FontWeight.Bold) }
                        } else {
                            Text("Reach Level ${item.unlockLevel} to unlock", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        OutlinedButton(onClick = { previewItem = null }) { Text("Close") }
                    }
                }
            }
            ObsidianBoardCard(accent = BrassBorder) {
                    Text("Board Themes", style = MaterialTheme.typography.titleMedium, color = AmberGold)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        BoardTheme.entries.forEach { t ->
                            FilterChip(
                                selected = (guest?.selectedTheme ?: "CLASSIC_WOOD") == t.name,
                                onClick = {
                                    offlineVm.updateGuestCustomization(themeId = t.name)
                                    if (cloudVm != null && cloudProfile != null) {
                                        cloudVm.updateCloudProfile(
                                            username = guest?.username ?: cloudProfile.username,
                                            avatarId = guest?.avatarId ?: cloudProfile.avatarId,
                                            titleId = guest?.titleId ?: cloudProfile.titleId,
                                            themeId = t.name,
                                            pieceId = guest?.selectedPiece ?: cloudProfile.selectedPiece,
                                            diceSkinId = guest?.selectedDiceSkin ?: cloudProfile.selectedDiceSkin
                                        )
                                    }
                                },
                                label = { Text(t.displayName) }
                            )
                        }
                    }

                    Text("3D Dice Skins", style = MaterialTheme.typography.titleMedium, color = ElectricCyan)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        cosmetics.filter { it.itemType == "DICE_SKIN" }.forEach { item ->
                            FilterChip(
                                selected = item.selected,
                                onClick = { previewItem = item },
                                label = { Text(if (item.unlocked) "${item.name} • ${item.rarity.take(1)}" else "${item.name} (${if (item.coinCost > 0) "${item.coinCost}c" else "L${item.unlockLevel}"})") }
                            )
                        }
                    }

                    Text("Board Pieces", style = MaterialTheme.typography.titleMedium, color = EmeraldMint)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        cosmetics.filter { it.itemType == "PIECE_SKIN" }.forEach { item ->
                            FilterChip(
                                selected = item.selected,
                                onClick = { previewItem = item },
                                label = { Text(if (item.unlocked) item.name else "${item.name} (${if (item.coinCost > 0) "${item.coinCost}c" else "L${item.unlockLevel}"})") }
                            )
                        }
                    }

                    Text("Profile Frames", style = MaterialTheme.typography.titleMedium, color = Color(0xFFC084FC))
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        cosmetics.filter { it.itemType == "PROFILE_FRAME" }.forEach { item ->
                            FilterChip(
                                selected = item.selected,
                                onClick = { previewItem = item },
                                label = { Text(if (item.unlocked) item.name else "${item.name} (${item.coinCost}c)") }
                            )
                        }
                    }

                    Text("Movement Trails", style = MaterialTheme.typography.titleMedium, color = ElectricCyan)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        cosmetics.filter { it.itemType == "MOVEMENT_TRAIL" }.forEach { item ->
                            FilterChip(
                                selected = item.selected,
                                onClick = { previewItem = item },
                                label = { Text(if (item.unlocked) item.name else "${item.name} (${item.coinCost}c)") }
                            )
                        }
                    }

                    Text("Avatars & Player Titles", style = MaterialTheme.typography.titleMedium, color = AmberGold)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        cosmetics.filter { it.itemType == "AVATAR" || it.itemType == "TITLE" }.forEach { item ->
                            FilterChip(
                                selected = item.selected,
                                onClick = { previewItem = item },
                                label = { Text(if (item.unlocked) item.name else "${item.name} (L${item.unlockLevel})") }
                            )
                        }
                    }
            }
        } else {
            Text("Daily Missions (Resets Daily)", style = MaterialTheme.typography.titleMedium, color = AmberGold)
            missions.filter { !it.isWeekly }.forEach { m ->
                val done = m.progress >= m.target
                Card(colors = CardDefaults.cardColors(containerColor = RoyalIndigo), modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(m.title, fontWeight = FontWeight.Bold, color = AmberGold)
                            Text("${m.description} (${m.progress}/${m.target})", style = MaterialTheme.typography.bodyMedium)
                        }
                        if (m.claimed) {
                            Icon(Icons.Default.CheckCircle, contentDescription = "Claimed", tint = EmeraldMint)
                        } else {
                            Button(onClick = { offlineVm.claimMission(m.missionId) }, enabled = done) {
                                Text("+${m.xpReward} XP")
                            }
                        }
                    }
                }
            }
            Text("Weekly Challenges (Resets Weekly)", style = MaterialTheme.typography.titleMedium, color = ElectricCyan)
            missions.filter { it.isWeekly }.forEach { m ->
                val done = m.progress >= m.target
                Card(colors = CardDefaults.cardColors(containerColor = RoyalIndigo), modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(m.title, fontWeight = FontWeight.Bold, color = ElectricCyan)
                            Text("${m.description} (${m.progress}/${m.target})", style = MaterialTheme.typography.bodyMedium)
                        }
                        if (m.claimed) {
                            Icon(Icons.Default.CheckCircle, contentDescription = "Claimed", tint = EmeraldMint)
                        } else {
                            Button(onClick = { offlineVm.claimMission(m.missionId) }, enabled = done) {
                                Text("+${m.xpReward} XP")
                            }
                        }
                    }
                }
            }

            Text("Achievement Badges", style = MaterialTheme.typography.titleMedium, color = EmeraldMint)
            achievements.forEach { ach ->
                val ratio = (ach.progress.toFloat() / ach.target.coerceAtLeast(1)).coerceIn(0f, 1f)
                Card(
                    colors = CardDefaults.cardColors(containerColor = if (ach.unlocked) SlateSurface else RoyalIndigo),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, if (ach.unlocked) EmeraldMint.copy(alpha = 0.6f) else Color.White.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(ach.title, fontWeight = FontWeight.Bold, color = if (ach.unlocked) EmeraldMint else AmberGold)
                            Text("${ach.progress}/${ach.target}", style = MaterialTheme.typography.labelSmall)
                        }
                        Text(ach.description, style = MaterialTheme.typography.bodyMedium)
                        LinearProgressIndicator(
                            progress = { ratio },
                            color = if (ach.unlocked) EmeraldMint else AmberGold,
                            trackColor = MidnightObsidian,
                            modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(4.dp))
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun LeaderboardScreen(
    offlineVm: OfflineAppViewModel,
    cloudVm: CloudSessionViewModel?,
    onBack: () -> Unit
) {
    Scaffold(
        containerColor = MidnightObsidian,
        topBar = { SimpleTopBar("Leaderboards", onBack) }
    ) { padding ->
        LeaderboardContent(
            offlineVm = offlineVm,
            cloudVm = cloudVm,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .navigationBarsPadding()
        )
    }
}

@Composable
fun LeaderboardContent(
    offlineVm: OfflineAppViewModel,
    cloudVm: CloudSessionViewModel?,
    modifier: Modifier = Modifier
) {
    val guest by offlineVm.guestProfile.collectAsStateWithLifecycle()
    var friendsOnly by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Card(colors = CardDefaults.cardColors(containerColor = SlateSurface), shape = RoundedCornerShape(16.dp)) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Local Offline Standing (Unverified)", style = MaterialTheme.typography.titleMedium, color = AmberGold)
                Text("${guest?.username ?: "Guest"} • Level ${guest?.playerLevel ?: 1} • ${guest?.wins ?: 0} Offline Wins", style = MaterialTheme.typography.bodyMedium)
                Text("Offline matches grant XP but never inflate Verified Ranked rankings.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        if (cloudVm == null) {
            GoogleSignInCard(
                title = "Sign In for Verified Global & Friends Rankings",
                subtitle = "Global and Season 1 rankings are strictly verified from completed online matches."
            )
        } else {
            val lbState by cloudVm.leaderboard.collectAsStateWithLifecycle()
            val friendsDoc by cloudVm.friendsDoc.collectAsStateWithLifecycle()

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = !friendsOnly, onClick = { friendsOnly = false }, label = { Text("Global Season 1") })
                FilterChip(selected = friendsOnly, onClick = { friendsOnly = true }, label = { Text("Friends Only") })
            }

            when (val state = lbState) {
                is UiState.Loading -> CircularProgressIndicator()
                is UiState.Error -> Text(state.message, color = CoralCrimson)
                is UiState.Success -> {
                    val friendSet = (friendsDoc?.friendIds.orEmpty() + cloudVm.currentUserId).toSet()
                    val rows = if (friendsOnly) state.data.filter { it.userId in friendSet } else state.data
                    if (rows.isEmpty()) {
                        Text("No ranked entries yet. Finish an online match to claim Season 1 points!", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        rows.forEachIndexed { idx, entry ->
                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = if (entry.userId == cloudVm.currentUserId) SlateSurface else RoyalIndigo
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text("#${idx + 1} ${entry.username}", fontWeight = FontWeight.Bold, color = AmberGold)
                                        Text("${entry.publicPlayerId} • Lvl ${entry.playerLevel}", style = MaterialTheme.typography.labelSmall)
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text("${entry.points} pts", fontWeight = FontWeight.Bold, color = EmeraldMint)
                                        Text("${entry.wins} ranked wins", style = MaterialTheme.typography.labelSmall)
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

@Composable
fun AchievementsScreen(
    offlineVm: OfflineAppViewModel,
    onBack: () -> Unit
) {
    Scaffold(
        containerColor = MidnightObsidian,
        topBar = { SimpleTopBar("Locker & Quests", onBack) }
    ) { padding ->
        LockerContent(
            offlineVm = offlineVm,
            cloudVm = null,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .navigationBarsPadding()
        )
    }
}

@Composable
fun FriendsScreen(
    cloudVm: CloudSessionViewModel?,
    onBack: () -> Unit
) {
    Scaffold(
        containerColor = MidnightObsidian,
        topBar = { SimpleTopBar("Friends & Social", onBack) }
    ) { padding ->
        FriendsContent(
            cloudVm = cloudVm,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .navigationBarsPadding()
        )
    }
}

@Composable
fun FriendsContent(
    cloudVm: CloudSessionViewModel?,
    modifier: Modifier = Modifier
) {
    if (cloudVm == null) {
        Column(
            modifier = modifier.padding(16.dp),
            verticalArrangement = Arrangement.Center
        ) {
            GoogleSignInCard(
                title = "Sign In to Connect with Friends",
                subtitle = "Search players by their SNL-XXXXXXXX ID, send friend requests, see online status, and play together."
            )
        }
        return
    }

    val friendProfiles by cloudVm.friendProfiles.collectAsStateWithLifecycle()
    val incomingRequests by cloudVm.incomingRequests.collectAsStateWithLifecycle()
    val searchedPlayer by cloudVm.searchedPlayer.collectAsStateWithLifecycle()
    val banner by cloudVm.statusBanner.collectAsStateWithLifecycle()

    var searchQuery by remember { mutableStateOf("") }
    var reportTargetUid by remember { mutableStateOf<String?>(null) }
    var reportReason by remember { mutableStateOf("") }

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (!banner.isNullOrBlank()) {
            Surface(color = SlateSurface, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                Text(banner.orEmpty(), color = AmberGold, modifier = Modifier.padding(12.dp))
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it.uppercase().take(12) },
                label = { Text("Search ID (SNL-XXXXXXXX)") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = { cloudVm.searchByPublicId(searchQuery) }) {
                Icon(Icons.Default.Search, contentDescription = "Search player")
            }
        }

        searchedPlayer?.let { p ->
            Card(colors = CardDefaults.cardColors(containerColor = SlateSurface), modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(p.username, fontWeight = FontWeight.Bold, color = AmberGold)
                        Text("${p.publicPlayerId} • Lvl ${p.playerLevel} • ${p.wins} wins", style = MaterialTheme.typography.labelSmall)
                    }
                    Button(onClick = { cloudVm.sendFriendRequest(p.userId) }) {
                        Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Add")
                    }
                }
            }
        }

        if (incomingRequests.isNotEmpty()) {
            Text("Friend Requests", style = MaterialTheme.typography.titleMedium, color = ElectricCyan)
            incomingRequests.forEach { req ->
                Card(colors = CardDefaults.cardColors(containerColor = RoyalIndigo), modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(req.fromUsername, fontWeight = FontWeight.Bold)
                            Text(req.fromPublicId, style = MaterialTheme.typography.labelSmall)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Button(onClick = { cloudVm.respondFriendRequest(req, true) }) { Text("Accept") }
                            OutlinedButton(onClick = { cloudVm.respondFriendRequest(req, false) }) { Text("Decline") }
                        }
                    }
                }
            }
        }

        Text("Your Friends (${friendProfiles.size})", style = MaterialTheme.typography.titleMedium)
        if (friendProfiles.isEmpty()) {
            Text("Search a player's SNL-XXXXXXXX ID above to send a friend request!", color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            friendProfiles.forEach { fp ->
                Card(colors = CardDefaults.cardColors(containerColor = RoyalIndigo), modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(fp.username, fontWeight = FontWeight.Bold)
                                Text(
                                    text = if (fp.onlineStatus) "• Online" else "• Offline",
                                    color = if (fp.onlineStatus) EmeraldMint else MaterialTheme.colorScheme.onSurfaceVariant,
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                            Text("${fp.publicPlayerId} • Lvl ${fp.playerLevel} • ${fp.wins} wins", style = MaterialTheme.typography.labelSmall)
                        }
                        Row {
                            IconButton(onClick = {
                                reportTargetUid = fp.userId
                                reportReason = ""
                            }) {
                                Icon(Icons.Default.Flag, contentDescription = "Report player", tint = AmberGold)
                            }
                            IconButton(onClick = { cloudVm.blockPlayer(fp.userId) }) {
                                Icon(Icons.Default.Block, contentDescription = "Block player", tint = CoralCrimson)
                            }
                        }
                    }
                }
            }
        }
    }

    if (reportTargetUid != null) {
        AlertDialog(
            onDismissRequest = { reportTargetUid = null },
            title = { Text("Report Player") },
            text = {
                OutlinedTextField(
                    value = reportReason,
                    onValueChange = { reportReason = it.take(240) },
                    label = { Text("Reason") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    val target = reportTargetUid
                    if (target != null && reportReason.trim().length >= 3) {
                        cloudVm.reportPlayer(target, reportReason)
                        reportTargetUid = null
                    }
                }) { Text("Submit") }
            },
            dismissButton = {
                TextButton(onClick = { reportTargetUid = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
fun SettingsContent(
    offlineVm: OfflineAppViewModel,
    cloudVm: CloudSessionViewModel?,
    modifier: Modifier = Modifier,
    onOpenTutorial: (() -> Unit)? = null
) {
    val settings by offlineVm.settings.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val observedRelease = cloudVm?.latestRelease?.collectAsStateWithLifecycle()?.value
    val fetchedRelease = cloudVm?.fetchedRelease?.collectAsStateWithLifecycle()?.value
    val latestRelease = fetchedRelease ?: observedRelease
    val isCheckingUpdates = cloudVm?.isCheckingUpdates?.collectAsStateWithLifecycle()?.value ?: false
    val updateCheckBanner = cloudVm?.updateCheckBanner?.collectAsStateWithLifecycle()?.value
    var updateActionError by remember { mutableStateOf<String?>(null) }
    var showApkDialog by remember { mutableStateOf(false) }

    var manifestUrlInput by remember(settings.updateManifestUrl) {
        mutableStateOf(settings.updateManifestUrl)
    }
    var manifestState by remember { mutableStateOf<ManifestCheckState>(ManifestCheckState.Idle) }

    val hasValidUrl = latestRelease != null && latestRelease.apkUrl.startsWith("https://")
    val hasNewerBuild = latestRelease != null && latestRelease.versionCode > BuildConfig.VERSION_CODE

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        ObsidianBoardCard(accent = BrassBorder) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.MusicNote, contentDescription = null, tint = AmberGold)
                    Text("Audio & Sound Theme", style = MaterialTheme.typography.titleMedium, color = AmberGold)
                    Spacer(Modifier.weight(1f))
                    GameStatusBadge("5 THEMES", accent = ElectricCyan)
                }

                Text("Sound Theme", style = MaterialTheme.typography.labelLarge, color = ElectricCyan)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SoundTheme.entries.forEach { theme ->
                        FilterChip(
                            selected = settings.soundTheme == theme,
                            onClick = {
                                offlineVm.updateSettings { it.copy(soundTheme = theme) }
                                offlineVm.previewSoundTheme(theme)
                            },
                            label = { Text(theme.displayName) },
                            modifier = Modifier.testTag("sound_theme_${theme.name.lowercase()}")
                        )
                    }
                }
                Text(
                    text = settings.soundTheme.tagline,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Background Music")
                    Switch(
                        checked = settings.musicEnabled,
                        onCheckedChange = { enabled ->
                            offlineVm.playUiClick()
                            offlineVm.updateSettings { it.copy(musicEnabled = enabled) }
                        }
                    )
                }
                Text("Music Volume: ${(settings.musicVolume * 100).toInt()}%")
                Slider(
                    value = settings.musicVolume,
                    onValueChange = { v -> offlineVm.updateSettings { it.copy(musicVolume = v) } }
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Sound Effects")
                    Switch(
                        checked = settings.sfxEnabled,
                        onCheckedChange = { enabled ->
                            offlineVm.updateSettings { it.copy(sfxEnabled = enabled) }
                            if (enabled) offlineVm.previewSoundTheme(settings.soundTheme)
                        }
                    )
                }
                Text("SFX Volume: ${(settings.sfxVolume * 100).toInt()}%")
                Slider(
                    value = settings.sfxVolume,
                    onValueChange = { v -> offlineVm.updateSettings { it.copy(sfxVolume = v) } }
                )
        }

        ObsidianBoardCard(accent = ElectricCyan) {
                Text("Gameplay, Camera & Feel", style = MaterialTheme.typography.titleMedium, color = ElectricCyan)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Gameplay Speed", style = MaterialTheme.typography.labelLarge, color = AmberGold)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        GameSpeed.entries.forEach { speed ->
                            FilterChip(
                                selected = settings.gameSpeed == speed,
                                onClick = {
                                    offlineVm.playUiClick()
                                    offlineVm.updateSettings { it.copy(gameSpeed = speed) }
                                },
                                label = { Text(speed.displayName) },
                                modifier = Modifier.testTag("settings_speed_${speed.name.lowercase()}")
                            )
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Auto Camera Follow")
                        Text("Smoothly tracks active & sliding pieces", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(
                        checked = settings.autoCameraTracking,
                        onCheckedChange = { cam ->
                            offlineVm.playUiClick()
                            offlineVm.updateSettings { it.copy(autoCameraTracking = cam) }
                        }
                    )
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Reduced Motion")
                    Switch(
                        checked = settings.reducedMotion,
                        onCheckedChange = { rm ->
                            offlineVm.playUiClick()
                            offlineVm.updateSettings { it.copy(reducedMotion = rm) }
                        }
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Graphics Quality", style = MaterialTheme.typography.labelLarge, color = EmeraldMint)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        GraphicsQuality.entries.forEach { q ->
                            FilterChip(
                                selected = settings.graphicsQuality == q,
                                onClick = {
                                    offlineVm.playUiClick()
                                    offlineVm.updateSettings { it.copy(graphicsQuality = q) }
                                },
                                label = { Text(q.displayName) }
                            )
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("High Contrast Text")
                    Switch(
                        checked = settings.highContrastText,
                        onCheckedChange = { hc ->
                            offlineVm.playUiClick()
                            offlineVm.updateSettings { it.copy(highContrastText = hc) }
                        }
                    )
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Colorblind Player Badges")
                    Switch(
                        checked = settings.colorblindIndicators,
                        onCheckedChange = { cb ->
                            offlineVm.playUiClick()
                            offlineVm.updateSettings { it.copy(colorblindIndicators = cb) }
                        }
                    )
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Larger Readability Text")
                    Switch(
                        checked = settings.largerText,
                        onCheckedChange = { lt ->
                            offlineVm.playUiClick()
                            offlineVm.updateSettings { it.copy(largerText = lt) }
                        }
                    )
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Haptic Vibration")
                    Switch(
                        checked = settings.hapticsEnabled,
                        onCheckedChange = { hap ->
                            offlineVm.playUiClick()
                            offlineVm.updateSettings { it.copy(hapticsEnabled = hap) }
                        }
                    )
                }
                if (onOpenTutorial != null) {
                    OutlinedButton(
                        onClick = {
                            offlineVm.playUiClick()
                            onOpenTutorial()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Replay Interactive Tutorial")
                    }
                }
        }

        // App Version & In-App Update Card (Play Creator Program compliant SHA-256 verification + ACTION_VIEW/share handoff)
        ObsidianBoardCard(
            accent = if (hasNewerBuild || manifestState is ManifestCheckState.UpdateAvailable || manifestState is ManifestCheckState.Verified) AmberGold else EmeraldMint,
            elevated = hasNewerBuild || manifestState is ManifestCheckState.UpdateAvailable || manifestState is ManifestCheckState.Verified
        ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(
                        imageVector = Icons.Default.SystemUpdate,
                        contentDescription = null,
                        tint = if (hasNewerBuild) AmberGold else EmeraldMint
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "App Updates",
                            style = MaterialTheme.typography.titleMedium,
                            color = if (hasNewerBuild) AmberGold else EmeraldMint
                        )
                        Text(
                            text = "Installed: v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                val notice = updateActionError ?: updateCheckBanner
                if (!notice.isNullOrBlank()) {
                    Surface(color = SlateSurface, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = notice,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (hasNewerBuild) AmberGold else ElectricCyan,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                if (latestRelease != null && hasNewerBuild && latestRelease.releaseNotes.isNotBlank()) {
                    Text(
                        text = "What's New in v${latestRelease.versionName}: ${latestRelease.releaseNotes}",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }

                if (cloudVm == null) {
                    Text(
                        text = "Sign in with Google to check for newer private APK updates directly from Settings.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                offlineVm.playUiClick()
                                updateActionError = null
                                cloudVm.checkForAppUpdates()
                            },
                            enabled = !isCheckingUpdates,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("check_updates_button")
                        ) {
                            if (isCheckingUpdates) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.width(8.dp))
                                Text("Checking...")
                            } else {
                                Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Check for Updates")
                            }
                        }

                        if (hasNewerBuild && hasValidUrl && latestRelease != null) {
                            Button(
                                onClick = {
                                    offlineVm.playUiClick()
                                    val ok = AppDistributionHelper.openHttpsUrl(context, latestRelease.apkUrl)
                                    if (!ok) updateActionError = "Update link is invalid."
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = AmberGold),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("update_app_button")
                            ) {
                                Icon(Icons.Default.Download, contentDescription = null, tint = MidnightObsidian, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Update (v${latestRelease.versionName})", color = MidnightObsidian, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                // Online Remote JSON Manifest Check (HTTPS + SHA-256 checksum verification)
                Spacer(Modifier.height(4.dp))
                Surface(
                    color = MidnightObsidian.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, BrassBorder.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Remote Update Manifest",
                                style = MaterialTheme.typography.labelLarge,
                                color = AmberGold,
                                fontWeight = FontWeight.Bold
                            )
                            GameStatusBadge("SHA-256", accent = EmeraldMint)
                        }
                        Text(
                            text = "Paste your HTTPS version manifest JSON (versionCode, versionName, apkUrl, sha256, notes). Downloads are verified in app storage before handoff.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = manifestUrlInput,
                            onValueChange = { manifestUrlInput = it.take(300) },
                            label = { Text("https://.../version.json") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("manifest_url_input")
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    offlineVm.playUiClick()
                                    val trimmed = manifestUrlInput.trim()
                                    offlineVm.updateSettings { it.copy(updateManifestUrl = trimmed) }
                                    manifestState = if (trimmed.isEmpty()) {
                                        ManifestCheckState.Idle
                                    } else if (RemoteUpdateManager.validateSafeHttpsUrl(trimmed) == null) {
                                        ManifestCheckState.Error("Use a public https:// manifest URL.")
                                    } else {
                                        ManifestCheckState.Idle
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("save_manifest_url_button")
                            ) {
                                Text("Save URL")
                            }
                            Button(
                                onClick = {
                                    offlineVm.playUiClick()
                                    val url = manifestUrlInput.trim()
                                    if (url.isEmpty()) {
                                        manifestState = ManifestCheckState.Error("Enter a public https:// manifest URL first.")
                                        return@Button
                                    }
                                    offlineVm.updateSettings { it.copy(updateManifestUrl = url) }
                                    manifestState = ManifestCheckState.Checking
                                    scope.launch {
                                        val res = RemoteUpdateManager.fetchManifest(url)
                                        manifestState = res.fold(
                                            onSuccess = { manifest ->
                                                if (RemoteUpdateManager.isNewerBuild(manifest)) {
                                                    ManifestCheckState.UpdateAvailable(manifest)
                                                } else {
                                                    ManifestCheckState.UpToDate(
                                                        BuildConfig.VERSION_NAME,
                                                        BuildConfig.VERSION_CODE
                                                    )
                                                }
                                            },
                                            onFailure = { err ->
                                                ManifestCheckState.Error(err.message ?: "Unable to fetch update manifest.")
                                            }
                                        )
                                    }
                                },
                                enabled = manifestState !is ManifestCheckState.Checking && manifestState !is ManifestCheckState.Downloading,
                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldMint),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("check_manifest_button")
                            ) {
                                Text(
                                    if (manifestState is ManifestCheckState.Checking) "Checking..." else "Check Manifest",
                                    color = MidnightObsidian,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        when (val st = manifestState) {
                            is ManifestCheckState.Idle -> Unit
                            is ManifestCheckState.Checking -> {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = EmeraldMint
                                    )
                                    Text(
                                        text = "Checking remote manifest…",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            is ManifestCheckState.UpToDate -> {
                                Text(
                                    text = "Up to date (v${st.currentVersion}, build ${st.currentCode}).",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = EmeraldMint
                                )
                            }
                            is ManifestCheckState.UpdateAvailable -> {
                                Text(
                                    text = "Update found: v${st.manifest.versionName} (build ${st.manifest.versionCode})" +
                                        if (st.manifest.notes.isNotBlank()) " — ${st.manifest.notes}" else "",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = AmberGold
                                )
                                Button(
                                    onClick = {
                                        offlineVm.playUiClick()
                                        manifestState = ManifestCheckState.Downloading(st.manifest, 0f)
                                        scope.launch {
                                            val dl = RemoteUpdateManager.downloadAndVerifyApk(
                                                context = context,
                                                manifest = st.manifest,
                                                onProgress = { p ->
                                                    manifestState = ManifestCheckState.Downloading(st.manifest, p)
                                                }
                                            )
                                            manifestState = dl.fold(
                                                onSuccess = { (file, sha) ->
                                                    ManifestCheckState.Verified(st.manifest, file, sha)
                                                },
                                                onFailure = { err ->
                                                    ManifestCheckState.Error(err.message ?: "APK download or verification failed.")
                                                }
                                            )
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = AmberGold),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("download_verify_apk_button")
                                ) {
                                    Icon(Icons.Default.Download, contentDescription = null, tint = MidnightObsidian, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        "Download & Verify SHA-256",
                                        color = MidnightObsidian,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            is ManifestCheckState.Downloading -> {
                                Text(
                                    text = "Downloading v${st.manifest.versionName}: ${(st.progress * 100).toInt()}%",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ElectricCyan
                                )
                                LinearProgressIndicator(
                                    progress = { st.progress },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(4.dp)),
                                    color = AmberGold,
                                    trackColor = RoyalIndigo
                                )
                            }
                            is ManifestCheckState.Verified -> {
                                Surface(
                                    color = RoyalIndigo,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .border(1.dp, EmeraldMint.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                                ) {
                                    Column(
                                        modifier = Modifier.padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = EmeraldMint, modifier = Modifier.size(18.dp))
                                            Text(
                                                text = "Verified v${st.manifest.versionName} APK",
                                                style = MaterialTheme.typography.labelLarge,
                                                color = EmeraldMint,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                        Text(
                                            text = "SHA-256: ${st.computedSha256.take(24)}…",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = "Updates outside Google Play by opening this verified APK in your device's file/system viewer.",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Button(
                                            onClick = {
                                                offlineVm.playUiClick()
                                                val ok = RemoteUpdateManager.openVerifiedApkWithViewer(context, st.file)
                                                if (!ok) {
                                                    manifestState = ManifestCheckState.Error(
                                                        "No system viewer accepted the APK directly. Use Share APK or Open Link below."
                                                    )
                                                }
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldMint),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(48.dp)
                                                .testTag("open_verified_apk_button")
                                        ) {
                                            Text("Open Verified APK", color = MidnightObsidian, fontWeight = FontWeight.Bold)
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            OutlinedButton(
                                                onClick = {
                                                    offlineVm.playUiClick()
                                                    RemoteUpdateManager.openVerifiedReleaseInBrowser(context, st.manifest.apkUrl)
                                                },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(48.dp)
                                                    .testTag("open_verified_release_button")
                                            ) {
                                                Text("Browser Link")
                                            }
                                            OutlinedButton(
                                                onClick = {
                                                    offlineVm.playUiClick()
                                                    val ok = RemoteUpdateManager.shareVerifiedApk(
                                                        context,
                                                        st.file,
                                                        st.manifest.versionName
                                                    )
                                                    if (!ok) {
                                                        manifestState = ManifestCheckState.Error("Unable to open share sheet for verified APK.")
                                                    }
                                                },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(48.dp)
                                                    .testTag("share_verified_apk_button")
                                            ) {
                                                Text("Share APK")
                                            }
                                        }
                                    }
                                }
                            }
                            is ManifestCheckState.Error -> {
                                Text(
                                    text = st.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = CoralCrimson
                                )
                            }
                        }
                    }
                }
        }

        Button(
            onClick = {
                offlineVm.playUiClick()
                showApkDialog = true
            },
            colors = ButtonDefaults.buttonColors(containerColor = EmeraldMint),
            modifier = Modifier.fillMaxWidth().testTag("settings_share_apk_button")
        ) {
            Icon(Icons.Default.Share, contentDescription = null, tint = MidnightObsidian)
            Spacer(Modifier.width(8.dp))
            Text(
                text = if (hasNewerBuild && latestRelease != null) {
                    "Share App & Manage Release Link (v${latestRelease.versionName})"
                } else {
                    "Share App / Send APK to Friends"
                },
                color = MidnightObsidian,
                fontWeight = FontWeight.Bold
            )
        }

        if (showApkDialog) {
            AlertDialog(
                onDismissRequest = { showApkDialog = false },
                containerColor = RoyalIndigo,
                confirmButton = {
                    TextButton(onClick = { showApkDialog = false }) { Text("Close") }
                },
                text = {
                    PrivateDistributionContent(
                        cloudVm = cloudVm,
                        modifier = Modifier.fillMaxWidth().height(420.dp)
                    )
                }
            )
        }

        if (cloudVm != null) {
            Button(
                onClick = {
                    offlineVm.playUiClick()
                    cloudVm.setOfflineBeforeSignOut()
                    AuthHelper.signOut(credentialManager, scope)
                },
                colors = ButtonDefaults.buttonColors(containerColor = CoralCrimson),
                modifier = Modifier.fillMaxWidth().testTag("sign_out_button")
            ) {
                Text("Sign Out of Google Account", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun SettingsScreen(
    offlineVm: OfflineAppViewModel,
    cloudVm: CloudSessionViewModel?,
    onBack: () -> Unit,
    onOpenTutorial: (() -> Unit)? = null
) {
    Scaffold(
        containerColor = MidnightObsidian,
        topBar = { SimpleTopBar("Settings", onBack) }
    ) { padding ->
        SettingsContent(
            offlineVm = offlineVm,
            cloudVm = cloudVm,
            onOpenTutorial = onOpenTutorial,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .navigationBarsPadding()
        )
    }
}
