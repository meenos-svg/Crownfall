package com.example

import com.example.data.BuildingType
import com.example.data.Fortifications
import com.example.data.PlayerEmpire
import com.example.ui.dioramaTask
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HospitalHealTest {
    private val hurt = PlayerEmpire(food = 100_000, gold = 100_000, hospitalLevel = 5, speedups = 3,
        wounded = mapOf("infantry" to 300L, "archers" to 50L))

    @Test
    fun `heal time and hourglasses match the server`() {
        // cf_heal_seconds(337, 1) = 661, (250, 5) = 450, at least 10 s
        assertEquals(661L, Fortifications.healSeconds(337, 1))
        assertEquals(450L, Fortifications.healSeconds(250, 5))
        assertEquals(10L, Fortifications.healSeconds(1, 1))
        assertEquals(1L, Fortifications.healHourglasses(1))
        assertEquals(3L, Fortifications.healHourglasses(3601))
    }

    @Test
    fun `plan clamps to the wounded and prices each troop`() {
        val p = Fortifications.healPlan(hurt, mapOf("infantry" to 999L, "archers" to 10L, "cavalry" to 5L), 0L)
        assertEquals(mapOf("infantry" to 300L, "archers" to 10L), p.pick)
        assertEquals(310L, p.troops)
        assertEquals(310L * 6, p.food)
        assertEquals(310L * 3, p.gold)
        assertTrue(p.affordable(hurt))
        assertEquals(0L, Fortifications.healPlan(hurt, emptyMap(), 0L).hourglasses)
    }

    @Test
    fun `most I can afford fits the purse`() {
        val poor = hurt.copy(food = 600, gold = 10_000)
        val pick = Fortifications.maxAffordablePick(poor, 0L)
        val plan = Fortifications.healPlan(poor, pick, 0L)
        assertTrue(plan.troops in 90..100)
        assertTrue(plan.food <= 600)
        assertEquals(350L, Fortifications.maxAffordablePick(hurt, 0L).values.sum())
    }

    @Test
    fun `healing troops keep their beds and show over the hospital`() {
        val e = hurt.copy(healTroops = mapOf("cavalry" to 100L), healEndsAtMs = 60_000L)
        assertTrue(Fortifications.isHealing(e, 0L))
        assertFalse(Fortifications.isHealing(e, 60_000L))
        assertEquals(Fortifications.beds(e) - 450L, Fortifications.freeBeds(e))
        assertEquals("Healing… 100", dioramaTask(e, BuildingType.HOSPITAL, 0L)?.text)
        assertEquals("350 wounded", dioramaTask(hurt, BuildingType.HOSPITAL, 0L)?.text)
        assertNull(dioramaTask(PlayerEmpire(), BuildingType.HOSPITAL, 0L))
    }
}
