package com.example

import com.example.data.IncomingMarch
import com.example.ui.AttackEdge
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AttackEdgeTest {
    @Test fun onlyHostileMarchesStillComing() {
        val now = 1_000_000L
        assertFalse(AttackEdge.active(emptyList(), now))
        assertTrue(AttackEdge.active(listOf(IncomingMarch("a", 1, 1, now + 60_000, 1, kind = "RAID")), now))
        assertFalse(AttackEdge.active(listOf(IncomingMarch("b", 1, 1, now + 60_000, 1, kind = "REINFORCE")), now))   // allies don't count
        assertFalse(AttackEdge.active(listOf(IncomingMarch("c", 1, 1, now - 1, 1, kind = "RAID")), now))            // already landed
    }

    @Test fun staysFarBelowTheSeizureThreshold() {
        // WCAG 2.3.1: no more than 3 flashes a second. One full breath takes PERIOD_MS.
        assertTrue(1000.0 / AttackEdge.PERIOD_MS < 1.0)
        assertTrue(AttackEdge.HIGH - AttackEdge.LOW < 0.5f)   // soft swing, never a full on/off
    }
}
