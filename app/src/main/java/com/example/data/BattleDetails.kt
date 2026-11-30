package com.example.data

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull

/** The story behind a battle, read from battle_logs.details (supabase part 41). */
class BattleDetails(private val d: JsonObject) {
    private fun obj(k: String) = d[k] as? JsonObject
    private fun num(o: JsonObject?, k: String): Double = (o?.get(k) as? JsonPrimitive)?.doubleOrNull ?: 0.0
    private fun troops(k: String): Map<TroopType, Long>? = obj(k)?.let { o ->
        TroopType.entries.associateWith { ((o[it.firestoreField] as? JsonPrimitive)?.longOrNull ?: 0L) }
    }
    private fun xy(k: String): Pair<Long, Long>? = (d[k] as? JsonArray)?.let {
        val x = (it.getOrNull(0) as? JsonPrimitive)?.longOrNull; val y = (it.getOrNull(1) as? JsonPrimitive)?.longOrNull
        if (x != null && y != null) x to y else null
    }

    val present: Boolean get() = d.isNotEmpty()
    val target: String get() = (d["target"] as? JsonPrimitive)?.contentOrNull ?: "KINGDOM"
    val attXY get() = xy("att_xy")
    val defXY get() = xy("def_xy")
    val attSent get() = troops("att_sent")
    val attLeft get() = troops("att_left")
    val defBefore get() = troops("def_before")
    val defLeft get() = troops("def_left")
    val attTier: Double get() = (d["att_tier"] as? JsonPrimitive)?.doubleOrNull ?: 1.0
    val defTier: Double get() = (d["def_tier"] as? JsonPrimitive)?.doubleOrNull ?: 1.0
    val attAvatar: String get() = (d["att_avatar"] as? JsonPrimitive)?.contentOrNull ?: "crest:1"
    val defAvatar: String get() = (d["def_avatar"] as? JsonPrimitive)?.contentOrNull ?: "crest:1"

    /** Attack bonuses in percent, by source. */
    val attBonus: List<Pair<String, Double>> get() = obj("att_bonus")?.let { b ->
        listOf("Research" to num(b, "research"), "Lord talents" to num(b, "talents"), "Gear" to num(b, "gear"),
            "Royal title" to num(b, "title"), "VIP" to num(b, "vip"), "Alliance tech" to num(b, "alliance"))
    } ?: emptyList()

    /** Defence bonuses in percent, by source. */
    val defBonus: List<Pair<String, Double>> get() = defParts(obj("def_bonus"))

    /** The other half of each lord (part 45): the attacker's own defence and the defender's own attack. */
    val attDefBonus: List<Pair<String, Double>> get() = defParts(obj("att_def"))
    val defAtkBonus: List<Pair<String, Double>> get() = atkParts(obj("def_atk"))

    private fun atkParts(b: JsonObject?) = b?.let {
        listOf("Research" to num(b, "research"), "Lord talents" to num(b, "talents"), "Gear" to num(b, "gear"),
            "Royal title" to num(b, "title"), "VIP" to num(b, "vip"), "Alliance tech" to num(b, "alliance"))
    } ?: emptyList()

    private fun defParts(b: JsonObject?) = b?.let {
        listOf("Research" to num(b, "research"), "Lord talents" to num(b, "talents"), "Gear" to num(b, "gear"),
            "Royal title" to num(b, "title"), "VIP" to num(b, "vip"), "Alliance tech" to num(b, "alliance"))
    } ?: emptyList()

    private fun long(k: String): Long? = (d[k] as? JsonPrimitive)?.longOrNull
    val attLord: Long? get() = long("att_lord")
    val defLord: Long? get() = long("def_lord")
    val attPowerLost: Long? get() = long("att_power_lost")
    val defPowerLost: Long? get() = long("def_power_lost")
    /** Whether this report has both sides in full (battles after part 45). */
    val bothSides: Boolean get() = d.containsKey("att_def") || d.containsKey("def_atk")

    private fun tiers(k: String): Map<String, Long>? = obj(k)?.let { o -> o.mapValues { (it.value as? JsonPrimitive)?.longOrNull ?: 1L } }
    fun attTierOf(t: TroopType): Int? = tiers("att_tiers")?.let { (it[t.firestoreField] ?: 1L).toInt().coerceIn(1, TroopTiers.MAX_TIER) }
    fun defTierOf(t: TroopType): Int? = tiers("def_tiers")?.let { (it[t.firestoreField] ?: 1L).toInt().coerceIn(1, TroopTiers.MAX_TIER) }

    val wallLevel: Long get() = num(obj("def_bonus"), "wall_level").toLong()
    val wallPower: Long get() = num(obj("def_bonus"), "wall_power").toLong()
    val keepPower: Long get() = num(obj("def_bonus"), "keep_power").toLong()
    val traps: Map<TrapType, Long> get() = ((obj("def_bonus")?.get("traps")) as? JsonObject)?.let { t ->
        TrapType.entries.associateWith { (t[it.name] as? JsonPrimitive)?.longOrNull ?: 0L }.filterValues { it > 0 }
    } ?: emptyMap()
}

object BattleWhy {
    /** Plain reasons for the result, most important first (from the winner's or loser's point of view). */
    fun reasons(log: BattleLog): List<String> {
        val d = BattleDetails(log.details)
        val out = mutableListOf<String>()
        val a = log.attackerPower.toDouble(); val df = log.defenderPower.toDouble().coerceAtLeast(1.0)
        val ratio = a / df
        out += when {
            ratio >= 2 -> "The attack was more than twice as strong (${"%.1f".format(ratio)}×): an easy win for the attacker."
            ratio >= 1 -> "The attack was ${"%.0f".format((ratio - 1) * 100)}% stronger than the defence."
            ratio >= 0.5 -> "The defence was ${"%.0f".format((1 / ratio - 1) * 100)}% stronger than the attack."
            else -> "The defence was more than twice as strong (${"%.1f".format(1 / ratio)}×): the attack never stood a chance."
        }
        if (log.counterPct >= 5) out += "Army mix helped the attackers by +${log.counterPct}% (good counters)."
        else if (log.counterPct <= -5) out += "Army mix hurt the attackers by ${log.counterPct}% (the defenders countered them)."
        if (d.present) {
            val atkTotal = d.attBonus.sumOf { it.second }
            if (atkTotal > 0) out += "Attack bonuses added +${"%.0f".format(atkTotal)}% (${d.attBonus.filter { it.second > 0 }.joinToString { it.first.lowercase() }})."
            if (d.attTier > 1.01) out += "Attacking troops fought at ×${"%.2f".format(d.attTier)} from their tiers."
            if (d.wallPower + d.keepPower > 0 && log.defenderUid.isNotBlank()) out += "The wall and keep added ${formatCompact(d.wallPower + d.keepPower)} defence."
            val trapPower = d.traps.entries.sumOf { (t, n) -> n * t.defense }
            if (trapPower > 0) out += "Wall traps added about ${formatCompact(trapPower)} defence."
            val defTotal = d.defBonus.sumOf { it.second }
            if (defTotal > 0) out += "Defence bonuses added +${"%.0f".format(defTotal)}% (${d.defBonus.filter { it.second > 0 }.joinToString { it.first.lowercase() }})."
            if (d.defTier > 1.01) out += "Defending troops fought at ×${"%.2f".format(d.defTier)} from their tiers."
            val defHome = d.defBefore?.values?.sum()
            if (defHome == 0L) out += "The castle had no troops at home."
        }
        return out
    }
}
