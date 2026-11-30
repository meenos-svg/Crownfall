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

    // part 46: shape written by cf_battle_sim + cf_sim_note, from a real local test raid
    private val simmed = Json.parseToJsonElement("""{"att_sent":{"infantry":2500,"cavalry":2500,"archers":1500,"siege":600},
      "def_before":{"infantry":3000,"pikemen":800,"archers":1500,"mages":300,"cavalry":200},
      "sim":{"seed":-1502324198,"victory":true,"att_str":335865,"def_str":263891,
        "att_buff":{"hp":9,"atk":5,"def":11,"red":0,"dealt":0},"def_buff":{"hp":10,"atk":0,"def":0,"red":0,"dealt":0},
        "att_left":{"infantry":1651,"cavalry":2497,"archers":1380,"siege":568},"def_left":{"infantry":1700,"pikemen":410,"cavalry":200},
        "att_kills":{"cavalry":900},"def_kills":{"archers":300},"att_slight":302,"def_slight":1222,"att_hosp":489,"def_hosp":399,
        "trap_kills":4,"traps_fired":30,"traps_broken":320,"wall_before":7500,"wall_after":0,
        "rounds":[{"r":1,"ad":7405,"dd":5522,"ak":262,"dk":120,"fa":true,"fd":false,"wd":2458,"w":5042,"tf":15,"tb":85,"aa":7380,"da":6238},
                  {"r":2,"ad":7000,"dd":5000,"ak":200,"dk":100,"fa":false,"fd":false,"wd":5042,"w":0,"tf":15,"tb":235,"aa":7280.0,"da":6038}]}}""").jsonObject

    @Test fun readsRoundBattles() {
        val d = BattleDetails(simmed)
        val sim = d.sim!!
        assertTrue(sim.victory)
        assertEquals(2, sim.rounds.size)
        assertTrue(sim.rounds[0].attFlank)
        assertEquals(7280L, sim.rounds[1].attAlive)
        assertEquals(2, sim.wallFellIn)
        val a = sim.attCasualties(d.attSent)
        assertEquals(7100L, a.fought); assertEquals(6096L, a.survived); assertEquals(302L, a.slight); assertEquals(489L, a.hospital)
        assertEquals(213L, a.dead)
        assertEquals(9.0, sim.attBuff.hp, 0.001)
        val why = BattleWhy.reasons(BattleLog(attackerPower = 335865, defenderPower = 263891, details = simmed, defenderUid = "x", attackerWon = true))
        assertTrue(why.first().contains("2 rounds"))
        assertTrue(why.any { it.contains("broke the wall in round 2") })
        assertTrue(why.any { it.contains("flanked") })
        assertEquals(null, BattleDetails(sample).sim)
    }
}
