-- ===== Crownfall part 19: new troops and battle counters =====
-- Two new units: Ironwall Pikemen (Barracks Lv 3) and Emberveil Mages (Keep Lv 5).
-- Battles now weigh army mix: each side gets an edge (or a penalty) from what it brings against
-- what it faces.

-- ===== 19a: the new units =====
ALTER TABLE players ADD COLUMN IF NOT EXISTS pikemen bigint NOT NULL DEFAULT 0 CHECK (pikemen >= 0);
ALTER TABLE players ADD COLUMN IF NOT EXISTS mages   bigint NOT NULL DEFAULT 0 CHECK (mages >= 0);
-- How much the army mix helped (+) or hurt (-) the attacker, in percent, for the battle report.
ALTER TABLE battle_logs ADD COLUMN IF NOT EXISTS counter_pct int NOT NULL DEFAULT 0;

CREATE OR REPLACE FUNCTION cf_troop_base(p_key text,
  OUT food int, OUT timber int, OUT stone int, OUT gold int, OUT sec_per_unit int, OUT building text)
LANGUAGE plpgsql IMMUTABLE AS $$
BEGIN
  CASE p_key
    WHEN 'INFANTRY' THEN food:=12; timber:=8;  stone:=4;  gold:=3;  sec_per_unit:=1; building:='BARRACKS';
    WHEN 'CAVALRY'  THEN food:=18; timber:=10; stone:=6;  gold:=8;  sec_per_unit:=1; building:='STABLES';
    WHEN 'ARCHERS'  THEN food:=10; timber:=14; stone:=4;  gold:=5;  sec_per_unit:=1; building:='ARCHERY';
    WHEN 'SIEGE'    THEN food:=14; timber:=28; stone:=24; gold:=16; sec_per_unit:=2; building:='SIEGE';
    WHEN 'PIKEMEN'  THEN food:=11; timber:=14; stone:=6;  gold:=4;  sec_per_unit:=1; building:='BARRACKS';
    WHEN 'MAGES'    THEN food:=16; timber:=6;  stone:=10; gold:=24; sec_per_unit:=2; building:='KEEP';
    ELSE RAISE EXCEPTION 'Unknown troop type %', p_key;
  END CASE;
END $$;

-- Building level each unit needs before it can be trained.
CREATE OR REPLACE FUNCTION cf_troop_unlock(p_key text, OUT building text, OUT min_level int)
LANGUAGE sql IMMUTABLE AS $$
  SELECT CASE p_key WHEN 'PIKEMEN' THEN 'BARRACKS' WHEN 'MAGES' THEN 'KEEP' ELSE NULL END,
         CASE p_key WHEN 'PIKEMEN' THEN 3 WHEN 'MAGES' THEN 5 ELSE 1 END
$$;

CREATE OR REPLACE FUNCTION cf_power_trigger() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
  NEW.power := NEW.keep_level * 450
    + (NEW.barracks_level + NEW.stables_level + NEW.archery_level + NEW.siege_level + NEW.alliance_hall_level) * 160
    + (NEW.farm_level + NEW.lumber_level + NEW.quarry_level + NEW.mint_level) * 110
    + NEW.infantry * 10 + NEW.cavalry * 16 + NEW.archers * 12 + NEW.siege * 30
    + NEW.pikemen * 11 + NEW.mages * 22
    + NEW.honor;
  RETURN NEW;
END $$;

CREATE OR REPLACE FUNCTION start_troop_training(p_troop text, p_qty int) RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE
  p players := cf_me_for_update();
  t record; u record;
  q int := LEAST(GREATEST(coalesce(p_qty, 1), 1), 500);
  blvl int; ulvl int;
  speed numeric;
  secs int;
BEGIN
  t := cf_troop_base(p_troop);
  u := cf_troop_unlock(p_troop);
  IF u.building IS NOT NULL THEN
    EXECUTE format('SELECT %I FROM players WHERE id = $1', lower(u.building) || '_level') INTO ulvl USING p.id;
    IF ulvl < u.min_level THEN
      RAISE EXCEPTION '% unlock at % level %.', initcap(lower(p_troop)),
        CASE u.building WHEN 'KEEP' THEN 'Keep' ELSE 'Barracks' END, u.min_level;
    END IF;
  END IF;
  IF p.train_key IS NOT NULL THEN RAISE EXCEPTION 'Troops are already training.'; END IF;
  IF p.food < t.food * q OR p.timber < t.timber * q OR p.stone < t.stone * q OR p.gold < t.gold * q THEN
    RAISE EXCEPTION 'Insufficient resources to train % troops.', q;
  END IF;
  EXECUTE format('SELECT %I FROM players WHERE id = $1', lower(t.building) || '_level') INTO blvl USING p.id;
  speed := GREATEST(1 - (blvl - 1) * 0.04, 0.45);
  secs  := LEAST(GREATEST(round(q * t.sec_per_unit * 0.65 * speed)::int, 8), 120);

  UPDATE players SET
    food = food - t.food * q, timber = timber - t.timber * q,
    stone = stone - t.stone * q, gold = gold - t.gold * q,
    train_key = p_troop, train_qty = q,
    train_ends_at = now() + make_interval(secs => secs)
  WHERE id = p.id
  RETURNING * INTO p;
  RETURN p;
END $$;

-- ===== 19b: troop helpers know all six units, and the counter table =====

CREATE OR REPLACE FUNCTION cf_troop_keys() RETURNS text[]
LANGUAGE sql IMMUTABLE AS $$ SELECT ARRAY['infantry','cavalry','archers','siege','pikemen','mages'] $$;

CREATE OR REPLACE FUNCTION cf_unit_power(k text) RETURNS int
LANGUAGE sql IMMUTABLE AS $$
  SELECT CASE k WHEN 'infantry' THEN 10 WHEN 'cavalry' THEN 16 WHEN 'archers' THEN 12
                WHEN 'siege' THEN 30 WHEN 'pikemen' THEN 11 WHEN 'mages' THEN 22 ELSE 0 END
$$;

CREATE OR REPLACE FUNCTION cf_troop_power(t jsonb) RETURNS bigint
LANGUAGE sql IMMUTABLE AS $$
  SELECT coalesce(sum(cf_tq(t, k) * cf_unit_power(k)), 0)::bigint FROM unnest(cf_troop_keys()) k
$$;

CREATE OR REPLACE FUNCTION cf_unit_count(t jsonb) RETURNS bigint
LANGUAGE sql IMMUTABLE AS $$
  SELECT coalesce(sum(cf_tq(t, k)), 0)::bigint FROM unnest(cf_troop_keys()) k
$$;

CREATE OR REPLACE FUNCTION cf_scale_troops(t jsonb, keep numeric) RETURNS jsonb
LANGUAGE sql IMMUTABLE AS $$
  SELECT jsonb_object_agg(k, floor(cf_tq(t, k) * keep)::bigint) FROM unnest(cf_troop_keys()) k
$$;

CREATE OR REPLACE FUNCTION cf_add_troops(a jsonb, b jsonb) RETURNS jsonb
LANGUAGE sql IMMUTABLE AS $$
  SELECT jsonb_object_agg(k, cf_tq(a, k) + cf_tq(b, k)) FROM unnest(cf_troop_keys()) k
$$;

CREATE OR REPLACE FUNCTION cf_player_troops(p players) RETURNS jsonb
LANGUAGE sql STABLE AS $$
  SELECT jsonb_build_object('infantry', p.infantry, 'cavalry', p.cavalry, 'archers', p.archers,
                            'siege', p.siege, 'pikemen', p.pikemen, 'mages', p.mages)
$$;

-- How hard unit x hits unit y. 1 = even, above 1 = strong against, below 1 = weak against.
--   Infantry beat Cavalry, Cavalry beat Archers, Archers beat Infantry.
--   Pikemen crush Cavalry but fall to Archers. Mages burn Infantry and Pikemen but fear Cavalry.
CREATE OR REPLACE FUNCTION cf_counter_bonus(x text, y text) RETURNS numeric
LANGUAGE sql IMMUTABLE AS $$
  SELECT CASE x
    WHEN 'infantry' THEN CASE y WHEN 'cavalry' THEN 1.3 WHEN 'archers' THEN 0.75 WHEN 'mages' THEN 1.15 ELSE 1 END
    WHEN 'cavalry'  THEN CASE y WHEN 'archers' THEN 1.3 WHEN 'infantry' THEN 0.75 WHEN 'pikemen' THEN 0.6
                                WHEN 'mages' THEN 1.4 WHEN 'siege' THEN 1.2 ELSE 1 END
    WHEN 'archers'  THEN CASE y WHEN 'infantry' THEN 1.3 WHEN 'pikemen' THEN 1.3 WHEN 'cavalry' THEN 0.75 ELSE 1 END
    WHEN 'pikemen'  THEN CASE y WHEN 'cavalry' THEN 1.6 WHEN 'archers' THEN 0.7 WHEN 'mages' THEN 0.85 ELSE 1 END
    WHEN 'mages'    THEN CASE y WHEN 'infantry' THEN 1.4 WHEN 'pikemen' THEN 1.4 WHEN 'cavalry' THEN 0.7
                                WHEN 'siege' THEN 1.15 ELSE 1 END
    ELSE 1 END
$$;

-- How well army a's mix fits against army d's mix (power-weighted average of the table above).
CREATE OR REPLACE FUNCTION cf_counter_mult(a jsonb, d jsonb) RETURNS numeric
LANGUAGE sql IMMUTABLE AS $$
  SELECT CASE WHEN cf_troop_power(a) = 0 OR cf_troop_power(d) = 0 THEN 1 ELSE
    (SELECT sum(cf_tq(a, x) * cf_unit_power(x) * cf_tq(d, y) * cf_unit_power(y) * cf_counter_bonus(x, y))
       FROM unnest(cf_troop_keys()) x, unnest(cf_troop_keys()) y)
    / (cf_troop_power(a)::numeric * cf_troop_power(d)) END
$$;

-- The attacker's edge: how much better its mix suits this fight than the defender's does.
-- Multiplies the attacker's strength; capped to 0.7..1.4 so numbers still matter most.
CREATE OR REPLACE FUNCTION cf_counter_edge(att jsonb, def jsonb) RETURNS numeric
LANGUAGE sql IMMUTABLE AS $$
  SELECT LEAST(GREATEST(cf_counter_mult(att, def) / GREATEST(cf_counter_mult(def, att), 0.01), 0.7), 1.4)
$$;

-- ===== 19c: sending the new units out =====
-- The existing march, rally and expedition functions take infantry/cavalry/archers/siege.
-- New versions take a whole army as JSON. They pass the pikemen and mages to the troop-taking
-- helper through a setting that lives only for that one call, then run the existing function.

CREATE OR REPLACE FUNCTION cf_extra_troops() RETURNS jsonb
LANGUAGE plpgsql AS $$
DECLARE v text := current_setting('cf.extra_troops', true);
BEGIN
  PERFORM set_config('cf.extra_troops', '', true);   -- used once
  RETURN CASE WHEN v IS NULL OR v = '' THEN '{}'::jsonb ELSE v::jsonb END;
END $$;

CREATE OR REPLACE FUNCTION cf_set_extra_troops(t jsonb) RETURNS void
LANGUAGE sql AS $$
  SELECT set_config('cf.extra_troops',
    jsonb_build_object('pikemen', GREATEST(cf_tq(t, 'pikemen'), 0), 'mages', GREATEST(cf_tq(t, 'mages'), 0))::text, true)
$$;

CREATE OR REPLACE FUNCTION cf_take_troops(p players, i bigint, c bigint, a bigint, s bigint) RETURNS jsonb
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE x jsonb := cf_extra_troops(); pk bigint; mg bigint;
BEGIN
  i := coalesce(i, 0); c := coalesce(c, 0); a := coalesce(a, 0); s := coalesce(s, 0);
  pk := cf_tq(x, 'pikemen'); mg := cf_tq(x, 'mages');
  IF LEAST(i, c, a, s, pk, mg) < 0 THEN RAISE EXCEPTION 'Troop counts cannot be negative.'; END IF;
  IF i + c + a + s + pk + mg <= 0 THEN RAISE EXCEPTION 'Select at least 1 troop to march.'; END IF;
  SELECT * INTO p FROM players WHERE id = p.id;     -- fresh counts
  IF i > p.infantry OR c > p.cavalry OR a > p.archers OR s > p.siege OR pk > p.pikemen OR mg > p.mages THEN
    RAISE EXCEPTION 'You do not have that many troops at home.';
  END IF;
  UPDATE players SET infantry = infantry - i, cavalry = cavalry - c, archers = archers - a, siege = siege - s,
                     pikemen = pikemen - pk, mages = mages - mg
   WHERE id = p.id;
  RETURN jsonb_build_object('infantry', i, 'cavalry', c, 'archers', a, 'siege', s, 'pikemen', pk, 'mages', mg);
END $$;

CREATE OR REPLACE FUNCTION cf_take_camp_troops(c camps, i bigint, cv bigint, a bigint, s bigint) RETURNS jsonb
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE x jsonb := cf_extra_troops(); v_take jsonb; v_left jsonb; k text;
BEGIN
  v_take := jsonb_build_object('infantry', coalesce(i, 0), 'cavalry', coalesce(cv, 0), 'archers', coalesce(a, 0),
              'siege', coalesce(s, 0), 'pikemen', cf_tq(x, 'pikemen'), 'mages', cf_tq(x, 'mages'));
  FOREACH k IN ARRAY cf_troop_keys() LOOP
    IF cf_tq(v_take, k) < 0 THEN RAISE EXCEPTION 'Troop counts cannot be negative.'; END IF;
    IF cf_tq(v_take, k) > cf_tq(c.troops_json, k) THEN RAISE EXCEPTION 'Your camp does not have that many troops.'; END IF;
  END LOOP;
  IF cf_unit_count(v_take) <= 0 THEN RAISE EXCEPTION 'Select at least 1 troop to march.'; END IF;
  v_left := cf_add_troops(c.troops_json, cf_scale_troops(v_take, -1));
  UPDATE camps SET troops_json = v_left, troop_power = cf_troop_power(v_left) WHERE id = c.id;
  RETURN v_take;
END $$;

CREATE OR REPLACE FUNCTION cf_return_troops(p_player uuid, t jsonb) RETURNS void
LANGUAGE sql SECURITY DEFINER SET search_path = public AS $$
  UPDATE players SET infantry = infantry + cf_tq(t,'infantry'), cavalry = cavalry + cf_tq(t,'cavalry'),
                     archers = archers + cf_tq(t,'archers'), siege = siege + cf_tq(t,'siege'),
                     pikemen = pikemen + cf_tq(t,'pikemen'), mages = mages + cf_tq(t,'mages')
   WHERE id = p_player;
$$;

-- Army-as-JSON versions the app calls: {"infantry":n, "cavalry":n, "archers":n, "siege":n, "pikemen":n, "mages":n}
CREATE OR REPLACE FUNCTION dispatch_march(p_type text, p_target_type text, p_target_id text,
  p_troops jsonb, p_from_camp boolean DEFAULT false) RETURNS uuid
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
BEGIN
  PERFORM cf_set_extra_troops(p_troops);
  RETURN dispatch_march(p_type, p_target_type, p_target_id, cf_tq(p_troops,'infantry'), cf_tq(p_troops,'cavalry'),
                        cf_tq(p_troops,'archers'), cf_tq(p_troops,'siege'), p_from_camp);
END $$;

CREATE OR REPLACE FUNCTION launch_rally(p_target_type text, p_target_id text, p_troops jsonb,
  p_wait_seconds int DEFAULT 60) RETURNS uuid
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
BEGIN
  PERFORM cf_set_extra_troops(p_troops);
  RETURN launch_rally(p_target_type, p_target_id, cf_tq(p_troops,'infantry'), cf_tq(p_troops,'cavalry'),
                      cf_tq(p_troops,'archers'), cf_tq(p_troops,'siege'), p_wait_seconds);
END $$;

CREATE OR REPLACE FUNCTION join_rally(p_rally uuid, p_troops jsonb) RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
BEGIN
  PERFORM cf_set_extra_troops(p_troops);
  PERFORM join_rally(p_rally, cf_tq(p_troops,'infantry'), cf_tq(p_troops,'cavalry'),
                     cf_tq(p_troops,'archers'), cf_tq(p_troops,'siege'));
END $$;

CREATE OR REPLACE FUNCTION send_expedition(p_realm text, p_x int, p_y int, p_troops jsonb) RETURNS uuid
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
BEGIN
  PERFORM cf_set_extra_troops(p_troops);
  RETURN send_expedition(p_realm, p_x, p_y, cf_tq(p_troops,'infantry'), cf_tq(p_troops,'cavalry'),
                         cf_tq(p_troops,'archers'), cf_tq(p_troops,'siege'));
END $$;

REVOKE ALL ON FUNCTION cf_extra_troops() FROM PUBLIC, anon, authenticated;
REVOKE ALL ON FUNCTION cf_set_extra_troops(jsonb) FROM PUBLIC, anon, authenticated;
REVOKE ALL ON FUNCTION dispatch_march(text, text, text, jsonb, boolean) FROM PUBLIC, anon;
REVOKE ALL ON FUNCTION launch_rally(text, text, jsonb, int) FROM PUBLIC, anon;
REVOKE ALL ON FUNCTION join_rally(uuid, jsonb) FROM PUBLIC, anon;
REVOKE ALL ON FUNCTION send_expedition(text, int, int, jsonb) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION dispatch_march(text, text, text, jsonb, boolean) TO authenticated;
GRANT EXECUTE ON FUNCTION launch_rally(text, text, jsonb, int) TO authenticated;
GRANT EXECUTE ON FUNCTION join_rally(uuid, jsonb) TO authenticated;
GRANT EXECUTE ON FUNCTION send_expedition(text, int, int, jsonb) TO authenticated;

-- ===== 19d: battles weigh the army mix =====

-- Everything standing in a stronghold's garrison, as one army.
CREATE OR REPLACE FUNCTION cf_garrison_troops(p_sh uuid) RETURNS jsonb
LANGUAGE plpgsql STABLE SECURITY DEFINER SET search_path = public AS $$
DECLARE t jsonb := '{}'::jsonb; g stronghold_garrisons;
BEGIN
  FOR g IN SELECT * FROM stronghold_garrisons WHERE stronghold_id = p_sh LOOP
    t := cf_add_troops(t, g.troops_json);
  END LOOP;
  RETURN t;
END $$;

CREATE OR REPLACE FUNCTION cf_resolve_march(p_march uuid)
 RETURNS void
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO 'public'
AS $function$
DECLARE
  m marches; att players; def players; node world_nodes; c record; sh strongholds; sb record; v_sh_alliance uuid; v_camp camps;
  v_atk numeric; v_def numeric; v_left jsonb; v_def_left jsonb; v_carry bigint;
  lf bigint := 0; lt bigint := 0; ls bigint := 0; lg bigint := 0;
  v_def_losses bigint := 0; v_edge numeric := 1;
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

  IF m.target_type = 'CAMP' THEN
    SELECT * INTO v_camp FROM camps WHERE id::text = m.target_id AND status = 'CAMPED' FOR UPDATE;
    IF NOT FOUND THEN PERFORM cf_march_home(m, m.troops_json); RETURN; END IF;
    SELECT * INTO def FROM players WHERE id = v_camp.player_id FOR UPDATE;
    IF (att.alliance_id IS NOT NULL AND def.alliance_id = att.alliance_id) OR cf_at_peace(att.alliance_id, def.alliance_id) THEN
      PERFORM cf_march_home(m, m.troops_json); RETURN;
    END IF;
    v_def := round(v_camp.troop_power * (1 + cf_tech_level(def.alliance_id, 'DEFENSE') * 0.06));
    v_edge := cf_counter_edge(m.troops_json, v_camp.troops_json);
    v_atk := v_atk * v_edge;
    c := cf_combat(v_atk, v_def);
    v_left := cf_scale_troops(m.troops_json, 1 - c.att_loss);
    v_def_left := cf_scale_troops(v_camp.troops_json, 1 - c.def_loss);
    v_def_losses := cf_unit_count(v_camp.troops_json) - cf_unit_count(v_def_left);
    IF c.victory OR cf_unit_count(v_def_left) = 0 THEN
      PERFORM cf_return_troops(def.id, v_def_left);     -- routed: survivors flee home through the Waygate
      DELETE FROM camps WHERE id = v_camp.id;
    ELSE
      UPDATE camps SET troops_json = v_def_left, troop_power = cf_troop_power(v_def_left) WHERE id = v_camp.id;
      UPDATE players SET honor = honor + 40 WHERE id = def.id;
    END IF;
    PERFORM cf_march_home(m, v_left);
    UPDATE players SET honor = honor + CASE WHEN c.victory THEN 80 ELSE 10 END WHERE id = att.id;
    INSERT INTO battle_logs (realm_id, battle_type, attacker_id, attacker_name, attacker_alliance_id,
      defender_id, defender_name, defender_alliance_id, defender_kind, victory,
      attacker_power, defender_power, attacker_losses, defender_losses, march_id)
    VALUES (m.realm_id, 'RAID', att.id, att.username, att.alliance_id,
      def.id, left(def.username || '''s camp', 48), def.alliance_id, 'CAMP', c.victory,
      round(v_atk), round(v_def), cf_unit_count(m.troops_json) - cf_unit_count(v_left), v_def_losses, m.id);
    UPDATE battle_logs SET counter_pct = round((v_edge - 1) * 100) WHERE march_id = m.id;
    IF def.alliance_id IS NOT NULL THEN
      PERFORM cf_system_message(def.alliance_id, left(format('%s''s camp abroad was raided by %s and %s!',
        def.username, att.username, CASE WHEN c.victory THEN 'routed' ELSE 'held firm' END), 300));
    END IF;
    RETURN;
  END IF;

  -- Kingdom raid
  SELECT * INTO def FROM players WHERE id::text = m.target_id;
  IF NOT FOUND OR (def.shield_until IS NOT NULL AND def.shield_until > now())
     OR (att.alliance_id IS NOT NULL AND def.alliance_id = att.alliance_id)
     OR cf_at_peace(att.alliance_id, def.alliance_id) THEN
    PERFORM cf_march_home(m, m.troops_json);   -- target gone, shielded or now an ally: army turns back
    RETURN;
  END IF;

  v_def := round(cf_troop_power(cf_player_troops(def))
                 * (1 + cf_tech_level(def.alliance_id, 'DEFENSE') * 0.06)) + def.keep_level * 60;
  v_edge := cf_counter_edge(m.troops_json, cf_player_troops(def));
  v_atk := v_atk * v_edge;
  c := cf_combat(v_atk, v_def);
  v_left := cf_scale_troops(m.troops_json, 1 - c.att_loss);
  v_def_left := cf_scale_troops(cf_player_troops(def), 1 - c.def_loss);
  v_def_losses := cf_unit_count(cf_player_troops(def)) - cf_unit_count(v_def_left);

  IF c.victory THEN
    v_carry := GREATEST(cf_unit_count(v_left) * 20, 200) / 4;   -- each resource up to a quarter of carry
    lf := LEAST(floor(def.food * 0.15)::bigint, v_carry);
    lt := LEAST(floor(def.timber * 0.15)::bigint, v_carry);
    ls := LEAST(floor(def.stone * 0.15)::bigint, v_carry);
    lg := LEAST(floor(def.gold * 0.15)::bigint, v_carry);
  END IF;

  UPDATE players SET infantry = cf_tq(v_def_left,'infantry'), cavalry = cf_tq(v_def_left,'cavalry'),
                     archers = cf_tq(v_def_left,'archers'), siege = cf_tq(v_def_left,'siege'),
                     pikemen = cf_tq(v_def_left,'pikemen'), mages = cf_tq(v_def_left,'mages'),
                     food = food - lf, timber = timber - lt, stone = stone - ls, gold = gold - lg,
                     honor = honor + CASE WHEN c.victory THEN 0 ELSE 60 END
   WHERE id = def.id;
  PERFORM cf_march_home(m, v_left);
  UPDATE players SET food = food + lf, timber = timber + lt, stone = stone + ls, gold = gold + lg,
                     honor = honor + CASE WHEN c.victory THEN 120 ELSE 15 END
   WHERE id = att.id;

  INSERT INTO battle_logs (realm_id, battle_type, attacker_id, attacker_name, attacker_alliance_id,
    defender_id, defender_name, defender_alliance_id, defender_kind, victory,
    attacker_power, defender_power, attacker_losses, defender_losses,
    loot_food, loot_timber, loot_stone, loot_gold, march_id)
  VALUES (m.realm_id, 'RAID', att.id, att.username, att.alliance_id,
    def.id, def.username, def.alliance_id, 'PLAYER', c.victory,
    round(v_atk), round(v_def), cf_unit_count(m.troops_json) - cf_unit_count(v_left), v_def_losses,
    lf, lt, ls, lg, m.id);
  UPDATE battle_logs SET counter_pct = round((v_edge - 1) * 100) WHERE march_id = m.id;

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
  r rallies; p rally_participants; def players; node world_nodes; c record; v_tag text;
  v_siege bigint := 0; v_units bigint := 0; v_left_units bigint := 0;
  v_atk numeric; v_def numeric; v_def_left jsonb; v_def_losses bigint := 0; v_left jsonb;
  lf bigint := 0; lt bigint := 0; ls bigint := 0; lg bigint := 0; v_share numeric; v_carry bigint;
  sb record; v_sh_alliance uuid; v_def_alliance uuid; v_sh_id uuid; v_kind text;
  v_army jsonb := '{}'::jsonb; v_edge numeric := 1;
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
    v_def := round(cf_troop_power(cf_player_troops(def))
                   * (1 + cf_tech_level(def.alliance_id, 'DEFENSE') * 0.06)) + def.keep_level * 60;
    v_def_alliance := def.alliance_id; v_kind := 'PLAYER';
    v_edge := cf_counter_edge(v_army, cf_player_troops(def));
    v_atk := v_atk * v_edge;
  END IF;

  IF r.target_type = 'STRONGHOLD' THEN
    SELECT sb.victory AS victory, sb.att_loss AS att_loss, 0::numeric AS def_loss INTO c;
    v_def_losses := sb.def_losses;
    IF sb.destroyed THEN lg := 3000; END IF;   -- spoils of a fallen stronghold, shared out
  ELSE
    c := cf_combat(v_atk, v_def);
  END IF;

  IF c.victory AND r.target_type <> 'STRONGHOLD' THEN
    IF r.target_type = 'BASTION' THEN
      -- rallies on bastions pay out 1.5x, shared between everyone who joined
      lf := round(node.reward_food * 1.5); lt := round(node.reward_timber * 1.5);
      ls := round(node.reward_stone * 1.5); lg := round(node.reward_gold * 1.5);
    ELSE
      v_carry := GREATEST(round(v_units * (1 - c.att_loss)) * 20, 200)::bigint / 4;
      lf := LEAST(floor(def.food * 0.25)::bigint, v_carry);
      lt := LEAST(floor(def.timber * 0.25)::bigint, v_carry);
      ls := LEAST(floor(def.stone * 0.25)::bigint, v_carry);
      lg := LEAST(floor(def.gold * 0.25)::bigint, v_carry);
    END IF;
  END IF;

  IF r.target_type = 'KINGDOM' THEN
    v_def_left := cf_scale_troops(cf_player_troops(def), 1 - c.def_loss);
    v_def_losses := cf_unit_count(cf_player_troops(def)) - cf_unit_count(v_def_left);
    UPDATE players SET infantry = cf_tq(v_def_left,'infantry'), cavalry = cf_tq(v_def_left,'cavalry'),
                       archers = cf_tq(v_def_left,'archers'), siege = cf_tq(v_def_left,'siege'),
                       pikemen = cf_tq(v_def_left,'pikemen'), mages = cf_tq(v_def_left,'mages'),
                       food = food - lf, timber = timber - lt, stone = stone - ls, gold = gold - lg,
                       honor = honor + CASE WHEN c.victory THEN 0 ELSE 100 END
     WHERE id = def.id;
  END IF;

  FOR p IN SELECT * FROM rally_participants WHERE rally_id = r.id LOOP
    v_left := cf_scale_troops(p.troops_json, 1 - c.att_loss);
    v_left_units := v_left_units + cf_unit_count(v_left);
    v_share := p.power::numeric / GREATEST(r.total_power, 1);
    PERFORM cf_return_troops(p.player_id, v_left);
    UPDATE players SET food = food + floor(lf * v_share), timber = timber + floor(lt * v_share),
                       stone = stone + floor(ls * v_share), gold = gold + floor(lg * v_share),
                       honor = honor + CASE WHEN c.victory THEN 60 ELSE 10 END
     WHERE id = p.player_id;
  END LOOP;

  INSERT INTO battle_logs (realm_id, battle_type, attacker_id, attacker_name, attacker_alliance_id,
    defender_id, defender_name, defender_alliance_id, defender_kind, victory,
    attacker_power, defender_power, attacker_losses, defender_losses,
    loot_food, loot_timber, loot_stone, loot_gold, rally_id)
  VALUES (r.realm_id, 'RALLY', r.leader_id, left(format('[%s] War Rally', v_tag), 28), r.alliance_id,
    def.id, r.target_name, v_def_alliance, v_kind,
    c.victory, round(v_atk), round(v_def), v_units - v_left_units, v_def_losses, lf, lt, ls, lg, r.id);
  UPDATE battle_logs SET stronghold_id = v_sh_id WHERE rally_id = r.id AND v_sh_id IS NOT NULL;
  UPDATE battle_logs SET counter_pct = round((v_edge - 1) * 100) WHERE rally_id = r.id;

  PERFORM cf_system_message(r.alliance_id, left(format('Rally %s against %s! Plunder: %s food, %s timber, %s stone, %s gold.',
    CASE WHEN c.victory THEN 'VICTORY' ELSE 'DEFEAT' END, r.target_name, lf, lt, ls, lg), 300));
  IF def.alliance_id IS NOT NULL THEN
    PERFORM cf_system_message(def.alliance_id, left(format('%s was hit by a [%s] rally and %s!',
      def.username, v_tag, CASE WHEN c.victory THEN 'fell' ELSE 'held the walls' END), 300));
  END IF;
END $function$
;

CREATE OR REPLACE FUNCTION cf_resolve_landmark_march(p_march uuid)
 RETURNS void
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO 'public'
AS $function$
DECLARE
  m marches; att players; l landmarks; g landmark_garrisons; c record;
  v_atk numeric; v_def numeric; v_left jsonb; v_gleft jsonb; v_def_losses bigint := 0;
  v_old uuid; v_friend boolean; v_tag text; v_edge numeric := 1; v_gar jsonb := '{}'::jsonb;
BEGIN
  SELECT * INTO m FROM marches WHERE id = p_march AND status = 'MARCHING' FOR UPDATE SKIP LOCKED;
  IF NOT FOUND THEN RETURN; END IF;
  UPDATE marches SET status = 'COMPLETED', returns_at = now() WHERE id = m.id;
  SELECT * INTO att FROM players WHERE id = m.player_id FOR UPDATE;
  SELECT * INTO l FROM landmarks WHERE id = m.target_id FOR UPDATE;
  IF NOT FOUND OR att.alliance_id IS NULL THEN PERFORM cf_march_home(m, m.troops_json); RETURN; END IF;

  v_friend := l.holder_alliance_id IS NOT NULL
    AND (l.holder_alliance_id = att.alliance_id OR cf_at_peace(att.alliance_id, l.holder_alliance_id));

  IF m.march_type = 'REINFORCE' THEN
    IF NOT v_friend THEN PERFORM cf_march_home(m, m.troops_json); RETURN; END IF;
    PERFORM cf_pay_landmark(l.id);
    INSERT INTO landmark_garrisons (landmark_id, player_id, alliance_id, troops_json, troop_power)
    VALUES (l.id, att.id, att.alliance_id, m.troops_json, m.troop_power)
    ON CONFLICT (landmark_id, player_id) DO UPDATE
      SET troops_json = cf_add_troops(landmark_garrisons.troops_json, EXCLUDED.troops_json),
          troop_power = landmark_garrisons.troop_power + EXCLUDED.troop_power;
    RETURN;
  END IF;

  -- An attack. If the landmark became friendly on the way, the army turns back.
  IF v_friend THEN PERFORM cf_march_home(m, m.troops_json); RETURN; END IF;

  v_old := l.holder_alliance_id;
  v_atk := (m.troop_power + cf_tq(m.troops_json, 'siege') * 12) * (1 + cf_tech_level(att.alliance_id, 'ATTACK') * 0.06);
  v_def := cf_landmark_defense(l.id);
  IF v_old IS NOT NULL THEN
    FOR g IN SELECT * FROM landmark_garrisons WHERE landmark_id = l.id LOOP
      v_gar := cf_add_troops(v_gar, g.troops_json);
    END LOOP;
    v_edge := cf_counter_edge(m.troops_json, v_gar);
    v_atk := v_atk * v_edge;
  END IF;
  c := cf_combat(v_atk, v_def);
  v_left := cf_scale_troops(m.troops_json, 1 - c.att_loss);

  IF v_old IS NOT NULL THEN
    PERFORM cf_pay_landmark(l.id);
    FOR g IN SELECT * FROM landmark_garrisons WHERE landmark_id = l.id FOR UPDATE LOOP
      v_gleft := cf_scale_troops(g.troops_json, 1 - c.def_loss);
      v_def_losses := v_def_losses + cf_unit_count(g.troops_json) - cf_unit_count(v_gleft);
      IF c.victory OR cf_unit_count(v_gleft) = 0 THEN
        PERFORM cf_return_troops(g.player_id, v_gleft);     -- routed: survivors go home
        DELETE FROM landmark_garrisons WHERE id = g.id;
      ELSE
        UPDATE landmark_garrisons SET troops_json = v_gleft, troop_power = cf_troop_power(v_gleft) WHERE id = g.id;
      END IF;
    END LOOP;
  END IF;

  IF c.victory THEN
    UPDATE landmarks SET holder_alliance_id = att.alliance_id, holder_since = now(), last_paid_at = now()
     WHERE id = l.id;
    DELETE FROM landmark_garrisons WHERE landmark_id = l.id;
    IF cf_unit_count(v_left) > 0 THEN      -- the victors stay on as the new garrison
      INSERT INTO landmark_garrisons (landmark_id, player_id, alliance_id, troops_json, troop_power)
      VALUES (l.id, att.id, att.alliance_id, v_left, cf_troop_power(v_left));
    END IF;
    SELECT tag INTO v_tag FROM alliances WHERE id = att.alliance_id;
    PERFORM cf_herald_with_allies(att.alliance_id, format('%s captured %s for [%s]! Garrison it to collect its riches.',
      att.username, l.name, v_tag));
    IF v_old IS NOT NULL THEN
      PERFORM cf_herald_with_allies(v_old, format('%s fell to %s of [%s]!', l.name, att.username, v_tag));
    END IF;
  ELSE
    PERFORM cf_march_home(m, v_left);
    IF v_old IS NOT NULL THEN
      PERFORM cf_system_message(v_old, left(format('%s held %s against %s.',
        (SELECT '[' || tag || ']' FROM alliances WHERE id = v_old), l.name, att.username), 300));
    END IF;
  END IF;

  UPDATE players SET honor = honor + CASE WHEN c.victory THEN 100 ELSE 10 END WHERE id = att.id;
  INSERT INTO battle_logs (realm_id, battle_type, attacker_id, attacker_name, attacker_alliance_id,
    defender_name, defender_alliance_id, defender_kind, victory,
    attacker_power, defender_power, attacker_losses, defender_losses, march_id)
  VALUES (m.realm_id, 'RAID', att.id, att.username, att.alliance_id,
    l.name, v_old, 'LANDMARK', c.victory,
    round(v_atk), round(v_def), cf_unit_count(m.troops_json) - cf_unit_count(v_left), v_def_losses, m.id);
  UPDATE battle_logs SET counter_pct = round((v_edge - 1) * 100) WHERE march_id = m.id;
END $function$
;

CREATE OR REPLACE FUNCTION cf_war_target(p_me players, p_type text, p_id text, OUT x integer, OUT y integer, OUT tname text, OUT owner uuid, OUT owner_alliance uuid, OUT defense bigint, OUT node world_nodes)
 RETURNS record
 LANGUAGE plpgsql
 STABLE SECURITY DEFINER
 SET search_path TO 'public'
AS $function$
DECLARE d players; sh strongholds; cp camps;
BEGIN
  IF p_type = 'KINGDOM' THEN
    SELECT * INTO d FROM players WHERE id::text = p_id;
    IF NOT FOUND THEN RAISE EXCEPTION 'That kingdom no longer exists.'; END IF;
    IF d.id = p_me.id THEN RAISE EXCEPTION 'You cannot attack your own castle.'; END IF;
    IF d.home_realm_id <> p_me.home_realm_id THEN
      RAISE EXCEPTION 'That kingdom is in another realm. Set up a camp there first.';
    END IF;
    IF p_me.alliance_id IS NOT NULL AND d.alliance_id = p_me.alliance_id THEN
      RAISE EXCEPTION 'You cannot attack a member of your own alliance.';
    END IF;
    IF cf_at_peace(p_me.alliance_id, d.alliance_id) THEN
      RAISE EXCEPTION 'Your alliance has a pact with theirs.';
    END IF;
    IF d.shield_until IS NOT NULL AND d.shield_until > now() THEN
      RAISE EXCEPTION 'That kingdom is protected by a Peace Shield.';
    END IF;
    x := d.pos_x; y := d.pos_y; tname := d.username; owner := d.id; owner_alliance := d.alliance_id;
    defense := round(cf_troop_power(cf_player_troops(d))
                     * (1 + cf_tech_level(d.alliance_id, 'DEFENSE') * 0.06)) + d.keep_level * 60;
  ELSIF p_type = 'STRONGHOLD' THEN
    SELECT * INTO sh FROM strongholds WHERE id::text = p_id;
    IF NOT FOUND THEN RAISE EXCEPTION 'That stronghold has already fallen.'; END IF;
    IF sh.home_realm_id <> p_me.home_realm_id THEN
      RAISE EXCEPTION 'That stronghold is in another realm. Set up a camp there first.';
    END IF;
    IF sh.alliance_id = p_me.alliance_id THEN RAISE EXCEPTION 'That is your own alliance''s stronghold.'; END IF;
    IF cf_at_peace(p_me.alliance_id, sh.alliance_id) THEN RAISE EXCEPTION 'Your alliance has a pact with theirs.'; END IF;
    x := sh.pos_x; y := sh.pos_y; tname := cf_stronghold_name(sh.alliance_id);
    owner_alliance := sh.alliance_id; defense := cf_stronghold_defense(sh.id);
  ELSIF p_type = 'CAMP' THEN
    SELECT * INTO cp FROM camps WHERE id::text = p_id AND status = 'CAMPED';
    IF NOT FOUND THEN RAISE EXCEPTION 'That camp has packed up.'; END IF;
    SELECT * INTO d FROM players WHERE id = cp.player_id;
    IF d.id = p_me.id THEN RAISE EXCEPTION 'That is your own camp.'; END IF;
    IF cp.realm_id <> p_me.home_realm_id THEN RAISE EXCEPTION 'That camp is in another realm.'; END IF;
    IF p_me.alliance_id IS NOT NULL AND d.alliance_id = p_me.alliance_id THEN
      RAISE EXCEPTION 'You cannot attack a member of your own alliance.';
    END IF;
    IF cf_at_peace(p_me.alliance_id, d.alliance_id) THEN RAISE EXCEPTION 'Your alliance has a pact with theirs.'; END IF;
    x := cp.pos_x; y := cp.pos_y; tname := left(d.username || '''s camp', 48); owner := d.id; owner_alliance := d.alliance_id;
    defense := round(cp.troop_power * (1 + cf_tech_level(d.alliance_id, 'DEFENSE') * 0.06));
  ELSIF p_type IN ('BASTION','RESOURCE') THEN
    SELECT * INTO node FROM world_nodes WHERE id = p_id AND node_type = p_type;
    IF NOT FOUND THEN RAISE EXCEPTION 'Unknown target.'; END IF;
    x := node.map_x * 14; y := node.map_y * 14; tname := node.name; defense := node.garrison_power;
  ELSE
    RAISE EXCEPTION 'Unknown target type %', p_type;
  END IF;
END $function$
;

CREATE OR REPLACE FUNCTION cf_bot_act(p_bot uuid)
 RETURNS text
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO 'public'
AS $function$
DECLARE
  b players; v_inc bigint; v_t jsonb; v_add numeric; v_units bigint; v_cost bigint;
  v_power numeric; v_roll numeric; v_target text; v_ttype text; v_type text := 'RAID'; v_share numeric := 0.7;
  v_busy int;
BEGIN
  SELECT * INTO b FROM players WHERE id = p_bot AND is_bot FOR UPDATE;
  IF NOT FOUND THEN RETURN 'gone'; END IF;

  -- Economy: a few minutes of income, scaled by the resource buildings.
  v_inc := 150 + (b.farm_level + b.lumber_level + b.quarry_level + b.mint_level) * 30;
  UPDATE players SET food = food + round(v_inc * 1.3), timber = timber + v_inc,
                     stone = stone + round(v_inc * 0.8), gold = gold + round(v_inc * 0.5)
   WHERE id = b.id;

  -- Growth: now and then the Keep (and every building with it) goes up a level, up to the bot's cap.
  IF b.keep_level < coalesce(b.bot_keep_cap, 10) AND random() < 0.03
     AND b.stone >= b.keep_level * 800 AND b.gold >= b.keep_level * 400 THEN
    UPDATE players SET keep_level = keep_level + 1, barracks_level = keep_level + 1, stables_level = keep_level + 1,
           archery_level = keep_level + 1, siege_level = keep_level + 1, alliance_hall_level = keep_level + 1,
           farm_level = keep_level + 1, lumber_level = keep_level + 1, quarry_level = keep_level + 1,
           mint_level = keep_level + 1, stone = stone - keep_level * 800, gold = gold - keep_level * 400
     WHERE id = b.id;
  END IF;

  -- Training: rebuild towards the troop target for its Keep level, paying food for it.
  SELECT * INTO b FROM players WHERE id = p_bot;
  v_t := cf_bot_troop_target(b.keep_level);
  IF b.infantry + b.cavalry + b.archers + b.siege < cf_unit_count(v_t) * 0.95 THEN
    v_add := 0.08;
    v_units := round(cf_unit_count(v_t) * v_add);
    v_cost := v_units * 3;
    IF b.food >= v_cost THEN
      UPDATE players SET
        infantry = LEAST(infantry + round(cf_tq(v_t,'infantry') * v_add), cf_tq(v_t,'infantry')),
        cavalry  = LEAST(cavalry  + round(cf_tq(v_t,'cavalry')  * v_add), cf_tq(v_t,'cavalry')),
        archers  = LEAST(archers  + round(cf_tq(v_t,'archers')  * v_add), cf_tq(v_t,'archers')),
        siege    = LEAST(siege    + round(cf_tq(v_t,'siege')    * v_add), cf_tq(v_t,'siege')),
        food = food - v_cost
       WHERE id = b.id;
    END IF;
  END IF;

  -- Military: only with a free march slot and a decent army at home.
  SELECT * INTO b FROM players WHERE id = p_bot;
  SELECT count(*) INTO v_busy FROM marches WHERE player_id = b.id AND status = 'MARCHING';
  IF v_busy >= 2 OR random() < 0.3 THEN RETURN 'resting'; END IF;
  IF b.infantry + b.cavalry + b.archers + b.siege < cf_unit_count(cf_bot_troop_target(b.keep_level)) * 0.5 THEN
    RETURN 'rebuilding';
  END IF;
  v_power := cf_troop_power(cf_troops(b.infantry, b.cavalry, b.archers, b.siege));
  v_roll := random();

  -- Raid a player: RAIDERs most, TURTLEs rarely, BUILDERs never.
  IF (b.bot_style = 'RAIDER' AND v_roll < 0.40) OR (b.bot_style = 'TURTLE' AND v_roll < 0.10) THEN
    SELECT p.id::text INTO v_target FROM players p
     WHERE p.home_realm_id = b.home_realm_id AND p.id <> b.id
       AND (p.alliance_id IS NULL OR p.alliance_id IS DISTINCT FROM b.alliance_id)
       AND NOT cf_at_peace(b.alliance_id, p.alliance_id)
       AND (p.shield_until IS NULL OR p.shield_until < now())
       AND p.keep_level BETWEEN b.keep_level - 3 AND b.keep_level + 2
       AND (cf_troop_power(cf_player_troops(p)) + p.keep_level*60) < v_power * 0.7 * 0.7
       -- real players: only lords who struck a bot recently, or keep 4+ not hit by any bot in 8 hours
       AND (p.is_bot
            OR EXISTS (SELECT 1 FROM battle_logs l JOIN players d ON d.id = l.defender_id
                        WHERE l.attacker_id = p.id AND d.is_bot AND l.created_at > now() - interval '24 hours')
            OR (p.keep_level >= 4 AND NOT EXISTS (
                 SELECT 1 FROM battle_logs l JOIN players a ON a.id = l.attacker_id
                  WHERE l.defender_id = p.id AND a.is_bot AND l.created_at > now() - interval '8 hours')))
     ORDER BY (SELECT count(*) FROM battle_logs l WHERE l.attacker_id = p.id AND l.defender_id = b.id
                  AND l.created_at > now() - interval '24 hours') DESC,   -- grudges first
              random()
     LIMIT 1;
    IF v_target IS NOT NULL THEN v_ttype := 'KINGDOM'; v_share := 0.7; END IF;
  END IF;

  -- Hold or seize a landmark (alliance bots only).
  IF v_target IS NULL AND b.alliance_id IS NOT NULL AND random() < 0.45 THEN
    IF b.bot_style = 'TURTLE' OR random() < 0.3 THEN
      SELECT l.id INTO v_target FROM landmarks l
       WHERE l.realm_id = b.home_realm_id AND l.holder_alliance_id = b.alliance_id
         AND coalesce((SELECT sum(troop_power) FROM landmark_garrisons g WHERE g.landmark_id = l.id), 0)
             < LEAST(v_power, 2500 + b.keep_level * 600)     -- keep bot garrisons beatable
       ORDER BY random() LIMIT 1;
      IF v_target IS NOT NULL THEN v_ttype := 'LANDMARK'; v_type := 'REINFORCE'; v_share := 0.3; END IF;
    END IF;
    -- each bot alliance holds at most 2 landmarks per realm, leaving the rest for players
    IF v_target IS NULL AND (SELECT count(*) FROM landmarks WHERE holder_alliance_id = b.alliance_id
                              AND realm_id = b.home_realm_id) < 2 THEN
      SELECT l.id INTO v_target FROM landmarks l
       WHERE l.realm_id = b.home_realm_id
         AND (l.holder_alliance_id IS NULL OR (l.holder_alliance_id <> b.alliance_id
              AND NOT cf_at_peace(b.alliance_id, l.holder_alliance_id)))
         AND cf_landmark_defense(l.id) < v_power * 0.75 * 0.7
       ORDER BY random() LIMIT 1;
      IF v_target IS NOT NULL THEN v_ttype := 'LANDMARK'; v_type := 'RAID'; v_share := 0.75; END IF;
    END IF;
  END IF;

  -- Clear a Shadow Bastion it can beat.
  IF v_target IS NULL AND random() < 0.5 THEN
    SELECT id INTO v_target FROM world_nodes
     WHERE node_type = 'BASTION' AND garrison_power < v_power * 0.7 * 0.8
     ORDER BY random() LIMIT 1;
    IF v_target IS NOT NULL THEN v_ttype := 'BASTION'; v_type := 'RAID'; v_share := 0.7; END IF;
  END IF;

  -- Otherwise gather.
  IF v_target IS NULL THEN
    SELECT id INTO v_target FROM world_nodes WHERE node_type = 'RESOURCE' ORDER BY random() LIMIT 1;
    v_ttype := 'RESOURCE'; v_type := 'GATHER'; v_share := 0.25;
  END IF;

  IF cf_bot_dispatch(b.id, v_type, v_ttype, v_target, v_share) THEN
    RETURN v_type || ' ' || v_ttype || ' ' || v_target;
  END IF;
  RETURN 'failed ' || v_type || ' ' || v_ttype;
END $function$
;

REVOKE ALL ON FUNCTION cf_garrison_troops(uuid) FROM PUBLIC, anon, authenticated;
