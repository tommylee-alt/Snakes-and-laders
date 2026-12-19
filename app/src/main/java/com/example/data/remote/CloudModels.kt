package com.example.data.remote

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties

@Keep
@IgnoreExtraProperties
data class CloudUserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val publicPlayerId: String = "",
    val username: String = "Player",
    val email: String = "",
    val avatarId: String = "avatar_knight",
    val titleId: String = "title_wanderer",
    val experiencePoints: Long = 0L,
    val playerLevel: Long = 1L,
    val totalGames: Long = 0L,
    val wins: Long = 0L,
    val losses: Long = 0L,
    val draws: Long = 0L,
    val longestWinningStreak: Long = 0L,
    val selectedTheme: String = "CLASSIC_WOOD",
    val selectedPiece: String = "CROWN",
    val selectedDiceSkin: String = "IVORY_GOLD",
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PublicProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val publicPlayerId: String = "",
    val username: String = "Player",
    val avatarId: String = "avatar_knight",
    val titleId: String = "title_wanderer",
    val playerLevel: Long = 1L,
    val experiencePoints: Long = 0L,
    val wins: Long = 0L,
    val totalGames: Long = 0L,
    val onlineStatus: Boolean = false,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FriendsDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val friendIds: List<String> = emptyList(),
    val blockedIds: List<String> = emptyList(),
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FriendRequestDoc(
    @DocumentId val id: String = "",
    val fromUserId: String = "",
    val fromPublicId: String = "",
    val fromUsername: String = "",
    val toUserId: String = "",
    val status: String = "pending",
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class LeaderboardEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val publicPlayerId: String = "",
    val username: String = "",
    val avatarId: String = "avatar_knight",
    val seasonId: String = "season_1",
    val wins: Long = 0L,
    val points: Long = 0L,
    val playerLevel: Long = 1L,
    val lastVerifiedMatchId: String = "init",
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class OnlineMatchDoc(
    @DocumentId val id: String = "",
    val hostId: String = "",
    val roomCode: String = "",
    val publicRoom: Boolean = true,
    val boardSize: Long = 100L,
    val gameMode: String = "CLASSIC",
    val themeId: String = "CLASSIC_WOOD",
    val gameStatus: String = "waiting",
    val playerIds: List<String> = emptyList(),
    val readyPlayerIds: List<String> = emptyList(),
    val playersState: List<Map<String, Any>> = emptyList(),
    val boardSnakes: List<Map<String, Any>> = emptyList(),
    val boardLadders: List<Map<String, Any>> = emptyList(),
    val boardSpecials: List<Map<String, Any>> = emptyList(),
    val currentTurnIndex: Long = 0L,
    val lastDiceRoll: Long = 0L,
    val lastEventText: String = "",
    val winnerId: String = "",
    val turnNumber: Long = 0L,
    val rulesVersion: Long = 2L,
    val turnTimerSeconds: Long = 0L,
    val turnStartedAtMs: Long = 0L,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MatchChatMessage(
    @DocumentId val id: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val text: String = "",
    val emojiReaction: Boolean = false,
    val memberUids: List<String> = emptyList(),
    val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MatchPresenceDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val matchId: String = "",
    val memberUids: List<String> = emptyList(),
    val online: Boolean = true,
    val lastSeenAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AppReleaseConfigDoc(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val versionCode: Long = 1L,
    val versionName: String = "1.0",
    val apkUrl: String = "",
    val sha256: String = "",
    val releaseNotes: String = "",
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

