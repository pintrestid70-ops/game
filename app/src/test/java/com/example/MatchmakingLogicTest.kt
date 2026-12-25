package com.example

import com.example.data.model.AppSettings
import com.example.data.model.AvatarCatalog
import com.example.data.model.AvatarConfig
import com.example.data.model.MatchQueueEntry
import com.example.data.model.MatchmakingState
import com.example.data.model.UserProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MatchmakingLogicTest {

    private companion object {
        // Mirrors SightlineRepository.FRESH_QUEUE_MAX_AGE_MS and STALE_QUEUE_DELETE_MS / firestore.rules
        const val FRESH_QUEUE_MAX_AGE_MS = 16_000L
        const val STALE_QUEUE_DELETE_MS = 21_000L
    }

    @Test
    fun `matchmaking state sealed hierarchy models full lifecycle`() {
        val states: List<MatchmakingState> = listOf(
            MatchmakingState.Idle,
            MatchmakingState.Searching(secondsRemaining = 20, staleCleaned = 1),
            MatchmakingState.MatchFound(roomCode = "482910"),
            MatchmakingState.TimeoutOfferBot,
            MatchmakingState.Error("Offline"),
        )

        assertTrue(states[0] is MatchmakingState.Idle)
        val searching = states[1] as MatchmakingState.Searching
        assertEquals(20, searching.secondsRemaining)
        assertEquals(1, searching.staleCleaned)

        val found = states[2] as MatchmakingState.MatchFound
        assertEquals(6, found.roomCode.length)
        assertTrue(states[3] is MatchmakingState.TimeoutOfferBot)
        assertEquals("Offline", (states[4] as MatchmakingState.Error).message)
    }

    @Test
    fun `queue heartbeat staleness classifies fresh vs expired entries`() {
        val now = 1_000_000L
        val fresh = MatchQueueEntry(uid = "u1", status = "searching", heartbeatMillis = now - 8_000L)
        val borderline = MatchQueueEntry(uid = "u2", status = "searching", heartbeatMillis = now - 18_000L)
        val stale = MatchQueueEntry(uid = "u3", status = "searching", heartbeatMillis = now - 22_000L)

        assertTrue((now - fresh.heartbeatMillis) <= FRESH_QUEUE_MAX_AGE_MS)
        assertFalse((now - borderline.heartbeatMillis) <= FRESH_QUEUE_MAX_AGE_MS)
        assertFalse((now - borderline.heartbeatMillis) > STALE_QUEUE_DELETE_MS)
        assertTrue((now - stale.heartbeatMillis) > STALE_QUEUE_DELETE_MS)
    }

    @Test
    fun `avatarConfig serializes strictly allowed option keys and sanitizes invalid values`() {
        val custom = AvatarConfig.random(seed = 42)
        val map = custom.toFirestoreMap()

        val expectedKeys = setOf(
            "configured",
            "faceShape",
            "skinTone",
            "hairStyle",
            "hairColor",
            "eyeStyle",
            "eyeColor",
            "glasses",
            "beard",
            "outfit",
            "outfitColor",
        )
        assertEquals(expectedKeys, map.keys)

        val restored = AvatarConfig.fromMap(map)
        assertEquals(custom, restored)

        // Confirm unknown/injected biometric or image keys are stripped & invalid enum IDs fall back
        val hostile = mapOf(
            "configured" to "true",
            "faceShape" to "invalid_shape",
            "skinTone" to "neon_green",
            "facePhotoBase64" to "SHOULD_NEVER_PERSIST",
            "landmarkCoords" to "0.1,0.2,0.3",
        )
        val sanitized = AvatarConfig.fromMap(hostile)
        assertTrue(sanitized.configured)
        assertTrue(sanitized.faceShape in AvatarCatalog.faceShapeIds)
        assertTrue(sanitized.skinTone in AvatarCatalog.skinToneIds)
        assertFalse(sanitized.toFirestoreMap().containsKey("facePhotoBase64"))
        assertFalse(sanitized.toFirestoreMap().containsKey("landmarkCoords"))
    }

    @Test
    fun `appSettings defaults and userProfile stats behave cleanly`() {
        val defaults = AppSettings()
        assertEquals(1.0f, defaults.aimSensitivity, 0.001f)
        assertTrue(defaults.soundEnabled)
        assertTrue(defaults.hapticsEnabled)

        val clean = UserProfile(kills = 6, deaths = 3, shots = 20, hits = 10)
        assertEquals(50, clean.accuracyPercent)
        assertEquals("2.00", clean.kdRatio)
        assertFalse(clean.isCurrentlyBanned)

        val permBan = UserProfile(banned = true, banDuration = "permanent")
        assertTrue(permBan.isCurrentlyBanned)

        val expiredBan = UserProfile(
            banned = true,
            banDuration = "1d",
            banUntilMillis = System.currentTimeMillis() - 60_000L,
        )
        assertFalse(expiredBan.isCurrentlyBanned)
    }
}
