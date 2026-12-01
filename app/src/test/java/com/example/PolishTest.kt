package com.example

import com.example.data.BattleDetails
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Part 80: report coordinates on the 600-tile grid. */
class PolishTest {
    private fun d(s: String) = BattleDetails(Json.parseToJsonElement(s) as JsonObject)

    @Test fun tileCoordinates() {
        assertEquals(129L to 135L, d("""{"att_xy": [21, 22], "att_tile": [129, 135]}""").attTile)
        assertEquals(129L to 135L, d("""{"att_xy": [21, 22]}""").attTile)   // older reports: the square's centre tile
    }

    @Test fun monsterReports() {
        assertTrue(d("""{"monster": {"level": 1}}""").monster)
    }
}
