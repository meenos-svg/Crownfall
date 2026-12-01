package com.example.data

/** Wall traps (from Iron Crown). Mirrors cf_trap_def in supabase/25_hospital_wall.sql. */
enum class TrapType(
    val title: String, val icon: String, val counters: String,
    val defense: Long, val unlockWall: Long, val power: Long,
    val food: Long, val timber: Long, val stone: Long, val gold: Long
) {
    SPIKES("Iron Cheval Spikes", "🗡", "cavalry", 14, 1, 3, 0, 60, 30, 0),
    OIL("Boiling Pitch Cauldrons", "🔥", "infantry and pikemen", 20, 4, 4, 40, 60, 50, 0),
    CROSSBOWS("Repeating Wall Crossbows", "🏹", "archers, siege and mages", 30, 7, 6, 0, 90, 60, 25);

    companion object {
        fun fromRaw(raw: String?): TrapType? = entries.firstOrNull { it.name == raw }
    }
}

object Fortifications {
    fun beds(hospitalLevel: Long): Long = 400L * hospitalLevel.coerceAtLeast(1L)
    /** Beds including the Field Surgeons talent (floor, like the server). */
    fun beds(e: PlayerEmpire): Long = beds(e.hospitalLevel) * (100L + Lord.pct(e, LordTalent.SURGEONS) + Research.bonusPct(e, ResearchType.FIELD_MEDICINE)) / 100L +
        Research.stat(e, "beds").toLong()   // Ward Expansion and Sanctuary Wards add flat beds (cf_player_beds)
    /** What the Storehouse hides with Hidden Cellars and Obsidian Vaults (cf_vault_safe). */
    fun vaultSafe(e: PlayerEmpire): Long = Math.round(storehouseSafe(e.storehouseLevel) * (1 + Research.stat(e, "vault") / 100.0))
    /** Wall trap capacity with the trap researches (cf_player_trap_cap). */
    fun trapCapacity(e: PlayerEmpire): Long = Math.round(trapCapacity(e.wallLevel) * (1 + Research.stat(e, "trap_cap") / 100.0))
    /** Share of the trap price you pay after trap research (build_traps, part 50). */
    fun trapPriceMult(e: PlayerEmpire): Double = 1 - Research.stat(e, "trap_cost").coerceAtMost(75.0) / 100.0
    /** Each resource up to this much is safe from raids (cf_storehouse_safe: 5000 x 1.3^(level-1), rounded). */
    fun storehouseSafe(level: Long): Long =
        java.math.BigDecimal("1.3").pow((level - 1).toInt().coerceAtLeast(0)).multiply(java.math.BigDecimal(5000))
            .setScale(0, java.math.RoundingMode.HALF_UP).toLong()

    fun trapCapacity(wallLevel: Long): Long = 150L * wallLevel.coerceAtLeast(1L)
    fun wallFlatDefense(wallLevel: Long): Long = wallLevel * 120L
    /** Wall hit points in a battle: 1,500 a level (cf_wall_hp, before Fortification). */
    fun wallHp(wallLevel: Long): Long = wallLevel.coerceAtLeast(0L) * 1500L

    fun woundedTotal(e: PlayerEmpire): Long = e.wounded.values.sumOf { it.coerceAtLeast(0L) }
    fun trapsTotal(e: PlayerEmpire): Long = e.traps.values.sumOf { it.coerceAtLeast(0L) }
    fun traps(e: PlayerEmpire, t: TrapType): Long = (e.traps[t.name] ?: 0L).coerceAtLeast(0L)

    /** Healing everyone costs 6 Food and 3 Gold per troop (heal_wounded). */
    fun healFood(n: Long) = n * 6L
    fun healGold(n: Long) = n * 3L

    /** Percent of the healing price you pay: VIP and Herbology lower it, never below 25% (cf_heal_price_pct). */
    fun healPricePct(e: PlayerEmpire, nowMs: Long): Long =
        maxOf(100L - Vip.live(e, VipPerk.HEAL, nowMs) - Research.bonusPct(e, ResearchType.HERBOLOGY), 25L)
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
        return maxOf(kotlin.math.ceil(base * (1 - Research.stat(e, "heal_speed").coerceAtMost(90.0) / 100.0) - 1e-9).toLong(), 10L)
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

    /** Why a trap order can't go through, or null. */
    fun trapBlocker(e: PlayerEmpire, t: TrapType, qty: Long): String? = when {
        e.wallLevel < t.unlockWall -> "Unlocks at Castle Wall Lv ${t.unlockWall}"
        qty < 1 -> "Choose how many to build"
        trapsTotal(e) + qty > trapCapacity(e.wallLevel) -> "Your wall holds ${trapCapacity(e.wallLevel)} traps"
        e.food < t.food * qty || e.timber < t.timber * qty || e.stone < t.stone * qty || e.gold < t.gold * qty -> "Not enough resources"
        else -> null
    }

    /** Most traps of this kind you could build right now. */
    fun maxTraps(e: PlayerEmpire, t: TrapType): Long {
        val room = (trapCapacity(e.wallLevel) - trapsTotal(e)).coerceAtLeast(0L)
        fun by(have: Long, cost: Long) = if (cost == 0L) Long.MAX_VALUE else have / cost
        return minOf(room, by(e.food, t.food), by(e.timber, t.timber), by(e.stone, t.stone), by(e.gold, t.gold))
    }
}
