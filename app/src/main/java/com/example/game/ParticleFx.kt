package com.example.game

import androidx.compose.ui.graphics.Color
import com.example.ui.theme.SafeEmerald
import com.example.ui.theme.TacticalCrimson
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Splash droplet / optical spark particle anchored to the hit body landmark so
 * particles follow the target person while visible and fade smoothly over 1.2–1.8 seconds.
 */
data class HitParticle(
    val id: Long,
    val anchorLandmarkId: Int,
    val offsetX: Float,       // relative to anchor in normalized screen units
    val offsetY: Float,
    val velX: Float,
    val velY: Float,
    val radiusDp: Float,
    val createdAtMs: Long,
    val lifetimeMs: Long,
    val color: Color,
    val lastAnchorX: Float,
    val lastAnchorY: Float,
)

data class DamagePopup(
    val id: Long,
    val text: String,
    val isHeadshot: Boolean,
    val x: Float,
    val y: Float,
    val createdAtMs: Long,
    val lifetimeMs: Long = 950L,
)

object ParticleFxEngine {

    private var nextId = 1L

    fun spawnSplash(
        anchorLandmarkId: Int,
        hitX: Float,
        hitY: Float,
        anchorX: Float,
        anchorY: Float,
        isHeadshot: Boolean,
        bloodEnabled: Boolean,
    ): List<HitParticle> {
        val now = System.currentTimeMillis()
        val count = if (isHeadshot) 26 else 18
        val list = ArrayList<HitParticle>(count)
        for (i in 0 until count) {
            val angle = Random.nextDouble(0.0, Math.PI * 2.0)
            val speed = Random.nextDouble(0.08, if (isHeadshot) 0.36 else 0.25).toFloat()
            val color = if (bloodEnabled) {
                if (i % 3 == 0) Color(0xFFB30021)
                else if (i % 3 == 1) TacticalCrimson
                else Color(0xFFFF667F)
            } else {
                if (i % 3 == 0) SafeEmerald
                else if (i % 3 == 1) Color(0xFF00E676)
                else Color(0xFFB9F6CA)
            }
            list.add(
                HitParticle(
                    id = nextId++,
                    anchorLandmarkId = anchorLandmarkId,
                    offsetX = (hitX - anchorX) + (Random.nextFloat() - 0.5f) * 0.015f,
                    offsetY = (hitY - anchorY) + (Random.nextFloat() - 0.5f) * 0.015f,
                    velX = cos(angle).toFloat() * speed,
                    velY = sin(angle).toFloat() * speed - (if (bloodEnabled) 0.04f else 0.08f),
                    radiusDp = Random.nextDouble(2.5, if (isHeadshot) 7.5 else 5.8).toFloat(),
                    createdAtMs = now,
                    lifetimeMs = Random.nextLong(1200L, 1850L),
                    color = color,
                    lastAnchorX = anchorX,
                    lastAnchorY = anchorY,
                ),
            )
        }
        return list
    }

    fun stepParticles(
        particles: List<HitParticle>,
        dtSec: Float,
        nowMs: Long,
        currentPose: DetectedPoseTarget?,
        gravity: Float = 0.42f,
    ): List<HitParticle> {
        if (particles.isEmpty()) return emptyList()
        val next = ArrayList<HitParticle>(particles.size)
        for (p in particles) {
            if (nowMs - p.createdAtMs >= p.lifetimeMs) continue
            val resolved = currentPose?.resolveAnchor(p.anchorLandmarkId)
            val ax = resolved?.x ?: p.lastAnchorX
            val ay = resolved?.y ?: p.lastAnchorY
            val damping = 0.94f
            next.add(
                p.copy(
                    offsetX = p.offsetX + p.velX * dtSec,
                    offsetY = p.offsetY + p.velY * dtSec,
                    velX = p.velX * damping,
                    velY = p.velY * damping + gravity * dtSec,
                    lastAnchorX = ax,
                    lastAnchorY = ay,
                ),
            )
        }
        return next
    }

    fun spawnDamagePopup(
        damage: Int,
        zoneLabel: String,
        isHeadshot: Boolean,
        x: Float,
        y: Float,
    ): DamagePopup = DamagePopup(
        id = nextId++,
        text = if (isHeadshot) "-$damage ★ $zoneLabel" else "-$damage $zoneLabel",
        isHeadshot = isHeadshot,
        x = x,
        y = y,
        createdAtMs = System.currentTimeMillis(),
    )
}
