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

data class HeroDef(val key: String, val name: String, val rarity: HeroRarity, val heroClass: String, val title: String, val skills: List<String>) {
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
    val owned: Map<String, OwnedHero> = emptyMap()
) {
    fun of(key: String): OwnedHero = owned[key] ?: OwnedHero(key)

    companion object {
        private fun JsonObject.num(k: String) = (this[k] as? JsonPrimitive)?.content?.toDoubleOrNull()?.toLong() ?: 0L
        fun parse(o: JsonObject): HeroState = HeroState(
            medals = o.num("medals"), tomes = o.num("tomes"), slots = o.num("slots").toInt().coerceAtLeast(1), lordLevel = o.num("lord_level").toInt(),
            march = (o["march"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.content },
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
    val ROSTER: List<HeroDef> = listOf(
        HeroDef("BRAMBLE", "Bramble the Forager", HeroRarity.of(1), "universal", "Quartermaster of the Wilds", listOf("Forager's Ambush", "Bountiful Hands", "Pack Mules")),
        HeroDef("OSRIC", "Captain Osric", HeroRarity.of(1), "garrison", "Warden of the Gate", listOf("Shield Bash", "Hold the Line", "Gatehouse Watch")),
        HeroDef("HALDOR", "Haldor Ironwall", HeroRarity.of(2), "infantry", "Shieldbearer of the North", listOf("Iron Advance", "Phalanx Drill", "Bulwark March", "Unbreakable")),
        HeroDef("SELA", "Sela Stormrider", HeroRarity.of(2), "cavalry", "Wind of the Steppe", listOf("Thunder Charge", "Horsemaster", "Swift Columns", "Storm Breaker")),
        HeroDef("WREN", "Wren Ashbow", HeroRarity.of(2), "archers", "Sharpshooter of Ashwood", listOf("Volley of Ash", "Eagle Eye", "Quiver Train", "Hundred Arrows")),
        HeroDef("ILVARA", "Ilvara Emberveil", HeroRarity.of(2), "mages", "Ember Adept", listOf("Ember Nova", "Kindled Focus", "Leyline Walk", "Pyre Heart")),
        HeroDef("BROKK", "Brokk Gearwright", HeroRarity.of(2), "siege", "Master of Engines", listOf("Boulder Barrage", "Reinforced Frames", "Engine Corps", "Wallsplitter")),
        HeroDef("MARA", "Mara the Huntress", HeroRarity.of(2), "universal", "Monster Hunter", listOf("Hunter's Mark", "Trailcraft", "Hunting Party", "Apex Predator")),
        HeroDef("ALDRIC", "King Aldric the Unbroken", HeroRarity.of(3), "infantry", "Lion of the Old Crown", listOf("Royal Onslaught", "Lionheart", "Banner of Kings", "Unbroken Crown")),
        HeroDef("VARKA", "Varka Dreadlance", HeroRarity.of(3), "cavalry", "Terror of the Plains", listOf("Dread Lance", "Iron Stirrups", "Endless Riders", "Trample the Fallen")),
        HeroDef("ELOWEN", "Elowen Starshot", HeroRarity.of(3), "archers", "Moonlit Marksman", listOf("Starfall Volley", "Silver Fletching", "Moonlit March", "Comet Arrow")),
        HeroDef("MORVANE", "Morvane the Pyre-Sage", HeroRarity.of(3), "mages", "Keeper of the Pyre", listOf("Pyre Storm", "Ashen Wisdom", "Cinder Procession", "Cataclysm")),
        HeroDef("RURIK", "Thane Rurik Wallbreaker", HeroRarity.of(3), "siege", "Breaker of Gates", listOf("Ram's Fury", "Siegewright", "Iron Caravan", "Fall of Walls")),
        HeroDef("SERAPHINE", "Seraphine, the Crimson Crown", HeroRarity.of(4), "universal", "Sovereign of the Realm", listOf("Crimson Decree", "Royal Command", "Grand Host", "Sovereign Aura")),
        HeroDef("VORTHAK", "Vorthak the Abyss King", HeroRarity.of(4), "mages", "Lord of the Abyss", listOf("Abyssal Rift", "Void Mantle", "Legion of Shadow", "Abyss Unbound"))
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
    fun gather(d: HeroDef, h: OwnedHero): Double = if (!h.summoned || d.rarity != HeroRarity.RARE) 0.0 else
        18.0 * base(d, h) * (0.5 + 0.05 * h.skills.getOrElse(1) { 0 })
    fun allTroops(d: HeroDef, h: OwnedHero): Double = if (h.summoned && d.rarity == HeroRarity.SOVEREIGN) 5.0 * base(d, h) else 0.0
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
