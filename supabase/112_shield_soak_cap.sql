-- ===== 112: a falling meat shield soaks up to a few times its own HP =====
-- Until now a full-size layer that fell soaked ALL the leftover damage of every hit that round, so a 20k T1 layer
-- protected exactly as well as a 20k T3 layer (both die in round 1 of a big fight). Now a falling layer soaks at most
-- cf_bq_soak() times the HP it had at the start of the round; anything beyond goes on to the next stack (re-measured
-- against that stack's defence, like a trampled micro-layer). Higher tiers have far more HP, so they shield more.
-- Safe to run again.

-- How many times its own HP a falling layer can soak.
CREATE OR REPLACE FUNCTION cf_bq_soak() RETURNS float8
LANGUAGE sql IMMUTABLE AS $$ SELECT 3.0::float8 $$;

-- One volley landing on slot idx (parts 108 and 111, plus the soak cap).
CREATE OR REPLACE FUNCTION cf_bq_hit(pd float8[], alive float8[], hp float8[], carry float8[], start float8[], thresh float8,
                                     idx int, hi int, dmg float8, ed float8[], dm float8[], defm float8, pierce float8,
                                     OUT pd_out float8[], OUT absorbed float8, OUT spilled float8)
LANGUAGE plpgsql IMMUTABLE AS $$
DECLARE cap float8; room float8; excess float8; nxt int; pool float8; is_full boolean;
BEGIN
  pd_out := pd; absorbed := 0; spilled := 0;
  WHILE idx > 0 AND dmg > 0 LOOP
    pool := alive[idx] * hp[idx];
    cap := GREATEST(pool - carry[idx] - pd_out[idx], 0);              -- what still kills troops this round
    IF dmg <= cap THEN pd_out[idx] := pd_out[idx] + dmg; RETURN; END IF;
    is_full := alive[idx] >= thresh;
    IF is_full THEN
      -- a full-size layer: soaks up to cf_bq_soak() x its own HP beyond what kills it (part 112)
      room := GREATEST(pool * (1 + cf_bq_soak()) - carry[idx] - pd_out[idx], 0);
      IF dmg <= room THEN
        pd_out[idx] := pd_out[idx] + dmg; absorbed := absorbed + (dmg - cap); RETURN;
      END IF;
      pd_out[idx] := pd_out[idx] + room; absorbed := absorbed + (room - cap);
      excess := dmg - room;
    ELSE
      pd_out[idx] := pd_out[idx] + cap;
      excess := dmg - cap;
    END IF;
    nxt := cf_bq_next(alive, idx, hi, thresh);
    EXIT WHEN nxt = 0;
    dmg := excess * cf_bq_mit(ed, dm, nxt, defm, pierce) / cf_bq_mit(ed, dm, idx, defm, pierce);
    IF NOT is_full THEN spilled := spilled + dmg; END IF;   -- "spill" stays the micro-layer bleed
    idx := nxt;
  END LOOP;
END $$;
