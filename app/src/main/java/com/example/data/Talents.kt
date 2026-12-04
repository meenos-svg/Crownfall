package com.example.data

/**
 * Lord levels and talent points. The talents themselves are three trees since part 133 (TalentTree);
 * each rank costs 1 point; 215 points at Lord Lv 50.
 */
object Lord {
    const val MAX_LEVEL = 50
    const val RESET_GEMS = 1000L   // a Talent Reset Tome (part 61)

    /** XP (honor) to reach each level, Lv 1..50 (cf_lord_level_honor): 6,250,000 at 50. */
    private val XP = longArrayOf(0L, 500L, 1500L, 3000L, 5000L, 7500L, 10500L, 14000L, 18000L, 22500L, 28500L, 36500L, 46500L, 58500L, 72500L, 88500L, 106500L, 126500L, 148500L, 172500L, 202500L, 239722L, 284166L, 335833L, 394722L, 460833L, 534166L, 614722L, 702500L, 797500L, 912500L, 1043180L, 1191126L, 1356991L, 1541213L, 1744126L, 1965998L, 2207057L, 2467500L, 2747500L, 3057500L, 3368862L, 3684383L, 4006899L, 4339271L, 4684374L, 5045097L, 5424337L, 5825000L, 6250000L)
    /** Talent points earned by each level (cf_talent_points): 215 at 50. */
    private val POINTS = longArrayOf(0L, 3L, 6L, 9L, 12L, 15L, 18L, 21L, 24L, 27L, 31L, 35L, 39L, 43L, 47L, 51L, 55L, 59L, 63L, 67L, 71L, 75L, 79L, 83L, 87L, 91L, 95L, 99L, 103L, 107L, 112L, 117L, 122L, 127L, 132L, 137L, 142L, 147L, 152L, 157L, 162L, 167L, 172L, 177L, 182L, 187L, 192L, 197L, 202L, 215L)
    /** Lord level each gear grade needs: Common 1, Rare 10, Epic 20, Legendary 32, Sovereign 42. */
    val GRADE_LEVEL = intArrayOf(1, 10, 20, 32, 42)

    fun honorForLevel(level: Int): Long = XP[level.coerceIn(1, MAX_LEVEL) - 1]
    fun level(honor: Long): Int = (1..MAX_LEVEL).last { honor >= honorForLevel(it) }
    fun pointsForLevel(level: Int): Long = POINTS[level.coerceIn(1, MAX_LEVEL) - 1]

    fun pointsEarned(e: PlayerEmpire): Long = pointsForLevel(level(e.honor))
    fun pointsSpent(e: PlayerEmpire): Long = TalentTree.spent(e)
    fun pointsFree(e: PlayerEmpire): Long = (pointsEarned(e) - pointsSpent(e)).coerceAtLeast(0L)

    /** An old talent hook (WARLORD, MASONS, ...), fed by the trees. Same as cf_talent_pct. */
    fun pct(e: PlayerEmpire?, key: String): Double = TalentTree.legacy(e, key)

    /** Daily quest XP by level bracket (cf_quest_xp). */
    fun questXp(level: Int): Long = when { level <= 10 -> 500L; level <= 20 -> 1500L; level <= 30 -> 4000L; level <= 40 -> 8000L; else -> 12000L }

    /** Talent bonus that stacks onto a research bonus (see cf_research_bonus). */
    fun researchExtra(e: PlayerEmpire?, r: ResearchType): Double = when (r) {
        ResearchType.MASONRY -> pct(e, "MASONS")
        ResearchType.DRILL_DOCTRINE -> pct(e, "DRILLMASTERS")
        ResearchType.WEAPON_FORGING -> pct(e, "WARLORD")
        ResearchType.FOOD_YIELD -> TalentTree.stat(e, "yield_food")
        ResearchType.TIMBER_YIELD -> TalentTree.stat(e, "yield_timber")
        ResearchType.STONE_YIELD -> TalentTree.stat(e, "yield_stone")
        ResearchType.GOLD_YIELD -> TalentTree.stat(e, "yield_gold")
        else -> 0.0
    }
}
