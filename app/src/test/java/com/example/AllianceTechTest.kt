package com.example

import com.example.data.AllianceStats
import com.example.data.AllianceTab
import com.example.data.AllianceTechConfig
import com.example.data.DonationCard
import com.example.data.DonationResult
import com.example.data.TacticalReport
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
    @Test fun theTreeMatchesTheSpec() {
        val nodes = AllianceTechConfig.NODES
        assertEquals(36, nodes.size)
        assertEquals(listOf(8, 8, 12, 8), AllianceTab.entries.map { t -> nodes.count { it.tab == t } })
        assertEquals(36, nodes.map { it.id }.distinct().size)
        // every prereq is a real node in the same tree, and no node needs itself
        nodes.forEach { n -> n.prereqs.forEach { (id, lv) -> assertTrue("${n.id} -> $id", id in AllianceTechConfig.byId && id != n.id && lv >= 1) } }
        // member cap tops out at 50 + 50 + 20 = 120
        assertEquals(70.0, nodes.filter { "alliance_member_cap_flat" in it.stats }.sumOf { it.stats.getValue("alliance_member_cap_flat") * it.maxLevel }, 0.001)
        assertEquals(15.0, AllianceTechConfig.byId.getValue("all_cavalry_lances").statsAt(15).getValue("cavalry_atk_pct"), 0.001)
    }

    @Test fun pointsAndTimersCurve() {
        val g = AllianceTechConfig.byId.getValue("all_great_alliance")
        // same numbers as the server (part 117 test): 2,000 / 2,700 / 29,800 and 1,800 s / 19,088 s
        assertEquals(2_000L, g.requiredPoints(1)); assertEquals(2_700L, g.requiredPoints(2)); assertEquals(29_800L, g.requiredPoints(10))
        assertEquals(1_800L, g.researchSeconds(1)); assertEquals(19_088L, g.researchSeconds(10))
    }

    @Test fun parsesTheServerState() {
        val o = Json.parseToJsonElement("""{"honor_coins": 10600, "funds": 10600, "rank": 5, "can_research": true, "member_cap": 55,
            "recommended": "all_great_alliance", "slots": 1, "reward_pct": 0,
            "cooldown": {"left": 3600, "locked": false, "cap": 14400, "step": 1200, "clear_gems": 60},
            "cards": [{"res": "FOOD", "card": 1, "free": true, "amount": 10000, "points": 100}, {"res": "STONE", "card": 2, "amount": 18000, "points": 400},
                      {"card": 3, "gems": 70, "points": 1000}],
            "sheet": {"cavalry_atk_pct": 10, "march_cap_flat": 3000},
            "nodes": [{"xp": 2000, "max": 10, "need": 2000, "secs": 1800, "node": "all_great_alliance", "level": 0, "unlocked": true, "research_ends": null},
                      {"xp": 1300, "max": 10, "need": 2500, "secs": 2400, "node": "all_helping_hands", "level": 0, "unlocked": false, "research_ends": null},
                      {"xp": 0, "max": 1, "need": null, "secs": null, "node": "all_secondary_council", "level": 1, "unlocked": true, "research_ends": null},
                      {"xp": 0, "max": 9, "need": 1, "node": "OLD_NODE", "level": 0}]}""") as JsonObject
        val s = AllianceTechState.parse(o, nowMs = 1_000_000)
        assertEquals(3, s.nodes.size)   // unknown nodes are skipped
        assertEquals(10_600L, s.funds); assertEquals("all_great_alliance", s.recommended); assertTrue(s.canResearch)
        val g = s.node("all_great_alliance")!!
        assertTrue(g.full); assertEquals(5, g.stars)
        val h = s.node("all_helping_hands")!!
        assertEquals(2, h.stars)   // 1,300 / 2,500 = 52% -> 2 of 5 sub-stars
        assertEquals(listOf("Great Alliance I Lv 2"), h.missing(s.levels))
        assertTrue(s.node("all_secondary_council")!!.maxed)
        assertTrue(s.cards[0].free); assertEquals(70L, s.cards[2].gems)
        // the cooldown counts down locally between loads
        assertEquals(3_600L, s.cooldownLeft(1_000_000)); assertEquals(3_540L, s.cooldownLeft(1_060_000))
        assertEquals(10.0, s.sheet["cavalry_atk_pct"]!!, 0.001)
    }

    @Test fun donationResultsAndCards() {
        val r = DonationResult.parse("all_great_alliance", Json.parseToJsonElement("""{"mult": 5, "points": 500, "honor": 500, "funds": 500, "locked": false}""") as JsonObject)
        assertEquals("CRIT!! x5", r.title); assertEquals(500L, r.honor)
        val e = PlayerEmpire(food = 5_000, gems = 60)
        assertTrue(DonationCard(1, "FOOD", 10_000, free = true, gems = 0, points = 100).affordable(e))
        assertTrue(!DonationCard(1, "FOOD", 10_000, free = false, gems = 0, points = 100).affordable(e))
        assertTrue(!DonationCard(3, null, 0, false, gems = 70, points = 1000).affordable(e))
    }

    @Test fun statLabelsAndReportLines() {
        assertEquals("Cavalry ATK", AllianceStats.label("cavalry_atk_pct"))
        assertEquals("+15%", AllianceStats.format("cavalry_atk_pct", 15.0))
        assertEquals("-15%", AllianceStats.format("upkeep_reduction_pct", 15.0))
        assertEquals("+300s", AllianceStats.format("alliance_help_sec_flat", 300.0))
        assertEquals("+10,000", AllianceStats.format("march_cap_flat", 10_000.0))
        val lines = TacticalReport.allianceTechLines(mapOf("cavalry_atk_pct" to 10.0, "march_cap_flat" to 3000.0), mapOf("infantry_def_pct" to 4.0))
        assertEquals(listOf("Infantry DEF", "Cavalry ATK"), lines.map { it.label })   // tree order, percents only
        assertEquals(4.0, lines[0].defender, 0.001)
    }

    @Test fun allianceShopPrices() {
        val e = PlayerEmpire(honorCoins = 20_000, coordX = 10, coordY = 10)
        assertEquals(25_000L, GemItem.SHIELD_8H.honor); assertNull(GemItem.SHIELD_3D.honor); assertNull(GemItem.SPEEDUP_8H.honor)
        assertNull(GemShop.blocker(e, GemItem.WAR_HORN_4H, 0, honor = true))
        assertEquals("Need 25.0K Honor Coins", GemShop.blocker(e, GemItem.SHIELD_8H, 0, honor = true))
        assertEquals("Gems only", GemShop.blocker(e, GemItem.SHIELD_3D, 0, honor = true))
    }
}
