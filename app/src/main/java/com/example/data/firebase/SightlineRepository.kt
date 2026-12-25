package com.example.data.firebase

import android.os.Build
import com.example.data.model.AdminLog
import com.example.data.model.AvatarConfig
import com.example.data.model.BanDuration
import com.example.data.model.GameRoom
import com.example.data.model.GunConfig
import com.example.data.model.MatchQueueEntry
import com.example.data.model.MatchRecord
import com.example.data.model.UserProfile
import com.example.data.model.WeaponCatalog
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.random.Random

class SightlineRepository(
    private val db: FirebaseFirestore,
) {
    private val auth = Firebase.auth

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    private fun todayDateKey(): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    private fun currentDeviceModel(): String =
        "${Build.MANUFACTURER} ${Build.MODEL}".trim().take(120).ifBlank { "Android Device" }

    // ---------- USER PROFILE ----------

    suspend fun ensureUserProfile(user: FirebaseUser): Result<Unit> {
        val uid = user.uid
        val docRef = db.collection("users").document(uid)
        return try {
            val snap = docRef.get().await()
            if (!snap.exists()) {
                val safeName = (user.displayName ?: "Agent").trim().take(80).ifBlank { "Agent" }
                val safeEmail = (user.email ?: "player@local").trim().take(120)
                val safePhoto = (user.photoUrl?.toString() ?: "").take(500)
                val payload = mapOf(
                    "name" to safeName,
                    "email" to safeEmail,
                    "photo" to safePhoto,
                    "role" to "player",
                    "banned" to false,
                    "banReason" to "",
                    "banDuration" to "none",
                    "banUntilMillis" to 0L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "lastSeen" to FieldValue.serverTimestamp(),
                    "deviceModel" to currentDeviceModel(),
                    "selectedGun" to "pistol",
                    "ownedGuns" to listOf("pistol"),
                    "kills" to 0L,
                    "deaths" to 0L,
                    "matches" to 0L,
                    "shots" to 0L,
                    "hits" to 0L,
                    "coins" to 300L,
                )
                docRef.set(payload).await()
            } else {
                docRef.update(
                    mapOf(
                        "lastSeen" to FieldValue.serverTimestamp(),
                        "deviceModel" to currentDeviceModel(),
                    ),
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    fun observeUserProfile(userId: String): Flow<UserProfile?> =
        db.collection("users").document(userId)
            .snapshots()
            .map { snapshot ->
                if (!snapshot.exists()) null
                else snapshot.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .catch { error ->
                logFlowError(error, OperationType.GET, "users/$userId", userId)
                throw error
            }

    suspend fun updateHeartbeat(userId: String): Result<Unit> =
        safeUpdate("users/$userId", OperationType.UPDATE) {
            val uid = requireUserId()
            check(uid == userId) { "Refusing cross-user heartbeat write." }
            db.collection("users").document(uid).update(
                mapOf("lastSeen" to FieldValue.serverTimestamp()),
            ).await()
        }

    suspend fun updateDisplayName(userId: String, newName: String): Result<Unit> =
        safeUpdate("users/$userId", OperationType.UPDATE) {
            val uid = requireUserId()
            check(uid == userId) { "Refusing cross-user profile update." }
            val trimmed = newName.trim().take(80)
            require(trimmed.isNotEmpty()) { "Callsign cannot be empty." }
            db.collection("users").document(uid).update(
                mapOf(
                    "name" to trimmed,
                    "lastSeen" to FieldValue.serverTimestamp(),
                ),
            ).await()
        }

    suspend fun updateAvatar(userId: String, avatar: AvatarConfig): Result<Unit> =
        safeUpdate("users/$userId", OperationType.UPDATE) {
            val uid = requireUserId()
            check(uid == userId) { "Refusing cross-user avatar update." }
            db.collection("users").document(uid).update(
                mapOf(
                    "avatar" to avatar.copy(configured = true).toFirestoreMap(),
                    "lastSeen" to FieldValue.serverTimestamp(),
                ),
            ).await()
        }

    suspend fun selectGun(userId: String, gunId: String): Result<Unit> =
        safeUpdate("users/$userId", OperationType.UPDATE) {
            val uid = requireUserId()
            check(uid == userId)
            require(gunId in WeaponCatalog.orderedIds) { "Invalid weapon ID." }
            db.collection("users").document(uid).update(
                mapOf(
                    "selectedGun" to gunId,
                    "lastSeen" to FieldValue.serverTimestamp(),
                ),
            ).await()
        }

    suspend fun purchaseGun(userId: String, gun: GunConfig, currentOwned: List<String>, currentCoins: Long): Result<Unit> =
        safeUpdate("users/$userId", OperationType.UPDATE) {
            val uid = requireUserId()
            check(uid == userId)
            require(gun.id in WeaponCatalog.orderedIds)
            require(!currentOwned.contains(gun.id)) { "Weapon already owned." }
            require(currentCoins >= gun.price) { "Insufficient credits." }
            val updatedOwned = (currentOwned + gun.id).distinct()
            db.collection("users").document(uid).update(
                mapOf(
                    "ownedGuns" to updatedOwned,
                    "selectedGun" to gun.id,
                    "coins" to (currentCoins - gun.price).coerceAtLeast(0L),
                    "lastSeen" to FieldValue.serverTimestamp(),
                ),
            ).await()
        }

    suspend fun recordMatchStats(
        userId: String,
        killsDelta: Long,
        deathsDelta: Long,
        shotsDelta: Long,
        hitsDelta: Long,
        coinsDelta: Long,
    ): Result<Unit> =
        safeUpdate("users/$userId", OperationType.UPDATE) {
            val uid = requireUserId()
            check(uid == userId)
            val safeCoins = coinsDelta.coerceIn(0L, 250L)
            db.collection("users").document(uid).update(
                mapOf(
                    "kills" to FieldValue.increment(killsDelta.coerceAtLeast(0L)),
                    "deaths" to FieldValue.increment(deathsDelta.coerceAtLeast(0L)),
                    "matches" to FieldValue.increment(1L),
                    "shots" to FieldValue.increment(shotsDelta.coerceAtLeast(0L)),
                    "hits" to FieldValue.increment(hitsDelta.coerceAtLeast(0L)),
                    "coins" to FieldValue.increment(safeCoins),
                    "lastSeen" to FieldValue.serverTimestamp(),
                ),
            ).await()
        }

    // ---------- GUN CONFIGS ----------

    fun observeGuns(userId: String): Flow<Map<String, GunConfig>> =
        db.collection("guns")
            .snapshots()
            .map { snapshot ->
                val result = LinkedHashMap<String, GunConfig>(WeaponCatalog.defaults)
                snapshot.documents.forEach { doc ->
                    val cfg = doc.toObject(GunConfig::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    if (cfg != null && cfg.id in WeaponCatalog.orderedIds) {
                        result[cfg.id] = cfg
                    }
                }
                result
            }
            .catch { error ->
                logFlowError(error, OperationType.LIST, "guns", userId)
                throw error
            }

    // ---------- MULTIPLAYER ROOMS ----------

    fun observeUserActiveRooms(userId: String): Flow<List<GameRoom>> =
        db.collection("rooms")
            .whereArrayContains("memberUids", userId)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(GameRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .filter { it.status == "waiting" || it.status == "active" }
                    .sortedByDescending { it.updatedAt?.toDate()?.time ?: 0L }
            }
            .catch { error ->
                logFlowError(error, OperationType.LIST, "rooms", userId)
                throw error
            }

    fun observeRoom(roomCode: String, userId: String): Flow<GameRoom?> =
        db.collection("rooms").document(roomCode)
            .snapshots()
            .map { snapshot ->
                if (!snapshot.exists()) null
                else snapshot.toObject(GameRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .catch { error ->
                logFlowError(error, OperationType.GET, "rooms/$roomCode", userId)
                throw error
            }

    suspend fun createRoom(profile: UserProfile, durationSec: Long = 120L): Result<String> {
        val uid = requireUserId()
        return try {
            var code = ""
            for (attempt in 0..5) {
                val candidate = Random.nextInt(100000, 999999).toString()
                val existing = db.collection("rooms").document(candidate).get().await()
                if (!existing.exists()) {
                    code = candidate
                    break
                }
            }
            require(code.length == 6) { "Unable to allocate a unique 6-digit room code." }
            val safeDuration = durationSec.coerceIn(30L, 600L)
            val payload = mapOf(
                "code" to code,
                "status" to "waiting",
                "hostUid" to uid,
                "hostName" to profile.name.take(80).ifBlank { "Agent" },
                "hostGun" to (profile.selectedGun.takeIf { it in WeaponCatalog.orderedIds } ?: "pistol"),
                "hostReady" to false,
                "hostHealth" to 100L,
                "hostKills" to 0L,
                "hostDeaths" to 0L,
                "hostShots" to 0L,
                "hostHits" to 0L,
                "hostConnected" to true,
                "guestUid" to "",
                "guestName" to "",
                "guestGun" to "pistol",
                "guestReady" to false,
                "guestHealth" to 100L,
                "guestKills" to 0L,
                "guestDeaths" to 0L,
                "guestShots" to 0L,
                "guestHits" to 0L,
                "guestConnected" to false,
                "memberUids" to listOf(uid),
                "durationSec" to safeDuration,
                "startedAtMillis" to 0L,
                "winnerUid" to "",
                "lastHitNote" to "Room created",
                "hostAvatar" to profile.avatarConfig.toFirestoreMap(),
                "guestAvatar" to emptyMap<String, String>(),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            db.collection("rooms").document(code).set(payload).await()
            Result.success(code)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "rooms")
            Result.failure(e)
        }
    }

    suspend fun joinRoom(roomCode: String, profile: UserProfile): Result<String> {
        val code = roomCode.trim()
        val uid = requireUserId()
        return try {
            require(code.matches(Regex("^[0-9]{6}$"))) { "Enter a valid 6-digit room code." }
            val ref = db.collection("rooms").document(code)
            val snap = ref.get().await()
            require(snap.exists()) { "Room $code not found." }
            val room = snap.toObject(GameRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: error("Could not read room data.")
            if (uid in room.memberUids) {
                // Rejoin existing slot
                val field = if (room.hostUid == uid) "hostConnected" else "guestConnected"
                ref.update(mapOf(field to true, "updatedAt" to FieldValue.serverTimestamp())).await()
                return Result.success(code)
            }
            require(room.status == "waiting") { "Match already in progress." }
            require(room.guestUid.isBlank()) { "Room is already full." }
            ref.update(
                mapOf(
                    "guestUid" to uid,
                    "guestName" to profile.name.take(80).ifBlank { "Agent" },
                    "guestGun" to (profile.selectedGun.takeIf { it in WeaponCatalog.orderedIds } ?: "pistol"),
                    "guestAvatar" to profile.avatarConfig.toFirestoreMap(),
                    "guestReady" to false,
                    "guestConnected" to true,
                    "memberUids" to listOf(room.hostUid, uid),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            ).await()
            Result.success(code)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "rooms/$code")
            Result.failure(e)
        }
    }

    suspend fun setPlayerReady(room: GameRoom, userId: String, ready: Boolean, gunId: String): Result<Unit> =
        safeUpdate("rooms/${room.code}", OperationType.UPDATE) {
            val isHost = room.hostUid == userId
            val updates = if (isHost) {
                mapOf(
                    "hostReady" to ready,
                    "hostGun" to gunId,
                    "hostConnected" to true,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            } else {
                mapOf(
                    "guestReady" to ready,
                    "guestGun" to gunId,
                    "guestConnected" to true,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            }
            db.collection("rooms").document(room.code).update(updates).await()
        }

    suspend fun setPlayerConnected(room: GameRoom, userId: String, connected: Boolean): Result<Unit> =
        safeUpdate("rooms/${room.code}", OperationType.UPDATE) {
            val field = if (room.hostUid == userId) "hostConnected" else "guestConnected"
            db.collection("rooms").document(room.code).update(
                mapOf(
                    field to connected,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            ).await()
        }

    suspend fun leaveWaitingRoom(room: GameRoom, userId: String): Result<Unit> =
        safeUpdate("rooms/${room.code}", OperationType.DELETE) {
            val ref = db.collection("rooms").document(room.code)
            if (room.hostUid == userId && room.status == "waiting") {
                ref.delete().await()
            } else if (room.guestUid == userId && room.status == "waiting") {
                ref.update(
                    mapOf(
                        "guestUid" to "",
                        "guestName" to "",
                        "guestGun" to "pistol",
                        "guestAvatar" to emptyMap<String, String>(),
                        "guestReady" to false,
                        "guestConnected" to false,
                        "memberUids" to listOf(room.hostUid),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                ).await()
            }
        }

    suspend fun startMatch(room: GameRoom): Result<Unit> =
        safeUpdate("rooms/${room.code}", OperationType.UPDATE) {
            require(room.hostUid == requireUserId()) { "Only the host can start the match." }
            require(room.guestUid.isNotBlank()) { "Wait for a second player to join." }
            require(room.hostReady && room.guestReady) { "Both players must be ready." }
            db.collection("rooms").document(room.code).update(
                mapOf(
                    "status" to "active",
                    "startedAtMillis" to System.currentTimeMillis(),
                    "hostHealth" to 100L,
                    "guestHealth" to 100L,
                    "lastHitNote" to "Match live!",
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            ).await()
        }

    suspend fun reportShotAndHit(
        roomCode: String,
        attackerUid: String,
        damageToOpponent: Int,
        hitNote: String,
        attackerGun: String,
        shotsDelta: Int,
        hitsDelta: Int,
    ): Result<Unit> =
        safeUpdate("rooms/$roomCode", OperationType.UPDATE) {
            val ref = db.collection("rooms").document(roomCode)
            db.runTransaction { tx ->
                val snap = tx.get(ref)
                if (!snap.exists()) return@runTransaction
                val room = snap.toObject(GameRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?: return@runTransaction
                if (room.status != "active") return@runTransaction

                val isHost = room.hostUid == attackerUid
                val updates = mutableMapOf<String, Any>(
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                if (isHost) {
                    updates["hostGun"] = attackerGun
                    updates["hostShots"] = room.hostShots + shotsDelta.coerceAtLeast(0)
                    updates["hostHits"] = room.hostHits + hitsDelta.coerceAtLeast(0)
                    if (damageToOpponent > 0) {
                        val nextHp = (room.guestHealth - damageToOpponent).coerceAtLeast(0L)
                        if (nextHp <= 0L) {
                            updates["guestHealth"] = 100L // instant respawn for continuous action
                            updates["hostKills"] = room.hostKills + 1L
                            updates["guestDeaths"] = room.guestDeaths + 1L
                            updates["lastHitNote"] = "${room.hostName} eliminated ${room.guestName}!"
                        } else {
                            updates["guestHealth"] = nextHp
                            updates["lastHitNote"] = hitNote.take(160)
                        }
                    }
                } else {
                    updates["guestGun"] = attackerGun
                    updates["guestShots"] = room.guestShots + shotsDelta.coerceAtLeast(0)
                    updates["guestHits"] = room.guestHits + hitsDelta.coerceAtLeast(0)
                    if (damageToOpponent > 0) {
                        val nextHp = (room.hostHealth - damageToOpponent).coerceAtLeast(0L)
                        if (nextHp <= 0L) {
                            updates["hostHealth"] = 100L
                            updates["guestKills"] = room.guestKills + 1L
                            updates["hostDeaths"] = room.hostDeaths + 1L
                            updates["lastHitNote"] = "${room.guestName} eliminated ${room.hostName}!"
                        } else {
                            updates["hostHealth"] = nextHp
                            updates["lastHitNote"] = hitNote.take(160)
                        }
                    }
                }
                tx.update(ref, updates)
            }.await()
        }

    suspend fun finishRoom(room: GameRoom): Result<GameRoom> {
        return try {
            val ref = db.collection("rooms").document(room.code)
            val resultRoom = db.runTransaction { tx ->
                val snap = tx.get(ref)
                if (!snap.exists()) return@runTransaction room
                val fresh = snap.toObject(GameRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?: return@runTransaction room
                if (fresh.status != "active") return@runTransaction fresh
                val winnerUid = when {
                    fresh.hostKills > fresh.guestKills -> fresh.hostUid
                    fresh.guestKills > fresh.hostKills -> fresh.guestUid
                    else -> "draw"
                }
                tx.update(
                    ref,
                    mapOf(
                        "status" to "finished",
                        "winnerUid" to winnerUid,
                        "lastHitNote" to "Match complete",
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )
                fresh.copy(status = "finished", winnerUid = winnerUid)
            }.await()
            Result.success(resultRoom)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "rooms/${room.code}")
            Result.failure(e)
        }
    }

    // ---------- RANDOM MATCHMAKING QUEUE ----------

    fun observeQueueEntry(userId: String): Flow<MatchQueueEntry?> =
        db.collection("matchQueue").document(userId)
            .snapshots()
            .map { snapshot ->
                if (!snapshot.exists()) null
                else snapshot.toObject(MatchQueueEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .catch { error ->
                logFlowError(error, OperationType.GET, "matchQueue/$userId", userId)
                throw error
            }

    suspend fun enqueueMatchmaking(profile: UserProfile): Result<Unit> =
        safeUpdate("matchQueue/${profile.id}", OperationType.WRITE) {
            val uid = requireUserId()
            check(uid == profile.id) { "Refusing cross-user matchmaking enqueue." }
            val now = System.currentTimeMillis()
            val payload = mapOf(
                "uid" to uid,
                "name" to profile.name.take(80).ifBlank { "Agent" },
                "gun" to (profile.selectedGun.takeIf { it in WeaponCatalog.orderedIds } ?: "pistol"),
                "avatar" to profile.avatarConfig.toFirestoreMap(),
                "status" to "searching",
                "roomCode" to "",
                "matchedByUid" to "",
                "heartbeatMillis" to now,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            db.collection("matchQueue").document(uid).set(payload).await()
        }

    suspend fun refreshQueueHeartbeat(userId: String): Result<Unit> =
        safeUpdate("matchQueue/$userId", OperationType.UPDATE) {
            val uid = requireUserId()
            check(uid == userId)
            db.collection("matchQueue").document(uid).update(
                mapOf(
                    "heartbeatMillis" to System.currentTimeMillis(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            ).await()
        }

    suspend fun cancelMatchmaking(userId: String): Result<Unit> =
        safeUpdate("matchQueue/$userId", OperationType.DELETE) {
            val uid = requireUserId()
            check(uid == userId)
            db.collection("matchQueue").document(uid).delete().await()
        }

    /**
     * Scans searching queue entries, removes stale entries (> 20s heartbeat age),
     * and atomically claims one fresh opponent in a Firestore transaction so two
     * players can never claim the same opponent.
     *
     * Returns Pair(matchedRoomCodeOrNull, staleRemovedCount).
     */
    suspend fun attemptAtomicMatchmaking(profile: UserProfile, durationSec: Long = 120L): Result<Pair<String?, Int>> {
        val myUid = requireUserId()
        return try {
            val now = System.currentTimeMillis()
            val snap = db.collection("matchQueue")
                .whereEqualTo("status", "searching")
                .limit(20)
                .get()
                .await()

            var staleRemoved = 0
            val candidates = mutableListOf<MatchQueueEntry>()
            for (doc in snap.documents) {
                val entry = doc.toObject(MatchQueueEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?: continue
                if (entry.uid == myUid) continue
                val ageMs = now - entry.heartbeatMillis
                if (ageMs > STALE_QUEUE_DELETE_MS) {
                    try {
                        doc.reference.delete().await()
                        staleRemoved++
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        // Benign race: another player or owner already deleted/refreshed it
                        android.util.Log.w("SightlineRepo", "Stale queue cleanup skipped for ${doc.id}: ${e.message}")
                    }
                } else if (ageMs <= FRESH_QUEUE_MAX_AGE_MS) {
                    candidates.add(entry)
                }
            }

            // Oldest waiting fresh opponent first
            val ordered = candidates.sortedBy { it.heartbeatMillis }
            for (opponent in ordered) {
                val code = Random.nextInt(100000, 999999).toString()
                val myQueueRef = db.collection("matchQueue").document(myUid)
                val oppQueueRef = db.collection("matchQueue").document(opponent.uid)
                val roomRef = db.collection("rooms").document(code)

                val claimedRoomCode: String? = try {
                    db.runTransaction { tx ->
                        val mySnap = tx.get(myQueueRef)
                        val oppSnap = tx.get(oppQueueRef)
                        val roomSnap = tx.get(roomRef)
                        if (!mySnap.exists() || !oppSnap.exists() || roomSnap.exists()) {
                            return@runTransaction null
                        }
                        val myFresh = mySnap.toObject(MatchQueueEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        val oppFresh = oppSnap.toObject(MatchQueueEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        if (myFresh?.status != "searching" || oppFresh?.status != "searching") {
                            return@runTransaction null
                        }
                        val txNow = System.currentTimeMillis()
                        if (txNow - oppFresh.heartbeatMillis > FRESH_QUEUE_MAX_AGE_MS) {
                            return@runTransaction null
                        }

                        val safeDuration = durationSec.coerceIn(30L, 600L)
                        val roomPayload = mapOf(
                            "code" to code,
                            "status" to "waiting",
                            "hostUid" to myUid,
                            "hostName" to profile.name.take(80).ifBlank { "Agent" },
                            "hostGun" to (profile.selectedGun.takeIf { it in WeaponCatalog.orderedIds } ?: "pistol"),
                            "hostReady" to false,
                            "hostHealth" to 100L,
                            "hostKills" to 0L,
                            "hostDeaths" to 0L,
                            "hostShots" to 0L,
                            "hostHits" to 0L,
                            "hostConnected" to true,
                            "guestUid" to oppFresh.uid,
                            "guestName" to oppFresh.name.take(80).ifBlank { "Opponent" },
                            "guestGun" to (oppFresh.gun.takeIf { it in WeaponCatalog.orderedIds } ?: "pistol"),
                            "guestReady" to false,
                            "guestHealth" to 100L,
                            "guestKills" to 0L,
                            "guestDeaths" to 0L,
                            "guestShots" to 0L,
                            "guestHits" to 0L,
                            "guestConnected" to true,
                            "memberUids" to listOf(myUid, oppFresh.uid),
                            "durationSec" to safeDuration,
                            "startedAtMillis" to 0L,
                            "winnerUid" to "",
                            "lastHitNote" to "Random match found!",
                            "hostAvatar" to profile.avatarConfig.toFirestoreMap(),
                            "guestAvatar" to oppFresh.avatarConfig.toFirestoreMap(),
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                        tx.set(roomRef, roomPayload)
                        tx.update(
                            oppQueueRef,
                            mapOf(
                                "status" to "matched",
                                "roomCode" to code,
                                "matchedByUid" to myUid,
                                "updatedAt" to FieldValue.serverTimestamp(),
                            ),
                        )
                        tx.update(
                            myQueueRef,
                            mapOf(
                                "status" to "matched",
                                "roomCode" to code,
                                "matchedByUid" to myUid,
                                "updatedAt" to FieldValue.serverTimestamp(),
                            ),
                        )
                        code
                    }.await()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // Transaction contention means another player claimed this opponent first — continue to next!
                    android.util.Log.w("SightlineRepo", "Matchmaking tx aborted for ${opponent.uid}: ${e.message}")
                    null
                }

                if (claimedRoomCode != null) {
                    return Result.success(claimedRoomCode to staleRemoved)
                }
            }
            Result.success(null to staleRemoved)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "matchQueue")
            Result.failure(e)
        }
    }

    private companion object {
        const val FRESH_QUEUE_MAX_AGE_MS = 16_000L
        const val STALE_QUEUE_DELETE_MS = 21_000L
    }

    // ---------- MATCHES HISTORY ----------

    suspend fun saveMatchRecord(record: MatchRecord): Result<String> {
        val uid = requireUserId()
        return try {
            val docId = record.id.takeIf { it.isNotBlank() } ?: db.collection("matches").document().id
            val ref = db.collection("matches").document(docId)
            val existing = ref.get().await()
            if (existing.exists()) return Result.success(docId)
            val participants = record.participantUids.ifEmpty { listOf(uid) }.distinct().take(2)
            val payload = mapOf(
                "mode" to record.mode,
                "roomCode" to record.roomCode.take(16),
                "participantUids" to participants,
                "hostUid" to record.hostUid.ifBlank { uid },
                "hostName" to record.hostName.take(80).ifBlank { "Agent" },
                "hostKills" to record.hostKills.coerceIn(0L, 500L),
                "hostDeaths" to record.hostDeaths.coerceIn(0L, 500L),
                "hostShots" to record.hostShots.coerceIn(0L, 10000L),
                "hostHits" to record.hostHits.coerceIn(0L, 10000L),
                "hostGun" to (record.hostGun.takeIf { it in WeaponCatalog.orderedIds } ?: "pistol"),
                "guestUid" to record.guestUid.take(128),
                "guestName" to record.guestName.take(80),
                "guestKills" to record.guestKills.coerceIn(0L, 500L),
                "guestDeaths" to record.guestDeaths.coerceIn(0L, 500L),
                "guestShots" to record.guestShots.coerceIn(0L, 10000L),
                "guestHits" to record.guestHits.coerceIn(0L, 10000L),
                "guestGun" to (record.guestGun.takeIf { it in WeaponCatalog.orderedIds } ?: "pistol"),
                "winnerUid" to record.winnerUid.take(128),
                "durationSec" to record.durationSec.coerceIn(0L, 3600L),
                "dateKey" to todayDateKey(),
                "createdAt" to FieldValue.serverTimestamp(),
            )
            ref.set(payload).await()
            Result.success(docId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "matches")
            Result.failure(e)
        }
    }

    fun observeUserMatches(userId: String): Flow<List<MatchRecord>> =
        db.collection("matches")
            .whereArrayContains("participantUids", userId)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(MatchRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                    .take(25)
            }
            .catch { error ->
                logFlowError(error, OperationType.LIST, "matches", userId)
                throw error
            }

    // ---------- ADMIN OPERATIONS (Rules-Enforced!) ----------

    fun observeAllUsersAdmin(adminUid: String): Flow<List<UserProfile>> =
        db.collection("users")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.lastSeen?.toDate()?.time ?: 0L }
            }
            .catch { error ->
                logFlowError(error, OperationType.LIST, "users", adminUid)
                throw error
            }

    fun observeAllMatchesAdmin(adminUid: String): Flow<List<MatchRecord>> =
        db.collection("matches")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(100)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(MatchRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .catch { error ->
                logFlowError(error, OperationType.LIST, "matches", adminUid)
                throw error
            }

    fun observeAllRoomsAdmin(adminUid: String): Flow<List<GameRoom>> =
        db.collection("rooms")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(GameRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .filter { it.status == "waiting" || it.status == "active" }
                    .sortedByDescending { it.updatedAt?.toDate()?.time ?: 0L }
            }
            .catch { error ->
                logFlowError(error, OperationType.LIST, "rooms", adminUid)
                throw error
            }

    fun observeAdminLogs(adminUid: String): Flow<List<AdminLog>> =
        db.collection("adminLogs")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(80)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(AdminLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .catch { error ->
                logFlowError(error, OperationType.LIST, "adminLogs", adminUid)
                throw error
            }

    suspend fun adminBanUser(
        targetUid: String,
        reason: String,
        duration: BanDuration,
    ): Result<Unit> = safeUpdate("users/$targetUid", OperationType.UPDATE) {
        val admin = auth.currentUser ?: error("Admin must be signed in.")
        val untilMillis = if (duration == BanDuration.PERMANENT || duration == BanDuration.NONE) {
            0L
        } else {
            System.currentTimeMillis() + duration.millis
        }
        val cleanReason = reason.trim().take(300).ifBlank { "Policy violation" }
        db.collection("users").document(targetUid).update(
            mapOf(
                "banned" to true,
                "banReason" to cleanReason,
                "banDuration" to duration.key,
                "banUntilMillis" to untilMillis,
            ),
        ).await()
        writeAdminLog(
            adminUid = admin.uid,
            adminEmail = admin.email ?: "",
            action = "BAN_USER",
            targetId = targetUid,
            details = "Duration: ${duration.label} | Reason: $cleanReason",
        )
    }

    suspend fun adminUnbanUser(targetUid: String): Result<Unit> =
        safeUpdate("users/$targetUid", OperationType.UPDATE) {
            val admin = auth.currentUser ?: error("Admin must be signed in.")
            db.collection("users").document(targetUid).update(
                mapOf(
                    "banned" to false,
                    "banReason" to "",
                    "banDuration" to "none",
                    "banUntilMillis" to 0L,
                ),
            ).await()
            writeAdminLog(
                adminUid = admin.uid,
                adminEmail = admin.email ?: "",
                action = "UNBAN_USER",
                targetId = targetUid,
                details = "Account ban lifted",
            )
        }

    suspend fun adminToggleUserGun(
        targetUser: UserProfile,
        gunId: String,
        grant: Boolean,
    ): Result<Unit> = safeUpdate("users/${targetUser.id}", OperationType.UPDATE) {
        val admin = auth.currentUser ?: error("Admin must be signed in.")
        require(gunId in WeaponCatalog.orderedIds)
        val updated = if (grant) {
            (targetUser.ownedGuns + gunId).distinct()
        } else {
            targetUser.ownedGuns.filter { it != gunId }.ifEmpty { listOf("pistol") }
        }
        val nextSelected = if (targetUser.selectedGun in updated) targetUser.selectedGun else updated.first()
        db.collection("users").document(targetUser.id).update(
            mapOf(
                "ownedGuns" to updated,
                "selectedGun" to nextSelected,
            ),
        ).await()
        writeAdminLog(
            adminUid = admin.uid,
            adminEmail = admin.email ?: "",
            action = if (grant) "GRANT_GUN" else "REMOVE_GUN",
            targetId = targetUser.id,
            details = "${if (grant) "Granted" else "Removed"} ${WeaponCatalog.shortLabel(gunId)} (${targetUser.name})",
        )
    }

    suspend fun adminUpdateGunConfig(gun: GunConfig): Result<Unit> =
        safeUpdate("guns/${gun.id}", OperationType.WRITE) {
            val admin = auth.currentUser ?: error("Admin must be signed in.")
            require(gun.id in WeaponCatalog.orderedIds)
            val payload = mapOf(
                "name" to gun.name.trim().take(40).ifBlank { WeaponCatalog.shortLabel(gun.id) },
                "damage" to gun.damage.coerceIn(1L, 200L),
                "fireRateMs" to gun.fireRateMs.coerceIn(50L, 3000L),
                "magSize" to gun.magSize.coerceIn(1L, 120L),
                "reloadTimeMs" to gun.reloadTimeMs.coerceIn(300L, 6000L),
                "recoil" to gun.recoil.coerceIn(0.0, 30.0),
                "spread" to gun.spread.coerceIn(0.0, 30.0),
                "price" to gun.price.coerceIn(0L, 50000L),
                "enabled" to gun.enabled,
                "updatedAt" to FieldValue.serverTimestamp(),
                "updatedBy" to admin.uid,
            )
            db.collection("guns").document(gun.id).set(payload).await()
            writeAdminLog(
                adminUid = admin.uid,
                adminEmail = admin.email ?: "",
                action = "EDIT_GUN",
                targetId = gun.id,
                details = "${gun.name}: DMG=${gun.damage}, ROF=${gun.fireRateMs}ms, MAG=${gun.magSize}, Price=${gun.price}",
            )
        }

    private suspend fun writeAdminLog(
        adminUid: String,
        adminEmail: String,
        action: String,
        targetId: String,
        details: String,
    ) {
        val logPayload = mapOf(
            "adminUid" to adminUid,
            "adminEmail" to adminEmail.take(120),
            "action" to action.take(60),
            "targetId" to targetId.take(128),
            "details" to details.take(500),
            "createdAt" to FieldValue.serverTimestamp(),
        )
        db.collection("adminLogs").document().set(logPayload).await()
    }

    private suspend fun safeUpdate(
        path: String,
        op: OperationType,
        block: suspend () -> Unit,
    ): Result<Unit> = try {
        block()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, op, path)
        Result.failure(e)
    }

    private fun logFlowError(error: Throwable, op: OperationType, path: String, expectedUid: String) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) return
        val toLog = firestoreError ?: (error as? Exception)
        if (toLog != null && auth.currentUser?.uid == expectedUid) {
            handleFirestoreError(toLog, op, path)
        }
    }
}
