package com.example.util

import android.content.Context
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Tells people when a newer version is out, since the app isn't installed from a store.
 *
 * Reads app-version.json from the GitHub repo (no server of our own needed):
 * - latestVersionCode: newer than this install -> a "new version" prompt they can put off.
 * - minSupportedVersionCode: this install is older -> a screen that asks them to update
 *   before carrying on (used when an old version would break shared rooms).
 *
 * The answer is cached, so an old version still gets stopped while offline, and the network is
 * asked at most every few hours. If the file can't be read, nothing is shown.
 */
object AppUpdateChecker {

    private const val VERSION_URL =
        "https://raw.githubusercontent.com/the1hamzaa/quran-baanto/main/app-version.json"
    private const val PREFS = "app_update_check"
    private const val KEY_JSON = "last_json"
    private const val KEY_CHECKED_AT = "checked_at"
    private const val KEY_SNOOZED_CODE = "snoozed_version_code"
    private const val CHECK_EVERY_MS = 6L * 60 * 60 * 1000

    data class Info(
        val latestVersionCode: Int,
        val latestVersionName: String,
        val minSupportedVersionCode: Int,
        val downloadUrl: String,
        val apkUrl: String,
        val whatsNew: String
    )

    sealed interface Status {
        data object UpToDate : Status
        data class Available(val info: Info) : Status
        data class Required(val info: Info) : Status
    }

    /** Pure decision, so it can be tested without a network. */
    fun decide(info: Info?, installedCode: Int, snoozedCode: Int): Status = when {
        info == null -> Status.UpToDate
        installedCode < info.minSupportedVersionCode -> Status.Required(info)
        installedCode < info.latestVersionCode && info.latestVersionCode > snoozedCode -> Status.Available(info)
        else -> Status.UpToDate
    }

    fun parse(json: String): Info? = try {
        val o = JSONObject(json)
        Info(
            latestVersionCode = o.getInt("latestVersionCode"),
            latestVersionName = o.optString("latestVersionName", ""),
            minSupportedVersionCode = o.optInt("minSupportedVersionCode", 0),
            downloadUrl = o.optString("downloadUrl", "https://quran-baanto.netlify.app/download/")
                .takeIf { it.startsWith("https://") } ?: "https://quran-baanto.netlify.app/download/",
            apkUrl = o.optString("apkUrl", "").takeIf { it.startsWith("https://") } ?: "",
            whatsNew = o.optString("whatsNew", "").take(300)
        )
    } catch (e: Exception) {
        null
    }

    suspend fun check(context: Context, force: Boolean = false): Status {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        val cached = prefs.getString(KEY_JSON, null)
        val fresh = if (force || cached == null || now - prefs.getLong(KEY_CHECKED_AT, 0) > CHECK_EVERY_MS) {
            fetch()?.also { prefs.edit().putString(KEY_JSON, it).putLong(KEY_CHECKED_AT, now).apply() }
        } else null
        val info = parse(fresh ?: cached ?: return Status.UpToDate)
        return decide(info, BuildConfig.VERSION_CODE, prefs.getInt(KEY_SNOOZED_CODE, 0))
    }

    /** "Later": don't ask again about this version (a later one will ask again). */
    fun snooze(context: Context, versionCode: Int) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putInt(KEY_SNOOZED_CODE, versionCode).apply()
    }

    private suspend fun fetch(): String? = withContext(Dispatchers.IO) {
        var conn: HttpURLConnection? = null
        try {
            conn = (URL(VERSION_URL).openConnection() as HttpURLConnection).apply {
                connectTimeout = 6000
                readTimeout = 6000
                useCaches = false
            }
            if (conn.responseCode != 200) return@withContext null
            conn.inputStream.bufferedReader().use { it.readText().take(4000) }
        } catch (e: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }
}
