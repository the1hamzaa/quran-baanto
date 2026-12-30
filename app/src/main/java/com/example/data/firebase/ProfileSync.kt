package com.example.data.firebase

import android.content.Context
import com.example.data.db.AppDatabase
import com.example.data.db.DistributionType
import com.example.data.preferences.UserPreferencesDataStore
import com.example.domain.Ownership
import com.example.ui.distribution.RoomCompletion
import com.example.ui.streak.Tiles
import com.google.android.gms.tasks.Task
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import org.json.JSONObject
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
 * Profile cards live inside each room and circle you're in, under your owner hash there,
 * so only people with that code can see them and nobody can link you across rooms.
 * The same call also tells each room and circle which phone to send notifications to.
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

    private fun data(c: ProfileCard) = JSONObject()
        .put("name", FirebaseCoreManager.sanitizeInput(c.name, 60).ifBlank { "Someone" })
        .put("currentStreakDays", c.currentStreakDays.coerceIn(0, 100000))
        .put("longestStreakDays", c.longestStreakDays.coerceIn(0, 100000))
        .put("pagesThisYear", c.pagesThisYear.coerceIn(0, 1000000))
        .put("khatms", c.khatms.coerceIn(0, 100000))
        .put("tiles", c.tiles.coerceIn(0, 10))
        .put("since", c.since.take(7))

    /** This phone's notification address (FCM token), or null if Google Play services aren't there. */
    private suspend fun pushToken(): String? =
        runCatching { FirebaseMessaging.getInstance().token.await() }.getOrNull()?.takeIf { it.length >= 20 }

    /**
     * Puts your card and this phone's notification address in every online room and circle
     * you're in, in one call. At most about once an hour unless something changed.
     */
    suspend fun publish(context: Context, force: Boolean = false) {
        if (!FirebaseCoreManager.isCloudReady) return
        val card = mine(context)
        val token = pushToken()
        val prefs = context.getSharedPreferences("profile_sync", Context.MODE_PRIVATE)
        val db = AppDatabase.getDatabase(context)
        val rooms = db.distributionDao().getAllDistributions().first()
            .filter { it.isOnline && !it.roomPasscode.isNullOrBlank() }
            .map { FirebaseCoreManager.roomCapabilityDocId(it.roomPasscode!!) }
            .distinct()
        val circles = db.streakDao().getAllCirclesOnce()
            .filter { it.isOnline && CircleCloudSync.isSecureCode(it.roomPasscode) }
            .map { CircleCloudSync.circleDocId(it.roomPasscode) }
            .distinct()
        if (rooms.isEmpty() && circles.isEmpty()) return
        val sig = "$card|$token|${rooms.sorted()}|${circles.sorted()}"
        if (!force && prefs.getString("sig", null) == sig && System.currentTimeMillis() - prefs.getLong("at", 0) < 3_600_000L) return
        val body = JSONObject()
            .put("card", data(card))
            .put("rooms", JSONArray(rooms))
            .put("circles", JSONArray(circles))
        if (token != null) body.put("token", token)
        val reply = ServerApi.call("POST", "/me/sync", body)
        if (reply?.ok == true && reply.obj()?.optBoolean("ok") == true) {
            prefs.edit().putString("sig", sig).putLong("at", System.currentTimeMillis()).apply()
        }
    }

    /** Someone else's card in a room (by room code) or circle (by circle code), or null if they haven't shared one. */
    suspend fun fetch(isCircle: Boolean, code: String, ownerHash: String): ProfileCard? {
        if (!FirebaseCoreManager.isCloudReady || !Regex("^[0-9a-f]{64}$").matches(ownerHash)) return null
        val path = if (isCircle) "/circles/" + CircleCloudSync.circleDocId(code) else "/rooms/" + FirebaseCoreManager.roomCapabilityDocId(code)
        val o = ServerApi.call("GET", "$path/profiles/$ownerHash")?.takeIf { it.ok }?.obj() ?: return null
        return ProfileCard(
            name = o.optString("name", "Someone"),
            currentStreakDays = o.optInt("currentStreakDays", 0),
            longestStreakDays = o.optInt("longestStreakDays", 0),
            pagesThisYear = o.optInt("pagesThisYear", 0),
            khatms = o.optInt("khatms", 0),
            tiles = o.optInt("tiles", 0),
            since = o.optString("since", "")
        )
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
