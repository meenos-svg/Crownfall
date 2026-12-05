package com.example.data

/** Gem Shop items (gem_shop_buy, supabase part 61). Prices in Gems. */
enum class GemItem(
    val icon: String, val title: String, val blurb: String, val gems: Long,
    val section: String, val usedFrom: String? = null, val honor: Long? = null
) {
    SHIELD_8H("🛡", "8-Hour Peace Shield", "Blocks scouts and attacks for 8 h. Not during War Frenzy.", 500, "Protection", honor = 25_000),
    SHIELD_24H("🛡", "24-Hour Peace Shield", "Blocks scouts and attacks for 24 h.", 1_200, "Protection", honor = 60_000),
    SHIELD_3D("🛡", "3-Day Peace Shield", "Blocks scouts and attacks for 72 h.", 3_000, "Protection"),
    CLOAK_24H("🌫", "Anti-Scout Cloak", "Enemy scouts learn nothing for 24 h. War Frenzy doesn't break it.", 600, "Protection", honor = 30_000),
    WAR_HORN_4H("📯", "War Horn (4 h)", "+10% ATK for all troops. Doesn't stack with itself.", 300, "War buffs", honor = 15_000),
    WAR_HORN_12H("📯", "War Horn (12 h)", "+10% ATK for all troops for 12 h.", 750, "War buffs"),
    IRON_WARD_4H("🔰", "Iron Ward (4 h)", "+10% DEF for all troops. Doesn't stack with itself.", 300, "War buffs", honor = 15_000),
    IRON_WARD_12H("🔰", "Iron Ward (12 h)", "+10% DEF for all troops for 12 h.", 750, "War buffs"),
    TELEPORT_RANDOM("🌀", "Random Teleport", "Moves your castle to random open ground in the outer zones (1–2). Everything must be home.", 400, "Teleports", honor = 20_000),
    TELEPORT_TERRITORY("🏰", "Territory Teleport", "Moves your castle near one of your alliance's strongholds, or near your leader if there's none.", 800, "Teleports", honor = 35_000),
    TELEPORT_PRECISE("📍", "Precise Teleport", "Moves your castle to the map square you pick (0–299). Inner zones need Castle 10 / 16 / 22.", 1_500, "Teleports", honor = 75_000),
    MARCH_RECALL("⏪", "25% March Recall", "Cuts 25% off a solo march's time left, going or coming back.", 150, "Marches",
        usedFrom = "Use it from a march on the realm map.", honor = 8_000),
    RALLY_RECALL("🛑", "Rally Recall", "Calls an outbound rally home before it strikes. Leader only.", 1_000, "Marches",
        usedFrom = "Use it from your rally in the War tab.", honor = 50_000),
    SPEEDUP_5("⏱", "5m Speed-up", "Universal.", 20, "Speed-ups", honor = 1_500),
    SPEEDUP_15("⏱", "15m Speed-up", "Universal.", 55, "Speed-ups", honor = 4_000),
    SPEEDUP_60("⏱", "60m Speed-up", "Universal.", 200, "Speed-ups", honor = 15_000),
    SPEEDUP_8H("⏱", "8h Speed-up", "Eight 60-minute speed-ups.", 1_400, "Speed-ups"),
    BUILD_SPEEDUP_5("🔨", "5m Build Speed-up", "Only for construction; 25% off.", 15, "Typed speed-ups"),
    BUILD_SPEEDUP_15("🔨", "15m Build Speed-up", "Only for construction; 25% off.", 41, "Typed speed-ups"),
    BUILD_SPEEDUP_60("🔨", "60m Build Speed-up", "Only for construction; 25% off.", 150, "Typed speed-ups"),
    BUILD_SPEEDUP_8H("🔨", "8h Build Speed-up", "Only for construction; 25% off.", 1_050, "Typed speed-ups"),
    RESEARCH_SPEEDUP_5("📜", "5m Research Speed-up", "Only for research; 25% off.", 15, "Typed speed-ups"),
    RESEARCH_SPEEDUP_15("📜", "15m Research Speed-up", "Only for research; 25% off.", 41, "Typed speed-ups"),
    RESEARCH_SPEEDUP_60("📜", "60m Research Speed-up", "Only for research; 25% off.", 150, "Typed speed-ups"),
    RESEARCH_SPEEDUP_8H("📜", "8h Research Speed-up", "Only for research; 25% off.", 1_050, "Typed speed-ups"),
    TRAIN_SPEEDUP_5("⚔", "5m Training Speed-up", "Only for troop and trap training; 25% off.", 15, "Typed speed-ups"),
    TRAIN_SPEEDUP_15("⚔", "15m Training Speed-up", "Only for troop and trap training; 25% off.", 41, "Typed speed-ups"),
    TRAIN_SPEEDUP_60("⚔", "60m Training Speed-up", "Only for troop and trap training; 25% off.", 150, "Typed speed-ups"),
    TRAIN_SPEEDUP_8H("⚔", "8h Training Speed-up", "Only for troop and trap training; 25% off.", 1_050, "Typed speed-ups"),
    HEAL_SPEEDUP_5("⛑", "5m Heal Speed-up", "Only for healing; 25% off.", 15, "Typed speed-ups"),
    HEAL_SPEEDUP_15("⛑", "15m Heal Speed-up", "Only for healing; 25% off.", 41, "Typed speed-ups"),
    HEAL_SPEEDUP_60("⛑", "60m Heal Speed-up", "Only for healing; 25% off.", 150, "Typed speed-ups"),
    HEAL_SPEEDUP_8H("⛑", "8h Heal Speed-up", "Only for healing; 25% off.", 1_050, "Typed speed-ups"),
    EXTINGUISH("🧯", "Extinguisher", "Puts out your burning city at once.", 100, "Protection"),
    VIP_100("⭐", "100 VIP Points", "Adds 100 VIP points.", 100, "Other"),
    VIP_1000("⭐", "1,000 VIP Points", "Adds 1,000 VIP points (10% off).", 900, "Other"),
    RATION_SEAL("🍞", "Ration Seal", "-10% army Food upkeep for 24 h.", 300, "Other", honor = 15_000),
    BUILDER_HAMMER("🔨", "2nd Builder Hammer", "A second construction queue for 48 h (free forever at VIP 6).", 250, "Other", honor = 12_000),
    TALENT_RESET("📕", "Talent Reset Tome", "Refunds every Lord Talent point.", 1_000, "Other", honor = 40_000),
    PROD_BOOST_1D("📈", "Production Boost (1 day)", "+25% food, wood, stone and gold from your estate for 24 h. Using another adds its time.", 400, "Boosts", honor = 20_000),
    PROD_BOOST_7D("📈", "Production Boost (7 days)", "+25% food, wood, stone and gold from your estate for 7 days. Using another adds its time.", 2_000, "Boosts"),
    TRAIN_BOOST_1D("🎖", "Training Boost (1 day)", "+30% troop training speed for 24 h, on top of the training-speed cap. Using another adds its time.", 600, "Boosts", honor = 30_000),
    TRAIN_BOOST_7D("🎖", "Training Boost (7 days)", "+30% troop training speed for 7 days, on top of the training-speed cap. Using another adds its time.", 3_000, "Boosts");

    val direct get() = usedFrom == null

    /** Part 128: can be bought into the bag (speed-ups and VIP points always are / never need to be). */
    val stockable get() = section != "Speed-ups" && section != "Typed speed-ups" && !name.startsWith("VIP_")

    companion object {
        val SECTIONS = listOf("Boosts", "Protection", "War buffs", "Teleports", "Marches", "Speed-ups", "Typed speed-ups", "Other")
    }
}

object GemShop {
    /** Why [item] can't be bought from the shop screen now, or null. */
    fun blocker(e: PlayerEmpire, item: GemItem, nowMs: Long, honor: Boolean = false): String? = when {
        !item.direct -> item.usedFrom
        honor && item.honor == null -> "Gems only"
        honor && e.honorCoins < (item.honor ?: 0) -> "Need ${formatCompact(item.honor ?: 0)} Honor Coins"
        !honor && e.gems < item.gems -> "Need ${formatCompact(item.gems)} Gems"
        item.name.startsWith("SHIELD_") -> Shield.OPTIONS.firstOrNull { it.gems == item.gems }?.let { Shield.blocker(e.copy(gems = Long.MAX_VALUE / 2), it, nowMs) }
        item.name.startsWith("WAR_HORN") && e.hornUntilMs > nowMs -> "War Horn running: ${formatCountdown(e.hornUntilMs - nowMs)}"
        item.name.startsWith("IRON_WARD") && e.wardUntilMs > nowMs -> "Iron Ward up: ${formatCountdown(e.wardUntilMs - nowMs)}"
        item == GemItem.BUILDER_HAMMER && VipPerk.BUILDERS.at(Vip.level(e.vipPoints)) >= 1 -> "VIP 6 gives a permanent 2nd builder"
        item == GemItem.EXTINGUISH && e.fireUntilMs <= nowMs -> "Your city isn't burning"
        else -> null
    }

    /** Active Gem buffs for the status strip. */
    fun activeBuffs(e: PlayerEmpire, nowMs: Long): List<String> = buildList {
        if (e.hornUntilMs > nowMs) add("📯 +10% ATK ${formatCountdown(e.hornUntilMs - nowMs)}")
        if (e.wardUntilMs > nowMs) add("🔰 +10% DEF ${formatCountdown(e.wardUntilMs - nowMs)}")
        if (e.cloakUntilMs > nowMs) add("🌫 Cloak ${formatCountdown(e.cloakUntilMs - nowMs)}")
        if (e.hammerUntilMs > nowMs) add("🔨 2nd builder ${formatCountdown(e.hammerUntilMs - nowMs)}")
        if (e.rationUntilMs > nowMs) add("🍞 -10% upkeep ${formatCountdown(e.rationUntilMs - nowMs)}")
        if (e.prodBoostUntilMs > nowMs) add("📈 +${Boosts.PROD_PCT}% production ${formatCountdown(e.prodBoostUntilMs - nowMs)}")
        if (e.trainBoostUntilMs > nowMs) add("🎖 +${Boosts.TRAIN_PCT}% training ${formatCountdown(e.trainBoostUntilMs - nowMs)}")
    }
}

/** Production and Training Boosts (part 139, cf_boost_pct): on top of the stat ceilings. */
object Boosts {
    const val PROD_PCT = 25L
    const val TRAIN_PCT = 30L
    fun prodPct(e: PlayerEmpire?, nowMs: Long = System.currentTimeMillis()): Long = if ((e?.prodBoostUntilMs ?: 0L) > nowMs) PROD_PCT else 0L
    fun trainPct(e: PlayerEmpire?, nowMs: Long = System.currentTimeMillis()): Long = if ((e?.trainBoostUntilMs ?: 0L) > nowMs) TRAIN_PCT else 0L
}
