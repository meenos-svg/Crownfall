-- ===== 36a: resources collect themselves =====
-- No more tapping bubbles or Collect All: production flows into your stores on its own.
-- The server adds what your farms and mines made whenever you do anything or open the app,
-- and every 5 minutes for lords who played in the last 4 hours (after that it pauses until you return,
-- and the usual 8-hour limit applies to the time you were away).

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
  f := cf_accrued(round((360 + p.farm_level   * 220) * (y + cf_research_bonus(p.id, 'FOOD_YIELD')   / 100))::bigint, p.harvest_food_at);
  t := cf_accrued(round((340 + p.lumber_level * 210) * (y + cf_research_bonus(p.id, 'TIMBER_YIELD') / 100))::bigint, p.harvest_timber_at);
  s := cf_accrued(round((280 + p.quarry_level * 185) * (y + cf_research_bonus(p.id, 'STONE_YIELD')  / 100))::bigint, p.harvest_stone_at);
  g := cf_accrued(round((180 + p.mint_level   * 135) * (y + cf_research_bonus(p.id, 'GOLD_YIELD')   / 100))::bigint, p.harvest_gold_at);
  UPDATE players SET
    food   = LEAST(food   + GREATEST(f, 0), 999999999),
    timber = LEAST(timber + GREATEST(t, 0), 999999999),
    stone  = LEAST(stone  + GREATEST(s, 0), 999999999),
    gold   = LEAST(gold   + GREATEST(g, 0), 999999999),
    harvest_food_at = now(), harvest_timber_at = now(), harvest_stone_at = now(), harvest_gold_at = now(),
    last_harvest_at = now()
  WHERE id = p.id;
END $$;
REVOKE ALL ON FUNCTION cf_accrue_player(uuid) FROM PUBLIC, anon, authenticated;

-- Every action first banks what you produced (and marks you as recently active).
CREATE OR REPLACE FUNCTION cf_me_for_update() RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE v players;
BEGIN
  IF auth.uid() IS NULL THEN RAISE EXCEPTION 'Not signed in'; END IF;
  PERFORM cf_accrue_player(auth.uid());
  SELECT * INTO v FROM players WHERE id = auth.uid() FOR UPDATE;
  IF NOT FOUND THEN RAISE EXCEPTION 'No empire found. Restart the app.'; END IF;
  IF v.last_seen_at < now() - interval '1 minute' AND NOT v.is_bot THEN
    UPDATE players SET last_seen_at = now() WHERE id = v.id RETURNING * INTO v;
  END IF;
  RETURN v;
END $$;
REVOKE ALL ON FUNCTION cf_me_for_update() FROM PUBLIC, anon, authenticated;

-- Opening the app banks production too.
CREATE OR REPLACE FUNCTION my_player() RETURNS players
LANGUAGE plpgsql VOLATILE SECURITY DEFINER SET search_path = public AS $$
DECLARE v players;
BEGIN
  IF auth.uid() IS NULL THEN RETURN NULL; END IF;
  PERFORM cf_accrue_player(auth.uid());
  SELECT * INTO v FROM players WHERE id = auth.uid();
  RETURN v;
END $$;
REVOKE ALL ON FUNCTION my_player() FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION my_player() TO authenticated;

-- Older app versions still call this; it now just banks production.
CREATE OR REPLACE FUNCTION collect_resources(p_resource text DEFAULT NULL) RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE p players := cf_me_for_update();
BEGIN
  RETURN p;
END $$;

-- Every 5 minutes for lords active in the last 4 hours.
CREATE OR REPLACE FUNCTION cf_accrue_active() RETURNS int
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE r record; n int := 0;
BEGIN
  FOR r IN SELECT id FROM players WHERE NOT is_bot AND last_seen_at > now() - interval '4 hours' LOOP
    PERFORM cf_accrue_player(r.id); n := n + 1;
  END LOOP;
  RETURN n;
END $$;
REVOKE ALL ON FUNCTION cf_accrue_active() FROM PUBLIC, anon, authenticated;

DO $$
BEGIN
  BEGIN PERFORM cron.unschedule('crownfall-accrue'); EXCEPTION WHEN OTHERS THEN NULL; END;
  PERFORM cron.schedule('crownfall-accrue', '*/5 * * * *', 'SELECT cf_accrue_active()');
EXCEPTION WHEN OTHERS THEN RAISE NOTICE 'pg_cron not available: production will bank when lords play';
END $$;

-- ===== 36b: the "collect 3 times" daily quest becomes "build 20 wall traps" =====

CREATE OR REPLACE FUNCTION cf_daily_quest(p_key text,
  OUT target int, OUT food int, OUT timber int, OUT stone int, OUT gold int, OUT hourglasses int, OUT honor int)
LANGUAGE plpgsql IMMUTABLE AS $$
BEGIN
  food := 0; timber := 0; stone := 0; gold := 0; hourglasses := 0; honor := 5;
  CASE p_key
    WHEN 'TRAPS'    THEN target := 20;  food := 1500; timber := 1500;
    WHEN 'BUILD'    THEN target := 2;   stone := 1500; gold := 800;
    WHEN 'TRAIN'    THEN target := 200; food := 2000; timber := 1000;
    WHEN 'RESEARCH' THEN target := 1;   hourglasses := 1;
    WHEN 'MARCH'    THEN target := 2;   gold := 1000;
    WHEN 'SCOUT'    THEN target := 1;   gold := 600;
    WHEN 'CHAT'     THEN target := 1;   food := 500; timber := 500;
    ELSE RAISE EXCEPTION 'Unknown quest %', p_key;
  END CASE;
END $$;

CREATE OR REPLACE FUNCTION cf_daily_keys() RETURNS text[]
LANGUAGE sql IMMUTABLE AS $$ SELECT ARRAY['TRAPS','BUILD','TRAIN','RESEARCH','MARCH','SCOUT','CHAT'] $$;

CREATE OR REPLACE FUNCTION cf_daily_track() RETURNS trigger
LANGUAGE plpgsql AS $$
DECLARE pr jsonb; gained bigint; traps_added bigint;
BEGIN
  IF NEW.is_bot THEN RETURN NEW; END IF;
  IF NEW.daily_day IS DISTINCT FROM cf_today() THEN
    NEW.daily_day := cf_today(); NEW.daily_progress := '{}'::jsonb; NEW.daily_claimed := '[]'::jsonb;
  END IF;
  pr := NEW.daily_progress;
  -- production banked: feeds the Harvest Festival event
  IF NEW.harvest_food_at > OLD.harvest_food_at OR NEW.harvest_timber_at > OLD.harvest_timber_at
     OR NEW.harvest_stone_at > OLD.harvest_stone_at OR NEW.harvest_gold_at > OLD.harvest_gold_at THEN
    gained := GREATEST(NEW.food - OLD.food, 0) + GREATEST(NEW.timber - OLD.timber, 0)
            + GREATEST(NEW.stone - OLD.stone, 0) + GREATEST(NEW.gold - OLD.gold, 0);
    PERFORM cf_event_add(NEW.id, 'HARVEST', gained / 100);
  END IF;
  traps_added := (cf_trap_count(NEW.traps,'SPIKES') + cf_trap_count(NEW.traps,'OIL') + cf_trap_count(NEW.traps,'CROSSBOWS'))
               - (cf_trap_count(OLD.traps,'SPIKES') + cf_trap_count(OLD.traps,'OIL') + cf_trap_count(OLD.traps,'CROSSBOWS'));
  IF traps_added > 0 THEN
    pr := pr || jsonb_build_object('TRAPS', coalesce((pr->>'TRAPS')::int, 0) + traps_added);
  END IF;
  IF OLD.build_key IS NULL AND NEW.build_key IS NOT NULL THEN
    pr := pr || jsonb_build_object('BUILD', coalesce((pr->>'BUILD')::int, 0) + 1);
    PERFORM cf_event_add(NEW.id, 'BUILD', 100);
  END IF;
  IF OLD.train_key IS NULL AND NEW.train_key IS NOT NULL THEN
    pr := pr || jsonb_build_object('TRAIN', coalesce((pr->>'TRAIN')::int, 0) + coalesce(NEW.train_qty, 0));
    PERFORM cf_event_add(NEW.id, 'TRAIN', coalesce(NEW.train_qty, 0));
  END IF;
  IF OLD.research_key IS NULL AND NEW.research_key IS NOT NULL THEN
    pr := pr || jsonb_build_object('RESEARCH', coalesce((pr->>'RESEARCH')::int, 0) + 1);
    PERFORM cf_event_add(NEW.id, 'BUILD', 150);
  END IF;
  NEW.daily_progress := pr;
  RETURN NEW;
END $$;
