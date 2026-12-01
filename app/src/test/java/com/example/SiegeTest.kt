package com.example

import com.example.data.City
import com.example.data.IncomingMarch
import com.example.data.PlayerEmpire
import com.example.data.ResourceType
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Mirrors part 59: wall fires, plunder bite & war tax, the Sanctuary, early warning. */
class SiegeTest {
    @Test fun wallBurnsAHundredAMinute() {
        val e = PlayerEmpire(wallLevel = 10, wallHpCur = 20_000, wallAtMs = 0L, fireUntilMs = 30 * 60_000L)
        assertEquals(32_000L, City.wallMax(e))
        assertEquals(19_000L, City.wallNow(e, 10 * 60_000L))     // 10 minutes
        assertEquals(17_000L, City.wallNow(e, 60 * 60_000L))     // the fire stopped at 30
        assertEquals(32_000L, City.wallNow(PlayerEmpire(wallLevel = 10), 0L))
        assertTrue(City.burning(e, 0L))
    }

    @Test fun plunderTakesThirtyPercentUpToTheLoad() {
        val above = mapOf(ResourceType.FOOD to 1_000_000L, ResourceType.TIMBER to 1_000_000L, ResourceType.STONE to 0L, ResourceType.GOLD to 0L)
        assertEquals(300_000L, City.plunder(above, 10_000_000L)[ResourceType.FOOD])
        assertEquals(50_000L, City.plunder(above, 100_000L)[ResourceType.FOOD])   // 600K bite, 100K load
        assertEquals(85_000L, City.received(100_000L))
    }

    @Test fun sanctuary() {
        val e = PlayerEmpire(sanctuary = mapOf("infantry" to 99L), sanctuarySize = 99, sanctuaryUntilMs = 1_000L)
        assertEquals(99L, City.sanctuaryCount(e, 0L)); assertEquals(25L, City.reviveCount(e, 0L))
        assertEquals(0L, City.sanctuaryCount(e, 2_000L))       // expired after 7 days
    }

    @Test fun parsesIncoming() {
        val a = Json.parseToJsonElement("""[{"id":"m1","x":100,"y":100,"arrives_at":"2026-12-01T13:07:04Z","level":12,"lord":"Smoky","tag":"",
            "kind":"SOLO","size":8000}]""") as JsonArray
        val m = IncomingMarch.parseList(a).single()
        assertEquals("Smoky", m.lord); assertEquals(8000L, m.size); assertEquals("SOLO", m.kind)
    }
}
