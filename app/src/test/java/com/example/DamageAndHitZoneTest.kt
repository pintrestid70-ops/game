package com.example

import android.graphics.PointF
import com.example.data.model.HitZone
import com.example.data.model.WeaponCatalog
import com.example.game.AirProjectionMath
import com.example.game.AirTargetType
import com.example.game.AirWaveSpawner
import com.example.game.DetectedPoseTarget
import com.example.game.PoseCoordinateMapper
import com.google.mlkit.vision.pose.PoseLandmark
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DamageAndHitZoneTest {

    private fun buildStandingPose(): DetectedPoseTarget {
        val landmarks = mapOf(
            PoseLandmark.NOSE to PointF(0.50f, 0.22f),
            PoseLandmark.LEFT_SHOULDER to PointF(0.42f, 0.34f),
            PoseLandmark.RIGHT_SHOULDER to PointF(0.58f, 0.34f),
            PoseLandmark.LEFT_ELBOW to PointF(0.35f, 0.46f),
            PoseLandmark.LEFT_WRIST to PointF(0.30f, 0.56f),
            PoseLandmark.RIGHT_ELBOW to PointF(0.65f, 0.46f),
            PoseLandmark.RIGHT_WRIST to PointF(0.70f, 0.56f),
            PoseLandmark.LEFT_HIP to PointF(0.44f, 0.58f),
            PoseLandmark.RIGHT_HIP to PointF(0.56f, 0.58f),
            PoseLandmark.LEFT_KNEE to PointF(0.44f, 0.74f),
            PoseLandmark.LEFT_ANKLE to PointF(0.44f, 0.90f),
            PoseLandmark.RIGHT_KNEE to PointF(0.56f, 0.74f),
            PoseLandmark.RIGHT_ANKLE to PointF(0.56f, 0.90f),
        )
        return DetectedPoseTarget(
            landmarks = landmarks,
            headCenter = PointF(0.50f, 0.22f),
            headRadius = 0.055f,
            torsoCenter = PointF(0.50f, 0.46f),
            boundingLeft = 0.30f,
            boundingTop = 0.16f,
            boundingRight = 0.70f,
            boundingBottom = 0.90f,
            sourceWidth = 720f,
            sourceHeight = 1280f,
            timestampMs = 1000L,
        )
    }

    @Test
    fun `hitTest detects head torso limb and miss accurately`() {
        val pose = buildStandingPose()

        val headHit = pose.hitTest(0.50f, 0.22f, 0.025f)
        assertNotNull(headHit)
        assertEquals(HitZone.HEAD, headHit!!.zone)

        val torsoHit = pose.hitTest(0.50f, 0.46f, 0.025f)
        assertNotNull(torsoHit)
        assertEquals(HitZone.TORSO, torsoHit!!.zone)
        assertEquals(-1, torsoHit.anchorLandmarkId)
        assertEquals(pose.torsoCenter, pose.resolveAnchor(torsoHit.anchorLandmarkId))

        val limbHit = pose.hitTest(0.32f, 0.51f, 0.025f)
        assertNotNull(limbHit)
        assertEquals(HitZone.LIMB, limbHit!!.zone)

        val miss = pose.hitTest(0.08f, 0.10f, 0.02f)
        assertNull(miss)
    }

    @Test
    fun `hit zone damage multipliers scale base weapon damage`() {
        val pistol = WeaponCatalog.defaults["pistol"]!!
        val headDamage = (pistol.damage * HitZone.HEAD.multiplier).toInt()
        val torsoDamage = (pistol.damage * HitZone.TORSO.multiplier).toInt()
        val limbDamage = (pistol.damage * HitZone.LIMB.multiplier).toInt()

        assertTrue(headDamage > torsoDamage)
        assertTrue(torsoDamage > limbDamage)
        assertEquals(pistol.damage.toInt(), torsoDamage)
        assertEquals((pistol.damage * 2.0f).toInt(), headDamage)
    }

    @Test
    fun `pose coordinate mapper round trips in portrait and landscape`() {
        // Portrait view with portrait frame
        val pt = PoseCoordinateMapper.imageToView(0.4f, 0.6f, 720f, 1280f, 1080f, 2400f)
        val back = PoseCoordinateMapper.viewToImage(pt.x, pt.y, 720f, 1280f, 1080f, 2400f)
        assertTrue(abs(back.x - 0.4f) < 0.001f)
        assertTrue(abs(back.y - 0.6f) < 0.001f)

        // Landscape view with landscape frame
        val ptL = PoseCoordinateMapper.imageToView(0.75f, 0.35f, 1280f, 720f, 2400f, 1080f)
        val backL = PoseCoordinateMapper.viewToImage(ptL.x, ptL.y, 1280f, 720f, 2400f, 1080f)
        assertTrue(abs(backL.x - 0.75f) < 0.001f)
        assertTrue(abs(backL.y - 0.35f) < 0.001f)
    }

    @Test
    fun `air projection wraps angles and smooths across 180 boundary`() {
        assertEquals(-170f, AirProjectionMath.wrapAngle180(190f), 0.01f)
        assertEquals(170f, AirProjectionMath.wrapAngle180(-190f), 0.01f)

        val smoothed = AirProjectionMath.smoothAngle(175f, -175f, 0.5f)
        assertTrue(abs(abs(smoothed) - 180f) < 0.1f)
    }

    @Test
    fun `air projection classifies on-screen off-screen and behind targets`() {
        val (fovH, fovV) = AirProjectionMath.computeFov(aspectWidthOverHeight = 0.5f, zoomLevel = 1f)
        val center = AirProjectionMath.project(0f, 15f, 0f, 15f, fovH, fovV)
        assertTrue(center.inFront)
        assertTrue(center.isOnScreen)
        assertEquals(0.5f, center.screenX, 0.01f)
        assertEquals(0.5f, center.screenY, 0.01f)

        val side = AirProjectionMath.project(55f, 15f, 0f, 15f, fovH, fovV)
        assertTrue(side.inFront)
        assertFalse(side.isOnScreen)
        assertTrue(side.deltaAzDeg > 0f)

        val behind = AirProjectionMath.project(180f, 15f, 0f, 15f, fovH, fovV)
        assertFalse(behind.inFront)
        assertFalse(behind.isOnScreen)

        val (zoomFovH, zoomFovV) = AirProjectionMath.computeFov(aspectWidthOverHeight = 0.5f, zoomLevel = 3f)
        assertTrue(zoomFovH < fovH)
        assertTrue(zoomFovV < fovV)
    }

    @Test
    fun `air wave spawner scales target count HP and introduces heavy units`() {
        var nextId = 1L
        val wave1 = AirWaveSpawner.spawnWave(waveNumber = 1, baseAzimuthDeg = 20f) { nextId++ }
        val wave3 = AirWaveSpawner.spawnWave(waveNumber = 3, baseAzimuthDeg = 20f) { nextId++ }
        val wave5 = AirWaveSpawner.spawnWave(waveNumber = 5, baseAzimuthDeg = 20f) { nextId++ }

        assertEquals(4, wave1.size)
        assertEquals(6, wave3.size)
        assertEquals(8, wave5.size)

        // First target spawns near forward horizon (+/-16 deg) for immediate engagement
        val deltaFirst = abs(AirProjectionMath.wrapAngle180(wave1.first().azimuthDeg - 20f))
        assertTrue("Expected first target near forward horizon, got $deltaFirst", deltaFirst <= 16.5f)

        // Wave 3 introduces PULSE SWARM (INTERCEPTOR) and IRON CRUISER (BOMBER)
        assertTrue(wave3.any { it.type == AirTargetType.INTERCEPTOR })
        assertTrue(wave3.any { it.type == AirTargetType.BOMBER })

        // Wave 5 targets scale HP above base maxHp
        val w5Drone = wave5.firstOrNull { it.type == AirTargetType.DRONE }
        if (w5Drone != null) {
            assertTrue(w5Drone.maxHp > AirTargetType.DRONE.maxHp)
        }
        val w5Bomber = wave5.first { it.type == AirTargetType.BOMBER }
        assertTrue(w5Bomber.maxHp > AirTargetType.BOMBER.maxHp)
    }
}
