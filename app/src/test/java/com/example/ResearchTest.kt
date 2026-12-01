package com.example

import com.example.data.GameCatalog
import com.example.data.PlayerEmpire
import com.example.data.Research
import com.example.data.ResearchType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ResearchTest {
    @Test
    fun `cost and time match the server`() {
        // cf_research_cost('FOOD_YIELD', 1): 300/300/200/150, 20 s; tier 2 level 3: x3 x2.2
        val c = Research.cost(ResearchType.FOOD_YIELD, 1)
        assertEquals(300L, c.food); assertEquals(150L, c.gold)
        assertEquals(20_000L, Research.durationMs(ResearchType.FOOD_YIELD, 1))
        assertEquals(1980L, Research.cost(ResearchType.CARTOGRAPHY, 3).food)
        assertEquals(80_000L, Research.durationMs(ResearchType.CARTOGRAPHY, 3))
    }

    @Test
    fun `research adds to production`() {
        val base = PlayerEmpire(farmLevel = 10L)
        val boosted = base.copy(research = mapOf("FOOD_YIELD" to 4L))
        assertEquals(56000L, GameCatalog.hourlyRates(base, null).food)
        assertEquals(67200L, GameCatalog.hourlyRates(boosted, null).food)   // +20 %
    }

    @Test
    fun `tiers need the academy`() {
        val e = PlayerEmpire(academyLevel = 4L, food = 1_000_000, timber = 1_000_000, stone = 1_000_000, gold = 1_000_000)
        assertNotNull(Research.blocker(e, ResearchType.CARTOGRAPHY))
        assertNull(Research.blocker(e, ResearchType.MASONRY))
        assertNotNull(Research.blocker(e.copy(research = mapOf("MASONRY" to 4L)), ResearchType.MASONRY))
    }
}
