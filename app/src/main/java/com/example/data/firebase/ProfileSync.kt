package com.example.data.firebase

import android.content.Context
import com.example.data.db.AppDatabase
import com.example.data.db.DistributionType
import com.example.data.preferences.UserPreferencesDataStore
import com.example.domain.Ownership
import com.example.ui.distribution.RoomCompletion
import com.example.ui.streak.Tiles
import com.google.android.gms.tasks.Task
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.suspendCancellableCoroutine
import java.time.LocalDate
import java.time.Instant
import java.time.ZoneId
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** What a profile shows (4.2). The same card for you and for others. */
data class ProfileCard(
    val name: String,
    val currentStreakDays: Int,
    val longestStreakDays: Int,
    val pagesThisYear: Int,
    val khatms: Int,
    val tiles: Int,
    /** "2026-11": when they started with the app. */
    val since: String
)

/**
 * Profile cards live inside each room and circle you're in:
 *   rooms/{roomId}/profiles/{your owner hash there}
 *   circles/{circleId}/profiles/{your owner hash there}
 * So only people with that code can see them, and nobody can link you across rooms.
 */
object ProfileSync {

    /** Your own card, from this phone. */
    suspend fun mine(context: Context): ProfileCard {
        val db = AppDatabase.getDatabase(context)
        val streak = db.streakDao().getStreakDirect()
        val logs = db.streakDao().getAllLogsDirect()
        val year = LocalDate.now().year
        val pages = logs.filter { it.dateKey.startsWith("$year-") }.sumOf { it.pagesReadCount }
        val name = UserPreferencesDataStore.getInstance(context).userSettingsFlow.first().userProfileName.ifBlank { "You" }
        val dao = db.distributionDao()
        val khatms = dao.getAllDistributions().first().count { d ->
            d.type != DistributionType.KHATM && run {
                val parts = dao.getParticipantsForDistributionList(d.id)
                RoomCompletion.isComplete(d, parts) && parts.any { Ownership.isSelf(it, d, name) }
            }
        }
        val installed = try {
            context.packageManager.getPackageInfo(context.packageName, 0).firstInstallTime
        } catch (_: Exception) { System.currentTimeMillis() }
        val firstLog = logs.mapNotNull { runCatching { LocalDate.parse(it.dateKey) }.getOrNull() }.minOrNull()
        val installDay = Instant.ofEpochMilli(installed).atZone(ZoneId.systemDefault()).toLocalDate().takeIf { it.year >= 2024 }
        val start = listOfNotNull(firstLog, installDay).minOrNull() ?: LocalDate.now()
        val current = streak?.currentStreakDays ?: 0
        val longest = maxOf(streak?.longestStreakDays ?: 0, current)
        return ProfileCard(name, current, longest, pages, khatms, Tiles.earned(longest), "%04d-%02d".format(start.year, start.monthValue))
    }

    private fun data(c: ProfileCard) = mapOf(
        "name" to FirebaseCoreManager.sanitizeInput(c.name, 60).ifBlank { "Someone" },
        "currentStreakDays" to c.currentStreakDays.coerceIn(0, 100000),
        "longestStreakDays" to c.longestStreakDays.coerceIn(0, 100000),
        "pagesThisYear" to c.pagesThisYear.coerceIn(0, 1000000),
        "khatms" to c.khatms.coerceIn(0, 100000),
        "tiles" to c.tiles.coerceIn(0, 10),
        "since" to c.since.take(7),
        "updatedAt" to System.currentTimeMillis()
    )

    /** Puts your card in every online room and circle you're in, at most about once an hour unless it changed. */
    suspend fun publish(context: Context, force: Boolean = false) {
        val fs = FirebaseCoreManager.firestoreOrNull() ?: return
        val user = FirebaseCoreManager.ensureSignedIn() ?: return
        val card = mine(context)
        val prefs = context.getSharedPreferences("profile_sync", Context.MODE_PRIVATE)
        val sig = card.toString()
        if (!force && prefs.getString("sig", null) == sig && System.currentTimeMillis() - prefs.getLong("at", 0) < 3_600_000L) return
        val db = AppDatabase.getDatabase(context)
        val body = data(card)
        var ok = true
        db.distributionDao().getAllDistributions().first().filter { it.isOnline && !it.roomPasscode.isNullOrBlank() }.forEach { d ->
            val roomId = FirebaseCoreManager.roomCapabilityDocId(d.roomPasscode!!)
            val id = FirebaseCoreManager.ownerHashForRoom(user.uid, roomId)
            ok = ok and runCatching { fs.collection("rooms").document(roomId).collection("profiles").document(id).set(body, SetOptions.merge()).await() }.isSuccess
        }
        db.streakDao().getAllCirclesOnce().filter { it.isOnline && CircleCloudSync.isSecureCode(it.roomPasscode) }.forEach { c ->
            val circleId = CircleCloudSync.circleDocId(c.roomPasscode)
            val id = FirebaseCoreManager.ownerHashForRoom(user.uid, circleId)
            ok = ok and runCatching { fs.collection("circles").document(circleId).collection("profiles").document(id).set(body, SetOptions.merge()).await() }.isSuccess
        }
        if (ok) prefs.edit().putString("sig", sig).putLong("at", System.currentTimeMillis()).apply()
    }

    /** Someone else's card in a room (by room code) or circle (by circle code), or null if they haven't shared one. */
    suspend fun fetch(isCircle: Boolean, code: String, ownerHash: String): ProfileCard? {
        val fs = FirebaseCoreManager.firestoreOrNull() ?: return null
        FirebaseCoreManager.ensureSignedIn() ?: return null
        val spaceId = if (isCircle) CircleCloudSync.circleDocId(code) else FirebaseCoreManager.roomCapabilityDocId(code)
        return runCatching {
            val snap = fs.collection(if (isCircle) "circles" else "rooms").document(spaceId).collection("profiles").document(ownerHash).get().await()
            if (!snap.exists()) null else ProfileCard(
                name = snap.getString("name") ?: "Someone",
                currentStreakDays = (snap.getLong("currentStreakDays") ?: 0).toInt(),
                longestStreakDays = (snap.getLong("longestStreakDays") ?: 0).toInt(),
                pagesThisYear = (snap.getLong("pagesThisYear") ?: 0).toInt(),
                khatms = (snap.getLong("khatms") ?: 0).toInt(),
                tiles = (snap.getLong("tiles") ?: 0).toInt(),
                since = snap.getString("since") ?: ""
            )
        }.getOrNull()
    }

    private suspend fun <T> Task<T>.await(): T = kotlinx.coroutines.withTimeout(8_000L) {
        val direct = java.util.concurrent.Executor { it.run() }
        suspendCancellableCoroutine { cont ->
            addOnSuccessListener(direct) { if (cont.isActive) cont.resume(it) }
            addOnFailureListener(direct) { if (cont.isActive) cont.resumeWithException(it) }
            addOnCanceledListener(direct) { if (cont.isActive) cont.cancel() }
        }
    }
}
