package com.example.data.remote

import android.content.Context
import com.example.R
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

class SocialRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Google Sign-In required for social features.")

    fun observeGlobalLeaderboard(): Flow<List<LeaderboardEntry>> = flow {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "leaderboards"
        emitAll(
            db.collection("leaderboards")
                .whereEqualTo("seasonId", "season_1")
                .snapshots()
                .map { snap ->
                    snap.toObjects(LeaderboardEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedWith(compareByDescending<LeaderboardEntry> { it.points }.thenByDescending { it.wins })
                }
                .catch { error ->
                    val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fe == null && error is CancellationException) throw error
                    val ex = fe ?: (error as? Exception)
                    if (ex != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(ex, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeFriendsDoc(userId: String): Flow<FriendsDoc?> = flow {
        if (userId.isBlank() || auth.currentUser?.uid != userId) {
            emit(null)
            return@flow
        }
        val path = "friends/$userId"
        emitAll(
            db.collection("friends").document(userId)
                .snapshots()
                .map { it.toObject(FriendsDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fe == null && error is CancellationException) throw error
                    val ex = fe ?: (error as? Exception)
                    if (ex != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(ex, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observeIncomingRequests(userId: String): Flow<List<FriendRequestDoc>> = flow {
        if (userId.isBlank() || auth.currentUser?.uid != userId) {
            emit(emptyList())
            return@flow
        }
        val path = "friendRequests"
        emitAll(
            db.collection("friendRequests")
                .whereEqualTo("toUserId", userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(FriendRequestDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .filter { it.status == "pending" }
                }
                .catch { error ->
                    val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fe == null && error is CancellationException) throw error
                    val ex = fe ?: (error as? Exception)
                    if (ex != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(ex, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun searchPlayerByPublicId(publicId: String): Result<PublicProfile?> {
        val clean = publicId.trim().uppercase()
        if (!Regex("^SNL-[A-Z0-9]{8}$").matches(clean)) {
            return Result.failure(IllegalArgumentException("Enter a valid ID like SNL-A1B2C3D4"))
        }
        return try {
            requireUserId()
            val idxSnap = db.collection("playerIds").document(clean).get().await()
            val targetUid = idxSnap.getString("userId") ?: return Result.success(null)
            val profileSnap = db.collection("publicProfiles").document(targetUid).get().await()
            val profile = profileSnap.toObject(PublicProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            Result.success(profile)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "playerIds/$clean")
            Result.failure(e)
        }
    }

    suspend fun fetchPublicProfiles(uids: List<String>): List<PublicProfile> {
        if (uids.isEmpty() || auth.currentUser?.uid.isNullOrBlank()) return emptyList()
        return uids.distinct().take(25).mapNotNull { targetUid ->
            try {
                db.collection("publicProfiles").document(targetUid).get().await()
                    .toObject(PublicProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            } catch (_: Exception) {
                null
            }
        }
    }

    suspend fun sendFriendRequest(
        fromPublicId: String,
        fromUsername: String,
        toUserId: String
    ): Result<Unit> {
        val path = "friendRequests"
        return try {
            val uid = requireUserId()
            require(uid != toUserId) { "Cannot add yourself as a friend" }
            db.collection("friendRequests").document().set(
                mapOf(
                    "fromUserId" to uid,
                    "fromPublicId" to fromPublicId,
                    "fromUsername" to fromUsername.take(30).ifBlank { "Player" },
                    "toUserId" to toUserId,
                    "status" to "pending",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun respondToFriendRequest(request: FriendRequestDoc, accept: Boolean): Result<Unit> {
        val path = "friendRequests/${request.id}"
        return try {
            val uid = requireUserId()
            db.collection("friendRequests").document(request.id).update(
                mapOf(
                    "status" to if (accept) "accepted" else "declined",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            if (accept) {
                val friendsRef = db.collection("friends").document(uid)
                val snap = friendsRef.get().await()
                val existing = snap.toObject(FriendsDoc::class.java)?.friendIds ?: emptyList()
                val nextFriends = (existing + request.fromUserId).distinct().take(50)
                if (snap.exists()) {
                    friendsRef.update(
                        mapOf("friendIds" to nextFriends, "updatedAt" to FieldValue.serverTimestamp())
                    ).await()
                } else {
                    friendsRef.set(
                        mapOf(
                            "userId" to uid,
                            "friendIds" to nextFriends,
                            "blockedIds" to emptyList<String>(),
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun blockUser(targetUid: String): Result<Unit> {
        val path = "friends/${auth.currentUser?.uid ?: "unauth"}"
        return try {
            val uid = requireUserId()
            val ref = db.collection("friends").document(uid)
            val doc = ref.get().await().toObject(FriendsDoc::class.java)
            val nextBlocked = ((doc?.blockedIds ?: emptyList()) + targetUid).distinct().take(50)
            val nextFriends = (doc?.friendIds ?: emptyList()) - targetUid
            ref.update(
                mapOf(
                    "friendIds" to nextFriends,
                    "blockedIds" to nextBlocked,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun reportPlayer(reportedUserId: String, reason: String): Result<Unit> {
        val path = "reports"
        return try {
            val uid = requireUserId()
            val cleanReason = reason.trim().take(300)
            require(cleanReason.length >= 3) { "Report reason must be at least 3 characters" }
            db.collection("reports").document().set(
                mapOf(
                    "reporterId" to uid,
                    "reportedUserId" to reportedUserId,
                    "reason" to cleanReason,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }
}
