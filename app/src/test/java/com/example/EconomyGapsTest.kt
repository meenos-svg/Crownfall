package com.example

import com.example.data.Gear
import com.example.data.GemItem
import com.example.data.PlayerEmpire
import com.example.data.Research
import com.example.data.ResearchType
import com.example.data.Speedups
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Part 73: typed speed-ups, fusion timers, auto-unpack for research. */
class EconomyGapsTest {
    @Test fun typedSpeedupsCountOnlyForTheirKind() {
        val e = PlayerEmpire(speedup5 = 0, speedup15 = 0, speedups = 0, typedSpeedups = mapOf("RESEARCH:60" to 2L, "RESEARCH:480" to 1L, "BUILD:5" to 1L))
        assertEquals(600L, Speedups.typedMinutes(e, "RESEARCH"))
        assertEquals(5L, Speedups.typedMinutes(e, "BUILD"))
        assertTrue(Speedups.any(e, "RESEARCH")); assertFalse(Speedups.any(e, "HEAL"))
        assertTrue(Speedups.any(e))
    }

    @Test fun typedSpeedupsAreAQuarterOff() {
        assertEquals(15L, GemItem.BUILD_SPEEDUP_5.gems); assertEquals(41L, GemItem.HEAL_SPEEDUP_15.gems)
        assertEquals(150L, GemItem.TRAIN_SPEEDUP_60.gems); assertEquals(1_050L, GemItem.RESEARCH_SPEEDUP_8H.gems)
        assertEquals(16, GemItem.entries.count { it.section == "Typed speed-ups" })
    }

    @Test fun fusionTakesTimeAndTheForgeCutsIt() {
        assertEquals(240L, Gear.fuseSecs(PlayerEmpire(forgeLevel = 10), 2, 1))        // 5 min - 20%
        assertEquals(7_200L, Gear.fuseSecs(PlayerEmpire(forgeLevel = 25), 5, 1))      // 4 h - 50%
        assertEquals(50L, Gear.fuseCutPct(PlayerEmpire(forgeLevel = 30)))
    }

    @Test fun researchCanOpenCratesForTheCost() {
        val r = ResearchType.CROP_ROTATION_I
        val broke = PlayerEmpire(academyLevel = 1, food = 0, timber = 0)
        assertEquals("Not enough resources", Research.blocker(broke, r))
        val bagged = broke.copy(bag = mapOf("timber:10000" to 1L, "food:10000" to 1L, "stone:5000" to 1L, "gold:2000" to 1L))
        assertNull(Research.blocker(bagged, r))
    }
}

/** Part 76: the extinguisher only sells while the city burns. */
class SmallGapsTest {
    @Test fun extinguisherNeedsAFire() {
        val e = PlayerEmpire(gems = 1_000)
        assertEquals("Your city isn't burning", com.example.data.GemShop.blocker(e, GemItem.EXTINGUISH, 1_000L))
        assertNull(com.example.data.GemShop.blocker(e.copy(fireUntilMs = 5_000L), GemItem.EXTINGUISH, 1_000L))
    }
}
