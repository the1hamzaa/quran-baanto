package com.example

import com.example.ui.quran.ReaderPageTracker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** When a mushaf page counts as read. */
class ReaderPageTrackerTest {

    @Test fun `opening the reader counts nothing`() {
        val t = ReaderPageTracker()
        assertNull(t.onPageShown(1, "1:1", now = 0))
    }

    @Test fun `flicking past a page does not count it`() {
        val t = ReaderPageTracker()
        t.onPageShown(10, "a", 0)
        assertNull(t.onPageShown(11, "b", 3_000))
        assertNull(t.onPageShown(12, "c", 5_000))
    }

    @Test fun `reading a page then moving on counts it once`() {
        val t = ReaderPageTracker()
        t.onPageShown(10, "a", 0)
        assertEquals("a", t.onPageShown(11, "b", 40_000))
        t.onPageShown(10, "a", 41_000)
        assertNull(t.onPageShown(11, "b", 80_000)) // page 10 already counted
    }

    @Test fun `scrolling back up does not count the page you leave`() {
        val t = ReaderPageTracker()
        t.onPageShown(20, "x", 0)
        assertNull(t.onPageShown(19, "y", 60_000))
    }

    @Test fun `staying on a page counts it`() {
        val t = ReaderPageTracker()
        t.onPageShown(5, "p", 0)
        assertTrue(t.markStayed(5))
        assertFalse(t.markStayed(5))
    }

    @Test fun `stay timer for a page you already left does nothing`() {
        val t = ReaderPageTracker()
        t.onPageShown(5, "p", 0)
        t.onPageShown(6, "q", 1_000)
        assertFalse(t.markStayed(5))
    }
}
