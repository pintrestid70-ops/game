package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.model.AvatarCatalog
import com.example.data.model.AvatarConfig
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.OpticalCyan
import com.example.ui.theme.SlateElevated

/**
 * Displays a player's custom stylized cartoon avatar if configured, otherwise falls back
 * gracefully to their Google account photo or a crisp default icon.
 */
@Composable
fun ProfileAvatarBadge(
    avatar: AvatarConfig,
    photoUrl: String,
    name: String,
    sizeDp: Int,
    modifier: Modifier = Modifier,
    ringColor: Color = OpticalCyan,
) {
    Surface(
        shape = CircleShape,
        color = SlateElevated,
        border = BorderStroke(if (sizeDp >= 48) 2.dp else 1.5.dp, ringColor.copy(alpha = 0.8f)),
        modifier = modifier.size(sizeDp.dp),
    ) {
        when {
            avatar.configured -> CartoonAvatarView(
                config = avatar,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape),
            )
            photoUrl.isNotBlank() -> AsyncImage(
                model = photoUrl,
                contentDescription = "$name avatar",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape),
            )
            else -> Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Filled.Person,
                    contentDescription = "$name avatar",
                    tint = ringColor,
                    modifier = Modifier.size((sizeDp * 0.55f).dp),
                )
            }
        }
    }
}

/**
 * Original cel-shaded tactical cartoon avatar drawn smoothly with Jetpack Compose Canvas.
 * Scales identically from tiny 28.dp HUD badges up to large 200.dp studio previews.
 */
@Composable
fun CartoonAvatarView(
    config: AvatarConfig,
    modifier: Modifier = Modifier,
) {
    val skin = AvatarCatalog.skinColor(config.skinTone)
    val skinShadow = lerp(skin, Color(0xFF2B1810), 0.18f)
    val hair = AvatarCatalog.hairColor(config.hairColor)
    val hairHighlight = lerp(hair, Color.White, 0.22f)
    val eyeColor = AvatarCatalog.eyeColor(config.eyeColor)
    val outfitColor = AvatarCatalog.outfitColor(config.outfitColor)
    val outfitDark = lerp(outfitColor, Color(0xFF0B1018), 0.52f)
    val outline = Color(0xFF12161E)

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val s = minOf(w, h)
        val cx = w / 2f
        val cy = h / 2f
        val strokeW = (s * 0.022f).coerceAtLeast(1.4f)

        // Subtle tactical radial backdrop
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(outfitColor.copy(alpha = 0.28f), ObsidianVoid),
                center = Offset(cx, cy * 0.85f),
                radius = s * 0.72f,
            ),
            size = size,
        )

        // Back hair (long / ponytail / bob)
        drawBackHair(config.hairStyle, cx, cy, s, hair, outline, strokeW)

        // Tactical shoulders & outfit
        drawOutfit(config.outfit, cx, cy, s, outfitColor, outfitDark, skin, skinShadow, outline, strokeW)

        // Ears
        val earY = cy - s * 0.03f
        val earXOffset = when (config.faceShape) {
            "round" -> s * 0.245f
            "square" -> s * 0.235f
            "diamond" -> s * 0.23f
            else -> s * 0.22f
        }
        drawCircle(skinShadow, radius = s * 0.055f, center = Offset(cx - earXOffset, earY))
        drawCircle(outline, radius = s * 0.055f, center = Offset(cx - earXOffset, earY), style = Stroke(strokeW))
        drawCircle(skinShadow, radius = s * 0.055f, center = Offset(cx + earXOffset, earY))
        drawCircle(outline, radius = s * 0.055f, center = Offset(cx + earXOffset, earY), style = Stroke(strokeW))

        // Face shape silhouette
        val facePath = buildFacePath(config.faceShape, cx, cy, s)
        drawPath(facePath, color = skin)
        drawPath(facePath, color = outline, style = Stroke(width = strokeW, join = StrokeJoin.Round))

        // Cheek highlights (subtle cel polish)
        drawOval(
            color = Color(0xFFFF9E9E).copy(alpha = 0.16f),
            topLeft = Offset(cx - s * 0.17f, cy + s * 0.01f),
            size = Size(s * 0.09f, s * 0.05f),
        )
        drawOval(
            color = Color(0xFFFF9E9E).copy(alpha = 0.16f),
            topLeft = Offset(cx + s * 0.08f, cy + s * 0.01f),
            size = Size(s * 0.09f, s * 0.05f),
        )

        // Beard / facial hair
        drawBeard(config.beard, cx, cy, s, hair, outline, strokeW)

        // Nose
        val nosePath = Path().apply {
            moveTo(cx, cy - s * 0.025f)
            quadraticTo(cx - s * 0.026f, cy + s * 0.035f, cx + s * 0.014f, cy + s * 0.04f)
        }
        drawPath(nosePath, color = skinShadow, style = Stroke(width = strokeW * 0.85f, cap = StrokeCap.Round))

        // Mouth (confident tactical smirk)
        val mouthY = cy + s * 0.115f
        val mouthPath = Path().apply {
            moveTo(cx - s * 0.068f, mouthY)
            quadraticTo(cx, mouthY + s * 0.034f, cx + s * 0.072f, mouthY - s * 0.008f)
        }
        drawPath(mouthPath, color = outline, style = Stroke(width = strokeW * 0.95f, cap = StrokeCap.Round))

        // Eyes & brows
        drawEyesAndBrows(config.eyeStyle, cx, cy, s, eyeColor, hair, outline, strokeW)

        // Glasses / AR Visor
        drawGlasses(config.glasses, cx, cy, s, outfitColor, outline, strokeW)

        // Front hair
        drawFrontHair(config.hairStyle, cx, cy, s, hair, hairHighlight, outline, strokeW)
    }
}

private fun buildFacePath(shape: String, cx: Float, cy: Float, s: Float): Path {
    val top = cy - s * 0.28f
    val bottom = cy + s * 0.22f
    return when (shape) {
        "round" -> Path().apply {
            addOval(
                androidx.compose.ui.geometry.Rect(
                    left = cx - s * 0.245f,
                    top = top + s * 0.02f,
                    right = cx + s * 0.245f,
                    bottom = bottom,
                ),
            )
        }
        "square" -> Path().apply {
            moveTo(cx - s * 0.23f, cy - s * 0.18f)
            quadraticTo(cx, top - s * 0.02f, cx + s * 0.23f, cy - s * 0.18f)
            lineTo(cx + s * 0.22f, cy + s * 0.11f)
            quadraticTo(cx + s * 0.21f, bottom, cx + s * 0.10f, bottom)
            lineTo(cx - s * 0.10f, bottom)
            quadraticTo(cx - s * 0.21f, bottom, cx - s * 0.22f, cy + s * 0.11f)
            close()
        }
        "heart" -> Path().apply {
            moveTo(cx - s * 0.24f, cy - s * 0.11f)
            cubicTo(cx - s * 0.24f, top - s * 0.02f, cx + s * 0.24f, top - s * 0.02f, cx + s * 0.24f, cy - s * 0.11f)
            cubicTo(cx + s * 0.24f, cy + s * 0.06f, cx + s * 0.12f, bottom - s * 0.01f, cx, bottom + s * 0.02f)
            cubicTo(cx - s * 0.12f, bottom - s * 0.01f, cx - s * 0.24f, cy + s * 0.06f, cx - s * 0.24f, cy - s * 0.11f)
            close()
        }
        "diamond" -> Path().apply {
            moveTo(cx, top)
            lineTo(cx + s * 0.19f, cy - s * 0.15f)
            lineTo(cx + s * 0.24f, cy - s * 0.01f)
            lineTo(cx + s * 0.13f, cy + s * 0.15f)
            lineTo(cx, bottom + s * 0.02f)
            lineTo(cx - s * 0.13f, cy + s * 0.15f)
            lineTo(cx - s * 0.24f, cy - s * 0.01f)
            lineTo(cx - s * 0.19f, cy - s * 0.15f)
            close()
        }
        else -> Path().apply { // oval
            addOval(
                androidx.compose.ui.geometry.Rect(
                    left = cx - s * 0.215f,
                    top = top,
                    right = cx + s * 0.215f,
                    bottom = bottom + s * 0.015f,
                ),
            )
        }
    }
}

private fun DrawScope.drawOutfit(
    outfit: String,
    cx: Float,
    cy: Float,
    s: Float,
    accent: Color,
    dark: Color,
    skin: Color,
    skinShadow: Color,
    outline: Color,
    strokeW: Float,
) {
    // Neck
    val neckW = s * 0.16f
    val neckTop = cy + s * 0.17f
    drawRoundRect(
        color = skinShadow,
        topLeft = Offset(cx - neckW / 2f, neckTop),
        size = Size(neckW, s * 0.18f),
        cornerRadius = CornerRadius(s * 0.04f, s * 0.04f),
    )
    drawRect(
        color = skin,
        topLeft = Offset(cx - neckW / 2f, neckTop + s * 0.04f),
        size = Size(neckW, s * 0.12f),
    )

    // Torso / Shoulders base
    val torsoPath = Path().apply {
        moveTo(cx - s * 0.42f, cy + s * 0.56f)
        quadraticTo(cx - s * 0.39f, cy + s * 0.28f, cx - s * 0.11f, cy + s * 0.27f)
        lineTo(cx, cy + s * 0.35f)
        lineTo(cx + s * 0.11f, cy + s * 0.27f)
        quadraticTo(cx + s * 0.39f, cy + s * 0.28f, cx + s * 0.42f, cy + s * 0.56f)
        close()
    }
    drawPath(torsoPath, color = dark)
    drawPath(torsoPath, color = outline, style = Stroke(strokeW))

    // Tactical chest accent details per outfit
    when (outfit) {
        "striker" -> {
            drawLine(accent, Offset(cx - s * 0.28f, cy + s * 0.33f), Offset(cx - s * 0.16f, cy + s * 0.55f), strokeWidth = s * 0.055f, cap = StrokeCap.Round)
            drawLine(accent, Offset(cx + s * 0.28f, cy + s * 0.33f), Offset(cx + s * 0.16f, cy + s * 0.55f), strokeWidth = s * 0.055f, cap = StrokeCap.Round)
        }
        "medic" -> {
            drawRoundRect(
                color = Color.White,
                topLeft = Offset(cx - s * 0.18f, cy + s * 0.39f),
                size = Size(s * 0.36f, s * 0.14f),
                cornerRadius = CornerRadius(s * 0.03f, s * 0.03f),
            )
            val crossX = cx
            val crossY = cy + s * 0.455f
            drawLine(accent, Offset(crossX - s * 0.04f, crossY), Offset(crossX + s * 0.04f, crossY), strokeWidth = s * 0.028f)
            drawLine(accent, Offset(crossX, crossY - s * 0.04f), Offset(crossX, crossY + s * 0.04f), strokeWidth = s * 0.028f)
        }
        "phantom" -> {
            // High tactical collar
            val collar = Path().apply {
                moveTo(cx - s * 0.19f, cy + s * 0.27f)
                lineTo(cx, cy + s * 0.38f)
                lineTo(cx + s * 0.19f, cy + s * 0.27f)
                lineTo(cx + s * 0.14f, cy + s * 0.21f)
                lineTo(cx - s * 0.14f, cy + s * 0.21f)
                close()
            }
            drawPath(collar, color = dark)
            drawPath(collar, color = accent, style = Stroke(strokeW * 1.1f))
        }
        "commander" -> {
            // Epaulette bars
            drawRoundRect(accent, Offset(cx - s * 0.32f, cy + s * 0.30f), Size(s * 0.12f, s * 0.045f), CornerRadius(s * 0.015f))
            drawRoundRect(accent, Offset(cx + s * 0.20f, cy + s * 0.30f), Size(s * 0.12f, s * 0.045f), CornerRadius(s * 0.015f))
            drawLine(accent, Offset(cx, cy + s * 0.35f), Offset(cx, cy + s * 0.56f), strokeWidth = s * 0.03f)
        }
        else -> { // recon
            drawLine(accent, Offset(cx - s * 0.11f, cy + s * 0.29f), Offset(cx, cy + s * 0.39f), strokeWidth = s * 0.032f, cap = StrokeCap.Round)
            drawLine(accent, Offset(cx + s * 0.11f, cy + s * 0.29f), Offset(cx, cy + s * 0.39f), strokeWidth = s * 0.032f, cap = StrokeCap.Round)
            drawCircle(accent, radius = s * 0.025f, center = Offset(cx + s * 0.18f, cy + s * 0.39f))
        }
    }
}

private fun DrawScope.drawEyesAndBrows(
    eyeStyle: String,
    cx: Float,
    cy: Float,
    s: Float,
    eyeColor: Color,
    hairColor: Color,
    outline: Color,
    strokeW: Float,
) {
    val eyeY = cy - s * 0.045f
    val eyeDx = s * 0.095f
    val eyeH = when (eyeStyle) {
        "wide" -> s * 0.072f
        "sharp" -> s * 0.046f
        "calm" -> s * 0.042f
        else -> s * 0.056f
    }
    val eyeW = s * 0.072f

    listOf(cx - eyeDx, cx + eyeDx).forEach { ex ->
        // Sclera
        drawOval(
            color = Color.White,
            topLeft = Offset(ex - eyeW / 2f, eyeY - eyeH / 2f),
            size = Size(eyeW, eyeH),
        )
        // Iris
        val irisR = (eyeH * 0.42f).coerceAtLeast(s * 0.018f)
        drawCircle(eyeColor, radius = irisR, center = Offset(ex, eyeY))
        drawCircle(outline, radius = irisR * 0.52f, center = Offset(ex, eyeY))
        // Catchlight
        drawCircle(Color.White, radius = irisR * 0.26f, center = Offset(ex - irisR * 0.35f, eyeY - irisR * 0.35f))
        // Top eyelid outline
        drawOval(
            color = outline,
            topLeft = Offset(ex - eyeW / 2f, eyeY - eyeH / 2f),
            size = Size(eyeW, eyeH),
            style = Stroke(strokeW * 0.72f),
        )
    }

    // Eyebrows
    val browColor = lerp(hairColor, outline, 0.35f)
    val browY = eyeY - s * 0.068f
    val tilt = when (eyeStyle) {
        "sharp" -> s * 0.022f
        "calm" -> -s * 0.008f
        else -> s * 0.01f
    }
    drawLine(
        color = browColor,
        start = Offset(cx - eyeDx - s * 0.048f, browY - tilt * 0.6f),
        end = Offset(cx - eyeDx + s * 0.045f, browY + tilt),
        strokeWidth = s * 0.022f,
        cap = StrokeCap.Round,
    )
    drawLine(
        color = browColor,
        start = Offset(cx + eyeDx - s * 0.045f, browY + tilt),
        end = Offset(cx + eyeDx + s * 0.048f, browY - tilt * 0.6f),
        strokeWidth = s * 0.022f,
        cap = StrokeCap.Round,
    )
}

private fun DrawScope.drawGlasses(
    glasses: String,
    cx: Float,
    cy: Float,
    s: Float,
    accent: Color,
    outline: Color,
    strokeW: Float,
) {
    val gy = cy - s * 0.045f
    when (glasses) {
        "visor" -> {
            val visorPath = Path().apply {
                moveTo(cx - s * 0.21f, gy - s * 0.042f)
                lineTo(cx + s * 0.21f, gy - s * 0.042f)
                lineTo(cx + s * 0.19f, gy + s * 0.036f)
                lineTo(cx + s * 0.035f, gy + s * 0.048f)
                lineTo(cx, gy + s * 0.022f)
                lineTo(cx - s * 0.035f, gy + s * 0.048f)
                lineTo(cx - s * 0.19f, gy + s * 0.036f)
                close()
            }
            drawPath(visorPath, color = accent.copy(alpha = 0.58f))
            drawLine(Color.White.copy(alpha = 0.55f), Offset(cx - s * 0.14f, gy - s * 0.015f), Offset(cx - s * 0.04f, gy + s * 0.015f), strokeWidth = strokeW * 1.4f, cap = StrokeCap.Round)
            drawPath(visorPath, color = outline, style = Stroke(strokeW))
        }
        "tactical" -> {
            drawRoundRect(Color(0xFF1A222E).copy(alpha = 0.7f), Offset(cx - s * 0.19f, gy - s * 0.045f), Size(s * 0.16f, s * 0.088f), CornerRadius(s * 0.02f))
            drawRoundRect(Color(0xFF1A222E).copy(alpha = 0.7f), Offset(cx + s * 0.03f, gy - s * 0.045f), Size(s * 0.16f, s * 0.088f), CornerRadius(s * 0.02f))
            drawRoundRect(outline, Offset(cx - s * 0.19f, gy - s * 0.045f), Size(s * 0.16f, s * 0.088f), CornerRadius(s * 0.02f), style = Stroke(strokeW))
            drawRoundRect(outline, Offset(cx + s * 0.03f, gy - s * 0.045f), Size(s * 0.16f, s * 0.088f), CornerRadius(s * 0.02f), style = Stroke(strokeW))
            drawLine(outline, Offset(cx - s * 0.03f, gy - s * 0.01f), Offset(cx + s * 0.03f, gy - s * 0.01f), strokeWidth = strokeW * 1.1f)
        }
        "aviator" -> {
            val lLens = Offset(cx - s * 0.098f, gy + s * 0.004f)
            val rLens = Offset(cx + s * 0.098f, gy + s * 0.004f)
            drawOval(Color(0xFF1B2B3A).copy(alpha = 0.65f), Offset(lLens.x - s * 0.068f, lLens.y - s * 0.048f), Size(s * 0.136f, s * 0.106f))
            drawOval(Color(0xFF1B2B3A).copy(alpha = 0.65f), Offset(rLens.x - s * 0.068f, rLens.y - s * 0.048f), Size(s * 0.136f, s * 0.106f))
            drawOval(Color(0xFFD9B266), Offset(lLens.x - s * 0.068f, lLens.y - s * 0.048f), Size(s * 0.136f, s * 0.106f), style = Stroke(strokeW * 0.9f))
            drawOval(Color(0xFFD9B266), Offset(rLens.x - s * 0.068f, rLens.y - s * 0.048f), Size(s * 0.136f, s * 0.106f), style = Stroke(strokeW * 0.9f))
            drawLine(Color(0xFFD9B266), Offset(cx - s * 0.03f, gy - s * 0.022f), Offset(cx + s * 0.03f, gy - s * 0.022f), strokeWidth = strokeW)
        }
        "round" -> {
            drawCircle(Color.White.copy(alpha = 0.12f), radius = s * 0.062f, center = Offset(cx - s * 0.098f, gy))
            drawCircle(Color.White.copy(alpha = 0.12f), radius = s * 0.062f, center = Offset(cx + s * 0.098f, gy))
            drawCircle(outline, radius = s * 0.062f, center = Offset(cx - s * 0.098f, gy), style = Stroke(strokeW * 0.9f))
            drawCircle(outline, radius = s * 0.062f, center = Offset(cx + s * 0.098f, gy), style = Stroke(strokeW * 0.9f))
            drawLine(outline, Offset(cx - s * 0.036f, gy), Offset(cx + s * 0.036f, gy), strokeWidth = strokeW * 0.9f)
        }
    }
}

private fun DrawScope.drawBeard(
    beard: String,
    cx: Float,
    cy: Float,
    s: Float,
    hairColor: Color,
    outline: Color,
    strokeW: Float,
) {
    when (beard) {
        "stubble" -> {
            val stubble = hairColor.copy(alpha = 0.34f)
            drawArc(
                color = stubble,
                startAngle = 12f,
                sweepAngle = 156f,
                useCenter = false,
                topLeft = Offset(cx - s * 0.195f, cy - s * 0.06f),
                size = Size(s * 0.39f, s * 0.29f),
                style = Stroke(width = s * 0.068f, cap = StrokeCap.Round),
            )
        }
        "goatee" -> {
            val gPath = Path().apply {
                moveTo(cx - s * 0.07f, cy + s * 0.16f)
                quadraticTo(cx, cy + s * 0.145f, cx + s * 0.07f, cy + s * 0.16f)
                quadraticTo(cx + s * 0.05f, cy + s * 0.255f, cx, cy + s * 0.265f)
                quadraticTo(cx - s * 0.05f, cy + s * 0.255f, cx - s * 0.07f, cy + s * 0.16f)
                close()
            }
            drawPath(gPath, color = hairColor)
            drawPath(gPath, color = outline, style = Stroke(strokeW * 0.7f))
        }
        "mustache" -> {
            val mPath = Path().apply {
                moveTo(cx - s * 0.105f, cy + s * 0.095f)
                quadraticTo(cx - s * 0.045f, cy + s * 0.058f, cx, cy + s * 0.082f)
                quadraticTo(cx + s * 0.045f, cy + s * 0.058f, cx + s * 0.105f, cy + s * 0.095f)
                quadraticTo(cx, cy + s * 0.11f, cx - s * 0.105f, cy + s * 0.095f)
                close()
            }
            drawPath(mPath, color = hairColor)
            drawPath(mPath, color = outline, style = Stroke(strokeW * 0.65f))
        }
        "full" -> {
            val fPath = Path().apply {
                moveTo(cx - s * 0.215f, cy + s * 0.02f)
                quadraticTo(cx - s * 0.21f, cy + s * 0.26f, cx, cy + s * 0.285f)
                quadraticTo(cx + s * 0.21f, cy + s * 0.26f, cx + s * 0.215f, cy + s * 0.02f)
                lineTo(cx + s * 0.17f, cy + s * 0.05f)
                quadraticTo(cx + s * 0.14f, cy + s * 0.16f, cx, cy + s * 0.165f)
                quadraticTo(cx - s * 0.14f, cy + s * 0.16f, cx - s * 0.17f, cy + s * 0.05f)
                close()
            }
            drawPath(fPath, color = hairColor)
            drawPath(fPath, color = outline, style = Stroke(strokeW * 0.8f))
        }
    }
}

private fun DrawScope.drawBackHair(
    style: String,
    cx: Float,
    cy: Float,
    s: Float,
    hairColor: Color,
    outline: Color,
    strokeW: Float,
) {
    when (style) {
        "long" -> {
            val back = Path().apply {
                moveTo(cx - s * 0.27f, cy - s * 0.12f)
                lineTo(cx - s * 0.30f, cy + s * 0.31f)
                quadraticTo(cx, cy + s * 0.38f, cx + s * 0.30f, cy + s * 0.31f)
                lineTo(cx + s * 0.27f, cy - s * 0.12f)
                close()
            }
            drawPath(back, color = hairColor)
            drawPath(back, color = outline, style = Stroke(strokeW))
        }
        "bob" -> {
            val bob = Path().apply {
                moveTo(cx - s * 0.27f, cy - s * 0.14f)
                lineTo(cx - s * 0.27f, cy + s * 0.17f)
                quadraticTo(cx, cy + s * 0.24f, cx + s * 0.27f, cy + s * 0.17f)
                lineTo(cx + s * 0.27f, cy - s * 0.14f)
                close()
            }
            drawPath(bob, color = hairColor)
            drawPath(bob, color = outline, style = Stroke(strokeW))
        }
        "ponytail" -> {
            val tail = Path().apply {
                moveTo(cx + s * 0.14f, cy - s * 0.22f)
                quadraticTo(cx + s * 0.36f, cy - s * 0.14f, cx + s * 0.30f, cy + s * 0.21f)
                quadraticTo(cx + s * 0.22f, cy + s * 0.14f, cx + s * 0.18f, cy - s * 0.08f)
                close()
            }
            drawPath(tail, color = hairColor)
            drawPath(tail, color = outline, style = Stroke(strokeW))
        }
    }
}

private fun DrawScope.drawFrontHair(
    style: String,
    cx: Float,
    cy: Float,
    s: Float,
    hairColor: Color,
    highlight: Color,
    outline: Color,
    strokeW: Float,
) {
    when (style) {
        "none" -> Unit
        "buzz" -> {
            val buzz = Path().apply {
                moveTo(cx - s * 0.215f, cy - s * 0.13f)
                quadraticTo(cx, cy - s * 0.315f, cx + s * 0.215f, cy - s * 0.13f)
                quadraticTo(cx, cy - s * 0.18f, cx - s * 0.215f, cy - s * 0.13f)
                close()
            }
            drawPath(buzz, color = hairColor.copy(alpha = 0.72f))
        }
        "spiky" -> {
            val p = Path().apply {
                moveTo(cx - s * 0.23f, cy - s * 0.09f)
                lineTo(cx - s * 0.26f, cy - s * 0.24f)
                lineTo(cx - s * 0.14f, cy - s * 0.24f)
                lineTo(cx - s * 0.12f, cy - s * 0.38f)
                lineTo(cx - s * 0.01f, cy - s * 0.28f)
                lineTo(cx + s * 0.06f, cy - s * 0.40f)
                lineTo(cx + s * 0.12f, cy - s * 0.26f)
                lineTo(cx + s * 0.25f, cy - s * 0.30f)
                lineTo(cx + s * 0.23f, cy - s * 0.09f)
                quadraticTo(cx + s * 0.12f, cy - s * 0.18f, cx, cy - s * 0.15f)
                quadraticTo(cx - s * 0.12f, cy - s * 0.18f, cx - s * 0.23f, cy - s * 0.09f)
                close()
            }
            drawPath(p, color = hairColor)
            drawPath(p, color = outline, style = Stroke(strokeW, join = StrokeJoin.Round))
            drawLine(highlight, Offset(cx - s * 0.09f, cy - s * 0.25f), Offset(cx + s * 0.05f, cy - s * 0.27f), strokeWidth = strokeW * 1.1f, cap = StrokeCap.Round)
        }
        "parted" -> {
            val p = Path().apply {
                moveTo(cx - s * 0.235f, cy - s * 0.08f)
                quadraticTo(cx - s * 0.25f, cy - s * 0.33f, cx, cy - s * 0.34f)
                quadraticTo(cx + s * 0.25f, cy - s * 0.33f, cx + s * 0.235f, cy - s * 0.08f)
                quadraticTo(cx + s * 0.14f, cy - s * 0.19f, cx - s * 0.03f, cy - s * 0.16f)
                quadraticTo(cx - s * 0.14f, cy - s * 0.14f, cx - s * 0.235f, cy - s * 0.08f)
                close()
            }
            drawPath(p, color = hairColor)
            drawPath(p, color = outline, style = Stroke(strokeW, join = StrokeJoin.Round))
            drawLine(highlight, Offset(cx - s * 0.04f, cy - s * 0.27f), Offset(cx + s * 0.13f, cy - s * 0.25f), strokeWidth = strokeW * 1.2f, cap = StrokeCap.Round)
        }
        "curly" -> {
            val puffCenters = listOf(
                Offset(cx - s * 0.17f, cy - s * 0.20f),
                Offset(cx - s * 0.08f, cy - s * 0.27f),
                Offset(cx + s * 0.02f, cy - s * 0.29f),
                Offset(cx + s * 0.12f, cy - s * 0.26f),
                Offset(cx + s * 0.19f, cy - s * 0.19f),
                Offset(cx - s * 0.21f, cy - s * 0.13f),
                Offset(cx + s * 0.21f, cy - s * 0.13f),
            )
            puffCenters.forEach { center ->
                drawCircle(hairColor, radius = s * 0.095f, center = center)
                drawCircle(outline, radius = s * 0.095f, center = center, style = Stroke(strokeW * 0.7f))
            }
            drawCircle(hairColor, radius = s * 0.13f, center = Offset(cx, cy - s * 0.23f))
            drawArc(highlight, startAngle = 210f, sweepAngle = 110f, useCenter = false, topLeft = Offset(cx - s * 0.09f, cy - s * 0.30f), size = Size(s * 0.18f, s * 0.08f), style = Stroke(strokeW))
        }
        "mohawk" -> {
            val crest = Path().apply {
                moveTo(cx - s * 0.09f, cy - s * 0.19f)
                lineTo(cx - s * 0.11f, cy - s * 0.41f)
                lineTo(cx, cy - s * 0.35f)
                lineTo(cx + s * 0.09f, cy - s * 0.42f)
                lineTo(cx + s * 0.10f, cy - s * 0.19f)
                close()
            }
            drawPath(crest, color = hairColor)
            drawPath(crest, color = outline, style = Stroke(strokeW, join = StrokeJoin.Round))
            drawLine(highlight, Offset(cx - s * 0.03f, cy - s * 0.32f), Offset(cx + s * 0.04f, cy - s * 0.34f), strokeWidth = strokeW)
        }
        else -> { // bob, long, ponytail top crown
            val cap = Path().apply {
                moveTo(cx - s * 0.24f, cy - s * 0.06f)
                quadraticTo(cx - s * 0.26f, cy - s * 0.33f, cx, cy - s * 0.34f)
                quadraticTo(cx + s * 0.26f, cy - s * 0.33f, cx + s * 0.24f, cy - s * 0.06f)
                quadraticTo(cx + s * 0.10f, cy - s * 0.19f, cx, cy - s * 0.16f)
                quadraticTo(cx - s * 0.10f, cy - s * 0.19f, cx - s * 0.24f, cy - s * 0.06f)
                close()
            }
            drawPath(cap, color = hairColor)
            drawPath(cap, color = outline, style = Stroke(strokeW, join = StrokeJoin.Round))
            drawArc(highlight, startAngle = 215f, sweepAngle = 110f, useCenter = false, topLeft = Offset(cx - s * 0.12f, cy - s * 0.28f), size = Size(s * 0.24f, s * 0.09f), style = Stroke(strokeW))
        }
    }
}
