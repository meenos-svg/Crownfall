-- Part 64: army food upkeep, bag resource crates and auto-unpack. Run after part 63.

-- ===== 64a: food upkeep =====
-- Food per troop per hour by tier: T1 0.20, T2 0.50, T3 1.20, T4 2.80. Traps and wounded eat nothing.
-- Counted: troops at home, on the march and in garrisons. Reduction up to 50% (Lv 25 Farm -2% for now).
-- Loose Food stops at 0: nobody starves or deserts. Bag crates are never eaten.
CREATE OR REPLACE FUNCTION cf_upkeep_rate(p_tier int) RETURNS numeric
LANGUAGE sql IMMUTABLE AS $$ SELECT (ARRAY[0.20, 0.50, 1.20, 2.80])[LEAST(GREATEST(coalesce(p_tier, 1), 1), 4)] $$;

CREATE OR REPLACE FUNCTION cf_upkeep_cut(p players) RETURNS numeric
LANGUAGE sql STABLE AS $$ SELECT LEAST(50, CASE WHEN p.farm_level >= 25 THEN 2 ELSE 0 END)::numeric $$;

CREATE OR REPLACE FUNCTION cf_upkeep_hour(p players) RETURNS numeric
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  WITH army AS (
    SELECT cf_player_troops(p) AS t
    UNION ALL SELECT troops_json FROM marches WHERE player_id = p.id AND status IN ('MARCHING', 'ARRIVED', 'RETURNING')
    UNION ALL SELECT troops_json FROM landmark_garrisons WHERE player_id = p.id
    UNION ALL SELECT troops_json FROM castle_reinforcements WHERE player_id = p.id
  )
  SELECT round(coalesce(sum(cf_tq(a.t, k) * cf_upkeep_rate(cf_troop_tier(coalesce(p.troop_tiers, '{}'::jsonb), k))), 0)
               * (1 - cf_upkeep_cut(p) / 100), 1)
    FROM army a, unnest(cf_troop_keys()) k
$$;
REVOKE ALL ON FUNCTION cf_upkeep_hour(players) FROM PUBLIC, anon, authenticated;

CREATE OR REPLACE FUNCTION my_upkeep() RETURNS jsonb
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT jsonb_build_object('per_hour', cf_upkeep_hour(p), 'cut', cf_upkeep_cut(p)) FROM players p WHERE p.id = auth.uid()
$$;
REVOKE ALL ON FUNCTION my_upkeep() FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION my_upkeep() TO authenticated;

-- ===== 64b: bag crates =====
ALTER TABLE players ADD COLUMN IF NOT EXISTS bag jsonb NOT NULL DEFAULT '{}'::jsonb;   -- {"food:10000": 3, ...}

CREATE OR REPLACE FUNCTION cf_crate_sizes(p_res text) RETURNS bigint[]
LANGUAGE sql IMMUTABLE AS $$
  SELECT CASE lower(p_res)
    WHEN 'food' THEN ARRAY[1000, 10000, 50000, 150000, 500000, 2000000]
    WHEN 'timber' THEN ARRAY[1000, 10000, 50000, 150000, 500000, 2000000]
    WHEN 'stone' THEN ARRAY[500, 5000, 25000, 75000, 250000, 1000000]
    WHEN 'gold' THEN ARRAY[200, 2000, 10000, 30000, 100000, 500000] END::bigint[]
$$;

CREATE OR REPLACE FUNCTION cf_give_crates(p_id uuid, p_res text, p_size bigint, p_n int) RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE k text := lower(p_res) || ':' || p_size;
BEGIN
  IF NOT p_size = ANY (cf_crate_sizes(p_res)) THEN RAISE EXCEPTION 'No % crate of %', p_res, p_size; END IF;
  UPDATE players SET bag = bag || jsonb_build_object(k, coalesce((bag->>k)::int, 0) + p_n) WHERE id = p_id;
END $$;
REVOKE ALL ON FUNCTION cf_give_crates(uuid, text, bigint, int) FROM PUBLIC, anon, authenticated;

-- Open crates (all of them when p_count is null).
CREATE OR REPLACE FUNCTION open_crates(p_res text, p_size bigint, p_count int DEFAULT NULL) RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE me players := cf_me_for_update(); r text := lower(coalesce(p_res, '')); k text := r || ':' || p_size; have int; n int; amt bigint;
BEGIN
  IF r NOT IN ('food', 'timber', 'stone', 'gold') THEN RAISE EXCEPTION 'Unknown resource %', p_res; END IF;
  have := coalesce((me.bag->>k)::int, 0);
  n := LEAST(coalesce(p_count, have), have);
  IF n < 1 THEN RAISE EXCEPTION 'You have no such crate.'; END IF;
  amt := n * p_size;
  EXECUTE format('UPDATE players SET %1$I = LEAST(%1$I + $1, 999999999), bag = CASE WHEN $2 = 0 THEN bag - $3 ELSE bag || jsonb_build_object($3, $2) END WHERE id = $4',
                 r) USING amt, have - n, k, me.id;
  SELECT * INTO me FROM players WHERE id = me.id;
  RETURN me;
END $$;

-- Auto-unpack: open just enough crates to cover what's missing for a cost (largest that fits first, then the
-- smallest that covers the rest).
CREATE OR REPLACE FUNCTION unpack_for(p_food bigint, p_timber bigint, p_stone bigint, p_gold bigint) RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE me players := cf_me_for_update(); r text; need bigint; short bigint; sz bigint; sizes bigint[]; i int; have int; k text; opened int := 0;
BEGIN
  FOREACH r IN ARRAY ARRAY['food', 'timber', 'stone', 'gold'] LOOP
    need := CASE r WHEN 'food' THEN p_food WHEN 'timber' THEN p_timber WHEN 'stone' THEN p_stone ELSE p_gold END;
    short := coalesce(need, 0) - (to_jsonb(me) ->> r)::bigint;
    CONTINUE WHEN short <= 0;
    sizes := cf_crate_sizes(r);
    FOR i IN REVERSE 6..1 LOOP   -- largest crates that fit in the gap
      sz := sizes[i]; k := r || ':' || sz; have := coalesce((me.bag->>k)::int, 0);
      WHILE have > 0 AND sz <= short LOOP
        PERFORM open_crates(r, sz, 1); have := have - 1; short := short - sz; opened := opened + 1;
        SELECT * INTO me FROM players WHERE id = me.id;
      END LOOP;
    END LOOP;
    IF short > 0 THEN   -- then the smallest crate that covers the rest
      FOR i IN 1..6 LOOP
        sz := sizes[i]; k := r || ':' || sz;
        IF sz >= short AND coalesce((me.bag->>k)::int, 0) > 0 THEN
          PERFORM open_crates(r, sz, 1); short := 0; opened := opened + 1;
          SELECT * INTO me FROM players WHERE id = me.id;
          EXIT;
        END IF;
      END LOOP;
    END IF;
    IF short > 0 THEN RAISE EXCEPTION 'Your bag is % % short.', to_char(short, 'FM999,999,999'), CASE r WHEN 'timber' THEN 'Wood' ELSE initcap(r) END; END IF;
  END LOOP;
  RETURN me;
END $$;
REVOKE ALL ON FUNCTION open_crates(text, bigint, int), unpack_for(bigint, bigint, bigint, bigint) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION open_crates(text, bigint, int), unpack_for(bigint, bigint, bigint, bigint) TO authenticated;

-- A starter bag for everyone (once): 5 x 10K Food and Wood, 5 x 5K Stone, 5 x 2K Gold.
DO $$
BEGIN
  IF NOT EXISTS (SELECT 1 FROM pg_proc WHERE proname = 'cf_bag_seeded_64') THEN
    UPDATE players SET bag = bag || '{"food:10000": 5, "timber:10000": 5, "stone:5000": 5, "gold:2000": 5}'::jsonb WHERE NOT is_bot;
    EXECUTE 'CREATE FUNCTION cf_bag_seeded_64() RETURNS boolean LANGUAGE sql IMMUTABLE AS $f$ SELECT true $f$';
  END IF;
END $$;

-- ===== 64c: upkeep in the production tick; Silver Tavern crates go to the bag =====
CREATE OR REPLACE FUNCTION cf_accrue_player(p_id uuid) RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE
  p players; y numeric := 1;
  f bigint := 0; t bigint := 0; s bigint := 0; g bigint := 0; eat bigint := 0;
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
  -- army upkeep over the same stretch (at most 10 hours, like production); loose Food stops at 0 (part 64)
  eat := round(cf_upkeep_hour(p) * LEAST(GREATEST(extract(epoch FROM now() - p.harvest_food_at), 0), 36000) / 3600.0)::bigint;
  UPDATE players SET
    food   = GREATEST(LEAST(food + GREATEST(f, 0), 999999999) - eat, 0),
    timber = LEAST(timber + GREATEST(t, 0), 999999999),
    stone  = LEAST(stone  + GREATEST(s, 0), 999999999),
    gold   = LEAST(gold   + GREATEST(g, 0), 999999999),
    harvest_food_at = now(), harvest_timber_at = now(), harvest_stone_at = now(), harvest_gold_at = now(),
    last_harvest_at = now()
  WHERE id = p.id;
END $$;

CREATE OR REPLACE FUNCTION cf_tavern_pull(p_id uuid, p_banner text, p_pity boolean) RETURNS jsonb
LANGUAGE plpgsql VOLATILE SECURITY DEFINER SET search_path = public AS $$
DECLARE r numeric := random(); h text; n int; out jsonb; b int := floor(random() * 4)::int;
BEGIN
  IF p_banner = 'SILVER' THEN
    IF r < 0.65 THEN   -- a resource or speed-up crate
      CASE b
        WHEN 0 THEN PERFORM cf_give_crates(p_id, 'food', 10000, 1); out := '{"kind": "crate", "food": 10000}';
        WHEN 1 THEN PERFORM cf_give_crates(p_id, 'timber', 10000, 1); out := '{"kind": "crate", "timber": 10000}';
        WHEN 2 THEN PERFORM cf_give_crates(p_id, 'stone', 5000, 1); out := '{"kind": "crate", "stone": 5000}';
        ELSE PERFORM cf_give_speedups(p_id, '{"5": 1}'); out := '{"kind": "speedup", "minutes": 5}';
      END CASE;
      RETURN out;
    ELSIF r < 0.90 THEN h := cf_random_hero(1); n := 1 + floor(random() * 3)::int;
    ELSIF r < 0.99 THEN h := cf_random_hero(2); n := 1 + floor(random() * 2)::int;
    ELSE h := cf_random_hero(2); n := 10; END IF;   -- a full Epic hero (10 shards summon it)
  ELSIF p_banner = 'GOLD' THEN
    IF p_pity THEN h := cf_random_hero(3); n := 10;   -- every 30th Gold pull
    ELSIF r < 0.45 THEN
      CASE b
        WHEN 0 THEN PERFORM cf_give_speedups(p_id, '{"15": 2}'); out := '{"kind": "speedup", "minutes": 30}';
        WHEN 1 THEN PERFORM cf_give_hero_items(p_id, '{}'::jsonb, 100, 0); out := '{"kind": "medals", "medals": 100}';
        WHEN 2 THEN PERFORM cf_give_materials(p_id, '{"2": 1}'); out := '{"kind": "material", "grade": 2}';
        ELSE PERFORM cf_give_speedups(p_id, '{"60": 1}'); out := '{"kind": "speedup", "minutes": 60}';
      END CASE;
      RETURN out;
    ELSIF r < 0.77 THEN h := cf_random_hero(2); n := 2 + floor(random() * 4)::int;
    ELSIF r < 0.95 THEN h := cf_random_hero(3); n := 1 + floor(random() * 3)::int;
    ELSIF r < 0.99 THEN h := cf_random_hero(3); n := 10;
    ELSE h := cf_random_hero(4); n := 1 + floor(random() * 2)::int; END IF;
  ELSE   -- EMBER: rates are ours (the spec gives only the pity)
    IF p_pity THEN h := cf_random_hero(4); n := 10;   -- every 40th Ember pull
    ELSIF r < 0.55 THEN
      PERFORM cf_give_speedups(p_id, '{"60": 2}'); PERFORM cf_give_hero_items(p_id, '{}'::jsonb, 300, 0);
      RETURN '{"kind": "bundle", "minutes": 120, "medals": 300}';
    ELSIF r < 0.85 THEN h := cf_random_hero(3); n := 2 + floor(random() * 4)::int;
    ELSIF r < 0.98 THEN h := cf_random_hero(4); n := 1 + floor(random() * 2)::int;
    ELSE h := cf_random_hero(4); n := 5; END IF;
  END IF;
  PERFORM cf_give_hero_items(p_id, jsonb_build_object(h, n), 0, 0);
  RETURN jsonb_build_object('kind', 'shards', 'hero', h, 'shards', n, 'rarity', (SELECT rarity FROM hero_defs WHERE key = h), 'pity', p_pity);
END $$;
