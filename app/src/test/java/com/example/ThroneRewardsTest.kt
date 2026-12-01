package com.example

import com.example.data.RoyalCourt
import com.example.data.WarBoard
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Part 77: the Throne War board in royal_court(). */
class ThroneRewardsTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test fun parsesTheBoard() {
        val c = json.decodeFromString<RoyalCourt>("""{"realm_id": "realm-1", "ranking": {"status": "DONE", "winner": "RIV",
            "alliances": [{"rank": 1, "tag": "RIV", "kills": 2000, "held": 1800, "points": 5000, "alliance_id": "x"}],
            "lords": [{"name": "Smoky", "tag": "IRON", "points": 5000, "player_id": "y"}]}}""")
        val b = c.ranking!!
        assertTrue(b.done)
        assertEquals(5000L, b.alliances[0].points); assertEquals("Smoky", b.lords[0].name)
    }

    @Test fun prizes() {
        assertEquals(1_000L, WarBoard.lordPrize(1)); assertEquals(600L, WarBoard.lordPrize(3))
        assertEquals(300L, WarBoard.lordPrize(10)); assertEquals(0L, WarBoard.lordPrize(11))
        assertTrue(WarBoard.chest(1).startsWith("1,500 Gems")); assertEquals("200 Gems", WarBoard.chest(7))
    }
}
