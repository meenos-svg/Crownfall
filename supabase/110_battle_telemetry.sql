-- ===== 110: battle telemetry for the 4-tab battle report =====
-- The row-queue engine (part 108) now also records what the report's Tactical, Formation and Round Replay tabs show.
-- Nothing plays differently. Safe to run again.
--
--   every round   "al"  each stack's troops still standing (same order as "stacks"); "tl" traps still on the wall
--   every stack   "dealt" / "taken"  damage it dealt / damage that landed on it
--   the battle    "thresh"          each side's micro-layer line [attacker, defender]: a wiped stack that started below it
--                                   was trampled (85% of the overkill went on to the stack behind)
--                 "spill"           overkill each side suffered through trampled micro-layers [attacker, defender]
--                 "flank_kills"     kills by cavalry flank charges, rounds 1-3 [attacker, defender]
--                 "backline_kills"  kills by siege shelling the back rows [attacker, defender]
--                 "trap_buff", "traps_start"  trap attack bonus %, traps on the wall at the start
-- (Kills are credited to stacks by their share of their side's damage each round, as in part 108.)

DO $patch$
DECLARE d text; n text; o oid; r text[];
  reps text[][] := ARRAY[
    ['att_str float8 := 0; def_str float8 := 0; lost float8; sidek float8[]; sided float8[];',
     'att_str float8 := 0; def_str float8 := 0; lost float8; sidek float8[]; sided float8[];
  -- part 110 telemetry
  dtot float8[] := array_fill(0::float8, ARRAY[48]); dtaken float8[] := array_fill(0::float8, ARRAY[48]);
  fdl float8[]; bdl float8[]; spill float8[] := ''{0,0}''; fkills float8[] := ''{0,0}''; bkills float8[] := ''{0,0}'';'],
    ['dealtby := array_fill(0::float8, ARRAY[48]);',
     'dealtby := array_fill(0::float8, ARRAY[48]); fdl := array_fill(0::float8, ARRAY[48]); bdl := array_fill(0::float8, ARRAY[48]);'],
    ['pd := h.pd_out; absorbed[s + 1] := absorbed[s + 1] + h.absorbed;',
     'pd := h.pd_out; absorbed[s + 1] := absorbed[s + 1] + h.absorbed;
          spill[2 - s] := spill[2 - s] + h.spilled; dtaken[tgt] := dtaken[tgt] + dmg;'],
    ['IF k = ''cavalry'' AND fl AND j2 = 2 THEN fdmg[s + 1] := fdmg[s + 1] + dmg; END IF;',
     'IF k = ''cavalry'' AND fl AND j2 = 2 THEN fdmg[s + 1] := fdmg[s + 1] + dmg; fdl[i] := fdl[i] + dmg; END IF;'],
    ['IF k = ''siege'' THEN sdmg[s + 1] := sdmg[s + 1] + dmg; END IF;',
     'IF k = ''siege'' THEN sdmg[s + 1] := sdmg[s + 1] + dmg; bdl[i] := bdl[i] + dmg; END IF;'],
    ['rdmg[s + 1] := rdmg[s + 1] + dmg; dealtby[i] := dealtby[i] + dmg;',
     'rdmg[s + 1] := rdmg[s + 1] + dmg; dealtby[i] := dealtby[i] + dmg; dtot[i] := dtot[i] + dmg;'],
    ['vdmg := vdmg + dmg; rdmg[2] := rdmg[2] + dmg;',
     'vdmg := vdmg + dmg; rdmg[2] := rdmg[2] + dmg; dtaken[j] := dtaken[j] + dmg;'],
    ['IF dealtby[i] > 0 AND sided[s] > 0 THEN kills[i] := kills[i] + sidek[s] * dealtby[i] / sided[s]; END IF;',
     'IF dealtby[i] > 0 AND sided[s] > 0 THEN kills[i] := kills[i] + sidek[s] * dealtby[i] / sided[s]; END IF;
      IF fdl[i] > 0 AND sided[s] > 0 THEN fkills[s] := fkills[s] + sidek[s] * fdl[i] / sided[s]; END IF;
      IF bdl[i] > 0 AND sided[s] > 0 THEN bkills[s] := bkills[s] + sidek[s] * bdl[i] / sided[s]; END IF;'],
    ['''aa'', cf_fsum(alive[1:24]), ''da'', cf_fsum(alive[25:48]), ''ev'', ev);',
     '''aa'', cf_fsum(alive[1:24]), ''da'', cf_fsum(alive[25:48]), ''ev'', ev,
      ''al'', (SELECT coalesce(jsonb_agg(alive[g]::bigint ORDER BY g), ''[]''::jsonb) FROM generate_series(1, 48) g WHERE cnt[g] > 0),
      ''tl'', cf_fsum(ta)::bigint);'],
    ['''kills'', round(kills[g])::bigint, ''soaked'', round(soaked[g])::bigint)',
     '''kills'', round(kills[g])::bigint, ''soaked'', round(soaked[g])::bigint,
                 ''dealt'', round(dtot[g])::bigint, ''taken'', round(dtaken[g])::bigint)'],
    ['''att_str'', round(att_str), ''def_str'', round(def_str));',
     '''att_str'', round(att_str), ''def_str'', round(def_str),
    ''thresh'', jsonb_build_array(thresh[1], thresh[2]), ''trap_buff'', coalesce(p_trap_buff, 0), ''traps_start'', cf_fsum(t0)::bigint,
    ''spill'', jsonb_build_array(round(spill[1]), round(spill[2])),
    ''flank_kills'', jsonb_build_array(round(fkills[1]), round(fkills[2])),
    ''backline_kills'', jsonb_build_array(round(bkills[1]), round(bkills[2])));']
  ];
  i int;
BEGIN
  SELECT p.oid INTO STRICT o FROM pg_proc p WHERE p.proname = 'cf_battle_sim' AND p.pronamespace = 'public'::regnamespace;
  d := pg_get_functiondef(o);
  IF position('part 110 telemetry' IN d) > 0 THEN RETURN; END IF;
  FOR i IN 1..array_length(reps, 1) LOOP
    n := replace(d, reps[i][1], reps[i][2]);
    IF n = d THEN RAISE EXCEPTION 'part 110: no match for: %', left(reps[i][1], 80); END IF;
    d := n;
  END LOOP;
  EXECUTE d;
END $patch$;
