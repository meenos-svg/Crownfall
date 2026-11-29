-- ===== 28a: lord level and talents (from Iron Crown) =====
-- Your lord's level comes from honor (each level needs 25% more than the last; level 2 at 100 honor, max 40).
-- Every level gives 2 talent points. Eight talents, 10 ranks each:
--   War:     WARLORD +2% attack, SIEGE_MASTER +3% vs strongholds/landmarks/camps,
--            SHIELDWALL +2% castle defence, SURGEONS +5% hospital beds
--   Economy: MASONS +3% build speed, DRILLMASTERS +3% training speed,
--            LOGISTICS +3% march speed, STEWARDS +2% all production
-- Economy talents (and Warlord / Siege Master) add onto the matching research bonuses.

ALTER TABLE players ADD COLUMN IF NOT EXISTS talents jsonb NOT NULL DEFAULT '{}'::jsonb;

-- Honor needed to reach a level: 400 x (1.25^(level-1) - 1), rounded.
CREATE OR REPLACE FUNCTION cf_lord_level_honor(p_level int) RETURNS bigint
LANGUAGE sql IMMUTABLE AS $$ SELECT round(400 * (power(1.25::numeric, p_level - 1) - 1))::bigint $$;

CREATE OR REPLACE FUNCTION cf_lord_level(p_honor bigint) RETURNS int
LANGUAGE sql IMMUTABLE AS $$
  SELECT max(l) FROM generate_series(1, 40) l WHERE coalesce(p_honor, 0) >= cf_lord_level_honor(l)
$$;

CREATE OR REPLACE FUNCTION cf_talent_per_rank(p_key text) RETURNS int
LANGUAGE sql IMMUTABLE AS $$
  SELECT CASE p_key WHEN 'WARLORD' THEN 2 WHEN 'SIEGE_MASTER' THEN 3 WHEN 'SHIELDWALL' THEN 2 WHEN 'SURGEONS' THEN 5
                    WHEN 'MASONS' THEN 3 WHEN 'DRILLMASTERS' THEN 3 WHEN 'LOGISTICS' THEN 3 WHEN 'STEWARDS' THEN 2 END
$$;

CREATE OR REPLACE FUNCTION cf_talent_pct(t jsonb, p_key text) RETURNS int
LANGUAGE sql IMMUTABLE AS $$
  SELECT LEAST(GREATEST(coalesce((t ->> p_key)::int, 0), 0), 10) * coalesce(cf_talent_per_rank(p_key), 0)
$$;

CREATE OR REPLACE FUNCTION cf_talents_spent(t jsonb) RETURNS int
LANGUAGE sql IMMUTABLE AS $$
  SELECT coalesce(sum(LEAST(GREATEST(value::int, 0), 10)), 0)::int FROM jsonb_each_text(coalesce(t, '{}'::jsonb))
$$;

CREATE OR REPLACE FUNCTION learn_talent(p_key text) RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE p players := cf_me_for_update(); cur int;
BEGIN
  IF cf_talent_per_rank(p_key) IS NULL THEN RAISE EXCEPTION 'Unknown talent %', p_key; END IF;
  cur := coalesce((p.talents ->> p_key)::int, 0);
  IF cur >= 10 THEN RAISE EXCEPTION 'That talent is at its highest rank.'; END IF;
  IF cf_talents_spent(p.talents) >= cf_lord_level(p.honor) * 2 THEN
    RAISE EXCEPTION 'No talent points left. Earn honor to raise your lord''s level.';
  END IF;
  UPDATE players SET talents = talents || jsonb_build_object(p_key, cur + 1) WHERE id = p.id RETURNING * INTO p;
  RETURN p;
END $$;

-- Take back every talent point to spend again. Costs 1,000 Gold.
CREATE OR REPLACE FUNCTION reset_talents() RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE p players := cf_me_for_update();
BEGIN
  IF cf_talents_spent(p.talents) = 0 THEN RAISE EXCEPTION 'No talents to reset.'; END IF;
  IF p.gold < 1000 THEN RAISE EXCEPTION 'Resetting talents costs 1,000 Gold.'; END IF;
  UPDATE players SET gold = gold - 1000, talents = '{}'::jsonb WHERE id = p.id RETURNING * INTO p;
  RETURN p;
END $$;

REVOKE ALL ON FUNCTION learn_talent(text), reset_talents() FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION learn_talent(text), reset_talents() TO authenticated;

-- ===== 28b: talents take effect =====

-- Research bonuses now include the matching talents, so build, training and march times,
-- harvests, attack and siege all pick them up automatically.
CREATE OR REPLACE FUNCTION cf_research_bonus(p_player uuid, p_key text) RETURNS numeric
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT coalesce((research->>p_key)::int, 0) * (cf_research_def(p_key)).per_level
       + CASE p_key
           WHEN 'MASONRY'        THEN cf_talent_pct(talents, 'MASONS')
           WHEN 'DRILL_DOCTRINE' THEN cf_talent_pct(talents, 'DRILLMASTERS')
           WHEN 'CARTOGRAPHY'    THEN cf_talent_pct(talents, 'LOGISTICS')
           WHEN 'WEAPON_FORGING' THEN cf_talent_pct(talents, 'WARLORD')
           WHEN 'SIEGECRAFT'     THEN cf_talent_pct(talents, 'SIEGE_MASTER')
           WHEN 'FOOD_YIELD'     THEN cf_talent_pct(talents, 'STEWARDS')
           WHEN 'TIMBER_YIELD'   THEN cf_talent_pct(talents, 'STEWARDS')
           WHEN 'STONE_YIELD'    THEN cf_talent_pct(talents, 'STEWARDS')
           WHEN 'GOLD_YIELD'     THEN cf_talent_pct(talents, 'STEWARDS')
           ELSE 0 END
    FROM players WHERE id = p_player
$$;

-- Castle defence on top of the troops: wall, traps, defence gear and the Shieldwall talent.
CREATE OR REPLACE FUNCTION cf_wall_defense(d players, army jsonb) RETURNS numeric
LANGUAGE plpgsql STABLE AS $$
DECLARE n numeric := GREATEST(cf_unit_count(army), 1);
BEGIN
  RETURN d.wall_level * 120
    + cf_trap_count(d.traps, 'SPIKES')    * 14 * (1 + 0.5 * cf_tq(army, 'cavalry') / n)
    + cf_trap_count(d.traps, 'OIL')       * 20 * (1 + 0.5 * (cf_tq(army, 'infantry') + cf_tq(army, 'pikemen')) / n)
    + cf_trap_count(d.traps, 'CROSSBOWS') * 30 * (1 + 0.5 * (cf_tq(army, 'archers') + cf_tq(army, 'siege') + cf_tq(army, 'mages')) / n)
    + cf_tiered_power(cf_player_troops(d), d.troop_tiers) * (cf_gear_total(d.gear, 'def') + cf_talent_pct(d.talents, 'SHIELDWALL')) / 100;
END $$;

-- Hospital beds now include the Surgeons talent.
CREATE OR REPLACE FUNCTION cf_hospitalize(p_player uuid, p_before jsonb, p_after jsonb, p_frac numeric) RETURNS bigint
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE
  pl players; k text; want jsonb := '{}'::jsonb; total bigint := 0; free bigint; scale numeric; added bigint := 0; n bigint;
BEGIN
  SELECT * INTO pl FROM players WHERE id = p_player;
  IF NOT FOUND THEN RETURN 0; END IF;
  FOREACH k IN ARRAY cf_troop_keys() LOOP
    n := floor(GREATEST(cf_tq(p_before, k) - cf_tq(p_after, k), 0) * p_frac);
    IF n > 0 THEN want := want || jsonb_build_object(k, n); total := total + n; END IF;
  END LOOP;
  IF total = 0 THEN RETURN 0; END IF;
  free := GREATEST(floor(cf_hospital_beds(pl.hospital_level) * (1 + cf_talent_pct(pl.talents, 'SURGEONS') / 100.0))::bigint
                   - cf_unit_count(pl.wounded), 0);
  IF free = 0 THEN RETURN 0; END IF;
  scale := LEAST(1, free::numeric / total);
  want := cf_scale_troops(want, scale);
  added := cf_unit_count(want);
  UPDATE players SET wounded = cf_add_troops(wounded, want) WHERE id = p_player;
  RETURN added;
END $$;
REVOKE ALL ON FUNCTION cf_hospitalize(uuid, jsonb, jsonb, numeric) FROM PUBLIC, anon, authenticated;
