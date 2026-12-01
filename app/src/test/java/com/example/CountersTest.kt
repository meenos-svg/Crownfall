package com.example

import com.example.data.BattleDetails
import com.example.data.Counters
import com.example.data.Fortifications
import com.example.data.PlayerEmpire
import com.example.data.SimEventKind
import com.example.data.TrapType
import com.example.data.TroopType
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Mirrors part 53: cf_counter_bonus, the lanes, cf_trap_repair_quote and the replay events. */
class CountersTest {
    @Test fun matrix() {
        // part 81: Foot > Cavalry & Siege > Ranged & Mages > Foot
        assertEquals(1.15, Counters.getCounterMultiplier(TroopType.INFANTRY, TroopType.CAVALRY), 0.0)
        assertEquals(1.35, Counters.getCounterMultiplier(TroopType.INFANTRY, TroopType.SIEGE), 0.0)
        assertEquals(1.35, Counters.getCounterMultiplier(TroopType.PIKEMEN, TroopType.CAVALRY), 0.0)
        assertEquals(0.85, Counters.getCounterMultiplier(TroopType.INFANTRY, TroopType.ARCHERS), 0.0)
        assertEquals(1.25, Counters.getCounterMultiplier(TroopType.CAVALRY, TroopType.MAGES), 0.0)
        assertEquals(1.25, Counters.getCounterMultiplier(TroopType.SIEGE, TroopType.ARCHERS), 0.0)
        assertEquals(0.85, Counters.getCounterMultiplier(TroopType.SIEGE, TroopType.INFANTRY), 0.0)
        assertEquals(1.25, Counters.getCounterMultiplier(TroopType.MAGES, TroopType.PIKEMEN), 0.0)
        assertEquals(0.85, Counters.getCounterMultiplier(TroopType.MAGES, TroopType.SIEGE), 0.0)
        assertEquals(1.0, Counters.getCounterMultiplier(TroopType.MAGES, TroopType.ARCHERS), 0.0)
        assertEquals(1.0, Counters.getCounterMultiplier(TroopType.CAVALRY, TroopType.SIEGE), 0.0)
        // every class: 2 it beats, 2 that beat it
        TroopType.entries.forEach { t ->
            assertEquals(2, TroopType.entries.count { it != t && Counters.getCounterMultiplier(t, it) > 1.0 })
            assertEquals(2, TroopType.entries.count { it != t && Counters.getCounterMultiplier(it, t) > 1.0 })
        }
        assertEquals(listOf(1, 2, 3, 4, 4), listOf(TroopType.INFANTRY, TroopType.CAVALRY, TroopType.MAGES, TroopType.ARCHERS, TroopType.SIEGE).map { Counters.lane(it) })
    }

    @Test fun repairQuoteMatchesServer() {
        // From a local test battle: 180 Spike Stakes + 90 Caltrop Fields broken, Rapid Trap Reset 3
        // mult 0.55 - 0.09 = 0.46; time (270 + 315) / 1.15 = 508.7 -> 509 s
        val e = PlayerEmpire(research = mapOf("RAPID_TRAP_RESET" to 3L), brokenTraps = mapOf("SPIKE_STAKES" to 180L, "CALTROP_FIELDS" to 90L))
        val (cost, secs) = Fortifications.repairQuote(e)
        assertEquals(5670L, cost.food); assertEquals(8370L, cost.timber); assertEquals(2340L, cost.stone)
        assertEquals(509L, secs)
        assertEquals(0.25, Fortifications.repairMult(e.copy(research = mapOf("APOTHECARY_RESERVES" to 5L, "MASTER_APOTHECARIES" to 5L))), 1e-9)
    }

    @Test fun readsReplayAndWallState() {
        val o = Json.parseToJsonElement("""{"sim":{"victory":true,"rounds":[{"r":1,"ad":2477,"dd":3690,"ak":130,"dk":208,"fa":true,"fd":true,
          "wd":793,"w":14207,"tf":300,"tb":27,"aa":2392,"da":1270,"ev":[{"k":"flank","s":"att","dmg":1002,"kills":62},
          {"k":"mage","s":"def","dmg":377,"kills":19},{"k":"traps","n":300,"s":"def","dmg":2184,"kills":133},
          {"k":"breach","s":"att","wall":793,"traps":27,"wall_left":14207}]}],
          "wall_state":{"broken":{"SPIKE_STAKES":180,"CALTROP_FIELDS":90},"auto_pct":10,"repair_cost":{"food":5670,"gold":0,"stone":2340,"timber":8370},
          "repair_secs":509,"broken_total":270,"auto_repaired":30,"trap_casualties":300}}}""").jsonObject
        val sim = BattleDetails(o).sim
        assertNotNull(sim)
        val r = sim!!.rounds.single()
        assertEquals(listOf(SimEventKind.FLANK, SimEventKind.MAGE, SimEventKind.TRAPS, SimEventKind.BREACH), r.events.map { it.kind })
        assertTrue(r.events[0].attacker); assertTrue(!r.events[1].attacker)
        assertTrue(r.events[2].text.contains("300 traps fired"))
        val ws = sim.wallState!!
        assertEquals(300L, ws.trapCasualties); assertEquals(30L, ws.autoRepairedTraps); assertEquals(270L, ws.brokenTotal)
        assertEquals(180L, ws.brokenTraps[TrapType.SPIKE_STAKES]); assertEquals(509L, ws.repairTimeSec); assertEquals(5670L, ws.repairCost.food)
    }
}
