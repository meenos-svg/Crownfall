package com.example

import com.example.data.BattleDetails
import com.example.data.Gear
import com.example.data.GearSlot
import com.example.data.Loot
import com.example.data.PlayerEmpire
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Part 138: drop parsing, family materials and the forge's new costs. */
class LootTest {
    @Test fun familiesFollowMonsterLevels() {
        assertEquals("HIDE", Loot.familyOfLevel(1).key)
        assertEquals("SILVER", Loot.familyOfLevel(7).key)
        assertEquals("RUNE", Loot.familyOfLevel(25).key)
        assertEquals("ORE", Loot.slotFamily(GearSlot.MAIN_HAND).key)
        assertEquals("HIDE", Loot.slotFamily(GearSlot.BOOTS).key)
        assertEquals(listOf(0L, 2L, 4L, 6L, 8L), (1..5).map { Loot.familyCost(it) })
    }

    @Test fun parsesPreviewAndDrops() {
        val pv = Loot.parsePreview(Json.parseToJsonElement("""[
            {"item":"GEMS","label":"Gems","lo":134,"hi":135,"chance":1,"rarity":2,"first":true},
            {"item":"MAT_4","label":"Legendary material","lo":1,"hi":1,"chance":0.204,"rarity":4,"pity":10}]"""))
        assertEquals(2, pv.size)
        assertTrue(pv[0].first)
        assertEquals(10, pv[1].pity)
        assertEquals("20%", Loot.chanceText(pv[1].chance))
        assertEquals("Always", Loot.chanceText(1.0))
        assertEquals("0.50%", Loot.chanceText(0.005))
        assertEquals("134–135", Loot.amountText(134, 135))

        val d = BattleDetails(Json.parseToJsonElement("""{"monster":{"level":5,
            "loot":[{"item":"FAM_RUNE","label":"Outpost Rune","qty":2,"rarity":2}],
            "first":[{"item":"GEMS","label":"Gems","qty":45,"rarity":2}]}}""") as JsonObject)
        assertEquals("FAM_RUNE", d.monsterLoot.single().item)
        assertEquals(45L, d.firstKill.single().qty)
        assertTrue(BattleDetails(JsonObject(emptyMap())).monsterLoot.isEmpty())
    }

    @Test fun forgeNeedsFamilyMaterialsAndSigil() {
        val rich = PlayerEmpire(honor = 50_000_000L, gold = 10_000_000L, forgeLevel = 1L,
            materials = mapOf("2" to 6L, "5" to 6L))
        // grade 1 needs no family material; grade 2 helmet needs 2 Harpy Feathers
        assertNotNull(Gear.forgeBlocker(rich, 2, slot = GearSlot.HELMET))
        assertNull(Gear.forgeBlocker(rich.copy(materials = rich.materials + ("FEATHER" to 2L)), 2, slot = GearSlot.HELMET))
        // grade 5 also needs a Sigil
        val g5 = rich.copy(materials = rich.materials + ("ORE" to 8L))
        assertTrue(Gear.forgeBlocker(g5, 5, slot = GearSlot.MAIN_HAND)!!.contains("Sigil"))
        assertNull(Gear.forgeBlocker(g5.copy(materials = g5.materials + ("SIGIL" to 1L)), 5, slot = GearSlot.MAIN_HAND))
    }
}
