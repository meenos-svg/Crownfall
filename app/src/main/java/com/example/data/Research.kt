package com.example.data

/** Research tiers, unlocked by the Research Academy's level. */
enum class ResearchTier(val label: String, val reqAcademy: Long, val costMult: Double) {
    BASIC("Basic Research", 1L, 1.0),
    ADVANCED("Advanced Research", 5L, 3.0),
    SUPERIOR("Superior Research", 10L, 6.0)
}

/** The four research books in the Academy. */
enum class ResearchBranch(val title: String, val icon: String, val tint: Long) {
    RESOURCES("Resources", "🌾", 0xFF2E8B3A),
    DEVELOPMENT("Development", "🔨", 0xFFC98A2B),
    MILITARY("Military", "⚔", 0xFFB03A30),
    DEFENSE("Defense", "🛡", 0xFF2E66A8)
}

/** Every research. Mirrors cf_research_def / cf_research_parent (supabase parts 22 and 43).
 *  [col] 0..2 and [row] place it in its branch's tree; [parent] must reach Lv 3 before it opens. */
enum class ResearchType(
    val tier: ResearchTier,
    val title: String,
    val effect: String,
    val perLevel: Long,
    val icon: String,
    val branch: ResearchBranch,
    val parentKey: String?,
    val col: Int,
    val row: Int
) {

    FOOD_YIELD(ResearchTier.BASIC, "Crop Rotation", "Food production", 5, "🌾", ResearchBranch.RESOURCES, null, 1, 0),
    TIMBER_YIELD(ResearchTier.BASIC, "Saw Blades", "Timber production", 5, "🪓", ResearchBranch.RESOURCES, "FOOD_YIELD", 0, 1),
    STONE_YIELD(ResearchTier.BASIC, "Stonecutting", "Stone production", 5, "⛏", ResearchBranch.RESOURCES, "FOOD_YIELD", 2, 1),
    GOLD_YIELD(ResearchTier.BASIC, "Coinage", "Gold production", 5, "🪙", ResearchBranch.RESOURCES, "STONE_YIELD", 1, 2),
    MASONRY(ResearchTier.BASIC, "Masonry", "Building upgrade speed", 3, "🧱", ResearchBranch.DEVELOPMENT, null, 1, 0),
    DRILL_DOCTRINE(ResearchTier.ADVANCED, "Drill Doctrine", "Troop training speed", 3, "🎖", ResearchBranch.DEVELOPMENT, "MASONRY", 0, 1),
    HERBOLOGY(ResearchTier.BASIC, "Herbology", "Cheaper healing", 3, "🌿", ResearchBranch.DEVELOPMENT, "MASONRY", 2, 1),
    CARTOGRAPHY(ResearchTier.ADVANCED, "Cartography", "March speed", 4, "🧭", ResearchBranch.DEVELOPMENT, "DRILL_DOCTRINE", 0, 2),
    FIELD_MEDICINE(ResearchTier.ADVANCED, "Field Medicine", "Hospital beds", 5, "⛺", ResearchBranch.DEVELOPMENT, "HERBOLOGY", 2, 2),
    WEAPON_FORGING(ResearchTier.ADVANCED, "Weapon Forging", "Attack strength", 3, "⚔", ResearchBranch.MILITARY, null, 1, 0),
    SIEGECRAFT(ResearchTier.SUPERIOR, "Siegecraft", "Attack vs strongholds, landmarks & camps", 5, "🏰", ResearchBranch.MILITARY, "WEAPON_FORGING", 1, 1),
    DRAGONLORE(ResearchTier.SUPERIOR, "Dragonlore", "Damage to the Red Dragon", 6, "🐉", ResearchBranch.MILITARY, "SIEGECRAFT", 1, 2),
    FORTIFICATION(ResearchTier.BASIC, "Fortification", "Castle wall strength", 10, "🧱", ResearchBranch.DEFENSE, null, 1, 0),
    TRAPCRAFT(ResearchTier.ADVANCED, "Trapcraft", "Trap strength", 5, "🪤", ResearchBranch.DEFENSE, "FORTIFICATION", 0, 1),
    IRON_DISCIPLINE(ResearchTier.ADVANCED, "Iron Discipline", "Defence of troops at home", 3, "🛡", ResearchBranch.DEFENSE, "FORTIFICATION", 2, 1);

    val parent: ResearchType? get() = parentKey?.let { k -> entries.firstOrNull { it.name == k } }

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
            lv == 0L && type.parent != null && level(empire, type.parent!!) < 3 -> "Research ${type.parent!!.title} to Lv 3 first"
            lv >= ResearchType.MAX_LEVEL -> "Fully researched"
            lv >= empire.academyLevel -> "Upgrade the Academy to Lv ${lv + 1}"
            empire.activeResearchKey.isNotBlank() -> "Your scholars are busy"
            !cost(type, lv + 1).canAfford(empire) -> "Not enough resources"
            else -> null
        }
    }

    /** True when this research can't be started at all yet (Academy too low or its branch not opened). */
    fun locked(empire: PlayerEmpire, type: ResearchType): Boolean =
        empire.academyLevel < type.tier.reqAcademy ||
            (level(empire, type) == 0L && type.parent != null && level(empire, type.parent!!) < 3)

    /** How complete a branch is, 0..100. */
    fun branchPercent(empire: PlayerEmpire, b: ResearchBranch): Int {
        val list = ResearchType.entries.filter { it.branch == b }
        return (list.sumOf { level(empire, it) } * 100 / (list.size * ResearchType.MAX_LEVEL)).toInt()
    }

    /** How complete a tier is, 0..100. */
    fun tierPercent(empire: PlayerEmpire, tier: ResearchTier): Int {
        val list = ResearchType.entries.filter { it.tier == tier }
        val done = list.sumOf { level(empire, it) }
        return (done * 100 / (list.size * ResearchType.MAX_LEVEL)).toInt()
    }
}
