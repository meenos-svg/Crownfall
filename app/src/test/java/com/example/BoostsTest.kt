package com.example

import com.example.data.Boosts
import com.example.data.GemItem
import com.example.data.GemShop
import com.example.data.PlayerEmpire
import com.example.data.Research
import com.example.data.ResearchType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Part 139: Production and Training Boost items. */
class BoostsTest {
    private val now = System.currentTimeMillis()

    @Test fun boostsAddOnTopWhileRunning() {
        val base = PlayerEmpire()
        val on = base.copy(prodBoostUntilMs = now + 3_600_000L, trainBoostUntilMs = now + 3_600_000L)
        val off = base.copy(prodBoostUntilMs = now - 1_000L, trainBoostUntilMs = now - 1_000L)
        assertEquals(Research.bonusPct(base, ResearchType.FOOD_YIELD) + 25, Research.bonusPct(on, ResearchType.FOOD_YIELD))
        assertEquals(Research.bonusPct(base, ResearchType.GOLD_YIELD) + 25, Research.bonusPct(on, ResearchType.GOLD_YIELD))
        assertEquals(Research.bonusPct(base, ResearchType.DRILL_DOCTRINE) + 30, Research.bonusPct(on, ResearchType.DRILL_DOCTRINE))
        assertEquals(Research.bonusPct(base, ResearchType.FOOD_YIELD), Research.bonusPct(off, ResearchType.FOOD_YIELD))
        assertEquals(0L, Boosts.trainPct(off))
    }

    @Test fun shopItemsAndBuffStrip() {
        assertEquals(listOf(400L, 2_000L, 600L, 3_000L),
            listOf(GemItem.PROD_BOOST_1D, GemItem.PROD_BOOST_7D, GemItem.TRAIN_BOOST_1D, GemItem.TRAIN_BOOST_7D).map { it.gems })
        assertTrue(GemItem.PROD_BOOST_7D.stockable)
        assertNull(GemShop.blocker(PlayerEmpire(gems = 5_000), GemItem.TRAIN_BOOST_7D, now))
        val e = PlayerEmpire(prodBoostUntilMs = now + 60_000L)
        assertTrue(GemShop.activeBuffs(e, now).any { it.contains("+25% production") })
    }
}
