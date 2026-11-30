package com.example

import com.example.data.BattleDetails
import com.example.data.BattleLog
import com.example.data.BattleWhy
import com.example.data.TroopType
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BattleDetailsTest {
    // shape written by cf_battle_details (supabase part 41), from a real local test battle
    private val sample = Json.parseToJsonElement("""{"att_xy":[67,14],"def_xy":[49,7],"target":"KINGDOM",
      "att_left":{"infantry":110},"att_sent":{"infantry":200},"att_tier":1.00,
      "def_left":{"siege":6,"archers":44,"cavalry":26,"infantry":475},"def_tier":1.00,
      "att_bonus":{"vip":0,"gear":3.0,"title":0,"talents":2,"alliance":0,"research":0},
      "def_bonus":{"vip":0,"gear":0.0,"title":0,"traps":{"SPIKES":35},"talents":0,"alliance":0,"keep_power":60,"wall_level":1,"wall_power":120},
      "def_before":{"siege":6,"archers":46,"cavalry":27,"infantry":501}}""").jsonObject

    @Test fun readsArmiesAndDefences() {
        val d = BattleDetails(sample)
        assertTrue(d.present)
        assertEquals(200L, d.attSent!![TroopType.INFANTRY]); assertEquals(110L, d.attLeft!![TroopType.INFANTRY])
        assertEquals(501L, d.defBefore!![TroopType.INFANTRY])
        assertEquals(49L to 7L, d.defXY)
        assertEquals(120L, d.wallPower); assertEquals(1, d.traps.size)
        assertEquals(5.0, d.attBonus.sumOf { it.second }, 0.001)
    }

    @Test fun explainsALoss() {
        val log = BattleLog(attackerPower = 2079, defenderPower = 6402, details = sample, defenderUid = "x")
        val why = BattleWhy.reasons(log)
        assertTrue(why.first().contains("defence was"))
        assertTrue(why.any { it.contains("wall and keep") })
        assertTrue(why.any { it.contains("traps") })
    }

    @Test fun olderReportsStillWork() {
        val d = BattleDetails(JsonObject(emptyMap()))
        assertFalse(d.present)
        assertEquals(1, BattleWhy.reasons(BattleLog(attackerPower = 10, defenderPower = 3)).size)
    }
}
