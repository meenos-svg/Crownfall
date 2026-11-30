-- ===== 43a: the Academy as research trees: new researches and prerequisites =====

-- Every research (5 new ones join the 10 from part 22).
CREATE OR REPLACE FUNCTION cf_research_def(p_key text, OUT tier int, OUT req_academy int, OUT per_level numeric, OUT max_level int)
LANGUAGE plpgsql IMMUTABLE AS $$
BEGIN
  max_level := 10;
  CASE p_key
    WHEN 'FOOD_YIELD'      THEN tier := 1; per_level := 5;
    WHEN 'TIMBER_YIELD'    THEN tier := 1; per_level := 5;
    WHEN 'STONE_YIELD'     THEN tier := 1; per_level := 5;
    WHEN 'GOLD_YIELD'      THEN tier := 1; per_level := 5;
    WHEN 'MASONRY'         THEN tier := 1; per_level := 3;
    WHEN 'DRILL_DOCTRINE'  THEN tier := 2; per_level := 3;
    WHEN 'CARTOGRAPHY'     THEN tier := 2; per_level := 4;
    WHEN 'WEAPON_FORGING'  THEN tier := 2; per_level := 3;
    WHEN 'SIEGECRAFT'      THEN tier := 3; per_level := 5;
    WHEN 'DRAGONLORE'      THEN tier := 3; per_level := 6;
    WHEN 'HERBOLOGY'       THEN tier := 1; per_level := 3;    -- cheaper healing
    WHEN 'FIELD_MEDICINE'  THEN tier := 2; per_level := 5;    -- more hospital beds
    WHEN 'FORTIFICATION'   THEN tier := 1; per_level := 10;   -- stronger castle wall
    WHEN 'TRAPCRAFT'       THEN tier := 2; per_level := 5;    -- stronger traps
    WHEN 'IRON_DISCIPLINE' THEN tier := 2; per_level := 3;    -- defending troops hold harder
    ELSE RAISE EXCEPTION 'Unknown research %', p_key;
  END CASE;
  req_academy := CASE tier WHEN 1 THEN 1 WHEN 2 THEN 5 ELSE 10 END;
END $$;

-- The research above each one in its tree (NULL for a tree's first research).
CREATE OR REPLACE FUNCTION cf_research_parent(p_key text) RETURNS text
LANGUAGE sql IMMUTABLE AS $$
  SELECT CASE p_key
    WHEN 'TIMBER_YIELD' THEN 'FOOD_YIELD' WHEN 'STONE_YIELD' THEN 'FOOD_YIELD' WHEN 'GOLD_YIELD' THEN 'STONE_YIELD'
    WHEN 'DRILL_DOCTRINE' THEN 'MASONRY' WHEN 'HERBOLOGY' THEN 'MASONRY'
    WHEN 'CARTOGRAPHY' THEN 'DRILL_DOCTRINE' WHEN 'FIELD_MEDICINE' THEN 'HERBOLOGY'
    WHEN 'SIEGECRAFT' THEN 'WEAPON_FORGING' WHEN 'DRAGONLORE' THEN 'SIEGECRAFT'
    WHEN 'TRAPCRAFT' THEN 'FORTIFICATION' WHEN 'IRON_DISCIPLINE' THEN 'FORTIFICATION'
    ELSE NULL END
$$;

-- Starting research: a new branch opens once the research above it reaches level 3.
CREATE OR REPLACE FUNCTION start_research(p_key text) RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE p players := cf_me_for_update(); d record; c record; cur int; par text := cf_research_parent(p_key);
BEGIN
  d := cf_research_def(p_key);
  IF p.research_key IS NOT NULL THEN RAISE EXCEPTION 'Your scholars are already researching.'; END IF;
  IF p.academy_level < d.req_academy THEN
    RAISE EXCEPTION 'Needs the Research Academy at level %.', d.req_academy;
  END IF;
  cur := coalesce((p.research->>p_key)::int, 0);
  IF cur = 0 AND par IS NOT NULL AND coalesce((p.research->>par)::int, 0) < 3 THEN
    RAISE EXCEPTION 'Research the one above it to level 3 first.';
  END IF;
  IF cur >= d.max_level THEN RAISE EXCEPTION 'Already fully researched.'; END IF;
  IF cur >= p.academy_level THEN RAISE EXCEPTION 'Upgrade the Research Academy to research further.'; END IF;
  c := cf_research_cost(p_key, cur + 1);
  IF p.food < c.food OR p.timber < c.timber OR p.stone < c.stone OR p.gold < c.gold THEN
    RAISE EXCEPTION 'Insufficient resources for this research.';
  END IF;
  UPDATE players SET food = food - c.food, timber = timber - c.timber, stone = stone - c.stone, gold = gold - c.gold,
         research_key = p_key, research_ends_at = now() + make_interval(secs => c.secs)
   WHERE id = p.id RETURNING * INTO p;
  RETURN p;
END $$;

-- ===== 43b: the new researches take effect =====

-- Castle defence: Fortification strengthens the wall, Trapcraft the traps, Iron Discipline the troops.
CREATE OR REPLACE FUNCTION cf_wall_defense(d players, army jsonb) RETURNS numeric
LANGUAGE plpgsql STABLE AS $$
DECLARE n numeric := GREATEST(cf_unit_count(army), 1);
BEGIN
  RETURN d.wall_level * 120 * (1 + coalesce((d.research->>'FORTIFICATION')::int, 0) * 0.10)
    + (1 + coalesce((d.research->>'TRAPCRAFT')::int, 0) * 0.05) * (cf_trap_count(d.traps, 'SPIKES')    * 14 * (1 + 0.5 * cf_tq(army, 'cavalry') / n)
    + cf_trap_count(d.traps, 'OIL')       * 20 * (1 + 0.5 * (cf_tq(army, 'infantry') + cf_tq(army, 'pikemen')) / n)
    + cf_trap_count(d.traps, 'CROSSBOWS') * 30 * (1 + 0.5 * (cf_tq(army, 'archers') + cf_tq(army, 'siege') + cf_tq(army, 'mages')) / n))
    + cf_tiered_power(cf_player_troops(d), d.troop_tiers)
      * (cf_gear_total(d.gear, 'def') + cf_talent_pct(d.talents, 'SHIELDWALL') + cf_title_pct(d.id, 'def') + coalesce((d.research->>'IRON_DISCIPLINE')::int, 0) * 3) / 100;
END $$;

-- Hospital: Field Medicine adds beds (with the Surgeons talent and VIP).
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
  free := GREATEST(floor(cf_hospital_beds(pl.hospital_level) * (1 + (cf_talent_pct(pl.talents, 'SURGEONS') + cf_vip_pct(pl.id, 'beds') + cf_research_bonus(pl.id, 'FIELD_MEDICINE')) / 100.0))::bigint
                   - cf_unit_count(pl.wounded), 0);
  IF free = 0 THEN RETURN 0; END IF;
  scale := LEAST(1, free::numeric / total);
  want := cf_scale_troops(want, scale);
  added := cf_unit_count(want);
  UPDATE players SET wounded = cf_add_troops(wounded, want) WHERE id = p_player;
  RETURN added;
END $$;
REVOKE ALL ON FUNCTION cf_hospitalize(uuid, jsonb, jsonb, numeric) FROM PUBLIC, anon, authenticated;

-- Healing: Herbology lowers the cost (with VIP), never below a quarter.
CREATE OR REPLACE FUNCTION heal_wounded() RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE p players := cf_me_for_update(); n bigint; cf bigint; cg bigint;
BEGIN
  n := cf_unit_count(p.wounded);
  IF n = 0 THEN RAISE EXCEPTION 'No wounded troops in the hospital.'; END IF;
  cf := ceil(n * 6 * GREATEST(100 - cf_vip_pct(p.id, 'heal') - cf_research_bonus(p.id, 'HERBOLOGY'), 25) / 100.0);
  cg := ceil(n * 3 * GREATEST(100 - cf_vip_pct(p.id, 'heal') - cf_research_bonus(p.id, 'HERBOLOGY'), 25) / 100.0);
  IF p.food < cf OR p.gold < cg THEN RAISE EXCEPTION 'Healing needs % Food and % Gold.', cf, cg; END IF;
  UPDATE players SET
    food = food - cf, gold = gold - cg,
    infantry = infantry + cf_tq(p.wounded, 'infantry'), cavalry = cavalry + cf_tq(p.wounded, 'cavalry'),
    archers  = archers  + cf_tq(p.wounded, 'archers'),  siege   = siege   + cf_tq(p.wounded, 'siege'),
    pikemen  = pikemen  + cf_tq(p.wounded, 'pikemen'),  mages   = mages   + cf_tq(p.wounded, 'mages'),
    wounded = '{}'::jsonb
  WHERE id = p.id RETURNING * INTO p;
  RETURN p;
END $$;

-- Battle report details (part 41) count the new defence research too.
CREATE OR REPLACE FUNCTION cf_def_parts(p players) RETURNS jsonb
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT jsonb_build_object(
    'gear',     cf_gear_total(p.gear, 'def'),
    'talents',  cf_talent_pct(p.talents, 'SHIELDWALL'),
    'research', coalesce((p.research->>'IRON_DISCIPLINE')::int, 0) * 3,
    'title',    cf_title_pct(p.id, 'def') - cf_vip_pct(p.id, 'def'),
    'vip',      cf_vip_pct(p.id, 'def'),
    'alliance', cf_tech_level(p.alliance_id, 'DEFENSE') * 6,
    'wall_level', p.wall_level,
    'wall_power', round(p.wall_level * 120 * (1 + coalesce((p.research->>'FORTIFICATION')::int, 0) * 0.10)),
    'keep_power', p.keep_level * 60,
    'traps', p.traps)
$$;
