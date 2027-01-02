package com.example.data.firebase

import android.content.Context
import com.example.BuildConfig
import com.example.data.db.DistributionEntity
import com.example.data.db.DistributionType
import com.example.data.db.ParticipantEntity
import com.google.android.gms.tasks.Task
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.UserProfileChangeRequest
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.PersistentCacheSettings
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

enum class FirebaseConnectionStatus {
    UNINITIALIZED,
    READY,
    MISSING_CONFIGURATION,
    CONFIG_MISSING,
    ERROR
}

data class FirebaseUserProfile(
    val uidHash: String,
    val displayName: String,
    val isAnonymous: Boolean = true
)

data class FirestoreRoomParticipantDto(
    val docId: String = "",
    val ownerTokenHash: String = "",
    val name: String = "",
    val allocatedCount: Int = 1,
    val completedCount: Int = 0,
    val displayOrder: Int = 1,
    val specificParaNumber: Int? = null,
    val isGuestEntry: Boolean = false,
    val isCompleted: Boolean = false,
    val completedMonthsCsv: String = "",
    val isAdmin: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis(),
    /** When a host/admin last nudged this slot's owner, and who. */
    val lastNudgedAt: Long = 0L,
    val lastNudgedBy: String = ""
)

data class FirestoreRoomSnapshot(
    val passcode: String,
    val name: String,
    val type: DistributionType,
    val totalTarget: Int,
    val roundNumber: Int,
    val startYear: Int,
    val startMonth: Int,
    val isClosedForever: Boolean,
    val closedSummaryText: String?,
    val participants: List<FirestoreRoomParticipantDto>,
    /** The signed-in user's owner hash in this room; a slot is theirs when its ownerTokenHash matches. */
    val myOwnerHash: String? = null,
    /** True when the signed-in user created this room (server-verified owner hash match). */
    val callerIsHost: Boolean = false,
    /** True when the host has made the signed-in user an admin (owner hash in adminHashes). */
    val callerIsAdmin: Boolean = false
)

/**
 * Security-hardened core manager for Firebase (FirebaseApp, FirebaseAuth, and FirebaseFirestore):
 * - Initializes Firebase via `BuildConfig` secrets (`.env` / Secrets Panel) without requiring a
 *   tracked `google-services.json` in version control.
 * - Uses salted SHA-256 capability hashes (`roomCapabilityDocId`) as Firestore document keys so
 *   nobody can enumerate or brute-force rooms without the exact passcode.
 * - Room roles (host / admin / member) are enforced by firestore.rules using a per-room owner hash
 *   the server can recompute (`ownerHashForRoom`), so they can't be spoofed by changing a display name.
 * - Enforces client-side write throttling and targeted single-slot updates to prevent Firestore
 *   write amplification / billing DoS.
 * - Supports full GDPR/CCPA cloud profile & auth erasure (`deleteCloudProfileAndResetAuth`).
 */
object FirebaseCoreManager {

    const val COLLECTION_USERS = "users"
    const val COLLECTION_ROOMS = "rooms"
    const val SUBCOLLECTION_PARTICIPANTS = "participants"

    private const val MAX_NAME_LENGTH = 60
    private const val MAX_ROOM_TITLE_LENGTH = 80
    private const val MIN_WRITE_INTERVAL_MS = 350L

    private val managerScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lastWriteTimestampByKey = ConcurrentHashMap<String, Long>()

    @Volatile
    private var isInitialized = false

    private var firebaseAuth: FirebaseAuth? = null
    private var firebaseFirestore: FirebaseFirestore? = null

    private val _connectionStatus = MutableStateFlow(FirebaseConnectionStatus.UNINITIALIZED)
    val connectionStatus: StateFlow<FirebaseConnectionStatus> = _connectionStatus.asStateFlow()

    private val _currentUserProfile = MutableStateFlow<FirebaseUserProfile?>(null)
    val currentUserProfile: StateFlow<FirebaseUserProfile?> = _currentUserProfile.asStateFlow()

    @Volatile
    private var cloudDisabledForTest = false

    @androidx.annotation.VisibleForTesting
    internal fun setCloudDisabledForTesting(disabled: Boolean) {
        cloudDisabledForTest = disabled
    }

    val isCloudReady: Boolean
        get() = !cloudDisabledForTest &&
            _connectionStatus.value == FirebaseConnectionStatus.READY &&
            firebaseFirestore != null &&
            firebaseAuth != null

    /**
     * Initializes FirebaseApp (from BuildConfig secrets or default resources), FirebaseFirestore
     * with local persistent cache, and FirebaseAuth with automatic anonymous session.
     */
    @Synchronized
    fun initialize(context: Context) {
        if (isInitialized && _connectionStatus.value == FirebaseConnectionStatus.READY) {
            return
        }

        try {
            val appContext = context.applicationContext
            val existingApps = FirebaseApp.getApps(appContext)
            val app: FirebaseApp? = when {
                existingApps.isNotEmpty() -> FirebaseApp.getInstance()
                hasValidBuildConfigCredentials() -> {
                    val optionsBuilder = FirebaseOptions.Builder()
                        .setApiKey(BuildConfig.FIREBASE_API_KEY.trim())
                        .setApplicationId(BuildConfig.FIREBASE_APP_ID.trim())
                        .setProjectId(BuildConfig.FIREBASE_PROJECT_ID.trim())
                    if (BuildConfig.FIREBASE_STORAGE_BUCKET.isNotBlank() &&
                        !BuildConfig.FIREBASE_STORAGE_BUCKET.startsWith("your_")
                    ) {
                        optionsBuilder.setStorageBucket(BuildConfig.FIREBASE_STORAGE_BUCKET.trim())
                    }
                    if (BuildConfig.FIREBASE_PROJECT_NUMBER.isNotBlank() &&
                        !BuildConfig.FIREBASE_PROJECT_NUMBER.startsWith("your_")
                    ) {
                        optionsBuilder.setGcmSenderId(BuildConfig.FIREBASE_PROJECT_NUMBER.trim())
                    }
                    FirebaseApp.initializeApp(appContext, optionsBuilder.build())
                }
                else -> FirebaseApp.initializeApp(appContext)
            }

            if (app == null) {
                _connectionStatus.value = FirebaseConnectionStatus.MISSING_CONFIGURATION
                isInitialized = true
                return
            }

            val db = FirebaseFirestore.getInstance(app)
            try {
                val settings = FirebaseFirestoreSettings.Builder(db.firestoreSettings)
                    .setLocalCacheSettings(PersistentCacheSettings.newBuilder().build())
                    .build()
                db.firestoreSettings = settings
            } catch (_: Exception) {
                // Settings already locked in process
            }
            firebaseFirestore = db

            val authInstance = FirebaseAuth.getInstance(app)
            firebaseAuth = authInstance

            authInstance.addAuthStateListener { fa ->
                val user = fa.currentUser
                _currentUserProfile.value = user?.toSafeUserProfile()
            }

            _connectionStatus.value = FirebaseConnectionStatus.READY
            isInitialized = true

            if (authInstance.currentUser == null) {
                managerScope.launch {
                    ensureSignedIn()
                }
            } else {
                _currentUserProfile.value = authInstance.currentUser?.toSafeUserProfile()
            }
        } catch (_: Exception) {
            _connectionStatus.value = FirebaseConnectionStatus.ERROR
        }
    }

    @Synchronized
    fun retryInitialize(context: Context) {
        isInitialized = false
        _connectionStatus.value = FirebaseConnectionStatus.UNINITIALIZED
        initialize(context)
    }

    private fun hasValidBuildConfigCredentials(): Boolean {
        val apiKey = BuildConfig.FIREBASE_API_KEY.trim()
        val appId = BuildConfig.FIREBASE_APP_ID.trim()
        val projectId = BuildConfig.FIREBASE_PROJECT_ID.trim()
        return apiKey.isNotBlank() && !apiKey.startsWith("your_") &&
            appId.isNotBlank() && !appId.startsWith("your_") &&
            projectId.isNotBlank() && !projectId.startsWith("your_")
    }

    /**
     * Guard against rapid repeated writes to the same Firestore key to prevent billing DoS.
     */
    private fun allowThrottledWrite(key: String): Boolean {
        val now = System.currentTimeMillis()
        val prev = lastWriteTimestampByKey[key] ?: 0L
        if (now - prev < MIN_WRITE_INTERVAL_MS) {
            return false
        }
        lastWriteTimestampByKey[key] = now
        return true
    }

    /**
     * Sanitizes user input by stripping control characters and HTML/script tags and enforcing max length.
     */
    fun sanitizeInput(raw: String, maxLength: Int = MAX_NAME_LENGTH): String {
        return raw
            .replace(Regex("[<>\"'`\\\\\\x00-\\x1F\\x7F]"), "")
            .trim()
            .take(maxLength)
    }

    /**
     * Derives a 64-character SHA-256 capability document ID from a room passcode so that
     * Firestore documents cannot be enumerated or guessed without the exact passcode.
     */
    fun roomCapabilityDocId(passcode: String): String {
        val normalized = passcode.trim().uppercase()
        return sha256Hex("qb_room_v3_capability:$normalized")
    }

    /**
     * Owner hash of [uid] inside one room. MUST stay byte-for-byte identical to `ownerHash()` in
     * firestore.rules: sha256("qb_owner_v4:" + roomDocId + ":" + uid) as lower-case hex.
     * The server recomputes it, so nobody can claim to be the host or a slot owner, and because
     * it includes the room id, the same person can't be linked across rooms.
     */
    internal fun ownerHashForRoom(uid: String, capabilityDocId: String): String {
        return sha256Hex("qb_owner_v4:$capabilityDocId:$uid")
    }

    internal fun currentUid(): String? = firebaseAuth?.currentUser?.uid

    internal fun firestoreOrNull(): FirebaseFirestore? = if (isCloudReady) firebaseFirestore else null

    private fun adminHashesOf(snap: com.google.firebase.firestore.DocumentSnapshot): List<String> =
        (snap.get("adminHashes") as? List<*>)?.filterIsInstance<String>() ?: emptyList()

    private fun sha256Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val bytes = digest.digest(input.toByteArray(StandardCharsets.UTF_8))
        val sb = StringBuilder(bytes.size * 2)
        for (b in bytes) {
            sb.append(String.format("%02x", b))
        }
        return sb.toString()
    }

    suspend fun ensureSignedIn(): FirebaseUser? {
        val authInstance = firebaseAuth ?: return null
        authInstance.currentUser?.let { return it }

        return try {
            val result = authInstance.signInAnonymously().awaitResult()
            val user = result.user
            _currentUserProfile.value = user?.toSafeUserProfile()
            user
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Syncs the user's display name to FirebaseAuth and their private `users/{uid}` document
     * (strictly owner-only in Firestore security rules, zero email/PII stored).
     */
    suspend fun syncUserProfile(displayName: String) {
        val cleanName = sanitizeInput(displayName, MAX_NAME_LENGTH)
        if (!isCloudReady || cleanName.isBlank()) return
        if (!allowThrottledWrite("profile_sync")) return

        try {
            val user = ensureSignedIn() ?: return
            val profileUpdates = UserProfileChangeRequest.Builder()
                .setDisplayName(cleanName)
                .build()
            user.updateProfile(profileUpdates).awaitResult()

            _currentUserProfile.value = FirebaseUserProfile(
                uidHash = sha256Hex("qb_profile:${user.uid}").take(8).uppercase(),
                displayName = cleanName,
                isAnonymous = user.isAnonymous
            )

            val db = firebaseFirestore ?: return
            val userDoc = mapOf(
                "uid" to user.uid,
                "displayName" to cleanName,
                "isAnonymous" to user.isAnonymous,
                "updatedAt" to System.currentTimeMillis()
            )
            db.collection(COLLECTION_USERS)
                .document(user.uid)
                .set(userDoc, SetOptions.merge())
                .awaitResult()
        } catch (_: Exception) {
        }
    }

    /**
     * Right to erasure. In this order:
     *  1. For every online room code in [onlineRoomPasscodes]: deletes the whole room if this user
     *     hosts it (after the anonymous ID is reset nobody could manage it any more), otherwise
     *     deletes only the slots this user created in it. Streak circles in [circleCodes] are
     *     handled the same way (host deletes the circle, member removes their own entry).
     *  2. Deletes the private `users/{uid}` profile document.
     *  3. Deletes the anonymous Firebase Auth account and signs in with a fresh, unrelated one.
     * Returns false if anything failed (e.g. offline), so the UI can tell the user to retry.
     */
    suspend fun deleteCloudProfileAndResetAuth(
        onlineRoomPasscodes: List<String> = emptyList(),
        circleCodes: List<String> = emptyList()
    ): Boolean {
        if (!isCloudReady) return false
        return try {
            val authInstance = firebaseAuth ?: return false
            val user = authInstance.currentUser ?: return false
            val db = firebaseFirestore ?: return false

            var allRoomsCleaned = true
            for (code in onlineRoomPasscodes.map { it.trim().uppercase() }.filter { it.isNotBlank() }.distinct()) {
                val ok = when (roleInRoom(code)) {
                    RoomRole.HOST -> deleteOnlineRoom(code)
                    RoomRole.ADMIN, RoomRole.MEMBER -> deleteMySlotsInRoom(code)
                    RoomRole.NOT_FOUND -> true
                    RoomRole.UNKNOWN -> false
                }
                if (!ok) allRoomsCleaned = false
            }
            for (code in circleCodes.distinct()) {
                if (!CircleCloudSync.deleteOrLeave(code)) allRoomsCleaned = false
            }
            if (!allRoomsCleaned) return false

            db.collection(COLLECTION_USERS).document(user.uid).delete().awaitResult()
            user.delete().awaitResult()
            _currentUserProfile.value = null
            ensureSignedIn()
            true
        } catch (_: Exception) {
            false
        }
    }

    enum class RoomRole { HOST, ADMIN, MEMBER, NOT_FOUND, UNKNOWN }

    /** Reads the room once and tells the caller what they are allowed to do in it. */
    suspend fun roleInRoom(passcode: String): RoomRole {
        val code = passcode.trim().uppercase()
        if (!isCloudReady || code.isBlank()) return RoomRole.UNKNOWN
        return try {
            val user = ensureSignedIn() ?: return RoomRole.UNKNOWN
            val db = firebaseFirestore ?: return RoomRole.UNKNOWN
            val roomId = roomCapabilityDocId(code)
            val snap = db.collection(COLLECTION_ROOMS).document(roomId).get().awaitResult()
            if (!snap.exists()) return RoomRole.NOT_FOUND
            val mine = ownerHashForRoom(user.uid, roomId)
            when {
                snap.getString("hostUidHash") == mine -> RoomRole.HOST
                mine in adminHashesOf(snap) -> RoomRole.ADMIN
                else -> RoomRole.MEMBER
            }
        } catch (_: Exception) {
            RoomRole.UNKNOWN
        }
    }

    /**
     * Host only: deletes every participant slot and then the room itself, for everyone.
     * Returns true if the room is gone (or never existed).
     */
    suspend fun deleteOnlineRoom(passcode: String): Boolean {
        val code = passcode.trim().uppercase()
        if (!isCloudReady || code.isBlank()) return false
        return try {
            ensureSignedIn() ?: return false
            val db = firebaseFirestore ?: return false
            val roomRef = db.collection(COLLECTION_ROOMS).document(roomCapabilityDocId(code))
            if (!roomRef.get().awaitResult().exists()) return true
            val slots = roomRef.collection(SUBCOLLECTION_PARTICIPANTS).get().awaitResult()
            slots.documents.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { batch.delete(it.reference) }
                batch.commit().awaitResult()
            }
            roomRef.delete().awaitResult()
            true
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Removes only the slots this user created in a room (leaving a room / erasing own data).
     * Guest slots this user added (e.g. "Grandma") are removed too, since this user owns them.
     */
    suspend fun deleteMySlotsInRoom(passcode: String): Boolean {
        val code = passcode.trim().uppercase()
        if (!isCloudReady || code.isBlank()) return false
        return try {
            val user = ensureSignedIn() ?: return false
            val db = firebaseFirestore ?: return false
            val roomId = roomCapabilityDocId(code)
            val mine = ownerHashForRoom(user.uid, roomId)
            val slots = db.collection(COLLECTION_ROOMS).document(roomId)
                .collection(SUBCOLLECTION_PARTICIPANTS)
                .whereEqualTo("ownerTokenHash", mine)
                .get().awaitResult()
            if (slots.isEmpty) return true
            val batch = db.batch()
            slots.documents.forEach { batch.delete(it.reference) }
            batch.commit().awaitResult()
            true
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Host only: grants or removes server-side admin rights for a member. Firestore can only
     * recognise people by the slots they created themselves, so this looks up the owner hashes
     * of [memberName]'s own (non-guest) slots and adds/removes them in `adminHashes`.
     * Returns false if the caller isn't the host, or if that member has no slot of their own yet.
     */
    suspend fun setAdminForMember(passcode: String, memberName: String, isAdmin: Boolean): Boolean {
        val code = passcode.trim().uppercase()
        val name = sanitizeInput(memberName, MAX_NAME_LENGTH)
        if (!isCloudReady || code.isBlank() || name.isBlank()) return false
        return try {
            val user = ensureSignedIn() ?: return false
            val db = firebaseFirestore ?: return false
            val roomId = roomCapabilityDocId(code)
            val roomRef = db.collection(COLLECTION_ROOMS).document(roomId)
            val roomSnap = roomRef.get().awaitResult()
            val hostHash = roomSnap.getString("hostUidHash")
            if (!roomSnap.exists() || hostHash != ownerHashForRoom(user.uid, roomId)) return false

            val memberHashes = roomRef.collection(SUBCOLLECTION_PARTICIPANTS).get().awaitResult()
                .documents
                .filter { doc ->
                    doc.getBoolean("isGuestEntry") != true &&
                        (doc.getString("name") ?: "").trim().equals(name, ignoreCase = true)
                }
                .mapNotNull { it.getString("ownerTokenHash")?.takeIf { h -> h.length == 64 } }
                .filter { it != hostHash }
                .distinct()
            if (memberHashes.isEmpty()) return !isAdmin

            val current = adminHashesOf(roomSnap).toMutableSet()
            if (isAdmin) current.addAll(memberHashes) else current.removeAll(memberHashes.toSet())
            roomRef.update(
                mapOf(
                    "adminHashes" to current.toList().take(20),
                    "updatedAt" to System.currentTimeMillis()
                )
            ).awaitResult()
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun fullSlotData(docId: String, ownerHash: String, p: ParticipantEntity): Map<String, Any?> = mapOf(
        "docId" to docId,
        "ownerTokenHash" to ownerHash,
        "name" to sanitizeInput(p.name, MAX_NAME_LENGTH).ifBlank { "Member" },
        "allocatedCount" to p.allocatedCount.coerceIn(1, 100000),
        "completedCount" to p.completedCount.coerceIn(0, 100000),
        "displayOrder" to p.displayOrder.coerceIn(1, 200),
        "specificParaNumber" to p.specificParaNumber,
        "isGuestEntry" to p.isGuestEntry,
        "isCompleted" to p.isCompleted,
        "completedMonthsCsv" to sanitizeInput(p.completedCycleMonthsCsv, 400),
        "updatedAt" to System.currentTimeMillis()
    )

    /**
     * What a host/admin may change on someone else's slot: everything except progress.
     * Only the slot's owner (the reader, or whoever claimed it for a guest) ticks it.
     */
    private fun managedSlotData(docId: String, ownerHash: String, p: ParticipantEntity): Map<String, Any?> =
        fullSlotData(docId, ownerHash, p) - setOf("isCompleted", "completedCount", "completedMonthsCsv")

    /**
     * Pushes local room state to Firestore, writing only what the caller's role allows:
     * - host/admin (or a brand-new room): room settings + every slot, including admin badges
     * - member: only their own slots with unsynced local changes. The one extra thing a member may
     *   do is close a finished One-Time Khatm.
     * Progress on a slot is only ever written by that slot's owner.
     */
    suspend fun syncOnlineRoomToFirestore(
        distribution: DistributionEntity,
        participants: List<ParticipantEntity>
    ): Boolean {
        val passcode = distribution.roomPasscode?.trim()?.uppercase()
        if (!isCloudReady || !distribution.isOnline || passcode.isNullOrBlank()) return false
        if (!allowThrottledWrite("room_sync:$passcode")) return false

        return try {
            val user = ensureSignedIn() ?: return false
            val db = firebaseFirestore ?: return false
            val roomId = roomCapabilityDocId(passcode)
            val roomRef = db.collection(COLLECTION_ROOMS).document(roomId)
            val mine = ownerHashForRoom(user.uid, roomId)

            val existingSnap = roomRef.get().awaitResult()
            val isNewRoom = !existingSnap.exists()
            val isHost = isNewRoom || existingSnap.getString("hostUidHash") == mine
            val isManager = isHost || mine in adminHashesOf(existingSnap)

            val settings = mapOf(
                "name" to sanitizeInput(distribution.name, MAX_ROOM_TITLE_LENGTH).ifBlank { "Online Room" },
                "totalTarget" to distribution.totalTarget.coerceIn(1, 100000),
                "roundNumber" to distribution.roundNumber.coerceAtLeast(1),
                "startYear" to distribution.startYear,
                "startMonth" to distribution.startMonth,
                "isClosedForever" to distribution.isClosedForever,
                "closedSummaryText" to sanitizeInput(distribution.closedSummaryText ?: "", 120),
                "updatedAt" to System.currentTimeMillis()
            )
            when {
                isNewRoom -> roomRef.set(
                    settings + mapOf(
                        "type" to distribution.type.name,
                        "roomMode" to distribution.roomMode.name,
                        "hostUidHash" to mine,
                        "adminHashes" to emptyList<String>()
                    )
                ).awaitResult()
                isManager -> roomRef.update(settings).awaitResult()
                distribution.type == DistributionType.ONE_TIME_KHATM &&
                    distribution.isClosedForever &&
                    existingSnap.getBoolean("isClosedForever") != true -> roomRef.update(
                    mapOf(
                        "isClosedForever" to true,
                        "closedSummaryText" to sanitizeInput(distribution.closedSummaryText ?: "", 120),
                        "updatedAt" to System.currentTimeMillis()
                    )
                ).awaitResult()
            }

            val toWrite = (if (isManager) participants else participants.filter { it.hasPendingSync }).take(100)
            if (toWrite.isEmpty()) return true

            val slotsRef = roomRef.collection(SUBCOLLECTION_PARTICIPANTS)
            val existingOwners = if (isNewRoom) emptyMap() else slotsRef.get().awaitResult().documents
                .associate { it.id to it.getString("ownerTokenHash") }

            val batch = db.batch()
            toWrite.forEach { p ->
                val docId = participantDocId(distribution.type, p)
                val docRef = slotsRef.document(docId)
                val owner = existingOwners[docId]
                when {
                    owner == null -> {
                        // New slot: always owned by the creator. Only managers may hand out admin badges.
                        batch.set(docRef, fullSlotData(docId, mine, p) + ("isAdmin" to (isManager && p.isAdmin)))
                    }
                    owner == mine -> batch.set(
                        docRef,
                        fullSlotData(docId, owner, p) + (if (isManager) mapOf("isAdmin" to p.isAdmin) else emptyMap()),
                        SetOptions.merge()
                    )
                    isManager -> batch.set(docRef, managedSlotData(docId, owner, p) + ("isAdmin" to p.isAdmin), SetOptions.merge())
                    else -> Unit // Someone else's slot: not ours to write.
                }
            }
            batch.commit().awaitResult()
            true
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Writes one slot (joining, or ticking progress). New slots belong to the caller. Slots owned by
     * someone else are never written here: only their owner may tick them.
     */
    suspend fun upsertSingleParticipantInFirestore(
        distribution: DistributionEntity,
        participant: ParticipantEntity
    ): Boolean {
        val passcode = distribution.roomPasscode?.trim()?.uppercase()
        if (!isCloudReady || !distribution.isOnline || passcode.isNullOrBlank()) return false
        val docId = participantDocId(distribution.type, participant)
        if (!allowThrottledWrite("slot:$passcode:$docId")) return false

        return try {
            val user = ensureSignedIn() ?: return false
            val db = firebaseFirestore ?: return false
            val roomId = roomCapabilityDocId(passcode)
            val mine = ownerHashForRoom(user.uid, roomId)
            val docRef = db.collection(COLLECTION_ROOMS)
                .document(roomId)
                .collection(SUBCOLLECTION_PARTICIPANTS)
                .document(docId)

            val existing = docRef.get().awaitResult()
            val owner = if (existing.exists()) existing.getString("ownerTokenHash") else null
            when {
                owner == null -> docRef.set(fullSlotData(docId, mine, participant) + ("isAdmin" to false))
                owner == mine -> docRef.set(fullSlotData(docId, owner, participant), SetOptions.merge())
                else -> return false
            }.awaitResult()
            true
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Host/admin nudge: marks the member's slots so their own phone shows a notification.
     * The server allows one nudge per slot per hour. Returns how many slots were nudged.
     */
    suspend fun nudgeRoomSlots(passcode: String, slotDocIds: List<String>, fromName: String): Int {
        val code = passcode.trim().uppercase()
        if (!isCloudReady || code.isBlank() || slotDocIds.isEmpty()) return 0
        return try {
            ensureSignedIn() ?: return 0
            val db = firebaseFirestore ?: return 0
            val roomId = roomCapabilityDocId(code)
            val by = sanitizeInput(fromName, 60).ifBlank { "Your room admin" }
            var ok = 0
            for (id in slotDocIds.distinct()) {
                try {
                    db.collection(COLLECTION_ROOMS).document(roomId)
                        .collection(SUBCOLLECTION_PARTICIPANTS).document(id)
                        .update(mapOf("lastNudgedAt" to System.currentTimeMillis(), "lastNudgedBy" to by))
                        .awaitResult()
                    ok++
                } catch (_: Exception) {
                }
            }
            ok
        } catch (_: Exception) {
            0
        }
    }

    /**
     * Deletes a single unclaimed/removed participant slot from Firestore so removed claims do not
     * remain orphaned in the cloud.
     */
    suspend fun deleteParticipantSlotFromFirestore(
        distribution: DistributionEntity,
        participant: ParticipantEntity
    ) {
        val passcode = distribution.roomPasscode?.trim()?.uppercase()
        if (!isCloudReady || !distribution.isOnline || passcode.isNullOrBlank()) return

        try {
            ensureSignedIn() ?: return
            val db = firebaseFirestore ?: return
            val capabilityId = roomCapabilityDocId(passcode)
            val docId = participantDocId(distribution.type, participant)
            db.collection(COLLECTION_ROOMS)
                .document(capabilityId)
                .collection(SUBCOLLECTION_PARTICIPANTS)
                .document(docId)
                .delete()
                .awaitResult()
        } catch (_: Exception) {
        }
    }

    /**
     * Cleans up all participant documents in Firestore when a One-Time 30-Para Khatm finishes
     * or when an Amal room is reopened from scratch (data minimization & storage privacy).
     */
    suspend fun clearAllParticipantSlotsInFirestore(passcode: String) {
        val cleanCode = passcode.trim().uppercase()
        if (!isCloudReady || cleanCode.isBlank()) return

        try {
            ensureSignedIn() ?: return
            val db = firebaseFirestore ?: return
            val capabilityId = roomCapabilityDocId(cleanCode)
            val partsRef = db.collection(COLLECTION_ROOMS)
                .document(capabilityId)
                .collection(SUBCOLLECTION_PARTICIPANTS)
            val snap = partsRef.get().awaitResult()
            if (snap.isEmpty) return
            val batch = db.batch()
            snap.documents.forEach { batch.delete(it.reference) }
            batch.commit().awaitResult()
        } catch (_: Exception) {
        }
    }

    /**
     * Atomically claims a Para in a One-Time Online Khatm using a Firestore Transaction
     * keyed by the room's SHA-256 capability ID.
     */
    suspend fun claimOneTimeParaTransactionInFirestore(
        passcode: String,
        paraNumber: Int,
        memberName: String,
        isGuest: Boolean
    ): Boolean {
        val cleanCode = passcode.trim().uppercase()
        val cleanName = sanitizeInput(memberName, MAX_NAME_LENGTH)
        if (!isCloudReady || cleanCode.isBlank() || cleanName.isBlank() || paraNumber !in 1..30) return true

        return try {
            val user = ensureSignedIn() ?: return true
            val db = firebaseFirestore ?: return true
            val capabilityId = roomCapabilityDocId(cleanCode)
            val ownerHash = ownerHashForRoom(user.uid, capabilityId)
            val slotDocRef = db.collection(COLLECTION_ROOMS)
                .document(capabilityId)
                .collection(SUBCOLLECTION_PARTICIPANTS)
                .document("para_$paraNumber")

            db.runTransaction { transaction ->
                val snapshot = transaction.get(slotDocRef)
                if (snapshot.exists()) {
                    val existingName = snapshot.getString("name")
                    if (!existingName.isNullOrBlank()) {
                        throw IllegalStateException("Already claimed")
                    }
                }
                val claimData = mapOf(
                    "docId" to "para_$paraNumber",
                    "ownerTokenHash" to ownerHash,
                    "name" to cleanName,
                    "allocatedCount" to 1,
                    "displayOrder" to paraNumber,
                    "specificParaNumber" to paraNumber,
                    "isGuestEntry" to isGuest,
                    "isCompleted" to false,
                    "completedMonthsCsv" to "",
                    "updatedAt" to System.currentTimeMillis()
                )
                transaction.set(slotDocRef, claimData)
                true
            }.awaitResult()
        } catch (_: IllegalStateException) {
            false
        } catch (_: Exception) {
            true
        }
    }

    /**
     * Fetches an Online Room from Firestore using the SHA-256 capability hash of its passcode.
     */
    /** What a cheap background look at a room found: whether anything changed, and the room's own update time. */
    data class RoomPeek(val changed: Boolean, val roomUpdatedAt: Long)

    /**
     * A cheap check (about 2 reads) for whether anything in a room changed after [since]:
     * the room itself, any slot updated, or anyone nudged. Null if it couldn't look.
     */
    suspend fun peekRoomChanges(passcode: String, since: Long): RoomPeek? {
        val cleanCode = passcode.trim().uppercase()
        if (!isCloudReady || cleanCode.isBlank()) return null
        return try {
            ensureSignedIn() ?: return null
            val db = firebaseFirestore ?: return null
            val roomRef = db.collection(COLLECTION_ROOMS).document(roomCapabilityDocId(cleanCode))
            val roomSnap = roomRef.get().awaitResult()
            if (!roomSnap.exists()) return RoomPeek(true, 0L)
            val roomUpdated = roomSnap.getLong("updatedAt") ?: 0L
            if (roomUpdated > since) return RoomPeek(true, roomUpdated)
            val changed = roomRef.collection(SUBCOLLECTION_PARTICIPANTS)
                .where(
                    com.google.firebase.firestore.Filter.or(
                        com.google.firebase.firestore.Filter.greaterThan("updatedAt", since),
                        com.google.firebase.firestore.Filter.greaterThan("lastNudgedAt", since)
                    )
                )
                .limit(1)
                .get().awaitResult()
            RoomPeek(!changed.isEmpty, roomUpdated)
        } catch (_: Exception) {
            null
        }
    }

    suspend fun fetchOnlineRoomByPasscode(passcode: String): FirestoreRoomSnapshot? {
        val cleanCode = passcode.trim().uppercase()
        if (!isCloudReady || cleanCode.isBlank()) return null

        return try {
            val myUid = ensureSignedIn()?.uid
            val db = firebaseFirestore ?: return null
            val capabilityId = roomCapabilityDocId(cleanCode)
            val roomRef = db.collection(COLLECTION_ROOMS).document(capabilityId)
            val roomSnap = roomRef.get().awaitResult()
            if (!roomSnap.exists()) return null
            val participants = roomRef.collection(SUBCOLLECTION_PARTICIPANTS).get().awaitResult()
                .documents.mapNotNull { slotDtoFrom(it) }
            roomSnapshotFrom(cleanCode, roomSnap, participants, myUid?.let { ownerHashForRoom(it, capabilityId) })
        } catch (_: Exception) {
            null
        }
    }

    private fun slotDtoFrom(doc: com.google.firebase.firestore.DocumentSnapshot): FirestoreRoomParticipantDto? {
        val rawName = doc.getString("name") ?: return null
        val cleanName = sanitizeInput(rawName, MAX_NAME_LENGTH)
        if (cleanName.isBlank()) return null
        return FirestoreRoomParticipantDto(
            docId = doc.id,
            ownerTokenHash = doc.getString("ownerTokenHash") ?: "",
            name = cleanName,
            allocatedCount = (doc.getLong("allocatedCount") ?: 1L).toInt().coerceIn(1, 100000),
            completedCount = (doc.getLong("completedCount") ?: 0L).toInt().coerceIn(0, 100000),
            displayOrder = (doc.getLong("displayOrder") ?: 1L).toInt().coerceIn(1, 200),
            specificParaNumber = doc.getLong("specificParaNumber")?.toInt(),
            isGuestEntry = doc.getBoolean("isGuestEntry") ?: false,
            isCompleted = doc.getBoolean("isCompleted") ?: false,
            completedMonthsCsv = sanitizeInput(doc.getString("completedMonthsCsv") ?: "", 400),
            isAdmin = doc.getBoolean("isAdmin") ?: false,
            updatedAt = doc.getLong("updatedAt") ?: 0L,
            lastNudgedAt = doc.getLong("lastNudgedAt") ?: 0L,
            lastNudgedBy = sanitizeInput(doc.getString("lastNudgedBy") ?: "", 60)
        )
    }

    private fun roomSnapshotFrom(
        passcode: String,
        roomSnap: com.google.firebase.firestore.DocumentSnapshot,
        participants: List<FirestoreRoomParticipantDto>,
        myOwnerHash: String?
    ): FirestoreRoomSnapshot {
        val distType = try {
            DistributionType.valueOf(roomSnap.getString("type") ?: DistributionType.ONE_TIME_KHATM.name)
        } catch (_: Exception) {
            DistributionType.ONE_TIME_KHATM
        }
        return FirestoreRoomSnapshot(
            passcode = passcode,
            name = sanitizeInput(roomSnap.getString("name") ?: "Online Room", MAX_ROOM_TITLE_LENGTH),
            type = distType,
            totalTarget = (roomSnap.getLong("totalTarget") ?: 30L).toInt().coerceIn(1, 100000),
            roundNumber = (roomSnap.getLong("roundNumber") ?: 1L).toInt().coerceAtLeast(1),
            startYear = (roomSnap.getLong("startYear") ?: 2026L).toInt(),
            startMonth = (roomSnap.getLong("startMonth") ?: 1L).toInt(),
            isClosedForever = roomSnap.getBoolean("isClosedForever") ?: false,
            closedSummaryText = roomSnap.getString("closedSummaryText")?.takeIf { it.isNotBlank() },
            participants = participants,
            myOwnerHash = myOwnerHash,
            callerIsHost = myOwnerHash != null && roomSnap.getString("hostUidHash") == myOwnerHash,
            callerIsAdmin = myOwnerHash != null && myOwnerHash in adminHashesOf(roomSnap)
        )
    }

    /**
     * Observes real-time changes to an Online Room. Emits whenever EITHER the room document
     * (name, target, closed, admins...) OR any participant slot changes.
     */
    fun observeOnlineRoom(passcode: String): Flow<FirestoreRoomSnapshot> = callbackFlow {
        val cleanCode = passcode.trim().uppercase()
        val db = firebaseFirestore
        if (!isCloudReady || db == null || cleanCode.isBlank()) {
            close()
            return@callbackFlow
        }

        val capabilityId = roomCapabilityDocId(cleanCode)
        val roomRef = db.collection(COLLECTION_ROOMS).document(capabilityId)
        var latestRoom: com.google.firebase.firestore.DocumentSnapshot? = null
        var latestParticipants: List<FirestoreRoomParticipantDto>? = null
        fun emitIfReady() {
            val room = latestRoom ?: return
            val parts = latestParticipants ?: return
            // Computed per emission: anonymous sign-in may finish after the listener started.
            val mine = firebaseAuth?.currentUser?.uid?.let { ownerHashForRoom(it, capabilityId) }
            trySend(roomSnapshotFrom(cleanCode, room, parts, mine))
        }

        val roomRegistration = roomRef.addSnapshotListener { roomSnap, roomErr ->
            if (roomErr != null || roomSnap == null || !roomSnap.exists()) return@addSnapshotListener
            latestRoom = roomSnap
            emitIfReady()
        }
        val participantsRegistration = roomRef.collection(SUBCOLLECTION_PARTICIPANTS)
            .addSnapshotListener { partsSnap, partsErr ->
                if (partsErr != null || partsSnap == null) return@addSnapshotListener
                latestParticipants = partsSnap.documents.mapNotNull { slotDtoFrom(it) }
                emitIfReady()
            }

        awaitClose {
            roomRegistration.remove()
            participantsRegistration.remove()
        }
    }

    fun participantDocId(type: DistributionType, p: ParticipantEntity): String {
        p.remoteDocId?.takeIf { it.isNotBlank() && it.length <= 48 }?.let { return it }
        return if (type == DistributionType.ONE_TIME_KHATM && p.specificParaNumber != null) {
            "para_${p.specificParaNumber}"
        } else {
            val safeName = p.name.trim().lowercase().replace(Regex("[^a-z0-9]+"), "_").take(24)
            "slot_${p.displayOrder}_$safeName"
        }
    }

    private fun FirebaseUser.toSafeUserProfile(): FirebaseUserProfile {
        return FirebaseUserProfile(
            uidHash = sha256Hex("qb_profile:$uid").take(8).uppercase(),
            displayName = sanitizeInput(displayName ?: "", MAX_NAME_LENGTH),
            isAnonymous = isAnonymous
        )
    }

    private suspend fun <T> Task<T>.awaitResult(): T = kotlinx.coroutines.withTimeout(5_000L) {
        val directExecutor = java.util.concurrent.Executor { it.run() }
        suspendCancellableCoroutine { cont ->
            addOnSuccessListener(directExecutor) { result ->
                if (cont.isActive) cont.resume(result)
            }
            addOnFailureListener(directExecutor) { exc ->
                if (cont.isActive) cont.resumeWithException(exc)
            }
            addOnCanceledListener(directExecutor) {
                if (cont.isActive) cont.cancel()
            }
        }
    }
}
