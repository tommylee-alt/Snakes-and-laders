package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.data.local.LocalProgressRepository
import com.example.data.remote.AppReleaseConfigDoc
import com.example.data.remote.CloudProfileRepository
import com.example.data.remote.CloudUserProfile
import com.example.data.remote.FriendRequestDoc
import com.example.data.remote.FriendsDoc
import com.example.data.remote.LeaderboardEntry
import com.example.data.remote.MatchChatMessage
import com.example.data.remote.MatchPresenceDoc
import com.example.data.remote.OnlineMatchDoc
import com.example.data.remote.OnlineMultiplayerRepository
import com.example.data.remote.PublicProfile
import com.example.data.remote.SocialRepository
import com.example.data.remote.UiState
import com.example.game.engine.BoardSize
import com.example.game.engine.BoardTheme
import com.example.game.engine.GameMode
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class CloudSessionViewModel(
    val currentUserId: String,
    private val profileRepo: CloudProfileRepository,
    private val multiplayerRepo: OnlineMultiplayerRepository,
    private val socialRepo: SocialRepository,
    private val localRepo: LocalProgressRepository
) : ViewModel() {

    val userProfile: StateFlow<UiState<CloudUserProfile?>> = profileRepo.observeUserProfile(currentUserId)
        .map<CloudUserProfile?, UiState<CloudUserProfile?>> { UiState.Success(it) }
        .catch { error ->
            val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
            if (fe == null && error is CancellationException) throw error
            val root = fe ?: error
            Log.w(TAG, "Profile observe error", root)
            emit(UiState.Error(root.message ?: "Failed to load profile"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val publicRooms: StateFlow<UiState<List<OnlineMatchDoc>>> = multiplayerRepo.observePublicRooms()
        .map<List<OnlineMatchDoc>, UiState<List<OnlineMatchDoc>>> { UiState.Success(it) }
        .catch { error ->
            val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
            if (fe == null && error is CancellationException) throw error
            emit(UiState.Error((fe ?: error).message ?: "Failed to load rooms"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val leaderboard: StateFlow<UiState<List<LeaderboardEntry>>> = socialRepo.observeGlobalLeaderboard()
        .map<List<LeaderboardEntry>, UiState<List<LeaderboardEntry>>> { UiState.Success(it) }
        .catch { error ->
            val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
            if (fe == null && error is CancellationException) throw error
            emit(UiState.Error((fe ?: error).message ?: "Failed to load leaderboard"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val friendsDoc: StateFlow<FriendsDoc?> = socialRepo.observeFriendsDoc(currentUserId)
        .catch { error ->
            val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
            if (fe == null && error is CancellationException) throw error
            emit(null)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val incomingRequests: StateFlow<List<FriendRequestDoc>> = socialRepo.observeIncomingRequests(currentUserId)
        .catch { error ->
            val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
            if (fe == null && error is CancellationException) throw error
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val _activeMatchId = MutableStateFlow<String?>(null)
    val activeMatchId: StateFlow<String?> = _activeMatchId.asStateFlow()

    val activeOnlineMatch: StateFlow<OnlineMatchDoc?> = _activeMatchId
        .flatMapLatest { matchId ->
            if (matchId.isNullOrBlank()) flowOf(null)
            else multiplayerRepo.observeMatch(matchId).catch { error ->
                val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fe == null && error is CancellationException) throw error
                emit(null)
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val myActiveMatches: StateFlow<List<OnlineMatchDoc>> = multiplayerRepo.observeMyActiveMatches()
        .catch { error ->
            val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
            if (fe == null && error is CancellationException) throw error
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val activeMatchPresence: StateFlow<List<MatchPresenceDoc>> = _activeMatchId
        .flatMapLatest { matchId ->
            if (matchId.isNullOrBlank()) flowOf(emptyList())
            else multiplayerRepo.observeMatchPresence(matchId).catch { error ->
                val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fe == null && error is CancellationException) throw error
                emit(emptyList())
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val latestRelease: StateFlow<AppReleaseConfigDoc?> = multiplayerRepo.observeLatestRelease()
        .catch { error ->
            val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
            if (fe == null && error is CancellationException) throw error
            emit(null)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val activeMatchMessages: StateFlow<List<MatchChatMessage>> = _activeMatchId
        .flatMapLatest { matchId ->
            if (matchId.isNullOrBlank()) flowOf(emptyList())
            else multiplayerRepo.observeMessages(matchId).catch { error ->
                val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fe == null && error is CancellationException) throw error
                emit(emptyList())
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val _friendProfiles = MutableStateFlow<List<PublicProfile>>(emptyList())
    val friendProfiles: StateFlow<List<PublicProfile>> = _friendProfiles.asStateFlow()

    private val _searchedPlayer = MutableStateFlow<PublicProfile?>(null)
    val searchedPlayer: StateFlow<PublicProfile?> = _searchedPlayer.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _syncInProgress = MutableStateFlow(false)
    val syncInProgress: StateFlow<Boolean> = _syncInProgress.asStateFlow()

    private val _isCheckingUpdates = MutableStateFlow(false)
    val isCheckingUpdates: StateFlow<Boolean> = _isCheckingUpdates.asStateFlow()

    private val _updateCheckBanner = MutableStateFlow<String?>(null)
    val updateCheckBanner: StateFlow<String?> = _updateCheckBanner.asStateFlow()

    private val _fetchedRelease = MutableStateFlow<AppReleaseConfigDoc?>(null)
    val fetchedRelease: StateFlow<AppReleaseConfigDoc?> = _fetchedRelease.asStateFlow()

    init {
        initializeAndSync()
        viewModelScope.launch {
            friendsDoc.collect { doc ->
                val ids = doc?.friendIds.orEmpty()
                _friendProfiles.value = socialRepo.fetchPublicProfiles(ids)
            }
        }
    }

    fun initializeAndSync() {
        viewModelScope.launch {
            _syncInProgress.value = true
            val guest = localRepo.getCurrentGuestProfile()
            val res = profileRepo.ensureCloudProfileExists(guest)
            if (res.isSuccess) {
                syncOfflineQueue()
            } else {
                _statusBanner.value = res.exceptionOrNull()?.localizedMessage ?: "Cloud sync paused (offline)."
            }
            _syncInProgress.value = false
        }
    }

    fun syncOfflineQueue() {
        viewModelScope.launch {
            _syncInProgress.value = true
            val pending = localRepo.getUnsyncedMatches()
            var syncedCount = 0
            for (match in pending) {
                val res = profileRepo.syncPendingMatchRecord(match)
                if (res.isSuccess) {
                    localRepo.markMatchSynced(match.matchId)
                    syncedCount++
                }
            }
            localRepo.markGuestLinked(currentUserId)
            if (syncedCount > 0) {
                _statusBanner.value = "Synced $syncedCount offline match(es) to cloud!"
            }
            _syncInProgress.value = false
        }
    }

    fun updateCloudProfile(
        username: String,
        avatarId: String,
        titleId: String,
        themeId: String,
        pieceId: String,
        diceSkinId: String
    ) {
        viewModelScope.launch {
            val res = profileRepo.updateProfile(username, avatarId, titleId, themeId, pieceId, diceSkinId)
            _statusBanner.value = if (res.isSuccess) "Cloud profile updated!" else res.exceptionOrNull()?.localizedMessage
        }
    }

    fun createOnlineRoom(boardSize: BoardSize, gameMode: GameMode, theme: BoardTheme, isPublic: Boolean) {
        val prof = (userProfile.value as? UiState.Success)?.data ?: return
        viewModelScope.launch {
            val res = multiplayerRepo.createRoom(
                hostName = prof.username,
                hostPublicId = prof.publicPlayerId,
                hostPieceId = prof.selectedPiece,
                boardSize = boardSize,
                gameMode = gameMode,
                theme = theme,
                publicRoom = isPublic
            )
            res.onSuccess { matchId ->
                _activeMatchId.value = matchId
                _statusBanner.value = "Online room created!"
            }.onFailure {
                _statusBanner.value = it.localizedMessage ?: "Failed to create room"
            }
        }
    }

    fun joinByCode(code: String) {
        val prof = (userProfile.value as? UiState.Success)?.data ?: return
        viewModelScope.launch {
            val res = multiplayerRepo.joinByRoomCode(code, prof.username, prof.publicPlayerId, prof.selectedPiece)
            res.onSuccess { matchId ->
                _activeMatchId.value = matchId
            }.onFailure {
                _statusBanner.value = it.localizedMessage ?: "Could not join room"
            }
        }
    }

    fun joinPublicRoom(matchId: String) {
        val prof = (userProfile.value as? UiState.Success)?.data ?: return
        viewModelScope.launch {
            val res = multiplayerRepo.joinRoomById(matchId, prof.username, prof.publicPlayerId, prof.selectedPiece)
            res.onSuccess {
                _activeMatchId.value = matchId
            }.onFailure {
                _statusBanner.value = it.localizedMessage ?: "Could not join room"
            }
        }
    }

    fun toggleReady() {
        val match = activeOnlineMatch.value ?: return
        viewModelScope.launch {
            multiplayerRepo.toggleReady(match)
        }
    }

    fun startOnlineMatch() {
        val match = activeOnlineMatch.value ?: return
        viewModelScope.launch {
            val res = multiplayerRepo.startMatch(match)
            res.onFailure { _statusBanner.value = it.localizedMessage }
        }
    }

    fun rollOnlineTurn() {
        val match = activeOnlineMatch.value ?: return
        val prof = (userProfile.value as? UiState.Success)?.data
        viewModelScope.launch {
            val res = multiplayerRepo.submitOnlineRoll(match)
            res.onFailure { _statusBanner.value = it.localizedMessage }
        }
    }

    fun claimVerifiedWinIfFinished(match: OnlineMatchDoc) {
        if (match.gameStatus != "finished") return
        val prof = (userProfile.value as? UiState.Success)?.data ?: return
        val isWin = match.winnerId == currentUserId
        viewModelScope.launch {
            multiplayerRepo.claimVerifiedMatchRank(
                matchId = match.id,
                isWin = isWin,
                pointsDelta = if (isWin) 120 else 30,
                username = prof.username,
                avatarId = prof.avatarId,
                playerLevel = prof.playerLevel.toInt()
            )
        }
    }

    fun requestRematch() {
        val match = activeOnlineMatch.value ?: return
        viewModelScope.launch {
            multiplayerRepo.requestRematch(match)
        }
    }

    fun sendChat(text: String, isEmoji: Boolean) {
        val match = activeOnlineMatch.value ?: return
        val prof = (userProfile.value as? UiState.Success)?.data ?: return
        viewModelScope.launch {
            multiplayerRepo.sendMessage(match, prof.username, text, isEmoji)
        }
    }

    fun leaveOnlineRoom() {
        val match = activeOnlineMatch.value
        if (match != null) {
            viewModelScope.launch {
                multiplayerRepo.updateMatchPresence(match, online = false)
            }
        }
        _activeMatchId.value = null
    }

    fun reconnectToMatch(matchId: String) {
        _activeMatchId.value = matchId
        _statusBanner.value = "Reconnected to online match!"
    }

    fun sendPresenceHeartbeat(online: Boolean = true) {
        val match = activeOnlineMatch.value ?: return
        viewModelScope.launch {
            multiplayerRepo.updateMatchPresence(match, online)
        }
    }

    fun skipDisconnectedTurn() {
        val match = activeOnlineMatch.value ?: return
        viewModelScope.launch {
            val res = multiplayerRepo.skipDisconnectedTurn(match)
            res.onFailure { _statusBanner.value = it.localizedMessage }
        }
    }

    fun setOnlinePresence(online: Boolean) {
        viewModelScope.launch {
            profileRepo.setOnlineStatus(online)
            val match = activeOnlineMatch.value
            if (match != null) {
                multiplayerRepo.updateMatchPresence(match, online)
            }
        }
    }

    fun checkForAppUpdates() {
        if (_isCheckingUpdates.value) return
        viewModelScope.launch {
            _isCheckingUpdates.value = true
            val res = multiplayerRepo.fetchLatestReleaseOnce()
            res.onSuccess { doc ->
                _fetchedRelease.value = doc
                _updateCheckBanner.value = when {
                    doc == null -> "No update package published yet. You are on v${BuildConfig.VERSION_NAME}."
                    doc.versionCode > BuildConfig.VERSION_CODE && doc.apkUrl.startsWith("https://") ->
                        "Update v${doc.versionName} (Build ${doc.versionCode}) is available!"
                    doc.versionCode > BuildConfig.VERSION_CODE ->
                        "Version v${doc.versionName} is registered, awaiting download link."
                    else -> "You are up to date (v${BuildConfig.VERSION_NAME}, Build ${BuildConfig.VERSION_CODE})."
                }
            }.onFailure { err ->
                _updateCheckBanner.value = err.localizedMessage ?: "Unable to check for updates right now."
            }
            _isCheckingUpdates.value = false
        }
    }

    fun publishReleaseLink(
        versionCode: Int,
        versionName: String,
        apkUrl: String,
        releaseNotes: String
    ) {
        viewModelScope.launch {
            val res = multiplayerRepo.publishReleaseLink(versionCode, versionName, apkUrl, releaseNotes)
            _statusBanner.value = if (res.isSuccess) {
                "Private APK release link saved!"
            } else {
                res.exceptionOrNull()?.localizedMessage ?: "Failed to save release link"
            }
        }
    }

    fun searchByPublicId(query: String) {
        viewModelScope.launch {
            val res = socialRepo.searchPlayerByPublicId(query)
            res.onSuccess {
                _searchedPlayer.value = it
                if (it == null) _statusBanner.value = "No player found with ID $query"
            }.onFailure {
                _statusBanner.value = it.localizedMessage
            }
        }
    }

    fun sendFriendRequest(targetUid: String) {
        val prof = (userProfile.value as? UiState.Success)?.data ?: return
        viewModelScope.launch {
            val res = socialRepo.sendFriendRequest(prof.publicPlayerId, prof.username, targetUid)
            _statusBanner.value = if (res.isSuccess) "Friend request sent!" else res.exceptionOrNull()?.localizedMessage
        }
    }

    fun respondFriendRequest(req: FriendRequestDoc, accept: Boolean) {
        viewModelScope.launch {
            socialRepo.respondToFriendRequest(req, accept)
        }
    }

    fun blockPlayer(targetUid: String) {
        viewModelScope.launch {
            val res = socialRepo.blockUser(targetUid)
            if (res.isSuccess) _statusBanner.value = "Player blocked."
        }
    }

    fun reportPlayer(targetUid: String, reason: String) {
        viewModelScope.launch {
            val res = socialRepo.reportPlayer(targetUid, reason)
            _statusBanner.value = if (res.isSuccess) "Report submitted." else res.exceptionOrNull()?.localizedMessage
        }
    }

    fun setOfflineBeforeSignOut() {
        viewModelScope.launch {
            profileRepo.setOnlineStatus(false)
        }
    }

    fun deleteAccount(onDeleted: () -> Unit) {
        viewModelScope.launch {
            val res = profileRepo.deleteAccountData()
            if (res.isSuccess) onDeleted()
            else _statusBanner.value = res.exceptionOrNull()?.localizedMessage ?: "Re-authenticate to delete account"
        }
    }

    fun clearBanner() {
        _statusBanner.value = null
    }

    private companion object {
        const val TAG = "CloudSessionVM"
    }
}
