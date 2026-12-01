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
        assertTrue(Territory.covers(b, 21, 21)); assertFalse(Territory.covers(b, 22, 21))   // square 22 is tile 135: 6 tiles off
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
}
