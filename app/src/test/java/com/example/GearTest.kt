package com.example

import com.example.data.Gear
import com.example.data.GearSlot
import com.example.data.PlayerEmpire
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class GearTest {
    private val rich = PlayerEmpire(food = 9_000_000, timber = 9_000_000, stone = 9_000_000, gold = 9_000_000)

    @Test
    fun `forge levels match the server`() {
        assertNull(Gear.forgeBlocker(rich, GearSlot.WEAPON))
        assertNotNull(Gear.forgeBlocker(rich, GearSlot.HELM))                                  // needs Forge 2
        assertNotNull(Gear.forgeBlocker(rich.copy(gear = mapOf("WEAPON" to 1L)), GearSlot.WEAPON)) // Rare needs Forge 5
        assertNull(Gear.forgeBlocker(rich.copy(forgeLevel = 5, gear = mapOf("WEAPON" to 1L)), GearSlot.WEAPON))
    }

    @Test
    fun `bonuses, cost and power`() {
        val e = PlayerEmpire(gear = mapOf("WEAPON" to 2L, "RING" to 1L))
        assertEquals(3.0 * 1.75 + 1.0, Gear.attackPct(e), 1e-9)
        assertEquals(4.0, Gear.siegePct(e), 1e-9)
        assertEquals(Math.round(260 * 1.75 + 270), Gear.power(e))
        assertEquals(Math.round(1800 * 1.65), Gear.forgeCost(GearSlot.WEAPON, 2).timber)
        val base = PlayerEmpire()
        assertEquals(base.computeTotalPower() + 260 + 160, base.copy(forgeLevel = 2, gear = mapOf("WEAPON" to 1L)).computeTotalPower())
    }
}
