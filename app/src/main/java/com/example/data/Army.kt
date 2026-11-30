package com.example.data

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.math.roundToLong

/** A group of troops of every kind: what you send on a march, a rally or an expedition. */
data class Army(
    val infantry: Long = 0L,
    val cavalry: Long = 0L,
    val archers: Long = 0L,
    val siege: Long = 0L,
    val pikemen: Long = 0L,
    val mages: Long = 0L
) {
    operator fun get(type: TroopType): Long = when (type) {
        TroopType.INFANTRY -> infantry
        TroopType.CAVALRY -> cavalry
        TroopType.ARCHERS -> archers
        TroopType.SIEGE -> siege
        TroopType.PIKEMEN -> pikemen
        TroopType.MAGES -> mages
    }

    /** This army with one troop type set to [n]. */
    fun with(type: TroopType, n: Long): Army = when (type) {
        TroopType.INFANTRY -> copy(infantry = n)
        TroopType.CAVALRY -> copy(cavalry = n)
        TroopType.ARCHERS -> copy(archers = n)
        TroopType.SIEGE -> copy(siege = n)
        TroopType.PIKEMEN -> copy(pikemen = n)
        TroopType.MAGES -> copy(mages = n)
    }

    /** Plunder this army can carry home (the server lets each resource fill a quarter of it). */
    val carry: Long get() = maxOf(units * 20L, 200L)

    val units: Long get() = infantry + cavalry + archers + siege + pikemen + mages
    val power: Long get() = TroopType.entries.sumOf { this[it] * it.power }
    val isEmpty: Boolean get() = units <= 0L

    /** The same mix, a share of it (e.g. 0.5 = half of every troop type). */
    fun scaled(share: Float): Army = Army(
        (infantry * share).roundToLong(), (cavalry * share).roundToLong(), (archers * share).roundToLong(),
        (siege * share).roundToLong(), (pikemen * share).roundToLong(), (mages * share).roundToLong()
    )

    /** The shape the server's p_troops parameter takes. */
    fun toJson(): JsonObject = buildJsonObject {
        put("infantry", infantry)
        put("cavalry", cavalry)
        put("archers", archers)
        put("siege", siege)
        put("pikemen", pikemen)
        put("mages", mages)
    }

    companion object {
        fun of(empire: PlayerEmpire): Army = Army(
            empire.infantry, empire.cavalry, empire.archers, empire.siege, empire.pikemen, empire.mages
        )
    }
}
