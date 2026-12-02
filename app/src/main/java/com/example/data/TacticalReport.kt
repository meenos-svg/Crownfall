package com.example.data

import kotlin.math.roundToLong

/**
 * The 4-tab tactical battle report (part 110), built from a battle log's round-by-round story (parts 108-110).
 * Everything here comes from the engine's numbers; nothing is invented. Older reports without per-stack data give null.
 */
enum class RowClass(val label: String, val icon: String) {
    WALL_TRAPS("Traps", "🪤"), INFANTRY("Infantry", "🛡"), CAVALRY("Cavalry", "🐎"), MAGE("Mage", "🔮"), RANGED("Ranged", "🏹"), SIEGE("Siege", "💣");

    /** Row in the battle queue, front (0) to back (5). */
    val row: Int get() = ordinal

    companion object {
        fun of(t: TroopType): RowClass = when (t) {
            TroopType.INFANTRY, TroopType.PIKEMEN -> INFANTRY
            TroopType.CAVALRY -> CAVALRY
            TroopType.MAGES -> MAGE
            TroopType.ARCHERS -> RANGED
            TroopType.SIEGE -> SIEGE
        }
        fun ofRow(row: Int): RowClass = entries[row.coerceIn(0, 5)]
    }
}

enum class Side { ATTACKER, DEFENDER }

data class SideSummary(
    val side: Side, val lordName: String, val allianceTag: String,
    val initial: Long, val surviving: Long, val wounded: Long, val dead: Long, val powerLost: Long
)

data class TacticalHighlights(
    val attackerFrontlineCollapseRound: Int?,
    val defenderFrontlineCollapseRound: Int?,
    val attackerOverkillAbsorbed: Long,
    val defenderOverkillAbsorbed: Long,
    val attackerSpilloverSuffered: Long,
    val defenderSpilloverSuffered: Long,
    /** (attacker, defender) */
    val cavalryFlankKills: Pair<Long, Long>,
    val mageArmorPierceBonusDamage: Pair<Long, Long>,
    val mageCleaveDamage: Pair<Long, Long>,
    val siegeBacklineKills: Pair<Long, Long>,
    val trapsSmashed: Long
)

data class StackReport(
    val side: Side, val rowOrder: Int, val troopClass: RowClass, val type: TroopType, val tier: Int,
    val initialCount: Long, val survivingCount: Long, val woundedCount: Long, val deadCount: Long,
    val killsDealt: Long, val damageDealt: Long, val damageTaken: Long, val overkillAbsorbed: Long,
    val wasTrampledMicroLayer: Boolean, val collapsedAtRound: Int?,
    /** Troops standing after each round 1..N (empty for reports before part 110). */
    val aliveByRound: List<Long>
) {
    val fallen: Long get() = initialCount - survivingCount
    val untouched: Boolean get() = fallen == 0L
}

enum class RoundEventKind { FRONTLINE_HOLD, STACK_WIPED_ABSORBED, MICRO_LAYER_TRAMPLED, CAV_FLANK_STRIKE, MAGE_CLEAVE, SIEGE_VOLLEY }

/** A structured event: who did it ([by]) and a headline number. */
data class RoundEventTag(val kind: RoundEventKind, val by: Side, val value: Long = 0L)

data class RoundSnapshot(
    val round: Int,
    /** Rows 0..5, remaining share of each row's starting count (0..1); -1 where the side has nothing in that row. */
    val attackerRowHPPercent: FloatArray,
    val defenderRowHPPercent: FloatArray,
    val keyEvents: List<RoundEventTag>,
    /** 3-6 short lines for the combat feed. */
    val feed: List<String>
)

/** Each side's combined bonus for one stat and class, in percent. */
data class BuffLine(val label: String, val attacker: Double, val defender: Double)

data class TacticalReport(
    val winner: Side,
    val roundsFought: Int,
    val battleType: String,
    val attackerSummary: SideSummary,
    val defenderSummary: SideSummary,
    val tacticalHighlights: TacticalHighlights,
    /** Row 0 -> Row 5, T1 -> T4; attacker's then defender's. */
    val stackReports: List<StackReport>,
    val roundLogs: List<RoundSnapshot>,
    val thresholds: Pair<Long, Long>,
    val trapsStart: Long,
    val trapsLeftByRound: List<Long>,
    val buffs: List<BuffLine>,
    val marchSize: Pair<Long, Long>,
    val trapAtk: Double,
    /** Part 117: each alliance-tech percent either side fought with. */
    val allianceTech: List<BuffLine> = emptyList()
) {
    fun stacks(side: Side) = stackReports.filter { it.side == side }
    fun summary(side: Side) = if (side == Side.ATTACKER) attackerSummary else defenderSummary
    fun overkill(side: Side) = if (side == Side.ATTACKER) tacticalHighlights.attackerOverkillAbsorbed else tacticalHighlights.defenderOverkillAbsorbed
    fun spill(side: Side) = if (side == Side.ATTACKER) tacticalHighlights.attackerSpilloverSuffered else tacticalHighlights.defenderSpilloverSuffered
    fun frontCollapse(side: Side) = if (side == Side.ATTACKER) tacticalHighlights.attackerFrontlineCollapseRound else tacticalHighlights.defenderFrontlineCollapseRound

    /** Remaining share of a row after [round] (0 = the start). -1 when the side had nothing in that row. */
    fun rowShare(side: Side, row: Int, round: Int): Float {
        if (round <= 0) return if (row == 0) (if (side == Side.DEFENDER && trapsStart > 0) 1f else -1f)
            else if (stacks(side).any { it.rowOrder == row }) 1f else -1f
        val snap = roundLogs.getOrNull(round - 1) ?: return -1f
        return (if (side == Side.ATTACKER) snap.attackerRowHPPercent else snap.defenderRowHPPercent)[row]
    }

    /** The round a row first hit 0, or null if it held (or the side had none). */
    fun rowCollapse(side: Side, row: Int): Int? = roundLogs.firstOrNull { s ->
        (if (side == Side.ATTACKER) s.attackerRowHPPercent else s.defenderRowHPPercent)[row] == 0f
    }?.round

    /** 1-2 rule-based insights for [me] (who is reading). */
    fun insights(me: Side): List<String> {
        val foe = if (me == Side.ATTACKER) Side.DEFENDER else Side.ATTACKER
        val h = tacticalHighlights
        fun pick(p: Pair<Long, Long>, s: Side) = if (s == Side.ATTACKER) p.first else p.second
        val out = mutableListOf<String>()
        stacks(me).firstOrNull { it.wasTrampledMicroLayer }?.let { st ->
            val behind = stacks(me).firstOrNull { it.rowOrder >= st.rowOrder && it !== st && (it.rowOrder > st.rowOrder || it.tier > st.tier) }
            out += "Your ${st.initialCount}-troop T${st.tier} ${st.troopClass.label} layer was trampled in round ${st.collapsedAtRound ?: 1}: " +
                "${formatTactical(spill(me))} overkill bled into ${behind?.let { "your T${it.tier} ${it.troopClass.label}" } ?: "your backline"}. Merge it into a bigger layer or leave it home."
        }
        pick(h.cavalryFlankKills, foe).takeIf { it > 0 }?.let {
            out += "Enemy cavalry flank charges cut down ${formatTactical(it)} of your troops in rounds 1-3, past your front line."
        }
        stacks(me).filter { it.overkillAbsorbed > 0 && it.collapsedAtRound != null }.maxByOrNull { it.overkillAbsorbed }?.let { st ->
            val saved = stacks(me).filter { it.rowOrder == st.rowOrder && it.tier > st.tier }.sumOf { it.survivingCount }
            out += "Your T${st.tier} ${st.troopClass.label} layer fell in round ${st.collapsedAtRound} and nullified ${formatTactical(st.overkillAbsorbed)} overkill" +
                (if (saved > 0) ", sparing ${"%,d".format(saved)} troops behind it." else ".")
        }
        frontCollapse(foe)?.let { out += "The enemy front line collapsed in round $it, opening their mages and ranged to direct fire." }
        frontCollapse(me)?.let { out += "Your front line collapsed in round $it: bring a thicker infantry layer next time." }
        val mageDmg = stacks(me).filter { it.troopClass == RowClass.MAGE }.sumOf { it.damageDealt }
        val allDmg = stacks(me).sumOf { it.damageDealt }
        if (allDmg > 0 && mageDmg * 2 > allDmg) out += "Your mages dealt ${mageDmg * 100 / allDmg}% of your damage (${formatTactical(pick(h.mageArmorPierceBonusDamage, me))} of it through armour)."
        if (out.isEmpty()) out += if (winner == me) "A clean fight: your layers held their order to the end." else "The enemy simply had more strength in every row."
        return out.take(2)
    }

    companion object {
        /** Builds the report, or null for older battles without per-stack data. */
        fun from(log: BattleLog): TacticalReport? {
            val d = BattleDetails(log.details)
            val sim = d.sim ?: return null
            val raw = sim.stacks
            if (raw.isEmpty()) return null
            val rounds = sim.rounds
            val n = sim.roundsFought.coerceAtLeast(rounds.size)
            val th = sim.thresholds ?: (250L to 250L)
            val extra = SimExtras.of(log)

            // per stack: alive after each round, collapse round, trampled
            val idx = raw.indices
            val alive = idx.map { i -> rounds.map { it.stackAlive.getOrNull(i) ?: -1L }.takeIf { l -> l.none { it < 0 } } ?: emptyList() }
            val hosp = sim.attCasualties(d.attSent).let { it.hospital + it.slight } to sim.defCasualties(d.defBefore).let { it.hospital + it.slight }
            val fallenSide = raw.filter { it.attacker }.sumOf { it.dead } to raw.filter { !it.attacker }.sumOf { it.dead }
            val reports = idx.map { i ->
                val st = raw[i]; val side = if (st.attacker) Side.ATTACKER else Side.DEFENDER
                val cls = RowClass.of(st.type)
                val collapsed = if (st.left > 0) null else alive[i].indexOfFirst { it == 0L }.takeIf { it >= 0 }?.plus(1)
                    ?: if (alive[i].isEmpty()) null else n
                val wSide = if (st.attacker) hosp.first else hosp.second
                val fSide = if (st.attacker) fallenSide.first else fallenSide.second
                val wounded = if (fSide > 0) (wSide.toDouble() * st.dead / fSide).roundToLong().coerceIn(0L, st.dead) else 0L
                StackReport(side, cls.row, cls, st.type, st.tier, st.start, st.left, wounded, st.dead - wounded, st.kills,
                    extra.dealt.getOrElse(i) { 0L }, extra.taken.getOrElse(i) { 0L }, st.soaked,
                    // part 111: judged by the troops standing as the round it fell began
                    wasTrampledMicroLayer = st.left == 0L && (collapsed?.let { c -> if (c <= 1) st.start else alive[i].getOrNull(c - 2) } ?: st.start) <
                        (if (st.attacker) th.first else th.second),
                    collapsedAtRound = collapsed, aliveByRound = alive[i])
            }
            val ordered = reports.sortedWith(compareBy({ it.side }, { it.rowOrder }, { it.tier }))

            val trapsLeft = rounds.mapIndexed { r, rd -> rd.trapsLeft ?: (sim.trapsStart - rounds.take(r + 1).sumOf { it.trapsBroken }).coerceAtLeast(0L) }
            fun rowShares(side: Side, r: Int): FloatArray = FloatArray(6) { row ->
                if (row == 0) {
                    if (side == Side.DEFENDER && sim.trapsStart > 0) trapsLeft.getOrElse(r) { 0L }.toFloat() / sim.trapsStart else -1f
                } else {
                    val inRow = reports.filter { it.side == side && it.rowOrder == row }
                    val start = inRow.sumOf { it.initialCount }
                    if (start == 0L) -1f
                    else if (inRow.any { it.aliveByRound.isEmpty() }) (if (r == rounds.lastIndex) inRow.sumOf { it.survivingCount }.toFloat() / start else 1f)
                    else inRow.sumOf { st -> st.aliveByRound.getOrElse(r) { st.survivingCount } }.toFloat() / start
                }
            }
            val snaps = rounds.mapIndexed { r, rd ->
                val tags = mutableListOf<RoundEventTag>()
                val feed = mutableListOf<String>()
                rd.events.forEach { e ->
                    val by = if (e.attacker) Side.ATTACKER else Side.DEFENDER
                    when (e.kind) {
                        SimEventKind.FLANK -> tags += RoundEventTag(RoundEventKind.CAV_FLANK_STRIKE, by, e.damage)
                        SimEventKind.MAGE -> if (e.cleave > 0) tags += RoundEventTag(RoundEventKind.MAGE_CLEAVE, by, e.cleave)
                        SimEventKind.SIEGE -> tags += RoundEventTag(RoundEventKind.SIEGE_VOLLEY, by, e.damage)
                        SimEventKind.BREACH -> if (e.traps > 0 || e.wall > 0) tags += RoundEventTag(RoundEventKind.SIEGE_VOLLEY, by, e.traps)
                        // the shield event names the side that soaked
                        SimEventKind.SHIELD -> tags += RoundEventTag(RoundEventKind.STACK_WIPED_ABSORBED, by, e.soaked)
                        else -> {}
                    }
                    if (e.text.isNotBlank()) feed += e.text
                }
                reports.filter { it.wasTrampledMicroLayer && it.collapsedAtRound == r + 1 }.forEach {
                    tags += RoundEventTag(RoundEventKind.MICRO_LAYER_TRAMPLED, it.side, it.initialCount)
                    feed.add(0, "${if (it.side == Side.ATTACKER) "Attacking" else "Defending"} ${it.initialCount}-troop T${it.tier} ${it.troopClass.label} layer trampled: 85% of the overkill went through")
                }
                reports.filter { !it.wasTrampledMicroLayer && it.collapsedAtRound == r + 1 && it.aliveByRound.isNotEmpty() }.forEach {
                    feed += "${if (it.side == Side.ATTACKER) "Attacking" else "Defending"} T${it.tier} ${it.troopClass.label} wiped out" +
                        if (it.overkillAbsorbed > 0) " (ate ${formatTactical(it.overkillAbsorbed)} overkill)" else ""
                }
                Side.entries.forEach { s -> if (rowShares(s, r)[1] > 0f) tags += RoundEventTag(RoundEventKind.FRONTLINE_HOLD, s) }
                RoundSnapshot(rd.round, rowShares(Side.ATTACKER, r), rowShares(Side.DEFENDER, r), tags, feed.distinct().take(6))
            }

            fun frontCollapse(side: Side): Int? {
                if (reports.none { it.side == side && it.rowOrder == 1 }) return null
                return snaps.firstOrNull { (if (side == Side.ATTACKER) it.attackerRowHPPercent else it.defenderRowHPPercent)[1] == 0f }?.round
            }
            fun ev(kind: SimEventKind, att: Boolean, f: (SimEvent) -> Long) = rounds.sumOf { r -> r.events.filter { it.kind == kind && it.attacker == att }.sumOf(f) }

            val high = TacticalHighlights(
                frontCollapse(Side.ATTACKER), frontCollapse(Side.DEFENDER),
                reports.filter { it.side == Side.ATTACKER }.sumOf { it.overkillAbsorbed },
                reports.filter { it.side == Side.DEFENDER }.sumOf { it.overkillAbsorbed },
                extra.spill.first, extra.spill.second,
                extra.flankKills,
                ev(SimEventKind.MAGE, true) { it.pierce } to ev(SimEventKind.MAGE, false) { it.pierce },
                ev(SimEventKind.MAGE, true) { it.cleave } to ev(SimEventKind.MAGE, false) { it.cleave },
                extra.backlineKills,
                sim.trapsBroken
            )

            fun side(s: Side): SideSummary {
                val st = reports.filter { it.side == s }
                val power = st.sumOf { it.fallen * TroopRoster.of(it.type, it.tier).power }
                return if (s == Side.ATTACKER) SideSummary(s, log.attackerName, log.attackerTag, st.sumOf { it.initialCount }, st.sumOf { it.survivingCount },
                    st.sumOf { it.woundedCount }, st.sumOf { it.deadCount }, power)
                else SideSummary(s, log.defenderName, log.defenderTag, st.sumOf { it.initialCount }, st.sumOf { it.survivingCount },
                    st.sumOf { it.woundedCount }, st.sumOf { it.deadCount }, power)
            }

            val classes = listOf(TroopType.INFANTRY, TroopType.CAVALRY, TroopType.MAGES, TroopType.ARCHERS, TroopType.SIEGE)
            val buffs = buildList {
                classes.forEach { t ->
                    val c = RowClass.of(t).label
                    add(BuffLine("$c ATK", sim.classBuff(true, "atk", t), sim.classBuff(false, "atk", t)))
                    add(BuffLine("$c DEF", sim.classBuff(true, "def", t), sim.classBuff(false, "def", t)))
                    add(BuffLine("$c HP", sim.classBuff(true, "hp", t), sim.classBuff(false, "hp", t)))
                }
            }
            val winner = if (log.attackerWon) Side.ATTACKER else Side.DEFENDER
            return TacticalReport(winner, n, battleTypeOf(d.target, log.battleType), side(Side.ATTACKER), side(Side.DEFENDER), high, ordered, snaps,
                th, sim.trapsStart, trapsLeft, buffs,
                reports.filter { it.side == Side.ATTACKER }.sumOf { it.initialCount } to reports.filter { it.side == Side.DEFENDER }.sumOf { it.initialCount },
                sim.trapBuff, allianceTechLines(d.attAtech, d.defAtech))
        }

        /** Alliance-tech percent stats, both sides, in tree order. */
        fun allianceTechLines(a: Map<String, Double>, d: Map<String, Double>): List<BuffLine> {
            val order = AllianceTechConfig.NODES.flatMap { it.stats.keys }.distinct()
            return (a.keys + d.keys).distinct().filter { AllianceStats.isPercent(it) }.sortedBy { order.indexOf(it).let { i -> if (i < 0) 999 else i } }
                .map { BuffLine(AllianceStats.label(it), a[it] ?: 0.0, d[it] ?: 0.0) }
        }

        fun battleTypeOf(target: String, type: String): String = when {
            target.equals("KINGDOM", true) || type.equals("RALLY", true) && target.isBlank() -> "Castle Siege"
            listOf("TILE", "RESOURCE", "GATHER").any { target.contains(it, true) || type.contains(it, true) } -> "Resource Tile"
            else -> "Field Clash"
        }
    }
}

/** Part 110 fields read straight from details.sim. */
private class SimExtras(val dealt: List<Long>, val taken: List<Long>, val spill: Pair<Long, Long>,
                        val flankKills: Pair<Long, Long>, val backlineKills: Pair<Long, Long>) {
    companion object {
        fun of(log: BattleLog): SimExtras {
            val sim = log.details["sim"] as? kotlinx.serialization.json.JsonObject
            fun pair(k: String): Pair<Long, Long> = (sim?.get(k) as? kotlinx.serialization.json.JsonArray)?.let { a ->
                fun v(i: Int) = (a.getOrNull(i) as? kotlinx.serialization.json.JsonPrimitive)?.content?.toDoubleOrNull()?.toLong() ?: 0L
                v(0) to v(1)
            } ?: (0L to 0L)
            val stacks = (sim?.get("stacks") as? kotlinx.serialization.json.JsonArray).orEmpty()
            fun col(k: String) = stacks.map { ((it as? kotlinx.serialization.json.JsonObject)?.get(k) as? kotlinx.serialization.json.JsonPrimitive)?.content?.toDoubleOrNull()?.toLong() ?: 0L }
            return SimExtras(col("dealt"), col("taken"), pair("spill"), pair("flank_kills"), pair("backline_kills"))
        }
    }
}

/** 1.42M, 385.4K, 950 (the tactical report's number style). */
fun formatTactical(v: Long): String {
    val a = kotlin.math.abs(v); val sign = if (v < 0) "-" else ""
    return sign + when {
        a >= 1_000_000_000L -> String.format("%.2fB", a / 1e9)
        a >= 1_000_000L -> String.format("%.2fM", a / 1e6)
        a >= 1_000L -> String.format("%.1fK", a / 1e3)
        else -> a.toString()
    }
}
