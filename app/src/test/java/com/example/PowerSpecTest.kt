package com.example

import com.example.data.BuildingType
import com.example.data.PowerSpec
import com.example.data.TroopRoster
import com.example.data.TroopType
import org.junit.Assert.assertEquals
import org.junit.Test

/** The power spec lock (part 62). */
class PowerSpecTest {
    @Test fun troops() {
        assertEquals(36L, TroopRoster.of(TroopType.INFANTRY, 2).power)
        assertEquals(56L, TroopRoster.of(TroopType.ARCHERS, 3).power)
        assertEquals(159L, TroopRoster.of(TroopType.SIEGE, 4).power)
        assertEquals(123L, PowerSpec.troop(TroopType.MAGES, 4))
    }

    @Test fun trapsDoublePerTier() {
        assertEquals(listOf(2L, 4L, 8L, 16L), (1..4).map { PowerSpec.trap(it) })
        assertEquals(1_476_000L, 92_250L * PowerSpec.trap(4))
    }

    @Test fun buildingsFollowTheCastleCurve() {
        assertEquals(225_000L, PowerSpec.building(BuildingType.KEEP, 25))
        assertEquals(146_250L, PowerSpec.building(BuildingType.WALL, 25))
        assertEquals(101_250L, PowerSpec.building(BuildingType.EMBASSY, 25))
        assertEquals(78_750L, PowerSpec.building(BuildingType.FORGE, 25))
        assertEquals(49_500L, PowerSpec.building(BuildingType.DRILL, 25))
        assertEquals(31_500L, PowerSpec.building(BuildingType.MINT, 25))
        assertEquals(0L, PowerSpec.building(BuildingType.MAGE_SPIRE, 0))
        // one of each building in this game at Lv 25
        assertEquals(1_653_750L + 78_750L, BuildingType.entries.sumOf { PowerSpec.building(it, 25) })   // + the Command Sanctum (part 135)
    }
}
