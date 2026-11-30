-- ===== 46: round-by-round battles (ported from Iron Crown's battle simulator) =====
-- Castle attacks, camp raids and rallies on castles now fight up to 20 rounds instead of one
-- power-vs-power roll. Each troop has Attack, Defence and Health; it stands in a row
-- (1 Infantry/Pikemen, 2 Cavalry, 3 Archers/Mages, 4 Siege) and both sides strike the enemy's
-- front-most row each round, with kills landing at the same time.
--   damage = 0.35 x count^0.85 x ATK x ATK/(ATK+enemy DEF) x counter x lethality
--   kills  = damage / enemy HP
-- Cavalry may flank past the front row into archers, mages and siege (60% round 1, then 35%).
-- Siege batters the wall (x3) and traps every round but troops only every other round, at x0.5.
-- Traps (heavy engines, 4x Iron Crown's) fire 5% a round while the wall stands, x1.75 against what they counter.
-- Of the troops lost, some are only slightly wounded and come straight back with the army.

-- Base stats by troop (row, ATK, DEF, HP), before tiers and bonuses.
CREATE OR REPLACE FUNCTION cf_sim_base(k text, OUT b_row int, OUT b_atk float8, OUT b_def float8, OUT b_hp float8)
LANGUAGE sql IMMUTABLE AS $$
  SELECT v.r, v.a, v.d, v.h FROM (VALUES
    ('infantry', 1, 8::float8, 16::float8, 45::float8), ('pikemen', 1, 9, 18, 40),
    ('cavalry', 2, 15, 10, 30), ('archers', 3, 18, 7, 20), ('mages', 3, 24, 6, 18),
    ('siege', 4, 22, 8, 28)) v(key, r, a, d, h)
  WHERE v.key = k
$$;

-- Counter multiplier in a round: the army-mix table, except siege does half damage to troops.
CREATE OR REPLACE FUNCTION cf_sim_counter(x text, y text) RETURNS float8
LANGUAGE sql IMMUTABLE AS $$ SELECT CASE WHEN x = 'siege' THEN 0.5 ELSE cf_counter_bonus(x, y)::float8 END $$;

CREATE OR REPLACE FUNCTION cf_sim_dmg(n float8, a float8, d float8, counter float8, dealt float8, red float8) RETURNS float8
LANGUAGE sql IMMUTABLE AS $$
  SELECT CASE WHEN n <= 0 THEN 0 ELSE
    0.35 * power(n, 0.85) * a * (a / GREATEST(a + d, 0.0001)) * counter
    * GREATEST(0.2, (1 + dealt / 100) / GREATEST(0.05, 1 + red / 100)) END
$$;

-- Tier strength per troop key, e.g. {"infantry": 1.25, ...}.
CREATE OR REPLACE FUNCTION cf_tier_mults(tiers jsonb) RETURNS jsonb
LANGUAGE sql IMMUTABLE AS $$
  SELECT jsonb_object_agg(k, cf_tier_mult(cf_troop_tier(coalesce(tiers, '{}'::jsonb), k))) FROM unnest(cf_troop_keys()) k
$$;

-- Sum of a bonus-parts object (cf_atk_parts / cf_def_parts), leaving out walls and traps.
CREATE OR REPLACE FUNCTION cf_parts_sum(parts jsonb) RETURNS float8
LANGUAGE sql IMMUTABLE AS $$
  SELECT coalesce(sum(value::float8), 0) FROM jsonb_each_text(coalesce(parts, '{}'::jsonb))
   WHERE key IN ('research', 'talents', 'gear', 'title', 'vip', 'alliance')
$$;

-- A lord's battle bonuses (percent): attack, defence, health, damage dealt, damage taken reduction.
-- Health comes from lord level (+1% each) and, for a castle's own defenders, the Keep (+1% a level).
CREATE OR REPLACE FUNCTION cf_sim_buffs(p players, p_target text, p_rally boolean, p_home boolean) RETURNS jsonb
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT jsonb_build_object(
    'atk', cf_parts_sum(cf_atk_parts(p, p_target)),
    'def', cf_parts_sum(cf_def_parts(p)),
    'hp', cf_lord_level(p.honor) + CASE WHEN p_home THEN p.keep_level ELSE 0 END,
    'dealt', CASE WHEN p_rally THEN 18 ELSE 0 END,
    'red', 0)
$$;
REVOKE ALL ON FUNCTION cf_sim_buffs(players, text, boolean, boolean) FROM PUBLIC, anon, authenticated;

-- Wall hit points: 1,500 a level, +10% per Fortification level.
CREATE OR REPLACE FUNCTION cf_wall_hp(p players) RETURNS float8
LANGUAGE sql STABLE AS $$
  SELECT CASE WHEN p.wall_level < 1 THEN 0 ELSE
    p.wall_level * 1500 * (1 + coalesce((p.research->>'FORTIFICATION')::int, 0) * 0.10) END
$$;

-- Trap attack bonus: +3% a wall level, +5% per Trapcraft level.
CREATE OR REPLACE FUNCTION cf_trap_buff(p players) RETURNS float8
LANGUAGE sql STABLE AS $$ SELECT p.wall_level * 3 + coalesce((p.research->>'TRAPCRAFT')::int, 0) * 5.0 $$;

-- Survivors plus the slightly wounded, who walk straight back (attackers 30%, defenders 35% of the lost).
CREATE OR REPLACE FUNCTION cf_sim_back(before jsonb, alive jsonb, p_slight numeric) RETURNS jsonb
LANGUAGE sql IMMUTABLE AS $$
  SELECT jsonb_object_agg(k, cf_tq(alive, k) + round(GREATEST(cf_tq(before, k) - cf_tq(alive, k), 0) * p_slight)::bigint)
    FROM unnest(cf_troop_keys()) k
$$;

-- Which troops a trap counters: 1 Spikes -> cavalry, 2 Boiling Pitch -> infantry and pikemen,
-- 3 Wall Crossbows -> archers, siege and mages.
CREATE OR REPLACE FUNCTION cf_trap_favors(t int, k text) RETURNS boolean
LANGUAGE sql IMMUTABLE AS $$
  SELECT CASE t WHEN 1 THEN k = 'cavalry' WHEN 2 THEN k IN ('infantry','pikemen') ELSE k IN ('archers','siege','mages') END
$$;

-- The battle itself. Armies are troop maps; *_mult are tier strengths per troop (cf_tier_mults);
-- *_buff come from cf_sim_buffs. Same seed, same battle, so a replay always matches.
CREATE OR REPLACE FUNCTION cf_battle_sim(p_att jsonb, p_att_mult jsonb, p_att_buff jsonb,
  p_def jsonb, p_def_mult jsonb, p_def_buff jsonb, p_wall float8, p_traps jsonb, p_trap_buff float8, p_seed bigint)
RETURNS jsonb LANGUAGE plpgsql IMMUTABLE AS $$
DECLARE
  keys text[] := cf_troop_keys();
  rw int[] := array_fill(9, ARRAY[12]); cnt float8[] := array_fill(0::float8, ARRAY[12]);
  alive float8[]; ea float8[] := array_fill(1::float8, ARRAY[12]); ed float8[] := array_fill(1::float8, ARRAY[12]);
  eh float8[] := array_fill(1::float8, ARRAY[12]); pend float8[]; kills float8[] := array_fill(0::float8, ARRAY[12]);
  tbase float8[] := ARRAY[80,48,128, 88,40,120, 96,36,112];   -- Iron Crown's trap stats x4: each trap is a heavy engine
  t0 float8[] := ARRAY[cf_trap_count(p_traps,'SPIKES'), cf_trap_count(p_traps,'OIL'), cf_trap_count(p_traps,'CROSSBOWS')]::float8[];
  ta float8[]; tpend float8[]; tkills float8 := 0; tea float8[] := '{1,1,1}'; ted float8[] := '{1,1,1}'; teh float8[] := '{1,1,1}';
  i int; j int; s int; me int; en int; rnd int; x int; t int; b record; buf jsonb; mult float8;
  st bigint := (abs(coalesce(p_seed, 1)) % 2147483646) + 1;
  wall float8 := GREATEST(coalesce(p_wall, 0), 0); wall0 float8; rwall float8;
  rounds jsonb := '[]'::jsonb; flank boolean[]; dealt float8; red float8; lowest int;
  tr int[]; tw float8[]; rowalive float8; share float8; n float8; dmg float8; kk float8;
  rdmg float8[]; rk float8[]; fired float8; tfired float8; tbroken float8; tot_fired float8 := 0; tot_broken float8 := 0;
  a_alive float8; d_alive float8; a0 float8 := 0; d0 float8 := 0; win boolean; anyfav boolean;
  att_str float8 := 0; def_str float8 := 0;
BEGIN
  -- build both armies: 1..6 attacker, 7..12 defender
  FOR i IN 1..12 LOOP
    s := CASE WHEN i <= 6 THEN 0 ELSE 1 END;
    b := cf_sim_base(keys[i - s * 6]);
    buf := CASE WHEN s = 0 THEN p_att_buff ELSE p_def_buff END;
    mult := coalesce(((CASE WHEN s = 0 THEN p_att_mult ELSE p_def_mult END) ->> keys[i - s * 6])::float8, 1);
    rw[i] := b.b_row;
    cnt[i] := cf_tq(CASE WHEN s = 0 THEN p_att ELSE p_def END, keys[i - s * 6]);
    ea[i] := GREATEST(1, b.b_atk * mult * (1 + coalesce((buf->>'atk')::float8, 0) / 100));
    ed[i] := GREATEST(b.b_atk * mult * 0.2, b.b_def * mult * (1 + coalesce((buf->>'def')::float8, 0) / 100));
    eh[i] := GREATEST(1, b.b_hp * mult * (1 + coalesce((buf->>'hp')::float8, 0) / 100));
    IF s = 0 THEN a0 := a0 + cnt[i]; att_str := att_str + cnt[i] * ea[i] * eh[i] / 10;
    ELSE d0 := d0 + cnt[i]; def_str := def_str + cnt[i] * ea[i] * eh[i] / 10; END IF;
  END LOOP;
  alive := cnt; ta := t0; wall0 := wall;
  FOR t IN 1..3 LOOP
    tea[t] := tbase[t * 3 - 2] * (1 + coalesce(p_trap_buff, 0) / 100); ted[t] := tbase[t * 3 - 1]; teh[t] := tbase[t * 3];
  END LOOP;   -- strength counts troops only; the wall and traps are reported on their own

  FOR rnd IN 1..20 LOOP
    a_alive := alive[1] + alive[2] + alive[3] + alive[4] + alive[5] + alive[6];
    d_alive := alive[7] + alive[8] + alive[9] + alive[10] + alive[11] + alive[12];
    EXIT WHEN a_alive <= 0 OR (d_alive <= 0 AND (wall <= 0 OR ta[1] + ta[2] + ta[3] <= 0));
    pend := array_fill(0::float8, ARRAY[12]); tpend := '{0,0,0}';
    rdmg := '{0,0}'; rk := '{0,0}'; flank := '{f,f}'; rwall := 0; tfired := 0; tbroken := 0;

    FOR s IN 0..1 LOOP
      me := s * 6; en := (1 - s) * 6;
      dealt := coalesce(((CASE WHEN s = 0 THEN p_att_buff ELSE p_def_buff END)->>'dealt')::float8, 0);
      red := coalesce(((CASE WHEN s = 0 THEN p_def_buff ELSE p_att_buff END)->>'red')::float8, 0)
             + CASE WHEN s = 0 AND wall > 0 THEN 8 ELSE 0 END;
      -- cavalry flank roll
      IF alive[me + 2] > 0 AND alive[en + 3] + alive[en + 4] + alive[en + 6] > 0 THEN
        st := (st * 1103515245 + 12345) % 2147483648;
        flank[s + 1] := st / 2147483648.0 < CASE WHEN rnd = 1 THEN 0.6 ELSE 0.35 END;
      END IF;
      lowest := 9;
      FOR j IN en + 1..en + 6 LOOP IF alive[j] > 0 AND rw[j] < lowest THEN lowest := rw[j]; END IF; END LOOP;

      FOR i IN me + 1..me + 6 LOOP
        CONTINUE WHEN alive[i] <= 0;
        tr := '{}'; tw := '{}';
        IF keys[i - me] = 'siege' THEN
          IF s = 0 AND wall > 0 THEN
            rwall := rwall + LEAST(wall - rwall, GREATEST(1, floor(cf_sim_dmg(alive[i], ea[i], 18, 3, dealt, red))));
            FOR t IN 1..3 LOOP
              CONTINUE WHEN ta[t] - tpend[t] <= 0;
              share := ta[t] / GREATEST(ta[1] + ta[2] + ta[3], 1);
              kk := LEAST(ta[t] - tpend[t], floor(cf_sim_dmg(GREATEST(1, round(alive[i] * share)), ea[i], ted[t], 3, dealt, red) / teh[t]));
              tpend[t] := tpend[t] + kk; tbroken := tbroken + kk; kills[i] := kills[i] + kk;
            END LOOP;
          END IF;
          IF rnd % 2 = 1 AND lowest < 9 THEN tr := ARRAY[lowest]; tw := ARRAY[1.0]; END IF;
        ELSIF keys[i - me] = 'cavalry' AND flank[s + 1] THEN
          IF alive[en + 3] + alive[en + 6] > 0 AND alive[en + 4] > 0 THEN tr := ARRAY[3, 4]; tw := ARRAY[0.7, 0.3];
          ELSIF alive[en + 3] + alive[en + 6] > 0 THEN tr := ARRAY[3]; tw := ARRAY[1.0];
          ELSE tr := ARRAY[4]; tw := ARRAY[1.0]; END IF;
        ELSE
          IF lowest < 9 THEN tr := ARRAY[lowest]; tw := ARRAY[1.0]; END IF;
          IF s = 0 AND wall > rwall THEN rwall := rwall + LEAST(wall - rwall, floor(power(alive[i], 0.65) * 0.45)); END IF;
        END IF;

        FOR x IN 1..coalesce(array_length(tr, 1), 0) LOOP
          rowalive := 0;
          FOR j IN en + 1..en + 6 LOOP IF rw[j] = tr[x] AND alive[j] > 0 THEN rowalive := rowalive + alive[j]; END IF; END LOOP;
          CONTINUE WHEN rowalive <= 0;
          FOR j IN en + 1..en + 6 LOOP
            CONTINUE WHEN rw[j] <> tr[x] OR alive[j] <= 0;
            n := GREATEST(1, round(alive[i] * tw[x] * alive[j] / rowalive));
            dmg := cf_sim_dmg(n, ea[i], ed[j], cf_sim_counter(keys[i - me], keys[j - en]),
                              dealt + CASE WHEN keys[i - me] = 'cavalry' AND flank[s + 1] THEN 10 ELSE 0 END, red);
            rdmg[s + 1] := rdmg[s + 1] + dmg;
            kk := LEAST(GREATEST(alive[j] - pend[j], 0), floor(dmg / eh[j]));
            pend[j] := pend[j] + kk; kills[i] := kills[i] + kk; rk[s + 1] := rk[s + 1] + kk;
          END LOOP;
        END LOOP;
      END LOOP;

      -- the defenders' traps fire while the wall stands
      IF s = 1 AND wall > 0 THEN
        lowest := 9;
        FOR j IN 1..6 LOOP IF alive[j] > 0 AND rw[j] < lowest THEN lowest := rw[j]; END IF; END LOOP;
        FOR t IN 1..3 LOOP
          CONTINUE WHEN ta[t] - tpend[t] <= 0 OR lowest = 9;
          fired := LEAST(ta[t] - tpend[t], GREATEST(1, ceil(ta[t] * 0.05)));
          anyfav := false; rowalive := 0;
          FOR j IN 1..6 LOOP IF alive[j] > 0 AND cf_trap_favors(t, keys[j]) THEN anyfav := true; rowalive := rowalive + alive[j]; END IF; END LOOP;
          IF NOT anyfav THEN
            FOR j IN 1..6 LOOP IF alive[j] > 0 AND rw[j] = lowest THEN rowalive := rowalive + alive[j]; END IF; END LOOP;
          END IF;
          FOR j IN 1..6 LOOP
            CONTINUE WHEN alive[j] <= 0 OR (anyfav AND NOT cf_trap_favors(t, keys[j])) OR (NOT anyfav AND rw[j] <> lowest);
            dmg := cf_sim_dmg(GREATEST(1, round(fired * alive[j] / rowalive)), tea[t], ed[j], CASE WHEN anyfav THEN 1.75 ELSE 0.8 END,
                              0, coalesce((p_att_buff->>'red')::float8, 0));
            rdmg[2] := rdmg[2] + dmg;
            kk := LEAST(GREATEST(alive[j] - pend[j], 0), floor(dmg / eh[j]));
            pend[j] := pend[j] + kk; tkills := tkills + kk; rk[2] := rk[2] + kk;
          END LOOP;
          tpend[t] := tpend[t] + fired; tfired := tfired + fired;
        END LOOP;
      END IF;
    END LOOP;

    -- everything lands at once
    FOR i IN 1..12 LOOP alive[i] := alive[i] - LEAST(alive[i], pend[i]); END LOOP;
    FOR t IN 1..3 LOOP ta[t] := ta[t] - LEAST(ta[t], tpend[t]); END LOOP;
    wall := wall - LEAST(wall, rwall);
    tot_fired := tot_fired + tfired; tot_broken := tot_broken + tbroken;
    rounds := rounds || jsonb_build_object('r', rnd, 'ad', round(rdmg[1]), 'dd', round(rdmg[2]), 'ak', rk[1], 'dk', rk[2],
      'fa', flank[1], 'fd', flank[2], 'wd', rwall, 'w', round(wall), 'tf', tfired, 'tb', tbroken,
      'aa', alive[1] + alive[2] + alive[3] + alive[4] + alive[5] + alive[6],
      'da', alive[7] + alive[8] + alive[9] + alive[10] + alive[11] + alive[12]);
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
    'traps_left', jsonb_build_object('SPIKES', ta[1]::bigint, 'OIL', ta[2]::bigint, 'CROSSBOWS', ta[3]::bigint),
    'wall_before', round(wall0), 'wall_after', round(wall),
    'att_str', round(att_str), 'def_str', round(def_str));
END $$;

-- Leaves the battle's full story for the report trigger (cf_battle_details) to save with the next battle log.
CREATE OR REPLACE FUNCTION cf_sim_note(p_sim jsonb, ab jsonb, db jsonb, back_att jsonb, back_def jsonb, aw bigint, dw bigint) RETURNS void
LANGUAGE sql AS $$
  SELECT set_config('cf.battle_sim', (p_sim || jsonb_build_object('att_buff', ab, 'def_buff', db,
    'back_att', back_att, 'back_def', back_def,
    'att_slight', cf_unit_count(back_att) - cf_unit_count(p_sim->'att_left'),
    'def_slight', cf_unit_count(back_def) - cf_unit_count(p_sim->'def_left'),
    'att_hosp', aw, 'def_hosp', dw))::text, true)
$$;

-- A raid on a camp abroad, fought round by round (part 46).
CREATE OR REPLACE FUNCTION cf_raid_camp(m marches, att players) RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE
  def players; v_camp camps; c record; v_atk numeric; v_def numeric; v_left jsonb; v_def_left jsonb;
  v_def_losses bigint := 0; v_edge numeric := 1; v_aw bigint := 0; v_dw bigint := 0; v_sim jsonb; v_ab jsonb; v_db jsonb;
BEGIN
    SELECT * INTO v_camp FROM camps WHERE id::text = m.target_id AND status = 'CAMPED' FOR UPDATE;
    IF NOT FOUND THEN PERFORM cf_march_home(m, m.troops_json); RETURN; END IF;
    SELECT * INTO def FROM players WHERE id = v_camp.player_id FOR UPDATE;
    IF (att.alliance_id IS NOT NULL AND def.alliance_id = att.alliance_id) OR cf_at_peace(att.alliance_id, def.alliance_id) THEN
      PERFORM cf_march_home(m, m.troops_json); RETURN;
    END IF;
    -- part 46: fought out round by round
    v_ab := cf_sim_buffs(att, 'CAMP', false, false); v_db := cf_sim_buffs(def, 'KINGDOM', false, false);
    v_sim := cf_battle_sim(m.troops_json, cf_tier_mults(att.troop_tiers), v_ab, v_camp.troops_json, cf_tier_mults(def.troop_tiers), v_db,
                           0, '{}'::jsonb, 0, hashtext(m.id::text));
    v_edge := cf_counter_edge(m.troops_json, v_camp.troops_json);   -- shown as army mix
    v_atk := (v_sim->>'att_str')::numeric; v_def := (v_sim->>'def_str')::numeric;
    v_left := cf_sim_back(m.troops_json, v_sim->'att_left', 0.30);
    v_def_left := cf_sim_back(v_camp.troops_json, v_sim->'def_left', 0.35);
    SELECT (v_sim->>'victory')::boolean AS victory, 1 - cf_unit_count(v_left)::numeric / GREATEST(cf_unit_count(m.troops_json), 1) AS att_loss,
           0::numeric AS def_loss INTO c;
    v_def_losses := cf_unit_count(v_camp.troops_json) - cf_unit_count(v_def_left);
    IF c.victory OR cf_unit_count(v_def_left) = 0 THEN
      PERFORM cf_return_troops(def.id, v_def_left);     -- routed: survivors flee home through the Waygate
      DELETE FROM camps WHERE id = v_camp.id;
    ELSE
      UPDATE camps SET troops_json = v_def_left, troop_power = cf_troop_power(v_def_left) WHERE id = v_camp.id;
      UPDATE players SET honor = honor + 40 WHERE id = def.id;
    END IF;
    PERFORM cf_march_home(m, v_left);
    v_aw := cf_hospitalize(att.id, m.troops_json, v_left, 0.7);   -- most of the badly wounded are carried home
    v_dw := cf_hospitalize(def.id, v_camp.troops_json, v_def_left, 0.7);
    UPDATE players SET honor = honor + CASE WHEN c.victory THEN 80 ELSE 10 END WHERE id = att.id;
    PERFORM cf_sim_note(v_sim, v_ab, v_db, v_left, v_def_left, v_aw, v_dw);
    INSERT INTO battle_logs (realm_id, battle_type, attacker_id, attacker_name, attacker_alliance_id,
      defender_id, defender_name, defender_alliance_id, defender_kind, victory,
      attacker_power, defender_power, attacker_losses, defender_losses, march_id)
    VALUES (m.realm_id, 'RAID', att.id, att.username, att.alliance_id,
      def.id, left(def.username || '''s camp', 48), def.alliance_id, 'CAMP', c.victory,
      round(v_atk), round(v_def), cf_unit_count(m.troops_json) - cf_unit_count(v_left), v_def_losses, m.id);
    UPDATE battle_logs SET counter_pct = round((v_edge - 1) * 100), attacker_wounded = v_aw, defender_wounded = v_dw WHERE march_id = m.id;
    IF def.alliance_id IS NOT NULL THEN
      PERFORM cf_system_message(def.alliance_id, left(format('%s''s camp abroad was raided by %s and %s!',
        def.username, att.username, CASE WHEN c.victory THEN 'routed' ELSE 'held firm' END), 300));
    END IF;
END $$;
REVOKE ALL ON FUNCTION cf_raid_camp(marches, players) FROM PUBLIC, anon, authenticated;

-- ===== 46c: castle attacks fight round by round (bastions, strongholds, gathering, reinforcing unchanged) =====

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
  v_before := cf_player_troops(def);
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
  v_dw := cf_hospitalize(def.id, v_before, v_def_left, 0.9);   -- defenders mostly survive, wounded
  v_tl := cf_trap_count(def.traps,'SPIKES') + cf_trap_count(def.traps,'OIL') + cf_trap_count(def.traps,'CROSSBOWS')
          - cf_trap_count(v_sim->'traps_left','SPIKES') - cf_trap_count(v_sim->'traps_left','OIL') - cf_trap_count(v_sim->'traps_left','CROSSBOWS');
  UPDATE players SET traps = v_sim->'traps_left' WHERE id = def.id;

  IF c.victory THEN
    v_carry := GREATEST(cf_unit_count(v_left) * 20, 200) / 4;   -- each resource up to a quarter of carry
    v_safe := cf_storehouse_safe(def.storehouse_level);         -- the Storehouse hides this much of each
    lf := LEAST(floor(GREATEST(def.food - v_safe, 0) * 0.15)::bigint, v_carry);
    lt := LEAST(floor(GREATEST(def.timber - v_safe, 0) * 0.15)::bigint, v_carry);
    ls := LEAST(floor(GREATEST(def.stone - v_safe, 0) * 0.15)::bigint, v_carry);
    lg := LEAST(floor(GREATEST(def.gold - v_safe, 0) * 0.15)::bigint, v_carry);
  END IF;

  UPDATE players SET infantry = cf_tq(v_def_left,'infantry'), cavalry = cf_tq(v_def_left,'cavalry'),
                     archers = cf_tq(v_def_left,'archers'), siege = cf_tq(v_def_left,'siege'),
                     pikemen = cf_tq(v_def_left,'pikemen'), mages = cf_tq(v_def_left,'mages'),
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

-- ===== 46c: rallies on castles fight round by round =====
-- Same as part 31 otherwise (bastion and stronghold rallies are unchanged).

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
    v_before := cf_player_troops(def);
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
      v_carry := GREATEST(round(v_units * (1 - c.att_loss)) * 20, 200)::bigint / 4;
      v_safe := cf_storehouse_safe(def.storehouse_level);
      lf := LEAST(floor(GREATEST(def.food - v_safe, 0) * 0.25)::bigint, v_carry);
      lt := LEAST(floor(GREATEST(def.timber - v_safe, 0) * 0.25)::bigint, v_carry);
      ls := LEAST(floor(GREATEST(def.stone - v_safe, 0) * 0.25)::bigint, v_carry);
      lg := LEAST(floor(GREATEST(def.gold - v_safe, 0) * 0.25)::bigint, v_carry);
    END IF;
  END IF;

  IF r.target_type = 'KINGDOM' THEN
    v_def_left := cf_sim_back(v_before, v_sim->'def_left', 0.35);
    v_def_losses := cf_unit_count(v_before) - cf_unit_count(v_def_left);
    v_dw := cf_hospitalize(def.id, v_before, v_def_left, 0.9);
    v_tl := cf_trap_count(def.traps,'SPIKES') + cf_trap_count(def.traps,'OIL') + cf_trap_count(def.traps,'CROSSBOWS')
            - cf_trap_count(v_sim->'traps_left','SPIKES') - cf_trap_count(v_sim->'traps_left','OIL') - cf_trap_count(v_sim->'traps_left','CROSSBOWS');
    UPDATE players SET traps = v_sim->'traps_left' WHERE id = def.id;
    UPDATE players SET infantry = cf_tq(v_def_left,'infantry'), cavalry = cf_tq(v_def_left,'cavalry'),
                       archers = cf_tq(v_def_left,'archers'), siege = cf_tq(v_def_left,'siege'),
                       pikemen = cf_tq(v_def_left,'pikemen'), mages = cf_tq(v_def_left,'mages'),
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

-- ===== 46d: battle reports save the round-by-round story =====

CREATE OR REPLACE FUNCTION cf_battle_details() RETURNS trigger
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE
  att players; def players; m marches; sent jsonb; left_ jsonb; d_after jsonb; d_before jsonb;
  n bigint; frac numeric; tgt text := 'KINGDOM'; ax int; ay int; dx int; dy int; v_note text;
BEGIN
  BEGIN
    IF NEW.battle_type = 'GATHER' THEN RETURN NEW; END IF;
    SELECT * INTO att FROM players WHERE id = NEW.attacker_id;
    IF NEW.defender_id IS NOT NULL THEN SELECT * INTO def FROM players WHERE id = NEW.defender_id; END IF;

    -- attacking army: from the march, or every rally member
    IF NEW.march_id IS NOT NULL THEN
      SELECT * INTO m FROM marches WHERE id = NEW.march_id;
      sent := m.troops_json; tgt := coalesce(m.target_type, tgt);
      ax := m.start_x; ay := m.start_y; dx := m.target_x; dy := m.target_y;
    ELSIF NEW.rally_id IS NOT NULL THEN
      SELECT coalesce(jsonb_object_agg(k, s), '{}'::jsonb) INTO sent FROM (
        SELECT k, sum(cf_tq(rp.troops_json, k)) s FROM rally_participants rp, unnest(cf_troop_keys()) k
         WHERE rp.rally_id = NEW.rally_id GROUP BY k) q;
      SELECT target_type, target_x, target_y INTO tgt, dx, dy FROM rallies WHERE id = NEW.rally_id;
    END IF;
    IF sent IS NOT NULL THEN
      n := GREATEST(cf_unit_count(sent), 1);
      left_ := cf_scale_troops(sent, GREATEST(1 - NEW.attacker_losses::numeric / n, 0));
    END IF;

    -- defending army (player castles): what is left now, and what stood before the fight
    IF def.id IS NOT NULL AND NEW.defender_kind = 'PLAYER' THEN
      d_after := cf_player_troops(def);
      frac := NEW.defender_losses::numeric / GREATEST(cf_unit_count(d_after) + NEW.defender_losses, 1);
      d_before := CASE WHEN frac >= 1 THEN d_after ELSE cf_scale_troops(d_after, 1 / (1 - frac)) END;
    END IF;

    NEW.details := jsonb_strip_nulls(jsonb_build_object(
      'target', tgt,
      'att_xy', CASE WHEN ax IS NOT NULL THEN jsonb_build_array(ax / 14, ay / 14) END,
      'def_xy', CASE WHEN dx IS NOT NULL THEN jsonb_build_array(dx / 14, dy / 14) END,
      'att_sent', sent, 'att_left', left_,
      'att_tier', CASE WHEN sent IS NOT NULL AND cf_troop_power(sent) > 0 AND att.id IS NOT NULL
                       THEN round(cf_tiered_power(sent, att.troop_tiers)::numeric / cf_troop_power(sent), 2) END,
      'att_bonus', CASE WHEN att.id IS NOT NULL THEN cf_atk_parts(att, tgt) END,
      'def_before', d_before, 'def_left', d_after,
      'def_tier', CASE WHEN d_before IS NOT NULL AND cf_troop_power(d_before) > 0
                       THEN round(cf_tiered_power(d_before, def.troop_tiers)::numeric / cf_troop_power(d_before), 2) END,
      'def_bonus', CASE WHEN def.id IS NOT NULL AND NEW.defender_kind = 'PLAYER' THEN cf_def_parts(def) END,
      'att_avatar', att.avatar, 'def_avatar', def.avatar,
      -- part 45: both sides in full
      'att_def', CASE WHEN att.id IS NOT NULL THEN cf_def_parts(att) - 'traps' - 'wall_level' - 'wall_power' - 'keep_power' END,
      'def_atk', CASE WHEN def.id IS NOT NULL AND NEW.defender_kind = 'PLAYER' THEN cf_atk_parts(def, 'KINGDOM') END,
      'att_tiers', CASE WHEN att.id IS NOT NULL THEN att.troop_tiers END,
      'def_tiers', CASE WHEN def.id IS NOT NULL AND NEW.defender_kind = 'PLAYER' THEN def.troop_tiers END,
      'att_lord', CASE WHEN att.id IS NOT NULL THEN cf_lord_level(att.honor) END,
      'def_lord', CASE WHEN def.id IS NOT NULL AND NEW.defender_kind = 'PLAYER' THEN cf_lord_level(def.honor) END,
      'att_power_lost', CASE WHEN sent IS NOT NULL THEN cf_tiered_power(cf_add_troops(sent, cf_scale_troops(left_, -1)), coalesce(att.troop_tiers, '{}'::jsonb)) END,
      'def_power_lost', CASE WHEN d_before IS NOT NULL THEN cf_tiered_power(cf_add_troops(d_before, cf_scale_troops(d_after, -1)), coalesce(def.troop_tiers, '{}'::jsonb)) END));
    -- part 46: a round-by-round battle left its full story; survivors come from it exactly
    v_note := nullif(current_setting('cf.battle_sim', true), '');
    IF v_note IS NOT NULL THEN
      PERFORM set_config('cf.battle_sim', '', true);
      NEW.details := NEW.details || jsonb_build_object('sim', v_note::jsonb - 'back_att' - 'back_def',
        'att_left', v_note::jsonb -> 'back_att', 'def_left', v_note::jsonb -> 'back_def');
    END IF;
  EXCEPTION WHEN OTHERS THEN
    NEW.details := '{}'::jsonb;   -- never let the report details stop a battle
    PERFORM set_config('cf.battle_sim', '', true);
  END;
  RETURN NEW;
END $$;
