package com.example

import com.example.data.BlackSoil
import com.example.data.RoyalCourt
import com.example.data.RoyalTitle
import com.example.data.ServerDecree
import com.example.data.ThroneWar
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RoyalCourtTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `court parses what the server sends`() {
        val raw = """{"king":{"id":"1","tag":"WOLF","name":"Alpha"},"titles":[{"name":"Gamma","title":"MARSHAL","player_id":"3"},
            {"name":"Beta","title":"JESTER","player_id":"2"}],"is_king":true,"my_title":"SOVEREIGN","realm_id":"realm-1",
            "reign_until":"2026-12-15T13:18:16+00:00","war":null,"next_war":"2026-12-19T18:00:00+00:00",
            "decree":{"kind":"HARVEST","until":"2026-12-02T13:18:33+00:00"},"decree_ready":false}"""
        val c = json.decodeFromString(RoyalCourt.serializer(), raw)
        assertTrue(c.isKing); assertEquals("Alpha", c.king?.name)
        assertEquals("Gamma", c.holder(RoyalTitle.MARSHAL)?.name); assertNull(c.holder(RoyalTitle.QUEEN))
        assertEquals(RoyalTitle.SOVEREIGN, RoyalTitle.fromRaw(c.myTitle))
        assertEquals(ServerDecree.HARVEST, c.activeDecree)
        assertFalse(c.canDecree)
    }

    @Test
    fun `eight titles, seven of them grantable`() {
        assertEquals(8, RoyalTitle.entries.size)
        assertEquals(7, RoyalTitle.entries.count { it.grantable })
        assertEquals(listOf(RoyalTitle.JESTER, RoyalTitle.TRAITOR), RoyalTitle.entries.filter { it.debuff })
        assertTrue(RoyalTitle.QUEEN.allyOnly && RoyalTitle.MARSHAL.allyOnly && !RoyalTitle.SCHOLAR.allyOnly)
    }

    @Test
    fun `war holds and the 3 hour clock`() {
        val raw = """{"war":{"ends_at":"2026-12-05T00:00:00+00:00","holder":"IRON","holds":{"IRON":5400,"RIV":1200}}}"""
        val w = json.decodeFromString(RoyalCourt.serializer(), raw).war!!
        assertEquals("IRON" to 5400L, w.leader())
        assertEquals(0.5f, ThroneWar.progress(5400), 0.001f)
        assertEquals(1f, ThroneWar.progress(20000), 0.001f)
    }

    @Test
    fun `black soil is the 29 by 29 square marsh round the citadel`() {
        // part 103: squares 137-165, map units 1918..2323
        assertTrue(BlackSoil.contains(151 * 14.0, 151 * 14.0)); assertTrue(BlackSoil.contains(1918.0, 2323.0))
        assertFalse(BlackSoil.contains(1917.0, 2100.0)); assertFalse(BlackSoil.contains(2100.0, 2324.0))
        assertTrue(BlackSoil.containsSquare(137, 165)); assertFalse(BlackSoil.containsSquare(136, 150))
        assertEquals(1_000_000L, BlackSoil.GARRISON_CAP)
    }
}
