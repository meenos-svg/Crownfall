-- ===== 109: training, upgrading and sending troops by tier =====
-- Third of three parts towards tier-separated armies and meat shields (107: troops stored per tier,
-- 108: the row-queue battle engine).
--
--   * Academy promotion is now an UNLOCK: it lets you train that tier, and your troops already trained stay where they
--     are. upgrade_troops() pays the cost difference to lift some of them to a higher unlocked tier.
--   * start_troop_training takes an optional tier (any tier you've unlocked; lower tiers are cheaper and faster).
--   * A march's troop list carries its tiers in a "_t" field: {"infantry": 900, "_t": {"infantry": {"1": 200, "4": 700}}}.
--     Senders may add "_t" to p_troops to pick tiers (dispatch_march, launch_rally, join_rally, send_expedition);
--     without it the highest tiers go first, as before.
--   * Battles fight each tier as its own row (part 108), survivors come home at their own tier, the defender loses the
--     tiers that actually fell, and wounded keep their tier through the hospital.
--   * Every older function keeps working: lists without "_t" fall back to your current tier.

ALTER TABLE players ADD COLUMN IF NOT EXISTS wounded_stacks jsonb NOT NULL DEFAULT '{}'::jsonb;
ALTER TABLE players ADD COLUMN IF NOT EXISTS heal_stacks jsonb NOT NULL DEFAULT '{}'::jsonb;
ALTER TABLE players ADD COLUMN IF NOT EXISTS train_tier int;

-- ---------- stack helpers ----------

-- A whole-number tier from a tiers or tier-multiplier object (a rally's blended 2.4 counts as 2).
CREATE OR REPLACE FUNCTION cf_tier_floor(tiers jsonb, k text) RETURNS int
LANGUAGE sql IMMUTABLE AS $$
  SELECT LEAST(GREATEST(floor(coalesce(
    CASE WHEN jsonb_typeof(tiers) = 'object' THEN coalesce(tiers ->> k, tiers ->> CASE WHEN k = 'pikemen' THEN 'infantry' END) END,
    '1')::numeric)::int, 1), 4)
$$;

-- Add every tier of b into a.
CREATE OR REPLACE FUNCTION cf_stack_merge(a jsonb, b jsonb) RETURNS jsonb
LANGUAGE plpgsql IMMUTABLE AS $$
DECLARE k text; t int;
BEGIN
  a := coalesce(a, '{}'::jsonb);
  IF jsonb_typeof(b) IS DISTINCT FROM 'object' THEN RETURN a; END IF;
  FOREACH k IN ARRAY cf_stack_keys() LOOP
    FOR t IN 1..4 LOOP
      IF cf_stack_get(b, k, t) > 0 THEN a := cf_stack_add(a, k, t, cf_stack_get(b, k, t)); END IF;
    END LOOP;
  END LOOP;
  RETURN a;
END $$;

-- a minus b, tier by tier, never below 0.
CREATE OR REPLACE FUNCTION cf_stack_minus(a jsonb, b jsonb) RETURNS jsonb
LANGUAGE plpgsql IMMUTABLE AS $$
DECLARE k text; t int; r jsonb := '{}'::jsonb;
BEGIN
  FOREACH k IN ARRAY cf_stack_keys() LOOP
    FOR t IN 1..4 LOOP
      r := cf_stack_set(r, k, t, GREATEST(cf_stack_get(a, k, t) - cf_stack_get(b, k, t), 0));
    END LOOP;
  END LOOP;
  RETURN r;
END $$;

-- Every tier times keep, rounded down.
CREATE OR REPLACE FUNCTION cf_stack_scale(s jsonb, keep numeric) RETURNS jsonb
LANGUAGE plpgsql IMMUTABLE AS $$
DECLARE k text; t int; r jsonb := '{}'::jsonb;
BEGIN
  FOREACH k IN ARRAY cf_stack_keys() LOOP
    FOR t IN 1..4 LOOP
      r := cf_stack_set(r, k, t, floor(cf_stack_get(s, k, t) * GREATEST(keep, 0))::bigint);
    END LOOP;
  END LOOP;
  RETURN r;
END $$;

-- Make stacks add up to a troop list's totals: extra troops come off the highest tier, missing ones (rounding) join the
-- lowest tier already there, or the type's current tier when there is none.
CREATE OR REPLACE FUNCTION cf_stacks_fit(s jsonb, totals jsonb, tiers jsonb) RETURNS jsonb
LANGUAGE plpgsql IMMUTABLE AS $$
DECLARE k text; n bigint; have bigint; t int; low int; r jsonb := '{}'::jsonb;
BEGIN
  IF jsonb_typeof(s) IS DISTINCT FROM 'object' THEN s := '{}'::jsonb; END IF;
  FOREACH k IN ARRAY cf_stack_keys() LOOP
    n := GREATEST(cf_tq(totals, k), 0);
    CONTINUE WHEN n = 0;
    low := 0;
    FOR t IN REVERSE 4..1 LOOP
      IF cf_stack_get(s, k, t) > 0 THEN r := cf_stack_set(r, k, t, cf_stack_get(s, k, t)); low := t; END IF;
    END LOOP;
    have := cf_stack_total(r, k);
    IF have > n THEN r := cf_stack_take(r, k, have - n, true);
    ELSIF have < n THEN r := cf_stack_add(r, k, CASE WHEN low > 0 THEN low ELSE cf_tier_floor(tiers, k) END, n - have);
    END IF;
  END LOOP;
  RETURN r;
END $$;

-- The tiers of a troop list ("_t", made to fit its totals).
CREATE OR REPLACE FUNCTION cf_t_of(t jsonb, tiers jsonb) RETURNS jsonb
LANGUAGE sql IMMUTABLE AS $$
  SELECT cf_stacks_fit(CASE WHEN jsonb_typeof(t) = 'object' THEN t -> '_t' END, t, tiers)
$$;

-- A troop list with these tiers attached.
CREATE OR REPLACE FUNCTION cf_with_t(t jsonb, s jsonb) RETURNS jsonb
LANGUAGE sql IMMUTABLE AS $$ SELECT (coalesce(t, '{}'::jsonb) - '_t') || jsonb_build_object('_t', coalesce(s, '{}'::jsonb)) $$;

-- Does a troop list carry tiers?
CREATE OR REPLACE FUNCTION cf_has_t(t jsonb) RETURNS boolean
LANGUAGE sql IMMUTABLE AS $$ SELECT jsonb_typeof(t) = 'object' AND t ? '_t' $$;

-- A player's troops at home, with their tiers.
CREATE OR REPLACE FUNCTION cf_home_army(p players) RETURNS jsonb
LANGUAGE sql STABLE AS $$ SELECT cf_with_t(cf_player_troops(p), cf_stacks_fit(p.troop_stacks, cf_player_troops(p), p.troop_tiers)) $$;

-- Totals plus tiers now travel together.
CREATE OR REPLACE FUNCTION cf_add_troops(a jsonb, b jsonb) RETURNS jsonb
LANGUAGE sql IMMUTABLE AS $$
  SELECT CASE WHEN cf_has_t(a) OR cf_has_t(b)
              THEN x.base || jsonb_build_object('_t', cf_stack_merge(CASE WHEN cf_has_t(a) THEN a -> '_t' END, CASE WHEN cf_has_t(b) THEN b -> '_t' END))
              ELSE x.base END
    FROM (SELECT jsonb_object_agg(k, cf_tq(a, k) + cf_tq(b, k)) AS base FROM unnest(cf_troop_keys()) k) x
$$;

CREATE OR REPLACE FUNCTION cf_scale_troops(t jsonb, keep numeric) RETURNS jsonb
LANGUAGE sql IMMUTABLE AS $$
  SELECT CASE WHEN cf_has_t(t) AND keep >= 0 THEN x.base || jsonb_build_object('_t', cf_stack_scale(t -> '_t', keep)) ELSE x.base END
    FROM (SELECT jsonb_object_agg(k, floor(cf_tq(t, k) * keep)::bigint) AS base FROM unnest(cf_troop_keys()) k) x
$$;

-- Survivors (+ a share of the fallen who limp home), tier by tier when the battle reported tiers.
CREATE OR REPLACE FUNCTION cf_sim_back(before jsonb, alive jsonb, p_slight numeric) RETURNS jsonb
LANGUAGE sql IMMUTABLE AS $$
  SELECT CASE WHEN cf_has_t(alive)
              THEN x.base || jsonb_build_object('_t', cf_stack_merge(alive -> '_t',
                     cf_stack_scale(cf_stack_minus(CASE WHEN cf_has_t(before) THEN before -> '_t' END, alive -> '_t'), coalesce(p_slight, 0))))
              ELSE x.base END
    FROM (SELECT jsonb_object_agg(k, cf_tq(alive, k) + round(GREATEST(cf_tq(before, k) - cf_tq(alive, k), 0) * p_slight)::bigint) AS base
            FROM unnest(cf_troop_keys()) k) x
$$;

-- The part of `part` still standing when a group `before` came out of battle as `after`: each tier keeps the share of
-- that tier which survived (a rally joiner, a garrison member, an embassy guest or the castle's owner).
CREATE OR REPLACE FUNCTION cf_share_left(part jsonb, before jsonb, after jsonb) RETURNS jsonb
LANGUAGE plpgsql IMMUTABLE AS $$
DECLARE k text; t int; r jsonb := '{}'::jsonb; ps jsonb; bs jsonb; as_ jsonb; tot jsonb;
BEGIN
  IF NOT (cf_has_t(part) AND cf_has_t(before) AND cf_has_t(after)) THEN
    SELECT jsonb_object_agg(kk, floor(cf_tq(part, kk) * cf_tq(after, kk)::numeric / GREATEST(cf_tq(before, kk), 1))::bigint)
      INTO tot FROM unnest(cf_troop_keys()) kk;
    RETURN tot;
  END IF;
  ps := cf_t_of(part, '{}'::jsonb); bs := cf_t_of(before, '{}'::jsonb); as_ := cf_t_of(after, '{}'::jsonb);
  FOREACH k IN ARRAY cf_stack_keys() LOOP
    FOR t IN 1..4 LOOP
      CONTINUE WHEN cf_stack_get(ps, k, t) = 0;
      r := cf_stack_set(r, k, t, LEAST(cf_stack_get(ps, k, t),
             floor(cf_stack_get(ps, k, t) * cf_stack_get(as_, k, t)::numeric / GREATEST(cf_stack_get(bs, k, t), 1)))::bigint);
    END LOOP;
  END LOOP;
  SELECT jsonb_object_agg(kk, CASE WHEN kk = ANY (cf_stack_keys()) THEN cf_stack_total(r, kk) ELSE 0 END) INTO tot FROM unnest(cf_troop_keys()) kk;
  RETURN cf_with_t(tot, r);
END $$;

-- Pick `want` (per-type totals) from stacks `have`: the tiers in `plan` first, then the highest tiers.
-- Returns the stacks taken. A plan asking for more of a tier than you have is an error.
CREATE OR REPLACE FUNCTION cf_stack_pick(have jsonb, want jsonb, plan jsonb) RETURNS jsonb
LANGUAGE plpgsql IMMUTABLE AS $$
DECLARE k text; t int; n bigint; q bigint; r jsonb := '{}'::jsonb;
BEGIN
  IF jsonb_typeof(plan) IS DISTINCT FROM 'object' THEN plan := '{}'::jsonb; END IF;
  FOREACH k IN ARRAY cf_stack_keys() LOOP
    n := GREATEST(cf_tq(want, k), 0);
    CONTINUE WHEN n = 0;
    FOR t IN REVERSE 4..1 LOOP
      q := LEAST(cf_stack_get(plan, k, t), n);
      CONTINUE WHEN q <= 0;
      IF q > cf_stack_get(have, k, t) THEN
        RAISE EXCEPTION 'You only have % T% % at hand.', cf_stack_get(have, k, t), t, initcap(k);
      END IF;
      r := cf_stack_add(r, k, t, q); have := cf_stack_add(have, k, t, -q); n := n - q;
    END LOOP;
    FOR t IN REVERSE 4..1 LOOP
      EXIT WHEN n <= 0;
      q := LEAST(cf_stack_get(have, k, t), n);
      CONTINUE WHEN q <= 0;
      r := cf_stack_add(r, k, t, q); have := cf_stack_add(have, k, t, -q); n := n - q;
    END LOOP;
  END LOOP;
  RETURN r;
END $$;

-- Wounded admitted (`adm`, per type) are split over the tiers that fell, in proportion.
CREATE OR REPLACE FUNCTION cf_wound_split(adm jsonb, p_before jsonb, p_after jsonb, tiers jsonb) RETURNS jsonb
LANGUAGE plpgsql IMMUTABLE AS $$
DECLARE k text; t int; n bigint; lost jsonb; lt bigint; q bigint; left_ bigint; r jsonb := '{}'::jsonb;
BEGIN
  lost := cf_stack_minus(cf_t_of(p_before, tiers), cf_t_of(p_after, tiers));
  FOREACH k IN ARRAY cf_stack_keys() LOOP
    n := GREATEST(cf_tq(adm, k), 0);
    CONTINUE WHEN n = 0;
    lt := cf_stack_total(lost, k);
    IF lt = 0 THEN r := cf_stack_add(r, k, cf_tier_floor(tiers, k), n); CONTINUE; END IF;
    left_ := n;
    FOR t IN 1..4 LOOP
      q := floor(n * cf_stack_get(lost, k, t)::numeric / lt)::bigint;
      IF q > 0 THEN r := cf_stack_add(r, k, t, q); left_ := left_ - q; END IF;
    END LOOP;
    IF left_ > 0 THEN   -- rounding: the remainder joins the highest tier that fell
      FOR t IN REVERSE 4..1 LOOP
        IF cf_stack_get(lost, k, t) > 0 THEN r := cf_stack_add(r, k, t, left_); EXIT; END IF;
      END LOOP;
    END IF;
  END LOOP;
  RETURN r;
END $$;

-- The tier plan a sender attached ("_t" in p_troops), read once.
CREATE OR REPLACE FUNCTION cf_tier_plan() RETURNS jsonb
LANGUAGE plpgsql AS $$
DECLARE v text := current_setting('cf.tier_plan', true);
BEGIN
  PERFORM set_config('cf.tier_plan', '', true);
  RETURN CASE WHEN v IS NULL OR v = '' THEN '{}'::jsonb ELSE v::jsonb END;
END $$;

CREATE OR REPLACE FUNCTION cf_set_extra_troops(t jsonb) RETURNS void
LANGUAGE plpgsql AS $$
BEGIN
  PERFORM set_config('cf.tier_plan', CASE WHEN cf_has_t(t) AND jsonb_typeof(t -> '_t') = 'object' THEN (t -> '_t')::text ELSE '' END, true);
  PERFORM set_config('cf.extra_troops',
    jsonb_build_object('pikemen', GREATEST(cf_tq(t, 'pikemen'), 0), 'mages', GREATEST(cf_tq(t, 'mages'), 0))::text, true);
END $$;

-- ---------- the stacks trigger: promotion no longer moves troops; wounded keep their tiers ----------

CREATE OR REPLACE FUNCTION cf_tg_troop_stacks() RETURNS trigger
LANGUAGE plpgsql AS $$
DECLARE k text; cnt bigint; tot bigint; j jsonb; fix jsonb := '{}'::jsonb; stacks_changed boolean; ws jsonb;
BEGIN
  NEW.troop_stacks := coalesce(NEW.troop_stacks, '{}'::jsonb);
  -- the hospital and sanctuary hold plain per-type counts
  NEW.wounded := coalesce(NEW.wounded, '{}'::jsonb) - '_t';
  NEW.heal_troops := coalesce(NEW.heal_troops, '{}'::jsonb) - '_t';
  NEW.sanctuary := coalesce(NEW.sanctuary, '{}'::jsonb) - '_t';
  stacks_changed := TG_OP = 'UPDATE' AND NEW.troop_stacks IS DISTINCT FROM OLD.troop_stacks;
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
  -- wounded: start_heal moves the highest tiers from the wards to the healing group
  ws := cf_stacks_fit(NEW.wounded_stacks, NEW.wounded, NEW.troop_tiers);
  IF TG_OP = 'UPDATE' AND NEW.heal_stacks IS NOT DISTINCT FROM OLD.heal_stacks
     AND cf_unit_count(NEW.heal_troops) > cf_unit_count(OLD.heal_troops) THEN
    NEW.heal_stacks := cf_stack_merge(NEW.heal_stacks, cf_stack_minus(NEW.wounded_stacks, ws));
  END IF;
  NEW.wounded_stacks := ws;
  NEW.heal_stacks := cf_stacks_fit(NEW.heal_stacks, NEW.heal_troops, NEW.troop_tiers);
  IF fix <> '{}'::jsonb THEN NEW := jsonb_populate_record(NEW, fix); END IF;
  RETURN NEW;
END $$;

-- Today's wounded and healing groups are at each type's current tier.
UPDATE players SET wounded_stacks = cf_stacks_fit('{}'::jsonb, wounded, troop_tiers),
                   heal_stacks = cf_stacks_fit('{}'::jsonb, heal_troops, troop_tiers)
 WHERE wounded <> '{}'::jsonb OR heal_troops <> '{}'::jsonb;

-- ---------- sending: marches take the tiers you picked ----------

CREATE OR REPLACE FUNCTION cf_take_troops(p players, i bigint, c bigint, a bigint, s bigint) RETURNS jsonb
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE x jsonb := cf_extra_troops(); plan jsonb := cf_tier_plan(); pk bigint; mg bigint; want jsonb; took jsonb;
BEGIN
  i := coalesce(i, 0); c := coalesce(c, 0); a := coalesce(a, 0); s := coalesce(s, 0);
  pk := cf_tq(x, 'pikemen'); mg := cf_tq(x, 'mages');
  IF LEAST(i, c, a, s, pk, mg) < 0 THEN RAISE EXCEPTION 'Troop counts cannot be negative.'; END IF;
  IF i + c + a + s + pk + mg <= 0 THEN RAISE EXCEPTION 'Select at least 1 troop to march.'; END IF;
  SELECT * INTO p FROM players WHERE id = p.id;     -- fresh counts
  IF i > p.infantry OR c > p.cavalry OR a > p.archers OR s > p.siege OR pk > p.pikemen OR mg > p.mages THEN
    RAISE EXCEPTION 'You do not have that many troops at home.';
  END IF;
  want := jsonb_build_object('infantry', i, 'cavalry', c, 'archers', a, 'siege', s, 'pikemen', pk, 'mages', mg);
  took := cf_stack_pick(cf_stacks_fit(p.troop_stacks, cf_player_troops(p), p.troop_tiers), want, plan);
  UPDATE players SET troop_stacks = cf_stack_minus(cf_stacks_fit(troop_stacks, cf_player_troops(players), troop_tiers), took)
   WHERE id = p.id;
  RETURN cf_with_t(want, took);
END $$;

CREATE OR REPLACE FUNCTION cf_take_camp_troops(c camps, i bigint, cv bigint, a bigint, s bigint) RETURNS jsonb
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE x jsonb := cf_extra_troops(); plan jsonb := cf_tier_plan(); v_take jsonb; v_left jsonb; k text; have jsonb; took jsonb;
BEGIN
  v_take := jsonb_build_object('infantry', coalesce(i, 0), 'cavalry', coalesce(cv, 0), 'archers', coalesce(a, 0),
              'siege', coalesce(s, 0), 'pikemen', cf_tq(x, 'pikemen'), 'mages', cf_tq(x, 'mages'));
  FOREACH k IN ARRAY cf_troop_keys() LOOP
    IF cf_tq(v_take, k) < 0 THEN RAISE EXCEPTION 'Troop counts cannot be negative.'; END IF;
    IF cf_tq(v_take, k) > cf_tq(c.troops_json, k) THEN RAISE EXCEPTION 'Your camp does not have that many troops.'; END IF;
  END LOOP;
  IF cf_unit_count(v_take) <= 0 THEN RAISE EXCEPTION 'Select at least 1 troop to march.'; END IF;
  have := cf_t_of(c.troops_json, (SELECT troop_tiers FROM players WHERE id = c.player_id));
  took := cf_stack_pick(have, v_take, plan);
  SELECT jsonb_object_agg(kk, cf_tq(c.troops_json, kk) - cf_tq(v_take, kk)) INTO v_left FROM unnest(cf_troop_keys()) kk;
  v_left := cf_with_t(v_left, cf_stack_minus(have, took));
  UPDATE camps SET troops_json = v_left, troop_power = cf_troop_power(v_left) WHERE id = c.id;
  RETURN cf_with_t(v_take, took);
END $$;

-- ---------- coming home: each tier back to its own stack ----------

CREATE OR REPLACE FUNCTION cf_return_troops(p_player uuid, t jsonb) RETURNS void
LANGUAGE sql SECURITY DEFINER SET search_path = public AS $$
  UPDATE players SET troop_stacks = cf_stack_merge(cf_stacks_fit(troop_stacks, cf_player_troops(players), troop_tiers),
                                                   cf_t_of(t, troop_tiers))
   WHERE id = p_player;
$$;

-- Embassy guests are summed with their tiers, and split back tier by tier.
CREATE OR REPLACE FUNCTION cf_embassy_troops(p_host uuid) RETURNS jsonb
LANGUAGE plpgsql STABLE SECURITY DEFINER SET search_path = public AS $$
DECLARE r castle_reinforcements; v jsonb := '{}'::jsonb;
BEGIN
  FOR r IN SELECT * FROM castle_reinforcements WHERE host_id = p_host LOOP
    v := cf_add_troops(v, cf_with_t(r.troops_json, cf_t_of(r.troops_json, (SELECT troop_tiers FROM players WHERE id = r.player_id))));
  END LOOP;
  RETURN coalesce(v, '{}'::jsonb);
END $$;

CREATE OR REPLACE FUNCTION cf_embassy_split(p_host uuid, p_own jsonb, p_before jsonb, p_left jsonb) RETURNS jsonb
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE r castle_reinforcements; v jsonb; mine jsonb;
BEGIN
  FOR r IN SELECT * FROM castle_reinforcements WHERE host_id = p_host FOR UPDATE LOOP
    mine := cf_with_t(r.troops_json, cf_t_of(r.troops_json, (SELECT troop_tiers FROM players WHERE id = r.player_id)));
    v := cf_share_left(mine, p_before, p_left);
    PERFORM cf_hospitalize(r.player_id, mine, v, 0.85);   -- they defended a castle
    IF cf_unit_count(v) = 0 THEN
      DELETE FROM castle_reinforcements WHERE host_id = r.host_id AND player_id = r.player_id;
    ELSE
      UPDATE castle_reinforcements SET troops_json = v WHERE host_id = r.host_id AND player_id = r.player_id;
    END IF;
  END LOOP;
  RETURN cf_share_left(p_own, p_before, p_left);
END $$;

-- ---------- training at any unlocked tier ----------

DROP FUNCTION IF EXISTS start_troop_training(text, integer);
CREATE OR REPLACE FUNCTION start_troop_training(p_troop text, p_qty integer, p_tier integer DEFAULT NULL) RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE
  p players := cf_me_for_update(); k text := lower(coalesce(p_troop, '')); b record; u record; s record;
  q int; blvl int; ulvl int; speed numeric; secs int; tr int; top int;
BEGIN
  IF k = 'pikemen' THEN RAISE EXCEPTION 'Pikemen have joined the Infantry.'; END IF;
  IF NOT (k = ANY (cf_troop_keys())) THEN RAISE EXCEPTION 'Unknown troop type %', p_troop; END IF;
  top := cf_troop_tier(p.troop_tiers, k);
  tr := coalesce(p_tier, top);
  IF tr < 1 OR tr > top THEN RAISE EXCEPTION 'Tier % % is not unlocked yet. Unlock it in the Academy.', tr, initcap(k); END IF;
  q := LEAST(GREATEST(coalesce(p_qty, 1), 1), cf_batch_cap(p, k));
  b := cf_troop_base(k);
  s := cf_troop_stats(k, tr);
  u := cf_troop_unlock(k);
  EXECUTE format('SELECT %I FROM players WHERE id = $1', lower(u.building) || '_level') INTO ulvl USING p.id;
  IF ulvl < u.min_level THEN
    RAISE EXCEPTION '% need the % at level %.', s.name, initcap(replace(lower(u.building), '_', ' ')), u.min_level;
  END IF;
  IF p.train_key IS NOT NULL THEN RAISE EXCEPTION 'Troops are already training.'; END IF;
  IF p.food < s.food * q OR p.timber < s.timber * q OR p.stone < s.stone * q OR p.gold < s.gold * q THEN
    RAISE EXCEPTION 'Insufficient resources to train % troops.', q;
  END IF;
  EXECUTE format('SELECT %I FROM players WHERE id = $1', lower(b.building) || '_level') INTO blvl USING p.id;
  speed := 1 + (blvl + GREATEST(cf_research_bonus(p.id, 'DRILL_DOCTRINE'), 0)) / 100.0;   -- +1% per hall level, research, talents, gear, VIP
  secs := GREATEST(ceil(q * s.secs / speed)::int, 1);
  UPDATE players SET
    food = food - s.food * q, timber = timber - s.timber * q, stone = stone - s.stone * q, gold = gold - s.gold * q,
    train_key = upper(k), train_qty = q, train_tier = tr, train_ends_at = now() + make_interval(secs => secs)
  WHERE id = p.id RETURNING * INTO p;
  RETURN p;
END $$;
GRANT EXECUTE ON FUNCTION start_troop_training(text, integer, integer) TO authenticated;

CREATE OR REPLACE FUNCTION complete_troop_training(p_use_speedup boolean DEFAULT false) RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE
  p players := cf_me_for_update(); cut int; k text; n bigint;
BEGIN
  IF p.train_key IS NULL THEN RAISE EXCEPTION 'No active training queue.'; END IF;
  IF p.train_ends_at <= now() + interval '2 seconds' THEN
    NULL;
  ELSIF p_use_speedup THEN
    cut := cf_use_speedups(p.id, extract(epoch FROM p.train_ends_at - now()), 'TRAIN');
    IF cut = 0 THEN RAISE EXCEPTION 'No speed-ups left. Hunt monsters and join rally bosses to earn more.'; END IF;
    UPDATE players SET train_ends_at = train_ends_at - make_interval(secs => cut) WHERE id = p.id RETURNING * INTO p;
    IF p.train_ends_at > now() + interval '2 seconds' THEN RETURN p; END IF;
  ELSIF p.train_ends_at > now() + interval '2 seconds' THEN
    RAISE EXCEPTION 'Training is not finished yet.';
  END IF;

  SELECT * INTO p FROM players WHERE id = p.id;
  k := lower(p.train_key);
  n := LEAST(p.train_qty, GREATEST(9999999 - cf_tq(cf_player_troops(p), k), 0));
  UPDATE players SET
    troop_stacks = cf_stack_add(cf_stacks_fit(troop_stacks, cf_player_troops(players), troop_tiers), k,
                                coalesce(train_tier, cf_troop_tier(troop_tiers, k)), n),
    train_key = NULL, train_qty = NULL, train_tier = NULL, train_ends_at = NULL
  WHERE id = p.id RETURNING * INTO p;
  RETURN p;
END $$;

-- ---------- upgrading: pay the difference to lift some troops to a higher unlocked tier ----------

CREATE OR REPLACE FUNCTION cf_upgrade_cost(k text, p_from int, p_to int, p_qty bigint) RETURNS jsonb
LANGUAGE plpgsql STABLE AS $$
DECLARE a record; b record;
BEGIN
  a := cf_troop_stats(k, p_from); b := cf_troop_stats(k, p_to);
  RETURN jsonb_build_object('food', GREATEST(b.food - a.food, 0) * p_qty, 'timber', GREATEST(b.timber - a.timber, 0) * p_qty,
                            'stone', GREATEST(b.stone - a.stone, 0) * p_qty, 'gold', GREATEST(b.gold - a.gold, 0) * p_qty);
END $$;

CREATE OR REPLACE FUNCTION upgrade_troops(p_troop text, p_from integer, p_to integer, p_qty bigint) RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE p players := cf_me_for_update(); k text := lower(coalesce(p_troop, '')); top int; st jsonb; cost jsonb; q bigint;
BEGIN
  IF NOT (k = ANY (cf_stack_keys())) THEN RAISE EXCEPTION 'Unknown troop type %', p_troop; END IF;
  top := cf_troop_tier(p.troop_tiers, k);
  IF p_from IS NULL OR p_to IS NULL OR p_from < 1 OR p_to <= p_from THEN RAISE EXCEPTION 'Pick a higher tier to upgrade to.'; END IF;
  IF p_to > top THEN RAISE EXCEPTION 'Tier % % is not unlocked yet. Unlock it in the Academy.', p_to, initcap(k); END IF;
  q := coalesce(p_qty, 0);
  IF q < 1 THEN RAISE EXCEPTION 'Choose how many troops to upgrade.'; END IF;
  st := cf_stacks_fit(p.troop_stacks, cf_player_troops(p), p.troop_tiers);
  IF q > cf_stack_get(st, k, p_from) THEN
    RAISE EXCEPTION 'You only have % T% % at home.', cf_stack_get(st, k, p_from), p_from, initcap(k);
  END IF;
  cost := cf_upgrade_cost(k, p_from, p_to, q);
  IF p.food < (cost->>'food')::bigint OR p.timber < (cost->>'timber')::bigint
     OR p.stone < (cost->>'stone')::bigint OR p.gold < (cost->>'gold')::bigint THEN
    RAISE EXCEPTION 'Upgrading needs % Food, % Timber, % Stone and % Gold.', cost->>'food', cost->>'timber', cost->>'stone', cost->>'gold';
  END IF;
  st := cf_stack_add(cf_stack_add(st, k, p_from, -q), k, p_to, q);
  UPDATE players SET
    food = food - (cost->>'food')::bigint, timber = timber - (cost->>'timber')::bigint,
    stone = stone - (cost->>'stone')::bigint, gold = gold - (cost->>'gold')::bigint,
    troop_stacks = st
  WHERE id = p.id RETURNING * INTO p;
  RETURN p;
END $$;
GRANT EXECUTE ON FUNCTION upgrade_troops(text, integer, integer, bigint) TO authenticated;

-- ---------- patches to longer functions (applied to their live text) ----------

-- (safe to run again: a patch already in place is skipped)
CREATE OR REPLACE FUNCTION cf_patch_109(p_fn text, p_from text, p_to text, p_regex boolean DEFAULT false, p_done text DEFAULT NULL) RETURNS void
LANGUAGE plpgsql AS $$
DECLARE d text; n text; o oid;
BEGIN
  SELECT p.oid INTO STRICT o FROM pg_proc p WHERE p.proname = p_fn AND p.pronamespace = 'public'::regnamespace;
  d := pg_get_functiondef(o);
  IF position(coalesce(p_done, p_to) IN d) > 0 THEN RETURN; END IF;
  n := CASE WHEN p_regex THEN regexp_replace(d, p_from, p_to) ELSE replace(d, p_from, p_to) END;
  IF n = d THEN RAISE EXCEPTION 'part 109: no match in % for: %', p_fn, left(p_from, 80); END IF;
  EXECUTE n;
END $$;

-- the engine reads a list's "_t" when no stacks are passed, and reports survivors' tiers
CREATE OR REPLACE FUNCTION cf_bq_left_t(alive float8[], cnt float8[], tier int[], kk text[], lo int, p_on boolean) RETURNS jsonb
LANGUAGE sql IMMUTABLE AS $$
  SELECT CASE WHEN p_on THEN jsonb_build_object('_t', (SELECT coalesce(jsonb_object_agg(sk, sv), '{}'::jsonb) FROM (
      SELECT kk[g] AS sk, jsonb_object_agg(tier[g]::text, alive[g]::bigint) AS sv
        FROM generate_series(lo + 1, lo + 24) g WHERE cnt[g] > 0 AND alive[g] >= 1 GROUP BY kk[g]) x))
  ELSE '{}'::jsonb END
$$;

SELECT cf_patch_109('cf_battle_sim',
  'stk := CASE WHEN s = 0 THEN p_att_stacks ELSE p_def_stacks END;',
  'stk := CASE WHEN s = 0 THEN p_att_stacks ELSE p_def_stacks END;
    IF stk IS NULL AND cf_has_t(troops) THEN stk := cf_t_of(troops, mult); END IF;   -- part 109');
SELECT cf_patch_109('cf_battle_sim',
  '(''att_left'', \(SELECT jsonb_object_agg\(o\.ok, \(SELECT sum\(alive\[g\]\)[^;]*?o\(ok, on_\)\))',
  '\1 || cf_bq_left_t(alive, cnt, tier, kk_, 0, p_att_stacks IS NOT NULL OR cf_has_t(p_att))', true, 'cf_bq_left_t(alive, cnt, tier, kk_, 0,');
SELECT cf_patch_109('cf_battle_sim',
  '(''def_left'', \(SELECT jsonb_object_agg\(o\.ok, \(SELECT sum\(alive\[24 \+ g\]\)[^;]*?o\(ok, on_\)\))',
  '\1 || cf_bq_left_t(alive, cnt, tier, kk_, 24, p_def_stacks IS NOT NULL OR cf_has_t(p_def))', true, 'cf_bq_left_t(alive, cnt, tier, kk_, 24,');

-- castle battles and rallies: the defender fights with its tiers and loses the tiers that fell
SELECT cf_patch_109('cf_resolve_march', 'v_own := cf_player_troops(def);', 'v_own := cf_home_army(def);');
SELECT cf_patch_109('cf_resolve_march',
  'infantry = cf_tq\(v_own_left,''infantry''\)[^;]*?mages = cf_tq\(v_own_left,''mages''\),',
  'troop_stacks = cf_t_of(v_own_left, troop_tiers),', true);
SELECT cf_patch_109('cf_resolve_rally', 'v_own := cf_player_troops(def);', 'v_own := cf_home_army(def);');
SELECT cf_patch_109('cf_resolve_rally',
  'infantry = cf_tq\(v_own_left,''infantry''\)[^;]*?mages = cf_tq\(v_own_left,''mages''\),',
  'troop_stacks = cf_t_of(v_own_left, troop_tiers),', true);
-- each rally joiner keeps the share of each tier that survived
SELECT cf_patch_109('cf_resolve_rally',
  'SELECT jsonb_object_agg\(kk, floor\(cf_tq\(p\.troops_json, kk\)[^;]*?INTO v_left FROM unnest\(cf_troop_keys\(\)\) kk;',
  'v_left := cf_share_left(p.troops_json, v_army, v_back);', true, 'cf_share_left(p.troops_json');
-- and so does each Citadel garrison member
SELECT cf_patch_109('cf_citadel_battle',
  'SELECT coalesce\(jsonb_object_agg\(kk, floor\(cf_tq\(g\.troops_json, kk\)[^;]*?INTO gl FROM unnest\(cf_troop_keys\(\)\) kk;',
  'gl := cf_share_left(g.troops_json, gar, dleft);', true, 'cf_share_left(g.troops_json');

-- the hospital records which tiers its wounded are
SELECT cf_patch_109('cf_hospitalize',
  'UPDATE players SET wounded = cf_add_troops(wounded, adm) WHERE id = p_player;',
  'UPDATE players SET wounded = cf_add_troops(wounded, adm),
         wounded_stacks = cf_stack_merge(cf_stacks_fit(wounded_stacks, wounded, troop_tiers), cf_wound_split(adm, p_before, p_after, troop_tiers))
   WHERE id = p_player;');
-- healed troops go back to their own tier
SELECT cf_patch_109('cf_heal_release', 'heal_troops = ''{}''::jsonb, heal_ends_at = NULL',
  'troop_stacks = cf_stack_merge(cf_stacks_fit(troop_stacks, cf_player_troops(players), troop_tiers), cf_stacks_fit(heal_stacks, heal_troops, troop_tiers)),
    heal_stacks = ''{}''::jsonb, heal_troops = ''{}''::jsonb, heal_ends_at = NULL');
SELECT cf_patch_109('heal_wounded', 'wounded = ''{}''::jsonb',
  'troop_stacks = cf_stack_merge(cf_stacks_fit(troop_stacks, cf_player_troops(players), troop_tiers), cf_stacks_fit(wounded_stacks, wounded, troop_tiers)),
    wounded_stacks = ''{}''::jsonb, wounded = ''{}''::jsonb');

DROP FUNCTION cf_patch_109(text, text, text, boolean, text);
NOTIFY pgrst, 'reload schema';
