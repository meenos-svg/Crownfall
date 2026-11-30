-- ===== 44: Field Hospital heal queue =====
-- Pick how many of each wounded troop to heal. They heal over time (about 2 s each,
-- quicker with a higher hospital), or right away for hourglasses (1 per 30 min left).
-- Troops being healed still fill hospital beds until they're done.

ALTER TABLE players ADD COLUMN IF NOT EXISTS heal_troops jsonb NOT NULL DEFAULT '{}'::jsonb;
ALTER TABLE players ADD COLUMN IF NOT EXISTS heal_ends_at timestamptz;

-- Seconds to heal n troops: 2 s each, -2% per hospital level (up to -40%), at least 10 s.
CREATE OR REPLACE FUNCTION cf_heal_seconds(p_n bigint, p_level int) RETURNS int
LANGUAGE sql IMMUTABLE AS $$
  SELECT GREATEST(ceil(p_n * 2 * (100 - LEAST(GREATEST(p_level, 1) * 2, 40)) / 100.0), 10)::int
$$;

-- Hourglasses to finish a heal with s seconds left: 1 per 30 minutes, at least 1.
CREATE OR REPLACE FUNCTION cf_heal_hourglasses(p_secs numeric) RETURNS int
LANGUAGE sql IMMUTABLE AS $$
  SELECT GREATEST(ceil(GREATEST(p_secs, 0) / 1800.0), 1)::int
$$;

-- Percent of the healing price you pay (VIP and Herbology lower it, never below 25%).
CREATE OR REPLACE FUNCTION cf_heal_price_pct(p players) RETURNS numeric
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT GREATEST(100 - cf_vip_pct(p.id, 'heal') - cf_research_bonus(p.id, 'HERBOLOGY'), 25)::numeric
$$;
REVOKE ALL ON FUNCTION cf_heal_price_pct(players) FROM PUBLIC, anon, authenticated;

-- Puts finished healing back into the army. Returns the updated row.
CREATE OR REPLACE FUNCTION cf_heal_release(p players) RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
BEGIN
  IF p.heal_ends_at IS NULL OR p.heal_ends_at > now() THEN RETURN p; END IF;
  UPDATE players SET
    infantry = infantry + cf_tq(p.heal_troops, 'infantry'), cavalry = cavalry + cf_tq(p.heal_troops, 'cavalry'),
    archers  = archers  + cf_tq(p.heal_troops, 'archers'),  siege   = siege   + cf_tq(p.heal_troops, 'siege'),
    pikemen  = pikemen  + cf_tq(p.heal_troops, 'pikemen'),  mages   = mages   + cf_tq(p.heal_troops, 'mages'),
    heal_troops = '{}'::jsonb, heal_ends_at = NULL
  WHERE id = p.id RETURNING * INTO p;
  RETURN p;
END $$;
REVOKE ALL ON FUNCTION cf_heal_release(players) FROM PUBLIC, anon, authenticated;

-- Start healing the chosen troops, e.g. {"infantry": 120, "archers": 40}.
CREATE OR REPLACE FUNCTION start_heal(p_troops jsonb) RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE p players := cf_me_for_update(); k text; q bigint; pick jsonb := '{}'::jsonb; n bigint := 0; cf bigint; cg bigint;
BEGIN
  p := cf_heal_release(p);
  IF p.heal_ends_at IS NOT NULL THEN RAISE EXCEPTION 'The hospital is already healing a group.'; END IF;
  IF jsonb_typeof(p_troops) IS DISTINCT FROM 'object' THEN RAISE EXCEPTION 'Choose troops to heal.'; END IF;
  FOREACH k IN ARRAY cf_troop_keys() LOOP
    q := floor(coalesce((p_troops->>k)::numeric, 0));
    IF q < 0 THEN RAISE EXCEPTION 'Amounts must be positive.'; END IF;
    IF q > cf_tq(p.wounded, k) THEN RAISE EXCEPTION 'You only have % wounded %.', cf_tq(p.wounded, k), k; END IF;
    IF q > 0 THEN pick := pick || jsonb_build_object(k, q); n := n + q; END IF;
  END LOOP;
  IF n = 0 THEN RAISE EXCEPTION 'Choose troops to heal.'; END IF;
  cf := ceil(n * 6 * cf_heal_price_pct(p) / 100.0);
  cg := ceil(n * 3 * cf_heal_price_pct(p) / 100.0);
  IF p.food < cf OR p.gold < cg THEN RAISE EXCEPTION 'Healing needs % Food and % Gold.', cf, cg; END IF;
  UPDATE players SET
    food = food - cf, gold = gold - cg,
    wounded = cf_add_troops(wounded, cf_scale_troops(pick, -1)),
    heal_troops = pick,
    heal_ends_at = now() + make_interval(secs => cf_heal_seconds(n, p.hospital_level))
  WHERE id = p.id RETURNING * INTO p;
  -- Drop zero entries so the wounded map stays tidy.
  UPDATE players SET wounded = coalesce((SELECT jsonb_object_agg(key, value) FROM jsonb_each(wounded) WHERE value::numeric > 0), '{}'::jsonb)
  WHERE id = p.id RETURNING * INTO p;
  RETURN p;
END $$;
REVOKE ALL ON FUNCTION start_heal(jsonb) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION start_heal(jsonb) TO authenticated;

-- Collect a finished heal, or finish it now for hourglasses (p_use_speedup = true).
CREATE OR REPLACE FUNCTION complete_heal(p_use_speedup boolean DEFAULT false) RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE p players := cf_me_for_update(); cost int;
BEGIN
  IF p.heal_ends_at IS NULL THEN RAISE EXCEPTION 'Nobody is being healed.'; END IF;
  IF p.heal_ends_at > now() THEN
    IF NOT p_use_speedup THEN RAISE EXCEPTION 'Your troops are still healing.'; END IF;
    cost := cf_heal_hourglasses(extract(epoch FROM p.heal_ends_at - now()));
    IF p.speedups < cost THEN RAISE EXCEPTION 'You need % hourglass(es).', cost; END IF;
    UPDATE players SET speedups = speedups - cost, heal_ends_at = now() WHERE id = p.id RETURNING * INTO p;
  END IF;
  RETURN cf_heal_release(p);
END $$;
REVOKE ALL ON FUNCTION complete_heal(boolean) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION complete_heal(boolean) TO authenticated;

-- Heal Now: heal the chosen troops at once, paying the price plus hourglasses for the time.
CREATE OR REPLACE FUNCTION heal_now(p_troops jsonb) RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
BEGIN
  PERFORM start_heal(p_troops);
  RETURN complete_heal(true);
END $$;
REVOKE ALL ON FUNCTION heal_now(jsonb) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION heal_now(jsonb) TO authenticated;

-- Troops being healed still take beds, so new wounded only fill what's left.
CREATE OR REPLACE FUNCTION cf_hospitalize(p_player uuid, p_before jsonb, p_after jsonb, p_frac numeric) RETURNS bigint
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE
  pl players; k text; want jsonb := '{}'::jsonb; total bigint := 0; free bigint; scale numeric; added bigint := 0; n bigint;
BEGIN
  SELECT * INTO pl FROM players WHERE id = p_player;
  IF NOT FOUND THEN RETURN 0; END IF;
  FOREACH k IN ARRAY cf_troop_keys() LOOP
    n := floor(GREATEST(cf_tq(p_before, k) - cf_tq(p_after, k), 0) * p_frac);
    IF n > 0 THEN want := want || jsonb_build_object(k, n); total := total + n; END IF;
  END LOOP;
  IF total = 0 THEN RETURN 0; END IF;
  free := GREATEST(floor(cf_hospital_beds(pl.hospital_level) * (1 + (cf_talent_pct(pl.talents, 'SURGEONS') + cf_vip_pct(pl.id, 'beds') + cf_research_bonus(pl.id, 'FIELD_MEDICINE')) / 100.0))::bigint
                   - cf_unit_count(pl.wounded) - cf_unit_count(pl.heal_troops), 0);
  IF free = 0 THEN RETURN 0; END IF;
  scale := LEAST(1, free::numeric / total);
  want := cf_scale_troops(want, scale);
  added := cf_unit_count(want);
  UPDATE players SET wounded = cf_add_troops(wounded, want) WHERE id = p_player;
  RETURN added;
END $$;
REVOKE ALL ON FUNCTION cf_hospitalize(uuid, jsonb, jsonb, numeric) FROM PUBLIC, anon, authenticated;
