package com.example

import com.example.data.BuildingType
import com.example.data.PlayerEmpire
import com.example.data.ScoutReport
import com.example.data.Scouting
import com.example.data.TroopType
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ScoutingTest {
    @Test
    fun `taller enemy tower hides intel like the server`() {
        // part 59: scout score = tower x (1 + recon); anti-scout = tower x (1 + recon + tower %)
        assertEquals(12L, Scouting.intelTier(12, 0.0, 5, 0.0))
        assertEquals(0L, Scouting.intelTier(19, 0.0, 25, 0.0))            // 19 < 31.25 - 8: caught
        assertEquals(22L, Scouting.intelTier(25, 95.0, 25, 95.0))         // 48.75 vs 55: -3
        assertEquals(18L, Scouting.intelTier(20, 0.0, 20, 0.0))           // 20 vs 24: -2
        assertEquals(1L, Scouting.intelLevel(1, 25))
        assertEquals(3000L, Scouting.cost(3)); assertEquals(25_000L, Scouting.cost(30))
    }

    @Test
    fun `report parses what the server sends`() {
        val json = """{"id":"r1","scout_name":"Alpha","target_name":"Beta","intel_level":12,
            "report":{"x":917,"y":637,"tag":"BEAR","keep":4,"power":12190,
            "res":{"food":9000,"gold":100000,"stone":9000,"timber":3750},"exact_res":true,
            "army":780,"troops":{"infantry":430,"cavalry":140,"archers":180,"siege":36,"pikemen":0,"mages":0},
            "exact_troops":false}}"""
        val r = Json { ignoreUnknownKeys = true }.decodeFromString(ScoutReport.serializer(), json)
        assertEquals(4L, r.keepLevel)
        assertEquals(140L, r.troops!![TroopType.CAVALRY])
        assertEquals(780L, r.armySize)
        assertNull(r.buildings)
        assertEquals(true, r.exactResources)
    }

    @Test
    fun `watchtower counts toward power`() {
        val a = PlayerEmpire()
        assertEquals(a.computeTotalPower() + 66L, a.copy(watchtowerLevel = 2L).computeTotalPower())   // power row 90 -> 156 (part 56)
        assertEquals(2L, a.copy(watchtowerLevel = 2L).buildingLevel(BuildingType.WATCHTOWER))
    }
}
