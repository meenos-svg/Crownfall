package com.example

import com.example.data.Alliance
import com.example.ui.AllianceLevel
import org.junit.Assert.assertEquals
import org.junit.Test

class AllianceLevelTest {
    @Test
    fun `alliance level counts every tech level`() {
        assertEquals(0, AllianceLevel.of(Alliance()))
        assertEquals(7, AllianceLevel.of(Alliance(techMarchLevel = 2, techYieldLevel = 3, techAttackLevel = 1, techDefenseLevel = 1)))
        assertEquals(40, AllianceLevel.of(Alliance(techMarchLevel = 10, techYieldLevel = 10, techAttackLevel = 10, techDefenseLevel = 10)))
    }
}
