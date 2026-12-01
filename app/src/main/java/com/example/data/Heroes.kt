package com.example.data

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Hero rarities (part 58). [mult] scales skill-medal costs. */
enum class HeroRarity(val level: Int, val title: String, val color: Long, val maxLevel: Int, val maxStat: Int, val maxMarch: Long,
                      val skillLo: Int, val skillHi: Int, val maxPower: Long, val medalMult: Double, val starCosts: IntArray) {
    RARE(1, "Rare", 0xFF4A90E2, 40, 10, 3_000, 250, 500, 18_000, 0.5, intArrayOf(10, 11, 27, 65, 137)),
    EPIC(2, "Epic", 0xFF9B59B6, 50, 16, 6_000, 400, 850, 42_000, 0.75, intArrayOf(10, 15, 39, 93, 193)),
    LEGENDARY(3, "Legendary", 0xFFE5B53A, 50, 24, 10_000, 600, 1300, 85_000, 1.0, intArrayOf(10, 20, 50, 120, 250)),
    SOVEREIGN(4, "Sovereign", 0xFFC0392B, 50, 32, 15_000, 800, 1750, 140_000, 1.35, intArrayOf(10, 27, 67, 161, 335));

    val skillCount get() = if (this == RARE) 3 else 4
    val totalShards get() = starCosts.sum()

    companion object { fun of(level: Int) = entries.first { it.level == level.coerceIn(1, 4) } }
}

data class HeroDef(
    val key: String, val name: String, val rarity: HeroRarity, val heroClass: String, val title: String, val skills: List<String>,
    /** What the hero adds at Lv 50, 5 stars and skill 2 at Lv 10 (hero_defs.passive, part 63). */
    val passive: Map<String, Int> = emptyMap(),
    /** Classes whose damage the active and awakened skills boost. */
    val skillClasses: List<String> = listOf(heroClass),
    val source: String = ""
) {
    /** Class shown to players. */
    val classLabel: String get() = when (heroClass) {
        "infantry" -> "Infantry"; "cavalry" -> "Cavalry"; "archers" -> "Ranged"; "mages" -> "Mage"; "siege" -> "Siege"
        "garrison" -> "Garrison"; else -> "Universal"
    }
    val icon: String get() = when (heroClass) {
        "infantry" -> "🛡"; "cavalry" -> "🐎"; "archers" -> "🏹"; "mages" -> "🔮"; "siege" -> "🪨"; "garrison" -> "🏰"; else -> "✶"
    }
}

/** One of your heroes: stars 0 = shards only, not summoned yet. */
data class OwnedHero(val key: String, val stars: Int = 0, val shards: Int = 0, val level: Int = 1, val xp: Long = 0L,
                     val skills: List<Int> = listOf(0, 0, 0, 0)) {
    val summoned get() = stars >= 1
}

data class HeroState(
    val medals: Long = 0, val tomes: Long = 0, val march: List<String> = emptyList(), val slots: Int = 1, val lordLevel: Int = 1,
    val owned: Map<String, OwnedHero> = emptyMap(),
    /** Heroes out on marches right now (part 78). */
    val busy: List<String> = emptyList()
) {
    fun of(key: String): OwnedHero = owned[key] ?: OwnedHero(key)
    /** Summoned heroes that can lead a new march. */
    val free: List<String> get() = owned.values.filter { it.summoned && it.key !in busy }.map { it.key }
    /** What a new march takes if you don't pick: your leading heroes that are free (same as dispatch_march). */
    val defaultMarch: List<String> get() = march.take(slots).filter { it in free }

    companion object {
        private fun JsonObject.num(k: String) = (this[k] as? JsonPrimitive)?.content?.toDoubleOrNull()?.toLong() ?: 0L
        fun parse(o: JsonObject): HeroState = HeroState(
            medals = o.num("medals"), tomes = o.num("tomes"), slots = o.num("slots").toInt().coerceAtLeast(1), lordLevel = o.num("lord_level").toInt(),
            march = (o["march"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.content },
            busy = (o["busy"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.content },
            owned = (o["heroes"] as? JsonArray).orEmpty().mapNotNull { el ->
                val h = el as? JsonObject ?: return@mapNotNull null
                val key = (h["key"] as? JsonPrimitive)?.content ?: return@mapNotNull null
                key to OwnedHero(key, h.num("stars").toInt(), h.num("shards").toInt(), h.num("level").toInt().coerceAtLeast(1), h.num("xp"),
                    (h["skills"] as? JsonArray).orEmpty().map { (it as? JsonPrimitive)?.content?.toIntOrNull() ?: 0 }.ifEmpty { listOf(0, 0, 0, 0) })
            }.toMap()
        )
    }
}

/** Hero rules (part 58), same as cf_hero_* on the server. */
object Heroes {
    private fun h(key: String, name: String, r: Int, cls: String, title: String, skills: List<String>, passive: Map<String, Int>,
                  source: String, classes: List<String> = listOf(cls)) =
        HeroDef(key, name, HeroRarity.of(r), cls, title, if (r == 1) skills.take(3) else skills, passive, classes, source)

    /** The 15 launch heroes (part 63), same as hero_defs. */
    val ROSTER: List<HeroDef> = listOf(
        h("BRAM", "Bram Ironhand", 1, "infantry", "Infantry · Gathering", listOf("Shield Bash", "Stonehand", "Pack Column"),
            mapOf("def_infantry" to 10, "gather_stone" to 18), "Tutorial"),
        h("ROWAN", "Rowan Swift", 1, "cavalry", "Cavalry · Scouting", listOf("Outrider Slash", "Swift Hooves", "Pack Column"),
            mapOf("march_speed" to 10, "gather_food" to 18), "Silver Key"),
        h("MIRA", "Mira Timberbow", 1, "archers", "Ranged · Gathering", listOf("Splitting Volley", "Timber Sense", "Pack Column"),
            mapOf("atk_archers" to 10, "gather_timber" to 18), "Silver Key"),
        h("DELVER", "Aldric Delver", 1, "siege", "Siege · Load", listOf("Sapper Charge", "Deep Packs", "Pack Column"),
            mapOf("load" to 25, "gather_gold" to 18, "atk_siege" to 16, "hp_siege" to 16), "Silver Key"),
        h("GARRICK", "Sir Garrick", 2, "infantry", "Infantry · Wall", listOf("Bastion Phalanx", "Shieldwall", "Iron Column", "Unyielding"),
            mapOf("def_infantry" to 16, "hp_infantry" to 16, "trap_hp" to 10), "Chapter 1"),
        h("VAELEN", "Vaelen Thorne", 2, "cavalry", "Cavalry · Monsters", listOf("Flank Skewer", "Beastbane", "Iron Column", "Hunter Unbound"),
            mapOf("atk_cavalry" to 16, "monster" to 25), "Chapter 3"),
        h("LYRA", "Lyra Stormfeather", 2, "archers", "Ranged", listOf("Pinning Rain", "Stormfletch", "Iron Column", "Tempest Quiver"),
            mapOf("atk_archers" to 16, "hp_archers" to 16, "vs_infantry" to 8), "Gold Key · 7-Day Event"),
        h("SERAPHINA", "Seraphina Hex", 2, "mages", "Mage", listOf("Void Nova", "Hexcraft", "Iron Column", "Null Crown"),
            mapOf("atk_mages" to 16, "pierce_mages" to 8), "Chapter 9"),
        h("TORVIN", "Torvin Crank", 2, "siege", "Siege · Traps", listOf("Breaching Shot", "Gearwright", "Iron Column", "Wallsplitter"),
            mapOf("atk_siege" to 24, "def_siege" to 24, "hp_siege" to 24, "trap_atk" to 15), "Gold Key"),
        h("KAELOR", "Thane Kaelor", 3, "infantry", "Infantry · Garrison", listOf("Iron Judgment", "Thane's Oath", "Grand Column", "Unbroken"),
            mapOf("atk_infantry" to 24, "def_infantry" to 24, "hp_infantry" to 24), "Chapter 12 · Gold Key"),
        h("DRAVEN", "Lord Draven", 3, "cavalry", "Cavalry · Rally", listOf("Dread Stampede", "Dread Riders", "Grand Column", "Trample"),
            mapOf("atk_cavalry" to 24, "hp_cavalry" to 24, "flank" to 15), "Gold Key · Arena"),
        h("SYLVA", "Sylva Hawkseye", 3, "archers", "Ranged", listOf("Heartseeker Barrage", "Hawk's Eye", "Grand Column", "Deadeye"),
            mapOf("atk_archers" to 24, "def_archers" to 24, "lethality" to 10), "Gold Key · Duel"),
        h("MALAKOR", "Malakor Runebinder", 3, "mages", "Mage", listOf("Arcane Cataclysm", "Runebound", "Grand Column", "Rune Storm"),
            mapOf("atk_mages" to 24, "hp_mages" to 24, "pierce_mages" to 12), "Gold Key · Expedition"),
        h("VULKAN", "Vulkan Ironmaw", 4, "cavalry", "Cavalry & Infantry · Rally", listOf("Sovereign Cleave", "Ironmaw", "Sovereign Host", "Sovereign Aura"),
            mapOf("atk_cavalry" to 32, "def_cavalry" to 32, "hp_cavalry" to 32, "atk_infantry" to 32, "def_infantry" to 32, "hp_infantry" to 32),
            "Throne War · Sovereign Key", listOf("cavalry", "infantry")),
        h("AURELIA", "Empress Aurelia", 4, "mages", "Mage & Ranged · All", listOf("Crimson Eclipse", "Empress's Gaze", "Sovereign Host", "Sovereign Aura"),
            mapOf("atk_mages" to 32, "def_mages" to 32, "hp_mages" to 32, "atk_archers" to 32, "def_archers" to 32, "hp_archers" to 32, "all" to 5),
            "Sovereign Key · VIP", listOf("mages", "archers", "siege"))
    )
    fun def(key: String): HeroDef? = ROSTER.firstOrNull { it.key == key }

    /** XP to reach each level (index 0 = Lv 1), 1,850,000 at Lv 50. */
    val XP: LongArray = longArrayOf(0L, 2480L, 5180L, 8120L, 11330L, 14830L, 18640L, 22790L, 27320L, 32260L, 37640L, 43500L, 49890L, 56860L, 64450L, 72730L, 81750L, 91580L, 102300L, 113980L, 126720L, 140600L, 155730L, 172220L, 190200L, 209800L, 231160L, 254440L, 279820L, 307480L, 337630L, 370490L, 406310L, 445360L, 487920L, 534310L, 584880L, 640000L, 700080L, 765560L, 836940L, 914740L, 999540L, 1091980L, 1192740L, 1302560L, 1422270L, 1552750L, 1694970L, 1850000L)
    const val TOME_XP = 1_000L
    fun xpFor(level: Int): Long = XP[level.coerceIn(1, 50) - 1]
    fun levelCap(d: HeroDef, lordLevel: Int): Int = minOf(d.rarity.maxLevel, lordLevel.coerceAtLeast(1))

    fun starCost(d: HeroDef, toStar: Int): Int = d.rarity.starCosts[toStar.coerceIn(1, 5) - 1]
    fun skillCap(stars: Int): Int = intArrayOf(0, 3, 5, 7, 9, 10)[stars.coerceIn(0, 5)]
    fun skillOpen(d: HeroDef, stars: Int, idx: Int): Boolean = if (idx == 4) d.rarity != HeroRarity.RARE && stars >= 5 else stars >= idx
    /** Medals to raise a skill to [to] (2..10). */
    fun medalCost(d: HeroDef, to: Int): Long =
        Math.round(longArrayOf(0, 50, 120, 250, 500, 900, 1500, 2500, 4000, 6500)[to.coerceIn(1, 10) - 1] * d.rarity.medalMult)
    fun starFactor(stars: Int): Double = doubleArrayOf(0.0, 0.55, 0.65, 0.75, 0.87, 1.0)[stars.coerceIn(0, 5)]

    /** Class ATK / DEF / HP %. */
    fun stat(d: HeroDef, h: OwnedHero): Double = if (!h.summoned) 0.0 else
        d.rarity.maxStat * base(d, h) * (0.5 + 0.05 * h.skills.getOrElse(1) { 0 })
    /** One passive value now (cf_hero_stats: "all" scales with level and stars only). */
    fun passive(d: HeroDef, h: OwnedHero, key: String): Double {
        val max = d.passive[key] ?: return 0.0
        if (!h.summoned) return 0.0
        return max * base(d, h) * (if (key == "all") 1.0 else 0.5 + 0.05 * h.skills.getOrElse(1) { 0 })
    }
    fun gather(d: HeroDef, h: OwnedHero): Double = d.passive.keys.filter { it.startsWith("gather_") }.sumOf { passive(d, h, it) }
    fun allTroops(d: HeroDef, h: OwnedHero): Double = passive(d, h, "all")

    private val LABELS = mapOf("atk" to "ATK", "def" to "DEF", "hp" to "HP")
    private val CLASSES = mapOf("infantry" to "Inf", "cavalry" to "Cav", "archers" to "Rng", "mages" to "Mage", "siege" to "Siege")
    fun passiveLabel(key: String): String {
        val (a, b) = key.substringBefore('_') to key.substringAfter('_', "")
        return when {
            a in LABELS && b in CLASSES -> "${CLASSES[b]} ${LABELS[a]}"
            a == "gather" -> "${b.replaceFirstChar { it.uppercase() }.replace("Timber", "Wood")} gathering"
            else -> when (key) {
                "all" -> "All troops"; "march_speed" -> "March speed"; "load" -> "Troop load"; "trap_hp" -> "Trap HP"; "trap_atk" -> "Trap ATK"
                "monster" -> "Monster damage"; "vs_infantry" -> "Damage vs Infantry"; "flank" -> "Flank damage"
                "pierce_mages" -> "Spell penetration"; "lethality" -> "Lethality"; else -> key
            }
        }
    }
    /** "+16% Inf DEF, +16% Inf HP" at the hero's current strength. */
    fun passiveText(d: HeroDef, h: OwnedHero): String =
        d.passive.keys.joinToString(", ") { "+${"%.1f".format(passive(d, h, it))}% ${passiveLabel(it)}" }
    fun marchCap(d: HeroDef, h: OwnedHero): Long = Math.round(d.rarity.maxMarch * h.skills.getOrElse(2) { 0 } / 10.0)
    /** Active skill damage factor % (Lv 1 -> 10), 0 when locked. */
    fun skillFactor(d: HeroDef, h: OwnedHero): Double {
        val s1 = h.skills.getOrElse(0) { 0 }
        return if (s1 < 1) 0.0 else d.rarity.skillLo + (d.rarity.skillHi - d.rarity.skillLo) * (s1 - 1) / 9.0
    }
    fun power(d: HeroDef, h: OwnedHero): Long {
        if (!h.summoned) return 0L
        val lf = minOf(h.level, d.rarity.maxLevel).toDouble() / d.rarity.maxLevel
        val maxSk = if (d.rarity == HeroRarity.RARE) 30 else 40
        val sk = h.skills.take(d.rarity.skillCount).sum()
        return Math.round(d.rarity.maxPower * (0.4 * lf + 0.3 * h.stars / 5.0 + 0.3 * sk / maxSk))
    }
    private fun base(d: HeroDef, h: OwnedHero) = minOf(h.level, d.rarity.maxLevel).toDouble() / d.rarity.maxLevel * starFactor(h.stars)
}
