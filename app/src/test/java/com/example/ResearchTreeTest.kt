package com.example

import com.example.data.PlayerEmpire
import com.example.data.Research
import com.example.data.ResearchBranch
import com.example.data.ResearchType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Mirrors cf_research_parent and the Lv 3 rule in start_research (supabase part 43). */
class ResearchTreeTest {
    @Test fun everyBranchHasOneRootAndParentsInTheSameBranch() {
        ResearchBranch.entries.forEach { b ->
            val list = ResearchType.entries.filter { it.branch == b }
            assertEquals(1, list.count { it.parent == null })
            list.forEach { r -> r.parent?.let { assertEquals(b, it.branch); assertTrue(it.row < r.row) } }
        }
        assertEquals(15, ResearchType.entries.size)
    }

    @Test fun branchOpensAtParentLevel3() {
        val e = PlayerEmpire(academyLevel = 10, research = mapOf("FOOD_YIELD" to 2L), food = 1_000_000, timber = 1_000_000, stone = 1_000_000, gold = 1_000_000)
        assertTrue(Research.locked(e, ResearchType.TIMBER_YIELD))
        assertTrue(Research.blocker(e, ResearchType.TIMBER_YIELD)!!.contains("Lv 3"))
        val e3 = e.copy(research = mapOf("FOOD_YIELD" to 3L))
        assertFalse(Research.locked(e3, ResearchType.TIMBER_YIELD))
        assertNull(Research.blocker(e3, ResearchType.TIMBER_YIELD))
    }

    @Test fun startedResearchKeepsGoingEvenIfParentIsLow() {
        val e = PlayerEmpire(academyLevel = 10, research = mapOf("TIMBER_YIELD" to 2L))
        assertFalse(Research.locked(e, ResearchType.TIMBER_YIELD))
    }
}
