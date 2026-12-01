package com.example

import com.example.data.ChapterState
import com.example.data.RiseState
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChaptersTest {
    @Test fun parsesChapter() {
        val o = Json.parseToJsonElement("""{"ready": false, "chapter": 1, "title": "The Muster", "reward": "100 Gems",
            "tasks": [{"key": "KEEP:2", "done": true, "have": 2, "need": 2, "label": "Castle Lv 2"},
                      {"key": "LIFE:TRAIN:500", "done": false, "have": 250, "need": 500, "label": "Train 500 troops"}]}""") as JsonObject
        val c = ChapterState.parse(o)
        assertEquals(1, c.chapter); assertFalse(c.ready); assertEquals(0.5f, c.tasks[1].progress); assertFalse(c.finished)
        assertTrue(ChapterState.parse(Json.parseToJsonElement("""{"chapter": 16, "done": true}""") as JsonObject).finished)
    }

    @Test fun parsesRise() {
        val o = Json.parseToJsonElement("""{"day": 3, "open": true, "points": 27, "closes_at": null,
            "milestones": [{"at": 25, "claimed": false}], "days": [{"day": 1, "open": true, "tasks": [{"key": "KEEP:3", "label": "Castle Lv 3", "have": 3, "need": 3, "done": true, "claimed": true}]}]}""") as JsonObject
        val r = RiseState.parse(o)
        assertEquals(27, r.points); assertTrue(r.days[0].tasks[0].claimed); assertEquals(7, RiseState.THEMES.size)
        assertEquals(4, RiseState.MILESTONE_REWARDS.size)
    }
}
