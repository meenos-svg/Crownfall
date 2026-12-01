package com.example

import com.example.data.Banner
import com.example.data.PullResult
import com.example.data.TavernStatus
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TavernTest {
    @Test fun parsesStatusAndCosts() {
        val o = Json.parseToJsonElement("""{"gems": 10000, "gold_free": true, "gold_keys": 0, "gold_pity": 30, "ember_keys": 0, "ember_open": false,
            "ember_pity": 40, "silver_keys": 12, "silver_free_at": null, "silver_free_left": 0}""") as JsonObject
        val s = TavernStatus.parse(o)
        assertEquals("Free", s.oneCost(Banner.GOLD, 0)); assertEquals("1 key", s.oneCost(Banner.SILVER, 0))
        assertEquals("10 keys", s.tenCost(Banner.SILVER)); assertEquals("💎 2,700", s.tenCost(Banner.GOLD))
        assertEquals("💎 500", s.oneCost(Banner.EMBER, 0))
    }

    @Test fun parsesResults() {
        val o = Json.parseToJsonElement("""{"results": [{"hero": "DRAVEN", "kind": "shards", "pity": true, "rarity": 3, "shards": 10},
            {"kind": "crate", "timber": 10000}, {"kind": "speedup", "minutes": 5}]}""") as JsonObject
        val r = PullResult.parseAll(o)
        assertEquals("10 × Lord Draven shards", r[0].text); assertTrue(r[0].pity)
        assertEquals("Crate: 10.0K wood", r[1].text); assertEquals("5m of speed-ups", r[2].text)
    }
}
