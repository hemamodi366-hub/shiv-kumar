package com.example.data.firebase

import android.content.Context
import com.example.R
import com.example.data.model.AccentColor
import com.example.data.model.ArenaMapId
import com.example.data.model.HitEvent
import com.example.data.model.MatchMode
import com.example.data.model.MatchRecord
import com.example.data.model.MatchSummary
import com.example.data.model.MultiplayerRoom
import com.example.data.model.RoomPlayerState
import com.example.data.model.UserProfile
import com.example.data.model.WeaponType
import com.google.firebase.Firebase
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
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlin.random.Random

class VanguardRepository(private val db: FirebaseFirestore) {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    private fun sanitizeCallsign(raw: String?): String {
        val cleaned = raw
            ?.substringBefore('@')
            ?.replace(Regex("[^a-zA-Z0-9_\\- ]"), "")
            ?.trim()
            ?.take(18)
            .orEmpty()
        return if (cleaned.length >= 3) cleaned else "Op_${Random.nextInt(100, 999)}"
    }

    private fun generateRoomCode(): String {
        val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        return buildString(6) {
            repeat(6) { append(alphabet[Random.nextInt(alphabet.length)]) }
        }
    }

    suspend fun ensureProfile(defaultName: String?): Result<Unit> {
        var path = "users/unknown"
        return try {
            val uid = requireUserId()
            path = "users/$uid"
            val docRef = db.collection("users").document(uid)
            val existing = docRef.get().await()
            if (!existing.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "callsign" to sanitizeCallsign(defaultName),
                    "primaryWeapon" to WeaponType.CARBINE.name,
                    "secondaryWeapon" to WeaponType.SHOTGUN.name,
                    "accentColor" to AccentColor.AMBER.name,
                    "kills" to 0L,
                    "deaths" to 0L,
                    "wins" to 0L,
                    "matchesPlayed" to 0L,
                    "xp" to 0L,
                    "sensitivity" to 1.0,
                    "autoFire" to true,
                    "aimAssist" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun observeProfile(uid: String): Flow<UserProfile?> = flow {
        require(uid.isNotBlank()) { "Blank UID" }
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsError ?: error, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observeMatchHistory(uid: String): Flow<List<MatchRecord>> = flow {
        require(uid.isNotBlank()) { "Blank UID" }
        val path = "users/$uid/matches"
        emitAll(
            db.collection("users").document(uid).collection("matches")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(20)
                .snapshots()
                .map { snap ->
                    snap.toObjects(MatchRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsError ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun updateLoadout(
        callsign: String,
        primary: WeaponType,
        secondary: WeaponType,
        accent: AccentColor
    ): Result<Unit> {
        var path = "users/unknown"
        return try {
            val uid = requireUserId()
            val validCallsign = callsign.trim().take(20)
            require(validCallsign.length in 3..20) { "Callsign must be 3 to 20 characters." }
            path = "users/$uid"
            db.collection("users").document(uid).update(
                mapOf(
                    "callsign" to validCallsign,
                    "primaryWeapon" to primary.name,
                    "secondaryWeapon" to secondary.name,
                    "accentColor" to accent.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateSettings(
        sensitivity: Double,
        autoFire: Boolean,
        aimAssist: Boolean
    ): Result<Unit> {
        var path = "users/unknown"
        return try {
            val uid = requireUserId()
            path = "users/$uid"
            val clamped = sensitivity.coerceIn(0.5, 2.0)
            db.collection("users").document(uid).update(
                mapOf(
                    "sensitivity" to clamped,
                    "autoFire" to autoFire,
                    "aimAssist" to aimAssist,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun recordMatchAndStats(summary: MatchSummary): Result<Unit> {
        var path = "users/unknown/matches"
        return try {
            val uid = requireUserId()
            val userRef = db.collection("users").document(uid)
            val matchRef = userRef.collection("matches").document()
            path = matchRef.path
            val batch = db.batch()
            batch.set(
                matchRef,
                mapOf(
                    "userId" to uid,
                    "mapId" to summary.mapId.name,
                    "mode" to summary.mode.name,
                    "matchType" to if (summary.isMultiplayer) "MULTIPLAYER" else "SOLO_BOTS",
                    "kills" to summary.kills.coerceIn(0, 500).toLong(),
                    "deaths" to summary.deaths.coerceIn(0, 500).toLong(),
                    "damageDealt" to summary.damageDealt.coerceIn(0, 100000).toLong(),
                    "victory" to summary.victory,
                    "xpEarned" to summary.xpEarned.coerceIn(0, 10000).toLong(),
                    "weaponUsed" to summary.weaponUsed.name,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                userRef,
                mapOf(
                    "kills" to FieldValue.increment(summary.kills.toLong()),
                    "deaths" to FieldValue.increment(summary.deaths.toLong()),
                    "wins" to FieldValue.increment(if (summary.victory) 1L else 0L),
                    "matchesPlayed" to FieldValue.increment(1L),
                    "xp" to FieldValue.increment(summary.xpEarned.toLong()),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    // --- MULTIPLAYER ROOMS ---

    fun observeWaitingRooms(): Flow<List<MultiplayerRoom>> = flow {
        val uid = requireUserId()
        val path = "rooms"
        emitAll(
            db.collection("rooms")
                .whereEqualTo("status", "WAITING")
                .limit(20)
                .snapshots()
                .map { snap ->
                    snap.toObjects(MultiplayerRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsError ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeRoom(roomId: String): Flow<MultiplayerRoom?> = flow {
        val uid = requireUserId()
        val path = "rooms/$roomId"
        emitAll(
            db.collection("rooms").document(roomId)
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(MultiplayerRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsError ?: error, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observeRoomPlayers(roomId: String, uid: String): Flow<List<RoomPlayerState>> = flow {
        require(uid.isNotBlank()) { "Blank UID" }
        val path = "rooms/$roomId/players"
        emitAll(
            db.collection("rooms").document(roomId).collection("players")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(RoomPlayerState::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.callsign }
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsError ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeRoomHits(roomId: String, uid: String): Flow<List<HitEvent>> = flow {
        require(uid.isNotBlank()) { "Blank UID" }
        val path = "rooms/$roomId/hits"
        emitAll(
            db.collection("rooms").document(roomId).collection("hits")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(HitEvent::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsError ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun createRoom(
        profile: UserProfile,
        mapId: ArenaMapId,
        mode: MatchMode,
        targetKills: Int,
        includeBots: Boolean
    ): Result<String> {
        var path = "rooms"
        return try {
            val uid = requireUserId()
            val code = generateRoomCode()
            val roomRef = db.collection("rooms").document(code)
            val playerRef = roomRef.collection("players").document(uid)
            path = roomRef.path
            val safeCallsign = profile.callsign.trim().take(24).ifBlank { "Operator" }

            val batch = db.batch()
            batch.set(
                roomRef,
                mapOf(
                    "hostUid" to uid,
                    "hostCallsign" to safeCallsign,
                    "mapId" to mapId.name,
                    "mode" to mode.name,
                    "status" to "WAITING",
                    "maxPlayers" to 4L,
                    "targetKills" to targetKills.coerceIn(5, 30).toLong(),
                    "memberUids" to listOf(uid),
                    "includeBots" to includeBots,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                playerRef,
                mapOf(
                    "userId" to uid,
                    "callsign" to safeCallsign,
                    "team" to 0L,
                    "weaponId" to WeaponType.fromRaw(profile.primaryWeapon).name,
                    "accentColor" to AccentColor.fromRaw(profile.accentColor).name,
                    "ready" to true,
                    "posX" to 120.0,
                    "posY" to 600.0,
                    "aimAngle" to 0.0,
                    "hp" to 100L,
                    "alive" to true,
                    "dashing" to false,
                    "kills" to 0L,
                    "deaths" to 0L,
                    "shotSeq" to 0L,
                    "shotDir" to 0.0,
                    "memberUids" to listOf(uid),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(code)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun joinRoom(rawCode: String, profile: UserProfile): Result<String> {
        val code = rawCode.trim().uppercase()
        var path = "rooms/$code"
        return try {
            val uid = requireUserId()
            require(code.matches(Regex("^[A-Z0-9]{6}$"))) { "Room code must be 6 letters or numbers." }
            val roomRef = db.collection("rooms").document(code)
            val snap = roomRef.get().await()
            if (!snap.exists()) return Result.failure(IllegalStateException("Room $code not found."))
            val room = snap.toObject(MultiplayerRoom::class.java)
                ?: return Result.failure(IllegalStateException("Room data unreadable."))
            if (uid in room.memberUids) return Result.success(code)
            if (room.status != "WAITING") return Result.failure(IllegalStateException("Match already in progress."))
            if (room.memberUids.size >= room.maxPlayers.toInt()) {
                return Result.failure(IllegalStateException("Room $code is full."))
            }

            val updatedMembers = room.memberUids + uid
            val assignedTeam = if (room.memberUids.size % 2 == 1) 1L else 0L
            val spawnX = if (assignedTeam == 0L) 120.0 else 1480.0
            val safeCallsign = profile.callsign.trim().take(24).ifBlank { "Operator" }

            val batch = db.batch()
            batch.update(
                roomRef,
                mapOf(
                    "memberUids" to updatedMembers,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                roomRef.collection("players").document(uid),
                mapOf(
                    "userId" to uid,
                    "callsign" to safeCallsign,
                    "team" to assignedTeam,
                    "weaponId" to WeaponType.fromRaw(profile.primaryWeapon).name,
                    "accentColor" to AccentColor.fromRaw(profile.accentColor).name,
                    "ready" to false,
                    "posX" to spawnX,
                    "posY" to 600.0,
                    "aimAngle" to if (assignedTeam == 0L) 0.0 else 3.14,
                    "hp" to 100L,
                    "alive" to true,
                    "dashing" to false,
                    "kills" to 0L,
                    "deaths" to 0L,
                    "shotSeq" to 0L,
                    "shotDir" to 0.0,
                    "memberUids" to updatedMembers,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            // Keep existing sibling player docs aligned so zero-get array-contains list works
            for (existingUid in room.memberUids) {
                batch.update(
                    roomRef.collection("players").document(existingUid),
                    mapOf(
                        "memberUids" to updatedMembers,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(code)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun leaveRoom(room: MultiplayerRoom): Result<Unit> {
        val code = room.id
        var path = "rooms/$code"
        return try {
            val uid = requireUserId()
            val roomRef = db.collection("rooms").document(code)
            val remaining = room.memberUids.filterNot { it == uid }
            val batch = db.batch()
            if (room.hostUid == uid && remaining.isEmpty()) {
                batch.delete(roomRef.collection("players").document(uid))
                batch.delete(roomRef)
            } else {
                if (room.status != "FINISHED" && uid in room.memberUids) {
                    batch.update(
                        roomRef,
                        mapOf(
                            "memberUids" to remaining,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                for (otherUid in remaining) {
                    batch.update(
                        roomRef.collection("players").document(otherUid),
                        mapOf(
                            "memberUids" to remaining,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                batch.delete(roomRef.collection("players").document(uid))
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun setPlayerReady(roomId: String, ready: Boolean, weapon: WeaponType): Result<Unit> {
        var path = "rooms/$roomId/players"
        return try {
            val uid = requireUserId()
            val ref = db.collection("rooms").document(roomId).collection("players").document(uid)
            path = ref.path
            ref.update(
                mapOf(
                    "ready" to ready,
                    "weaponId" to weapon.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun startRoomMatch(roomId: String): Result<Unit> {
        val path = "rooms/$roomId"
        return try {
            requireUserId()
            db.collection("rooms").document(roomId).update(
                mapOf(
                    "status" to "PLAYING",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun finishRoomMatch(roomId: String, winnerCallsign: String): Result<Unit> {
        val path = "rooms/$roomId"
        return try {
            requireUserId()
            db.collection("rooms").document(roomId).update(
                mapOf(
                    "status" to "FINISHED",
                    "winnerCallsign" to winnerCallsign.trim().take(24).ifBlank { "Squad" },
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun pushCombatState(
        roomId: String,
        posX: Float,
        posY: Float,
        aimAngle: Float,
        hp: Int,
        alive: Boolean,
        dashing: Boolean,
        kills: Int,
        deaths: Int,
        shotSeq: Int,
        shotDir: Float,
        weaponId: WeaponType
    ): Result<Unit> {
        var path = "rooms/$roomId/players"
        return try {
            val uid = requireUserId()
            val ref = db.collection("rooms").document(roomId).collection("players").document(uid)
            path = ref.path
            ref.update(
                mapOf(
                    "posX" to posX.coerceIn(-100f, 1800f).toDouble(),
                    "posY" to posY.coerceIn(-100f, 1400f).toDouble(),
                    "aimAngle" to aimAngle.coerceIn(-6.5f, 6.5f).toDouble(),
                    "hp" to hp.coerceIn(0, 150).toLong(),
                    "alive" to alive,
                    "dashing" to dashing,
                    "kills" to kills.coerceIn(0, 200).toLong(),
                    "deaths" to deaths.coerceIn(0, 200).toLong(),
                    "shotSeq" to shotSeq.coerceIn(0, 10000000).toLong(),
                    "shotDir" to shotDir.coerceIn(-6.5f, 6.5f).toDouble(),
                    "weaponId" to weaponId.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun sendHitEvent(
        roomId: String,
        attackerCallsign: String,
        targetUid: String,
        damage: Int,
        weaponId: WeaponType,
        memberUids: List<String>
    ): Result<Unit> {
        val path = "rooms/$roomId/hits"
        return try {
            val uid = requireUserId()
            if (uid == targetUid || memberUids.size < 2) return Result.success(Unit)
            db.collection("rooms").document(roomId).collection("hits").document().set(
                mapOf(
                    "attackerUid" to uid,
                    "attackerCallsign" to attackerCallsign.trim().take(24).ifBlank { "Operator" },
                    "targetUid" to targetUid,
                    "damage" to damage.coerceIn(5, 120).toLong(),
                    "weaponId" to weaponId.name,
                    "memberUids" to memberUids.take(4),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteHitEvent(roomId: String, hitId: String): Result<Unit> {
        val path = "rooms/$roomId/hits/$hitId"
        return try {
            requireUserId()
            db.collection("rooms").document(roomId).collection("hits").document(hitId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}
