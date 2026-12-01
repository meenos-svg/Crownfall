-- Part 72: combat gaps from the backlog: hero passives in battle, burning enemy banners, the Master of Arms healing title.
-- Run after part 71.

-- Kaelor (Iron Judgment) and Garrick (Bastion Phalanx) cut damage taken by 10% at full strength.
UPDATE hero_defs SET passive = passive || '{"red": 10}'::jsonb WHERE key IN ('KAELOR', 'GARRICK');

-- ===== 72a: burning banners =====
ALTER TABLE marches DROP CONSTRAINT IF EXISTS marches_target_type_check;
ALTER TABLE marches ADD CONSTRAINT marches_target_type_check
  CHECK (target_type IN ('KINGDOM','BASTION','RESOURCE','STRONGHOLD','TILE','CAMP','LANDMARK','DRAGON','MONSTER','BOSS','RTILE','BANNER'));

-- A rival banner: guarded by 50,000 power of militia (more with Turf Supremacy).
CREATE OR REPLACE FUNCTION cf_banner_target(p_src players, p_id text, OUT x int, OUT y int, OUT tname text, OUT defense bigint)
LANGUAGE plpgsql STABLE SECURITY DEFINER SET search_path = public AS $$
DECLARE b alliance_banners; tag text;
BEGIN
  SELECT * INTO b FROM alliance_banners WHERE id::text = p_id;
  IF NOT FOUND THEN RAISE EXCEPTION 'That banner is already gone.'; END IF;
  IF b.realm_id <> p_src.home_realm_id THEN RAISE EXCEPTION 'That banner is in another realm.'; END IF;
  IF p_src.alliance_id IS NULL THEN RAISE EXCEPTION 'Join an alliance to burn banners.'; END IF;
  IF b.alliance_id = p_src.alliance_id OR cf_at_peace(p_src.alliance_id, b.alliance_id) THEN RAISE EXCEPTION 'That banner is friendly.'; END IF;
  SELECT a.tag INTO tag FROM alliances a WHERE a.id = b.alliance_id;
  x := cf_units_of(b.gx); y := cf_units_of(b.gy); tname := '[' || coalesce(tag, '?') || '] banner';
  defense := round(50000 * (1 + cf_atech_value('TURF_SUPREMACY', cf_atech_level(b.alliance_id, 'TURF_SUPREMACY')) / 100.0));
END $$;
REVOKE ALL ON FUNCTION cf_banner_target(players, text) FROM PUBLIC, anon, authenticated;

CREATE OR REPLACE FUNCTION cf_resolve_banner_march(p_march uuid) RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE m marches; att players; b alliance_banners; c record; v_left jsonb; def bigint; tag text; mytag text;
BEGIN
  SELECT * INTO m FROM marches WHERE id = p_march AND status = 'MARCHING' FOR UPDATE SKIP LOCKED;
  IF NOT FOUND THEN RETURN; END IF;
  UPDATE marches SET status = 'COMPLETED', returns_at = now() WHERE id = m.id;
  SELECT * INTO att FROM players WHERE id = m.player_id;
  SELECT * INTO b FROM alliance_banners WHERE id::text = m.target_id FOR UPDATE;
  IF NOT FOUND THEN PERFORM cf_march_home(m, m.troops_json); RETURN; END IF;
  def := round(50000 * (1 + cf_atech_value('TURF_SUPREMACY', cf_atech_level(b.alliance_id, 'TURF_SUPREMACY')) / 100.0));
  c := cf_combat(m.troop_power * (1 + coalesce((cf_stat_snapshot(att)->'battle'->>'atk')::numeric, 0) / 100), def);
  v_left := cf_scale_troops(m.troops_json, 1 - c.att_loss);
  PERFORM cf_hospitalize(att.id, m.troops_json, v_left, 0.6);
  PERFORM cf_march_home(m, v_left);
  SELECT a.tag INTO tag FROM alliances a WHERE a.id = b.alliance_id;
  SELECT a.tag INTO mytag FROM alliances a WHERE a.id = att.alliance_id;
  IF c.victory THEN
    DELETE FROM alliance_banners WHERE id = b.id;
    PERFORM cf_duel_add(att.id, 'BANNER', 1);
    PERFORM cf_system_message(b.alliance_id, format('[%s] %s burned one of our banners at (%s, %s)!', mytag, att.username, round(b.gx / 6.0), round(b.gy / 6.0)));
    PERFORM cf_system_message(att.alliance_id, format('%s burned a [%s] banner.', att.username, tag));
  END IF;
  INSERT INTO battle_logs (realm_id, battle_type, attacker_id, attacker_name, attacker_alliance_id, defender_name, defender_alliance_id,
    defender_kind, victory, attacker_power, defender_power, attacker_losses, march_id)
  VALUES (m.realm_id, 'RAID', att.id, att.username, att.alliance_id, '[' || coalesce(tag, '?') || '] banner', b.alliance_id, 'BANNER',
    c.victory, m.troop_power, def, cf_unit_count(m.troops_json) - cf_unit_count(v_left), m.id);
END $$;
REVOKE ALL ON FUNCTION cf_resolve_banner_march(uuid) FROM PUBLIC, anon, authenticated;

-- ===== 72b: marches on banners =====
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

-- ===== 72c: hero passives in battle =====
CREATE OR REPLACE FUNCTION cf_battle_sim(p_att jsonb, p_att_mult jsonb, p_att_buff jsonb,
  p_def jsonb, p_def_mult jsonb, p_def_buff jsonb, p_wall float8, p_traps jsonb, p_trap_buff float8, p_seed bigint)
RETURNS jsonb LANGUAGE plpgsql IMMUTABLE AS $$
DECLARE
  keys text[] := cf_troop_keys();
  rw int[] := array_fill(9, ARRAY[12]); cnt float8[] := array_fill(0::float8, ARRAY[12]);
  alive float8[]; ea float8[] := array_fill(1::float8, ARRAY[12]); ed float8[] := array_fill(1::float8, ARRAY[12]);
  eh float8[] := array_fill(1::float8, ARRAY[12]); pend float8[]; kills float8[] := array_fill(0::float8, ARRAY[12]);
  tk text[] := cf_trap_keys(); nt int := array_length(cf_trap_keys(), 1); ts record; tr2 record;
  t0 float8[] := (SELECT array_agg(cf_trap_count(p_traps, u.k)::float8 ORDER BY u.o) FROM unnest(cf_trap_keys()) WITH ORDINALITY u(k, o));
  ta float8[]; tpend float8[]; tkills float8 := 0;
  tea float8[] := array_fill(1::float8, ARRAY[8]); ted float8[] := array_fill(1::float8, ARRAY[8]); teh float8[] := array_fill(1::float8, ARRAY[8]);
  i int; j int; s int; me int; en int; rnd int; x int; t int; b record; buf jsonb; sbuf jsonb; mult float8;
  wall float8 := GREATEST(coalesce(p_wall, 0), 0); wall0 float8; rwall float8;
  rounds jsonb := '[]'::jsonb; ev jsonb; flank boolean[]; dealt float8; red float8; lowest int; pierce float8;
  tr int[]; tw float8[]; rowalive float8; share float8; n float8; dmg float8; kk float8; b3 float8; b4 float8;
  rdmg float8[]; rk float8[]; fdmg float8[]; fk float8[]; mdmg float8[]; mk float8[];
  vol float8; vdmg float8; vk float8; tbroken float8; tot_fired float8 := 0; tot_broken float8 := 0;
  a_alive float8; d_alive float8; a0 float8 := 0; d0 float8 := 0; win boolean; anyfav boolean;
  att_str float8 := 0; def_str float8 := 0;
  brk float8 := 1.25 * (1 + coalesce((p_att_buff->>'breach')::float8, 0) / 100);   -- siege vs structures, Wall-Breakers
  thp float8 := 1 + (coalesce((p_def_buff->>'trap_hp')::float8, 0) + coalesce((p_def_buff->>'wall_buff')::float8, 0)) / 100;
BEGIN
  -- build both armies: 1..6 attacker, 7..12 defender
  FOR i IN 1..12 LOOP
    s := CASE WHEN i <= 6 THEN 0 ELSE 1 END;
    b := cf_sim_base(keys[i - s * 6]);
    buf := CASE WHEN s = 0 THEN p_att_buff ELSE p_def_buff END;
    mult := coalesce(((CASE WHEN s = 0 THEN p_att_mult ELSE p_def_mult END) ->> keys[i - s * 6])::float8, 1);   -- the (average) tier
    ts := cf_troop_stat_at(keys[i - s * 6], mult::numeric);
    rw[i] := b.b_row;
    cnt[i] := cf_tq(CASE WHEN s = 0 THEN p_att ELSE p_def END, keys[i - s * 6]);
    ea[i] := GREATEST(1, ts.a * (1 + (coalesce((buf->>'atk')::float8, 0) + coalesce((buf->>('atk_' || keys[i - s * 6]))::float8, 0)) / 100));
    ed[i] := GREATEST(0, ts.d * (1 + (coalesce((buf->>'def')::float8, 0) + coalesce((buf->>('def_' || keys[i - s * 6]))::float8, 0)) / 100));
    eh[i] := GREATEST(1, ts.h * (1 + (coalesce((buf->>'hp')::float8, 0) + coalesce((buf->>('hp_' || keys[i - s * 6]))::float8, 0)) / 100));
    IF s = 0 THEN a0 := a0 + cnt[i]; att_str := att_str + cnt[i] * ea[i] * eh[i] / 10;
    ELSE d0 := d0 + cnt[i]; def_str := def_str + cnt[i] * ea[i] * eh[i] / 10; END IF;
  END LOOP;
  alive := cnt; ta := t0; wall0 := wall;
  FOR t IN 1..nt LOOP
    tr2 := cf_trap_stats(tk[t]);
    tea[t] := tr2.atk * (1 + coalesce(p_trap_buff, 0) / 100);   -- trap research + wall bonus
    ted[t] := tr2.atk * 0.6;
    teh[t] := GREATEST(1, tr2.hp * thp);
  END LOOP;   -- strength counts troops only; the wall and traps are reported on their own

  FOR rnd IN 1..20 LOOP
    a_alive := alive[1] + alive[2] + alive[3] + alive[4] + alive[5] + alive[6];
    d_alive := alive[7] + alive[8] + alive[9] + alive[10] + alive[11] + alive[12];
    EXIT WHEN a_alive <= 0 OR (d_alive <= 0 AND wall <= 0 AND (cf_fsum(ta) <= 0 OR rnd > 5));
    pend := array_fill(0::float8, ARRAY[12]); tpend := array_fill(0::float8, ARRAY[8]);
    rdmg := '{0,0}'; rk := '{0,0}'; fdmg := '{0,0}'; fk := '{0,0}'; mdmg := '{0,0}'; mk := '{0,0}';
    flank := '{f,f}'; rwall := 0; vol := 0; vdmg := 0; vk := 0; tbroken := 0; ev := '[]'::jsonb;

    FOR s IN 0..1 LOOP
      me := s * 6; en := (1 - s) * 6;
      sbuf := CASE WHEN s = 0 THEN p_att_buff ELSE p_def_buff END;
      dealt := coalesce((sbuf->>'dealt')::float8, 0);
      red := coalesce(((CASE WHEN s = 0 THEN p_def_buff ELSE p_att_buff END)->>'red')::float8, 0)
             + CASE WHEN s = 0 AND wall > 0 THEN 8 ELSE 0 END;
      lowest := 9; b3 := 0; b4 := 0;
      FOR j IN en + 1..en + 6 LOOP
        IF alive[j] > 0 AND rw[j] < lowest THEN lowest := rw[j]; END IF;
        IF rw[j] = 3 THEN b3 := b3 + alive[j]; ELSIF rw[j] = 4 THEN b4 := b4 + alive[j]; END IF;
      END LOOP;
      flank[s + 1] := rnd <= 3 AND alive[me + 2] > 0 AND lowest < 9;   -- the cavalry charge

      FOR i IN me + 1..me + 6 LOOP
        CONTINUE WHEN alive[i] <= 0;
        tr := '{}'; tw := '{}';
        IF keys[i - me] = 'siege' AND s = 0 THEN
          -- siege on the wall and the traps
          IF wall > rwall THEN
            rwall := rwall + LEAST(wall - rwall, GREATEST(1, floor(cf_sim_dmg(alive[i], ea[i], 18, 3, dealt, red) * brk)));
          END IF;
          FOR t IN 1..nt LOOP
            CONTINUE WHEN ta[t] - tpend[t] <= 0;
            share := ta[t] / GREATEST(cf_fsum(ta), 1);
            kk := LEAST(ta[t] - tpend[t], floor(cf_sim_dmg(GREATEST(1, round(alive[i] * share)), ea[i], ted[t], 3, dealt, red) * brk / teh[t]));
            tpend[t] := tpend[t] + kk; tbroken := tbroken + kk; kills[i] := kills[i] + kk;
          END LOOP;
        END IF;
        IF keys[i - me] = 'cavalry' AND flank[s + 1] AND lowest < 3 AND b3 + b4 > 0 THEN
          tr := ARRAY[lowest, 3, 4]; tw := ARRAY[0.6, 0.4 * b3 / (b3 + b4), 0.4 * b4 / (b3 + b4)];
        ELSIF lowest < 9 THEN
          tr := ARRAY[lowest]; tw := ARRAY[1.0];
        END IF;
        IF s = 0 AND keys[i - me] <> 'siege' AND wall > rwall THEN
          rwall := rwall + LEAST(wall - rwall, floor(power(alive[i], 0.65) * 0.45));   -- everyone chips at the wall a little
        END IF;
        pierce := coalesce((sbuf->>'pierce')::float8, 0) + coalesce((sbuf->>('pierce_' || keys[i - me]))::float8, 0);

        FOR x IN 1..coalesce(array_length(tr, 1), 0) LOOP
          CONTINUE WHEN tw[x] <= 0;
          rowalive := 0;
          FOR j IN en + 1..en + 6 LOOP IF rw[j] = tr[x] AND alive[j] > 0 THEN rowalive := rowalive + alive[j]; END IF; END LOOP;
          CONTINUE WHEN rowalive <= 0;
          FOR j IN en + 1..en + 6 LOOP
            CONTINUE WHEN rw[j] <> tr[x] OR alive[j] <= 0;
            n := GREATEST(1, round(alive[i] * tw[x] * alive[j] / rowalive));
            dmg := cf_sim_dmg(n, ea[i], ed[j] * GREATEST(0, 1 - pierce / 100), cf_sim_counter(keys[i - me], keys[j - en]),
                   dealt + coalesce((sbuf->>('dealt_' || keys[i - me]))::float8, 0)
                     + CASE WHEN rnd % 4 = 0 THEN coalesce((sbuf->>('skill_' || keys[i - me]))::float8, 0) ELSE 0 END   -- hero active skill (part 58)
                     + CASE WHEN keys[i - me] = 'cavalry' AND flank[s + 1]
                     THEN 10 + coalesce((sbuf->>'charge')::float8, 0) + coalesce((sbuf->>'flank')::float8, 0) ELSE 0 END   -- + hero flank damage (part 72)
                     + CASE WHEN keys[j - en] = 'infantry' THEN coalesce((sbuf->>'vs_infantry')::float8, 0) ELSE 0 END, red);
            rdmg[s + 1] := rdmg[s + 1] + dmg;
            kk := LEAST(GREATEST(alive[j] - pend[j], 0), floor(dmg / eh[j]));
            pend[j] := pend[j] + kk; kills[i] := kills[i] + kk; rk[s + 1] := rk[s + 1] + kk;
            IF keys[i - me] = 'cavalry' AND flank[s + 1] THEN fdmg[s + 1] := fdmg[s + 1] + dmg; fk[s + 1] := fk[s + 1] + kk; END IF;
            IF keys[i - me] = 'mages' THEN mdmg[s + 1] := mdmg[s + 1] + dmg; mk[s + 1] := mk[s + 1] + kk; END IF;
          END LOOP;
        END LOOP;
      END LOOP;

      -- the defenders' trap volley, rounds 1-5
      IF s = 1 AND rnd <= 5 AND cf_fsum(ta) > 0 THEN
        lowest := 9;
        FOR j IN 1..6 LOOP IF alive[j] > 0 AND rw[j] < lowest THEN lowest := rw[j]; END IF; END LOOP;
        red := coalesce((p_att_buff->>'red')::float8, 0);
        FOR t IN 1..nt LOOP
          CONTINUE WHEN ta[t] <= 0 OR lowest = 9;
          anyfav := false; rowalive := 0;
          FOR j IN 1..6 LOOP IF alive[j] > 0 AND cf_trap_favors(tk[t], keys[j]) THEN anyfav := true; rowalive := rowalive + alive[j]; END IF; END LOOP;
          IF NOT anyfav THEN
            FOR j IN 1..6 LOOP IF alive[j] > 0 AND rw[j] = lowest THEN rowalive := rowalive + alive[j]; END IF; END LOOP;
          END IF;
          vol := vol + ta[t];
          FOR j IN 1..6 LOOP
            CONTINUE WHEN alive[j] <= 0 OR (anyfav AND NOT cf_trap_favors(tk[t], keys[j])) OR (NOT anyfav AND rw[j] <> lowest);
            dmg := ta[t] * tea[t] * CASE WHEN anyfav THEN 1.30 ELSE 1.0 END * 0.20 * alive[j] / rowalive
                   * GREATEST(0, 1 - red / 100);
            vdmg := vdmg + dmg; rdmg[2] := rdmg[2] + dmg;
            kk := LEAST(GREATEST(alive[j] - pend[j], 0), floor(dmg / eh[j]));
            pend[j] := pend[j] + kk; tkills := tkills + kk; vk := vk + kk; rk[2] := rk[2] + kk;
          END LOOP;
        END LOOP;
      END IF;
    END LOOP;

    -- everything lands at once
    FOR i IN 1..12 LOOP alive[i] := alive[i] - LEAST(alive[i], pend[i]); END LOOP;
    FOR t IN 1..nt LOOP ta[t] := ta[t] - LEAST(ta[t], tpend[t]); END LOOP;
    wall := wall - LEAST(wall, rwall);
    tot_fired := tot_fired + vol; tot_broken := tot_broken + tbroken;
    -- replay events
    FOR s IN 0..1 LOOP
      IF flank[s + 1] AND fdmg[s + 1] > 0 THEN
        ev := ev || jsonb_build_object('k', 'flank', 's', CASE WHEN s = 0 THEN 'att' ELSE 'def' END, 'dmg', round(fdmg[s + 1]), 'kills', fk[s + 1]);
      END IF;
      IF mdmg[s + 1] > 0 THEN
        ev := ev || jsonb_build_object('k', 'mage', 's', CASE WHEN s = 0 THEN 'att' ELSE 'def' END, 'dmg', round(mdmg[s + 1]), 'kills', mk[s + 1]);
      END IF;
    END LOOP;
    IF rnd % 4 = 0 THEN   -- heroes' active skills fire every 4th round
      IF jsonb_array_length(coalesce(p_att_buff->'skill_names', '[]'::jsonb)) > 0 THEN ev := ev || jsonb_build_object('k', 'hero', 's', 'att', 'names', p_att_buff->'skill_names'); END IF;
      IF jsonb_array_length(coalesce(p_def_buff->'skill_names', '[]'::jsonb)) > 0 THEN ev := ev || jsonb_build_object('k', 'hero', 's', 'def', 'names', p_def_buff->'skill_names'); END IF;
    END IF;
    IF vol > 0 THEN ev := ev || jsonb_build_object('k', 'traps', 's', 'def', 'n', vol, 'dmg', round(vdmg), 'kills', vk); END IF;
    IF rwall > 0 OR tbroken > 0 THEN
      ev := ev || jsonb_build_object('k', 'breach', 's', 'att', 'wall', rwall, 'wall_left', round(wall), 'traps', tbroken);
    END IF;
    rounds := rounds || jsonb_build_object('r', rnd, 'ad', round(rdmg[1]), 'dd', round(rdmg[2]), 'ak', rk[1], 'dk', rk[2],
      'fa', flank[1], 'fd', flank[2], 'wd', rwall, 'w', round(wall), 'tf', vol, 'tb', tbroken,
      'aa', alive[1] + alive[2] + alive[3] + alive[4] + alive[5] + alive[6],
      'da', alive[7] + alive[8] + alive[9] + alive[10] + alive[11] + alive[12], 'ev', ev);
  END LOOP;

  a_alive := alive[1] + alive[2] + alive[3] + alive[4] + alive[5] + alive[6];
  d_alive := alive[7] + alive[8] + alive[9] + alive[10] + alive[11] + alive[12];
  win := a_alive > 0 AND (d_alive = 0 OR a_alive / GREATEST(a0, 1) >= d_alive / GREATEST(d0, 1));

  RETURN jsonb_build_object('victory', win, 'rounds', rounds, 'seed', p_seed,
    'att_left', (SELECT jsonb_object_agg(keys[g], alive[g]::bigint) FROM generate_series(1, 6) g),
    'def_left', (SELECT jsonb_object_agg(keys[g - 6], alive[g]::bigint) FROM generate_series(7, 12) g),
    'att_kills', (SELECT jsonb_object_agg(keys[g], kills[g]::bigint) FROM generate_series(1, 6) g),
    'def_kills', (SELECT jsonb_object_agg(keys[g - 6], kills[g]::bigint) FROM generate_series(7, 12) g),
    'trap_kills', tkills::bigint, 'traps_fired', tot_fired::bigint, 'traps_broken', tot_broken::bigint,
    'trap_casualties', (cf_fsum(t0) - cf_fsum(ta))::bigint,
    'traps_left', (SELECT jsonb_object_agg(tk[g], ta[g]::bigint) FROM generate_series(1, nt) g),
    'wall_before', round(wall0), 'wall_after', round(wall),
    'att_str', round(att_str), 'def_str', round(def_str));
END $$;

CREATE OR REPLACE FUNCTION cf_stat_snapshot(p players, p_target text DEFAULT 'KINGDOM', p_rally boolean DEFAULT false, p_home boolean DEFAULT false)
RETURNS jsonb LANGUAGE plpgsql STABLE SECURITY DEFINER SET search_path = public AS $$
DECLARE
  r jsonb := coalesce(p.research, '{}'::jsonb); g jsonb := coalesce(p.gear_stats, '{}'::jsonb); t jsonb := coalesce(p.talents, '{}'::jsonb);
  b jsonb; res jsonb; c text; cap jsonb; tot jsonb := '{}'::jsonb; k text; atk0 numeric; turf numeric := 0; def0 numeric; hp0 numeric; heroes numeric := 0; hb jsonb;
BEGIN
  hb := cf_hero_bonus(p, p_home);   -- the leading heroes (part 58)
  turf := CASE WHEN p_home AND cf_in_own_turf(p) THEN cf_atech(p.id, 'TURF_SUPREMACY') ELSE 0 END;   -- part 67
  -- Lv 25 resource plots: Sawmill +1.5% ranged & siege DEF, Quarry +1.5% infantry & trap HP, Gold Mine +1.5% cavalry & mage ATK
  cap := jsonb_build_object(
    'def_archers', CASE WHEN p.lumber_level >= 25 THEN 1.5 ELSE 0 END, 'def_siege', CASE WHEN p.lumber_level >= 25 THEN 1.5 ELSE 0 END,
    'hp_infantry', CASE WHEN p.quarry_level >= 25 THEN 1.5 ELSE 0 END, 'trap_hp', CASE WHEN p.quarry_level >= 25 THEN 1.5 ELSE 0 END,
    'atk_cavalry', CASE WHEN p.mint_level >= 25 THEN 1.5 ELSE 0 END, 'atk_mages', CASE WHEN p.mint_level >= 25 THEN 1.5 ELSE 0 END);
  atk0 := cf_parts_sum(cf_atk_parts(p, p_target)) + cf_rstat(r, 'atk_global')
          + CASE WHEN p.frenzy_until > now() THEN 5 ELSE 0 END
          + CASE WHEN p.horn_until > now() THEN 10 ELSE 0 END + turf;   -- War Horn (part 61), Turf Supremacy (part 67)   -- War Frenzy (part 59)                      -- research, talents, gear, title, VIP, alliance
  def0 := cf_parts_sum(cf_def_parts(p)) + cf_rstat(r, 'def_global') + CASE WHEN p.ward_until > now() THEN 10 ELSE 0 END + turf;   -- Iron Ward, Turf Supremacy
  hp0  := cf_lord_level(p.honor) + CASE WHEN p_home THEN p.keep_level ELSE 0 END                    -- building passive: the Keep guards its own
          + cf_rstat(r, 'hp_global') + cf_gear_stat(g, 'hp_all') + cf_talent_pct(t, 'VITALITY') + heroes
          + cf_title_pct(p.id, 'hp') + turf + CASE WHEN p.starter_skin THEN 2 ELSE 0 END;   -- + starter castle skin (part 69)   -- royal titles (part 60), Turf Supremacy (part 67)
  b := jsonb_build_object('atk', atk0 + heroes, 'def', def0 + heroes, 'hp', hp0,
    'dealt', CASE WHEN p_rally THEN 18 ELSE 0 END + cf_rstat(r, 'dealt'),
    'red', cf_rstat(r, 'red') + coalesce((hb->>'red')::numeric, 0),   -- + Kaelor / Garrick (part 72)
    'flank', coalesce((hb->>'flank')::numeric, 0), 'vs_infantry', coalesce((hb->>'vs_infantry')::numeric, 0),
    'pierce', cf_rstat(r, 'pierce') + cf_gear_stat(g, 'lethality') + coalesce((hb->>'lethality')::numeric, 0),   -- + hero lethality (part 63)
    'charge', cf_rstat(r, 'charge'), 'breach', cf_rstat(r, 'breach'),
    'trap_hp', cf_rstat(r, 'trap_hp') + (cap->>'trap_hp')::numeric + coalesce((hb->>'trap_hp')::numeric, 0), 'hp_infantry', (cap->>'hp_infantry')::numeric, 'wall_buff', p.wall_level * 3,
    'hp_mages', cf_rstat(r, 'hp_mages'), 'pierce_mages', cf_rstat(r, 'pierce_mages') + coalesce((hb->>'pierce_mages')::numeric, 0), 'dealt_mages', cf_rstat(r, 'spell'), 'skill_names', coalesce(hb->'names', '[]'::jsonb));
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
  res := tot || jsonb_build_object(
    'battle', b,
    'build_speed', cf_research_bonus(p.id, 'MASONRY'),                                                -- research + Masons + gear + Academy passive + title
    'research_speed', cf_rstat(r, 'research_speed') + GREATEST(p.academy_level, 1)   -- Academy: +1% per level
                      + cf_talent_pct(t, 'SCHOLARS') + cf_gear_stat(g, 'research_speed') + cf_title_pct(p.id, 'research') + cf_atech(p.id, 'SHARED_BLUEPRINTS'),
    'train_speed', cf_research_bonus(p.id, 'DRILL_DOCTRINE'),                                         -- research + Drillmasters + gear + VIP
    'march_speed', cf_research_bonus(p.id, 'CARTOGRAPHY'),   -- includes hero march speed (part 72)                                            -- research + gear + VIP
    'march_cap', round((cf_march_base(p.keep_level) + cf_rstat(r, 'march_cap') + cf_talent_pct(t, 'MARSHAL') + coalesce((hb->>'march_cap')::numeric, 0) + cf_title_pct(p.id, 'march_cap'))
                 * (1 + cf_vip_pct(p.id, 'march_cap') / 100.0)),   -- VIP 11: +10%
    'rally_cap', round((cf_rally_base(p.alliance_hall_level) + cf_rstat(r, 'rally_cap')) * (1 + (cf_title_pct(p.id, 'rally_cap') + cf_atech(p.id, 'COALITION_PHALANX')) / 100.0)),
    'reinforce_cap', cf_embassy_cap(p), 'helps', cf_max_helps(p.embassy_level), 'hero_slots', cf_hero_slots(p.keep_level),
    'watch', p.watchtower_level, 'upkeep', CASE WHEN p.farm_level >= 25 THEN -2 ELSE 0 END, 'free_finish', cf_free_finish_secs(p),
    'trap_cap', cf_player_trap_cap(p), 'wall_hp', cf_wall_hp(p),
    'gather_food', cf_rstat(r, 'gather_food') + cf_talent_pct(t, 'STEWARDS') + cf_gear_stat(g, 'gather_speed') + coalesce((hb->>'gather_food')::numeric, 0) + cf_title_pct(p.id, 'gather'),
    'gather_timber', cf_rstat(r, 'gather_timber') + cf_talent_pct(t, 'STEWARDS') + cf_gear_stat(g, 'gather_speed') + coalesce((hb->>'gather_timber')::numeric, 0) + cf_title_pct(p.id, 'gather'),
    'gather_stone', cf_rstat(r, 'gather_stone') + cf_talent_pct(t, 'STEWARDS') + cf_gear_stat(g, 'gather_speed') + coalesce((hb->>'gather_stone')::numeric, 0) + cf_title_pct(p.id, 'gather'),
    'gather_gold', cf_rstat(r, 'gather_gold') + cf_talent_pct(t, 'STEWARDS') + cf_gear_stat(g, 'gather_speed') + coalesce((hb->>'gather_gold')::numeric, 0) + cf_title_pct(p.id, 'gather'),
    'production', cf_rstat(r, 'food_yield') + cf_talent_pct(t, 'STEWARDS'),
    'trap_atk', cf_gear_stat(g, 'trap_atk') + coalesce((hb->>'trap_atk')::numeric, 0),
    'lethality', cf_rstat(r, 'pierce') + cf_gear_stat(g, 'lethality') + coalesce((hb->>'lethality')::numeric, 0),
    'beds', cf_player_beds(p), 'lord_level', cf_lord_level(p.honor), 'heroes', cf_heroes_power(p.id), 'frenzy', p.frenzy_until > now(), 'title', cf_title_of(p.id), 'in_turf', cf_in_own_turf(p), 'rally_speed', cf_atech(p.id, 'WARHORN_ASSEMBLY'), 'vip', cf_vip_level(p.vip_points), 'march_slots', cf_march_slots_of(p), 'builder2', cf_has_builder2(p), 'hero_bonus', hb, 'gear_power', cf_gear_stat(g, 'power'));
  -- master stat ceilings (part 65)
  FOREACH k IN ARRAY cf_troop_keys() LOOP
    FOREACH c IN ARRAY ARRAY['atk', 'def', 'hp'] LOOP
      res := res || jsonb_build_object(c || '_' || k, LEAST((res->>(c || '_' || k))::numeric, cf_cap(c)));
    END LOOP;
  END LOOP;
  b := res->'battle';
  b := b || jsonb_build_object('red', LEAST((b->>'red')::numeric, cf_cap('red')),
                               'pierce', LEAST((b->>'pierce')::numeric, cf_cap('pierce')),
                               'pierce_mages', LEAST((b->>'pierce_mages')::numeric, cf_cap('pierce_mages') - LEAST((b->>'pierce')::numeric, cf_cap('pierce'))));
  RETURN res || jsonb_build_object('battle', b,
    'research_speed', LEAST((res->>'research_speed')::numeric, cf_cap('research_speed')),
    'march_cap', LEAST((res->>'march_cap')::numeric, cf_cap('march_cap')),
    'rally_cap', LEAST((res->>'rally_cap')::numeric, cf_cap('rally_cap')),
    'lethality', LEAST((res->>'lethality')::numeric, cf_cap('pierce')),
    'caps', jsonb_build_object('atk', cf_cap('atk'), 'def', cf_cap('def'), 'hp', cf_cap('hp'), 'red', cf_cap('red'),
      'march_cap', cf_cap('march_cap'), 'rally_cap', cf_cap('rally_cap'), 'march_slots', cf_cap('march_slots')));
END $$;

CREATE OR REPLACE FUNCTION cf_research_bonus(p_player uuid, p_key text) RETURNS numeric
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT CASE p_key WHEN 'MASONRY' THEN LEAST(b + cf_atech(p_player, 'SHARED_BLUEPRINTS'), cf_cap('build_speed')) WHEN 'DRILL_DOCTRINE' THEN LEAST(b, cf_cap('train_speed')) WHEN 'CARTOGRAPHY' THEN b + coalesce((SELECT (cf_hero_bonus(p)->>'march_speed')::numeric FROM players p WHERE p.id = p_player), 0) ELSE b END
    FROM (SELECT cf_research_bonus_raw(p_player, p_key) AS b) x
$$;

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
  v_atk := m.troop_power * (1 + 0.25 * share) * (1 + coalesce((cf_hero_bonus(att)->>'monster')::numeric, 0) / 100);   -- + hero monster damage (part 72)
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

-- ===== 72d: Master of Arms heals 10% faster =====
CREATE OR REPLACE FUNCTION start_heal(p_troops jsonb) RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE p players := cf_me_for_update(); k text; q bigint; pick jsonb := '{}'::jsonb; n bigint := 0; cf bigint; cg bigint;
BEGIN
  p := cf_heal_release(p);
  IF p.heal_ends_at IS NOT NULL THEN RAISE EXCEPTION 'The hospital is already healing a group.'; END IF;
  IF jsonb_typeof(p_troops) IS DISTINCT FROM 'object' THEN RAISE EXCEPTION 'Choose troops to heal.'; END IF;
  FOREACH k IN ARRAY cf_troop_keys() LOOP
    q := floor(coalesce((p_troops->>k)::numeric, 0));
    IF q < 0 THEN RAISE EXCEPTION 'Amounts must be positive.'; END IF;
    IF q > cf_tq(p.wounded, k) THEN RAISE EXCEPTION 'You only have % wounded %.', cf_tq(p.wounded, k), k; END IF;
    IF q > 0 THEN pick := pick || jsonb_build_object(k, q); n := n + q; END IF;
  END LOOP;
  IF n = 0 THEN RAISE EXCEPTION 'Choose troops to heal.'; END IF;
  cf := ceil(n * 6 * cf_heal_price_pct(p) / 100.0);
  cg := ceil(n * 3 * cf_heal_price_pct(p) / 100.0);
  IF p.food < cf OR p.gold < cg THEN RAISE EXCEPTION 'Healing needs % Food and % Gold.', cf, cg; END IF;
  UPDATE players SET
    food = food - cf, gold = gold - cg,
    wounded = cf_add_troops(wounded, cf_scale_troops(pick, -1)),
    heal_troops = pick,
    heal_ends_at = now() + make_interval(secs => GREATEST(ceil(cf_heal_seconds(n, p.hospital_level)
                   * (1 - LEAST(cf_rstat(p.research, 'heal_speed') + cf_title_pct(p.id, 'heal'), 90) / 100.0)), 10)::int)
  WHERE id = p.id RETURNING * INTO p;
  -- Drop zero entries so the wounded map stays tidy.
  UPDATE players SET wounded = coalesce((SELECT jsonb_object_agg(key, value) FROM jsonb_each(wounded) WHERE value::numeric > 0), '{}'::jsonb)
  WHERE id = p.id RETURNING * INTO p;
  RETURN p;
END $$;
