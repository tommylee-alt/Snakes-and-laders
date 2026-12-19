package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.example.R
import com.example.data.local.AchievementEntity
import com.example.data.local.MissionEntity
import com.example.data.remote.CloudUserProfile
import com.example.game.engine.AiDifficulty
import com.example.game.engine.BoardSize
import com.example.game.engine.GameMatchState
import com.example.ui.components.BoardSizeSelector
import com.example.ui.components.GameStatusBadge
import com.example.ui.components.ObsidianBoardCard
import com.example.ui.components.PlayerPieceAvatar
import com.example.ui.components.PrivateDistributionContent
import com.example.ui.theme.AmberGold
import com.example.ui.theme.BrassBorder
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldMint
import com.example.ui.theme.MidnightObsidian
import com.example.ui.theme.ObsidianBevelHighlight
import com.example.ui.theme.RoyalIndigo
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.VioletArcane
import com.example.ui.theme.WarmGoldBright
import com.example.ui.viewmodel.CloudSessionViewModel
import com.example.ui.viewmodel.OfflineAppViewModel
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeMenuScreen(
    offlineVm: OfflineAppViewModel,
    cloudVm: CloudSessionViewModel?,
    cloudProfile: CloudUserProfile?,
    isSignedIn: Boolean,
    reducedMotion: Boolean,
    onQuickPlay: (BoardSize, AiDifficulty, Boolean) -> Unit,
    onContinueMatch: () -> Unit = {},
    onOpenLocalMulti: () -> Unit,
    onOpenBluetooth: () -> Unit,
    onOpenCustomMatch: () -> Unit
) {
    val guest by offlineVm.guestProfile.collectAsStateWithLifecycle()
    val missions by offlineVm.missions.collectAsStateWithLifecycle()
    val achievements by offlineVm.achievements.collectAsStateWithLifecycle()
    val ongoingMatch by offlineVm.matchState.collectAsStateWithLifecycle()
    val latestRelease = cloudVm?.latestRelease?.collectAsStateWithLifecycle()?.value
    val friendProfiles = cloudVm?.friendProfiles?.collectAsStateWithLifecycle()?.value.orEmpty()
    val onlineFriendsCount = friendProfiles.count { it.onlineStatus }
    val hasUpdate = latestRelease != null && latestRelease.versionCode > BuildConfig.VERSION_CODE

    val displayName = cloudProfile?.username ?: guest?.username ?: "Guest"
    val level = (cloudProfile?.playerLevel?.toInt() ?: guest?.playerLevel ?: 1)
    val totalXp = guest?.experiencePoints ?: 0
    val xpInLevel = (totalXp % 250).coerceIn(0, 249)
    val xpFrac = xpInLevel / 250f
    val selectedPiece = guest?.selectedPiece ?: "CROWN"
    val uidBadgeText = cloudProfile?.publicPlayerId ?: "Offline • Local Save"

    var selectedTab by rememberSaveable { mutableIntStateOf(0) } // 0 = Play, 1 = Online, 2 = Profile
    var onlineSubTab by rememberSaveable { mutableIntStateOf(0) }
    var profileSubTab by rememberSaveable { mutableIntStateOf(0) } // 0 = Stats, 1 = Locker & Skins, 2 = Quests & Badges
    var showSettingsSheet by rememberSaveable { mutableStateOf(false) }
    var showShareApkSheet by rememberSaveable { mutableStateOf(false) }

    BackHandler(enabled = selectedTab != 0) {
        selectedTab = 0
    }

    Scaffold(
        containerColor = MidnightObsidian,
        topBar = {
            Surface(
                color = RoyalIndigo.copy(alpha = 0.96f),
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .border(width = 0.6.dp, color = BrassBorder.copy(alpha = 0.25f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                offlineVm.playUiClick()
                                selectedTab = 2
                            }
                            .padding(horizontal = 4.dp, vertical = 4.dp)
                            .testTag("player_status_banner"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(contentAlignment = Alignment.BottomEnd) {
                            PlayerPieceAvatar(
                                pieceId = selectedPiece,
                                color = AmberGold,
                                isActive = true,
                                size = 40.dp
                            )
                            Box(
                                modifier = Modifier
                                    .size(18.dp)
                                    .clip(CircleShape)
                                    .background(Brush.linearGradient(listOf(AmberGold, WarmGoldBright)))
                                    .border(1.dp, MidnightObsidian, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = level.toString(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MidnightObsidian,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Text(
                                    text = displayName,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Icon(
                                    imageVector = if (isSignedIn) Icons.Default.CloudDone else Icons.Default.CloudOff,
                                    contentDescription = if (isSignedIn) "Cloud Linked" else "Offline Guest",
                                    tint = if (isSignedIn) EmeraldMint else AmberGold,
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "$uidBadgeText • XP ${(xpFrac * 100).toInt()}%",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                LinearProgressIndicator(
                                    progress = { xpFrac },
                                    color = AmberGold,
                                    trackColor = MidnightObsidian,
                                    modifier = Modifier
                                        .width(44.dp)
                                        .height(3.dp)
                                        .clip(RoundedCornerShape(2.dp))
                                )
                            }
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = {
                                offlineVm.playUiClick()
                                showShareApkSheet = true
                            },
                            modifier = Modifier.testTag("menu_share_app")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Share,
                                contentDescription = "Share APK and Invite",
                                tint = EmeraldMint
                            )
                        }
                        IconButton(
                            onClick = {
                                offlineVm.playUiClick()
                                showSettingsSheet = true
                            },
                            modifier = Modifier.testTag("menu_settings")
                        ) {
                            Box {
                                Icon(
                                    imageVector = Icons.Default.Settings,
                                    contentDescription = if (hasUpdate) "Settings (Update available)" else "Settings and Updates",
                                    tint = AmberGold
                                )
                                if (hasUpdate) {
                                    Box(
                                        modifier = Modifier
                                            .size(9.dp)
                                            .align(Alignment.TopEnd)
                                            .clip(CircleShape)
                                            .background(EmeraldMint)
                                            .border(1.dp, RoyalIndigo, CircleShape)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        bottomBar = {
            NavigationBar(
                containerColor = RoyalIndigo,
                tonalElevation = 6.dp
            ) {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { offlineVm.playUiClick(); selectedTab = 0 },
                    icon = { Icon(Icons.Default.SportsEsports, contentDescription = "Play") },
                    label = { Text("Play") },
                    modifier = Modifier.testTag("nav_play")
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { offlineVm.playUiClick(); selectedTab = 1 },
                    icon = { Icon(Icons.Default.Public, contentDescription = "Online") },
                    label = { Text("Online") },
                    modifier = Modifier.testTag("nav_online")
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { offlineVm.playUiClick(); selectedTab = 2 },
                    icon = { Icon(Icons.Default.Person, contentDescription = "Profile") },
                    label = { Text("Profile") },
                    modifier = Modifier.testTag("nav_profile")
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            CinematicMenuBackdrop(reducedMotion = reducedMotion)

            AnimatedContent(
                targetState = selectedTab,
                modifier = Modifier.fillMaxSize(),
                label = "launcherTabTransition"
            ) { tab ->
                when (tab) {
                    0 -> PlayLauncherTab(
                        reducedMotion = reducedMotion,
                        ongoingMatch = ongoingMatch?.takeIf { !it.isFinished },
                        dailyMission = missions.firstOrNull { !it.isWeekly },
                        recentAchievement = achievements.firstOrNull { it.unlocked } ?: achievements.firstOrNull(),
                        onlineFriendsCount = onlineFriendsCount,
                        onContinueMatch = {
                            offlineVm.playUiClick()
                            onContinueMatch()
                        },
                        onDiscardMatch = {
                            offlineVm.playUiClick()
                            offlineVm.discardSavedMatch()
                        },
                        onQuickPlay = onQuickPlay,
                        onOpenLocalMulti = {
                            offlineVm.playUiClick()
                            onOpenLocalMulti()
                        },
                        onOpenBluetooth = {
                            offlineVm.playUiClick()
                            onOpenBluetooth()
                        },
                        onOpenOnlineTab = {
                            offlineVm.playUiClick()
                            onlineSubTab = 0
                            selectedTab = 1
                        },
                        onOpenFriendsTab = {
                            offlineVm.playUiClick()
                            onlineSubTab = 1
                            selectedTab = 1
                        },
                        onOpenQuestsTab = {
                            offlineVm.playUiClick()
                            profileSubTab = 2
                            selectedTab = 2
                        },
                        onOpenCustomMatch = {
                            offlineVm.playUiClick()
                            onOpenCustomMatch()
                        }
                    )

                    1 -> Column(modifier = Modifier.fillMaxSize()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = onlineSubTab == 0,
                                onClick = { onlineSubTab = 0 },
                                label = { Text("Rooms") }
                            )
                            FilterChip(
                                selected = onlineSubTab == 1,
                                onClick = { onlineSubTab = 1 },
                                label = {
                                    Text(if (onlineFriendsCount > 0) "Friends ($onlineFriendsCount)" else "Friends")
                                }
                            )
                            FilterChip(
                                selected = onlineSubTab == 2,
                                onClick = { onlineSubTab = 2 },
                                label = { Text("Ranked") }
                            )
                        }
                        when (onlineSubTab) {
                            0 -> OnlineMultiplayerContent(
                                cloudVm = cloudVm,
                                reducedMotion = reducedMotion,
                                onDiceRollAudio = { rolled -> offlineVm.playOnlineDiceSequence(rolled, reducedMotion) },
                                onTurnReadyAudio = { offlineVm.playOnlineTurnNotification() },
                                onUiClick = { offlineVm.playUiClick() },
                                modifier = Modifier.fillMaxSize()
                            )
                            1 -> FriendsContent(cloudVm = cloudVm, modifier = Modifier.fillMaxSize())
                            else -> LeaderboardContent(
                                offlineVm = offlineVm,
                                cloudVm = cloudVm,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }

                    else -> Column(modifier = Modifier.fillMaxSize()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = profileSubTab == 0,
                                onClick = { profileSubTab = 0 },
                                label = { Text("Stats & Account") },
                                modifier = Modifier.testTag("profile_tab_stats")
                            )
                            FilterChip(
                                selected = profileSubTab == 1,
                                onClick = { profileSubTab = 1 },
                                label = { Text("Locker & Skins") },
                                modifier = Modifier.testTag("profile_tab_locker")
                            )
                            FilterChip(
                                selected = profileSubTab == 2,
                                onClick = { profileSubTab = 2 },
                                label = { Text("Quests & Badges") },
                                modifier = Modifier.testTag("profile_tab_quests")
                            )
                        }
                        when (profileSubTab) {
                            0 -> ProfileContent(
                                offlineVm = offlineVm,
                                cloudVm = cloudVm,
                                modifier = Modifier.fillMaxSize()
                            )
                            1 -> LockerContent(
                                offlineVm = offlineVm,
                                cloudVm = cloudVm,
                                initialShowQuests = false,
                                showSectionTabs = false,
                                modifier = Modifier.fillMaxSize()
                            )
                            else -> LockerContent(
                                offlineVm = offlineVm,
                                cloudVm = cloudVm,
                                initialShowQuests = true,
                                showSectionTabs = false,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                }
            }
        }
    }

    if (showSettingsSheet) {
        ModalBottomSheet(
            onDismissRequest = { showSettingsSheet = false },
            containerColor = RoyalIndigo
        ) {
            Text(
                text = "Settings & App Updates",
                style = MaterialTheme.typography.headlineSmall,
                color = AmberGold,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
            SettingsContent(
                offlineVm = offlineVm,
                cloudVm = cloudVm,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(520.dp)
            )
        }
    }

    if (showShareApkSheet) {
        ModalBottomSheet(
            onDismissRequest = { showShareApkSheet = false },
            containerColor = RoyalIndigo
        ) {
            PrivateDistributionContent(
                cloudVm = cloudVm,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(560.dp)
            )
        }
    }
}

@Composable
private fun CinematicMenuBackdrop(reducedMotion: Boolean) {
    val infinite = rememberInfiniteTransition(label = "menuAtmosphere")
    val drift by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(9000, easing = LinearEasing), RepeatMode.Restart),
        label = "menuDrift"
    )
    val t = if (reducedMotion) 0.2f else drift
    Canvas(modifier = Modifier.fillMaxSize()) {
        drawRect(
            brush = Brush.verticalGradient(
                listOf(MidnightObsidian, Color(0xFF0E1621), MidnightObsidian)
            )
        )
        // Subtle diagonal ladder/snake silhouette line across background
        val curvePath = Path().apply {
            moveTo(size.width * 0.08f, size.height * 0.14f)
            cubicTo(
                size.width * 0.65f, size.height * 0.28f,
                size.width * 0.15f, size.height * 0.62f,
                size.width * 0.92f, size.height * 0.84f
            )
        }
        drawPath(curvePath, AmberGold.copy(alpha = 0.05f), style = Stroke(width = 16f, cap = StrokeCap.Round))

        // Gentle floating obsidian-gold motes
        val rng = Random(2026)
        for (i in 0 until 14) {
            val sx = rng.nextFloat()
            val phase = (t * (0.4f + rng.nextFloat() * 0.6f) + rng.nextFloat()) % 1f
            val x = size.width * sx + sin(phase * 6.28f + i) * 14f
            val y = size.height * (1f - phase)
            val alpha = sin(phase * PI.toFloat()).coerceAtLeast(0f) * 0.22f
            val tint = if (i % 3 == 0) EmeraldMint else AmberGold
            drawCircle(tint.copy(alpha = alpha), radius = 2.0f + (i % 3), center = Offset(x, y))
        }
    }
}

@Composable
private fun PlayLauncherTab(
    reducedMotion: Boolean,
    ongoingMatch: GameMatchState?,
    dailyMission: MissionEntity?,
    recentAchievement: AchievementEntity?,
    onlineFriendsCount: Int,
    onContinueMatch: () -> Unit,
    onDiscardMatch: () -> Unit,
    onQuickPlay: (BoardSize, AiDifficulty, Boolean) -> Unit,
    onOpenLocalMulti: () -> Unit,
    onOpenBluetooth: () -> Unit,
    onOpenOnlineTab: () -> Unit,
    onOpenFriendsTab: () -> Unit,
    onOpenQuestsTab: () -> Unit,
    onOpenCustomMatch: () -> Unit
) {
    var selectedSize by rememberSaveable { mutableStateOf(BoardSize.CLASSIC_100) }
    var selectedDiff by rememberSaveable { mutableStateOf(AiDifficulty.NORMAL) }
    var mysteryBoard by rememberSaveable { mutableStateOf(true) }
    var confirmDiscardDialog by rememberSaveable { mutableStateOf(false) }

    val heroGlow by rememberInfiniteTransition(label = "heroLogo").animateFloat(
        initialValue = 0.65f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1800), RepeatMode.Reverse),
        label = "heroShimmer"
    )
    val effectiveHeroGlow = if (reducedMotion) 0.85f else heroGlow

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Cinematic Game Hero Banner with bundled artwork under obsidian vignette
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(118.dp)
                    .shadow(12.dp, RoundedCornerShape(22.dp))
                    .clip(RoundedCornerShape(22.dp))
                    .border(
                        width = 1.4.dp,
                        brush = Brush.linearGradient(
                            listOf(BrassBorder.copy(alpha = effectiveHeroGlow), EmeraldMint.copy(alpha = 0.45f))
                        ),
                        shape = RoundedCornerShape(22.dp)
                    )
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_menu_hero_1797590119301),
                    contentDescription = "Snakes and Ladders Ultimate tabletop scene",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().alpha(0.55f)
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    MidnightObsidian.copy(alpha = 0.90f),
                                    MidnightObsidian.copy(alpha = 0.56f),
                                    MidnightObsidian.copy(alpha = 0.25f)
                                )
                            )
                        )
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                ) {
                    Column(
                        modifier = Modifier.align(Alignment.CenterStart),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            GameStatusBadge("ULTIMATE EDITION", accent = AmberGold)
                            if (onlineFriendsCount > 0) {
                                Surface(
                                    color = EmeraldMint.copy(alpha = 0.2f),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier
                                        .border(1.dp, EmeraldMint.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                                        .clickable(onClick = onOpenFriendsTab)
                                ) {
                                    Text(
                                        text = "$onlineFriendsCount ONLINE",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = EmeraldMint,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }
                        Text(
                            text = "Snakes & Ladders",
                            style = MaterialTheme.typography.headlineMedium,
                            color = WarmGoldBright,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "Mystery fog-of-war • 3D flick dice • Levels 50–300",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White.copy(alpha = 0.85f)
                        )
                    }
                }
            }
        }

        // Continue Unfinished Match Card (shown only when a paused match exists)
        if (ongoingMatch != null) {
            item {
                ObsidianBoardCard(
                    accent = EmeraldMint,
                    elevated = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onContinueMatch)
                        .testTag("continue_match_card")
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    GameStatusBadge("CONTINUE", accent = EmeraldMint)
                                    Text(
                                        text = "Turn ${ongoingMatch.turnNumber}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = "${ongoingMatch.config.gameMode.displayName} • ${ongoingMatch.config.boardSize.label}",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(
                                onClick = { confirmDiscardDialog = true },
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("discard_match_button")
                            ) {
                                Text("Discard", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Button(
                                onClick = onContinueMatch,
                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldMint),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("continue_match_button")
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null, tint = MidnightObsidian)
                                Text("Resume", color = MidnightObsidian, fontWeight = FontWeight.ExtraBold)
                            }
                        }
                    }
                }
            }
        }

        // 1. Primary Mode: Quick Play vs AI (inline match setup)
        item {
            ObsidianBoardCard(
                accent = BrassBorder,
                elevated = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("menu_offline_ai")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Quick Play vs AI",
                            style = MaterialTheme.typography.titleLarge,
                            color = AmberGold,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "Solo offline match with direct-flick 3D die.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    GameStatusBadge(text = "OFFLINE", accent = EmeraldMint)
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Difficulty",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AiDifficulty.entries.forEach { diff ->
                            FilterChip(
                                selected = selectedDiff == diff,
                                onClick = { selectedDiff = diff },
                                label = {
                                    Text(diff.name.lowercase().replaceFirstChar { it.uppercase() })
                                },
                                modifier = Modifier.testTag("quick_diff_${diff.name.lowercase()}")
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Board Size (Levels 50–300)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    BoardSizeSelector(
                        selectedSize = selectedSize,
                        onSelect = { selectedSize = it },
                        testTagPrefix = "quick_size"
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MidnightObsidian.copy(alpha = 0.52f))
                        .border(1.dp, ObsidianBevelHighlight.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Default.VisibilityOff,
                            contentDescription = null,
                            tint = EmeraldMint,
                            modifier = Modifier.size(18.dp)
                        )
                        Column {
                            Text(
                                text = "Mystery Board",
                                style = MaterialTheme.typography.labelLarge,
                                color = EmeraldMint
                            )
                            Text(
                                text = if (mysteryBoard) "Hidden snakes, ladders & traps" else "Classic visible board",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = mysteryBoard,
                        onCheckedChange = { mysteryBoard = it },
                        modifier = Modifier.testTag("quick_mystery_toggle")
                    )
                }

                Button(
                    onClick = { onQuickPlay(selectedSize, selectedDiff, mysteryBoard) },
                    colors = ButtonDefaults.buttonColors(containerColor = AmberGold),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .shadow(8.dp, RoundedCornerShape(16.dp))
                        .testTag("play_game_button")
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, tint = MidnightObsidian)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "PLAY ${selectedSize.totalTiles} • ${selectedDiff.name}",
                        color = MidnightObsidian,
                        fontWeight = FontWeight.ExtraBold,
                        style = MaterialTheme.typography.titleMedium
                    )
                }
            }
        }

        // Compact Daily Mission & Recent Achievement preview strip
        if (dailyMission != null || recentAchievement != null) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    dailyMission?.let { m ->
                        Surface(
                            color = SlateSurface.copy(alpha = 0.94f),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .weight(1f)
                                .border(1.dp, AmberGold.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                                .clickable(onClick = onOpenQuestsTab)
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                    Icon(Icons.Default.TaskAlt, contentDescription = null, tint = AmberGold, modifier = Modifier.size(14.dp))
                                    Text("DAILY", style = MaterialTheme.typography.labelSmall, color = AmberGold, fontWeight = FontWeight.Bold)
                                }
                                Text(
                                    text = m.title,
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${m.progress}/${m.target} • +${m.xpReward} XP",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = EmeraldMint
                                )
                            }
                        }
                    }
                    recentAchievement?.let { ach ->
                        Surface(
                            color = SlateSurface.copy(alpha = 0.94f),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .weight(1f)
                                .border(1.dp, EmeraldMint.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                                .clickable(onClick = onOpenQuestsTab)
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                    Icon(Icons.Default.EmojiEvents, contentDescription = null, tint = EmeraldMint, modifier = Modifier.size(14.dp))
                                    Text(
                                        text = if (ach.unlocked) "UNLOCKED" else "BADGE",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = EmeraldMint,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Text(
                                    text = ach.title,
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${ach.progress}/${ach.target}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = AmberGold
                                )
                            }
                        }
                    }
                }
            }
        }

        // 2. Pass & Play (with subtle adventure illustration)
        item {
            CoreModeLauncherCard(
                title = "Pass & Play",
                subtitle = "2–4 players on one phone • Optional bots • Handoff gate",
                badge = "SAME DEVICE",
                icon = Icons.Default.Groups,
                accent = BrassBorder,
                bgDrawableRes = R.drawable.img_mode_adventure_1797592010738,
                testTag = "menu_local_multi",
                onClick = onOpenLocalMulti
            )
        }

        // 3. Bluetooth Nearby Play
        item {
            CoreModeLauncherCard(
                title = "Bluetooth Nearby",
                subtitle = "2–4 phones nearby • No internet • Host-synced fog-of-war",
                badge = "NEARBY BT",
                icon = Icons.Default.Bluetooth,
                accent = EmeraldMint,
                bgDrawableRes = null,
                testTag = "menu_bluetooth_multi",
                onClick = onOpenBluetooth
            )
        }

        // 4. Online Multiplayer (with subtle arena illustration)
        item {
            CoreModeLauncherCard(
                title = "Online Multiplayer",
                subtitle = "Public & private rooms • 6-char codes • Live sync",
                badge = "2–4 ONLINE",
                icon = Icons.Default.Public,
                accent = ElectricCyan,
                bgDrawableRes = R.drawable.img_mode_arena_1797592013639,
                testTag = "menu_online_multi",
                onClick = onOpenOnlineTab
            )
        }

        // 5. Custom Board (with subtle chaos illustration)
        item {
            CoreModeLauncherCard(
                title = "Custom Board",
                subtitle = "Mystery toggle • 50–300 tiles • Trap & reward balance",
                badge = "SANDBOX",
                icon = Icons.Default.Tune,
                accent = VioletArcane,
                bgDrawableRes = R.drawable.img_mode_chaos_1797592011575,
                testTag = "menu_custom_match",
                onClick = onOpenCustomMatch
            )
        }
    }
    if (confirmDiscardDialog && ongoingMatch != null) {
        AlertDialog(
            onDismissRequest = { confirmDiscardDialog = false },
            title = { Text("Discard saved match?") },
            text = { Text("Your unfinished ${ongoingMatch.config.gameMode.displayName} match (Turn ${ongoingMatch.turnNumber}) will be cleared. Earned stats and unlocks remain safe.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDiscardDialog = false
                        onDiscardMatch()
                    },
                    modifier = Modifier.testTag("confirm_discard_match_button")
                ) {
                    Text("Discard", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDiscardDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun CoreModeLauncherCard(
    title: String,
    subtitle: String,
    badge: String,
    icon: ImageVector,
    accent: Color,
    bgDrawableRes: Int?,
    testTag: String,
    onClick: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = SlateSurface),
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = 1.2.dp,
                brush = Brush.verticalGradient(
                    listOf(accent.copy(alpha = 0.65f), ObsidianBevelHighlight.copy(alpha = 0.3f))
                ),
                shape = RoundedCornerShape(18.dp)
            )
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            if (bgDrawableRes != null) {
                Image(
                    painter = painterResource(id = bgDrawableRes),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.matchParentSize().alpha(0.20f)
                )
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(
                            Brush.horizontalGradient(
                                listOf(SlateSurface.copy(alpha = 0.92f), SlateSurface.copy(alpha = 0.56f))
                            )
                        )
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(accent.copy(alpha = 0.16f))
                        .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(14.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = accent,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                        Surface(
                            color = MidnightObsidian.copy(alpha = 0.72f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = badge,
                                style = MaterialTheme.typography.labelSmall,
                                color = accent,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = accent.copy(alpha = 0.85f)
                )
            }
        }
    }
}
