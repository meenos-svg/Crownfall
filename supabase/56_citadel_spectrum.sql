-- ===== 56: the citadel building spectrum (levels 1-25) =====
-- Every building's upgrade cost, timer and power now come from level tables that pass exactly through
-- the milestone rows (Lv 1/5/10/15/20/25) and curve smoothly (log-linear) in between, snapped to
-- 3 significant figures. Upgrading TO level L costs row L.
--   Castle           Lv 25: 16.0M food & wood, 7.5M stone, 1.8M gold, 72 h, 225,000 power
--                    stone from Lv 7 (0.42x food), gold from Lv 13 (0.10x food)
--   Wall / Academy / Storehouse / Watchtower: the Castle row x 0.70 / 0.65 / 0.45 / 0.45 (cost & power),
--                    x 0.75 / 0.70 / 0.50 / 0.50 (timer)
--   Military family  (Barracks, Stables, Range, Workshop, Mage Spire, Hospital, Drill Grounds, Hall of War,
--                    Embassy, Forge) Lv 25: 8.2M / 8.2M / 3.8M / 850K, 36 h, 95,000 power
--   Resource plots   (Farm, Sawmill, Quarry, Gold Mine) Lv 25: 3.2M / 3.2M / 1.4M / 320K, 15 h, 38,000 power
-- Timer = base / (1 + construction speed %). No more 3-minute cap.
-- The Castle gates every other building (no building above the Castle's level) and each Castle level
-- needs the Wall one level below it; milestone levels need more (Lv 5 Barracks 4; Lv 10 Academy 9 +
-- Stables 9; Lv 15 Academy 14 + Range 14 + Embassy 14; Lv 20 Academy 19 + Mage Spire 19 + Hospital 19;
-- Lv 25 Academy 24 + Hall of War 24 + Workshop 24).
-- New buildings: the Embassy (reinforcements and alliance help) and the Mage Spire (mages train here
-- now). Existing castles get them at their Alliance Hall / Academy level.

-- ===== 56a: level tables =====
ALTER TABLE players ADD COLUMN IF NOT EXISTS embassy_level int NOT NULL DEFAULT 1 CHECK (embassy_level BETWEEN 1 AND 25);
ALTER TABLE players ADD COLUMN IF NOT EXISTS mage_spire_level int NOT NULL DEFAULT 1 CHECK (mage_spire_level BETWEEN 1 AND 25);

CREATE OR REPLACE FUNCTION cf_bld_family(p_key text) RETURNS text
LANGUAGE sql IMMUTABLE AS $$
  SELECT CASE upper(p_key)
    WHEN 'KEEP' THEN 'CASTLE' WHEN 'WALL' THEN 'WALL' WHEN 'ACADEMY' THEN 'ACADEMY'
    WHEN 'STOREHOUSE' THEN 'STOREHOUSE' WHEN 'WATCHTOWER' THEN 'WATCHTOWER'
    WHEN 'BARRACKS' THEN 'MILITARY' WHEN 'STABLES' THEN 'MILITARY' WHEN 'ARCHERY' THEN 'MILITARY' WHEN 'SIEGE' THEN 'MILITARY'
    WHEN 'MAGE_SPIRE' THEN 'MILITARY' WHEN 'HOSPITAL' THEN 'MILITARY' WHEN 'DRILL' THEN 'MILITARY'
    WHEN 'ALLIANCE_HALL' THEN 'MILITARY' WHEN 'EMBASSY' THEN 'MILITARY' WHEN 'FORGE' THEN 'MILITARY'
    WHEN 'FARM' THEN 'PLOT' WHEN 'LUMBER' THEN 'PLOT' WHEN 'QUARRY' THEN 'PLOT' WHEN 'MINT' THEN 'PLOT' END
$$;

-- Cost, base timer (seconds) and power of a building AT level p_level (upgrading to it costs this row).
CREATE OR REPLACE FUNCTION cf_bld_row(p_key text, p_level int,
  OUT food bigint, OUT timber bigint, OUT stone bigint, OUT gold bigint, OUT secs int, OUT power bigint)
LANGUAGE plpgsql IMMUTABLE AS $$
DECLARE i int := LEAST(GREATEST(coalesce(p_level, 1), 1), 25);
BEGIN
  CASE cf_bld_family(p_key)
    WHEN 'CASTLE' THEN
      food := (ARRAY[0, 1200, 2960, 7300, 18000, 27900, 43100, 66800, 103000, 160000, 223000, 312000, 436000, 609000, 850000, 1150000, 1550000, 2090000, 2820000, 3800000, 5070000, 6750000, 9000000, 12000000, 16000000])[i];
      stone := (ARRAY[0, 0, 0, 0, 0, 0, 18100, 24500, 33200, 45000, 66600, 98600, 146000, 216000, 320000, 442000, 609000, 840000, 1160000, 1600000, 2180000, 2970000, 4040000, 5510000, 7500000])[i];
      gold := (ARRAY[0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 43600, 44300, 45000, 66600, 98600, 146000, 216000, 320000, 452000, 639000, 902000, 1270000, 1800000])[i];
      secs := (ARRAY[0, 45, 113, 286, 720, 1111, 1714, 2646, 4083, 6300, 8642, 11855, 16262, 22307, 30600, 38268, 47857, 59849, 74845, 93600, 114749, 140676, 172461, 211428, 259200])[i];
      power := (ARRAY[200, 346, 600, 1040, 1800, 2460, 3350, 4570, 6230, 8500, 10800, 13700, 17400, 22100, 28000, 34700, 43000, 53400, 66100, 82000, 100000, 123000, 150000, 184000, 225000])[i];
    WHEN 'MILITARY' THEN
      food := (ARRAY[800, 1470, 2680, 4910, 9000, 14100, 22100, 34600, 54200, 85000, 119000, 166000, 231000, 322000, 450000, 606000, 817000, 1100000, 1480000, 2000000, 2650000, 3520000, 4660000, 6180000, 8200000])[i];
      stone := (ARRAY[0, 0, 0, 0, 0, 0, 5720, 8960, 14000, 22000, 32700, 48700, 72400, 108000, 160000, 221000, 305000, 420000, 580000, 800000, 1090000, 1490000, 2040000, 2780000, 3800000])[i];
      gold := (ARRAY[0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 10300, 14300, 20000, 29900, 44800, 67000, 100000, 150000, 212000, 300000, 425000, 601000, 850000])[i];
      secs := (ARRAY[25, 49, 95, 185, 360, 550, 841, 1285, 1963, 3000, 4156, 5756, 7974, 11045, 15300, 19134, 23928, 29924, 37423, 46800, 57374, 70338, 86231, 105714, 129600])[i];
      power := (ARRAY[90, 153, 260, 441, 750, 1030, 1400, 1920, 2630, 3600, 4580, 5830, 7410, 9430, 12000, 14900, 18400, 22800, 28300, 35000, 42700, 52200, 63700, 77800, 95000])[i];
    WHEN 'PLOT' THEN
      food := (ARRAY[300, 554, 1020, 1890, 3500, 5450, 8480, 13200, 20600, 32000, 44900, 63100, 88700, 125000, 175000, 236000, 318000, 429000, 578000, 780000, 1030000, 1370000, 1820000, 2410000, 3200000])[i];
      stone := (ARRAY[0, 0, 0, 0, 0, 0, 2120, 3300, 5140, 8000, 12000, 17900, 26800, 40100, 60000, 83300, 116000, 161000, 223000, 310000, 419000, 567000, 766000, 1040000, 1400000])[i];
      gold := (ARRAY[0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 4050, 5700, 8000, 11800, 17300, 25400, 37400, 55000, 78200, 111000, 158000, 225000, 320000])[i];
      secs := (ARRAY[15, 28, 52, 97, 180, 268, 399, 595, 886, 1320, 1821, 2513, 3467, 4784, 6600, 8222, 10242, 12759, 15894, 19800, 24200, 29577, 36150, 44182, 54000])[i];
      power := (ARRAY[40, 67, 113, 190, 320, 436, 594, 809, 1100, 1500, 1910, 2430, 3090, 3930, 5000, 6190, 7650, 9470, 11700, 14500, 17600, 21300, 25800, 31300, 38000])[i];
    WHEN 'WALL' THEN
      food := (ARRAY[0, 840, 2070, 5110, 12600, 19500, 30200, 46800, 72100, 112000, 156000, 218000, 305000, 426000, 595000, 805000, 1080000, 1460000, 1970000, 2660000, 3550000, 4720000, 6300000, 8400000, 11200000])[i];
      stone := (ARRAY[0, 0, 0, 0, 0, 0, 12700, 17200, 23200, 31500, 46600, 69000, 102000, 151000, 224000, 309000, 426000, 588000, 812000, 1120000, 1530000, 2080000, 2830000, 3860000, 5250000])[i];
      gold := (ARRAY[0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 30500, 31000, 31500, 46600, 69000, 102000, 151000, 224000, 316000, 447000, 631000, 889000, 1260000])[i];
      secs := (ARRAY[0, 34, 85, 214, 540, 833, 1286, 1984, 3062, 4725, 6482, 8891, 12196, 16730, 22950, 28701, 35893, 44887, 56134, 70200, 86062, 105507, 129346, 158571, 194400])[i];
      power := (ARRAY[140, 242, 420, 728, 1260, 1720, 2340, 3200, 4360, 5950, 7560, 9590, 12200, 15500, 19600, 24300, 30100, 37400, 46300, 57400, 70000, 86100, 105000, 129000, 158000])[i];
    WHEN 'ACADEMY' THEN
      food := (ARRAY[0, 780, 1920, 4740, 11700, 18100, 28000, 43400, 67000, 104000, 145000, 203000, 283000, 396000, 552000, 748000, 1010000, 1360000, 1830000, 2470000, 3300000, 4390000, 5850000, 7800000, 10400000])[i];
      stone := (ARRAY[0, 0, 0, 0, 0, 0, 11800, 15900, 21600, 29200, 43300, 64100, 94900, 140000, 208000, 287000, 396000, 546000, 754000, 1040000, 1420000, 1930000, 2630000, 3580000, 4880000])[i];
      gold := (ARRAY[0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 28300, 28800, 29200, 43300, 64100, 94900, 140000, 208000, 294000, 415000, 586000, 826000, 1170000])[i];
      secs := (ARRAY[0, 31, 79, 200, 504, 778, 1200, 1852, 2858, 4410, 6049, 8298, 11383, 15615, 21420, 26788, 33500, 41894, 52392, 65520, 80324, 98473, 120723, 148000, 181440])[i];
      power := (ARRAY[130, 225, 390, 676, 1170, 1600, 2180, 2970, 4050, 5520, 7020, 8900, 11300, 14400, 18200, 22600, 28000, 34700, 43000, 53300, 65000, 80000, 97500, 120000, 146000])[i];
    WHEN 'STOREHOUSE' THEN
      food := (ARRAY[0, 540, 1330, 3280, 8100, 12600, 19400, 30100, 46400, 72000, 100000, 140000, 196000, 274000, 382000, 518000, 698000, 940000, 1270000, 1710000, 2280000, 3040000, 4050000, 5400000, 7200000])[i];
      stone := (ARRAY[0, 0, 0, 0, 0, 0, 8140, 11000, 14900, 20200, 30000, 44400, 65700, 97200, 144000, 199000, 274000, 378000, 522000, 720000, 981000, 1340000, 1820000, 2480000, 3380000])[i];
      gold := (ARRAY[0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 19600, 19900, 20200, 30000, 44400, 65700, 97200, 144000, 203000, 288000, 406000, 572000, 810000])[i];
      secs := (ARRAY[0, 22, 56, 143, 360, 556, 857, 1323, 2042, 3150, 4321, 5928, 8131, 11154, 15300, 19134, 23928, 29924, 37422, 46800, 57374, 70338, 86230, 105714, 129600])[i];
      power := (ARRAY[90, 156, 270, 468, 810, 1110, 1510, 2060, 2800, 3820, 4860, 6160, 7830, 9940, 12600, 15600, 19400, 24000, 29700, 36900, 45000, 55400, 67500, 82800, 101000])[i];
    WHEN 'WATCHTOWER' THEN
      food := (ARRAY[0, 540, 1330, 3280, 8100, 12600, 19400, 30100, 46400, 72000, 100000, 140000, 196000, 274000, 382000, 518000, 698000, 940000, 1270000, 1710000, 2280000, 3040000, 4050000, 5400000, 7200000])[i];
      stone := (ARRAY[0, 0, 0, 0, 0, 0, 8140, 11000, 14900, 20200, 30000, 44400, 65700, 97200, 144000, 199000, 274000, 378000, 522000, 720000, 981000, 1340000, 1820000, 2480000, 3380000])[i];
      gold := (ARRAY[0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 19600, 19900, 20200, 30000, 44400, 65700, 97200, 144000, 203000, 288000, 406000, 572000, 810000])[i];
      secs := (ARRAY[0, 22, 56, 143, 360, 556, 857, 1323, 2042, 3150, 4321, 5928, 8131, 11154, 15300, 19134, 23928, 29924, 37422, 46800, 57374, 70338, 86230, 105714, 129600])[i];
      power := (ARRAY[90, 156, 270, 468, 810, 1110, 1510, 2060, 2800, 3820, 4860, 6160, 7830, 9940, 12600, 15600, 19400, 24000, 29700, 36900, 45000, 55400, 67500, 82800, 101000])[i];
    ELSE RAISE EXCEPTION 'Unknown building %', p_key;
  END CASE;
  timber := food;
END $$;

CREATE OR REPLACE FUNCTION cf_bld_power(p_key text, p_level int) RETURNS bigint
LANGUAGE sql IMMUTABLE AS $$ SELECT (cf_bld_row(p_key, p_level)).power $$;

-- Values by level.
CREATE OR REPLACE FUNCTION cf_lvl_value(p_table text, p_level int) RETURNS bigint
LANGUAGE sql IMMUTABLE AS $$
  SELECT (CASE p_table
    WHEN 'march_base' THEN ARRAY[5000, 6020, 7250, 8720, 10500, 11900, 13600, 15500, 17600, 20000, 22500, 25300, 28500, 32000, 36000, 39300, 43000, 46900, 51300, 56000, 60300, 64900, 69900, 75200, 81000]
    WHEN 'wall_hp' THEN ARRAY[2000, 2990, 4470, 6690, 10000, 12600, 15900, 20100, 25400, 32000, 38900, 47300, 57500, 69900, 85000, 102000, 122000, 146000, 175000, 210000, 250000, 297000, 353000, 420000, 500000]
    WHEN 'trap_cap' THEN ARRAY[500, 748, 1120, 1670, 2500, 3110, 3880, 4830, 6020, 7500, 8730, 10200, 11800, 13800, 16000, 17900, 20000, 22400, 25000, 28000, 30800, 33900, 37200, 40900, 45000]
    WHEN 'batch_cap' THEN ARRAY[50, 70, 90, 110, 150, 180, 210, 250, 300, 350, 400, 460, 530, 610, 700, 790, 880, 990, 1110, 1250, 1370, 1510, 1660, 1820, 2000]
    WHEN 'ward_cap' THEN ARRAY[1500, 1900, 2400, 3100, 4000, 4800, 5700, 6700, 8000, 9500, 10800, 12300, 13900, 15800, 18000, 19900, 22100, 24500, 27100, 30000, 32500, 35300, 38300, 41500, 45000]
    WHEN 'rally_cap' THEN ARRAY[25000, 30000, 35000, 42000, 50000, 57000, 66000, 76000, 87000, 100000, 112000, 125000, 140000, 156000, 175000, 192000, 210000, 230000, 251000, 275000, 296000, 319000, 344000, 371000, 400000]
    WHEN 'reinforce_cap' THEN ARRAY[10000, 12500, 16000, 20000, 25000, 29500, 34500, 40000, 47000, 55000, 61500, 68500, 76500, 85000, 95000, 103500, 112500, 122500, 133000, 145000, 154500, 165000, 176000, 187500, 200000]
    WHEN 'helps' THEN ARRAY[10, 11, 12, 12, 13, 14, 15, 16, 17, 18, 18, 19, 20, 21, 22, 22, 23, 24, 25, 26, 27, 28, 28, 29, 30]
    WHEN 'vault_fw' THEN ARRAY[50000, 58900, 69300, 81500, 96000, 113000, 133000, 156000, 184000, 217000, 255000, 300000, 354000, 416000, 490000, 577000, 679000, 799000, 940000, 1110000, 1300000, 1530000, 1800000, 2120000, 2500000]
    WHEN 'vault_stone' THEN ARRAY[20000, 23500, 27700, 32600, 38400, 45200, 53200, 62600, 73700, 86700, 102000, 120000, 141000, 166000, 196000, 231000, 271000, 319000, 376000, 443000, 521000, 613000, 722000, 850000, 1000000]
    WHEN 'vault_gold' THEN ARRAY[5000, 5890, 6930, 8150, 9600, 11300, 13300, 15600, 18400, 21700, 25500, 30000, 35400, 41600, 49000, 57700, 67900, 79900, 94000, 111000, 130000, 153000, 180000, 212000, 250000]
    WHEN 'plot_out' THEN ARRAY[600, 830, 1150, 1590, 2200, 2730, 3390, 4210, 5230, 6500, 7680, 9080, 10700, 12700, 15000, 17500, 20300, 23600, 27500, 32000, 36900, 42500, 49000, 56400, 65000]
    WHEN 'hero_slots' THEN ARRAY[1, 1, 1, 1, 1, 1, 1, 1, 1, 2, 2, 2, 2, 2, 2, 2, 2, 2, 2, 3, 3, 3, 3, 3, 3]
    END)[LEAST(GREATEST(coalesce(p_level, 1), 1), 25)]::bigint
$$;

-- Castle Lv 1/10/20: 1/2/3 march hero slots (heroes come later).
CREATE OR REPLACE FUNCTION cf_hero_slots(p_keep int) RETURNS int
LANGUAGE sql IMMUTABLE AS $$ SELECT cf_lvl_value('hero_slots', p_keep)::int $$;

-- Castle level a building opens at: Quarry 5, Gold Mine 12.
CREATE OR REPLACE FUNCTION cf_bld_unlock_castle(p_key text) RETURNS int
LANGUAGE sql IMMUTABLE AS $$ SELECT CASE upper(p_key) WHEN 'QUARRY' THEN 5 WHEN 'MINT' THEN 12 ELSE 1 END $$;

CREATE OR REPLACE FUNCTION cf_bld_name(p_key text) RETURNS text
LANGUAGE sql IMMUTABLE AS $$
  SELECT CASE upper(p_key) WHEN 'KEEP' THEN 'Castle' WHEN 'WALL' THEN 'City Wall' WHEN 'BARRACKS' THEN 'Barracks'
    WHEN 'STABLES' THEN 'Stables' WHEN 'ARCHERY' THEN 'Archery Range' WHEN 'SIEGE' THEN 'Siege Workshop'
    WHEN 'MAGE_SPIRE' THEN 'Mage Spire' WHEN 'ALLIANCE_HALL' THEN 'Hall of War' WHEN 'EMBASSY' THEN 'Embassy'
    WHEN 'HOSPITAL' THEN 'Field Hospital' WHEN 'DRILL' THEN 'Drill Grounds' WHEN 'ACADEMY' THEN 'Academy'
    WHEN 'WATCHTOWER' THEN 'Watchtower' WHEN 'STOREHOUSE' THEN 'Storehouse' WHEN 'FORGE' THEN 'Blacksmith Forge'
    WHEN 'FARM' THEN 'Farm' WHEN 'LUMBER' THEN 'Sawmill' WHEN 'QUARRY' THEN 'Quarry' WHEN 'MINT' THEN 'Gold Mine'
    ELSE initcap(lower(p_key)) END
$$;

-- What Castle level p_level needs: the Wall one below, and the milestone buildings one below.
CREATE OR REPLACE FUNCTION cf_castle_prereqs(p_level int) RETURNS jsonb
LANGUAGE sql IMMUTABLE AS $$
  SELECT CASE WHEN p_level < 2 THEN '{}'::jsonb ELSE
    jsonb_build_object('WALL', p_level - 1) || CASE p_level
      WHEN 5  THEN jsonb_build_object('BARRACKS', 4)
      WHEN 10 THEN jsonb_build_object('ACADEMY', 9, 'STABLES', 9)
      WHEN 15 THEN jsonb_build_object('ACADEMY', 14, 'ARCHERY', 14, 'EMBASSY', 14)
      WHEN 20 THEN jsonb_build_object('ACADEMY', 19, 'MAGE_SPIRE', 19, 'HOSPITAL', 19)
      WHEN 25 THEN jsonb_build_object('ACADEMY', 24, 'ALLIANCE_HALL', 24, 'SIEGE', 24)
      ELSE '{}'::jsonb END END
$$;

-- The prerequisites still missing, as text ("City Wall Lv 4, Barracks Lv 4"), or NULL when all are met.
CREATE OR REPLACE FUNCTION cf_castle_missing(p players, p_level int) RETURNS text
LANGUAGE sql STABLE AS $$
  SELECT string_agg(cf_bld_name(e.key) || ' Lv ' || e.value, ', ' ORDER BY e.key)
    FROM jsonb_each_text(cf_castle_prereqs(p_level)) e
   WHERE coalesce((to_jsonb(p) ->> (lower(e.key) || '_level'))::int, 0) < e.value::int
$$;

-- Old base-cost function: kept for anything that still asks, now reading the Lv 2 row.
CREATE OR REPLACE FUNCTION cf_building_base(p_key text,
  OUT food int, OUT timber int, OUT stone int, OUT gold int, OUT dur int)
LANGUAGE plpgsql IMMUTABLE AS $$
DECLARE r record;
BEGIN
  r := cf_bld_row(p_key, 2);
  food := r.food; timber := r.timber; stone := r.stone; gold := r.gold; dur := r.secs;
END $$;

-- Free finish: builds with 5 minutes or less left finish free (plus VIP minutes).
CREATE OR REPLACE FUNCTION cf_free_finish_secs(p players) RETURNS int
LANGUAGE sql STABLE AS $$ SELECT 300 + cf_vip_pct(p.id, 'build') * 60 $$;

-- ===== 56b: building, finishing, and the Castle gate =====
CREATE OR REPLACE FUNCTION start_building_upgrade(p_building text) RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE
  p players := cf_me_for_update(); k text := upper(coalesce(p_building, '')); lvl int; c record; miss text; secs int;
BEGIN
  IF cf_bld_family(k) IS NULL THEN RAISE EXCEPTION 'Unknown building %', p_building; END IF;
  IF p.build_key IS NOT NULL THEN RAISE EXCEPTION 'A construction queue is already active.'; END IF;
  lvl := (to_jsonb(p) ->> (lower(k) || '_level'))::int;
  IF lvl >= 25 THEN RAISE EXCEPTION 'Already at max level 25.'; END IF;
  IF p.keep_level < cf_bld_unlock_castle(k) THEN
    RAISE EXCEPTION 'The % opens at Castle level %.', cf_bld_name(k), cf_bld_unlock_castle(k);
  END IF;
  IF k <> 'KEEP' AND lvl + 1 > p.keep_level THEN
    RAISE EXCEPTION 'Upgrade your Castle first: no building can pass the Castle (level %).', p.keep_level;
  END IF;
  IF k = 'KEEP' THEN
    miss := cf_castle_missing(p, lvl + 1);
    IF miss IS NOT NULL THEN RAISE EXCEPTION 'Castle level % needs %.', lvl + 1, miss; END IF;
  END IF;
  c := cf_bld_row(k, lvl + 1);
  IF p.food < c.food OR p.timber < c.timber OR p.stone < c.stone OR p.gold < c.gold THEN
    RAISE EXCEPTION 'Insufficient resources for upgrade.';
  END IF;
  secs := GREATEST(ceil(c.secs / (1 + GREATEST(cf_research_bonus(p.id, 'MASONRY'), 0) / 100.0))::int, 1);
  UPDATE players SET
    food = food - c.food, timber = timber - c.timber, stone = stone - c.stone, gold = gold - c.gold,
    build_key = k, build_ends_at = now() + make_interval(secs => secs)
  WHERE id = p.id RETURNING * INTO p;
  DELETE FROM alliance_helps WHERE player_id = p.id AND kind = 'BUILD';
  RETURN p;
END $$;

-- Finishing: free with 5 minutes (+VIP) or less left; otherwise an hourglass or 100 gold, or wait.
CREATE OR REPLACE FUNCTION complete_building_upgrade(p_use_speedup boolean DEFAULT false) RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE
  p players := cf_me_for_update();
  col text;
BEGIN
  IF p.build_key IS NULL THEN RAISE EXCEPTION 'No active construction.'; END IF;
  IF p.build_ends_at <= now() + make_interval(secs => cf_free_finish_secs(p)) THEN
    NULL;   -- done, or inside the free window
  ELSIF p_use_speedup THEN
    IF p.speedups > 0 THEN
      UPDATE players SET speedups = speedups - 1 WHERE id = p.id;
    ELSIF p.gold >= 100 THEN
      UPDATE players SET gold = gold - 100 WHERE id = p.id;
    ELSE
      RAISE EXCEPTION 'Need 1 Speedup Hourglass or 100 Gold.';
    END IF;
  ELSE
    RAISE EXCEPTION 'Construction is not finished yet.';
  END IF;
  col := lower(p.build_key) || '_level';
  EXECUTE format(
    'UPDATE players SET %1$I = LEAST(%1$I + 1, 25), build_key = NULL, build_ends_at = NULL WHERE id = $1 RETURNING *',
    col) INTO p USING p.id;
  DELETE FROM alliance_helps WHERE player_id = p.id AND kind = 'BUILD';
  RETURN p;
END $$;

-- ===== 56c: alliance help (Embassy) =====
-- Ask your alliance for help on the build or research under way. Each help cuts max(1 minute, 1% of
-- the time left); you can take up to 10 helps (Embassy Lv 1) .. 30 (Lv 25) per timer.
CREATE TABLE IF NOT EXISTS alliance_helps (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  player_id uuid NOT NULL REFERENCES players(id) ON DELETE CASCADE,
  alliance_id uuid NOT NULL,
  kind text NOT NULL CHECK (kind IN ('BUILD', 'RESEARCH')),
  target text NOT NULL,
  max_helps int NOT NULL,
  helpers uuid[] NOT NULL DEFAULT '{}',
  created_at timestamptz NOT NULL DEFAULT now(),
  UNIQUE (player_id, kind)
);
ALTER TABLE alliance_helps ENABLE ROW LEVEL SECURITY;
CREATE INDEX IF NOT EXISTS alliance_helps_alliance ON alliance_helps (alliance_id);

CREATE OR REPLACE FUNCTION cf_max_helps(p_embassy int) RETURNS int
LANGUAGE sql IMMUTABLE AS $$ SELECT cf_lvl_value('helps', p_embassy)::int $$;

CREATE OR REPLACE FUNCTION request_alliance_help(p_kind text) RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE p players := cf_me_for_update(); k text := upper(coalesce(p_kind, '')); tgt text;
BEGIN
  IF p.alliance_id IS NULL THEN RAISE EXCEPTION 'Join an alliance to ask for help.'; END IF;
  IF k = 'BUILD' THEN
    IF p.build_key IS NULL OR p.build_ends_at <= now() THEN RAISE EXCEPTION 'Nothing is being built.'; END IF;
    tgt := p.build_key;
  ELSIF k = 'RESEARCH' THEN
    IF p.research_key IS NULL OR p.research_ends_at <= now() THEN RAISE EXCEPTION 'No research under way.'; END IF;
    tgt := p.research_key;
  ELSE RAISE EXCEPTION 'Ask for help with BUILD or RESEARCH.'; END IF;
  IF EXISTS (SELECT 1 FROM alliance_helps WHERE player_id = p.id AND kind = k AND target = tgt) THEN
    RAISE EXCEPTION 'You already asked for help with this.';
  END IF;
  DELETE FROM alliance_helps WHERE player_id = p.id AND kind = k;
  INSERT INTO alliance_helps (player_id, alliance_id, kind, target, max_helps)
  VALUES (p.id, p.alliance_id, k, tgt, cf_max_helps(p.embassy_level));
END $$;

-- One help: cut the timer by max(60 s, 1% of what is left). Returns the seconds cut (0 = nothing to do).
CREATE OR REPLACE FUNCTION cf_apply_help(p_help uuid, p_helper uuid) RETURNS int
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE h alliance_helps; t players; left_s numeric; cut int;
BEGIN
  SELECT * INTO h FROM alliance_helps WHERE id = p_help FOR UPDATE;
  IF NOT FOUND OR h.player_id = p_helper OR p_helper = ANY (h.helpers) OR cardinality(h.helpers) >= h.max_helps THEN RETURN 0; END IF;
  SELECT * INTO t FROM players WHERE id = h.player_id FOR UPDATE;
  IF h.kind = 'BUILD' THEN
    IF t.build_key IS DISTINCT FROM h.target OR t.build_ends_at <= now() THEN RETURN 0; END IF;
    left_s := extract(epoch FROM t.build_ends_at - now());
  ELSE
    IF t.research_key IS DISTINCT FROM h.target OR t.research_ends_at <= now() THEN RETURN 0; END IF;
    left_s := extract(epoch FROM t.research_ends_at - now());
  END IF;
  cut := ceil(LEAST(GREATEST(60, left_s * 0.01), left_s))::int;
  IF h.kind = 'BUILD' THEN UPDATE players SET build_ends_at = build_ends_at - make_interval(secs => cut) WHERE id = t.id;
  ELSE UPDATE players SET research_ends_at = research_ends_at - make_interval(secs => cut) WHERE id = t.id; END IF;
  UPDATE alliance_helps SET helpers = helpers || p_helper WHERE id = h.id;
  RETURN cut;
END $$;
REVOKE ALL ON FUNCTION cf_apply_help(uuid, uuid) FROM PUBLIC, anon, authenticated;

CREATE OR REPLACE FUNCTION help_ally(p_help uuid) RETURNS int
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE me players; a uuid;
BEGIN
  SELECT * INTO me FROM players WHERE id = auth.uid();
  SELECT alliance_id INTO a FROM alliance_helps WHERE id = p_help;
  IF me.alliance_id IS NULL OR a IS DISTINCT FROM me.alliance_id THEN RAISE EXCEPTION 'That request is not from your alliance.'; END IF;
  RETURN cf_apply_help(p_help, me.id);
END $$;

-- Help every open request in your alliance once. Returns how many you helped.
CREATE OR REPLACE FUNCTION help_all_allies() RETURNS int
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE me players; r record; n int := 0;
BEGIN
  SELECT * INTO me FROM players WHERE id = auth.uid();
  IF me.alliance_id IS NULL THEN RETURN 0; END IF;
  FOR r IN SELECT id FROM alliance_helps WHERE alliance_id = me.alliance_id AND player_id <> me.id
             AND NOT (me.id = ANY (helpers)) AND cardinality(helpers) < max_helps ORDER BY created_at LOOP
    IF cf_apply_help(r.id, me.id) > 0 THEN n := n + 1; END IF;
  END LOOP;
  RETURN n;
END $$;

-- Open requests in my alliance (mine included), still running.
CREATE OR REPLACE FUNCTION alliance_help_list() RETURNS TABLE (
  id uuid, player_id uuid, player_name text, kind text, target text, helps int, max_helps int, helped_by_me boolean, ends_at timestamptz)
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT h.id, h.player_id, p.username, h.kind, h.target, cardinality(h.helpers), h.max_helps, auth.uid() = ANY (h.helpers),
         CASE h.kind WHEN 'BUILD' THEN p.build_ends_at ELSE p.research_ends_at END
    FROM alliance_helps h JOIN players p ON p.id = h.player_id
   WHERE h.alliance_id = (SELECT alliance_id FROM players WHERE id = auth.uid())
     AND CASE h.kind WHEN 'BUILD' THEN p.build_key = h.target AND p.build_ends_at > now()
                     ELSE p.research_key = h.target AND p.research_ends_at > now() END
   ORDER BY h.created_at
$$;

REVOKE ALL ON FUNCTION request_alliance_help(text), help_ally(uuid), help_all_allies(), alliance_help_list() FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION request_alliance_help(text), help_ally(uuid), help_all_allies(), alliance_help_list() TO authenticated;

-- ===== 56d: what each building gives =====
-- Castle: march capacity (5,000 -> 81,000). City Wall: wall HP (2,000 -> 500,000) and trap capacity (500 -> 45,000).
CREATE OR REPLACE FUNCTION cf_march_base(p_keep int) RETURNS bigint
LANGUAGE sql IMMUTABLE AS $$ SELECT cf_lvl_value('march_base', p_keep) $$;

CREATE OR REPLACE FUNCTION cf_trap_capacity(p_wall int) RETURNS bigint
LANGUAGE sql IMMUTABLE AS $$ SELECT cf_lvl_value('trap_cap', p_wall) $$;

-- Trap room: the Wall's row x (1 + trap capacity research); 45,000 -> 92,250 with every trap-capacity study.
CREATE OR REPLACE FUNCTION cf_player_trap_cap(p players) RETURNS bigint
LANGUAGE sql STABLE AS $$ SELECT round(cf_trap_capacity(p.wall_level) * (1 + cf_rstat(p.research, 'trap_cap') / 100))::bigint $$;

CREATE OR REPLACE FUNCTION cf_wall_hp(p players) RETURNS float8
LANGUAGE sql STABLE AS $$
  SELECT CASE WHEN p.wall_level < 1 THEN 0 ELSE
    cf_lvl_value('wall_hp', p.wall_level) * (1 + coalesce((p.research->>'FORTIFICATION')::int, 0) * 0.10) END
$$;

-- Field Hospital ward (1,500 -> 45,000 beds).
CREATE OR REPLACE FUNCTION cf_hospital_beds(p_level int) RETURNS bigint
LANGUAGE sql IMMUTABLE AS $$ SELECT cf_lvl_value('ward_cap', p_level) $$;

-- Hall of War: rally capacity (25,000 -> 400,000), plus War Standards.
CREATE OR REPLACE FUNCTION cf_rally_base(p_keep int) RETURNS bigint   -- the argument is now the Hall of War level
LANGUAGE sql IMMUTABLE AS $$ SELECT cf_lvl_value('rally_cap', p_keep) $$;
CREATE OR REPLACE FUNCTION cf_rally_cap(p players) RETURNS bigint
LANGUAGE sql STABLE AS $$ SELECT cf_rally_base(p.alliance_hall_level) + cf_rstat(p.research, 'rally_cap')::bigint $$;

-- Embassy: room for allied troops (10,000 -> 200,000), plus Allied Garrisoning.
CREATE OR REPLACE FUNCTION cf_embassy_cap(p players) RETURNS bigint
LANGUAGE sql STABLE AS $$ SELECT (cf_lvl_value('reinforce_cap', p.embassy_level) + cf_rstat(p.research, 'reinforce_cap'))::bigint $$;

-- Storehouse: hidden from raiders, per resource (food & timber 50K -> 2.5M, stone 20K -> 1.0M, gold 5K -> 250K),
-- plus Hidden Cellars / Obsidian Vaults.
CREATE OR REPLACE FUNCTION cf_storehouse_safe(p_level int) RETURNS bigint
LANGUAGE sql IMMUTABLE AS $$ SELECT cf_lvl_value('vault_fw', p_level) $$;
CREATE OR REPLACE FUNCTION cf_vault_safe(p players, p_res text) RETURNS bigint
LANGUAGE sql STABLE AS $$
  SELECT round(cf_lvl_value(CASE lower(p_res) WHEN 'stone' THEN 'vault_stone' WHEN 'gold' THEN 'vault_gold' ELSE 'vault_fw' END,
                            p.storehouse_level) * (1 + cf_rstat(p.research, 'vault') / 100))::bigint
$$;

-- Training halls: batch size by hall level (50 -> 2,000), the Drill Grounds add a quarter of their own row.
CREATE OR REPLACE FUNCTION cf_batch_cap(p players, p_troop text) RETURNS int
LANGUAGE sql STABLE AS $$
  SELECT (cf_lvl_value('batch_cap', coalesce((to_jsonb(p) ->> (lower((cf_troop_base(p_troop)).building) || '_level'))::int, 1))
          + round(cf_lvl_value('batch_cap', p.drill_level) * 0.25))::int
$$;

-- Resource plots: Farm & Sawmill 600 -> 65,000 an hour, Quarry 0.45x, Gold Mine 0.12x.
CREATE OR REPLACE FUNCTION cf_yield_base(p_res text, p_level int) RETURNS bigint
LANGUAGE sql IMMUTABLE AS $$
  SELECT round(cf_lvl_value('plot_out', p_level) * CASE upper(p_res)
    WHEN 'FOOD' THEN 1 WHEN 'TIMBER' THEN 1 WHEN 'STONE' THEN 0.45 WHEN 'GOLD' THEN 0.12 ELSE 0 END)::bigint
$$;

-- Plots hold at most 10 hours of output: production stops after 10 hours unbanked.
CREATE OR REPLACE FUNCTION cf_made_since(p_rate bigint, p_since timestamptz) RETURNS bigint
LANGUAGE sql STABLE AS $$
  SELECT round(p_rate * LEAST(GREATEST(extract(epoch FROM now() - p_since), 0), 36000) / 3600.0)::bigint
$$;

-- the Quarry works from Castle Lv 5, the Gold Mine from Castle Lv 12
CREATE OR REPLACE FUNCTION cf_accrue_player(p_id uuid) RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE
  p players; y numeric := 1;
  f bigint := 0; t bigint := 0; s bigint := 0; g bigint := 0;
BEGIN
  SELECT * INTO p FROM players WHERE id = p_id FOR UPDATE;
  IF NOT FOUND OR p.is_bot THEN RETURN; END IF;
  -- at most every 30 seconds, so rounding never eats production
  IF LEAST(p.harvest_food_at, p.harvest_timber_at, p.harvest_stone_at, p.harvest_gold_at) > now() - interval '30 seconds' THEN RETURN; END IF;
  IF p.alliance_id IS NOT NULL THEN
    SELECT 1 + tech_yield_level * 0.08 INTO y FROM alliances WHERE id = p.alliance_id;
    y := coalesce(y, 1);
  END IF;
  f := cf_made_since(round(cf_yield_base('FOOD',   p.farm_level)   * (y + cf_research_bonus(p.id, 'FOOD_YIELD')   / 100))::bigint, p.harvest_food_at);
  t := cf_made_since(round(cf_yield_base('TIMBER', p.lumber_level) * (y + cf_research_bonus(p.id, 'TIMBER_YIELD') / 100))::bigint, p.harvest_timber_at);
  s := cf_made_since(round(cf_yield_base('STONE',  p.quarry_level) * (p.keep_level >= 5)::int * (y + cf_research_bonus(p.id, 'STONE_YIELD')  / 100))::bigint, p.harvest_stone_at);
  g := cf_made_since(round(cf_yield_base('GOLD',   p.mint_level) * (p.keep_level >= 12)::int   * (y + cf_research_bonus(p.id, 'GOLD_YIELD')   / 100))::bigint, p.harvest_gold_at);
  UPDATE players SET
    food   = LEAST(food   + GREATEST(f, 0), 999999999),
    timber = LEAST(timber + GREATEST(t, 0), 999999999),
    stone  = LEAST(stone  + GREATEST(s, 0), 999999999),
    gold   = LEAST(gold   + GREATEST(g, 0), 999999999),
    harvest_food_at = now(), harvest_timber_at = now(), harvest_stone_at = now(), harvest_gold_at = now(),
    last_harvest_at = now()
  WHERE id = p.id;
END $$;

-- Mages train at the Mage Spire.
CREATE OR REPLACE FUNCTION cf_troop_base(p_key text,
  OUT food int, OUT timber int, OUT stone int, OUT gold int, OUT sec_per_unit int, OUT building text)
LANGUAGE plpgsql IMMUTABLE AS $$
DECLARE s record;
BEGIN
  IF upper(p_key) NOT IN ('INFANTRY','CAVALRY','ARCHERS','SIEGE','PIKEMEN','MAGES') THEN RAISE EXCEPTION 'Unknown troop type %', p_key; END IF;
  s := cf_troop_stats(p_key, 1);
  food := s.food; timber := s.timber; stone := s.stone; gold := s.gold; sec_per_unit := s.secs;
  building := CASE upper(p_key) WHEN 'CAVALRY' THEN 'STABLES' WHEN 'ARCHERS' THEN 'ARCHERY' WHEN 'SIEGE' THEN 'SIEGE'
                                WHEN 'MAGES' THEN 'MAGE_SPIRE' ELSE 'BARRACKS' END;
END $$;

-- Training: batch = the hall's row (+ Drill Grounds), time = units x unit time / (1 + hall level % + training speed %).
CREATE OR REPLACE FUNCTION start_troop_training(p_troop text, p_qty int) RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE
  p players := cf_me_for_update(); k text := lower(coalesce(p_troop, '')); b record; u record; s record;
  q int; blvl int; ulvl int; speed numeric; secs int;
BEGIN
  IF k = 'pikemen' THEN RAISE EXCEPTION 'Pikemen have joined the Infantry.'; END IF;
  IF NOT (k = ANY (cf_troop_keys())) THEN RAISE EXCEPTION 'Unknown troop type %', p_troop; END IF;
  q := LEAST(GREATEST(coalesce(p_qty, 1), 1), cf_batch_cap(p, k));
  b := cf_troop_base(k);
  s := cf_troop_stats(k, cf_troop_tier(p.troop_tiers, k));
  u := cf_troop_unlock(k);
  EXECUTE format('SELECT %I FROM players WHERE id = $1', lower(u.building) || '_level') INTO ulvl USING p.id;
  IF ulvl < u.min_level THEN
    RAISE EXCEPTION '% need the % at level %.', s.name, initcap(replace(lower(u.building), '_', ' ')), u.min_level;
  END IF;
  IF p.train_key IS NOT NULL THEN RAISE EXCEPTION 'Troops are already training.'; END IF;
  IF p.food < s.food * q OR p.timber < s.timber * q OR p.stone < s.stone * q OR p.gold < s.gold * q THEN
    RAISE EXCEPTION 'Insufficient resources to train % troops.', q;
  END IF;
  EXECUTE format('SELECT %I FROM players WHERE id = $1', lower(b.building) || '_level') INTO blvl USING p.id;
  speed := 1 + (blvl + GREATEST(cf_research_bonus(p.id, 'DRILL_DOCTRINE'), 0)) / 100.0;   -- +1% per hall level, research, talents, gear, VIP
  secs := GREATEST(ceil(q * s.secs / speed)::int, 1);
  UPDATE players SET
    food = food - s.food * q, timber = timber - s.timber * q, stone = stone - s.stone * q, gold = gold - s.gold * q,
    train_key = upper(k), train_qty = q, train_ends_at = now() + make_interval(secs => secs)
  WHERE id = p.id RETURNING * INTO p;
  RETURN p;
END $$;

-- Blacksmith Forge: -1% forging gold per level (-25% at Lv 25).
CREATE OR REPLACE FUNCTION forge_gear(p_slot text, p_grade int, p_focus text DEFAULT 'WAR') RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE p players := cf_me_for_update(); g int := LEAST(GREATEST(coalesce(p_grade, 1), 1), 5); mat int; cost int; lvl int; new_id uuid;
BEGIN
  IF NOT (p_slot = ANY (cf_gear_slots())) THEN RAISE EXCEPTION 'Unknown gear slot %', p_slot; END IF;
  lvl := cf_lord_level(p.honor);
  IF lvl < cf_grade_lord_level(g) THEN RAISE EXCEPTION 'That grade needs Lord level %.', cf_grade_lord_level(g); END IF;
  mat := coalesce((p.materials->>g::text)::int, 0); cost := round(cf_gear_forge_gold(g) * (1 - LEAST(GREATEST(p.forge_level, 1), 25) / 100.0));
  IF mat < 6 THEN RAISE EXCEPTION 'Forging needs 6 grade-% materials (you have %). Hunt monsters or fuse lower ones.', g, mat; END IF;
  IF p.gold < cost THEN RAISE EXCEPTION 'Forging needs % Gold.', cost; END IF;
  IF (SELECT count(*) FROM gear_items WHERE player_id = p.id) >= 60 THEN RAISE EXCEPTION 'Your armory is full (60). Dismantle some pieces.'; END IF;
  INSERT INTO gear_items (player_id, slot, grade, focus, stats) VALUES (p.id, p_slot, g, upper(coalesce(p_focus, 'WAR')), cf_gear_roll(p_slot, g, p_focus))
  RETURNING id INTO new_id;
  UPDATE players SET gold = gold - cost, materials = materials || jsonb_build_object(g::text, mat - 6) WHERE id = p.id;
  -- an empty slot takes the new piece at once
  IF NOT (p.equipped ? p_slot) THEN
    UPDATE players SET equipped = equipped || jsonb_build_object(p_slot, new_id::text) WHERE id = p.id;
    PERFORM cf_gear_refresh(p.id);
  END IF;
  SELECT * INTO p FROM players WHERE id = p.id;
  RETURN p;
END $$;

-- ===== 56e: the Storehouse protects each resource on its own row =====
CREATE OR REPLACE FUNCTION cf_resolve_march(p_march uuid)
 RETURNS void
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO 'public'
AS $function$
DECLARE
  v_own jsonb; v_own_left jsonb;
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

  -- Reinforcement of an ally's castle: station in their Embassy (part 51)
  IF m.march_type = 'REINFORCE' AND m.target_type = 'KINGDOM' THEN
    PERFORM cf_embassy_arrive(m, att);
    RETURN;
  END IF;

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
    -- the army brings home what it can carry: max load = sum(units x load) x (1 + load research)
    DECLARE cap numeric := cf_army_load(m.troops_json, att.troop_tiers) * (1 + cf_rstat(att.research, 'load') / 100);
            tot numeric := coalesce(node.reward_food, 0) + coalesce(node.reward_timber, 0) + coalesce(node.reward_stone, 0) + coalesce(node.reward_gold, 0);
            f numeric;
    BEGIN
      f := CASE WHEN tot <= cap OR tot = 0 THEN 1 ELSE cap / tot END;
      node.reward_food := floor(coalesce(node.reward_food, 0) * f); node.reward_timber := floor(coalesce(node.reward_timber, 0) * f);
      node.reward_stone := floor(coalesce(node.reward_stone, 0) * f); node.reward_gold := floor(coalesce(node.reward_gold, 0) * f);
    END;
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
    v_aw := cf_hospitalize(att.id, m.troops_json, v_left, 1.0);   -- PvE: every fallen troop is carried home wounded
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
    v_aw := cf_hospitalize(att.id, m.troops_json, v_left, 1.0);   -- PvE: every fallen troop is carried home wounded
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
  def := cf_trap_release(def);   -- traps finished in the queue stand on the wall
  v_own := cf_player_troops(def);
  v_before := cf_add_troops(v_own, cf_embassy_troops(def.id));   -- allies stationed here fight too
  v_ab := cf_sim_buffs(att, 'KINGDOM', false, false); v_db := cf_sim_buffs(def, 'KINGDOM', false, true);
  v_sim := cf_battle_sim(m.troops_json, cf_tier_mults(att.troop_tiers), v_ab, v_before, cf_tier_mults(def.troop_tiers), v_db,
                         cf_wall_hp(def), def.traps, cf_trap_buff(def), hashtext(m.id::text));
  v_edge := cf_counter_edge(m.troops_json, v_before);   -- shown as army mix
  v_atk := (v_sim->>'att_str')::numeric; v_def := (v_sim->>'def_str')::numeric; v_tp := (v_sim->>'trap_kills')::numeric;
  v_left := cf_sim_back(m.troops_json, v_sim->'att_left', 0);
  v_def_left := cf_sim_back(v_before, v_sim->'def_left', 0);
  SELECT (v_sim->>'victory')::boolean AS victory, 1 - cf_unit_count(v_left)::numeric / GREATEST(cf_unit_count(m.troops_json), 1) AS att_loss,
         0::numeric AS def_loss INTO c;
  v_def_losses := cf_unit_count(v_before) - cf_unit_count(v_def_left);
  v_own_left := cf_embassy_split(def.id, v_own, v_before, v_def_left);
  v_dw := cf_hospitalize(def.id, v_own, v_own_left, 0.85);   -- defenders mostly survive, wounded
  v_tl := cf_traps_total(def.traps) - cf_traps_total(v_sim->'traps_left');
  v_sim := v_sim || jsonb_build_object('wall_state', cf_trap_aftermath(def, v_sim));   -- auto-repair, broken pool, repair quote

  IF c.victory THEN
    v_carry := round(GREATEST(cf_army_load(v_left, att.troop_tiers), 200) / 4 * (1 + cf_rstat(att.research, 'load') / 100));   -- each resource up to a quarter of carry
    v_safe := cf_vault_safe(def);         -- the Storehouse hides this much of each
    lf := LEAST(floor(GREATEST(def.food - v_safe, 0) * 0.15)::bigint, v_carry);
    lt := LEAST(floor(GREATEST(def.timber - v_safe, 0) * 0.15)::bigint, v_carry);
    ls := LEAST(floor(GREATEST(def.stone - cf_vault_safe(def, 'stone'), 0) * 0.15)::bigint, v_carry);
    lg := LEAST(floor(GREATEST(def.gold - cf_vault_safe(def, 'gold'), 0) * 0.15)::bigint, v_carry);
  END IF;

  UPDATE players SET infantry = cf_tq(v_own_left,'infantry'), cavalry = cf_tq(v_own_left,'cavalry'),
                     archers = cf_tq(v_own_left,'archers'), siege = cf_tq(v_own_left,'siege'),
                     pikemen = cf_tq(v_own_left,'pikemen'), mages = cf_tq(v_own_left,'mages'),
                     food = food - lf, timber = timber - lt, stone = stone - ls, gold = gold - lg,
                     honor = honor + CASE WHEN c.victory THEN 0 ELSE 60 END
   WHERE id = def.id;
  PERFORM cf_march_home(m, v_left);
  v_aw := cf_hospitalize(att.id, m.troops_json, v_left, 0.6);   -- most of the badly wounded are carried home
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
  v_own jsonb; v_own_left jsonb;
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
    def := cf_trap_release(def);
    v_own := cf_player_troops(def);
    v_before := cf_add_troops(v_own, cf_embassy_troops(def.id));
    v_ab := cf_sim_buffs(lead, 'KINGDOM', true, false); v_db := cf_sim_buffs(def, 'KINGDOM', false, true);
    v_sim := cf_battle_sim(v_army,
      (SELECT jsonb_object_agg(kk, mm) FROM (
         SELECT kk, coalesce(sum(cf_tq(rp.troops_json, kk) * cf_tier_mult(cf_troop_tier(pl.troop_tiers, kk)))
                / NULLIF(sum(cf_tq(rp.troops_json, kk)), 0), 1) mm
           FROM rally_participants rp JOIN players pl ON pl.id = rp.player_id, unnest(cf_troop_keys()) kk
          WHERE rp.rally_id = r.id GROUP BY kk) q),
      v_ab, v_before, cf_tier_mults(def.troop_tiers), v_db, cf_wall_hp(def), def.traps, cf_trap_buff(def), hashtext(r.id::text));
    v_back := cf_sim_back(v_army, v_sim->'att_left', 0);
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
      v_carry := round(GREATEST(cf_army_load(coalesce(v_back, cf_scale_troops(v_army, 1 - c.att_loss)),
                                     (SELECT troop_tiers FROM players WHERE id = r.leader_id)), 200)::bigint / 4
                 * (1 + cf_rstat((SELECT research FROM players WHERE id = r.leader_id), 'load') / 100));
      v_safe := cf_vault_safe(def);
      lf := LEAST(floor(GREATEST(def.food - v_safe, 0) * 0.25)::bigint, v_carry);
      lt := LEAST(floor(GREATEST(def.timber - v_safe, 0) * 0.25)::bigint, v_carry);
      ls := LEAST(floor(GREATEST(def.stone - cf_vault_safe(def, 'stone'), 0) * 0.25)::bigint, v_carry);
      lg := LEAST(floor(GREATEST(def.gold - cf_vault_safe(def, 'gold'), 0) * 0.25)::bigint, v_carry);
    END IF;
  END IF;

  IF r.target_type = 'KINGDOM' THEN
    v_def_left := cf_sim_back(v_before, v_sim->'def_left', 0);
    v_def_losses := cf_unit_count(v_before) - cf_unit_count(v_def_left);
    v_own_left := cf_embassy_split(def.id, v_own, v_before, v_def_left);
    v_dw := cf_hospitalize(def.id, v_own, v_own_left, 0.85);
    v_tl := cf_traps_total(def.traps) - cf_traps_total(v_sim->'traps_left');
    v_sim := v_sim || jsonb_build_object('wall_state', cf_trap_aftermath(def, v_sim));   -- auto-repair, broken pool, repair quote
    UPDATE players SET infantry = cf_tq(v_own_left,'infantry'), cavalry = cf_tq(v_own_left,'cavalry'),
                       archers = cf_tq(v_own_left,'archers'), siege = cf_tq(v_own_left,'siege'),
                       pikemen = cf_tq(v_own_left,'pikemen'), mages = cf_tq(v_own_left,'mages'),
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
    v_aw := v_aw + cf_hospitalize(p.player_id, p.troops_json, v_left, CASE WHEN v_sim IS NOT NULL THEN 0.6 ELSE 1.0 END);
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

-- The snapshot: Academy +1% research per level, Hall of War rally, Embassy, and the Lv 25 plot passives.
CREATE OR REPLACE FUNCTION cf_stat_snapshot(p players, p_target text DEFAULT 'KINGDOM', p_rally boolean DEFAULT false, p_home boolean DEFAULT false)
RETURNS jsonb LANGUAGE plpgsql STABLE SECURITY DEFINER SET search_path = public AS $$
DECLARE
  r jsonb := coalesce(p.research, '{}'::jsonb); g jsonb := coalesce(p.gear_stats, '{}'::jsonb); t jsonb := coalesce(p.talents, '{}'::jsonb);
  b jsonb; cap jsonb; tot jsonb := '{}'::jsonb; k text; atk0 numeric; def0 numeric; hp0 numeric; heroes numeric := 0;
BEGIN
  -- Lv 25 resource plots: Sawmill +1.5% ranged & siege DEF, Quarry +1.5% infantry & trap HP, Gold Mine +1.5% cavalry & mage ATK
  cap := jsonb_build_object(
    'def_archers', CASE WHEN p.lumber_level >= 25 THEN 1.5 ELSE 0 END, 'def_siege', CASE WHEN p.lumber_level >= 25 THEN 1.5 ELSE 0 END,
    'hp_infantry', CASE WHEN p.quarry_level >= 25 THEN 1.5 ELSE 0 END, 'trap_hp', CASE WHEN p.quarry_level >= 25 THEN 1.5 ELSE 0 END,
    'atk_cavalry', CASE WHEN p.mint_level >= 25 THEN 1.5 ELSE 0 END, 'atk_mages', CASE WHEN p.mint_level >= 25 THEN 1.5 ELSE 0 END);
  atk0 := cf_parts_sum(cf_atk_parts(p, p_target)) + cf_rstat(r, 'atk_global');                      -- research, talents, gear, title, VIP, alliance
  def0 := cf_parts_sum(cf_def_parts(p)) + cf_rstat(r, 'def_global');
  hp0  := cf_lord_level(p.honor) + CASE WHEN p_home THEN p.keep_level ELSE 0 END                    -- building passive: the Keep guards its own
          + cf_rstat(r, 'hp_global') + cf_gear_stat(g, 'hp_all') + cf_talent_pct(t, 'VITALITY') + heroes;
  b := jsonb_build_object('atk', atk0 + heroes, 'def', def0 + heroes, 'hp', hp0,
    'dealt', CASE WHEN p_rally THEN 18 ELSE 0 END + cf_rstat(r, 'dealt'),
    'red', cf_rstat(r, 'red'),
    'pierce', cf_rstat(r, 'pierce') + cf_gear_stat(g, 'lethality'),
    'charge', cf_rstat(r, 'charge'), 'breach', cf_rstat(r, 'breach'),
    'trap_hp', cf_rstat(r, 'trap_hp') + (cap->>'trap_hp')::numeric, 'hp_infantry', (cap->>'hp_infantry')::numeric, 'wall_buff', p.wall_level * 3,
    'hp_mages', cf_rstat(r, 'hp_mages'), 'pierce_mages', cf_rstat(r, 'pierce_mages'), 'dealt_mages', cf_rstat(r, 'spell'));
  FOREACH k IN ARRAY cf_troop_keys() LOOP
    b := b || jsonb_build_object('atk_' || k, cf_rstat(r, 'atk_' || k) + cf_gear_stat(g, 'atk_' || k) + coalesce((cap->>('atk_' || k))::numeric, 0),
                                 'def_' || k, cf_rstat(r, 'def_' || k) + cf_gear_stat(g, 'def_' || k) + coalesce((cap->>('def_' || k))::numeric, 0));
    tot := tot || jsonb_build_object('atk_' || k, atk0 + (b->>('atk_' || k))::numeric, 'def_' || k, def0 + (b->>('def_' || k))::numeric,
                                     'hp_' || k, hp0 + coalesce((b->>('hp_' || k))::numeric, 0));
  END LOOP;
  RETURN tot || jsonb_build_object(
    'battle', b,
    'build_speed', cf_research_bonus(p.id, 'MASONRY'),                                                -- research + Masons + gear + Academy passive + title
    'research_speed', cf_rstat(r, 'research_speed') + GREATEST(p.academy_level, 1)   -- Academy: +1% per level
                      + cf_talent_pct(t, 'SCHOLARS') + cf_gear_stat(g, 'research_speed'),
    'train_speed', cf_research_bonus(p.id, 'DRILL_DOCTRINE'),                                         -- research + Drillmasters + gear + VIP
    'march_speed', cf_research_bonus(p.id, 'CARTOGRAPHY'),                                            -- research + gear + VIP
    'march_cap', cf_march_base(p.keep_level) + cf_rstat(r, 'march_cap') + cf_talent_pct(t, 'MARSHAL') + heroes,
    'rally_cap', cf_rally_base(p.alliance_hall_level) + cf_rstat(r, 'rally_cap'),
    'reinforce_cap', cf_embassy_cap(p), 'helps', cf_max_helps(p.embassy_level), 'hero_slots', cf_hero_slots(p.keep_level),
    'watch', p.watchtower_level, 'upkeep', CASE WHEN p.farm_level >= 25 THEN -2 ELSE 0 END, 'free_finish', cf_free_finish_secs(p),
    'trap_cap', cf_player_trap_cap(p), 'wall_hp', cf_wall_hp(p),
    'gather_food', cf_rstat(r, 'gather_food') + cf_talent_pct(t, 'STEWARDS') + cf_gear_stat(g, 'gather_speed'),
    'gather_timber', cf_rstat(r, 'gather_timber') + cf_talent_pct(t, 'STEWARDS') + cf_gear_stat(g, 'gather_speed'),
    'gather_stone', cf_rstat(r, 'gather_stone') + cf_talent_pct(t, 'STEWARDS') + cf_gear_stat(g, 'gather_speed'),
    'gather_gold', cf_rstat(r, 'gather_gold') + cf_talent_pct(t, 'STEWARDS') + cf_gear_stat(g, 'gather_speed'),
    'production', cf_rstat(r, 'food_yield') + cf_talent_pct(t, 'STEWARDS'),
    'trap_atk', cf_gear_stat(g, 'trap_atk'), 'lethality', cf_rstat(r, 'pierce') + cf_gear_stat(g, 'lethality'),
    'beds', cf_player_beds(p), 'lord_level', cf_lord_level(p.honor), 'heroes', heroes, 'gear_power', cf_gear_stat(g, 'power'));
END $$;

-- Power: each building counts its level's power row.
CREATE OR REPLACE FUNCTION cf_power_trigger() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
  NEW.power := cf_bld_power('KEEP', NEW.keep_level) + cf_bld_power('WALL', NEW.wall_level) + cf_bld_power('ACADEMY', NEW.academy_level)
    + cf_bld_power('STOREHOUSE', NEW.storehouse_level) + cf_bld_power('WATCHTOWER', NEW.watchtower_level)
    + cf_bld_power('BARRACKS', NEW.barracks_level) + cf_bld_power('STABLES', NEW.stables_level) + cf_bld_power('ARCHERY', NEW.archery_level)
    + cf_bld_power('SIEGE', NEW.siege_level) + cf_bld_power('MAGE_SPIRE', NEW.mage_spire_level) + cf_bld_power('HOSPITAL', NEW.hospital_level)
    + cf_bld_power('DRILL', NEW.drill_level) + cf_bld_power('ALLIANCE_HALL', NEW.alliance_hall_level) + cf_bld_power('EMBASSY', NEW.embassy_level)
    + cf_bld_power('FORGE', NEW.forge_level)
    + cf_bld_power('FARM', NEW.farm_level) + cf_bld_power('LUMBER', NEW.lumber_level) + cf_bld_power('QUARRY', NEW.quarry_level)
    + cf_bld_power('MINT', NEW.mint_level)
    + cf_tiered_power(cf_player_troops(NEW), NEW.troop_tiers)
    + cf_traps_power(NEW.traps)
    + round(cf_gear_kind(NEW.gear_stats, 'power'))
    + cf_lord_level(NEW.honor) * 1000   -- Lord level (XP itself is far too big to count 1:1)
    + cf_research_power(NEW.research);
  RETURN NEW;
END $$;

-- Lord XP for a finished building: 1 per 10 s of the new level's base timer.
CREATE OR REPLACE FUNCTION cf_lord_xp_on_complete() RETURNS trigger
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE lv int; ov int; secs numeric := 0;
BEGIN
  IF OLD.research_key IS NOT NULL AND NEW.research_key IS NULL THEN
    lv := coalesce((NEW.research->>OLD.research_key)::int, 0);
    IF lv > coalesce((OLD.research->>OLD.research_key)::int, 0) THEN
      IF EXISTS (SELECT 1 FROM research_nodes WHERE key = OLD.research_key) THEN secs := (cf_node_cost(OLD.research_key, lv)).secs;
      ELSE secs := (cf_research_cost(OLD.research_key, lv)).secs; END IF;
      NEW.honor := NEW.honor + floor(secs / 10);
    END IF;
  END IF;
  IF OLD.build_key IS NOT NULL AND NEW.build_key IS NULL THEN
    lv := (to_jsonb(NEW) ->> (lower(OLD.build_key) || '_level'))::int; ov := (to_jsonb(OLD) ->> (lower(OLD.build_key) || '_level'))::int;
    IF lv > ov THEN
      NEW.honor := NEW.honor + floor((cf_bld_row(OLD.build_key, lv)).secs / 10);   -- 1 XP per 10 s of the level's base timer
    END IF;
  END IF;
  RETURN NEW;
END $$;

-- Existing castles: the Embassy starts at the Alliance Hall's level, the Mage Spire at the Academy's
-- (both no higher than the Castle).
DO $$
BEGIN
  IF NOT EXISTS (SELECT 1 FROM pg_proc WHERE proname = 'cf_bld_migrated_56') THEN
    UPDATE players SET embassy_level = LEAST(GREATEST(alliance_hall_level, 1), GREATEST(keep_level, 1), 25),
                       mage_spire_level = LEAST(GREATEST(academy_level, 1), GREATEST(keep_level, 1), 25);
    EXECUTE 'CREATE FUNCTION cf_bld_migrated_56() RETURNS boolean LANGUAGE sql IMMUTABLE AS $f$ SELECT true $f$';
  END IF;
END $$;

-- Mages already training at the Academy finish as usual; anything else needing a refresh:
UPDATE players SET power = power;   -- recount power from the new building rows
