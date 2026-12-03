package com.example

import com.example.data.Activity
import com.example.data.ActivityState
import com.example.data.ActivityTask
import com.example.data.Daily
import com.example.data.PlayerEmpire
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ActivityTest {
    @Test fun poolAndChests() {
        assertEquals(ActivityTask.POOL, ActivityTask.entries.sumOf { it.pts })
        assertTrue("enough tasks to reach 300", ActivityTask.POOL >= Activity.DAY_MAX + 60)
        assertEquals(listOf(20, 60, 120, 170, 220, 300), Activity.CHESTS.map { it.key })
        assertEquals(listOf(100, 200, 300), Activity.EXQUISITE.map { it.key })
        assertEquals(listOf(1, 2, 3), Activity.WEEKLY.map { it.key })
        assertEquals(listOf(1, 3, 8, 18), listOf(1L, 7L, 13L, 20L).map { Activity.bracket(it) })
    }

    @Test fun readyChestsCountForTheBadge() {
        val now = 1_764_600_000_000L
        val e = PlayerEmpire(activityDay = Daily.today(now).toString(), activityPts = 65, activityClaimed = listOf(20))
        assertEquals(1, Activity.readyChests(e, now))
        assertEquals(0, Activity.readyChests(e.copy(activityDay = "2020-01-01"), now))
    }

    @Test fun weekResetIsNextMonday() {
        val wed = java.time.LocalDate.of(2026, 12, 2).atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli()
        assertEquals(5L * 86_400_000L, Activity.msUntilWeekReset(wed))
    }

    @Test fun parses() {
        val o = Json.parseToJsonElement("""{"pts": 130, "claimed": [20, 60], "ex": [100], "wpts": 1250, "wclaimed": [1],
            "vip": true, "vip_level": 2, "bracket": 3,
            "tasks": [{"key": "LOGIN", "progress": 1, "done": true}, {"key": "TRAIN_CAV", "progress": 50, "done": false}]}""") as JsonObject
        val s = ActivityState.parse(o)
        assertEquals(130, s.pts); assertTrue(s.progress[ActivityTask.LOGIN]!!.second)
        assertFalse(s.progress[ActivityTask.TRAIN_CAV]!!.second); assertEquals(listOf(100), s.exquisite)
        assertEquals(1250, s.weekPts); assertEquals(2, s.weekLevel); assertTrue(s.vip); assertEquals(3, s.bracket)
    }
}
