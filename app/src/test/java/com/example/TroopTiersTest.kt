package com.example

import com.example.data.GameCatalog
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
        // server: food 12 x 1.4 = 16.8 -> 17 per unit
        assertEquals(170L, GameCatalog.trainingCost(TroopType.INFANTRY, 10, 2).food)
        assertEquals(120L, GameCatalog.trainingCost(TroopType.INFANTRY, 10).food)
    }

    @Test
    fun `tiers raise power`() {
        val e = PlayerEmpire(infantry = 979, cavalry = 0, archers = 0, siege = 0)
        assertEquals(9790L, e.garrisonPower())
        assertEquals(Math.round(979 * 12.5), e.copy(troopTiers = mapOf("infantry" to 2L)).garrisonPower())
    }

    @Test
    fun `promotion needs the building and resources`() {
        val rich = PlayerEmpire(food = 9_000_000, timber = 9_000_000, stone = 9_000_000, gold = 9_000_000)
        assertNotNull(TroopTiers.promoteBlocker(rich, TroopType.INFANTRY))           // barracks 1
        assertNotNull(TroopTiers.promoteBlocker(rich.copy(barracksLevel = 5), TroopType.INFANTRY))   // no drills yet
        assertNull(TroopTiers.promoteBlocker(rich.copy(barracksLevel = 5, research = mapOf("T2_INFANTRY_DRILLS" to 1L)), TroopType.INFANTRY))
        assertEquals(14_400L, TroopTiers.promoteCost(TroopType.INFANTRY, 2).food)
    }
}
