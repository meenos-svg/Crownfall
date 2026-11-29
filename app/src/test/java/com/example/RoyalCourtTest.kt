package com.example

import com.example.data.RoyalCourt
import com.example.data.RoyalTitle
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RoyalCourtTest {
    @Test
    fun `court parses what the server sends`() {
        val json = """{"king":{"id":"1","tag":"WOLF","name":"Alpha"},"titles":[{"name":"Gamma","title":"MARSHAL","player_id":"3"},
            {"name":"Beta","title":"FOOL","player_id":"2"}],"is_king":true,"my_title":null,"realm_id":"realm-1"}"""
        val c = Json { ignoreUnknownKeys = true }.decodeFromString(RoyalCourt.serializer(), json)
        assertTrue(c.isKing); assertEquals("Alpha", c.king?.name)
        assertEquals("Gamma", c.holder(RoyalTitle.MARSHAL)?.name); assertNull(c.holder(RoyalTitle.WARDEN))
    }
}
