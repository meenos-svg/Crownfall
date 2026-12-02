package com.example

import com.example.data.BattleFixtures
import com.example.data.BattleLog
import com.example.data.RoundEventKind
import com.example.data.Side
import com.example.data.TacticalReport
import com.example.data.TroopClass
import com.example.data.TroopType
import com.example.data.formatTactical
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Part 110: the 4-tab tactical report, checked on a real engine run (the debug fixture). */
class TacticalReportTest {
    private val log: BattleLog = BattleFixtures.sampleLog(File("src/debug/assets/fixtures/layered_mage_march.json").readText())
    private val r = TacticalReport.from(log)!!

    @Test fun `verdict header`() {
        assertEquals(Side.ATTACKER, r.winner)
        assertEquals(5, r.roundsFought)
        assertEquals("Castle Siege", r.battleType)
        listOf(r.attackerSummary, r.defenderSummary).forEach { s ->
            assertEquals(s.initial, s.surviving + s.wounded + s.dead)
            assertTrue(s.powerLost > 0)
        }
        assertEquals(200_000L, r.attackerSummary.initial)
    }

    @Test fun `stacks run front to back, T1 to T4`() {
        val att = r.stacks(Side.ATTACKER)
        assertEquals(att.sortedWith(compareBy({ it.rowOrder }, { it.tier })), att)
        assertEquals(TroopClass.INFANTRY to 1, att.first().troopClass to att.first().tier)
        assertEquals(TroopClass.SIEGE, att.last().troopClass)
    }

    @Test fun `the 50-troop micro-layer is trampled in round 1`() {
        val micro = r.stacks(Side.ATTACKER).first { it.type == TroopType.INFANTRY && it.tier == 1 }
        assertEquals(50L, micro.initialCount)
        assertTrue(micro.wasTrampledMicroLayer)
        assertEquals(1, micro.collapsedAtRound)
        assertTrue(r.tacticalHighlights.attackerSpilloverSuffered > 0)
        assertTrue(r.roundLogs[0].keyEvents.any { it.kind == RoundEventKind.MICRO_LAYER_TRAMPLED && it.by == Side.ATTACKER })
        assertTrue(r.insights(Side.ATTACKER).first().contains("trampled"))
    }

    @Test fun `the T3 shield falls in round 2 and eats overkill`() {
        val t3 = r.stacks(Side.ATTACKER).first { it.type == TroopType.INFANTRY && it.tier == 3 }
        assertEquals(2, t3.collapsedAtRound)
        assertTrue(t3.overkillAbsorbed > 0)
        assertTrue(!t3.wasTrampledMicroLayer)
        val t4 = r.stacks(Side.ATTACKER).first { it.type == TroopType.INFANTRY && it.tier == 4 }
        assertNull(t4.collapsedAtRound)
        assertNull(r.tacticalHighlights.attackerFrontlineCollapseRound)
        assertEquals(2, r.tacticalHighlights.defenderFrontlineCollapseRound)
    }

    @Test fun `round snapshots have six rows per side`() {
        assertEquals(5, r.roundLogs.size)
        val s1 = r.roundLogs[0]
        assertEquals(6, s1.attackerRowHPPercent.size)
        assertEquals(-1f, s1.attackerRowHPPercent[0])                 // the attacker has no traps
        assertEquals(40735f / 48000f, s1.defenderRowHPPercent[0], 1e-4f)
        assertEquals(0f, r.rowShare(Side.DEFENDER, 1, 2))
        assertEquals(1f, r.rowShare(Side.DEFENDER, 0, 0))
        assertTrue(r.roundLogs.all { it.feed.size in 1..6 })
        assertTrue(s1.keyEvents.any { it.kind == RoundEventKind.CAV_FLANK_STRIKE })
        assertTrue(s1.keyEvents.any { it.kind == RoundEventKind.MAGE_CLEAVE })
    }

    @Test fun `class specials and buffs come from the engine`() {
        val h = r.tacticalHighlights
        assertTrue(h.cavalryFlankKills.first > 0 && h.cavalryFlankKills.second > 0)
        assertTrue(h.mageArmorPierceBonusDamage.first > 0)
        assertTrue(h.mageCleaveDamage.first > 0)
        assertTrue(h.trapsSmashed > 0)
        assertEquals(42.0 + 18.0, r.buffs.first { it.label == "Mage ATK" }.attacker, 1e-9)
        assertEquals(20.0, r.trapAtk, 1e-9)
    }

    @Test fun `numbers read like 1_42M, 385_4K, 950`() {
        assertEquals("1.42M", formatTactical(1_420_000))
        assertEquals("385.4K", formatTactical(385_400))
        assertEquals("950", formatTactical(950))
        assertEquals("-482.1K", formatTactical(-482_100))
    }

    @Test fun `older reports fall back to the classic page`() {
        assertNull(TacticalReport.from(BattleLog()))
        assertNotNull(r)
    }
}
