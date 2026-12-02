-- ===== 107: troops are stored per tier =====
-- First of three parts towards tier-separated armies and meat shields (108: the row-queue battle engine,
-- 109: training, upgrading and sending by tier).
--
-- players.troop_stacks holds every troop type's count per tier: {"infantry": {"1": 300, "4": 1200}, ...}.
-- The old per-type columns (infantry, cavalry, archers, siege, pikemen, mages) stay as the totals, and a trigger keeps
-- the two in step, so everything that trains, heals, sends or loses troops keeps working unchanged:
--   * code that changes troop_stacks: the columns are recomputed from the stacks;
--   * code that changes only a column: troops added join your current tier for that type, troops removed come off the
--     highest tier first (marches take your best troops, as before);
--   * an Academy promotion still moves the whole type to the new tier (part 109 turns it into an unlock).
-- Nothing plays differently yet: today everyone's troops of a type are all one tier, and they stay that way.

ALTER TABLE players ADD COLUMN IF NOT EXISTS troop_stacks jsonb NOT NULL DEFAULT '{}'::jsonb;

-- The troop columns that have stacks.
CREATE OR REPLACE FUNCTION cf_stack_keys() RETURNS text[]
LANGUAGE sql IMMUTABLE AS $$ SELECT ARRAY['infantry', 'cavalry', 'archers', 'siege', 'pikemen', 'mages'] $$;

-- How many of type k at tier t.
CREATE OR REPLACE FUNCTION cf_stack_get(s jsonb, k text, t int) RETURNS bigint
LANGUAGE sql IMMUTABLE AS $$ SELECT coalesce((s -> k ->> t::text)::bigint, 0) $$;

-- All tiers of type k.
CREATE OR REPLACE FUNCTION cf_stack_total(s jsonb, k text) RETURNS bigint
LANGUAGE sql IMMUTABLE AS $$
  SELECT coalesce(sum(v::bigint), 0)::bigint FROM jsonb_each_text(coalesce(s -> k, '{}'::jsonb)) AS e(t, v)
$$;

-- Set type k tier t to n (a tier at 0 is dropped).
CREATE OR REPLACE FUNCTION cf_stack_set(s jsonb, k text, t int, n bigint) RETURNS jsonb
LANGUAGE plpgsql IMMUTABLE AS $$
DECLARE inner_ jsonb;
BEGIN
  s := coalesce(s, '{}'::jsonb);
  inner_ := coalesce(s -> k, '{}'::jsonb);
  IF coalesce(n, 0) <= 0 THEN inner_ := inner_ - t::text;
  ELSE inner_ := jsonb_set(inner_, ARRAY[t::text], to_jsonb(n), true); END IF;
  IF inner_ = '{}'::jsonb THEN RETURN s - k; END IF;
  RETURN jsonb_set(s, ARRAY[k], inner_, true);
END $$;

-- Add n of type k at tier t (n may be negative; never below 0).
CREATE OR REPLACE FUNCTION cf_stack_add(s jsonb, k text, t int, n bigint) RETURNS jsonb
LANGUAGE sql IMMUTABLE AS $$ SELECT cf_stack_set(s, k, LEAST(GREATEST(t, 1), 4), GREATEST(cf_stack_get(s, k, LEAST(GREATEST(t, 1), 4)) + n, 0)) $$;

-- Remove up to n of type k, highest tier first (p_highest_first) or lowest first.
CREATE OR REPLACE FUNCTION cf_stack_take(s jsonb, k text, n bigint, p_highest_first boolean DEFAULT true) RETURNS jsonb
LANGUAGE plpgsql IMMUTABLE AS $$
DECLARE t int; have bigint; take bigint;
BEGIN
  s := coalesce(s, '{}'::jsonb);
  FOR t IN SELECT g FROM generate_series(1, 4) g ORDER BY CASE WHEN p_highest_first THEN -g ELSE g END LOOP
    EXIT WHEN n <= 0;
    have := cf_stack_get(s, k, t);
    CONTINUE WHEN have <= 0;
    take := LEAST(have, n);
    s := cf_stack_set(s, k, t, have - take);
    n := n - take;
  END LOOP;
  RETURN s;
END $$;

-- Move every troop of type k to tier t (the Academy's whole-type promotion, until part 109).
CREATE OR REPLACE FUNCTION cf_stack_move_all(s jsonb, k text, t int) RETURNS jsonb
LANGUAGE sql IMMUTABLE AS $$ SELECT cf_stack_add(s - k, k, t, cf_stack_total(s, k)) $$;

-- Keeps troop_stacks and the per-type columns in step (see the header).
CREATE OR REPLACE FUNCTION cf_tg_troop_stacks() RETURNS trigger
LANGUAGE plpgsql AS $$
DECLARE k text; cnt bigint; tot bigint; j jsonb; fix jsonb := '{}'::jsonb; stacks_changed boolean; old_t int; new_t int;
BEGIN
  NEW.troop_stacks := coalesce(NEW.troop_stacks, '{}'::jsonb);
  stacks_changed := TG_OP = 'UPDATE' AND NEW.troop_stacks IS DISTINCT FROM OLD.troop_stacks;
  -- a promotion moves the whole type up (until part 109)
  IF TG_OP = 'UPDATE' AND NOT stacks_changed AND NEW.troop_tiers IS DISTINCT FROM OLD.troop_tiers THEN
    FOREACH k IN ARRAY cf_stack_keys() LOOP
      old_t := cf_troop_tier(OLD.troop_tiers, k); new_t := cf_troop_tier(NEW.troop_tiers, k);
      IF old_t <> new_t THEN NEW.troop_stacks := cf_stack_move_all(NEW.troop_stacks, k, new_t); END IF;
    END LOOP;
  END IF;
  j := to_jsonb(NEW);
  FOREACH k IN ARRAY cf_stack_keys() LOOP
    cnt := GREATEST(coalesce((j ->> k)::bigint, 0), 0);
    tot := cf_stack_total(NEW.troop_stacks, k);
    IF stacks_changed THEN
      IF cnt <> tot THEN fix := fix || jsonb_build_object(k, tot); END IF;
    ELSIF cnt > tot THEN
      NEW.troop_stacks := cf_stack_add(NEW.troop_stacks, k, cf_troop_tier(NEW.troop_tiers, k), cnt - tot);
    ELSIF cnt < tot THEN
      NEW.troop_stacks := cf_stack_take(NEW.troop_stacks, k, tot - cnt, true);
    END IF;
  END LOOP;
  IF fix <> '{}'::jsonb THEN NEW := jsonb_populate_record(NEW, fix); END IF;
  RETURN NEW;
END $$;

DROP TRIGGER IF EXISTS tg_troop_stacks ON players;
CREATE TRIGGER tg_troop_stacks BEFORE INSERT OR UPDATE ON players
  FOR EACH ROW EXECUTE FUNCTION cf_tg_troop_stacks();

-- Everyone's troops today are their type's current tier.
UPDATE players p SET troop_stacks = (
  SELECT coalesce(jsonb_object_agg(k, jsonb_build_object(cf_troop_tier(p.troop_tiers, k)::text, n)) FILTER (WHERE n > 0), '{}'::jsonb)
    FROM (SELECT k, GREATEST(coalesce((to_jsonb(p) ->> k)::bigint, 0), 0) AS n FROM unnest(cf_stack_keys()) k) x
);
