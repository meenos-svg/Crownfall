-- ===== 59: Watchtower intel & early warning, War Frenzy, city siege (plunder, wall fires, zeroing) & the Royal Sanctuary =====
-- War Frenzy (15 min): sending scouts, attacking a castle or joining a rally on one breaks your Peace Shield,
--   blocks new shields until it ends and gives +5% ATK to all troops.
-- Scouting: costs 1,000 -> 25,000 Gold by the target's Castle level and travels at speed 450.
--   Blocked by a Peace Shield or an Anti-Scout Cloak. Scout score = your Watchtower x (1 + recon %);
--   anti-scout score = their Watchtower x (1 + recon % + Watchtower passive 1% a level).
--   Score more than 8 below theirs: the scouts fail (fog report) and they are warned. Otherwise
--   intel tier = your Watchtower - floor((their score - yours) / 2), 1..25.
-- Early warning: marches, rallies and scouts heading for your castle, with more revealed the taller your tower.
-- City siege: the battle uses the wall's current HP. A win plunders up to 30% of what lies above each
--   Storehouse cap, limited by the survivors' load; 15% of it burns (the attacker gets 85%).
--   A win sets the city on fire for 30 minutes (refreshed by each hit): the wall loses 100 HP a minute.
--   At 0 wall HP the castle is thrown to a random Outer Borderlands spot with its wall at 50%.
--   Out of combat you can repair 2,500 wall HP free every 30 minutes.
-- Royal Sanctuary: when a defending castle's hospital overflows, half of the overflow dead go to the Sanctuary
--   (kept 7 days). Each day, after 3 daily quests, revive up to a quarter of the pool for 30 Food + 30 Wood a troop.

ALTER TABLE players ADD COLUMN IF NOT EXISTS frenzy_until timestamptz;
ALTER TABLE players ADD COLUMN IF NOT EXISTS cloak_until timestamptz;
ALTER TABLE players ADD COLUMN IF NOT EXISTS wall_hp_cur numeric;          -- NULL = full
ALTER TABLE players ADD COLUMN IF NOT EXISTS wall_at timestamptz NOT NULL DEFAULT now();
ALTER TABLE players ADD COLUMN IF NOT EXISTS fire_until timestamptz;
ALTER TABLE players ADD COLUMN IF NOT EXISTS wall_repair_at timestamptz;
ALTER TABLE players ADD COLUMN IF NOT EXISTS sanctuary jsonb NOT NULL DEFAULT '{}'::jsonb;
ALTER TABLE players ADD COLUMN IF NOT EXISTS sanctuary_size bigint NOT NULL DEFAULT 0;
ALTER TABLE players ADD COLUMN IF NOT EXISTS sanctuary_until timestamptz;
ALTER TABLE players ADD COLUMN IF NOT EXISTS sanctuary_day date;

-- ===== 59a: War Frenzy =====
CREATE OR REPLACE FUNCTION cf_war_frenzy(p_id uuid) RETURNS void
LANGUAGE sql SECURITY DEFINER SET search_path = public AS $$
  UPDATE players SET frenzy_until = now() + interval '15 minutes', shield_until = NULL WHERE id = p_id
$$;
REVOKE ALL ON FUNCTION cf_war_frenzy(uuid) FROM PUBLIC, anon, authenticated;

CREATE OR REPLACE FUNCTION cf_frenzy_on_march() RETURNS trigger
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
BEGIN
  IF NEW.target_type = 'KINGDOM' AND NEW.march_type IN ('RAID', 'ATTACK') AND NEW.rally_id IS NULL THEN
    PERFORM cf_war_frenzy(NEW.player_id);
  END IF;
  RETURN NEW;
END $$;
DROP TRIGGER IF EXISTS trg_frenzy_march ON marches;
CREATE TRIGGER trg_frenzy_march AFTER INSERT ON marches FOR EACH ROW EXECUTE FUNCTION cf_frenzy_on_march();

CREATE OR REPLACE FUNCTION cf_frenzy_on_rally() RETURNS trigger
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
BEGIN
  IF (SELECT target_type FROM rallies WHERE id = NEW.rally_id) = 'KINGDOM' THEN PERFORM cf_war_frenzy(NEW.player_id); END IF;
  RETURN NEW;
END $$;
DROP TRIGGER IF EXISTS trg_frenzy_rally ON rally_participants;
CREATE TRIGGER trg_frenzy_rally AFTER INSERT ON rally_participants FOR EACH ROW EXECUTE FUNCTION cf_frenzy_on_rally();

-- ===== 59b: the wall: current HP, fires, repairs, zeroing =====
-- Current wall HP: the stored value, minus 100 a minute while the city burns.
CREATE OR REPLACE FUNCTION cf_wall_now(p players) RETURNS numeric
LANGUAGE sql STABLE AS $$
  SELECT GREATEST(0, LEAST(cf_wall_hp(p),
    coalesce(p.wall_hp_cur, cf_wall_hp(p))
    - CASE WHEN p.fire_until IS NULL OR p.fire_until <= p.wall_at THEN 0
           ELSE 100 * extract(epoch FROM LEAST(now(), p.fire_until) - p.wall_at) / 60 END))
$$;

-- A random open Outer Borderlands spot (map units), or NULL.
CREATE OR REPLACE FUNCTION cf_zone1_spot(p_realm text, OUT x int, OUT y int)
LANGUAGE plpgsql VOLATILE SECURITY DEFINER SET search_path = public AS $$
DECLARE s record;
BEGIN
  s := cf_spawn_spot(p_realm, 1);
  IF s.gx IS NOT NULL THEN x := cf_units_of(s.gx); y := cf_units_of(s.gy); END IF;
END $$;

-- Write the current wall HP down; at 0 the castle is thrown to the Outer Borderlands with its wall at 50%.
CREATE OR REPLACE FUNCTION cf_wall_settle(p_id uuid) RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE p players; cur numeric; spot record;
BEGIN
  SELECT * INTO p FROM players WHERE id = p_id FOR UPDATE;
  IF NOT FOUND THEN RETURN; END IF;
  cur := cf_wall_now(p);
  IF cur <= 0 THEN
    spot := cf_zone1_spot(p.home_realm_id);
    UPDATE players SET wall_hp_cur = round(cf_wall_hp(p) * 0.5), wall_at = now(), fire_until = NULL,
           pos_x = coalesce(spot.x, pos_x), pos_y = coalesce(spot.y, pos_y)
     WHERE id = p_id;
    IF p.alliance_id IS NOT NULL THEN
      PERFORM cf_system_message(p.alliance_id, left(format('%s''s wall burned down: the castle was driven to the Outer Borderlands.', p.username), 300));
    END IF;
  ELSE
    UPDATE players SET wall_hp_cur = CASE WHEN cur >= cf_wall_hp(p) THEN NULL ELSE cur END, wall_at = now(),
           fire_until = CASE WHEN fire_until <= now() THEN NULL ELSE fire_until END
     WHERE id = p_id;
  END IF;
END $$;

-- After a city battle: the wall keeps the damage it took, and a win sets the city burning for 30 minutes.
CREATE OR REPLACE FUNCTION cf_wall_after_battle(p_id uuid, p_wall_after numeric, p_attacker_won boolean) RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
BEGIN
  PERFORM cf_wall_settle(p_id);   -- burn up to now first
  UPDATE players SET wall_hp_cur = GREATEST(0, LEAST(coalesce(wall_hp_cur, cf_wall_hp(players)), coalesce(p_wall_after, cf_wall_hp(players)))),
         wall_at = now(),
         fire_until = CASE WHEN p_attacker_won THEN now() + interval '30 minutes' ELSE fire_until END
   WHERE id = p_id;
  IF (SELECT wall_hp_cur FROM players WHERE id = p_id) <= 0 THEN PERFORM cf_wall_settle(p_id); END IF;
END $$;

-- Burning walls: settle the ones that burned down. Runs with the battle resolver.
CREATE OR REPLACE FUNCTION cf_fire_tick() RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE r record;
BEGIN
  FOR r IN SELECT id FROM players WHERE fire_until IS NOT NULL AND wall_at < fire_until AND cf_wall_now(players) <= 0 LIMIT 50 LOOP
    PERFORM cf_wall_settle(r.id);
  END LOOP;
  -- fires that went out: write the wall down once
  FOR r IN SELECT id FROM players WHERE fire_until IS NOT NULL AND fire_until <= now() LIMIT 100 LOOP
    PERFORM cf_wall_settle(r.id);
  END LOOP;
END $$;
REVOKE ALL ON FUNCTION cf_wall_settle(uuid), cf_wall_after_battle(uuid, numeric, boolean), cf_fire_tick(), cf_zone1_spot(text)
  FROM PUBLIC, anon, authenticated;

-- Free repair: +2,500 wall HP every 30 minutes while the city is not burning.
CREATE OR REPLACE FUNCTION repair_wall() RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE me players := cf_me_for_update();
BEGIN
  IF me.fire_until IS NOT NULL AND me.fire_until > now() THEN RAISE EXCEPTION 'Your city is still burning.'; END IF;
  IF me.wall_repair_at IS NOT NULL AND me.wall_repair_at > now() - interval '30 minutes' THEN
    RAISE EXCEPTION 'Masons are resting: next repair in % min.', ceil(extract(epoch FROM me.wall_repair_at + interval '30 minutes' - now()) / 60);
  END IF;
  PERFORM cf_wall_settle(me.id);
  SELECT * INTO me FROM players WHERE id = me.id;
  IF me.wall_hp_cur IS NULL THEN RAISE EXCEPTION 'Your wall is already whole.'; END IF;
  UPDATE players SET wall_hp_cur = CASE WHEN wall_hp_cur + 2500 >= cf_wall_hp(players) THEN NULL ELSE wall_hp_cur + 2500 END,
         wall_at = now(), wall_repair_at = now()
   WHERE id = me.id RETURNING * INTO me;
  RETURN me;
END $$;
REVOKE ALL ON FUNCTION repair_wall() FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION repair_wall() TO authenticated;

-- ===== 59c: plunder and the Royal Sanctuary =====
-- Plunder: 30% of what lies above each Storehouse cap, scaled down to the survivors' load. Returns what the
-- defender loses; the attacker receives 85% of it (15% burns in the fires).
CREATE OR REPLACE FUNCTION cf_plunder(def players, p_load numeric, OUT food bigint, OUT timber bigint, OUT stone bigint, OUT gold bigint)
LANGUAGE plpgsql STABLE SECURITY DEFINER SET search_path = public AS $$
DECLARE bf numeric; bt numeric; bs numeric; bg numeric; tot numeric; sc numeric;
BEGIN
  bf := GREATEST(def.food - cf_vault_safe(def, 'food'), 0) * 0.30;
  bt := GREATEST(def.timber - cf_vault_safe(def, 'timber'), 0) * 0.30;
  bs := GREATEST(def.stone - cf_vault_safe(def, 'stone'), 0) * 0.30;
  bg := GREATEST(def.gold - cf_vault_safe(def, 'gold'), 0) * 0.30;
  tot := bf + bt + bs + bg;
  sc := CASE WHEN tot <= 0 THEN 0 ELSE LEAST(1, GREATEST(p_load, 0) / tot) END;
  food := floor(bf * sc); timber := floor(bt * sc); stone := floor(bs * sc); gold := floor(bg * sc);
END $$;
REVOKE ALL ON FUNCTION cf_plunder(players, numeric) FROM PUBLIC, anon, authenticated;

-- Half of the defenders who should have been wounded but found no bed go to the Sanctuary. Call before cf_hospitalize.
CREATE OR REPLACE FUNCTION cf_sanctuary_overflow(p_player uuid, p_before jsonb, p_after jsonb, p_frac numeric) RETURNS bigint
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE pl players; k text; lost bigint; want jsonb := '{}'::jsonb; total bigint := 0; free bigint; over bigint; add jsonb;
BEGIN
  SELECT * INTO pl FROM players WHERE id = p_player;
  IF NOT FOUND THEN RETURN 0; END IF;
  FOREACH k IN ARRAY cf_troop_keys() LOOP
    lost := floor(GREATEST(cf_tq(p_before, k) - cf_tq(p_after, k), 0) * p_frac);
    IF lost > 0 THEN want := want || jsonb_build_object(k, lost); total := total + lost; END IF;
  END LOOP;
  free := GREATEST(cf_player_beds(pl) - cf_unit_count(pl.wounded) - cf_unit_count(pl.heal_troops), 0);
  over := GREATEST(total - free, 0);
  IF over <= 0 THEN RETURN 0; END IF;
  add := cf_scale_troops(want, over * 0.5 / total);
  IF cf_unit_count(add) <= 0 THEN RETURN 0; END IF;
  UPDATE players SET sanctuary = cf_add_troops(CASE WHEN sanctuary_until IS NULL OR sanctuary_until < now() THEN '{}'::jsonb ELSE sanctuary END, add),
         sanctuary_size = cf_unit_count(cf_add_troops(CASE WHEN sanctuary_until IS NULL OR sanctuary_until < now() THEN '{}'::jsonb ELSE sanctuary END, add)),
         sanctuary_until = now() + interval '7 days'
   WHERE id = p_player;
  RETURN cf_unit_count(add);
END $$;
REVOKE ALL ON FUNCTION cf_sanctuary_overflow(uuid, jsonb, jsonb, numeric) FROM PUBLIC, anon, authenticated;

CREATE OR REPLACE FUNCTION cf_sub_troops(a jsonb, b jsonb) RETURNS jsonb
LANGUAGE sql IMMUTABLE AS $$
  SELECT coalesce(jsonb_object_agg(k, GREATEST(cf_tq(a, k) - cf_tq(b, k), 0)) FILTER (WHERE cf_tq(a, k) - cf_tq(b, k) > 0), '{}'::jsonb)
    FROM unnest(cf_troop_keys()) k
$$;

-- Daily quests claimed today (the daily chest doesn't count).
CREATE OR REPLACE FUNCTION cf_quests_done_today(p players) RETURNS int
LANGUAGE sql STABLE AS $$
  SELECT CASE WHEN p.daily_day = cf_today()
    THEN (SELECT count(*) FROM jsonb_array_elements_text(coalesce(p.daily_claimed, '[]'::jsonb)) e WHERE e <> 'CHEST')::int ELSE 0 END
$$;

-- Revive from the Sanctuary: once a day after 3 daily quests, up to a quarter of the pool, 30 Food + 30 Wood a troop.
CREATE OR REPLACE FUNCTION revive_sanctuary() RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE me players := cf_me_for_update(); pool bigint; n bigint; take jsonb; cost bigint;
BEGIN
  IF me.sanctuary_until IS NULL OR me.sanctuary_until < now() OR cf_unit_count(me.sanctuary) = 0 THEN
    RAISE EXCEPTION 'The Sanctuary is empty.';
  END IF;
  IF me.sanctuary_day = current_date THEN RAISE EXCEPTION 'You already revived troops today.'; END IF;
  IF cf_quests_done_today(me) < 3 THEN
    RAISE EXCEPTION 'Finish 3 daily quests first (% done).', cf_quests_done_today(me);
  END IF;
  pool := cf_unit_count(me.sanctuary);
  n := LEAST(pool, GREATEST(ceil(me.sanctuary_size * 0.25), 1));
  n := LEAST(n, floor(me.food / 30), floor(me.timber / 30));
  IF n <= 0 THEN RAISE EXCEPTION 'The tribute is 30 Food and 30 Wood a troop.'; END IF;
  take := cf_scale_troops(me.sanctuary, n::numeric / pool);
  cost := cf_unit_count(take) * 30;
  UPDATE players SET sanctuary = cf_sub_troops(sanctuary, take), food = food - cost, timber = timber - cost, sanctuary_day = current_date
   WHERE id = me.id;
  PERFORM cf_return_troops(me.id, take);
  SELECT * INTO me FROM players WHERE id = me.id;
  RETURN me;
END $$;
REVOKE ALL ON FUNCTION revive_sanctuary() FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION revive_sanctuary() TO authenticated;

-- ===== 59d: scouting =====
CREATE TABLE IF NOT EXISTS scout_missions (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  scout_id uuid NOT NULL REFERENCES players(id) ON DELETE CASCADE,
  target_id uuid NOT NULL REFERENCES players(id) ON DELETE CASCADE,
  start_x int NOT NULL, start_y int NOT NULL,
  departed_at timestamptz NOT NULL DEFAULT now(),
  arrives_at timestamptz NOT NULL,
  status text NOT NULL DEFAULT 'OUT' CHECK (status IN ('OUT', 'DONE'))
);
CREATE INDEX IF NOT EXISTS scout_missions_due ON scout_missions (arrives_at) WHERE status = 'OUT';
CREATE INDEX IF NOT EXISTS scout_missions_target ON scout_missions (target_id) WHERE status = 'OUT';
ALTER TABLE scout_missions ENABLE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS "own scout missions" ON scout_missions;
CREATE POLICY "own scout missions" ON scout_missions FOR SELECT TO authenticated USING (scout_id = auth.uid());
GRANT SELECT ON scout_missions TO authenticated;

-- 1,000 Gold at Castle 1 .. 25,000 at Castle 25.
CREATE OR REPLACE FUNCTION cf_scout_cost(p_keep int) RETURNS int
LANGUAGE sql IMMUTABLE AS $$ SELECT 1000 * LEAST(GREATEST(coalesce(p_keep, 1), 1), 25) $$;

CREATE OR REPLACE FUNCTION cf_scout_score(p players) RETURNS numeric
LANGUAGE sql STABLE AS $$ SELECT p.watchtower_level * (1 + cf_rstat(p.research, 'recon') / 100) $$;
CREATE OR REPLACE FUNCTION cf_antiscout_score(p players) RETURNS numeric
LANGUAGE sql STABLE AS $$ SELECT p.watchtower_level * (1 + cf_rstat(p.research, 'recon') / 100 + p.watchtower_level / 100.0) $$;

-- Send scouts: they travel at speed 450 and report on arrival.
CREATE OR REPLACE FUNCTION scout_castle(p_target uuid) RETURNS uuid
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE p players := cf_me_for_update(); t players; cost int; secs int; mid uuid;
BEGIN
  SELECT * INTO t FROM players WHERE id = p_target;
  IF NOT FOUND THEN RAISE EXCEPTION 'That castle no longer exists.'; END IF;
  IF t.id = p.id THEN RAISE EXCEPTION 'You cannot scout your own castle.'; END IF;
  IF p.alliance_id IS NOT NULL AND t.alliance_id = p.alliance_id THEN RAISE EXCEPTION 'That lord is in your alliance.'; END IF;
  IF t.shield_until IS NOT NULL AND t.shield_until > now() THEN RAISE EXCEPTION 'A Peace Shield hides that castle from your scouts.'; END IF;
  IF t.cloak_until IS NOT NULL AND t.cloak_until > now() THEN RAISE EXCEPTION 'An Anti-Scout Cloak hides that castle.'; END IF;
  cost := cf_scout_cost(t.keep_level);
  IF p.gold < cost THEN RAISE EXCEPTION 'Scouting costs % Gold.', cost; END IF;
  -- tiles / (450 x (1 + march speed) x 0.01)
  secs := GREATEST(ceil(sqrt(power(t.pos_x - p.pos_x, 2) + power(t.pos_y - p.pos_y, 2)) * 3 / 7.0
          / (450 * (1 + coalesce((cf_stat_snapshot(p)->>'march_speed')::numeric, 0) / 100) * 0.01))::int, 3);
  UPDATE players SET gold = gold - cost WHERE id = p.id;
  INSERT INTO scout_missions (scout_id, target_id, start_x, start_y, arrives_at)
  VALUES (p.id, t.id, p.pos_x, p.pos_y, now() + make_interval(secs => secs)) RETURNING id INTO mid;
  PERFORM cf_war_frenzy(p.id);
  RETURN mid;
END $$;
REVOKE ALL ON FUNCTION scout_castle(uuid) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION scout_castle(uuid) TO authenticated;

-- +/- p_band random fuzz, rounded like cf_rough.
CREATE OR REPLACE FUNCTION cf_fuzz(v numeric, p_band numeric) RETURNS bigint
LANGUAGE sql VOLATILE AS $$ SELECT cf_rough(round(v * (1 - p_band + random() * 2 * p_band))::bigint) $$;

-- What the scouts see at an intel tier.
CREATE OR REPLACE FUNCTION cf_scout_intel(t players, lv int) RETURNS jsonb
LANGUAGE plpgsql VOLATILE SECURITY DEFINER SET search_path = public AS $$
DECLARE r jsonb; tr jsonb; tag text; traps bigint; emb jsonb; snap jsonb;
BEGIN
  SELECT a.tag INTO tag FROM alliances a WHERE a.id = t.alliance_id;
  tr := cf_player_troops(t); traps := cf_traps_total(t.traps); emb := cf_embassy_troops(t.id);
  r := jsonb_build_object('keep', t.keep_level, 'power', t.power, 'tag', coalesce(tag, ''), 'x', t.pos_x, 'y', t.pos_y, 'bot', t.is_bot,
    -- Lv 1-3: what can be plundered (above the Storehouse)
    'exact_res', true, 'res', jsonb_build_object(
      'food', GREATEST(t.food - cf_vault_safe(t, 'food'), 0), 'timber', GREATEST(t.timber - cf_vault_safe(t, 'timber'), 0),
      'stone', GREATEST(t.stone - cf_vault_safe(t, 'stone'), 0), 'gold', GREATEST(t.gold - cf_vault_safe(t, 'gold'), 0)));
  IF lv >= 4 THEN   -- rough defenders and traps (+/- 25%)
    r := r || jsonb_build_object('army', cf_fuzz(cf_unit_count(tr) + cf_unit_count(emb), 0.25), 'traps_total', cf_fuzz(traps, 0.25));
  END IF;
  IF lv >= 8 THEN   -- wall, trap classes, garrison heroes
    r := r || jsonb_build_object('wall', jsonb_build_object('hp', round(cf_wall_now(t)), 'max', round(cf_wall_hp(t)), 'level', t.wall_level),
      'trap_classes', (SELECT coalesce(jsonb_agg(e.key), '[]'::jsonb) FROM jsonb_each_text(coalesce(t.traps, '{}'::jsonb)) e WHERE e.value::bigint > 0),
      'heroes', (SELECT coalesce(jsonb_agg(d.name), '[]'::jsonb) FROM hero_defs d WHERE d.key = ANY (t.march_heroes[1:cf_hero_slots(t.keep_level)])));
  END IF;
  IF lv >= 12 THEN   -- troops by class (rough until 16)
    r := r || jsonb_build_object('exact_troops', lv >= 16, 'troops',
      (SELECT jsonb_object_agg(k, CASE WHEN lv >= 16 THEN cf_tq(tr, k) ELSE cf_rough(cf_tq(tr, k)) END) FROM unnest(cf_troop_keys()) k));
  END IF;
  IF lv >= 16 THEN   -- exact counts with tiers, traps, reinforcements
    r := r || jsonb_build_object('army', cf_unit_count(tr) + cf_unit_count(emb), 'tiers', coalesce(t.troop_tiers, '{}'::jsonb),
      'traps', coalesce(t.traps, '{}'::jsonb), 'traps_total', traps, 'reinforcements', cf_unit_count(emb));
  END IF;
  IF lv >= 20 THEN   -- hospital and war buffs
    r := r || jsonb_build_object('wounded', cf_unit_count(t.wounded) + cf_unit_count(t.heal_troops),
      'buffs', jsonb_build_object('frenzy', t.frenzy_until IS NOT NULL AND t.frenzy_until > now()));
  END IF;
  IF lv >= 24 THEN   -- full ledger: final ATK / DEF / HP % by class
    snap := cf_stat_snapshot(t, 'KINGDOM', false, true);
    r := r || jsonb_build_object('ledger', (SELECT jsonb_object_agg(k, jsonb_build_object('atk', snap->('atk_' || k), 'def', snap->('def_' || k), 'hp', snap->('hp_' || k)))
                                              FROM unnest(cf_troop_keys()) k));
  END IF;
  RETURN r;
END $$;
REVOKE ALL ON FUNCTION cf_scout_intel(players, int) FROM PUBLIC, anon, authenticated;

-- Scouts arrive: score vs anti-score decides failure or the intel tier.
CREATE OR REPLACE FUNCTION cf_resolve_scout(p_mission uuid) RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE s scout_missions; p players; t players; a numeric; d numeric; lv int; r jsonb;
BEGIN
  SELECT * INTO s FROM scout_missions WHERE id = p_mission AND status = 'OUT' FOR UPDATE SKIP LOCKED;
  IF NOT FOUND THEN RETURN; END IF;
  UPDATE scout_missions SET status = 'DONE' WHERE id = s.id;
  SELECT * INTO p FROM players WHERE id = s.scout_id;
  SELECT * INTO t FROM players WHERE id = s.target_id;
  IF p.id IS NULL OR t.id IS NULL THEN RETURN; END IF;
  a := cf_scout_score(p); d := cf_antiscout_score(t);
  IF (t.shield_until IS NOT NULL AND t.shield_until > now()) OR (t.cloak_until IS NOT NULL AND t.cloak_until > now()) THEN
    r := jsonb_build_object('failed', true, 'why', 'shielded', 'x', t.pos_x, 'y', t.pos_y); lv := 0;
  ELSIF a < d - 8 THEN
    r := jsonb_build_object('failed', true, 'why', 'caught', 'x', t.pos_x, 'y', t.pos_y, 'score', round(a, 1), 'anti', round(d, 1)); lv := 0;
    IF t.alliance_id IS NOT NULL THEN
      PERFORM cf_system_message(t.alliance_id, left(format('%s''s lookouts caught scouts from %s.', t.username, p.username), 300));
    END IF;
  ELSE
    lv := LEAST(25, GREATEST(1, p.watchtower_level - GREATEST(0, floor((d - a) / 2))::int));
    r := cf_scout_intel(t, lv) || jsonb_build_object('score', round(a, 1), 'anti', round(d, 1));
  END IF;
  INSERT INTO scout_reports (scout_id, scout_name, target_id, target_name, intel_level, report)
  VALUES (p.id, p.username, t.id, t.username, lv, r);
  DELETE FROM scout_reports WHERE scout_id = p.id AND id NOT IN
    (SELECT id FROM scout_reports WHERE scout_id = p.id ORDER BY created_at DESC LIMIT 30);
END $$;
REVOKE ALL ON FUNCTION cf_resolve_scout(uuid) FROM PUBLIC, anon, authenticated;

-- ===== 59e: early warning =====
-- Everything heading for my castle, revealed by my Watchtower:
--   1-3 origin & arrival   4-7 lord & alliance   8-11 kind (solo / scout / reinforce / rally)
--   12-15 size (+/- 15%)   16-19 heroes & troop classes   20-23 exact troops & tiers
--   24-25 their gear grades, hero stars and ATK / DEF / HP %
CREATE OR REPLACE FUNCTION my_incoming() RETURNS jsonb
LANGUAGE plpgsql STABLE SECURITY DEFINER SET search_path = public AS $$
DECLARE me players; wt int; out jsonb := '[]'::jsonb; rec record; src players; e jsonb; tag text; snap jsonb; n bigint;
BEGIN
  SELECT * INTO me FROM players WHERE id = auth.uid();
  IF NOT FOUND THEN RETURN out; END IF;
  wt := me.watchtower_level;
  FOR rec IN
    SELECT m.id, m.player_id AS who, m.start_x AS x, m.start_y AS y, m.arrives_at,
           CASE WHEN m.march_type = 'REINFORCE' THEN 'REINFORCE' ELSE 'SOLO' END AS kind, m.troops_json AS troops
      FROM marches m WHERE m.target_type = 'KINGDOM' AND m.target_id = me.id::text AND m.status = 'MARCHING' AND m.rally_id IS NULL
    UNION ALL
    SELECT r.id, r.leader_id, (SELECT pos_x FROM players WHERE id = r.leader_id), (SELECT pos_y FROM players WHERE id = r.leader_id),
           coalesce(r.arrives_at, r.launch_at), 'RALLY',
           (SELECT coalesce(jsonb_object_agg(k, v), '{}'::jsonb) FROM (SELECT k, sum(cf_tq(rp.troops_json, k)) v FROM rally_participants rp, unnest(cf_troop_keys()) k
              WHERE rp.rally_id = r.id GROUP BY k) q)
      FROM rallies r WHERE r.target_type = 'KINGDOM' AND r.target_id = me.id::text AND r.status IN ('GATHERING', 'MARCHING')
    UNION ALL
    SELECT s.id, s.scout_id, s.start_x, s.start_y, s.arrives_at, 'SCOUT', '{}'::jsonb
      FROM scout_missions s WHERE s.target_id = me.id AND s.status = 'OUT'
  LOOP
    e := jsonb_build_object('id', rec.id, 'x', rec.x, 'y', rec.y, 'arrives_at', rec.arrives_at, 'level', wt);
    SELECT * INTO src FROM players WHERE id = rec.who;
    IF wt >= 4 THEN
      SELECT a.tag INTO tag FROM alliances a WHERE a.id = src.alliance_id;
      e := e || jsonb_build_object('lord', src.username, 'tag', coalesce(tag, ''));
    END IF;
    IF wt >= 8 THEN e := e || jsonb_build_object('kind', rec.kind); END IF;
    n := cf_unit_count(rec.troops);
    IF wt >= 12 AND rec.kind <> 'SCOUT' THEN
      e := e || jsonb_build_object('size', cf_rough(round(n * (0.85 + (abs(hashtext(rec.id::text)) % 31) / 100.0))::bigint));
    END IF;
    IF wt >= 16 AND rec.kind <> 'SCOUT' THEN
      e := e || jsonb_build_object('heroes', (SELECT coalesce(jsonb_agg(d.name), '[]'::jsonb) FROM hero_defs d WHERE d.key = ANY (src.march_heroes[1:cf_hero_slots(src.keep_level)])),
        'classes', (SELECT coalesce(jsonb_agg(k), '[]'::jsonb) FROM unnest(cf_troop_keys()) k WHERE cf_tq(rec.troops, k) > 0));
    END IF;
    IF wt >= 20 AND rec.kind <> 'SCOUT' THEN
      e := e || jsonb_build_object('size', n, 'troops', rec.troops, 'tiers', coalesce(src.troop_tiers, '{}'::jsonb));
    END IF;
    IF wt >= 24 THEN
      snap := cf_stat_snapshot(src);
      e := e || jsonb_build_object('gear', coalesce(src.gear, '{}'::jsonb),
        'hero_stars', (SELECT coalesce(jsonb_object_agg(d.name, h.stars), '{}'::jsonb) FROM player_heroes h JOIN hero_defs d ON d.key = h.hero_key
                        WHERE h.player_id = src.id AND h.hero_key = ANY (src.march_heroes[1:cf_hero_slots(src.keep_level)])),
        'stats', jsonb_build_object('atk', round((snap->>'atk_infantry')::numeric, 1), 'def', round((snap->>'def_infantry')::numeric, 1),
                                    'hp', round((snap->>'hp_infantry')::numeric, 1)));
    END IF;
    out := out || e;
  END LOOP;
  RETURN out;
END $$;
REVOKE ALL ON FUNCTION my_incoming() FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION my_incoming() TO authenticated;

-- ===== 59f: shields wait for War Frenzy; frenzy gives +5% ATK =====
CREATE OR REPLACE FUNCTION activate_shield(p_hours int) RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE
  p players := cf_me_for_update();
  v_gold bigint := 0; v_glass int := 0;
  v_from timestamptz; v_end timestamptz;
BEGIN
  IF (SELECT frenzy_until FROM players WHERE id = auth.uid()) > now() THEN
    RAISE EXCEPTION 'War Frenzy: no Peace Shield until % min after your last scout or attack.',
      ceil(extract(epoch FROM (SELECT frenzy_until FROM players WHERE id = auth.uid()) - now()) / 60);
  END IF;
  CASE p_hours
    WHEN 8  THEN v_gold := 10000;
    WHEN 24 THEN v_gold := 25000;
    WHEN 72 THEN v_glass := 3;
    ELSE RAISE EXCEPTION 'Choose an 8-hour, 24-hour or 3-day shield.';
  END CASE;
  v_from := GREATEST(coalesce(p.shield_until, now()), now());
  v_end := v_from + make_interval(hours => p_hours);
  IF v_end > now() + interval '30 days' THEN
    RAISE EXCEPTION 'Shields stack up to 30 days. You have % left.', to_char(v_from - now(), 'DD"d" HH24"h"');
  END IF;
  IF p.gold < v_gold THEN RAISE EXCEPTION 'Need % Gold for this shield.', v_gold; END IF;
  IF p.speedups < v_glass THEN RAISE EXCEPTION 'Need % hourglasses for this shield.', v_glass; END IF;
  UPDATE players SET gold = gold - v_gold, speedups = speedups - v_glass, shield_until = v_end
   WHERE id = p.id RETURNING * INTO p;
  RETURN p;
END $$;

CREATE OR REPLACE FUNCTION cf_stat_snapshot(p players, p_target text DEFAULT 'KINGDOM', p_rally boolean DEFAULT false, p_home boolean DEFAULT false)
RETURNS jsonb LANGUAGE plpgsql STABLE SECURITY DEFINER SET search_path = public AS $$
DECLARE
  r jsonb := coalesce(p.research, '{}'::jsonb); g jsonb := coalesce(p.gear_stats, '{}'::jsonb); t jsonb := coalesce(p.talents, '{}'::jsonb);
  b jsonb; cap jsonb; tot jsonb := '{}'::jsonb; k text; atk0 numeric; def0 numeric; hp0 numeric; heroes numeric := 0; hb jsonb;
BEGIN
  hb := cf_hero_bonus(p, p_home);   -- the leading heroes (part 58)
  -- Lv 25 resource plots: Sawmill +1.5% ranged & siege DEF, Quarry +1.5% infantry & trap HP, Gold Mine +1.5% cavalry & mage ATK
  cap := jsonb_build_object(
    'def_archers', CASE WHEN p.lumber_level >= 25 THEN 1.5 ELSE 0 END, 'def_siege', CASE WHEN p.lumber_level >= 25 THEN 1.5 ELSE 0 END,
    'hp_infantry', CASE WHEN p.quarry_level >= 25 THEN 1.5 ELSE 0 END, 'trap_hp', CASE WHEN p.quarry_level >= 25 THEN 1.5 ELSE 0 END,
    'atk_cavalry', CASE WHEN p.mint_level >= 25 THEN 1.5 ELSE 0 END, 'atk_mages', CASE WHEN p.mint_level >= 25 THEN 1.5 ELSE 0 END);
  atk0 := cf_parts_sum(cf_atk_parts(p, p_target)) + cf_rstat(r, 'atk_global')
          + CASE WHEN p.frenzy_until > now() THEN 5 ELSE 0 END;   -- War Frenzy (part 59)                      -- research, talents, gear, title, VIP, alliance
  def0 := cf_parts_sum(cf_def_parts(p)) + cf_rstat(r, 'def_global');
  hp0  := cf_lord_level(p.honor) + CASE WHEN p_home THEN p.keep_level ELSE 0 END                    -- building passive: the Keep guards its own
          + cf_rstat(r, 'hp_global') + cf_gear_stat(g, 'hp_all') + cf_talent_pct(t, 'VITALITY') + heroes;
  b := jsonb_build_object('atk', atk0 + heroes, 'def', def0 + heroes, 'hp', hp0,
    'dealt', CASE WHEN p_rally THEN 18 ELSE 0 END + cf_rstat(r, 'dealt'),
    'red', cf_rstat(r, 'red'),
    'pierce', cf_rstat(r, 'pierce') + cf_gear_stat(g, 'lethality'),
    'charge', cf_rstat(r, 'charge'), 'breach', cf_rstat(r, 'breach'),
    'trap_hp', cf_rstat(r, 'trap_hp') + (cap->>'trap_hp')::numeric, 'hp_infantry', (cap->>'hp_infantry')::numeric, 'wall_buff', p.wall_level * 3,
    'hp_mages', cf_rstat(r, 'hp_mages'), 'pierce_mages', cf_rstat(r, 'pierce_mages'), 'dealt_mages', cf_rstat(r, 'spell'), 'skill_names', coalesce(hb->'names', '[]'::jsonb));
  FOREACH k IN ARRAY cf_troop_keys() LOOP
    b := b || jsonb_build_object('atk_' || k, cf_rstat(r, 'atk_' || k) + cf_gear_stat(g, 'atk_' || k) + coalesce((cap->>('atk_' || k))::numeric, 0)
                                                + coalesce((hb->>('atk_' || k))::numeric, 0),
                                 'def_' || k, cf_rstat(r, 'def_' || k) + cf_gear_stat(g, 'def_' || k) + coalesce((cap->>('def_' || k))::numeric, 0)
                                                + coalesce((hb->>('def_' || k))::numeric, 0),
                                 'hp_' || k, coalesce((b->>('hp_' || k))::numeric, 0) + coalesce((hb->>('hp_' || k))::numeric, 0),
                                 'dealt_' || k, coalesce((b->>('dealt_' || k))::numeric, 0) + coalesce((hb->>('dealt_' || k))::numeric, 0),
                                 'skill_' || k, coalesce((hb->>('skill_' || k))::numeric, 0));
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
    'march_cap', cf_march_base(p.keep_level) + cf_rstat(r, 'march_cap') + cf_talent_pct(t, 'MARSHAL') + coalesce((hb->>'march_cap')::numeric, 0),
    'rally_cap', cf_rally_base(p.alliance_hall_level) + cf_rstat(r, 'rally_cap'),
    'reinforce_cap', cf_embassy_cap(p), 'helps', cf_max_helps(p.embassy_level), 'hero_slots', cf_hero_slots(p.keep_level),
    'watch', p.watchtower_level, 'upkeep', CASE WHEN p.farm_level >= 25 THEN -2 ELSE 0 END, 'free_finish', cf_free_finish_secs(p),
    'trap_cap', cf_player_trap_cap(p), 'wall_hp', cf_wall_hp(p),
    'gather_food', cf_rstat(r, 'gather_food') + cf_talent_pct(t, 'STEWARDS') + cf_gear_stat(g, 'gather_speed') + coalesce((hb->>'gather')::numeric, 0),
    'gather_timber', cf_rstat(r, 'gather_timber') + cf_talent_pct(t, 'STEWARDS') + cf_gear_stat(g, 'gather_speed') + coalesce((hb->>'gather')::numeric, 0),
    'gather_stone', cf_rstat(r, 'gather_stone') + cf_talent_pct(t, 'STEWARDS') + cf_gear_stat(g, 'gather_speed') + coalesce((hb->>'gather')::numeric, 0),
    'gather_gold', cf_rstat(r, 'gather_gold') + cf_talent_pct(t, 'STEWARDS') + cf_gear_stat(g, 'gather_speed') + coalesce((hb->>'gather')::numeric, 0),
    'production', cf_rstat(r, 'food_yield') + cf_talent_pct(t, 'STEWARDS'),
    'trap_atk', cf_gear_stat(g, 'trap_atk'), 'lethality', cf_rstat(r, 'pierce') + cf_gear_stat(g, 'lethality'),
    'beds', cf_player_beds(p), 'lord_level', cf_lord_level(p.honor), 'heroes', cf_heroes_power(p.id), 'frenzy', p.frenzy_until > now(), 'hero_bonus', hb, 'gear_power', cf_gear_stat(g, 'power'));
END $$;

-- ===== 59g: city battles: current wall, plunder bite & war tax, fires, Sanctuary =====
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
  v_sim jsonb; v_ab jsonb; v_db jsonb; v_before jsonb; pl record;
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
                         cf_wall_now(def), def.traps, cf_trap_buff(def), hashtext(m.id::text));
  v_edge := cf_counter_edge(m.troops_json, v_before);   -- shown as army mix
  v_atk := (v_sim->>'att_str')::numeric; v_def := (v_sim->>'def_str')::numeric; v_tp := (v_sim->>'trap_kills')::numeric;
  v_left := cf_sim_back(m.troops_json, v_sim->'att_left', 0);
  v_def_left := cf_sim_back(v_before, v_sim->'def_left', 0);
  SELECT (v_sim->>'victory')::boolean AS victory, 1 - cf_unit_count(v_left)::numeric / GREATEST(cf_unit_count(m.troops_json), 1) AS att_loss,
         0::numeric AS def_loss INTO c;
  v_def_losses := cf_unit_count(v_before) - cf_unit_count(v_def_left);
  v_own_left := cf_embassy_split(def.id, v_own, v_before, v_def_left);
  PERFORM cf_sanctuary_overflow(def.id, v_own, v_own_left, 0.85);   -- half the overflow goes to the Royal Sanctuary
  v_dw := cf_hospitalize(def.id, v_own, v_own_left, 0.85);   -- defenders mostly survive, wounded
  v_tl := cf_traps_total(def.traps) - cf_traps_total(v_sim->'traps_left');
  v_sim := v_sim || jsonb_build_object('wall_state', cf_trap_aftermath(def, v_sim));   -- auto-repair, broken pool, repair quote

  IF c.victory THEN
    -- part 59: 30% of what lies above each Storehouse cap, up to the survivors' load
    SELECT * INTO pl FROM cf_plunder(def, cf_army_load(v_left, att.troop_tiers) * (1 + cf_rstat(att.research, 'load') / 100));
    lf := pl.food; lt := pl.timber; ls := pl.stone; lg := pl.gold;
  END IF;

  UPDATE players SET infantry = cf_tq(v_own_left,'infantry'), cavalry = cf_tq(v_own_left,'cavalry'),
                     archers = cf_tq(v_own_left,'archers'), siege = cf_tq(v_own_left,'siege'),
                     pikemen = cf_tq(v_own_left,'pikemen'), mages = cf_tq(v_own_left,'mages'),
                     food = food - lf, timber = timber - lt, stone = stone - ls, gold = gold - lg,
                     honor = honor + CASE WHEN c.victory THEN 0 ELSE 60 END
   WHERE id = def.id;
  PERFORM cf_wall_after_battle(def.id, (v_sim->>'wall_after')::numeric, c.victory);   -- damage stays; a win sets the city burning
  PERFORM cf_march_home(m, v_left);
  v_aw := cf_hospitalize(att.id, m.troops_json, v_left, 0.6);   -- most of the badly wounded are carried home
  lf := floor(lf * 0.85); lt := floor(lt * 0.85); ls := floor(ls * 0.85); lg := floor(lg * 0.85);   -- 15% burns in the fires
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
  v_sim jsonb; v_ab jsonb; v_db jsonb; v_before jsonb; v_back jsonb; lead players; k text; pl record;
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
      v_ab, v_before, cf_tier_mults(def.troop_tiers), v_db, cf_wall_now(def), def.traps, cf_trap_buff(def), hashtext(r.id::text));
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
      -- part 59: 30% above the Storehouse, up to the surviving rally's load
      SELECT * INTO pl FROM cf_plunder(def, cf_army_load(coalesce(v_back, cf_scale_troops(v_army, 1 - c.att_loss)),
                                     (SELECT troop_tiers FROM players WHERE id = r.leader_id))
                 * (1 + cf_rstat((SELECT research FROM players WHERE id = r.leader_id), 'load') / 100));
      lf := pl.food; lt := pl.timber; ls := pl.stone; lg := pl.gold;
    END IF;
  END IF;

  IF r.target_type = 'KINGDOM' THEN
    v_def_left := cf_sim_back(v_before, v_sim->'def_left', 0);
    v_def_losses := cf_unit_count(v_before) - cf_unit_count(v_def_left);
    v_own_left := cf_embassy_split(def.id, v_own, v_before, v_def_left);
    PERFORM cf_sanctuary_overflow(def.id, v_own, v_own_left, 0.85);
    v_dw := cf_hospitalize(def.id, v_own, v_own_left, 0.85);
    v_tl := cf_traps_total(def.traps) - cf_traps_total(v_sim->'traps_left');
    v_sim := v_sim || jsonb_build_object('wall_state', cf_trap_aftermath(def, v_sim));   -- auto-repair, broken pool, repair quote
    UPDATE players SET infantry = cf_tq(v_own_left,'infantry'), cavalry = cf_tq(v_own_left,'cavalry'),
                       archers = cf_tq(v_own_left,'archers'), siege = cf_tq(v_own_left,'siege'),
                       pikemen = cf_tq(v_own_left,'pikemen'), mages = cf_tq(v_own_left,'mages'),
                       food = food - lf, timber = timber - lt, stone = stone - ls, gold = gold - lg,
                       honor = honor + CASE WHEN c.victory THEN 0 ELSE 100 END
     WHERE id = def.id;
    PERFORM cf_wall_after_battle(def.id, (v_sim->>'wall_after')::numeric, c.victory);
    lf := floor(lf * 0.85); lt := floor(lt * 0.85); ls := floor(ls * 0.85); lg := floor(lg * 0.85);   -- 15% burns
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

CREATE OR REPLACE FUNCTION resolve_due_battles() RETURNS int
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE r rallies; v_id uuid; v_lid text; n int := 0; lx int; ly int; v_tt text;
BEGIN
  IF auth.uid() IS NULL THEN RAISE EXCEPTION 'Not signed in'; END IF;

  -- expeditions arriving at camp, and camps arriving back home
  UPDATE camps SET status = 'CAMPED' WHERE status = 'TRAVELING' AND arrives_at <= now();
  FOR v_id IN SELECT id FROM camps WHERE status = 'RETURNING' AND arrives_at <= now() LIMIT 50 LOOP
    PERFORM cf_return_troops(player_id, troops_json) FROM camps WHERE id = v_id;
    DELETE FROM camps WHERE id = v_id;
  END LOOP;

  -- 30 quiet minutes ends a siege: walls are repaired and the call for aid lowered
  UPDATE strongholds SET is_under_siege = false, siege_started_at = NULL, durability = max_durability,
         call_for_aid_active = false, aid_message = NULL
   WHERE is_under_siege AND last_attacked_at < now() - interval '30 minutes';

  FOR r IN SELECT * FROM rallies WHERE status = 'GATHERING' AND launch_at <= now()
           ORDER BY launch_at LIMIT 20 FOR UPDATE SKIP LOCKED LOOP
    IF r.target_type = 'BOSS' AND (SELECT count(*) FROM rally_participants WHERE rally_id = r.id) < 2 THEN
      PERFORM cf_cancel_boss_rally(r.id, 'rally bosses need at least 2 alliance members');
      CONTINUE;
    END IF;
    SELECT pos_x, pos_y INTO lx, ly FROM players WHERE id = r.leader_id;
    UPDATE rallies SET status = 'MARCHING' WHERE id = r.id;
    INSERT INTO marches (player_id, realm_id, march_type, target_type, target_id, rally_id,
                         start_x, start_y, target_x, target_y, departed_at, arrives_at,
                         troop_power, status)
    VALUES (r.leader_id, r.realm_id, 'RALLY', r.target_type, r.target_id, r.id,
            coalesce(lx, r.target_x), coalesce(ly, r.target_y), r.target_x, r.target_y,
            r.launch_at, GREATEST(coalesce(r.arrives_at, r.launch_at), r.launch_at), r.total_power, 'MARCHING');
  END LOOP;

  FOR v_id IN SELECT id FROM rallies WHERE status = 'MARCHING' AND arrives_at <= now()
              ORDER BY arrives_at LIMIT 20 LOOP
    IF (SELECT target_type FROM rallies WHERE id = v_id) = 'BOSS' THEN
      PERFORM cf_resolve_boss_rally(v_id);
    ELSIF (SELECT target_type FROM rallies WHERE id = v_id) = 'DRAGON' THEN
      PERFORM cf_resolve_dragon_rally(v_id);
    ELSE
      PERFORM cf_resolve_rally(v_id);
    END IF;
    n := n + 1;
  END LOOP;

  FOR v_id IN SELECT id FROM marches WHERE status = 'MARCHING' AND march_type <> 'RALLY' AND arrives_at <= now()
              ORDER BY arrives_at LIMIT 50 LOOP
    SELECT target_type INTO v_tt FROM marches WHERE id = v_id;
    IF v_tt = 'MONSTER' THEN
      PERFORM cf_resolve_monster_march(v_id);
    ELSIF v_tt = 'RTILE' THEN
      PERFORM cf_resolve_tile_march(v_id);
    ELSIF v_tt = 'LANDMARK' THEN
      PERFORM cf_resolve_landmark_march(v_id);
    ELSIF v_tt = 'DRAGON' THEN
      PERFORM cf_resolve_dragon_march(v_id);
    ELSE
      PERFORM cf_resolve_march(v_id);
    END IF;
    n := n + 1;
  END LOOP;

  -- landmarks pay their garrisons every few minutes
  FOR v_lid IN SELECT id FROM landmarks
               WHERE holder_alliance_id IS NOT NULL AND last_paid_at < now() - interval '5 minutes'
               LIMIT 50 LOOP
    PERFORM cf_pay_landmark(v_lid);
  END LOOP;
  -- dragons land and fly off
  PERFORM cf_dragon_tick();
  -- monsters, bosses and tiles restock (part 57)
  PERFORM cf_spawn_tick();
  -- scouts that arrived, and burning walls (part 59)
  FOR v_id IN SELECT id FROM scout_missions WHERE status = 'OUT' AND arrives_at <= now() ORDER BY arrives_at LIMIT 30 LOOP
    PERFORM cf_resolve_scout(v_id);
  END LOOP;
  PERFORM cf_fire_tick();
  -- AI lords take their turns
  PERFORM cf_bot_tick();
  RETURN n;
END $$;
