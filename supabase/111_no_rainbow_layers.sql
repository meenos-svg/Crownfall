-- ===== 111: no more "rainbow" micro-layers =====
-- Battle simulations showed a cheap exploit: a few 1-troop layers in front (1 T1 + 1 T2 + 1 T3) cut T4 losses by up to
-- a third, more than a real 20,000-troop meat shield. Three fixes:
--   1. A layer's size is judged when it falls (troops standing at the start of that round), not at the start of the
--      battle: a 1-troop remnant of a big stack no longer soaks a whole round of damage.
--   2. A too-small layer (under 1% of its army, at least 250) that is wiped passes 100% of the leftover damage on
--      (was 85%).
--   3. Too-small layers fight from the back of their row: the full-size stacks of that row stand in front of them, and
--      siege shells the last full-size stack. A small layer can't be the front line any more.
-- Real meat shields work exactly as before. Safe to run again.

-- Fight order of one side's surviving slots: row by row (4 slots a row, T1 -> T4), full-size stacks first, then small ones.
CREATE OR REPLACE FUNCTION cf_bq_seq(alive float8[], lo int, th float8) RETURNS int[]
LANGUAGE plpgsql IMMUTABLE AS $$
DECLARE r int[] := '{}'; b int; i int;
BEGIN
  FOR b IN 0..5 LOOP
    FOR i IN lo + b * 4..lo + b * 4 + 3 LOOP IF alive[i] > 0 AND alive[i] >= th THEN r := r || i; END IF; END LOOP;
    FOR i IN lo + b * 4..lo + b * 4 + 3 LOOP IF alive[i] > 0 AND alive[i] < th THEN r := r || i; END IF; END LOOP;
  END LOOP;
  RETURN r;
END $$;

-- Front, back and next with small layers at the back of their row (th = that side's layer threshold).
CREATE OR REPLACE FUNCTION cf_bq_front(alive float8[], lo int, hi int, th float8) RETURNS int
LANGUAGE sql IMMUTABLE AS $$ SELECT coalesce((cf_bq_seq(alive, lo, th))[1], 0) $$;

CREATE OR REPLACE FUNCTION cf_bq_back(alive float8[], lo int, hi int, th float8) RETURNS int
LANGUAGE plpgsql IMMUTABLE AS $$
DECLARE s int[] := cf_bq_seq(alive, lo, th); i int;
BEGIN
  FOR i IN REVERSE coalesce(array_length(s, 1), 0)..1 LOOP
    IF alive[s[i]] >= th THEN RETURN s[i]; END IF;   -- the last full-size stack
  END LOOP;
  RETURN coalesce(s[array_length(s, 1)], 0);
END $$;

CREATE OR REPLACE FUNCTION cf_bq_next(alive float8[], idx int, hi int, th float8) RETURNS int
LANGUAGE plpgsql IMMUTABLE AS $$
DECLARE s int[] := cf_bq_seq(alive, ((idx - 1) / 24) * 24 + 1, th); p int;
BEGIN
  p := array_position(s, idx);
  IF p IS NULL THEN RETURN coalesce(s[1], 0); END IF;   -- idx already gone: the current front
  RETURN coalesce(s[p + 1], 0);
END $$;

-- One volley landing on slot idx (part 108, with fixes 1 and 2).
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
    IF alive[idx] >= thresh THEN absorbed := absorbed + excess; RETURN; END IF;   -- part 111: its size as it falls
    nxt := cf_bq_next(alive, idx, hi, thresh);
    EXIT WHEN nxt = 0;
    dmg := excess * cf_bq_mit(ed, dm, nxt, defm, pierce) / cf_bq_mit(ed, dm, idx, defm, pierce);   -- part 111: all of it
    spilled := spilled + dmg;
    idx := nxt;
  END LOOP;
END $$;

-- The engine picks targets with the small layers at the back.
DO $patch$
DECLARE d text; n text; o oid; i int;
  reps text[][] := ARRAY[
    ['front := cf_bq_front(alive, en + 1, en + 24);', 'front := cf_bq_front(alive, en + 1, en + 24, thresh[2 - s]);'],
    ['tgt := cf_bq_back(alive, en + 1, en + 24);', 'tgt := cf_bq_back(alive, en + 1, en + 24, thresh[2 - s]);'],
    ['flt := cf_bq_next(alive, front, en + 24);', 'flt := cf_bq_next(alive, front, en + 24, thresh[2 - s]);'],
    ['front := cf_bq_front(alive, 1, 24);', 'front := cf_bq_front(alive, 1, 24, thresh[1]);   -- part 111']
  ];
BEGIN
  SELECT p.oid INTO STRICT o FROM pg_proc p WHERE p.proname = 'cf_battle_sim' AND p.pronamespace = 'public'::regnamespace;
  d := pg_get_functiondef(o);
  IF position('thresh[1]);   -- part 111' IN d) > 0 THEN RETURN; END IF;
  FOR i IN 1..array_length(reps, 1) LOOP
    n := replace(d, reps[i][1], reps[i][2]);
    IF n = d THEN RAISE EXCEPTION 'part 111: no match for: %', reps[i][1]; END IF;
    d := n;
  END LOOP;
  EXECUTE d;
END $patch$;
