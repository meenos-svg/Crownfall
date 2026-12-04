-- Part 135: the Command Sanctum, Stage 3 of the Lord talent system.
--
-- A new city building on the round plaza in the middle of the castle. Opens at Castle level 6,
-- levels 1-25 like the other military buildings (same cost table), weight 0.35 for power.
-- Each level cuts Lord skill cooldowns by 0.4% (10% at level 25): cf_skill_cdr (part 134).
--
-- Run after part 134.

ALTER TABLE players ADD COLUMN IF NOT EXISTS sanctum_level int NOT NULL DEFAULT 0;
DO $$ BEGIN
  IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'players_sanctum_level_check') THEN
    ALTER TABLE players ADD CONSTRAINT players_sanctum_level_check CHECK (sanctum_level BETWEEN 0 AND 25);
  END IF;
END $$;

CREATE OR REPLACE FUNCTION cf_bld_family(p_key text) RETURNS text LANGUAGE sql IMMUTABLE AS $$
  SELECT CASE cf_bld_base(p_key)
    WHEN 'KEEP' THEN 'CASTLE' WHEN 'WALL' THEN 'WALL' WHEN 'ACADEMY' THEN 'ACADEMY' WHEN 'STOREHOUSE' THEN 'STOREHOUSE'
    WHEN 'WATCHTOWER' THEN 'WATCHTOWER' WHEN 'BARRACKS' THEN 'MILITARY' WHEN 'STABLES' THEN 'MILITARY' WHEN 'ARCHERY' THEN 'MILITARY'
    WHEN 'SIEGE' THEN 'MILITARY' WHEN 'MAGE_SPIRE' THEN 'MILITARY' WHEN 'HOSPITAL' THEN 'MILITARY' WHEN 'DRILL' THEN 'MILITARY'
    WHEN 'ALLIANCE_HALL' THEN 'MILITARY' WHEN 'EMBASSY' THEN 'MILITARY' WHEN 'FORGE' THEN 'MILITARY' WHEN 'SANCTUM' THEN 'MILITARY'
    WHEN 'FARM' THEN 'PLOT' WHEN 'LUMBER' THEN 'PLOT' WHEN 'QUARRY' THEN 'PLOT' WHEN 'MINT' THEN 'PLOT' END
$$;

CREATE OR REPLACE FUNCTION cf_bld_name(p_key text) RETURNS text LANGUAGE sql IMMUTABLE AS $$
  SELECT CASE cf_bld_base(p_key)
    WHEN 'KEEP' THEN 'Castle' WHEN 'WALL' THEN 'City Wall' WHEN 'BARRACKS' THEN 'Barracks' WHEN 'STABLES' THEN 'Stables'
    WHEN 'ARCHERY' THEN 'Archery Range' WHEN 'SIEGE' THEN 'Siege Workshop' WHEN 'MAGE_SPIRE' THEN 'Mage Spire'
    WHEN 'ALLIANCE_HALL' THEN 'Hall of War' WHEN 'EMBASSY' THEN 'Embassy' WHEN 'HOSPITAL' THEN 'Field Hospital'
    WHEN 'DRILL' THEN 'Drill Grounds' WHEN 'ACADEMY' THEN 'Academy' WHEN 'WATCHTOWER' THEN 'Watchtower'
    WHEN 'STOREHOUSE' THEN 'Storehouse' WHEN 'FORGE' THEN 'Blacksmith Forge' WHEN 'SANCTUM' THEN 'Command Sanctum'
    WHEN 'FARM' THEN 'Farm' WHEN 'LUMBER' THEN 'Sawmill' WHEN 'QUARRY' THEN 'Quarry' WHEN 'MINT' THEN 'Gold Mine'
    ELSE initcap(lower(p_key)) END
  || CASE WHEN cf_plot_no(p_key) > 1 THEN ' ' || cf_plot_no(p_key) ELSE '' END
$$;

CREATE OR REPLACE FUNCTION cf_bld_unlock_castle(p_key text) RETURNS integer LANGUAGE sql IMMUTABLE AS $$
  SELECT GREATEST(CASE cf_bld_base(p_key) WHEN 'QUARRY' THEN 5 WHEN 'SANCTUM' THEN 6 WHEN 'MINT' THEN 12 ELSE 1 END,
                  CASE cf_plot_no(p_key) WHEN 2 THEN 10 WHEN 3 THEN 15 WHEN 4 THEN 20 ELSE 1 END)
$$;

CREATE OR REPLACE FUNCTION cf_bld_weight(p_key text) RETURNS numeric LANGUAGE sql IMMUTABLE AS $$
  SELECT CASE cf_bld_base(p_key)
    WHEN 'KEEP' THEN 1.00 WHEN 'WALL' THEN 0.65 WHEN 'ACADEMY' THEN 0.65 WHEN 'ALLIANCE_HALL' THEN 0.45 WHEN 'EMBASSY' THEN 0.45
    WHEN 'BARRACKS' THEN 0.42 WHEN 'STABLES' THEN 0.42 WHEN 'ARCHERY' THEN 0.42 WHEN 'SIEGE' THEN 0.42 WHEN 'MAGE_SPIRE' THEN 0.42
    WHEN 'WATCHTOWER' THEN 0.35 WHEN 'STOREHOUSE' THEN 0.35 WHEN 'FORGE' THEN 0.35 WHEN 'SANCTUM' THEN 0.35
    WHEN 'HOSPITAL' THEN 0.22 WHEN 'DRILL' THEN 0.22
    WHEN 'FARM' THEN 0.14 WHEN 'LUMBER' THEN 0.14 WHEN 'QUARRY' THEN 0.14 WHEN 'MINT' THEN 0.14 ELSE 0 END
$$;

-- Power: the Sanctum counts like the other buildings (each edit must find its spot).
DO $$
DECLARE d text; d2 text;
BEGIN
  d := pg_get_functiondef('cf_power_trigger()'::regprocedure);
  IF position('SANCTUM' IN d) = 0 THEN
    d2 := regexp_replace(d, '(cf_bld_power\(''MINT'',\s*NEW\.mint_level\))', '\1 + cf_bld_power(''SANCTUM'', NEW.sanctum_level)');
    IF d2 = d THEN RAISE EXCEPTION 'part 135: Gold Mine line not found in cf_power_trigger'; END IF;
    EXECUTE d2;
  END IF;
  d := pg_get_functiondef('cf_bld_power_total(players)'::regprocedure);
  IF position('SANCTUM' IN d) = 0 THEN
    d2 := regexp_replace(d, '(cf_bld_power\(''MINT'',\s*p\.mint_level\))', '\1 + cf_bld_power(''SANCTUM'', p.sanctum_level)');
    IF d2 = d THEN RAISE EXCEPTION 'part 135: Gold Mine line not found in cf_bld_power_total'; END IF;
    EXECUTE d2;
  END IF;
END $$;

-- Lord skill cooldowns: -0.4% per Sanctum level (10% at 25).
CREATE OR REPLACE FUNCTION cf_skill_cdr(p players) RETURNS numeric LANGUAGE sql STABLE AS $$
  SELECT LEAST(GREATEST(coalesce(p.sanctum_level, 0), 0), 25) * 0.4
$$;
REVOKE EXECUTE ON FUNCTION cf_skill_cdr(players) FROM PUBLIC, anon;
