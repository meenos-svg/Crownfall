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
        assertEquals(1900L, Fortifications.beds(2))
        assertEquals(2500L, Fortifications.trapCapacity(5))
        assertEquals(2500L, Fortifications.trapCapacity(PlayerEmpire(wallLevel = 5, siegeLevel = 3)))   // the Wall's row (part 56)
        assertEquals(5L * 120 + 100 * 14 + 50 * 17, Fortifications.baseDefense(PlayerEmpire(wallLevel = 5, traps = mapOf("SPIKE_STAKES" to 100L, "PITCH_POTS" to 50L))))
    }

    @Test
    fun `traps unlock with the wall and fit its capacity`() {
        assertNotNull(Fortifications.trapBlocker(rich, TrapType.PITCH_POTS, 10))                         // wall 1
        assertNotNull(Fortifications.trapBlocker(rich.copy(wallLevel = 3), TrapType.PITCH_POTS, 10))    // workshop 1
        assertNull(Fortifications.trapBlocker(rich.copy(wallLevel = 3, siegeLevel = 3), TrapType.PITCH_POTS, 10))
        assertNotNull(Fortifications.trapBlocker(rich, TrapType.SPIKE_STAKES, 501))                     // Wall Lv 1: 500 room
        assertEquals(500L, Fortifications.maxTraps(rich, TrapType.SPIKE_STAKES))
        assertNotNull(Fortifications.trapBlocker(rich.copy(trapKey = "SPIKE_STAKES", trapQty = 5), TrapType.SPIKE_STAKES, 1))   // queue busy
        assertEquals(30L, Fortifications.trapSeconds(rich, TrapType.SPIKE_STAKES, 10))
        assertEquals(16L, TrapType.HELLFIRE_BRAZIER.power)
        assertEquals(TrapType.SPIKE_STAKES, TrapType.fromRaw("SPIKES"))
    }

    @Test
    fun `new buildings and traps count toward power`() {
        val base = PlayerEmpire()
        assertEquals(base.computeTotalPower() + 78 + 20,   // wall 130 -> 208, 10 T1 traps x 2 (part 62)
            base.copy(wallLevel = 2, traps = mapOf("SPIKE_STAKES" to 10L)).computeTotalPower())
        assertEquals(3L, base.copy(hospitalLevel = 3).buildingLevel(BuildingType.HOSPITAL))
    }
}
