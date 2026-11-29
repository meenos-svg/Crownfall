package com.example

import com.example.data.EventStatus
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EventsTest {
    @Test
    fun `status parses what the server sends`() {
        val json = """{"top":[{"me":true,"name":"Beta","points":600}],"kind":"TRAIN","rank":1,"points":600,"claimed":0,
            "ends_at":"2026-11-29T19:00:00-05:00","event_id":"2026-W48"}"""
        val s = Json { ignoreUnknownKeys = true }.decodeFromString(EventStatus.serializer(), json)
        assertEquals(600L, s.points); assertEquals(1, s.top.size); assertTrue(s.canClaim())
        assertFalse(s.copy(claimed = 1).canClaim())   // chest 2 needs 2000
    }
}
