package com.example.data

/** Bag resource crates (part 64, cf_crate_sizes / unpack_for). */
object Bag {
    val RESOURCES = listOf("food", "timber", "stone", "gold")
    fun sizes(res: String): List<Long> = when (res) {
        "food", "timber" -> listOf(1_000, 10_000, 50_000, 150_000, 500_000, 2_000_000)
        "stone" -> listOf(500, 5_000, 25_000, 75_000, 250_000, 1_000_000)
        "gold" -> listOf(200, 2_000, 10_000, 30_000, 100_000, 500_000)
        else -> emptyList()
    }
    fun label(res: String) = when (res) { "timber" -> "Wood"; else -> res.replaceFirstChar { it.uppercase() } }
    fun icon(res: String) = when (res) { "food" -> "🌾"; "timber" -> "🪵"; "stone" -> "🪨"; else -> "🪙" }

    fun count(e: PlayerEmpire, res: String, size: Long): Long = e.bag["$res:$size"] ?: 0L
    fun total(e: PlayerEmpire, res: String): Long = sizes(res).sumOf { it * count(e, res, it) }
    fun crates(e: PlayerEmpire): Long = e.bag.values.sum()

    private fun loose(e: PlayerEmpire, res: String) = when (res) { "food" -> e.food; "timber" -> e.timber; "stone" -> e.stone; else -> e.gold }
    private fun need(c: ResourceCost, res: String) = when (res) { "food" -> c.food; "timber" -> c.timber; "stone" -> c.stone; else -> c.gold }

    /** True when loose resources plus the bag cover [c] (and loose alone don't). */
    fun canUnpackFor(e: PlayerEmpire, c: ResourceCost): Boolean =
        !c.canAfford(e) && RESOURCES.all { loose(e, it) + total(e, it) >= need(c, it) }

    /** What's missing per resource, for the confirmation text. */
    fun missing(e: PlayerEmpire, c: ResourceCost): Map<String, Long> =
        RESOURCES.associateWith { (need(c, it) - loose(e, it)).coerceAtLeast(0) }.filterValues { it > 0 }
}
