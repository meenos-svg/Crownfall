-- Part 78: heroes per march. Each march now carries its own heroes:
--   * By default a new march takes your leading heroes that aren't already out on another march.
--   * The Dispatch screen can pick any summoned heroes instead (up to your hero slots), as long as they're free.
--   * A hero out on a march boosts only that march, and doesn't help defend the castle until it's back.
--   * Rallies still use the leader's leading heroes. March size and speed at dispatch use the leading heroes (ours).
-- Run after part 77.

ALTER TABLE marches ADD COLUMN IF NOT EXISTS heroes text[];

-- Heroes out on your marches right now.
CREATE OR REPLACE FUNCTION cf_busy_heroes(p_player uuid, p_except uuid DEFAULT NULL) RETURNS text[]
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT coalesce(array_agg(DISTINCT h), '{}') FROM marches m, unnest(m.heroes) h
   WHERE m.player_id = p_player AND m.status = 'MARCHING' AND m.heroes IS NOT NULL AND m.id IS DISTINCT FROM p_except
$$;

-- Pick the heroes for a march you just sent (any summoned heroes, up to your hero slots, none out on another march).
CREATE OR REPLACE FUNCTION assign_march_heroes(p_march uuid, p_heroes text[]) RETURNS text[]
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE me players := cf_me_for_update(); want text[]; busy text[]; k text;
BEGIN
  want := ARRAY(SELECT DISTINCT upper(x) FROM unnest(coalesce(p_heroes, '{}')) x);
  IF cardinality(want) > cf_hero_slots(me.keep_level) THEN RAISE EXCEPTION 'At most % heroes can lead a march.', cf_hero_slots(me.keep_level); END IF;
  PERFORM 1 FROM marches WHERE id = p_march AND player_id = me.id AND status = 'MARCHING' AND rally_id IS NULL FOR UPDATE;
  IF NOT FOUND THEN RAISE EXCEPTION 'Pick one of your own marches on the move.'; END IF;
  busy := cf_busy_heroes(me.id, p_march);
  FOREACH k IN ARRAY want LOOP
    IF NOT EXISTS (SELECT 1 FROM player_heroes WHERE player_id = me.id AND hero_key = k AND stars >= 1) THEN
      RAISE EXCEPTION 'You haven''t summoned %.', coalesce((SELECT name FROM hero_defs WHERE key = k), k);
    END IF;
    IF k = ANY (busy) THEN RAISE EXCEPTION '% is already out on another march.', (SELECT name FROM hero_defs WHERE key = k); END IF;
  END LOOP;
  UPDATE marches SET heroes = want WHERE id = p_march;
  RETURN want;
END $$;
REVOKE ALL ON FUNCTION cf_busy_heroes(uuid, uuid) FROM PUBLIC, anon, authenticated;
REVOKE ALL ON FUNCTION assign_march_heroes(uuid, text[]) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION assign_march_heroes(uuid, text[]) TO authenticated;

-- While a march is being settled, its heroes stand in for the lord's leading heroes ("<player id>:KEY,KEY").
CREATE OR REPLACE FUNCTION cf_march_hero_scope(p_march uuid) RETURNS void
LANGUAGE sql SECURITY DEFINER SET search_path = public AS $$
  SELECT set_config('cf.march_heroes',
    coalesce((SELECT player_id || ':' || coalesce(nullif(array_to_string(heroes, ','), ''), '-') FROM marches WHERE id = p_march AND heroes IS NOT NULL), ''), true)
$$;
REVOKE ALL ON FUNCTION cf_march_hero_scope(uuid) FROM PUBLIC, anon, authenticated;

CREATE OR REPLACE FUNCTION cf_hero_bonus(p players, p_home boolean DEFAULT false) RETURNS jsonb
LANGUAGE plpgsql STABLE SECURITY DEFINER SET search_path = public AS $$
DECLARE lead text[]; sc text := coalesce(current_setting('cf.march_heroes', true), ''); out jsonb := '{}'::jsonb; hh player_heroes; dd hero_defs; s jsonb; k text; v text; c text; names jsonb := '[]'::jsonb; allv numeric;
BEGIN
  -- part 78: a march being settled uses its own heroes; at home, heroes out on marches don't count
  IF sc LIKE p.id::text || ':%' THEN
    lead := CASE WHEN split_part(sc, ':', 2) = '-' THEN '{}'::text[] ELSE string_to_array(split_part(sc, ':', 2), ',') END;
  ELSE
    lead := p.march_heroes[1:cf_hero_slots(p.keep_level)];
    IF p_home THEN lead := ARRAY(SELECT x FROM unnest(lead) x WHERE x <> ALL (cf_busy_heroes(p.id))); END IF;
  END IF;
  FOR hh IN SELECT * FROM player_heroes h
              WHERE h.player_id = p.id AND h.stars >= 1 AND h.hero_key = ANY (lead) LOOP
    SELECT * INTO dd FROM hero_defs WHERE key = hh.hero_key;
    s := cf_hero_stats(hh, dd);
    names := names || to_jsonb(dd.name);
    out := out || jsonb_build_object('march_cap', coalesce((out->>'march_cap')::numeric, 0) + (s->>'march')::numeric);
    FOR k, v IN SELECT * FROM jsonb_each_text(s->'passive') LOOP
      CONTINUE WHEN k = 'all';
      out := out || jsonb_build_object(k, coalesce((out->>k)::numeric, 0) + v::numeric);
    END LOOP;
    allv := coalesce((s->'passive'->>'all')::numeric, 0);
    FOREACH c IN ARRAY ARRAY['infantry', 'cavalry', 'archers', 'siege', 'mages'] LOOP
      IF allv > 0 THEN
        out := out || jsonb_build_object('atk_' || c, coalesce((out->>('atk_' || c))::numeric, 0) + allv,
          'def_' || c, coalesce((out->>('def_' || c))::numeric, 0) + allv, 'hp_' || c, coalesce((out->>('hp_' || c))::numeric, 0) + allv);
      END IF;
      IF c = ANY (dd.skill_classes) THEN
        out := out || jsonb_build_object('skill_' || c, coalesce((out->>('skill_' || c))::numeric, 0) + (s->>'skill')::numeric,
          'dealt_' || c, coalesce((out->>('dealt_' || c))::numeric, 0) + (s->>'awaken')::numeric);
      END IF;
    END LOOP;
  END LOOP;
  RETURN out || jsonb_build_object('names', names);
END $$;

CREATE OR REPLACE FUNCTION dispatch_march(p_type text, p_target_type text, p_target_id text,
  p_infantry bigint, p_cavalry bigint, p_archers bigint, p_siege bigint,
  p_from_camp boolean DEFAULT false) RETURNS uuid
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE
  me players := cf_me_for_update();
  t record; v_troops jsonb; v_secs int; v_id uuid; sh strongholds;
  v_camp camps; src players;
BEGIN
  src := me;
  IF p_from_camp THEN
    SELECT * INTO v_camp FROM camps WHERE player_id = me.id AND status = 'CAMPED' FOR UPDATE;
    IF NOT FOUND THEN RAISE EXCEPTION 'You have no camp set up in another realm.'; END IF;
    src.home_realm_id := v_camp.realm_id; src.pos_x := v_camp.pos_x; src.pos_y := v_camp.pos_y;
  END IF;

  IF p_type = 'ATTACK' THEN p_type := 'RAID'; END IF;
  IF p_type = 'GATHER' AND p_target_type NOT IN ('RESOURCE', 'RTILE') THEN
    RAISE EXCEPTION 'Gathering only works on resource sites and tiles.';
  END IF;
  IF p_type = 'RAID' AND p_target_type NOT IN ('KINGDOM','BASTION','STRONGHOLD','CAMP','LANDMARK','DRAGON','MONSTER','BANNER') THEN
    RAISE EXCEPTION 'Raids target kingdoms, bastions, strongholds, camps, landmarks, monsters or the dragon.';
  END IF;
  IF p_type = 'REINFORCE' AND p_target_type NOT IN ('STRONGHOLD','LANDMARK','KINGDOM') THEN
    RAISE EXCEPTION 'Only strongholds, landmarks and allied castles can be reinforced.';
  END IF;
  IF p_type NOT IN ('RAID','GATHER','REINFORCE') THEN RAISE EXCEPTION 'Unknown march type %', p_type; END IF;
  IF (SELECT count(*) FROM marches WHERE player_id = me.id AND status = 'MARCHING') >= cf_march_slots_of(me) THEN
    RAISE EXCEPTION 'All % march slots are busy. Wait for an army to return.', cf_march_slots_of(me);
  END IF;

  IF p_target_type IN ('MONSTER', 'RTILE') THEN
    t := cf_spawn_target(src, p_type, p_target_id);
  ELSIF p_target_type = 'DRAGON' THEN
    t := cf_dragon_target(src, p_target_id);
  ELSIF p_target_type = 'BANNER' THEN
    t := cf_banner_target(src, p_target_id);
  ELSIF p_target_type = 'LANDMARK' THEN
    t := cf_landmark_target(src, p_type, p_target_id);
  ELSIF p_type = 'REINFORCE' AND p_target_type = 'KINGDOM' THEN
    t := cf_embassy_target(src, p_target_id);
  ELSIF p_type = 'REINFORCE' THEN
    SELECT * INTO sh FROM strongholds WHERE id::text = p_target_id;
    IF NOT FOUND THEN RAISE EXCEPTION 'That stronghold has already fallen.'; END IF;
    IF sh.home_realm_id <> src.home_realm_id THEN
      RAISE EXCEPTION 'That stronghold is in another realm. Set up a camp there first.';
    END IF;
    IF NOT cf_can_reinforce(me, sh) THEN
      RAISE EXCEPTION 'Only their alliance and pact allies can reinforce, unless they call for aid.';
    END IF;
    SELECT sh.pos_x AS x, sh.pos_y AS y INTO t;
  ELSE
    t := cf_war_target(src, p_target_type, p_target_id);
  END IF;
  IF p_from_camp THEN
    v_troops := cf_take_camp_troops(v_camp, p_infantry, p_cavalry, p_archers, p_siege);
  ELSE
    v_troops := cf_take_troops(me, p_infantry, p_cavalry, p_archers, p_siege);
  END IF;
  IF p_target_type IN ('KINGDOM','STRONGHOLD','CAMP') AND p_type = 'RAID' THEN
    UPDATE players SET shield_until = NULL WHERE id = me.id;  -- attacking drops your own shield
  END IF;
  v_secs := cf_travel_seconds(src.pos_x, src.pos_y, t.x, t.y, me.alliance_id);

  INSERT INTO marches (player_id, realm_id, march_type, target_type, target_id,
                       start_x, start_y, target_x, target_y, departed_at, arrives_at,
                       troops_json, troop_power, status, camp_id)
  VALUES (me.id, src.home_realm_id, p_type, p_target_type, p_target_id,
          src.pos_x, src.pos_y, t.x, t.y, now(), now() + make_interval(secs => v_secs),
          v_troops, cf_troop_power(v_troops), 'MARCHING', v_camp.id)
  RETURNING id INTO v_id;
  -- part 78: the march takes the leading heroes that are free
  UPDATE marches SET heroes = ARRAY(SELECT x FROM unnest(me.march_heroes[1:cf_hero_slots(me.keep_level)]) x
                                     WHERE x <> ALL (cf_busy_heroes(me.id, v_id))
                                       AND EXISTS (SELECT 1 FROM player_heroes WHERE player_id = me.id AND hero_key = x AND stars >= 1))
   WHERE id = v_id;
  RETURN v_id;
END $$;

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
    IF (SELECT target_type FROM rallies WHERE id = v_id) = 'LANDMARK' THEN
      PERFORM cf_resolve_citadel_rally(v_id);
    ELSIF (SELECT target_type FROM rallies WHERE id = v_id) = 'BOSS' THEN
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
    PERFORM cf_march_hero_scope(v_id);   -- the march's own heroes (part 78)
    IF v_tt = 'MONSTER' THEN
      PERFORM cf_resolve_monster_march(v_id);
    ELSIF v_tt = 'RTILE' THEN
      PERFORM cf_resolve_tile_march(v_id);
    ELSIF v_tt = 'LANDMARK' THEN
      PERFORM cf_resolve_landmark_march(v_id);
    ELSIF v_tt = 'DRAGON' THEN
      PERFORM cf_resolve_dragon_march(v_id);
    ELSIF v_tt = 'BANNER' THEN
      PERFORM cf_resolve_banner_march(v_id);
    ELSE
      PERFORM cf_resolve_march(v_id);
    END IF;
    PERFORM set_config('cf.march_heroes', '', true);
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
  PERFORM cf_throne_tick();   -- Throne War calendar, scoring and Turret bolts (part 60)
  -- AI lords take their turns
  PERFORM cf_bot_tick();
  RETURN n;
END $$;

CREATE OR REPLACE FUNCTION my_heroes() RETURNS jsonb
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT jsonb_build_object('medals', p.hero_medals, 'tomes', p.hero_tomes, 'march', to_jsonb(p.march_heroes),
    'slots', cf_hero_slots(p.keep_level), 'busy', to_jsonb(cf_busy_heroes(p.id)), 'lord_level', cf_lord_level(p.honor),
    'heroes', coalesce((SELECT jsonb_agg(jsonb_build_object('key', h.hero_key, 'stars', h.stars, 'shards', h.shards,
        'level', h.level, 'xp', h.xp, 'skills', to_jsonb(h.skills), 'stats', cf_hero_stats(h, d)) ORDER BY d.sort)
      FROM player_heroes h JOIN hero_defs d ON d.key = h.hero_key WHERE h.player_id = p.id), '[]'::jsonb))
    FROM players p WHERE p.id = auth.uid()
$$;
