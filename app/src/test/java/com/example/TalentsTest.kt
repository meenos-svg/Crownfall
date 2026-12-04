package com.example

import com.example.data.Fortifications
import com.example.data.Lord
import com.example.data.LordSkillType
import com.example.data.NodeVisualState
import com.example.data.PlayerEmpire
import com.example.data.Research
import com.example.data.ResearchType
import com.example.data.StatSnapshot
import com.example.data.TalentTree
import com.example.data.TalentTreeTab
import com.example.data.TroopType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Mirrors part 55 (Lord levels, points) and part 133 (the three talent trees, talent_nodes). */
class TalentsTest {
    @Test
    fun `lord xp curve matches the spectrum`() {
        assertEquals(500L, Lord.honorForLevel(2)); assertEquals(22_500L, Lord.honorForLevel(10))
        assertEquals(172_500L, Lord.honorForLevel(20)); assertEquals(797_500L, Lord.honorForLevel(30))
        assertEquals(2_747_500L, Lord.honorForLevel(40)); assertEquals(6_250_000L, Lord.honorForLevel(50))
        assertEquals(1, Lord.level(499)); assertEquals(2, Lord.level(500)); assertEquals(10, Lord.level(22_500)); assertEquals(50, Lord.level(9_999_999))
        assertEquals(listOf(0L, 27L, 67L, 107L, 157L, 215L), listOf(1, 10, 20, 30, 40, 50).map { Lord.pointsForLevel(it) })
        assertEquals(listOf(1, 10, 20, 32, 42), Lord.GRADE_LEVEL.toList())
        assertEquals(12_000L, Lord.questXp(45))
    }

    @Test
    fun `three trees with 39 nodes, 10 of them skills`() {
        assertEquals(39, TalentTree.nodes.size)
        assertEquals(10, TalentTree.nodes.count { it.kind.active })
        assertEquals(listOf(18, 11, 10), TalentTreeTab.entries.map { TalentTree.of(it).size })
        assertEquals(TalentTree.nodes.size, TalentTree.byId.size)
        TalentTree.nodes.forEach { n ->
            assertTrue(n.id, n.row in 0..8 && n.columnSlot in 0f..4f)
            n.parents.forEach { (p, r) -> val par = TalentTree.byId.getValue(p); assertTrue(n.id, par.row < n.row && r <= par.maxRank) }
            assertEquals(n.id, n.kind == LordSkillType.PASSIVE, n.cooldownSeconds == null)
        }
        assertEquals("ACT_W03B", TalentTree.byId.getValue("ACT_W03A").exclusiveSiblingId)
    }

    @Test
    fun `maxed passives reach the codex numbers`() {
        fun maxed(vararg ids: String) = PlayerEmpire(talents = ids.associateWith { TalentTree.byId.getValue(it).maxRank.toLong() })
        assertEquals(2_500.0, TalentTree.stat(maxed("PAS_W01"), "march_cap"), 1e-9)
        assertEquals(22.0, TalentTree.stat(maxed("PAS_W11"), "atk_cavalry"), 1e-3)
        assertEquals(20_000.0, TalentTree.stat(maxed("PAS_B04"), "beds_flat"), 1e-2)
        assertEquals(35.0, TalentTree.stat(maxed("PAS_E08"), "gather_speed"), 1e-9)
        assertEquals(12.0, Lord.pct(maxed("PAS_W14"), "WARLORD"), 1e-9)
        assertEquals(28.0, Lord.pct(maxed("PAS_E01", "PAS_E06"), "MASONS"), 1e-9)
    }

    @Test
    fun `prerequisites, the capstone choice and node states`() {
        val start = PlayerEmpire(honor = 6_250_000)
        val w02 = TalentTree.byId.getValue("PAS_W02")
        assertEquals(NodeVisualState.LOCKED, TalentTree.state(start, w02))
        assertEquals("Requires Immediate Return Lv 1/1", TalentTree.requirement(start, w02))
        assertEquals(NodeVisualState.AVAILABLE, TalentTree.state(start, TalentTree.byId.getValue("PAS_W01")))
        // Total Mobilization: any one Row 4 node at 5
        val mob = TalentTree.byId.getValue("ACT_W02")
        assertFalse(TalentTree.parentsMet(start.copy(talents = mapOf("PAS_W04" to 4L)), mob))
        assertTrue(TalentTree.parentsMet(start.copy(talents = mapOf("PAS_W08" to 5L)), mob))
        val rescue = start.copy(talents = mapOf("PAS_W14" to 15L, "ACT_W03A" to 1L))
        assertEquals(NodeVisualState.MAXED, TalentTree.state(rescue, TalentTree.byId.getValue("ACT_W03A")))
        assertEquals(NodeVisualState.MUTUALLY_EXCLUDED, TalentTree.state(rescue, TalentTree.byId.getValue("ACT_W03B")))
        assertNotNull(TalentTree.blocker(rescue, TalentTree.byId.getValue("ACT_W03B")))
        assertNull(TalentTree.blocker(start, TalentTree.byId.getValue("PAS_W01")))
        assertEquals(5, TalentTree.maxAdd(start, TalentTree.byId.getValue("PAS_W01")))
    }

    @Test
    fun `talents stack onto research, beds and the stat sheet`() {
        val e = PlayerEmpire(honor = 22_500, talents = mapOf("PAS_E01" to 2L, "MASONS" to 9L), research = mapOf("MASONRY" to 1L))
        assertEquals(27L, Lord.pointsEarned(e)); assertEquals(25L, Lord.pointsFree(e))   // old keys no longer count
        assertEquals(Math.round(3 + 4.0 + 1), Research.bonusPct(e, ResearchType.MASONRY))   // research + Construction Speed I + Academy passive
        assertEquals(1900L + 4_000L, Fortifications.beds(PlayerEmpire(hospitalLevel = 2, talents = mapOf("PAS_B04" to 3L))))
        assertEquals(10_500L + 1_000L, Research.marchCap(PlayerEmpire(keepLevel = 5, talents = mapOf("PAS_W01" to 2L))))
        val cav = StatSnapshot.of(PlayerEmpire(talents = mapOf("PAS_W05" to 10L)))
        assertEquals(15.0, (cav.atk[TroopType.CAVALRY] ?: 0.0) - (cav.atk[TroopType.INFANTRY] ?: 0.0), 1e-9)
    }
}
