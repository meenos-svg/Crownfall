package com.example

import com.example.data.BuildingType
import com.example.data.Fortifications
import com.example.data.GameCatalog
import com.example.data.PlayerEmpire
import com.example.data.Plots
import com.example.data.TroopType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Part 75: several plots of one building. */
class PlotsTest {
    @Test fun keysAndNames() {
        assertEquals("FARM3", Plots.key(BuildingType.FARM, 3))
        assertEquals(BuildingType.HOSPITAL to 2, Plots.parse("HOSPITAL2"))
        assertEquals(BuildingType.KEEP to 1, Plots.parse("KEEP"))
        assertNull(Plots.parse("KEEP2")); assertNull(Plots.parse("FARM5"))
        assertEquals("Field Hospital 4", Plots.name("HOSPITAL4"))
    }

    @Test fun unlocksByCastle() {
        assertEquals(10L, Plots.unlockCastle(BuildingType.FARM, 2))
        assertEquals(12L, Plots.unlockCastle(BuildingType.MINT, 2))
        assertEquals(20L, Plots.unlockCastle(BuildingType.DRILL, 4))
        val e = PlayerEmpire(keepLevel = 12, food = 1_000_000_000, timber = 1_000_000_000, stone = 1_000_000_000, gold = 1_000_000_000)
        assertNull(Plots.blocker(e, BuildingType.FARM, 2, 0L))
        assertEquals("Opens at Castle Lv 15", Plots.blocker(e, BuildingType.FARM, 3, 0L))
    }

    @Test fun extraPlotsAddUp() {
        val one = PlayerEmpire(keepLevel = 20, hospitalLevel = 10, drillLevel = 10, farmLevel = 10)
        val two = one.copy(plots = mapOf("HOSPITAL2" to 10L, "DRILL2" to 10L, "FARM2" to 10L))
        assertEquals(2 * Fortifications.beds(10L), Fortifications.beds(two) - (Fortifications.beds(one) - Fortifications.beds(10L)))
        assertEquals(GameCatalog.drillBonus(10L), GameCatalog.trainBatchCap(two, TroopType.INFANTRY) - GameCatalog.trainBatchCap(one, TroopType.INFANTRY))
        assertTrue(GameCatalog.hourlyRates(two, null).food > GameCatalog.hourlyRates(one, null).food)
        assertEquals(2, Plots.atLeast(two.copy(plots = mapOf("FARM2" to 25L, "FARM3" to 25L)), BuildingType.FARM, 25L))
    }
}
