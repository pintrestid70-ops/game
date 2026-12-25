package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.GunConfig
import com.example.data.model.WeaponCatalog
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class GameMatchUiState(
    val sessionKey: String = "",
    val isMultiplayer: Boolean = false,
    val isBotMatch: Boolean = false,
    val activeGunId: String = "pistol",
    val ammo: Int = 12,
    val isReloading: Boolean = false,
    val reloadProgress: Float = 0f,
    val lastShotMs: Long = 0L,
    val zoomLevel: Float = 1f,
    val localPlayerHealth: Int = 100,
    val localDeaths: Int = 0,
    val localBotKills: Int = 0,
    val localTargetHealth: Int = 100,
    val localKills: Int = 0,
    val localShots: Int = 0,
    val localHits: Int = 0,
    val elapsedSec: Int = 0,
    val matchDurationSec: Int = 180,
    val matchFinishedTriggered: Boolean = false,
    val prevMyHealth: Int? = null,
    val lastHitWasHead: Boolean = false,
    val killFeedMessage: String? = null,
    val isPausedForBackground: Boolean = false,
    val isPaused: Boolean = false,
    val cameraError: String? = null,
    val syncError: String? = null,
    val poseError: String? = null,
    val fps: Int = 30,
)

/**
 * Retains live match state across configuration changes (portrait <-> landscape rotation)
 * so players never lose health, kills, shots, ammo, reload progress, zoom, timer, or room state.
 */
class GameMatchViewModel : ViewModel() {
    private val _state = MutableStateFlow(GameMatchUiState())
    val state: StateFlow<GameMatchUiState> = _state.asStateFlow()

    private var timerJob: Job? = null
    private var reloadJob: Job? = null
    private var killFeedJob: Job? = null
    private var botAiJob: Job? = null
    private var multiplayerStartMillis: Long = 0L
    private var onMultiplayerTimeUp: (() -> Unit)? = null

    fun ensureSession(
        sessionKey: String,
        isMultiplayer: Boolean,
        isBotMatch: Boolean = false,
        defaultGunId: String,
        guns: Map<String, GunConfig>,
        matchDurationSec: Int,
        startedAtMillis: Long,
        onTimeUp: (() -> Unit)? = null,
    ) {
        onMultiplayerTimeUp = onTimeUp
        val current = _state.value
        if (current.sessionKey == sessionKey && current.sessionKey.isNotEmpty()) {
            // Same active session (e.g. after device rotation) — preserve all combat state!
            if (isMultiplayer && startedAtMillis > 0L) {
                multiplayerStartMillis = startedAtMillis
            }
            if (current.matchDurationSec != matchDurationSec && matchDurationSec > 0) {
                _state.update { it.copy(matchDurationSec = matchDurationSec) }
            }
            if (timerJob?.isActive != true && !current.matchFinishedTriggered) {
                startTimerLoop()
            }
            if (isBotMatch && botAiJob?.isActive != true && !current.matchFinishedTriggered) {
                startBotAiLoop()
            }
            return
        }

        // Brand new session: reset everything cleanly
        reloadJob?.cancel()
        killFeedJob?.cancel()
        timerJob?.cancel()
        botAiJob?.cancel()
        multiplayerStartMillis = startedAtMillis

        val gunId = defaultGunId.takeIf { it in WeaponCatalog.orderedIds } ?: "pistol"
        val magSize = (guns[gunId] ?: WeaponCatalog.defaults[gunId] ?: WeaponCatalog.defaults["pistol"]!!).magSize.toInt()
        val initialElapsed = if (isMultiplayer && startedAtMillis > 0L) {
            ((System.currentTimeMillis() - startedAtMillis) / 1000L).toInt().coerceAtLeast(0)
        } else 0

        _state.value = GameMatchUiState(
            sessionKey = sessionKey,
            isMultiplayer = isMultiplayer,
            isBotMatch = isBotMatch,
            activeGunId = gunId,
            ammo = magSize,
            matchDurationSec = matchDurationSec.coerceAtLeast(30),
            elapsedSec = initialElapsed,
            prevMyHealth = 100,
        )
        startTimerLoop()
        if (isBotMatch) {
            startBotAiLoop()
        }
    }

    fun endSession() {
        reloadJob?.cancel()
        killFeedJob?.cancel()
        timerJob?.cancel()
        botAiJob?.cancel()
        onMultiplayerTimeUp = null
        multiplayerStartMillis = 0L
        _state.value = GameMatchUiState()
    }

    fun updateMultiplayerClock(startedAtMillis: Long, durationSec: Int, onTimeUp: () -> Unit) {
        onMultiplayerTimeUp = onTimeUp
        if (startedAtMillis > 0L) {
            multiplayerStartMillis = startedAtMillis
        }
        if (durationSec > 0 && _state.value.matchDurationSec != durationSec) {
            _state.update { it.copy(matchDurationSec = durationSec) }
        }
    }

    fun selectGun(gunId: String, guns: Map<String, GunConfig>) {
        if (gunId == _state.value.activeGunId) return
        reloadJob?.cancel()
        val magSize = (guns[gunId] ?: WeaponCatalog.defaults[gunId] ?: WeaponCatalog.defaults["pistol"]!!).magSize.toInt()
        _state.update {
            it.copy(
                activeGunId = gunId,
                ammo = magSize,
                isReloading = false,
                reloadProgress = 0f,
            )
        }
    }

    fun cycleZoom() {
        _state.update {
            val next = when (it.zoomLevel) {
                1f -> 2f
                2f -> 3f
                else -> 1f
            }
            it.copy(zoomLevel = next)
        }
    }

    fun tryConsumeShot(activeGun: GunConfig, nowMs: Long): Boolean {
        val cur = _state.value
        if (cur.isReloading || cur.isPaused || cur.matchFinishedTriggered || nowMs - cur.lastShotMs < activeGun.fireRateMs) {
            return false
        }
        if (cur.ammo <= 0) return false
        _state.update {
            it.copy(
                lastShotMs = nowMs,
                ammo = (it.ammo - 1).coerceAtLeast(0),
                localShots = it.localShots + 1,
            )
        }
        return true
    }

    fun recordHit(isHeadshot: Boolean, dealtDamage: Int, isMultiplayer: Boolean): Boolean {
        var eliminated = false
        _state.update { cur ->
            if (isMultiplayer) {
                cur.copy(
                    localHits = cur.localHits + 1,
                    lastHitWasHead = isHeadshot,
                )
            } else {
                val nextHp = (cur.localTargetHealth - dealtDamage).coerceAtLeast(0)
                if (nextHp <= 0) {
                    eliminated = true
                    cur.copy(
                        localHits = cur.localHits + 1,
                        lastHitWasHead = isHeadshot,
                        localKills = cur.localKills + 1,
                        localTargetHealth = 100,
                    )
                } else {
                    cur.copy(
                        localHits = cur.localHits + 1,
                        lastHitWasHead = isHeadshot,
                        localTargetHealth = nextHp,
                    )
                }
            }
        }
        if (eliminated) {
            showKillFeed(if (isHeadshot) "HEADSHOT ELIMINATION!" else "TARGET ELIMINATED", 1800L)
        }
        return eliminated
    }

    fun startReload(activeGun: GunConfig, onReloadStarted: () -> Unit) {
        val cur = _state.value
        if (cur.isReloading || cur.ammo >= activeGun.magSize.toInt()) return
        reloadJob?.cancel()
        onReloadStarted()
        _state.update { it.copy(isReloading = true, reloadProgress = 0f) }
        val targetMag = activeGun.magSize.toInt()
        val steps = 20
        val stepDelay = (activeGun.reloadTimeMs / steps).coerceAtLeast(15L)
        reloadJob = viewModelScope.launch {
            for (i in 1..steps) {
                delay(stepDelay)
                _state.update { it.copy(reloadProgress = i.toFloat() / steps.toFloat()) }
            }
            _state.update {
                it.copy(
                    ammo = targetMag,
                    isReloading = false,
                    reloadProgress = 0f,
                )
            }
        }
    }

    fun showKillFeed(message: String, durationMs: Long = 2200L) {
        killFeedJob?.cancel()
        _state.update { it.copy(killFeedMessage = message) }
        killFeedJob = viewModelScope.launch {
            delay(durationMs)
            _state.update { current ->
                if (current.killFeedMessage == message) current.copy(killFeedMessage = null) else current
            }
        }
    }

    fun updateObservedPlayerHealth(health: Int): Boolean {
        val prev = _state.value.prevMyHealth
        _state.update { it.copy(prevMyHealth = health) }
        return prev != null && health < prev
    }

    fun markMatchFinished(): Boolean {
        if (_state.value.matchFinishedTriggered) return false
        _state.update { it.copy(matchFinishedTriggered = true) }
        timerJob?.cancel()
        reloadJob?.cancel()
        botAiJob?.cancel()
        return true
    }

    fun setAppBackgrounded(backgrounded: Boolean) {
        _state.update { it.copy(isPausedForBackground = backgrounded) }
    }

    fun setPaused(paused: Boolean) {
        _state.update { it.copy(isPaused = paused) }
    }

    fun setCameraError(message: String?) {
        _state.update { it.copy(cameraError = message) }
    }

    fun setSyncError(message: String?) {
        _state.update { it.copy(syncError = message) }
    }

    fun setPoseError(message: String?) {
        _state.update { it.copy(poseError = message) }
    }

    fun setFps(fps: Int) {
        _state.update { it.copy(fps = fps) }
    }

    private fun startTimerLoop() {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (!_state.value.matchFinishedTriggered) {
                delay(1000L)
                val cur = _state.value
                if (cur.matchFinishedTriggered) break
                if (cur.isMultiplayer) {
                    if (multiplayerStartMillis > 0L) {
                        val elapsed = ((System.currentTimeMillis() - multiplayerStartMillis) / 1000L)
                            .toInt()
                            .coerceAtLeast(0)
                        _state.update { it.copy(elapsedSec = elapsed) }
                        if (elapsed >= cur.matchDurationSec) {
                            _state.update { it.copy(matchFinishedTriggered = true) }
                            onMultiplayerTimeUp?.invoke()
                            break
                        }
                    }
                } else {
                    if (!cur.isPausedForBackground && !cur.isPaused) {
                        val nextElapsed = cur.elapsedSec + 1
                        _state.update { it.copy(elapsedSec = nextElapsed) }
                        if (cur.isBotMatch && nextElapsed >= cur.matchDurationSec) {
                            _state.update { it.copy(matchFinishedTriggered = true) }
                            botAiJob?.cancel()
                            onMultiplayerTimeUp?.invoke()
                            break
                        }
                    }
                }
            }
        }
    }

    private fun startBotAiLoop() {
        botAiJob?.cancel()
        botAiJob = viewModelScope.launch {
            while (!_state.value.matchFinishedTriggered && _state.value.isBotMatch) {
                val delayMs = (3800L..6200L).random()
                delay(delayMs)
                val cur = _state.value
                if (cur.matchFinishedTriggered || !cur.isBotMatch || cur.isPausedForBackground || cur.isPaused) continue
                val dmg = (14..24).random()
                val nextHp = (cur.localPlayerHealth - dmg).coerceAtLeast(0)
                if (nextHp <= 0) {
                    _state.update {
                        it.copy(
                            localPlayerHealth = 100,
                            localDeaths = it.localDeaths + 1,
                            localBotKills = it.localBotKills + 1,
                        )
                    }
                    showKillFeed("RECON-9 [BOT] tagged you!", 1900L)
                } else {
                    _state.update { it.copy(localPlayerHealth = nextHp) }
                }
            }
        }
    }

    override fun onCleared() {
        timerJob?.cancel()
        reloadJob?.cancel()
        killFeedJob?.cancel()
        botAiJob?.cancel()
        super.onCleared()
    }
}
