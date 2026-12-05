package com.example.data

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull

/** One thing that dropped (part 138, cf_roll_loot items). [rarity] 1 Common .. 5 Sovereign. */
data class LootDrop(val item: String, val label: String, val qty: Long, val rarity: Int, val lucky: Boolean = false)

/** One line of "Possible drops" (loot_preview): [lo]..[hi] at this level, [chance] per kill (0..1). */
data class LootChance(
    val item: String, val label: String, val lo: Long, val hi: Long, val chance: Double, val rarity: Int,
    val pity: Int? = null, val first: Boolean = false, val mvp: Boolean = false
)

/** One Loot Log entry (my_loot_log). */
data class LootLogEntry(val id: Long, val source: String, val label: String, val items: List<LootDrop>, val best: Int, val atMs: Long)

/** A monster family's own material (part 138). */
data class FamilyMaterial(val key: String, val title: String, val icon: String, val monster: String)

object Loot {
    val FAMILIES = listOf(
        FamilyMaterial("HIDE", "Beast Hide", "🐾", "Beast Pack"),
        FamilyMaterial("SILVER", "Stolen Silver", "🥈", "Bandit Raiders"),
        FamilyMaterial("FEATHER", "Harpy Feather", "🪶", "Harpy Brood"),
        FamilyMaterial("ORE", "Golem Ore", "⛏", "Iron Golem"),
        FamilyMaterial("RUNE", "Outpost Rune", "🔣", "Fortified Outpost"),
    )
    const val SIGIL = "SIGIL"

    fun family(key: String): FamilyMaterial = FAMILIES.firstOrNull { it.key == key } ?: FAMILIES[0]
    /** The family a monster level drops: Lv 1, 6, 11.. Beast Hide, Lv 2, 7.. Stolen Silver, and so on. */
    fun familyOfLevel(level: Int): FamilyMaterial = FAMILIES[(level.coerceAtLeast(1) - 1) % 5]
    /** The family material each gear slot needs (cf_slot_family). */
    fun slotFamily(slot: GearSlot): FamilyMaterial = family(when (slot) {
        GearSlot.MAIN_HAND -> "ORE"; GearSlot.OFF_HAND -> "RUNE"; GearSlot.HELMET -> "FEATHER"
        GearSlot.ACCESSORY -> "SILVER"; else -> "HIDE"
    })
    /** Family materials to forge a grade (cf_forge_family_cost): 0 / 2 / 4 / 6 / 8. */
    fun familyCost(grade: Int): Long = 2L * (grade.coerceIn(1, 5) - 1)
    fun sigilCost(grade: Int): Long = if (grade >= 5) 1L else 0L

    fun have(e: PlayerEmpire, key: String): Long = e.materials[key] ?: 0L

    fun rarityName(r: Int) = when (r) { 5 -> "Sovereign"; 4 -> "Legendary"; 3 -> "Epic"; 2 -> "Rare"; else -> "Common" }
    fun rarityColor(r: Int): Long = GearRarity.of(r.coerceIn(1, 5)).color

    fun icon(item: String): String = when {
        item == "CRATE_FT" || item.startsWith("CRATE_") -> "📦"
        item == "XP" -> "✨"
        item.startsWith("SPEEDUP_") -> "⏱"
        item.startsWith("MAT_") -> "◆"
        item.startsWith("FAM_") -> family(item.removePrefix("FAM_")).icon
        item == "FAM_ANY" -> "🎲"
        item == SIGIL -> "👑"
        item == "MEDALS" -> "🎖"
        item == "TOMES" -> "📘"
        item.startsWith("SHARD_") -> "🧩"
        item == "GEMS" -> "💎"
        item.startsWith("GEAR_") -> "🛡"
        else -> "🎁"
    }

    fun amountText(lo: Long, hi: Long): String = if (lo == hi) formatCompact(lo) else "${formatCompact(lo)}–${formatCompact(hi)}"

    fun chanceText(c: Double): String = when {
        c >= 0.9995 -> "Always"
        c >= 0.1 -> "${Math.round(c * 100)}%"
        c >= 0.01 -> "%.1f%%".format(c * 100)
        else -> "%.2f%%".format(c * 100)
    }

    // ------------------------------------------------------------ parsing
    private fun JsonElement?.str(): String = (this as? JsonPrimitive)?.contentOrNull.orEmpty()
    private fun JsonElement?.num(): Double = (this as? JsonPrimitive)?.doubleOrNull ?: 0.0
    private fun JsonElement?.bool(): Boolean = (this as? JsonPrimitive)?.booleanOrNull ?: false

    fun parseDrops(a: JsonElement?): List<LootDrop> = (a as? JsonArray).orEmpty().mapNotNull { el ->
        val o = el as? JsonObject ?: return@mapNotNull null
        val item = o["item"].str().ifEmpty { return@mapNotNull null }
        LootDrop(item, o["label"].str().ifEmpty { item }, o["qty"].num().toLong(), o["rarity"].num().toInt().coerceIn(1, 5), o["lucky"].bool())
    }

    fun parsePreview(a: JsonElement?): List<LootChance> = (a as? JsonArray).orEmpty().mapNotNull { el ->
        val o = el as? JsonObject ?: return@mapNotNull null
        val item = o["item"].str().ifEmpty { return@mapNotNull null }
        LootChance(item, o["label"].str().ifEmpty { item }, o["lo"].num().toLong(), o["hi"].num().toLong(), o["chance"].num(),
            o["rarity"].num().toInt().coerceIn(1, 5), (o["pity"] as? JsonPrimitive)?.doubleOrNull?.toInt(), o["first"].bool(), o["mvp"].bool())
    }

    fun parseLog(a: JsonElement?): List<LootLogEntry> = (a as? JsonArray).orEmpty().mapNotNull { el ->
        val o = el as? JsonObject ?: return@mapNotNull null
        LootLogEntry(o["id"].num().toLong(), o["source"].str(), o["label"].str(), parseDrops(o["items"]),
            o["best"].num().toInt().coerceIn(1, 5), o["at"].str().toEpochMs())
    }
}
