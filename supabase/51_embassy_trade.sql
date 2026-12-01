-- ===== 51: march slots from 1, Embassy reinforcements, alliance trade =====
-- March slots: 1 to start, +1 per Signal Runners (I-IV), so 5 at most.
-- Embassy: alliance members station troops in your castle (REINFORCE march to a KINGDOM). They fight
--   beside your own troops when the castle is raided or rallied, take losses in proportion, and stay
--   until they're recalled or sent home. Room: 2,000 per Alliance Hall level + Allied Garrisoning.
-- Trade: send Food, Timber, Stone and Gold to an alliance member. 20% tax, less Guild Supply Lines
--   (up to -20%). You can send up to 100,000 a day per Alliance Hall level (before tax).

CREATE OR REPLACE FUNCTION cf_march_slots(p_research jsonb) RETURNS int
LANGUAGE sql STABLE AS $$ SELECT 1 + cf_rstat(p_research, 'march_slots')::int $$;

-- ===== 51a: the Embassy =====

CREATE TABLE IF NOT EXISTS castle_reinforcements (
  host_id uuid NOT NULL REFERENCES players(id) ON DELETE CASCADE,
  player_id uuid NOT NULL REFERENCES players(id) ON DELETE CASCADE,
  troops_json jsonb NOT NULL DEFAULT '{}'::jsonb,
  arrived_at timestamptz NOT NULL DEFAULT now(),
  PRIMARY KEY (host_id, player_id)
);
ALTER TABLE castle_reinforcements ENABLE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS castle_reinforcements_read ON castle_reinforcements;
CREATE POLICY castle_reinforcements_read ON castle_reinforcements FOR SELECT
  USING (host_id = auth.uid() OR player_id = auth.uid());
GRANT SELECT ON castle_reinforcements TO authenticated;

-- How many allied troops a castle can hold.
CREATE OR REPLACE FUNCTION cf_embassy_cap(p players) RETURNS bigint
LANGUAGE sql STABLE AS $$ SELECT (2000 * GREATEST(p.alliance_hall_level, 1) + cf_rstat(p.research, 'reinforce_cap'))::bigint $$;

-- Everything stationed in a castle, as one army.
CREATE OR REPLACE FUNCTION cf_embassy_troops(p_host uuid) RETURNS jsonb
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT coalesce((SELECT jsonb_object_agg(k, s) FROM (
    SELECT k, sum(cf_tq(r.troops_json, k))::bigint AS s FROM castle_reinforcements r, unnest(cf_troop_keys()) k
     WHERE r.host_id = p_host GROUP BY k) x), '{}'::jsonb)
$$;

-- Room used: stationed troops plus reinforcements still on the road.
CREATE OR REPLACE FUNCTION cf_embassy_used(p_host uuid) RETURNS bigint
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT cf_unit_count(cf_embassy_troops(p_host))
       + coalesce((SELECT sum(cf_unit_count(troops_json)) FROM marches
                    WHERE march_type = 'REINFORCE' AND target_type = 'KINGDOM' AND target_id = p_host::text AND status = 'MARCHING'), 0)::bigint
$$;

-- Where a reinforcement march goes, after checking the castle is an ally's.
CREATE OR REPLACE FUNCTION cf_embassy_target(p_me players, p_host text, OUT x int, OUT y int)
LANGUAGE plpgsql STABLE SECURITY DEFINER SET search_path = public AS $$
DECLARE h players;
BEGIN
  SELECT * INTO h FROM players WHERE id::text = p_host;
  IF NOT FOUND THEN RAISE EXCEPTION 'That castle no longer exists.'; END IF;
  IF h.id = p_me.id THEN RAISE EXCEPTION 'Your troops are already home.'; END IF;
  IF p_me.alliance_id IS NULL OR h.alliance_id IS DISTINCT FROM p_me.alliance_id THEN
    RAISE EXCEPTION 'You can only reinforce lords in your alliance.';
  END IF;
  IF h.home_realm_id IS DISTINCT FROM p_me.home_realm_id THEN RAISE EXCEPTION 'That castle is in another realm.'; END IF;
  x := h.pos_x; y := h.pos_y;
END $$;

-- Splits the defenders' survivors between the castle's own troops and each ally stationed there
-- (same share of each troop type). Allies' fallen go half to their own hospitals. Returns the host's survivors.
CREATE OR REPLACE FUNCTION cf_embassy_split(p_host uuid, p_own jsonb, p_before jsonb, p_left jsonb) RETURNS jsonb
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE r castle_reinforcements; v jsonb; own_left jsonb;
BEGIN
  SELECT jsonb_object_agg(k, floor(cf_tq(p_own, k) * cf_tq(p_left, k)::numeric / GREATEST(cf_tq(p_before, k), 1))::bigint)
    INTO own_left FROM unnest(cf_troop_keys()) k;
  FOR r IN SELECT * FROM castle_reinforcements WHERE host_id = p_host FOR UPDATE LOOP
    SELECT jsonb_object_agg(k, floor(cf_tq(r.troops_json, k) * cf_tq(p_left, k)::numeric / GREATEST(cf_tq(p_before, k), 1))::bigint)
      INTO v FROM unnest(cf_troop_keys()) k;
    PERFORM cf_hospitalize(r.player_id, r.troops_json, v, 0.5);
    IF cf_unit_count(v) = 0 THEN
      DELETE FROM castle_reinforcements WHERE host_id = r.host_id AND player_id = r.player_id;
    ELSE
      UPDATE castle_reinforcements SET troops_json = v WHERE host_id = r.host_id AND player_id = r.player_id;
    END IF;
  END LOOP;
  RETURN own_left;
END $$;

-- A reinforcement march arrives: station the troops (anything over the room goes home).
CREATE OR REPLACE FUNCTION cf_embassy_arrive(m marches, att players) RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE h players; room bigint; t jsonb := m.troops_json; n bigint := cf_unit_count(m.troops_json); keep jsonb;
BEGIN
  SELECT * INTO h FROM players WHERE id::text = m.target_id FOR UPDATE;
  IF NOT FOUND OR att.alliance_id IS NULL OR h.alliance_id IS DISTINCT FROM att.alliance_id THEN
    PERFORM cf_march_home(m, t); RETURN;
  END IF;
  room := GREATEST(cf_embassy_cap(h) - cf_unit_count(cf_embassy_troops(h.id)), 0);
  IF room <= 0 THEN PERFORM cf_march_home(m, t); RETURN; END IF;
  keep := CASE WHEN n <= room THEN t ELSE cf_scale_troops(t, room::numeric / n) END;
  IF n > room THEN PERFORM cf_march_home(m, cf_add_troops(t, cf_scale_troops(keep, -1))); END IF;
  INSERT INTO castle_reinforcements (host_id, player_id, troops_json) VALUES (h.id, att.id, keep)
  ON CONFLICT (host_id, player_id) DO UPDATE SET troops_json = cf_add_troops(castle_reinforcements.troops_json, EXCLUDED.troops_json);
  IF h.alliance_id IS NOT NULL THEN
    PERFORM cf_system_message(h.alliance_id, left(format('%s stationed %s troops in %s''s castle.', att.username, cf_unit_count(keep), h.username), 300));
  END IF;
END $$;

-- Your troops come home from an ally's castle (instantly, like other returns).
CREATE OR REPLACE FUNCTION recall_reinforcement(p_host uuid) RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE p players := cf_me_for_update(); r castle_reinforcements;
BEGIN
  DELETE FROM castle_reinforcements WHERE host_id = p_host AND player_id = p.id RETURNING * INTO r;
  IF r.player_id IS NULL THEN RAISE EXCEPTION 'You have no troops in that castle.'; END IF;
  PERFORM cf_return_troops(p.id, r.troops_json);
  SELECT * INTO p FROM players WHERE id = p.id;
  RETURN p;
END $$;

-- Send an ally's troops home from your castle.
CREATE OR REPLACE FUNCTION dismiss_reinforcement(p_player uuid) RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE p players := cf_me_for_update(); r castle_reinforcements;
BEGIN
  DELETE FROM castle_reinforcements WHERE host_id = p.id AND player_id = p_player RETURNING * INTO r;
  IF r.player_id IS NULL THEN RAISE EXCEPTION 'Those troops have already left.'; END IF;
  PERFORM cf_return_troops(r.player_id, r.troops_json);
  RETURN p;
END $$;

-- Leaving an alliance sends everyone home: run it whenever a player's alliance changes.
CREATE OR REPLACE FUNCTION cf_embassy_on_alliance_change() RETURNS trigger
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE r castle_reinforcements;
BEGIN
  IF NEW.alliance_id IS DISTINCT FROM OLD.alliance_id THEN
    FOR r IN DELETE FROM castle_reinforcements WHERE host_id = NEW.id OR player_id = NEW.id RETURNING * LOOP
      PERFORM cf_return_troops(r.player_id, r.troops_json);
    END LOOP;
  END IF;
  RETURN NEW;
END $$;
DROP TRIGGER IF EXISTS trg_embassy_alliance ON players;
CREATE TRIGGER trg_embassy_alliance AFTER UPDATE OF alliance_id ON players
  FOR EACH ROW EXECUTE FUNCTION cf_embassy_on_alliance_change();

-- What the app shows: your castle's room and guests, and where your own troops are stationed.
CREATE OR REPLACE FUNCTION my_embassy() RETURNS jsonb
LANGUAGE plpgsql STABLE SECURITY DEFINER SET search_path = public AS $$
DECLARE p players;
BEGIN
  SELECT * INTO p FROM players WHERE id = auth.uid();
  IF NOT FOUND THEN RETURN '{}'::jsonb; END IF;
  RETURN jsonb_build_object(
    'cap', cf_embassy_cap(p), 'used', cf_embassy_used(p.id),
    'guests', coalesce((SELECT jsonb_agg(jsonb_build_object('player_id', r.player_id, 'name', pl.username,
                 'troops', r.troops_json, 'count', cf_unit_count(r.troops_json)) ORDER BY r.arrived_at)
               FROM castle_reinforcements r JOIN players pl ON pl.id = r.player_id WHERE r.host_id = p.id), '[]'::jsonb),
    'stationed', coalesce((SELECT jsonb_agg(jsonb_build_object('host_id', r.host_id, 'name', h.username,
                 'troops', r.troops_json, 'count', cf_unit_count(r.troops_json)) ORDER BY r.arrived_at)
               FROM castle_reinforcements r JOIN players h ON h.id = r.host_id WHERE r.player_id = p.id), '[]'::jsonb));
END $$;

-- ===== 51b: alliance trade =====

CREATE TABLE IF NOT EXISTS trade_log (
  id bigserial PRIMARY KEY,
  sender_id uuid NOT NULL REFERENCES players(id) ON DELETE CASCADE,
  receiver_id uuid NOT NULL REFERENCES players(id) ON DELETE CASCADE,
  food bigint NOT NULL DEFAULT 0, timber bigint NOT NULL DEFAULT 0, stone bigint NOT NULL DEFAULT 0, gold bigint NOT NULL DEFAULT 0,
  tax_pct numeric NOT NULL DEFAULT 0,
  created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS trade_log_sender_day ON trade_log (sender_id, created_at);
ALTER TABLE trade_log ENABLE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS trade_log_read ON trade_log;
CREATE POLICY trade_log_read ON trade_log FOR SELECT USING (sender_id = auth.uid() OR receiver_id = auth.uid());
GRANT SELECT ON trade_log TO authenticated;

-- Trade tax in percent: 20, less Guild Supply Lines.
CREATE OR REPLACE FUNCTION cf_trade_tax(p players) RETURNS numeric
LANGUAGE sql STABLE AS $$ SELECT GREATEST(20 - cf_rstat(p.research, 'trade_tax'), 0) $$;

-- How much you can send a day (before tax): 100,000 per Alliance Hall level.
CREATE OR REPLACE FUNCTION cf_trade_daily_cap(p players) RETURNS bigint
LANGUAGE sql STABLE AS $$ SELECT 100000::bigint * GREATEST(p.alliance_hall_level, 1) $$;

CREATE OR REPLACE FUNCTION cf_trade_sent_today(p_player uuid) RETURNS bigint
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT coalesce(sum(food + timber + stone + gold), 0)::bigint FROM trade_log
   WHERE sender_id = p_player AND created_at >= date_trunc('day', now() AT TIME ZONE 'UTC') AT TIME ZONE 'UTC'
$$;

CREATE OR REPLACE FUNCTION send_resources(p_to uuid, p_food bigint, p_timber bigint, p_stone bigint, p_gold bigint) RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE
  p players := cf_me_for_update(); r players; tax numeric; total bigint; sent bigint; keep numeric;
  f bigint := coalesce(p_food, 0); t bigint := coalesce(p_timber, 0); s bigint := coalesce(p_stone, 0); g bigint := coalesce(p_gold, 0);
BEGIN
  IF f < 0 OR t < 0 OR s < 0 OR g < 0 THEN RAISE EXCEPTION 'Amounts must be positive.'; END IF;
  total := f + t + s + g;
  IF total = 0 THEN RAISE EXCEPTION 'Choose what to send.'; END IF;
  SELECT * INTO r FROM players WHERE id = p_to FOR UPDATE;
  IF NOT FOUND THEN RAISE EXCEPTION 'That lord no longer exists.'; END IF;
  IF r.id = p.id THEN RAISE EXCEPTION 'You cannot trade with yourself.'; END IF;
  IF p.alliance_id IS NULL OR r.alliance_id IS DISTINCT FROM p.alliance_id THEN
    RAISE EXCEPTION 'You can only send resources to lords in your alliance.';
  END IF;
  IF p.food < f OR p.timber < t OR p.stone < s OR p.gold < g THEN RAISE EXCEPTION 'You don''t have that much.'; END IF;
  sent := cf_trade_sent_today(p.id);
  IF sent + total > cf_trade_daily_cap(p) THEN
    RAISE EXCEPTION 'You can send % more today (% a day, raise it with the Alliance Hall).',
      GREATEST(cf_trade_daily_cap(p) - sent, 0), cf_trade_daily_cap(p);
  END IF;
  tax := cf_trade_tax(p);
  keep := 1 - tax / 100;
  UPDATE players SET food = food - f, timber = timber - t, stone = stone - s, gold = gold - g WHERE id = p.id RETURNING * INTO p;
  UPDATE players SET food = food + floor(f * keep), timber = timber + floor(t * keep),
                     stone = stone + floor(s * keep), gold = gold + floor(g * keep) WHERE id = r.id;
  INSERT INTO trade_log (sender_id, receiver_id, food, timber, stone, gold, tax_pct) VALUES (p.id, r.id, f, t, s, g, tax);
  PERFORM cf_system_message(p.alliance_id, left(format('%s sent %s resources to %s.', p.username, floor(total * keep), r.username), 300));
  RETURN p;
END $$;

-- What the app shows in the trade dialog.
CREATE OR REPLACE FUNCTION my_trade_status() RETURNS jsonb
LANGUAGE plpgsql STABLE SECURITY DEFINER SET search_path = public AS $$
DECLARE p players;
BEGIN
  SELECT * INTO p FROM players WHERE id = auth.uid();
  IF NOT FOUND THEN RETURN '{}'::jsonb; END IF;
  RETURN jsonb_build_object('tax_pct', cf_trade_tax(p), 'daily_cap', cf_trade_daily_cap(p), 'sent_today', cf_trade_sent_today(p.id));
END $$;

REVOKE ALL ON FUNCTION cf_embassy_troops(uuid), cf_embassy_used(uuid), cf_embassy_split(uuid, jsonb, jsonb, jsonb),
  cf_embassy_arrive(marches, players), cf_embassy_target(players, text), cf_trade_sent_today(uuid) FROM PUBLIC, anon, authenticated;
REVOKE ALL ON FUNCTION recall_reinforcement(uuid), dismiss_reinforcement(uuid), my_embassy(),
  send_resources(uuid, bigint, bigint, bigint, bigint), my_trade_status() FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION recall_reinforcement(uuid), dismiss_reinforcement(uuid), my_embassy(),
  send_resources(uuid, bigint, bigint, bigint, bigint), my_trade_status() TO authenticated;

-- ===== 51c: reinforcement marches can go to an ally's castle (dispatch_march from part 50) =====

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
  IF p_type = 'GATHER' AND p_target_type <> 'RESOURCE' THEN
    RAISE EXCEPTION 'Gathering only works on resource sites.';
  END IF;
  IF p_type = 'RAID' AND p_target_type NOT IN ('KINGDOM','BASTION','STRONGHOLD','CAMP','LANDMARK','DRAGON') THEN
    RAISE EXCEPTION 'Raids target kingdoms, bastions, strongholds, camps, landmarks or the dragon.';
  END IF;
  IF p_type = 'REINFORCE' AND p_target_type NOT IN ('STRONGHOLD','LANDMARK','KINGDOM') THEN
    RAISE EXCEPTION 'Only strongholds, landmarks and allied castles can be reinforced.';
  END IF;
  IF p_type NOT IN ('RAID','GATHER','REINFORCE') THEN RAISE EXCEPTION 'Unknown march type %', p_type; END IF;
  IF (SELECT count(*) FROM marches WHERE player_id = me.id AND status = 'MARCHING') >= cf_march_slots(me.research) THEN
    RAISE EXCEPTION 'All % march slots are busy. Wait for an army to return.', cf_march_slots(me.research);
  END IF;

  IF p_target_type = 'DRAGON' THEN
    t := cf_dragon_target(src, p_target_id);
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
  RETURN v_id;
END $$;

CREATE OR REPLACE FUNCTION dispatch_march(p_type text, p_target_type text, p_target_id text,
  p_troops jsonb, p_from_camp boolean DEFAULT false) RETURNS uuid
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE v_id uuid; me players; node world_nodes; res text; pct numeric;
BEGIN
  SELECT * INTO me FROM players WHERE id = auth.uid();
  IF FOUND AND cf_unit_count(p_troops) > cf_march_cap(me) THEN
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
  -- gathering research: the army reaches the site sooner
  IF upper(p_type) = 'GATHER' THEN
    SELECT * INTO node FROM world_nodes WHERE id = p_target_id;
    IF FOUND THEN
      res := CASE GREATEST(coalesce(node.reward_food, 0), coalesce(node.reward_timber, 0), coalesce(node.reward_stone, 0), coalesce(node.reward_gold, 0))
               WHEN coalesce(node.reward_gold, 0) THEN 'gold' WHEN coalesce(node.reward_stone, 0) THEN 'stone'
               WHEN coalesce(node.reward_timber, 0) THEN 'timber' ELSE 'food' END;
      pct := LEAST(cf_rstat(me.research, 'gather_' || res), 75);
      IF pct > 0 THEN
        UPDATE marches SET arrives_at = departed_at + (arrives_at - departed_at) * (1 - pct / 100) WHERE id = v_id;
      END IF;
    END IF;
  END IF;
  RETURN v_id;
END $$;

-- ===== 51d: allies in your castle fight beside you (cf_resolve_march / cf_resolve_rally from part 50) =====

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
  v_sim jsonb; v_ab jsonb; v_db jsonb; v_before jsonb;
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
    -- Pack Mules: troops carry more home from a site
    node.reward_food := round(coalesce(node.reward_food, 0) * (1 + cf_rstat(att.research, 'load') / 100));
    node.reward_timber := round(coalesce(node.reward_timber, 0) * (1 + cf_rstat(att.research, 'load') / 100));
    node.reward_stone := round(coalesce(node.reward_stone, 0) * (1 + cf_rstat(att.research, 'load') / 100));
    node.reward_gold := round(coalesce(node.reward_gold, 0) * (1 + cf_rstat(att.research, 'load') / 100));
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
    v_aw := cf_hospitalize(att.id, m.troops_json, v_left, 0.5);   -- some of the fallen are carried home wounded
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
    v_aw := cf_hospitalize(att.id, m.troops_json, v_left, 0.5);   -- some of the fallen are carried home wounded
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
  v_own := cf_player_troops(def);
  v_before := cf_add_troops(v_own, cf_embassy_troops(def.id));   -- allies stationed here fight too
  v_ab := cf_sim_buffs(att, 'KINGDOM', false, false); v_db := cf_sim_buffs(def, 'KINGDOM', false, true);
  v_sim := cf_battle_sim(m.troops_json, cf_tier_mults(att.troop_tiers), v_ab, v_before, cf_tier_mults(def.troop_tiers), v_db,
                         cf_wall_hp(def), def.traps, cf_trap_buff(def), hashtext(m.id::text));
  v_edge := cf_counter_edge(m.troops_json, v_before);   -- shown as army mix
  v_atk := (v_sim->>'att_str')::numeric; v_def := (v_sim->>'def_str')::numeric; v_tp := (v_sim->>'trap_kills')::numeric;
  v_left := cf_sim_back(m.troops_json, v_sim->'att_left', 0.30);
  v_def_left := cf_sim_back(v_before, v_sim->'def_left', 0.35);
  SELECT (v_sim->>'victory')::boolean AS victory, 1 - cf_unit_count(v_left)::numeric / GREATEST(cf_unit_count(m.troops_json), 1) AS att_loss,
         0::numeric AS def_loss INTO c;
  v_def_losses := cf_unit_count(v_before) - cf_unit_count(v_def_left);
  v_own_left := cf_embassy_split(def.id, v_own, v_before, v_def_left);
  v_dw := cf_hospitalize(def.id, v_own, v_own_left, 0.9);   -- defenders mostly survive, wounded
  v_tl := cf_trap_count(def.traps,'SPIKES') + cf_trap_count(def.traps,'OIL') + cf_trap_count(def.traps,'CROSSBOWS')
          - cf_trap_count(v_sim->'traps_left','SPIKES') - cf_trap_count(v_sim->'traps_left','OIL') - cf_trap_count(v_sim->'traps_left','CROSSBOWS');
  UPDATE players SET traps = v_sim->'traps_left' WHERE id = def.id;

  IF c.victory THEN
    v_carry := round(GREATEST(cf_unit_count(v_left) * 20, 200) / 4 * (1 + cf_rstat(att.research, 'load') / 100));   -- each resource up to a quarter of carry
    v_safe := cf_vault_safe(def);         -- the Storehouse hides this much of each
    lf := LEAST(floor(GREATEST(def.food - v_safe, 0) * 0.15)::bigint, v_carry);
    lt := LEAST(floor(GREATEST(def.timber - v_safe, 0) * 0.15)::bigint, v_carry);
    ls := LEAST(floor(GREATEST(def.stone - v_safe, 0) * 0.15)::bigint, v_carry);
    lg := LEAST(floor(GREATEST(def.gold - v_safe, 0) * 0.15)::bigint, v_carry);
  END IF;

  UPDATE players SET infantry = cf_tq(v_own_left,'infantry'), cavalry = cf_tq(v_own_left,'cavalry'),
                     archers = cf_tq(v_own_left,'archers'), siege = cf_tq(v_own_left,'siege'),
                     pikemen = cf_tq(v_own_left,'pikemen'), mages = cf_tq(v_own_left,'mages'),
                     food = food - lf, timber = timber - lt, stone = stone - ls, gold = gold - lg,
                     honor = honor + CASE WHEN c.victory THEN 0 ELSE 60 END
   WHERE id = def.id;
  PERFORM cf_march_home(m, v_left);
  v_aw := cf_hospitalize(att.id, m.troops_json, v_left, 0.7);   -- most of the badly wounded are carried home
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
  v_sim jsonb; v_ab jsonb; v_db jsonb; v_before jsonb; v_back jsonb; lead players; k text;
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
    v_own := cf_player_troops(def);
    v_before := cf_add_troops(v_own, cf_embassy_troops(def.id));
    v_ab := cf_sim_buffs(lead, 'KINGDOM', true, false); v_db := cf_sim_buffs(def, 'KINGDOM', false, true);
    v_sim := cf_battle_sim(v_army,
      (SELECT jsonb_object_agg(kk, mm) FROM (
         SELECT kk, coalesce(sum(cf_tq(rp.troops_json, kk) * cf_tier_mult(cf_troop_tier(pl.troop_tiers, kk)))
                / NULLIF(sum(cf_tq(rp.troops_json, kk)), 0), 1) mm
           FROM rally_participants rp JOIN players pl ON pl.id = rp.player_id, unnest(cf_troop_keys()) kk
          WHERE rp.rally_id = r.id GROUP BY kk) q),
      v_ab, v_before, cf_tier_mults(def.troop_tiers), v_db, cf_wall_hp(def), def.traps, cf_trap_buff(def), hashtext(r.id::text));
    v_back := cf_sim_back(v_army, v_sim->'att_left', 0.30);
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
      v_carry := round(GREATEST(round(v_units * (1 - c.att_loss)) * 20, 200)::bigint / 4
                 * (1 + cf_rstat((SELECT research FROM players WHERE id = r.leader_id), 'load') / 100));
      v_safe := cf_vault_safe(def);
      lf := LEAST(floor(GREATEST(def.food - v_safe, 0) * 0.25)::bigint, v_carry);
      lt := LEAST(floor(GREATEST(def.timber - v_safe, 0) * 0.25)::bigint, v_carry);
      ls := LEAST(floor(GREATEST(def.stone - v_safe, 0) * 0.25)::bigint, v_carry);
      lg := LEAST(floor(GREATEST(def.gold - v_safe, 0) * 0.25)::bigint, v_carry);
    END IF;
  END IF;

  IF r.target_type = 'KINGDOM' THEN
    v_def_left := cf_sim_back(v_before, v_sim->'def_left', 0.35);
    v_def_losses := cf_unit_count(v_before) - cf_unit_count(v_def_left);
    v_own_left := cf_embassy_split(def.id, v_own, v_before, v_def_left);
    v_dw := cf_hospitalize(def.id, v_own, v_own_left, 0.9);
    v_tl := cf_trap_count(def.traps,'SPIKES') + cf_trap_count(def.traps,'OIL') + cf_trap_count(def.traps,'CROSSBOWS')
            - cf_trap_count(v_sim->'traps_left','SPIKES') - cf_trap_count(v_sim->'traps_left','OIL') - cf_trap_count(v_sim->'traps_left','CROSSBOWS');
    UPDATE players SET traps = cf_traps_recovered(def, v_sim->'traps_left') WHERE id = def.id;
    UPDATE players SET infantry = cf_tq(v_own_left,'infantry'), cavalry = cf_tq(v_own_left,'cavalry'),
                       archers = cf_tq(v_own_left,'archers'), siege = cf_tq(v_own_left,'siege'),
                       pikemen = cf_tq(v_own_left,'pikemen'), mages = cf_tq(v_own_left,'mages'),
                       food = food - lf, timber = timber - lt, stone = stone - ls, gold = gold - lg,
                       honor = honor + CASE WHEN c.victory THEN 0 ELSE 100 END
     WHERE id = def.id;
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
    v_aw := v_aw + cf_hospitalize(p.player_id, p.troops_json, v_left, CASE WHEN v_sim IS NOT NULL THEN 0.7 ELSE 0.5 END);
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
