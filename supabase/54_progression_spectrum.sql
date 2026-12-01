-- ===== 54: the master progression spectrum =====
-- March and rally capacity follow the Castle (Keep) level, tier by tier, before research:
--   Tier 1 (Keep 1-5)   march  5,000 -> 10,500   rally  25,000 ->  50,000
--   Tier 2 (Keep 6-12)  march 13,500 -> 26,000   rally  60,000 -> 100,000
--   Tier 3 (Keep 13-20) march 31,000 -> 51,000   rally 125,000 -> 225,000
--   Tier 4 (Keep 21-25) march 76,000 -> 81,000   rally 300,000 -> 400,000
-- With every Banner Command / War Standards maxed that makes 12,000 / 35,000 / 75,000 / 135,000
-- per march and 50,000 / 125,000 / 325,000 / 650,000 per rally at the top of each tier.
-- Academy passive: +1% construction and research speed per Academy level up to 5%, and research
-- another +1% per level from 21 (so +10% at 25).
-- Mage attack comes only from mage research (and all-troop attack); Leyline Conduit and Cataclysmic
-- Surge are spell damage on top; mages no longer take ranged attack/defence research.

CREATE OR REPLACE FUNCTION cf_march_base(p_keep int) RETURNS bigint
LANGUAGE sql IMMUTABLE AS $$ SELECT (ARRAY[5000, 6375, 7750, 9125, 10500, 13500, 15583, 17667, 19750, 21833, 23917, 26000, 31000, 33857, 36714, 39571, 42429, 45286, 48143, 51000, 76000, 77250, 78500, 79750, 81000])[LEAST(GREATEST(coalesce(p_keep, 1), 1), 25)]::bigint $$;

CREATE OR REPLACE FUNCTION cf_rally_base(p_keep int) RETURNS bigint
LANGUAGE sql IMMUTABLE AS $$ SELECT (ARRAY[25000, 31250, 37500, 43750, 50000, 60000, 66667, 73333, 80000, 86667, 93333, 100000, 125000, 139286, 153571, 167857, 182143, 196429, 210714, 225000, 300000, 325000, 350000, 375000, 400000])[LEAST(GREATEST(coalesce(p_keep, 1), 1), 25)]::bigint $$;

CREATE OR REPLACE FUNCTION cf_march_cap(p players) RETURNS bigint
LANGUAGE sql STABLE AS $$ SELECT cf_march_base(p.keep_level) + cf_rstat(p.research, 'march_cap')::bigint $$;

CREATE OR REPLACE FUNCTION cf_rally_cap(p players) RETURNS bigint
LANGUAGE sql STABLE AS $$ SELECT cf_rally_base(p.keep_level) + cf_rstat(p.research, 'rally_cap')::bigint $$;

CREATE OR REPLACE FUNCTION cf_research_speed(p players) RETURNS numeric
LANGUAGE sql STABLE AS $$
  SELECT cf_rstat(p.research, 'research_speed') + LEAST(GREATEST(p.academy_level, 1), 5) + GREATEST(p.academy_level - 20, 0)
$$;

-- ===== 54a: mage research stays with mages (cf_stat_weight from part 53) =====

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
    WHEN p_want = 'atk_archers' AND p_have IN ('atk_rng', 'atk_rs') THEN 1
    WHEN p_want = 'atk_mages' AND p_have IN ('atk_mage', 'arcane_m') THEN 1
    WHEN p_want = 'spell' AND p_have IN ('mage_dmg', 'surge') THEN 1               -- mage spell / AoE damage
    WHEN p_want = 'def_mages' AND p_have IN ('mward', 'arcane_m') THEN 1
    WHEN p_want = 'hp_mages'  AND p_have IN ('mward', 'arcane_m') THEN 1
    WHEN p_want = 'pierce_mages' AND p_have = 'mage_pierce' THEN 1
    WHEN p_want = 'atk_siege' AND p_have IN ('atk_sie', 'atk_rs') THEN 1
    WHEN p_want IN ('def_infantry', 'def_pikemen') AND p_have = 'def_inf' THEN 1
    WHEN p_want = 'def_cavalry' AND p_have = 'def_cav' THEN 1
    WHEN p_want IN ('def_archers', 'def_siege') AND p_have = 'def_rs' THEN 1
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

-- spell damage for mages (cf_sim_buffs from part 53)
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
                        'trap_hp', cf_rstat(p.research, 'trap_hp'), 'wall_buff', p.wall_level * 3,
                        'dealt_mages', cf_rstat(p.research, 'spell'))
$$;

-- ===== 54b: per-class damage dealt (mage spells), defence without a floor, mitigation as (1 - %) (same as part 53 otherwise) =====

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
                   dealt + coalesce((sbuf->>('dealt_' || keys[i - me]))::float8, 0) + CASE WHEN keys[i - me] = 'cavalry' AND flank[s + 1]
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

-- ===== 54c: the Academy passive speeds construction too (cf_research_bonus from part 50) =====

CREATE OR REPLACE FUNCTION cf_research_bonus(p_player uuid, p_key text) RETURNS numeric
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT coalesce((research->>p_key)::int, 0)
         * coalesce((SELECT per_level FROM research_nodes WHERE key = p_key), (cf_research_def(p_key)).per_level)
       + CASE p_key
           WHEN 'MASONRY'        THEN cf_talent_pct(talents, 'MASONS') + cf_title_pct(id, 'eco') + cf_rstat(research, 'build_speed')
                                  + LEAST(GREATEST(academy_level, 1), 5)   -- Academy passive
           WHEN 'DRILL_DOCTRINE' THEN cf_talent_pct(talents, 'DRILLMASTERS') + cf_vip_pct(id, 'train') + cf_rstat(research, 'train_speed')
           WHEN 'CARTOGRAPHY'    THEN cf_talent_pct(talents, 'LOGISTICS') + cf_vip_pct(id, 'march') + cf_rstat(research, 'march_speed')
           WHEN 'WEAPON_FORGING' THEN cf_talent_pct(talents, 'WARLORD')
           WHEN 'SIEGECRAFT'     THEN cf_talent_pct(talents, 'SIEGE_MASTER')
           WHEN 'DRAGONLORE'     THEN cf_rstat(research, 'monster')
           WHEN 'HERBOLOGY'      THEN cf_rstat(research, 'heal_cost')
           WHEN 'FOOD_YIELD'     THEN cf_talent_pct(talents, 'STEWARDS') + cf_title_pct(id, 'eco') + cf_vip_pct(id, 'yield') + cf_rstat(research, 'food_yield')
           WHEN 'TIMBER_YIELD'   THEN cf_talent_pct(talents, 'STEWARDS') + cf_title_pct(id, 'eco') + cf_vip_pct(id, 'yield') + cf_rstat(research, 'timber_yield')
           WHEN 'STONE_YIELD'    THEN cf_talent_pct(talents, 'STEWARDS') + cf_title_pct(id, 'eco') + cf_vip_pct(id, 'yield') + cf_rstat(research, 'stone_yield')
           WHEN 'GOLD_YIELD'     THEN cf_talent_pct(talents, 'STEWARDS') + cf_title_pct(id, 'eco') + cf_vip_pct(id, 'yield') + cf_rstat(research, 'gold_yield')
           ELSE 0 END
    FROM players WHERE id = p_player
$$;
-- ===== 54d: the combat damage formula (reference sheet) =====
--   Raw = stack x effective ATK x counter x special skills (1 + damage dealt %) x 0.12
--   Mitigated = Raw x 100 / (100 + effective DEF, after Armor Piercing) x (1 - damage mitigation %)
--   Casualties = min(stack, floor(Mitigated / effective HP))
CREATE OR REPLACE FUNCTION cf_sim_dmg(n float8, a float8, d float8, counter float8, dealt float8, red float8) RETURNS float8
LANGUAGE sql IMMUTABLE AS $$
  SELECT CASE WHEN n <= 0 THEN 0 ELSE
    n * a * counter * GREATEST(0, 1 + dealt / 100) * 0.12 * 100 / (100 + GREATEST(d, 0)) * GREATEST(0, 1 - red / 100) END
$$;

-- ===== 54e: where the fallen go =====
-- Castle defenders: 85% to the hospital; attackers and open-field fights: 60%; monsters and other PvE: 100%.
-- Beds limit it; then Battlefield Triage turns up to 15% of the dead into wounded while beds remain.
-- (No more lightly wounded walking straight back: survivors are survivors.)
CREATE OR REPLACE FUNCTION cf_hospitalize(p_player uuid, p_before jsonb, p_after jsonb, p_frac numeric) RETURNS bigint
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE
  pl players; k text; lost bigint; want jsonb := '{}'::jsonb; total bigint := 0; free bigint; scale numeric;
  adm jsonb; added bigint; extra jsonb := '{}'::jsonb; etotal bigint := 0; tri numeric;
BEGIN
  SELECT * INTO pl FROM players WHERE id = p_player;
  IF NOT FOUND THEN RETURN 0; END IF;
  FOREACH k IN ARRAY cf_troop_keys() LOOP
    lost := GREATEST(cf_tq(p_before, k) - cf_tq(p_after, k), 0);
    IF floor(lost * p_frac) > 0 THEN want := want || jsonb_build_object(k, floor(lost * p_frac)::bigint); total := total + floor(lost * p_frac); END IF;
  END LOOP;
  free := GREATEST(cf_player_beds(pl) - cf_unit_count(pl.wounded) - cf_unit_count(pl.heal_troops), 0);
  scale := CASE WHEN total = 0 THEN 0 ELSE LEAST(1, free::numeric / total) END;
  adm := cf_scale_troops(want, scale);
  added := cf_unit_count(adm);
  -- Battlefield Triage: some of the dead come back wounded while beds remain
  tri := LEAST(cf_rstat(pl.research, 'triage'), 100);
  IF p_frac < 1 AND tri > 0 AND free - added > 0 THEN
    FOREACH k IN ARRAY cf_troop_keys() LOOP
      lost := GREATEST(cf_tq(p_before, k) - cf_tq(p_after, k), 0) - cf_tq(adm, k);
      IF floor(lost * tri / 100) > 0 THEN extra := extra || jsonb_build_object(k, floor(lost * tri / 100)::bigint); etotal := etotal + floor(lost * tri / 100); END IF;
    END LOOP;
    IF etotal > 0 THEN
      extra := cf_scale_troops(extra, LEAST(1, (free - added)::numeric / etotal));
      adm := cf_add_troops(adm, extra); added := cf_unit_count(adm);
    END IF;
  END IF;
  IF added = 0 THEN RETURN 0; END IF;
  UPDATE players SET wounded = cf_add_troops(wounded, adm) WHERE id = p_player;
  RETURN added;
END $$;
REVOKE ALL ON FUNCTION cf_hospitalize(uuid, jsonb, jsonb, numeric) FROM PUBLIC, anon, authenticated;

-- ===== 54f: march time = distance in tiles / (speed x (1 + march speed bonus) x 0.01) =====
-- This returns the time at speed 120; dispatch_march then scales it to the army's slowest unit.
CREATE OR REPLACE FUNCTION cf_travel_seconds(x1 int, y1 int, x2 int, y2 int, p_alliance uuid) RETURNS int
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT GREATEST(ceil(sqrt(power(x2 - x1, 2) + power(y2 - y1, 2)) / 14.0
    / (120 * (1 + (cf_tech_level(p_alliance, 'MARCH') * 5 + coalesce(cf_research_bonus(auth.uid(), 'CARTOGRAPHY'), 0)) / 100) * 0.01))::int, 3)
$$;

-- ===== 54g: cf_resolve_march: casualty split and carrying (same as part 53 otherwise) =====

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
                         cf_wall_hp(def), def.traps, cf_trap_buff(def), hashtext(m.id::text));
  v_edge := cf_counter_edge(m.troops_json, v_before);   -- shown as army mix
  v_atk := (v_sim->>'att_str')::numeric; v_def := (v_sim->>'def_str')::numeric; v_tp := (v_sim->>'trap_kills')::numeric;
  v_left := cf_sim_back(m.troops_json, v_sim->'att_left', 0);
  v_def_left := cf_sim_back(v_before, v_sim->'def_left', 0);
  SELECT (v_sim->>'victory')::boolean AS victory, 1 - cf_unit_count(v_left)::numeric / GREATEST(cf_unit_count(m.troops_json), 1) AS att_loss,
         0::numeric AS def_loss INTO c;
  v_def_losses := cf_unit_count(v_before) - cf_unit_count(v_def_left);
  v_own_left := cf_embassy_split(def.id, v_own, v_before, v_def_left);
  v_dw := cf_hospitalize(def.id, v_own, v_own_left, 0.85);   -- defenders mostly survive, wounded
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
  v_aw := cf_hospitalize(att.id, m.troops_json, v_left, 0.6);   -- most of the badly wounded are carried home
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

-- ===== 54g: cf_resolve_rally: casualty split and carrying (same as part 53 otherwise) =====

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
    v_def_left := cf_sim_back(v_before, v_sim->'def_left', 0);
    v_def_losses := cf_unit_count(v_before) - cf_unit_count(v_def_left);
    v_own_left := cf_embassy_split(def.id, v_own, v_before, v_def_left);
    v_dw := cf_hospitalize(def.id, v_own, v_own_left, 0.85);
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

-- ===== 54h: camp raids are open-field fights: 60% of the fallen to hospital (cf_raid_camp from part 46) =====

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
    v_left := cf_sim_back(m.troops_json, v_sim->'att_left', 0);
    v_def_left := cf_sim_back(v_camp.troops_json, v_sim->'def_left', 0);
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
    v_aw := cf_hospitalize(att.id, m.troops_json, v_left, 0.6);   -- most of the badly wounded are carried home
    v_dw := cf_hospitalize(def.id, v_camp.troops_json, v_def_left, 0.6);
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

-- allies defending a castle get the defenders' 85% (cf_embassy_split from part 51)
CREATE OR REPLACE FUNCTION cf_embassy_split(p_host uuid, p_own jsonb, p_before jsonb, p_left jsonb) RETURNS jsonb
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE r castle_reinforcements; v jsonb; own_left jsonb;
BEGIN
  SELECT jsonb_object_agg(k, floor(cf_tq(p_own, k) * cf_tq(p_left, k)::numeric / GREATEST(cf_tq(p_before, k), 1))::bigint)
    INTO own_left FROM unnest(cf_troop_keys()) k;
  FOR r IN SELECT * FROM castle_reinforcements WHERE host_id = p_host FOR UPDATE LOOP
    SELECT jsonb_object_agg(k, floor(cf_tq(r.troops_json, k) * cf_tq(p_left, k)::numeric / GREATEST(cf_tq(p_before, k), 1))::bigint)
      INTO v FROM unnest(cf_troop_keys()) k;
    PERFORM cf_hospitalize(r.player_id, r.troops_json, v, 0.85);   -- they defended a castle
    IF cf_unit_count(v) = 0 THEN
      DELETE FROM castle_reinforcements WHERE host_id = r.host_id AND player_id = r.player_id;
    ELSE
      UPDATE castle_reinforcements SET troops_json = v WHERE host_id = r.host_id AND player_id = r.player_id;
    END IF;
  END LOOP;
  RETURN own_left;
END $$;

-- the Campaign is PvE: every fallen troop goes to the hospital (campaign_attack from part 29)
CREATE OR REPLACE FUNCTION campaign_attack() RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE
  p players := cf_me_for_update();
  st int; army jsonb; left_army jsonb; enemy jsonb; v_atk numeric; v_def bigint; v_edge numeric; c record; r record; aw bigint;
BEGIN
  st := p.campaign_stage + 1;
  IF st > 30 THEN RAISE EXCEPTION 'You have conquered the whole Campaign!'; END IF;
  army := cf_player_troops(p);
  IF cf_unit_count(army) = 0 THEN RAISE EXCEPTION 'You have no troops at home to fight with.'; END IF;
  enemy := cf_campaign_army(st);
  v_def := cf_campaign_power(st);
  v_edge := cf_counter_edge(army, enemy);
  v_atk := cf_tiered_power(army, p.troop_tiers) * cf_attack_bonus(p.id, 'CAMPAIGN') * v_edge;
  c := cf_combat(v_atk, v_def);
  left_army := cf_scale_troops(army, 1 - c.att_loss);

  UPDATE players SET infantry = cf_tq(left_army,'infantry'), cavalry = cf_tq(left_army,'cavalry'),
                     archers = cf_tq(left_army,'archers'), siege = cf_tq(left_army,'siege'),
                     pikemen = cf_tq(left_army,'pikemen'), mages = cf_tq(left_army,'mages')
   WHERE id = p.id;
  aw := cf_hospitalize(p.id, army, left_army, 1.0);

  r := cf_campaign_reward(st);
  IF c.victory THEN
    UPDATE players SET campaign_stage = st,
      food = LEAST(food + r.food, 999999999), timber = LEAST(timber + r.timber, 999999999),
      stone = LEAST(stone + r.stone, 999999999), gold = LEAST(gold + r.gold, 999999999),
      speedups = speedups + r.hourglasses, honor = honor + r.honor
     WHERE id = p.id;
  ELSE
    UPDATE players SET honor = honor + 5 WHERE id = p.id;
  END IF;

  INSERT INTO battle_logs (realm_id, battle_type, attacker_id, attacker_name, attacker_alliance_id,
    defender_name, defender_kind, victory, attacker_power, defender_power, attacker_losses,
    loot_food, loot_timber, loot_stone, loot_gold, counter_pct, attacker_wounded)
  VALUES (p.home_realm_id, 'CAMPAIGN', p.id, p.username, p.alliance_id,
    left(format('Stage %s: %s', st, cf_campaign_name(st)), 48), 'CAMPAIGN', c.victory, round(v_atk), v_def,
    cf_unit_count(army) - cf_unit_count(left_army),
    CASE WHEN c.victory THEN r.food ELSE 0 END, CASE WHEN c.victory THEN r.timber ELSE 0 END,
    CASE WHEN c.victory THEN r.stone ELSE 0 END, CASE WHEN c.victory THEN r.gold ELSE 0 END,
    round((v_edge - 1) * 100), aw);

  SELECT * INTO p FROM players WHERE id = p.id;
  RETURN p;
END $$;

-- ===== 54i: gathering takes time: amount / (base rate x (1 + gathering speed)) =====
CREATE OR REPLACE FUNCTION cf_gather_seconds(node world_nodes, p_pct numeric) RETURNS numeric
LANGUAGE sql IMMUTABLE AS $$
  SELECT (coalesce(node.reward_food, 0) + coalesce(node.reward_timber, 0) + coalesce(node.reward_stone, 0) + coalesce(node.reward_gold, 0))
         / (5.0 * (1 + coalesce(p_pct, 0) / 100))
$$;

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
      pct := cf_rstat(me.research, 'gather_' || res);
      UPDATE marches SET arrives_at = arrives_at + make_interval(secs => ceil(cf_gather_seconds(node, pct)))
       WHERE id = v_id;
    END IF;
  END IF;
  RETURN v_id;
END $$;

