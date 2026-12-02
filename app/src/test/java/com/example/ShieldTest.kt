package com.example

import com.example.data.PlayerEmpire
import com.example.data.Shield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ShieldTest {
    private val h = 3_600_000L
    private val now = 1_000_000_000L

    @Test
    fun `shields stack on top of what is left`() {
        val e = PlayerEmpire(gems = 10_000, coordX = 10, coordY = 10, shieldUntilEpochMs = now + 5 * h)
        assertEquals(now + 13 * h, Shield.endAfter(e, Shield.OPTIONS[0], now))      // 5h left + 8h
        assertEquals(now + 24 * h, Shield.endAfter(PlayerEmpire(coordX = 10), Shield.OPTIONS[1], now))  // none left
        assertNull(Shield.blocker(e, Shield.OPTIONS[2], now))
    }

    @Test
    fun `stack stops at 30 days and needs the price`() {
        val nearlyFull = PlayerEmpire(gems = 10_000, coordX = 10, coordY = 10, shieldUntilEpochMs = now + 29 * 24 * h)
        assertEquals("Shields stack up to 30 days", Shield.blocker(nearlyFull, Shield.OPTIONS[2], now))
        assertNull(Shield.blocker(nearlyFull, Shield.OPTIONS[0], now))
        assertEquals("Need 500 Gems", Shield.blocker(PlayerEmpire(gems = 50, coordX = 10), Shield.OPTIONS[0], now))
        assertEquals("Need 3,000 Gems", Shield.blocker(PlayerEmpire(gems = 2_000, coordX = 10), Shield.OPTIONS[2], now))
        assertEquals("War Frenzy: wait 10:00", Shield.blocker(PlayerEmpire(gems = 10_000, frenzyUntilMs = now + 600_000), Shield.OPTIONS[0], now))
        assertEquals("No shields on the Black Soil", Shield.blocker(PlayerEmpire(gems = 10_000, coordX = 151, coordY = 151), Shield.OPTIONS[0], now))
    }

    @Test
    fun `long shields read in days`() {
        assertEquals("4d 16h", Shield.format(112 * h))
        assertEquals("7:30:00", Shield.format(7 * h + h / 2))
    }
}
