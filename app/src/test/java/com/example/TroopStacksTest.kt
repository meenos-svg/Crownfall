package com.example

import com.example.data.PlayerEmpire
import com.example.data.TroopTiers
import com.example.data.TroopType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TroopStacksTest {
    @Test fun `stacks are read per tier`() {
        val e = PlayerEmpire(infantry = 1500, troopTiers = mapOf("infantry" to 4L),
            troopStacks = mapOf("infantry" to mapOf("1" to 300L, "4" to 1200L, "9" to 5L, "2" to 0L)))
        assertEquals(mapOf(1 to 300L, 4 to 1200L), TroopTiers.stacks(e, TroopType.INFANTRY))
        assertEquals("T4 1,200 · T1 300", TroopTiers.breakdown(e, TroopType.INFANTRY))
    }

    @Test fun `older rows count as the current tier`() {
        val e = PlayerEmpire(cavalry = 40, troopTiers = mapOf("cavalry" to 3L))
        assertEquals(mapOf(3 to 40L), TroopTiers.stacks(e, TroopType.CAVALRY))
        assertTrue(TroopTiers.stacks(PlayerEmpire(cavalry = 0), TroopType.CAVALRY).isEmpty())
    }
}
