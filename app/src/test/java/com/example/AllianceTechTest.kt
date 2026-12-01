package com.example

import com.example.data.AllianceNode
import com.example.data.AllianceTechState
import com.example.data.GemItem
import com.example.data.GemShop
import com.example.data.PlayerEmpire
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AllianceTechTest {
    @Test fun parsesTheTree() {
        val o = Json.parseToJsonElement("""{"charges": 18, "member_cap": 65, "honor_coins": 2400, "can_research": true, "next_charge": null,
            "nodes": [{"xp": 3000, "max": 10, "need": 3000, "next": 1, "node": "SHARED_BLUEPRINTS", "level": 0, "value": 0},
                      {"xp": 0, "max": 3, "need": null, "next": null, "node": "GRAND_CHARTER", "level": 3, "value": 50}]}""") as JsonObject
        val s = AllianceTechState.parse(o)
        assertEquals(18, s.charges); assertEquals(65, s.memberCap); assertTrue(s.canResearch)
        val sb = s.nodes.first { it.node == AllianceNode.SHARED_BLUEPRINTS }
        assertTrue(sb.full); assertEquals(1f, sb.progress)
        assertTrue(s.nodes.first { it.node == AllianceNode.GRAND_CHARTER }.maxed)
        assertEquals(9, AllianceNode.entries.size); assertEquals(3, AllianceNode.entries.count { it.branch == "War" })
    }

    @Test fun allianceShopPrices() {
        val e = PlayerEmpire(honorCoins = 20_000, coordX = 10, coordY = 10)
        assertEquals(25_000L, GemItem.SHIELD_8H.honor); assertNull(GemItem.SHIELD_3D.honor); assertNull(GemItem.SPEEDUP_8H.honor)
        assertNull(GemShop.blocker(e, GemItem.WAR_HORN_4H, 0, honor = true))
        assertEquals("Need 25.0K Honor Coins", GemShop.blocker(e, GemItem.SHIELD_8H, 0, honor = true))
        assertEquals("Gems only", GemShop.blocker(e, GemItem.SHIELD_3D, 0, honor = true))
    }
}
