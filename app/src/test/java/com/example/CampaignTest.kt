package com.example

import com.example.data.Campaign
import org.junit.Assert.assertEquals
import org.junit.Test

class CampaignTest {
    @Test
    fun `stages match the server`() {
        // server: 1 -> 1500, 5 -> 4320, 10 -> 11675, 20 -> 85285, 30 -> 622974
        assertEquals(1500L, Campaign.enemyPower(1)); assertEquals(4320L, Campaign.enemyPower(5))
        assertEquals(11675L, Campaign.enemyPower(10)); assertEquals(85285L, Campaign.enemyPower(20))
        assertEquals(622974L, Campaign.enemyPower(30))
        assertEquals("The Obsidian King", Campaign.name(30))
        assertEquals(300L, Campaign.reward(1).gold); assertEquals(3000L, Campaign.reward(5).gold); assertEquals(2L, Campaign.reward(5).hourglasses)
    }
}
