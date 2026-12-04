package com.example.data

/**
 * Everything that adds up a lord's stats in one place (part 55): Base + Academy research + Lord equipment +
 * Lord talents + march heroes (none yet) + building passives. Mirrors cf_stat_snapshot; the server's copy is
 * what battles, training, research and marches use (VIP, titles and alliance tech are added there too).
 */
data class PlayerStatSnapshot(
    val atk: Map<TroopType, Double>, val def: Map<TroopType, Double>, val hp: Map<TroopType, Double>,
    val buildSpeed: Double, val researchSpeed: Double, val trainSpeed: Double, val marchSpeed: Double,
    val marchCap: Long, val rallyCap: Long, val gather: Map<String, Double>, val lethality: Double,
    val trapAtk: Double, val heroes: Double, val sources: Map<String, Double>
) {
    /** Label / value rows for the stat sheet. */
    fun lines(): List<Pair<String, String>> {
        fun pct(v: Double) = "+" + "%.1f".format(v).removeSuffix(".0") + "%"
        val classes = listOf(TroopType.INFANTRY, TroopType.CAVALRY, TroopType.ARCHERS, TroopType.MAGES, TroopType.SIEGE)
        return classes.map { "${it.displayName} ATK / DEF / HP" to "${pct(atk[it] ?: 0.0)} / ${pct(def[it] ?: 0.0)} / ${pct(hp[it] ?: 0.0)}" } + listOf(
            "Construction speed" to pct(buildSpeed), "Research speed" to pct(researchSpeed), "Training speed" to pct(trainSpeed),
            "March speed" to pct(marchSpeed), "March capacity" to "%,d".format(marchCap), "Rally capacity" to "%,d".format(rallyCap),
            "Gathering (food / stone / gold)" to "${pct(gather["food"] ?: 0.0)} / ${pct(gather["stone"] ?: 0.0)} / ${pct(gather["gold"] ?: 0.0)}",
            "Lethality" to pct(lethality), "Trap ATK from gear" to pct(trapAtk)
        )
    }
}

object StatSnapshot {
    fun of(e: PlayerEmpire): PlayerStatSnapshot {
        val r = e.research
        val legacyAtk = (r["WEAPON_FORGING"] ?: 0L) * 3.0
        val legacyDef = (r["IRON_DISCIPLINE"] ?: 0L) * 3.0
        val atkAll = legacyAtk + Lord.pct(e, "WARLORD") + Gear.stat(e, "atk_all") + Research.stat(r, "atk_global")
        val defAll = legacyDef + Lord.pct(e, "SHIELDWALL") + Gear.stat(e, "def_all") + Research.stat(r, "def_global")
        val hpAll = Lord.level(e.honor) + Research.stat(r, "hp_global") + Gear.stat(e, "hp_all") + Lord.pct(e, "VITALITY")
        val heroes = 0.0
        val types = TroopType.entries.filter { it != TroopType.PIKEMEN }
        fun k(t: TroopType) = t.firestoreField
        val stewards = Lord.pct(e, "STEWARDS") + Gear.stat(e, "gather_speed")
        // Lv 25 plots (part 56): Sawmill +1.5% ranged & siege DEF, Quarry +1.5% infantry HP, Gold Mine +1.5% cavalry & mage ATK
        fun cap(b: BuildingType) = 1.5 * Plots.atLeast(e, b, 25L)   // per Lv 25 plot (part 75)
        val capAtk = mapOf(TroopType.CAVALRY to cap(BuildingType.MINT), TroopType.MAGES to cap(BuildingType.MINT))
        val capDef = mapOf(TroopType.ARCHERS to cap(BuildingType.LUMBER), TroopType.SIEGE to cap(BuildingType.LUMBER))
        val capHp = mapOf(TroopType.INFANTRY to cap(BuildingType.QUARRY))
        return PlayerStatSnapshot(
            // + the talent trees' class stats (part 133), as cf_talent_battle
            atk = types.associateWith { atkAll + Research.stat(r, "atk_${k(it)}") + Gear.stat(e, "atk_${k(it)}") + (capAtk[it] ?: 0.0) + heroes + TalentTree.stat(e, "atk_${k(it)}") },
            def = types.associateWith { defAll + Research.stat(r, "def_${k(it)}") + Gear.stat(e, "def_${k(it)}") + (capDef[it] ?: 0.0) + heroes + TalentTree.stat(e, "def_${k(it)}") },
            hp = types.associateWith { hpAll + Research.stat(r, "hp_${k(it)}") + (capHp[it] ?: 0.0) + heroes + TalentTree.stat(e, "hp_${k(it)}") },
            buildSpeed = Research.bonusPct(e, ResearchType.MASONRY).toDouble(),
            researchSpeed = Research.speedPct(e),
            trainSpeed = Research.bonusPct(e, ResearchType.DRILL_DOCTRINE).toDouble(),
            marchSpeed = Research.bonusPct(e, ResearchType.CARTOGRAPHY).toDouble(),
            marchCap = Research.marchCap(e), rallyCap = Research.rallyCap(e),
            gather = listOf("food", "timber", "stone", "gold").associateWith { Research.stat(r, "gather_$it") + stewards },
            lethality = Research.stat(r, "pierce") + Gear.stat(e, "lethality"),
            trapAtk = Gear.stat(e, "trap_atk") + TalentTree.stat(e, "trap_atk"), heroes = heroes,
            sources = mapOf(
                "research" to Research.stat(r, "atk_global"), "equipment" to Gear.stat(e, "atk_all"),
                "talents" to Lord.pct(e, "WARLORD"), "heroes" to heroes, "passives" to Research.academyPassive(e, true).toDouble()
            )
        )
    }
}
