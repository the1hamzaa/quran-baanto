package com.example.data.firebase

import com.google.android.gms.tasks.Task
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class CircleMemberDto(
    val docId: String,
    val name: String,
    val currentStreakDays: Int,
    val pagesReadToday: Int,
    val hasCompletedToday: Boolean,
    val lastCompletedDate: String,
    val isHost: Boolean,
    val lastNudgedAt: Long,
    val lastNudgedBy: String,
    /** True when this entry belongs to the signed-in user. */
    val isMe: Boolean
)

data class CircleSnapshot(
    val code: String,
    val name: String,
    val colorIndex: Int,
    /** Pages a day each member reads to count as done (set by the host; 1 for older circles). */
    val dailyPages: Int,
    val collectiveStreakDays: Int,
    val lastEvaluatedDate: String,
    val members: List<CircleMemberDto>,
    val callerIsHost: Boolean
)

/**
 * Cloud sync for Streak Circles.
 *
 *   circles/{sha256("qb_circle_v1:" + CODE)}                       circle info (host-owned)
 *   circles/{id}/members/{ownerHash}                               one entry per person
 *
 * A member's document id IS their per-circle owner hash (see FirebaseCoreManager.ownerHashForRoom),
 * so firestore.rules can check that people only ever write their own entry.
 */
object CircleCloudSync {

    private const val COLLECTION_CIRCLES = "circles"
    private const val SUBCOLLECTION_MEMBERS = "members"
    private const val CODE_PREFIX = "QBC-"
    const val MIN_DAILY_PAGES = 1
    const val MAX_DAILY_PAGES = 604
    private const val CODE_CHARS = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ"
    private val secureRandom = SecureRandom()

    /** New circle codes: QBC- + 8 random characters (about 1 trillion combinations). */
    fun generateCode(): String =
        CODE_PREFIX + (1..8).map { CODE_CHARS[secureRandom.nextInt(CODE_CHARS.length)] }.joinToString("")

    /** Only codes in the secure format are ever published; older guessable codes stay local. */
    fun isSecureCode(code: String): Boolean =
        Regex("^QBC-[$CODE_CHARS]{8}$").matches(code.trim().uppercase())

    fun circleDocId(code: String): String = sha256Hex("qb_circle_v1:${code.trim().uppercase()}")

    private fun myHash(circleId: String): String? =
        FirebaseCoreManager.currentUid()?.let { FirebaseCoreManager.ownerHashForRoom(it, circleId) }

    /** Creates the circle in the cloud with the caller as host, if it doesn't exist yet. */
    suspend fun publishCircleIfMissing(code: String, name: String, colorIndex: Int, dailyPages: Int = 1): Boolean {
        if (!isSecureCode(code)) return false
        val db = FirebaseCoreManager.firestoreOrNull() ?: return false
        return try {
            FirebaseCoreManager.ensureSignedIn() ?: return false
            val id = circleDocId(code)
            val mine = myHash(id) ?: return false
            val ref = db.collection(COLLECTION_CIRCLES).document(id)
            if (ref.get().await().exists()) return true
            ref.set(
                mapOf(
                    "name" to FirebaseCoreManager.sanitizeInput(name, 60).ifBlank { "Reading Circle" },
                    "colorIndex" to colorIndex.coerceIn(0, 9),
                    "dailyPages" to dailyPages.coerceIn(MIN_DAILY_PAGES, MAX_DAILY_PAGES),
                    "hostUidHash" to mine,
                    "collectiveStreakDays" to 0,
                    "lastEvaluatedDate" to "",
                    "updatedAt" to System.currentTimeMillis()
                )
            ).await()
            true
        } catch (_: Exception) {
            false
        }
    }

    /** Writes the caller's own member entry (name, today's pages, streak). */
    suspend fun upsertMyMember(
        code: String,
        name: String,
        currentStreakDays: Int,
        pagesReadToday: Int,
        hasCompletedToday: Boolean,
        lastCompletedDate: String,
        isHost: Boolean
    ): Boolean {
        if (!isSecureCode(code)) return false
        val db = FirebaseCoreManager.firestoreOrNull() ?: return false
        return try {
            FirebaseCoreManager.ensureSignedIn() ?: return false
            val id = circleDocId(code)
            val mine = myHash(id) ?: return false
            db.collection(COLLECTION_CIRCLES).document(id)
                .collection(SUBCOLLECTION_MEMBERS).document(mine)
                .set(
                    mapOf(
                        "name" to FirebaseCoreManager.sanitizeInput(name, 60).ifBlank { "Member" },
                        "currentStreakDays" to currentStreakDays.coerceIn(0, 100000),
                        "pagesReadToday" to pagesReadToday.coerceIn(0, 100000),
                        "hasCompletedToday" to hasCompletedToday,
                        "lastCompletedDate" to lastCompletedDate.take(10),
                        "isHost" to isHost,
                        "updatedAt" to System.currentTimeMillis()
                    ),
                    SetOptions.merge()
                ).await()
            true
        } catch (_: Exception) {
            false
        }
    }

    /** Adds one day to the circle's collective streak, at most once per calendar day. */
    suspend fun bumpCollectiveStreak(code: String, todayKey: String): Boolean {
        if (!isSecureCode(code)) return false
        val db = FirebaseCoreManager.firestoreOrNull() ?: return false
        return try {
            FirebaseCoreManager.ensureSignedIn() ?: return false
            val ref = db.collection(COLLECTION_CIRCLES).document(circleDocId(code))
            db.runTransaction { tx ->
                val snap = tx.get(ref)
                if (snap.exists() && snap.getString("lastEvaluatedDate") != todayKey) {
                    // Kept up yesterday: one more day. A gap: the streak starts again at 1.
                    val yesterday = runCatching { java.time.LocalDate.parse(todayKey).minusDays(1).toString() }.getOrNull()
                    val kept = snap.getString("lastEvaluatedDate") == yesterday
                    tx.update(
                        ref,
                        mapOf(
                            "collectiveStreakDays" to (if (kept) (snap.getLong("collectiveStreakDays") ?: 0L) + 1L else 1L).coerceAtMost(100000L),
                            "lastEvaluatedDate" to todayKey,
                            "updatedAt" to System.currentTimeMillis()
                        )
                    )
                }
                null
            }.await()
            true
        } catch (_: Exception) {
            false
        }
    }

    /** Host changes the circle's daily page goal. */
    suspend fun updateDailyPages(code: String, dailyPages: Int): Boolean {
        if (!isSecureCode(code)) return false
        val db = FirebaseCoreManager.firestoreOrNull() ?: return false
        return try {
            FirebaseCoreManager.ensureSignedIn() ?: return false
            db.collection(COLLECTION_CIRCLES).document(circleDocId(code))
                .update(
                    mapOf(
                        "dailyPages" to dailyPages.coerceIn(MIN_DAILY_PAGES, MAX_DAILY_PAGES),
                        "updatedAt" to System.currentTimeMillis()
                    )
                ).await()
            true
        } catch (_: Exception) {
            false
        }
    }

    /** Sends a nudge. The server allows one nudge per member per hour. */
    suspend fun nudge(code: String, memberDocId: String, fromName: String): Boolean {
        if (!isSecureCode(code) || memberDocId.length != 64) return false
        val db = FirebaseCoreManager.firestoreOrNull() ?: return false
        return try {
            FirebaseCoreManager.ensureSignedIn() ?: return false
            db.collection(COLLECTION_CIRCLES).document(circleDocId(code))
                .collection(SUBCOLLECTION_MEMBERS).document(memberDocId)
                .update(
                    mapOf(
                        "lastNudgedAt" to System.currentTimeMillis(),
                        "lastNudgedBy" to FirebaseCoreManager.sanitizeInput(fromName, 60).ifBlank { "A friend" }
                    )
                ).await()
            true
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Host: deletes the circle and every member entry, for everyone.
     * Member: removes only their own entry (leaves the circle).
     * Returns true when nothing of the caller's is left in the cloud.
     */
    suspend fun deleteOrLeave(code: String): Boolean {
        if (!isSecureCode(code)) return true
        val db = FirebaseCoreManager.firestoreOrNull() ?: return false
        return try {
            FirebaseCoreManager.ensureSignedIn() ?: return false
            val id = circleDocId(code)
            val mine = myHash(id) ?: return false
            val ref = db.collection(COLLECTION_CIRCLES).document(id)
            val snap = ref.get().await()
            if (!snap.exists()) return true
            if (snap.getString("hostUidHash") == mine) {
                val members = ref.collection(SUBCOLLECTION_MEMBERS).get().await()
                members.documents.chunked(400).forEach { chunk ->
                    val batch = db.batch()
                    chunk.forEach { batch.delete(it.reference) }
                    batch.commit().await()
                }
                ref.delete().await()
            } else {
                ref.collection(SUBCOLLECTION_MEMBERS).document(mine).delete().await()
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    suspend fun fetch(code: String): CircleSnapshot? {
        if (!isSecureCode(code)) return null
        val db = FirebaseCoreManager.firestoreOrNull() ?: return null
        return try {
            FirebaseCoreManager.ensureSignedIn() ?: return null
            val id = circleDocId(code)
            val ref = db.collection(COLLECTION_CIRCLES).document(id)
            val snap = ref.get().await()
            if (!snap.exists()) return null
            val members = ref.collection(SUBCOLLECTION_MEMBERS).get().await().documents
            toSnapshot(code, id, snap, members)
        } catch (_: Exception) {
            null
        }
    }

    /** Live updates: emits whenever the circle or any member entry changes. */
    fun observe(code: String): Flow<CircleSnapshot> = callbackFlow {
        val db = FirebaseCoreManager.firestoreOrNull()
        if (db == null || !isSecureCode(code)) {
            close()
            return@callbackFlow
        }
        val id = circleDocId(code)
        val ref = db.collection(COLLECTION_CIRCLES).document(id)
        var latestCircle: DocumentSnapshot? = null
        var latestMembers: List<DocumentSnapshot>? = null
        fun emitIfReady() {
            val c = latestCircle ?: return
            val m = latestMembers ?: return
            trySend(toSnapshot(code, id, c, m))
        }
        val circleReg = ref.addSnapshotListener { snap, err ->
            if (err != null || snap == null || !snap.exists()) return@addSnapshotListener
            latestCircle = snap
            emitIfReady()
        }
        val membersReg = ref.collection(SUBCOLLECTION_MEMBERS).addSnapshotListener { snap, err ->
            if (err != null || snap == null) return@addSnapshotListener
            latestMembers = snap.documents
            emitIfReady()
        }
        awaitClose {
            circleReg.remove()
            membersReg.remove()
        }
    }

    private fun toSnapshot(
        code: String,
        circleId: String,
        circle: DocumentSnapshot,
        memberDocs: List<DocumentSnapshot>
    ): CircleSnapshot {
        // Computed per emission: anonymous sign-in may finish after the listener started.
        val mine = myHash(circleId)
        val members = memberDocs.mapNotNull { d ->
            val name = FirebaseCoreManager.sanitizeInput(d.getString("name") ?: return@mapNotNull null, 60)
            if (name.isBlank()) return@mapNotNull null
            CircleMemberDto(
                docId = d.id,
                name = name,
                currentStreakDays = (d.getLong("currentStreakDays") ?: 0L).toInt().coerceIn(0, 100000),
                pagesReadToday = (d.getLong("pagesReadToday") ?: 0L).toInt().coerceIn(0, 100000),
                hasCompletedToday = d.getBoolean("hasCompletedToday") ?: false,
                lastCompletedDate = d.getString("lastCompletedDate") ?: "",
                isHost = d.getBoolean("isHost") ?: false,
                lastNudgedAt = d.getLong("lastNudgedAt") ?: 0L,
                lastNudgedBy = FirebaseCoreManager.sanitizeInput(d.getString("lastNudgedBy") ?: "", 60),
                isMe = mine != null && d.id == mine
            )
        }
        return CircleSnapshot(
            code = code.trim().uppercase(),
            name = FirebaseCoreManager.sanitizeInput(circle.getString("name") ?: "Reading Circle", 60),
            colorIndex = (circle.getLong("colorIndex") ?: 0L).toInt().coerceIn(0, 9),
            dailyPages = (circle.getLong("dailyPages") ?: 1L).toInt().coerceIn(MIN_DAILY_PAGES, MAX_DAILY_PAGES),
            collectiveStreakDays = (circle.getLong("collectiveStreakDays") ?: 0L).toInt().coerceAtLeast(0),
            lastEvaluatedDate = circle.getString("lastEvaluatedDate") ?: "",
            members = members,
            callerIsHost = mine != null && circle.getString("hostUidHash") == mine
        )
    }

    private fun sha256Hex(input: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(input.toByteArray(StandardCharsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

    private suspend fun <T> Task<T>.await(): T = kotlinx.coroutines.withTimeout(8_000L) {
        val direct = java.util.concurrent.Executor { it.run() }
        suspendCancellableCoroutine { cont ->
            addOnSuccessListener(direct) { if (cont.isActive) cont.resume(it) }
            addOnFailureListener(direct) { if (cont.isActive) cont.resumeWithException(it) }
            addOnCanceledListener(direct) { if (cont.isActive) cont.cancel() }
        }
    }
}
