package com.example

import com.example.data.Activity
import com.example.data.ActivityState
import com.example.data.ActivityTask
import com.example.data.Daily
import com.example.data.PlayerEmpire
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ActivityTest {
    @Test fun poolAndChests() {
        assertEquals(ActivityTask.POOL, ActivityTask.entries.sumOf { it.pts })
        assertEquals(500, Activity.CHESTS.sumOf { it.gems }); assertEquals(400, Activity.CHESTS.sumOf { it.vip })
        assertEquals(listOf(1, 3, 8, 18), listOf(1L, 7L, 13L, 20L).map { Activity.bracket(it) })
    }

    @Test fun readyChestsCountForTheBadge() {
        val now = 1_764_600_000_000L
        val e = PlayerEmpire(activityDay = Daily.today(now).toString(), activityPts = 45, activityClaimed = listOf(20))
        assertEquals(1, Activity.readyChests(e, now))
        assertEquals(0, Activity.readyChests(e.copy(activityDay = "2020-01-01"), now))
    }

    @Test fun parses() {
        val o = Json.parseToJsonElement("""{"pts": 30, "claimed": [20], "tasks": [{"key": "LOGIN", "progress": 1, "done": true},
            {"key": "TRAIN", "progress": 50, "traps": 20, "done": false}]}""") as JsonObject
        val s = ActivityState.parse(o)
        assertEquals(30, s.pts); assertTrue(s.progress[ActivityTask.LOGIN]!!.second); assertEquals(20.0, s.traps, 0.0)
    }
}
