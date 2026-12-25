package com.example.ui.components

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import com.example.game.AirExplosion
import com.example.game.AirTarget
import com.example.game.AirTargetType
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.OpticalCyan
import com.example.ui.theme.SafeEmerald
import com.example.ui.theme.TacticalCrimson
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Original procedural Canvas vector artwork for Sightline AR air targets, shockwave
 * explosions, and off-screen directional indicator arrows.
 */
fun DrawScope.drawAirTargetSprite(
    target: AirTarget,
    center: Offset,
    scale: Float,
    animTimeSec: Float,
    isHitFlashing: Boolean,
    isLocked: Boolean,
) {
    val bodyAccent = if (isHitFlashing) Color.White else target.type.accentColor
    val hullDark = if (isHitFlashing) Color(0xFFFFE0E0) else Color(0xFF141B29)
    val hullMid = if (isHitFlashing) Color.White else Color(0xFF28344B)
    val flipX = if (target.headingRight) 1f else -1f

    if (isLocked) {
        val lockRadius = 46f * scale
        drawCircle(
            color = SafeEmerald.copy(alpha = 0.22f),
            radius = lockRadius * 1.15f,
            center = center,
        )
        drawCircle(
            color = SafeEmerald,
            radius = lockRadius,
            center = center,
            style = Stroke(width = 2.6f),
        )
    }

    withTransform({
        translate(left = center.x, top = center.y)
        scale(scaleX = flipX * scale, scaleY = scale, pivot = Offset.Zero)
    }) {
        when (target.type) {
            AirTargetType.DRONE -> drawScoutDrone(hullDark, hullMid, bodyAccent, animTimeSec)
            AirTargetType.INTERCEPTOR -> drawPulseSwarm(hullDark, hullMid, bodyAccent, animTimeSec)
            AirTargetType.FIGHTER -> drawStrikeJet(hullDark, hullMid, bodyAccent, animTimeSec)
            AirTargetType.BOMBER -> drawIronCruiser(hullDark, hullMid, bodyAccent, animTimeSec)
        }
    }
}

private fun DrawScope.drawScoutDrone(
    hullDark: Color,
    hullMid: Color,
    accent: Color,
    t: Float,
) {
    // 4 rotor arms
    val armStroke = Stroke(width = 5f, cap = StrokeCap.Round)
    drawLine(hullMid, Offset(-34f, -14f), Offset(34f, -14f), strokeWidth = 5f, cap = StrokeCap.Round)
    drawLine(hullMid, Offset(-24f, -10f), Offset(-14f, 4f), strokeWidth = 4f, cap = StrokeCap.Round)
    drawLine(hullMid, Offset(24f, -10f), Offset(14f, 4f), strokeWidth = 4f, cap = StrokeCap.Round)

    // Spinning rotor discs
    val spinAlpha = 0.48f + 0.25f * sin(t * 28f)
    val rotorSpan = 16f + 3f * cos(t * 36f)
    listOf(-34f, 34f).forEach { rx ->
        drawLine(accent.copy(alpha = spinAlpha), Offset(rx - rotorSpan, -20f), Offset(rx + rotorSpan, -20f), strokeWidth = 3.5f, cap = StrokeCap.Round)
        drawCircle(accent, radius = 3.5f, center = Offset(rx, -17f))
    }

    // Center chassis pod
    drawRoundRect(
        color = hullDark,
        topLeft = Offset(-18f, -10f),
        size = Size(36f, 20f),
        cornerRadius = CornerRadius(9f, 9f),
    )
    drawRoundRect(
        color = accent,
        topLeft = Offset(-18f, -10f),
        size = Size(36f, 20f),
        cornerRadius = CornerRadius(9f, 9f),
        style = Stroke(width = 2.2f),
    )
    // Optical eye sensor
    drawCircle(accent.copy(alpha = 0.4f), radius = 8f, center = Offset(6f, 0f))
    drawCircle(accent, radius = 4.2f, center = Offset(6f, 0f))
    drawCircle(Color.White, radius = 1.8f, center = Offset(7.2f, -1.2f))

    // Landing skids
    drawPath(
        Path().apply {
            moveTo(-16f, 16f)
            lineTo(16f, 16f)
        },
        color = hullMid,
        style = armStroke,
    )
}

private fun DrawScope.drawPulseSwarm(
    hullDark: Color,
    hullMid: Color,
    accent: Color,
    t: Float,
) {
    // Orbiting energy ring
    rotate(degrees = (t * 95f) % 360f, pivot = Offset.Zero) {
        drawArc(
            color = accent.copy(alpha = 0.85f),
            startAngle = 0f,
            sweepAngle = 110f,
            useCenter = false,
            topLeft = Offset(-24f, -24f),
            size = Size(48f, 48f),
            style = Stroke(width = 3f, cap = StrokeCap.Round),
        )
        drawArc(
            color = accent.copy(alpha = 0.85f),
            startAngle = 180f,
            sweepAngle = 110f,
            useCenter = false,
            topLeft = Offset(-24f, -24f),
            size = Size(48f, 48f),
            style = Stroke(width = 3f, cap = StrokeCap.Round),
        )
    }

    // Compact diamond hull
    val diamond = Path().apply {
        moveTo(0f, -18f)
        lineTo(18f, 0f)
        lineTo(0f, 18f)
        lineTo(-18f, 0f)
        close()
    }
    drawPath(diamond, color = hullDark)
    drawPath(diamond, color = accent, style = Stroke(width = 2.4f, join = StrokeJoin.Round))

    // Side pulse fins
    drawLine(hullMid, Offset(-18f, 0f), Offset(-28f, -6f), strokeWidth = 3f, cap = StrokeCap.Round)
    drawLine(hullMid, Offset(18f, 0f), Offset(28f, -6f), strokeWidth = 3f, cap = StrokeCap.Round)

    // Glowing core
    val pulse = 5f + 2f * sin(t * 14f)
    drawCircle(accent.copy(alpha = 0.45f), radius = pulse * 1.6f, center = Offset.Zero)
    drawCircle(Color.White, radius = pulse * 0.65f, center = Offset.Zero)
}

private fun DrawScope.drawStrikeJet(
    hullDark: Color,
    hullMid: Color,
    accent: Color,
    t: Float,
) {
    // Twin afterburner exhaust flame
    val flameLen = 22f + 10f * sin(t * 32f)
    val flame = Path().apply {
        moveTo(-36f, -5f)
        lineTo(-36f - flameLen, 0f)
        lineTo(-36f, 5f)
        close()
    }
    drawPath(
        flame,
        brush = Brush.horizontalGradient(
            listOf(Color(0xFFFFD54F), Color(0xFFFF5722), Color.Transparent),
            startX = -36f,
            endX = -36f - flameLen,
        ),
    )

    // Tail fin
    val tail = Path().apply {
        moveTo(-30f, -4f)
        lineTo(-42f, -20f)
        lineTo(-22f, -20f)
        lineTo(-14f, -4f)
        close()
    }
    drawPath(tail, color = hullMid)
    drawPath(tail, color = accent, style = Stroke(width = 1.8f, join = StrokeJoin.Round))

    // Main swept fuselage
    val fuselage = Path().apply {
        moveTo(46f, 2f)     // sharp nose
        lineTo(14f, -9f)
        lineTo(-36f, -7f)
        lineTo(-38f, 6f)
        lineTo(18f, 10f)
        close()
    }
    drawPath(fuselage, color = hullDark)
    drawPath(fuselage, color = accent, style = Stroke(width = 2.4f, join = StrokeJoin.Round))

    // Swept lower wing
    val wing = Path().apply {
        moveTo(10f, 3f)
        lineTo(-20f, 22f)
        lineTo(-30f, 19f)
        lineTo(-12f, 3f)
        close()
    }
    drawPath(wing, color = hullMid)
    drawPath(wing, color = accent, style = Stroke(width = 1.6f, join = StrokeJoin.Round))

    // Cockpit canopy glint
    val canopy = Path().apply {
        moveTo(26f, 0f)
        lineTo(10f, -8f)
        lineTo(-2f, -6f)
        lineTo(4f, 0f)
        close()
    }
    drawPath(canopy, color = OpticalCyan.copy(alpha = 0.85f))
    drawLine(Color.White.copy(alpha = 0.7f), Offset(18f, -3f), Offset(7f, -5.5f), strokeWidth = 1.8f, cap = StrokeCap.Round)
}

private fun DrawScope.drawIronCruiser(
    hullDark: Color,
    hullMid: Color,
    accent: Color,
    t: Float,
) {
    // Twin rear thruster glow
    val glowW = 16f + 5f * sin(t * 18f)
    listOf(-9f, 9f).forEach { ty ->
        drawOval(
            color = Color(0xFFFF9800).copy(alpha = 0.72f),
            topLeft = Offset(-52f - glowW, ty - 5f),
            size = Size(glowW + 8f, 10f),
        )
    }

    // Wide armored airship hull
    val hull = Path().apply {
        moveTo(56f, 0f)
        lineTo(36f, -20f)
        lineTo(-42f, -18f)
        lineTo(-54f, -8f)
        lineTo(-54f, 8f)
        lineTo(-42f, 18f)
        lineTo(36f, 20f)
        close()
    }
    drawPath(hull, color = hullDark)
    drawPath(hull, color = accent, style = Stroke(width = 3f, join = StrokeJoin.Round))

    // Mid armor stripe & heavy wing pods
    drawRoundRect(
        color = hullMid,
        topLeft = Offset(-36f, -12f),
        size = Size(64f, 24f),
        cornerRadius = CornerRadius(6f, 6f),
    )
    drawLine(accent.copy(alpha = 0.85f), Offset(-30f, -2f), Offset(28f, -2f), strokeWidth = 3f)
    drawLine(AmberWarning.copy(alpha = 0.8f), Offset(-30f, 5f), Offset(20f, 5f), strokeWidth = 2.5f)

    // Upper stabilizer & under-belly turrets
    val fin = Path().apply {
        moveTo(-26f, -18f)
        lineTo(-44f, -32f)
        lineTo(-18f, -30f)
        lineTo(-8f, -18f)
        close()
    }
    drawPath(fin, color = hullMid)
    drawPath(fin, color = accent, style = Stroke(width = 2f))

    listOf(-18f, 6f, 28f).forEach { wx ->
        drawCircle(accent.copy(alpha = 0.9f), radius = 3.6f, center = Offset(wx, 18f))
    }
    // Bridge window
    drawRoundRect(
        color = OpticalCyan.copy(alpha = 0.9f),
        topLeft = Offset(30f, -8f),
        size = Size(14f, 7f),
        cornerRadius = CornerRadius(3f, 3f),
    )
}

fun DrawScope.drawAirExplosionFx(
    explosion: AirExplosion,
    center: Offset,
    nowMs: Long,
    baseRadiusPx: Float,
) {
    val progress = ((nowMs - explosion.createdAtMs).toFloat() / explosion.lifetimeMs.toFloat()).coerceIn(0f, 1f)
    val alpha = (1f - progress).coerceIn(0f, 1f)
    val radius = baseRadiusPx * explosion.radiusScale * (0.28f + progress * 1.45f)

    // Outer shockwave ring
    drawCircle(
        color = explosion.color.copy(alpha = alpha * 0.85f),
        radius = radius,
        center = center,
        style = Stroke(width = (8f * alpha).coerceAtLeast(1.5f)),
    )

    // Hot fireball core
    if (progress < 0.72f) {
        val coreAlpha = ((0.72f - progress) / 0.72f).coerceIn(0f, 1f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color.White.copy(alpha = coreAlpha),
                    explosion.color.copy(alpha = coreAlpha * 0.8f),
                    Color.Transparent,
                ),
                center = center,
                radius = radius * 0.88f,
            ),
            radius = radius * 0.88f,
            center = center,
        )
    }

    // Radial debris sparks
    val sparkCount = if (explosion.radiusScale > 1.2f) 14 else 10
    for (i in 0 until sparkCount) {
        val angle = (i.toDouble() / sparkCount) * 2.0 * PI + (explosion.id % 5) * 0.25
        val dist = radius * (0.55f + (i % 3) * 0.22f)
        val sx = center.x + cos(angle).toFloat() * dist
        val sy = center.y + sin(angle).toFloat() * dist + progress * progress * 34f
        drawCircle(
            color = if (i % 2 == 0) Color(0xFFFFF59D).copy(alpha = alpha) else explosion.color.copy(alpha = alpha),
            radius = (6f * alpha * explosion.radiusScale).coerceAtLeast(1.5f),
            center = Offset(sx, sy),
        )
    }
}

fun DrawScope.drawOffscreenArrow(
    edgeCenter: Offset,
    angleRad: Float,
    color: Color,
    isHeavy: Boolean,
) {
    val size = if (isHeavy) 26f else 21f
    rotate(degrees = Math.toDegrees(angleRad.toDouble()).toFloat(), pivot = edgeCenter) {
        val arrow = Path().apply {
            moveTo(edgeCenter.x + size, edgeCenter.y)
            lineTo(edgeCenter.x - size * 0.65f, edgeCenter.y - size * 0.65f)
            lineTo(edgeCenter.x - size * 0.28f, edgeCenter.y)
            lineTo(edgeCenter.x - size * 0.65f, edgeCenter.y + size * 0.65f)
            close()
        }
        drawCircle(
            color = ObsidianVoid.copy(alpha = 0.72f),
            radius = size * 0.92f,
            center = edgeCenter,
        )
        drawPath(arrow, color = color)
        drawPath(arrow, color = Color.White.copy(alpha = 0.85f), style = Stroke(width = 1.6f, join = StrokeJoin.Round))
    }
}
