package com.example.data

/** Wall traps T1-T4 (part 52). Mirrors cf_trap_stats. [counters] = the troops each hits extra hard. */
enum class TrapType(
    val title: String, val icon: String, val counters: String,
    val tier: Int, val atk: Long, val hp: Long, val unlockWall: Long, val unlockWorkshop: Long, val secs: Long,
    val food: Long, val timber: Long, val stone: Long, val gold: Long
) {
    SPIKE_STAKES("Spike Stakes", "🗡", "cavalry", 1, 14, 22, 1, 1, 3, 30L, 45L, 10L, 0L),
    PITCH_POTS("Pitch Pots", "🔥", "infantry", 1, 17, 20, 3, 3, 4, 25L, 50L, 15L, 0L),
    CALTROP_FIELDS("Caltrop Fields", "✴", "cavalry & ranged", 2, 32, 46, 6, 6, 7, 75L, 110L, 35L, 0L),
    BOILING_OIL_VATS("Boiling Oil Vats", "🛢", "infantry & siege", 2, 38, 42, 8, 8, 8, 70L, 120L, 45L, 0L),
    IRON_BEAR_TRAPS("Iron Bear-Traps", "🪤", "cavalry", 3, 72, 98, 13, 13, 14, 210L, 310L, 120L, 20L),
    RUNED_WARD_STONES("Runed Ward-Stones", "🔯", "mages & siege", 3, 82, 90, 15, 15, 16, 220L, 320L, 150L, 25L),
    HELLFIRE_BRAZIER("Hellfire Brazier", "☄", "infantry & siege", 4, 165, 210, 21, 21, 26, 560L, 820L, 360L, 75L),
    ARCANE_SNARE_OBELISK("Arcane Snare Obelisk", "🔮", "cavalry & mages", 4, 185, 195, 23, 23, 30, 600L, 850L, 420L, 85L);

    /** round(ATK x 0.45 + HP x 0.55) */
    val power: Long get() = PowerSpec.trap(tier)   // 2 / 4 / 8 / 16 (part 62)
    /** Older code reads a trap's defence: its attack. */
    val defense: Long get() = atk

    companion object {
        /** Names before part 52. */
        private val OLD = mapOf("SPIKES" to "SPIKE_STAKES", "OIL" to "PITCH_POTS", "CROSSBOWS" to "CALTROP_FIELDS")
        fun fromRaw(raw: String?): TrapType? = (OLD[raw] ?: raw).let { k -> entries.firstOrNull { it.name == k } }
    }
}

object Fortifications {
    /** One hospital ward: 1,500 -> 45,000 beds (part 56). */
    fun beds(hospitalLevel: Long): Long = BuildingCurves.wardCap(hospitalLevel)
    /** Beds including the Field Surgeons talent (floor, like the server). */
    fun beds(e: PlayerEmpire): Long = (beds(e.hospitalLevel) + Plots.extras(e, BuildingType.HOSPITAL).sumOf { beds(it) }) *   // every Field Hospital (part 75)
        (100L + Research.bonusPct(e, ResearchType.FIELD_MEDICINE)) / 100L +
        Research.stat(e, "beds").toLong() +   // Ward Expansion and Sanctuary Wards add flat beds (cf_player_beds)
        TalentTree.stat(e, "beds_flat").toLong()   // Expanded Infirmary (part 133)
    /** What the Storehouse hides of food & timber, with Hidden Cellars and Obsidian Vaults (cf_vault_safe). */
    fun vaultSafe(e: PlayerEmpire): Long = vaultSafe(e, ResourceType.FOOD)
    fun vaultSafe(e: PlayerEmpire, resource: ResourceType): Long =
        Math.round(BuildingCurves.vault(e.storehouseLevel, resource) * (1 + Research.stat(e, "vault") / 100.0))
    /** Trap room: the Wall's row with the trap researches (cf_player_trap_cap, part 56). */
    fun trapCapacity(e: PlayerEmpire): Long =
        Math.round(trapCapacity(e.wallLevel) * (1 + Research.stat(e, "trap_cap") / 100.0))
    /** Share of the trap price you pay: research now speeds building and cheapens repairs instead (part 53). */
    @Suppress("UNUSED_PARAMETER")
    fun trapPriceMult(e: PlayerEmpire): Double = 1.0
    /** Food & timber safe from raids at a Storehouse level (stone 40% of it, gold 10%). */
    fun storehouseSafe(level: Long): Long = BuildingCurves.vault(level, ResourceType.FOOD)

    fun trapCapacity(wallLevel: Long): Long = BuildingCurves.trapCap(wallLevel)
    fun wallFlatDefense(wallLevel: Long): Long = wallLevel * 120L
    /** Wall hit points in a battle: 2,000 -> 500,000 (cf_wall_hp, before Fortification). */
    fun wallHp(wallLevel: Long): Long = if (wallLevel < 1) 0L else BuildingCurves.wallHp(wallLevel)

    fun woundedTotal(e: PlayerEmpire): Long = e.wounded.values.sumOf { it.coerceAtLeast(0L) }
    fun trapsTotal(e: PlayerEmpire): Long = e.traps.values.sumOf { it.coerceAtLeast(0L) }
    fun traps(e: PlayerEmpire, t: TrapType): Long = (e.traps[t.name] ?: 0L).coerceAtLeast(0L)

    /** Healing everyone costs 6 Food and 3 Gold per troop (heal_wounded). */
    fun healFood(n: Long) = n * 6L
    fun healGold(n: Long) = n * 3L

    /** Percent of the healing price you pay: VIP and Herbology lower it, never below 25% (cf_heal_price_pct). */
    fun healPricePct(e: PlayerEmpire, nowMs: Long): Long =
        maxOf(100L - Vip.live(e, VipPerk.HEAL, nowMs) - Research.bonusPct(e, ResearchType.HERBOLOGY) + kotlin.math.round(TalentTree.stat(e, "heal_cost")).toLong(), 25L)
    private fun ceilDiv(a: Long, b: Long) = (a + b - 1) / b
    fun healFood(n: Long, e: PlayerEmpire, nowMs: Long) = ceilDiv(n * 6L * healPricePct(e, nowMs), 100L)
    fun healGold(n: Long, e: PlayerEmpire, nowMs: Long) = ceilDiv(n * 3L * healPricePct(e, nowMs), 100L)

    /** Seconds to heal n troops: 2 s each, -2% per hospital level (max -40%), at least 10 s (cf_heal_seconds). */
    fun healSeconds(n: Long, hospitalLevel: Long): Long {
        if (n <= 0) return 0
        val cut = (hospitalLevel.coerceAtLeast(1L) * 2L).coerceAtMost(40L)
        return maxOf(ceilDiv(n * 2L * (100L - cut), 100L), 10L)
    }

    /** Heal time with Field Triage and Master Apothecaries (start_heal, part 50). */
    fun healSeconds(n: Long, e: PlayerEmpire): Long {
        if (n <= 0) return 0
        val base = healSeconds(n, e.hospitalLevel)
        return maxOf(kotlin.math.ceil(base * (1 - (Research.stat(e, "heal_speed") + TalentTree.stat(e, "heal_speed")).coerceAtMost(90.0) / 100.0) - 1e-9).toLong(), 10L)
    }

    /** Hourglasses to finish s seconds of healing: 1 per 30 minutes, at least 1 (cf_heal_hourglasses). */
    fun healHourglasses(secs: Long): Long = maxOf(ceilDiv(secs.coerceAtLeast(0L), 1800L), 1L)

    /** What healing [pick] would cost and take. Amounts are clamped to the wounded you have. */
    data class HealPlan(val pick: Map<String, Long>, val troops: Long, val food: Long, val gold: Long, val seconds: Long, val hourglasses: Long) {
        fun affordable(e: PlayerEmpire) = troops > 0 && e.food >= food && e.gold >= gold
    }

    fun healPlan(e: PlayerEmpire, pick: Map<String, Long>, nowMs: Long): HealPlan {
        val clean = pick.mapNotNull { (k, v) ->
            val q = v.coerceIn(0L, (e.wounded[k] ?: 0L).coerceAtLeast(0L))
            if (q > 0) k to q else null
        }.toMap()
        val n = clean.values.sum()
        val secs = healSeconds(n, e)
        return HealPlan(clean, n, healFood(n, e, nowMs), healGold(n, e, nowMs), secs, if (n > 0) healHourglasses(secs) else 0)
    }

    /** Most troops (taken evenly from each wound type) you can afford to heal: picks for the "Max" button. */
    fun maxAffordablePick(e: PlayerEmpire, nowMs: Long): Map<String, Long> {
        val all = e.wounded.filterValues { it > 0 }
        val total = all.values.sum()
        if (total == 0L) return emptyMap()
        var lo = 0L; var hi = total
        while (lo < hi) {   // biggest share that still fits the purse
            val mid = (lo + hi + 1) / 2
            val p = healPlan(e, scalePick(all, mid, total), nowMs)
            if (e.food >= p.food && e.gold >= p.gold) lo = mid else hi = mid - 1
        }
        return scalePick(all, lo, total)
    }

    private fun scalePick(all: Map<String, Long>, take: Long, total: Long): Map<String, Long> =
        if (take >= total) all else all.mapValues { (_, v) -> v * take / total }

    fun healingTotal(e: PlayerEmpire): Long = e.healTroops.values.sumOf { it.coerceAtLeast(0L) }
    fun isHealing(e: PlayerEmpire, nowMs: Long): Boolean = e.healEndsAtMs > nowMs && healingTotal(e) > 0
    /** Beds left for new wounded: healing troops still take theirs. */
    fun freeBeds(e: PlayerEmpire): Long = (beds(e) - woundedTotal(e) - healingTotal(e)).coerceAtLeast(0L)

    /** Base defense of the wall and traps, before counter bonuses. */
    fun baseDefense(e: PlayerEmpire): Long =
        wallFlatDefense(e.wallLevel) + TrapType.entries.sumOf { traps(e, it) * it.defense }

    fun trapPower(e: PlayerEmpire): Long = TrapType.entries.sumOf { traps(e, it) * it.power }

    /** Traps still in the Wall/Workshop queue (part 52). */
    fun trapsQueued(e: PlayerEmpire): Long = if (e.trapKey.isNotBlank()) e.trapQty else 0L

    /** Price of one trap after trap research. */
    fun trapUnitCost(e: PlayerEmpire, t: TrapType, qty: Long): ResourceCost {
        val m = trapPriceMult(e)
        fun c(v: Long) = kotlin.math.ceil(v * qty * m - 1e-9).toLong()
        return ResourceCost(food = c(t.food), timber = c(t.timber), stone = c(t.stone), gold = c(t.gold))
    }

    /** Seconds to build [qty] traps: -2% per Workshop level (to -50%), then / (1 + trap build speed) (build_traps, part 53). */
    fun trapSeconds(e: PlayerEmpire, t: TrapType, qty: Long): Long =
        maxOf(kotlin.math.ceil(qty * t.secs * maxOf(1.0 - (e.siegeLevel - 1) * 0.02, 0.5) / (1 + (Research.stat(e, "trap_build_speed") + TalentTree.stat(e, "trap_build_speed")) / 100.0) - 1e-9).toLong(), 1L)

    fun brokenTotal(e: PlayerEmpire): Long = e.brokenTraps.values.sumOf { it.coerceAtLeast(0L) }

    /** Repair price multiplier: max(0.25, 0.55 - healing discount - Rapid Trap Reset 3%/lv) (cf_trap_repair_mult). */
    fun repairMult(e: PlayerEmpire): Double =
        maxOf(0.25, 0.55 - Research.stat(e, "heal_cost") / 100.0 - Research.stat(e, "trap_repair_cost") / 100.0)

    /** Cost and seconds to repair every broken trap (cf_trap_repair_quote). */
    fun repairQuote(e: PlayerEmpire): Pair<ResourceCost, Long> {
        val m = repairMult(e)
        var f = 0L; var w = 0L; var st = 0L; var g = 0L; var raw = 0.0
        e.brokenTraps.forEach { (k, n) ->
            val t = TrapType.fromRaw(k) ?: return@forEach
            if (n <= 0) return@forEach
            f += n * Math.round(t.food * m); w += n * Math.round(t.timber * m); st += n * Math.round(t.stone * m); g += n * Math.round(t.gold * m)
            raw += n * t.secs * 0.5
        }
        val secs = if (raw == 0.0) 0L else maxOf(kotlin.math.ceil(raw / (1 + ((Research.stat(e, "trap_build_speed") + TalentTree.stat(e, "trap_build_speed")) + Research.stat(e, "trap_repair_speed")) / 100.0) - 1e-9).toLong(), 1L)
        return ResourceCost(food = f, timber = w, stone = st, gold = g) to secs
    }

    /** Why a trap order can't go through, or null. */
    fun trapBlocker(e: PlayerEmpire, t: TrapType, qty: Long): String? = when {
        e.wallLevel < t.unlockWall -> "Unlocks at Castle Wall Lv ${t.unlockWall}"
        e.siegeLevel < t.unlockWorkshop -> "Needs the Workshop at Lv ${t.unlockWorkshop}"
        e.trapKey.isNotBlank() -> "The Workshop is already building traps"
        qty < 1 -> "Choose how many to build"
        trapsTotal(e) + brokenTotal(e) + qty > trapCapacity(e) -> "Your wall holds ${trapCapacity(e)} traps (broken ones count)"
        !trapUnitCost(e, t, qty).canAfford(e) -> "Not enough resources"
        else -> null
    }

    /** Most traps of this kind you could build right now. */
    fun maxTraps(e: PlayerEmpire, t: TrapType): Long {
        val room = (trapCapacity(e) - trapsTotal(e) - brokenTotal(e)).coerceAtLeast(0L)
        val m = trapPriceMult(e)
        fun by(have: Long, cost: Long) = if (cost == 0L) Long.MAX_VALUE else (have / (cost * m)).toLong()
        return minOf(room, by(e.food, t.food), by(e.timber, t.timber), by(e.stone, t.stone), by(e.gold, t.gold))
    }
}
