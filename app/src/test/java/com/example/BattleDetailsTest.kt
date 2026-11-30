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

    // part 45 adds the other half of each side, from a real local test battle
    private val both = Json.parseToJsonElement("""{"att_sent":{"archers":50,"infantry":100},"att_left":{"archers":40,"infantry":80},
      "att_def":{"vip":5,"gear":0.0,"title":0,"talents":0,"alliance":0,"research":6},
      "def_atk":{"vip":0,"gear":0.0,"title":0,"talents":0,"alliance":0,"research":0},
      "att_tiers":{"archers":3},"def_tiers":{},"att_lord":9,"def_lord":7,"att_power_lost":320,"def_power_lost":182}""").jsonObject

    @Test fun readsBothSides() {
        val d = BattleDetails(both)
        assertTrue(d.bothSides)
        assertEquals(11.0, d.attDefBonus.sumOf { it.second }, 0.001)
        assertEquals(0.0, d.defAtkBonus.sumOf { it.second }, 0.001)
        assertEquals(3, d.attTierOf(TroopType.ARCHERS)); assertEquals(1, d.attTierOf(TroopType.INFANTRY)); assertEquals(1, d.defTierOf(TroopType.INFANTRY))
        assertEquals(9L, d.attLord); assertEquals(7L, d.defLord)
        assertEquals(320L, d.attPowerLost); assertEquals(182L, d.defPowerLost)
        assertFalse(BattleDetails(sample).bothSides)
        assertEquals(null, BattleDetails(sample).attTierOf(TroopType.INFANTRY))
    }
}
