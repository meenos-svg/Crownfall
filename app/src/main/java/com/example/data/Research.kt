package com.example.data

/** Research tiers, unlocked by the Research Academy's level. */
enum class ResearchTier(val label: String, val reqAcademy: Long, val costMult: Double) {
    BASIC("Basic Research", 1L, 1.0),
    ADVANCED("Advanced Research", 5L, 3.0),
    SUPERIOR("Superior Research", 10L, 6.0)
}

/** Every research. Mirrors cf_research_def in supabase/22_research.sql. */
enum class ResearchType(
    val tier: ResearchTier,
    val title: String,
    val effect: String,
    val perLevel: Long,
    val icon: String
) {
    FOOD_YIELD(ResearchTier.BASIC, "Crop Rotation", "Food production", 5, "🌾"),
    TIMBER_YIELD(ResearchTier.BASIC, "Saw Blades", "Timber production", 5, "🪓"),
    STONE_YIELD(ResearchTier.BASIC, "Stonecutting", "Stone production", 5, "⛏"),
    GOLD_YIELD(ResearchTier.BASIC, "Coinage", "Gold production", 5, "🪙"),
    MASONRY(ResearchTier.BASIC, "Masonry", "Building upgrade speed", 3, "🧱"),
    DRILL_DOCTRINE(ResearchTier.ADVANCED, "Drill Doctrine", "Troop training speed", 3, "🎖"),
    CARTOGRAPHY(ResearchTier.ADVANCED, "Cartography", "March speed", 4, "🧭"),
    WEAPON_FORGING(ResearchTier.ADVANCED, "Weapon Forging", "Attack strength", 3, "⚔"),
    SIEGECRAFT(ResearchTier.SUPERIOR, "Siegecraft", "Attack vs strongholds, landmarks & camps", 5, "🏰"),
    DRAGONLORE(ResearchTier.SUPERIOR, "Dragonlore", "Damage to the Red Dragon", 6, "🐉");

    companion object {
        const val MAX_LEVEL = 10L
        fun fromRaw(raw: String?): ResearchType? = entries.firstOrNull { it.name == raw }
    }
}

object Research {
    fun level(empire: PlayerEmpire, type: ResearchType): Long = empire.research[type.name] ?: 0L

    /** Bonus in percent the lord has from this research. */
    /** Research bonus plus matching lord talents, the same total the server uses (cf_research_bonus). */
    fun bonusPct(empire: PlayerEmpire?, type: ResearchType): Long =
        (empire?.let { level(it, type) } ?: 0L) * type.perLevel + Lord.researchExtra(empire, type)

    /** Cost to reach [level]. Same as cf_research_cost. */
    fun cost(type: ResearchType, level: Long): ResourceCost {
        val m = type.tier.costMult * (1.0 + (level - 1) * 0.6)
        return ResourceCost(
            food = Math.round(300 * m), timber = Math.round(300 * m),
            stone = Math.round(200 * m), gold = Math.round(150 * m)
        )
    }

    fun durationMs(type: ResearchType, level: Long): Long {
        val tierN = type.tier.ordinal + 1
        return (Math.round(20.0 * tierN * (1 + (level - 1) * 0.5)).coerceAtMost(300L)) * 1000L
    }

    /** Why this research can't be started now, or null if it can. */
    fun blocker(empire: PlayerEmpire, type: ResearchType): String? {
        val lv = level(empire, type)
        return when {
            empire.academyLevel < type.tier.reqAcademy -> "Needs Research Academy Lv ${type.tier.reqAcademy}"
            lv >= ResearchType.MAX_LEVEL -> "Fully researched"
            lv >= empire.academyLevel -> "Upgrade the Academy to Lv ${lv + 1}"
            empire.activeResearchKey.isNotBlank() -> "Your scholars are busy"
            !cost(type, lv + 1).canAfford(empire) -> "Not enough resources"
            else -> null
        }
    }

    /** How complete a tier is, 0..100. */
    fun tierPercent(empire: PlayerEmpire, tier: ResearchTier): Int {
        val list = ResearchType.entries.filter { it.tier == tier }
        val done = list.sumOf { level(empire, it) }
        return (done * 100 / (list.size * ResearchType.MAX_LEVEL)).toInt()
    }
}
