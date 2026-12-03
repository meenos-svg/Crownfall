package com.example

import com.example.update.AppUpdater
import com.example.update.UpdateState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdaterTest {
    @Test fun readsVersionJson() {
        val i = AppUpdater.parse("""{"versionCode": 252, "versionName": "4.0.152", "apk": "TheFinalOath-latest.apk", "size": 28000000}""")!!
        assertEquals(252, i.versionCode); assertEquals("4.0.152", i.versionName); assertEquals(28_000_000L, i.sizeBytes)
        assertEquals("https://github.com/meenos-svg/the-final-oath/releases/download/latest/TheFinalOath-latest.apk", i.apkUrl)
        assertNull(AppUpdater.parse("not json")); assertNull(AppUpdater.parse("""{"versionName": "x"}"""))
    }

    @Test fun onlyNewerBuildsAreOffered() {
        val i = AppUpdater.parse("""{"versionCode": 252, "versionName": "4.0.152"}""")
        assertTrue(AppUpdater.isNewer(i, current = 251))
        assertFalse(AppUpdater.isNewer(i, current = 252))
        assertFalse(AppUpdater.isNewer(null, current = 1))
    }

    @Test fun downloadFraction() {
        val i = AppUpdater.parse("""{"versionCode": 2}""")!!
        assertEquals(0.5f, UpdateState.Downloading(i, 50, 100).fraction, 0.001f)
        assertEquals(0f, UpdateState.Downloading(i, 50, 0).fraction, 0.001f)
    }
}
