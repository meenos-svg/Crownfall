package com.example

import com.example.data.Territory
import com.example.data.TurfBanner
import com.example.data.WorldSpawn
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TerritoryTest {
    private val b = TurfBanner(id = "b", allianceId = "A", realmId = "r", gx = 129, gy = 129)   // square 21.5

    @Test fun bannersCover9x9Tiles() {
        assertEquals(129, Territory.tileOf(21))
        // part 140: a banner claims 2 squares each way (5 x 5)
        assertTrue(Territory.covers(b, 21, 21)); assertTrue(Territory.covers(b, 23, 19)); assertFalse(Territory.covers(b, 24, 21))
    }

    @Test fun ownTurfOnly() {
        assertTrue(Territory.inTurf(listOf(b), "A", 21, 21))
        assertFalse(Territory.inTurf(listOf(b), "B", 21, 21)); assertFalse(Territory.inTurf(listOf(b), "", 21, 21))
        assertFalse(Territory.inTurf(listOf(b), "A", 30, 30))
    }

    @Test fun rivalBannersCanBeBurned() {   // part 72
        assertEquals(listOf(b), Territory.rivalsAt(listOf(b), "B", 21, 21))
        assertTrue(Territory.rivalsAt(listOf(b), "A", 21, 21).isEmpty())   // our own
        assertTrue(Territory.rivalsAt(listOf(b), "", 21, 21).isEmpty())    // no alliance
        assertTrue(Territory.rivalsAt(listOf(b), "B", 30, 30).isEmpty())
    }

    @Test fun mineName() {
        assertEquals("Alliance Wood Mine", WorldSpawn(kind = "TILE", resource = "TIMBER", allianceId = "A").name)
        assertEquals("Stone tile Lv 3", WorldSpawn(kind = "TILE", resource = "STONE", level = 3).name)
    }

    @Test fun strongholdTurfAndTouchingBanners() {
        val sh = listOf(201L to 114L)
        assertTrue(Territory.inTurf(emptyList(), "A", 207, 108, sh))     // 6 squares out: still ours
        assertFalse(Territory.inTurf(emptyList(), "A", 208, 114, sh))    // 7 out: not
        assertTrue(Territory.touchesLand(emptyList(), "A", 210, 114, sh))  // banner land would touch the stronghold's
        assertFalse(Territory.touchesLand(emptyList(), "A", 211, 114, sh))
        assertTrue(Territory.touchesLand(emptyList(), "A", 50, 50))       // no land yet: anywhere
        assertTrue(Territory.touchesLand(listOf(b), "A", 26, 21))          // next to our banner at square 21
        assertFalse(Territory.touchesLand(listOf(b), "A", 27, 21))
    }
}
