package com.example.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** An alliance banner (part 67): claims the 9 x 9 tiles round its centre on the 1800 x 1800 grid. */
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
}

object Territory {
    const val BANNER_STONE = 25_000L
    const val BASE_BANNERS = 10
    /** A banner's side in map squares: 9 tiles / 6. */
    const val SIDE_SQUARES = 1.5f
    /** Map square → grid tile (centre of the square). */
    fun tileOf(square: Long) = (square * 6 + 3).toInt()
    fun covers(b: TurfBanner, squareX: Long, squareY: Long) =
        kotlin.math.abs(b.gx - tileOf(squareX)) <= 4 && kotlin.math.abs(b.gy - tileOf(squareY)) <= 4
    fun inTurf(banners: List<TurfBanner>, allianceId: String, squareX: Long, squareY: Long) =
        allianceId.isNotBlank() && banners.any { it.allianceId == allianceId && covers(it, squareX, squareY) }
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
