-- ===== 108: the row-queue battle engine (meat shields) =====
-- Second of three parts (107: troops stored per tier; 109: train, upgrade and send by tier).
--
-- Every army is split into (type, tier) stacks, queued front to back:
--   Row 1 Infantry (and Pikemen) T1..T4, Row 2 Cavalry, Row 3 Mages, Row 4 Archers (ranged), Row 5 Siege.
-- Lower tiers stand in front of higher tiers of the same type, so cheap T1 layers soak the first volleys.
-- Up to 20 rounds; all stacks fire from the start-of-round counts and the damage lands at once.
--   Infantry, Ranged: the frontmost surviving stack (Ranged x1.15 on Cavalry and Mages).
--   Cavalry: rounds 1-3 flank charge, 25% to the biggest Mage / Ranged stack, 75% to the front.
--   Mages: ignore 40% of DEF; 80% to the front stack, 20% cleaves onto the stack behind it.
--   Siege: fires on odd rounds at x2; in a castle fight it hits the traps first, otherwise the backmost stack.
-- Damage per volley = units^0.95 (x 10000^0.05, so a 10,000-troop stack hits as before) x ATK x counter x focus x cadence x 0.12 x 100 / (100 + DEF), with the same buffs as
-- before (damage dealt / taken, DEF %, hero skills and pierce, battle pace by tier). Losses = damage / HP, the
-- leftover damage carries to the next round.
-- Overkill: a stack of at least max(250, 1% of its army) that is wiped soaks the rest of that volley; a smaller
-- "micro-layer" passes 85% of the excess to the next stack (stops 1-troop rainbow layers).
-- The defender wins if both sides still stand after round 20. The wall (8% less damage while it stands), the trap volley
-- in rounds 1-5 and hero skills every 4th round work as before.
-- Same inputs and outputs as before, plus per-stack results; callers pass exact stacks from part 109 on.

-- ---------- pieces (each testable on its own)

-- The queue's type order, front to back.
CREATE OR REPLACE FUNCTION cf_bq_order() RETURNS text[]
LANGUAGE sql IMMUTABLE AS $$ SELECT ARRAY['infantry', 'pikemen', 'cavalry', 'mages', 'archers', 'siege'] $$;

-- Slot of (type, tier) within one side: 1..24.
CREATE OR REPLACE FUNCTION cf_bq_slot(k text, t int) RETURNS int
LANGUAGE sql IMMUTABLE AS $$ SELECT (array_position(cf_bq_order(), k) - 1) * 4 + LEAST(GREATEST(t, 1), 4) $$;

-- The counter matrix (Pikemen fight as Infantry, Archers are the ranged class).
CREATE OR REPLACE FUNCTION cf_bq_counter(x text, y text) RETURNS float8
LANGUAGE sql IMMUTABLE AS $$
  SELECT CASE CASE WHEN x = 'pikemen' THEN 'infantry' ELSE x END
    WHEN 'infantry' THEN CASE WHEN y = 'cavalry' THEN 1.25 WHEN y = 'mages' THEN 0.80 ELSE 1.0 END
    WHEN 'cavalry' THEN CASE WHEN y IN ('mages', 'archers') THEN 1.30 WHEN y IN ('infantry', 'pikemen') THEN 0.80 ELSE 1.0 END
    WHEN 'mages' THEN CASE WHEN y IN ('infantry', 'pikemen') THEN 1.35 WHEN y IN ('cavalry', 'archers') THEN 0.80 ELSE 1.0 END
    WHEN 'archers' THEN CASE WHEN y IN ('cavalry', 'mages') THEN 1.25 WHEN y IN ('infantry', 'pikemen') THEN 0.85 ELSE 1.0 END
    WHEN 'siege' THEN CASE WHEN y = 'traps' THEN 1.50 WHEN y IN ('mages', 'archers', 'siege') THEN 1.20
                           WHEN y IN ('infantry', 'pikemen', 'cavalry') THEN 0.70 ELSE 1.0 END
    ELSE 1.0 END
$$;

-- Frontmost / backmost / next surviving slot in lo..hi (0 if none).
CREATE OR REPLACE FUNCTION cf_bq_front(alive float8[], lo int, hi int) RETURNS int
LANGUAGE plpgsql IMMUTABLE AS $$ BEGIN FOR i IN lo..hi LOOP IF alive[i] > 0 THEN RETURN i; END IF; END LOOP; RETURN 0; END $$;
CREATE OR REPLACE FUNCTION cf_bq_back(alive float8[], lo int, hi int) RETURNS int
LANGUAGE plpgsql IMMUTABLE AS $$ BEGIN FOR i IN REVERSE hi..lo LOOP IF alive[i] > 0 THEN RETURN i; END IF; END LOOP; RETURN 0; END $$;
CREATE OR REPLACE FUNCTION cf_bq_next(alive float8[], idx int, hi int) RETURNS int
LANGUAGE plpgsql IMMUTABLE AS $$ BEGIN FOR i IN idx + 1..hi LOOP IF alive[i] > 0 THEN RETURN i; END IF; END LOOP; RETURN 0; END $$;

-- The biggest surviving Mage or Ranged stack of the side starting at lo (0 if none): the flank charge's target.
CREATE OR REPLACE FUNCTION cf_bq_flank_target(alive float8[], lo int) RETURNS int
LANGUAGE plpgsql IMMUTABLE AS $$
DECLARE best int := 0; i int;
BEGIN
  FOR i IN lo + 12..lo + 19 LOOP   -- mages (13..16) and archers (17..20) of this side
    IF alive[i] > 0 AND (best = 0 OR alive[i] > alive[best]) THEN best := i; END IF;
  END LOOP;
  RETURN best;
END $$;

-- How much of a volley's raw damage gets through stack x's defence (for this attacker: defm = 0.60 for Mages, pierce = hero
-- armor pierce %).
CREATE OR REPLACE FUNCTION cf_bq_mit(ed float8[], dm float8[], x int, defm float8, pierce float8) RETURNS float8
LANGUAGE sql IMMUTABLE AS $$
  SELECT 100 / (100 + ed[x] * defm * GREATEST(0, 1 - pierce / 100)) / (1 + (dm[x] - 1) * GREATEST(0, 1 - pierce / 100))
$$;

-- One volley landing on slot idx: fills the stack's remaining HP this round; a legitimate layer (start count >= thresh)
-- soaks any excess, a micro-layer passes 85% of it on to the next surviving stack (and so on), re-measured against that
-- stack's own defence.
CREATE OR REPLACE FUNCTION cf_bq_hit(pd float8[], alive float8[], hp float8[], carry float8[], start float8[], thresh float8,
                                     idx int, hi int, dmg float8, ed float8[], dm float8[], defm float8, pierce float8,
                                     OUT pd_out float8[], OUT absorbed float8, OUT spilled float8)
LANGUAGE plpgsql IMMUTABLE AS $$
DECLARE cap float8; excess float8; nxt int;
BEGIN
  pd_out := pd; absorbed := 0; spilled := 0;
  WHILE idx > 0 AND dmg > 0 LOOP
    cap := GREATEST(alive[idx] * hp[idx] - carry[idx] - pd_out[idx], 0);
    IF dmg <= cap THEN pd_out[idx] := pd_out[idx] + dmg; RETURN; END IF;
    pd_out[idx] := pd_out[idx] + cap;
    excess := dmg - cap;
    IF start[idx] >= thresh THEN absorbed := absorbed + excess; RETURN; END IF;
    nxt := cf_bq_next(alive, idx, hi);
    EXIT WHEN nxt = 0;
    dmg := excess * 0.85 * cf_bq_mit(ed, dm, nxt, defm, pierce) / cf_bq_mit(ed, dm, idx, defm, pierce);
    spilled := spilled + dmg;
    idx := nxt;
  END LOOP;
END $$;

-- ---------- the engine

DROP FUNCTION IF EXISTS cf_battle_sim(jsonb, jsonb, jsonb, jsonb, jsonb, jsonb, float8, jsonb, float8, bigint);

CREATE OR REPLACE FUNCTION cf_battle_sim(p_att jsonb, p_att_mult jsonb, p_att_buff jsonb,
  p_def jsonb, p_def_mult jsonb, p_def_buff jsonb, p_wall float8, p_traps jsonb, p_trap_buff float8, p_seed bigint,
  p_att_stacks jsonb DEFAULT NULL, p_def_stacks jsonb DEFAULT NULL)
RETURNS jsonb LANGUAGE plpgsql IMMUTABLE AS $$
DECLARE
  ord text[] := cf_bq_order(); nslots int := 48;
  kk_ text[] := array_fill(''::text, ARRAY[48]); tier int[] := array_fill(1, ARRAY[48]);
  cnt float8[] := array_fill(0::float8, ARRAY[48]); alive float8[]; carry float8[] := array_fill(0::float8, ARRAY[48]);
  ea float8[] := array_fill(1::float8, ARRAY[48]); ed float8[] := array_fill(0::float8, ARRAY[48]);
  dm float8[] := array_fill(1::float8, ARRAY[48]); eh float8[] := array_fill(1::float8, ARRAY[48]); pc float8[] := array_fill(1::float8, ARRAY[48]);
  kills float8[] := array_fill(0::float8, ARRAY[48]); soaked float8[] := array_fill(0::float8, ARRAY[48]);
  dealtby float8[]; pd float8[]; h record;
  tk text[] := cf_trap_keys(); nt int := array_length(cf_trap_keys(), 1); tr2 record;
  t0 float8[] := (SELECT array_agg(cf_trap_count(p_traps, u.k)::float8 ORDER BY u.o) FROM unnest(cf_trap_keys()) WITH ORDINALITY u(k, o));
  ta float8[]; tpend float8[]; tkills float8 := 0;
  tea float8[] := array_fill(1::float8, ARRAY[8]); ted float8[] := array_fill(1::float8, ARRAY[8]); teh float8[] := array_fill(1::float8, ARRAY[8]);
  i int; j int; j2 int; s int; me int; en int; rnd int; t int; ti int; k text; m float8; n float8; nhi float8;
  ts record; buf jsonb; sbuf jsonb; stk jsonb; mult jsonb; troops jsonb;
  wall float8 := GREATEST(coalesce(p_wall, 0), 0); wall0 float8; rwall float8;
  brk float8 := 1.25 * (1 + coalesce((p_att_buff->>'breach')::float8, 0) / 100);
  thp float8 := 1 + (coalesce((p_def_buff->>'trap_hp')::float8, 0) + coalesce((p_def_buff->>'wall_buff')::float8, 0)) / 100;
  thresh float8[] := '{0,0}'; tot0 float8[] := '{0,0}';
  rounds jsonb := '[]'::jsonb; ev jsonb; dealt float8; red float8; pierce float8; dx float8;
  eff float8; cad float8; base float8; dmg float8; d2 float8; np float8; share float8; kk float8; rowalive float8; anyfav boolean;
  fl boolean; flt int; front int; tgt int;
  rdmg float8[]; rk float8[]; fdmg float8[]; mdmg float8[]; mcleave float8[]; mpierce float8[]; sdmg float8[]; absorbed float8[];
  vol float8; vdmg float8; vk float8; tbroken float8; tot_fired float8 := 0; tot_broken float8 := 0;
  a_alive float8; d_alive float8; a0 float8 := 0; d0 float8 := 0; win boolean; front_gone boolean[] := '{f,f}'; fought int := 0;
  att_str float8 := 0; def_str float8 := 0; lost float8; sidek float8[]; sided float8[];
BEGIN
  -- build the stacks: slots 1..24 attacker, 25..48 defender, in queue order
  FOR s IN 0..1 LOOP
    troops := CASE WHEN s = 0 THEN p_att ELSE p_def END;
    mult := CASE WHEN s = 0 THEN p_att_mult ELSE p_def_mult END;
    stk := CASE WHEN s = 0 THEN p_att_stacks ELSE p_def_stacks END;
    buf := CASE WHEN s = 0 THEN p_att_buff ELSE p_def_buff END;
    FOR ti IN 1..6 LOOP
      k := ord[ti];
      FOR t IN 1..4 LOOP
        i := s * 24 + (ti - 1) * 4 + t;
        kk_[i] := k; tier[i] := t;
        IF stk IS NOT NULL THEN
          cnt[i] := cf_stack_get(stk, k, t);
        ELSE
          -- one tier per type, or a rally's blended tier (e.g. 2.4) split between T2 and T3
          m := LEAST(GREATEST(coalesce((mult ->> k)::float8, 1), 1), 4);
          n := cf_tq(troops, k); nhi := round(n * (m - floor(m)));
          cnt[i] := CASE WHEN t = floor(m)::int THEN n - nhi WHEN t = floor(m)::int + 1 THEN nhi ELSE 0 END;
        END IF;
        CONTINUE WHEN cnt[i] <= 0;
        ts := cf_troop_stat_at(k, t::numeric);
        pc[i] := 1 + t;   -- battle pace by tier (part 83)
        ea[i] := GREATEST(1, ts.a * (1 + (coalesce((buf->>'atk')::float8, 0) + coalesce((buf->>('atk_' || k))::float8, 0)) / 100));
        ed[i] := GREATEST(0, ts.d);
        dm[i] := GREATEST(0.1, 1 + (coalesce((buf->>'def')::float8, 0) + coalesce((buf->>('def_' || k))::float8, 0)) / 100);
        eh[i] := GREATEST(1, ts.h * (1 + (coalesce((buf->>'hp')::float8, 0) + coalesce((buf->>('hp_' || k))::float8, 0)) / 100));
        tot0[s + 1] := tot0[s + 1] + cnt[i];
        IF s = 0 THEN att_str := att_str + cnt[i] * ea[i] * eh[i] / 10; ELSE def_str := def_str + cnt[i] * ea[i] * eh[i] / 10; END IF;
      END LOOP;
    END LOOP;
    thresh[s + 1] := GREATEST(250, ceil(tot0[s + 1] * 0.01));
  END LOOP;
  a0 := tot0[1]; d0 := tot0[2];
  alive := cnt; ta := t0; wall0 := wall;
  FOR t IN 1..nt LOOP
    tr2 := cf_trap_stats(tk[t]);
    tea[t] := tr2.atk * (1 + coalesce(p_trap_buff, 0) / 100);
    ted[t] := tr2.atk * 0.6;
    teh[t] := GREATEST(1, tr2.hp * thp);
  END LOOP;

  FOR rnd IN 1..20 LOOP
    a_alive := cf_fsum(alive[1:24]); d_alive := cf_fsum(alive[25:48]);
    EXIT WHEN a_alive <= 0 OR (d_alive <= 0 AND wall <= 0 AND (cf_fsum(ta) <= 0 OR rnd > 5));
    fought := rnd;
    pd := array_fill(0::float8, ARRAY[48]); tpend := array_fill(0::float8, ARRAY[8]);
    dealtby := array_fill(0::float8, ARRAY[48]);
    rdmg := '{0,0}'; rk := '{0,0}'; fdmg := '{0,0}'; mdmg := '{0,0}'; mcleave := '{0,0}'; mpierce := '{0,0}'; sdmg := '{0,0}'; absorbed := '{0,0}';
    rwall := 0; vol := 0; vdmg := 0; vk := 0; tbroken := 0; ev := '[]'::jsonb;

    FOR s IN 0..1 LOOP
      me := s * 24; en := (1 - s) * 24;
      sbuf := CASE WHEN s = 0 THEN p_att_buff ELSE p_def_buff END;
      dealt := coalesce((sbuf->>'dealt')::float8, 0);
      red := coalesce(((CASE WHEN s = 0 THEN p_def_buff ELSE p_att_buff END)->>'red')::float8, 0)
             + CASE WHEN s = 0 AND wall > 0 THEN 8 ELSE 0 END;   -- defenders take 8% less while the wall stands
      front := cf_bq_front(alive, en + 1, en + 24);
      fl := rnd <= 3;

      FOR i IN me + 1..me + 24 LOOP
        CONTINUE WHEN alive[i] <= 0;
        k := kk_[i];
        cad := CASE WHEN k = 'siege' THEN CASE WHEN rnd % 2 = 1 THEN 2.0 ELSE 0.0 END ELSE 1.0 END;
        CONTINUE WHEN cad = 0;
        -- units^0.95 (anti-doomstack), scaled so a 10,000-troop stack hits exactly as hard as before (10000^0.05 = 1.585)
        eff := power(alive[i], 0.95) * 1.5849;
        pierce := coalesce((sbuf->>'pierce')::float8, 0) + coalesce((sbuf->>('pierce_' || k))::float8, 0);
        dx := dealt + coalesce((sbuf->>('dealt_' || k))::float8, 0)
              + CASE WHEN rnd % 4 = 0 THEN coalesce((sbuf->>('skill_' || k))::float8, 0) ELSE 0 END   -- hero active skill
              + CASE WHEN k = 'cavalry' AND fl THEN 10 + coalesce((sbuf->>'charge')::float8, 0) + coalesce((sbuf->>'flank')::float8, 0) ELSE 0 END;

        -- the wall: siege batters it, everyone chips it a little
        IF s = 0 AND wall > rwall THEN
          IF k = 'siege' THEN rwall := rwall + LEAST(wall - rwall, GREATEST(1, floor(cf_sim_dmg(eff, ea[i], 18, 3, dx, red) * brk)));
          ELSE rwall := rwall + LEAST(wall - rwall, floor(power(alive[i], 0.65) * 0.45)); END IF;
        END IF;

        -- siege in a castle fight: the traps first
        IF k = 'siege' AND s = 0 AND cf_fsum(ta) - cf_fsum(tpend) > 0 THEN
          FOR t IN 1..nt LOOP
            CONTINUE WHEN ta[t] - tpend[t] <= 0;
            share := ta[t] / GREATEST(cf_fsum(ta), 1);
            kk := LEAST(ta[t] - tpend[t], floor(cf_sim_dmg(eff * share, ea[i], ted[t], cf_bq_counter('siege', 'traps') * cad, dx, red) * brk / teh[t]));
            tpend[t] := tpend[t] + kk; tbroken := tbroken + kk; kills[i] := kills[i] + kk;
          END LOOP;
          CONTINUE;
        END IF;
        CONTINUE WHEN front = 0;

        -- volleys: (target, share, defence pierce)
        FOR j2 IN 1..3 LOOP
          share := 0; tgt := 0;
          IF k = 'siege' THEN
            IF j2 = 1 THEN tgt := cf_bq_back(alive, en + 1, en + 24); share := 1; END IF;
          ELSIF k = 'cavalry' AND fl THEN
            flt := cf_bq_flank_target(alive, en);
            IF j2 = 1 THEN tgt := front; share := CASE WHEN flt > 0 THEN 0.75 ELSE 1 END;
            ELSIF j2 = 2 AND flt > 0 THEN tgt := flt; share := 0.25; END IF;
          ELSIF k = 'mages' THEN
            flt := cf_bq_next(alive, front, en + 24);
            IF j2 = 1 THEN tgt := front; share := CASE WHEN flt > 0 THEN 0.80 ELSE 1 END;
            ELSIF j2 = 2 AND flt > 0 THEN tgt := flt; share := 0.20; END IF;
          ELSE
            IF j2 = 1 THEN tgt := front; share := 1; END IF;
          END IF;
          CONTINUE WHEN tgt = 0 OR share <= 0;
          -- damage = units^0.95 x ATK x counter x focus x cadence x mitigation, with buffs
          base := eff * share * ea[i] * cad * cf_bq_counter(k, kk_[tgt])
                  * CASE WHEN k = 'archers' AND kk_[tgt] IN ('cavalry', 'mages') THEN 1.15 ELSE 1.0 END
                  * 0.12 * GREATEST(0, 1 + (dx + CASE WHEN kk_[tgt] IN ('infantry', 'pikemen') THEN coalesce((sbuf->>'vs_infantry')::float8, 0) ELSE 0 END) / 100)
                  * GREATEST(0, 1 - red / 100)
                  / (1 + (dm[tgt] - 1) * GREATEST(0, 1 - pierce / 100))
                  * pc[i];
          dmg := base * 100 / (100 + ed[tgt] * CASE WHEN k = 'mages' THEN 0.60 ELSE 1.0 END * GREATEST(0, 1 - pierce / 100));
          IF k = 'mages' THEN
            np := base * 100 / (100 + ed[tgt] * GREATEST(0, 1 - pierce / 100));
            mpierce[s + 1] := mpierce[s + 1] + (dmg - np);
            mdmg[s + 1] := mdmg[s + 1] + dmg;
            IF j2 = 2 THEN mcleave[s + 1] := mcleave[s + 1] + dmg; END IF;
          END IF;
          IF k = 'cavalry' AND fl AND j2 = 2 THEN fdmg[s + 1] := fdmg[s + 1] + dmg; END IF;
          IF k = 'siege' THEN sdmg[s + 1] := sdmg[s + 1] + dmg; END IF;
          h := cf_bq_hit(pd, alive, eh, carry, cnt, thresh[2 - s], tgt, en + 24, dmg, ed, dm,
                          CASE WHEN k = 'mages' THEN 0.60 ELSE 1.0 END, pierce);
          pd := h.pd_out; absorbed[s + 1] := absorbed[s + 1] + h.absorbed;
          soaked[tgt] := soaked[tgt] + h.absorbed;
          rdmg[s + 1] := rdmg[s + 1] + dmg; dealtby[i] := dealtby[i] + dmg;
        END LOOP;
      END LOOP;

      -- the defenders' trap volley, rounds 1-5: favoured types first, else the front stack's type
      IF s = 1 AND rnd <= 5 AND cf_fsum(ta) > 0 AND cf_fsum(alive[1:24]) > 0 THEN
        red := coalesce((p_att_buff->>'red')::float8, 0);
        front := cf_bq_front(alive, 1, 24);
        FOR t IN 1..nt LOOP
          CONTINUE WHEN ta[t] <= 0;
          anyfav := false; rowalive := 0;
          FOR j IN 1..24 LOOP IF alive[j] > 0 AND cf_trap_favors(tk[t], kk_[j]) THEN anyfav := true; rowalive := rowalive + alive[j]; END IF; END LOOP;
          IF NOT anyfav THEN FOR j IN 1..24 LOOP IF alive[j] > 0 AND kk_[j] = kk_[front] THEN rowalive := rowalive + alive[j]; END IF; END LOOP; END IF;
          CONTINUE WHEN rowalive <= 0;
          vol := vol + ta[t];
          FOR j IN 1..24 LOOP
            CONTINUE WHEN alive[j] <= 0 OR (anyfav AND NOT cf_trap_favors(tk[t], kk_[j])) OR (NOT anyfav AND kk_[j] <> kk_[front]);
            dmg := ta[t] * tea[t] * CASE WHEN anyfav THEN 1.30 ELSE 1.0 END * 0.20 * alive[j] / rowalive * GREATEST(0, 1 - red / 100);
            vdmg := vdmg + dmg; rdmg[2] := rdmg[2] + dmg;
            pd[j] := pd[j] + LEAST(dmg, GREATEST(alive[j] * eh[j] - carry[j] - pd[j], 0));
          END LOOP;
        END LOOP;
      END IF;
    END LOOP;

    -- everything lands at once; leftover damage carries over
    sidek := '{0,0}'; sided := '{0,0}';
    FOR i IN 1..nslots LOOP
      CONTINUE WHEN alive[i] <= 0;
      d2 := pd[i] + carry[i];
      lost := LEAST(alive[i], floor(d2 / eh[i]));
      carry[i] := d2 - lost * eh[i];
      alive[i] := alive[i] - lost;
      IF alive[i] <= 0 THEN alive[i] := 0; carry[i] := 0; END IF;
      IF i > 24 THEN sidek[1] := sidek[1] + lost; ELSE sidek[2] := sidek[2] + lost; END IF;
    END LOOP;
    -- kills credited to each stack by its share of its side's damage (the trap volley's share goes to the traps)
    sided[1] := cf_fsum(dealtby[1:24]); sided[2] := cf_fsum(dealtby[25:48]);
    IF vdmg > 0 THEN
      vk := floor(sidek[2] * vdmg / GREATEST(sided[2] + vdmg, 1)); tkills := tkills + vk; sidek[2] := sidek[2] - vk;
    END IF;
    FOR i IN 1..nslots LOOP
      s := CASE WHEN i <= 24 THEN 1 ELSE 2 END;
      IF dealtby[i] > 0 AND sided[s] > 0 THEN kills[i] := kills[i] + sidek[s] * dealtby[i] / sided[s]; END IF;
    END LOOP;
    rk[1] := sidek[1]; rk[2] := sidek[2] + vk;
    FOR t IN 1..nt LOOP ta[t] := ta[t] - LEAST(ta[t], tpend[t]); END LOOP;
    wall := wall - LEAST(wall, rwall);
    tot_fired := tot_fired + vol; tot_broken := tot_broken + tbroken;

    -- the round's story
    FOR s IN 0..1 LOOP
      IF fdmg[s + 1] > 0 THEN ev := ev || jsonb_build_object('k', 'flank', 's', CASE WHEN s = 0 THEN 'att' ELSE 'def' END, 'dmg', round(fdmg[s + 1])); END IF;
      IF mdmg[s + 1] > 0 THEN ev := ev || jsonb_build_object('k', 'mage', 's', CASE WHEN s = 0 THEN 'att' ELSE 'def' END,
        'dmg', round(mdmg[s + 1]), 'cleave', round(mcleave[s + 1]), 'pierce', round(mpierce[s + 1])); END IF;
      IF sdmg[s + 1] > 0 THEN ev := ev || jsonb_build_object('k', 'siege', 's', CASE WHEN s = 0 THEN 'att' ELSE 'def' END, 'dmg', round(sdmg[s + 1])); END IF;
      -- meat shields: damage soaked by the side being hit
      IF absorbed[s + 1] > 0 THEN ev := ev || jsonb_build_object('k', 'shield', 's', CASE WHEN s = 0 THEN 'def' ELSE 'att' END, 'soaked', round(absorbed[s + 1])); END IF;
      IF NOT front_gone[s + 1] AND cf_fsum(cnt[s * 24 + 1:s * 24 + 8]) > 0 AND cf_fsum(alive[s * 24 + 1:s * 24 + 8]) <= 0 THEN
        front_gone[s + 1] := true;
        ev := ev || jsonb_build_object('k', 'front', 's', CASE WHEN s = 0 THEN 'att' ELSE 'def' END);
      END IF;
    END LOOP;
    IF rnd % 4 = 0 THEN
      IF jsonb_array_length(coalesce(p_att_buff->'skill_names', '[]'::jsonb)) > 0 THEN ev := ev || jsonb_build_object('k', 'hero', 's', 'att', 'names', p_att_buff->'skill_names'); END IF;
      IF jsonb_array_length(coalesce(p_def_buff->'skill_names', '[]'::jsonb)) > 0 THEN ev := ev || jsonb_build_object('k', 'hero', 's', 'def', 'names', p_def_buff->'skill_names'); END IF;
    END IF;
    IF vol > 0 THEN ev := ev || jsonb_build_object('k', 'traps', 's', 'def', 'n', vol, 'dmg', round(vdmg), 'kills', vk); END IF;
    IF rwall > 0 OR tbroken > 0 THEN ev := ev || jsonb_build_object('k', 'breach', 's', 'att', 'wall', rwall, 'wall_left', round(wall), 'traps', tbroken); END IF;
    rounds := rounds || jsonb_build_object('r', rnd, 'ad', round(rdmg[1]), 'dd', round(rdmg[2]), 'ak', rk[1], 'dk', rk[2],
      'fa', fl AND fdmg[1] > 0, 'fd', fl AND fdmg[2] > 0, 'wd', rwall, 'w', round(wall), 'tf', vol, 'tb', tbroken,
      'aa', cf_fsum(alive[1:24]), 'da', cf_fsum(alive[25:48]), 'ev', ev);
  END LOOP;

  a_alive := cf_fsum(alive[1:24]); d_alive := cf_fsum(alive[25:48]);
  win := a_alive > 0 AND d_alive <= 0;   -- still standing after round 20: the attacker withdraws

  RETURN jsonb_build_object('victory', win, 'winner', CASE WHEN win THEN 'ATTACKER' ELSE 'DEFENDER' END,
    'rounds_fought', fought, 'rounds', rounds, 'seed', p_seed,
    'att_left', (SELECT jsonb_object_agg(o.ok, (SELECT sum(alive[g])::bigint FROM generate_series((o.on_ - 1) * 4 + 1, o.on_ * 4) g))
                   FROM unnest(ord) WITH ORDINALITY o(ok, on_)),
    'def_left', (SELECT jsonb_object_agg(o.ok, (SELECT sum(alive[24 + g])::bigint FROM generate_series((o.on_ - 1) * 4 + 1, o.on_ * 4) g))
                   FROM unnest(ord) WITH ORDINALITY o(ok, on_)),
    'att_kills', (SELECT jsonb_object_agg(o.ok, (SELECT round(sum(kills[g]))::bigint FROM generate_series((o.on_ - 1) * 4 + 1, o.on_ * 4) g))
                   FROM unnest(ord) WITH ORDINALITY o(ok, on_)),
    'def_kills', (SELECT jsonb_object_agg(o.ok, (SELECT round(sum(kills[24 + g]))::bigint FROM generate_series((o.on_ - 1) * 4 + 1, o.on_ * 4) g))
                   FROM unnest(ord) WITH ORDINALITY o(ok, on_)),
    'att_stacks_left', (SELECT coalesce(jsonb_object_agg(sk, sv), '{}'::jsonb) FROM (
        SELECT kk_[g] AS sk, jsonb_object_agg(tier[g]::text, alive[g]::bigint) AS sv FROM generate_series(1, 24) g WHERE cnt[g] > 0 GROUP BY kk_[g]) x),
    'def_stacks_left', (SELECT coalesce(jsonb_object_agg(sk, sv), '{}'::jsonb) FROM (
        SELECT kk_[g] AS sk, jsonb_object_agg(tier[g]::text, alive[g]::bigint) AS sv FROM generate_series(25, 48) g WHERE cnt[g] > 0 GROUP BY kk_[g]) x),
    'stacks', (SELECT coalesce(jsonb_agg(jsonb_build_object('s', CASE WHEN g <= 24 THEN 'att' ELSE 'def' END, 'k', kk_[g], 't', tier[g],
                 'start', cnt[g]::bigint, 'dead', (cnt[g] - alive[g])::bigint, 'left', alive[g]::bigint,
                 'kills', round(kills[g])::bigint, 'soaked', round(soaked[g])::bigint) ORDER BY g), '[]'::jsonb)
                 FROM generate_series(1, 48) g WHERE cnt[g] > 0),
    'trap_kills', tkills::bigint, 'traps_fired', tot_fired::bigint, 'traps_broken', tot_broken::bigint,
    'trap_casualties', (cf_fsum(t0) - cf_fsum(ta))::bigint,
    'traps_left', (SELECT jsonb_object_agg(tk[g], ta[g]::bigint) FROM generate_series(1, nt) g),
    'wall_before', round(wall0), 'wall_after', round(wall),
    'att_str', round(att_str), 'def_str', round(def_str));
END $$;
