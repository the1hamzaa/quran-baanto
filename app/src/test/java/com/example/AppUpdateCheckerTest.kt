package com.example

import com.example.util.AppUpdateChecker
import com.example.util.AppUpdateChecker.Status
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

// Robolectric provides the real org.json (plain JVM tests only get empty stubs).
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AppUpdateCheckerTest {

    private val json = """
        {"latestVersionCode": 9, "latestVersionName": "4.3", "minSupportedVersionCode": 7,
         "downloadUrl": "https://quran-baanto.netlify.app/download/",
         "apkUrl": "https://github.com/the1hamzaa/quran-baanto/releases/latest/download/quran-baanto.apk",
         "whatsNew": "Faster reader."}
    """.trimIndent()
    private val info = AppUpdateChecker.parse(json)!!

    @Test fun `the repo's app-version file parses`() {
        val file = java.io.File("../app-version.json").readText()
        val parsed = AppUpdateChecker.parse(file)!!
        // The release workflow updates this file when it publishes, so it may trail the version
        // being built, but must never be ahead of it (or never-released versions would be offered).
        assertTrue(parsed.latestVersionCode <= BuildConfig.VERSION_CODE)
        assertTrue(parsed.minSupportedVersionCode <= parsed.latestVersionCode)
    }

    @Test fun `older than the minimum must update`() {
        assertTrue(AppUpdateChecker.decide(info, installedCode = 6, snoozedCode = 0) is Status.Required)
    }

    @Test fun `supported but older is offered the update`() {
        assertTrue(AppUpdateChecker.decide(info, installedCode = 8, snoozedCode = 0) is Status.Available)
    }

    @Test fun `Later hides that version but not the next one`() {
        assertEquals(Status.UpToDate, AppUpdateChecker.decide(info, installedCode = 8, snoozedCode = 9))
        assertTrue(AppUpdateChecker.decide(info, installedCode = 8, snoozedCode = 8) is Status.Available)
    }

    @Test fun `Later never skips a required update`() {
        assertTrue(AppUpdateChecker.decide(info, installedCode = 6, snoozedCode = 99) is Status.Required)
    }

    @Test fun `latest version or no file means nothing to show`() {
        assertEquals(Status.UpToDate, AppUpdateChecker.decide(info, installedCode = 9, snoozedCode = 0))
        assertEquals(Status.UpToDate, AppUpdateChecker.decide(null, installedCode = 1, snoozedCode = 0))
    }

    @Test fun `bad files and non-https links are ignored`() {
        assertNull(AppUpdateChecker.parse("not json"))
        val evil = AppUpdateChecker.parse("""{"latestVersionCode": 9, "downloadUrl": "http://evil.example", "apkUrl": "javascript:x"}""")!!
        assertEquals("https://quran-baanto.netlify.app/download/", evil.downloadUrl)
        assertEquals("", evil.apkUrl)
    }
}
