package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class HitZone(val label: String, val multiplier: Float) {
    HEAD("HEAD", 2.0f),
    TORSO("TORSO", 1.0f),
    LIMB("LIMB", 0.7f),
}

enum class BanDuration(val key: String, val label: String, val millis: Long) {
    NONE("none", "None", 0L),
    ONE_DAY("1d", "1 Day", 86_400_000L),
    SEVEN_DAYS("7d", "7 Days", 7L * 86_400_000L),
    PERMANENT("permanent", "Permanent", 0L),
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val name: String = "Agent",
    val email: String = "",
    val photo: String = "",
    val role: String = "player",
    val banned: Boolean = false,
    val banReason: String = "",
    val banDuration: String = "none",
    val banUntilMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val lastSeen: Timestamp? = null,
    val deviceModel: String = "",
    val selectedGun: String = "pistol",
    val ownedGuns: List<String> = listOf("pistol"),
    val kills: Long = 0L,
    val deaths: Long = 0L,
    val matches: Long = 0L,
    val shots: Long = 0L,
    val hits: Long = 0L,
    val coins: Long = 300L,
    val avatar: Map<String, String> = emptyMap(),
) {
    val avatarConfig: AvatarConfig
        get() = AvatarConfig.fromMap(avatar)

    val isCurrentlyBanned: Boolean
        get() {
            if (!banned) return false
            if (banDuration == "permanent") return true
            return banUntilMillis > System.currentTimeMillis()
        }

    val isAdminUser: Boolean
        get() = role == "admin"

    val accuracyPercent: Int
        get() = if (shots <= 0L) 0 else ((hits.toFloat() / shots.toFloat()) * 100f).toInt().coerceIn(0, 100)

    val kdRatio: String
        get() = if (deaths <= 0L) kills.toString() else String.format("%.2f", kills.toFloat() / deaths.toFloat())
}

@Keep
@IgnoreExtraProperties
data class GunConfig(
    @DocumentId val id: String = "",
    val name: String = "Pulse Pistol",
    val damage: Long = 22L,
    val fireRateMs: Long = 260L,
    val magSize: Long = 12L,
    val reloadTimeMs: Long = 1200L,
    val recoil: Double = 4.0,
    val spread: Double = 2.0,
    val price: Long = 0L,
    val enabled: Boolean = true,
    @ServerTimestamp val updatedAt: Timestamp? = null,
    val updatedBy: String = "",
)

@Keep
@IgnoreExtraProperties
data class GameRoom(
    @DocumentId val id: String = "",
    val code: String = "",
    val status: String = "waiting",
    val hostUid: String = "",
    val hostName: String = "",
    val hostGun: String = "pistol",
    val hostReady: Boolean = false,
    val hostHealth: Long = 100L,
    val hostKills: Long = 0L,
    val hostDeaths: Long = 0L,
    val hostShots: Long = 0L,
    val hostHits: Long = 0L,
    val hostConnected: Boolean = true,
    val guestUid: String = "",
    val guestName: String = "",
    val guestGun: String = "pistol",
    val guestReady: Boolean = false,
    val guestHealth: Long = 100L,
    val guestKills: Long = 0L,
    val guestDeaths: Long = 0L,
    val guestShots: Long = 0L,
    val guestHits: Long = 0L,
    val guestConnected: Boolean = false,
    val memberUids: List<String> = emptyList(),
    val durationSec: Long = 120L,
    val startedAtMillis: Long = 0L,
    val winnerUid: String = "",
    val lastHitNote: String = "",
    val hostAvatar: Map<String, String> = emptyMap(),
    val guestAvatar: Map<String, String> = emptyMap(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val hostAvatarConfig: AvatarConfig
        get() = AvatarConfig.fromMap(hostAvatar)
    val guestAvatarConfig: AvatarConfig
        get() = AvatarConfig.fromMap(guestAvatar)
}

@Keep
@IgnoreExtraProperties
data class MatchRecord(
    @DocumentId val id: String = "",
    val mode: String = "practice",
    val roomCode: String = "",
    val participantUids: List<String> = emptyList(),
    val hostUid: String = "",
    val hostName: String = "",
    val hostKills: Long = 0L,
    val hostDeaths: Long = 0L,
    val hostShots: Long = 0L,
    val hostHits: Long = 0L,
    val hostGun: String = "pistol",
    val guestUid: String = "",
    val guestName: String = "",
    val guestKills: Long = 0L,
    val guestDeaths: Long = 0L,
    val guestShots: Long = 0L,
    val guestHits: Long = 0L,
    val guestGun: String = "pistol",
    val winnerUid: String = "",
    val durationSec: Long = 0L,
    val dateKey: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class AdminLog(
    @DocumentId val id: String = "",
    val adminUid: String = "",
    val adminEmail: String = "",
    val action: String = "",
    val targetId: String = "",
    val details: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
)

data class AppSettings(
    val bloodEffects: Boolean = true,
    val soundEnabled: Boolean = true,
    val hapticsEnabled: Boolean = true,
    val skeletonOverlay: Boolean = true,
    val safetyAccepted: Boolean = false,
    val aimSensitivity: Float = 1.0f,
)

data class MatchResultSummary(
    val mode: String,
    val isVictory: Boolean,
    val title: String,
    val kills: Int,
    val deaths: Int,
    val shots: Int,
    val hits: Int,
    val coinsEarned: Int,
    val gunName: String,
    val durationSec: Int,
    val opponentName: String = "",
    val opponentKills: Int = 0,
    val myAvatar: AvatarConfig = AvatarConfig(),
    val myPhotoUrl: String = "",
    val opponentAvatar: AvatarConfig = AvatarConfig(),
    val score: Int = 0,
    val waveReached: Int = 0,
)

@Keep
@IgnoreExtraProperties
data class MatchQueueEntry(
    @DocumentId val id: String = "",
    val uid: String = "",
    val name: String = "",
    val gun: String = "pistol",
    val avatar: Map<String, String> = emptyMap(),
    val status: String = "searching",
    val roomCode: String = "",
    val matchedByUid: String = "",
    val heartbeatMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val avatarConfig: AvatarConfig
        get() = AvatarConfig.fromMap(avatar)
}

sealed interface MatchmakingState {
    data object Idle : MatchmakingState
    data class Searching(val secondsRemaining: Int, val staleCleaned: Int = 0) : MatchmakingState
    data class MatchFound(val roomCode: String) : MatchmakingState
    data object TimeoutOfferBot : MatchmakingState
    data class Error(val message: String) : MatchmakingState
}

object WeaponCatalog {
    val orderedIds = listOf("pistol", "smg", "rifle", "shotgun", "sniper")

    val defaults: Map<String, GunConfig> = linkedMapOf(
        "pistol" to GunConfig(
            id = "pistol",
            name = "Kestrel-9 Pistol",
            damage = 24L,
            fireRateMs = 260L,
            magSize = 12L,
            reloadTimeMs = 1150L,
            recoil = 3.5,
            spread = 1.6,
            price = 0L,
            enabled = true,
        ),
        "smg" to GunConfig(
            id = "smg",
            name = "Vesper SMG",
            damage = 14L,
            fireRateMs = 115L,
            magSize = 28L,
            reloadTimeMs = 1450L,
            recoil = 4.8,
            spread = 4.2,
            price = 250L,
            enabled = true,
        ),
        "rifle" to GunConfig(
            id = "rifle",
            name = "Vanguard Rifle",
            damage = 26L,
            fireRateMs = 175L,
            magSize = 24L,
            reloadTimeMs = 1700L,
            recoil = 6.2,
            spread = 2.4,
            price = 450L,
            enabled = true,
        ),
        "shotgun" to GunConfig(
            id = "shotgun",
            name = "Breacher SG-12",
            damage = 46L,
            fireRateMs = 740L,
            magSize = 6L,
            reloadTimeMs = 2100L,
            recoil = 11.5,
            spread = 8.5,
            price = 600L,
            enabled = true,
        ),
        "sniper" to GunConfig(
            id = "sniper",
            name = "Apex-7 Sniper",
            damage = 78L,
            fireRateMs = 1180L,
            magSize = 5L,
            reloadTimeMs = 2350L,
            recoil = 14.0,
            spread = 0.5,
            price = 900L,
            enabled = true,
        ),
    )

    fun roleTag(gunId: String): String = when (gunId) {
        "pistol" -> "SIDEARM"
        "smg" -> "RAPID CQB"
        "rifle" -> "ALL-RANGE"
        "shotgun" -> "HIGH IMPACT"
        "sniper" -> "PRECISION"
        else -> "OPTICAL"
    }

    fun shortLabel(gunId: String): String = when (gunId) {
        "pistol" -> "Pistol"
        "smg" -> "SMG"
        "rifle" -> "Rifle"
        "shotgun" -> "Shotgun"
        "sniper" -> "Sniper"
        else -> "Pistol"
    }
}
