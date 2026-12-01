package com.example

import com.example.data.Fortifications
import com.example.data.PlayerEmpire
import com.example.data.Research
import com.example.data.ResearchBranch
import com.example.data.ResearchTier
import com.example.data.ResearchType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Mirrors research_nodes and the helpers in supabase part 50. */
class ResearchTreeTest {
    private val nodes = ResearchType.entries.filter { !it.isLegacy }

    @Test fun catalogIsWellFormed() {
        assertEquals(121, nodes.size)
        nodes.forEach { r ->
            assertEquals(r.name, r.prereqs.size, r.prereqTypes.size)                    // every prereq exists
            val range = when (r.tier) { ResearchTier.TIER1 -> 1..5; ResearchTier.TIER2 -> 6..12; ResearchTier.TIER3 -> 13..20; ResearchTier.TIER4 -> 21..25 }
            assertTrue(r.name, r.reqAcademyN in range)
            assertTrue(r.name, r.col in 0..2 && r.maxLevel in 1..5)
            r.prereqTypes.forEach { (p, need) ->
                assertTrue(r.name, need in 1..p.maxLevel)
                if (p.branch == r.branch && p.tier == r.tier) assertTrue(r.name, p.row < r.row)   // lines go down the page
            }
        }
        ResearchBranch.entries.forEach { b ->
            (Research.tiersOf(b).map { Research.page(b, it) } + listOf(Research.page(b, null).filter { it.isLegacy })).forEach { page ->
                assertEquals(page.size, page.map { it.col to it.row }.toSet().size)        // no two share a spot
            }
        }
    }

    @Test fun powerPerTier() {
        fun maxed(list: List<ResearchType>) = PlayerEmpire(research = list.associate { it.name to it.maxLevel.toLong() })
        val t1 = nodes.filter { it.tier == ResearchTier.TIER1 && it.branch in setOf(ResearchBranch.DEVELOPMENT, ResearchBranch.ECONOMY, ResearchBranch.COMBAT) }
        assertEquals(17_050L, Research.power(maxed(t1)))
        assertEquals(1_248_550L, Research.power(maxed(nodes)))
        assertEquals(1000L, Research.power(PlayerEmpire(research = mapOf("SIGNAL_RUNNERS" to 1L))))
    }

    @Test fun capsSlotsAndStats() {
        val e = PlayerEmpire(keepLevel = 5, research = mapOf("SIGNAL_RUNNERS" to 1L, "SIGNAL_RUNNERS_II" to 1L, "BANNER_COMMAND_I" to 3L))
        assertEquals(3, Research.marchSlots(e))   // 1 + Signal Runners I and II
        assertEquals(1200L + 350L * 5 + 1500L, Research.marchCap(e))
        val d = PlayerEmpire(research = mapOf("SOVEREIGN_DOMINION" to 5L, "GRAND_ARCHITECTURE" to 2L, "MASTER_APOTHECARIES" to 4L))
        assertEquals(20.0, Research.stat(d, "def_global"), 1e-9)
        assertEquals(7.0, Research.stat(d, "research_speed"), 1e-9)
        assertEquals(20.0, Research.stat(d, "heal_speed"), 1e-9)
        assertEquals(400L + 1000L, Fortifications.beds(PlayerEmpire(research = mapOf("WARD_EXPANSION_I" to 2L))))
    }

    @Test fun troopTiersNeedDrills() {
        val e = PlayerEmpire(research = mapOf("T2_INFANTRY_DRILLS" to 1L, "T3_INFANTRY_DRILLS" to 1L, "T2_MAGE_DRILLS" to 1L))
        assertTrue(Research.tierResearched(e, "pikemen", 3))
        assertFalse(Research.tierResearched(e, "infantry", 4))
        assertTrue(Research.tierResearched(e, "mages", 2))
        assertFalse(Research.tierResearched(e, "archers", 2))
        assertTrue(Research.tierResearched(e, "archers", 5))   // tier V only needs the building
    }
}
