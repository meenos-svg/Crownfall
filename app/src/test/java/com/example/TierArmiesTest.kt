package com.example

import com.example.data.Army
import com.example.data.PlayerEmpire
import com.example.data.TierPicks
import com.example.data.TroopTiers
import com.example.data.TroopType
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Part 109: picking, sending, training and upgrading by tier. */
class TierArmiesTest {
    private val home = Army.of(PlayerEmpire(
        infantry = 2300, cavalry = 500, troopTiers = mapOf("infantry" to 4L, "cavalry" to 4L),
        troopStacks = mapOf("infantry" to mapOf("1" to 2000L, "4" to 300L), "cavalry" to mapOf("4" to 500L))
    ))

    @Test fun `home army knows its tiers`() {
        assertEquals(listOf(4, 1), home.tiersOf(TroopType.INFANTRY))
        assertEquals(2000L, home.tier(TroopType.INFANTRY, 1))
        assertTrue(TierPicks.mixed(home))
        assertFalse(TierPicks.mixed(Army.of(PlayerEmpire(infantry = 10, troopTiers = mapOf("infantry" to 2L)))))
    }

    @Test fun `picking a tier keeps the type total in step`() {
        val a = Army().withTier(TroopType.INFANTRY, 1, 50).withTier(TroopType.INFANTRY, 4, 20)
        assertEquals(70L, a.infantry)
        assertEquals(20L, a.withTier(TroopType.INFANTRY, 1, 0).infantry)
        // a plain total drops the tier plan: the server takes the highest tiers first
        assertTrue(a.with(TroopType.INFANTRY, 5).tiers.isEmpty())
    }

    @Test fun `tiers go to the server as _t`() {
        val json = Army().withTier(TroopType.INFANTRY, 1, 50).withTier(TroopType.CAVALRY, 4, 7).toJson()
        val t = json["_t"] as JsonObject
        assertEquals(50L, (t["infantry"] as JsonObject)["1"]!!.jsonPrimitive.long)
        assertEquals(7L, (t["cavalry"] as JsonObject)["4"]!!.jsonPrimitive.long)
        assertFalse("_t" in Army(infantry = 3).toJson())
    }

    @Test fun `scaling keeps each tier's share`() {
        val half = home.scaled(0.5f)
        assertEquals(1000L, half.tier(TroopType.INFANTRY, 1))
        assertEquals(150L, half.tier(TroopType.INFANTRY, 4))
        assertEquals(1150L, half.infantry)
    }

    @Test fun `highest first fills with the best troops`() {
        val a = TierPicks.highestFirst(home, cap = 1000)
        assertEquals(1000L, a.units)
        assertEquals(300L, a.tier(TroopType.INFANTRY, 4))
        assertEquals(500L, a.tier(TroopType.CAVALRY, 4))
        assertEquals(200L, a.tier(TroopType.INFANTRY, 1))
    }

    @Test fun `meat shields put a thin low-tier layer in front`() {
        val best = TierPicks.highestFirst(home, cap = 600)
        assertEquals(0L, best.tier(TroopType.INFANTRY, 1))
        val a = TierPicks.withMeatShields(home, cap = 600)
        assertEquals(600L, a.units)
        assertEquals(90L, a.tier(TroopType.INFANTRY, 1))       // 15% of the march
        assertEquals(300L, a.tier(TroopType.INFANTRY, 4))
        assertEquals(210L, a.tier(TroopType.CAVALRY, 4))
    }

    @Test fun `only one tier means no shields`() {
        val one = Army.of(PlayerEmpire(infantry = 100, troopTiers = mapOf("infantry" to 3L)))
        assertEquals(TierPicks.highestFirst(one, 60), TierPicks.withMeatShields(one, 60))
    }

    @Test fun `upgrading costs the difference`() {
        val c = TroopTiers.upgradeCost(TroopType.INFANTRY, 1, 3, 10)
        val a = com.example.data.TroopRoster.of(TroopType.INFANTRY, 1); val b = com.example.data.TroopRoster.of(TroopType.INFANTRY, 3)
        assertEquals((b.food - a.food) * 10, c.food)
        assertEquals((b.gold - a.gold).coerceAtLeast(0) * 10, c.gold)
    }

    @Test fun `wounded tiers are read`() {
        val e = PlayerEmpire(woundedStacks = mapOf("infantry" to mapOf("1" to 30L, "3" to 5L)))
        assertEquals(mapOf(1 to 30L, 3 to 5L), TroopTiers.woundedStacks(e, TroopType.INFANTRY))
    }
}
