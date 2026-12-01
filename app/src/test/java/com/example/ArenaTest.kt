package com.example

import com.example.data.ArenaState
import com.example.data.ExpeditionState
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ArenaTest {
    @Test fun parsesArena() {
        val o = Json.parseToJsonElement("""{"rank": 1, "team": ["VULKAN", "VAELEN"], "tier": "BRONZE", "wins": 1, "coins": 100, "power": 117936,
            "saved": false, "bought": 0, "losses": 0, "rating": 1013, "tickets": 4, "daily_ready": false, "weekly_ready": true,
            "rivals": [{"id": "npc:940:3246", "npc": true, "name": "Ashen Duelist", "power": 12960, "rating": 940}],
            "log": [{"name": "Gravecaller", "victory": true, "delta": 13}]}""") as JsonObject
        val a = ArenaState.parse(o)
        assertEquals(1013, a.rating); assertEquals(2, a.team.size); assertTrue(a.rivals[0].npc); assertEquals(13, a.log[0].delta)
        assertEquals(5, ArenaState.TIERS.size)
    }

    @Test fun parsesExpedition() {
        val o = Json.parseToJsonElement("""{"stage": 4, "next": {"power": 6890, "tier": 1, "boss": true, "army": {"siege": 211, "infantry": 162}},
            "idle_hours": 2.5, "rate": {"xp": 500, "medals": 2, "gold": 1000}, "march_cap": 22000}""") as JsonObject
        val e = ExpeditionState.parse(o)
        assertEquals(4, e.stage); assertTrue(e.nextBoss); assertEquals(211L, e.nextArmy["siege"]); assertEquals(500L, e.xpRate)
        assertEquals("200 Gems, 5 Epic shards, 50 medals", ExpeditionState.bossPrize(5))
        assertEquals("1,000 Gems, 5 Sovereign shards, 1 Legendary material", ExpeditionState.bossPrize(60))
    }
}
