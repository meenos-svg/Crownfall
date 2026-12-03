package com.example

import com.example.data.MarchPace
import com.example.data.PlayerEmpire
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MarchPaceTest {
    @Test fun paysWithItemsThenSpeedupsThenGems() {
        val none = PlayerEmpire(speedups = 0, gems = 0)
        assertNull(MarchPace.pay(none, faster = false))
        // the screenshot case: no 60m speed-ups but Gems -> it works now
        val gems = PlayerEmpire(speedups = 0, gems = 1_890)
        assertEquals("💎 150", MarchPace.pay(gems, false)!!.label)
        assertEquals("💎 300", MarchPace.pay(gems, true)!!.label)
        val hg = PlayerEmpire(speedups = 1, gems = 0)
        assertTrue(MarchPace.pay(hg, false) is MarchPace.Pay.Speedups)
        assertNull(MarchPace.pay(hg, true))   // Faster needs 2
        val item = PlayerEmpire(speedups = 5, gems = 0, items = mapOf("MARCH_RECALL" to 2L))
        assertEquals("MARCH_RECALL", (MarchPace.pay(item, false) as MarchPace.Pay.Item).key)
        assertEquals("Owned: 2", MarchPace.owned(item, false))
    }
}
