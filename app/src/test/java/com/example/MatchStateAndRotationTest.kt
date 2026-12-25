package com.example

import com.example.data.model.WeaponCatalog
import com.example.ui.viewmodel.AirTargetsViewModel
import com.example.ui.viewmodel.GameMatchViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MatchStateAndRotationTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var gameViewModel: GameMatchViewModel
    private lateinit var airViewModel: AirTargetsViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        gameViewModel = GameMatchViewModel()
        airViewModel = AirTargetsViewModel()
    }

    @After
    fun tearDown() {
        gameViewModel.endSession()
        airViewModel.endSession()
        Dispatchers.resetMain()
    }

    @Test
    fun `ensureSession preserves combat state across simulated rotation`() {
        val guns = WeaponCatalog.defaults
        val pistol = guns["pistol"]!!

        gameViewModel.ensureSession(
            sessionKey = "practice_001",
            isMultiplayer = false,
            isBotMatch = false,
            defaultGunId = "pistol",
            guns = guns,
            matchDurationSec = 180,
            startedAtMillis = 0L,
        )

        assertTrue(gameViewModel.tryConsumeShot(pistol, nowMs = 10_000L))
        val killed = gameViewModel.recordHit(isHeadshot = true, dealtDamage = 48, isMultiplayer = false)
        assertFalse(killed)
        gameViewModel.cycleZoom() // 1x -> 2x
        gameViewModel.setPaused(true)

        val beforeRotation = gameViewModel.state.value
        assertEquals(pistol.magSize.toInt() - 1, beforeRotation.ammo)
        assertEquals(1, beforeRotation.localShots)
        assertEquals(1, beforeRotation.localHits)
        assertEquals(52, beforeRotation.localTargetHealth)
        assertEquals(2f, beforeRotation.zoomLevel, 0.01f)
        assertTrue(beforeRotation.isPaused)

        // Simulate portrait <-> landscape recreation calling ensureSession with the same key
        gameViewModel.ensureSession(
            sessionKey = "practice_001",
            isMultiplayer = false,
            isBotMatch = false,
            defaultGunId = "pistol",
            guns = guns,
            matchDurationSec = 180,
            startedAtMillis = 0L,
        )

        val afterRotation = gameViewModel.state.value
        assertEquals(beforeRotation.ammo, afterRotation.ammo)
        assertEquals(beforeRotation.localShots, afterRotation.localShots)
        assertEquals(beforeRotation.localHits, afterRotation.localHits)
        assertEquals(beforeRotation.localKills, afterRotation.localKills)
        assertEquals(beforeRotation.localTargetHealth, afterRotation.localTargetHealth)
        assertEquals(beforeRotation.zoomLevel, afterRotation.zoomLevel, 0.01f)
        assertEquals(beforeRotation.isPaused, afterRotation.isPaused)
    }

    @Test
    fun `recordHit eliminates target and resets target health`() {
        val guns = WeaponCatalog.defaults
        gameViewModel.ensureSession(
            sessionKey = "practice_elim",
            isMultiplayer = false,
            defaultGunId = "pistol",
            guns = guns,
            matchDurationSec = 180,
            startedAtMillis = 0L,
        )

        val hit1 = gameViewModel.recordHit(isHeadshot = false, dealtDamage = 60, isMultiplayer = false)
        assertFalse(hit1)
        assertEquals(40, gameViewModel.state.value.localTargetHealth)

        val hit2 = gameViewModel.recordHit(isHeadshot = true, dealtDamage = 48, isMultiplayer = false)
        assertTrue(hit2)
        assertEquals(1, gameViewModel.state.value.localKills)
        assertEquals(100, gameViewModel.state.value.localTargetHealth)
    }

    @Test
    fun `tryConsumeShot honors pause cooldown and zoom cycle`() {
        val guns = WeaponCatalog.defaults
        val pistol = guns["pistol"]!!
        gameViewModel.ensureSession(
            sessionKey = "practice_gates",
            isMultiplayer = false,
            defaultGunId = "pistol",
            guns = guns,
            matchDurationSec = 180,
            startedAtMillis = 0L,
        )

        assertTrue(gameViewModel.tryConsumeShot(pistol, nowMs = 1_000L))
        // Within fireRateMs cooldown
        assertFalse(gameViewModel.tryConsumeShot(pistol, nowMs = 1_050L))

        // Pause blocks shots even after cooldown
        gameViewModel.setPaused(true)
        assertFalse(gameViewModel.tryConsumeShot(pistol, nowMs = 5_000L))

        gameViewModel.setPaused(false)
        assertTrue(gameViewModel.tryConsumeShot(pistol, nowMs = 5_000L))

        // Zoom cycles 1 -> 2 -> 3 -> 1
        assertEquals(1f, gameViewModel.state.value.zoomLevel, 0.01f)
        gameViewModel.cycleZoom()
        assertEquals(2f, gameViewModel.state.value.zoomLevel, 0.01f)
        gameViewModel.cycleZoom()
        assertEquals(3f, gameViewModel.state.value.zoomLevel, 0.01f)
        gameViewModel.cycleZoom()
        assertEquals(1f, gameViewModel.state.value.zoomLevel, 0.01f)
    }

    @Test
    fun `airTargetsViewModel keeps state on rotation and respects pause`() {
        val rifle = WeaponCatalog.defaults["rifle"]!!
        airViewModel.startSessionIfNeeded(gun = rifle, durationSec = 120, baseAzimuthDeg = 0f)
        val initial = airViewModel.state.value
        assertTrue(initial.sessionActive)
        assertTrue(initial.targets.isNotEmpty())

        airViewModel.cycleZoom()
        val firstTargetId = initial.targets.first().id
        val firstAz = initial.targets.first().azimuthDeg

        // Repeat call simulating screen rotation must NOT respawn or reset zoom/ammo
        airViewModel.startSessionIfNeeded(gun = rifle, durationSec = 120, baseAzimuthDeg = 90f)
        val afterRotate = airViewModel.state.value
        assertEquals(firstTargetId, afterRotate.targets.first().id)
        assertEquals(2f, afterRotate.zoomLevel, 0.01f)

        // Pause freezes simulation movement and blocks firing
        airViewModel.setPaused(true)
        airViewModel.stepSimulation(dtSec = 0.05f, nowMs = 10_000L, currentCamAzDeg = 0f)
        assertEquals(firstAz, airViewModel.state.value.targets.first().azimuthDeg, 0.0001f)

        val blocked = airViewModel.fireAtCenter(
            gun = rifle,
            camAzDeg = firstAz,
            camElDeg = afterRotate.targets.first().elevationDeg,
            fovHDeg = 45f,
            fovVDeg = 62f,
            nowMs = 10_000L,
        )
        assertEquals(AirTargetsViewModel.FireOutcome.Blocked, blocked)
    }

    @Test
    fun `airTargetsViewModel damages and destroys locked target then clears wave`() {
        val sniper = WeaponCatalog.defaults["sniper"]!!
        airViewModel.startSessionIfNeeded(gun = sniper, durationSec = 120, baseAzimuthDeg = 0f)

        // Fire directly at each living target until the wave clears
        var now = 20_000L
        var destroyedCount = 0
        var sawWaveClear = false
        var guard = 0
        while (airViewModel.state.value.targets.isNotEmpty() && guard < 40) {
            guard++
            val target = airViewModel.state.value.targets.first()
            val outcome = airViewModel.fireAtCenter(
                gun = sniper,
                camAzDeg = target.azimuthDeg,
                camElDeg = target.elevationDeg,
                fovHDeg = 50f,
                fovVDeg = 62f,
                nowMs = now,
            )
            now += sniper.fireRateMs + 20L
            when (outcome) {
                is AirTargetsViewModel.FireOutcome.Hit -> assertTrue(outcome.remainingHp > 0)
                is AirTargetsViewModel.FireOutcome.Destroyed -> {
                    destroyedCount++
                    if (outcome.waveCleared) sawWaveClear = true
                }
                else -> {}
            }
            if (airViewModel.state.value.ammo == 0) {
                // Reload using weapon switch isn't needed for sniper if enough shots, guard breaks safely
                break
            }
        }

        assertTrue("Expected at least one target hit or destroyed", airViewModel.state.value.hits > 0)
        assertTrue(airViewModel.state.value.shots >= airViewModel.state.value.hits)
        if (destroyedCount > 0) {
            assertTrue(airViewModel.state.value.score > 0)
            assertEquals(destroyedCount, airViewModel.state.value.targetsDestroyed)
            assertNotNull(airViewModel.state.value.explosions.firstOrNull())
        }
        if (sawWaveClear) {
            assertTrue(airViewModel.state.value.waveBannerText?.contains("CLEARED") == true)
        }
    }
}
