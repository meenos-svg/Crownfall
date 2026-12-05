package com.example.data

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * Gear grades (part 55). [lordLevel] needed to forge or wear; stat ranges per piece in percent:
 * primary [pLo]..[pHi], secondary [sLo]..[sHi], speed/economy [uLo]..[uHi]. UNFORGED = empty slot.
 */
enum class GearRarity(
    val title: String, val color: Long, val lordLevel: Int, val power: Long, val forgeGold: Long,
    val pLo: Double, val pHi: Double, val sLo: Double, val sHi: Double, val uLo: Double, val uHi: Double
) {
    UNFORGED("Empty", 0xFF6B7280, 1, 0, 0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0),
    COMMON("Common", 0xFF9CA3AF, 1, 1_200, 5_000, 2.0, 4.0, 1.0, 2.0, 3.0, 6.0),
    RARE("Rare", 0xFF4A9EFF, 10, 3_800, 20_000, 5.0, 8.5, 2.5, 4.5, 7.0, 12.0),
    EPIC("Epic", 0xFFB06BF5, 20, 11_500, 75_000, 10.0, 15.0, 5.0, 8.0, 13.0, 20.0),
    LEGENDARY("Legendary", 0xFFF0B44C, 32, 32_000, 250_000, 17.0, 24.0, 8.5, 13.0, 22.0, 32.0),
    SOVEREIGN("Sovereign", 0xFFE8534A, 42, 85_000, 800_000, 26.0, 35.0, 13.0, 18.0, 34.0, 45.0);

    companion object { fun of(grade: Int): GearRarity = entries[grade.coerceIn(0, 5)] }
}

/** The six equipment slots (part 55), with what each one rolls. */
enum class GearSlot(val title: String, val itemName: String, val icon: String, val rolls: String) {
    MAIN_HAND("Main-Hand", "Weapon", "⚔", "Class ATK + class ATK • Class ATK or Lethality"),
    OFF_HAND("Off-Hand", "Shield / Tome / Relic", "🛡", "Class ATK + class DEF • March Speed or Trap ATK"),
    HELMET("Helmet", "Helm", "⛑", "All HP + class DEF • Class DEF, or Research / Construction Speed"),
    CHEST("Chest", "Cuirass", "🥋", "Class DEF + All HP • Class DEF"),
    BOOTS("Boots", "Greaves", "🥾", "March Speed + Gathering Speed • Class ATK, or Construction Speed"),
    ACCESSORY("Accessory", "Ring / Compass", "💍", "War: All ATK + All HP • All DEF  |  Economy: Construction + Research • Training");

    companion object { fun fromRaw(raw: String?): GearSlot? = entries.firstOrNull { it.name == raw } }
}

/** One forged piece. */
data class GearItem(
    val id: String, val slot: GearSlot, val grade: Int, val focus: String,
    val stats: Map<String, Double>, val power: Long, val equipped: Boolean
) {
    val rarity: GearRarity get() = GearRarity.of(grade)
}

/** Everything in the Armory (my_gear()). [materials] by grade 1..5. */
data class GearState(
    val items: List<GearItem> = emptyList(),
    val materials: Map<Int, Long> = emptyMap(),
    val presets: Set<String> = emptySet(),
    val activePreset: String = "",
    val stats: Map<String, Double> = emptyMap()
) {
    companion object {
        private fun num(e: Any?): Double = (e as? JsonPrimitive)?.contentOrNull?.toDoubleOrNull() ?: 0.0
        fun parse(o: JsonObject): GearState {
            val items = (o["items"] as? JsonArray).orEmpty().mapNotNull { el ->
                val i = el as? JsonObject ?: return@mapNotNull null
                val slot = GearSlot.fromRaw((i["slot"] as? JsonPrimitive)?.contentOrNull) ?: return@mapNotNull null
                GearItem(
                    id = (i["id"] as? JsonPrimitive)?.contentOrNull.orEmpty(), slot = slot, grade = num(i["grade"]).toInt(),
                    focus = (i["focus"] as? JsonPrimitive)?.contentOrNull ?: "WAR",
                    stats = (i["stats"] as? JsonObject)?.mapValues { num(it.value) }.orEmpty(),
                    power = num(i["power"]).toLong(), equipped = (i["equipped"] as? JsonPrimitive)?.contentOrNull == "true"
                )
            }
            val mats = (o["materials"] as? JsonObject)?.mapNotNull { (k, v) -> k.toIntOrNull()?.let { it to num(v).toLong() } }?.toMap().orEmpty()
            return GearState(items, mats, (o["presets"] as? JsonObject)?.keys.orEmpty(),
                (o["active_preset"] as? JsonPrimitive)?.contentOrNull.orEmpty(), (o["stats"] as? JsonObject)?.mapValues { num(it.value) }.orEmpty())
        }
    }
}

object Gear {
    /** Forge fusion-time cut: 2% a level, 50% at Lv 25 (part 73, cf_fuse_secs). */
    fun fuseCutPct(e: PlayerEmpire): Long = (e.forgeLevel.coerceAtLeast(1L) * 2).coerceAtMost(50L)
    /** Seconds to fuse [n] materials into grade [outGrade] (2..5). */
    fun fuseSecs(e: PlayerEmpire, outGrade: Int, n: Int): Long {
        val per = when (outGrade) { 2 -> 300L; 3 -> 1_200L; 4 -> 3_600L; else -> 14_400L }
        return kotlin.math.ceil(n * per * (1 - fuseCutPct(e) / 100.0)).toLong().coerceAtLeast(1L)
    }

    const val MATERIALS_PER_FORGE = 6L
    const val SET_BONUS = 15.0

    /** Grade of the piece worn in a slot (players.gear: slot -> grade). */
    fun rarity(e: PlayerEmpire, s: GearSlot): GearRarity = GearRarity.of((e.gear[s.name] ?: 0L).toInt())

    /** One stat from worn gear, set bonus included (players.gear_stats). */
    fun stat(e: PlayerEmpire?, key: String): Double = e?.gearStats?.get(key) ?: 0.0

    fun attackPct(e: PlayerEmpire): Double = stat(e, "atk_all")
    fun defensePct(e: PlayerEmpire): Double = stat(e, "def_all")
    @Suppress("UNUSED_PARAMETER")
    fun siegePct(e: PlayerEmpire): Double = 0.0
    fun power(e: PlayerEmpire): Long = Math.round(stat(e, "power"))

    fun materials(e: PlayerEmpire, grade: Int): Long = e.materials[grade.toString()] ?: 0L

    /** Forging gold after the Forge's discount: -2% a Forge level, up to -50% (forge_gear). */
    fun forgeGold(e: PlayerEmpire, grade: Int): Long =
        Math.round(GearRarity.of(grade).forgeGold * (1.0 - e.forgeLevel.coerceIn(1L, 25L) / 100.0))   // -1% per Forge level (part 56)

    /** Why a piece of this grade can't be forged now, or null. */
    fun forgeBlocker(e: PlayerEmpire, grade: Int, armorySize: Int = 0, slot: GearSlot? = null): String? {
        val r = GearRarity.of(grade)
        val fam = slot?.let { Loot.slotFamily(it) }
        val famNeed = Loot.familyCost(grade)
        return when {
            Lord.level(e.honor) < r.lordLevel -> "${r.title} needs Lord Lv ${r.lordLevel}"
            materials(e, grade) < MATERIALS_PER_FORGE -> "Needs $MATERIALS_PER_FORGE grade-$grade materials (have ${materials(e, grade)})"
            fam != null && Loot.have(e, fam.key) < famNeed ->
                "Needs $famNeed ${fam.title} (have ${Loot.have(e, fam.key)}): hunt ${fam.monster} monsters"
            grade >= 5 && Loot.have(e, Loot.SIGIL) < 1 -> "Needs a Sovereign Sigil: only the Sovereign Behemoth drops them"
            e.gold < forgeGold(e, grade) -> "Needs ${"%,d".format(forgeGold(e, grade))} Gold"
            armorySize >= 60 -> "Armory full (60): dismantle some pieces"
            else -> null
        }
    }

    /** Highest grade this lord could forge now (0 = none). */
    fun bestForgeable(e: PlayerEmpire): Int = (5 downTo 1).firstOrNull { forgeBlocker(e, it) == null } ?: 0

    private val CLASS = mapOf("infantry" to "Infantry", "cavalry" to "Cavalry", "archers" to "Ranged", "mages" to "Mage", "siege" to "Siege", "all" to "All troop")

    fun statLabel(key: String): String = when {
        key.startsWith("atk_") -> "${CLASS[key.removePrefix("atk_")] ?: key} ATK"
        key.startsWith("def_") -> "${CLASS[key.removePrefix("def_")] ?: key} DEF"
        key.startsWith("hp_") -> "${CLASS[key.removePrefix("hp_")] ?: key} HP"
        else -> when (key) {
            "lethality" -> "Lethality"; "march_speed" -> "March Speed"; "gather_speed" -> "Gathering Speed"
            "trap_atk" -> "Trap ATK"; "build_speed" -> "Construction Speed"; "research_speed" -> "Research Speed"
            "train_speed" -> "Training Speed"; "set_bonus" -> "Sovereign set bonus"; "power" -> "Power"; else -> key
        }
    }

    fun describe(stats: Map<String, Double>): String =
        stats.entries.filter { it.key != "power" }.joinToString(" • ") { "+${"%.1f".format(it.value).removeSuffix(".0")}% ${statLabel(it.key)}" }

    fun sovereignWorn(e: PlayerEmpire): Int = GearSlot.entries.count { rarity(e, it) == GearRarity.SOVEREIGN }
}
