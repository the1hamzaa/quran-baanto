package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.quran.ArabicFontStyle
import com.example.data.quran.QuranRepository
import com.example.ui.theme.IndoPakFontFamily
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The Indo-Pak script must be a drop-in swap: same paras, same sections, same ayah numbers
 * (so bookmarks and scroll positions keep working), only the Arabic text changes.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class IndoPakScriptTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val marker = '۝'

    private fun ayahNumbers(verses: List<String>) = verses.map { it.substringAfterLast(marker).trim().toInt() }

    @Test
    fun allAyahsArePresent() {
        assertEquals(6236, QuranRepository.indoPakAyahCount(context))
        assertEquals(QuranRepository.INDO_PAK_BISMILLAH, QuranRepository.indoPakAyah(context, 1, 1))
        assertNotNull(QuranRepository.indoPakAyah(context, 114, 6))
        assertNull(QuranRepository.indoPakAyah(context, 114, 7))
    }

    @Test
    fun everyParaKeepsItsStructureAndAyahNumbers() {
        for (para in 1..30) {
            val uthmani = QuranRepository.getParaDetail(context, para, ArabicFontStyle.UTHMANI)
            val indoPak = QuranRepository.getParaDetail(context, para, ArabicFontStyle.INDO_PAK)
            assertEquals("para $para sections", uthmani.surahSections.size, indoPak.surahSections.size)
            uthmani.surahSections.zip(indoPak.surahSections).forEach { (u, i) ->
                assertEquals(u.surahNumber, i.surahNumber)
                assertEquals(u.fromAyah, i.fromAyah)
                assertEquals(u.toAyah, i.toAyah)
                assertEquals("para $para surah ${u.surahNumber}", ayahNumbers(u.verses), ayahNumbers(i.verses))
                assertEquals(u.bismillah == null, i.bismillah == null)
                i.verses.forEach { v -> assertTrue(v.substringBeforeLast(marker).isNotBlank()) }
            }
        }
    }

    @Test
    fun everySurahKeepsItsAyahNumbersAndUsesIndoPakText() {
        for (surah in 1..114) {
            val uthmani = QuranRepository.getSurahDetail(context, surah, ArabicFontStyle.UTHMANI)
            val indoPak = QuranRepository.getSurahDetail(context, surah, ArabicFontStyle.INDO_PAK)
            assertEquals("surah $surah", ayahNumbers(uthmani.verses), ayahNumbers(indoPak.verses))
            assertEquals(
                QuranRepository.indoPakAyah(context, surah, 1) + " $marker" + "1",
                indoPak.verses.first()
            )
        }
        assertNotEquals(
            QuranRepository.getSurahDetail(context, 2, ArabicFontStyle.UTHMANI).verses[1],
            QuranRepository.getSurahDetail(context, 2, ArabicFontStyle.INDO_PAK).verses[1]
        )
    }

    @Test
    fun bismillahFollowsTheScript() {
        assertEquals(QuranRepository.INDO_PAK_BISMILLAH, QuranRepository.getSurahDetail(context, 2, ArabicFontStyle.INDO_PAK).bismillah)
        assertNull(QuranRepository.getSurahDetail(context, 9, ArabicFontStyle.INDO_PAK).bismillah)
        assertNull(QuranRepository.getSurahDetail(context, 1, ArabicFontStyle.INDO_PAK).bismillah)
    }

    @Test
    fun uthmaniIsUnchanged() {
        assertSame(QuranRepository.getParaDetail(context, 5), QuranRepository.getParaDetail(context, 5, ArabicFontStyle.UTHMANI))
        assertSame(QuranRepository.getSurahDetail(context, 36), QuranRepository.getSurahDetail(context, 36, ArabicFontStyle.UTHMANI))
    }

    @Test
    fun fontResourceLoads() {
        assertNotNull(IndoPakFontFamily)
        assertNotNull(context.resources.getFont(R.font.indopak_digitalkhatt))
    }
}
