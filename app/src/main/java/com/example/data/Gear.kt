package com.example.data

/** Gear rarities (from Iron Crown). Mirrors cf_rarity_mult in supabase/27_gear_forge.sql. */
enum class GearRarity(val title: String, val mult: Double, val color: Long) {
    UNFORGED("Unforged", 0.0, 0xFF6B7280),
    COMMON("Common", 1.0, 0xFF9CA3AF),
    RARE("Rare", 1.75, 0xFF4A9EFF),
    EPIC("Epic", 2.8, 0xFFB06BF5),
    LEGENDARY("Legendary", 4.2, 0xFFF0B44C),
    SOVEREIGN("Sovereign", 6.2, 0xFFE8534A);
}

/** The six lord gear slots. Mirrors cf_gear_def. Bonuses and power are at Common; rarity multiplies them. */
enum class GearSlot(
    val title: String, val itemName: String, val icon: String, val forgeReq: Long,
    val atkPct: Double, val defPct: Double, val siegePct: Double, val power: Long,
    val food: Long, val timber: Long, val stone: Long, val gold: Long
) {
    WEAPON("Weapon", "Sovereign War Blade", "⚔", 1, 3.0, 0.0, 0.0, 260, 0, 1800, 2200, 750),
    HELM("Helm", "Plumed Cavalier Helm", "⛑", 2, 0.0, 2.5, 0.0, 220, 0, 0, 1600, 650),
    ARMOR("Armor", "Gilded Bastion Cuirass", "🛡", 3, 0.0, 3.0, 0.0, 290, 0, 0, 2400, 900),
    BOOTS("Boots", "Dragoon Marching Boots", "🥾", 4, 2.0, 1.0, 0.0, 230, 2200, 1600, 0, 700),
    RING("Ring", "Iron Crown Signet", "💍", 5, 1.0, 0.0, 4.0, 270, 0, 0, 2000, 1200),
    TALISMAN("Talisman", "Bastion Compass Talisman", "🧿", 6, 1.5, 1.5, 0.0, 310, 0, 2600, 2200, 1400);
}

object Gear {
    fun rarity(e: PlayerEmpire, s: GearSlot): GearRarity =
        GearRarity.entries[(e.gear[s.name] ?: 0L).toInt().coerceIn(0, 5)]

    fun forgeNeeded(s: GearSlot, rarityOrdinal: Int): Long = s.forgeReq + (rarityOrdinal.coerceAtLeast(1) - 1) * 4L

    fun forgeCost(s: GearSlot, nextOrdinal: Int): ResourceCost {
        val m = Math.pow(1.65, (nextOrdinal - 1).toDouble())
        return ResourceCost(
            food = Math.round(s.food * m), timber = Math.round(s.timber * m),
            stone = Math.round(s.stone * m), gold = Math.round(s.gold * m)
        )
    }

    fun attackPct(e: PlayerEmpire): Double = GearSlot.entries.sumOf { it.atkPct * rarity(e, it).mult }
    fun defensePct(e: PlayerEmpire): Double = GearSlot.entries.sumOf { it.defPct * rarity(e, it).mult }
    fun siegePct(e: PlayerEmpire): Double = GearSlot.entries.sumOf { it.siegePct * rarity(e, it).mult }
    fun power(e: PlayerEmpire): Long = Math.round(GearSlot.entries.sumOf { it.power * rarity(e, it).mult })

    /** Short bonus line for a slot at a rarity, e.g. "+5.3% attack • +7% vs strongholds". */
    fun describe(s: GearSlot, r: GearRarity): String = buildList {
        val m = if (r == GearRarity.UNFORGED) 1.0 else r.mult
        fun f(v: Double) = "%.1f".format(v * m).removeSuffix(".0")
        if (s.atkPct > 0) add("+${f(s.atkPct)}% attack")
        if (s.defPct > 0) add("+${f(s.defPct)}% defence")
        if (s.siegePct > 0) add("+${f(s.siegePct)}% vs strongholds")
    }.joinToString(" • ")

    fun forgeBlocker(e: PlayerEmpire, s: GearSlot): String? {
        val cur = rarity(e, s).ordinal
        if (cur >= 5) return "Sovereign is the highest rarity"
        val need = forgeNeeded(s, cur + 1)
        if (e.forgeLevel < need) return "Needs Forge Lv $need"
        if (!forgeCost(s, cur + 1).canAfford(e)) return "Not enough resources"
        return null
    }
}
