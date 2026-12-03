package com.example.data

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.math.pow
import kotlin.math.roundToLong

/** The four Alliance Tech tabs (part 117). */
enum class AllianceTab(val title: String, val icon: String) {
    GROWTH("Growth", "🏰"), ECONOMY("Economy", "🌾"), WARFARE("Warfare", "⚔"), TERRITORY("Territory", "🚩")
}

/** One node of the tree. Mirrors supabase alliance_tech_nodes (part 117); [art] reuses a painted icon where one fits. */
data class TechNodeDef(
    val id: String, val tab: AllianceTab, val title: String, val icon: String, val maxLevel: Int,
    val basePoints: Int, val baseSec: Int, val prereqs: List<Pair<String, Int>>, val stats: Map<String, Double>, val art: String? = null
) {
    /** Points to fill [level]: base x 1.35^(level-1), to the nearest 100. */
    fun requiredPoints(level: Int): Long = (basePoints * 1.35.pow(maxOf(level, 1) - 1) / 100.0).roundToLong() * 100
    /** Research seconds for [level]: base x 1.30^(level-1). */
    fun researchSeconds(level: Int): Long = (baseSec * 1.30.pow(maxOf(level, 1) - 1)).roundToLong()
    /** Each stat's total at [level]. */
    fun statsAt(level: Int): Map<String, Double> = stats.mapValues { it.value * level }
}

/** The 36-node Master Alliance Tech Tree. Keep in step with supabase/117_alliance_tech_v2.sql. */
object AllianceTechConfig {
    private fun n(id: String, tab: AllianceTab, title: String, icon: String, max: Int, pts: Int, sec: Int,
                  pre: List<Pair<String, Int>>, stats: Map<String, Double>, art: String? = null) =
        TechNodeDef(id, tab, title, icon, max, pts, sec, pre, stats, art)

    private val G = AllianceTab.GROWTH; private val E = AllianceTab.ECONOMY; private val W = AllianceTab.WARFARE; private val T = AllianceTab.TERRITORY

    val NODES: List<TechNodeDef> = listOf(
        // Tab 1: Alliance Growth
        n("all_great_alliance", G, "Great Alliance I", "👥", 10, 2_000, 1_800, emptyList(), mapOf("alliance_member_cap_flat" to 5.0), "tech_grand_charter"),
        n("all_helping_hands", G, "Helping Hands", "🤝", 10, 2_500, 2_400, listOf("all_great_alliance" to 2), mapOf("alliance_help_count_flat" to 1.0), "tech_brotherhood_helps"),
        n("all_swift_aid", G, "Swift Aid", "⏱", 10, 3_000, 2_400, listOf("all_helping_hands" to 2), mapOf("alliance_help_sec_flat" to 30.0)),
        n("all_banner_dominion", G, "Banner Dominion", "🚩", 10, 4_000, 3_600, listOf("all_great_alliance" to 3), mapOf("alliance_tower_limit_flat" to 2.0), "tech_banner_expansion"),
        n("all_treasury_vault", G, "Alliance Vault", "🏦", 10, 3_500, 3_600, listOf("all_banner_dominion" to 2), mapOf("alliance_depot_cap_pct" to 10.0), "tech_tax_haven"),
        n("all_generous_tribute", G, "Generous Tribute", "🎁", 10, 5_000, 5_400, listOf("all_swift_aid" to 3), mapOf("alliance_donation_reward_pct" to 2.0)),
        n("all_secondary_council", G, "Grand Council", "🏛", 1, 50_000, 43_200, listOf("all_generous_tribute" to 5, "all_banner_dominion" to 5), mapOf("alliance_research_slots_flat" to 1.0)),
        n("all_great_alliance_2", G, "Imperial Alliance", "👑", 5, 25_000, 28_800, listOf("all_great_alliance" to 10, "all_secondary_council" to 1), mapOf("alliance_member_cap_flat" to 4.0), "tech_grand_charter"),
        // Tab 2: Economy & Development
        n("all_bountiful_harvest", E, "Bountiful Harvest", "🌾", 15, 2_000, 1_800, emptyList(), mapOf("gather_food_speed_pct" to 1.5), "tech_homeland_harvest"),
        n("all_master_foresters", E, "Master Foresters", "🪵", 15, 2_000, 1_800, emptyList(), mapOf("gather_wood_speed_pct" to 1.5)),
        n("all_deep_quarrying", E, "Deep Quarrying", "🪨", 15, 3_000, 2_700, listOf("all_bountiful_harvest" to 3), mapOf("gather_stone_speed_pct" to 1.5)),
        n("all_gold_prospecting", E, "Gold Prospecting", "🪙", 15, 3_500, 3_600, listOf("all_master_foresters" to 3), mapOf("gather_gold_speed_pct" to 1.5)),
        n("all_heavy_wagons", E, "Heavy Wagons", "🛒", 10, 4_000, 3_600, listOf("all_deep_quarrying" to 3, "all_gold_prospecting" to 3), mapOf("troop_load_pct" to 2.0)),
        n("all_guild_masons", E, "Guild Masons", "🧱", 10, 5_000, 5_400, listOf("all_heavy_wagons" to 2), mapOf("construction_speed_pct" to 1.0), "tech_shared_blueprints"),
        n("all_shared_archives", E, "Shared Archives", "📚", 10, 5_000, 5_400, listOf("all_heavy_wagons" to 2), mapOf("research_speed_pct" to 1.0), "tech_shared_blueprints"),
        n("all_field_rations", E, "Field Rations", "🍖", 10, 6_000, 7_200, listOf("all_guild_masons" to 5, "all_shared_archives" to 5), mapOf("upkeep_reduction_pct" to 1.5)),
        // Tab 3: Warfare
        n("all_infantry_drills", W, "Phalanx Drills", "🛡", 15, 3_000, 3_600, emptyList(), mapOf("infantry_atk_pct" to 1.0, "infantry_def_pct" to 1.0)),
        n("all_cavalry_lances", W, "Warhorse Lances", "🐎", 15, 3_000, 3_600, emptyList(), mapOf("cavalry_atk_pct" to 1.0, "cavalry_def_pct" to 1.0)),
        n("all_ranged_fletching", W, "Bodkin Fletching", "🏹", 15, 3_000, 3_600, listOf("all_infantry_drills" to 2), mapOf("ranged_atk_pct" to 1.0, "ranged_def_pct" to 1.0)),
        n("all_mage_conclave", W, "Arcane Conclave", "🔮", 15, 3_000, 3_600, listOf("all_cavalry_lances" to 2), mapOf("mage_atk_pct" to 1.0, "mage_def_pct" to 1.0)),
        n("all_siege_torsion", W, "Torsion Engines", "🪓", 15, 3_000, 3_600, listOf("all_ranged_fletching" to 2, "all_mage_conclave" to 2), mapOf("siege_atk_pct" to 1.0, "siege_def_pct" to 1.0)),
        n("all_vanguard_vitality", W, "Frontline Vitality", "❤", 15, 5_000, 5_400, listOf("all_infantry_drills" to 5, "all_cavalry_lances" to 5), mapOf("infantry_hp_pct" to 1.0, "cavalry_hp_pct" to 1.0)),
        n("all_backline_vitality", W, "Backline Ward", "💠", 15, 5_000, 5_400, listOf("all_ranged_fletching" to 5, "all_mage_conclave" to 5, "all_siege_torsion" to 5),
            mapOf("ranged_hp_pct" to 1.0, "mage_hp_pct" to 1.0, "siege_hp_pct" to 1.0)),
        n("all_forced_march", W, "Forced March", "🥾", 10, 4_500, 4_800, listOf("all_vanguard_vitality" to 3), mapOf("march_speed_pct" to 1.5), "tech_warhorn_assembly"),
        n("all_monster_slayers", W, "Beast Slayers", "🐉", 10, 4_000, 3_600, listOf("all_forced_march" to 2), mapOf("monster_march_speed_pct" to 2.5, "pve_monster_dmg_pct" to 1.5)),
        n("all_war_drums", W, "War Drums", "🥁", 10, 8_000, 10_800, listOf("all_vanguard_vitality" to 5, "all_backline_vitality" to 5), mapOf("march_cap_flat" to 1_000.0)),
        n("all_grand_coalition", W, "Grand Coalition", "📯", 10, 10_000, 14_400, listOf("all_war_drums" to 3), mapOf("rally_cap_pct" to 2.0), "tech_coalition_phalanx"),
        n("all_total_war", W, "Oathsworn Supremacy", "⚔", 10, 15_000, 21_600, listOf("all_war_drums" to 5, "all_grand_coalition" to 5),
            mapOf("all_troop_atk_pct" to 1.0, "all_troop_def_pct" to 1.0, "all_troop_hp_pct" to 1.0), "tech_turf_supremacy"),
        // Tab 4: Territory, Garrison & Traps
        n("all_stone_bastions", T, "Stone Bastions", "🏯", 10, 3_500, 3_600, emptyList(), mapOf("alliance_building_durability_pct" to 5.0)),
        n("all_rapid_fortification", T, "Rapid Fortification", "🔨", 10, 3_500, 3_600, listOf("all_stone_bastions" to 2), mapOf("alliance_build_speed_pct" to 3.0)),
        n("all_deadly_ramparts", T, "Deadly Ramparts", "🪤", 15, 4_500, 5_400, listOf("all_stone_bastions" to 3), mapOf("trap_atk_pct" to 1.5, "wall_hp_pct" to 1.0)),
        n("all_reinforcement_roads", T, "King's Highways", "🛣", 10, 4_500, 5_400, listOf("all_rapid_fortification" to 3), mapOf("reinforce_march_speed_pct" to 3.0), "tech_warhorn_assembly"),
        n("all_homeland_zeal", T, "Homeland Zeal", "🔥", 10, 7_500, 9_000, listOf("all_deadly_ramparts" to 5, "all_reinforcement_roads" to 3),
            mapOf("territory_combat_atk_pct" to 1.0, "territory_combat_def_pct" to 1.0), "tech_turf_supremacy"),
        n("all_citadel_garrison", T, "Iron Garrison", "🗡", 10, 8_000, 10_800, listOf("all_homeland_zeal" to 3), mapOf("garrison_atk_pct" to 1.5, "garrison_hp_pct" to 1.5)),
        n("all_sanctuary_tents", T, "Sanctuary Medic Tents", "⛺", 10, 7_000, 9_000, listOf("all_citadel_garrison" to 3), mapOf("hospital_cap_pct" to 2.0, "healing_speed_pct" to 2.0)),
        n("all_unbreakable_realm", T, "Unbreakable Realm", "🏔", 5, 20_000, 28_800, listOf("all_citadel_garrison" to 8, "all_sanctuary_tents" to 5),
            mapOf("territory_death_to_wounded_pct" to 2.0))
    )

    val byId: Map<String, TechNodeDef> = NODES.associateBy { it.id }
    fun tab(t: AllianceTab): List<TechNodeDef> = NODES.filter { it.tab == t }
    const val SUB_STARS = 5
}

/** Names and formats for each stat key (shown on the tree and in battle reports). */
object AllianceStats {
    private val LABELS = mapOf(
        "alliance_member_cap_flat" to "Member capacity", "alliance_help_count_flat" to "Helps per timer", "alliance_help_sec_flat" to "Time cut per help",
        "alliance_tower_limit_flat" to "Banner limit", "alliance_depot_cap_pct" to "Daily trade cap", "alliance_donation_reward_pct" to "Donation Honor & Funds",
        "alliance_research_slots_flat" to "Research slots",
        "gather_food_speed_pct" to "Food gathering", "gather_wood_speed_pct" to "Wood gathering", "gather_stone_speed_pct" to "Stone gathering",
        "gather_gold_speed_pct" to "Gold gathering", "troop_load_pct" to "Troop load", "construction_speed_pct" to "Construction speed",
        "research_speed_pct" to "Research speed", "upkeep_reduction_pct" to "Food upkeep",
        "march_speed_pct" to "March speed", "monster_march_speed_pct" to "Monster march speed", "pve_monster_dmg_pct" to "Damage vs monsters",
        "march_cap_flat" to "March size", "rally_cap_pct" to "Rally capacity",
        "all_troop_atk_pct" to "All troop ATK", "all_troop_def_pct" to "All troop DEF", "all_troop_hp_pct" to "All troop HP",
        "alliance_building_durability_pct" to "Banner durability", "alliance_build_speed_pct" to "Fort build & repair speed",
        "trap_atk_pct" to "Trap ATK", "wall_hp_pct" to "Wall HP", "reinforce_march_speed_pct" to "Reinforce & rally speed",
        "territory_combat_atk_pct" to "ATK in territory", "territory_combat_def_pct" to "DEF in territory",
        "garrison_atk_pct" to "Defending ATK", "garrison_hp_pct" to "Defending HP",
        "hospital_cap_pct" to "Hospital capacity", "healing_speed_pct" to "Healing speed",
        "territory_death_to_wounded_pct" to "Deaths → wounded in territory"
    )
    private val CLASSES = mapOf("infantry" to "Infantry", "cavalry" to "Cavalry", "ranged" to "Ranged", "mage" to "Mage", "siege" to "Siege")

    fun label(key: String): String = LABELS[key] ?: run {
        val parts = key.split("_")
        val cls = CLASSES[parts.firstOrNull()]
        if (cls != null && parts.size == 3) "$cls ${parts[1].uppercase()}" else key
    }

    private fun num(v: Double) = if (v % 1.0 == 0.0) "%,d".format(v.toLong()) else "%.1f".format(v)

    /** "+15%", "+300s", "+10,000", "-15%". */
    fun format(key: String, v: Double): String = when {
        key == "upkeep_reduction_pct" -> "-${num(v)}%"
        key == "alliance_help_sec_flat" -> "+${num(v)}s"
        key.endsWith("_pct") -> "+${num(v)}%"
        else -> "+${num(v)}"
    }

    /** Stats the server stores but that have nothing to act on yet (no fort building timer, no depot). */
    val PENDING = setOf("alliance_build_speed_pct")

    fun isPercent(key: String) = key.endsWith("_pct")
}

data class TechNodeState(
    val def: TechNodeDef, val level: Int, val xp: Long, val need: Long?, val secs: Long?, val unlocked: Boolean, val researchEndsMs: Long?
) {
    val maxed get() = level >= def.maxLevel
    val full get() = need != null && xp >= need
    val progress get() = if (need == null || need <= 0) 1f else (xp.toFloat() / need).coerceIn(0f, 1f)
    /** 0-5 sub-stars: each is 20% of the level's points. */
    val stars get() = if (maxed) AllianceTechConfig.SUB_STARS else (progress * AllianceTechConfig.SUB_STARS).toInt().coerceIn(0, AllianceTechConfig.SUB_STARS)
    fun researching(nowMs: Long) = researchEndsMs != null && researchEndsMs > nowMs
    /** Prereqs not met yet, as "Name Lv N", given the alliance's current levels. */
    fun missing(levels: Map<String, Int>): List<String> = def.prereqs.filter { (id, lv) -> (levels[id] ?: 0) < lv }
        .map { (id, lv) -> "${AllianceTechConfig.byId[id]?.title ?: id} Lv $lv" }
}

data class DonationCard(val card: Int, val res: String?, val amount: Long, val free: Boolean, val gems: Long, val points: Long) {
    val resIcon get() = when (res) { "FOOD" -> "🌾"; "WOOD" -> "🪵"; "STONE" -> "🪨"; "GOLD" -> "🪙"; else -> "💎" }
    fun affordable(e: PlayerEmpire): Boolean = when {
        card == 3 -> e.gems >= gems
        free -> true
        else -> when (res) { "FOOD" -> e.food; "WOOD" -> e.timber; "STONE" -> e.stone; else -> e.gold } >= amount
    }
}

data class AllianceTechState(
    val honorCoins: Long = 0, val funds: Long = 0, val rank: Int = 0, val canResearch: Boolean = false, val memberCap: Int = 50,
    val recommended: String? = null, val slots: Int = 1,
    val cooldownLeftSec: Long = 0, val locked: Boolean = false, val cooldownCapSec: Long = 14_400, val cooldownStepSec: Long = 1_200, val clearGems: Long = 0,
    val cards: List<DonationCard> = emptyList(), val rewardPct: Double = 0.0, val sheet: Map<String, Double> = emptyMap(),
    val nodes: List<TechNodeState> = emptyList(), val loadedAtMs: Long = 0
) {
    val levels: Map<String, Int> get() = nodes.associate { it.def.id to it.level }
    fun node(id: String) = nodes.firstOrNull { it.def.id == id }
    /** Cooldown left now, counting down from when this was loaded. */
    fun cooldownLeft(nowMs: Long): Long = (cooldownLeftSec - (nowMs - loadedAtMs) / 1000).coerceAtLeast(0)
    fun overheated(nowMs: Long) = locked && cooldownLeft(nowMs) > 0
    fun researching(nowMs: Long) = nodes.filter { it.researching(nowMs) }

    companion object {
        private fun JsonObject.n(k: String) = (this[k] as? JsonPrimitive)?.content?.toDoubleOrNull()
        private fun JsonObject.s(k: String) = (this[k] as? JsonPrimitive)?.content?.takeIf { it != "null" }
        private fun JsonObject.b(k: String) = (this[k] as? JsonPrimitive)?.content == "true"

        fun parse(o: JsonObject, nowMs: Long = System.currentTimeMillis()): AllianceTechState {
            val cd = o["cooldown"] as? JsonObject
            return AllianceTechState(
                honorCoins = o.n("honor_coins")?.toLong() ?: 0, funds = o.n("funds")?.toLong() ?: 0, rank = o.n("rank")?.toInt() ?: 0,
                canResearch = o.b("can_research"), memberCap = o.n("member_cap")?.toInt() ?: 50, recommended = o.s("recommended"),
                slots = o.n("slots")?.toInt() ?: 1,
                cooldownLeftSec = cd?.n("left")?.toLong() ?: 0, locked = cd?.b("locked") ?: false, cooldownCapSec = cd?.n("cap")?.toLong() ?: 14_400,
                cooldownStepSec = cd?.n("step")?.toLong() ?: 1_200, clearGems = cd?.n("clear_gems")?.toLong() ?: 0,
                cards = (o["cards"] as? JsonArray).orEmpty().mapNotNull { el ->
                    val j = el as? JsonObject ?: return@mapNotNull null
                    DonationCard(j.n("card")?.toInt() ?: 0, j.s("res"), j.n("amount")?.toLong() ?: 0, j.b("free"), j.n("gems")?.toLong() ?: 0, j.n("points")?.toLong() ?: 0)
                },
                rewardPct = o.n("reward_pct") ?: 0.0,
                sheet = (o["sheet"] as? JsonObject).orEmpty().mapNotNull { (k, v) -> (v as? JsonPrimitive)?.content?.toDoubleOrNull()?.let { k to it } }.toMap(),
                nodes = (o["nodes"] as? JsonArray).orEmpty().mapNotNull { el ->
                    val j = el as? JsonObject ?: return@mapNotNull null
                    val def = AllianceTechConfig.byId[j.s("node")] ?: return@mapNotNull null
                    TechNodeState(def, j.n("level")?.toInt() ?: 0, j.n("xp")?.toLong() ?: 0, j.n("need")?.toLong(), j.n("secs")?.toLong(),
                        j.b("unlocked"), j.s("research_ends")?.toEpochMs()?.takeIf { it > 0 })
                },
                loadedAtMs = nowMs
            )
        }
    }
}

/** What one donation gave (for the crit pop-up). */
data class DonationResult(val node: String, val mult: Int, val points: Long, val honor: Long, val funds: Long, val locked: Boolean, val stamp: Long) {
    val title get() = when (mult) { 10 -> "JACKPOT!!! x10"; 5 -> "CRIT!! x5"; 2 -> "GREAT! x2"; else -> "" }
    companion object {
        fun parse(node: String, o: JsonObject, stamp: Long = System.currentTimeMillis()): DonationResult {
            fun n(k: String) = (o[k] as? JsonPrimitive)?.content?.toDoubleOrNull()?.toLong() ?: 0L
            return DonationResult(node, n("mult").toInt().coerceAtLeast(1), n("points"), n("honor"), n("funds"),
                (o["locked"] as? JsonPrimitive)?.content == "true", stamp)
        }
    }
}

enum class RankPeriod(val api: String, val title: String) { DAILY("DAILY", "Daily"), WEEKLY("WEEKLY", "Weekly"), ALL("ALL", "All Time") }

data class DonorRank(val playerId: String, val name: String, val points: Long) {
    companion object {
        fun parseList(a: JsonArray): List<DonorRank> = a.mapNotNull { el ->
            val j = el as? JsonObject ?: return@mapNotNull null
            DonorRank((j["player_id"] as? JsonPrimitive)?.content ?: "", (j["name"] as? JsonPrimitive)?.content ?: "",
                (j["points"] as? JsonPrimitive)?.content?.toDoubleOrNull()?.toLong() ?: 0)
        }
    }
}

/** The Alliance Store (part 117): R4/R5 stock it with Funds, members buy from stock with Honor Coins. */
data class AllianceStoreState(val funds: Long = 0, val honorCoins: Long = 0, val canStock: Boolean = false, val stock: Map<String, Int> = emptyMap(),
                              val fundPrice: Map<String, Long> = emptyMap()) {
    companion object {
        fun parse(o: JsonObject): AllianceStoreState {
            fun n(j: JsonObject, k: String) = (j[k] as? JsonPrimitive)?.content?.toDoubleOrNull()?.toLong() ?: 0L
            val items = (o["items"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
            return AllianceStoreState(n(o, "funds"), n(o, "honor_coins"), (o["can_stock"] as? JsonPrimitive)?.content == "true",
                items.associate { ((it["item"] as? JsonPrimitive)?.content ?: "") to n(it, "stock").toInt() },
                items.associate { ((it["item"] as? JsonPrimitive)?.content ?: "") to n(it, "funds") })
        }
    }
}
