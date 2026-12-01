package com.example

import com.example.data.GameCatalog
import com.example.data.PlayerEmpire
import com.example.data.Research
import com.example.data.ResearchType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Mirrors cf_node_cost, start_research and cf_research_bonus (supabase part 50). */
class ResearchTest {
    private val rich = PlayerEmpire(food = 1_000_000_000, timber = 1_000_000_000, stone = 1_000_000_000, gold = 1_000_000_000)

    @Test
    fun `cost and time match the server`() {
        // Tier I grows x1.45 a level, Tier II x1.50
        val c = Research.cost(ResearchType.MASONRY_TOOLS, 3)
        assertEquals(3154L, c.food); assertEquals(3154L, c.timber); assertEquals(0L, c.stone)
        assertEquals(126_000L, Research.durationMs(ResearchType.MASONRY_TOOLS, 3))
        val c2 = Research.cost(ResearchType.MASONRY_TOOLS_II, 5)
        assertEquals(91125L, c2.food); assertEquals(25313L, c2.stone)
        assertEquals(2_430_000L, Research.durationMs(ResearchType.MASONRY_TOOLS_II, 5))
        // Mastery researches keep the old formula
        assertEquals(1980L, Research.cost(ResearchType.WEAPON_FORGING, 3).food)
        assertEquals(80_000L, Research.durationMs(ResearchType.WEAPON_FORGING, 3))
    }

    @Test
    fun `research speed cuts the time`() {
        // Academy passive +1% a level (part 56); Drafting Tables 3 (+6%): 480 s x 0.88 = 422.4 -> 423 s
        val e = rich.copy(academyLevel = 6, research = mapOf("DRAFTING_TABLES" to 3L))
        assertEquals(12.0, Research.speedPct(e), 1e-9)
        assertEquals(423_000L, Research.timeMs(e, ResearchType.MASONRY_TOOLS_II, 1))
        assertEquals(25.0, Research.speedPct(PlayerEmpire(academyLevel = 25)), 1e-9)
        assertEquals(60_000L, Research.timeMs(rich, ResearchType.MASONRY_TOOLS, 1))   // 59.4 s -> 60 s
    }

    @Test
    fun `research adds to production`() {
        val base = PlayerEmpire(farmLevel = 10L)
        assertEquals(6500L, GameCatalog.hourlyRates(base, null).food)                                                   // Farm Lv 10 (part 56)
        assertEquals(7800L, GameCatalog.hourlyRates(base.copy(research = mapOf("FOOD_YIELD" to 4L)), null).food)        // old +20%
        assertEquals(7475L, GameCatalog.hourlyRates(base.copy(research = mapOf("CROP_ROTATION_I" to 3L)), null).food)   // +15%
    }

    @Test
    fun `academy prereqs and the tier two gate`() {
        assertNull(Research.blocker(rich, ResearchType.MASONRY_TOOLS))
        assertTrue(Research.blocker(rich, ResearchType.FIELD_TRIAGE)!!.contains("Academy Lv 2"))
        assertTrue(Research.blocker(rich.copy(academyLevel = 2), ResearchType.FIELD_TRIAGE)!!.contains("Masonry Tools"))
        assertNull(Research.blocker(rich.copy(academyLevel = 2, research = mapOf("MASONRY_TOOLS" to 1L)), ResearchType.FIELD_TRIAGE))

        val t2 = rich.copy(academyLevel = 6, research = mapOf("MASONRY_TOOLS" to 3L))
        assertTrue(Research.blocker(t2, ResearchType.MASONRY_TOOLS_II)!!.contains("Banner Command"))
        val open = t2.copy(research = t2.research + mapOf("BANNER_COMMAND_I" to 1L, "SIGNAL_RUNNERS" to 1L))
        assertNull(Research.blocker(open, ResearchType.MASONRY_TOOLS_II))
        assertNotNull(Research.blocker(open, ResearchType.MASONRY))   // retired
        assertNotNull(Research.blocker(rich.copy(research = mapOf("MASONRY_TOOLS" to 3L)), ResearchType.MASONRY_TOOLS))   // maxed
    }
}
