package com.example.data

import kotlin.math.ceil
import kotlin.math.pow
import kotlin.math.roundToLong

/** Academy tiers. Tier II and up also needs Banner Command I, Signal Runners and Academy Lv 6. */
enum class ResearchTier(val label: String, val roman: String, val reqAcademy: Long, val growth: Double) {
    TIER1("Tier I Research", "I", 1L, 1.45),
    TIER2("Tier II Research", "II", 6L, 1.50),
    TIER3("Tier III Research", "III", 13L, 1.50),
    TIER4("Tier IV Research", "IV", 21L, 1.50);

    companion object {
        fun of(n: Int): ResearchTier = entries[(n - 1).coerceIn(0, entries.size - 1)]
    }
}

/** The Academy's books. Mastery holds the older researches that still open behind the Tier II gate. */
enum class ResearchBranch(val title: String, val icon: String, val tint: Long) {
    DEVELOPMENT("Development", "🔨", 0xFFC98A2B),
    ECONOMY("Economy", "🌾", 0xFF2E8B3A),
    COMBAT("Combat", "⚔", 0xFFB03A30),
    ARCANE("Arcane", "🔮", 0xFF7A3FB0),
    TRAPS("Traps", "🪤", 0xFF5A6A7A),
    MASTERY("Mastery", "📜", 0xFF2E66A8)
}

/**
 * Every research. Mirrors research_nodes (supabase part 50); the rows between the markers are generated
 * from the same list as the SQL, so keep them in step.
 * [tierN] 1..4 (0 = an older Mastery or retired research), [prereqs] key -> level needed, [col] 0..2 and
 * [row] place it in its book's page for that tier. [legacyTier] is the old cost tier for Mastery researches.
 */
enum class ResearchType(
    val tierN: Int,
    val branch: ResearchBranch,
    val title: String,
    val icon: String,
    val stat: String,
    val perLevel: Double,
    val maxLevel: Int,
    val reqAcademyN: Int,
    val baseFood: Long,
    val baseTimber: Long,
    val baseStone: Long,
    val baseGold: Long,
    val baseSecs: Long,
    val prereqs: Map<String, Int>,
    val col: Int,
    val row: Int,
    val powerLv: Int,
    val powerBonus: Int,
    val legacyTier: Int = 0,
    val retired: Boolean = false
) {
    // --- generated: research_nodes ---
    MASONRY_TOOLS(1, ResearchBranch.DEVELOPMENT, "Masonry Tools", "🔨", "build_speed", 2.0, 3, 1, 1500L, 1500L, 0L, 0L, 60L, emptyMap(), 0, 0, 180, 0),
    DRAFTING_TABLES(1, ResearchBranch.DEVELOPMENT, "Drafting Tables", "📐", "research_speed", 2.0, 3, 1, 1500L, 2000L, 0L, 0L, 90L, emptyMap(), 2, 0, 180, 0),
    FIELD_TRIAGE(1, ResearchBranch.DEVELOPMENT, "Field Triage", "🩹", "heal_speed", 3.0, 5, 2, 2000L, 1000L, 0L, 0L, 120L, mapOf("MASONRY_TOOLS" to 1), 0, 1, 180, 0),
    WARD_EXPANSION_I(1, ResearchBranch.DEVELOPMENT, "Ward Expansion I", "⛺", "beds", 500.0, 5, 3, 2500L, 2500L, 0L, 0L, 150L, mapOf("FIELD_TRIAGE" to 2), 0, 2, 180, 0),
    DRILL_CADENCE(1, ResearchBranch.DEVELOPMENT, "Drill Cadence", "🥁", "train_speed", 2.0, 5, 3, 3000L, 2000L, 500L, 0L, 180L, mapOf("DRAFTING_TABLES" to 1), 2, 2, 180, 0),
    SIGNAL_RUNNERS(1, ResearchBranch.DEVELOPMENT, "Signal Runners", "🏃", "march_slots", 1.0, 1, 4, 15000L, 15000L, 3000L, 0L, 600L, mapOf("WARD_EXPANSION_I" to 2, "DRILL_CADENCE" to 2), 1, 3, 0, 1000),
    FORCED_MARCH_I(1, ResearchBranch.DEVELOPMENT, "Forced March I", "🥾", "march_speed", 3.0, 3, 5, 5000L, 4000L, 1000L, 0L, 240L, mapOf("SIGNAL_RUNNERS" to 1), 1, 4, 180, 0),
    CROP_ROTATION_I(1, ResearchBranch.ECONOMY, "Crop Rotation I", "🌾", "food_yield", 5.0, 3, 1, 0L, 1000L, 0L, 0L, 60L, emptyMap(), 0, 0, 120, 0),
    SAWMILL_TEETH_I(1, ResearchBranch.ECONOMY, "Sawmill Teeth I", "🪚", "timber_yield", 5.0, 3, 1, 1000L, 0L, 0L, 0L, 60L, emptyMap(), 2, 0, 120, 0),
    STONE_WEDGES_I(1, ResearchBranch.ECONOMY, "Stone Wedges I", "⛏", "stone_yield", 5.0, 3, 2, 2000L, 2000L, 0L, 0L, 120L, mapOf("CROP_ROTATION_I" to 1, "SAWMILL_TEETH_I" to 1), 0, 1, 120, 0),
    FORAGING_CARTS(1, ResearchBranch.ECONOMY, "Foraging Carts", "🛒", "gather_fw", 3.0, 5, 2, 2000L, 2000L, 0L, 0L, 120L, mapOf("CROP_ROTATION_I" to 1, "SAWMILL_TEETH_I" to 1), 2, 1, 120, 0),
    PACK_MULES_I(1, ResearchBranch.ECONOMY, "Pack Mules I", "🐴", "load", 4.0, 5, 3, 3000L, 3000L, 0L, 0L, 150L, mapOf("FORAGING_CARTS" to 2), 2, 2, 120, 0),
    HIDDEN_CELLARS_I(1, ResearchBranch.ECONOMY, "Hidden Cellars I", "🗝", "vault", 6.0, 5, 4, 4000L, 4000L, 1000L, 0L, 180L, mapOf("STONE_WEDGES_I" to 2), 0, 2, 120, 0),
    QUARRY_PICKS(1, ResearchBranch.ECONOMY, "Quarry Picks", "⚒", "gather_so", 3.0, 5, 5, 5000L, 5000L, 1500L, 0L, 240L, mapOf("PACK_MULES_I" to 3), 2, 3, 120, 0),
    TEMPERED_BLADES_I(1, ResearchBranch.COMBAT, "Tempered Blades I", "🗡", "atk_inf", 2.0, 3, 1, 2000L, 1500L, 0L, 0L, 90L, emptyMap(), 0, 0, 250, 0),
    LIGHT_BARDING_I(1, ResearchBranch.COMBAT, "Light Barding I", "🐎", "atk_cav", 2.0, 3, 1, 2000L, 1500L, 0L, 0L, 90L, emptyMap(), 2, 0, 250, 0),
    BODKIN_TIPS_I(1, ResearchBranch.COMBAT, "Bodkin Tips I", "🏹", "atk_rng", 5.0, 3, 2, 2000L, 2000L, 0L, 0L, 120L, mapOf("TEMPERED_BLADES_I" to 1), 0, 1, 250, 0),
    TORSION_SPRINGS_I(1, ResearchBranch.COMBAT, "Torsion Springs I", "🪃", "atk_sie", 5.0, 3, 2, 2000L, 2000L, 500L, 0L, 120L, mapOf("LIGHT_BARDING_I" to 1), 2, 1, 250, 0),
    SHIELD_WALL_I(1, ResearchBranch.COMBAT, "Shield Wall I", "🛡", "def_inf", 5.0, 5, 3, 3000L, 2500L, 500L, 0L, 150L, mapOf("TEMPERED_BLADES_I" to 2), 0, 2, 250, 0),
    FLANK_DISCIPLINE_I(1, ResearchBranch.COMBAT, "Flank Discipline I", "🏇", "def_cav", 5.0, 5, 3, 3000L, 2500L, 500L, 0L, 150L, mapOf("LIGHT_BARDING_I" to 2), 2, 2, 250, 0),
    PADDED_GAMBESONS_I(1, ResearchBranch.COMBAT, "Padded Gambesons I", "🧥", "def_rs", 5.0, 5, 4, 3500L, 3500L, 800L, 0L, 180L, mapOf("BODKIN_TIPS_I" to 2, "TORSION_SPRINGS_I" to 2), 1, 2, 250, 0),
    VITALITY_CONDITIONING(1, ResearchBranch.COMBAT, "Vitality Conditioning", "❤", "hp_all", 1.5, 3, 4, 5000L, 5000L, 1500L, 0L, 240L, mapOf("SHIELD_WALL_I" to 2, "FLANK_DISCIPLINE_I" to 2), 1, 3, 250, 0),
    BANNER_COMMAND_I(1, ResearchBranch.COMBAT, "Banner Command I", "🚩", "march_cap", 500.0, 3, 5, 8000L, 8000L, 2500L, 500L, 300L, mapOf("VITALITY_CONDITIONING" to 1, "PADDED_GAMBESONS_I" to 2), 1, 4, 250, 0),
    MASONRY_TOOLS_II(2, ResearchBranch.DEVELOPMENT, "Masonry Tools II", "🔨", "build_speed", 2.5, 5, 6, 18000L, 18000L, 5000L, 0L, 480L, mapOf("MASONRY_TOOLS" to 3), 0, 0, 450, 0),
    SIGNAL_RUNNERS_II(2, ResearchBranch.DEVELOPMENT, "Signal Runners II", "🏃", "march_slots", 1.0, 1, 7, 60000L, 60000L, 20000L, 2000L, 1800L, mapOf("SIGNAL_RUNNERS" to 1), 1, 0, 0, 2500),
    DRAFTING_TABLES_II(2, ResearchBranch.DEVELOPMENT, "Drafting Tables II", "📐", "research_speed", 2.5, 5, 6, 18000L, 22000L, 5000L, 0L, 540L, mapOf("DRAFTING_TABLES" to 3), 2, 0, 450, 0),
    WARD_EXPANSION_II(2, ResearchBranch.DEVELOPMENT, "Ward Expansion II", "⛺", "beds", 1500.0, 5, 8, 25000L, 25000L, 8000L, 0L, 720L, mapOf("WARD_EXPANSION_I" to 5, "FIELD_TRIAGE" to 5), 0, 1, 450, 0),
    DRILL_CADENCE_II(2, ResearchBranch.DEVELOPMENT, "Drill Cadence II", "🥁", "train_speed", 2.5, 5, 8, 30000L, 25000L, 10000L, 0L, 840L, mapOf("DRILL_CADENCE" to 5, "DRAFTING_TABLES_II" to 2), 2, 1, 450, 0),
    WAR_STANDARDS(2, ResearchBranch.DEVELOPMENT, "War Standards", "🎌", "rally_cap", 5000.0, 5, 10, 50000L, 50000L, 20000L, 3000L, 1200L, mapOf("BANNER_COMMAND_I" to 3, "SIGNAL_RUNNERS_II" to 1), 1, 2, 450, 3500),
    FORCED_MARCH_II(2, ResearchBranch.DEVELOPMENT, "Forced March II", "🥾", "march_speed", 3.5, 5, 11, 45000L, 40000L, 15000L, 2000L, 1080L, mapOf("FORCED_MARCH_I" to 3, "WAR_STANDARDS" to 2), 0, 3, 450, 0),
    BANNER_COMMAND_II(2, ResearchBranch.DEVELOPMENT, "Banner Command II", "🚩", "march_cap", 1500.0, 5, 12, 70000L, 70000L, 30000L, 5000L, 1500L, mapOf("WAR_STANDARDS" to 4, "FORCED_MARCH_II" to 3), 1, 4, 450, 3500),
    CROP_ROTATION_II(2, ResearchBranch.ECONOMY, "Crop Rotation II", "🌾", "food_yield", 6.0, 5, 6, 0L, 15000L, 5000L, 0L, 420L, mapOf("CROP_ROTATION_I" to 3), 0, 0, 300, 0),
    STONE_WEDGES_II(2, ResearchBranch.ECONOMY, "Stone Wedges II", "⛏", "stone_yield", 6.0, 5, 7, 20000L, 20000L, 6000L, 0L, 600L, mapOf("STONE_WEDGES_I" to 3), 1, 0, 300, 0),
    SAWMILL_TEETH_II(2, ResearchBranch.ECONOMY, "Sawmill Teeth II", "🪚", "timber_yield", 6.0, 5, 6, 15000L, 0L, 5000L, 0L, 420L, mapOf("SAWMILL_TEETH_I" to 3), 2, 0, 300, 0),
    FORAGING_CARTS_II(2, ResearchBranch.ECONOMY, "Foraging Carts II", "🛒", "gather_fw", 4.0, 5, 8, 25000L, 25000L, 8000L, 0L, 720L, mapOf("FORAGING_CARTS" to 5), 2, 1, 300, 0),
    HIDDEN_CELLARS_II(2, ResearchBranch.ECONOMY, "Hidden Cellars II", "🗝", "vault", 7.0, 5, 10, 35000L, 35000L, 15000L, 2000L, 960L, mapOf("HIDDEN_CELLARS_I" to 5, "STONE_WEDGES_II" to 3), 0, 2, 300, 0),
    PACK_MULES_II(2, ResearchBranch.ECONOMY, "Pack Mules II", "🐴", "load", 5.0, 5, 9, 30000L, 30000L, 12000L, 0L, 900L, mapOf("PACK_MULES_I" to 5, "FORAGING_CARTS_II" to 2), 2, 2, 300, 0),
    QUARRY_PICKS_II(2, ResearchBranch.ECONOMY, "Quarry Picks II", "⚒", "gather_so", 4.0, 5, 11, 40000L, 40000L, 18000L, 3000L, 1080L, mapOf("QUARRY_PICKS" to 5, "PACK_MULES_II" to 3), 2, 3, 300, 0),
    T2_INFANTRY_DRILLS(2, ResearchBranch.COMBAT, "Tier 2 Infantry Drills", "⚔", "unlock_inf", 2.0, 1, 6, 40000L, 35000L, 15000L, 2000L, 1200L, mapOf("TEMPERED_BLADES_I" to 3, "SHIELD_WALL_I" to 3), 0, 0, 0, 2500),
    RECON_COUNTER_SPY(2, ResearchBranch.COMBAT, "Recon & Counter-Spy", "🔭", "recon", 5.0, 5, 8, 28000L, 28000L, 12000L, 1500L, 840L, mapOf("DRAFTING_TABLES_II" to 1), 1, 0, 600, 0),
    T2_CAVALRY_DRILLS(2, ResearchBranch.COMBAT, "Tier 2 Cavalry Drills", "🐎", "unlock_cav", 2.0, 1, 6, 40000L, 35000L, 15000L, 2000L, 1200L, mapOf("LIGHT_BARDING_I" to 3, "FLANK_DISCIPLINE_I" to 3), 2, 0, 0, 2500),
    TEMPERED_BLADES_II(2, ResearchBranch.COMBAT, "Tempered Blades II", "🗡", "atk_inf", 4.8, 5, 9, 35000L, 30000L, 15000L, 2000L, 960L, mapOf("T2_INFANTRY_DRILLS" to 1), 0, 1, 600, 0),
    MONSTER_TRACKING(2, ResearchBranch.COMBAT, "Monster Tracking", "🐉", "monster", 4.0, 5, 10, 45000L, 45000L, 18000L, 3000L, 1080L, mapOf("RECON_COUNTER_SPY" to 2, "FORCED_MARCH_I" to 3), 1, 1, 600, 0),
    LIGHT_BARDING_II(2, ResearchBranch.COMBAT, "Light Barding II", "🏇", "atk_cav", 4.8, 5, 9, 35000L, 30000L, 15000L, 2000L, 960L, mapOf("T2_CAVALRY_DRILLS" to 1), 2, 1, 600, 0),
    T2_RANGED_DRILLS(2, ResearchBranch.COMBAT, "Tier 2 Ranged Drills", "🏹", "unlock_rng", 2.0, 1, 7, 45000L, 45000L, 18000L, 2500L, 1500L, mapOf("BODKIN_TIPS_I" to 3, "PADDED_GAMBESONS_I" to 3), 0, 2, 0, 2500),
    T2_SIEGE_DRILLS(2, ResearchBranch.COMBAT, "Tier 2 Siege Drills", "🪨", "unlock_sie", 2.0, 1, 7, 45000L, 45000L, 20000L, 2500L, 1500L, mapOf("TORSION_SPRINGS_I" to 3, "PADDED_GAMBESONS_I" to 3), 2, 2, 0, 2500),
    BODKIN_SIEGE_MASTERY_II(2, ResearchBranch.COMBAT, "Bodkin & Siege Mastery II", "🎯", "atk_rs", 3.0, 5, 11, 50000L, 50000L, 22000L, 4000L, 1200L, mapOf("T2_RANGED_DRILLS" to 1, "T2_SIEGE_DRILLS" to 1), 1, 3, 600, 0),
    IRONBOUND_AEGIS_II(2, ResearchBranch.COMBAT, "Ironbound Aegis II", "🛡", "aegis", 2.5, 5, 12, 75000L, 75000L, 35000L, 6000L, 1500L, mapOf("TEMPERED_BLADES_II" to 3, "LIGHT_BARDING_II" to 3, "VITALITY_CONDITIONING" to 3), 1, 4, 600, 0),
    MASONRY_TOOLS_III(3, ResearchBranch.DEVELOPMENT, "Masonry Tools III", "🔨", "build_speed", 3.0, 5, 13, 110000L, 110000L, 40000L, 8000L, 2700L, mapOf("MASONRY_TOOLS_II" to 5), 0, 0, 1200, 0),
    SIGNAL_RUNNERS_III(3, ResearchBranch.DEVELOPMENT, "Signal Runners III", "🏃", "march_slots", 1.0, 1, 14, 350000L, 350000L, 140000L, 30000L, 9000L, mapOf("SIGNAL_RUNNERS_II" to 1), 1, 0, 0, 8500),
    DRAFTING_TABLES_III(3, ResearchBranch.DEVELOPMENT, "Drafting Tables III", "📐", "research_speed", 3.0, 5, 13, 110000L, 130000L, 40000L, 8000L, 3000L, mapOf("DRAFTING_TABLES_II" to 5), 2, 0, 1200, 0),
    WARD_EXPANSION_III(3, ResearchBranch.DEVELOPMENT, "Ward Expansion III", "⛺", "beds", 4000.0, 5, 15, 150000L, 150000L, 60000L, 12000L, 3600L, mapOf("WARD_EXPANSION_II" to 5), 0, 1, 1200, 0),
    DRILL_CADENCE_III(3, ResearchBranch.DEVELOPMENT, "Drill Cadence III", "🥁", "train_speed", 3.0, 5, 16, 180000L, 150000L, 75000L, 15000L, 4500L, mapOf("DRILL_CADENCE_II" to 5, "DRAFTING_TABLES_III" to 2), 2, 1, 1200, 0),
    ALLIED_GARRISONING(3, ResearchBranch.DEVELOPMENT, "Allied Garrisoning", "🏯", "reinforce_cap", 10000.0, 5, 17, 220000L, 220000L, 90000L, 20000L, 5400L, mapOf("WARD_EXPANSION_III" to 2, "SIGNAL_RUNNERS_III" to 1), 1, 2, 1200, 0),
    WAR_STANDARDS_II(3, ResearchBranch.DEVELOPMENT, "War Standards II", "🎌", "rally_cap", 15000.0, 5, 18, 280000L, 280000L, 120000L, 28000L, 7200L, mapOf("WAR_STANDARDS" to 5, "ALLIED_GARRISONING" to 3), 1, 3, 1200, 12000),
    FORCED_MARCH_III(3, ResearchBranch.DEVELOPMENT, "Forced March III", "🥾", "march_speed", 4.0, 5, 19, 250000L, 220000L, 100000L, 22000L, 6300L, mapOf("FORCED_MARCH_II" to 5, "WAR_STANDARDS_II" to 2), 0, 4, 1200, 0),
    BANNER_COMMAND_III(3, ResearchBranch.DEVELOPMENT, "Banner Command III", "🚩", "march_cap", 3000.0, 5, 20, 350000L, 350000L, 150000L, 35000L, 9000L, mapOf("WAR_STANDARDS_II" to 4, "FORCED_MARCH_III" to 3), 1, 5, 1200, 12000),
    CROP_TIMBER_MASTERY(3, ResearchBranch.ECONOMY, "Crop & Timber Mastery", "🌳", "ft_yield", 7.0, 5, 13, 95000L, 95000L, 35000L, 6000L, 2400L, mapOf("CROP_ROTATION_II" to 5, "SAWMILL_TEETH_II" to 5), 0, 0, 850, 0),
    DEEP_SHAFT_MINING(3, ResearchBranch.ECONOMY, "Deep Shaft Mining", "⛰", "sg_yield", 7.0, 5, 14, 120000L, 120000L, 50000L, 10000L, 3000L, mapOf("STONE_WEDGES_II" to 5), 2, 0, 850, 0),
    QUARTERMASTER_WAGONS(3, ResearchBranch.ECONOMY, "Quartermaster Wagons", "🚚", "gather_all", 5.0, 5, 15, 150000L, 150000L, 60000L, 12000L, 3600L, mapOf("FORAGING_CARTS_II" to 5, "QUARRY_PICKS_II" to 5), 1, 1, 850, 0),
    APOTHECARY_RESERVES(3, ResearchBranch.ECONOMY, "Apothecary Reserves", "⚗", "heal_cost", 3.0, 5, 17, 200000L, 200000L, 85000L, 18000L, 4800L, mapOf("WARD_EXPANSION_III" to 2, "CROP_TIMBER_MASTERY" to 3), 0, 2, 850, 0),
    PACK_MULES_III(3, ResearchBranch.ECONOMY, "Pack Mules III", "🐴", "load", 6.0, 5, 16, 175000L, 175000L, 70000L, 15000L, 4200L, mapOf("PACK_MULES_II" to 5, "QUARTERMASTER_WAGONS" to 2), 1, 2, 850, 0),
    HIDDEN_CELLARS_III(3, ResearchBranch.ECONOMY, "Hidden Cellars III", "🗝", "vault", 8.0, 5, 18, 230000L, 230000L, 100000L, 22000L, 5400L, mapOf("HIDDEN_CELLARS_II" to 5, "DEEP_SHAFT_MINING" to 3), 2, 1, 850, 0),
    ROYAL_MINTING(3, ResearchBranch.ECONOMY, "Royal Minting", "🪙", "gather_gold", 5.0, 5, 19, 280000L, 280000L, 125000L, 25000L, 7200L, mapOf("QUARTERMASTER_WAGONS" to 4, "DEEP_SHAFT_MINING" to 4), 2, 3, 850, 0),
    GRAND_ARCHITECTURE(4, ResearchBranch.DEVELOPMENT, "Grand Architecture", "🏛", "build_research", 3.5, 5, 21, 550000L, 550000L, 240000L, 55000L, 14400L, mapOf("MASONRY_TOOLS_III" to 5, "DRAFTING_TABLES_III" to 5), 0, 0, 3500, 0),
    ROYAL_CONSCRIPTION(4, ResearchBranch.DEVELOPMENT, "Royal Conscription", "📯", "train_speed", 4.0, 5, 23, 900000L, 800000L, 400000L, 90000L, 21600L, mapOf("DRILL_CADENCE_III" to 5, "GRAND_ARCHITECTURE" to 3), 1, 1, 3500, 0),
    SIGNAL_RUNNERS_IV(4, ResearchBranch.DEVELOPMENT, "Signal Runners IV", "🏃", "march_slots", 1.0, 1, 21, 1200000L, 1200000L, 500000L, 120000L, 28800L, mapOf("SIGNAL_RUNNERS_III" to 1), 2, 0, 0, 35000),
    SANCTUARY_WARDS(4, ResearchBranch.DEVELOPMENT, "Sanctuary Wards", "🏥", "beds", 10000.0, 5, 22, 700000L, 700000L, 300000L, 70000L, 18000L, mapOf("WARD_EXPANSION_III" to 5, "GRAND_ARCHITECTURE" to 2), 0, 1, 3500, 0),
    BATTLEFIELD_TRIAGE(4, ResearchBranch.DEVELOPMENT, "Battlefield Triage", "⚕", "triage", 3.0, 5, 23, 850000L, 850000L, 380000L, 90000L, 21600L, mapOf("SANCTUARY_WARDS" to 3), 0, 2, 3500, 0),
    WAR_STANDARDS_III(4, ResearchBranch.DEVELOPMENT, "War Standards III", "🎌", "rally_cap", 30000.0, 5, 24, 1200000L, 1200000L, 550000L, 130000L, 28800L, mapOf("WAR_STANDARDS_II" to 5, "ALLIED_GARRISONING" to 5), 1, 2, 3500, 0),
    RELENTLESS_VANGUARD(4, ResearchBranch.DEVELOPMENT, "Relentless Vanguard", "🥾", "march_speed", 5.0, 5, 24, 1000000L, 950000L, 450000L, 110000L, 25200L, mapOf("FORCED_MARCH_III" to 5, "SIGNAL_RUNNERS_IV" to 1), 2, 1, 3500, 0),
    BANNER_COMMAND_IV(4, ResearchBranch.DEVELOPMENT, "Banner Command IV", "🚩", "march_cap", 6000.0, 5, 25, 1500000L, 1500000L, 700000L, 180000L, 36000L, mapOf("WAR_STANDARDS_III" to 3, "RELENTLESS_VANGUARD" to 3), 1, 3, 3500, 0),
    IMPERIAL_ESTATES(4, ResearchBranch.ECONOMY, "Imperial Estates", "🏰", "all_yield", 8.0, 5, 21, 500000L, 500000L, 220000L, 50000L, 14400L, mapOf("CROP_TIMBER_MASTERY" to 5, "DEEP_SHAFT_MINING" to 5), 0, 0, 2500, 0),
    SOVEREIGN_CARAVANS(4, ResearchBranch.ECONOMY, "Sovereign Caravans", "🐫", "caravan", 6.0, 5, 22, 650000L, 650000L, 280000L, 65000L, 18000L, mapOf("QUARTERMASTER_WAGONS" to 5, "PACK_MULES_III" to 5), 2, 0, 2500, 0),
    GUILD_SUPPLY_LINES(4, ResearchBranch.ECONOMY, "Guild Supply Lines", "📦", "trade_tax", 4.0, 5, 22, 600000L, 600000L, 250000L, 60000L, 16200L, mapOf("IMPERIAL_ESTATES" to 2), 0, 1, 2500, 0),
    MASTER_APOTHECARIES(4, ResearchBranch.ECONOMY, "Master Apothecaries", "🧪", "apothecary", 4.0, 5, 23, 850000L, 850000L, 380000L, 90000L, 21600L, mapOf("APOTHECARY_RESERVES" to 5, "SANCTUARY_WARDS" to 2), 1, 1, 2500, 0),
    OBSIDIAN_VAULTS(4, ResearchBranch.ECONOMY, "Obsidian Vaults", "🖤", "vault", 10.0, 5, 24, 1100000L, 1100000L, 500000L, 120000L, 25200L, mapOf("HIDDEN_CELLARS_III" to 5, "SOVEREIGN_CARAVANS" to 3), 2, 1, 2500, 0),
    CROWN_TREASURY(4, ResearchBranch.ECONOMY, "Crown Treasury", "👑", "treasury", 8.0, 5, 25, 1400000L, 1400000L, 650000L, 160000L, 32400L, mapOf("ROYAL_MINTING" to 5, "OBSIDIAN_VAULTS" to 3), 2, 2, 2500, 0),
    T3_INFANTRY_DRILLS(3, ResearchBranch.COMBAT, "Tier 3 Infantry Drills", "⚔", "unlock_inf", 3.0, 1, 13, 300000L, 260000L, 120000L, 25000L, 7200L, mapOf("TEMPERED_BLADES_II" to 5, "IRONBOUND_AEGIS_II" to 3), 0, 0, 0, 8500),
    WATCHTOWER_ENCRYPTION(3, ResearchBranch.COMBAT, "Watchtower Encryption", "🔐", "recon", 6.0, 5, 15, 180000L, 180000L, 80000L, 16000L, 4500L, mapOf("RECON_COUNTER_SPY" to 5), 1, 0, 1600, 0),
    T3_CAVALRY_DRILLS(3, ResearchBranch.COMBAT, "Tier 3 Cavalry Drills", "🐎", "unlock_cav", 3.0, 1, 13, 300000L, 260000L, 120000L, 25000L, 7200L, mapOf("LIGHT_BARDING_II" to 5, "IRONBOUND_AEGIS_II" to 3), 2, 0, 0, 8500),
    T3_RANGED_DRILLS(3, ResearchBranch.COMBAT, "Tier 3 Ranged Drills", "🏹", "unlock_rng", 3.0, 1, 14, 340000L, 340000L, 140000L, 30000L, 9000L, mapOf("BODKIN_SIEGE_MASTERY_II" to 5, "IRONBOUND_AEGIS_II" to 3), 0, 1, 0, 8500),
    STEEL_FORGING_III(3, ResearchBranch.COMBAT, "Steel Forging III", "⚒", "atk_ic", 4.0, 5, 16, 220000L, 200000L, 95000L, 20000L, 5400L, mapOf("T3_INFANTRY_DRILLS" to 1, "T3_CAVALRY_DRILLS" to 1), 1, 1, 1600, 0),
    T3_SIEGE_DRILLS(3, ResearchBranch.COMBAT, "Tier 3 Siege Drills", "🪨", "unlock_sie", 3.0, 1, 14, 340000L, 340000L, 160000L, 30000L, 9000L, mapOf("BODKIN_SIEGE_MASTERY_II" to 5, "IRONBOUND_AEGIS_II" to 3), 2, 1, 0, 8500),
    CAVALRY_SHOCK_CHARGE(3, ResearchBranch.COMBAT, "Cavalry Shock Charge", "⚡", "charge", 3.0, 5, 17, 260000L, 240000L, 110000L, 25000L, 6300L, mapOf("STEEL_FORGING_III" to 2), 0, 2, 1600, 0),
    HEAVY_BALLISTICS_III(3, ResearchBranch.COMBAT, "Heavy Ballistics III", "🎯", "atk_rs", 4.0, 5, 16, 220000L, 220000L, 100000L, 20000L, 5400L, mapOf("T3_RANGED_DRILLS" to 1, "T3_SIEGE_DRILLS" to 1), 1, 2, 1600, 0),
    PHALANX_PLATE_III(3, ResearchBranch.COMBAT, "Phalanx & Plate III", "🛡", "def_all", 3.5, 5, 18, 300000L, 300000L, 130000L, 30000L, 7200L, mapOf("STEEL_FORGING_III" to 3, "HEAVY_BALLISTICS_III" to 3), 1, 3, 1600, 0),
    SIEGE_WALL_BREAKERS(3, ResearchBranch.COMBAT, "Siege Wall-Breakers", "🧨", "breach", 5.0, 5, 18, 300000L, 300000L, 140000L, 30000L, 7200L, mapOf("HEAVY_BALLISTICS_III" to 3), 2, 3, 1600, 0),
    WARLORD_CONDITIONING_III(3, ResearchBranch.COMBAT, "Warlord Conditioning III", "❤", "hp_all", 3.5, 5, 19, 360000L, 360000L, 160000L, 36000L, 9000L, mapOf("PHALANX_PLATE_III" to 3), 1, 4, 1600, 0),
    SOVEREIGN_WAR_CRY(3, ResearchBranch.COMBAT, "Sovereign War-Cry", "📣", "warcry", 2.5, 5, 20, 450000L, 450000L, 200000L, 45000L, 10800L, mapOf("WARLORD_CONDITIONING_III" to 3, "CAVALRY_SHOCK_CHARGE" to 3, "WAR_STANDARDS_II" to 3), 1, 5, 1600, 12000),
    T4_ROYAL_GUARD(4, ResearchBranch.COMBAT, "Tier 4 Royal Guard", "👑", "unlock_inf", 4.0, 1, 21, 1500000L, 1300000L, 650000L, 150000L, 43200L, mapOf("T3_INFANTRY_DRILLS" to 1, "STEEL_FORGING_III" to 5), 0, 0, 0, 35000),
    CIPHER_BEACON_MASTERY(4, ResearchBranch.COMBAT, "Cipher & Beacon Mastery", "🗼", "recon", 8.0, 5, 22, 750000L, 750000L, 320000L, 80000L, 18000L, mapOf("WATCHTOWER_ENCRYPTION" to 5), 1, 0, 5000, 0),
    T4_DREAD_LANCERS(4, ResearchBranch.COMBAT, "Tier 4 Dread Lancers", "🐎", "unlock_cav", 4.0, 1, 21, 1500000L, 1300000L, 650000L, 150000L, 43200L, mapOf("T3_CAVALRY_DRILLS" to 1, "CAVALRY_SHOCK_CHARGE" to 5), 2, 0, 0, 35000),
    T4_MARKSMEN(4, ResearchBranch.COMBAT, "Tier 4 Marksmen", "🏹", "unlock_rng", 4.0, 1, 22, 1700000L, 1700000L, 750000L, 180000L, 50400L, mapOf("T3_RANGED_DRILLS" to 1, "HEAVY_BALLISTICS_III" to 5), 0, 1, 0, 35000),
    T4_LEVIATHAN_SIEGE(4, ResearchBranch.COMBAT, "Tier 4 Leviathan Siege", "🐋", "unlock_sie", 4.0, 1, 22, 1700000L, 1700000L, 850000L, 180000L, 50400L, mapOf("T3_SIEGE_DRILLS" to 1, "SIEGE_WALL_BREAKERS" to 5), 2, 1, 0, 35000),
    SOVEREIGN_ARMS_IV(4, ResearchBranch.COMBAT, "Sovereign Arms IV", "⚔", "atk_all", 5.0, 5, 23, 1100000L, 1100000L, 500000L, 120000L, 25200L, mapOf("T4_ROYAL_GUARD" to 1, "T4_DREAD_LANCERS" to 1, "T4_MARKSMEN" to 1), 1, 2, 5000, 0),
    ARMOR_PIERCING(4, ResearchBranch.COMBAT, "Armor Piercing", "🗡", "lethality", 3.0, 5, 23, 1250000L, 1250000L, 550000L, 140000L, 28800L, mapOf("SOVEREIGN_ARMS_IV" to 2), 0, 3, 5000, 0),
    SOVEREIGN_BULWARK_IV(4, ResearchBranch.COMBAT, "Sovereign Bulwark IV", "🏰", "bulwark", 5.0, 5, 24, 1300000L, 1300000L, 600000L, 150000L, 28800L, mapOf("PHALANX_PLATE_III" to 5, "WARLORD_CONDITIONING_III" to 5), 2, 3, 5000, 0),
    DAMAGE_MITIGATION(4, ResearchBranch.COMBAT, "Damage Mitigation", "🪖", "mitigation", 2.5, 5, 24, 1450000L, 1450000L, 650000L, 170000L, 32400L, mapOf("SOVEREIGN_BULWARK_IV" to 2, "BATTLEFIELD_TRIAGE" to 2), 2, 4, 5000, 0),
    SOVEREIGN_DOMINION(4, ResearchBranch.COMBAT, "Sovereign Dominion", "🌟", "dominion", 4.0, 5, 25, 2000000L, 2000000L, 900000L, 250000L, 43200L, mapOf("ARMOR_PIERCING" to 3, "DAMAGE_MITIGATION" to 3, "SOVEREIGN_WAR_CRY" to 5), 1, 5, 50000, 0),
    ARCANE_FOCUS_I(1, ResearchBranch.ARCANE, "Arcane Focus I", "🔮", "atk_mage", 2.5, 3, 1, 1800L, 1800L, 500L, 0L, 90L, emptyMap(), 1, 0, 250, 0),
    MANA_WARDS_I(1, ResearchBranch.ARCANE, "Mana Wards I", "💠", "mward", 2.0, 5, 3, 3000L, 3000L, 1000L, 0L, 150L, mapOf("ARCANE_FOCUS_I" to 2), 1, 1, 250, 0),
    T2_MAGE_DRILLS(2, ResearchBranch.ARCANE, "Tier 2 Mage Drills", "🧙", "unlock_mag", 2.0, 1, 6, 40000L, 38000L, 16000L, 2000L, 1200L, mapOf("ARCANE_FOCUS_I" to 3, "MANA_WARDS_I" to 3), 1, 0, 0, 2500),
    ARCANE_FOCUS_II(2, ResearchBranch.ARCANE, "Arcane Focus II", "🔮", "atk_mage", 3.5, 5, 8, 30000L, 30000L, 12000L, 2000L, 840L, mapOf("T2_MAGE_DRILLS" to 1), 0, 1, 600, 0),
    LEYLINE_CONDUIT(2, ResearchBranch.ARCANE, "Leyline Conduit", "🌀", "warcry", 3.0, 5, 10, 45000L, 45000L, 18000L, 3000L, 1080L, mapOf("ARCANE_FOCUS_II" to 3, "MANA_WARDS_I" to 5), 1, 2, 600, 0),
    MANA_WARDS_II(2, ResearchBranch.ARCANE, "Mana Wards II", "💠", "mward", 3.0, 5, 12, 60000L, 60000L, 25000L, 5000L, 1320L, mapOf("LEYLINE_CONDUIT" to 3), 1, 3, 600, 0),
    T3_MAGE_DRILLS(3, ResearchBranch.ARCANE, "Tier 3 Mage Drills", "🧙", "unlock_mag", 3.0, 1, 14, 340000L, 320000L, 140000L, 30000L, 9000L, mapOf("ARCANE_FOCUS_II" to 5, "MANA_WARDS_II" to 3), 1, 0, 0, 8500),
    ARCANE_FOCUS_III(3, ResearchBranch.ARCANE, "Arcane Focus III", "🔮", "atk_mage", 5.0, 5, 16, 220000L, 220000L, 95000L, 22000L, 5400L, mapOf("T3_MAGE_DRILLS" to 1), 1, 1, 1600, 0),
    SPELL_SHATTER(3, ResearchBranch.ARCANE, "Spell Shatter", "💥", "mage_pierce", 3.0, 5, 18, 300000L, 300000L, 130000L, 30000L, 7200L, mapOf("ARCANE_FOCUS_III" to 3, "MANA_WARDS_II" to 5), 1, 2, 1600, 0),
    T4_ARCHMAGE(4, ResearchBranch.ARCANE, "Tier 4 Archmage", "🧙", "unlock_mag", 4.0, 1, 22, 1700000L, 1700000L, 750000L, 180000L, 50400L, mapOf("ARCANE_FOCUS_III" to 5, "SPELL_SHATTER" to 3), 1, 0, 0, 35000),
    ARCANE_MASTERY_IV(4, ResearchBranch.ARCANE, "Arcane Mastery IV", "✨", "dominion", 4.5, 5, 24, 1300000L, 1300000L, 600000L, 150000L, 28800L, mapOf("T4_ARCHMAGE" to 1), 0, 1, 5000, 0),
    CATACLYSMIC_SURGE(4, ResearchBranch.ARCANE, "Cataclysmic Surge", "☄", "warcry", 4.0, 5, 25, 1800000L, 1800000L, 850000L, 220000L, 39600L, mapOf("ARCANE_MASTERY_IV" to 3, "SPELL_SHATTER" to 5), 1, 2, 5000, 0),
    PERIMETER_STAKES(1, ResearchBranch.TRAPS, "Perimeter Stakes", "🪵", "trap_atk", 3.0, 3, 1, 1000L, 1500L, 500L, 0L, 60L, emptyMap(), 1, 0, 250, 0),
    PIT_PALISADE_CRAFT(1, ResearchBranch.TRAPS, "Pit & Palisade Craft", "🕳", "pit_palisade", 4.0, 5, 3, 2500L, 3500L, 1500L, 0L, 150L, mapOf("PERIMETER_STAKES" to 2), 1, 1, 250, 0),
    REINFORCED_TRAPS_II(2, ResearchBranch.TRAPS, "Reinforced Traps II", "🪤", "trap_ah", 4.0, 5, 7, 22000L, 30000L, 12000L, 1500L, 660L, mapOf("PIT_PALISADE_CRAFT" to 5), 1, 0, 600, 0),
    TRAP_WORKS_EXPANSION_II(2, ResearchBranch.TRAPS, "Trap Works Expansion II", "🏗", "trap_cap", 6.0, 5, 9, 28000L, 38000L, 16000L, 2000L, 900L, mapOf("REINFORCED_TRAPS_II" to 2), 1, 1, 600, 0),
    RAPID_TRAP_RESET(2, ResearchBranch.TRAPS, "Rapid Trap Reset", "🔧", "trap_reset", 5.0, 5, 12, 55000L, 70000L, 30000L, 5000L, 1320L, mapOf("TRAP_WORKS_EXPANSION_II" to 3), 1, 2, 600, 0),
    REINFORCED_TRAPS_III(3, ResearchBranch.TRAPS, "Reinforced Traps III", "🪤", "trap_ah", 5.0, 5, 15, 160000L, 210000L, 95000L, 18000L, 4200L, mapOf("REINFORCED_TRAPS_II" to 5, "RAPID_TRAP_RESET" to 2), 0, 0, 1600, 0),
    BASTION_TRAP_CAP_III(3, ResearchBranch.TRAPS, "Bastion Trap Cap III", "🏯", "bastion_cap", 6.0, 5, 18, 260000L, 340000L, 150000L, 30000L, 7200L, mapOf("TRAP_WORKS_EXPANSION_II" to 5, "REINFORCED_TRAPS_III" to 2), 1, 1, 1600, 0),
    ARCANE_SIEGE_TRAPS_IV(4, ResearchBranch.TRAPS, "Arcane & Siege Traps IV", "⚙", "trap_ah", 6.0, 5, 22, 750000L, 950000L, 450000L, 110000L, 19800L, mapOf("REINFORCED_TRAPS_III" to 5, "RAPID_TRAP_RESET" to 5), 0, 0, 5000, 0),
    CITADEL_RAMPART_MASTERY(4, ResearchBranch.TRAPS, "Citadel Rampart Mastery", "🏰", "rampart", 5.0, 5, 25, 1600000L, 2000000L, 1000000L, 240000L, 37800L, mapOf("ARCANE_SIEGE_TRAPS_IV" to 3, "BASTION_TRAP_CAP_III" to 3), 1, 1, 5000, 0),
    // --- end generated ---

    // Mastery: older researches, max Lv 10, each level also needs the Academy at that level.
    GOLD_YIELD(0, ResearchBranch.MASTERY, "Coinage", "🪙", "", 5.0, 10, 6, 0L, 0L, 0L, 0L, 0L, emptyMap(), 1, 0, 0, 0, legacyTier = 1),
    HERBOLOGY(0, ResearchBranch.MASTERY, "Herbology", "🌿", "", 3.0, 10, 6, 0L, 0L, 0L, 0L, 0L, emptyMap(), 1, 1, 0, 0, legacyTier = 1),
    WEAPON_FORGING(0, ResearchBranch.MASTERY, "Weapon Forging", "⚔", "", 3.0, 10, 6, 0L, 0L, 0L, 0L, 0L, emptyMap(), 2, 0, 0, 0, legacyTier = 2),
    SIEGECRAFT(0, ResearchBranch.MASTERY, "Siegecraft", "🏰", "", 5.0, 10, 10, 0L, 0L, 0L, 0L, 0L, mapOf("WEAPON_FORGING" to 3), 2, 1, 0, 0, legacyTier = 3),
    DRAGONLORE(0, ResearchBranch.MASTERY, "Dragonlore", "🐉", "", 6.0, 10, 10, 0L, 0L, 0L, 0L, 0L, mapOf("SIEGECRAFT" to 3), 2, 2, 0, 0, legacyTier = 3),
    FORTIFICATION(0, ResearchBranch.MASTERY, "Fortification", "🧱", "", 10.0, 10, 6, 0L, 0L, 0L, 0L, 0L, emptyMap(), 0, 0, 0, 0, legacyTier = 1),
    TRAPCRAFT(0, ResearchBranch.MASTERY, "Trapcraft", "🪤", "", 5.0, 10, 6, 0L, 0L, 0L, 0L, 0L, mapOf("FORTIFICATION" to 3), 0, 1, 0, 0, legacyTier = 2),
    IRON_DISCIPLINE(0, ResearchBranch.MASTERY, "Iron Discipline", "🛡", "", 3.0, 10, 6, 0L, 0L, 0L, 0L, 0L, mapOf("FORTIFICATION" to 3), 1, 2, 0, 0, legacyTier = 2),

    // Retired: replaced by the tiers above. Levels already earned still count; they can't be raised.
    FOOD_YIELD(0, ResearchBranch.MASTERY, "Crop Rotation (old)", "🌾", "", 5.0, 10, 6, 0L, 0L, 0L, 0L, 0L, emptyMap(), -1, -1, 0, 0, legacyTier = 1, retired = true),
    TIMBER_YIELD(0, ResearchBranch.MASTERY, "Saw Blades (old)", "🪓", "", 5.0, 10, 6, 0L, 0L, 0L, 0L, 0L, emptyMap(), -1, -1, 0, 0, legacyTier = 1, retired = true),
    STONE_YIELD(0, ResearchBranch.MASTERY, "Stonecutting (old)", "⛏", "", 5.0, 10, 6, 0L, 0L, 0L, 0L, 0L, emptyMap(), -1, -1, 0, 0, legacyTier = 1, retired = true),
    MASONRY(0, ResearchBranch.MASTERY, "Masonry (old)", "🧱", "", 3.0, 10, 6, 0L, 0L, 0L, 0L, 0L, emptyMap(), -1, -1, 0, 0, legacyTier = 1, retired = true),
    DRILL_DOCTRINE(0, ResearchBranch.MASTERY, "Drill Doctrine (old)", "🎖", "", 3.0, 10, 6, 0L, 0L, 0L, 0L, 0L, emptyMap(), -1, -1, 0, 0, legacyTier = 2, retired = true),
    CARTOGRAPHY(0, ResearchBranch.MASTERY, "Cartography (old)", "🧭", "", 4.0, 10, 6, 0L, 0L, 0L, 0L, 0L, emptyMap(), -1, -1, 0, 0, legacyTier = 2, retired = true),
    FIELD_MEDICINE(0, ResearchBranch.MASTERY, "Field Medicine (old)", "⛺", "", 5.0, 10, 6, 0L, 0L, 0L, 0L, 0L, emptyMap(), -1, -1, 0, 0, legacyTier = 2, retired = true);

    /** True for the older Mastery and retired researches. */
    val isLegacy: Boolean get() = tierN == 0
    val tier: ResearchTier get() = ResearchTier.of(if (isLegacy) 2 else tierN)
    val reqAcademy: Long get() = reqAcademyN.toLong()
    val prereqTypes: List<Pair<ResearchType, Int>> get() = prereqs.mapNotNull { (k, v) -> fromRaw(k)?.let { it to v } }

    /** What it improves, e.g. "March speed". */
    val effect: String get() = Research.effectLabel(this)

    companion object {
        /** Highest level any research can reach. */
        const val MAX_LEVEL = 10L
        fun fromRaw(raw: String?): ResearchType? = entries.firstOrNull { it.name == raw }
    }
}

object Research {
    fun level(empire: PlayerEmpire, type: ResearchType): Long = empire.research[type.name] ?: 0L

    /** How much a research stat feeds what the game asks for. Same as cf_stat_weight. */
    fun weight(want: String, have: String): Double = when {
        want == have -> 1.0
        want == "build_speed" && have == "build_research" -> 1.0
        want == "research_speed" && have == "build_research" -> 1.0
        want == "heal_speed" && have == "apothecary" -> 1.25
        want == "heal_cost" && have == "apothecary" -> 1.0
        want in setOf("food_yield", "timber_yield") && have in setOf("ft_yield", "all_yield") -> 1.0
        want == "stone_yield" && have in setOf("sg_yield", "all_yield") -> 1.0
        want == "gold_yield" && have in setOf("sg_yield", "all_yield", "treasury") -> 1.0
        want in setOf("gather_food", "gather_timber") && have in setOf("gather_fw", "gather_all", "caravan") -> 1.0
        want == "gather_stone" && have in setOf("gather_so", "gather_all", "caravan") -> 1.0
        want == "gather_gold" && have in setOf("gather_so", "gather_all", "caravan", "treasury") -> 1.0
        want == "load" && have == "caravan" -> 1.0
        want in setOf("atk_infantry", "atk_pikemen") && have in setOf("atk_inf", "atk_ic") -> 1.0
        want == "atk_cavalry" && have in setOf("atk_cav", "atk_ic") -> 1.0
        want == "atk_archers" && have in setOf("atk_rng", "atk_rs") -> 1.0
        want == "atk_mages" && have == "atk_mage" -> 1.0
        want == "spell" && have in setOf("mage_dmg", "surge") -> 1.0
        want == "def_mages" && have == "mward" -> 1.0
        want == "hp_mages" && have == "mward" -> 1.0
        want == "pierce_mages" && have == "mage_pierce" -> 1.0
        want == "atk_siege" && have in setOf("atk_sie", "atk_rs") -> 1.0
        want in setOf("def_infantry", "def_pikemen", "hp_infantry", "hp_pikemen") && have == "def_inf" -> 1.0   // + HP (part 82)
        want in setOf("def_cavalry", "hp_cavalry") && have == "def_cav" -> 1.0
        want in setOf("def_archers", "def_siege", "hp_archers", "hp_siege") && have == "def_rs" -> 1.0
        want == "atk_global" && have in setOf("atk_all", "dominion") -> 1.0
        want == "def_global" && have in setOf("def_all", "aegis", "bulwark", "dominion") -> 1.0
        want == "hp_global" && have in setOf("hp_all", "aegis", "bulwark", "dominion") -> 1.0
        want == "trap_atk" && have in setOf("trap_ah", "rampart") -> 1.0
        want == "trap_hp" && have in setOf("trap_ah", "rampart") -> 1.0
        want == "trap_cap" && have in setOf("pit_palisade", "bastion_cap", "rampart") -> 1.0
        want == "trap_build_speed" && have in setOf("pit_palisade", "bastion_cap") -> 1.0
        want == "trap_repair_speed" && have == "trap_reset" -> 1.0
        want == "trap_repair_cost" && have == "trap_reset" -> 0.6
        want == "trap_recover" && have == "rampart" -> 1.0
        want == "dealt" && have == "warcry" -> 1.0
        want == "red" && have == "mitigation" -> 1.0
        want == "pierce" && have == "lethality" -> 1.0
        else -> 0.0
    }

    /** Total of a stat from a research map. Same as cf_rstat. */
    fun stat(research: Map<String, Long>, want: String): Double = ResearchType.entries.sumOf { t ->
        if (t.isLegacy) 0.0 else {
            val w = weight(want, t.stat)
            if (w == 0.0) 0.0 else (research[t.name] ?: 0L).coerceIn(0L, t.maxLevel.toLong()) * t.perLevel * w
        }
    }

    fun stat(empire: PlayerEmpire?, want: String): Double = empire?.let { stat(it.research, want) } ?: 0.0

    /** The older bonuses that the new researches add to (see cf_research_bonus). */
    private val LINKED = mapOf(
        ResearchType.MASONRY to "build_speed", ResearchType.DRILL_DOCTRINE to "train_speed", ResearchType.CARTOGRAPHY to "march_speed",
        ResearchType.FOOD_YIELD to "food_yield", ResearchType.TIMBER_YIELD to "timber_yield", ResearchType.STONE_YIELD to "stone_yield",
        ResearchType.GOLD_YIELD to "gold_yield", ResearchType.HERBOLOGY to "heal_cost", ResearchType.DRAGONLORE to "monster"
    )

    /** Research bonus plus matching lord talents and the new researches, the same total the server uses (cf_research_bonus). */
    fun bonusPct(empire: PlayerEmpire?, type: ResearchType): Long =
        ((empire?.let { level(it, type) } ?: 0L) * type.perLevel + Lord.researchExtra(empire, type) +
            (LINKED[type]?.let { stat(empire, it) } ?: 0.0) +
            (if (type == ResearchType.MASONRY) academyPassive(empire, false).toDouble() else 0.0) +
            when (type) {   // equipment (part 55)
                ResearchType.MASONRY -> Gear.stat(empire, "build_speed")
                ResearchType.DRILL_DOCTRINE -> Gear.stat(empire, "train_speed")
                ResearchType.CARTOGRAPHY -> Gear.stat(empire, "march_speed")
                else -> 0.0
            }).roundToLong().let {
            when (type) {   // ceilings (part 65)
                ResearchType.MASONRY -> minOf(it, StatCaps.BUILD_SPEED.toLong())
                ResearchType.DRILL_DOCTRINE -> minOf(it, StatCaps.TRAIN_SPEED.toLong())
                else -> it
            }
        } + when (type) {   // boost items (part 139) ride on top of the ceilings
            ResearchType.DRILL_DOCTRINE -> Boosts.trainPct(empire)
            ResearchType.FOOD_YIELD, ResearchType.TIMBER_YIELD, ResearchType.STONE_YIELD, ResearchType.GOLD_YIELD -> Boosts.prodPct(empire)
            else -> 0L
        }

    /** Cost to reach [level]. Same as cf_node_cost (and cf_research_cost for Mastery). */
    fun cost(type: ResearchType, level: Long): ResourceCost {
        if (type.isLegacy) {
            val m = (when (type.legacyTier) { 1 -> 1.0; 2 -> 3.0; else -> 6.0 }) * (1.0 + (level - 1) * 0.6)
            return ResourceCost(food = Math.round(300 * m), timber = Math.round(300 * m), stone = Math.round(200 * m), gold = Math.round(150 * m))
        }
        val g = type.tier.growth.pow((level - 1).coerceAtLeast(0L).toDouble())
        return ResourceCost(food = Math.round(type.baseFood * g), timber = Math.round(type.baseTimber * g),
            stone = Math.round(type.baseStone * g), gold = Math.round(type.baseGold * g))
    }

    /** Time for [level] before research speed. */
    fun durationMs(type: ResearchType, level: Long): Long {
        if (type.isLegacy) return (Math.round(20.0 * type.legacyTier * (1 + (level - 1) * 0.5)).coerceAtMost(300L)) * 1000L
        return Math.round(type.baseSecs * type.tier.growth.pow((level - 1).coerceAtLeast(0L).toDouble())) * 1000L
    }

    /** Academy passive: research +1% per Academy level (part 56); construction +1% per level up to 5% (part 54). */
    fun academyPassive(empire: PlayerEmpire?, research: Boolean): Long {
        val a = (empire?.academyLevel ?: 1L).coerceAtLeast(1L)
        return if (research) a else a.coerceAtMost(5L)
    }

    /** Research speed in percent: Drafting Tables (and Grand Architecture) plus the Academy passive. Same as cf_research_speed. */
    fun speedPct(empire: PlayerEmpire): Double = stat(empire, "research_speed") + academyPassive(empire, true) +
        Lord.pct(empire, "SCHOLARS") + Gear.stat(empire, "research_speed")

    /** Time for [level] with this lord's research speed. Same as start_research. */
    fun timeMs(empire: PlayerEmpire, type: ResearchType, level: Long): Long {
        val secs = durationMs(type, level) / 1000.0 * (1 - speedPct(empire).coerceAtMost(90.0) / 100.0)
        return maxOf(1L, ceil(secs - 1e-9).toLong()) * 1000L
    }

    /** Tier II and up: Banner Command I, Signal Runners and Academy Lv 6. */
    fun tier2Open(empire: PlayerEmpire): Boolean =
        empire.academyLevel >= 6 && (empire.research["BANNER_COMMAND_I"] ?: 0L) >= 1 && (empire.research["SIGNAL_RUNNERS"] ?: 0L) >= 1

    private fun needsGate(type: ResearchType) = type.isLegacy || type.tierN >= 2

    /** The first research still short of what this one needs, or null. */
    fun missingPrereq(empire: PlayerEmpire, type: ResearchType): Pair<ResearchType, Int>? {
        if (type.isLegacy && level(empire, type) > 0) return null
        return type.prereqTypes.firstOrNull { (p, need) -> level(empire, p) < need }
    }

    /** Why this research can't be started now, or null if it can. */
    fun blocker(empire: PlayerEmpire, type: ResearchType): String? {
        val lv = level(empire, type)
        val missing = missingPrereq(empire, type)
        return when {
            type.retired -> "Replaced by the new Academy tiers"
            lv >= type.maxLevel -> "Fully researched"
            empire.academyLevel < type.reqAcademy -> "Needs Research Academy Lv ${type.reqAcademy}"
            needsGate(type) && !tier2Open(empire) -> "Needs Banner Command I, Signal Runners and Academy Lv 6"
            missing != null -> "Research ${missing.first.title} to Lv ${missing.second} first"
            type.isLegacy && lv >= empire.academyLevel -> "Upgrade the Academy to Lv ${lv + 1}"
            empire.activeResearchKey.isNotBlank() -> "Your scholars are busy"
            !cost(type, lv + 1).canAfford(empire) && !Bag.canUnpackFor(empire, cost(type, lv + 1)) -> "Not enough resources"
            else -> null
        }
    }

    /** True when this research can't be started at all yet (Academy too low, gate shut or something it needs missing). */
    fun locked(empire: PlayerEmpire, type: ResearchType): Boolean =
        type.retired || empire.academyLevel < type.reqAcademy || (needsGate(type) && !tier2Open(empire)) || missingPrereq(empire, type) != null

    /** Researches shown on one page of a book. */
    fun page(b: ResearchBranch, tier: ResearchTier?): List<ResearchType> =
        ResearchType.entries.filter { !it.retired && it.branch == b && (tier == null || (!it.isLegacy && it.tier == tier)) }

    /** The tiers a book has pages for (none for Mastery). */
    fun tiersOf(b: ResearchBranch): List<ResearchTier> =
        ResearchTier.entries.filter { t -> ResearchType.entries.any { !it.isLegacy && it.branch == b && it.tier == t } }

    fun percent(empire: PlayerEmpire, list: List<ResearchType>): Int {
        val max = list.sumOf { it.maxLevel.toLong() }
        if (max == 0L) return 0
        return (list.sumOf { level(empire, it).coerceAtMost(it.maxLevel.toLong()) } * 100 / max).toInt()
    }

    /** How complete a book is, 0..100. */
    fun branchPercent(empire: PlayerEmpire, b: ResearchBranch): Int = percent(empire, page(b, null))

    /** How complete a tier is, 0..100. */
    fun tierPercent(empire: PlayerEmpire, tier: ResearchTier): Int =
        percent(empire, ResearchType.entries.filter { !it.isLegacy && it.tier == tier })

    /** March slots: 1, +1 per Signal Runners (I-IV, so 5 at most). Same as cf_march_slots (part 51). */
    fun marchSlots(empire: PlayerEmpire?): Int = minOf(1 + stat(empire, "march_slots").toInt() +
        (empire?.let { VipPerk.MARCHES.at(Vip.level(it.vipPoints)) } ?: 0), StatCaps.MARCH_SLOTS)   // VIP 8: +1 (part 61), 6 at most (part 65)

    /** Troops one march can hold: the Castle's row (part 56) + Banner Command + Marshal, then VIP 11's +10% (part 72). Same as cf_march_cap. */
    fun marchCap(empire: PlayerEmpire): Long =
        minOf(Math.round((BuildingCurves.marchBase(empire.keepLevel) + stat(empire, "march_cap").toLong() +
            Math.round(Lord.pct(empire, "MARSHAL"))) * (1 + VipPerk.MARCH_CAP.at(Vip.level(empire.vipPoints)) / 100.0 +
            if (LordSkills.live(empire, "ACT_W02", System.currentTimeMillis())) 0.10 else 0.0)), StatCaps.MARCH_CAP)   // Total Mobilization (part 134)

    /** Troops a rally led by this lord can hold: the Hall of War's row + War Standards (part 56). Same as cf_rally_cap. */
    fun rallyCap(empire: PlayerEmpire): Long =
        minOf(BuildingCurves.rallyBase(empire.allianceHallLevel) + stat(empire, "rally_cap").toLong(), StatCaps.RALLY_CAP)

    /** Power from research. Same as cf_research_power. */
    fun power(empire: PlayerEmpire): Long = ResearchType.entries.sumOf { t ->
        if (t.isLegacy) 0L else {
            val lv = level(empire, t).coerceIn(0L, t.maxLevel.toLong())
            lv * t.powerLv + if (lv >= 1) t.powerBonus.toLong() else 0L
        }
    }

    /** Can troop [troop] be promoted to [tier]? Tiers II-IV need their drills. Same as cf_tier_researched. */
    fun tierResearched(empire: PlayerEmpire, troopField: String, tier: Int): Boolean {
        if (tier !in 2..4) return true
        val cls = when (troopField) { "infantry", "pikemen" -> "inf"; "cavalry" -> "cav"; "siege" -> "sie"; "mages" -> "mag"; else -> "rng" }
        return ResearchType.entries.any { it.stat == "unlock_$cls" && it.perLevel.toInt() == tier && level(empire, it) >= 1 }
    }

    private val CLASS_NAME = mapOf("inf" to "Infantry", "cav" to "Cavalry", "rng" to "Ranged", "sie" to "Siege", "mag" to "Mages")

    fun effectLabel(t: ResearchType): String = when (t.stat) {
        "" -> when (t) {
            ResearchType.GOLD_YIELD -> "Gold production"; ResearchType.HERBOLOGY -> "Cheaper healing"
            ResearchType.WEAPON_FORGING -> "Attack strength"; ResearchType.SIEGECRAFT -> "Attack vs strongholds, landmarks & camps"
            ResearchType.DRAGONLORE -> "Damage to the Red Dragon"; ResearchType.FORTIFICATION -> "Castle wall strength"
            ResearchType.TRAPCRAFT -> "Trap strength"; ResearchType.IRON_DISCIPLINE -> "Defence of troops at home"
            else -> "Retired"
        }
        "build_speed" -> "Construction speed"; "research_speed" -> "Research speed"; "heal_speed" -> "Healing speed"
        "beds" -> "Hospital beds"; "train_speed" -> "Training speed"; "march_slots" -> "March queue"
        "march_speed" -> "March speed"; "food_yield" -> "Food production"; "timber_yield" -> "Timber production"
        "stone_yield" -> "Stone production"; "gather_fw" -> "Food & timber gathering speed"; "load" -> "Troop load"
        "vault" -> "Storehouse protection"; "gather_so" -> "Stone & gold gathering speed"
        "atk_inf" -> "Infantry attack"; "atk_cav" -> "Cavalry attack"; "atk_rng" -> "Ranged attack"; "atk_sie" -> "Siege attack"
        "def_inf" -> "Infantry defence & health"; "def_cav" -> "Cavalry defence & health"; "def_rs" -> "Ranged & siege defence & health"
        "hp_all" -> "All troop health"; "march_cap" -> "March capacity"; "rally_cap" -> "Rally capacity"
        "recon" -> "Scout intel & counter-scouting"; "monster" -> "Dragon damage"; "atk_rs" -> "Ranged & siege attack"
        "aegis" -> "All troop defence & health"; "reinforce_cap" -> "Reinforcement capacity"
        "ft_yield" -> "Food & timber production"; "sg_yield" -> "Stone & gold production"; "gather_all" -> "All gathering speed"
        "heal_cost" -> "Healing cost cut"; "gather_gold" -> "Gold gathering speed"; "build_research" -> "Construction & research speed"
        "triage" -> "Dead saved as wounded"; "all_yield" -> "All resource production"; "caravan" -> "Gathering speed & load"
        "trade_tax" -> "Alliance trade tax cut"; "apothecary" -> "Healing cost cut (speed ×1.25)"; "treasury" -> "Gold production & gathering"
        "atk_ic" -> "Infantry & cavalry attack"; "charge" -> "Cavalry flank charge damage"; "def_all" -> "All troop defence"
        "breach" -> "Siege damage to walls & traps"; "warcry" -> "Rally & PvP damage"; "atk_all" -> "All troop attack"
        "lethality" -> "Ignores enemy defence"; "bulwark" -> "All troop defence & health"; "mitigation" -> "Damage taken cut"
        "dominion" -> "All troop attack, defence & health"; "atk_mage" -> "Mage attack"; "mward" -> "Mage defence & health"
        "mage_dmg" -> "Mage spell / AoE damage"; "mage_pierce" -> "Mage resistance penetration"; "arcane_m" -> "Mage attack, defence & health"
        "surge" -> "Mage burst damage"; "trap_atk" -> "Trap attack"; "pit_palisade" -> "Trap capacity & build speed"
        "trap_ah" -> "Trap attack & health"; "trap_cap" -> "Trap capacity"; "trap_reset" -> "Trap repair speed (+5%) & cost (−3%)"
        "bastion_cap" -> "Trap capacity & build speed"; "rampart" -> "Trap capacity, ATK/HP & auto-repair"
        else -> if (t.stat.startsWith("unlock_")) "Unlocks Tier ${t.perLevel.toInt()} ${CLASS_NAME[t.stat.removePrefix("unlock_")] ?: ""}" else t.stat
    }

    private fun fmt(v: Double): String = if (v == Math.floor(v)) "%,d".format(v.toLong()) else "%,.1f".format(v)

    /** What [level] of this research gives, e.g. "+6%", "+1,500 troops", "+1". */
    fun valueText(t: ResearchType, level: Long): String {
        val v = level * t.perLevel
        return when {
            t.stat.startsWith("unlock_") -> if (level >= 1) "Unlocked" else "Locked"
            t.stat in setOf("beds", "march_cap", "rally_cap", "reinforce_cap") -> "+${fmt(v)} troops"
            t.stat == "march_slots" -> "+${fmt(v)}"
            else -> "+${fmt(v)}%"
        }
    }

    /** What one more level adds, e.g. "+2%". */
    fun stepText(t: ResearchType): String = valueText(t, 1L).let { if (t.stat.startsWith("unlock_")) "" else it }
}
