package com.example

import com.example.data.BuildingCurves
import com.example.data.BuildingType
import com.example.data.GameCatalog
import com.example.data.PlayerEmpire
import com.example.data.ResourceCost
import com.example.data.ResourceType
import com.example.data.TroopType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BuildingCurvesTest {
    @Test
    fun `milestone rows match the spec`() {
        assertEquals(ResourceCost(16_000_000, 16_000_000, 7_500_000, 1_800_000), BuildingCurves.cost(BuildingType.KEEP, 25))
        assertEquals(ResourceCost(160_000, 160_000, 45_000, 0), BuildingCurves.cost(BuildingType.KEEP, 10))
        assertEquals(ResourceCost(18_000, 18_000, 0, 0), BuildingCurves.cost(BuildingType.KEEP, 5))
        assertEquals(259_200L, BuildingCurves.baseSecs(BuildingType.KEEP, 25))                 // 72 h
        assertEquals(45L, BuildingCurves.baseSecs(BuildingType.KEEP, 2))
        assertEquals(ResourceCost(8_200_000, 8_200_000, 3_800_000, 850_000), BuildingCurves.cost(BuildingType.STABLES, 25))
        assertEquals(129_600L, BuildingCurves.baseSecs(BuildingType.HOSPITAL, 25))             // 36 h
        assertEquals(ResourceCost(3_200_000, 3_200_000, 1_400_000, 320_000), BuildingCurves.cost(BuildingType.FARM, 25))
        assertEquals(54_000L, BuildingCurves.baseSecs(BuildingType.MINT, 25))                  // 15 h
        // subordinates: the Castle row x 0.70 (Wall) and x 0.45 (Storehouse); timers x 0.75 / x 0.50
        assertEquals(11_200_000L, BuildingCurves.cost(BuildingType.WALL, 25).food)
        assertEquals(7_200_000L, BuildingCurves.cost(BuildingType.STOREHOUSE, 25).food)
        assertEquals(194_400L, BuildingCurves.baseSecs(BuildingType.WALL, 25))
        assertEquals(181_440L, BuildingCurves.baseSecs(BuildingType.ACADEMY, 25))
        // stone from Lv 7, gold from Lv 13
        assertEquals(0L, BuildingCurves.cost(BuildingType.KEEP, 6).stone)
        assertEquals(18_100L, BuildingCurves.cost(BuildingType.KEEP, 7).stone)
        assertEquals(0L, BuildingCurves.cost(BuildingType.KEEP, 12).gold)
        assertEquals(43_600L, BuildingCurves.cost(BuildingType.KEEP, 13).gold)
    }

    @Test
    fun `values by level`() {
        assertEquals(81_000L, BuildingCurves.marchBase(25)); assertEquals(5_000L, BuildingCurves.marchBase(1))
        assertEquals(45_000L, BuildingCurves.wardCap(25)); assertEquals(1_500L, BuildingCurves.wardCap(1))
        assertEquals(10L, BuildingCurves.maxHelps(1)); assertEquals(30L, BuildingCurves.maxHelps(25))
        assertEquals(1L, BuildingCurves.heroSlots(9)); assertEquals(2L, BuildingCurves.heroSlots(10)); assertEquals(3L, BuildingCurves.heroSlots(20))
        assertEquals(2_500_000L, BuildingCurves.vault(25, ResourceType.FOOD))
        assertEquals(1_000_000L, BuildingCurves.vault(25, ResourceType.STONE))
        assertEquals(250_000L, BuildingCurves.vault(25, ResourceType.GOLD))
        assertEquals(29_250L, BuildingCurves.plotOutput(ResourceType.STONE, 25))
        assertEquals(7_800L, BuildingCurves.plotOutput(ResourceType.GOLD, 25))
        assertEquals(72L, BuildingCurves.plotOutput(ResourceType.GOLD, 1))
    }

    @Test
    fun `the castle gates every building`() {
        val e = PlayerEmpire(keepLevel = 4, wallLevel = 3, barracksLevel = 4, academyLevel = 4, quarryLevel = 1,
            food = 1_000_000_000, timber = 1_000_000_000, stone = 1_000_000_000, gold = 1_000_000_000)
        assertEquals("Upgrade your Castle first (Lv 4)", GameCatalog.upgradeBlocker(e, BuildingType.ACADEMY))
        assertEquals("Opens at Castle Lv 5", GameCatalog.upgradeBlocker(e, BuildingType.QUARRY))
        assertEquals("Needs City Wall Lv 4", GameCatalog.upgradeBlocker(e, BuildingType.KEEP))
        assertNull(GameCatalog.upgradeBlocker(e, BuildingType.WALL))
        assertNull(GameCatalog.upgradeBlocker(e.copy(wallLevel = 4), BuildingType.KEEP))
        assertEquals("Needs Academy Lv 9, Stables Lv 9",
            GameCatalog.upgradeBlocker(e.copy(keepLevel = 9, wallLevel = 9), BuildingType.KEEP))
    }

    @Test
    fun `timers divide by speed`() {
        assertEquals(627_000L, GameCatalog.upgradeDurationMs(BuildingType.KEEP, 4, 15))        // ceil(720 s / 1.15)
        assertEquals(37_000L, GameCatalog.trainingDurationMs(TroopType.INFANTRY, 10, 10))       // ceil(10 x 4 s / 1.10)
        assertEquals(413L, GameCatalog.trainBatchCap(PlayerEmpire(mageSpireLevel = 10, drillLevel = 8), TroopType.MAGES))   // 350 + 250/4
    }

    @Test
    fun `quarry and mine wait for the castle`() {
        val e = PlayerEmpire(keepLevel = 4, quarryLevel = 3, mintLevel = 3)
        assertEquals(0L, GameCatalog.hourlyRates(e, null).stone)
        assertEquals(0L, GameCatalog.hourlyRates(e, null).gold)
        assertEquals(518L, GameCatalog.hourlyRates(e.copy(keepLevel = 5), null).stone)   // round(1,150 x 0.45)
    }
}
