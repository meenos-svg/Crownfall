package com.example.data

/** How a Fast / Faster Pace will be paid (server speedup_march, part 119): a bag item, then 60m speed-ups, then Gems. */
object MarchPace {
    const val FAST_GEMS = 150L
    const val FASTER_GEMS = 300L

    sealed class Pay(val label: String) {
        class Item(val key: String, val owned: Long) : Pay("Use")
        class Speedups(val n: Long) : Pay("Use")
        class Gems(val gems: Long) : Pay("💎 $gems")
    }

    fun items(faster: Boolean): List<String> = if (faster) listOf("FASTER_PACE") else listOf("FAST_PACE", "MARCH_RECALL")

    /** What the next tap spends, or null when nothing can pay for it. */
    fun pay(e: PlayerEmpire, faster: Boolean): Pay? {
        items(faster).forEach { k -> val n = e.items[k] ?: 0L; if (n > 0) return Pay.Item(k, n) }
        val hg = if (faster) 2L else 1L
        if (e.speedups >= hg) return Pay.Speedups(hg)
        val g = if (faster) FASTER_GEMS else FAST_GEMS
        return if (e.gems >= g) Pay.Gems(g) else null
    }

    /** The line under the icon: what you own that this pace can use. */
    fun owned(e: PlayerEmpire, faster: Boolean): String {
        val n = items(faster).sumOf { e.items[it] ?: 0L }
        return when {
            n > 0 -> "Owned: $n"
            e.speedups >= (if (faster) 2L else 1L) -> "⌛ ${if (faster) 2 else 1} of ${e.speedups}"
            else -> "💎 ${if (faster) FASTER_GEMS else FAST_GEMS}"
        }
    }
}
