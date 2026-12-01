package com.example

import com.example.data.Army
import com.example.data.GameCatalog
import com.example.data.TroopRoster
import com.example.data.PlayerEmpire
import com.example.data.TroopTiers
import com.example.data.TroopType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class TroopTiersTest {
    @Test
    fun `tiered training cost matches the server`() {
        // cf_troop_stats: T1 Militia 45 Food, T2 Heavy Infantry 110 Food, T4 Archmage 110 Gold
        assertEquals(1100L, GameCatalog.trainingCost(TroopType.INFANTRY, 10, 2).food)
        assertEquals(450L, GameCatalog.trainingCost(TroopType.INFANTRY, 10).food)
        assertEquals(1100L, GameCatalog.trainingCost(TroopType.MAGES, 10, 4).gold)
        // 10 Militia at Barracks 10: 4 s x 10 / 1.10 = 36.4 -> 37 s (start_troop_training, part 56)
        assertEquals(37_000L, GameCatalog.trainingDurationMs(TroopType.INFANTRY, 10, 10))
    }

    @Test
    fun `tiers raise power`() {
        val e = PlayerEmpire(infantry = 979, cavalry = 0, archers = 0, siege = 0)
        assertEquals(979L * 17, e.garrisonPower())                                         // Militia: power 17
        assertEquals(979L * 36, e.copy(troopTiers = mapOf("infantry" to 2L)).garrisonPower())   // Heavy Infantry: 36 (part 62)
    }

    @Test
    fun `promotion needs the building and resources`() {
        val rich = PlayerEmpire(food = 9_000_000, timber = 9_000_000, stone = 9_000_000, gold = 9_000_000)
        assertNotNull(TroopTiers.promoteBlocker(rich, TroopType.INFANTRY))           // barracks 1
        assertNotNull(TroopTiers.promoteBlocker(rich.copy(barracksLevel = 6), TroopType.INFANTRY))   // no drills yet
        assertNotNull(TroopTiers.promoteBlocker(rich.copy(barracksLevel = 5, research = mapOf("T2_INFANTRY_DRILLS" to 1L)), TroopType.INFANTRY))
        assertNull(TroopTiers.promoteBlocker(rich.copy(barracksLevel = 6, research = mapOf("T2_INFANTRY_DRILLS" to 1L)), TroopType.INFANTRY))
        assertEquals(54_000L, TroopTiers.promoteCost(TroopType.INFANTRY, 2).food)       // 45 x 300 x 2²
        assertNotNull(TroopTiers.promoteBlocker(rich, TroopType.PIKEMEN))
    }

    @Test
    fun `roster speed load and power`() {
        val e = PlayerEmpire(troopTiers = mapOf("cavalry" to 3L))
        assertEquals(80, TroopRoster.armySpeed(e, Army(infantry = 10, siege = 1)))
        assertEquals(250, TroopRoster.armySpeed(e, Army(cavalry = 10)))
        assertEquals(10L * 14 + 2 * 28, TroopRoster.armyLoad(PlayerEmpire(), Army(infantry = 10, siege = 2)))
        assertEquals(143L, TroopRoster.of(TroopType.CAVALRY, 4).power)
        assertEquals(TroopRoster.of(TroopType.INFANTRY, 2), TroopRoster.of(TroopType.PIKEMEN, 2))
        assertEquals(15_000L, TroopRoster.travelMs(10_000L, PlayerEmpire(), Army(siege = 1)))   // 120 / 80
    }
}
