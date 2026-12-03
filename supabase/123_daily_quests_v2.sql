-- Part 123: Daily Quests v2. Run after part 122.
-- The day now goes to 300 points: 22 tasks worth 10-30 each, chests at 20 / 60 / 120 / 170 / 220 / 300.
-- Exquisite chests (Bronze 100, Silver 200, Gold 300) open for active VIP 1+.
-- Daily points also fill a weekly bar (Monday to Sunday): weekly chests at 600 / 1200 / 1800.
-- players.activity keeps its shape and gains: "ex" (exquisite opened today), "week" (Monday), "wpts", "wclaimed".

-- ===== the tasks =====
CREATE OR REPLACE FUNCTION cf_act_keys() RETURNS text[]
LANGUAGE sql IMMUTABLE AS $$
  SELECT ARRAY['LOGIN','COLLECT','BUILD','RESEARCH','TRAIN_INF','TRAIN_RNG','TRAIN_CAV','TRAIN_SIEGE','TRAPS','HEAL',
               'GATHER','MONSTER','RALLY_BOSS','WYRM','DONATE','HELP','ARENA','SUMMON','FORGE','SCOUT','SPEEDUP','GEMS']
$$;

CREATE OR REPLACE FUNCTION cf_act_task(p_key text, OUT target numeric, OUT pts int)
LANGUAGE plpgsql IMMUTABLE AS $$
BEGIN
  CASE p_key
    WHEN 'LOGIN'       THEN target := 1;      pts := 20;
    WHEN 'COLLECT'     THEN target := 5;      pts := 10;
    WHEN 'BUILD'       THEN target := 1;      pts := 30;
    WHEN 'RESEARCH'    THEN target := 1;      pts := 30;
    WHEN 'TRAIN_INF'   THEN target := 100;    pts := 20;   -- infantry or pikemen
    WHEN 'TRAIN_RNG'   THEN target := 100;    pts := 20;   -- archers or mages
    WHEN 'TRAIN_CAV'   THEN target := 100;    pts := 20;
    WHEN 'TRAIN_SIEGE' THEN target := 50;     pts := 20;
    WHEN 'TRAPS'       THEN target := 100;    pts := 15;
    WHEN 'HEAL'        THEN target := 50;     pts := 30;
    WHEN 'GATHER'      THEN target := 100000; pts := 15;
    WHEN 'MONSTER'     THEN target := 5;      pts := 30;
    WHEN 'RALLY_BOSS'  THEN target := 1;      pts := 20;
    WHEN 'WYRM'        THEN target := 1;      pts := 10;
    WHEN 'DONATE'      THEN target := 10;     pts := 20;
    WHEN 'HELP'        THEN target := 10;     pts := 10;
    WHEN 'ARENA'       THEN target := 3;      pts := 20;
    WHEN 'SUMMON'      THEN target := 1;      pts := 25;
    WHEN 'FORGE'       THEN target := 1;      pts := 10;   -- or claim the Expedition idle chest
    WHEN 'SCOUT'       THEN target := 1;      pts := 10;
    WHEN 'SPEEDUP'     THEN target := 60;     pts := 15;   -- minutes of speed-ups
    WHEN 'GEMS'        THEN target := 100;    pts := 15;
    ELSE target := NULL; pts := 0;
  END CASE;
END $$;

-- Which task an event counts for (NULL: none)
CREATE OR REPLACE FUNCTION cf_act_kind(p_kind text) RETURNS text
LANGUAGE sql IMMUTABLE AS $$
  SELECT CASE
    WHEN p_kind = 'EXPEDITION' THEN 'FORGE'
    WHEN p_kind IN ('TRAIN_INFANTRY','TRAIN_PIKEMEN') THEN 'TRAIN_INF'
    WHEN p_kind IN ('TRAIN_ARCHERS','TRAIN_MAGES') THEN 'TRAIN_RNG'
    WHEN p_kind = 'TRAIN_CAVALRY' THEN 'TRAIN_CAV'
    WHEN p_kind = 'TRAIN_SIEGE' THEN 'TRAIN_SIEGE'
    WHEN p_kind = ANY (cf_act_keys()) THEN p_kind
    ELSE NULL END
$$;

-- Add an event to the day's activity (pure: returns the new state). Points earned also go to the week.
CREATE OR REPLACE FUNCTION cf_act_apply(a jsonb, p_kind text, p_amt numeric, p_keep int) RETURNS jsonb
LANGUAGE plpgsql STABLE AS $$
DECLARE today text := cf_today()::text; wk text := date_trunc('week', cf_today())::date::text;
        k text; p jsonb; done jsonb; t record; gain int := 0; tk text;
BEGIN
  a := coalesce(a, '{}'::jsonb);
  IF coalesce(a->>'week', '') <> wk THEN
    -- first touch this week (or the first time since part 123): today's points so far count for the week
    a := a || jsonb_build_object('week', wk, 'wclaimed', '[]'::jsonb,
      'wpts', CASE WHEN a->>'week' IS NULL AND a->>'day' = today THEN coalesce((a->>'pts')::int, 0) ELSE 0 END);
  END IF;
  IF coalesce(a->>'day', '') <> today THEN
    a := a || jsonb_build_object('day', today, 'p', '{}'::jsonb, 'done', '[]'::jsonb, 'pts', 0,
                                 'claimed', '[]'::jsonb, 'ex', '[]'::jsonb);
  END IF;
  p := coalesce(a->'p', '{}'::jsonb); done := coalesce(a->'done', '[]'::jsonb);
  k := cf_act_kind(p_kind);
  IF k IS NOT NULL AND coalesce(p_amt, 0) > 0 THEN
    p := p || jsonb_build_object(k, coalesce((p->>k)::numeric, 0) + p_amt);
  END IF;
  IF coalesce(p_keep, 0) >= 25 AND NOT done ? 'BUILD' THEN   -- a maxed Castle counts construction as done
    p := p || jsonb_build_object('BUILD', GREATEST(coalesce((p->>'BUILD')::numeric, 0), 1));
  END IF;
  FOREACH tk IN ARRAY cf_act_keys() LOOP
    IF NOT done ? tk THEN
      t := cf_act_task(tk);
      IF coalesce((p->>tk)::numeric, 0) >= t.target THEN
        done := done || to_jsonb(tk); gain := gain + t.pts;
      END IF;
    END IF;
  END LOOP;
  RETURN a || jsonb_build_object('p', p, 'done', done,
    'pts', coalesce((a->>'pts')::int, 0) + gain, 'wpts', coalesce((a->>'wpts')::int, 0) + gain);
END $$;

-- ===== what the player row reports: training by type, healing, speed-ups, gems =====
CREATE OR REPLACE FUNCTION cf_act_track() RETURNS trigger
LANGUAGE plpgsql AS $$
DECLARE mins numeric; traps bigint := 0; k text; healed bigint := 0; gems_spent bigint;
BEGIN
  IF NEW.is_bot THEN RETURN NEW; END IF;
  IF (OLD.build_key IS NULL AND NEW.build_key IS NOT NULL) OR (OLD.build2_key IS NULL AND NEW.build2_key IS NOT NULL) THEN
    NEW.activity := cf_act_apply(NEW.activity, 'BUILD', 1, NEW.keep_level); NEW.lifetime := cf_life_add(NEW.lifetime, 'BUILD', 1);
  END IF;
  IF OLD.research_key IS NULL AND NEW.research_key IS NOT NULL THEN
    NEW.activity := cf_act_apply(NEW.activity, 'RESEARCH', 1, NEW.keep_level); NEW.lifetime := cf_life_add(NEW.lifetime, 'RESEARCH', 1);
  END IF;
  IF OLD.train_key IS NULL AND NEW.train_key IS NOT NULL THEN
    NEW.activity := cf_act_apply(NEW.activity, 'TRAIN_' || upper(NEW.train_key), coalesce(NEW.train_qty, 0), NEW.keep_level);
    NEW.lifetime := cf_life_add(NEW.lifetime, 'TRAIN', coalesce(NEW.train_qty, 0));
  END IF;
  FOREACH k IN ARRAY cf_trap_keys() LOOP traps := traps + cf_trap_count(NEW.traps, k) - cf_trap_count(OLD.traps, k); END LOOP;
  IF traps > 0 THEN
    NEW.activity := cf_act_apply(NEW.activity, 'TRAPS', traps, NEW.keep_level); NEW.lifetime := cf_life_add(NEW.lifetime, 'TRAPS', traps);
  END IF;
  -- healing: wounded troops that left the hospital list (a heal started, or healed at once)
  FOREACH k IN ARRAY cf_troop_keys() LOOP
    healed := healed + GREATEST(cf_tq(OLD.wounded, k) - cf_tq(NEW.wounded, k), 0);
  END LOOP;
  IF healed > 0 THEN NEW.activity := cf_act_apply(NEW.activity, 'HEAL', healed, NEW.keep_level); END IF;
  -- gems spent
  gems_spent := GREATEST(coalesce(OLD.gems, 0) - coalesce(NEW.gems, 0), 0);
  IF gems_spent > 0 THEN NEW.activity := cf_act_apply(NEW.activity, 'GEMS', gems_spent, NEW.keep_level); END IF;
  -- speed-ups spent: minutes count for SPEEDUP, and a build or research speed-up also counts for that task
  mins := GREATEST(OLD.speedup_5 - NEW.speedup_5, 0) * 5 + GREATEST(OLD.speedup_15 - NEW.speedup_15, 0) * 15 + GREATEST(OLD.speedups - NEW.speedups, 0) * 60
          + cf_typed_mins(OLD.typed_speedups, NEW.typed_speedups);
  IF mins > 0 THEN
    NEW.activity := cf_act_apply(NEW.activity, 'SPEEDUP', mins, NEW.keep_level);
    IF NEW.build_ends_at < OLD.build_ends_at OR NEW.build2_ends_at < OLD.build2_ends_at THEN
      NEW.activity := cf_act_apply(NEW.activity, 'BUILD', 1, NEW.keep_level);
    ELSIF NEW.research_ends_at < OLD.research_ends_at THEN
      NEW.activity := cf_act_apply(NEW.activity, 'RESEARCH', 1, NEW.keep_level);
    END IF;
  END IF;
  RETURN NEW;
END $$;

-- The Ancient Wyrm: any hit counts
CREATE OR REPLACE FUNCTION cf_act_on_wyrm() RETURNS trigger
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
BEGIN
  IF TG_OP = 'INSERT' OR NEW.hits IS DISTINCT FROM OLD.hits OR NEW.damage IS DISTINCT FROM OLD.damage THEN
    PERFORM cf_emit(NEW.player_id, 'WYRM', 1);
  END IF;
  RETURN NEW;
END $$;
DROP TRIGGER IF EXISTS trg_act_wyrm ON wyrm_damage;
CREATE TRIGGER trg_act_wyrm AFTER INSERT OR UPDATE ON wyrm_damage FOR EACH ROW EXECUTE FUNCTION cf_act_on_wyrm();

-- ===== state for the screen =====
CREATE OR REPLACE FUNCTION cf_act_vip(p players) RETURNS boolean
LANGUAGE sql STABLE AS $$
  SELECT cf_vip_level(p.vip_points) >= 1 AND coalesce(p.vip_until > now(), false)
$$;

CREATE OR REPLACE FUNCTION my_activity() RETURNS jsonb
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT jsonb_build_object('pts', coalesce((a->>'pts')::int, 0), 'claimed', coalesce(a->'claimed', '[]'::jsonb),
    'done', coalesce(a->'done', '[]'::jsonb), 'ex', coalesce(a->'ex', '[]'::jsonb),
    'wpts', coalesce((a->>'wpts')::int, 0), 'wclaimed', coalesce(a->'wclaimed', '[]'::jsonb),
    'week_ends', (date_trunc('week', cf_today()) + interval '7 days')::date,
    'vip', cf_act_vip(p), 'vip_level', cf_vip_level(p.vip_points),
    'bracket', CASE WHEN p.keep_level >= 20 THEN 18 WHEN p.keep_level >= 13 THEN 8 WHEN p.keep_level >= 7 THEN 3 ELSE 1 END,
    'tasks', (SELECT jsonb_agg(jsonb_build_object('key', k, 'target', (cf_act_task(k)).target, 'pts', (cf_act_task(k)).pts,
        'progress', LEAST(coalesce((a->'p'->>k)::numeric, 0), (cf_act_task(k)).target), 'done', coalesce(a->'done', '[]'::jsonb) ? k) ORDER BY o)
      FROM unnest(cf_act_keys()) WITH ORDINALITY u(k, o)))
    FROM players p, LATERAL (SELECT cf_act_now(p) AS a) x
   WHERE p.id = auth.uid()
$$;

-- ===== the six daily chests =====
CREATE OR REPLACE FUNCTION claim_activity_chest(p_tier int) RETURNS jsonb
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE me players := cf_me_for_update(); a jsonb := cf_act_now(me);
        m int := CASE WHEN me.keep_level >= 20 THEN 18 WHEN me.keep_level >= 13 THEN 8 WHEN me.keep_level >= 7 THEN 3 ELSE 1 END;
BEGIN
  IF p_tier NOT IN (20, 60, 120, 170, 220, 300) THEN
    RAISE EXCEPTION 'Daily chests are now at 20, 60, 120, 170, 220 and 300 points. Update the game to see them.';
  END IF;
  IF coalesce((a->>'pts')::int, 0) < p_tier THEN RAISE EXCEPTION 'Reach % points first.', p_tier; END IF;
  IF coalesce(a->'claimed', '[]'::jsonb) @> to_jsonb(p_tier) THEN RAISE EXCEPTION 'You already opened that chest today.'; END IF;
  CASE p_tier
    WHEN 20 THEN
      PERFORM cf_give_gems(me.id, 20); UPDATE players SET vip_points = vip_points + 25 WHERE id = me.id;
      PERFORM cf_give_speedups(me.id, '{"5": 2}');
      PERFORM cf_give_crate_amount(me.id, 'food', 10000 * m); PERFORM cf_give_crate_amount(me.id, 'timber', 10000 * m);
    WHEN 60 THEN
      PERFORM cf_give_gems(me.id, 40); UPDATE players SET vip_points = vip_points + 50 WHERE id = me.id;
      PERFORM cf_give_speedups(me.id, '{"5": 4}'); PERFORM cf_give_hero_items(me.id, jsonb_build_object(cf_random_hero(1), 2), 0, 0);
      PERFORM cf_give_crate_amount(me.id, 'food', 20000 * m); PERFORM cf_give_crate_amount(me.id, 'timber', 20000 * m);
      PERFORM cf_give_crate_amount(me.id, 'stone', 8000 * m);
    WHEN 120 THEN
      PERFORM cf_give_gems(me.id, 60);
      UPDATE players SET vip_points = vip_points + 75, stamina = cf_stamina_now(players) + 10, stamina_at = now() WHERE id = me.id;
      PERFORM cf_give_speedups(me.id, '{"15": 2}'); PERFORM cf_give_materials(me.id, '{"1": 2}');
      PERFORM cf_give_crate_amount(me.id, 'food', 30000 * m); PERFORM cf_give_crate_amount(me.id, 'timber', 30000 * m);
      PERFORM cf_give_crate_amount(me.id, 'stone', 12000 * m);
    WHEN 170 THEN
      PERFORM cf_give_gems(me.id, 80); UPDATE players SET vip_points = vip_points + 100 WHERE id = me.id;
      PERFORM cf_give_speedups(me.id, '{"15": 3}'); PERFORM cf_give_hero_items(me.id, jsonb_build_object(cf_random_hero(2), 2), 0, 0);
      PERFORM cf_give_crate_amount(me.id, 'food', 40000 * m); PERFORM cf_give_crate_amount(me.id, 'timber', 40000 * m);
      PERFORM cf_give_crate_amount(me.id, 'stone', 18000 * m); PERFORM cf_give_crate_amount(me.id, 'gold', 4000 * m);
    WHEN 220 THEN
      PERFORM cf_give_gems(me.id, 100); UPDATE players SET vip_points = vip_points + 125 WHERE id = me.id;
      PERFORM cf_give_speedups(me.id, '{"60": 1}'); PERFORM cf_give_materials(me.id, '{"2": 1}');
      PERFORM cf_give_hero_items(me.id, '{}'::jsonb, 25, 0);
      PERFORM cf_give_crate_amount(me.id, 'food', 60000 * m); PERFORM cf_give_crate_amount(me.id, 'timber', 60000 * m);
      PERFORM cf_give_crate_amount(me.id, 'stone', 25000 * m); PERFORM cf_give_crate_amount(me.id, 'gold', 6000 * m);
    ELSE   -- 300
      PERFORM cf_give_gems(me.id, 200); UPDATE players SET vip_points = vip_points + 150, gold_keys = gold_keys + 1 WHERE id = me.id;
      PERFORM cf_give_speedups(me.id, '{"60": 2}'); PERFORM cf_give_hero_items(me.id, jsonb_build_object(cf_random_hero(3), 1), 0, 0);
      PERFORM cf_give_crate_amount(me.id, 'food', 100000 * m); PERFORM cf_give_crate_amount(me.id, 'timber', 100000 * m);
      PERFORM cf_give_crate_amount(me.id, 'stone', 45000 * m); PERFORM cf_give_crate_amount(me.id, 'gold', 12000 * m);
  END CASE;
  UPDATE players SET activity = a || jsonb_build_object('claimed', coalesce(a->'claimed', '[]'::jsonb) || to_jsonb(p_tier)) WHERE id = me.id;
  RETURN my_activity();
END $$;

-- ===== Exquisite chests: active VIP 1+ =====
CREATE OR REPLACE FUNCTION claim_activity_exquisite(p_tier int) RETURNS jsonb
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE me players := cf_me_for_update(); a jsonb := cf_act_now(me);
        m int := CASE WHEN me.keep_level >= 20 THEN 18 WHEN me.keep_level >= 13 THEN 8 WHEN me.keep_level >= 7 THEN 3 ELSE 1 END;
BEGIN
  IF p_tier NOT IN (100, 200, 300) THEN RAISE EXCEPTION 'Exquisite chests are at 100, 200 and 300 points.'; END IF;
  IF NOT cf_act_vip(me) THEN RAISE EXCEPTION 'Exquisite chests need active VIP 1 or higher.'; END IF;
  IF coalesce((a->>'pts')::int, 0) < p_tier THEN RAISE EXCEPTION 'Reach % points first.', p_tier; END IF;
  IF coalesce(a->'ex', '[]'::jsonb) @> to_jsonb(p_tier) THEN RAISE EXCEPTION 'You already opened that chest today.'; END IF;
  CASE p_tier
    WHEN 100 THEN   -- Bronze
      PERFORM cf_give_gems(me.id, 50); PERFORM cf_give_speedups(me.id, '{"15": 3}'); PERFORM cf_give_materials(me.id, '{"2": 1}');
      PERFORM cf_give_crate_amount(me.id, 'food', 30000 * m); PERFORM cf_give_crate_amount(me.id, 'timber', 30000 * m);
    WHEN 200 THEN   -- Silver
      PERFORM cf_give_gems(me.id, 100); PERFORM cf_give_speedups(me.id, '{"60": 2}');
      PERFORM cf_give_hero_items(me.id, jsonb_build_object(cf_random_hero(2), 3), 0, 0);
      PERFORM cf_give_crate_amount(me.id, 'food', 50000 * m); PERFORM cf_give_crate_amount(me.id, 'timber', 50000 * m);
      PERFORM cf_give_crate_amount(me.id, 'stone', 20000 * m);
    ELSE            -- Gold
      PERFORM cf_give_gems(me.id, 200); PERFORM cf_give_speedups(me.id, '{"60": 3}');
      UPDATE players SET gold_keys = gold_keys + 1 WHERE id = me.id;
      PERFORM cf_give_materials(me.id, '{"3": 1}'); PERFORM cf_give_hero_items(me.id, jsonb_build_object(cf_random_hero(3), 1), 0, 0);
  END CASE;
  UPDATE players SET activity = a || jsonb_build_object('ex', coalesce(a->'ex', '[]'::jsonb) || to_jsonb(p_tier)) WHERE id = me.id;
  RETURN my_activity();
END $$;

-- ===== the weekly chest: levels 1-3 at 600 / 1200 / 1800 points =====
CREATE OR REPLACE FUNCTION claim_activity_weekly(p_level int) RETURNS jsonb
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE me players := cf_me_for_update(); a jsonb := cf_act_now(me);
BEGIN
  IF p_level NOT IN (1, 2, 3) THEN RAISE EXCEPTION 'The weekly chest has levels 1 to 3.'; END IF;
  IF coalesce((a->>'wpts')::int, 0) < p_level * 600 THEN RAISE EXCEPTION 'Reach % points this week first.', p_level * 600; END IF;
  IF coalesce(a->'wclaimed', '[]'::jsonb) @> to_jsonb(p_level) THEN RAISE EXCEPTION 'You already opened that chest this week.'; END IF;
  IF p_level > 1 AND NOT coalesce(a->'wclaimed', '[]'::jsonb) @> to_jsonb(p_level - 1) THEN
    RAISE EXCEPTION 'Open the level % chest first.', p_level - 1;
  END IF;
  CASE p_level
    WHEN 1 THEN
      PERFORM cf_give_gems(me.id, 300); PERFORM cf_give_speedups(me.id, '{"60": 4}'); PERFORM cf_give_materials(me.id, '{"2": 2}');
      UPDATE players SET gold_keys = gold_keys + 1 WHERE id = me.id;
    WHEN 2 THEN
      PERFORM cf_give_gems(me.id, 500); PERFORM cf_give_speedups(me.id, '{"60": 6}'); PERFORM cf_give_materials(me.id, '{"3": 1}');
      PERFORM cf_give_hero_items(me.id, jsonb_build_object(cf_random_hero(3), 2), 0, 0);
      UPDATE players SET gold_keys = gold_keys + 2 WHERE id = me.id;
    ELSE
      PERFORM cf_give_gems(me.id, 800); PERFORM cf_give_speedups(me.id, '{"60": 10}'); PERFORM cf_give_materials(me.id, '{"4": 1}');
      PERFORM cf_give_hero_items(me.id, jsonb_build_object(cf_random_hero(3), 3), 0, 0);
      UPDATE players SET gold_keys = gold_keys + 3 WHERE id = me.id;
  END CASE;
  UPDATE players SET activity = a || jsonb_build_object('wclaimed', coalesce(a->'wclaimed', '[]'::jsonb) || to_jsonb(p_level)) WHERE id = me.id;
  RETURN my_activity();
END $$;

REVOKE ALL ON FUNCTION claim_activity_exquisite(int), claim_activity_weekly(int) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION claim_activity_exquisite(int), claim_activity_weekly(int), claim_activity_chest(int), my_activity() TO authenticated;
