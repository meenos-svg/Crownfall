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
    val TIERS = listOf(
        ScoutTier(1, "Keep level, power, alliance"),
        ScoutTier(3, "Rough resources"),
        ScoutTier(5, "Exact resources"),
        ScoutTier(7, "Rough army size"),
        ScoutTier(10, "Rough troops by type"),
        ScoutTier(13, "Exact troops"),
        ScoutTier(16, "Building levels"),
        ScoutTier(19, "Research levels"),
        ScoutTier(22, "What they're building, training and researching")
    )

    fun cost(targetKeepLevel: Long): Long = 25L * targetKeepLevel.coerceAtLeast(1L)

    /** Intel you get against a castle: a taller enemy tower costs you 1 level per 2 levels it is above yours. */
    fun intelLevel(myTower: Long, theirTower: Long): Long =
        (myTower - ((theirTower - myTower).coerceAtLeast(0L) / 2)).coerceAtLeast(1L)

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
