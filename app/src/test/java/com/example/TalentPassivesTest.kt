package com.example

import com.example.data.Fortifications
import com.example.data.PlayerEmpire
import com.example.data.Stamina
import com.example.data.TALENT_NODES
import com.example.data.TalentTree
import com.example.data.TrapType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Mirrors part 136: the last talent passives (cf_stamina_secs, cf_heal_price_pct, build_traps, start_heal). */
class TalentPassivesTest {
    @Test fun everyTalentStatIsWired() {
        assertTrue(TALENT_NODES.all { it.pendingStats.isEmpty() })
    }

    @Test fun staminaRecoveryShortensEachPoint() {
        val base = PlayerEmpire(stamina = 40, staminaAtMs = 0L)
        val fast = base.copy(talents = mapOf("PAS_B01" to 5L))          // +15%
        assertEquals(300.0, Stamina.secsPerPoint(base, 0L), 1e-9)
        assertEquals(300.0 / 1.15, Stamina.secsPerPoint(fast, 0L), 1e-9)
        assertEquals(261L, Stamina.nextInSecs(fast, 0L))
        assertEquals(53, Stamina.now(fast, 3_600_000L))                   // 13.8 points an hour
        assertEquals(15.0, Stamina.regenPct(fast, 0L), 1e-9)
        assertEquals(0L, Stamina.fullInSecs(base.copy(stamina = 100), 0L))
        assertEquals(300L + 59L * 300L, Stamina.fullInSecs(base, 0L))
    }

    @Test fun infirmaryAndMedicAndEngineer() {
        val e = PlayerEmpire()
        val t = e.copy(talents = mapOf("PAS_B04" to 15L, "PAS_B07" to 20L, "PAS_B05" to 15L))
        assertEquals(Fortifications.healPricePct(e, 0L) - 15L, Fortifications.healPricePct(t, 0L))
        assertTrue(Fortifications.healSeconds(1000L, t) < Fortifications.healSeconds(1000L, e))
        assertEquals(35.0, TalentTree.stat(t, "heal_speed"), 1e-9)
        assertTrue(Fortifications.trapSeconds(t, TrapType.SPIKE_STAKES, 100) < Fortifications.trapSeconds(e, TrapType.SPIKE_STAKES, 100))
    }
}
