-- Part 68: the central event hook (cf_emit) and Daily Activity (0-100 points, 12 tasks worth 145, 5 chests). Run after part 67.
-- Replaces the old 7 daily quests and their chest (the 7-day login calendar stays).

-- ===== 68a: daily activity state =====
-- players.activity = {"day": "2026-12-01", "p": {task: progress}, "done": [tasks], "pts": n, "claimed": [20, 40, ...]}
ALTER TABLE players ADD COLUMN IF NOT EXISTS activity jsonb NOT NULL DEFAULT '{}'::jsonb;

-- Each task: how much, and the points it gives.
CREATE OR REPLACE FUNCTION cf_act_task(p_key text, OUT target numeric, OUT pts int)
LANGUAGE plpgsql IMMUTABLE AS $$
BEGIN
  CASE p_key
    WHEN 'LOGIN' THEN target := 1; pts := 10;
    WHEN 'COLLECT' THEN target := 5; pts := 10;
    WHEN 'BUILD' THEN target := 1; pts := 10;
    WHEN 'RESEARCH' THEN target := 1; pts := 10;
    WHEN 'TRAIN' THEN target := 200; pts := 15;      -- or 100 traps
    WHEN 'GATHER' THEN target := 100000; pts := 15;
    WHEN 'MONSTER' THEN target := 3; pts := 15;
    WHEN 'RALLY_BOSS' THEN target := 1; pts := 15;
    WHEN 'DONATE' THEN target := 5; pts := 10;
    WHEN 'HELP' THEN target := 10; pts := 10;
    WHEN 'ARENA' THEN target := 3; pts := 15;
    WHEN 'FORGE' THEN target := 1; pts := 10;        -- or claim the Expedition idle chest
    ELSE target := NULL; pts := 0;
  END CASE;
END $$;
CREATE OR REPLACE FUNCTION cf_act_keys() RETURNS text[]
LANGUAGE sql IMMUTABLE AS $$ SELECT ARRAY['LOGIN','COLLECT','BUILD','RESEARCH','TRAIN','GATHER','MONSTER','RALLY_BOSS','DONATE','HELP','ARENA','FORGE'] $$;

-- Add an event to the day's activity (pure: returns the new state). Kinds are the task keys, plus TRAPS (counts for TRAIN)
-- and EXPEDITION (counts for FORGE).
CREATE OR REPLACE FUNCTION cf_act_apply(a jsonb, p_kind text, p_amt numeric, p_keep int) RETURNS jsonb
LANGUAGE plpgsql STABLE AS $$
DECLARE k text; p jsonb; done jsonb; t record; finished boolean;
BEGIN
  IF coalesce(a->>'day', '') <> cf_today()::text THEN
    a := jsonb_build_object('day', cf_today()::text, 'p', '{}'::jsonb, 'done', '[]'::jsonb, 'pts', 0, 'claimed', '[]'::jsonb);
  END IF;
  k := CASE p_kind WHEN 'EXPEDITION' THEN 'FORGE' ELSE p_kind END;
  p := a->'p'; done := a->'done';
  IF coalesce(p_amt, 0) > 0 THEN
    p := p || jsonb_build_object(p_kind, coalesce((p->>p_kind)::numeric, 0) + p_amt);
  END IF;
  IF p_kind = 'TRAPS' THEN k := 'TRAIN'; END IF;
  t := cf_act_task(k);
  IF t.target IS NOT NULL AND NOT done ? k THEN
    finished := coalesce((p->>k)::numeric, 0) >= t.target OR (k = 'TRAIN' AND coalesce((p->>'TRAPS')::numeric, 0) >= 100)
                OR (k = 'FORGE' AND coalesce((p->>'EXPEDITION')::numeric, 0) >= 1);
    IF finished THEN
      done := done || to_jsonb(k);
      a := a || jsonb_build_object('pts', coalesce((a->>'pts')::int, 0) + t.pts);
    END IF;
  END IF;
  -- a maxed Castle 25 counts the construction task as done
  IF coalesce(p_keep, 0) >= 25 AND NOT done ? 'BUILD' THEN
    done := done || '"BUILD"'::jsonb; a := a || jsonb_build_object('pts', coalesce((a->>'pts')::int, 0) + 10);
  END IF;
  RETURN a || jsonb_build_object('p', p, 'done', done);
END $$;

-- The one hook every system calls when something happens. Later parts (chapters, the 7-day event, the Duel)
-- listen here too.
CREATE OR REPLACE FUNCTION cf_emit(p_player uuid, p_kind text, p_amt numeric DEFAULT 1) RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
BEGIN
  IF p_player IS NULL THEN RETURN; END IF;
  UPDATE players SET activity = cf_act_apply(activity, p_kind, p_amt, keep_level) WHERE id = p_player AND NOT is_bot;
END $$;
REVOKE ALL ON FUNCTION cf_emit(uuid, text, numeric) FROM PUBLIC, anon, authenticated;

-- What players change on their own row: building and research starts, troops and traps, speed-ups by timer.
CREATE OR REPLACE FUNCTION cf_act_track() RETURNS trigger
LANGUAGE plpgsql AS $$
DECLARE mins numeric; traps bigint := 0; k text;
BEGIN
  IF NEW.is_bot THEN RETURN NEW; END IF;
  IF (OLD.build_key IS NULL AND NEW.build_key IS NOT NULL) OR (OLD.build2_key IS NULL AND NEW.build2_key IS NOT NULL) THEN
    NEW.activity := cf_act_apply(NEW.activity, 'BUILD', 1, NEW.keep_level);
  END IF;
  IF OLD.research_key IS NULL AND NEW.research_key IS NOT NULL THEN
    NEW.activity := cf_act_apply(NEW.activity, 'RESEARCH', 1, NEW.keep_level);
  END IF;
  IF OLD.train_key IS NULL AND NEW.train_key IS NOT NULL THEN
    NEW.activity := cf_act_apply(NEW.activity, 'TRAIN', coalesce(NEW.train_qty, 0), NEW.keep_level);
  END IF;
  FOREACH k IN ARRAY cf_trap_keys() LOOP traps := traps + cf_trap_count(NEW.traps, k) - cf_trap_count(OLD.traps, k); END LOOP;
  IF traps > 0 THEN NEW.activity := cf_act_apply(NEW.activity, 'TRAPS', traps, NEW.keep_level); END IF;
  -- speed-ups spent: whichever timer moved earlier
  mins := GREATEST(OLD.speedup_5 - NEW.speedup_5, 0) * 5 + GREATEST(OLD.speedup_15 - NEW.speedup_15, 0) * 15 + GREATEST(OLD.speedups - NEW.speedups, 0) * 60;
  IF mins > 0 THEN
    IF NEW.build_ends_at < OLD.build_ends_at OR NEW.build2_ends_at < OLD.build2_ends_at THEN
      NEW.activity := cf_act_apply(NEW.activity, 'BUILD', 1, NEW.keep_level);
    ELSIF NEW.research_ends_at < OLD.research_ends_at THEN
      NEW.activity := cf_act_apply(NEW.activity, 'RESEARCH', 1, NEW.keep_level);
    END IF;
  END IF;
  RETURN NEW;
END $$;
DROP TRIGGER IF EXISTS trg_act_track ON players;
CREATE TRIGGER trg_act_track BEFORE UPDATE ON players FOR EACH ROW EXECUTE FUNCTION cf_act_track();

-- Rally bosses: joining (or leading) one counts.
CREATE OR REPLACE FUNCTION cf_act_on_rally() RETURNS trigger
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
BEGIN
  IF (SELECT target_type FROM rallies WHERE id = NEW.rally_id) = 'BOSS' THEN PERFORM cf_emit(NEW.player_id, 'RALLY_BOSS', 1); END IF;
  RETURN NEW;
END $$;
DROP TRIGGER IF EXISTS trg_act_rally ON rally_participants;
CREATE TRIGGER trg_act_rally AFTER INSERT ON rally_participants FOR EACH ROW EXECUTE FUNCTION cf_act_on_rally();

-- Sanctuary revive needs 3 finished activity tasks today.
CREATE OR REPLACE FUNCTION cf_quests_done_today(p players) RETURNS int
LANGUAGE sql STABLE AS $$
  SELECT CASE WHEN p.activity->>'day' = cf_today()::text THEN jsonb_array_length(coalesce(p.activity->'done', '[]'::jsonb)) ELSE 0 END
$$;

-- ===== 68b: the 5 chests =====
-- Resource crates by Castle bracket: x1 (Lv 1-6), x3 (7-12), x8 (13-19), x18 (20-25). They go into the bag as crates.
CREATE OR REPLACE FUNCTION cf_give_crate_amount(p_id uuid, p_res text, p_amount bigint) RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE sizes bigint[] := cf_crate_sizes(p_res); i int; n int; left_amt bigint := p_amount;
BEGIN
  FOR i IN REVERSE 6..1 LOOP
    n := floor(left_amt / sizes[i]);
    IF n > 0 THEN PERFORM cf_give_crates(p_id, p_res, sizes[i], n); left_amt := left_amt - n * sizes[i]; END IF;
  END LOOP;
END $$;
REVOKE ALL ON FUNCTION cf_give_crate_amount(uuid, text, bigint) FROM PUBLIC, anon, authenticated;

CREATE OR REPLACE FUNCTION claim_activity_chest(p_tier int) RETURNS jsonb
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE me players := cf_me_for_update(); a jsonb := cf_act_apply(me.activity, 'NONE', 0, me.keep_level);
        m int := CASE WHEN me.keep_level >= 20 THEN 18 WHEN me.keep_level >= 13 THEN 8 WHEN me.keep_level >= 7 THEN 3 ELSE 1 END; h text;
BEGIN
  IF p_tier NOT IN (20, 40, 60, 80, 100) THEN RAISE EXCEPTION 'Pick the 20, 40, 60, 80 or 100 point chest.'; END IF;
  IF coalesce((a->>'pts')::int, 0) < p_tier THEN RAISE EXCEPTION 'Reach % activity points first.', p_tier; END IF;
  IF a->'claimed' @> to_jsonb(p_tier) THEN RAISE EXCEPTION 'You already opened that chest today.'; END IF;
  CASE p_tier
    WHEN 20 THEN
      PERFORM cf_give_gems(me.id, 30); UPDATE players SET vip_points = vip_points + 25 WHERE id = me.id;
      PERFORM cf_give_speedups(me.id, '{"5": 2}'); PERFORM cf_give_materials(me.id, '{"1": 1}');
      PERFORM cf_give_crate_amount(me.id, 'food', 15000 * m); PERFORM cf_give_crate_amount(me.id, 'timber', 15000 * m);
    WHEN 40 THEN
      PERFORM cf_give_gems(me.id, 50); UPDATE players SET vip_points = vip_points + 50 WHERE id = me.id;
      PERFORM cf_give_speedups(me.id, '{"5": 3}'); PERFORM cf_give_hero_items(me.id, jsonb_build_object(cf_random_hero(1), 2), 0, 0);
      PERFORM cf_give_crate_amount(me.id, 'food', 25000 * m); PERFORM cf_give_crate_amount(me.id, 'timber', 25000 * m);
      PERFORM cf_give_crate_amount(me.id, 'stone', 10000 * m);
    WHEN 60 THEN
      PERFORM cf_give_gems(me.id, 80); UPDATE players SET vip_points = vip_points + 75, stamina = cf_stamina_now(players) + 10, stamina_at = now() WHERE id = me.id;
      PERFORM cf_give_speedups(me.id, '{"15": 2}'); PERFORM cf_give_hero_items(me.id, jsonb_build_object(cf_random_hero(2), 2), 0, 0);
      PERFORM cf_give_crate_amount(me.id, 'food', 40000 * m); PERFORM cf_give_crate_amount(me.id, 'timber', 40000 * m);
      PERFORM cf_give_crate_amount(me.id, 'stone', 18000 * m);
    WHEN 80 THEN
      PERFORM cf_give_gems(me.id, 120); UPDATE players SET vip_points = vip_points + 100 WHERE id = me.id;
      PERFORM cf_give_speedups(me.id, '{"15": 3}'); PERFORM cf_give_materials(me.id, '{"2": 1}'); PERFORM cf_give_hero_items(me.id, '{}'::jsonb, 25, 0);
      PERFORM cf_give_crate_amount(me.id, 'food', 60000 * m); PERFORM cf_give_crate_amount(me.id, 'timber', 60000 * m);
      PERFORM cf_give_crate_amount(me.id, 'stone', 28000 * m); PERFORM cf_give_crate_amount(me.id, 'gold', 6000 * m);
    ELSE
      PERFORM cf_give_gems(me.id, 220); UPDATE players SET vip_points = vip_points + 150, gold_keys = gold_keys + 1 WHERE id = me.id;
      PERFORM cf_give_speedups(me.id, '{"60": 1}'); PERFORM cf_give_hero_items(me.id, jsonb_build_object(cf_random_hero(3), 1), 0, 0);
      PERFORM cf_give_crate_amount(me.id, 'food', 100000 * m); PERFORM cf_give_crate_amount(me.id, 'timber', 100000 * m);
      PERFORM cf_give_crate_amount(me.id, 'stone', 45000 * m); PERFORM cf_give_crate_amount(me.id, 'gold', 12000 * m);
  END CASE;
  UPDATE players SET activity = a || jsonb_build_object('claimed', (a->'claimed') || to_jsonb(p_tier)) WHERE id = me.id;
  RETURN my_activity();
END $$;

CREATE OR REPLACE FUNCTION my_activity() RETURNS jsonb
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT jsonb_build_object('pts', coalesce((a->>'pts')::int, 0), 'claimed', a->'claimed', 'done', a->'done',
    'bracket', CASE WHEN p.keep_level >= 20 THEN 18 WHEN p.keep_level >= 13 THEN 8 WHEN p.keep_level >= 7 THEN 3 ELSE 1 END,
    'tasks', (SELECT jsonb_agg(jsonb_build_object('key', k, 'target', (cf_act_task(k)).target, 'pts', (cf_act_task(k)).pts,
        'progress', coalesce((a->'p'->>k)::numeric, 0), 'traps', CASE WHEN k = 'TRAIN' THEN coalesce((a->'p'->>'TRAPS')::numeric, 0) END,
        'done', a->'done' ? k) ORDER BY o) FROM unnest(cf_act_keys()) WITH ORDINALITY u(k, o)))
    FROM players p, LATERAL (SELECT cf_act_apply(p.activity, 'NONE', 0, p.keep_level) AS a) x
   WHERE p.id = auth.uid()
$$;
REVOKE ALL ON FUNCTION claim_activity_chest(int), my_activity() FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION claim_activity_chest(int), my_activity() TO authenticated;

-- The old daily quest chest and quest claims are retired.
CREATE OR REPLACE FUNCTION claim_daily_chest() RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$ BEGIN RAISE EXCEPTION 'Daily quests became Daily Activity.'; END $$;
CREATE OR REPLACE FUNCTION claim_daily_quest(p_key text) RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$ BEGIN RAISE EXCEPTION 'Daily quests became Daily Activity.'; END $$;

-- ===== 68c: the systems that report to cf_emit =====
CREATE OR REPLACE FUNCTION vip_daily() RETURNS jsonb
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE me players := cf_me_for_update(); today date := (now() AT TIME ZONE 'utc')::date; s int; pts bigint;
BEGIN
  PERFORM cf_emit(me.id, 'LOGIN', 1);   -- Daily Activity (part 68)
  IF me.vip_last_login IS NOT DISTINCT FROM today THEN
    RETURN jsonb_build_object('claimed', false, 'streak', me.vip_streak);
  END IF;
  s := CASE WHEN me.vip_last_login = today - 1 THEN me.vip_streak + 1 ELSE 1 END;
  pts := cf_vip_login_points(s);
  UPDATE players SET vip_streak = s, vip_last_login = today, vip_points = vip_points + pts,
         vip_until = GREATEST(coalesce(vip_until, now()), now()) + interval '24 hours'
   WHERE id = me.id;
  RETURN jsonb_build_object('claimed', true, 'streak', s, 'points', pts);
END $$;

CREATE OR REPLACE FUNCTION collect_resources(p_resource text DEFAULT NULL) RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE p players := cf_me_for_update();
BEGIN
  PERFORM cf_emit(p.id, 'COLLECT', 1);
  SELECT * INTO p FROM players WHERE id = p.id;
  RETURN p;
END $$;

CREATE OR REPLACE FUNCTION cf_resolve_tile_march(p_march uuid) RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE m marches; att players; s world_spawns; amt bigint; bonus bigint := 0; sweep boolean; mats jsonb := '{}'; lid uuid;
        f bigint := 0; t bigint := 0; st bigint := 0; g bigint := 0;
BEGIN
  SELECT * INTO m FROM marches WHERE id = p_march AND status = 'MARCHING' FOR UPDATE SKIP LOCKED;
  IF NOT FOUND THEN RETURN; END IF;
  UPDATE marches SET status = 'COMPLETED', returns_at = now() WHERE id = m.id;
  SELECT * INTO att FROM players WHERE id = m.player_id FOR UPDATE;
  PERFORM cf_march_home(m, m.troops_json);
  IF att.id IS NULL THEN RETURN; END IF;
  SELECT * INTO s FROM world_spawns WHERE id::text = m.target_id AND (gatherer = m.id OR alliance_id IS NOT NULL) FOR UPDATE;
  IF NOT FOUND THEN RETURN; END IF;
  IF s.alliance_id IS NOT NULL THEN   -- the Alliance Mine never runs dry
    amt := round(cf_army_load(m.troops_json, att.troop_tiers) * (1 + (cf_rstat(att.research, 'load') + coalesce((cf_hero_bonus(att)->>'load')::numeric, 0)) / 100));
    sweep := false;
  ELSE
    amt := LEAST(s.remaining, s.gather_amount);
    sweep := amt >= s.remaining;
  END IF;
  IF s.alliance_id IS NOT NULL THEN
    NULL;
  ELSIF sweep THEN
    bonus := floor(amt * 0.10);
    IF random() < 0.5 THEN mats := jsonb_build_object(CASE WHEN s.level <= 3 THEN '1' WHEN s.level <= 5 THEN '2' ELSE '3' END, 1); END IF;
    DELETE FROM world_spawns WHERE id = s.id;
  ELSE
    UPDATE world_spawns SET remaining = remaining - amt, gatherer = NULL, gather_amount = 0, idle_since = now() WHERE id = s.id;
  END IF;
  CASE s.resource WHEN 'FOOD' THEN f := amt + bonus; WHEN 'TIMBER' THEN t := amt + bonus;
                  WHEN 'STONE' THEN st := amt + bonus; ELSE g := amt + bonus; END CASE;
  UPDATE players SET food = LEAST(food + f, 999999999), timber = LEAST(timber + t, 999999999),
                     stone = LEAST(stone + st, 999999999), gold = LEAST(gold + g, 999999999), honor = honor + 10
   WHERE id = att.id;
  PERFORM cf_give_materials(att.id, mats);
  PERFORM cf_emit(att.id, 'GATHER', f + t + st + g);
  INSERT INTO battle_logs (realm_id, battle_type, attacker_id, attacker_name, attacker_alliance_id,
    defender_name, defender_kind, victory, attacker_power, march_id, loot_food, loot_timber, loot_stone, loot_gold)
  VALUES (m.realm_id, 'GATHER', att.id, att.username, att.alliance_id, CASE WHEN s.alliance_id IS NOT NULL THEN 'Alliance Mine' ELSE initcap(lower(s.resource)) || ' tile Lv ' || s.level END, 'RESOURCE',
    true, m.troop_power, m.id, f, t, st, g)
  RETURNING id INTO lid;
  UPDATE battle_logs SET details = details || jsonb_build_object('tile', jsonb_build_object('level', s.level, 'resource', s.resource,
      'gathered', amt, 'bonus', bonus, 'sweep', sweep, 'left', CASE WHEN sweep THEN 0 ELSE s.remaining - amt END, 'materials', mats))
   WHERE id = lid;
END $$;

CREATE OR REPLACE FUNCTION cf_resolve_monster_march(p_march uuid) RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE m marches; att players; s world_spawns; mr record; c record; v_atk numeric; weak text; share numeric;
        v_left jsonb; v_aw bigint := 0; mats jsonb := '{}'; spd jsonb := '{}'; f bigint := 0; t bigint := 0; lid uuid; hd jsonb := '{}';
BEGIN
  SELECT * INTO m FROM marches WHERE id = p_march AND status = 'MARCHING' FOR UPDATE SKIP LOCKED;
  IF NOT FOUND THEN RETURN; END IF;
  UPDATE marches SET status = 'COMPLETED', returns_at = now() WHERE id = m.id;
  SELECT * INTO att FROM players WHERE id = m.player_id FOR UPDATE;
  IF NOT FOUND THEN RETURN; END IF;
  SELECT * INTO s FROM world_spawns WHERE id::text = m.target_id AND kind = 'MONSTER' FOR UPDATE;
  IF NOT FOUND THEN   -- someone else got it first: home again, stamina back
    PERFORM cf_march_home(m, m.troops_json);
    PERFORM cf_refund_stamina(att.id, cf_hunt_stamina(att));
    RETURN;
  END IF;
  mr := cf_monster_row(s.level); weak := cf_monster_weak(s.level);
  share := cf_troop_power(jsonb_build_object(weak, cf_tq(m.troops_json, weak)))::numeric / GREATEST(cf_troop_power(m.troops_json), 1);
  v_atk := m.troop_power * (1 + 0.25 * share) * (1 + cf_tech_level(att.alliance_id, 'ATTACK') * 0.06);
  c := cf_combat(v_atk, s.power);
  v_left := cf_scale_troops(m.troops_json, 1 - c.att_loss);
  PERFORM cf_march_home(m, v_left);
  v_aw := cf_hospitalize(att.id, m.troops_json, v_left, 1.0);   -- PvE: every fallen troop is carried home wounded
  IF c.victory THEN
    PERFORM cf_emit(att.id, 'MONSTER', 1);
    f := mr.crate / 2; t := mr.crate - f;
    mats := cf_monster_materials(s.level); spd := jsonb_build_object(mr.sp_min::text, mr.sp_count);
    UPDATE players SET food = LEAST(food + f, 999999999), timber = LEAST(timber + t, 999999999),
           honor = honor + mr.xp, monster_level = GREATEST(monster_level, s.level)
     WHERE id = att.id;
    PERFORM cf_give_speedups(att.id, spd);
    PERFORM cf_give_materials(att.id, mats);
    hd := cf_monster_hero_drop(att.id, s.level);   -- tomes, medals, maybe a shard
    PERFORM cf_give_hero_xp(att.id, mr.xp);         -- leading heroes earn the same XP
    DELETE FROM world_spawns WHERE id = s.id;
  END IF;
  INSERT INTO battle_logs (realm_id, battle_type, attacker_id, attacker_name, attacker_alliance_id,
    defender_name, defender_kind, victory, attacker_power, defender_power, attacker_losses, loot_food, loot_timber, march_id)
  VALUES (m.realm_id, 'RAID', att.id, att.username, att.alliance_id, cf_monster_family(s.level) || ' Lv ' || s.level, 'MONSTER',
    c.victory, round(v_atk), s.power, cf_unit_count(m.troops_json) - cf_unit_count(v_left), f, t, m.id)
  RETURNING id INTO lid;
  UPDATE battle_logs SET details = details || jsonb_build_object('monster', jsonb_build_object('level', s.level, 'weak', weak,
      'weak_share', round(share, 3), 'xp', CASE WHEN c.victory THEN mr.xp ELSE 0 END, 'speedups', spd, 'materials', mats, 'wounded', v_aw, 'hero', hd))
   WHERE id = lid;
END $$;

CREATE OR REPLACE FUNCTION donate_alliance_tech(p_node text, p_pay text DEFAULT 'RES') RETURNS jsonb
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE me players := cf_me_for_update(); n text := upper(coalesce(p_node, '')); ch int; t alliance_tech; v_xp int; coins int; need bigint;
BEGIN
  IF me.alliance_id IS NULL THEN RAISE EXCEPTION 'Join an alliance first.'; END IF;
  IF NOT n = ANY (cf_atech_nodes()) THEN RAISE EXCEPTION 'Unknown alliance tech.'; END IF;
  ch := cf_donate_charges(me);
  IF ch < 1 THEN RAISE EXCEPTION 'No donations left: one comes back every 30 minutes.'; END IF;
  INSERT INTO alliance_tech (alliance_id, node) VALUES (me.alliance_id, n) ON CONFLICT DO NOTHING;
  SELECT * INTO t FROM alliance_tech WHERE alliance_id = me.alliance_id AND node = n FOR UPDATE;
  IF t.level >= cf_atech_max(n) THEN RAISE EXCEPTION 'That tech is maxed.'; END IF;
  need := cf_atech_need(n, t.level + 1);
  IF t.xp >= need THEN RAISE EXCEPTION 'That tech is full: an officer or the leader can research it now.'; END IF;
  IF upper(coalesce(p_pay, 'RES')) = 'GEMS' THEN
    PERFORM cf_spend_gems(me.id, 20); v_xp := 300; coins := 1800;
  ELSE
    IF me.food < 5000 OR me.timber < 5000 OR me.stone < 1000 THEN RAISE EXCEPTION 'A donation costs 5,000 Food, 5,000 Wood and 1,000 Stone.'; END IF;
    UPDATE players SET food = food - 5000, timber = timber - 5000, stone = stone - 1000 WHERE id = me.id;
    v_xp := 100; coins := 600;
  END IF;
  UPDATE players SET donate_charges = ch - 1, donate_at = CASE WHEN ch >= 20 THEN now() ELSE donate_at + make_interval(secs => 1800 * (ch - donate_charges)) END,
                     tech_given = tech_given + 1
   WHERE id = me.id;
  PERFORM cf_give_honor_coins(me.id, coins);
  PERFORM cf_emit(me.id, 'DONATE', 1);
  UPDATE alliance_tech SET xp = LEAST(xp + v_xp, need) WHERE alliance_id = me.alliance_id AND node = n RETURNING * INTO t;
  RETURN jsonb_build_object('xp', t.xp, 'need', need, 'coins', coins, 'charges', ch - 1);
END $$;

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
  cut := ceil(LEAST(GREATEST(60, left_s * 0.01) + cf_atech(t.id, 'BROTHERHOOD_HELPS'), left_s))::int;   -- + Brotherhood Helps (part 66)
  IF h.kind = 'BUILD' THEN UPDATE players SET build_ends_at = build_ends_at - make_interval(secs => cut) WHERE id = t.id;
  ELSE UPDATE players SET research_ends_at = research_ends_at - make_interval(secs => cut) WHERE id = t.id; END IF;
  UPDATE alliance_helps SET helpers = helpers || p_helper WHERE id = h.id;
  PERFORM cf_give_honor_coins(p_helper, 30);   -- 30 Honor Coins per help
  PERFORM cf_emit(p_helper, 'HELP', 1);
  RETURN cut;
END $$;

CREATE OR REPLACE FUNCTION fuse_materials(p_grade int, p_times int DEFAULT 1) RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE p players := cf_me_for_update(); g int := coalesce(p_grade, 0); n int := GREATEST(coalesce(p_times, 1), 1); have int;
BEGIN
  IF g NOT BETWEEN 1 AND 4 THEN RAISE EXCEPTION 'Fuse grades 1 to 4 into the next one up.'; END IF;
  have := coalesce((p.materials->>g::text)::int, 0);
  IF have < 4 * n THEN RAISE EXCEPTION 'You need % grade-% materials (you have %).', 4 * n, g, have; END IF;
  UPDATE players SET materials = materials || jsonb_build_object(g::text, have - 4 * n, (g + 1)::text, coalesce((materials->>(g + 1)::text)::int, 0) + n)
   WHERE id = p.id;
  PERFORM cf_emit(p.id, 'FORGE', n);
  SELECT * INTO p FROM players WHERE id = p.id;
  RETURN p;
END $$;
