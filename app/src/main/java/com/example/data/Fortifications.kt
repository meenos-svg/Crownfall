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
    fun beds(e: PlayerEmpire): Long = beds(e.hospitalLevel) * (100L + Lord.pct(e, LordTalent.SURGEONS) + Research.bonusPct(e, ResearchType.FIELD_MEDICINE)) / 100L
    /** Each resource up to this much is safe from raids (cf_storehouse_safe: 5000 x 1.3^(level-1), rounded). */
    fun storehouseSafe(level: Long): Long =
        java.math.BigDecimal("1.3").pow((level - 1).toInt().coerceAtLeast(0)).multiply(java.math.BigDecimal(5000))
            .setScale(0, java.math.RoundingMode.HALF_UP).toLong()

    fun trapCapacity(wallLevel: Long): Long = 150L * wallLevel.coerceAtLeast(1L)
    fun wallFlatDefense(wallLevel: Long): Long = wallLevel * 120L

    fun woundedTotal(e: PlayerEmpire): Long = e.wounded.values.sumOf { it.coerceAtLeast(0L) }
    fun trapsTotal(e: PlayerEmpire): Long = e.traps.values.sumOf { it.coerceAtLeast(0L) }
    fun traps(e: PlayerEmpire, t: TrapType): Long = (e.traps[t.name] ?: 0L).coerceAtLeast(0L)

    /** Healing everyone costs 6 Food and 3 Gold per troop (heal_wounded). */
    fun healFood(n: Long) = n * 6L
    fun healGold(n: Long) = n * 3L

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
