package com.example.data

/** Something on the VIP Store shelf (mirrors cf_vip_item, supabase part 49). */
enum class VipItem(
    val key: String, val icon: String, val title: String, val blurb: String,
    val gold: Long, val minLevel: Int, private val baseDaily: Int
) {
    HOURGLASS("HOURGLASS", "⌛", "Hourglass", "One speedup hourglass.", 8_000, 1, 0),
    HOURGLASS_5("HOURGLASS_5", "⏳", "Hourglass Chest", "Five hourglasses at a discount.", 35_000, 3, 1),
    FOOD_100K("FOOD_100K", "🌾", "Granary Crate", "100,000 Food.", 15_000, 1, 3),
    TIMBER_100K("TIMBER_100K", "🪵", "Timber Crate", "100,000 Timber.", 16_000, 1, 3),
    STONE_100K("STONE_100K", "🪨", "Stone Crate", "100,000 Stone.", 18_000, 2, 3),
    SHIELD_8H("SHIELD_8H", "🛡", "Royal Ward", "8-hour Peace Shield, stacks on top of yours.", 6_000, 2, 1),
    VIP_POINTS("VIP_POINTS", "♛", "Crown Favor", "200 VIP Points toward your next level.", 20_000, 1, 1),
    FIELD_SURGEON("FIELD_SURGEON", "⛑", "Field Surgeon", "Heals up to 1,000 wounded at once.", 10_000, 5, 1),
    RECRUITS("RECRUITS", "🛡", "Levy of Footmen", "500 Infantry join your army.", 30_000, 4, 1),
    ELITE_RIDERS("ELITE_RIDERS", "🐎", "Elite Riders", "300 Cavalry join your army.", 40_000, 6, 1);

    /** Buys a day at a VIP level: Hourglasses grow with VIP (2 + level/2), the rest are fixed. */
    fun daily(vipLevel: Int): Int = if (this == HOURGLASS) 2 + maxOf(vipLevel, 1) / 2 else baseDaily

    companion object {
        fun fromKey(k: String) = entries.firstOrNull { it.key == k }
    }
}

object VipStore {
    /** Why [item] can't be bought now, or null if it can. [bought] is today's count. */
    fun blocker(e: PlayerEmpire, item: VipItem, bought: Int, nowMs: Long): String? {
        val lvl = Vip.level(e.vipPoints)
        return when {
            !Vip.active(e, nowMs) -> "VIP inactive"
            lvl < item.minLevel -> "Unlocks at VIP ${item.minLevel}"
            bought >= item.daily(lvl) -> "Sold out today"
            e.gold < item.gold -> "Need ${formatCompact(item.gold)} Gold"
            item == VipItem.FIELD_SURGEON && e.wounded.values.sum() <= 0 -> "No wounded"
            item == VipItem.SHIELD_8H && maxOf(e.shieldUntilEpochMs, nowMs) + 8 * 3_600_000L - nowMs > 30L * 24 * 3_600_000L -> "Shield is full"
            else -> null
        }
    }
}
