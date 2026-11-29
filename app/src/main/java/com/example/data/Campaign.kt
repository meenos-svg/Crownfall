package com.example.data

/** Campaign stages (Iron Crown's expeditions). Mirrors supabase/29_campaign.sql. */
object Campaign {
    const val STAGES = 30

    private val NAMES = listOf(
        "Ashen Outpost", "Cinder Ford", "Smoke Ridge", "Charred Mill", "Warlord of the Ash",
        "Ember Road", "Blackglass Pass", "Scorch Gate", "Molten Bridge", "The Ember Tyrant",
        "Duskwatch Ruins", "Howling Barrow", "Iron Maw", "Bleak Citadel", "Lich of the Barrow",
        "Sunken Bastion", "Tidegrave Docks", "Brine Keep", "Drowned Spire", "The Abyssal Admiral",
        "Thornwall", "Briar Fort", "Witchwood", "Gallows Hill", "The Thorn Queen",
        "Obsidian Steps", "Shadow Gate", "Throne Approach", "Hall of Ash", "The Obsidian King"
    )
    private val CHAPTERS = listOf("The Ashen Marches", "The Ember Wastes", "The Barrowlands",
        "The Drowned Coast", "The Thornwood", "The Obsidian Throne")

    fun name(stage: Int) = NAMES[(stage - 1).coerceIn(0, STAGES - 1)]
    fun chapter(stage: Int) = CHAPTERS[((stage - 1) / 5).coerceIn(0, CHAPTERS.size - 1)]
    fun isBoss(stage: Int) = stage % 5 == 0

    /** Same as cf_campaign_power: round(1500 x 1.22^(stage-1), x1.3 for bosses). */
    fun enemyPower(stage: Int): Long =
        Math.round(1500.0 * Math.pow(1.22, (stage - 1).toDouble()) * if (isBoss(stage)) 1.3 else 1.0)

    /** What the enemy fields, and what beats it. */
    fun enemyHost(stage: Int): Pair<String, String> = when {
        isBoss(stage) -> "A mixed host of every troop" to "a balanced army"
        stage % 3 == 1 -> "Infantry and pikemen" to "archers and mages"
        stage % 3 == 2 -> "Cavalry with mages" to "pikemen and infantry"
        else -> "Archers and siege" to "cavalry"
    }

    fun reward(stage: Int): DailyReward {
        val b = if (isBoss(stage)) 2 else 1
        return DailyReward(
            food = 600L * stage * b, timber = 600L * stage * b, stone = 400L * stage * b, gold = 300L * stage * b,
            hourglasses = if (isBoss(stage)) 2L + stage / 10 else 0L, honor = 20L + 5 * stage
        )
    }

    /** Your army's strength before army mix: home troops at their tiers x (research + talents + gear) attack. */
    fun yourPower(e: PlayerEmpire): Long {
        val atk = 1.0 + (Research.bonusPct(e, ResearchType.WEAPON_FORGING) + Gear.attackPct(e)) / 100.0
        return Math.round(e.garrisonPower() * atk)
    }
}
