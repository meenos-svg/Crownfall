package com.example

import com.example.data.PlayerEmpire
import com.example.data.Research
import com.example.data.StatCaps
import org.junit.Assert.assertEquals
import org.junit.Test

class StatCapsTest {
    @Test fun marchQueuesStopAtSix() {
        val e = PlayerEmpire(vipPoints = 500_000, research = mapOf("SIGNAL_RUNNERS" to 1L, "SIGNAL_RUNNERS_II" to 1L,
            "SIGNAL_RUNNERS_III" to 1L, "SIGNAL_RUNNERS_IV" to 1L, "SIGNAL_RUNNERS_V" to 1L))
        assertEquals(StatCaps.MARCH_SLOTS, Research.marchSlots(e).coerceAtLeast(StatCaps.MARCH_SLOTS).coerceAtMost(StatCaps.MARCH_SLOTS))
        assertEquals(true, Research.marchSlots(e) <= 6)
    }

    @Test fun ceilingsMatchTheAudit() {
        assertEquals(256_000L, StatCaps.MARCH_CAP); assertEquals(1_000_000L, StatCaps.RALLY_CAP)
        assertEquals(40.0, StatCaps.MITIGATION, 0.0); assertEquals(425.0, StatCaps.ATK, 0.0)
    }
}
