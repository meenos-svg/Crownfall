package com.example.data

/** Where a Quick Find "Go" button takes you. */
sealed class QuickAction {
    data class Building(val type: BuildingType) : QuickAction()
    data class Hall(val troop: TroopType) : QuickAction()
    object Research : QuickAction()
    object Quests : QuickAction()
    object Campaign : QuickAction()
    object Events : QuickAction()
    object Realm : QuickAction()
    object Talents : QuickAction()
    object Vip : QuickAction()
    object Tavern : QuickAction()
    // part 137: quest Go buttons
    object Alliance : QuickAction()
    object Heroes : QuickAction()
    object Arena : QuickAction()
}

/** BUSY = working on something; IDLE = free, could be put to work; READY = something to collect/do now; INFO = nothing to do. */
enum class QuickState { BUSY, IDLE, READY, INFO }

data class QuickRow(
    val key: String,
    val icon: String,
    val title: String,
    val status: String,
    val state: QuickState,
    val action: QuickAction?
)

data class QuickSection(val icon: String, val title: String, val rows: List<QuickRow>)

/**
 * The Quick Find overview: every queue and chore in one place. Built purely from the empire
 * (and your marches), so it is always in step with the rest of the app.
 */
object QuickFind {
    private val TRAINING_BUILDINGS = listOf(BuildingType.BARRACKS, BuildingType.STABLES, BuildingType.ARCHERY, BuildingType.SIEGE, BuildingType.MAGE_SPIRE)
    /** Base march slots; Signal Runners add more (Research.marchSlots). */
    const val MARCH_SLOTS = 1

    private fun left(ms: Long) = formatCountdown(ms.coerceAtLeast(0L))

    /** The cheapest building you could upgrade right now, or null. */
    fun bestUpgrade(e: PlayerEmpire): BuildingType? =
        BuildingType.entries.filter { GameCatalog.canUpgradeBuilding(e, it) }
            .minByOrNull { val c = GameCatalog.upgradeCost(it, e.buildingLevel(it)); c.food + c.timber + c.stone + c.gold }

    fun construction(e: PlayerEmpire, now: Long): QuickRow {
        val busy = e.activeBuildKey.isNotBlank() && e.activeBuildEndsAtMs > now
        val b = BuildingType.fromRaw(e.activeBuildKey)
        return if (busy && b != null) {
            QuickRow("build", "🔨", "Construction Queue", "${b.displayName} → Lv ${e.buildingLevel(b) + 1} • ${left(e.activeBuildEndsAtMs - now)}",
                QuickState.BUSY, QuickAction.Building(b))
        } else {
            val best = bestUpgrade(e)
            QuickRow("build", "🔨", "Construction Queue",
                if (best != null) "Idle • ${best.displayName} can be upgraded" else "Idle • save up for the next upgrade",
                QuickState.IDLE, QuickAction.Building(best ?: BuildingType.KEEP))
        }
    }

    fun training(e: PlayerEmpire, now: Long): List<QuickRow> {
        return TRAINING_BUILDINGS.mapNotNull { b ->
            val q = e.trainingIn(b, now)   // part 130: each building trains on its own
            val troops = GameCatalog.troopTypesFor(b)
            if (troops.isEmpty()) return@mapNotNull null
            val unlocked = troops.filter { it.isUnlocked(e) }
            val name = b.displayName
            when {
                q != null -> QuickRow("train_${b.name}", troopIcon(q.troop), name,
                    "Training ${q.qty} ${q.troop.displayName} • ${left(q.endsAtMs - now)}", QuickState.BUSY, QuickAction.Hall(q.troop))
                unlocked.isEmpty() -> QuickRow("train_${b.name}", troopIcon(troops.first()), name, troops.first().unlockText, QuickState.INFO, QuickAction.Hall(troops.first()))
                else -> QuickRow("train_${b.name}", troopIcon(unlocked.first()), name, "Idle • ready to train", QuickState.IDLE, QuickAction.Hall(unlocked.first()))
            }
        }
    }

    fun research(e: PlayerEmpire, now: Long): QuickRow {
        val r = ResearchType.fromRaw(e.activeResearchKey)?.takeIf { e.activeResearchEndsAtMs > now }
        return when {
            e.academyLevel < 1 -> QuickRow("research", "📚", "Research Queue", "Build the Academy to research", QuickState.INFO, QuickAction.Building(BuildingType.ACADEMY))
            r != null -> QuickRow("research", "📚", "Research Queue", "${r.title} • ${left(e.activeResearchEndsAtMs - now)}", QuickState.BUSY, QuickAction.Research)
            else -> QuickRow("research", "📚", "Research Queue", "Idle • start a study", QuickState.IDLE, QuickAction.Research)
        }
    }

    fun sections(e: PlayerEmpire, now: Long, myMarches: List<WorldMarch>): Pair<List<QuickSection>, List<QuickSection>> {
        val wounded = Fortifications.woundedTotal(e)
        val traps = Fortifications.trapsTotal(e)
        val trapCap = Fortifications.trapCapacity(e)
        val forgeable = Gear.bestForgeable(e).takeIf { it > 0 }?.let { GearRarity.of(it) }
        val questsReady = Daily.badge(e, now)
        val vipOn = Vip.active(e, now)

        val daily = listOf(
            QuickSection("🏰", "Construction", listOf(construction(e, now))),
            QuickSection("⚔", "Troop Training", training(e, now)),
            QuickSection("🏛", "Academy", listOf(research(e, now))),
            QuickSection("🛡", "Defences", listOf(
                QuickRow("traps", "🪤", "Wall Traps", "$traps / $trapCap traps" + if (traps < trapCap) " • room for more" else " • full",
                    if (traps < trapCap) QuickState.IDLE else QuickState.INFO, QuickAction.Building(BuildingType.WALL)),
                QuickRow("forge", "⚒", "Forge", forgeable?.let { "${it.title} gear can be forged" } ?: "Nothing to forge right now",
                    if (forgeable != null) QuickState.READY else QuickState.INFO, QuickAction.Building(BuildingType.FORGE))
            )),
            QuickSection("📜", "Others", listOf(
                QuickRow("quests", "📜", "Daily Quests", if (questsReady > 0) "$questsReady reward(s) ready" else "Keep going for today's chest",
                    if (questsReady > 0) QuickState.READY else QuickState.INFO, QuickAction.Quests),
                QuickRow("campaign", "🗺", "Campaign", "Stage ${e.campaignStage + 1}", QuickState.INFO, QuickAction.Campaign),
                QuickRow("events", "🏆", "Weekly Event", "See standings and prizes", QuickState.INFO, QuickAction.Events),
                QuickRow("tavern", "🍺", "Tavern", "Summon heroes • free pulls every day", QuickState.INFO, QuickAction.Tavern),
                QuickRow("vip", "♛", "VIP ${Vip.level(e.vipPoints)}", if (Vip.chestReady(e)) "Daily VIP chest ready" else if (vipOn) "Always on • ${Vip.toNext(e.vipPoints)} pts to next" else "200 points for VIP 1",
                    if (Vip.chestReady(e)) QuickState.READY else QuickState.INFO, QuickAction.Vip)
            ))
        )

        val marching = myMarches.filter { it.status == "MARCHING" }.sortedBy { it.arrivesAtEpochMs }
        val marchRows = (0 until Research.marchSlots(e)).map { i ->
            val m = marching.getOrNull(i)
            if (m != null) QuickRow("march_$i", "🐎", "March ${i + 1}", "${m.marchType.lowercase().replaceFirstChar { it.uppercase() }} → ${m.targetName} • ${left(m.arrivesAtEpochMs - now)}",
                QuickState.BUSY, QuickAction.Realm)
            else QuickRow("march_$i", "🐎", "March ${i + 1}", "Free • send an army", QuickState.IDLE, QuickAction.Realm)
        }
        val promos = TroopType.entries.filter { it.isUnlocked(e) && TroopTiers.promoteBlocker(e, it) == null }
        val free = Lord.pointsFree(e)
        val military = listOf(
            QuickSection("⚔", "General", listOf(
                when {
                    Fortifications.isHealing(e, now) -> QuickRow("heal", "⛺", "Heal",
                        "Healing ${Fortifications.healingTotal(e)} • ${left(e.healEndsAtMs - now)}", QuickState.BUSY, QuickAction.Building(BuildingType.HOSPITAL))
                    wounded > 0 -> QuickRow("heal", "⛺", "Heal", "$wounded wounded in the hospital", QuickState.READY, QuickAction.Building(BuildingType.HOSPITAL))
                    else -> QuickRow("heal", "⛺", "Heal", "No wounded", QuickState.INFO, QuickAction.Building(BuildingType.HOSPITAL))
                },
                QuickRow("walls", "🧱", "Man the Walls", "Castle Wall Lv ${e.wallLevel}", QuickState.INFO, QuickAction.Building(BuildingType.WALL))
            )),
            QuickSection("🎺", "Dispatches", marchRows),
            QuickSection("⭐", "Promotions", if (promos.isEmpty()) listOf(QuickRow("promo_none", "⭐", "Troop Tiers", "No promotions ready", QuickState.INFO, null))
                else promos.map { t -> QuickRow("promo_${t.name}", troopIcon(t), t.displayName, "Ready for Tier ${TroopTiers.roman(TroopTiers.tier(e, t) + 1)}", QuickState.READY, QuickAction.Hall(t)) }),
            QuickSection("✦", "Skills", listOf(
                QuickRow("talents", "✦", "Lord Talents", if (free > 0) "$free point(s) to spend" else "All points spent",
                    if (free > 0) QuickState.READY else QuickState.INFO, QuickAction.Talents)
            ))
        )
        return daily to military
    }

    /** The To-do list: everything idle or ready, most useful first. */
    fun todo(e: PlayerEmpire, now: Long, myMarches: List<WorldMarch>): List<QuickRow> {
        val (daily, military) = sections(e, now, myMarches)
        val all = (daily + military).flatMap { it.rows }
        val idleTraining = all.filter { it.key.startsWith("train_") && it.state == QuickState.IDLE }
        val rest = all.filter { !it.key.startsWith("train_") && !it.key.startsWith("march_") && it.key != "traps" && it.key != "vip" }
        return (rest.filter { it.state == QuickState.READY } +
            rest.filter { it.state == QuickState.IDLE } +
            listOfNotNull(idleTraining.firstOrNull()?.copy(key = "train_any", title = "Training Queue", status = "Idle • your barracks are free")))
    }

    fun troopIcon(t: TroopType): String = when (t) {
        TroopType.INFANTRY -> "🗡"; TroopType.CAVALRY -> "🐎"; TroopType.ARCHERS -> "🏹"
        TroopType.SIEGE -> "🪨"; TroopType.PIKEMEN -> "🔱"; TroopType.MAGES -> "🔥"
    }
}
