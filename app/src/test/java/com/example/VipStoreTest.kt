package com.example

import com.example.data.PlayerEmpire
import com.example.data.VipItem
import com.example.data.VipStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VipStoreTest {
    private val now = 1_000_000_000L
    private val vip4 = PlayerEmpire(vipPoints = 5_000, vipUntilMs = now + 3_600_000L, gold = 500_000)

    @Test
    fun `store only opens with VIP running`() {
        assertEquals("VIP inactive", VipStore.blocker(vip4.copy(vipUntilMs = now - 1), VipItem.HOURGLASS, 0, now))
        assertNull(VipStore.blocker(vip4, VipItem.HOURGLASS, 0, now))
    }

    @Test
    fun `levels, daily limits and price`() {
        assertEquals(4, VipItem.HOURGLASS.daily(4))            // 2 + 4/2, same as the server
        assertEquals("Sold out today", VipStore.blocker(vip4, VipItem.HOURGLASS, 4, now))
        assertEquals("Unlocks at VIP 6", VipStore.blocker(vip4, VipItem.ELITE_RIDERS, 0, now))
        assertEquals("Need 35.0K Gold", VipStore.blocker(vip4.copy(gold = 100), VipItem.HOURGLASS_5, 0, now))
        assertEquals("No wounded", VipStore.blocker(vip4.copy(vipPoints = 9_000), VipItem.FIELD_SURGEON, 0, now))
    }
}
