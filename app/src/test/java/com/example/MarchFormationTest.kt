package com.example

import com.example.data.Army
import com.example.data.MarchFormation
import com.example.data.TroopType
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MarchFormationTest {
    private val home = Army().withTier(TroopType.INFANTRY, 4, 9_000).withTier(TroopType.INFANTRY, 1, 3_000).withTier(TroopType.MAGES, 4, 8_000)

    @Test fun jsonRoundTrip() {
        val a = Army.fromJson(home.toJson())
        assertEquals(12_000L, a[TroopType.INFANTRY]); assertEquals(3_000L, a.tier(TroopType.INFANTRY, 1)); assertEquals(8_000L, a.tier(TroopType.MAGES, 4))
        val bad = Army.fromJson(Json.parseToJsonElement("""{"infantry": -5, "_t": {"infantry": {"9": 100, "2": "x"}}}""") as JsonObject)
        assertEquals(0L, bad.units)
    }

    @Test fun fitsToWhatIsHomeAndTheCap() {
        val f = MarchFormation(1, "Raid", Army().withTier(TroopType.INFANTRY, 4, 20_000).withTier(TroopType.MAGES, 4, 5_000))
        val a = f.fit(home, cap = null)
        assertEquals(9_000L, a.tier(TroopType.INFANTRY, 4)); assertEquals(0L, a.tier(TroopType.INFANTRY, 1)); assertEquals(5_000L, a[TroopType.MAGES])
        val capped = f.fit(home, cap = 7_000)
        assertTrue(capped.units <= 7_000)
        assertTrue(capped.units > 6_900)
        // a type saved without tiers takes the highest tiers first
        val plain = MarchFormation(2, "", Army(infantry = 10_000)).fit(home, null)
        assertEquals(9_000L, plain.tier(TroopType.INFANTRY, 4)); assertEquals(1_000L, plain.tier(TroopType.INFANTRY, 1))
        assertEquals("IV", MarchFormation.label(4))
    }
}
