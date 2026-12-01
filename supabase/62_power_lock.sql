-- Part 62: the power spec lock (troops, traps, buildings). Run after part 61.

-- Troops: one integer per class and tier. Pikemen count as infantry.
CREATE OR REPLACE FUNCTION cf_spec_troop_power(k text, tier int) RETURNS int
LANGUAGE sql IMMUTABLE AS $$
  SELECT (CASE k
    WHEN 'infantry' THEN ARRAY[17, 36, 74, 163] WHEN 'pikemen' THEN ARRAY[17, 36, 74, 163]
    WHEN 'cavalry'  THEN ARRAY[15, 30, 65, 143]
    WHEN 'archers'  THEN ARRAY[13, 26, 56, 122]
    WHEN 'mages'    THEN ARRAY[13, 26, 56, 123]
    WHEN 'siege'    THEN ARRAY[18, 35, 72, 159]
    ELSE ARRAY[0, 0, 0, 0] END)[LEAST(GREATEST(coalesce(tier, 1), 1), 4)]
$$;

CREATE OR REPLACE FUNCTION cf_unit_power(k text) RETURNS int
LANGUAGE sql IMMUTABLE AS $$ SELECT cf_spec_troop_power(k, 1) $$;

CREATE OR REPLACE FUNCTION cf_tiered_power(t jsonb, tiers jsonb) RETURNS bigint
LANGUAGE sql IMMUTABLE AS $$
  SELECT coalesce(sum(cf_tq(t, k) * cf_spec_troop_power(k, cf_troop_tier(coalesce(tiers, '{}'::jsonb), k))), 0)::bigint
    FROM unnest(cf_troop_keys()) k
$$;

-- Traps: 2 / 4 / 8 / 16 per active trap by tier (broken traps in the repair pool count 0).
CREATE OR REPLACE FUNCTION cf_spec_trap_power(k text) RETURNS int
LANGUAGE sql IMMUTABLE AS $$
  SELECT CASE k WHEN 'SPIKE_STAKES' THEN 2 WHEN 'PITCH_POTS' THEN 2 WHEN 'CALTROP_FIELDS' THEN 4 WHEN 'BOILING_OIL_VATS' THEN 4
                WHEN 'IRON_BEAR_TRAPS' THEN 8 WHEN 'RUNED_WARD_STONES' THEN 8 WHEN 'HELLFIRE_BRAZIER' THEN 16 WHEN 'ARCANE_SNARE_OBELISK' THEN 16
                ELSE 0 END
$$;
CREATE OR REPLACE FUNCTION cf_traps_power(t jsonb) RETURNS bigint
LANGUAGE sql IMMUTABLE AS $$ SELECT coalesce(sum(cf_trap_count(t, k) * cf_spec_trap_power(k)), 0)::bigint FROM unnest(cf_trap_keys()) k $$;

-- Buildings: the Castle curve times a category weight.
CREATE OR REPLACE FUNCTION cf_bld_weight(p_key text) RETURNS numeric
LANGUAGE sql IMMUTABLE AS $$
  SELECT CASE upper(p_key)
    WHEN 'KEEP' THEN 1.00
    WHEN 'WALL' THEN 0.65 WHEN 'ACADEMY' THEN 0.65
    WHEN 'ALLIANCE_HALL' THEN 0.45 WHEN 'EMBASSY' THEN 0.45
    WHEN 'BARRACKS' THEN 0.42 WHEN 'STABLES' THEN 0.42 WHEN 'ARCHERY' THEN 0.42 WHEN 'SIEGE' THEN 0.42 WHEN 'MAGE_SPIRE' THEN 0.42
    WHEN 'WATCHTOWER' THEN 0.35 WHEN 'STOREHOUSE' THEN 0.35 WHEN 'FORGE' THEN 0.35
    WHEN 'HOSPITAL' THEN 0.22 WHEN 'DRILL' THEN 0.22
    WHEN 'FARM' THEN 0.14 WHEN 'LUMBER' THEN 0.14 WHEN 'QUARRY' THEN 0.14 WHEN 'MINT' THEN 0.14
    ELSE 0 END
$$;
CREATE OR REPLACE FUNCTION cf_bld_power(p_key text, p_level int) RETURNS bigint
LANGUAGE sql IMMUTABLE AS $$
  SELECT CASE WHEN coalesce(p_level, 0) < 1 THEN 0 ELSE round(
    (ARRAY[200, 320, 500, 800, 1300, 2000, 3100, 4800, 7400, 11000, 16000, 23000, 32000, 44000, 60000,
           80000, 102000, 125000, 148000, 170000, 185000, 198000, 208000, 217000, 225000])[LEAST(p_level, 25)]
    * cf_bld_weight(p_key))::bigint END
$$;

-- Recount everyone's power with the new numbers (the power trigger runs on update).
UPDATE players SET power = power;
