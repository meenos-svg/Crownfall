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
        assertEquals(listOf(20_000L, 2L, 10L), BuildingStats.values(BuildingType.KEEP, 10L))     // march cap, hero slots, max building level
        assertEquals(listOf(10L, 350L), BuildingStats.values(BuildingType.BARRACKS, 10L))       // +1% speed a level, batch 350
        assertEquals(listOf(25L, 2000L), BuildingStats.values(BuildingType.MAGE_SPIRE, 25L))
        assertEquals(listOf(6500L, 65_000L), BuildingStats.values(BuildingType.FARM, 10L))      // per hour, 10 h store
        assertEquals(listOf(400_000L), BuildingStats.values(BuildingType.ALLIANCE_HALL, 25L))
        assertEquals(listOf(200_000L, 30L), BuildingStats.values(BuildingType.EMBASSY, 25L))
        assertEquals(11_000L, BuildingStats.power(BuildingType.KEEP, 10L))
        assertEquals(94_500L, BuildingStats.power(BuildingType.BARRACKS, 25L))
    }

    @Test
    fun `bonus shows what the next level adds`() {
        val farm = BuildingStats.bonuses(BuildingType.FARM, 1L).first()
        assertEquals("600", farm.now)
        assertEquals("+230", farm.nextGain)
        assertEquals(null, BuildingStats.bonuses(BuildingType.FARM, 25L).first().nextGain)
        assertEquals("+1%", BuildingStats.bonuses(BuildingType.ACADEMY, 3L).first().nextGain)
    }

    @Test
    fun `info lists what each level unlocks`() {
        assert(BuildingStats.unlocksAt(BuildingType.BARRACKS, 6L).startsWith("Tier II Heavy Infantry"))
        assert(BuildingStats.unlocksAt(BuildingType.ARCHERY, 14L).contains("Tier III Crossbowmen"))
        assert(BuildingStats.unlocksAt(BuildingType.MAGE_SPIRE, 1L).contains("Train Apprentice"))
        assert(BuildingStats.unlocksAt(BuildingType.SIEGE, 2L).contains("Train Catapult"))
        assertEquals("Pitch Pots", BuildingStats.unlocksAt(BuildingType.WALL, 3L))
        assert(BuildingStats.unlocksAt(BuildingType.ACADEMY, 6L).contains("Tier II Research"))
        assertEquals("", BuildingStats.unlocksAt(BuildingType.FARM, 5L))
        assertEquals("+1.5% Cavalry & Mage ATK", BuildingStats.unlocksAt(BuildingType.MINT, 25L))
        assert(BuildingStats.unlocksAt(BuildingType.KEEP, 10L).contains("2nd March Hero slot"))
        assertEquals(7L, BuildingStats.nextUnlock(BuildingType.ARCHERY, 5L)?.level)
        assertEquals(emptyList<com.example.data.BuildingUnlock>(), BuildingStats.unlocks(BuildingType.FORGE))   // gear grades unlock with the Lord level (part 55)
        assert(BuildingStats.bonuses(BuildingType.WALL, 1L).any { it.label == "Next unlock" })
    }

    @Test
    fun `wall shows its battle hit points`() {
        assertEquals(listOf(10_000L, 2500L), BuildingStats.values(BuildingType.WALL, 5L))
        assertEquals(listOf(500_000L, 45_000L), BuildingStats.values(BuildingType.WALL, 25L))
        assertEquals("10,000", BuildingStats.format(BuildingType.WALL, 0, 10_000L))
    }
}
