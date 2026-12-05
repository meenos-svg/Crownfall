package com.example

import com.example.data.BuildingType
import com.example.data.ChapterState
import com.example.data.GrowthQuest
import com.example.data.GuideTask
import com.example.data.QuickAction
import com.example.data.Quests
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Part 137: quest Go targets, the featured quest and the ready count. */
class QuestsTest {
    private fun t(key: String, done: Boolean = false, claimed: Boolean = false, core: Boolean = false) =
        GuideTask(key, key, if (done) 1.0 else 0.0, 1.0, done, claimed, core)

    @Test fun goTargets() {
        assertEquals(QuickAction.Building(BuildingType.KEEP), Quests.action("KEEP:5"))
        assertEquals(QuickAction.Building(BuildingType.WALL), Quests.action("BLD:WALL:4"))
        assertEquals(QuickAction.Realm, Quests.action("LIFE:MONSTER:10"))
        assertEquals(QuickAction.Alliance, Quests.action("ALLIANCE"))
        assertEquals(QuickAction.Heroes, Quests.action("STARS:3"))
        assertEquals(QuickAction.Research, Quests.action("RES:SIGNAL_RUNNERS:1"))
    }

    @Test fun featuredPrefersClaimThenSideThenCore() {
        val core = t("KEEP:3", core = true)
        assertEquals("BLD:ARCHERY:2", Quests.featured(ChapterState(2, tasks = listOf(core, t("BLD:ARCHERY:2"))))?.key)
        assertEquals("BLD:SIEGE:2", Quests.featured(ChapterState(2, tasks = listOf(core, t("BLD:ARCHERY:2"), t("BLD:SIEGE:2", done = true))))?.key)
        assertEquals("KEEP:3", Quests.featured(ChapterState(2, tasks = listOf(core, t("BLD:ARCHERY:2", done = true, claimed = true))))?.key)
        assertNull(Quests.featured(ChapterState(16)))
    }

    @Test fun readyCount() {
        val ch = ChapterState(1, tasks = listOf(t("KEEP:2", done = true, core = true), t("BLD:WALL:2", done = true, claimed = true)), ready = true)
        val g = listOf(GrowthQuest("TRAIN", "TROOPS", 0, 10, done = true), GrowthQuest("STARS", "HEROES", 4, 4, complete = true, done = true))
        assertEquals(1 + 1 + 1, Quests.ready(ch, g))
    }
}
