package com.example

import com.example.data.BuildingType
import com.example.data.Fortifications
import com.example.data.PlayerEmpire
import org.junit.Assert.assertEquals
import org.junit.Test

class StorehouseTest {
    @Test
    fun `safe amounts match the server`() {
        // server (part 56): food & timber 50,000 at Lv 1 -> 2,500,000 at Lv 25
        assertEquals(50_000L, Fortifications.storehouseSafe(1)); assertEquals(96_000L, Fortifications.storehouseSafe(5))
        assertEquals(217_000L, Fortifications.storehouseSafe(10)); assertEquals(1_110_000L, Fortifications.storehouseSafe(20))
        assertEquals(2_500_000L, Fortifications.storehouseSafe(25))
        assertEquals(4L, PlayerEmpire(storehouseLevel = 4).buildingLevel(BuildingType.STOREHOUSE))
    }
}
