package com.example

import com.example.data.BuildingStats
import com.example.data.BuildingType
import org.junit.Assert.assertEquals
import org.junit.Test

class BuildingStatsTest {
    @Test
    fun `every building has a power row and the right column count`() {
        BuildingType.entries.forEach { b ->
            (1L..25L).forEach { lv ->
                assertEquals(BuildingStats.columns(b).size, BuildingStats.values(b, lv).size)
            }
            assert(BuildingStats.bonuses(b, 1L).last().label == "Power")
        }
    }

    @Test
    fun `numbers match the server`() {
        assertEquals(listOf(10L, 11L), BuildingStats.values(BuildingType.KEEP, 10L))        // +1% defender health a level, cap keep + 1
        assertEquals(listOf(36L), BuildingStats.values(BuildingType.BARRACKS, 10L))         // (10 - 1) * 4 %
        assertEquals(listOf(55L), BuildingStats.values(BuildingType.STABLES, 25L))          // capped at 55 %
        assertEquals(listOf(56000L), BuildingStats.values(BuildingType.FARM, 10L))          // 6,000 + 10 * 5,000 a real hour
        assertEquals(4500L, BuildingStats.power(BuildingType.KEEP, 10L))
    }

    @Test
    fun `bonus shows what the next level adds`() {
        val farm = BuildingStats.bonuses(BuildingType.FARM, 1L).first()
        assertEquals("+11,000", farm.now)
        assertEquals("+5,000", farm.nextGain)
        assertEquals(null, BuildingStats.bonuses(BuildingType.FARM, 25L).first().nextGain)
    }

    @Test
    fun `info lists what each level unlocks`() {
        assertEquals("Train Ironwall Pikemen", BuildingStats.unlocksAt(BuildingType.BARRACKS, 3L))
        assert(BuildingStats.unlocksAt(BuildingType.ARCHERY, 10L).contains("Tier III Ashbowmen"))
        assert(BuildingStats.unlocksAt(BuildingType.KEEP, 5L).contains("Train Emberveil Mages"))
        assertEquals("Boiling Pitch Cauldrons", BuildingStats.unlocksAt(BuildingType.WALL, 4L))
        assert(BuildingStats.unlocksAt(BuildingType.ACADEMY, 5L).startsWith("Advanced Research"))
        assertEquals("", BuildingStats.unlocksAt(BuildingType.FARM, 5L))
        assertEquals(10L, BuildingStats.nextUnlock(BuildingType.ARCHERY, 5L)?.level)
        assert(BuildingStats.unlocks(BuildingType.FORGE).any { it.text == "Sovereign Talisman" && it.level == 22L })
        assert(BuildingStats.bonuses(BuildingType.WALL, 1L).any { it.label == "Next unlock" })
    }

    @Test
    fun `wall shows its battle hit points`() {
        assertEquals(listOf(7500L, 750L), BuildingStats.values(BuildingType.WALL, 5L))
        assertEquals("7,500", BuildingStats.format(BuildingType.WALL, 0, 7500L))
    }
}
