package com.example.data.model

import androidx.compose.ui.graphics.Color
import kotlin.random.Random

/**
 * Pure stylized avatar customization options.
 * Never contains face images, photos, landmarks, or biometric measurements.
 */
data class AvatarConfig(
    val configured: Boolean = false,
    val faceShape: String = "oval",
    val skinTone: String = "warm",
    val hairStyle: String = "spiky",
    val hairColor: String = "espresso",
    val eyeStyle: String = "focused",
    val eyeColor: String = "dark",
    val glasses: String = "none",
    val beard: String = "none",
    val outfit: String = "recon",
    val outfitColor: String = "cyan",
) {
    fun toFirestoreMap(): Map<String, String> = mapOf(
        "configured" to configured.toString(),
        "faceShape" to sanitize(faceShape, AvatarCatalog.faceShapeIds, "oval"),
        "skinTone" to sanitize(skinTone, AvatarCatalog.skinToneIds, "warm"),
        "hairStyle" to sanitize(hairStyle, AvatarCatalog.hairStyleIds, "spiky"),
        "hairColor" to sanitize(hairColor, AvatarCatalog.hairColorIds, "espresso"),
        "eyeStyle" to sanitize(eyeStyle, AvatarCatalog.eyeStyleIds, "focused"),
        "eyeColor" to sanitize(eyeColor, AvatarCatalog.eyeColorIds, "dark"),
        "glasses" to sanitize(glasses, AvatarCatalog.glassesIds, "none"),
        "beard" to sanitize(beard, AvatarCatalog.beardIds, "none"),
        "outfit" to sanitize(outfit, AvatarCatalog.outfitIds, "recon"),
        "outfitColor" to sanitize(outfitColor, AvatarCatalog.outfitColorIds, "cyan"),
    )

    companion object {
        fun fromMap(map: Map<String, String>?): AvatarConfig {
            if (map.isNullOrEmpty()) return AvatarConfig()
            val isConfigured = map["configured"]?.equals("true", ignoreCase = true) == true
            return AvatarConfig(
                configured = isConfigured,
                faceShape = sanitize(map["faceShape"], AvatarCatalog.faceShapeIds, "oval"),
                skinTone = sanitize(map["skinTone"], AvatarCatalog.skinToneIds, "warm"),
                hairStyle = sanitize(map["hairStyle"], AvatarCatalog.hairStyleIds, "spiky"),
                hairColor = sanitize(map["hairColor"], AvatarCatalog.hairColorIds, "espresso"),
                eyeStyle = sanitize(map["eyeStyle"], AvatarCatalog.eyeStyleIds, "focused"),
                eyeColor = sanitize(map["eyeColor"], AvatarCatalog.eyeColorIds, "dark"),
                glasses = sanitize(map["glasses"], AvatarCatalog.glassesIds, "none"),
                beard = sanitize(map["beard"], AvatarCatalog.beardIds, "none"),
                outfit = sanitize(map["outfit"], AvatarCatalog.outfitIds, "recon"),
                outfitColor = sanitize(map["outfitColor"], AvatarCatalog.outfitColorIds, "cyan"),
            )
        }

        fun random(seed: Int = Random.nextInt()): AvatarConfig {
            val rng = Random(seed)
            return AvatarConfig(
                configured = true,
                faceShape = AvatarCatalog.faceShapeIds.random(rng),
                skinTone = AvatarCatalog.skinToneIds.random(rng),
                hairStyle = AvatarCatalog.hairStyleIds.random(rng),
                hairColor = AvatarCatalog.hairColorIds.random(rng),
                eyeStyle = AvatarCatalog.eyeStyleIds.random(rng),
                eyeColor = AvatarCatalog.eyeColorIds.random(rng),
                glasses = AvatarCatalog.glassesIds.random(rng),
                beard = AvatarCatalog.beardIds.random(rng),
                outfit = AvatarCatalog.outfitIds.random(rng),
                outfitColor = AvatarCatalog.outfitColorIds.random(rng),
            )
        }

        private fun sanitize(value: String?, allowed: List<String>, fallback: String): String {
            return if (value != null && value in allowed) value else fallback
        }
    }
}

data class AvatarOption(
    val id: String,
    val label: String,
    val swatch: Color? = null,
)

object AvatarCatalog {
    val faceShapes = listOf(
        AvatarOption("oval", "Oval"),
        AvatarOption("round", "Round"),
        AvatarOption("square", "Square"),
        AvatarOption("heart", "Heart"),
        AvatarOption("diamond", "Diamond"),
    )
    val faceShapeIds = faceShapes.map { it.id }

    val skinTones = listOf(
        AvatarOption("fair", "Fair", Color(0xFFF6D7C3)),
        AvatarOption("warm", "Warm", Color(0xFFE9BA96)),
        AvatarOption("tan", "Tan", Color(0xFFD2996C)),
        AvatarOption("olive", "Olive", Color(0xFFC29064)),
        AvatarOption("brown", "Brown", Color(0xFF9A6340)),
        AvatarOption("deep", "Deep", Color(0xFF6B4229)),
    )
    val skinToneIds = skinTones.map { it.id }

    val hairStyles = listOf(
        AvatarOption("buzz", "Buzz"),
        AvatarOption("spiky", "Spiky"),
        AvatarOption("parted", "Parted"),
        AvatarOption("curly", "Curly"),
        AvatarOption("mohawk", "Mohawk"),
        AvatarOption("bob", "Bob"),
        AvatarOption("long", "Long"),
        AvatarOption("ponytail", "Ponytail"),
        AvatarOption("none", "Bald"),
    )
    val hairStyleIds = hairStyles.map { it.id }

    val hairColors = listOf(
        AvatarOption("black", "Jet", Color(0xFF1E222A)),
        AvatarOption("espresso", "Espresso", Color(0xFF3E2A20)),
        AvatarOption("chestnut", "Chestnut", Color(0xFF6D4329)),
        AvatarOption("auburn", "Auburn", Color(0xFF9C4228)),
        AvatarOption("blonde", "Blonde", Color(0xFFDAB466)),
        AvatarOption("silver", "Silver", Color(0xFFB5BDC9)),
        AvatarOption("cyan", "Neon", Color(0xFF2CCEE6)),
    )
    val hairColorIds = hairColors.map { it.id }

    val eyeStyles = listOf(
        AvatarOption("focused", "Focused"),
        AvatarOption("sharp", "Sharp"),
        AvatarOption("wide", "Wide"),
        AvatarOption("calm", "Calm"),
    )
    val eyeStyleIds = eyeStyles.map { it.id }

    val eyeColors = listOf(
        AvatarOption("dark", "Dark", Color(0xFF242833)),
        AvatarOption("brown", "Brown", Color(0xFF613E24)),
        AvatarOption("hazel", "Hazel", Color(0xFF8A7538)),
        AvatarOption("green", "Green", Color(0xFF3D9165)),
        AvatarOption("blue", "Blue", Color(0xFF3E84C9)),
        AvatarOption("amber", "Amber", Color(0xFFD68D2C)),
    )
    val eyeColorIds = eyeColors.map { it.id }

    val glassesOptions = listOf(
        AvatarOption("none", "None"),
        AvatarOption("visor", "AR Visor"),
        AvatarOption("tactical", "Tactical"),
        AvatarOption("aviator", "Aviator"),
        AvatarOption("round", "Round"),
    )
    val glassesIds = glassesOptions.map { it.id }

    val beardOptions = listOf(
        AvatarOption("none", "None"),
        AvatarOption("stubble", "Stubble"),
        AvatarOption("goatee", "Goatee"),
        AvatarOption("mustache", "Mustache"),
        AvatarOption("full", "Full"),
    )
    val beardIds = beardOptions.map { it.id }

    val outfits = listOf(
        AvatarOption("recon", "Recon"),
        AvatarOption("striker", "Striker"),
        AvatarOption("medic", "Medic"),
        AvatarOption("phantom", "Phantom"),
        AvatarOption("commander", "Commander"),
    )
    val outfitIds = outfits.map { it.id }

    val outfitColors = listOf(
        AvatarOption("cyan", "Cyan", Color(0xFF20B8D4)),
        AvatarOption("crimson", "Crimson", Color(0xFFD93F52)),
        AvatarOption("emerald", "Emerald", Color(0xFF23B57F)),
        AvatarOption("amber", "Amber", Color(0xFFDF9B26)),
        AvatarOption("slate", "Slate", Color(0xFF4A5A70)),
        AvatarOption("violet", "Violet", Color(0xFF7D5CE0)),
    )
    val outfitColorIds = outfitColors.map { it.id }

    fun skinColor(id: String): Color = skinTones.firstOrNull { it.id == id }?.swatch ?: Color(0xFFE9BA96)
    fun hairColor(id: String): Color = hairColors.firstOrNull { it.id == id }?.swatch ?: Color(0xFF3E2A20)
    fun eyeColor(id: String): Color = eyeColors.firstOrNull { it.id == id }?.swatch ?: Color(0xFF242833)
    fun outfitColor(id: String): Color = outfitColors.firstOrNull { it.id == id }?.swatch ?: Color(0xFF20B8D4)
}
