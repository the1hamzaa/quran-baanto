package com.example.data.quran

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap

/**
 * Quran translations (4.2). Translations of the meanings come from QuranEnc.com, which allows
 * republishing them unchanged, with credit, the version number and kept up to date. Nothing is
 * bundled: each language downloads once (114 surah requests) and is then read offline.
 * The text and footnotes are stored exactly as QuranEnc gives them.
 */
data class TranslationLanguage(
    val key: String,
    val language: String,
    val nativeName: String,
    val translator: String,
    val isoCode: String,
    val rtl: Boolean
)

data class AyahTranslation(val text: String, val footnotes: String)

sealed interface TranslationState {
    data object NotDownloaded : TranslationState
    data class Downloading(val progress: Float) : TranslationState
    data class Ready(val version: String, val bytes: Long) : TranslationState
    data class Failed(val message: String) : TranslationState
}

/** Where the text comes from. Swapped for a fake in tests. */
interface TranslationSource {
    /** One surah's ayahs, in order, as (translation, footnotes). */
    suspend fun sura(key: String, sura: Int): List<AyahTranslation>
    /** The current version QuranEnc publishes for [key], or null if it can't be reached. */
    suspend fun latestVersion(key: String, isoCode: String): String?
}

object QuranEncSource : TranslationSource {
    private const val BASE = "https://quranenc.com/api/v1"

    override suspend fun sura(key: String, sura: Int): List<AyahTranslation> = withContext(Dispatchers.IO) {
        val json = JSONObject(get("$BASE/translation/sura/$key/$sura"))
        val result = json.getJSONArray("result")
        List(result.length()) { i ->
            val o = result.getJSONObject(i)
            AyahTranslation(o.optString("translation", ""), o.optString("footnotes", ""))
        }
    }

    override suspend fun latestVersion(key: String, isoCode: String): String? = withContext(Dispatchers.IO) {
        try {
            val list = JSONObject(get("$BASE/translations/list/$isoCode")).getJSONArray("translations")
            (0 until list.length()).map { list.getJSONObject(it) }
                .firstOrNull { it.optString("key") == key }
                ?.optString("version")
                ?.takeIf { it.isNotBlank() }
        } catch (e: Exception) {
            null
        }
    }

    private fun get(url: String): String {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 15_000
        c.readTimeout = 25_000
        c.setRequestProperty("Accept", "application/json")
        try {
            if (c.responseCode !in 200..299) throw IOException("HTTP ${c.responseCode}")
            return c.inputStream.bufferedReader().use { it.readText() }
        } finally {
            c.disconnect()
        }
    }
}

object Translations {

    val ALL: List<TranslationLanguage> = listOf(
        TranslationLanguage("english_saheeh", "English", "English", "Saheeh International", "en", rtl = false),
        TranslationLanguage("urdu_junagarhi", "Urdu", "اردو", "Muhammad Junagarhi", "ur", rtl = true),
        TranslationLanguage("hindi_omari", "Hindi", "हिन्दी", "Azizul Haq Al-Omari", "hi", rtl = false),
        TranslationLanguage("indonesian_affairs", "Indonesian", "Bahasa Indonesia", "Ministry of Religious Affairs", "id", rtl = false),
        TranslationLanguage("persian_ih", "Farsi", "فارسی", "Rowwad Translation Center", "fa", rtl = true)
    )

    fun language(key: String?): TranslationLanguage? = ALL.firstOrNull { it.key == key }

    private const val PREFS = "quran_translation_prefs"
    private const val KEY_ACTIVE = "active_key"
    private const val KEY_SHOW = "show_meaning"
    private const val SURAS = 114

    @Volatile
    var source: TranslationSource = QuranEncSource

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val jobs = ConcurrentHashMap<String, Job>()
    private val cache = ConcurrentHashMap<String, List<List<AyahTranslation>>>()
    @Volatile
    private var initialized = false

    private val _states = MutableStateFlow<Map<String, TranslationState>>(emptyMap())
    val states: StateFlow<Map<String, TranslationState>> = _states.asStateFlow()

    private val _activeKey = MutableStateFlow<String?>(null)
    /** The language shown in the reader. Only ever a downloaded one. */
    val activeKey: StateFlow<String?> = _activeKey.asStateFlow()

    private val _showMeaning = MutableStateFlow(false)
    /** Whether the reader is on "With meaning". */
    val showMeaning: StateFlow<Boolean> = _showMeaning.asStateFlow()

    private val _updates = MutableStateFlow<Map<String, String>>(emptyMap())
    /** Downloaded languages with a newer version on QuranEnc (key to new version). */
    val updates: StateFlow<Map<String, String>> = _updates.asStateFlow()

    private fun dir(context: Context) = File(context.filesDir, "translations").apply { mkdirs() }
    private fun file(context: Context, key: String) = File(dir(context), "$key.json")

    fun init(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            val app = context.applicationContext
            val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            _states.value = ALL.associate { lang -> lang.key to readyStateOf(app, lang.key) }
            val active = prefs.getString(KEY_ACTIVE, null)
            _activeKey.value = active?.takeIf { _states.value[it] is TranslationState.Ready }
            _showMeaning.value = prefs.getBoolean(KEY_SHOW, false) && _activeKey.value != null
            initialized = true
        }
    }

    private fun readyStateOf(context: Context, key: String): TranslationState {
        val f = file(context, key)
        if (!f.exists()) return TranslationState.NotDownloaded
        val version = try {
            // The version sits at the start of the file; no need to parse the whole thing.
            val head = f.bufferedReader().use { r -> CharArray(200).let { buf -> String(buf, 0, r.read(buf).coerceAtLeast(0)) } }
            Regex("\"version\"\\s*:\\s*\"([^\"]*)\"").find(head)?.groupValues?.get(1) ?: ""
        } catch (e: Exception) { "" }
        return TranslationState.Ready(version, f.length())
    }

    fun setShowMeaning(context: Context, show: Boolean) {
        init(context)
        val value = show && _activeKey.value != null
        _showMeaning.value = value
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_SHOW, value).apply()
    }

    fun setActive(context: Context, key: String) {
        init(context)
        if (_states.value[key] !is TranslationState.Ready) return
        _activeKey.value = key
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_ACTIVE, key).apply()
    }

    /**
     * Downloads [key] in the background (or updates it). Progress shows in [states]. When it
     * finishes it becomes the active language if [makeActive], or if none was chosen yet.
     */
    fun download(context: Context, key: String, makeActive: Boolean = true) {
        init(context)
        val app = context.applicationContext
        val lang = language(key) ?: return
        if (jobs[key]?.isActive == true) return
        val previous = _states.value[key]
        setState(key, TranslationState.Downloading(0f))
        jobs[key] = scope.launch {
            try {
                val version = source.latestVersion(key, lang.isoCode) ?: (previous as? TranslationState.Ready)?.version ?: ""
                val suras = ArrayList<List<AyahTranslation>>(SURAS)
                for (n in 1..SURAS) {
                    if (!isActive) return@launch
                    suras.add(retrying { source.sura(key, n) })
                    setState(key, TranslationState.Downloading(n / SURAS.toFloat()))
                }
                save(app, key, version, suras)
                cache[key] = suras
                setState(key, TranslationState.Ready(version, file(app, key).length()))
                _updates.update { it - key }
                if (makeActive || _activeKey.value == null) setActive(app, key)
            } catch (e: Exception) {
                setState(
                    key,
                    if (previous is TranslationState.Ready) previous
                    else TranslationState.Failed("Couldn't download. Check your connection and try again.")
                )
            } finally {
                jobs.remove(key)
            }
        }
    }

    fun cancel(context: Context, key: String) {
        jobs.remove(key)?.cancel()
        setState(key, readyStateOf(context.applicationContext, key))
    }

    fun delete(context: Context, key: String) {
        init(context)
        jobs.remove(key)?.cancel()
        val app = context.applicationContext
        file(app, key).delete()
        cache.remove(key)
        setState(key, TranslationState.NotDownloaded)
        _updates.update { it - key }
        if (_activeKey.value == key) {
            val next = ALL.firstOrNull { _states.value[it.key] is TranslationState.Ready }?.key
            _activeKey.value = next
            app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_ACTIVE, next).apply()
            if (next == null) setShowMeaning(app, false)
        }
    }

    /** Asks QuranEnc whether any downloaded language has a newer version. Quietly does nothing offline. */
    fun checkForUpdates(context: Context) {
        init(context)
        scope.launch {
            for (lang in ALL) {
                val ready = _states.value[lang.key] as? TranslationState.Ready ?: continue
                val latest = source.latestVersion(lang.key, lang.isoCode) ?: continue
                if (latest != ready.version) _updates.update { it + (lang.key to latest) }
            }
        }
    }

    /** Loads [key] into memory (once). Null if it isn't downloaded. */
    suspend fun load(context: Context, key: String): List<List<AyahTranslation>>? {
        cache[key]?.let { return it }
        return withContext(Dispatchers.IO) {
            val f = file(context.applicationContext, key)
            if (!f.exists()) return@withContext null
            try {
                val suras = JSONObject(f.readText()).getJSONArray("suras")
                val parsed = List(suras.length()) { s ->
                    val ayahs = suras.getJSONArray(s)
                    List(ayahs.length()) { a ->
                        val pair = ayahs.getJSONArray(a)
                        AyahTranslation(pair.optString(0, ""), pair.optString(1, ""))
                    }
                }
                cache[key] = parsed
                parsed
            } catch (e: Exception) {
                null
            }
        }
    }

    fun ayah(loaded: List<List<AyahTranslation>>?, sura: Int, ayah: Int): AyahTranslation? =
        loaded?.getOrNull(sura - 1)?.getOrNull(ayah - 1)

    /** Writes a finished download. Version first, so [readyStateOf] can read it cheaply. */
    internal fun save(context: Context, key: String, version: String, suras: List<List<AyahTranslation>>) {
        val root = JSONObject()
        root.put("version", version)
        root.put("source", "QuranEnc.com")
        root.put("key", key)
        val arr = JSONArray()
        for (s in suras) {
            val sa = JSONArray()
            for (a in s) sa.put(JSONArray().put(a.text).put(a.footnotes))
            arr.put(sa)
        }
        root.put("suras", arr)
        val target = file(context, key)
        val tmp = File(target.parentFile, "$key.json.part")
        tmp.writeText(root.toString())
        if (!tmp.renameTo(target)) {
            target.delete()
            tmp.renameTo(target)
        }
    }

    /** Tests: install a translation without the network. */
    internal fun installForTest(context: Context, key: String, version: String, suras: List<List<AyahTranslation>>, show: Boolean = true) {
        init(context)
        val app = context.applicationContext
        save(app, key, version, suras)
        cache[key] = suras
        setState(key, TranslationState.Ready(version, file(app, key).length()))
        setActive(app, key)
        setShowMeaning(app, show)
    }

    /** Tests: forget everything kept in memory so the next [init] reads disk again. */
    internal fun resetForTest() {
        jobs.values.forEach { it.cancel() }
        jobs.clear()
        cache.clear()
        initialized = false
        _states.value = emptyMap()
        _activeKey.value = null
        _showMeaning.value = false
        _updates.value = emptyMap()
        source = QuranEncSource
    }

    private fun setState(key: String, state: TranslationState) {
        _states.update { it + (key to state) }
    }

    private suspend fun <T> retrying(block: suspend () -> T): T {
        var last: Exception? = null
        repeat(3) { attempt ->
            try {
                return block()
            } catch (e: Exception) {
                last = e
                delay(600L * (attempt + 1))
            }
        }
        throw last ?: IOException("download failed")
    }

    fun sizeLabel(bytes: Long): String {
        val mb = bytes / (1024.0 * 1024.0)
        return if (mb >= 1) "%.1f MB".format(mb) else "${(bytes / 1024).coerceAtLeast(1)} KB"
    }
}
