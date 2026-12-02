package com.example

import com.example.data.BattleDetails
import com.example.data.SimEventKind
import com.example.data.TroopType
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RowQueueReportTest {
    private val json = Json.parseToJsonElement("""
        {"sim": {"victory": true, "rounds_fought": 8,
          "stacks": [
            {"s":"att","k":"infantry","t":4,"start":8000,"dead":5000,"left":3000,"kills":6000,"soaked":0},
            {"s":"def","k":"infantry","t":1,"start":2000,"dead":2000,"left":0,"kills":300,"soaked":91000},
            {"s":"def","k":"infantry","t":4,"start":8000,"dead":5886,"left":2114,"kills":4000,"soaked":0}],
          "rounds": [{"r":1,"ad":1,"dd":1,"ak":1,"dk":1,"aa":1,"da":1,"ev":[
            {"k":"mage","s":"att","dmg":5000,"cleave":1000,"pierce":800},
            {"k":"shield","s":"def","soaked":91000},
            {"k":"siege","s":"att","dmg":2500},
            {"k":"front","s":"def"}]}]}}
    """.trimIndent()) as JsonObject

    @Test fun `stacks and the new round events are read`() {
        val sim = BattleDetails(json).sim!!
        assertEquals(8, sim.roundsFought)
        val st = sim.stacks
        assertEquals(3, st.size)
        assertTrue(st[0].attacker); assertEquals(TroopType.INFANTRY, st[1].type); assertEquals(1, st[1].tier); assertEquals(91000L, st[1].soaked)
        val ev = sim.rounds.single().events
        assertEquals(listOf(SimEventKind.MAGE, SimEventKind.SHIELD, SimEventKind.SIEGE, SimEventKind.FRONT), ev.map { it.kind })
        assertTrue(ev[0].text.contains("1,000 cleaved") && ev[0].text.contains("800 through armour"))
        assertEquals("Defending front layers soaked 91,000 overkill damage", ev[1].text)
        assertEquals("Defending infantry line has fallen", ev[3].text)
    }
}
