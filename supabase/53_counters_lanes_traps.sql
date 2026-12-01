-- ===== 53: counter matrix, battle lanes, trap volleys and trap repair =====

-- ===== 53a: the 5-class counter matrix (damage multiplier, attacker -> target) =====
--               Infantry Cavalry Ranged Mage Siege
--   Infantry      1.00    1.25    0.85  1.00  1.00
--   Cavalry       0.85    1.00    1.25  1.25  1.00
--   Ranged        1.25    0.85    1.00  1.00  1.00
--   Mage          1.25    1.00    1.25  1.00  1.00
--   Siege         1.00    0.85    1.00  1.00  1.25   (and x1.25 against walls and traps)
-- Pikemen count as infantry.
CREATE OR REPLACE FUNCTION cf_counter_bonus(x text, y text) RETURNS numeric
LANGUAGE sql IMMUTABLE AS $$
  SELECT CASE CASE WHEN x = 'pikemen' THEN 'infantry' ELSE x END
    WHEN 'infantry' THEN CASE y WHEN 'cavalry' THEN 1.25 WHEN 'archers' THEN 0.85 ELSE 1.00 END
    WHEN 'cavalry'  THEN CASE y WHEN 'infantry' THEN 0.85 WHEN 'pikemen' THEN 0.85 WHEN 'archers' THEN 1.25 WHEN 'mages' THEN 1.25 ELSE 1.00 END
    WHEN 'archers'  THEN CASE y WHEN 'infantry' THEN 1.25 WHEN 'pikemen' THEN 1.25 WHEN 'cavalry' THEN 0.85 ELSE 1.00 END
    WHEN 'mages'    THEN CASE y WHEN 'infantry' THEN 1.25 WHEN 'pikemen' THEN 1.25 WHEN 'archers' THEN 1.25 ELSE 1.00 END
    WHEN 'siege'    THEN CASE y WHEN 'cavalry' THEN 0.85 WHEN 'siege' THEN 1.25 ELSE 1.00 END
    ELSE 1.00 END
$$;

CREATE OR REPLACE FUNCTION cf_sim_counter(x text, y text) RETURNS float8
LANGUAGE sql IMMUTABLE AS $$ SELECT cf_counter_bonus(x, y)::float8 $$;

-- ===== 53b: lanes: 1 Infantry, 2 Cavalry, 3 Mages, 4 Ranged & Siege (stats come from cf_troop_stats) =====
CREATE OR REPLACE FUNCTION cf_sim_base(k text, OUT b_row int, OUT b_atk float8, OUT b_def float8, OUT b_hp float8)
LANGUAGE sql IMMUTABLE AS $$
  SELECT CASE k WHEN 'infantry' THEN 1 WHEN 'pikemen' THEN 1 WHEN 'cavalry' THEN 2 WHEN 'mages' THEN 3 ELSE 4 END,
         s.atk::float8, s.def::float8, s.hp::float8
    FROM cf_troop_stats(k, 1) s
$$;

-- ===== 53e: trap research: build speed, repair speed and cost, auto-repair (cf_stat_weight from part 50) =====

CREATE OR REPLACE FUNCTION cf_stat_weight(p_want text, p_have text) RETURNS numeric
LANGUAGE sql IMMUTABLE AS $$
  SELECT CASE
    WHEN p_want = p_have THEN 1
    WHEN p_want = 'build_speed'    AND p_have = 'build_research' THEN 1
    WHEN p_want = 'research_speed' AND p_have = 'build_research' THEN 1
    WHEN p_want = 'heal_speed'     AND p_have = 'apothecary' THEN 1.25      -- Master Apothecaries: -4% cost, +5% speed
    WHEN p_want = 'heal_cost'      AND p_have = 'apothecary' THEN 1
    WHEN p_want IN ('food_yield', 'timber_yield') AND p_have IN ('ft_yield', 'all_yield') THEN 1
    WHEN p_want = 'stone_yield' AND p_have IN ('sg_yield', 'all_yield') THEN 1
    WHEN p_want = 'gold_yield'  AND p_have IN ('sg_yield', 'all_yield', 'treasury') THEN 1
    WHEN p_want IN ('gather_food', 'gather_timber') AND p_have IN ('gather_fw', 'gather_all', 'caravan') THEN 1
    WHEN p_want = 'gather_stone' AND p_have IN ('gather_so', 'gather_all', 'caravan') THEN 1
    WHEN p_want = 'gather_gold'  AND p_have IN ('gather_so', 'gather_all', 'caravan', 'treasury') THEN 1
    WHEN p_want = 'load' AND p_have = 'caravan' THEN 1
    WHEN p_want IN ('atk_infantry', 'atk_pikemen') AND p_have IN ('atk_inf', 'atk_ic') THEN 1
    WHEN p_want = 'atk_cavalry' AND p_have IN ('atk_cav', 'atk_ic') THEN 1
    WHEN p_want IN ('atk_archers', 'atk_mages') AND p_have IN ('atk_rng', 'atk_rs') THEN 1
    WHEN p_want = 'atk_mages' AND p_have IN ('atk_mage', 'mage_dmg', 'surge', 'arcane_m') THEN 1
    WHEN p_want = 'def_mages' AND p_have IN ('mward', 'arcane_m') THEN 1
    WHEN p_want = 'hp_mages'  AND p_have IN ('mward', 'arcane_m') THEN 1
    WHEN p_want = 'pierce_mages' AND p_have = 'mage_pierce' THEN 1
    WHEN p_want = 'atk_siege' AND p_have IN ('atk_sie', 'atk_rs') THEN 1
    WHEN p_want IN ('def_infantry', 'def_pikemen') AND p_have = 'def_inf' THEN 1
    WHEN p_want = 'def_cavalry' AND p_have = 'def_cav' THEN 1
    WHEN p_want IN ('def_archers', 'def_mages', 'def_siege') AND p_have = 'def_rs' THEN 1
    WHEN p_want = 'atk_global' AND p_have IN ('atk_all', 'dominion') THEN 1
    WHEN p_want = 'def_global' AND p_have IN ('def_all', 'aegis', 'bulwark', 'dominion') THEN 1
    WHEN p_want = 'hp_global'  AND p_have IN ('hp_all', 'aegis', 'bulwark', 'dominion') THEN 1
    WHEN p_want = 'trap_atk' AND p_have IN ('trap_ah', 'rampart') THEN 1
    WHEN p_want = 'trap_hp'  AND p_have IN ('trap_ah', 'rampart') THEN 1
    WHEN p_want = 'trap_cap' AND p_have IN ('pit_palisade', 'bastion_cap', 'rampart') THEN 1
    WHEN p_want = 'trap_build_speed' AND p_have IN ('pit_palisade', 'bastion_cap') THEN 1
    WHEN p_want = 'trap_repair_speed' AND p_have = 'trap_reset' THEN 1               -- Rapid Trap Reset: +5% speed per level
    WHEN p_want = 'trap_repair_cost' AND p_have = 'trap_reset' THEN 0.6              -- and -3% repair cost per level
    WHEN p_want = 'trap_recover' AND p_have = 'rampart' THEN 1                       -- Citadel Rampart: auto-repair 5% per level
    WHEN p_want = 'dealt'  AND p_have = 'warcry' THEN 1
    WHEN p_want = 'red'    AND p_have = 'mitigation' THEN 1
    WHEN p_want = 'pierce' AND p_have = 'lethality' THEN 1
    ELSE 0 END
$$;

-- the wall's own bonus to its traps' health (+3% a level), next to trap research (cf_sim_buffs from part 50)
CREATE OR REPLACE FUNCTION cf_sim_buffs(p players, p_target text, p_rally boolean, p_home boolean) RETURNS jsonb
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT jsonb_build_object(
    'atk', cf_parts_sum(cf_atk_parts(p, p_target)) + cf_rstat(p.research, 'atk_global'),
    'def', cf_parts_sum(cf_def_parts(p)) + cf_rstat(p.research, 'def_global'),
    'hp', cf_lord_level(p.honor) + CASE WHEN p_home THEN p.keep_level ELSE 0 END + cf_rstat(p.research, 'hp_global'),
    'dealt', CASE WHEN p_rally THEN 18 ELSE 0 END + cf_rstat(p.research, 'dealt'),
    'red', cf_rstat(p.research, 'red'),
    'pierce', cf_rstat(p.research, 'pierce'),
    'charge', cf_rstat(p.research, 'charge'),
    'breach', cf_rstat(p.research, 'breach'))
  || (SELECT jsonb_object_agg('atk_' || k, cf_rstat(p.research, 'atk_' || k)) FROM unnest(cf_troop_keys()) k)
  || (SELECT jsonb_object_agg('def_' || k, cf_rstat(p.research, 'def_' || k)) FROM unnest(cf_troop_keys()) k)
  || jsonb_build_object('hp_mages', cf_rstat(p.research, 'hp_mages'), 'pierce_mages', cf_rstat(p.research, 'pierce_mages'),
                        'trap_hp', cf_rstat(p.research, 'trap_hp'), 'wall_buff', p.wall_level * 3)
$$;

-- ===== 53c: the battle loop with lanes, flank charges, trap volleys and replay events =====
-- Lanes: 1 Infantry, 2 Cavalry, 3 Mages, 4 Ranged & Siege. Everyone hits the nearest enemy lane,
-- split by headcount when a lane holds two classes.
-- Cavalry, rounds 1-3: Shock Charge (+10% damage, + Cavalry Shock Charge research) and a flank strike,
--   60% at the nearest lane and 40% at the mages and ranged/siege behind it. From round 4: nearest lane.
-- Siege hits the nearest lane every round and, against a castle, also the wall and the traps
--   (x1.25 vs structures, more with Siege Wall-Breakers).
-- Traps (castle defence only) fire in rounds 1-5 while any are left:
--   damage per round = traps x ATK x (1 + trap research + wall bonus) x 1.30 vs their target class x 0.20.
--   Traps are only lost to siege: lost = min(traps, damage / trap HP).
-- Each round lists its events (flank charges, mage spells, trap volleys, siege on the wall) for the replay.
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
    ed[i] := GREATEST(ts.a * 0.2, ts.d * (1 + (coalesce((buf->>'def')::float8, 0) + coalesce((buf->>('def_' || keys[i - s * 6]))::float8, 0)) / 100));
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
                   dealt + CASE WHEN keys[i - me] = 'cavalry' AND flank[s + 1]
                     THEN 10 + coalesce((sbuf->>'charge')::float8, 0) ELSE 0 END, red);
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
                   / GREATEST(0.05, 1 + red / 100);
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

-- ===== 53d: trap casualties, auto-repair and the repair queue =====
-- After a defence: Citadel Rampart Mastery puts 5% a level of the traps lost straight back at no cost;
-- the rest go to the broken pool (no more than the wall has room for).
-- Repairing: cost = round(build cost x max(0.25, 0.55 - healing discount - Rapid Trap Reset 3%/lv)),
-- time = ceil(broken x build time x 0.5 / (1 + trap build speed + Rapid Trap Reset 5%/lv)).

ALTER TABLE players ADD COLUMN IF NOT EXISTS broken_traps jsonb NOT NULL DEFAULT '{}'::jsonb;
ALTER TABLE players ADD COLUMN IF NOT EXISTS trap_repair jsonb;

CREATE OR REPLACE FUNCTION cf_trap_repair_mult(p players) RETURNS numeric
LANGUAGE sql STABLE AS $$
  SELECT GREATEST(0.25, 0.55 - cf_rstat(p.research, 'heal_cost') / 100 - cf_rstat(p.research, 'trap_repair_cost') / 100)
$$;

-- Cost and time to repair a set of broken traps.
CREATE OR REPLACE FUNCTION cf_trap_repair_quote(p players, p_broken jsonb,
  OUT food bigint, OUT timber bigint, OUT stone bigint, OUT gold bigint, OUT secs int)
LANGUAGE plpgsql STABLE SECURITY DEFINER SET search_path = public AS $$
DECLARE k text; n bigint; s record; m numeric := cf_trap_repair_mult(p); raw numeric := 0;
BEGIN
  food := 0; timber := 0; stone := 0; gold := 0;
  FOREACH k IN ARRAY cf_trap_keys() LOOP
    n := cf_trap_count(p_broken, k);
    CONTINUE WHEN n <= 0;
    s := cf_trap_stats(k);
    food := food + n * round(s.food * m); timber := timber + n * round(s.timber * m);
    stone := stone + n * round(s.stone * m); gold := gold + n * round(s.gold * m);
    raw := raw + n * s.secs * 0.5;
  END LOOP;
  secs := CASE WHEN raw = 0 THEN 0 ELSE GREATEST(ceil(raw / (1 + (cf_rstat(p.research, 'trap_build_speed')
            + cf_rstat(p.research, 'trap_repair_speed')) / 100)), 1) END;
END $$;

-- What happens to the traps after a castle defence. Returns the wall state for the report.
CREATE OR REPLACE FUNCTION cf_trap_aftermath(d players, p_sim jsonb) RETURNS jsonb
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE
  k text; lost bigint; auto bigint; total_lost bigint := 0; total_auto bigint := 0; room bigint;
  keep jsonb := '{}'::jsonb; brk jsonb := '{}'::jsonb; q record; pct numeric := LEAST(cf_rstat(d.research, 'trap_recover'), 90);
  left_j jsonb := coalesce(p_sim->'traps_left', d.traps);
BEGIN
  FOREACH k IN ARRAY cf_trap_keys() LOOP
    lost := GREATEST(cf_trap_count(d.traps, k) - cf_trap_count(left_j, k), 0);
    auto := floor(lost * pct / 100);
    keep := keep || jsonb_build_object(k, cf_trap_count(left_j, k) + auto);
    IF lost - auto > 0 THEN brk := brk || jsonb_build_object(k, lost - auto); END IF;
    total_lost := total_lost + lost; total_auto := total_auto + auto;
  END LOOP;
  -- the broken pool can't hold more than the wall has room for
  room := GREATEST(cf_player_trap_cap(d) - cf_traps_total(keep) - cf_traps_total(d.broken_traps), 0);
  IF cf_traps_total(brk) > room THEN
    SELECT coalesce(jsonb_object_agg(key, floor(value::numeric * room / cf_traps_total(brk))), '{}'::jsonb) INTO brk FROM jsonb_each_text(brk);
  END IF;
  UPDATE players SET traps = keep,
         broken_traps = (SELECT coalesce(jsonb_object_agg(kk, cf_trap_count(broken_traps, kk) + cf_trap_count(brk, kk))
                                         FILTER (WHERE cf_trap_count(broken_traps, kk) + cf_trap_count(brk, kk) > 0), '{}'::jsonb)
                           FROM unnest(cf_trap_keys()) kk)
   WHERE id = d.id;
  q := cf_trap_repair_quote(d, brk);
  RETURN jsonb_build_object('trap_casualties', total_lost, 'auto_repaired', total_auto, 'auto_pct', pct,
    'broken', brk, 'broken_total', cf_traps_total(brk),
    'repair_cost', jsonb_build_object('food', q.food, 'timber', q.timber, 'stone', q.stone, 'gold', q.gold),
    'repair_secs', q.secs);
END $$;

-- Finished trap jobs (new traps or repairs) go onto the wall.
CREATE OR REPLACE FUNCTION cf_trap_release(p players) RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
BEGIN
  IF p.trap_ends_at IS NULL OR p.trap_ends_at > now() THEN RETURN p; END IF;
  IF p.trap_key = 'REPAIR' THEN
    UPDATE players SET traps = (SELECT jsonb_object_agg(k, cf_trap_count(traps, k) + cf_trap_count(trap_repair, k)) FROM unnest(cf_trap_keys()) k),
                       trap_key = NULL, trap_qty = NULL, trap_ends_at = NULL, trap_repair = NULL
     WHERE id = p.id RETURNING * INTO p;
  ELSE
    UPDATE players SET traps = traps || jsonb_build_object(trap_key, cf_trap_count(traps, trap_key) + trap_qty),
                       trap_key = NULL, trap_qty = NULL, trap_ends_at = NULL
     WHERE id = p.id RETURNING * INTO p;
  END IF;
  RETURN p;
END $$;
REVOKE ALL ON FUNCTION cf_trap_release(players) FROM PUBLIC, anon, authenticated;

-- Repair every broken trap in one job (uses the Wall/Workshop queue).
CREATE OR REPLACE FUNCTION repair_traps() RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE p players := cf_me_for_update(); q record; n bigint;
BEGIN
  p := cf_trap_release(p);
  n := cf_traps_total(p.broken_traps);
  IF n = 0 THEN RAISE EXCEPTION 'No traps need repairing.'; END IF;
  IF p.trap_key IS NOT NULL THEN RAISE EXCEPTION 'The Workshop is already busy with traps.'; END IF;
  q := cf_trap_repair_quote(p, p.broken_traps);
  IF p.food < q.food OR p.timber < q.timber OR p.stone < q.stone OR p.gold < q.gold THEN
    RAISE EXCEPTION 'Repairs need % Food, % Wood, % Stone and % Gold.', q.food, q.timber, q.stone, q.gold;
  END IF;
  UPDATE players SET food = food - q.food, timber = timber - q.timber, stone = stone - q.stone, gold = gold - q.gold,
         trap_key = 'REPAIR', trap_qty = n, trap_repair = broken_traps, broken_traps = '{}'::jsonb,
         trap_ends_at = now() + make_interval(secs => q.secs)
   WHERE id = p.id RETURNING * INTO p;
  RETURN p;
END $$;
REVOKE ALL ON FUNCTION repair_traps() FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION repair_traps() TO authenticated;

-- Building traps: also faster with trap build speed research.
CREATE OR REPLACE FUNCTION build_traps(p_type text, p_qty int) RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE p players := cf_me_for_update(); s record; q bigint := coalesce(p_qty, 0); have bigint; secs int;
BEGIN
  p := cf_trap_release(p);
  s := cf_trap_stats(p_type);
  IF s.tier IS NULL THEN RAISE EXCEPTION 'Unknown trap %', p_type; END IF;
  IF q < 1 THEN RAISE EXCEPTION 'Choose how many traps to build.'; END IF;
  IF p.trap_key IS NOT NULL THEN RAISE EXCEPTION 'The Workshop is already busy with traps.'; END IF;
  IF p.wall_level < s.wall_req THEN RAISE EXCEPTION '% need the Castle Wall at level %.', s.name, s.wall_req; END IF;
  IF p.siege_level < s.workshop_req THEN RAISE EXCEPTION '% need the Workshop at level %.', s.name, s.workshop_req; END IF;
  have := cf_traps_total(p.traps) + cf_traps_total(p.broken_traps);
  IF have + q > cf_player_trap_cap(p) THEN
    RAISE EXCEPTION 'Your wall holds % traps, broken ones included (% room left).', cf_player_trap_cap(p), GREATEST(cf_player_trap_cap(p) - have, 0);
  END IF;
  IF p.food < s.food * q OR p.timber < s.timber * q OR p.stone < s.stone * q OR p.gold < s.gold * q THEN
    RAISE EXCEPTION 'Not enough resources for % traps.', q;
  END IF;
  secs := GREATEST(ceil(q * s.secs * GREATEST(1 - (p.siege_level - 1) * 0.02, 0.5)
            / (1 + cf_rstat(p.research, 'trap_build_speed') / 100))::int, 1);
  UPDATE players SET food = food - s.food * q, timber = timber - s.timber * q, stone = stone - s.stone * q, gold = gold - s.gold * q,
    trap_key = p_type, trap_qty = q, trap_ends_at = now() + make_interval(secs => secs)
  WHERE id = p.id RETURNING * INTO p;
  RETURN p;
END $$;
REVOKE ALL ON FUNCTION build_traps(text, int) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION build_traps(text, int) TO authenticated;

-- What the app shows on the Wall: broken traps and what repairing them would cost.
CREATE OR REPLACE FUNCTION my_trap_repair() RETURNS jsonb
LANGUAGE plpgsql STABLE SECURITY DEFINER SET search_path = public AS $$
DECLARE p players; q record;
BEGIN
  SELECT * INTO p FROM players WHERE id = auth.uid();
  IF NOT FOUND THEN RETURN '{}'::jsonb; END IF;
  q := cf_trap_repair_quote(p, p.broken_traps);
  RETURN jsonb_build_object('broken', p.broken_traps, 'food', q.food, 'timber', q.timber, 'stone', q.stone, 'gold', q.gold, 'secs', q.secs);
END $$;
REVOKE ALL ON FUNCTION my_trap_repair() FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION my_trap_repair() TO authenticated;

-- ===== 53f: cf_resolve_march: trap aftermath in the report (same as part 52 otherwise) =====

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
  def := cf_trap_release(def);   -- traps finished in the queue stand on the wall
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
  v_tl := cf_traps_total(def.traps) - cf_traps_total(v_sim->'traps_left');
  v_sim := v_sim || jsonb_build_object('wall_state', cf_trap_aftermath(def, v_sim));   -- auto-repair, broken pool, repair quote

  IF c.victory THEN
    v_carry := round(GREATEST(cf_army_load(v_left, att.troop_tiers), 200) / 4 * (1 + cf_rstat(att.research, 'load') / 100));   -- each resource up to a quarter of carry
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

-- ===== 53f: cf_resolve_rally: trap aftermath in the report (same as part 52 otherwise) =====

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
      v_carry := round(GREATEST(cf_army_load(coalesce(v_back, cf_scale_troops(v_army, 1 - c.att_loss)),
                                     (SELECT troop_tiers FROM players WHERE id = r.leader_id)), 200)::bigint / 4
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
    v_tl := cf_traps_total(def.traps) - cf_traps_total(v_sim->'traps_left');
    v_sim := v_sim || jsonb_build_object('wall_state', cf_trap_aftermath(def, v_sim));   -- auto-repair, broken pool, repair quote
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

