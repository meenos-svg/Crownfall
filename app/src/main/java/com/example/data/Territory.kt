package com.example.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** An alliance banner (part 67): claims the 5 x 5 map squares round its centre (part 140); stored as tiles on the 1800 x 1800 grid. */
@Serializable
data class TurfBanner(
    val id: String = "",
    @SerialName("alliance_id") val allianceId: String = "",
    @SerialName("realm_id") val realmId: String = "",
    val gx: Int = 0,
    val gy: Int = 0
) {
    /** Centre in map squares (6 tiles a square). */
    val squareX get() = gx / 6f
    val squareY get() = gy / 6f
    /** The map square it stands on. */
    val sqX get() = Math.floorDiv(gx, 6)
    val sqY get() = Math.floorDiv(gy, 6)
}

object Territory {
    const val BANNER_STONE = 25_000L
    const val BASE_BANNERS = 10
    /** Turf in map squares (part 140, cf_turf_owner): a banner claims 2 each way (5 x 5), a stronghold 6 (13 x 13). */
    const val BANNER_RADIUS = 2
    const val STRONGHOLD_RADIUS = 6
    /** A banner's side in map squares. */
    const val SIDE_SQUARES = (2 * BANNER_RADIUS + 1).toFloat()
    /** Map square → grid tile (centre of the square). */
    fun tileOf(square: Long) = (square * 6 + 3).toInt()
    fun covers(b: TurfBanner, squareX: Long, squareY: Long) =
        kotlin.math.abs(b.sqX - squareX) <= BANNER_RADIUS && kotlin.math.abs(b.sqY - squareY) <= BANNER_RADIUS
    /** A stronghold at map square ([cx], [cy]) covers this square. */
    fun strongholdCovers(cx: Long, cy: Long, squareX: Long, squareY: Long) =
        kotlin.math.abs(cx - squareX) <= STRONGHOLD_RADIUS && kotlin.math.abs(cy - squareY) <= STRONGHOLD_RADIUS
    /** Our turf: one of our banners or our stronghold ([strongholds] = our strongholds' squares) covers this square. */
    fun inTurf(banners: List<TurfBanner>, allianceId: String, squareX: Long, squareY: Long, strongholds: List<Pair<Long, Long>> = emptyList()) =
        allianceId.isNotBlank() && (banners.any { it.allianceId == allianceId && covers(it, squareX, squareY) } ||
            strongholds.any { (cx, cy) -> strongholdCovers(cx, cy, squareX, squareY) })
    /** Whether a new banner here would touch our land (plant_banner): once we hold any, it must. */
    fun touchesLand(banners: List<TurfBanner>, allianceId: String, squareX: Long, squareY: Long, strongholds: List<Pair<Long, Long>> = emptyList()): Boolean {
        val ours = banners.filter { it.allianceId == allianceId }
        if (ours.isEmpty() && strongholds.isEmpty()) return true
        return ours.any { kotlin.math.abs(it.sqX - squareX) <= 2 * BANNER_RADIUS + 1 && kotlin.math.abs(it.sqY - squareY) <= 2 * BANNER_RADIUS + 1 } ||
            strongholds.any { (cx, cy) -> kotlin.math.abs(cx - squareX) <= STRONGHOLD_RADIUS + BANNER_RADIUS + 1 && kotlin.math.abs(cy - squareY) <= STRONGHOLD_RADIUS + BANNER_RADIUS + 1 }
    }
    /** Militia guarding every banner; Turf Supremacy raises it (part 72). */
    const val BANNER_GUARD = 50_000L
    /** Duel points for burning a banner on Day 6 (part 70). */
    const val BURN_DUEL_POINTS = 15_000L
    /** Enemy banners whose land covers this square: any member may march on them to burn them (part 72). */
    fun rivalsAt(banners: List<TurfBanner>, allianceId: String, squareX: Long, squareY: Long): List<TurfBanner> =
        if (allianceId.isBlank()) emptyList() else banners.filter { it.allianceId != allianceId && covers(it, squareX, squareY) }
    val PERKS = listOf("+15% city output while your castle stands on your turf", "+20% gathering on your turf's tiles",
        "+10% trap ATK at home", "Homeland Harvest and Turf Supremacy techs work here", "Alliance Resource Mine: safe, endless gathering")
}
