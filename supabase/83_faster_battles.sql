-- Part 83: faster battles. Troop health grew faster with tier than damage, so big battles ran to the 20-round
-- limit (Tier 1 mixed armies 40% of the time, Tier 4 and maxed 100%) and were decided by who had more left.
-- Troop-on-troop damage is now x2 at Tier 1 rising to x5 at Tier 4 (by the attacking troops' tier).
-- Walls, traps and the wall chip are unchanged. Simulated: Tier 1-4 battles end in ~7-10 rounds, maxed in ~12.
-- Run after part 82.

CREATE OR REPLACE FUNCTION cf_battle_sim(p_att jsonb, p_att_mult jsonb, p_att_buff jsonb,
  p_def jsonb, p_def_mult jsonb, p_def_buff jsonb, p_wall float8, p_traps jsonb, p_trap_buff float8, p_seed bigint)
RETURNS jsonb LANGUAGE plpgsql IMMUTABLE AS $$
DECLARE
  keys text[] := cf_troop_keys();
  rw int[] := array_fill(9, ARRAY[12]); cnt float8[] := array_fill(0::float8, ARRAY[12]);
  alive float8[]; ea float8[] := array_fill(1::float8, ARRAY[12]); ed float8[] := array_fill(1::float8, ARRAY[12]); dm float8[] := array_fill(1::float8, ARRAY[12]); pc float8[] := array_fill(1::float8, ARRAY[12]);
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
    pc[i] := 1 + LEAST(GREATEST(mult, 1), 4);   -- part 83: troop damage x2 at Tier 1 up to x5 at Tier 4, so battles end in ~7-10 rounds
    cnt[i] := cf_tq(CASE WHEN s = 0 THEN p_att ELSE p_def END, keys[i - s * 6]);
    ea[i] := GREATEST(1, ts.a * (1 + (coalesce((buf->>'atk')::float8, 0) + coalesce((buf->>('atk_' || keys[i - s * 6]))::float8, 0)) / 100));
    -- part 82: DEF % now divides the damage taken instead of raising the flat DEF, so equal buffs on both sides cancel out
    ed[i] := GREATEST(0, ts.d);
    dm[i] := GREATEST(0.1, 1 + (coalesce((buf->>'def')::float8, 0) + coalesce((buf->>('def_' || keys[i - s * 6]))::float8, 0)) / 100);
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
                     + CASE WHEN keys[j - en] = 'infantry' THEN coalesce((sbuf->>'vs_infantry')::float8, 0) ELSE 0 END, red)
                   / (1 + (dm[j] - 1) * GREATEST(0, 1 - pierce / 100))   -- DEF % (armor pierce cuts it too)
                   * pc[i];                                               -- battle pace by tier (part 83)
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
