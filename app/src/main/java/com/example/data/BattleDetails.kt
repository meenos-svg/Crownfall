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
    /** Round-by-round story (battles after part 46), or null. */
    val sim: SimDetails? get() = obj("sim")?.let { SimDetails(it) }
    val target: String get() = (d["target"] as? JsonPrimitive)?.contentOrNull ?: "KINGDOM"
    val attXY get() = xy("att_xy")
    val defXY get() = xy("def_xy")
    /** Positions on the 600-tile grid (part 80); older reports only have 100-square ones, shown as that square's centre tile. */
    val attTile get() = xy("att_tile") ?: attXY?.let { (x, y) -> x * 6 + 3 to y * 6 + 3 }
    val defTile get() = xy("def_tile") ?: defXY?.let { (x, y) -> x * 6 + 3 to y * 6 + 3 }
    /** A solo monster hunt: its loot went into the bag as crates (part 79). */
    val monster: Boolean get() = obj("monster") != null
    /** Everything the hunt dropped (part 138), and the one-time first-kill bonus. Empty for older reports. */
    val monsterLoot: List<LootDrop> get() = Loot.parseDrops(obj("monster")?.get("loot"))
    val firstKill: List<LootDrop> get() = Loot.parseDrops(obj("monster")?.get("first"))
    /** The boss rally's MVP (part 138), or null. */
    val bossMvp: String? get() = (obj("boss")?.get("mvp") as? JsonPrimitive)?.contentOrNull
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

    /** Each side's live alliance-tech stats (part 117): {"cavalry_atk_pct": 10, ...}. Empty for older reports. */
    val attAtech: Map<String, Double> get() = sheet("att_atech")
    val defAtech: Map<String, Double> get() = sheet("def_atech")
    private fun sheet(k: String): Map<String, Double> = obj(k)?.mapNotNull { (key, v) -> (v as? JsonPrimitive)?.content?.toDoubleOrNull()?.let { key to it } }?.toMap() ?: emptyMap()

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
        t.entries.mapNotNull { (k, v) -> TrapType.fromRaw(k)?.let { it to ((v as? JsonPrimitive)?.longOrNull ?: 0L) } }
            .groupBy({ it.first }, { it.second }).mapValues { it.value.sum() }.filterValues { it > 0 }
    } ?: emptyMap()
}

/** One round of a round-by-round battle (part 46; [events] from part 53). */
data class SimRound(
    val round: Int, val attDamage: Long, val defDamage: Long, val attKills: Long, val defKills: Long,
    val attFlank: Boolean, val defFlank: Boolean, val wallDamage: Long, val wallAfter: Long,
    val trapsFired: Long, val trapsBroken: Long, val attAlive: Long, val defAlive: Long,
    val events: List<SimEvent> = emptyList(),
    /** Part 110: each stack still standing after this round, in [SimDetails.stacks] order; empty for older reports. */
    val stackAlive: List<Long> = emptyList(),
    /** Part 110: traps still on the wall after this round, or null for older reports. */
    val trapsLeft: Long? = null
)

/** What happened in a round, for the replay (part 53). */
enum class SimEventKind { FLANK, MAGE, TRAPS, BREACH, HERO, SIEGE, SHIELD, FRONT, OTHER }

/**
 * One replay event: a cavalry flank charge, a mage volley, a trap volley ([count] traps firing)
 * or siege on the wall ([wall] damage, [wallLeft] HP, [traps] smashed). [attacker] = the raiding side.
 */
data class SimEvent(
    val kind: SimEventKind, val attacker: Boolean, val damage: Long = 0L, val kills: Long = 0L,
    val count: Long = 0L, val wall: Long = 0L, val wallLeft: Long = 0L, val traps: Long = 0L,
    /** Heroes whose active skill fired (part 58). */
    val names: List<String> = emptyList(),
    /** Part 108: mage damage that cleaved onto the next stack / came from armor pierce; damage soaked by meat shields. */
    val cleave: Long = 0L, val pierce: Long = 0L, val soaked: Long = 0L
) {
    val text: String get() = when (kind) {
        SimEventKind.FLANK -> "${if (attacker) "Attacking" else "Defending"} cavalry charged the flank" +
            if (kills > 0) ": ${"%,d".format(kills)} down" else " for ${"%,d".format(damage)} damage"
        SimEventKind.MAGE -> "${if (attacker) "Attacking" else "Defending"} mages' spells hit for ${"%,d".format(damage)}" +
            (if (kills > 0) ": ${"%,d".format(kills)} down" else "") +
            (if (cleave > 0 || pierce > 0) " (${"%,d".format(cleave)} cleaved, ${"%,d".format(pierce)} through armour)" else "")
        SimEventKind.TRAPS -> "${"%,d".format(count)} traps fired: ${"%,d".format(kills)} attackers down"
        SimEventKind.BREACH -> buildList {
            if (wall > 0) add(if (wallLeft == 0L) "Siege broke the wall" else "Wall -${"%,d".format(wall)} (${"%,d".format(wallLeft)} left)")
            if (traps > 0) add("siege smashed ${"%,d".format(traps)} traps")
        }.joinToString(", ").replaceFirstChar { it.uppercase() }
        SimEventKind.HERO -> "${if (attacker) "Attacking" else "Defending"} heroes' skills fire: ${names.joinToString(", ")}"
        SimEventKind.SIEGE -> "${if (attacker) "Attacking" else "Defending"} siege shelled the back rows for ${"%,d".format(damage)}"
        SimEventKind.SHIELD -> "${if (attacker) "Attacking" else "Defending"} front layers soaked ${"%,d".format(soaked)} overkill damage"
        SimEventKind.FRONT -> "${if (attacker) "Attacking" else "Defending"} infantry line has fallen"
        SimEventKind.OTHER -> ""
    }
}

/**
 * The castle's traps after a defence (part 53): lost in battle, put back by Citadel Rampart Mastery,
 * left broken for the repair queue, and what repairing them costs.
 */
data class WallState(
    val trapCasualties: Long, val autoRepairedTraps: Long, val autoRepairPct: Double,
    val brokenTraps: Map<TrapType, Long>, val brokenTotal: Long, val repairCost: ResourceCost, val repairTimeSec: Long
)

/** One (type, tier) stack in a battle (part 108): how many fought, fell, stood, killed, and the overkill it soaked. */
data class SimStack(val attacker: Boolean, val type: TroopType, val tier: Int, val start: Long, val dead: Long, val left: Long,
                    val kills: Long, val soaked: Long)

/** A side's battle bonuses as the round simulation used them (percent). */
data class SimBuff(val atk: Double, val def: Double, val hp: Double, val dealt: Double, val red: Double)

/** Where a side's troops ended up: still standing, back with light wounds, in the hospital, or dead. */
data class SimCasualties(val fought: Long, val survived: Long, val slight: Long, val hospital: Long) {
    val dead: Long get() = (fought - survived - slight - hospital).coerceAtLeast(0L)
}

/** The round-by-round story saved under details.sim (supabase part 46). */
class SimDetails(private val s: JsonObject) {
    private fun p(o: JsonObject?, k: String) = o?.get(k) as? JsonPrimitive
    private fun long(k: String) = p(s, k)?.longOrNull ?: 0L
    private fun troops(k: String): Map<TroopType, Long> = (s[k] as? JsonObject)?.let { o ->
        TroopType.entries.associateWith { (p(o, it.firestoreField)?.longOrNull ?: 0L) }
    } ?: emptyMap()
    private fun buff(k: String): SimBuff {
        val o = s[k] as? JsonObject
        fun d(x: String) = p(o, x)?.doubleOrNull ?: 0.0
        return SimBuff(d("atk"), d("def"), d("hp"), d("dealt"), d("red"))
    }

    val victory: Boolean get() = p(s, "victory")?.contentOrNull == "true"
    val seed: Long get() = long("seed")
    val attAlive get() = troops("att_left")
    val defAlive get() = troops("def_left")
    val attKills get() = troops("att_kills")
    val defKills get() = troops("def_kills")
    val attBuff get() = buff("att_buff")
    val defBuff get() = buff("def_buff")
    /** One bonus as the battle used it, in percent: the general one plus the class one ("atk" + "atk_mages"). */
    fun classBuff(attacker: Boolean, stat: String, type: TroopType?): Double {
        val o = s[if (attacker) "att_buff" else "def_buff"] as? JsonObject
        fun d(x: String) = p(o, x)?.doubleOrNull ?: 0.0
        return d(stat) + (type?.let { d("${stat}_${it.firestoreField}") } ?: 0.0)
    }
    fun rawBuff(attacker: Boolean, key: String): Double = p(s[if (attacker) "att_buff" else "def_buff"] as? JsonObject, key)?.doubleOrNull ?: 0.0
    /** Part 110: each side's micro-layer line (a wiped stack below it was trampled), attacker first; null for older reports. */
    val thresholds: Pair<Long, Long>? get() = (s["thresh"] as? JsonArray)?.let { a ->
        val x = (a.getOrNull(0) as? JsonPrimitive)?.doubleOrNull?.toLong(); val y = (a.getOrNull(1) as? JsonPrimitive)?.doubleOrNull?.toLong()
        if (x != null && y != null) x to y else null
    }
    val trapBuff: Double get() = p(s, "trap_buff")?.doubleOrNull ?: 0.0
    val trapsStart: Long get() = long("traps_start")
    val wallBefore get() = long("wall_before")
    val wallAfter get() = long("wall_after")
    val trapsFired get() = long("traps_fired")
    val trapsBroken get() = long("traps_broken")
    val trapKills get() = long("trap_kills")
    val attStrength get() = long("att_str")
    val defStrength get() = long("def_str")

    fun attCasualties(sent: Map<TroopType, Long>?) =
        SimCasualties(sent?.values?.sum() ?: 0L, attAlive.values.sum(), long("att_slight"), long("att_hosp"))
    fun defCasualties(before: Map<TroopType, Long>?) =
        SimCasualties(before?.values?.sum() ?: 0L, defAlive.values.sum(), long("def_slight"), long("def_hosp"))

    val rounds: List<SimRound> get() = (s["rounds"] as? JsonArray)?.mapNotNull { e ->
        val o = e as? JsonObject ?: return@mapNotNull null
        fun l(k: String) = p(o, k)?.longOrNull ?: p(o, k)?.doubleOrNull?.toLong() ?: 0L
        fun b(k: String) = p(o, k)?.contentOrNull == "true"
        val events = (o["ev"] as? JsonArray)?.mapNotNull { ee ->
            val v = ee as? JsonObject ?: return@mapNotNull null
            fun vl(k: String) = p(v, k)?.longOrNull ?: p(v, k)?.doubleOrNull?.toLong() ?: 0L
            val kind = when (p(v, "k")?.contentOrNull) {
                "flank" -> SimEventKind.FLANK; "mage" -> SimEventKind.MAGE; "traps" -> SimEventKind.TRAPS; "breach" -> SimEventKind.BREACH
                "hero" -> SimEventKind.HERO
                "siege" -> SimEventKind.SIEGE; "shield" -> SimEventKind.SHIELD; "front" -> SimEventKind.FRONT
                else -> SimEventKind.OTHER
            }
            SimEvent(kind, p(v, "s")?.contentOrNull != "def", vl("dmg"), vl("kills"), vl("n"), vl("wall"), vl("wall_left"), vl("traps"),
                (v["names"] as? JsonArray)?.mapNotNull { (it as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull }.orEmpty(),
                cleave = vl("cleave"), pierce = vl("pierce"), soaked = vl("soaked"))
        }.orEmpty()
        val al = (o["al"] as? JsonArray)?.map { (it as? JsonPrimitive)?.doubleOrNull?.toLong() ?: 0L }.orEmpty()
        SimRound(l("r").toInt(), l("ad"), l("dd"), l("ak"), l("dk"), b("fa"), b("fd"), l("wd"), l("w"), l("tf"), l("tb"), l("aa"), l("da"), events,
            al, p(o, "tl")?.doubleOrNull?.toLong())
    } ?: emptyList()

    /** Every (type, tier) stack's fight (part 108): empty for older reports. */
    val stacks: List<SimStack> get() = (s["stacks"] as? JsonArray)?.mapNotNull { e ->
        val o = e as? JsonObject ?: return@mapNotNull null
        fun l(k: String) = p(o, k)?.longOrNull ?: p(o, k)?.doubleOrNull?.toLong() ?: 0L
        val type = TroopType.entries.firstOrNull { it.firestoreField == p(o, "k")?.contentOrNull } ?: return@mapNotNull null
        SimStack(p(o, "s")?.contentOrNull != "def", type, l("t").toInt(), l("start"), l("dead"), l("left"), l("kills"), l("soaked"))
    } ?: emptyList()
    val roundsFought: Int get() = (p(s, "rounds_fought")?.longOrNull ?: rounds.size.toLong()).toInt()

    /** Trap casualties, auto-repairs and the repair quote (part 53); null for older reports. */
    val wallState: WallState? get() = (s["wall_state"] as? JsonObject)?.let { w ->
        fun l(k: String) = p(w, k)?.longOrNull ?: p(w, k)?.doubleOrNull?.toLong() ?: 0L
        val cost = w["repair_cost"] as? JsonObject
        fun c(k: String) = p(cost, k)?.longOrNull ?: p(cost, k)?.doubleOrNull?.toLong() ?: 0L
        val broken = (w["broken"] as? JsonObject)?.entries?.mapNotNull { (k, v) ->
            TrapType.fromRaw(k)?.let { it to ((v as? JsonPrimitive)?.longOrNull ?: 0L) }
        }?.toMap()?.filterValues { it > 0 }.orEmpty()
        WallState(l("trap_casualties"), l("auto_repaired"), p(w, "auto_pct")?.doubleOrNull ?: 0.0, broken, l("broken_total"),
            ResourceCost(food = c("food"), timber = c("timber"), stone = c("stone"), gold = c("gold")), l("repair_secs"))
    }

    /** The round the wall fell in, or null if it held (or there was none). */
    val wallFellIn: Int? get() = if (wallBefore > 0 && wallAfter == 0L) rounds.firstOrNull { it.wallAfter == 0L }?.round else null
}

object BattleWhy {
    /** Plain reasons for the result, most important first (from the winner's or loser's point of view). */
    fun reasons(log: BattleLog): List<String> {
        val d = BattleDetails(log.details)
        val out = mutableListOf<String>()
        d.sim?.let { sim -> return simReasons(log, d, sim) }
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

    /** Reasons for a round-by-round battle: who kept more of their army, and what turned it. */
    private fun simReasons(log: BattleLog, d: BattleDetails, sim: SimDetails): List<String> {
        val out = mutableListOf<String>()
        val rounds = sim.rounds
        val a = sim.attCasualties(d.attSent); val df = sim.defCasualties(d.defBefore)
        fun share(c: SimCasualties) = if (c.fought == 0L) 0 else (c.survived * 100 / c.fought).toInt()
        out += "The battle lasted ${rounds.size} round${if (rounds.size == 1) "" else "s"}. " +
            "The attackers kept ${share(a)}% of their army standing, the defenders ${share(df)}%" +
            (if (log.attackerWon) ", so the attack won." else ", so the defence held.")
        val atkFlanks = rounds.count { it.attFlank }; val defFlanks = rounds.count { it.defFlank }
        if (atkFlanks > 0) out += "Attacking cavalry flanked past the front line $atkFlanks time${if (atkFlanks == 1) "" else "s"}, striking archers, mages and siege."
        if (defFlanks > 0) out += "Defending cavalry flanked the attackers' back rows $defFlanks time${if (defFlanks == 1) "" else "s"}."
        sim.wallFellIn?.let { out += "Siege broke the wall in round $it, switching off the traps and its 8% damage shield." }
        if (sim.wallBefore > 0 && sim.wallAfter > 0) out += "The wall held (${formatCompact(sim.wallAfter)} of ${formatCompact(sim.wallBefore)} HP left), so the traps kept firing."
        if (sim.trapsFired > 0) out += "Traps fired ${formatCompact(sim.trapsFired)} times and killed ${formatCompact(sim.trapKills)} attackers."
        if (sim.trapsBroken > 0) out += "Siege smashed ${formatCompact(sim.trapsBroken)} traps."
        val ab = sim.attBuff; val db = sim.defBuff
        if (ab.atk - db.def >= 10) out += "Attack bonuses (+${"%.0f".format(ab.atk)}%) outweighed the defenders' defence bonuses (+${"%.0f".format(db.def)}%)."
        if (db.def - ab.atk >= 10) out += "The defenders' defence bonuses (+${"%.0f".format(db.def)}%) blunted the attack (+${"%.0f".format(ab.atk)}%)."
        if (ab.dealt > 0) out += "The rally hit ${"%.0f".format(ab.dealt)}% harder."
        if (log.counterPct >= 5) out += "The attackers' troop mix countered the defenders' (+${log.counterPct}%)."
        else if (log.counterPct <= -5) out += "The defenders' troop mix countered the attackers' (${log.counterPct}%)."
        if ((d.defBefore?.values?.sum() ?: 1L) == 0L) out += "The castle had no troops at home."
        return out
    }
}
