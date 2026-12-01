-- ===== 50: the Academy in four tiers =====
-- Every research now lives in one table, research_nodes: its branch (Development, Economy, Combat),
-- tier (1: Academy 1-5, 2: 6-12, 3: 13-20, 4: 21-25), the Academy level it needs, its max level,
-- the stat it raises and by how much per level, the cost and time of level 1, the researches it
-- needs first (key -> level) and the power each level is worth.
--   Cost and time of level L: round(base * g^(L - 1)), g = 1.45 in Tier 1 and 1.50 from Tier 2.
--   Research time is cut by Drafting Tables and +1% per Academy level.
--   Tier 2 and up also needs Banner Command I, Signal Runners and the Academy at level 6.
-- The old researches (Crop Rotation, Masonry, Cartography...) are retired: levels already earned keep
-- their bonus, but they can't be raised. Herbology, Coinage, Weapon Forging, Siegecraft, Dragonlore,
-- Fortification, Trapcraft and Iron Discipline stay as "Mastery" researches behind the Tier 2 gate.

CREATE TABLE IF NOT EXISTS research_nodes (
  key text PRIMARY KEY,
  title text NOT NULL,
  tier int NOT NULL,
  branch text NOT NULL,
  academy int NOT NULL,
  max_level int NOT NULL,
  stat text NOT NULL,
  per_level numeric NOT NULL,
  food bigint NOT NULL DEFAULT 0, timber bigint NOT NULL DEFAULT 0, stone bigint NOT NULL DEFAULT 0, gold bigint NOT NULL DEFAULT 0,
  secs int NOT NULL,
  prereq jsonb NOT NULL DEFAULT '{}'::jsonb,
  power_lv int NOT NULL DEFAULT 0,
  power_bonus int NOT NULL DEFAULT 0
);
ALTER TABLE research_nodes ENABLE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS research_nodes_read ON research_nodes;
CREATE POLICY research_nodes_read ON research_nodes FOR SELECT USING (true);
GRANT SELECT ON research_nodes TO anon, authenticated;

INSERT INTO research_nodes (key, title, tier, branch, academy, max_level, stat, per_level, food, timber, stone, gold, secs, prereq, power_lv, power_bonus) VALUES
  ('MASONRY_TOOLS', 'Masonry Tools', 1, 'DEVELOPMENT', 1, 3, 'build_speed', 2, 1500, 1500, 0, 0, 60, '{}', 180, 0),
  ('DRAFTING_TABLES', 'Drafting Tables', 1, 'DEVELOPMENT', 1, 3, 'research_speed', 2, 1500, 2000, 0, 0, 90, '{}', 180, 0),
  ('FIELD_TRIAGE', 'Field Triage', 1, 'DEVELOPMENT', 2, 5, 'heal_speed', 3, 2000, 1000, 0, 0, 120, '{"MASONRY_TOOLS": 1}', 180, 0),
  ('WARD_EXPANSION_I', 'Ward Expansion I', 1, 'DEVELOPMENT', 3, 5, 'beds', 500, 2500, 2500, 0, 0, 150, '{"FIELD_TRIAGE": 2}', 180, 0),
  ('DRILL_CADENCE', 'Drill Cadence', 1, 'DEVELOPMENT', 3, 5, 'train_speed', 2, 3000, 2000, 500, 0, 180, '{"DRAFTING_TABLES": 1}', 180, 0),
  ('SIGNAL_RUNNERS', 'Signal Runners', 1, 'DEVELOPMENT', 4, 1, 'march_slots', 1, 15000, 15000, 3000, 0, 600, '{"WARD_EXPANSION_I": 2, "DRILL_CADENCE": 2}', 0, 1000),
  ('FORCED_MARCH_I', 'Forced March I', 1, 'DEVELOPMENT', 5, 3, 'march_speed', 3, 5000, 4000, 1000, 0, 240, '{"SIGNAL_RUNNERS": 1}', 180, 0),
  ('CROP_ROTATION_I', 'Crop Rotation I', 1, 'ECONOMY', 1, 3, 'food_yield', 5, 0, 1000, 0, 0, 60, '{}', 120, 0),
  ('SAWMILL_TEETH_I', 'Sawmill Teeth I', 1, 'ECONOMY', 1, 3, 'timber_yield', 5, 1000, 0, 0, 0, 60, '{}', 120, 0),
  ('STONE_WEDGES_I', 'Stone Wedges I', 1, 'ECONOMY', 2, 3, 'stone_yield', 5, 2000, 2000, 0, 0, 120, '{"CROP_ROTATION_I": 1, "SAWMILL_TEETH_I": 1}', 120, 0),
  ('FORAGING_CARTS', 'Foraging Carts', 1, 'ECONOMY', 2, 5, 'gather_fw', 3, 2000, 2000, 0, 0, 120, '{"CROP_ROTATION_I": 1, "SAWMILL_TEETH_I": 1}', 120, 0),
  ('PACK_MULES_I', 'Pack Mules I', 1, 'ECONOMY', 3, 5, 'load', 4, 3000, 3000, 0, 0, 150, '{"FORAGING_CARTS": 2}', 120, 0),
  ('HIDDEN_CELLARS_I', 'Hidden Cellars I', 1, 'ECONOMY', 4, 5, 'vault', 6, 4000, 4000, 1000, 0, 180, '{"STONE_WEDGES_I": 2}', 120, 0),
  ('QUARRY_PICKS', 'Quarry Picks', 1, 'ECONOMY', 5, 5, 'gather_so', 3, 5000, 5000, 1500, 0, 240, '{"PACK_MULES_I": 3}', 120, 0),
  ('TEMPERED_BLADES_I', 'Tempered Blades I', 1, 'COMBAT', 1, 3, 'atk_inf', 2, 2000, 1500, 0, 0, 90, '{}', 250, 0),
  ('LIGHT_BARDING_I', 'Light Barding I', 1, 'COMBAT', 1, 3, 'atk_cav', 2, 2000, 1500, 0, 0, 90, '{}', 250, 0),
  ('BODKIN_TIPS_I', 'Bodkin Tips I', 1, 'COMBAT', 2, 3, 'atk_rng', 2, 2000, 2000, 0, 0, 120, '{"TEMPERED_BLADES_I": 1}', 250, 0),
  ('TORSION_SPRINGS_I', 'Torsion Springs I', 1, 'COMBAT', 2, 3, 'atk_sie', 2, 2000, 2000, 500, 0, 120, '{"LIGHT_BARDING_I": 1}', 250, 0),
  ('SHIELD_WALL_I', 'Shield Wall I', 1, 'COMBAT', 3, 5, 'def_inf', 2, 3000, 2500, 500, 0, 150, '{"TEMPERED_BLADES_I": 2}', 250, 0),
  ('FLANK_DISCIPLINE_I', 'Flank Discipline I', 1, 'COMBAT', 3, 5, 'def_cav', 2, 3000, 2500, 500, 0, 150, '{"LIGHT_BARDING_I": 2}', 250, 0),
  ('PADDED_GAMBESONS_I', 'Padded Gambesons I', 1, 'COMBAT', 4, 5, 'def_rs', 2, 3500, 3500, 800, 0, 180, '{"BODKIN_TIPS_I": 2, "TORSION_SPRINGS_I": 2}', 250, 0),
  ('VITALITY_CONDITIONING', 'Vitality Conditioning', 1, 'COMBAT', 4, 3, 'hp_all', 1.5, 5000, 5000, 1500, 0, 240, '{"SHIELD_WALL_I": 2, "FLANK_DISCIPLINE_I": 2}', 250, 0),
  ('BANNER_COMMAND_I', 'Banner Command I', 1, 'COMBAT', 5, 3, 'march_cap', 500, 8000, 8000, 2500, 500, 300, '{"VITALITY_CONDITIONING": 1, "PADDED_GAMBESONS_I": 2}', 250, 0),
  ('MASONRY_TOOLS_II', 'Masonry Tools II', 2, 'DEVELOPMENT', 6, 5, 'build_speed', 2.5, 18000, 18000, 5000, 0, 480, '{"MASONRY_TOOLS": 3}', 450, 0),
  ('SIGNAL_RUNNERS_II', 'Signal Runners II', 2, 'DEVELOPMENT', 7, 1, 'march_slots', 1, 60000, 60000, 20000, 2000, 1800, '{"SIGNAL_RUNNERS": 1}', 0, 2500)
ON CONFLICT (key) DO UPDATE SET title = EXCLUDED.title, tier = EXCLUDED.tier, branch = EXCLUDED.branch,
  academy = EXCLUDED.academy, max_level = EXCLUDED.max_level, stat = EXCLUDED.stat, per_level = EXCLUDED.per_level,
  food = EXCLUDED.food, timber = EXCLUDED.timber, stone = EXCLUDED.stone, gold = EXCLUDED.gold, secs = EXCLUDED.secs,
  prereq = EXCLUDED.prereq, power_lv = EXCLUDED.power_lv, power_bonus = EXCLUDED.power_bonus;

INSERT INTO research_nodes (key, title, tier, branch, academy, max_level, stat, per_level, food, timber, stone, gold, secs, prereq, power_lv, power_bonus) VALUES
  ('DRAFTING_TABLES_II', 'Drafting Tables II', 2, 'DEVELOPMENT', 6, 5, 'research_speed', 2.5, 18000, 22000, 5000, 0, 540, '{"DRAFTING_TABLES": 3}', 450, 0),
  ('WARD_EXPANSION_II', 'Ward Expansion II', 2, 'DEVELOPMENT', 8, 5, 'beds', 1500, 25000, 25000, 8000, 0, 720, '{"WARD_EXPANSION_I": 5, "FIELD_TRIAGE": 5}', 450, 0),
  ('DRILL_CADENCE_II', 'Drill Cadence II', 2, 'DEVELOPMENT', 8, 5, 'train_speed', 2.5, 30000, 25000, 10000, 0, 840, '{"DRILL_CADENCE": 5, "DRAFTING_TABLES_II": 2}', 450, 0),
  ('WAR_STANDARDS', 'War Standards', 2, 'DEVELOPMENT', 10, 5, 'rally_cap', 5000, 50000, 50000, 20000, 3000, 1200, '{"BANNER_COMMAND_I": 3, "SIGNAL_RUNNERS_II": 1}', 450, 3500),
  ('FORCED_MARCH_II', 'Forced March II', 2, 'DEVELOPMENT', 11, 5, 'march_speed', 3.5, 45000, 40000, 15000, 2000, 1080, '{"FORCED_MARCH_I": 3, "WAR_STANDARDS": 2}', 450, 0),
  ('BANNER_COMMAND_II', 'Banner Command II', 2, 'DEVELOPMENT', 12, 5, 'march_cap', 1500, 70000, 70000, 30000, 5000, 1500, '{"WAR_STANDARDS": 4, "FORCED_MARCH_II": 3}', 450, 3500),
  ('CROP_ROTATION_II', 'Crop Rotation II', 2, 'ECONOMY', 6, 5, 'food_yield', 6, 0, 15000, 5000, 0, 420, '{"CROP_ROTATION_I": 3}', 300, 0),
  ('STONE_WEDGES_II', 'Stone Wedges II', 2, 'ECONOMY', 7, 5, 'stone_yield', 6, 20000, 20000, 6000, 0, 600, '{"STONE_WEDGES_I": 3}', 300, 0),
  ('SAWMILL_TEETH_II', 'Sawmill Teeth II', 2, 'ECONOMY', 6, 5, 'timber_yield', 6, 15000, 0, 5000, 0, 420, '{"SAWMILL_TEETH_I": 3}', 300, 0),
  ('FORAGING_CARTS_II', 'Foraging Carts II', 2, 'ECONOMY', 8, 5, 'gather_fw', 4, 25000, 25000, 8000, 0, 720, '{"FORAGING_CARTS": 5}', 300, 0),
  ('HIDDEN_CELLARS_II', 'Hidden Cellars II', 2, 'ECONOMY', 10, 5, 'vault', 7, 35000, 35000, 15000, 2000, 960, '{"HIDDEN_CELLARS_I": 5, "STONE_WEDGES_II": 3}', 300, 0),
  ('PACK_MULES_II', 'Pack Mules II', 2, 'ECONOMY', 9, 5, 'load', 5, 30000, 30000, 12000, 0, 900, '{"PACK_MULES_I": 5, "FORAGING_CARTS_II": 2}', 300, 0),
  ('QUARRY_PICKS_II', 'Quarry Picks II', 2, 'ECONOMY', 11, 5, 'gather_so', 4, 40000, 40000, 18000, 3000, 1080, '{"QUARRY_PICKS": 5, "PACK_MULES_II": 3}', 300, 0),
  ('T2_INFANTRY_DRILLS', 'Tier 2 Infantry Drills', 2, 'COMBAT', 6, 1, 'unlock_inf', 2, 40000, 35000, 15000, 2000, 1200, '{"TEMPERED_BLADES_I": 3, "SHIELD_WALL_I": 3}', 0, 2500),
  ('RECON_COUNTER_SPY', 'Recon & Counter-Spy', 2, 'COMBAT', 8, 5, 'recon', 5, 28000, 28000, 12000, 1500, 840, '{"DRAFTING_TABLES_II": 1}', 600, 0),
  ('T2_CAVALRY_DRILLS', 'Tier 2 Cavalry Drills', 2, 'COMBAT', 6, 1, 'unlock_cav', 2, 40000, 35000, 15000, 2000, 1200, '{"LIGHT_BARDING_I": 3, "FLANK_DISCIPLINE_I": 3}', 0, 2500),
  ('TEMPERED_BLADES_II', 'Tempered Blades II', 2, 'COMBAT', 9, 5, 'atk_inf', 3, 35000, 30000, 15000, 2000, 960, '{"T2_INFANTRY_DRILLS": 1}', 600, 0),
  ('MONSTER_TRACKING', 'Monster Tracking', 2, 'COMBAT', 10, 5, 'monster', 4, 45000, 45000, 18000, 3000, 1080, '{"RECON_COUNTER_SPY": 2, "FORCED_MARCH_I": 3}', 600, 0),
  ('LIGHT_BARDING_II', 'Light Barding II', 2, 'COMBAT', 9, 5, 'atk_cav', 3, 35000, 30000, 15000, 2000, 960, '{"T2_CAVALRY_DRILLS": 1}', 600, 0),
  ('T2_RANGED_DRILLS', 'Tier 2 Ranged Drills', 2, 'COMBAT', 7, 1, 'unlock_rng', 2, 45000, 45000, 18000, 2500, 1500, '{"BODKIN_TIPS_I": 3, "PADDED_GAMBESONS_I": 3}', 0, 2500),
  ('T2_SIEGE_DRILLS', 'Tier 2 Siege Drills', 2, 'COMBAT', 7, 1, 'unlock_sie', 2, 45000, 45000, 20000, 2500, 1500, '{"TORSION_SPRINGS_I": 3, "PADDED_GAMBESONS_I": 3}', 0, 2500),
  ('BODKIN_SIEGE_MASTERY_II', 'Bodkin & Siege Mastery II', 2, 'COMBAT', 11, 5, 'atk_rs', 3, 50000, 50000, 22000, 4000, 1200, '{"T2_RANGED_DRILLS": 1, "T2_SIEGE_DRILLS": 1}', 600, 0),
  ('IRONBOUND_AEGIS_II', 'Ironbound Aegis II', 2, 'COMBAT', 12, 5, 'aegis', 2.5, 75000, 75000, 35000, 6000, 1500, '{"TEMPERED_BLADES_II": 3, "LIGHT_BARDING_II": 3, "VITALITY_CONDITIONING": 3}', 600, 0),
  ('MASONRY_TOOLS_III', 'Masonry Tools III', 3, 'DEVELOPMENT', 13, 5, 'build_speed', 3, 110000, 110000, 40000, 8000, 2700, '{"MASONRY_TOOLS_II": 5}', 1200, 0),
  ('SIGNAL_RUNNERS_III', 'Signal Runners III', 3, 'DEVELOPMENT', 14, 1, 'march_slots', 1, 350000, 350000, 140000, 30000, 9000, '{"SIGNAL_RUNNERS_II": 1}', 0, 8500)
ON CONFLICT (key) DO UPDATE SET title = EXCLUDED.title, tier = EXCLUDED.tier, branch = EXCLUDED.branch,
  academy = EXCLUDED.academy, max_level = EXCLUDED.max_level, stat = EXCLUDED.stat, per_level = EXCLUDED.per_level,
  food = EXCLUDED.food, timber = EXCLUDED.timber, stone = EXCLUDED.stone, gold = EXCLUDED.gold, secs = EXCLUDED.secs,
  prereq = EXCLUDED.prereq, power_lv = EXCLUDED.power_lv, power_bonus = EXCLUDED.power_bonus;

INSERT INTO research_nodes (key, title, tier, branch, academy, max_level, stat, per_level, food, timber, stone, gold, secs, prereq, power_lv, power_bonus) VALUES
  ('DRAFTING_TABLES_III', 'Drafting Tables III', 3, 'DEVELOPMENT', 13, 5, 'research_speed', 3, 110000, 130000, 40000, 8000, 3000, '{"DRAFTING_TABLES_II": 5}', 1200, 0),
  ('WARD_EXPANSION_III', 'Ward Expansion III', 3, 'DEVELOPMENT', 15, 5, 'beds', 4000, 150000, 150000, 60000, 12000, 3600, '{"WARD_EXPANSION_II": 5}', 1200, 0),
  ('DRILL_CADENCE_III', 'Drill Cadence III', 3, 'DEVELOPMENT', 16, 5, 'train_speed', 3, 180000, 150000, 75000, 15000, 4500, '{"DRILL_CADENCE_II": 5, "DRAFTING_TABLES_III": 2}', 1200, 0),
  ('ALLIED_GARRISONING', 'Allied Garrisoning', 3, 'DEVELOPMENT', 17, 5, 'reinforce_cap', 10000, 220000, 220000, 90000, 20000, 5400, '{"WARD_EXPANSION_III": 2, "SIGNAL_RUNNERS_III": 1}', 1200, 0),
  ('WAR_STANDARDS_II', 'War Standards II', 3, 'DEVELOPMENT', 18, 5, 'rally_cap', 15000, 280000, 280000, 120000, 28000, 7200, '{"WAR_STANDARDS": 5, "ALLIED_GARRISONING": 3}', 1200, 12000),
  ('FORCED_MARCH_III', 'Forced March III', 3, 'DEVELOPMENT', 19, 5, 'march_speed', 4, 250000, 220000, 100000, 22000, 6300, '{"FORCED_MARCH_II": 5, "WAR_STANDARDS_II": 2}', 1200, 0),
  ('BANNER_COMMAND_III', 'Banner Command III', 3, 'DEVELOPMENT', 20, 5, 'march_cap', 3000, 350000, 350000, 150000, 35000, 9000, '{"WAR_STANDARDS_II": 4, "FORCED_MARCH_III": 3}', 1200, 12000),
  ('CROP_TIMBER_MASTERY', 'Crop & Timber Mastery', 3, 'ECONOMY', 13, 5, 'ft_yield', 7, 95000, 95000, 35000, 6000, 2400, '{"CROP_ROTATION_II": 5, "SAWMILL_TEETH_II": 5}', 850, 0),
  ('DEEP_SHAFT_MINING', 'Deep Shaft Mining', 3, 'ECONOMY', 14, 5, 'sg_yield', 7, 120000, 120000, 50000, 10000, 3000, '{"STONE_WEDGES_II": 5}', 850, 0),
  ('QUARTERMASTER_WAGONS', 'Quartermaster Wagons', 3, 'ECONOMY', 15, 5, 'gather_all', 5, 150000, 150000, 60000, 12000, 3600, '{"FORAGING_CARTS_II": 5, "QUARRY_PICKS_II": 5}', 850, 0),
  ('APOTHECARY_RESERVES', 'Apothecary Reserves', 3, 'ECONOMY', 17, 5, 'heal_cost', 3, 200000, 200000, 85000, 18000, 4800, '{"WARD_EXPANSION_III": 2, "CROP_TIMBER_MASTERY": 3}', 850, 0),
  ('PACK_MULES_III', 'Pack Mules III', 3, 'ECONOMY', 16, 5, 'load', 6, 175000, 175000, 70000, 15000, 4200, '{"PACK_MULES_II": 5, "QUARTERMASTER_WAGONS": 2}', 850, 0),
  ('HIDDEN_CELLARS_III', 'Hidden Cellars III', 3, 'ECONOMY', 18, 5, 'vault', 8, 230000, 230000, 100000, 22000, 5400, '{"HIDDEN_CELLARS_II": 5, "DEEP_SHAFT_MINING": 3}', 850, 0),
  ('ROYAL_MINTING', 'Royal Minting', 3, 'ECONOMY', 19, 5, 'gather_gold', 5, 280000, 280000, 125000, 25000, 7200, '{"QUARTERMASTER_WAGONS": 4, "DEEP_SHAFT_MINING": 4}', 850, 0),
  ('GRAND_ARCHITECTURE', 'Grand Architecture', 4, 'DEVELOPMENT', 21, 5, 'build_research', 3.5, 550000, 550000, 240000, 55000, 14400, '{"MASONRY_TOOLS_III": 5, "DRAFTING_TABLES_III": 5}', 3500, 0),
  ('ROYAL_CONSCRIPTION', 'Royal Conscription', 4, 'DEVELOPMENT', 23, 5, 'train_speed', 4, 900000, 800000, 400000, 90000, 21600, '{"DRILL_CADENCE_III": 5, "GRAND_ARCHITECTURE": 3}', 3500, 0),
  ('SIGNAL_RUNNERS_IV', 'Signal Runners IV', 4, 'DEVELOPMENT', 21, 1, 'march_slots', 1, 1200000, 1200000, 500000, 120000, 28800, '{"SIGNAL_RUNNERS_III": 1}', 0, 35000),
  ('SANCTUARY_WARDS', 'Sanctuary Wards', 4, 'DEVELOPMENT', 22, 5, 'beds', 10000, 700000, 700000, 300000, 70000, 18000, '{"WARD_EXPANSION_III": 5, "GRAND_ARCHITECTURE": 2}', 3500, 0),
  ('BATTLEFIELD_TRIAGE', 'Battlefield Triage', 4, 'DEVELOPMENT', 23, 5, 'triage', 3, 850000, 850000, 380000, 90000, 21600, '{"SANCTUARY_WARDS": 3}', 3500, 0),
  ('WAR_STANDARDS_III', 'War Standards III', 4, 'DEVELOPMENT', 24, 5, 'rally_cap', 30000, 1200000, 1200000, 550000, 130000, 28800, '{"WAR_STANDARDS_II": 5, "ALLIED_GARRISONING": 5}', 3500, 0),
  ('RELENTLESS_VANGUARD', 'Relentless Vanguard', 4, 'DEVELOPMENT', 24, 5, 'march_speed', 5, 1000000, 950000, 450000, 110000, 25200, '{"FORCED_MARCH_III": 5, "SIGNAL_RUNNERS_IV": 1}', 3500, 0),
  ('BANNER_COMMAND_IV', 'Banner Command IV', 4, 'DEVELOPMENT', 25, 5, 'march_cap', 6000, 1500000, 1500000, 700000, 180000, 36000, '{"WAR_STANDARDS_III": 3, "RELENTLESS_VANGUARD": 3}', 3500, 0),
  ('IMPERIAL_ESTATES', 'Imperial Estates', 4, 'ECONOMY', 21, 5, 'all_yield', 8, 500000, 500000, 220000, 50000, 14400, '{"CROP_TIMBER_MASTERY": 5, "DEEP_SHAFT_MINING": 5}', 2500, 0),
  ('SOVEREIGN_CARAVANS', 'Sovereign Caravans', 4, 'ECONOMY', 22, 5, 'caravan', 6, 650000, 650000, 280000, 65000, 18000, '{"QUARTERMASTER_WAGONS": 5, "PACK_MULES_III": 5}', 2500, 0),
  ('GUILD_SUPPLY_LINES', 'Guild Supply Lines', 4, 'ECONOMY', 22, 5, 'trade_tax', 4, 600000, 600000, 250000, 60000, 16200, '{"IMPERIAL_ESTATES": 2}', 2500, 0)
ON CONFLICT (key) DO UPDATE SET title = EXCLUDED.title, tier = EXCLUDED.tier, branch = EXCLUDED.branch,
  academy = EXCLUDED.academy, max_level = EXCLUDED.max_level, stat = EXCLUDED.stat, per_level = EXCLUDED.per_level,
  food = EXCLUDED.food, timber = EXCLUDED.timber, stone = EXCLUDED.stone, gold = EXCLUDED.gold, secs = EXCLUDED.secs,
  prereq = EXCLUDED.prereq, power_lv = EXCLUDED.power_lv, power_bonus = EXCLUDED.power_bonus;

INSERT INTO research_nodes (key, title, tier, branch, academy, max_level, stat, per_level, food, timber, stone, gold, secs, prereq, power_lv, power_bonus) VALUES
  ('MASTER_APOTHECARIES', 'Master Apothecaries', 4, 'ECONOMY', 23, 5, 'apothecary', 4, 850000, 850000, 380000, 90000, 21600, '{"APOTHECARY_RESERVES": 5, "SANCTUARY_WARDS": 2}', 2500, 0),
  ('OBSIDIAN_VAULTS', 'Obsidian Vaults', 4, 'ECONOMY', 24, 5, 'vault', 10, 1100000, 1100000, 500000, 120000, 25200, '{"HIDDEN_CELLARS_III": 5, "SOVEREIGN_CARAVANS": 3}', 2500, 0),
  ('CROWN_TREASURY', 'Crown Treasury', 4, 'ECONOMY', 25, 5, 'treasury', 8, 1400000, 1400000, 650000, 160000, 32400, '{"ROYAL_MINTING": 5, "OBSIDIAN_VAULTS": 3}', 2500, 0),
  ('T3_INFANTRY_DRILLS', 'Tier 3 Infantry Drills', 3, 'COMBAT', 13, 1, 'unlock_inf', 3, 300000, 260000, 120000, 25000, 7200, '{"TEMPERED_BLADES_II": 5, "IRONBOUND_AEGIS_II": 3}', 0, 8500),
  ('WATCHTOWER_ENCRYPTION', 'Watchtower Encryption', 3, 'COMBAT', 15, 5, 'recon', 6, 180000, 180000, 80000, 16000, 4500, '{"RECON_COUNTER_SPY": 5}', 1600, 0),
  ('T3_CAVALRY_DRILLS', 'Tier 3 Cavalry Drills', 3, 'COMBAT', 13, 1, 'unlock_cav', 3, 300000, 260000, 120000, 25000, 7200, '{"LIGHT_BARDING_II": 5, "IRONBOUND_AEGIS_II": 3}', 0, 8500),
  ('T3_RANGED_DRILLS', 'Tier 3 Ranged Drills', 3, 'COMBAT', 14, 1, 'unlock_rng', 3, 340000, 340000, 140000, 30000, 9000, '{"BODKIN_SIEGE_MASTERY_II": 5, "IRONBOUND_AEGIS_II": 3}', 0, 8500),
  ('STEEL_FORGING_III', 'Steel Forging III', 3, 'COMBAT', 16, 5, 'atk_ic', 4, 220000, 200000, 95000, 20000, 5400, '{"T3_INFANTRY_DRILLS": 1, "T3_CAVALRY_DRILLS": 1}', 1600, 0),
  ('T3_SIEGE_DRILLS', 'Tier 3 Siege Drills', 3, 'COMBAT', 14, 1, 'unlock_sie', 3, 340000, 340000, 160000, 30000, 9000, '{"BODKIN_SIEGE_MASTERY_II": 5, "IRONBOUND_AEGIS_II": 3}', 0, 8500),
  ('CAVALRY_SHOCK_CHARGE', 'Cavalry Shock Charge', 3, 'COMBAT', 17, 5, 'charge', 3, 260000, 240000, 110000, 25000, 6300, '{"STEEL_FORGING_III": 2}', 1600, 0),
  ('HEAVY_BALLISTICS_III', 'Heavy Ballistics III', 3, 'COMBAT', 16, 5, 'atk_rs', 4, 220000, 220000, 100000, 20000, 5400, '{"T3_RANGED_DRILLS": 1, "T3_SIEGE_DRILLS": 1}', 1600, 0),
  ('PHALANX_PLATE_III', 'Phalanx & Plate III', 3, 'COMBAT', 18, 5, 'def_all', 3.5, 300000, 300000, 130000, 30000, 7200, '{"STEEL_FORGING_III": 3, "HEAVY_BALLISTICS_III": 3}', 1600, 0),
  ('SIEGE_WALL_BREAKERS', 'Siege Wall-Breakers', 3, 'COMBAT', 18, 5, 'breach', 5, 300000, 300000, 140000, 30000, 7200, '{"HEAVY_BALLISTICS_III": 3}', 1600, 0),
  ('WARLORD_CONDITIONING_III', 'Warlord Conditioning III', 3, 'COMBAT', 19, 5, 'hp_all', 3.5, 360000, 360000, 160000, 36000, 9000, '{"PHALANX_PLATE_III": 3}', 1600, 0),
  ('SOVEREIGN_WAR_CRY', 'Sovereign War-Cry', 3, 'COMBAT', 20, 5, 'warcry', 2.5, 450000, 450000, 200000, 45000, 10800, '{"WARLORD_CONDITIONING_III": 3, "CAVALRY_SHOCK_CHARGE": 3, "WAR_STANDARDS_II": 3}', 1600, 12000),
  ('T4_ROYAL_GUARD', 'Tier 4 Royal Guard', 4, 'COMBAT', 21, 1, 'unlock_inf', 4, 1500000, 1300000, 650000, 150000, 43200, '{"T3_INFANTRY_DRILLS": 1, "STEEL_FORGING_III": 5}', 0, 35000),
  ('CIPHER_BEACON_MASTERY', 'Cipher & Beacon Mastery', 4, 'COMBAT', 22, 5, 'recon', 8, 750000, 750000, 320000, 80000, 18000, '{"WATCHTOWER_ENCRYPTION": 5}', 5000, 0),
  ('T4_DREAD_LANCERS', 'Tier 4 Dread Lancers', 4, 'COMBAT', 21, 1, 'unlock_cav', 4, 1500000, 1300000, 650000, 150000, 43200, '{"T3_CAVALRY_DRILLS": 1, "CAVALRY_SHOCK_CHARGE": 5}', 0, 35000),
  ('T4_MARKSMEN', 'Tier 4 Marksmen', 4, 'COMBAT', 22, 1, 'unlock_rng', 4, 1700000, 1700000, 750000, 180000, 50400, '{"T3_RANGED_DRILLS": 1, "HEAVY_BALLISTICS_III": 5}', 0, 35000),
  ('T4_LEVIATHAN_SIEGE', 'Tier 4 Leviathan Siege', 4, 'COMBAT', 22, 1, 'unlock_sie', 4, 1700000, 1700000, 850000, 180000, 50400, '{"T3_SIEGE_DRILLS": 1, "SIEGE_WALL_BREAKERS": 5}', 0, 35000),
  ('SOVEREIGN_ARMS_IV', 'Sovereign Arms IV', 4, 'COMBAT', 23, 5, 'atk_all', 5, 1100000, 1100000, 500000, 120000, 25200, '{"T4_ROYAL_GUARD": 1, "T4_DREAD_LANCERS": 1, "T4_MARKSMEN": 1}', 5000, 0),
  ('ARMOR_PIERCING', 'Armor Piercing', 4, 'COMBAT', 23, 5, 'lethality', 3, 1250000, 1250000, 550000, 140000, 28800, '{"SOVEREIGN_ARMS_IV": 2}', 5000, 0),
  ('SOVEREIGN_BULWARK_IV', 'Sovereign Bulwark IV', 4, 'COMBAT', 24, 5, 'bulwark', 5, 1300000, 1300000, 600000, 150000, 28800, '{"PHALANX_PLATE_III": 5, "WARLORD_CONDITIONING_III": 5}', 5000, 0),
  ('DAMAGE_MITIGATION', 'Damage Mitigation', 4, 'COMBAT', 24, 5, 'mitigation', 2.5, 1450000, 1450000, 650000, 170000, 32400, '{"SOVEREIGN_BULWARK_IV": 2, "BATTLEFIELD_TRIAGE": 2}', 5000, 0),
  ('SOVEREIGN_DOMINION', 'Sovereign Dominion', 4, 'COMBAT', 25, 5, 'dominion', 4, 2000000, 2000000, 900000, 250000, 43200, '{"ARMOR_PIERCING": 3, "DAMAGE_MITIGATION": 3, "SOVEREIGN_WAR_CRY": 5}', 50000, 0)
ON CONFLICT (key) DO UPDATE SET title = EXCLUDED.title, tier = EXCLUDED.tier, branch = EXCLUDED.branch,
  academy = EXCLUDED.academy, max_level = EXCLUDED.max_level, stat = EXCLUDED.stat, per_level = EXCLUDED.per_level,
  food = EXCLUDED.food, timber = EXCLUDED.timber, stone = EXCLUDED.stone, gold = EXCLUDED.gold, secs = EXCLUDED.secs,
  prereq = EXCLUDED.prereq, power_lv = EXCLUDED.power_lv, power_bonus = EXCLUDED.power_bonus;

INSERT INTO research_nodes (key, title, tier, branch, academy, max_level, stat, per_level, food, timber, stone, gold, secs, prereq, power_lv, power_bonus) VALUES
  ('ARCANE_FOCUS_I', 'Arcane Focus I', 1, 'ARCANE', 1, 3, 'atk_mage', 2.5, 1800, 1800, 500, 0, 90, '{}', 250, 0),
  ('MANA_WARDS_I', 'Mana Wards I', 1, 'ARCANE', 3, 5, 'mward', 2, 3000, 3000, 1000, 0, 150, '{"ARCANE_FOCUS_I": 2}', 250, 0),
  ('T2_MAGE_DRILLS', 'Tier 2 Mage Drills', 2, 'ARCANE', 6, 1, 'unlock_mag', 2, 40000, 38000, 16000, 2000, 1200, '{"ARCANE_FOCUS_I": 3, "MANA_WARDS_I": 3}', 0, 2500),
  ('ARCANE_FOCUS_II', 'Arcane Focus II', 2, 'ARCANE', 8, 5, 'atk_mage', 3.5, 30000, 30000, 12000, 2000, 840, '{"T2_MAGE_DRILLS": 1}', 600, 0),
  ('LEYLINE_CONDUIT', 'Leyline Conduit', 2, 'ARCANE', 10, 5, 'mage_dmg', 3, 45000, 45000, 18000, 3000, 1080, '{"ARCANE_FOCUS_II": 3, "MANA_WARDS_I": 5}', 600, 0),
  ('MANA_WARDS_II', 'Mana Wards II', 2, 'ARCANE', 12, 5, 'mward', 3, 60000, 60000, 25000, 5000, 1320, '{"LEYLINE_CONDUIT": 3}', 600, 0),
  ('T3_MAGE_DRILLS', 'Tier 3 Mage Drills', 3, 'ARCANE', 14, 1, 'unlock_mag', 3, 340000, 320000, 140000, 30000, 9000, '{"ARCANE_FOCUS_II": 5, "MANA_WARDS_II": 3}', 0, 8500),
  ('ARCANE_FOCUS_III', 'Arcane Focus III', 3, 'ARCANE', 16, 5, 'atk_mage', 4.5, 220000, 220000, 95000, 22000, 5400, '{"T3_MAGE_DRILLS": 1}', 1600, 0),
  ('SPELL_SHATTER', 'Spell Shatter', 3, 'ARCANE', 18, 5, 'mage_pierce', 3, 300000, 300000, 130000, 30000, 7200, '{"ARCANE_FOCUS_III": 3, "MANA_WARDS_II": 5}', 1600, 0),
  ('T4_ARCHMAGE', 'Tier 4 Archmage', 4, 'ARCANE', 22, 1, 'unlock_mag', 4, 1700000, 1700000, 750000, 180000, 50400, '{"ARCANE_FOCUS_III": 5, "SPELL_SHATTER": 3}', 0, 35000),
  ('ARCANE_MASTERY_IV', 'Arcane Mastery IV', 4, 'ARCANE', 24, 5, 'arcane_m', 4.5, 1300000, 1300000, 600000, 150000, 28800, '{"T4_ARCHMAGE": 1}', 5000, 0),
  ('CATACLYSMIC_SURGE', 'Cataclysmic Surge', 4, 'ARCANE', 25, 5, 'surge', 4, 1800000, 1800000, 850000, 220000, 39600, '{"ARCANE_MASTERY_IV": 3, "SPELL_SHATTER": 5}', 5000, 0),
  ('PERIMETER_STAKES', 'Perimeter Stakes', 1, 'TRAPS', 1, 3, 'trap_atk', 3, 1000, 1500, 500, 0, 60, '{}', 250, 0),
  ('PIT_PALISADE_CRAFT', 'Pit & Palisade Craft', 1, 'TRAPS', 3, 5, 'pit_palisade', 4, 2500, 3500, 1500, 0, 150, '{"PERIMETER_STAKES": 2}', 250, 0),
  ('REINFORCED_TRAPS_II', 'Reinforced Traps II', 2, 'TRAPS', 7, 5, 'trap_ah', 4, 22000, 30000, 12000, 1500, 660, '{"PIT_PALISADE_CRAFT": 5}', 600, 0),
  ('TRAP_WORKS_EXPANSION_II', 'Trap Works Expansion II', 2, 'TRAPS', 9, 5, 'trap_cap', 6, 28000, 38000, 16000, 2000, 900, '{"REINFORCED_TRAPS_II": 2}', 600, 0),
  ('RAPID_TRAP_RESET', 'Rapid Trap Reset', 2, 'TRAPS', 12, 5, 'trap_reset', 5, 55000, 70000, 30000, 5000, 1320, '{"TRAP_WORKS_EXPANSION_II": 3}', 600, 0),
  ('REINFORCED_TRAPS_III', 'Reinforced Traps III', 3, 'TRAPS', 15, 5, 'trap_ah', 5, 160000, 210000, 95000, 18000, 4200, '{"REINFORCED_TRAPS_II": 5, "RAPID_TRAP_RESET": 2}', 1600, 0),
  ('BASTION_TRAP_CAP_III', 'Bastion Trap Cap III', 3, 'TRAPS', 18, 5, 'bastion_cap', 6, 260000, 340000, 150000, 30000, 7200, '{"TRAP_WORKS_EXPANSION_II": 5, "REINFORCED_TRAPS_III": 2}', 1600, 0),
  ('ARCANE_SIEGE_TRAPS_IV', 'Arcane & Siege Traps IV', 4, 'TRAPS', 22, 5, 'trap_ah', 6, 750000, 950000, 450000, 110000, 19800, '{"REINFORCED_TRAPS_III": 5, "RAPID_TRAP_RESET": 5}', 5000, 0),
  ('CITADEL_RAMPART_MASTERY', 'Citadel Rampart Mastery', 4, 'TRAPS', 25, 5, 'rampart', 5, 1600000, 2000000, 1000000, 240000, 37800, '{"ARCANE_SIEGE_TRAPS_IV": 3, "BASTION_TRAP_CAP_III": 3}', 5000, 0)
ON CONFLICT (key) DO UPDATE SET title = EXCLUDED.title, tier = EXCLUDED.tier, branch = EXCLUDED.branch,
  academy = EXCLUDED.academy, max_level = EXCLUDED.max_level, stat = EXCLUDED.stat, per_level = EXCLUDED.per_level,
  food = EXCLUDED.food, timber = EXCLUDED.timber, stone = EXCLUDED.stone, gold = EXCLUDED.gold, secs = EXCLUDED.secs,
  prereq = EXCLUDED.prereq, power_lv = EXCLUDED.power_lv, power_bonus = EXCLUDED.power_bonus;

DELETE FROM research_nodes WHERE key NOT IN ('MASONRY_TOOLS', 'DRAFTING_TABLES', 'FIELD_TRIAGE', 'WARD_EXPANSION_I', 'DRILL_CADENCE', 'SIGNAL_RUNNERS', 'FORCED_MARCH_I', 'CROP_ROTATION_I', 'SAWMILL_TEETH_I', 'STONE_WEDGES_I', 'FORAGING_CARTS', 'PACK_MULES_I', 'HIDDEN_CELLARS_I', 'QUARRY_PICKS', 'TEMPERED_BLADES_I', 'LIGHT_BARDING_I', 'BODKIN_TIPS_I', 'TORSION_SPRINGS_I', 'SHIELD_WALL_I', 'FLANK_DISCIPLINE_I', 'PADDED_GAMBESONS_I', 'VITALITY_CONDITIONING', 'BANNER_COMMAND_I', 'MASONRY_TOOLS_II', 'SIGNAL_RUNNERS_II', 'DRAFTING_TABLES_II', 'WARD_EXPANSION_II', 'DRILL_CADENCE_II', 'WAR_STANDARDS', 'FORCED_MARCH_II', 'BANNER_COMMAND_II', 'CROP_ROTATION_II', 'STONE_WEDGES_II', 'SAWMILL_TEETH_II', 'FORAGING_CARTS_II', 'HIDDEN_CELLARS_II', 'PACK_MULES_II', 'QUARRY_PICKS_II', 'T2_INFANTRY_DRILLS', 'RECON_COUNTER_SPY', 'T2_CAVALRY_DRILLS', 'TEMPERED_BLADES_II', 'MONSTER_TRACKING', 'LIGHT_BARDING_II', 'T2_RANGED_DRILLS', 'T2_SIEGE_DRILLS', 'BODKIN_SIEGE_MASTERY_II', 'IRONBOUND_AEGIS_II', 'MASONRY_TOOLS_III', 'SIGNAL_RUNNERS_III', 'DRAFTING_TABLES_III', 'WARD_EXPANSION_III', 'DRILL_CADENCE_III', 'ALLIED_GARRISONING', 'WAR_STANDARDS_II', 'FORCED_MARCH_III', 'BANNER_COMMAND_III', 'CROP_TIMBER_MASTERY', 'DEEP_SHAFT_MINING', 'QUARTERMASTER_WAGONS', 'APOTHECARY_RESERVES', 'PACK_MULES_III', 'HIDDEN_CELLARS_III', 'ROYAL_MINTING', 'GRAND_ARCHITECTURE', 'ROYAL_CONSCRIPTION', 'SIGNAL_RUNNERS_IV', 'SANCTUARY_WARDS', 'BATTLEFIELD_TRIAGE', 'WAR_STANDARDS_III', 'RELENTLESS_VANGUARD', 'BANNER_COMMAND_IV', 'IMPERIAL_ESTATES', 'SOVEREIGN_CARAVANS', 'GUILD_SUPPLY_LINES', 'MASTER_APOTHECARIES', 'OBSIDIAN_VAULTS', 'CROWN_TREASURY', 'T3_INFANTRY_DRILLS', 'WATCHTOWER_ENCRYPTION', 'T3_CAVALRY_DRILLS', 'T3_RANGED_DRILLS', 'STEEL_FORGING_III', 'T3_SIEGE_DRILLS', 'CAVALRY_SHOCK_CHARGE', 'HEAVY_BALLISTICS_III', 'PHALANX_PLATE_III', 'SIEGE_WALL_BREAKERS', 'WARLORD_CONDITIONING_III', 'SOVEREIGN_WAR_CRY', 'T4_ROYAL_GUARD', 'CIPHER_BEACON_MASTERY', 'T4_DREAD_LANCERS', 'T4_MARKSMEN', 'T4_LEVIATHAN_SIEGE', 'SOVEREIGN_ARMS_IV', 'ARMOR_PIERCING', 'SOVEREIGN_BULWARK_IV', 'DAMAGE_MITIGATION', 'SOVEREIGN_DOMINION', 'ARCANE_FOCUS_I', 'MANA_WARDS_I', 'T2_MAGE_DRILLS', 'ARCANE_FOCUS_II', 'LEYLINE_CONDUIT', 'MANA_WARDS_II', 'T3_MAGE_DRILLS', 'ARCANE_FOCUS_III', 'SPELL_SHATTER', 'T4_ARCHMAGE', 'ARCANE_MASTERY_IV', 'CATACLYSMIC_SURGE', 'PERIMETER_STAKES', 'PIT_PALISADE_CRAFT', 'REINFORCED_TRAPS_II', 'TRAP_WORKS_EXPANSION_II', 'RAPID_TRAP_RESET', 'REINFORCED_TRAPS_III', 'BASTION_TRAP_CAP_III', 'ARCANE_SIEGE_TRAPS_IV', 'CITADEL_RAMPART_MASTERY');

-- ===== 50b: reading research =====

-- How much a research stat feeds what the game asks for. Most stats feed one thing; some feed
-- several (Grand Architecture is build and research speed, Sovereign Dominion is attack, defence and HP).
CREATE OR REPLACE FUNCTION cf_stat_weight(p_want text, p_have text) RETURNS numeric
LANGUAGE sql IMMUTABLE AS $$
  SELECT CASE
    WHEN p_want = p_have THEN 1
    WHEN p_want = 'build_speed'    AND p_have = 'build_research' THEN 1
    WHEN p_want = 'research_speed' AND p_have = 'build_research' THEN 1
    WHEN p_want = 'heal_speed'     AND p_have = 'apothecary' THEN 1.25      -- Master Apothecaries: -4% cost, +5% speed
    WHEN p_want = 'heal_cost'      AND p_have = 'apothecary' THEN 1
    WHEN p_want IN ('food_yield', 'timber_yield') AND p_have IN ('ft_yield', 'all_yield') THEN 1
    WHEN p_want = 'stone_yield' AND p_have IN ('sg_yield', 'all_yield') THEN 1
    WHEN p_want = 'gold_yield'  AND p_have IN ('sg_yield', 'all_yield', 'treasury') THEN 1
    WHEN p_want IN ('gather_food', 'gather_timber') AND p_have IN ('gather_fw', 'gather_all', 'caravan') THEN 1
    WHEN p_want = 'gather_stone' AND p_have IN ('gather_so', 'gather_all', 'caravan') THEN 1
    WHEN p_want = 'gather_gold'  AND p_have IN ('gather_so', 'gather_all', 'caravan', 'treasury') THEN 1
    WHEN p_want = 'load' AND p_have = 'caravan' THEN 1
    WHEN p_want IN ('atk_infantry', 'atk_pikemen') AND p_have IN ('atk_inf', 'atk_ic') THEN 1
    WHEN p_want = 'atk_cavalry' AND p_have IN ('atk_cav', 'atk_ic') THEN 1
    WHEN p_want IN ('atk_archers', 'atk_mages') AND p_have IN ('atk_rng', 'atk_rs') THEN 1
    WHEN p_want = 'atk_mages' AND p_have IN ('atk_mage', 'mage_dmg', 'surge', 'arcane_m') THEN 1
    WHEN p_want = 'def_mages' AND p_have IN ('mward', 'arcane_m') THEN 1
    WHEN p_want = 'hp_mages'  AND p_have IN ('mward', 'arcane_m') THEN 1
    WHEN p_want = 'pierce_mages' AND p_have = 'mage_pierce' THEN 1
    WHEN p_want = 'atk_siege' AND p_have IN ('atk_sie', 'atk_rs') THEN 1
    WHEN p_want IN ('def_infantry', 'def_pikemen') AND p_have = 'def_inf' THEN 1
    WHEN p_want = 'def_cavalry' AND p_have = 'def_cav' THEN 1
    WHEN p_want IN ('def_archers', 'def_mages', 'def_siege') AND p_have = 'def_rs' THEN 1
    WHEN p_want = 'atk_global' AND p_have IN ('atk_all', 'dominion') THEN 1
    WHEN p_want = 'def_global' AND p_have IN ('def_all', 'aegis', 'bulwark', 'dominion') THEN 1
    WHEN p_want = 'hp_global'  AND p_have IN ('hp_all', 'aegis', 'bulwark', 'dominion') THEN 1
    WHEN p_want = 'trap_atk' AND p_have IN ('trap_ah', 'rampart') THEN 1
    WHEN p_want = 'trap_hp'  AND p_have IN ('trap_ah', 'rampart') THEN 1
    WHEN p_want = 'trap_cap' AND p_have IN ('pit_palisade', 'bastion_cap', 'rampart') THEN 1
    WHEN p_want = 'trap_cost' AND p_have IN ('pit_palisade', 'bastion_cap') THEN 1   -- traps build at once, so build speed = cheaper
    WHEN p_want = 'trap_cost' AND p_have = 'trap_reset' THEN 0.6                     -- Rapid Trap Reset: -3% per level
    WHEN p_want = 'trap_recover' AND p_have IN ('trap_reset', 'rampart') THEN 1
    WHEN p_want = 'dealt'  AND p_have = 'warcry' THEN 1
    WHEN p_want = 'red'    AND p_have = 'mitigation' THEN 1
    WHEN p_want = 'pierce' AND p_have = 'lethality' THEN 1
    ELSE 0 END
$$;

-- Total of a stat from a research map, e.g. cf_rstat(p.research, 'march_speed') -> 9.0.
CREATE OR REPLACE FUNCTION cf_rstat(p_research jsonb, p_want text) RETURNS numeric
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT coalesce(sum(LEAST(GREATEST(coalesce((p_research->>n.key)::int, 0), 0), n.max_level) * n.per_level
                      * cf_stat_weight(p_want, n.stat)), 0)
    FROM research_nodes n WHERE cf_stat_weight(p_want, n.stat) <> 0
$$;

-- Power from research: power_lv per level, plus power_bonus once it's been researched.
CREATE OR REPLACE FUNCTION cf_research_power(p_research jsonb) RETURNS bigint
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT coalesce(sum(lv * n.power_lv + CASE WHEN lv >= 1 THEN n.power_bonus ELSE 0 END), 0)::bigint
    FROM research_nodes n, LATERAL (SELECT LEAST(GREATEST(coalesce((p_research->>n.key)::int, 0), 0), n.max_level) AS lv) l
$$;

-- March slots: 3, +1 per Signal Runners.
CREATE OR REPLACE FUNCTION cf_march_slots(p_research jsonb) RETURNS int
LANGUAGE sql STABLE AS $$ SELECT 3 + cf_rstat(p_research, 'march_slots')::int $$;

-- Troops one march can hold: 1,200 + 350 per Keep level + Banner Command.
CREATE OR REPLACE FUNCTION cf_march_cap(p players) RETURNS bigint
LANGUAGE sql STABLE AS $$ SELECT (1200 + 350 * GREATEST(p.keep_level, 1) + cf_rstat(p.research, 'march_cap'))::bigint $$;

-- Troops a rally can hold: 25,000 + 14,000 per Alliance Hall level of the leader + War Standards.
CREATE OR REPLACE FUNCTION cf_rally_cap(p players) RETURNS bigint
LANGUAGE sql STABLE AS $$ SELECT (25000 + 14000 * GREATEST(p.alliance_hall_level, 1) + cf_rstat(p.research, 'rally_cap'))::bigint $$;

-- What the Storehouse hides from raiders, with Hidden Cellars and Obsidian Vaults.
CREATE OR REPLACE FUNCTION cf_vault_safe(p players) RETURNS bigint
LANGUAGE sql STABLE AS $$ SELECT round(cf_storehouse_safe(p.storehouse_level) * (1 + cf_rstat(p.research, 'vault') / 100))::bigint $$;

-- Hospital beds: the building, the Surgeons talent, VIP, Field Medicine, then Ward Expansion's flat beds.
CREATE OR REPLACE FUNCTION cf_player_beds(pl players) RETURNS bigint
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT (floor(cf_hospital_beds(pl.hospital_level) * (1 + (cf_talent_pct(pl.talents, 'SURGEONS') + cf_vip_pct(pl.id, 'beds')
          + cf_research_bonus(pl.id, 'FIELD_MEDICINE')) / 100.0)) + cf_rstat(pl.research, 'beds'))::bigint
$$;

-- Troop class for troop-tier drills: pikemen go with the infantry, mages have their own (Arcane).
CREATE OR REPLACE FUNCTION cf_troop_class(k text) RETURNS text
LANGUAGE sql IMMUTABLE AS $$
  SELECT CASE WHEN k IN ('infantry', 'pikemen') THEN 'inf' WHEN k = 'cavalry' THEN 'cav' WHEN k = 'siege' THEN 'sie'
              WHEN k = 'mages' THEN 'mag' ELSE 'rng' END
$$;

-- Has this lord researched the drills for tier p_tier of troop k?
CREATE OR REPLACE FUNCTION cf_tier_researched(p_research jsonb, k text, p_tier int) RETURNS boolean
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT EXISTS (SELECT 1 FROM research_nodes n WHERE n.stat = 'unlock_' || cf_troop_class(k) AND n.per_level = p_tier
                   AND coalesce((p_research->>n.key)::int, 0) >= 1)
$$;

-- Building level each tier needs: II at 5, III at 10, IV at 21 (22 for ranged and siege), V at 25.
CREATE OR REPLACE FUNCTION cf_tier_unlock_level(p_tier int, k text) RETURNS int
LANGUAGE sql IMMUTABLE AS $$
  SELECT CASE WHEN p_tier <= 1 THEN 1 WHEN p_tier = 2 THEN 5 WHEN p_tier = 3 THEN 10
              WHEN p_tier = 4 THEN CASE WHEN k IN ('archers', 'mages', 'siege') THEN 22 ELSE 21 END ELSE 25 END
$$;

-- Tier 2 and above: Banner Command I, Signal Runners and Academy 6.
CREATE OR REPLACE FUNCTION cf_tier2_open(p players) RETURNS boolean
LANGUAGE sql STABLE AS $$
  SELECT p.academy_level >= 6 AND coalesce((p.research->>'BANNER_COMMAND_I')::int, 0) >= 1
     AND coalesce((p.research->>'SIGNAL_RUNNERS')::int, 0) >= 1
$$;

-- Research speed: Drafting Tables (and Grand Architecture) plus 1% per Academy level.
CREATE OR REPLACE FUNCTION cf_research_speed(p players) RETURNS numeric
LANGUAGE sql STABLE AS $$ SELECT cf_rstat(p.research, 'research_speed') + GREATEST(p.academy_level, 1) $$;

-- Cost and time of a level: round(base * g^(level - 1)), g = 1.45 in Tier 1, 1.50 after.
CREATE OR REPLACE FUNCTION cf_node_cost(p_key text, p_level int,
  OUT food bigint, OUT timber bigint, OUT stone bigint, OUT gold bigint, OUT secs int)
LANGUAGE plpgsql STABLE SECURITY DEFINER SET search_path = public AS $$
DECLARE n research_nodes; g numeric;
BEGIN
  SELECT * INTO n FROM research_nodes WHERE key = p_key;
  IF NOT FOUND THEN RAISE EXCEPTION 'Unknown research %', p_key; END IF;
  g := power(CASE WHEN n.tier = 1 THEN 1.45 ELSE 1.50 END, GREATEST(p_level, 1) - 1);
  food := round(n.food * g); timber := round(n.timber * g); stone := round(n.stone * g); gold := round(n.gold * g);
  secs := round(n.secs * g)::int;
END $$;

-- The old bonuses now also count the new researches that do the same job.
CREATE OR REPLACE FUNCTION cf_research_bonus(p_player uuid, p_key text) RETURNS numeric
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT coalesce((research->>p_key)::int, 0)
         * coalesce((SELECT per_level FROM research_nodes WHERE key = p_key), (cf_research_def(p_key)).per_level)
       + CASE p_key
           WHEN 'MASONRY'        THEN cf_talent_pct(talents, 'MASONS') + cf_title_pct(id, 'eco') + cf_rstat(research, 'build_speed')
           WHEN 'DRILL_DOCTRINE' THEN cf_talent_pct(talents, 'DRILLMASTERS') + cf_vip_pct(id, 'train') + cf_rstat(research, 'train_speed')
           WHEN 'CARTOGRAPHY'    THEN cf_talent_pct(talents, 'LOGISTICS') + cf_vip_pct(id, 'march') + cf_rstat(research, 'march_speed')
           WHEN 'WEAPON_FORGING' THEN cf_talent_pct(talents, 'WARLORD')
           WHEN 'SIEGECRAFT'     THEN cf_talent_pct(talents, 'SIEGE_MASTER')
           WHEN 'DRAGONLORE'     THEN cf_rstat(research, 'monster')
           WHEN 'HERBOLOGY'      THEN cf_rstat(research, 'heal_cost')
           WHEN 'FOOD_YIELD'     THEN cf_talent_pct(talents, 'STEWARDS') + cf_title_pct(id, 'eco') + cf_vip_pct(id, 'yield') + cf_rstat(research, 'food_yield')
           WHEN 'TIMBER_YIELD'   THEN cf_talent_pct(talents, 'STEWARDS') + cf_title_pct(id, 'eco') + cf_vip_pct(id, 'yield') + cf_rstat(research, 'timber_yield')
           WHEN 'STONE_YIELD'    THEN cf_talent_pct(talents, 'STEWARDS') + cf_title_pct(id, 'eco') + cf_vip_pct(id, 'yield') + cf_rstat(research, 'stone_yield')
           WHEN 'GOLD_YIELD'     THEN cf_talent_pct(talents, 'STEWARDS') + cf_title_pct(id, 'eco') + cf_vip_pct(id, 'yield') + cf_rstat(research, 'gold_yield')
           ELSE 0 END
    FROM players WHERE id = p_player
$$;

-- ===== 50c: starting research =====

CREATE OR REPLACE FUNCTION start_research(p_key text) RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE
  p players := cf_me_for_update(); n research_nodes; d record; c record; cur int; k text; need int; par text; secs int;
BEGIN
  IF p.research_key IS NOT NULL THEN RAISE EXCEPTION 'Your scholars are already researching.'; END IF;
  cur := coalesce((p.research->>p_key)::int, 0);
  SELECT * INTO n FROM research_nodes WHERE key = p_key;
  IF FOUND THEN
    IF p.academy_level < n.academy THEN RAISE EXCEPTION 'Needs the Research Academy at level %.', n.academy; END IF;
    IF n.tier >= 2 AND NOT cf_tier2_open(p) THEN
      RAISE EXCEPTION 'Tier 2 research needs Banner Command I, Signal Runners and the Academy at level 6.';
    END IF;
    FOR k, need IN SELECT key, value::int FROM jsonb_each_text(n.prereq) LOOP
      IF coalesce((p.research->>k)::int, 0) < need THEN
        RAISE EXCEPTION 'Research % to level % first.', coalesce((SELECT title FROM research_nodes WHERE key = k), k), need;
      END IF;
    END LOOP;
    IF cur >= n.max_level THEN RAISE EXCEPTION 'Already fully researched.'; END IF;
    c := cf_node_cost(p_key, cur + 1);
  ELSE
    IF p_key IN ('FOOD_YIELD', 'TIMBER_YIELD', 'STONE_YIELD', 'MASONRY', 'DRILL_DOCTRINE', 'CARTOGRAPHY', 'FIELD_MEDICINE') THEN
      RAISE EXCEPTION 'That research was replaced by the new Academy tiers.';
    END IF;
    d := cf_research_def(p_key);   -- raises for unknown keys
    IF p.academy_level < GREATEST(6, d.req_academy) THEN
      RAISE EXCEPTION 'Needs the Research Academy at level %.', GREATEST(6, d.req_academy);
    END IF;
    IF NOT cf_tier2_open(p) THEN
      RAISE EXCEPTION 'Mastery research needs Banner Command I, Signal Runners and the Academy at level 6.';
    END IF;
    par := CASE p_key WHEN 'SIEGECRAFT' THEN 'WEAPON_FORGING' WHEN 'DRAGONLORE' THEN 'SIEGECRAFT'
                      WHEN 'TRAPCRAFT' THEN 'FORTIFICATION' WHEN 'IRON_DISCIPLINE' THEN 'FORTIFICATION' END;
    IF cur = 0 AND par IS NOT NULL AND coalesce((p.research->>par)::int, 0) < 3 THEN
      RAISE EXCEPTION 'Research the one above it to level 3 first.';
    END IF;
    IF cur >= d.max_level THEN RAISE EXCEPTION 'Already fully researched.'; END IF;
    IF cur >= p.academy_level THEN RAISE EXCEPTION 'Upgrade the Research Academy to research further.'; END IF;
    c := cf_research_cost(p_key, cur + 1);
  END IF;
  IF p.food < c.food OR p.timber < c.timber OR p.stone < c.stone OR p.gold < c.gold THEN
    RAISE EXCEPTION 'Insufficient resources for this research.';
  END IF;
  secs := GREATEST(1, ceil(c.secs * (1 - LEAST(cf_research_speed(p), 90) / 100.0)))::int;
  UPDATE players SET food = food - c.food, timber = timber - c.timber, stone = stone - c.stone, gold = gold - c.gold,
         research_key = p_key, research_ends_at = now() + make_interval(secs => secs)
   WHERE id = p.id RETURNING * INTO p;
  RETURN p;
END $$;
REVOKE ALL ON FUNCTION start_research(text) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION start_research(text) TO authenticated;

-- ===== 50d: battle bonuses from research =====
-- Per-class attack/defence go in as atk_<troop> / def_<troop>; Armor Piercing as 'pierce',
-- Damage Mitigation as 'red', Sovereign War-Cry as extra 'dealt', Cavalry Shock Charge as 'charge',
-- Siege Wall-Breakers as 'breach'.
CREATE OR REPLACE FUNCTION cf_sim_buffs(p players, p_target text, p_rally boolean, p_home boolean) RETURNS jsonb
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT jsonb_build_object(
    'atk', cf_parts_sum(cf_atk_parts(p, p_target)) + cf_rstat(p.research, 'atk_global'),
    'def', cf_parts_sum(cf_def_parts(p)) + cf_rstat(p.research, 'def_global'),
    'hp', cf_lord_level(p.honor) + CASE WHEN p_home THEN p.keep_level ELSE 0 END + cf_rstat(p.research, 'hp_global'),
    'dealt', CASE WHEN p_rally THEN 18 ELSE 0 END + cf_rstat(p.research, 'dealt'),
    'red', cf_rstat(p.research, 'red'),
    'pierce', cf_rstat(p.research, 'pierce'),
    'charge', cf_rstat(p.research, 'charge'),
    'breach', cf_rstat(p.research, 'breach'))
  || (SELECT jsonb_object_agg('atk_' || k, cf_rstat(p.research, 'atk_' || k)) FROM unnest(cf_troop_keys()) k)
  || (SELECT jsonb_object_agg('def_' || k, cf_rstat(p.research, 'def_' || k)) FROM unnest(cf_troop_keys()) k)
  || jsonb_build_object('hp_mages', cf_rstat(p.research, 'hp_mages'), 'pierce_mages', cf_rstat(p.research, 'pierce_mages'),
                        'trap_hp', cf_rstat(p.research, 'trap_hp'))
$$;
REVOKE ALL ON FUNCTION cf_sim_buffs(players, text, boolean, boolean) FROM PUBLIC, anon, authenticated;

-- ===== 50e: march and rally capacity, gathering speed =====
-- Same as part 26 otherwise.

CREATE OR REPLACE FUNCTION dispatch_march(p_type text, p_target_type text, p_target_id text,
  p_troops jsonb, p_from_camp boolean DEFAULT false) RETURNS uuid
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE v_id uuid; me players; node world_nodes; res text; pct numeric;
BEGIN
  SELECT * INTO me FROM players WHERE id = auth.uid();
  IF FOUND AND cf_unit_count(p_troops) > cf_march_cap(me) THEN
    RAISE EXCEPTION 'A march holds at most % troops. Banner Command research raises it.', cf_march_cap(me);
  END IF;
  PERFORM cf_set_extra_troops(p_troops);
  v_id := dispatch_march(p_type, p_target_type, p_target_id, cf_tq(p_troops,'infantry'), cf_tq(p_troops,'cavalry'),
                         cf_tq(p_troops,'archers'), cf_tq(p_troops,'siege'), p_from_camp);
  UPDATE marches SET troop_power = round(troop_power * cf_tier_factor(player_id, troops_json)
         * CASE WHEN p_type IN ('RAID','ATTACK') THEN cf_attack_bonus(player_id, target_type) ELSE 1 END) WHERE id = v_id;
  -- gathering research: the army reaches the site sooner
  IF upper(p_type) = 'GATHER' THEN
    SELECT * INTO node FROM world_nodes WHERE id = p_target_id;
    IF FOUND THEN
      res := CASE GREATEST(coalesce(node.reward_food, 0), coalesce(node.reward_timber, 0), coalesce(node.reward_stone, 0), coalesce(node.reward_gold, 0))
               WHEN coalesce(node.reward_gold, 0) THEN 'gold' WHEN coalesce(node.reward_stone, 0) THEN 'stone'
               WHEN coalesce(node.reward_timber, 0) THEN 'timber' ELSE 'food' END;
      pct := LEAST(cf_rstat(me.research, 'gather_' || res), 75);
      IF pct > 0 THEN
        UPDATE marches SET arrives_at = departed_at + (arrives_at - departed_at) * (1 - pct / 100) WHERE id = v_id;
      END IF;
    END IF;
  END IF;
  RETURN v_id;
END $$;

CREATE OR REPLACE FUNCTION launch_rally(p_target_type text, p_target_id text, p_troops jsonb,
  p_wait_seconds int DEFAULT 60) RETURNS uuid
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE v_id uuid; v_old bigint; v_new bigint; me players;
BEGIN
  SELECT * INTO me FROM players WHERE id = auth.uid();
  IF FOUND AND cf_unit_count(p_troops) > LEAST(cf_march_cap(me), cf_rally_cap(me)) THEN
    RAISE EXCEPTION 'You can lead at most % troops yourself.', LEAST(cf_march_cap(me), cf_rally_cap(me));
  END IF;
  PERFORM cf_set_extra_troops(p_troops);
  v_id := launch_rally(p_target_type, p_target_id, cf_tq(p_troops,'infantry'), cf_tq(p_troops,'cavalry'),
                       cf_tq(p_troops,'archers'), cf_tq(p_troops,'siege'), p_wait_seconds);
  SELECT power INTO v_old FROM rally_participants WHERE rally_id = v_id AND player_id = auth.uid();
  v_new := round(v_old * cf_attack_bonus(auth.uid(), p_target_type) * cf_tier_factor(auth.uid(), p_troops));
  UPDATE rally_participants SET power = v_new WHERE rally_id = v_id AND player_id = auth.uid();
  UPDATE rallies SET total_power = total_power + (v_new - v_old) WHERE id = v_id;
  RETURN v_id;
END $$;

CREATE OR REPLACE FUNCTION join_rally(p_rally uuid, p_troops jsonb) RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE v_old bigint; v_new bigint; v_tt text; me players; lead players; v_total bigint;
BEGIN
  SELECT * INTO me FROM players WHERE id = auth.uid();
  IF FOUND AND cf_unit_count(p_troops) > cf_march_cap(me) THEN
    RAISE EXCEPTION 'A march holds at most % troops. Banner Command research raises it.', cf_march_cap(me);
  END IF;
  PERFORM cf_set_extra_troops(p_troops);
  PERFORM join_rally(p_rally, cf_tq(p_troops,'infantry'), cf_tq(p_troops,'cavalry'),
                     cf_tq(p_troops,'archers'), cf_tq(p_troops,'siege'));
  SELECT target_type INTO v_tt FROM rallies WHERE id = p_rally;
  SELECT * INTO lead FROM players WHERE id = (SELECT leader_id FROM rallies WHERE id = p_rally);
  SELECT coalesce(sum(cf_unit_count(troops_json)), 0) INTO v_total FROM rally_participants WHERE rally_id = p_rally;
  IF lead.id IS NOT NULL AND v_total > cf_rally_cap(lead) THEN
    RAISE EXCEPTION 'This rally holds % troops and has room for % more.', cf_rally_cap(lead),
      GREATEST(cf_rally_cap(lead) - (v_total - cf_unit_count(p_troops)), 0);
  END IF;
  SELECT power INTO v_old FROM rally_participants WHERE rally_id = p_rally AND player_id = auth.uid();
  IF v_old IS NULL THEN RETURN; END IF;
  v_new := round(v_old * cf_attack_bonus(auth.uid(), v_tt) * cf_tier_factor(auth.uid(), p_troops));
  UPDATE rally_participants SET power = v_new WHERE rally_id = p_rally AND player_id = auth.uid();
  UPDATE rallies SET total_power = total_power + (v_new - v_old) WHERE id = p_rally;
END $$;

-- What the app reads to show caps and slots.
CREATE OR REPLACE FUNCTION my_research_caps() RETURNS jsonb
LANGUAGE plpgsql STABLE SECURITY DEFINER SET search_path = public AS $$
DECLARE p players;
BEGIN
  SELECT * INTO p FROM players WHERE id = auth.uid();
  IF NOT FOUND THEN RETURN '{}'::jsonb; END IF;
  RETURN jsonb_build_object('march_slots', cf_march_slots(p.research), 'march_cap', cf_march_cap(p),
    'rally_cap', cf_rally_cap(p), 'beds', cf_player_beds(p), 'vault', cf_vault_safe(p),
    'research_speed', cf_research_speed(p), 'research_power', cf_research_power(p.research));
END $$;
REVOKE ALL ON FUNCTION my_research_caps() FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION my_research_caps() TO authenticated;

-- ===== 50o: trap research =====

-- Trap attack: +3% per wall level, Trapcraft, then the trap researches.
CREATE OR REPLACE FUNCTION cf_trap_buff(p players) RETURNS float8
LANGUAGE sql STABLE AS $$
  SELECT p.wall_level * 3 + coalesce((p.research->>'TRAPCRAFT')::int, 0) * 5.0 + cf_rstat(p.research, 'trap_atk')::float8
$$;

-- How many traps the wall holds, with the trap-capacity researches.
CREATE OR REPLACE FUNCTION cf_player_trap_cap(p players) RETURNS bigint
LANGUAGE sql STABLE AS $$ SELECT round(cf_trap_capacity(p.wall_level) * (1 + cf_rstat(p.research, 'trap_cap') / 100))::bigint $$;

-- After a defence, Rapid Trap Reset and Citadel Rampart Mastery put part of the broken traps back.
CREATE OR REPLACE FUNCTION cf_traps_recovered(d players, p_left jsonb) RETURNS jsonb
LANGUAGE sql STABLE AS $$
  SELECT jsonb_object_agg(t, cf_trap_count(p_left, t)
           + round(GREATEST(cf_trap_count(d.traps, t) - cf_trap_count(p_left, t), 0) * LEAST(cf_rstat(d.research, 'trap_recover'), 90) / 100)::bigint)
    FROM unnest(ARRAY['SPIKES', 'OIL', 'CROSSBOWS']) t
$$;

-- ===== 50f: Signal Runners add march slots (dispatch_march from part 18, slot limit only) =====

CREATE OR REPLACE FUNCTION dispatch_march(p_type text, p_target_type text, p_target_id text,
  p_infantry bigint, p_cavalry bigint, p_archers bigint, p_siege bigint,
  p_from_camp boolean DEFAULT false) RETURNS uuid
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE
  me players := cf_me_for_update();
  t record; v_troops jsonb; v_secs int; v_id uuid; sh strongholds;
  v_camp camps; src players;
BEGIN
  src := me;
  IF p_from_camp THEN
    SELECT * INTO v_camp FROM camps WHERE player_id = me.id AND status = 'CAMPED' FOR UPDATE;
    IF NOT FOUND THEN RAISE EXCEPTION 'You have no camp set up in another realm.'; END IF;
    src.home_realm_id := v_camp.realm_id; src.pos_x := v_camp.pos_x; src.pos_y := v_camp.pos_y;
  END IF;

  IF p_type = 'ATTACK' THEN p_type := 'RAID'; END IF;
  IF p_type = 'GATHER' AND p_target_type <> 'RESOURCE' THEN
    RAISE EXCEPTION 'Gathering only works on resource sites.';
  END IF;
  IF p_type = 'RAID' AND p_target_type NOT IN ('KINGDOM','BASTION','STRONGHOLD','CAMP','LANDMARK','DRAGON') THEN
    RAISE EXCEPTION 'Raids target kingdoms, bastions, strongholds, camps, landmarks or the dragon.';
  END IF;
  IF p_type = 'REINFORCE' AND p_target_type NOT IN ('STRONGHOLD','LANDMARK') THEN
    RAISE EXCEPTION 'Only strongholds and landmarks can be reinforced.';
  END IF;
  IF p_type NOT IN ('RAID','GATHER','REINFORCE') THEN RAISE EXCEPTION 'Unknown march type %', p_type; END IF;
  IF (SELECT count(*) FROM marches WHERE player_id = me.id AND status = 'MARCHING') >= cf_march_slots(me.research) THEN
    RAISE EXCEPTION 'All % march slots are busy. Wait for an army to return.', cf_march_slots(me.research);
  END IF;

  IF p_target_type = 'DRAGON' THEN
    t := cf_dragon_target(src, p_target_id);
  ELSIF p_target_type = 'LANDMARK' THEN
    t := cf_landmark_target(src, p_type, p_target_id);
  ELSIF p_type = 'REINFORCE' THEN
    SELECT * INTO sh FROM strongholds WHERE id::text = p_target_id;
    IF NOT FOUND THEN RAISE EXCEPTION 'That stronghold has already fallen.'; END IF;
    IF sh.home_realm_id <> src.home_realm_id THEN
      RAISE EXCEPTION 'That stronghold is in another realm. Set up a camp there first.';
    END IF;
    IF NOT cf_can_reinforce(me, sh) THEN
      RAISE EXCEPTION 'Only their alliance and pact allies can reinforce, unless they call for aid.';
    END IF;
    SELECT sh.pos_x AS x, sh.pos_y AS y INTO t;
  ELSE
    t := cf_war_target(src, p_target_type, p_target_id);
  END IF;
  IF p_from_camp THEN
    v_troops := cf_take_camp_troops(v_camp, p_infantry, p_cavalry, p_archers, p_siege);
  ELSE
    v_troops := cf_take_troops(me, p_infantry, p_cavalry, p_archers, p_siege);
  END IF;
  IF p_target_type IN ('KINGDOM','STRONGHOLD','CAMP') AND p_type = 'RAID' THEN
    UPDATE players SET shield_until = NULL WHERE id = me.id;  -- attacking drops your own shield
  END IF;
  v_secs := cf_travel_seconds(src.pos_x, src.pos_y, t.x, t.y, me.alliance_id);

  INSERT INTO marches (player_id, realm_id, march_type, target_type, target_id,
                       start_x, start_y, target_x, target_y, departed_at, arrives_at,
                       troops_json, troop_power, status, camp_id)
  VALUES (me.id, src.home_realm_id, p_type, p_target_type, p_target_id,
          src.pos_x, src.pos_y, t.x, t.y, now(), now() + make_interval(secs => v_secs),
          v_troops, cf_troop_power(v_troops), 'MARCHING', v_camp.id)
  RETURNING id INTO v_id;
  RETURN v_id;
END $$;

-- ===== 50g: the battle engine reads research: per-class attack and defence, Armor Piercing
-- (ignores part of the enemy's defence), Cavalry Shock Charge (flank charges hit harder) and
-- Siege Wall-Breakers (more damage to walls and traps). Damage Mitigation arrives as 'red'.
-- Same as part 46 otherwise. =====

CREATE OR REPLACE FUNCTION cf_battle_sim(p_att jsonb, p_att_mult jsonb, p_att_buff jsonb,
  p_def jsonb, p_def_mult jsonb, p_def_buff jsonb, p_wall float8, p_traps jsonb, p_trap_buff float8, p_seed bigint)
RETURNS jsonb LANGUAGE plpgsql IMMUTABLE AS $$
DECLARE
  keys text[] := cf_troop_keys();
  rw int[] := array_fill(9, ARRAY[12]); cnt float8[] := array_fill(0::float8, ARRAY[12]);
  alive float8[]; ea float8[] := array_fill(1::float8, ARRAY[12]); ed float8[] := array_fill(1::float8, ARRAY[12]);
  eh float8[] := array_fill(1::float8, ARRAY[12]); pend float8[]; kills float8[] := array_fill(0::float8, ARRAY[12]);
  tbase float8[] := ARRAY[80,48,128, 88,40,120, 96,36,112];   -- Iron Crown's trap stats x4: each trap is a heavy engine
  t0 float8[] := ARRAY[cf_trap_count(p_traps,'SPIKES'), cf_trap_count(p_traps,'OIL'), cf_trap_count(p_traps,'CROSSBOWS')]::float8[];
  ta float8[]; tpend float8[]; tkills float8 := 0; tea float8[] := '{1,1,1}'; ted float8[] := '{1,1,1}'; teh float8[] := '{1,1,1}';
  i int; j int; s int; me int; en int; rnd int; x int; t int; b record; buf jsonb; mult float8;
  st bigint := (abs(coalesce(p_seed, 1)) % 2147483646) + 1;
  wall float8 := GREATEST(coalesce(p_wall, 0), 0); wall0 float8; rwall float8;
  rounds jsonb := '[]'::jsonb; flank boolean[]; dealt float8; red float8; lowest int;
  tr int[]; tw float8[]; rowalive float8; share float8; n float8; dmg float8; kk float8;
  rdmg float8[]; rk float8[]; fired float8; tfired float8; tbroken float8; tot_fired float8 := 0; tot_broken float8 := 0;
  a_alive float8; d_alive float8; a0 float8 := 0; d0 float8 := 0; win boolean; anyfav boolean;
  att_str float8 := 0; def_str float8 := 0;
  brk float8 := 1 + coalesce((p_att_buff->>'breach')::float8, 0) / 100;   -- Siege Wall-Breakers
BEGIN
  -- build both armies: 1..6 attacker, 7..12 defender
  FOR i IN 1..12 LOOP
    s := CASE WHEN i <= 6 THEN 0 ELSE 1 END;
    b := cf_sim_base(keys[i - s * 6]);
    buf := CASE WHEN s = 0 THEN p_att_buff ELSE p_def_buff END;
    mult := coalesce(((CASE WHEN s = 0 THEN p_att_mult ELSE p_def_mult END) ->> keys[i - s * 6])::float8, 1);
    rw[i] := b.b_row;
    cnt[i] := cf_tq(CASE WHEN s = 0 THEN p_att ELSE p_def END, keys[i - s * 6]);
    ea[i] := GREATEST(1, b.b_atk * mult * (1 + (coalesce((buf->>'atk')::float8, 0) + coalesce((buf->>('atk_' || keys[i - s * 6]))::float8, 0)) / 100));
    ed[i] := GREATEST(b.b_atk * mult * 0.2, b.b_def * mult * (1 + (coalesce((buf->>'def')::float8, 0) + coalesce((buf->>('def_' || keys[i - s * 6]))::float8, 0)) / 100));
    eh[i] := GREATEST(1, b.b_hp * mult * (1 + (coalesce((buf->>'hp')::float8, 0) + coalesce((buf->>('hp_' || keys[i - s * 6]))::float8, 0)) / 100));
    IF s = 0 THEN a0 := a0 + cnt[i]; att_str := att_str + cnt[i] * ea[i] * eh[i] / 10;
    ELSE d0 := d0 + cnt[i]; def_str := def_str + cnt[i] * ea[i] * eh[i] / 10; END IF;
  END LOOP;
  alive := cnt; ta := t0; wall0 := wall;
  FOR t IN 1..3 LOOP
    tea[t] := tbase[t * 3 - 2] * (1 + coalesce(p_trap_buff, 0) / 100); ted[t] := tbase[t * 3 - 1]; teh[t] := tbase[t * 3] * (1 + coalesce((p_def_buff->>'trap_hp')::float8, 0) / 100);
  END LOOP;   -- strength counts troops only; the wall and traps are reported on their own

  FOR rnd IN 1..20 LOOP
    a_alive := alive[1] + alive[2] + alive[3] + alive[4] + alive[5] + alive[6];
    d_alive := alive[7] + alive[8] + alive[9] + alive[10] + alive[11] + alive[12];
    EXIT WHEN a_alive <= 0 OR (d_alive <= 0 AND (wall <= 0 OR ta[1] + ta[2] + ta[3] <= 0));
    pend := array_fill(0::float8, ARRAY[12]); tpend := '{0,0,0}';
    rdmg := '{0,0}'; rk := '{0,0}'; flank := '{f,f}'; rwall := 0; tfired := 0; tbroken := 0;

    FOR s IN 0..1 LOOP
      me := s * 6; en := (1 - s) * 6;
      dealt := coalesce(((CASE WHEN s = 0 THEN p_att_buff ELSE p_def_buff END)->>'dealt')::float8, 0);
      red := coalesce(((CASE WHEN s = 0 THEN p_def_buff ELSE p_att_buff END)->>'red')::float8, 0)
             + CASE WHEN s = 0 AND wall > 0 THEN 8 ELSE 0 END;
      -- cavalry flank roll
      IF alive[me + 2] > 0 AND alive[en + 3] + alive[en + 4] + alive[en + 6] > 0 THEN
        st := (st * 1103515245 + 12345) % 2147483648;
        flank[s + 1] := st / 2147483648.0 < CASE WHEN rnd = 1 THEN 0.6 ELSE 0.35 END;
      END IF;
      lowest := 9;
      FOR j IN en + 1..en + 6 LOOP IF alive[j] > 0 AND rw[j] < lowest THEN lowest := rw[j]; END IF; END LOOP;

      FOR i IN me + 1..me + 6 LOOP
        CONTINUE WHEN alive[i] <= 0;
        tr := '{}'; tw := '{}';
        IF keys[i - me] = 'siege' THEN
          IF s = 0 AND wall > 0 THEN
            rwall := rwall + LEAST(wall - rwall, GREATEST(1, floor(cf_sim_dmg(alive[i], ea[i], 18, 3, dealt, red) * brk)));
            FOR t IN 1..3 LOOP
              CONTINUE WHEN ta[t] - tpend[t] <= 0;
              share := ta[t] / GREATEST(ta[1] + ta[2] + ta[3], 1);
              kk := LEAST(ta[t] - tpend[t], floor(cf_sim_dmg(GREATEST(1, round(alive[i] * share)), ea[i], ted[t], 3, dealt, red) * brk / teh[t]));
              tpend[t] := tpend[t] + kk; tbroken := tbroken + kk; kills[i] := kills[i] + kk;
            END LOOP;
          END IF;
          IF rnd % 2 = 1 AND lowest < 9 THEN tr := ARRAY[lowest]; tw := ARRAY[1.0]; END IF;
        ELSIF keys[i - me] = 'cavalry' AND flank[s + 1] THEN
          IF alive[en + 3] + alive[en + 6] > 0 AND alive[en + 4] > 0 THEN tr := ARRAY[3, 4]; tw := ARRAY[0.7, 0.3];
          ELSIF alive[en + 3] + alive[en + 6] > 0 THEN tr := ARRAY[3]; tw := ARRAY[1.0];
          ELSE tr := ARRAY[4]; tw := ARRAY[1.0]; END IF;
        ELSE
          IF lowest < 9 THEN tr := ARRAY[lowest]; tw := ARRAY[1.0]; END IF;
          IF s = 0 AND wall > rwall THEN rwall := rwall + LEAST(wall - rwall, floor(power(alive[i], 0.65) * 0.45)); END IF;
        END IF;

        FOR x IN 1..coalesce(array_length(tr, 1), 0) LOOP
          rowalive := 0;
          FOR j IN en + 1..en + 6 LOOP IF rw[j] = tr[x] AND alive[j] > 0 THEN rowalive := rowalive + alive[j]; END IF; END LOOP;
          CONTINUE WHEN rowalive <= 0;
          FOR j IN en + 1..en + 6 LOOP
            CONTINUE WHEN rw[j] <> tr[x] OR alive[j] <= 0;
            n := GREATEST(1, round(alive[i] * tw[x] * alive[j] / rowalive));
            dmg := cf_sim_dmg(n, ea[i],
                   ed[j] * GREATEST(0, 1 - (coalesce(((CASE WHEN s = 0 THEN p_att_buff ELSE p_def_buff END)->>'pierce')::float8, 0)
                     + coalesce(((CASE WHEN s = 0 THEN p_att_buff ELSE p_def_buff END)->>('pierce_' || keys[i - me]))::float8, 0)) / 100),
                   cf_sim_counter(keys[i - me], keys[j - en]),
                   dealt + CASE WHEN keys[i - me] = 'cavalry' AND flank[s + 1]
                     THEN 10 + coalesce(((CASE WHEN s = 0 THEN p_att_buff ELSE p_def_buff END)->>'charge')::float8, 0) ELSE 0 END, red);
            rdmg[s + 1] := rdmg[s + 1] + dmg;
            kk := LEAST(GREATEST(alive[j] - pend[j], 0), floor(dmg / eh[j]));
            pend[j] := pend[j] + kk; kills[i] := kills[i] + kk; rk[s + 1] := rk[s + 1] + kk;
          END LOOP;
        END LOOP;
      END LOOP;

      -- the defenders' traps fire while the wall stands
      IF s = 1 AND wall > 0 THEN
        lowest := 9;
        FOR j IN 1..6 LOOP IF alive[j] > 0 AND rw[j] < lowest THEN lowest := rw[j]; END IF; END LOOP;
        FOR t IN 1..3 LOOP
          CONTINUE WHEN ta[t] - tpend[t] <= 0 OR lowest = 9;
          fired := LEAST(ta[t] - tpend[t], GREATEST(1, ceil(ta[t] * 0.05)));
          anyfav := false; rowalive := 0;
          FOR j IN 1..6 LOOP IF alive[j] > 0 AND cf_trap_favors(t, keys[j]) THEN anyfav := true; rowalive := rowalive + alive[j]; END IF; END LOOP;
          IF NOT anyfav THEN
            FOR j IN 1..6 LOOP IF alive[j] > 0 AND rw[j] = lowest THEN rowalive := rowalive + alive[j]; END IF; END LOOP;
          END IF;
          FOR j IN 1..6 LOOP
            CONTINUE WHEN alive[j] <= 0 OR (anyfav AND NOT cf_trap_favors(t, keys[j])) OR (NOT anyfav AND rw[j] <> lowest);
            dmg := cf_sim_dmg(GREATEST(1, round(fired * alive[j] / rowalive)), tea[t], ed[j], CASE WHEN anyfav THEN 1.75 ELSE 0.8 END,
                              0, coalesce((p_att_buff->>'red')::float8, 0));
            rdmg[2] := rdmg[2] + dmg;
            kk := LEAST(GREATEST(alive[j] - pend[j], 0), floor(dmg / eh[j]));
            pend[j] := pend[j] + kk; tkills := tkills + kk; rk[2] := rk[2] + kk;
          END LOOP;
          tpend[t] := tpend[t] + fired; tfired := tfired + fired;
        END LOOP;
      END IF;
    END LOOP;

    -- everything lands at once
    FOR i IN 1..12 LOOP alive[i] := alive[i] - LEAST(alive[i], pend[i]); END LOOP;
    FOR t IN 1..3 LOOP ta[t] := ta[t] - LEAST(ta[t], tpend[t]); END LOOP;
    wall := wall - LEAST(wall, rwall);
    tot_fired := tot_fired + tfired; tot_broken := tot_broken + tbroken;
    rounds := rounds || jsonb_build_object('r', rnd, 'ad', round(rdmg[1]), 'dd', round(rdmg[2]), 'ak', rk[1], 'dk', rk[2],
      'fa', flank[1], 'fd', flank[2], 'wd', rwall, 'w', round(wall), 'tf', tfired, 'tb', tbroken,
      'aa', alive[1] + alive[2] + alive[3] + alive[4] + alive[5] + alive[6],
      'da', alive[7] + alive[8] + alive[9] + alive[10] + alive[11] + alive[12]);
  END LOOP;

  a_alive := alive[1] + alive[2] + alive[3] + alive[4] + alive[5] + alive[6];
  d_alive := alive[7] + alive[8] + alive[9] + alive[10] + alive[11] + alive[12];
  win := a_alive > 0 AND (d_alive = 0 OR a_alive / GREATEST(a0, 1) >= d_alive / GREATEST(d0, 1));

  RETURN jsonb_build_object('victory', win, 'rounds', rounds, 'seed', p_seed,
    'att_left', (SELECT jsonb_object_agg(keys[g], alive[g]::bigint) FROM generate_series(1, 6) g),
    'def_left', (SELECT jsonb_object_agg(keys[g - 6], alive[g]::bigint) FROM generate_series(7, 12) g),
    'att_kills', (SELECT jsonb_object_agg(keys[g], kills[g]::bigint) FROM generate_series(1, 6) g),
    'def_kills', (SELECT jsonb_object_agg(keys[g - 6], kills[g]::bigint) FROM generate_series(7, 12) g),
    'trap_kills', tkills::bigint, 'traps_fired', tot_fired::bigint, 'traps_broken', tot_broken::bigint,
    'traps_left', jsonb_build_object('SPIKES', ta[1]::bigint, 'OIL', ta[2]::bigint, 'CROSSBOWS', ta[3]::bigint),
    'wall_before', round(wall0), 'wall_after', round(wall),
    'att_str', round(att_str), 'def_str', round(def_str));
END $$;

-- ===== 50h: Pack Mules carry more, Hidden Cellars hide more (same as part 46 otherwise) =====

CREATE OR REPLACE FUNCTION cf_resolve_march(p_march uuid)
 RETURNS void
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO 'public'
AS $function$
DECLARE
  m marches; att players; def players; node world_nodes; c record; sh strongholds; sb record; v_sh_alliance uuid; v_camp camps;
  v_atk numeric; v_def numeric; v_left jsonb; v_def_left jsonb; v_carry bigint;
  lf bigint := 0; lt bigint := 0; ls bigint := 0; lg bigint := 0;
  v_def_losses bigint := 0; v_edge numeric := 1;
  v_aw bigint := 0; v_dw bigint := 0; v_tl bigint := 0; v_tp numeric := 0; v_safe bigint := 0;
  v_sim jsonb; v_ab jsonb; v_db jsonb; v_before jsonb;
BEGIN
  SELECT * INTO m FROM marches WHERE id = p_march AND status = 'MARCHING' FOR UPDATE SKIP LOCKED;
  IF NOT FOUND THEN RETURN; END IF;

  IF m.target_type = 'KINGDOM' THEN
    -- lock both castles in a fixed order so two crossing attacks can't deadlock
    PERFORM 1 FROM players WHERE id IN (m.player_id, m.target_id::uuid) ORDER BY id FOR UPDATE;
  ELSIF m.target_type = 'CAMP' THEN
    PERFORM 1 FROM players WHERE id = m.player_id OR id = (SELECT player_id FROM camps WHERE id::text = m.target_id)
      ORDER BY id FOR UPDATE;
  END IF;
  SELECT * INTO att FROM players WHERE id = m.player_id FOR UPDATE;
  IF NOT FOUND THEN UPDATE marches SET status = 'COMPLETED' WHERE id = m.id; RETURN; END IF;
  UPDATE marches SET status = 'COMPLETED', returns_at = now() WHERE id = m.id;

  -- Reinforcement: join the stronghold garrison
  IF m.march_type = 'REINFORCE' THEN
    SELECT * INTO sh FROM strongholds WHERE id::text = m.target_id FOR UPDATE;
    IF NOT FOUND OR NOT cf_can_reinforce(att, sh) THEN
      PERFORM cf_march_home(m, m.troops_json);
      RETURN;
    END IF;
    INSERT INTO stronghold_garrisons (stronghold_id, player_id, alliance_id, march_id, troops_json, troop_power, is_allied_relief)
    VALUES (sh.id, att.id, att.alliance_id, m.id, m.troops_json, m.troop_power, att.alliance_id IS DISTINCT FROM sh.alliance_id)
    ON CONFLICT (stronghold_id, player_id) DO UPDATE
      SET troops_json = cf_add_troops(stronghold_garrisons.troops_json, EXCLUDED.troops_json),
          troop_power = stronghold_garrisons.troop_power + EXCLUDED.troop_power,
          march_id = EXCLUDED.march_id, alliance_id = EXCLUDED.alliance_id;
    PERFORM cf_system_message(sh.alliance_id, left(format('%s %s the stronghold with %s power.', att.username,
      CASE WHEN att.alliance_id IS DISTINCT FROM sh.alliance_id THEN 'brought relief to' ELSE 'reinforced' END,
      m.troop_power), 300));
    RETURN;
  END IF;

  -- Gathering: no fight, collect the site's reward
  IF m.march_type = 'GATHER' THEN
    SELECT * INTO node FROM world_nodes WHERE id = m.target_id;
    PERFORM cf_march_home(m, m.troops_json);
    -- Pack Mules: troops carry more home from a site
    node.reward_food := round(coalesce(node.reward_food, 0) * (1 + cf_rstat(att.research, 'load') / 100));
    node.reward_timber := round(coalesce(node.reward_timber, 0) * (1 + cf_rstat(att.research, 'load') / 100));
    node.reward_stone := round(coalesce(node.reward_stone, 0) * (1 + cf_rstat(att.research, 'load') / 100));
    node.reward_gold := round(coalesce(node.reward_gold, 0) * (1 + cf_rstat(att.research, 'load') / 100));
    UPDATE players SET food = food + coalesce(node.reward_food, 0), timber = timber + coalesce(node.reward_timber, 0),
                       stone = stone + coalesce(node.reward_stone, 0), gold = gold + coalesce(node.reward_gold, 0),
                       honor = honor + 10
     WHERE id = att.id;
    INSERT INTO battle_logs (realm_id, battle_type, attacker_id, attacker_name, attacker_alliance_id,
      defender_name, defender_kind, victory, attacker_power, march_id,
      loot_food, loot_timber, loot_stone, loot_gold)
    VALUES (m.realm_id, 'GATHER', att.id, att.username, att.alliance_id,
      coalesce(node.name, 'Resource site'), 'RESOURCE', true, m.troop_power, m.id,
      coalesce(node.reward_food,0), coalesce(node.reward_timber,0), coalesce(node.reward_stone,0), coalesce(node.reward_gold,0));
    RETURN;
  END IF;

  v_atk := (m.troop_power + CASE WHEN m.target_type IN ('KINGDOM','BASTION','STRONGHOLD','CAMP') THEN cf_tq(m.troops_json,'siege') * 12 ELSE 0 END)
           * (1 + cf_tech_level(att.alliance_id, 'ATTACK') * 0.06);

  IF m.target_type = 'BASTION' THEN
    SELECT * INTO node FROM world_nodes WHERE id = m.target_id;
    v_def := coalesce(node.garrison_power, 1200);
    c := cf_combat(v_atk, v_def);
    v_left := cf_scale_troops(m.troops_json, 1 - c.att_loss);
    IF c.victory THEN
      lf := node.reward_food; lt := node.reward_timber; ls := node.reward_stone; lg := node.reward_gold;
    END IF;
    PERFORM cf_march_home(m, v_left);
    v_aw := cf_hospitalize(att.id, m.troops_json, v_left, 0.5);   -- some of the fallen are carried home wounded
    UPDATE players SET food = food + lf, timber = timber + lt, stone = stone + ls, gold = gold + lg,
                       honor = honor + CASE WHEN c.victory THEN 80 + coalesce(node.level, 1) * 40 ELSE 15 END
     WHERE id = att.id;
    INSERT INTO battle_logs (realm_id, battle_type, attacker_id, attacker_name, attacker_alliance_id,
      defender_name, defender_kind, victory, attacker_power, defender_power, attacker_losses,
      loot_food, loot_timber, loot_stone, loot_gold, march_id)
    VALUES (m.realm_id, 'RAID', att.id, att.username, att.alliance_id,
      coalesce(node.name, 'Shadow Bastion'), 'BASTION', c.victory, round(v_atk), round(v_def),
      cf_unit_count(m.troops_json) - cf_unit_count(v_left), lf, lt, ls, lg, m.id);
    RETURN;
  END IF;

  IF m.target_type = 'STRONGHOLD' THEN
    SELECT alliance_id INTO v_sh_alliance FROM strongholds WHERE id::text = m.target_id;
    IF v_sh_alliance IS NULL OR v_sh_alliance = att.alliance_id OR cf_at_peace(att.alliance_id, v_sh_alliance) THEN
      PERFORM cf_march_home(m, m.troops_json);   -- fallen, or now a friend: army turns back
      RETURN;
    END IF;
    v_edge := cf_counter_edge(m.troops_json, cf_garrison_troops(m.target_id::uuid));
    v_atk := v_atk * v_edge;
    sb := cf_stronghold_battle(m.target_id::uuid, v_atk, att.username);
    v_left := cf_scale_troops(m.troops_json, 1 - sb.att_loss);
    PERFORM cf_march_home(m, v_left);
    v_aw := cf_hospitalize(att.id, m.troops_json, v_left, 0.5);   -- some of the fallen are carried home wounded
    UPDATE players SET honor = honor + CASE WHEN sb.destroyed THEN 400 WHEN sb.victory THEN 120 ELSE 15 END,
                       gold = gold + CASE WHEN sb.destroyed THEN 1500 ELSE 0 END
     WHERE id = att.id;
    INSERT INTO battle_logs (realm_id, battle_type, attacker_id, attacker_name, attacker_alliance_id,
      defender_name, defender_alliance_id, defender_kind, stronghold_id, victory,
      attacker_power, defender_power, attacker_losses, defender_losses, loot_gold, march_id)
    VALUES (m.realm_id, 'SIEGE', att.id, att.username, att.alliance_id,
      sb.sh_name, sb.owner_alliance, 'STRONGHOLD', CASE WHEN sb.destroyed THEN NULL ELSE m.target_id::uuid END, sb.victory,
      round(v_atk), round(sb.d), cf_unit_count(m.troops_json) - cf_unit_count(v_left), sb.def_losses,
      CASE WHEN sb.destroyed THEN 1500 ELSE 0 END, m.id);
    UPDATE battle_logs SET counter_pct = round((v_edge - 1) * 100) WHERE march_id = m.id;
    RETURN;
  END IF;

  IF m.target_type = 'CAMP' THEN PERFORM cf_raid_camp(m, att); RETURN; END IF;

  -- Kingdom raid
  SELECT * INTO def FROM players WHERE id::text = m.target_id;
  IF NOT FOUND OR (def.shield_until IS NOT NULL AND def.shield_until > now())
     OR (att.alliance_id IS NOT NULL AND def.alliance_id = att.alliance_id)
     OR cf_at_peace(att.alliance_id, def.alliance_id) THEN
    PERFORM cf_march_home(m, m.troops_json);   -- target gone, shielded or now an ally: army turns back
    RETURN;
  END IF;

  -- part 46: fought out round by round against the troops, the wall and its traps
  v_before := cf_player_troops(def);
  v_ab := cf_sim_buffs(att, 'KINGDOM', false, false); v_db := cf_sim_buffs(def, 'KINGDOM', false, true);
  v_sim := cf_battle_sim(m.troops_json, cf_tier_mults(att.troop_tiers), v_ab, v_before, cf_tier_mults(def.troop_tiers), v_db,
                         cf_wall_hp(def), def.traps, cf_trap_buff(def), hashtext(m.id::text));
  v_edge := cf_counter_edge(m.troops_json, v_before);   -- shown as army mix
  v_atk := (v_sim->>'att_str')::numeric; v_def := (v_sim->>'def_str')::numeric; v_tp := (v_sim->>'trap_kills')::numeric;
  v_left := cf_sim_back(m.troops_json, v_sim->'att_left', 0.30);
  v_def_left := cf_sim_back(v_before, v_sim->'def_left', 0.35);
  SELECT (v_sim->>'victory')::boolean AS victory, 1 - cf_unit_count(v_left)::numeric / GREATEST(cf_unit_count(m.troops_json), 1) AS att_loss,
         0::numeric AS def_loss INTO c;
  v_def_losses := cf_unit_count(v_before) - cf_unit_count(v_def_left);
  v_dw := cf_hospitalize(def.id, v_before, v_def_left, 0.9);   -- defenders mostly survive, wounded
  v_tl := cf_trap_count(def.traps,'SPIKES') + cf_trap_count(def.traps,'OIL') + cf_trap_count(def.traps,'CROSSBOWS')
          - cf_trap_count(v_sim->'traps_left','SPIKES') - cf_trap_count(v_sim->'traps_left','OIL') - cf_trap_count(v_sim->'traps_left','CROSSBOWS');
  UPDATE players SET traps = v_sim->'traps_left' WHERE id = def.id;

  IF c.victory THEN
    v_carry := round(GREATEST(cf_unit_count(v_left) * 20, 200) / 4 * (1 + cf_rstat(att.research, 'load') / 100));   -- each resource up to a quarter of carry
    v_safe := cf_vault_safe(def);         -- the Storehouse hides this much of each
    lf := LEAST(floor(GREATEST(def.food - v_safe, 0) * 0.15)::bigint, v_carry);
    lt := LEAST(floor(GREATEST(def.timber - v_safe, 0) * 0.15)::bigint, v_carry);
    ls := LEAST(floor(GREATEST(def.stone - v_safe, 0) * 0.15)::bigint, v_carry);
    lg := LEAST(floor(GREATEST(def.gold - v_safe, 0) * 0.15)::bigint, v_carry);
  END IF;

  UPDATE players SET infantry = cf_tq(v_def_left,'infantry'), cavalry = cf_tq(v_def_left,'cavalry'),
                     archers = cf_tq(v_def_left,'archers'), siege = cf_tq(v_def_left,'siege'),
                     pikemen = cf_tq(v_def_left,'pikemen'), mages = cf_tq(v_def_left,'mages'),
                     food = food - lf, timber = timber - lt, stone = stone - ls, gold = gold - lg,
                     honor = honor + CASE WHEN c.victory THEN 0 ELSE 60 END
   WHERE id = def.id;
  PERFORM cf_march_home(m, v_left);
  v_aw := cf_hospitalize(att.id, m.troops_json, v_left, 0.7);   -- most of the badly wounded are carried home
  UPDATE players SET food = food + lf, timber = timber + lt, stone = stone + ls, gold = gold + lg,
                     honor = honor + CASE WHEN c.victory THEN 120 ELSE 15 END
   WHERE id = att.id;
  PERFORM cf_sim_note(v_sim, v_ab, v_db, v_left, v_def_left, v_aw, v_dw);

  INSERT INTO battle_logs (realm_id, battle_type, attacker_id, attacker_name, attacker_alliance_id,
    defender_id, defender_name, defender_alliance_id, defender_kind, victory,
    attacker_power, defender_power, attacker_losses, defender_losses,
    loot_food, loot_timber, loot_stone, loot_gold, march_id)
  VALUES (m.realm_id, 'RAID', att.id, att.username, att.alliance_id,
    def.id, def.username, def.alliance_id, 'PLAYER', c.victory,
    round(v_atk), round(v_def), cf_unit_count(m.troops_json) - cf_unit_count(v_left), v_def_losses,
    lf, lt, ls, lg, m.id);
  UPDATE battle_logs SET counter_pct = round((v_edge - 1) * 100) WHERE march_id = m.id;
  UPDATE battle_logs SET attacker_wounded = v_aw, defender_wounded = v_dw, traps_lost = v_tl, trap_power = round(v_tp)
   WHERE march_id = m.id;

  IF def.alliance_id IS NOT NULL THEN
    PERFORM cf_system_message(def.alliance_id,
      left(format('%s was raided by %s and %s!', def.username, att.username,
                  CASE WHEN c.victory THEN 'fell' ELSE 'held the walls' END), 300));
  END IF;
END $function$
;

CREATE OR REPLACE FUNCTION cf_resolve_rally(p_rally uuid)
 RETURNS void
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO 'public'
AS $function$
DECLARE
  r rallies; p rally_participants; def players; node world_nodes; c record; v_tag text;
  v_siege bigint := 0; v_units bigint := 0; v_left_units bigint := 0;
  v_atk numeric; v_def numeric; v_def_left jsonb; v_def_losses bigint := 0; v_left jsonb;
  lf bigint := 0; lt bigint := 0; ls bigint := 0; lg bigint := 0; v_share numeric; v_carry bigint;
  sb record; v_sh_alliance uuid; v_def_alliance uuid; v_sh_id uuid; v_kind text;
  v_army jsonb := '{}'::jsonb; v_edge numeric := 1;
  v_aw bigint := 0; v_dw bigint := 0; v_tl bigint := 0; v_tp numeric := 0; v_safe bigint := 0;
  v_sim jsonb; v_ab jsonb; v_db jsonb; v_before jsonb; v_back jsonb; lead players; k text;
BEGIN
  SELECT * INTO r FROM rallies WHERE id = p_rally AND status = 'MARCHING' FOR UPDATE SKIP LOCKED;
  IF NOT FOUND THEN RETURN; END IF;
  UPDATE rallies SET status = 'RESOLVED' WHERE id = r.id;
  UPDATE marches SET status = 'COMPLETED', returns_at = now() WHERE rally_id = r.id AND status = 'MARCHING';
  SELECT tag INTO v_tag FROM alliances WHERE id = r.alliance_id;

  -- lock every castle involved in id order
  PERFORM 1 FROM players
   WHERE id IN (SELECT player_id FROM rally_participants WHERE rally_id = r.id)
      OR (r.target_type = 'KINGDOM' AND id::text = r.target_id)
   ORDER BY id FOR UPDATE;

  SELECT coalesce(sum(cf_tq(troops_json,'siege')), 0), coalesce(sum(cf_unit_count(troops_json)), 0)
    INTO v_siege, v_units FROM rally_participants WHERE rally_id = r.id;
  r.total_power := (SELECT coalesce(sum(power), 0) FROM rally_participants WHERE rally_id = r.id);
  FOR p IN SELECT * FROM rally_participants WHERE rally_id = r.id LOOP
    v_army := cf_add_troops(v_army, p.troops_json);
  END LOOP;
  v_atk := (r.total_power + v_siege * 12) * (1 + cf_tech_level(r.alliance_id, 'ATTACK') * 0.06);

  IF r.target_type = 'BASTION' THEN
    SELECT * INTO node FROM world_nodes WHERE id = r.target_id;
    v_def := coalesce(node.garrison_power, 1200);
    v_kind := 'BASTION';
  ELSIF r.target_type = 'STRONGHOLD' THEN
    SELECT alliance_id INTO v_sh_alliance FROM strongholds WHERE id::text = r.target_id;
    IF v_sh_alliance IS NULL OR v_sh_alliance = r.alliance_id OR cf_at_peace(r.alliance_id, v_sh_alliance) THEN
      FOR p IN SELECT * FROM rally_participants WHERE rally_id = r.id LOOP
        PERFORM cf_return_troops(p.player_id, p.troops_json);
      END LOOP;
      PERFORM cf_system_message(r.alliance_id,
        left(format('The rally on %s turned back: the stronghold has fallen or is now an ally.', r.target_name), 300));
      RETURN;
    END IF;
    v_edge := cf_counter_edge(v_army, cf_garrison_troops(r.target_id::uuid));
    v_atk := v_atk * v_edge;
    sb := cf_stronghold_battle(r.target_id::uuid, v_atk, left(format('[%s] War Rally', v_tag), 28));
    v_def := sb.d; v_def_alliance := sb.owner_alliance; v_kind := 'STRONGHOLD';
    v_sh_id := CASE WHEN sb.destroyed THEN NULL ELSE r.target_id::uuid END;
  ELSE
    SELECT * INTO def FROM players WHERE id::text = r.target_id;
    IF NOT FOUND OR (def.shield_until IS NOT NULL AND def.shield_until > now()) OR def.alliance_id = r.alliance_id
       OR cf_at_peace(r.alliance_id, def.alliance_id) THEN
      FOR p IN SELECT * FROM rally_participants WHERE rally_id = r.id LOOP
        PERFORM cf_return_troops(p.player_id, p.troops_json);
      END LOOP;
      PERFORM cf_system_message(r.alliance_id,
        left(format('The rally on %s turned back: the target was shielded or gone.', r.target_name), 300));
      RETURN;
    END IF;
    -- part 46: fought out round by round; the leader's bonuses lead the rally (+18% damage)
    SELECT * INTO lead FROM players WHERE id = r.leader_id;
    v_before := cf_player_troops(def);
    v_ab := cf_sim_buffs(lead, 'KINGDOM', true, false); v_db := cf_sim_buffs(def, 'KINGDOM', false, true);
    v_sim := cf_battle_sim(v_army,
      (SELECT jsonb_object_agg(kk, mm) FROM (
         SELECT kk, coalesce(sum(cf_tq(rp.troops_json, kk) * cf_tier_mult(cf_troop_tier(pl.troop_tiers, kk)))
                / NULLIF(sum(cf_tq(rp.troops_json, kk)), 0), 1) mm
           FROM rally_participants rp JOIN players pl ON pl.id = rp.player_id, unnest(cf_troop_keys()) kk
          WHERE rp.rally_id = r.id GROUP BY kk) q),
      v_ab, v_before, cf_tier_mults(def.troop_tiers), v_db, cf_wall_hp(def), def.traps, cf_trap_buff(def), hashtext(r.id::text));
    v_back := cf_sim_back(v_army, v_sim->'att_left', 0.30);
    v_atk := (v_sim->>'att_str')::numeric; v_def := (v_sim->>'def_str')::numeric; v_tp := (v_sim->>'trap_kills')::numeric;
    v_def_alliance := def.alliance_id; v_kind := 'PLAYER';
    v_edge := cf_counter_edge(v_army, v_before);   -- shown as army mix
  END IF;

  IF r.target_type = 'STRONGHOLD' THEN
    SELECT sb.victory AS victory, sb.att_loss AS att_loss, 0::numeric AS def_loss INTO c;
    v_def_losses := sb.def_losses;
    IF sb.destroyed THEN lg := 3000; END IF;   -- spoils of a fallen stronghold, shared out
  ELSIF v_sim IS NOT NULL THEN
    SELECT (v_sim->>'victory')::boolean AS victory, 1 - cf_unit_count(v_back)::numeric / GREATEST(v_units, 1) AS att_loss,
           0::numeric AS def_loss INTO c;
  ELSE
    c := cf_combat(v_atk, v_def);
  END IF;

  IF c.victory AND r.target_type <> 'STRONGHOLD' THEN
    IF r.target_type = 'BASTION' THEN
      -- rallies on bastions pay out 1.5x, shared between everyone who joined
      lf := round(node.reward_food * 1.5); lt := round(node.reward_timber * 1.5);
      ls := round(node.reward_stone * 1.5); lg := round(node.reward_gold * 1.5);
    ELSE
      v_carry := round(GREATEST(round(v_units * (1 - c.att_loss)) * 20, 200)::bigint / 4
                 * (1 + cf_rstat((SELECT research FROM players WHERE id = r.leader_id), 'load') / 100));
      v_safe := cf_vault_safe(def);
      lf := LEAST(floor(GREATEST(def.food - v_safe, 0) * 0.25)::bigint, v_carry);
      lt := LEAST(floor(GREATEST(def.timber - v_safe, 0) * 0.25)::bigint, v_carry);
      ls := LEAST(floor(GREATEST(def.stone - v_safe, 0) * 0.25)::bigint, v_carry);
      lg := LEAST(floor(GREATEST(def.gold - v_safe, 0) * 0.25)::bigint, v_carry);
    END IF;
  END IF;

  IF r.target_type = 'KINGDOM' THEN
    v_def_left := cf_sim_back(v_before, v_sim->'def_left', 0.35);
    v_def_losses := cf_unit_count(v_before) - cf_unit_count(v_def_left);
    v_dw := cf_hospitalize(def.id, v_before, v_def_left, 0.9);
    v_tl := cf_trap_count(def.traps,'SPIKES') + cf_trap_count(def.traps,'OIL') + cf_trap_count(def.traps,'CROSSBOWS')
            - cf_trap_count(v_sim->'traps_left','SPIKES') - cf_trap_count(v_sim->'traps_left','OIL') - cf_trap_count(v_sim->'traps_left','CROSSBOWS');
    UPDATE players SET traps = cf_traps_recovered(def, v_sim->'traps_left') WHERE id = def.id;
    UPDATE players SET infantry = cf_tq(v_def_left,'infantry'), cavalry = cf_tq(v_def_left,'cavalry'),
                       archers = cf_tq(v_def_left,'archers'), siege = cf_tq(v_def_left,'siege'),
                       pikemen = cf_tq(v_def_left,'pikemen'), mages = cf_tq(v_def_left,'mages'),
                       food = food - lf, timber = timber - lt, stone = stone - ls, gold = gold - lg,
                       honor = honor + CASE WHEN c.victory THEN 0 ELSE 100 END
     WHERE id = def.id;
  END IF;

  FOR p IN SELECT * FROM rally_participants WHERE rally_id = r.id LOOP
    IF v_sim IS NOT NULL THEN   -- each joiner keeps the same share of each troop type as the whole rally
      SELECT jsonb_object_agg(kk, floor(cf_tq(p.troops_json, kk) * cf_tq(v_back, kk)::numeric / GREATEST(cf_tq(v_army, kk), 1))::bigint)
        INTO v_left FROM unnest(cf_troop_keys()) kk;
    ELSE
      v_left := cf_scale_troops(p.troops_json, 1 - c.att_loss);
    END IF;
    v_left_units := v_left_units + cf_unit_count(v_left);
    v_share := p.power::numeric / GREATEST(r.total_power, 1);
    PERFORM cf_return_troops(p.player_id, v_left);
    v_aw := v_aw + cf_hospitalize(p.player_id, p.troops_json, v_left, CASE WHEN v_sim IS NOT NULL THEN 0.7 ELSE 0.5 END);
    UPDATE players SET food = food + floor(lf * v_share), timber = timber + floor(lt * v_share),
                       stone = stone + floor(ls * v_share), gold = gold + floor(lg * v_share),
                       honor = honor + CASE WHEN c.victory THEN 60 ELSE 10 END
     WHERE id = p.player_id;
  END LOOP;

  IF v_sim IS NOT NULL THEN PERFORM cf_sim_note(v_sim, v_ab, v_db, v_back, v_def_left, v_aw, v_dw); END IF;
  INSERT INTO battle_logs (realm_id, battle_type, attacker_id, attacker_name, attacker_alliance_id,
    defender_id, defender_name, defender_alliance_id, defender_kind, victory,
    attacker_power, defender_power, attacker_losses, defender_losses,
    loot_food, loot_timber, loot_stone, loot_gold, rally_id)
  VALUES (r.realm_id, 'RALLY', r.leader_id, left(format('[%s] War Rally', v_tag), 28), r.alliance_id,
    def.id, r.target_name, v_def_alliance, v_kind,
    c.victory, round(v_atk), round(v_def), v_units - v_left_units, v_def_losses, lf, lt, ls, lg, r.id);
  UPDATE battle_logs SET stronghold_id = v_sh_id WHERE rally_id = r.id AND v_sh_id IS NOT NULL;
  UPDATE battle_logs SET counter_pct = round((v_edge - 1) * 100) WHERE rally_id = r.id;
  UPDATE battle_logs SET attacker_wounded = v_aw, defender_wounded = v_dw, traps_lost = v_tl, trap_power = round(v_tp)
   WHERE rally_id = r.id;

  PERFORM cf_system_message(r.alliance_id, left(format('Rally %s against %s! Plunder: %s food, %s timber, %s stone, %s gold.',
    CASE WHEN c.victory THEN 'VICTORY' ELSE 'DEFEAT' END, r.target_name, lf, lt, ls, lg), 300));
  IF def.alliance_id IS NOT NULL THEN
    PERFORM cf_system_message(def.alliance_id, left(format('%s was hit by a [%s] rally and %s!',
      def.username, v_tag, CASE WHEN c.victory THEN 'fell' ELSE 'held the walls' END), 300));
  END IF;
END $function$
;

-- ===== 50p: trap research raises the wall's trap capacity and makes traps cheaper (same as part 25 otherwise) =====

CREATE OR REPLACE FUNCTION build_traps(p_type text, p_qty int) RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE p players := cf_me_for_update(); d record; have bigint; q bigint := coalesce(p_qty, 0); m numeric;
BEGIN
  d := cf_trap_def(p_type);
  m := 1 - LEAST(cf_rstat(p.research, 'trap_cost'), 75) / 100;   -- trap research makes them cheaper
  IF q < 1 THEN RAISE EXCEPTION 'Choose how many traps to build.'; END IF;
  IF p.wall_level < d.unlock_wall THEN RAISE EXCEPTION 'Unlocks at Castle Wall Lv %.', d.unlock_wall; END IF;
  have := cf_trap_count(p.traps,'SPIKES') + cf_trap_count(p.traps,'OIL') + cf_trap_count(p.traps,'CROSSBOWS');
  IF have + q > cf_player_trap_cap(p) THEN
    RAISE EXCEPTION 'Your wall holds % traps (% room left).', cf_player_trap_cap(p), GREATEST(cf_player_trap_cap(p) - have, 0);
  END IF;
  IF p.food < ceil(d.food * q * m) OR p.timber < ceil(d.timber * q * m) OR p.stone < ceil(d.stone * q * m) OR p.gold < ceil(d.gold * q * m) THEN
    RAISE EXCEPTION 'Not enough resources for % traps.', q;
  END IF;
  UPDATE players SET
    food = food - ceil(d.food * q * m), timber = timber - ceil(d.timber * q * m), stone = stone - ceil(d.stone * q * m), gold = gold - ceil(d.gold * q * m),
    traps = traps || jsonb_build_object(p_type, cf_trap_count(traps, p_type) + q)
  WHERE id = p.id RETURNING * INTO p;
  RETURN p;
END $$;

-- ===== 50i: Recon research sharpens your scouts and blinds theirs: every 5% is one Watchtower
-- level of intel (same as part 23 otherwise) =====

CREATE OR REPLACE FUNCTION scout_castle(p_target uuid) RETURNS uuid
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE
  p players := cf_me_for_update();
  t players;
  lv int; cost int; r jsonb; tr jsonb; tag text; rid uuid;
BEGIN
  SELECT * INTO t FROM players WHERE id = p_target;
  IF NOT FOUND THEN RAISE EXCEPTION 'That castle no longer exists.'; END IF;
  IF t.id = p.id THEN RAISE EXCEPTION 'You cannot scout your own castle.'; END IF;
  IF p.alliance_id IS NOT NULL AND t.alliance_id = p.alliance_id THEN
    RAISE EXCEPTION 'That lord is in your alliance.';
  END IF;
  IF t.shield_until IS NOT NULL AND t.shield_until > now() THEN
    RAISE EXCEPTION 'A Peace Shield hides that castle from your scouts.';
  END IF;
  cost := cf_scout_cost(t.keep_level);
  IF p.gold < cost THEN RAISE EXCEPTION 'Scouting costs % Gold.', cost; END IF;

  lv := LEAST(25, GREATEST(1, p.watchtower_level - GREATEST(0, t.watchtower_level - p.watchtower_level) / 2
        + floor(cf_rstat(p.research, 'recon') / 5)::int - floor(cf_rstat(t.research, 'recon') / 5)::int));
  SELECT a.tag INTO tag FROM alliances a WHERE a.id = t.alliance_id;
  tr := cf_player_troops(t);

  r := jsonb_build_object('keep', t.keep_level, 'power', t.power, 'tag', coalesce(tag, ''),
                          'x', t.pos_x, 'y', t.pos_y, 'bot', t.is_bot);
  IF lv >= 3 THEN
    r := r || jsonb_build_object('exact_res', lv >= 5, 'res', jsonb_build_object(
      'food',   CASE WHEN lv >= 5 THEN t.food   ELSE cf_rough(t.food)   END,
      'timber', CASE WHEN lv >= 5 THEN t.timber ELSE cf_rough(t.timber) END,
      'stone',  CASE WHEN lv >= 5 THEN t.stone  ELSE cf_rough(t.stone)  END,
      'gold',   CASE WHEN lv >= 5 THEN t.gold   ELSE cf_rough(t.gold)   END));
  END IF;
  IF lv >= 7 THEN
    r := r || jsonb_build_object('army', CASE WHEN lv >= 13 THEN cf_unit_count(tr) ELSE cf_rough(cf_unit_count(tr)) END);
  END IF;
  IF lv >= 10 THEN
    r := r || jsonb_build_object('exact_troops', lv >= 13, 'troops',
      (SELECT jsonb_object_agg(k, CASE WHEN lv >= 13 THEN cf_tq(tr, k) ELSE cf_rough(cf_tq(tr, k)) END)
         FROM unnest(cf_troop_keys()) k));
  END IF;
  IF lv >= 16 THEN
    r := r || jsonb_build_object('buildings', jsonb_build_object(
      'KEEP', t.keep_level, 'BARRACKS', t.barracks_level, 'STABLES', t.stables_level, 'ARCHERY', t.archery_level,
      'SIEGE', t.siege_level, 'ALLIANCE_HALL', t.alliance_hall_level, 'DRILL', t.drill_level,
      'ACADEMY', t.academy_level, 'WATCHTOWER', t.watchtower_level, 'FARM', t.farm_level,
      'LUMBER', t.lumber_level, 'QUARRY', t.quarry_level, 'MINT', t.mint_level));
  END IF;
  IF lv >= 19 THEN r := r || jsonb_build_object('research', coalesce(t.research, '{}'::jsonb)); END IF;
  IF lv >= 22 THEN
    r := r || jsonb_build_object('activity', jsonb_build_object(
      'build', CASE WHEN t.build_ends_at > now() THEN t.build_key END,
      'train', CASE WHEN t.train_ends_at > now() THEN t.train_key END,
      'train_qty', CASE WHEN t.train_ends_at > now() THEN t.train_qty END,
      'research', CASE WHEN t.research_ends_at > now() THEN t.research_key END,
      'speedups', t.speedups));
  END IF;

  UPDATE players SET gold = gold - cost WHERE id = p.id;
  INSERT INTO scout_reports (scout_id, scout_name, target_id, target_name, intel_level, report)
  VALUES (p.id, p.username, t.id, t.username, lv, r) RETURNING id INTO rid;
  -- keep each lord's 30 newest reports
  DELETE FROM scout_reports WHERE scout_id = p.id AND id NOT IN
    (SELECT id FROM scout_reports WHERE scout_id = p.id ORDER BY created_at DESC LIMIT 30);
  RETURN rid;
END $$;

-- ===== 50j: Tier 2-4 troops need their drills from the Academy (same as part 26 otherwise) =====

CREATE OR REPLACE FUNCTION promote_troops(p_troop text) RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE
  p players := cf_me_for_update();
  k text := lower(p_troop); b record; cur int; nxt int; blvl int; m int;
BEGIN
  IF NOT (k = ANY (cf_troop_keys())) THEN RAISE EXCEPTION 'Unknown troop type %', p_troop; END IF;
  b := cf_troop_base(upper(k));
  cur := cf_troop_tier(p.troop_tiers, k);
  IF cur >= 5 THEN RAISE EXCEPTION 'Already at the highest tier.'; END IF;
  nxt := cur + 1;
  EXECUTE format('SELECT %I FROM players WHERE id = $1', lower(b.building) || '_level') INTO blvl USING p.id;
  IF blvl < cf_tier_unlock_level(nxt, k) THEN
    RAISE EXCEPTION 'Tier % needs your % at level %.', nxt, initcap(replace(lower(b.building), '_', ' ')), cf_tier_unlock_level(nxt, k);
  END IF;
  IF nxt BETWEEN 2 AND 4 AND NOT cf_tier_researched(p.research, k, nxt) THEN
    RAISE EXCEPTION 'Tier % % needs its drills researched in the Academy first.', nxt, initcap(k);
  END IF;
  m := 300 * nxt * nxt;
  IF p.food < b.food * m OR p.timber < b.timber * m OR p.stone < b.stone * m OR p.gold < b.gold * m THEN
    RAISE EXCEPTION 'Promoting to tier % needs % Food, % Timber, % Stone and % Gold.', nxt, b.food * m, b.timber * m, b.stone * m, b.gold * m;
  END IF;
  UPDATE players SET
    food = food - b.food * m, timber = timber - b.timber * m, stone = stone - b.stone * m, gold = gold - b.gold * m,
    troop_tiers = troop_tiers || jsonb_build_object(k, nxt),
    honor = honor + 25 * nxt
  WHERE id = p.id RETURNING * INTO p;
  RETURN p;
END $$;

-- ===== 50k: research counts toward power (same as part 31 otherwise) =====

CREATE OR REPLACE FUNCTION cf_power_trigger() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
  NEW.power := NEW.keep_level * 450
    + (NEW.barracks_level + NEW.stables_level + NEW.archery_level + NEW.siege_level + NEW.alliance_hall_level
       + NEW.drill_level + NEW.academy_level + NEW.watchtower_level + NEW.hospital_level + NEW.wall_level + NEW.forge_level
       + NEW.storehouse_level) * 160
    + (NEW.farm_level + NEW.lumber_level + NEW.quarry_level + NEW.mint_level) * 110
    + cf_tiered_power(cf_player_troops(NEW), NEW.troop_tiers)
    + cf_trap_count(NEW.traps, 'SPIKES') * 3 + cf_trap_count(NEW.traps, 'OIL') * 4 + cf_trap_count(NEW.traps, 'CROSSBOWS') * 6
    + round(cf_gear_total(NEW.gear, 'power'))
    + NEW.honor
    + cf_research_power(NEW.research);
  RETURN NEW;
END $$;

-- ===== 50l: Field Triage heals faster, Ward Expansion adds beds, Battlefield Triage saves some of
-- the dead as wounded (same as part 44 otherwise) =====

CREATE OR REPLACE FUNCTION start_heal(p_troops jsonb) RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE p players := cf_me_for_update(); k text; q bigint; pick jsonb := '{}'::jsonb; n bigint := 0; cf bigint; cg bigint;
BEGIN
  p := cf_heal_release(p);
  IF p.heal_ends_at IS NOT NULL THEN RAISE EXCEPTION 'The hospital is already healing a group.'; END IF;
  IF jsonb_typeof(p_troops) IS DISTINCT FROM 'object' THEN RAISE EXCEPTION 'Choose troops to heal.'; END IF;
  FOREACH k IN ARRAY cf_troop_keys() LOOP
    q := floor(coalesce((p_troops->>k)::numeric, 0));
    IF q < 0 THEN RAISE EXCEPTION 'Amounts must be positive.'; END IF;
    IF q > cf_tq(p.wounded, k) THEN RAISE EXCEPTION 'You only have % wounded %.', cf_tq(p.wounded, k), k; END IF;
    IF q > 0 THEN pick := pick || jsonb_build_object(k, q); n := n + q; END IF;
  END LOOP;
  IF n = 0 THEN RAISE EXCEPTION 'Choose troops to heal.'; END IF;
  cf := ceil(n * 6 * cf_heal_price_pct(p) / 100.0);
  cg := ceil(n * 3 * cf_heal_price_pct(p) / 100.0);
  IF p.food < cf OR p.gold < cg THEN RAISE EXCEPTION 'Healing needs % Food and % Gold.', cf, cg; END IF;
  UPDATE players SET
    food = food - cf, gold = gold - cg,
    wounded = cf_add_troops(wounded, cf_scale_troops(pick, -1)),
    heal_troops = pick,
    heal_ends_at = now() + make_interval(secs => GREATEST(ceil(cf_heal_seconds(n, p.hospital_level)
                   * (1 - LEAST(cf_rstat(p.research, 'heal_speed'), 90) / 100.0)), 10)::int)
  WHERE id = p.id RETURNING * INTO p;
  -- Drop zero entries so the wounded map stays tidy.
  UPDATE players SET wounded = coalesce((SELECT jsonb_object_agg(key, value) FROM jsonb_each(wounded) WHERE value::numeric > 0), '{}'::jsonb)
  WHERE id = p.id RETURNING * INTO p;
  RETURN p;
END $$;

CREATE OR REPLACE FUNCTION cf_hospitalize(p_player uuid, p_before jsonb, p_after jsonb, p_frac numeric) RETURNS bigint
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE
  pl players; k text; want jsonb := '{}'::jsonb; total bigint := 0; free bigint; scale numeric; added bigint := 0; n bigint;
BEGIN
  SELECT * INTO pl FROM players WHERE id = p_player;
  IF NOT FOUND THEN RETURN 0; END IF;
  FOREACH k IN ARRAY cf_troop_keys() LOOP
    n := floor(GREATEST(cf_tq(p_before, k) - cf_tq(p_after, k), 0)
              * LEAST(1, p_frac + (1 - p_frac) * cf_rstat(pl.research, 'triage') / 100));
    IF n > 0 THEN want := want || jsonb_build_object(k, n); total := total + n; END IF;
  END LOOP;
  IF total = 0 THEN RETURN 0; END IF;
  free := GREATEST(cf_player_beds(pl)
                   - cf_unit_count(pl.wounded) - cf_unit_count(pl.heal_troops), 0);
  IF free = 0 THEN RETURN 0; END IF;
  scale := LEAST(1, free::numeric / total);
  want := cf_scale_troops(want, scale);
  added := cf_unit_count(want);
  UPDATE players SET wounded = cf_add_troops(wounded, want) WHERE id = p_player;
  RETURN added;
END $$;

-- ===== 50m: expeditions obey the march cap too (same as part 19 otherwise) =====

CREATE OR REPLACE FUNCTION send_expedition(p_realm text, p_x int, p_y int, p_troops jsonb) RETURNS uuid
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE me players;
BEGIN
  SELECT * INTO me FROM players WHERE id = auth.uid();
  IF FOUND AND cf_unit_count(p_troops) > cf_march_cap(me) THEN
    RAISE EXCEPTION 'A march holds at most % troops. Banner Command research raises it.', cf_march_cap(me);
  END IF;
  PERFORM cf_set_extra_troops(p_troops);
  RETURN send_expedition(p_realm, p_x, p_y, cf_tq(p_troops,'infantry'), cf_tq(p_troops,'cavalry'),
                         cf_tq(p_troops,'archers'), cf_tq(p_troops,'siege'));
END $$;

-- ===== 50n: housekeeping =====
REVOKE ALL ON FUNCTION cf_rstat(jsonb, text) FROM PUBLIC, anon, authenticated;
REVOKE ALL ON FUNCTION cf_research_power(jsonb) FROM PUBLIC, anon, authenticated;
REVOKE ALL ON FUNCTION cf_node_cost(text, int) FROM PUBLIC, anon, authenticated;
REVOKE ALL ON FUNCTION cf_player_beds(players) FROM PUBLIC, anon, authenticated;
REVOKE ALL ON FUNCTION cf_tier_researched(jsonb, text, int) FROM PUBLIC, anon, authenticated;

-- Count research power for everyone now.
UPDATE players SET power = power WHERE research IS NOT NULL AND research <> '{}'::jsonb;
