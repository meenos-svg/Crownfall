package com.example

import com.example.data.BuildingType
import com.example.data.Fortifications
import com.example.data.PlayerEmpire
import com.example.data.TrapType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class FortificationsTest {
    private val rich = PlayerEmpire(food = 1_000_000, timber = 1_000_000, stone = 1_000_000, gold = 1_000_000)

    @Test
    fun `beds and trap room match the server`() {
        assertEquals(800L, Fortifications.beds(2))
        assertEquals(750L, Fortifications.trapCapacity(5))
        assertEquals(5L * 120 + 100 * 14 + 50 * 20, Fortifications.baseDefense(PlayerEmpire(wallLevel = 5, traps = mapOf("SPIKES" to 100L, "OIL" to 50L))))
    }

    @Test
    fun `traps unlock with the wall and fit its capacity`() {
        assertNotNull(Fortifications.trapBlocker(rich, TrapType.OIL, 10))
        assertNull(Fortifications.trapBlocker(rich.copy(wallLevel = 4), TrapType.OIL, 10))
        assertNotNull(Fortifications.trapBlocker(rich, TrapType.SPIKES, 151))
        assertEquals(150L, Fortifications.maxTraps(rich, TrapType.SPIKES))
    }

    @Test
    fun `new buildings and traps count toward power`() {
        val base = PlayerEmpire()
        assertEquals(base.computeTotalPower() + 160 + 30, base.copy(wallLevel = 2, traps = mapOf("SPIKES" to 10L)).computeTotalPower())
        assertEquals(3L, base.copy(hospitalLevel = 3).buildingLevel(BuildingType.HOSPITAL))
    }
}
