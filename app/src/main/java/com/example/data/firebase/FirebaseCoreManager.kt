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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.mapNotNull
import org.json.JSONArray
import org.json.JSONObject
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
 * The app's cloud manager. Firebase is used for anonymous sign-in only; rooms live on the
 * Quran Baanto server (see [ServerApi] and docs/server-spec.md), which enforces who may do what:
 * - rooms are found by a SHA-256 hash of their code ([roomCapabilityDocId]), so codes never leave the phone;
 * - roles (host / admin / member) come from a per-room owner hash the server computes itself
 *   ([ownerHashForRoom]), so they can't be faked by changing a display name.
 * The function names are kept from the Firestore days so the rest of the app didn't need to change.
 */
object FirebaseCoreManager {

    private const val MAX_NAME_LENGTH = 60
    private const val MAX_ROOM_TITLE_LENGTH = 80
    private const val MIN_WRITE_INTERVAL_MS = 350L

    private val managerScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lastWriteTimestampByKey = ConcurrentHashMap<String, Long>()

    @Volatile
    private var isInitialized = false

    private var firebaseAuth: FirebaseAuth? = null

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
            firebaseAuth != null &&
            ServerApi.isConfigured

    /** Initializes FirebaseApp (from BuildConfig secrets or default resources) and anonymous sign-in. */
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

            val authInstance = FirebaseAuth.getInstance(app)
            firebaseAuth = authInstance

            authInstance.addAuthStateListener { fa ->
                _currentUserProfile.value = fa.currentUser?.toSafeUserProfile()
            }

            _connectionStatus.value = FirebaseConnectionStatus.READY
            isInitialized = true

            if (authInstance.currentUser == null) {
                managerScope.launch { ensureSignedIn() }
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

    /** Guard against rapid repeated writes to the same key. */
    private fun allowThrottledWrite(key: String): Boolean {
        val now = System.currentTimeMillis()
        val prev = lastWriteTimestampByKey[key] ?: 0L
        if (now - prev < MIN_WRITE_INTERVAL_MS) return false
        lastWriteTimestampByKey[key] = now
        return true
    }

    /** Strips control characters and HTML/script characters and enforces a max length. The server does the same. */
    fun sanitizeInput(raw: String, maxLength: Int = MAX_NAME_LENGTH): String {
        return raw
            .replace(Regex("[<>\"'`\\\\\\x00-\\x1F\\x7F]"), "")
            .trim()
            .take(maxLength)
    }

    /** 64-character SHA-256 id of a room code, so rooms can't be found without the exact code. */
    fun roomCapabilityDocId(passcode: String): String {
        val normalized = passcode.trim().uppercase()
        return sha256Hex("qb_room_v3_capability:$normalized")
    }

    /**
     * Owner hash of [uid] inside one room or circle. MUST stay identical to `ownerHash()` in
     * server/src/util.ts: sha256("qb_owner_v4:" + spaceId + ":" + uid) as lower-case hex.
     */
    internal fun ownerHashForRoom(uid: String, capabilityDocId: String): String {
        return sha256Hex("qb_owner_v4:$capabilityDocId:$uid")
    }

    internal fun currentUid(): String? = firebaseAuth?.currentUser?.uid

    /** The current sign-in token for the server (refreshed by Firebase when it's about to expire). */
    internal suspend fun idToken(): String? {
        if (!isCloudReady) return null
        val user = ensureSignedIn() ?: return null
        return runCatching { user.getIdToken(false).awaitResult().token }.getOrNull()
    }

    private fun sha256Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val bytes = digest.digest(input.toByteArray(StandardCharsets.UTF_8))
        val sb = StringBuilder(bytes.size * 2)
        for (b in bytes) sb.append(String.format("%02x", b))
        return sb.toString()
    }

    suspend fun ensureSignedIn(): FirebaseUser? {
        val authInstance = firebaseAuth ?: return null
        authInstance.currentUser?.let { return it }
        return try {
            val user = authInstance.signInAnonymously().awaitResult().user
            _currentUserProfile.value = user?.toSafeUserProfile()
            user
        } catch (_: Exception) {
            null
        }
    }

    /** Keeps the display name on the (anonymous) Firebase account. Nothing else stores it. */
    suspend fun syncUserProfile(displayName: String) {
        val cleanName = sanitizeInput(displayName, MAX_NAME_LENGTH)
        if (!isCloudReady || cleanName.isBlank()) return
        if (!allowThrottledWrite("profile_sync")) return
        try {
            val user = ensureSignedIn() ?: return
            user.updateProfile(UserProfileChangeRequest.Builder().setDisplayName(cleanName).build()).awaitResult()
            _currentUserProfile.value = FirebaseUserProfile(
                uidHash = sha256Hex("qb_profile:${user.uid}").take(8).uppercase(),
                displayName = cleanName,
                isAnonymous = user.isAnonymous
            )
        } catch (_: Exception) {
        }
    }

    /**
     * Right to erasure. In this order:
     *  1. For every online room code: deletes the whole room if this user hosts it, otherwise only
     *     what this user left in it (slots, profile card, phone). Circles are handled the same way.
     *  2. Deletes the anonymous Firebase account and signs in with a fresh, unrelated one.
     * Returns false if anything failed (e.g. offline), so the UI can tell the user to retry.
     */
    suspend fun deleteCloudProfileAndResetAuth(
        onlineRoomPasscodes: List<String> = emptyList(),
        circleCodes: List<String> = emptyList()
    ): Boolean {
        if (!isCloudReady) return false
        return try {
            val user = firebaseAuth?.currentUser ?: return false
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
            user.delete().awaitResult()
            _currentUserProfile.value = null
            ensureSignedIn()
            true
        } catch (_: Exception) {
            false
        }
    }

    enum class RoomRole { HOST, ADMIN, MEMBER, NOT_FOUND, UNKNOWN }

    private fun roomPath(passcode: String) = "/rooms/" + roomCapabilityDocId(passcode)

    /** Reads the room once and tells the caller what they are allowed to do in it. */
    suspend fun roleInRoom(passcode: String): RoomRole {
        val code = passcode.trim().uppercase()
        if (!isCloudReady || code.isBlank()) return RoomRole.UNKNOWN
        val reply = ServerApi.call("GET", roomPath(code)) ?: return RoomRole.UNKNOWN
        if (reply.status == 404) return RoomRole.NOT_FOUND
        val o = reply.obj()?.takeIf { reply.ok } ?: return RoomRole.UNKNOWN
        return when {
            o.optBoolean("callerIsHost") -> RoomRole.HOST
            o.optBoolean("callerIsAdmin") -> RoomRole.ADMIN
            else -> RoomRole.MEMBER
        }
    }

    /** Host only: deletes the room for everyone. True if the room is gone (or never existed). */
    suspend fun deleteOnlineRoom(passcode: String): Boolean {
        val code = passcode.trim().uppercase()
        if (!isCloudReady || code.isBlank()) return false
        val reply = ServerApi.call("DELETE", roomPath(code)) ?: return false
        return reply.ok || reply.status == 404
    }

    /** Removes what this user left in a room: their slots (guest slots they added too), card and phone. */
    suspend fun deleteMySlotsInRoom(passcode: String): Boolean {
        val code = passcode.trim().uppercase()
        if (!isCloudReady || code.isBlank()) return false
        val reply = ServerApi.call("DELETE", roomPath(code) + "/slots?mine=1") ?: return false
        return reply.ok || reply.status == 404
    }

    /**
     * Host only: grants or removes admin rights for a member, found by the name on their own
     * (non-guest) slots. False if the caller isn't the host, or (when granting) the member has no slot yet.
     */
    suspend fun setAdminForMember(passcode: String, memberName: String, isAdmin: Boolean): Boolean {
        val code = passcode.trim().uppercase()
        val name = sanitizeInput(memberName, MAX_NAME_LENGTH)
        if (!isCloudReady || code.isBlank() || name.isBlank()) return false
        val reply = ServerApi.call(
            "POST", roomPath(code) + "/admins",
            JSONObject().put("memberName", name).put("isAdmin", isAdmin)
        ) ?: return false
        return reply.ok && reply.obj()?.optBoolean("ok") == true
    }

    private fun slotJson(docId: String, p: ParticipantEntity, pending: Boolean): JSONObject = JSONObject()
        .put("docId", docId)
        .put("name", sanitizeInput(p.name, MAX_NAME_LENGTH).ifBlank { "Member" })
        .put("allocatedCount", p.allocatedCount.coerceIn(1, 100000))
        .put("completedCount", p.completedCount.coerceIn(0, 100000))
        .put("displayOrder", p.displayOrder.coerceIn(1, 200))
        .put("specificParaNumber", p.specificParaNumber ?: JSONObject.NULL)
        .put("isGuestEntry", p.isGuestEntry)
        .put("isCompleted", p.isCompleted)
        .put("completedMonthsCsv", sanitizeInput(p.completedCycleMonthsCsv, 400))
        .put("isAdmin", p.isAdmin)
        .put("pending", pending)

    /**
     * Pushes local room state to the server, which applies only what the caller's role allows:
     * - host/admin (or a brand-new room): room settings + every slot, including admin badges
     * - member: only their own slots with unsynced local changes; the one extra thing a member may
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
        val room = JSONObject()
            .put("name", sanitizeInput(distribution.name, MAX_ROOM_TITLE_LENGTH).ifBlank { "Online Room" })
            .put("type", distribution.type.name)
            .put("totalTarget", distribution.totalTarget.coerceIn(1, 100000))
            .put("roundNumber", distribution.roundNumber.coerceAtLeast(1))
            .put("startYear", distribution.startYear)
            .put("startMonth", distribution.startMonth)
            .put("isClosedForever", distribution.isClosedForever)
            .put("closedSummaryText", sanitizeInput(distribution.closedSummaryText ?: "", 120))
        val slots = JSONArray()
        participants.take(100).forEach { slots.put(slotJson(participantDocId(distribution.type, it), it, it.hasPendingSync)) }
        val reply = ServerApi.call("POST", roomPath(passcode) + "/sync", JSONObject().put("room", room).put("slots", slots))
        return reply?.ok == true
    }

    /** Writes one slot (joining, or ticking progress). Slots owned by someone else are refused by the server. */
    suspend fun upsertSingleParticipantInFirestore(
        distribution: DistributionEntity,
        participant: ParticipantEntity
    ): Boolean {
        val passcode = distribution.roomPasscode?.trim()?.uppercase()
        if (!isCloudReady || !distribution.isOnline || passcode.isNullOrBlank()) return false
        val docId = participantDocId(distribution.type, participant)
        if (!allowThrottledWrite("slot:$passcode:$docId")) return false
        val reply = ServerApi.call("PUT", roomPath(passcode) + "/slots/" + docId, slotJson(docId, participant, true))
        return reply?.ok == true
    }

    /** Host/admin nudge: the member's phone gets a notification. One nudge per slot per hour. Returns how many. */
    suspend fun nudgeRoomSlots(passcode: String, slotDocIds: List<String>, fromName: String): Int {
        val code = passcode.trim().uppercase()
        if (!isCloudReady || code.isBlank() || slotDocIds.isEmpty()) return 0
        val reply = ServerApi.call(
            "POST", roomPath(code) + "/nudge",
            JSONObject()
                .put("slotIds", JSONArray(slotDocIds.distinct()))
                .put("fromName", sanitizeInput(fromName, 60).ifBlank { "Your room admin" })
        ) ?: return 0
        return if (reply.ok) reply.obj()?.optInt("nudged", 0) ?: 0 else 0
    }

    /** Deletes a single removed slot so removed claims don't stay in the cloud. */
    suspend fun deleteParticipantSlotFromFirestore(
        distribution: DistributionEntity,
        participant: ParticipantEntity
    ) {
        val passcode = distribution.roomPasscode?.trim()?.uppercase()
        if (!isCloudReady || !distribution.isOnline || passcode.isNullOrBlank()) return
        ServerApi.call("DELETE", roomPath(passcode) + "/slots/" + participantDocId(distribution.type, participant))
    }

    /** Clears every slot (an Amal room reopened from scratch). Host/admin, or anyone once the room is closed. */
    suspend fun clearAllParticipantSlotsInFirestore(passcode: String) {
        val code = passcode.trim().uppercase()
        if (!isCloudReady || code.isBlank()) return
        ServerApi.call("DELETE", roomPath(code) + "/slots")
    }

    /**
     * Claims a Para in a One-Time Online Khatm. The server makes this atomic.
     * False only when someone else already has it; true otherwise (offline is handled by the caller's queue).
     */
    suspend fun claimOneTimeParaTransactionInFirestore(
        passcode: String,
        paraNumber: Int,
        memberName: String,
        isGuest: Boolean
    ): Boolean {
        val code = passcode.trim().uppercase()
        val cleanName = sanitizeInput(memberName, MAX_NAME_LENGTH)
        if (!isCloudReady || code.isBlank() || cleanName.isBlank() || paraNumber !in 1..30) return true
        val reply = ServerApi.call(
            "POST", roomPath(code) + "/claim",
            JSONObject().put("para", paraNumber).put("name", cleanName).put("isGuest", isGuest)
        ) ?: return true
        return reply.status != 409
    }

    /** What a cheap look at a room found: whether anything changed, and when it last changed. */
    data class RoomPeek(val changed: Boolean, val roomUpdatedAt: Long)

    /** A cheap check for whether anything in a room changed after [since]. Null if it couldn't look. */
    suspend fun peekRoomChanges(passcode: String, since: Long): RoomPeek? {
        val code = passcode.trim().uppercase()
        if (!isCloudReady || code.isBlank()) return null
        val o = ServerApi.call("GET", roomPath(code) + "/peek?since=$since")?.takeIf { it.ok }?.obj() ?: return null
        if (!o.optBoolean("exists")) return RoomPeek(true, 0L)
        val changedAt = o.optLong("changedAt", 0L)
        return RoomPeek(changedAt > since, changedAt)
    }

    suspend fun fetchOnlineRoomByPasscode(passcode: String): FirestoreRoomSnapshot? {
        val code = passcode.trim().uppercase()
        if (!isCloudReady || code.isBlank()) return null
        val o = ServerApi.call("GET", roomPath(code))?.takeIf { it.ok }?.obj() ?: return null
        return roomSnapshotFrom(code, o)
    }

    private fun slotDtoFrom(o: JSONObject): FirestoreRoomParticipantDto? {
        val cleanName = sanitizeInput(o.optString("name", ""), MAX_NAME_LENGTH)
        if (cleanName.isBlank()) return null
        return FirestoreRoomParticipantDto(
            docId = o.optString("docId", ""),
            ownerTokenHash = o.optString("ownerTokenHash", ""),
            name = cleanName,
            allocatedCount = o.optInt("allocatedCount", 1).coerceIn(1, 100000),
            completedCount = o.optInt("completedCount", 0).coerceIn(0, 100000),
            displayOrder = o.optInt("displayOrder", 1).coerceIn(1, 200),
            specificParaNumber = if (o.isNull("specificParaNumber")) null else o.optInt("specificParaNumber"),
            isGuestEntry = o.optBoolean("isGuestEntry"),
            isCompleted = o.optBoolean("isCompleted"),
            completedMonthsCsv = sanitizeInput(o.optString("completedMonthsCsv", ""), 400),
            isAdmin = o.optBoolean("isAdmin"),
            updatedAt = o.optLong("updatedAt", 0L),
            lastNudgedAt = o.optLong("lastNudgedAt", 0L),
            lastNudgedBy = sanitizeInput(o.optString("lastNudgedBy", ""), 60)
        )
    }

    private fun roomSnapshotFrom(passcode: String, o: JSONObject): FirestoreRoomSnapshot {
        val distType = runCatching { DistributionType.valueOf(o.optString("type")) }.getOrDefault(DistributionType.ONE_TIME_KHATM)
        val parts = o.optJSONArray("participants") ?: JSONArray()
        return FirestoreRoomSnapshot(
            passcode = passcode,
            name = sanitizeInput(o.optString("name", "Online Room"), MAX_ROOM_TITLE_LENGTH),
            type = distType,
            totalTarget = o.optInt("totalTarget", 30).coerceIn(1, 100000),
            roundNumber = o.optInt("roundNumber", 1).coerceAtLeast(1),
            startYear = o.optInt("startYear", 2026),
            startMonth = o.optInt("startMonth", 1),
            isClosedForever = o.optBoolean("isClosedForever"),
            closedSummaryText = if (o.isNull("closedSummaryText")) null else o.optString("closedSummaryText").takeIf { it.isNotBlank() },
            participants = (0 until parts.length()).mapNotNull { parts.optJSONObject(it)?.let(::slotDtoFrom) },
            myOwnerHash = if (o.isNull("myOwnerHash")) null else o.optString("myOwnerHash").takeIf { it.isNotBlank() },
            callerIsHost = o.optBoolean("callerIsHost"),
            callerIsAdmin = o.optBoolean("callerIsAdmin")
        )
    }

    /** Live updates to an online room while it's on screen: emits whenever the room or any slot changes. */
    fun observeOnlineRoom(passcode: String): Flow<FirestoreRoomSnapshot> {
        val code = passcode.trim().uppercase()
        return ServerApi.live(roomPath(code) + "/live").mapNotNull { runCatching { roomSnapshotFrom(code, it) }.getOrNull() }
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

    private suspend fun <T> Task<T>.awaitResult(): T = kotlinx.coroutines.withTimeout(8_000L) {
        val directExecutor = java.util.concurrent.Executor { it.run() }
        suspendCancellableCoroutine { cont ->
            addOnSuccessListener(directExecutor) { result -> if (cont.isActive) cont.resume(result) }
            addOnFailureListener(directExecutor) { exc -> if (cont.isActive) cont.resumeWithException(exc) }
            addOnCanceledListener(directExecutor) { if (cont.isActive) cont.cancel() }
        }
    }
}
