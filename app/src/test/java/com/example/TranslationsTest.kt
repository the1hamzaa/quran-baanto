package com.example

import android.app.Application
import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.AppDatabase
import com.example.data.quran.AyahTranslation
import com.example.data.quran.ReadMode
import com.example.data.quran.TranslationSource
import com.example.data.quran.TranslationState
import com.example.data.quran.Translations
import com.example.ui.quran.QuranListScreen
import com.example.ui.quran.QuranReaderScreen
import com.example.ui.theme.QuranBaantoTheme
import com.example.ui.viewmodel.QuranViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** 4.2: translations download, load, switch on in the reader; saved ayahs list with Undo. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
class TranslationsTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var app: Application

    /** One short ayah per surah ("s:a"), or the real count for Al-Fatihah and Al-Baqarah. */
    private class FakeSource : TranslationSource {
        var requests = 0
        override suspend fun sura(key: String, sura: Int): List<AyahTranslation> {
            requests++
            val count = when (sura) { 1 -> 7; 2 -> 286; else -> 3 }
            return List(count) { i -> AyahTranslation("$key $sura:${i + 1}", if (i == 0) "a note" else "") }
        }
        override suspend fun latestVersion(key: String, isoCode: String) = "9.9.9"
    }

    @Before
    fun setup() {
        com.example.data.firebase.FirebaseCoreManager.setCloudDisabledForTesting(true)
        app = ApplicationProvider.getApplicationContext<Context>() as Application
        Translations.resetForTest()
        File(app.filesDir, "translations").deleteRecursively()
        app.getSharedPreferences("quran_translation_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        app.getSharedPreferences("quran_baanto_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        runBlocking(Dispatchers.IO) { AppDatabase.getDatabase(app).clearAllTables() }
    }

    @After
    fun tearDown() {
        Translations.resetForTest()
        com.example.data.firebase.FirebaseCoreManager.setCloudDisabledForTesting(false)
    }

    private fun awaitReady(key: String) = runBlocking {
        withTimeout(10_000) {
            while (Translations.states.value[key] !is TranslationState.Ready) delay(20)
        }
    }

    @Test
    fun downloadStoresEverySurahAndBecomesActive() {
        val fake = FakeSource()
        Translations.source = fake
        Translations.init(app)
        assertNull(Translations.activeKey.value)

        Translations.download(app, "urdu_junagarhi")
        awaitReady("urdu_junagarhi")

        assertEquals(114, fake.requests)
        assertEquals("urdu_junagarhi", Translations.activeKey.value)
        assertEquals("9.9.9", (Translations.states.value["urdu_junagarhi"] as TranslationState.Ready).version)

        // Read back from disk, as after an app restart.
        Translations.resetForTest()
        Translations.init(app)
        assertEquals("urdu_junagarhi", Translations.activeKey.value)
        val loaded = runBlocking { Translations.load(app, "urdu_junagarhi") }
        assertEquals("urdu_junagarhi 2:255", Translations.ayah(loaded, 2, 255)?.text)
        assertEquals("a note", Translations.ayah(loaded, 1, 1)?.footnotes)
        assertEquals("9.9.9", (Translations.states.value["urdu_junagarhi"] as TranslationState.Ready).version)
    }

    @Test
    fun removingTheLanguageInUseTurnsMeaningOff() {
        Translations.installForTest(app, "english_saheeh", "1.1.2", List(114) { listOf(AyahTranslation("x", "")) })
        assertTrue(Translations.showMeaning.value)
        Translations.delete(app, "english_saheeh")
        assertNull(Translations.activeKey.value)
        assertTrue(!Translations.showMeaning.value)
        assertTrue(Translations.states.value["english_saheeh"] is TranslationState.NotDownloaded)
    }

    @Test
    fun withMeaningWithoutALanguageOpensThePicker() {
        val vm = QuranViewModel(app)
        vm.selectSurah(1)
        composeRule.setContent { QuranBaantoTheme(darkTheme = false) { QuranReaderScreen(quranViewModel = vm, onBack = {}) } }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("meaning_switch_on").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("translation_sheet").assertExists()
        composeRule.onNodeWithTag("translation_download_english_saheeh").assertExists()
    }

    @Test
    fun withMeaningShowsTheTranslationUnderEachAyah() {
        Translations.installForTest(app, "english_saheeh", "1.1.2", List(114) { s -> List(if (s == 0) 7 else 3) { a -> AyahTranslation("Meaning ${s + 1}:${a + 1}", "") } }, show = false)
        val vm = QuranViewModel(app)
        vm.selectSurah(1)
        composeRule.setContent { QuranBaantoTheme(darkTheme = false) { QuranReaderScreen(quranViewModel = vm, onBack = {}) } }
        composeRule.waitForIdle()
        assertTrue(composeRule.onAllNodesWithTag("ayah_meaning", useUnmergedTree = true).fetchSemanticsNodes().isEmpty())

        composeRule.onNodeWithTag("meaning_switch_on").performClick()
        composeRule.mainClock.advanceTimeBy(1500)
        composeRule.waitForIdle()
        assertTrue(Translations.showMeaning.value)
        assertTrue(composeRule.onAllNodesWithTag("ayah_meaning", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
        composeRule.onNodeWithTag("reader_translation_language").assertIsDisplayed()

        composeRule.onNodeWithTag("meaning_switch_off").performClick()
        composeRule.mainClock.advanceTimeBy(1500)
        composeRule.waitForIdle()
        assertTrue(composeRule.onAllNodesWithTag("ayah_meaning", useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun savedTabListsBookmarksAndRemoveCanBeUndone() {
        val vm = QuranViewModel(app)
        vm.bookmarkAyah(ReadMode.SURAH, 2, 2, "Al-Baqarah", "البقرة", 255, "اللَّهُ لَا إِلَٰهَ إِلَّا هُوَ")
        composeRule.setContent {
            QuranBaantoTheme(darkTheme = false) {
                QuranListScreen(quranViewModel = vm, onOpenParaReader = {}, onOpenSurahReader = {})
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("quran_tab_saved").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("saved_row_2_255").assertIsDisplayed()

        composeRule.onNodeWithTag("saved_remove_2_255").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("saved_empty").assertIsDisplayed()
        composeRule.onNodeWithTag("calm_snackbar_action").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("saved_row_2_255").assertIsDisplayed()
        assertTrue(vm.allBookmarks.value.any { it.surahNumber == 2 && it.ayahNumber == 255 })
    }
}
