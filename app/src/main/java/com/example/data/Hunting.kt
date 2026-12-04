package com.example.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** A monster, rally boss or resource tile on the realm map (part 57, table world_spawns). */
@Serializable
data class WorldSpawn(
    val id: String = "",
    @SerialName("realm_id") val realmId: String = "",
    val kind: String = "MONSTER",          // MONSTER, BOSS, TILE
    val level: Int = 1,
    val zone: Int = 1,
    @SerialName("grid_x") val gridX: Int = 0,
    @SerialName("grid_y") val gridY: Int = 0,
    @SerialName("pos_x") val posX: Long = 0L,
    @SerialName("pos_y") val posY: Long = 0L,
    val resource: String? = null,
    val reserve: Long = 0L,
    val remaining: Long = 0L,
    val gatherer: String? = null,
    val power: Long = 0L,
    @SerialName("alliance_id") val allianceId: String? = null
) {
    val isMonster get() = kind == "MONSTER"
    val isBoss get() = kind == "BOSS"
    val isTile get() = kind == "TILE"

    val name: String get() = when (kind) {
        "MONSTER" -> "${Monsters.family(level)} Lv $level"
        "BOSS" -> Bosses.of(level).name
        else -> if (allianceId != null) "Alliance ${if (resource == "TIMBER") "Wood" else (resource ?: "FOOD").lowercase().replaceFirstChar { it.uppercase() }} Mine"
                else "${(resource ?: "FOOD").lowercase().replaceFirstChar { it.uppercase() }} tile Lv $level"
    }

    val resourceType: ResourceType? get() = when (resource) {
        "FOOD" -> ResourceType.FOOD; "TIMBER" -> ResourceType.TIMBER; "STONE" -> ResourceType.STONE; "GOLD" -> ResourceType.GOLD
        else -> null
    }

    /** March target type for the server. */
    val targetType: String get() = when (kind) { "MONSTER" -> "MONSTER"; "BOSS" -> "BOSS"; else -> "RTILE" }
}

/** The 1800 x 1800 grid laid over the 4200-unit realm map (1 tile = 7/3 units), centre (900, 900). Part 96: was 600. */
object RealmGrid {
    const val SIZE = 1800
    fun tileOf(units: Long): Long = Math.round(units * 3 / 7.0)
    fun unitsOf(tile: Long): Long = Math.round(tile * 7 / 3.0)
    /** Zone 4 Sovereign Center (0-120), 3 Royal Inner Ring (120-330), 2 Heartland Plains (330-600), 1 Outer Borderlands. */
    fun zone(gx: Long, gy: Long): Int {
        val d = kotlin.math.hypot((gx - 900).toDouble(), (gy - 900).toDouble())
        return when { d < 120 -> 4; d < 330 -> 3; d <= 600 -> 2; else -> 1 }
    }
    fun zoneName(z: Int) = when (z) { 4 -> "Sovereign Center"; 3 -> "Royal Inner Ring"; 2 -> "Heartland Plains"; else -> "Outer Borderlands" }
}

/** Solo monsters Lv 1-25. Same numbers as cf_monster_row (part 57). */
object Monsters {
    private val POWER = longArrayOf(2500L, 4100L, 6710L, 11000L, 18000L, 28000L, 39400L, 55500L, 78100L, 110000L, 150000L, 201000L, 268000L, 359000L, 480000L, 650000L, 844000L, 1100000L, 1420000L, 1850000L, 2400000L, 3080000L, 3950000L, 5070000L, 6500000L)
    private val XP = longArrayOf(350L, 490L, 700L, 990L, 1400L, 1800L, 2170L, 2620L, 3150L, 3800L, 4500L, 5280L, 6180L, 7250L, 8500L, 10000L, 11200L, 12600L, 14200L, 16000L, 19000L, 21600L, 24700L, 28100L, 32000L)
    private val CRATE = longArrayOf(8000L, 11600L, 16700L, 24200L, 35000L, 50000L, 64700L, 83700L, 108000L, 140000L, 180000L, 222000L, 275000L, 340000L, 420000L, 550000L, 668000L, 812000L, 987000L, 1200000L, 1600000L, 1950000L, 2370000L, 2880000L, 3500000L)
    private val SP_MIN = intArrayOf(5, 5, 5, 5, 5, 5, 5, 5, 5, 5, 15, 15, 15, 15, 15, 15, 15, 15, 15, 15, 60, 60, 60, 60, 60)
    private val SP_COUNT = intArrayOf(1, 2, 2, 3, 3, 2, 3, 4, 4, 5, 1, 2, 2, 3, 3, 2, 3, 4, 4, 5, 1, 2, 2, 3, 3)

    private fun i(level: Int) = level.coerceIn(1, 25) - 1
    fun power(level: Int) = POWER[i(level)]
    fun xp(level: Int) = XP[i(level)]
    /** Resource crate: half Food, half Wood. */
    fun crate(level: Int) = CRATE[i(level)]
    fun speedupMinutes(level: Int) = SP_MIN[i(level)]
    fun speedupCount(level: Int) = SP_COUNT[i(level)]

    /** Weak class (1.25x damage taken), rotating every level. */
    fun weakness(level: Int): TroopType = when ((level.coerceAtLeast(1) - 1) % 5) {
        0 -> TroopType.INFANTRY; 1 -> TroopType.CAVALRY; 2 -> TroopType.ARCHERS; 3 -> TroopType.MAGES; else -> TroopType.SIEGE
    }
    fun family(level: Int): String = when ((level.coerceAtLeast(1) - 1) % 5) {
        0 -> "Beast Pack"; 1 -> "Bandit Raiders"; 2 -> "Harpy Brood"; 3 -> "Iron Golem"; else -> "Fortified Outpost"
    }
    fun icon(level: Int): String = when ((level.coerceAtLeast(1) - 1) % 5) { 0 -> "🐺"; 1 -> "🗡"; 2 -> "🦅"; 3 -> "🗿"; else -> "🏯" }

    /** What a win drops in materials, as text. */
    fun materialsText(level: Int): String = when ((level.coerceIn(1, 25) - 1) / 5) {
        0 -> "1-2 Common"
        1 -> "2-3 Common + 25% Rare"
        2 -> "1-2 Rare + 15% Epic"
        3 -> "2 Rare + 35% Epic"
        else -> "1 Epic + 20% Legendary / 5% Sovereign"
    }

    /** Solo hunt stamina: 10, 8 with Monster Tracking 5 (cf_hunt_stamina). */
    fun huntStamina(e: PlayerEmpire): Int = 10 - ((e.research["MONSTER_TRACKING"] ?: 0L) * 2 / 5).toInt()

    /** Locked until the level below is beaten. */
    fun unlocked(e: PlayerEmpire, level: Int) = level <= e.monsterLevel + 1

    /** Army power against this monster: the weak class's share hits 1.25x. */
    fun attackPower(armyPower: Long, weakPower: Long): Long =
        Math.round(armyPower * (1 + 0.25 * weakPower.toDouble() / armyPower.coerceAtLeast(1L)))
}

/** Rally bosses, tiers 1-5 (cf_boss_row). */
data class Boss(val tier: Int, val name: String, val power: Long, val xp: Long, val res: Long, val speedMin: Int, val speedCount: Int,
                val mats: String, val chest: String, val recommended: String)

object Bosses {
    val ALL = listOf(
        Boss(1, "Dreadfang Alpha", 120_000, 2_500, 75_000, 5, 3, "2 Common", "Bronze", "35,000+ T1/T2"),
        Boss(2, "Cursed Warlord", 550_000, 6_000, 220_000, 15, 2, "2 Rare", "Iron", "90,000+ T2"),
        Boss(3, "Abyssal Wyrm", 2_200_000, 14_000, 650_000, 15, 4, "1 Epic", "Silver", "200,000+ T3"),
        Boss(4, "Runebound Colossus", 6_800_000, 26_000, 1_800_000, 60, 2, "2 Epic + 25% Legendary", "Gold", "375,000+ T3/T4"),
        Boss(5, "Sovereign Behemoth", 15_000_000, 45_000, 4_200_000, 60, 4, "1 Legendary + 20% Sovereign", "Sovereign", "550,000+ T4")
    )
    fun of(tier: Int) = ALL[tier.coerceIn(1, 5) - 1]
    const val LEADER_STAMINA = 20
    const val JOINER_STAMINA = 10
}

/** Resource tiles Lv 1-7 (cf_tile_reserve / cf_tile_rate). */
object Tiles {
    private val FW = longArrayOf(30000L, 75000L, 160000L, 320000L, 650000L, 1350000L, 2800000L)
    fun reserve(resource: ResourceType, level: Int): Long = Math.round(FW[level.coerceIn(1, 7) - 1] * when (resource) {
        ResourceType.STONE -> 0.45; ResourceType.GOLD -> 0.12; else -> 1.0
    })
    /** Per second before buffs: Food / Wood 16.67, Stone 7.5, Gold 2. */
    fun ratePerSec(resource: ResourceType): Double = when (resource) {
        ResourceType.STONE -> 7.5; ResourceType.GOLD -> 2.0; else -> 60_000 / 3600.0
    }
    /** Seconds at the tile to gather [amount] with [gatherPct] gathering speed. */
    fun gatherSecs(resource: ResourceType, amount: Long, gatherPct: Double): Long =
        kotlin.math.ceil(amount / (ratePerSec(resource) * (1 + gatherPct / 100.0)) - 1e-9).toLong()
}

/** Stamina: 100 max, +1 every 5 minutes, faster with VIP and Stamina Recovery (cf_stamina_now / cf_stamina_secs). */
object Stamina {
    const val MAX = 100
    const val SECS_PER_POINT = 300L
    /** Seconds per point: 300 / (1 + VIP stamina % + Stamina Recovery %). */
    fun secsPerPoint(e: PlayerEmpire, nowMs: Long): Double =
        SECS_PER_POINT / (1 + (Vip.live(e, VipPerk.STAMINA, nowMs) + TalentTree.stat(e, "stamina_regen")) / 100.0)
    /** Recovery bonus in percent (VIP + talents). */
    fun regenPct(e: PlayerEmpire, nowMs: Long): Double = Vip.live(e, VipPerk.STAMINA, nowMs) + TalentTree.stat(e, "stamina_regen")
    private fun elapsed(e: PlayerEmpire, nowMs: Long): Double = (nowMs - e.staminaAtMs).coerceAtLeast(0L) / 1000.0
    fun now(e: PlayerEmpire, nowMs: Long): Int {
        if (e.stamina >= MAX) return e.stamina.toInt()
        val gained = kotlin.math.floor(elapsed(e, nowMs) / secsPerPoint(e, nowMs)).toInt()
        return (e.stamina.toInt() + gained).coerceAtMost(MAX)
    }
    /** Seconds until the next point (0 when full). */
    fun nextInSecs(e: PlayerEmpire, nowMs: Long): Long {
        if (now(e, nowMs) >= MAX) return 0L
        val per = secsPerPoint(e, nowMs)
        return kotlin.math.ceil(per - elapsed(e, nowMs) % per).toLong().coerceAtLeast(1L)
    }
    /** Seconds until full (0 when full). */
    fun fullInSecs(e: PlayerEmpire, nowMs: Long): Long {
        val have = now(e, nowMs)
        if (have >= MAX) return 0L
        return nextInSecs(e, nowMs) + kotlin.math.ceil((MAX - have - 1) * secsPerPoint(e, nowMs)).toLong()
    }
}

/** Timed speed-ups (part 57): 5, 15 and 60 minutes. The old hourglasses are the 60-minute ones.
 *  Typed ones (part 73) work only on their own timer: BUILD, RESEARCH, TRAIN (troops and traps) or HEAL. */
object Speedups {
    val KINDS = listOf("BUILD", "RESEARCH", "TRAIN", "HEAL")
    val TYPED_MINUTES = listOf(5, 15, 60, 480)
    fun totalMinutes(e: PlayerEmpire): Long = e.speedup5 * 5 + e.speedup15 * 15 + e.speedups * 60
    /** Minutes of [kind]'s own speed-ups. */
    fun typedMinutes(e: PlayerEmpire, kind: String): Long = TYPED_MINUTES.sumOf { m -> m * (e.typedSpeedups["$kind:$m"] ?: 0L) }
    fun any(e: PlayerEmpire): Boolean = totalMinutes(e) > 0 || KINDS.any { typedMinutes(e, it) > 0 }
    fun any(e: PlayerEmpire, kind: String): Boolean = totalMinutes(e) > 0 || typedMinutes(e, kind) > 0
    fun label(e: PlayerEmpire): String = "5m×${e.speedup5}  15m×${e.speedup15}  60m×${e.speedups}" +
        KINDS.filter { typedMinutes(e, it) > 0 }.joinToString("") { "  ${kindLabel(it)} ${minsLabel(typedMinutes(e, it))}" }
    fun kindLabel(kind: String) = when (kind) { "BUILD" -> "🔨"; "RESEARCH" -> "📜"; "TRAIN" -> "⚔"; else -> "⛑" }
    private fun minsLabel(m: Long) = if (m >= 60) "${m / 60}h${if (m % 60 > 0) " ${m % 60}m" else ""}" else "${m}m"
    /** Short "⏱ 3h 20m" of everything you hold. */
    fun short(e: PlayerEmpire): String {
        val m = totalMinutes(e)
        return if (m >= 60) "${m / 60}h${if (m % 60 > 0) " ${m % 60}m" else ""}" else "${m}m"
    }

    /** Minutes cut if used on a timer with [leftSecs] to go (same order as cf_use_speedups). */
    fun cutSecs(e: PlayerEmpire, leftSecs: Long): Long {
        var l = leftSecs.coerceAtLeast(0L); var a = e.speedup5; var b = e.speedup15; var c = e.speedups; var cut = 0L
        while (l > 0) {
            when {
                l >= 3600 && c > 0 -> { c--; l -= 3600; cut += 3600 }
                l >= 900 && b > 0 -> { b--; l -= 900; cut += 900 }
                a > 0 -> { a--; l -= 300; cut += 300 }
                b > 0 -> { b--; l -= 900; cut += 900 }
                c > 0 -> { c--; l -= 3600; cut += 3600 }
                else -> break
            }
        }
        return cut
    }
}
