-- Part 70: the weekly 6-day Kingdom / Alliance Duel (Monday-Saturday, 00:00 UTC), 3 personal chests a day,
-- alliance vs alliance tally. Run after part 69.

-- ===== 70a: tables =====
CREATE TABLE IF NOT EXISTS duel_scores (
  week date NOT NULL,                       -- the Monday
  day int NOT NULL CHECK (day BETWEEN 1 AND 6),
  player_id uuid NOT NULL REFERENCES players(id) ON DELETE CASCADE,
  alliance_id uuid REFERENCES alliances(id) ON DELETE SET NULL,
  points bigint NOT NULL DEFAULT 0,
  chests int[] NOT NULL DEFAULT '{}',
  PRIMARY KEY (week, day, player_id)
);
CREATE INDEX IF NOT EXISTS duel_scores_alliance ON duel_scores (week, alliance_id, day);
ALTER TABLE duel_scores ENABLE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS "read duel" ON duel_scores;
CREATE POLICY "read duel" ON duel_scores FOR SELECT TO authenticated USING (true);
GRANT SELECT ON duel_scores TO authenticated;

-- This week's alliance pairings per realm: by power, 1 v 2, 3 v 4, ... (made the first time someone looks).
CREATE TABLE IF NOT EXISTS duel_matches (
  week date NOT NULL,
  realm_id text NOT NULL,
  alliance_a uuid NOT NULL REFERENCES alliances(id) ON DELETE CASCADE,
  alliance_b uuid REFERENCES alliances(id) ON DELETE CASCADE,
  PRIMARY KEY (week, alliance_a)
);
ALTER TABLE duel_matches ENABLE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS "read duel matches" ON duel_matches;
CREATE POLICY "read duel matches" ON duel_matches FOR SELECT TO authenticated USING (true);
GRANT SELECT ON duel_matches TO authenticated;

CREATE OR REPLACE FUNCTION cf_duel_week() RETURNS date LANGUAGE sql STABLE AS $$ SELECT date_trunc('week', now() AT TIME ZONE 'UTC')::date $$;
-- 1 = Monday .. 6 = Saturday; 7 = Sunday (results, no scoring)
CREATE OR REPLACE FUNCTION cf_duel_day() RETURNS int LANGUAGE sql STABLE AS $$ SELECT extract(isodow FROM now() AT TIME ZONE 'UTC')::int $$;

-- Points for one unit of an event on a theme day (0 off-theme).
CREATE OR REPLACE FUNCTION cf_duel_rate(p_day int, p_kind text) RETURNS numeric
LANGUAGE sql IMMUTABLE AS $$
  SELECT coalesce(CASE p_day
    WHEN 1 THEN CASE p_kind WHEN 'SPEED_BUILD' THEN 100 WHEN 'BLD_POWER' THEN 50
                            WHEN 'GATHER_FOOD' THEN 0.01 WHEN 'GATHER_TIMBER' THEN 0.01 WHEN 'GATHER_STONE' THEN 0.022 WHEN 'GATHER_GOLD' THEN 0.08 END
    WHEN 2 THEN CASE p_kind WHEN 'SPEED_RESEARCH' THEN 120 WHEN 'RES_POWER' THEN 60
                            WHEN 'FUSE_2' THEN 2500 WHEN 'FUSE_3' THEN 7500 WHEN 'FUSE_4' THEN 15000 WHEN 'FUSE_5' THEN 40000 END
    WHEN 3 THEN CASE p_kind WHEN 'STAMINA' THEN 1500 WHEN 'SCOUT' THEN 3000
                            WHEN 'BOSS_1' THEN 5000 WHEN 'BOSS_2' THEN 10000 WHEN 'BOSS_3' THEN 15000 WHEN 'BOSS_4' THEN 20000 WHEN 'BOSS_5' THEN 25000 END
    WHEN 4 THEN CASE p_kind WHEN 'TOMES' THEN 500 WHEN 'MEDALS' THEN 25
                            WHEN 'SHARD_1' THEN 2000 WHEN 'SHARD_2' THEN 6000 WHEN 'SHARD_3' THEN 18000 WHEN 'SHARD_4' THEN 35000 END
    WHEN 5 THEN CASE p_kind WHEN 'SPEED_TRAIN' THEN 100
                            WHEN 'TRAIN_1' THEN 8 WHEN 'TRAIN_2' THEN 18 WHEN 'TRAIN_3' THEN 45 WHEN 'TRAIN_4' THEN 110
                            WHEN 'TRAP_1' THEN 6 WHEN 'TRAP_2' THEN 14 WHEN 'TRAP_3' THEN 35 WHEN 'TRAP_4' THEN 85 END
    WHEN 6 THEN CASE p_kind WHEN 'KILL_1' THEN 2 WHEN 'KILL_2' THEN 5 WHEN 'KILL_3' THEN 12 WHEN 'KILL_4' THEN 30
                            WHEN 'HEAL_1' THEN 1 WHEN 'HEAL_2' THEN 2 WHEN 'HEAL_3' THEN 5 WHEN 'HEAL_4' THEN 12 WHEN 'BANNER' THEN 15000 END
  END, 0)
$$;

-- Score an event for a lord (bots don't play). Safe to call from triggers: it only writes duel_scores.
CREATE OR REPLACE FUNCTION cf_duel_add(p_player uuid, p_kind text, p_amt numeric) RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE d int := cf_duel_day(); pts bigint;
BEGIN
  IF p_player IS NULL OR d > 6 OR coalesce(p_amt, 0) <= 0 THEN RETURN; END IF;
  pts := round(cf_duel_rate(d, p_kind) * p_amt);
  IF pts <= 0 THEN RETURN; END IF;
  INSERT INTO duel_scores (week, day, player_id, alliance_id, points)
  SELECT cf_duel_week(), d, id, alliance_id, pts FROM players WHERE id = p_player AND NOT is_bot
  ON CONFLICT (week, day, player_id) DO UPDATE SET points = duel_scores.points + EXCLUDED.points, alliance_id = EXCLUDED.alliance_id;
END $$;
REVOKE ALL ON FUNCTION cf_duel_add(uuid, text, numeric) FROM PUBLIC, anon, authenticated;

-- Per-tier helpers.
CREATE OR REPLACE FUNCTION cf_duel_by_tier(p_player uuid, p_prefix text, p_troops jsonb, p_tiers jsonb) RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE k text;
BEGIN
  FOREACH k IN ARRAY cf_troop_keys() LOOP
    IF cf_tq(p_troops, k) > 0 THEN PERFORM cf_duel_add(p_player, p_prefix || LEAST(cf_troop_tier(coalesce(p_tiers, '{}'), k), 4), cf_tq(p_troops, k)); END IF;
  END LOOP;
END $$;
REVOKE ALL ON FUNCTION cf_duel_by_tier(uuid, text, jsonb, jsonb) FROM PUBLIC, anon, authenticated;

CREATE OR REPLACE FUNCTION cf_bld_power_total(p players) RETURNS bigint
LANGUAGE sql STABLE AS $$
  SELECT cf_bld_power('KEEP', p.keep_level) + cf_bld_power('WALL', p.wall_level) + cf_bld_power('ACADEMY', p.academy_level)
    + cf_bld_power('STOREHOUSE', p.storehouse_level) + cf_bld_power('WATCHTOWER', p.watchtower_level)
    + cf_bld_power('BARRACKS', p.barracks_level) + cf_bld_power('STABLES', p.stables_level) + cf_bld_power('ARCHERY', p.archery_level)
    + cf_bld_power('SIEGE', p.siege_level) + cf_bld_power('MAGE_SPIRE', p.mage_spire_level) + cf_bld_power('HOSPITAL', p.hospital_level)
    + cf_bld_power('DRILL', p.drill_level) + cf_bld_power('ALLIANCE_HALL', p.alliance_hall_level) + cf_bld_power('EMBASSY', p.embassy_level)
    + cf_bld_power('FORGE', p.forge_level) + cf_bld_power('FARM', p.farm_level) + cf_bld_power('LUMBER', p.lumber_level)
    + cf_bld_power('QUARRY', p.quarry_level) + cf_bld_power('MINT', p.mint_level)
$$;

-- ===== 70b: what the players row tells us (builds done, research, troops, traps, speed-ups, healing) =====
CREATE OR REPLACE FUNCTION cf_duel_track() RETURNS trigger
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE mins numeric; k text; n bigint; healed jsonb;
BEGIN
  IF NEW.is_bot OR cf_duel_day() > 6 THEN RETURN NEW; END IF;
  -- building power gained (a construction finished)
  IF (OLD.build_key IS NOT NULL AND NEW.build_key IS NULL) OR (OLD.build2_key IS NOT NULL AND NEW.build2_key IS NULL) THEN
    PERFORM cf_duel_add(NEW.id, 'BLD_POWER', cf_bld_power_total(NEW) - cf_bld_power_total(OLD));
  END IF;
  IF NEW.research IS DISTINCT FROM OLD.research THEN
    PERFORM cf_duel_add(NEW.id, 'RES_POWER', cf_research_power(NEW.research) - cf_research_power(OLD.research));
  END IF;
  IF OLD.train_key IS NULL AND NEW.train_key IS NOT NULL THEN
    PERFORM cf_duel_add(NEW.id, 'TRAIN_' || LEAST(cf_troop_tier(coalesce(NEW.troop_tiers, '{}'), lower(NEW.train_key)), 4), coalesce(NEW.train_qty, 0));
  END IF;
  FOREACH k IN ARRAY cf_trap_keys() LOOP
    n := cf_trap_count(NEW.traps, k) - cf_trap_count(OLD.traps, k);
    IF n > 0 THEN PERFORM cf_duel_add(NEW.id, 'TRAP_' || (cf_trap_stats(k)).tier, n); END IF;
  END LOOP;
  mins := GREATEST(OLD.speedup_5 - NEW.speedup_5, 0) * 5 + GREATEST(OLD.speedup_15 - NEW.speedup_15, 0) * 15 + GREATEST(OLD.speedups - NEW.speedups, 0) * 60;
  IF mins > 0 THEN
    IF NEW.build_ends_at < OLD.build_ends_at OR NEW.build2_ends_at < OLD.build2_ends_at OR (OLD.build_key IS NOT NULL AND NEW.build_key IS NULL) THEN
      PERFORM cf_duel_add(NEW.id, 'SPEED_BUILD', mins);
    ELSIF NEW.research_ends_at < OLD.research_ends_at OR (OLD.research_key IS NOT NULL AND NEW.research_key IS NULL) THEN
      PERFORM cf_duel_add(NEW.id, 'SPEED_RESEARCH', mins);
    ELSIF NEW.train_ends_at < OLD.train_ends_at OR (OLD.train_key IS NOT NULL AND NEW.train_key IS NULL) THEN
      PERFORM cf_duel_add(NEW.id, 'SPEED_TRAIN', mins);
    END IF;
  END IF;
  -- healing finished: the troops that left the healing queue
  IF cf_unit_count(OLD.heal_troops) > 0 AND cf_unit_count(NEW.heal_troops) = 0 AND NEW.heal_ends_at IS NULL THEN
    healed := OLD.heal_troops;
    PERFORM cf_duel_by_tier(NEW.id, 'HEAL_', healed, NEW.troop_tiers);
  END IF;
  RETURN NEW;
END $$;
DROP TRIGGER IF EXISTS trg_duel_track ON players;
CREATE TRIGGER trg_duel_track AFTER UPDATE ON players FOR EACH ROW EXECUTE FUNCTION cf_duel_track();

-- Kills: castle fights score both sides for the other side's fallen (wounded or dead), at the victim's tiers.
CREATE OR REPLACE FUNCTION cf_duel_on_battle() RETURNS trigger
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE dt jsonb; at jsonb;
BEGIN
  IF NEW.defender_kind IS DISTINCT FROM 'KINGDOM' OR NEW.defender_id IS NULL OR cf_duel_day() <> 6 THEN RETURN NEW; END IF;
  SELECT troop_tiers INTO dt FROM players WHERE id = NEW.defender_id;
  SELECT troop_tiers INTO at FROM players WHERE id = NEW.attacker_id;
  -- the fallen are counted by the victim's best tier (battle logs keep totals)
  PERFORM cf_duel_add(NEW.attacker_id, 'KILL_' || LEAST((SELECT max(cf_troop_tier(coalesce(dt, '{}'), k)) FROM unnest(cf_troop_keys()) k), 4), coalesce(NEW.defender_losses, 0));
  PERFORM cf_duel_add(NEW.defender_id, 'KILL_' || LEAST((SELECT max(cf_troop_tier(coalesce(at, '{}'), k)) FROM unnest(cf_troop_keys()) k), 4), coalesce(NEW.attacker_losses, 0));
  RETURN NEW;
END $$;
DROP TRIGGER IF EXISTS trg_duel_battle ON battle_logs;
CREATE TRIGGER trg_duel_battle AFTER INSERT ON battle_logs FOR EACH ROW EXECUTE FUNCTION cf_duel_on_battle();

-- Scouts.
CREATE OR REPLACE FUNCTION cf_duel_on_scout() RETURNS trigger
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$ BEGIN PERFORM cf_duel_add(NEW.scout_id, 'SCOUT', 1); RETURN NEW; END $$;
DROP TRIGGER IF EXISTS trg_duel_scout ON scout_reports;
CREATE TRIGGER trg_duel_scout AFTER INSERT ON scout_reports FOR EACH ROW EXECUTE FUNCTION cf_duel_on_scout();

-- ===== 70c: chests, pairings and the screen =====
CREATE OR REPLACE FUNCTION cf_duel_goal(p_day int, p_chest int) RETURNS bigint
LANGUAGE sql IMMUTABLE AS $$
  SELECT (CASE p_day WHEN 1 THEN ARRAY[50000, 250000, 1000000] WHEN 2 THEN ARRAY[60000, 300000, 1200000] WHEN 3 THEN ARRAY[45000, 200000, 850000]
    WHEN 4 THEN ARRAY[50000, 275000, 1100000] WHEN 5 THEN ARRAY[65000, 325000, 1400000] ELSE ARRAY[75000, 400000, 1800000] END)[p_chest]::bigint
$$;

-- Claim chest 1-3 for a day of this week.
CREATE OR REPLACE FUNCTION claim_duel_chest(p_day int, p_chest int) RETURNS jsonb
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE me players := cf_me_for_update(); s duel_scores;
BEGIN
  IF p_day NOT BETWEEN 1 AND 6 OR p_chest NOT BETWEEN 1 AND 3 THEN RAISE EXCEPTION 'Pick day 1-6 and chest 1-3.'; END IF;
  SELECT * INTO s FROM duel_scores WHERE week = cf_duel_week() AND day = p_day AND player_id = me.id FOR UPDATE;
  IF NOT FOUND OR s.points < cf_duel_goal(p_day, p_chest) THEN RAISE EXCEPTION 'Reach % points that day first.', to_char(cf_duel_goal(p_day, p_chest), 'FM999,999,999'); END IF;
  IF p_chest = ANY (s.chests) THEN RAISE EXCEPTION 'Already opened.'; END IF;
  CASE p_chest
    WHEN 1 THEN
      PERFORM cf_give_crate_amount(me.id, 'food', 50000); PERFORM cf_give_crate_amount(me.id, 'timber', 50000);
      PERFORM cf_give_speedups(me.id, '{"5": 3}'); PERFORM cf_give_gems(me.id, 100);
      PERFORM cf_give_hero_items(me.id, jsonb_build_object(cf_random_hero(2), 2), 0, 0);
    WHEN 2 THEN
      PERFORM cf_give_crate_amount(me.id, 'food', 250000); PERFORM cf_give_crate_amount(me.id, 'timber', 250000); PERFORM cf_give_crate_amount(me.id, 'stone', 100000);
      PERFORM cf_give_speedups(me.id, '{"15": 3}'); PERFORM cf_give_gems(me.id, 300);
      PERFORM cf_give_hero_items(me.id, jsonb_build_object(cf_random_hero(3), 2), 0, 0);
    ELSE
      PERFORM cf_give_crate_amount(me.id, 'food', 1000000); PERFORM cf_give_crate_amount(me.id, 'timber', 1000000);
      PERFORM cf_give_crate_amount(me.id, 'stone', 450000); PERFORM cf_give_crate_amount(me.id, 'gold', 100000);
      PERFORM cf_give_speedups(me.id, '{"60": 2}'); PERFORM cf_give_gems(me.id, 800);
      PERFORM cf_give_hero_items(me.id, jsonb_build_object(cf_random_hero(3), 5), 0, 0);
      PERFORM cf_give_materials(me.id, '{"5": 1}');   -- the Sovereign Material Chest
  END CASE;
  UPDATE duel_scores SET chests = chests || p_chest WHERE week = s.week AND day = s.day AND player_id = s.player_id;
  RETURN my_duel();
END $$;

-- Pair the realm's alliances for the week by power: 1 v 2, 3 v 4, ...
CREATE OR REPLACE FUNCTION cf_duel_pair(p_realm text) RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE ids uuid[]; i int := 1;
BEGIN
  IF EXISTS (SELECT 1 FROM duel_matches WHERE week = cf_duel_week() AND realm_id = p_realm) THEN RETURN; END IF;
  SELECT array_agg(id ORDER BY total_power DESC) INTO ids FROM alliances WHERE realm_id = p_realm;
  WHILE ids IS NOT NULL AND i <= array_length(ids, 1) LOOP
    INSERT INTO duel_matches (week, realm_id, alliance_a, alliance_b) VALUES (cf_duel_week(), p_realm, ids[i], ids[i + 1]) ON CONFLICT DO NOTHING;
    i := i + 2;
  END LOOP;
END $$;
REVOKE ALL ON FUNCTION cf_duel_pair(text) FROM PUBLIC, anon, authenticated;

-- Everything the Duel screen needs: today's theme, my points per day and chests, my alliance vs its rival per day.
CREATE OR REPLACE FUNCTION my_duel() RETURNS jsonb
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE me players; m duel_matches; rival uuid; d int; days jsonb := '[]'::jsonb; mine duel_scores; ours bigint; theirs bigint; wa int := 0; wb int := 0;
BEGIN
  SELECT * INTO me FROM players WHERE id = auth.uid();
  IF me.alliance_id IS NOT NULL THEN
    PERFORM cf_duel_pair(me.home_realm_id);
    SELECT * INTO m FROM duel_matches WHERE week = cf_duel_week() AND (alliance_a = me.alliance_id OR alliance_b = me.alliance_id);
    rival := CASE WHEN m.alliance_a = me.alliance_id THEN m.alliance_b ELSE m.alliance_a END;
  END IF;
  FOR d IN 1..6 LOOP
    SELECT * INTO mine FROM duel_scores WHERE week = cf_duel_week() AND day = d AND player_id = me.id;
    ours := (SELECT coalesce(sum(points), 0) FROM duel_scores WHERE week = cf_duel_week() AND day = d AND alliance_id = me.alliance_id);
    theirs := (SELECT coalesce(sum(points), 0) FROM duel_scores WHERE week = cf_duel_week() AND day = d AND alliance_id = rival);
    IF d < cf_duel_day() AND me.alliance_id IS NOT NULL AND rival IS NOT NULL THEN
      IF ours > theirs THEN wa := wa + 1; ELSIF theirs > ours THEN wb := wb + 1; END IF;
    END IF;
    days := days || jsonb_build_object('day', d, 'points', coalesce(mine.points, 0), 'chests', to_jsonb(coalesce(mine.chests, '{}')),
      'goals', jsonb_build_array(cf_duel_goal(d, 1), cf_duel_goal(d, 2), cf_duel_goal(d, 3)), 'ours', ours, 'theirs', theirs);
  END LOOP;
  RETURN jsonb_build_object('day', cf_duel_day(), 'week', cf_duel_week(), 'days', days,
    'rival', (SELECT jsonb_build_object('name', name, 'tag', tag) FROM alliances WHERE id = rival),
    'wins', wa, 'losses', wb, 'ends_at', (cf_duel_week() + 6)::timestamp AT TIME ZONE 'UTC');
END $$;
REVOKE ALL ON FUNCTION claim_duel_chest(int, int), my_duel() FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION claim_duel_chest(int, int), my_duel() TO authenticated;

-- ===== 70d: scoring hooks in the systems =====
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
  PERFORM cf_duel_add(att.id, 'GATHER_FOOD', f); PERFORM cf_duel_add(att.id, 'GATHER_TIMBER', t);
  PERFORM cf_duel_add(att.id, 'GATHER_STONE', st); PERFORM cf_duel_add(att.id, 'GATHER_GOLD', g);
  INSERT INTO battle_logs (realm_id, battle_type, attacker_id, attacker_name, attacker_alliance_id,
    defender_name, defender_kind, victory, attacker_power, march_id, loot_food, loot_timber, loot_stone, loot_gold)
  VALUES (m.realm_id, 'GATHER', att.id, att.username, att.alliance_id, CASE WHEN s.alliance_id IS NOT NULL THEN 'Alliance Mine' ELSE initcap(lower(s.resource)) || ' tile Lv ' || s.level END, 'RESOURCE',
    true, m.troop_power, m.id, f, t, st, g)
  RETURNING id INTO lid;
  UPDATE battle_logs SET details = details || jsonb_build_object('tile', jsonb_build_object('level', s.level, 'resource', s.resource,
      'gathered', amt, 'bonus', bonus, 'sweep', sweep, 'left', CASE WHEN sweep THEN 0 ELSE s.remaining - amt END, 'materials', mats))
   WHERE id = lid;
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
  PERFORM cf_duel_add(p.id, 'FUSE_' || (g + 1), n);
  SELECT * INTO p FROM players WHERE id = p.id;
  RETURN p;
END $$;

CREATE OR REPLACE FUNCTION dispatch_march(p_type text, p_target_type text, p_target_id text,
  p_troops jsonb, p_from_camp boolean DEFAULT false) RETURNS uuid
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE v_id uuid; me players; node world_nodes; res text; pct numeric; sp world_spawns; mm marches; amt bigint;
BEGIN
  SELECT * INTO me FROM players WHERE id = auth.uid();
  IF FOUND AND cf_unit_count(p_troops) > cf_march_cap(me) THEN   -- the snapshot's march capacity
    RAISE EXCEPTION 'A march holds at most % troops. Banner Command research raises it.', cf_march_cap(me);
  END IF;
  IF upper(p_type) = 'REINFORCE' AND p_target_type = 'KINGDOM' THEN
    DECLARE h players; BEGIN
      SELECT * INTO h FROM players WHERE id::text = p_target_id;
      IF FOUND AND cf_embassy_used(h.id) + cf_unit_count(p_troops) > cf_embassy_cap(h) THEN
        RAISE EXCEPTION 'Their castle has room for % more allied troops.', GREATEST(cf_embassy_cap(h) - cf_embassy_used(h.id), 0);
      END IF;
    END;
  END IF;
  PERFORM cf_set_extra_troops(p_troops);
  v_id := dispatch_march(p_type, p_target_type, p_target_id, cf_tq(p_troops,'infantry'), cf_tq(p_troops,'cavalry'),
                         cf_tq(p_troops,'archers'), cf_tq(p_troops,'siege'), p_from_camp);
  UPDATE marches SET troop_power = round(troop_power * cf_tier_factor(player_id, troops_json)
         * CASE WHEN p_type IN ('RAID','ATTACK') THEN cf_attack_bonus(player_id, target_type) ELSE 1 END) WHERE id = v_id;
  -- the slowest unit sets the pace (speed 120 = the old pace)
  UPDATE marches SET arrives_at = departed_at + (arrives_at - departed_at) * (120.0 / cf_army_speed(troops_json, me.troop_tiers))
   WHERE id = v_id;
  -- gathering takes time at the site: amount / (5 a second x (1 + gathering speed research))
  IF upper(p_type) = 'GATHER' THEN
    SELECT * INTO node FROM world_nodes WHERE id = p_target_id;
    IF FOUND THEN
      res := CASE GREATEST(coalesce(node.reward_food, 0), coalesce(node.reward_timber, 0), coalesce(node.reward_stone, 0), coalesce(node.reward_gold, 0))
               WHEN coalesce(node.reward_gold, 0) THEN 'gold' WHEN coalesce(node.reward_stone, 0) THEN 'stone'
               WHEN coalesce(node.reward_timber, 0) THEN 'timber' ELSE 'food' END;
      pct := (cf_stat_snapshot(me)->>('gather_' || res))::numeric;   -- research + Stewards + gear
      UPDATE marches SET arrives_at = arrives_at + make_interval(secs => ceil(cf_gather_seconds(node, pct)))
       WHERE id = v_id;
    END IF;
  END IF;
  -- Black Soil (part 60): the stretch inside the 40 x 40 square round the Citadel goes at half speed;
  -- the Citadel garrison holds 1,000,000 troops at most
  IF p_target_type = 'LANDMARK' AND (SELECT kind FROM landmarks WHERE id = p_target_id) = 'CITADEL' THEN
    SELECT * INTO mm FROM marches WHERE id = v_id;
    IF NOT cf_in_black_soil(mm.start_x, mm.start_y) AND GREATEST(abs(mm.start_x - mm.target_x), abs(mm.start_y - mm.target_y)) > 0 THEN
      UPDATE marches SET arrives_at = arrives_at + (arrives_at - departed_at)
             * (20.0 / GREATEST(abs(mm.start_x - mm.target_x), abs(mm.start_y - mm.target_y))) WHERE id = v_id;
    END IF;
    IF upper(p_type) = 'REINFORCE' AND (SELECT coalesce(sum(cf_unit_count(troops_json)), 0) FROM landmark_garrisons WHERE landmark_id = p_target_id)
         + cf_unit_count(mm.troops_json) > 1000000 THEN
      RAISE EXCEPTION 'The Sovereign Citadel holds at most 1,000,000 troops.';
    END IF;
  END IF;
  -- hunting costs stamina (part 57)
  IF upper(p_type) IN ('RAID', 'ATTACK') AND p_target_type = 'MONSTER' THEN
    PERFORM cf_spend_stamina(me.id, cf_hunt_stamina(me));
    PERFORM cf_duel_add(me.id, 'STAMINA', cf_hunt_stamina(me));
  END IF;
  -- resource tiles: the army carries what it can, gathering at 16.67 Food or Wood a second (Stone 7.5, Gold 2)
  -- x (1 + gathering speed), and holds the tile while it works
  IF upper(p_type) = 'GATHER' AND p_target_type = 'RTILE' THEN
    SELECT * INTO sp FROM world_spawns WHERE id::text = p_target_id FOR UPDATE;
    IF sp.alliance_id IS NULL AND sp.gatherer IS NOT NULL THEN RAISE EXCEPTION 'Someone is already gathering there.'; END IF;
    SELECT * INTO mm FROM marches WHERE id = v_id;
    amt := LEAST(sp.remaining, round(cf_army_load(mm.troops_json, me.troop_tiers)
             * (1 + (cf_rstat(me.research, 'load') + coalesce((cf_hero_bonus(me)->>'load')::numeric, 0)) / 100)));   -- + hero load (part 67)
    IF amt <= 0 THEN RAISE EXCEPTION 'That army cannot carry anything.'; END IF;
    pct := coalesce((cf_stat_snapshot(me)->>('gather_' || lower(sp.resource)))::numeric, 0);
    IF me.alliance_id IS NOT NULL AND cf_turf_owner(me.home_realm_id, sp.pos_x, sp.pos_y) = me.alliance_id THEN
      pct := pct + 20 + cf_atech(me.id, 'HOMELAND_HARVEST');   -- own turf: +20% and Homeland Harvest (part 67)
    END IF;
    IF sp.alliance_id IS NULL THEN
      UPDATE world_spawns SET gatherer = v_id, gather_amount = amt, idle_since = NULL WHERE id = sp.id;
    END IF;
    UPDATE marches SET arrives_at = arrives_at + make_interval(secs => ceil(amt / (cf_tile_rate(sp.resource) * (1 + pct / 100))))
     WHERE id = v_id;
  END IF;
  RETURN v_id;
END $$;

CREATE OR REPLACE FUNCTION cf_resolve_boss_rally(p_rally uuid) RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE r rallies; p rally_participants; s world_spawns; br record; c record; v_atk numeric; v_total numeric;
        v_left jsonb; v_lost bigint := 0; mats jsonb; lid uuid; n int;
BEGIN
  SELECT * INTO r FROM rallies WHERE id = p_rally AND status = 'MARCHING' FOR UPDATE SKIP LOCKED;
  IF NOT FOUND THEN RETURN; END IF;
  SELECT * INTO s FROM world_spawns WHERE id::text = r.target_id AND kind = 'BOSS' FOR UPDATE;
  IF NOT FOUND THEN
    UPDATE rallies SET status = 'MARCHING' WHERE id = r.id;
    PERFORM cf_cancel_boss_rally(r.id, 'the boss was already gone');
    RETURN;
  END IF;
  UPDATE rallies SET status = 'RESOLVED' WHERE id = r.id;
  UPDATE marches SET status = 'COMPLETED', returns_at = now() WHERE rally_id = r.id AND status = 'MARCHING';
  PERFORM 1 FROM players WHERE id IN (SELECT player_id FROM rally_participants WHERE rally_id = r.id) ORDER BY id FOR UPDATE;
  br := cf_boss_row(s.level);
  SELECT coalesce(sum(power), 0) INTO v_total FROM rally_participants WHERE rally_id = r.id;
  v_atk := v_total * (1 + cf_tech_level(r.alliance_id, 'ATTACK') * 0.06);
  c := cf_combat(v_atk, s.power);
  FOR p IN SELECT * FROM rally_participants WHERE rally_id = r.id LOOP
    v_left := cf_scale_troops(p.troops_json, 1 - c.att_loss);
    v_lost := v_lost + cf_unit_count(p.troops_json) - cf_unit_count(v_left);
    PERFORM cf_return_troops(p.player_id, v_left);
    PERFORM cf_hospitalize(p.player_id, p.troops_json, v_left, 1.0);
    IF c.victory THEN
      PERFORM cf_emit(p.player_id, 'BOSS_WIN', 1);   -- part 69
      PERFORM cf_duel_add(p.player_id, 'BOSS_' || LEAST(s.level, 5), 1);
      UPDATE players SET food = LEAST(food + br.res / 2, 999999999), timber = LEAST(timber + (br.res - br.res / 2), 999999999),
             honor = honor + br.xp
       WHERE id = p.player_id;
      PERFORM cf_give_speedups(p.player_id, jsonb_build_object(br.sp_min::text, br.sp_count));
      mats := br.mats || CASE WHEN br.chance_grade IS NOT NULL AND random() < br.chance THEN jsonb_build_object(br.chance_grade::text, 1) ELSE '{}' END;
      PERFORM cf_give_materials(p.player_id, mats);
      PERFORM cf_boss_hero_drop(p.player_id, s.level);
      PERFORM cf_give_hero_xp(p.player_id, br.xp);
    END IF;
  END LOOP;
  IF c.victory THEN
    DELETE FROM world_spawns WHERE id = s.id;
    INSERT INTO alliance_chests (player_id, tier, boss_name) SELECT id, br.chest, br.name FROM players WHERE alliance_id = r.alliance_id;
    GET DIAGNOSTICS n = ROW_COUNT;
  END IF;
  INSERT INTO battle_logs (realm_id, battle_type, attacker_id, attacker_name, attacker_alliance_id,
    defender_name, defender_kind, victory, attacker_power, defender_power, attacker_losses, rally_id)
  VALUES (r.realm_id, 'RALLY', r.leader_id, (SELECT username FROM players WHERE id = r.leader_id), r.alliance_id,
    br.name, 'BOSS', c.victory, round(v_atk), s.power, v_lost, r.id)
  RETURNING id INTO lid;
  UPDATE battle_logs SET details = details || jsonb_build_object('boss', jsonb_build_object('tier', s.level, 'name', br.name,
      'xp', CASE WHEN c.victory THEN br.xp ELSE 0 END, 'res', CASE WHEN c.victory THEN br.res ELSE 0 END,
      'speedups', CASE WHEN c.victory THEN jsonb_build_object(br.sp_min::text, br.sp_count) ELSE '{}' END,
      'materials', CASE WHEN c.victory THEN br.mats ELSE '{}' END, 'chest', CASE WHEN c.victory THEN br.chest END))
   WHERE id = lid;
  PERFORM cf_system_message(r.alliance_id, left(CASE WHEN c.victory
    THEN format('%s has fallen! Every member gets a %s Alliance Chest.', br.name, initcap(lower(br.chest)))
    ELSE format('The rally could not bring down %s.', br.name) END, 300), 'RALLY');
END $$;

CREATE OR REPLACE FUNCTION use_hero_tomes(p_hero text, p_count int) RETURNS jsonb
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE me players := cf_me_for_update(); h player_heroes; d hero_defs; cap int; need bigint; n int; nx bigint; nl int;
BEGIN
  SELECT * INTO d FROM hero_defs WHERE key = p_hero;
  SELECT * INTO h FROM player_heroes WHERE player_id = me.id AND hero_key = p_hero FOR UPDATE;
  IF NOT FOUND OR h.stars < 1 THEN RAISE EXCEPTION 'Summon the hero first.'; END IF;
  cap := LEAST(cf_hero_max_level(d.rarity), cf_lord_level(me.honor));
  need := cf_hero_xp_for(cap) - h.xp;
  IF need <= 0 THEN RAISE EXCEPTION 'Level % is the cap (hero max, or your Lord level).', cap; END IF;
  n := LEAST(GREATEST(coalesce(p_count, 1), 1), me.hero_tomes, ceil(need / 1000.0)::int);
  IF n <= 0 THEN RAISE EXCEPTION 'No XP Tomes left. Hunt monsters and rally bosses for more.'; END IF;
  nx := LEAST(h.xp + n * 1000, cf_hero_xp_for(cap));
  SELECT max(l) INTO nl FROM generate_series(1, cap) l WHERE cf_hero_xp_for(l) <= nx;
  UPDATE player_heroes SET xp = nx, level = nl WHERE player_id = me.id AND hero_key = p_hero;
  UPDATE players SET hero_tomes = hero_tomes - n WHERE id = me.id;
  PERFORM cf_duel_add(me.id, 'TOMES', n);
  UPDATE players SET power = power WHERE id = me.id;
  RETURN my_heroes();
END $$;

CREATE OR REPLACE FUNCTION ascend_hero(p_hero text) RETURNS jsonb
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE me players := cf_me_for_update(); h player_heroes; d hero_defs; cost int; sk int[];
BEGIN
  SELECT * INTO d FROM hero_defs WHERE key = p_hero;
  IF NOT FOUND THEN RAISE EXCEPTION 'Unknown hero.'; END IF;
  SELECT * INTO h FROM player_heroes WHERE player_id = me.id AND hero_key = p_hero FOR UPDATE;
  IF NOT FOUND THEN RAISE EXCEPTION 'You have no % shards yet.', d.name; END IF;
  IF h.stars >= 5 THEN RAISE EXCEPTION '% is already awakened (5 stars).', d.name; END IF;
  cost := cf_hero_star_cost(d.rarity, h.stars + 1);
  IF h.shards < cost THEN RAISE EXCEPTION 'Needs % shards (you have %).', cost, h.shards; END IF;
  sk := h.skills;
  IF h.stars + 1 = 1 THEN sk[1] := GREATEST(sk[1], 1); END IF;
  IF h.stars + 1 = 2 THEN sk[2] := GREATEST(sk[2], 1); END IF;
  IF h.stars + 1 = 3 THEN sk[3] := GREATEST(sk[3], 1); END IF;
  IF h.stars + 1 = 5 AND d.rarity > 1 THEN sk[4] := GREATEST(sk[4], 1); END IF;
  UPDATE player_heroes SET stars = stars + 1, shards = shards - cost, skills = sk WHERE player_id = me.id AND hero_key = p_hero;
  UPDATE players SET power = power WHERE id = me.id;
  PERFORM cf_duel_add(me.id, 'SHARD_' || d.rarity, cost);
  RETURN my_heroes();
END $$;

CREATE OR REPLACE FUNCTION upgrade_hero_skill(p_hero text, p_skill int) RETURNS jsonb
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE me players := cf_me_for_update(); h player_heroes; d hero_defs; lv int; cost int;
BEGIN
  SELECT * INTO d FROM hero_defs WHERE key = p_hero;
  SELECT * INTO h FROM player_heroes WHERE player_id = me.id AND hero_key = p_hero FOR UPDATE;
  IF NOT FOUND OR p_skill NOT BETWEEN 1 AND 4 OR NOT cf_hero_skill_open(d.rarity, h.stars, p_skill) THEN
    RAISE EXCEPTION 'That skill is locked.';
  END IF;
  lv := h.skills[p_skill];
  IF lv >= cf_hero_skill_cap(h.stars) THEN RAISE EXCEPTION 'Skill level % is the cap at % stars.', lv, h.stars; END IF;
  cost := cf_hero_medal_cost(d.rarity, lv + 1);
  IF me.hero_medals < cost THEN RAISE EXCEPTION 'Needs % skill medals (you have %).', cost, me.hero_medals; END IF;
  UPDATE player_heroes SET skills[p_skill] = lv + 1 WHERE player_id = me.id AND hero_key = p_hero;
  UPDATE players SET hero_medals = hero_medals - cost WHERE id = me.id;
  PERFORM cf_duel_add(me.id, 'MEDALS', cost);
  UPDATE players SET power = power WHERE id = me.id;
  RETURN my_heroes();
END $$;
