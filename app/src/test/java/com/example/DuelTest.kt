package com.example

import com.example.data.Duel
import com.example.data.DuelState
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DuelTest {
    @Test fun parses() {
        val o = Json.parseToJsonElement("""{"day": 2, "week": "2026-11-30", "wins": 1, "losses": 0, "rival": {"tag": "RIV", "name": "Rivals"},
            "ends_at": null, "days": [{"day": 2, "ours": 400000, "goals": [60000, 300000, 1200000], "chests": [2], "points": 400000, "theirs": 0}]}""") as JsonObject
        val s = DuelState.parse(o)
        assertEquals("RIV", s.rivalTag); assertEquals(1, s.wins)
        val d = s.days[0]
        assertTrue(d.ready(1)); assertFalse(d.ready(2)); assertFalse(d.ready(3))
        assertEquals(6, Duel.THEMES.size); assertEquals(6, Duel.HOW.size)
    }
}
