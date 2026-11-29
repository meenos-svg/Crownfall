package com.example

import com.example.data.BuildingType
import com.example.data.Fortifications
import com.example.data.PlayerEmpire
import org.junit.Assert.assertEquals
import org.junit.Test

class StorehouseTest {
    @Test
    fun `safe amounts match the server`() {
        // server: 1 -> 5000, 5 -> 14281, 10 -> 53022, 20 -> 730960, 25 -> 2714004
        assertEquals(5000L, Fortifications.storehouseSafe(1)); assertEquals(14281L, Fortifications.storehouseSafe(5))
        assertEquals(53022L, Fortifications.storehouseSafe(10)); assertEquals(730960L, Fortifications.storehouseSafe(20))
        assertEquals(2714004L, Fortifications.storehouseSafe(25))
        assertEquals(4L, PlayerEmpire(storehouseLevel = 4).buildingLevel(BuildingType.STOREHOUSE))
    }
}
