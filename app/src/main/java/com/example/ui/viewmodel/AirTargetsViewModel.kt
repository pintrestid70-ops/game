package com.example.ui.viewmodel

import androidx.compose.ui.graphics.Color
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.GunConfig
import com.example.game.AirExplosion
import com.example.game.AirProjectionMath
import com.example.game.AirTarget
import com.example.game.AirWaveSpawner
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.OpticalCyan
import com.example.ui.theme.TacticalCrimson
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.sin
import kotlin.random.Random

data class AirTargetsUiState(
    val sessionActive: Boolean = false,
    val wave: Int = 1,
    val score: Int = 0,
    val targetsDestroyed: Int = 0,
    val shots: Int = 0,
    val hits: Int = 0,
    val ammo: Int = 12,
    val maxAmmo: Int = 12,
    val activeGunId: String = "pistol",
    val reloading: Boolean = false,
    val zoomLevel: Float = 1f,
    val timeRemainingSec: Int = 150,
    val matchDurationSec: Int = 150,
    val targets: List<AirTarget> = emptyList(),
    val explosions: List<AirExplosion> = emptyList(),
    val waveBannerText: String? = null,
    val waveBannerUntilMs: Long = 0L,
    val lastFireMs: Long = 0L,
    val lastHitMarkerMs: Long = 0L,
    val lastHitWasKill: Boolean = false,
    val lastDamageNote: String = "Scan the sky — lock on & fire",
    val cameraError: String? = null,
    val isBackgrounded: Boolean = false,
    val isPaused: Boolean = false,
    val matchEnded: Boolean = false,
    val hasStartedTimer: Boolean = false,
)

/**
 * Holds ALL Air Targets match state across portrait/landscape configuration changes so waves,
 * score, ammo, timer, and flying target positions never reset when rotating the phone.
 */
class AirTargetsViewModel : ViewModel() {

    private val _state = MutableStateFlow(AirTargetsUiState())
    val state: StateFlow<AirTargetsUiState> = _state.asStateFlow()

    private var timerJob: Job? = null
    private var reloadJob: Job? = null
    private var nextEntityId = 1L
    private var simClockSec = 0f
    private var wavePendingRespawnAtMs = 0L

    fun startSessionIfNeeded(gun: GunConfig, durationSec: Int = 150, baseAzimuthDeg: Float = 0f) {
        val current = _state.value
        if (current.sessionActive) return

        val now = System.currentTimeMillis()
        val initialTargets = AirWaveSpawner.spawnWave(1, baseAzimuthDeg) { nextEntityId++ }
        wavePendingRespawnAtMs = 0L
        simClockSec = 0f
        _state.value = AirTargetsUiState(
            sessionActive = true,
            wave = 1,
            ammo = gun.magSize.toInt(),
            maxAmmo = gun.magSize.toInt(),
            activeGunId = gun.id,
            timeRemainingSec = durationSec,
            matchDurationSec = durationSec,
            targets = initialTargets,
            waveBannerText = "WAVE 1 INCOMING",
            waveBannerUntilMs = now + 1800L,
            lastDamageNote = "Wave 1: ${initialTargets.size} air contacts",
            hasStartedTimer = true,
        )
        startTimerLoop()
    }

    private fun startTimerLoop() {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (_state.value.sessionActive && !_state.value.matchEnded) {
                delay(1000L)
                val s = _state.value
                if (s.isBackgrounded || s.isPaused) continue
                val next = (s.timeRemainingSec - 1).coerceAtLeast(0)
                _state.update {
                    it.copy(
                        timeRemainingSec = next,
                        matchEnded = next == 0,
                    )
                }
            }
        }
    }

    fun syncEquippedGun(gun: GunConfig) {
        val s = _state.value
        if (!s.sessionActive || s.activeGunId == gun.id) return
        reloadJob?.cancel()
        _state.update {
            it.copy(
                activeGunId = gun.id,
                ammo = gun.magSize.toInt(),
                maxAmmo = gun.magSize.toInt(),
                reloading = false,
            )
        }
    }

    fun setAppBackgrounded(bg: Boolean) {
        _state.update { it.copy(isBackgrounded = bg) }
    }

    fun setPaused(paused: Boolean) {
        _state.update { it.copy(isPaused = paused) }
    }

    fun cycleZoom() {
        _state.update {
            val next = when {
                it.zoomLevel < 1.5f -> 2f
                it.zoomLevel < 2.5f -> 3f
                else -> 1f
            }
            it.copy(zoomLevel = next)
        }
    }

    fun setCameraError(message: String?) {
        _state.update { it.copy(cameraError = message) }
    }

    fun stepSimulation(dtSec: Float, nowMs: Long, currentCamAzDeg: Float) {
        val s = _state.value
        if (!s.sessionActive || s.matchEnded || s.isBackgrounded || s.isPaused) return
        val dt = dtSec.coerceIn(0f, 0.08f)
        simClockSec += dt

        val updatedTargets = s.targets.map { t ->
            val nextAz = AirProjectionMath.wrapAngle180(t.azimuthDeg + t.yawSpeedDeg * dt)
            val bob = sin(simClockSec * (if (t.type.isHeavy) 0.9f else 2.1f) + t.bobPhase) * t.bobAmpDeg * dt * 1.4f
            val nextEl = (t.elevationDeg + bob).coerceIn(t.type.minElevDeg - 4f, t.type.maxElevDeg + 6f)
            t.copy(azimuthDeg = nextAz, elevationDeg = nextEl)
        }

        val activeExplosions = s.explosions.filter { nowMs - it.createdAtMs < it.lifetimeMs }
        val clearedBanner = if (s.waveBannerText != null && nowMs >= s.waveBannerUntilMs) null else s.waveBannerText

        if (updatedTargets.isEmpty() && wavePendingRespawnAtMs > 0L && nowMs >= wavePendingRespawnAtMs) {
            val nextWave = s.wave + 1
            val spawned = AirWaveSpawner.spawnWave(nextWave, currentCamAzDeg) { nextEntityId++ }
            wavePendingRespawnAtMs = 0L
            _state.update {
                it.copy(
                    wave = nextWave,
                    targets = spawned,
                    explosions = activeExplosions,
                    waveBannerText = "WAVE $nextWave INCOMING",
                    waveBannerUntilMs = nowMs + 1900L,
                    lastDamageNote = "Wave $nextWave: ${spawned.size} air contacts",
                )
            }
            return
        }

        _state.update {
            it.copy(
                targets = updatedTargets,
                explosions = activeExplosions,
                waveBannerText = clearedBanner,
            )
        }
    }

    fun reload(gun: GunConfig, onComplete: () -> Unit = {}) {
        val s = _state.value
        val mag = gun.magSize.toInt()
        if (!s.sessionActive || s.reloading || s.ammo >= mag) return
        _state.update { it.copy(reloading = true) }
        reloadJob?.cancel()
        reloadJob = viewModelScope.launch {
            delay(gun.reloadTimeMs)
            _state.update {
                it.copy(ammo = mag, reloading = false)
            }
            onComplete()
        }
    }

    sealed class FireOutcome {
        data object Blocked : FireOutcome()
        data object Empty : FireOutcome()
        data class Miss(val gunId: String) : FireOutcome()
        data class Hit(val gunId: String, val targetName: String, val damage: Int, val remainingHp: Int) : FireOutcome()
        data class Destroyed(
            val gunId: String,
            val targetName: String,
            val scoreGained: Int,
            val isHeavy: Boolean,
            val waveCleared: Boolean,
        ) : FireOutcome()
    }

    fun fireAtCenter(
        gun: GunConfig,
        camAzDeg: Float,
        camElDeg: Float,
        fovHDeg: Float,
        fovVDeg: Float,
        nowMs: Long = System.currentTimeMillis(),
    ): FireOutcome {
        val s = _state.value
        if (!s.sessionActive || s.matchEnded || s.reloading || s.isPaused) return FireOutcome.Blocked
        if (nowMs - s.lastFireMs < gun.fireRateMs) return FireOutcome.Blocked
        if (s.ammo <= 0) return FireOutcome.Empty

        val nextAmmo = s.ammo - 1
        val nextShots = s.shots + 1

        // Pick closest living target inside the reticle's angular hit tolerance
        var bestIdx = -1
        var bestDist = Float.MAX_VALUE
        for (i in s.targets.indices) {
            val t = s.targets[i]
            val p = AirProjectionMath.project(t.azimuthDeg, t.elevationDeg, camAzDeg, camElDeg, fovHDeg, fovVDeg)
            val effectiveRadius = t.type.angularRadiusDeg * (1f + (s.zoomLevel - 1f) * 0.25f)
            if (p.inFront && p.angularDistDeg <= effectiveRadius && p.angularDistDeg < bestDist) {
                bestDist = p.angularDistDeg
                bestIdx = i
            }
        }

        if (bestIdx == -1) {
            _state.update {
                it.copy(
                    ammo = nextAmmo,
                    shots = nextShots,
                    lastFireMs = nowMs,
                )
            }
            if (nextAmmo == 0) reload(gun)
            return FireOutcome.Miss(gun.id)
        }

        val hitTarget = s.targets[bestIdx]
        val damage = gun.damage.toInt().coerceAtLeast(10)
        val remainingHp = (hitTarget.hp - damage).coerceAtLeast(0)
        val nextHits = s.hits + 1

        if (remainingHp > 0) {
            val updated = s.targets.toMutableList()
            updated[bestIdx] = hitTarget.copy(hp = remainingHp, hitFlashUntilMs = nowMs + 160L)
            val spark = AirExplosion(
                id = nextEntityId++,
                azimuthDeg = hitTarget.azimuthDeg + (Random.nextFloat() - 0.5f) * 2.5f,
                elevationDeg = hitTarget.elevationDeg + (Random.nextFloat() - 0.5f) * 2.5f,
                createdAtMs = nowMs,
                lifetimeMs = 460L,
                color = OpticalCyan,
                scorePopup = "-$damage",
                radiusScale = 0.42f,
            )
            _state.update {
                it.copy(
                    ammo = nextAmmo,
                    shots = nextShots,
                    hits = nextHits,
                    targets = updated,
                    explosions = it.explosions + spark,
                    lastFireMs = nowMs,
                    lastHitMarkerMs = nowMs,
                    lastHitWasKill = false,
                    lastDamageNote = "${hitTarget.type.displayName} • $remainingHp/${hitTarget.maxHp} HP",
                )
            }
            if (nextAmmo == 0) reload(gun)
            return FireOutcome.Hit(gun.id, hitTarget.type.displayName, damage, remainingHp)
        }

        // Target destroyed! Spawn full explosion, award score + wave clear bonus if last target
        val updated = s.targets.toMutableList()
        updated.removeAt(bestIdx)
        val waveCleared = updated.isEmpty()
        val waveBonus = if (waveCleared) 50 * s.wave else 0
        val totalGain = hitTarget.type.scoreValue + waveBonus

        val boomColor: Color = when {
            hitTarget.type.isHeavy -> Color(0xFFFF6D00)
            hitTarget.type.accentColor == TacticalCrimson -> TacticalCrimson
            else -> AmberWarning
        }
        val boom = AirExplosion(
            id = nextEntityId++,
            azimuthDeg = hitTarget.azimuthDeg,
            elevationDeg = hitTarget.elevationDeg,
            createdAtMs = nowMs,
            lifetimeMs = if (hitTarget.type.isHeavy) 1150L else 850L,
            color = boomColor,
            scorePopup = if (waveCleared) "+$totalGain ★ WAVE CLEAR" else "+$totalGain",
            radiusScale = if (hitTarget.type.isHeavy) 1.55f else 1.0f,
        )
        if (waveCleared) {
            wavePendingRespawnAtMs = nowMs + 1350L
        }
        _state.update {
            it.copy(
                ammo = nextAmmo,
                shots = nextShots,
                hits = nextHits,
                score = it.score + totalGain,
                targetsDestroyed = it.targetsDestroyed + 1,
                targets = updated,
                explosions = it.explosions + boom,
                lastFireMs = nowMs,
                lastHitMarkerMs = nowMs,
                lastHitWasKill = true,
                waveBannerText = if (waveCleared) "WAVE ${it.wave} CLEARED! +$waveBonus" else it.waveBannerText,
                waveBannerUntilMs = if (waveCleared) nowMs + 1400L else it.waveBannerUntilMs,
                lastDamageNote = "${hitTarget.type.displayName} DESTROYED (+$totalGain)",
            )
        }
        if (nextAmmo == 0) reload(gun)
        return FireOutcome.Destroyed(
            gunId = gun.id,
            targetName = hitTarget.type.displayName,
            scoreGained = totalGain,
            isHeavy = hitTarget.type.isHeavy,
            waveCleared = waveCleared,
        )
    }

    fun endSession() {
        timerJob?.cancel()
        reloadJob?.cancel()
        wavePendingRespawnAtMs = 0L
        _state.value = AirTargetsUiState()
    }

    override fun onCleared() {
        timerJob?.cancel()
        reloadJob?.cancel()
        super.onCleared()
    }
}
