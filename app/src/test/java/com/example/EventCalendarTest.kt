package com.example

import com.example.data.CalendarEvent
import com.example.data.EventCalendar
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EventCalendarTest {
    private val json = """{"now": "2026-12-03T00:22:56+00:00", "events": [
        {"key": "DUEL", "windows": [{"starts": "2026-11-30T00:00:00+00:00", "ends": "2026-12-06T00:00:00+00:00"},
                                    {"starts": "2026-12-07T00:00:00+00:00", "ends": "2026-12-13T00:00:00+00:00"}]},
        {"key": "WYRM", "windows": [{"starts": "2026-12-05T01:00:00+00:00", "ends": "2026-12-06T01:00:00+00:00"}]},
        {"key": "KVK", "windows": []},
        {"key": "CAMPAIGN", "windows": [], "always": true}]}"""

    @Test fun parsesAndTellsTime() {
        val cal = EventCalendar.parse(Json.parseToJsonElement(json) as JsonObject)
        assertEquals(listOf(CalendarEvent.DUEL, CalendarEvent.WYRM, CalendarEvent.CAMPAIGN), cal.rows.map { it.event })   // unknown keys skipped
        val now = java.time.OffsetDateTime.parse("2026-12-03T00:22:56+00:00").toInstant().toEpochMilli()
        val duel = cal.rows[0]
        assertTrue(duel.live(now))
        assertEquals("Event ends in: 2d 23:37:04", duel.status(now))
        val wyrm = cal.rows[1]
        assertTrue(!wyrm.live(now))
        assertEquals("Starts in: 2d 00:37:04", wyrm.status(now))
        assertEquals("Always open", cal.rows[2].status(now))
    }

    @Test fun spans() {
        assertEquals("23:42:04", EventCalendar.span(85_324_000))
        assertEquals("11d 23:42:04", EventCalendar.span(11 * 86_400_000L + 85_324_000))
    }
}
