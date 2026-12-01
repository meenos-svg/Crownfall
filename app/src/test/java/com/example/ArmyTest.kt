package com.example

import com.example.data.Army
import com.example.data.GameCatalog
import com.example.data.BuildingType
import com.example.data.PlayerEmpire
import com.example.data.TroopType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArmyTest {

    @Test
    fun `power matches the server's unit values`() {
        // Same numbers as cf_unit_power (T1 power, part 52); pikemen count as Militia
        val army = Army(infantry = 1, cavalry = 1, archers = 1, siege = 1, pikemen = 1, mages = 1)
        assertEquals(17L + 15 + 13 + 18 + 17 + 13, army.power)
        assertEquals(6L, army.units)
    }

    @Test
    fun `scaling keeps the mix`() {
        val half = Army(infantry = 100, pikemen = 40, mages = 10).scaled(0.5f)
        assertEquals(Army(infantry = 50, pikemen = 20, mages = 5), half)
    }

    @Test
    fun `json carries every troop type`() {
        val json = Army(pikemen = 3, mages = 2).toJson()
        assertEquals(setOf("infantry", "cavalry", "archers", "siege", "pikemen", "mages"), json.keys)
    }

    @Test
    fun `new units unlock at the right levels`() {
        val young = PlayerEmpire(barracksLevel = 25L, siegeLevel = 1L)
        assertFalse(TroopType.PIKEMEN.isUnlocked(young))          // retired
        assertTrue(TroopType.MAGES.isUnlocked(young))             // Academy 1
        assertFalse(TroopType.SIEGE.isUnlocked(young))            // Workshop 2
        assertTrue(TroopType.SIEGE.isUnlocked(young.copy(siegeLevel = 2L)))
        assertTrue(TroopType.INFANTRY.isUnlocked(young))
    }

    @Test
    fun `barracks trains infantry, the mage spire trains mages`() {
        assertEquals(listOf(TroopType.INFANTRY), GameCatalog.troopTypesFor(BuildingType.BARRACKS))
        assertEquals(listOf(TroopType.MAGES), GameCatalog.troopTypesFor(BuildingType.MAGE_SPIRE))
        assertEquals(emptyList<TroopType>(), GameCatalog.troopTypesFor(BuildingType.ACADEMY))
        assertEquals(emptyList<TroopType>(), GameCatalog.troopTypesFor(BuildingType.KEEP))
    }

    @Test
    fun `batch size comes from the hall plus a quarter of the drill grounds`() {
        // Same as cf_batch_cap (part 56)
        assertEquals(63L, GameCatalog.trainBatchCap(PlayerEmpire(drillLevel = 1L), TroopType.INFANTRY))      // 50 + 13
        assertEquals(350L + 88L, GameCatalog.trainBatchCap(PlayerEmpire(barracksLevel = 10L, drillLevel = 10L), TroopType.INFANTRY))
        assertEquals(2500L, GameCatalog.trainBatchCap(PlayerEmpire(stablesLevel = 25L, drillLevel = 25L), TroopType.CAVALRY))
    }
}
