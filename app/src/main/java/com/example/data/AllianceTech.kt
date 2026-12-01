package com.example.data

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** The alliance tech tree (part 66, cf_atech_*). [unit] follows each value. */
enum class AllianceNode(val branch: String, val title: String, val icon: String, val what: String, val unit: String, val needsTurf: Boolean = false) {
    GRAND_CHARTER("Growth", "Grand Charter", "📜", "More members (50 → 100)", " members"),
    BROTHERHOOD_HELPS("Growth", "Brotherhood Helps", "🤝", "Each alliance help cuts extra time", "s"),
    SHARED_BLUEPRINTS("Growth", "Shared Blueprints", "📐", "Construction & research speed", "%"),
    BANNER_EXPANSION("Territory", "Banner Expansion", "🚩", "More territory banners (10 → 40)", " banners", true),
    HOMELAND_HARVEST("Territory", "Homeland Harvest", "🌾", "Gathering inside alliance territory", "%", true),
    TAX_HAVEN("Territory", "Tax Haven", "⚖", "Lower trade tax", "%"),
    WARHORN_ASSEMBLY("War", "Warhorn Assembly", "📯", "Rally march speed", "%"),
    COALITION_PHALANX("War", "Coalition Phalanx", "🛡", "Rally capacity", "%"),
    TURF_SUPREMACY("War", "Turf Supremacy", "⚔", "ATK, DEF & HP inside alliance territory", "%", true);

    companion object { val BRANCHES = listOf("Growth", "Territory", "War") }
}

data class TechNodeState(val node: AllianceNode, val level: Int, val max: Int, val xp: Long, val need: Long?, val value: Double, val next: Double) {
    val maxed get() = level >= max
    val full get() = need != null && xp >= need
    val progress get() = if (need == null || need <= 0) 1f else (xp.toFloat() / need).coerceIn(0f, 1f)
}

data class AllianceTechState(
    val charges: Int = 0, val nextChargeMs: Long = 0, val honorCoins: Long = 0, val canResearch: Boolean = false, val memberCap: Int = 50,
    val nodes: List<TechNodeState> = emptyList()
) {
    companion object {
        const val MAX_CHARGES = 20
        const val RES_FOOD = 5_000L; const val RES_WOOD = 5_000L; const val RES_STONE = 1_000L
        const val GEMS = 20L
        private fun JsonObject.n(k: String) = (this[k] as? JsonPrimitive)?.content?.toDoubleOrNull()
        fun parse(o: JsonObject) = AllianceTechState(
            o.n("charges")?.toInt() ?: 0, (o["next_charge"] as? JsonPrimitive)?.content.toEpochMs(), o.n("honor_coins")?.toLong() ?: 0,
            (o["can_research"] as? JsonPrimitive)?.content == "true", o.n("member_cap")?.toInt() ?: 50,
            (o["nodes"] as? JsonArray).orEmpty().mapNotNull { el ->
                val j = el as? JsonObject ?: return@mapNotNull null
                val node = AllianceNode.entries.firstOrNull { it.name == (j["node"] as? JsonPrimitive)?.content } ?: return@mapNotNull null
                TechNodeState(node, j.n("level")?.toInt() ?: 0, j.n("max")?.toInt() ?: 1, j.n("xp")?.toLong() ?: 0, j.n("need")?.toLong(),
                    j.n("value") ?: 0.0, j.n("next") ?: 0.0)
            }
        )
    }
}
