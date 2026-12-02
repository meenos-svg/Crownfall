package com.example

import com.example.data.WorldSpawn
import com.example.data.deltaJson
import com.example.data.isoMinus
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import org.junit.Assert.assertEquals
import org.junit.Test

/** Part 84: "only what changed" downloads. */
class LeanDownloadsTest {
    @Test fun overlapWindow() {
        assertEquals("2026-12-01T18:00:30Z", isoMinus("2026-12-01T18:01:00Z", 30))
        assertEquals("2026-12-01T18:00:30-05:00", isoMinus("2026-12-01T18:01:00-05:00", 30))
        assertEquals("garbage", isoMinus("garbage", 30))
    }

    @Test fun spawnRowsFromTheRpcDecode() {
        val el: JsonElement = Json.parseToJsonElement("""{"id": "s1", "realm_id": "realm-1", "kind": "MONSTER", "level": 3, "pos_x": 140, "pos_y": 100, "extra": 1}""")
        val s = deltaJson.decodeFromJsonElement(WorldSpawn.serializer(), el)
        assertEquals("s1", s.id); assertEquals(3, s.level); assertEquals(140L, s.posX)
    }
}
