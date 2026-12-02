package com.example

import com.example.data.BattleLog
import com.example.data.Cosmetics
import com.example.data.Mail
import com.example.data.MailFolder
import com.example.data.WyrmPhase
import com.example.data.WyrmState
import com.example.data.WyrmStrike
import com.example.data.deltaJson
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Part 116: the Ancient Wyrm in the app. */
class WyrmTest {
    @Test fun `phases match the server thresholds`() {
        assertEquals(WyrmPhase.SCALES, WyrmPhase.at(300, 300))
        assertEquals(WyrmPhase.SCALES, WyrmPhase.at(201, 300))
        assertEquals(WyrmPhase.WINGS, WyrmPhase.at(200, 300))
        assertEquals(WyrmPhase.WINGS, WyrmPhase.at(101, 300))
        assertEquals(WyrmPhase.FURY, WyrmPhase.at(100, 300))
        assertEquals(WyrmPhase.FURY, WyrmPhase.of(3))
    }

    @Test fun `reads my_wyrm`() {
        // a real my_wyrm() answer from a local test database (part 114)
        val s = deltaJson.decodeFromString(WyrmState.serializer(), """{"mine": {"hits": 1, "rank": 1, "damage": 7419864, "scales": 380},
          "wyrm": {"x": 2121, "y": 1981, "hp": 292580136, "id": "35a22d6f", "name": "Nyx'zareth, Eater of Kings", "level": 1, "phase": 1,
          "max_hp": 300000000, "status": "ALIVE", "ended_at": null, "rises_at": "2026-12-02T10:05:45.686686-05:00", "slain_by": null,
          "leaves_at": "2026-12-03T10:05:45.686686-05:00"}, "scales": 380, "next_rise": null,
          "top_players": [{"tag": "MIST", "hits": 1, "name": "Warden Caelum", "damage": 7419864}],
          "top_alliances": [{"tag": "MIST", "name": "Mistborn Pact", "damage": 7419864, "members": 1}]}""")
        val w = s.alive!!
        assertEquals(151L, w.coordX)
        assertEquals(141L, w.coordY)
        assertEquals(0.975f, w.hpFraction, 0.001f)
        assertEquals(1, s.mine?.rank)
        assertEquals("Warden Caelum", s.topPlayers.single().name)
        assertTrue(w.leavesAtMs > 0)
    }

    @Test fun `reads a strike report`() {
        val details = Json.parseToJsonElement("""{"target": "WYRM", "att_sent": {"infantry": 12000, "mages": 8000},
          "sim": {"damage": 7419864, "rounds_fought": 10, "phase_start": 1, "phase_end": 2, "slain": false, "att_hosp": 4960,
            "wyrm": {"name": "Nyx", "level": 1, "hp_before": 300000000, "hp_after": 199000000, "max_hp": 300000000},
            "stacks": [{"s": "att", "k": "infantry", "t": 1, "start": 3000, "dead": 3000, "left": 0, "kills": 0, "soaked": 0}],
            "rounds": [{"r": 1, "dmg": 800000, "ev": [{"k": "scales", "dmg": 120000}, {"k": "shield", "s": "att", "soaked": 5000}]},
                       {"r": 2, "dmg": 700000, "ev": [{"k": "phase", "to": 2}, {"k": "breath", "dmg": 75000}]}]}}""").jsonObject
        val log = BattleLog(attackerName = "Me", defenderName = "Nyx", defenderTag = "WYRM", details = details)
        val s = WyrmStrike.from(log)!!
        assertEquals(7_419_864L, s.damage)
        assertEquals(WyrmPhase.WINGS, s.phaseEnd)
        assertEquals(20_000L, s.sent)
        assertEquals(4_960L, s.wounded)
        assertTrue(s.feed.any { it.second.contains("glanced off") })
        assertTrue(s.feed.any { it.first == 2 && it.second.contains("Wings") })
        assertEquals(MailFolder.DRAGON, Mail.folderOf(log))
        assertNull(WyrmStrike.from(BattleLog()))
    }

    @Test fun `cosmetic names`() {
        assertEquals("Wyrmslayer", Cosmetics.titleName("WYRMSLAYER"))
        assertEquals("Wyrmscale", Cosmetics.frameName("WYRMSCALE"))
        assertNull(Cosmetics.titleName(null))
    }
}
