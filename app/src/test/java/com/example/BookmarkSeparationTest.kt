package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.preferences.BookmarkManager
import com.example.data.quran.LastReadBookmark
import com.example.data.quran.ReadMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Scrolling through the reader must move the reading position without creating bookmarks. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BookmarkSeparationTest {

    private lateinit var context: Context

    @Before
    fun clean() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("quran_baanto_prefs", Context.MODE_PRIVATE).edit().clear().commit()
    }

    private fun position(ayah: Int, text: String = "") = LastReadBookmark(
        mode = ReadMode.SURAH, id = 2, title = "Al-Baqarah", arabicTitle = "البقرة",
        subtitle = "Ayah $ayah", surahNumber = 2, ayahNumber = ayah, ayahText = text,
        timestamp = 1_000L + ayah
    )

    @Test
    fun `saving the reading position never adds bookmarks`() {
        val manager = BookmarkManager(context)
        for (ayah in 1..40) manager.saveLastRead(position(ayah))
        assertTrue(manager.getAllBookmarks().isEmpty())
        assertEquals(40, manager.getLastRead()?.ayahNumber)
    }

    @Test
    fun `tapped bookmarks and the reading position are independent`() {
        val manager = BookmarkManager(context)
        manager.addOrUpdateBookmark(position(7, "ذَٰلِكَ ٱلْكِتَٰبُ"))
        manager.saveLastRead(position(25))
        assertEquals(listOf(7), manager.getAllBookmarks().map { it.ayahNumber })
        assertEquals(25, manager.getLastRead()?.ayahNumber)
    }

    @Test
    fun `cleanup removes scroll bookmarks once and keeps real ones`() {
        val manager = BookmarkManager(context)
        // What older builds left behind: real bookmark plus a pile of scroll positions.
        manager.addOrUpdateBookmark(position(5, "real"))
        for (ayah in 10..30) manager.addOrUpdateBookmark(position(ayah))
        assertEquals(22, manager.getAllBookmarks().size)

        assertTrue(manager.cleanUpAutoBookmarksOnce())
        assertEquals(listOf(5), manager.getAllBookmarks().map { it.ayahNumber })
        assertEquals(30, manager.getLastRead()?.ayahNumber)

        // Second run does nothing, even if new text-less entries appear.
        assertFalse(manager.cleanUpAutoBookmarksOnce())
    }
}
