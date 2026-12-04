-- Part 131: daily task fixes (issues #184, #187).
--
-- #184  "Alliance Donation" never moved: alliance tech donations never reported to the
--       daily tasks. Every donation upserts the donor's tally in alliance_tech_donors
--       (total goes up), so a trigger there counts 1 per donation.
-- #187  "Collect Resources" could never be done: city resources bank themselves (part 36),
--       so nothing calls collect_resources any more. The task is dropped from the pool
--       (cf_act_keys / cf_act_task); the other 21 tasks still add up to well over 300 points.
--
-- Safe to run more than once.

CREATE OR REPLACE FUNCTION cf_act_on_donate() RETURNS trigger
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
BEGIN
  IF NEW.total > coalesce(CASE WHEN TG_OP = 'UPDATE' THEN OLD.total END, 0) THEN
    PERFORM cf_emit(NEW.player_id, 'DONATE', 1);
  END IF;
  RETURN NEW;
END $$;
REVOKE EXECUTE ON FUNCTION cf_act_on_donate() FROM PUBLIC, anon, authenticated;

DROP TRIGGER IF EXISTS trg_act_on_donate ON alliance_tech_donors;
CREATE TRIGGER trg_act_on_donate AFTER INSERT OR UPDATE OF total ON alliance_tech_donors
  FOR EACH ROW EXECUTE FUNCTION cf_act_on_donate();

CREATE OR REPLACE FUNCTION cf_act_keys() RETURNS text[] LANGUAGE sql IMMUTABLE AS $$
  SELECT ARRAY['LOGIN','BUILD','RESEARCH','TRAIN_INF','TRAIN_RNG','TRAIN_CAV','TRAIN_SIEGE','TRAPS','HEAL',
               'GATHER','MONSTER','RALLY_BOSS','WYRM','DONATE','HELP','ARENA','SUMMON','FORGE','SCOUT','SPEEDUP','GEMS']
$$;

CREATE OR REPLACE FUNCTION cf_act_task(p_key text, OUT target numeric, OUT pts integer)
LANGUAGE plpgsql IMMUTABLE AS $$
BEGIN
  CASE p_key
    WHEN 'LOGIN'       THEN target := 1;      pts := 20;
    WHEN 'BUILD'       THEN target := 1;      pts := 30;
    WHEN 'RESEARCH'    THEN target := 1;      pts := 30;
    WHEN 'TRAIN_INF'   THEN target := 100;    pts := 20;   -- infantry or pikemen
    WHEN 'TRAIN_RNG'   THEN target := 100;    pts := 20;   -- archers or mages
    WHEN 'TRAIN_CAV'   THEN target := 100;    pts := 20;
    WHEN 'TRAIN_SIEGE' THEN target := 50;     pts := 20;
    WHEN 'TRAPS'       THEN target := 100;    pts := 15;
    WHEN 'HEAL'        THEN target := 50;     pts := 30;
    WHEN 'GATHER'      THEN target := 100000; pts := 15;
    WHEN 'MONSTER'     THEN target := 5;      pts := 30;
    WHEN 'RALLY_BOSS'  THEN target := 1;      pts := 20;
    WHEN 'WYRM'        THEN target := 1;      pts := 10;
    WHEN 'DONATE'      THEN target := 10;     pts := 20;
    WHEN 'HELP'        THEN target := 10;     pts := 10;
    WHEN 'ARENA'       THEN target := 3;      pts := 20;
    WHEN 'SUMMON'      THEN target := 1;      pts := 25;
    WHEN 'FORGE'       THEN target := 1;      pts := 10;   -- or claim the Expedition idle chest
    WHEN 'SCOUT'       THEN target := 1;      pts := 10;
    WHEN 'SPEEDUP'     THEN target := 60;     pts := 15;   -- minutes of speed-ups
    WHEN 'GEMS'        THEN target := 100;    pts := 15;
    ELSE target := NULL; pts := 0;
  END CASE;
END $$;
