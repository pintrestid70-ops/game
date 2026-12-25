package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firebase.SightlineRepository
import com.example.data.model.AdminLog
import com.example.data.model.AppSettings
import com.example.data.model.AvatarConfig
import com.example.data.model.BanDuration
import com.example.data.model.GameRoom
import com.example.data.model.GunConfig
import com.example.data.model.MatchRecord
import com.example.data.model.MatchResultSummary
import com.example.data.model.MatchmakingState
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.data.model.WeaponCatalog
import com.example.data.preferences.SettingsRepository
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(
    private val repository: SightlineRepository,
    private val settingsRepository: SettingsRepository,
    private val currentUserId: String,
    private val firebaseUser: FirebaseUser,
) : ViewModel() {

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private val _activeRoomCode = MutableStateFlow<String?>(null)
    val activeRoomCode: StateFlow<String?> = _activeRoomCode.asStateFlow()

    private val _lastMatchResult = MutableStateFlow<MatchResultSummary?>(null)
    val lastMatchResult: StateFlow<MatchResultSummary?> = _lastMatchResult.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _streamError = MutableStateFlow<String?>(null)
    val streamError: StateFlow<String?> = _streamError.asStateFlow()

    private val _matchmakingState = MutableStateFlow<MatchmakingState>(MatchmakingState.Idle)
    val matchmakingState: StateFlow<MatchmakingState> = _matchmakingState.asStateFlow()

    private var matchmakingJob: Job? = null
    private var matchmakingObserveJob: Job? = null

    private val _retryTrigger = MutableStateFlow(0)

    val settings: StateFlow<AppSettings> = settingsRepository.settingsFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = AppSettings(),
        )

    val userState: StateFlow<UiState<UserProfile?>> = _retryTrigger
        .flatMapLatest {
            repository.observeUserProfile(currentUserId)
                .map<UserProfile?, UiState<UserProfile?>> {
                    _streamError.value = null
                    UiState.Success(it)
                }
                .catch { error -> handleStreamError(error, "profile") { emit(UiState.Error(it)) } }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = UiState.Loading,
        )

    val gunsState: StateFlow<Map<String, GunConfig>> = _retryTrigger
        .flatMapLatest {
            repository.observeGuns(currentUserId)
                .catch { error ->
                    if (isPureCancellation(error)) throw error
                    Log.w(TAG, "Falling back to default gun configs", error)
                    _streamError.value = "Using cached weapon defaults: ${error.localizedMessage ?: "connection error"}"
                    emit(WeaponCatalog.defaults)
                }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = WeaponCatalog.defaults,
        )

    val userMatches: StateFlow<List<MatchRecord>> = _retryTrigger
        .flatMapLatest {
            repository.observeUserMatches(currentUserId)
                .catch { error ->
                    if (isPureCancellation(error)) throw error
                    Log.w(TAG, "Could not observe match history", error)
                    _streamError.value = error.localizedMessage ?: "Could not sync match history."
                    emit(emptyList())
                }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = emptyList(),
        )

    val rejoinableRooms: StateFlow<List<GameRoom>> = _retryTrigger
        .flatMapLatest {
            repository.observeUserActiveRooms(currentUserId)
                .catch { error ->
                    if (isPureCancellation(error)) throw error
                    Log.w(TAG, "Could not observe active rooms", error)
                    _streamError.value = error.localizedMessage ?: "Could not sync active rooms."
                    emit(emptyList())
                }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = emptyList(),
        )

    val currentRoom: StateFlow<GameRoom?> = _activeRoomCode
        .flatMapLatest { code ->
            if (code.isNullOrBlank()) flowOf(null)
            else _retryTrigger.flatMapLatest {
                repository.observeRoom(code, currentUserId)
                    .catch { error ->
                        if (isPureCancellation(error)) throw error
                        Log.w(TAG, "Error observing room $code", error)
                        _streamError.value = "Room sync lost: ${error.localizedMessage ?: "retrying needed"}"
                        emit(null)
                    }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = null,
        )

    private val isVerifiedOwnerAdmin: Boolean =
        firebaseUser.email.equals(ADMIN_EMAIL, ignoreCase = true) && firebaseUser.isEmailVerified

    // Admin streams activate when Firestore role == "admin" OR verified owner Gmail signs in
    private val isAdminFlow = userState
        .map { state ->
            isVerifiedOwnerAdmin || (state as? UiState.Success)?.data?.isAdminUser == true
        }
        .distinctUntilChanged()

    val isAdmin: StateFlow<Boolean> = isAdminFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), isVerifiedOwnerAdmin)

    val adminUsers: StateFlow<List<UserProfile>> = isAdminFlow
        .flatMapLatest { isAdmin ->
            if (!isAdmin) flowOf(emptyList())
            else _retryTrigger.flatMapLatest {
                repository.observeAllUsersAdmin(currentUserId)
                    .catch { error ->
                        if (isPureCancellation(error)) throw error
                        Log.w(TAG, "Admin users stream failed", error)
                        _streamError.value = error.localizedMessage ?: "Failed to load players."
                        emit(emptyList())
                    }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val adminMatches: StateFlow<List<MatchRecord>> = isAdminFlow
        .flatMapLatest { isAdmin ->
            if (!isAdmin) flowOf(emptyList())
            else _retryTrigger.flatMapLatest {
                repository.observeAllMatchesAdmin(currentUserId)
                    .catch { error ->
                        if (isPureCancellation(error)) throw error
                        Log.w(TAG, "Admin matches stream failed", error)
                        _streamError.value = error.localizedMessage ?: "Failed to load matches."
                        emit(emptyList())
                    }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val adminRooms: StateFlow<List<GameRoom>> = isAdminFlow
        .flatMapLatest { isAdmin ->
            if (!isAdmin) flowOf(emptyList())
            else _retryTrigger.flatMapLatest {
                repository.observeAllRoomsAdmin(currentUserId)
                    .catch { error ->
                        if (isPureCancellation(error)) throw error
                        Log.w(TAG, "Admin rooms stream failed", error)
                        _streamError.value = error.localizedMessage ?: "Failed to load live rooms."
                        emit(emptyList())
                    }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val adminLogs: StateFlow<List<AdminLog>> = isAdminFlow
        .flatMapLatest { isAdmin ->
            if (!isAdmin) flowOf(emptyList())
            else _retryTrigger.flatMapLatest {
                repository.observeAdminLogs(currentUserId)
                    .catch { error ->
                        if (isPureCancellation(error)) throw error
                        Log.w(TAG, "Admin logs stream failed", error)
                        _streamError.value = error.localizedMessage ?: "Failed to load admin logs."
                        emit(emptyList())
                    }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    init {
        viewModelScope.launch {
            repository.ensureUserProfile(firebaseUser).onFailure { err ->
                _toastMessage.value = err.localizedMessage ?: "Failed to sync account profile."
            }
            // Keep player presence fresh so admin sees accurately who is online/playing
            while (true) {
                delay(60_000L)
                repository.updateHeartbeat(currentUserId)
            }
        }
    }

    fun clearToast() {
        _toastMessage.value = null
    }

    fun clearStreamError() {
        _streamError.value = null
    }

    fun retryStreams() {
        _streamError.value = null
        _retryTrigger.value++
        viewModelScope.launch {
            repository.ensureUserProfile(firebaseUser).onFailure { err ->
                _toastMessage.value = err.localizedMessage ?: "Failed to sync account profile."
            }
        }
    }

    fun showMessage(message: String) {
        _toastMessage.value = message
    }

    fun refreshHeartbeat() {
        viewModelScope.launch {
            repository.updateHeartbeat(currentUserId).onFailure { err ->
                Log.w(TAG, "Heartbeat refresh failed", err)
            }
        }
    }

    // ---------- Settings ----------

    fun setBloodEffects(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setBloodEffects(enabled) }
    }

    fun setSoundEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setSoundEnabled(enabled) }
    }

    fun setHapticsEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setHapticsEnabled(enabled) }
    }

    fun setSkeletonOverlay(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setSkeletonOverlay(enabled) }
    }

    fun acceptSafetyGuidelines() {
        viewModelScope.launch { settingsRepository.setSafetyAccepted(true) }
    }

    fun setAimSensitivity(value: Float) {
        viewModelScope.launch { settingsRepository.setAimSensitivity(value) }
    }

    // ---------- Profile & Armory ----------

    fun updateCallsign(newName: String) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.updateDisplayName(currentUserId, newName)
                .onSuccess { _toastMessage.value = "Callsign updated" }
                .onFailure { _toastMessage.value = it.localizedMessage ?: "Could not update callsign" }
            _isBusy.value = false
        }
    }

    fun saveAvatar(avatar: AvatarConfig, onSaved: () -> Unit) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.updateAvatar(currentUserId, avatar)
                .onSuccess {
                    _toastMessage.value = "Avatar updated"
                    onSaved()
                }
                .onFailure { _toastMessage.value = it.localizedMessage ?: "Could not save avatar" }
            _isBusy.value = false
        }
    }

    fun selectGun(gunId: String) {
        val profile = (userState.value as? UiState.Success)?.data ?: return
        if (gunId !in profile.ownedGuns) {
            _toastMessage.value = "Unlock this weapon in the Armory first."
            return
        }
        viewModelScope.launch {
            repository.selectGun(currentUserId, gunId)
                .onSuccess { _toastMessage.value = "${WeaponCatalog.shortLabel(gunId)} equipped" }
                .onFailure { _toastMessage.value = it.localizedMessage ?: "Failed to equip weapon" }
        }
    }

    fun buyGun(gun: GunConfig) {
        val profile = (userState.value as? UiState.Success)?.data ?: return
        viewModelScope.launch {
            _isBusy.value = true
            repository.purchaseGun(currentUserId, gun, profile.ownedGuns, profile.coins)
                .onSuccess { _toastMessage.value = "Unlocked ${gun.name}!" }
                .onFailure { _toastMessage.value = it.localizedMessage ?: "Could not unlock weapon" }
            _isBusy.value = false
        }
    }

    // ---------- Multiplayer Lobby & Rooms ----------

    fun createRoom(durationSec: Long = 120L, onCreated: (String) -> Unit) {
        val profile = (userState.value as? UiState.Success)?.data ?: return
        if (profile.isCurrentlyBanned) {
            _toastMessage.value = "Suspended accounts cannot create matches."
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            repository.createRoom(profile, durationSec)
                .onSuccess { code ->
                    _activeRoomCode.value = code
                    onCreated(code)
                }
                .onFailure { err ->
                    _toastMessage.value = err.localizedMessage ?: "Failed to create room"
                }
            _isBusy.value = false
        }
    }

    fun joinRoom(roomCode: String, onJoined: (String) -> Unit) {
        val profile = (userState.value as? UiState.Success)?.data ?: return
        if (profile.isCurrentlyBanned) {
            _toastMessage.value = "Suspended accounts cannot join matches."
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            repository.joinRoom(roomCode, profile)
                .onSuccess { code ->
                    _activeRoomCode.value = code
                    onJoined(code)
                }
                .onFailure { err ->
                    _toastMessage.value = err.localizedMessage ?: "Failed to join room"
                }
            _isBusy.value = false
        }
    }

    fun setActiveRoomCode(code: String?) {
        _activeRoomCode.value = code
    }

    fun startRandomMatchmaking() {
        val profile = (userState.value as? UiState.Success)?.data ?: return
        if (profile.isCurrentlyBanned) {
            _toastMessage.value = "Suspended accounts cannot enter matchmaking."
            return
        }
        matchmakingJob?.cancel()
        matchmakingObserveJob?.cancel()
        _matchmakingState.value = MatchmakingState.Searching(secondsRemaining = MATCHMAKING_TIMEOUT_SEC)

        matchmakingJob = viewModelScope.launch {
            repository.enqueueMatchmaking(profile).onFailure { err ->
                _matchmakingState.value = MatchmakingState.Error(
                    err.localizedMessage ?: "Could not join matchmaking queue.",
                )
                return@launch
            }

            // Listen for another player matching us atomically
            matchmakingObserveJob = viewModelScope.launch {
                repository.observeQueueEntry(currentUserId)
                    .catch { err ->
                        if (isPureCancellation(err)) throw err
                        Log.w(TAG, "Queue listener failed", err)
                    }
                    .collect { entry ->
                        if (entry != null && entry.status == "matched" && entry.roomCode.length == 6) {
                            _activeRoomCode.value = entry.roomCode
                            _matchmakingState.value = MatchmakingState.MatchFound(entry.roomCode)
                            repository.cancelMatchmaking(currentUserId)
                            matchmakingJob?.cancel()
                        }
                    }
            }

            var staleTotal = 0
            for (elapsed in 0 until MATCHMAKING_TIMEOUT_SEC) {
                val remaining = MATCHMAKING_TIMEOUT_SEC - elapsed
                _matchmakingState.value = MatchmakingState.Searching(remaining, staleTotal)

                // Every 3s scan queue & run atomic claim transaction; refresh heartbeat every 4s
                if (elapsed % 3 == 0) {
                    val result = repository.attemptAtomicMatchmaking(profile)
                    result.onSuccess { (roomCode, cleaned) ->
                        staleTotal += cleaned
                        if (roomCode != null) {
                            _activeRoomCode.value = roomCode
                            _matchmakingState.value = MatchmakingState.MatchFound(roomCode)
                            matchmakingObserveJob?.cancel()
                            repository.cancelMatchmaking(currentUserId)
                            return@launch
                        }
                    }.onFailure { err ->
                        Log.w(TAG, "Matchmaking scan attempt failed", err)
                    }
                }
                if (elapsed > 0 && elapsed % 4 == 0) {
                    repository.refreshQueueHeartbeat(currentUserId).onFailure { err ->
                        Log.w(TAG, "Queue heartbeat refresh failed", err)
                    }
                }
                delay(1000L)
            }

            // 20 seconds elapsed — remove our queue entry and offer clearly labelled Bot Match
            matchmakingObserveJob?.cancel()
            repository.cancelMatchmaking(currentUserId)
            _matchmakingState.value = MatchmakingState.TimeoutOfferBot
        }
    }

    fun cancelRandomMatchmaking() {
        matchmakingJob?.cancel()
        matchmakingObserveJob?.cancel()
        _matchmakingState.value = MatchmakingState.Idle
        viewModelScope.launch {
            repository.cancelMatchmaking(currentUserId)
        }
    }

    fun resetMatchmakingState() {
        _matchmakingState.value = MatchmakingState.Idle
    }

    fun toggleReady(room: GameRoom, gunId: String) {
        val isHost = room.hostUid == currentUserId
        val nextReady = if (isHost) !room.hostReady else !room.guestReady
        viewModelScope.launch {
            repository.setPlayerReady(room, currentUserId, nextReady, gunId)
                .onFailure { _toastMessage.value = it.localizedMessage ?: "Could not update ready state" }
        }
    }

    fun leaveRoom(room: GameRoom, onDone: () -> Unit) {
        viewModelScope.launch {
            repository.leaveWaitingRoom(room, currentUserId)
            _activeRoomCode.value = null
            onDone()
        }
    }

    fun setConnectionStatus(room: GameRoom, connected: Boolean) {
        viewModelScope.launch {
            repository.setPlayerConnected(room, currentUserId, connected).onFailure { err ->
                Log.w(TAG, "Failed to update connection status", err)
            }
        }
    }

    fun startMultiplayerMatch(room: GameRoom) {
        viewModelScope.launch {
            repository.startMatch(room)
                .onFailure { _toastMessage.value = it.localizedMessage ?: "Cannot start match yet" }
        }
    }

    fun reportMultiplayerShot(
        roomCode: String,
        damageToOpponent: Int,
        hitNote: String,
        gunId: String,
        shotsDelta: Int,
        hitsDelta: Int,
        onError: ((String) -> Unit)? = null,
    ) {
        viewModelScope.launch {
            repository.reportShotAndHit(
                roomCode = roomCode,
                attackerUid = currentUserId,
                damageToOpponent = damageToOpponent,
                hitNote = hitNote,
                attackerGun = gunId,
                shotsDelta = shotsDelta,
                hitsDelta = hitsDelta,
            ).onFailure { err ->
                val msg = err.localizedMessage ?: "Shot sync failed. Check internet connection."
                Log.w(TAG, "reportMultiplayerShot failed", err)
                onError?.invoke(msg)
            }
        }
    }

    fun completePracticeMatch(
        kills: Int,
        deaths: Int,
        shots: Int,
        hits: Int,
        gunId: String,
        durationSec: Int,
        onFinished: () -> Unit,
    ) {
        val profile = (userState.value as? UiState.Success)?.data
        val gunName = gunsState.value[gunId]?.name ?: WeaponCatalog.shortLabel(gunId)
        val coinsEarned = (kills * 15 + hits * 2).coerceIn(10, 120)
        _lastMatchResult.value = MatchResultSummary(
            mode = "practice",
            isVictory = kills >= 3 || hits >= 5,
            title = if (kills >= 3) "RANGE CLEARED" else "DRILL COMPLETE",
            kills = kills,
            deaths = deaths,
            shots = shots,
            hits = hits,
            coinsEarned = coinsEarned,
            gunName = gunName,
            durationSec = durationSec,
            myAvatar = profile?.avatarConfig ?: AvatarConfig(),
            myPhotoUrl = profile?.photo ?: "",
        )
        viewModelScope.launch {
            repository.recordMatchStats(
                userId = currentUserId,
                killsDelta = kills.toLong(),
                deathsDelta = deaths.toLong(),
                shotsDelta = shots.toLong(),
                hitsDelta = hits.toLong(),
                coinsDelta = coinsEarned.toLong(),
            ).onFailure { err ->
                _toastMessage.value = "Stats will sync when online: ${err.localizedMessage ?: "offline"}"
            }
            repository.saveMatchRecord(
                MatchRecord(
                    mode = "practice",
                    roomCode = "RANGE",
                    participantUids = listOf(currentUserId),
                    hostUid = currentUserId,
                    hostName = profile?.name ?: "Agent",
                    hostKills = kills.toLong(),
                    hostDeaths = deaths.toLong(),
                    hostShots = shots.toLong(),
                    hostHits = hits.toLong(),
                    hostGun = gunId,
                    guestUid = "",
                    guestName = "Practice Target",
                    guestGun = "pistol",
                    winnerUid = if (kills > 0) currentUserId else "",
                    durationSec = durationSec.toLong(),
                ),
            ).onFailure { err ->
                _toastMessage.value = "Match record save failed: ${err.localizedMessage ?: "offline"}"
            }
            onFinished()
        }
    }

    fun completeBotMatch(
        kills: Int,
        deaths: Int,
        botKills: Int,
        shots: Int,
        hits: Int,
        gunId: String,
        durationSec: Int,
        onFinished: () -> Unit,
    ) {
        val profile = (userState.value as? UiState.Success)?.data
        val gunName = gunsState.value[gunId]?.name ?: WeaponCatalog.shortLabel(gunId)
        val isVictory = kills > botKills
        val isDraw = kills == botKills
        val coinsEarned = (if (isVictory) 55 else if (isDraw) 35 else 20) + (kills * 10).coerceAtMost(80)
        _lastMatchResult.value = MatchResultSummary(
            mode = "bot",
            isVictory = isVictory,
            title = when {
                isVictory -> "BOT DEFEATED"
                isDraw -> "BOT DRAW"
                else -> "BOT WON"
            },
            kills = kills,
            deaths = deaths,
            shots = shots,
            hits = hits,
            coinsEarned = coinsEarned,
            gunName = gunName,
            durationSec = durationSec,
            opponentName = "RECON-9 [BOT]",
            opponentKills = botKills,
            myAvatar = profile?.avatarConfig ?: AvatarConfig(),
            myPhotoUrl = profile?.photo ?: "",
            opponentAvatar = AvatarConfig(
                configured = true,
                faceShape = "square",
                skinTone = "deep",
                hairStyle = "none",
                eyeStyle = "sharp",
                eyeColor = "amber",
                glasses = "visor",
                outfit = "phantom",
                outfitColor = "crimson",
            ),
        )
        viewModelScope.launch {
            repository.recordMatchStats(
                userId = currentUserId,
                killsDelta = kills.toLong(),
                deathsDelta = deaths.toLong(),
                shotsDelta = shots.toLong(),
                hitsDelta = hits.toLong(),
                coinsDelta = coinsEarned.toLong(),
            ).onFailure { err ->
                _toastMessage.value = "Stats will sync when online: ${err.localizedMessage ?: "offline"}"
            }
            repository.saveMatchRecord(
                MatchRecord(
                    mode = "bot",
                    roomCode = "BOT",
                    participantUids = listOf(currentUserId),
                    hostUid = currentUserId,
                    hostName = profile?.name ?: "Agent",
                    hostKills = kills.toLong(),
                    hostDeaths = deaths.toLong(),
                    hostShots = shots.toLong(),
                    hostHits = hits.toLong(),
                    hostGun = gunId,
                    guestUid = "bot",
                    guestName = "RECON-9 [BOT]",
                    guestKills = botKills.toLong(),
                    guestDeaths = kills.toLong(),
                    guestGun = "rifle",
                    winnerUid = when {
                        isVictory -> currentUserId
                        isDraw -> "draw"
                        else -> "bot"
                    },
                    durationSec = durationSec.toLong(),
                ),
            ).onFailure { err ->
                _toastMessage.value = "Bot match record save failed: ${err.localizedMessage ?: "offline"}"
            }
            onFinished()
        }
    }

    fun completeAirTargetsMatch(
        score: Int,
        wave: Int,
        destroyed: Int,
        shots: Int,
        hits: Int,
        gunId: String,
        durationSec: Int,
        onFinished: () -> Unit,
    ) {
        val profile = (userState.value as? UiState.Success)?.data
        val gunName = gunsState.value[gunId]?.name ?: WeaponCatalog.shortLabel(gunId)
        val coinsEarned = (score / 18 + wave * 12).coerceIn(15, 180)
        _lastMatchResult.value = MatchResultSummary(
            mode = "air",
            isVictory = wave >= 2 || destroyed >= 4,
            title = if (wave >= 3) "SKY ACE" else "AIR SORTIE DONE",
            kills = destroyed,
            deaths = 0,
            shots = shots,
            hits = hits,
            coinsEarned = coinsEarned,
            gunName = gunName,
            durationSec = durationSec,
            myAvatar = profile?.avatarConfig ?: AvatarConfig(),
            myPhotoUrl = profile?.photo ?: "",
            score = score,
            waveReached = wave,
        )
        viewModelScope.launch {
            repository.recordMatchStats(
                userId = currentUserId,
                killsDelta = destroyed.toLong(),
                deathsDelta = 0L,
                shotsDelta = shots.toLong(),
                hitsDelta = hits.toLong(),
                coinsDelta = coinsEarned.toLong(),
            ).onFailure { err ->
                _toastMessage.value = "Stats will sync when online: ${err.localizedMessage ?: "offline"}"
            }
            repository.saveMatchRecord(
                MatchRecord(
                    mode = "air",
                    roomCode = "W$wave",
                    participantUids = listOf(currentUserId),
                    hostUid = currentUserId,
                    hostName = profile?.name ?: "Agent",
                    hostKills = destroyed.toLong(),
                    hostDeaths = 0L,
                    hostShots = shots.toLong(),
                    hostHits = hits.toLong(),
                    hostGun = gunId,
                    guestUid = "air_wave",
                    guestName = "Sky Wave $wave ($score pts)",
                    guestGun = "pistol",
                    winnerUid = if (destroyed > 0) currentUserId else "",
                    durationSec = durationSec.toLong(),
                ),
            ).onFailure { err ->
                _toastMessage.value = "Air match record save failed: ${err.localizedMessage ?: "offline"}"
            }
            onFinished()
        }
    }

    fun completeMultiplayerMatch(room: GameRoom, onFinished: () -> Unit) {
        viewModelScope.launch {
            val finalized = repository.finishRoom(room).onFailure { err ->
                _toastMessage.value = "Room finalization error: ${err.localizedMessage ?: "offline"}"
            }.getOrDefault(room)
            val isHost = finalized.hostUid == currentUserId
            val myKills = if (isHost) finalized.hostKills.toInt() else finalized.guestKills.toInt()
            val myDeaths = if (isHost) finalized.hostDeaths.toInt() else finalized.guestDeaths.toInt()
            val myShots = if (isHost) finalized.hostShots.toInt() else finalized.guestShots.toInt()
            val myHits = if (isHost) finalized.hostHits.toInt() else finalized.guestHits.toInt()
            val myGun = if (isHost) finalized.hostGun else finalized.guestGun
            val oppName = if (isHost) finalized.guestName else finalized.hostName
            val oppKills = if (isHost) finalized.guestKills.toInt() else finalized.hostKills.toInt()
            val isVictory = finalized.winnerUid == currentUserId
            val isDraw = finalized.winnerUid == "draw"
            val coinsEarned = (if (isVictory) 90 else if (isDraw) 50 else 30) + (myKills * 12).coerceAtMost(120)

            _lastMatchResult.value = MatchResultSummary(
                mode = "multiplayer",
                isVictory = isVictory,
                title = when {
                    isVictory -> "VICTORY"
                    isDraw -> "DRAW"
                    else -> "DEFEAT"
                },
                kills = myKills,
                deaths = myDeaths,
                shots = myShots,
                hits = myHits,
                coinsEarned = coinsEarned,
                gunName = gunsState.value[myGun]?.name ?: WeaponCatalog.shortLabel(myGun),
                durationSec = finalized.durationSec.toInt(),
                opponentName = oppName,
                opponentKills = oppKills,
                myAvatar = if (isHost) finalized.hostAvatarConfig else finalized.guestAvatarConfig,
                myPhotoUrl = (userState.value as? UiState.Success)?.data?.photo ?: "",
                opponentAvatar = if (isHost) finalized.guestAvatarConfig else finalized.hostAvatarConfig,
            )

            repository.recordMatchStats(
                userId = currentUserId,
                killsDelta = myKills.toLong(),
                deathsDelta = myDeaths.toLong(),
                shotsDelta = myShots.toLong(),
                hitsDelta = myHits.toLong(),
                coinsDelta = coinsEarned.toLong(),
            )

            if (isHost) {
                repository.saveMatchRecord(
                    MatchRecord(
                        id = "room_${finalized.code}_${finalized.startedAtMillis}",
                        mode = "multiplayer",
                        roomCode = finalized.code,
                        participantUids = finalized.memberUids,
                        hostUid = finalized.hostUid,
                        hostName = finalized.hostName,
                        hostKills = finalized.hostKills,
                        hostDeaths = finalized.hostDeaths,
                        hostShots = finalized.hostShots,
                        hostHits = finalized.hostHits,
                        hostGun = finalized.hostGun,
                        guestUid = finalized.guestUid,
                        guestName = finalized.guestName,
                        guestKills = finalized.guestKills,
                        guestDeaths = finalized.guestDeaths,
                        guestShots = finalized.guestShots,
                        guestHits = finalized.guestHits,
                        guestGun = finalized.guestGun,
                        winnerUid = finalized.winnerUid,
                        durationSec = finalized.durationSec,
                    ),
                )
            }
            _activeRoomCode.value = null
            onFinished()
        }
    }

    // ---------- Admin Actions ----------

    fun adminBanUser(targetUid: String, reason: String, duration: BanDuration) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.adminBanUser(targetUid, reason, duration)
                .onSuccess { _toastMessage.value = "Account banned (${duration.label})" }
                .onFailure { _toastMessage.value = it.localizedMessage ?: "Ban failed (admin rule check)" }
            _isBusy.value = false
        }
    }

    fun adminUnbanUser(targetUid: String) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.adminUnbanUser(targetUid)
                .onSuccess { _toastMessage.value = "Account unbanned" }
                .onFailure { _toastMessage.value = it.localizedMessage ?: "Unban failed" }
            _isBusy.value = false
        }
    }

    fun adminToggleUserGun(targetUser: UserProfile, gunId: String, grant: Boolean) {
        viewModelScope.launch {
            repository.adminToggleUserGun(targetUser, gunId, grant)
                .onSuccess {
                    _toastMessage.value = if (grant) {
                        "Granted ${WeaponCatalog.shortLabel(gunId)}"
                    } else {
                        "Removed ${WeaponCatalog.shortLabel(gunId)}"
                    }
                }
                .onFailure { _toastMessage.value = it.localizedMessage ?: "Failed to update inventory" }
        }
    }

    fun adminSaveGunConfig(config: GunConfig) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.adminUpdateGunConfig(config)
                .onSuccess { _toastMessage.value = "Saved ${config.name} balance globally" }
                .onFailure { _toastMessage.value = it.localizedMessage ?: "Failed to save weapon config" }
            _isBusy.value = false
        }
    }

    private fun isPureCancellation(error: Throwable): Boolean {
        val fsErr = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        return fsErr == null && error is CancellationException
    }

    private suspend fun handleStreamError(
        error: Throwable,
        label: String,
        onEmitError: suspend (String) -> Unit,
    ) {
        val fsErr = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (fsErr == null && error is CancellationException) throw error
        val root = fsErr ?: error
        Log.w(TAG, "Stream error ($label)", root)
        onEmitError(root.message ?: "Unable to load $label.")
    }

    override fun onCleared() {
        matchmakingJob?.cancel()
        matchmakingObserveJob?.cancel()
        super.onCleared()
    }

    private companion object {
        const val TAG = "MainViewModel"
        const val STOP_TIMEOUT_MS = 5000L
        const val MATCHMAKING_TIMEOUT_SEC = 20
        const val ADMIN_EMAIL = "musaalibbbb1@gmail.com"
    }
}
