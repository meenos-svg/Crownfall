package com.example

import com.example.data.Gear
import com.example.data.GearRarity
import com.example.data.GearSlot
import com.example.data.GearState
import com.example.data.Lord
import com.example.data.PlayerEmpire
import com.example.data.StatSnapshot
import com.example.data.TroopType
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** Mirrors part 55: forge_gear rules, gear stats and the stat snapshot. */
class GearTest {
    private val rich = PlayerEmpire(gold = 9_000_000, materials = mapOf("1" to 6L, "3" to 6L))

    @Test fun forgeRules() {
        assertNull(Gear.forgeBlocker(rich, 1))
        assertNotNull(Gear.forgeBlocker(rich, 3))                                         // Epic needs Lord Lv 20
        assertNull(Gear.forgeBlocker(rich.copy(honor = Lord.honorForLevel(20)), 3))
        assertNotNull(Gear.forgeBlocker(rich.copy(materials = mapOf("1" to 5L)), 1))      // 6 materials
        assertEquals(4_950L, Gear.forgeGold(PlayerEmpire(), 1))                          // Forge Lv 1: -1%
        assertEquals(600_000L, Gear.forgeGold(PlayerEmpire(forgeLevel = 30), 5))          // -25% max
        assertEquals(listOf(1_200L, 3_800L, 11_500L, 32_000L, 85_000L), (1..5).map { GearRarity.of(it).power })
    }

    @Test fun wornStatsAndSnapshot() {
        val e = PlayerEmpire(gear = mapOf("MAIN_HAND" to 1L), gearStats = mapOf("atk_infantry" to 3.5, "atk_cavalry" to 3.2, "lethality" to 1.3, "power" to 1200.0, "research_speed" to 10.5),
            talents = mapOf("PAS_W14" to 1L), academyLevel = 6)   // All-Troop Lethality 1: +0.6% ATK (part 133)
        assertEquals(GearRarity.COMMON, Gear.rarity(e, GearSlot.MAIN_HAND))
        assertEquals(GearRarity.UNFORGED, Gear.rarity(e, GearSlot.HELMET))
        assertEquals(1200L, Gear.power(e))
        val s = StatSnapshot.of(e)
        assertEquals(4.1, s.atk[TroopType.INFANTRY]!!, 1e-9)          // 0.6 talent + 3.5 gear (same as the server's snapshot)
        assertEquals(0.6, s.atk[TroopType.ARCHERS]!!, 1e-9)
        assertEquals(16.5, s.researchSpeed, 1e-9)                       // Academy passive 6 (+1% a level, part 56) + gear 10.5
        assertEquals(1.5, StatSnapshot.of(e.copy(mintLevel = 25)).atk[TroopType.CAVALRY]!! - s.atk[TroopType.CAVALRY]!!, 1e-9)   // Lv 25 Gold Mine
        assertEquals(1.3, s.lethality, 1e-9)
    }

    @Test fun parsesArmory() {
        val o = Json.parseToJsonElement("""{"items":[{"id":"a","slot":"ACCESSORY","focus":"ECONOMY","grade":2,"power":3800,
            "stats":{"build_speed":8.3,"train_speed":11.8},"equipped":true}],"materials":{"1":16,"2":6},"presets":{"WAR":{}},"active_preset":"WAR"}""").jsonObject
        val g = GearState.parse(o)
        assertEquals(GearSlot.ACCESSORY, g.items.single().slot); assertEquals(8.3, g.items.single().stats["build_speed"]!!, 1e-9)
        assertEquals(6L, g.materials[2]); assertEquals(setOf("WAR"), g.presets); assertEquals("WAR", g.activePreset)
        assert(Gear.describe(g.items.single().stats).contains("Construction Speed"))
    }
}
