package com.example.data.firebase

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.mapNotNull
import org.json.JSONArray
import org.json.JSONObject
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom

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
 * Cloud sync for Streak Circles, on the Quran Baanto server (docs/server-spec.md, "Circles").
 * A circle is found by sha256("qb_circle_v1:" + CODE); each member's id is their per-circle owner
 * hash, worked out by the server, so people can only ever write their own entry.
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

    private fun path(code: String) = "/circles/" + circleDocId(code)

    private fun ready() = FirebaseCoreManager.isCloudReady

    /** Creates the circle in the cloud with the caller as host, if it doesn't exist yet. */
    suspend fun publishCircleIfMissing(code: String, name: String, colorIndex: Int, dailyPages: Int = 1): Boolean {
        if (!isSecureCode(code) || !ready()) return false
        val reply = ServerApi.call(
            "POST", path(code),
            JSONObject()
                .put("name", FirebaseCoreManager.sanitizeInput(name, 60).ifBlank { "Reading Circle" })
                .put("colorIndex", colorIndex.coerceIn(0, 9))
                .put("dailyPages", dailyPages.coerceIn(MIN_DAILY_PAGES, MAX_DAILY_PAGES))
        )
        return reply?.ok == true
    }

    /** Writes the caller's own member entry (name, today's pages, streak). The server decides who is host. */
    suspend fun upsertMyMember(
        code: String,
        name: String,
        currentStreakDays: Int,
        pagesReadToday: Int,
        hasCompletedToday: Boolean,
        lastCompletedDate: String,
        isHost: Boolean
    ): Boolean {
        if (!isSecureCode(code) || !ready()) return false
        val reply = ServerApi.call(
            "PUT", path(code) + "/me",
            JSONObject()
                .put("name", FirebaseCoreManager.sanitizeInput(name, 60).ifBlank { "Member" })
                .put("currentStreakDays", currentStreakDays.coerceIn(0, 100000))
                .put("pagesReadToday", pagesReadToday.coerceIn(0, 100000))
                .put("hasCompletedToday", hasCompletedToday)
                .put("lastCompletedDate", lastCompletedDate.take(10))
                .put("isHost", isHost)
        )
        return reply?.ok == true
    }

    /**
     * Asks the server to add today to the circle's shared streak. It only does so when every member
     * has read today, once per day (a missed day starts it again at 1). The server also does this by
     * itself when the last person finishes, so this is just a safety net.
     */
    suspend fun bumpCollectiveStreak(code: String, todayKey: String): Boolean {
        if (!isSecureCode(code) || !ready()) return false
        return ServerApi.call("POST", path(code) + "/bump", JSONObject().put("today", todayKey))?.ok == true
    }

    /** Host changes the circle's daily page goal. */
    suspend fun updateDailyPages(code: String, dailyPages: Int): Boolean {
        if (!isSecureCode(code) || !ready()) return false
        val reply = ServerApi.call(
            "PATCH", path(code),
            JSONObject().put("dailyPages", dailyPages.coerceIn(MIN_DAILY_PAGES, MAX_DAILY_PAGES))
        )
        return reply?.ok == true
    }

    /** Sends a nudge. The server allows one nudge per member per hour. */
    suspend fun nudge(code: String, memberDocId: String, fromName: String): Boolean {
        if (!isSecureCode(code) || memberDocId.length != 64 || !ready()) return false
        val reply = ServerApi.call(
            "POST", path(code) + "/nudge",
            JSONObject()
                .put("memberId", memberDocId)
                .put("fromName", FirebaseCoreManager.sanitizeInput(fromName, 60).ifBlank { "A friend" })
        ) ?: return false
        return reply.ok && reply.obj()?.optBoolean("ok") == true
    }

    /**
     * Host: deletes the circle for everyone. Member: removes only their own entry (leaves).
     * Returns true when nothing of the caller's is left in the cloud.
     */
    suspend fun deleteOrLeave(code: String): Boolean {
        if (!isSecureCode(code)) return true
        if (!ready()) return false
        val reply = ServerApi.call("DELETE", path(code)) ?: return false
        return reply.ok || reply.status == 404
    }

    suspend fun fetch(code: String): CircleSnapshot? {
        if (!isSecureCode(code) || !ready()) return null
        val o = ServerApi.call("GET", path(code))?.takeIf { it.ok }?.obj() ?: return null
        return toSnapshot(code, o)
    }

    /** Live updates while a circle is on screen: emits whenever the circle or any member changes. */
    fun observe(code: String): Flow<CircleSnapshot> =
        ServerApi.live(path(code) + "/live").mapNotNull { runCatching { toSnapshot(code, it) }.getOrNull() }

    private fun toSnapshot(code: String, o: JSONObject): CircleSnapshot {
        val arr = o.optJSONArray("members") ?: JSONArray()
        val members = (0 until arr.length()).mapNotNull { i ->
            val d = arr.optJSONObject(i) ?: return@mapNotNull null
            val name = FirebaseCoreManager.sanitizeInput(d.optString("name", ""), 60)
            if (name.isBlank()) return@mapNotNull null
            CircleMemberDto(
                docId = d.optString("docId", ""),
                name = name,
                currentStreakDays = d.optInt("currentStreakDays", 0).coerceIn(0, 100000),
                pagesReadToday = d.optInt("pagesReadToday", 0).coerceIn(0, 100000),
                hasCompletedToday = d.optBoolean("hasCompletedToday"),
                lastCompletedDate = d.optString("lastCompletedDate", ""),
                isHost = d.optBoolean("isHost"),
                lastNudgedAt = d.optLong("lastNudgedAt", 0L),
                lastNudgedBy = FirebaseCoreManager.sanitizeInput(d.optString("lastNudgedBy", ""), 60),
                isMe = d.optBoolean("isMe")
            )
        }
        return CircleSnapshot(
            code = code.trim().uppercase(),
            name = FirebaseCoreManager.sanitizeInput(o.optString("name", "Reading Circle"), 60),
            colorIndex = o.optInt("colorIndex", 0).coerceIn(0, 9),
            dailyPages = o.optInt("dailyPages", 1).coerceIn(MIN_DAILY_PAGES, MAX_DAILY_PAGES),
            collectiveStreakDays = o.optInt("collectiveStreakDays", 0).coerceAtLeast(0),
            lastEvaluatedDate = o.optString("lastEvaluatedDate", ""),
            members = members,
            callerIsHost = o.optBoolean("callerIsHost")
        )
    }

    private fun sha256Hex(input: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(input.toByteArray(StandardCharsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
}
