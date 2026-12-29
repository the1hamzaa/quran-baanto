package com.example.data.preferences

import android.content.Context
import android.content.SharedPreferences
import com.example.data.quran.ArabicFontStyle
import com.example.data.quran.LastReadBookmark
import com.example.data.quran.ReadMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

class BookmarkManager(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("quran_baanto_prefs", Context.MODE_PRIVATE)
    private val dataStore = UserPreferencesDataStore.getInstance(context)
    private val scope = CoroutineScope(Dispatchers.IO)

    companion object {
        private const val KEY_ALL_BOOKMARKS = "all_bookmarks_json"
        private const val KEY_LAST_READ = "last_read_position_json"
        private const val KEY_AUTO_BOOKMARK_CLEANUP_DONE = "auto_bookmark_cleanup_v1_done"
        private const val KEY_ARABIC_FONT_STYLE = "arabic_font_style"
        private const val KEY_KEEP_SCREEN_ON = "keep_screen_on"
    }

    @Synchronized
    fun getAllBookmarks(): List<LastReadBookmark> {
        val jsonStr = prefs.getString(KEY_ALL_BOOKMARKS, null)
        if (jsonStr.isNullOrBlank()) {
            return emptyList()
        }

        val list = mutableListOf<LastReadBookmark>()
        try {
            val array = JSONArray(jsonStr)
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                val modeStr = obj.optString("mode", ReadMode.PARA.name)
                val mode = try {
                    ReadMode.valueOf(modeStr)
                } catch (e: Exception) {
                    ReadMode.PARA
                }
                list.add(
                    LastReadBookmark(
                        mode = mode,
                        id = obj.optInt("id", 1),
                        title = obj.optString("title", ""),
                        arabicTitle = obj.optString("arabicTitle", ""),
                        subtitle = obj.optString("subtitle", ""),
                        surahNumber = obj.optInt("surahNumber", 1),
                        ayahNumber = obj.optInt("ayahNumber", 1),
                        ayahText = obj.optString("ayahText", ""),
                        timestamp = obj.optLong("timestamp", System.currentTimeMillis())
                    )
                )
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return list.sortedByDescending { it.timestamp }
    }

    /** True once bookmarks have been saved here (even if the list is now empty): this copy is then the truth. */
    @Synchronized
    fun hasLocalBookmarkList(): Boolean = prefs.contains(KEY_ALL_BOOKMARKS)

    @Synchronized
    fun getLatestBookmark(): LastReadBookmark? {
        return getAllBookmarks().firstOrNull()
    }

    @Synchronized
    fun addOrUpdateBookmark(bookmark: LastReadBookmark) {
        val currentList = getAllBookmarks().toMutableList()
        // Remove existing bookmark matching the exact same ayah if present
        currentList.removeAll {
            if (bookmark.mode == ReadMode.SURAH) {
                it.mode == ReadMode.SURAH && it.id == bookmark.id && it.ayahNumber == bookmark.ayahNumber
            } else {
                it.mode == ReadMode.PARA && it.id == bookmark.id && it.surahNumber == bookmark.surahNumber && it.ayahNumber == bookmark.ayahNumber
            }
        }
        // Insert new bookmark at the beginning (latest)
        currentList.add(0, bookmark)
        saveAllBookmarks(currentList)
        scope.launch {
            dataStore.addOrUpdateBookmark(bookmark)
        }
    }

    @Synchronized
    fun removeBookmark(mode: ReadMode, id: Int, surahNumber: Int, ayahNumber: Int) {
        val currentList = getAllBookmarks().toMutableList()
        currentList.removeAll {
            if (mode == ReadMode.SURAH) {
                it.mode == ReadMode.SURAH && it.id == id && it.ayahNumber == ayahNumber
            } else {
                it.mode == ReadMode.PARA && it.id == id && it.surahNumber == surahNumber && it.ayahNumber == ayahNumber
            }
        }
        saveAllBookmarks(currentList)
        scope.launch {
            dataStore.removeBookmark(mode, id, surahNumber, ayahNumber)
        }
    }

    @Synchronized
    fun clearAllBookmarks() {
        prefs.edit().remove(KEY_ALL_BOOKMARKS).apply()
        clearLegacyLastRead()
        scope.launch {
            dataStore.clearAllBookmarks()
        }
    }

    private fun saveAllBookmarks(list: List<LastReadBookmark>) {
        val array = JSONArray()
        for (bm in list) {
            val obj = JSONObject()
            obj.put("mode", bm.mode.name)
            obj.put("id", bm.id)
            obj.put("title", bm.title)
            obj.put("arabicTitle", bm.arabicTitle)
            obj.put("subtitle", bm.subtitle)
            obj.put("surahNumber", bm.surahNumber)
            obj.put("ayahNumber", bm.ayahNumber)
            obj.put("ayahText", bm.ayahText)
            obj.put("timestamp", bm.timestamp)
            array.put(obj)
        }
        prefs.edit().putString(KEY_ALL_BOOKMARKS, array.toString()).apply()
    }

    // ---- Reading position ("continue reading") ----
    // Kept in its own slot. It is NOT a bookmark: scrolling updates it constantly, while
    // bookmarks change only when the reader taps the bookmark icon.

    @Synchronized
    fun saveLastRead(position: LastReadBookmark) {
        prefs.edit().putString(KEY_LAST_READ, toJson(position).toString()).apply()
        scope.launch { dataStore.saveSessionState(position) }
    }

    @Synchronized
    fun clearLastRead() {
        prefs.edit().remove(KEY_LAST_READ).apply()
    }

    @Synchronized
    fun getLastRead(): LastReadBookmark? {
        val json = prefs.getString(KEY_LAST_READ, null)
        if (!json.isNullOrBlank()) {
            return try { fromJson(JSONObject(json)) } catch (e: Exception) { null }
        }
        // Very old installs kept the position in separate keys.
        val legacy = getLegacyLastRead() ?: return null
        prefs.edit().putString(KEY_LAST_READ, toJson(legacy).toString()).apply()
        clearLegacyLastRead()
        return legacy
    }

    /**
     * Earlier v4 builds saved every ayah scrolled past as a bookmark. Those entries have no
     * ayah text (real bookmarks always store it). Runs once: removes them and keeps the newest
     * one as the reading position. Returns true if anything was removed.
     */
    @Synchronized
    fun cleanUpAutoBookmarksOnce(): Boolean {
        if (prefs.getBoolean(KEY_AUTO_BOOKMARK_CLEANUP_DONE, false)) return false
        val all = getAllBookmarks()
        val (real, auto) = all.partition { it.ayahText.isNotBlank() }
        if (auto.isNotEmpty() && prefs.getString(KEY_LAST_READ, null) == null) {
            prefs.edit().putString(KEY_LAST_READ, toJson(auto.maxBy { it.timestamp }).toString()).apply()
        }
        if (auto.isNotEmpty()) saveAllBookmarks(real)
        prefs.edit().putBoolean(KEY_AUTO_BOOKMARK_CLEANUP_DONE, true).apply()
        scope.launch { dataStore.removeBookmarksWithoutText() }
        return auto.isNotEmpty()
    }

    private fun toJson(bm: LastReadBookmark) = JSONObject().apply {
        put("mode", bm.mode.name); put("id", bm.id); put("title", bm.title)
        put("arabicTitle", bm.arabicTitle); put("subtitle", bm.subtitle)
        put("surahNumber", bm.surahNumber); put("ayahNumber", bm.ayahNumber)
        put("ayahText", bm.ayahText); put("timestamp", bm.timestamp)
    }

    private fun fromJson(obj: JSONObject) = LastReadBookmark(
        mode = try { ReadMode.valueOf(obj.optString("mode", ReadMode.PARA.name)) } catch (e: Exception) { ReadMode.PARA },
        id = obj.optInt("id", 1),
        title = obj.optString("title", ""),
        arabicTitle = obj.optString("arabicTitle", ""),
        subtitle = obj.optString("subtitle", ""),
        surahNumber = obj.optInt("surahNumber", 1),
        ayahNumber = obj.optInt("ayahNumber", 1),
        ayahText = obj.optString("ayahText", ""),
        timestamp = obj.optLong("timestamp", System.currentTimeMillis())
    )

    private fun getLegacyLastRead(): LastReadBookmark? {
        val modeStr = prefs.getString("last_read_mode", null) ?: return null
        val mode = try {
            ReadMode.valueOf(modeStr)
        } catch (e: Exception) {
            ReadMode.PARA
        }
        val id = prefs.getInt("last_read_id", 1)
        val title = prefs.getString("last_read_title", "Para 1") ?: "Para 1"
        val arabicTitle = prefs.getString("last_read_arabic_title", "آلم") ?: "آلم"
        val subtitle = prefs.getString("last_read_subtitle", "") ?: ""
        val surahNumber = prefs.getInt("last_read_surah_num", 1)
        val ayahNumber = prefs.getInt("last_read_ayah_num", 1)
        val ayahText = prefs.getString("last_read_ayah_text", "") ?: ""
        val timestamp = prefs.getLong("last_read_timestamp", System.currentTimeMillis())

        return LastReadBookmark(
            mode = mode,
            id = id,
            title = title,
            arabicTitle = arabicTitle,
            subtitle = subtitle,
            surahNumber = surahNumber,
            ayahNumber = ayahNumber,
            ayahText = ayahText,
            timestamp = timestamp
        )
    }

    private fun clearLegacyLastRead() {
        prefs.edit().apply {
            remove("last_read_mode")
            remove("last_read_id")
            remove("last_read_title")
            remove("last_read_arabic_title")
            remove("last_read_subtitle")
            remove("last_read_surah_num")
            remove("last_read_ayah_num")
            remove("last_read_ayah_text")
            remove("last_read_timestamp")
            apply()
        }
    }

    fun saveFontStyle(style: ArabicFontStyle) {
        prefs.edit().putString("arabic_font_style", style.name).apply()
        scope.launch {
            dataStore.setArabicFontStyle(style)
        }
    }

    fun getFontStyle(): ArabicFontStyle {
        val styleStr = prefs.getString("arabic_font_style", ArabicFontStyle.UTHMANI.name)
        return try {
            ArabicFontStyle.valueOf(styleStr ?: ArabicFontStyle.UTHMANI.name)
        } catch (e: Exception) {
            ArabicFontStyle.UTHMANI
        }
    }

    fun saveKeepScreenOn(enabled: Boolean) {
        prefs.edit().putBoolean("keep_screen_on", enabled).apply()
        scope.launch {
            dataStore.setKeepScreenOn(enabled)
        }
    }

    fun getKeepScreenOn(): Boolean {
        return prefs.getBoolean("keep_screen_on", true)
    }
}
