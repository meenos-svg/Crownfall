package com.example.data

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import kotlin.math.roundToLong

/** A group of troops of every kind: what you send on a march, a rally or an expedition. */
data class Army(
    val infantry: Long = 0L,
    val cavalry: Long = 0L,
    val archers: Long = 0L,
    val siege: Long = 0L,
    val pikemen: Long = 0L,
    val mages: Long = 0L,
    /**
     * Part 109: how many of each type at each tier (T1..T4). For your army at home it is what you own; for a march it
     * is the tiers you picked (sent as "_t"). A type missing here goes out highest tier first.
     */
    val tiers: Map<TroopType, Map<Int, Long>> = emptyMap()
) {
    operator fun get(type: TroopType): Long = when (type) {
        TroopType.INFANTRY -> infantry
        TroopType.CAVALRY -> cavalry
        TroopType.ARCHERS -> archers
        TroopType.SIEGE -> siege
        TroopType.PIKEMEN -> pikemen
        TroopType.MAGES -> mages
    }

    /** This army with one troop type set to [n] (its tiers left to the server: highest first). */
    fun with(type: TroopType, n: Long): Army = setTotal(type, n).copy(tiers = tiers - type)

    private fun setTotal(type: TroopType, n: Long): Army = when (type) {
        TroopType.INFANTRY -> copy(infantry = n)
        TroopType.CAVALRY -> copy(cavalry = n)
        TroopType.ARCHERS -> copy(archers = n)
        TroopType.SIEGE -> copy(siege = n)
        TroopType.PIKEMEN -> copy(pikemen = n)
        TroopType.MAGES -> copy(mages = n)
    }

    /** How many of [type] at tier [t]. */
    fun tier(type: TroopType, t: Int): Long = tiers[type]?.get(t) ?: 0L

    /** The tiers of [type] present here, highest first. */
    fun tiersOf(type: TroopType): List<Int> = tiers[type].orEmpty().filterValues { it > 0 }.keys.sortedDescending()

    /** This army with [type] tier [t] set to [n]; the type's total follows its tiers. */
    fun withTier(type: TroopType, t: Int, n: Long): Army {
        val cur = tiers[type].orEmpty().toMutableMap()
        if (n > 0) cur[t] = n else cur.remove(t)
        val next = if (cur.isEmpty()) tiers - type else tiers + (type to cur.toMap())
        return setTotal(type, cur.values.sum()).copy(tiers = next)
    }

    /** Plunder this army can carry home (the server lets each resource fill a quarter of it). */
    val carry: Long get() = maxOf(units * 20L, 200L)

    val units: Long get() = infantry + cavalry + archers + siege + pikemen + mages
    val power: Long get() = TroopType.entries.sumOf { this[it] * it.power }
    val isEmpty: Boolean get() = units <= 0L

    /** The same mix, a share of it (e.g. 0.5 = half of every troop type, and of every tier). */
    fun scaled(share: Float): Army {
        if (tiers.isEmpty()) return Army(
            (infantry * share).roundToLong(), (cavalry * share).roundToLong(), (archers * share).roundToLong(),
            (siege * share).roundToLong(), (pikemen * share).roundToLong(), (mages * share).roundToLong()
        )
        var out = Army()
        TroopType.entries.forEach { t ->
            val byTier = tiers[t]
            if (byTier.isNullOrEmpty()) out = out.with(t, (this[t] * share).roundToLong())
            else byTier.forEach { (tier, n) -> out = out.withTier(t, tier, (n * share).roundToLong()) }
        }
        return out
    }

    /** The shape the server's p_troops parameter takes. */
    fun toJson(): JsonObject = buildJsonObject {
        put("infantry", infantry)
        put("cavalry", cavalry)
        put("archers", archers)
        put("siege", siege)
        put("pikemen", pikemen)
        put("mages", mages)
        val picked = tiers.filterValues { m -> m.values.any { it > 0 } }
        if (picked.isNotEmpty()) putJsonObject("_t") {
            picked.forEach { (t, m) -> putJsonObject(t.firestoreField) { m.filterValues { it > 0 }.forEach { (tier, n) -> put(tier.toString(), n) } } }
        }
    }

    companion object {
        /** Reads [toJson]'s shape back ({"infantry": n, ..., "_t": {"infantry": {"4": n}}}). */
        fun fromJson(o: JsonObject): Army {
            fun n(k: String) = (o[k] as? kotlinx.serialization.json.JsonPrimitive)?.content?.toDoubleOrNull()?.toLong()?.coerceAtLeast(0L) ?: 0L
            val t = o["_t"] as? JsonObject
            val tiers = TroopType.entries.mapNotNull { type ->
                val m = (t?.get(type.firestoreField) as? JsonObject)?.mapNotNull { (k, v) ->
                    val tier = k.toIntOrNull()?.takeIf { it in 1..TroopTiers.MAX_TIER } ?: return@mapNotNull null
                    val c = (v as? kotlinx.serialization.json.JsonPrimitive)?.content?.toDoubleOrNull()?.toLong() ?: 0L
                    if (c > 0) tier to c else null
                }?.toMap().orEmpty()
                if (m.isEmpty()) null else type to m
            }.toMap()
            return Army(n("infantry"), n("cavalry"), n("archers"), n("siege"), n("pikemen"), n("mages"), tiers)
        }

        fun of(empire: PlayerEmpire): Army = Army(
            empire.infantry, empire.cavalry, empire.archers, empire.siege, empire.pikemen, empire.mages,
            TroopType.entries.associateWith { TroopTiers.stacks(empire, it) }.filterValues { it.isNotEmpty() }
        )
    }
}

/**
 * Quick ways to fill a march from your tiers (part 109). The server fights each tier as its own row, lowest tier in
 * front, so a thin layer of cheap troops soaks the first blows while your best troops deal the damage.
 */
object TierPicks {
    /** Battle order: who stands in front (cf_bq_order). */
    val ORDER = listOf(TroopType.INFANTRY, TroopType.PIKEMEN, TroopType.CAVALRY, TroopType.MAGES, TroopType.ARCHERS, TroopType.SIEGE)

    /** Share of the march that "With meat shields" spends on low tiers. */
    const val SHIELD_SHARE = 0.15

    /** Does [home] own more than one tier of anything? */
    fun mixed(home: Army): Boolean = home.tiers.values.flatMap { m -> m.filterValues { it > 0 }.keys }.distinct().size > 1

    private fun room(cap: Long?, a: Army): Long = if (cap == null) Long.MAX_VALUE else (cap - a.units).coerceAtLeast(0L)

    /** Layer size the battle engine needs for a stack to shield (1% of the army, at least 250; part 108). */
    fun layerThreshold(units: Long): Long = maxOf(250L, (units + 99) / 100)

    /**
     * Picked tier stacks too small to shield (part 111): they fight behind the full-size layers of their row.
     * Only for types picked at more than one tier. Each entry: type, tier, count.
     */
    fun smallLayers(army: Army): List<Triple<TroopType, Int, Long>> {
        val th = layerThreshold(army.units)
        // only within a type picked at more than one tier: a lone small group isn't a layer in front of anything
        return army.tiers.filterValues { m -> m.count { it.value > 0 } > 1 }
            .flatMap { (t, m) -> m.filter { it.value in 1 until th }.map { Triple(t, it.key, it.value) } }
            .sortedWith(compareBy({ ORDER.indexOf(it.first) }, { it.second }))
    }

    /** One line for the send screens, or null. */
    fun smallLayerWarning(army: Army): String? {
        val small = smallLayers(army).takeIf { it.isNotEmpty() } ?: return null
        return "⚠ " + small.take(3).joinToString(", ") { (t, tier, n) -> "T$tier ${t.displayName.substringAfterLast(' ')} ($n)" } +
            (if (small.size > 3) " and ${small.size - 3} more" else "") +
            " under the ${"%,d".format(layerThreshold(army.units))}-troop layer size: too small to shield, they fight behind the full layers of their row."
    }

    /** Your best troops first: every T4, then T3 ... until the march is full. */
    fun highestFirst(home: Army, cap: Long?, from: Army = Army()): Army {
        var a = from
        for (t in 4 downTo 1) for (type in ORDER) {
            val left = home.tier(type, t) - a.tier(type, t)
            if (left <= 0) continue
            val take = minOf(left, room(cap, a))
            if (take <= 0) return a
            a = a.withTier(type, t, a.tier(type, t) + take)
        }
        return a
    }

    /**
     * A shield layer in front (about [SHIELD_SHARE] of the march, front-line troops first), then your best troops.
     * Part 112: a falling layer soaks up to 3x its own HP, so the shield comes from your highest tier below the top
     * (T3 before T2 before T1). With only one tier this is the same as [highestFirst].
     */
    fun withMeatShields(home: Army, cap: Long?): Army {
        val top = home.tiers.values.flatMap { m -> m.filterValues { it > 0 }.keys }.maxOrNull() ?: return highestFirst(home, cap)
        val size = minOf(cap ?: home.units, home.units)
        val th = layerThreshold(size)
        var budget = maxOf((size * SHIELD_SHARE).toLong(), th)   // part 111: a shield must be big enough to count
        var a = Army()
        for (t in (top - 1) downTo 1) for (type in ORDER) {
            if (budget <= 0) break
            val take = minOf(home.tier(type, t), budget)
            if (take < th) continue   // too small to shield: it would only fight from the back
            a = a.withTier(type, t, take); budget -= take
        }
        return highestFirst(home, cap, a)
    }
}
