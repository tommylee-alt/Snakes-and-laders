package com.example.data.remote

import android.content.Context
import com.example.R
import com.example.data.local.AchievementEntity
import com.example.data.local.GuestProfileEntity
import com.example.data.local.LocalMatchEntity
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.security.SecureRandom

class CloudProfileRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val random = SecureRandom()

    private fun requireUserId(): String =
        auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("User must be signed in with Google before accessing cloud profile.")

    fun observeUserProfile(userId: String): Flow<CloudUserProfile?> = flow {
        if (userId.isBlank() || auth.currentUser?.uid != userId) {
            emit(null)
            return@flow
        }
        val path = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObject(CloudUserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val ex = firestoreError ?: (error as? Exception)
                    if (ex != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(ex, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun ensureCloudProfileExists(guestSeed: GuestProfileEntity? = null): Result<CloudUserProfile> {
        val uid = auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: return Result.failure(IllegalStateException("Not authenticated"))
        val path = "users/$uid"
        return try {
            val existingSnap = db.collection("users").document(uid).get().await()
            if (existingSnap.exists()) {
                val existing = existingSnap.toObject(
                    CloudUserProfile::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
                if (existing != null) {
                    // Mark online in publicProfile
                    db.collection("publicProfiles").document(uid).update(
                        mapOf("onlineStatus" to true, "updatedAt" to FieldValue.serverTimestamp())
                    ).await()
                    return Result.success(existing)
                }
            }

            // Generate a unique SNL-XXXXXXXX public ID via transaction
            val user = auth.currentUser
            val rawName = (user?.displayName?.takeIf { it.isNotBlank() } ?: guestSeed?.username ?: "Player")
                .trim()
                .take(30)
                .ifEmpty { "Player" }
            val safeEmail = (user?.email ?: "").take(120)
            val initXp = (guestSeed?.experiencePoints ?: 0).coerceIn(0, 100000)
            val initLvl = (1 + initXp / 250).coerceAtLeast(1)

            var allocatedId = ""
            for (attempt in 0 until 6) {
                val candidate = generatePublicPlayerId()
                val claimed = db.runTransaction { tx ->
                    val idRef = db.collection("playerIds").document(candidate)
                    if (tx.get(idRef).exists()) {
                        false
                    } else {
                        val userRef = db.collection("users").document(uid)
                        val pubRef = db.collection("publicProfiles").document(uid)
                        val lbRef = db.collection("leaderboards").document(uid)
                        val friendsRef = db.collection("friends").document(uid)

                        tx.set(
                            idRef,
                            mapOf(
                                "userId" to uid,
                                "publicPlayerId" to candidate,
                                "createdAt" to FieldValue.serverTimestamp()
                            )
                        )
                        val userPayload = mapOf(
                            "userId" to uid,
                            "publicPlayerId" to candidate,
                            "username" to rawName,
                            "email" to safeEmail,
                            "avatarId" to (guestSeed?.avatarId ?: "avatar_knight"),
                            "titleId" to (guestSeed?.titleId ?: "title_wanderer"),
                            "experiencePoints" to initXp,
                            "playerLevel" to initLvl,
                            "totalGames" to (guestSeed?.totalGames ?: 0),
                            "wins" to (guestSeed?.wins ?: 0),
                            "losses" to (guestSeed?.losses ?: 0),
                            "draws" to (guestSeed?.draws ?: 0),
                            "longestWinningStreak" to (guestSeed?.longestWinStreak ?: 0),
                            "selectedTheme" to (guestSeed?.selectedTheme ?: "CLASSIC_WOOD"),
                            "selectedPiece" to (guestSeed?.selectedPiece ?: "CROWN"),
                            "selectedDiceSkin" to (guestSeed?.selectedDiceSkin ?: "IVORY_GOLD"),
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        ).filterValues { it != null }
                        tx.set(userRef, userPayload)

                        tx.set(
                            pubRef,
                            mapOf(
                                "userId" to uid,
                                "publicPlayerId" to candidate,
                                "username" to rawName,
                                "avatarId" to (guestSeed?.avatarId ?: "avatar_knight"),
                                "titleId" to (guestSeed?.titleId ?: "title_wanderer"),
                                "playerLevel" to initLvl,
                                "experiencePoints" to initXp,
                                "wins" to (guestSeed?.wins ?: 0),
                                "totalGames" to (guestSeed?.totalGames ?: 0),
                                "onlineStatus" to true,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )

                        tx.set(
                            lbRef,
                            mapOf(
                                "userId" to uid,
                                "publicPlayerId" to candidate,
                                "username" to rawName,
                                "avatarId" to (guestSeed?.avatarId ?: "avatar_knight"),
                                "seasonId" to "season_1",
                                "wins" to 0,
                                "points" to 0,
                                "playerLevel" to initLvl,
                                "lastVerifiedMatchId" to "init",
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )

                        tx.set(
                            friendsRef,
                            mapOf(
                                "userId" to uid,
                                "friendIds" to emptyList<String>(),
                                "blockedIds" to emptyList<String>(),
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                        true
                    }
                }.await()
                if (claimed) {
                    allocatedId = candidate
                    break
                }
            }
            if (allocatedId.isEmpty()) {
                return Result.failure(IllegalStateException("Could not allocate unique SNL ID. Please retry."))
            }
            val created = db.collection("users").document(uid).get().await()
                .toObject(CloudUserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: CloudUserProfile(userId = uid, publicPlayerId = allocatedId, username = rawName)
            Result.success(created)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateProfile(
        username: String,
        avatarId: String,
        titleId: String,
        selectedTheme: String,
        selectedPiece: String,
        selectedDiceSkin: String
    ): Result<Unit> {
        var docPath = "users/unauthenticated"
        return try {
            val uid = requireUserId()
            val cleanName = username.trim().take(30)
            require(cleanName.length >= 2) { "Username must be at least 2 characters" }
            docPath = "users/$uid"

            db.collection("users").document(uid).update(
                mapOf(
                    "username" to cleanName,
                    "avatarId" to avatarId,
                    "titleId" to titleId,
                    "selectedTheme" to selectedTheme,
                    "selectedPiece" to selectedPiece,
                    "selectedDiceSkin" to selectedDiceSkin,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            db.collection("publicProfiles").document(uid).update(
                mapOf(
                    "username" to cleanName,
                    "avatarId" to avatarId,
                    "titleId" to titleId,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            db.collection("leaderboards").document(uid).update(
                mapOf(
                    "username" to cleanName,
                    "avatarId" to avatarId,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun syncPendingMatchRecord(match: LocalMatchEntity): Result<Unit> {
        var docPath = "users/unauthenticated/matchHistory"
        return try {
            val uid = requireUserId()
            docPath = "users/$uid/matchHistory/${match.matchId}"
            val payload = mapOf(
                "userId" to uid,
                "gameMode" to match.gameMode.take(40),
                "boardSize" to if (match.boardSize in setOf(50, 100, 150, 200, 250, 300)) match.boardSize else 100,
                "playersSummary" to match.playersSummary.take(200),
                "result" to match.result,
                "winnerName" to match.winnerName.take(40).ifBlank { "Player" },
                "durationSeconds" to match.durationSeconds.coerceIn(0, 86400),
                "turns" to match.turns.coerceIn(0, 5000),
                "rewardsEarned" to match.rewardsEarned.coerceIn(0, 500),
                "verifiedRanked" to match.verifiedRanked,
                "playedAtClientMs" to match.playedAtMs.coerceAtLeast(0L),
                "createdAt" to FieldValue.serverTimestamp()
            )
            db.collection("users").document(uid)
                .collection("matchHistory").document(match.matchId)
                .set(payload).await()

            // Increment user XP safely within rules cap
            val userSnap = db.collection("users").document(uid).get().await()
            if (userSnap.exists()) {
                val curXp = (userSnap.getLong("experiencePoints") ?: 0L).toInt()
                val curWins = (userSnap.getLong("wins") ?: 0L).toInt()
                val curLosses = (userSnap.getLong("losses") ?: 0L).toInt()
                val curGames = (userSnap.getLong("totalGames") ?: 0L).toInt()
                val addXp = match.rewardsEarned.coerceIn(0, 500)
                val nextXp = curXp + addXp
                val nextLevel = (1 + nextXp / 250).coerceAtLeast(1)
                val won = match.result == "WIN"
                db.collection("users").document(uid).update(
                    mapOf(
                        "experiencePoints" to nextXp,
                        "playerLevel" to nextLevel,
                        "totalGames" to (curGames + 1),
                        "wins" to (curWins + if (won) 1 else 0),
                        "losses" to (curLosses + if (!won) 1 else 0),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun syncAchievements(achievements: List<AchievementEntity>): Result<Unit> {
        var docPath = "users/unauthenticated/achievements"
        return try {
            val uid = requireUserId()
            docPath = "users/$uid/achievements"
            achievements.filter { it.unlocked || it.progress > 0 }.forEach { ach ->
                val ref = db.collection("users").document(uid)
                    .collection("achievements").document(ach.achievementId)
                val snap = ref.get().await()
                if (!snap.exists()) {
                    ref.set(
                        mapOf(
                            "userId" to uid,
                            "achievementId" to ach.achievementId,
                            "progress" to ach.progress,
                            "target" to ach.target.coerceAtLeast(1),
                            "unlocked" to ach.unlocked,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                } else {
                    ref.update(
                        mapOf(
                            "progress" to ach.progress,
                            "unlocked" to ach.unlocked,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun setOnlineStatus(online: Boolean): Result<Unit> {
        val uid = auth.currentUser?.uid?.takeIf { it.isNotBlank() } ?: return Result.success(Unit)
        return try {
            val ref = db.collection("publicProfiles").document(uid)
            if (ref.get().await().exists()) {
                ref.update(
                    mapOf(
                        "onlineStatus" to online,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "publicProfiles/$uid")
            Result.failure(e)
        }
    }

    suspend fun deleteAccountData(): Result<Unit> {
        val uid = auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: return Result.failure(IllegalStateException("Not authenticated"))
        return try {
            val profileSnap = db.collection("users").document(uid).get().await()
            val publicId = profileSnap.getString("publicPlayerId")
            if (!publicId.isNullOrBlank()) {
                db.collection("playerIds").document(publicId).delete().await()
            }
            db.collection("friends").document(uid).delete().await()
            db.collection("leaderboards").document(uid).delete().await()
            db.collection("publicProfiles").document(uid).delete().await()
            db.collection("users").document(uid).delete().await()
            auth.currentUser?.delete()?.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "users/$uid")
            Result.failure(e)
        }
    }

    private fun generatePublicPlayerId(): String {
        val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        val sb = StringBuilder("SNL-")
        repeat(8) {
            sb.append(chars[random.nextInt(chars.length)])
        }
        return sb.toString()
    }
}
