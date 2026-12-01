package com.example.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull

/** One thing a scout report can reveal, and the Watchtower level that reveals it. */
data class ScoutTier(val level: Long, val label: String)

/** Scouting rules. Mirrors scout_castle in supabase/23_watchtower.sql. */
object Scouting {
    /** What each intel tier reveals (part 59). */
    val TIERS = listOf(
        ScoutTier(1, "Resources open to plunder (above the Storehouse)"),
        ScoutTier(4, "Rough army and trap count (±25%)"),
        ScoutTier(8, "Wall HP, trap classes, garrison heroes"),
        ScoutTier(12, "Troops by class"),
        ScoutTier(16, "Exact troops and tiers, traps, reinforcements"),
        ScoutTier(20, "Wounded and war buffs"),
        ScoutTier(24, "Full ledger: ATK / DEF / HP by class, buildings and research")
    )

    /** 1,000 Gold at Castle 1 up to 25,000 at Castle 25. */
    fun cost(targetKeepLevel: Long): Long = 1000L * targetKeepLevel.coerceIn(1L, 25L)

    fun scoutScore(tower: Long, reconPct: Double): Double = tower * (1 + reconPct / 100)
    fun antiScoutScore(tower: Long, reconPct: Double): Double = tower * (1 + reconPct / 100 + tower / 100.0)
    /** 0 = the scouts are caught; otherwise the intel tier 1..25. */
    fun intelTier(myTower: Long, myRecon: Double, theirTower: Long, theirRecon: Double): Long {
        val a = scoutScore(myTower, myRecon); val d = antiScoutScore(theirTower, theirRecon)
        if (a < d - 8) return 0L
        return (myTower - maxOf(0L, kotlin.math.floor((d - a) / 2).toLong())).coerceIn(1L, 25L)
    }
    /** Old rule kept for the tower screen: a taller enemy tower costs 1 level per 2. */
    fun intelLevel(myTower: Long, theirTower: Long): Long = intelTier(myTower, 0.0, theirTower, 0.0).coerceAtLeast(1L)

    fun nextTier(level: Long): ScoutTier? = TIERS.firstOrNull { it.level > level }
}

@Serializable
data class ScoutReport(
    val id: String = "",
    @SerialName("scout_id") val scoutId: String? = null,
    @SerialName("scout_name") val scoutName: String = "",
    @SerialName("target_id") val targetId: String? = null,
    @SerialName("target_name") val targetName: String = "",
    @SerialName("intel_level") val intelLevel: Int = 1,
    val report: JsonObject = JsonObject(emptyMap()),
    @SerialName("created_at") val createdAt: String? = null
) {
    val createdAtMs: Long get() = createdAt.toEpochMs()

    private fun num(o: JsonObject?, k: String): Long? = (o?.get(k) as? JsonPrimitive)?.longOrNull
    private fun obj(k: String): JsonObject? = report[k] as? JsonObject
    private fun flag(k: String): Boolean = (report[k] as? JsonPrimitive)?.booleanOrNull == true

    val keepLevel: Long get() = num(report, "keep") ?: 0L
    val power: Long get() = num(report, "power") ?: 0L
    val allianceTag: String get() = (report["tag"] as? JsonPrimitive)?.contentOrNull.orEmpty()
    val coordX: Long get() = num(report, "x") ?: 0L
    val coordY: Long get() = num(report, "y") ?: 0L

    /** Resources in the target's vaults (null if the tower was too low to see). */
    val resources: Map<ResourceType, Long>? get() = obj("res")?.let { r ->
        mapOf(
            ResourceType.FOOD to (num(r, "food") ?: 0L),
            ResourceType.TIMBER to (num(r, "timber") ?: 0L),
            ResourceType.STONE to (num(r, "stone") ?: 0L),
            ResourceType.GOLD to (num(r, "gold") ?: 0L)
        )
    }
    val exactResources: Boolean get() = flag("exact_res")
    val armySize: Long? get() = num(report, "army")
    val troops: Map<TroopType, Long>? get() = obj("troops")?.let { t ->
        TroopType.entries.associateWith { num(t, it.firestoreField) ?: 0L }
    }
    val exactTroops: Boolean get() = flag("exact_troops")
    val buildings: Map<BuildingType, Long>? get() = obj("buildings")?.let { b ->
        BuildingType.entries.mapNotNull { bt -> num(b, bt.name)?.let { bt to it } }.toMap()
    }
    val research: Map<ResearchType, Long>? get() = obj("research")?.let { r ->
        ResearchType.entries.associateWith { num(r, it.name) ?: 0L }
    }
    /** Part 59 fields. */
    val failed: Boolean get() = flag("failed")
    val failReason: String get() = (report["why"] as? JsonPrimitive)?.contentOrNull.orEmpty()
    val trapsTotal: Long? get() = num(report, "traps_total")
    val wallHp: Long? get() = num(obj("wall"), "hp")
    val wallMax: Long? get() = num(obj("wall"), "max")
    val trapClasses: List<String>? get() = (report["trap_classes"] as? kotlinx.serialization.json.JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
    val heroes: List<String>? get() = (report["heroes"] as? kotlinx.serialization.json.JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
    val reinforcements: Long? get() = num(report, "reinforcements")
    val wounded: Long? get() = num(report, "wounded")
    val frenzy: Boolean get() = (obj("buffs")?.get("frenzy") as? JsonPrimitive)?.booleanOrNull == true
    val traps: Map<String, Long>? get() = obj("traps")?.mapNotNull { (k, v) -> (v as? JsonPrimitive)?.longOrNull?.let { k to it } }?.toMap()
    val tiers: Map<String, Long>? get() = obj("tiers")?.mapNotNull { (k, v) -> (v as? JsonPrimitive)?.longOrNull?.let { k to it } }?.toMap()
    /** class -> (atk, def, hp) final %. */
    val ledger: Map<String, Triple<Double, Double, Double>>? get() = obj("ledger")?.mapNotNull { (k, v) ->
        val o = v as? JsonObject ?: return@mapNotNull null
        fun d(x: String) = (o[x] as? JsonPrimitive)?.contentOrNull?.toDoubleOrNull() ?: 0.0
        k to Triple(d("atk"), d("def"), d("hp"))
    }?.toMap()

    /** Lv 24 (part 80): building levels, and research (levels in all, power, the 6 highest). */
    val buildings: Map<BuildingType, Long>? get() = obj("buildings")?.mapNotNull { (k, v) ->
        BuildingType.fromRaw(k)?.let { b -> (v as? JsonPrimitive)?.longOrNull?.let { b to it } } }?.toMap()
    val researchLevels: Long? get() = num(obj("research"), "levels")
    val researchPower: Long? get() = num(obj("research"), "power")
    val topResearch: List<Pair<String, Long>> get() = (obj("research")?.get("top") as? kotlinx.serialization.json.JsonArray).orEmpty().mapNotNull { el ->
        val o = el as? JsonObject ?: return@mapNotNull null
        ((o["title"] as? JsonPrimitive)?.contentOrNull ?: return@mapNotNull null) to ((o["level"] as? JsonPrimitive)?.longOrNull ?: 0L)
    }

    val activity: ScoutActivity? get() = obj("activity")?.let { a ->
        fun s(k: String): String? = (a[k] as? JsonPrimitive)?.contentOrNull
        ScoutActivity(
            building = s("build")?.let { BuildingType.fromRaw(it) },
            training = s("train")?.let { k -> TroopType.entries.firstOrNull { it.name == k } },
            trainingQty = num(a, "train_qty") ?: 0L,
            research = ResearchType.fromRaw(s("research")),
            hourglasses = num(a, "speedups") ?: 0L
        )
    }
}

data class ScoutActivity(
    val building: BuildingType?,
    val training: TroopType?,
    val trainingQty: Long,
    val research: ResearchType?,
    val hourglasses: Long
)
