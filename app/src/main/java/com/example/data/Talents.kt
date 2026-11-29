package com.example.data

import java.math.BigDecimal
import java.math.RoundingMode

enum class TalentBranch(val title: String) { WAR("War"), ECONOMY("Economy") }

/** Lord talents (from Iron Crown). Mirrors supabase/28_lord_talents.sql. */
enum class LordTalent(val branch: TalentBranch, val title: String, val icon: String, val perRank: Long, val effect: String) {
    WARLORD(TalentBranch.WAR, "Warlord's Aura", "⚔", 2, "attack for every army you send"),
    SIEGE_MASTER(TalentBranch.WAR, "Siege Master", "🏰", 3, "attack vs strongholds, landmarks and camps"),
    SHIELDWALL(TalentBranch.WAR, "Iron Shieldwall", "🛡", 2, "defence for your castle's troops"),
    SURGEONS(TalentBranch.WAR, "Field Surgeons", "⚕", 5, "Field Hospital beds"),
    MASONS(TalentBranch.ECONOMY, "Master Masons", "🔨", 3, "construction speed"),
    DRILLMASTERS(TalentBranch.ECONOMY, "Drillmasters", "📯", 3, "troop training speed"),
    LOGISTICS(TalentBranch.ECONOMY, "Caravan Logistics", "🐎", 3, "march speed"),
    STEWARDS(TalentBranch.ECONOMY, "Royal Stewards", "🌾", 2, "food, timber, stone and gold production");

    companion object { const val MAX_RANK = 10L }
}

object Lord {
    const val MAX_LEVEL = 40
    const val RESET_GOLD = 1000L

    /** Honor needed for a level: 400 x (1.25^(level-1) - 1), rounded half up (same as the server's numeric math). */
    fun honorForLevel(level: Int): Long =
        BigDecimal("1.25").pow((level - 1).coerceAtLeast(0)).subtract(BigDecimal.ONE)
            .multiply(BigDecimal(400)).setScale(0, RoundingMode.HALF_UP).toLong()

    fun level(honor: Long): Int = (1..MAX_LEVEL).last { honor >= honorForLevel(it) }

    fun pointsEarned(e: PlayerEmpire): Long = level(e.honor) * 2L
    fun pointsSpent(e: PlayerEmpire): Long = e.talents.values.sumOf { it.coerceIn(0L, LordTalent.MAX_RANK) }
    fun pointsFree(e: PlayerEmpire): Long = (pointsEarned(e) - pointsSpent(e)).coerceAtLeast(0L)

    fun rank(e: PlayerEmpire, t: LordTalent): Long = (e.talents[t.name] ?: 0L).coerceIn(0L, LordTalent.MAX_RANK)
    fun pct(e: PlayerEmpire?, t: LordTalent): Long = if (e == null) 0L else rank(e, t) * t.perRank

    /** Talent bonus that stacks onto a research bonus (see cf_research_bonus). */
    fun researchExtra(e: PlayerEmpire?, r: ResearchType): Long = when (r) {
        ResearchType.MASONRY -> pct(e, LordTalent.MASONS)
        ResearchType.DRILL_DOCTRINE -> pct(e, LordTalent.DRILLMASTERS)
        ResearchType.CARTOGRAPHY -> pct(e, LordTalent.LOGISTICS)
        ResearchType.WEAPON_FORGING -> pct(e, LordTalent.WARLORD)
        ResearchType.SIEGECRAFT -> pct(e, LordTalent.SIEGE_MASTER)
        ResearchType.FOOD_YIELD, ResearchType.TIMBER_YIELD, ResearchType.STONE_YIELD, ResearchType.GOLD_YIELD -> pct(e, LordTalent.STEWARDS)
        else -> 0L
    }
}
