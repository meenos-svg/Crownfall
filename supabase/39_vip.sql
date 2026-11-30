-- ===== 39a: VIP: points from daily logins, VIP time to activate, and the bonus table =====

ALTER TABLE players ADD COLUMN IF NOT EXISTS vip_points bigint NOT NULL DEFAULT 0;
ALTER TABLE players ADD COLUMN IF NOT EXISTS vip_until timestamptz;
ALTER TABLE players ADD COLUMN IF NOT EXISTS vip_streak int NOT NULL DEFAULT 0;
ALTER TABLE players ADD COLUMN IF NOT EXISTS vip_last_login date;

-- Points needed for each VIP level (1 to 10).
CREATE OR REPLACE FUNCTION cf_vip_level(p_points bigint) RETURNS int
LANGUAGE sql IMMUTABLE AS $$
  SELECT count(*)::int FROM unnest(ARRAY[0,500,1500,4000,9000,18000,32000,50000,75000,110000]::bigint[]) t
   WHERE coalesce(p_points, 0) >= t
$$;

-- Points for logging in on day N of a streak: 100, 120, 140 ... up to 400.
CREATE OR REPLACE FUNCTION cf_vip_login_points(p_streak int) RETURNS bigint
LANGUAGE sql IMMUTABLE AS $$ SELECT LEAST(100 + 20 * (GREATEST(p_streak, 1) - 1), 400)::bigint $$;

-- The bonus table. Index = VIP level 1..10. Kinds:
-- yield %, build (free finish minutes), train %, march %, beds %, heal (cost -%), atk %, def %.
CREATE OR REPLACE FUNCTION cf_vip_table(p_level int, p_kind text) RETURNS int
LANGUAGE sql IMMUTABLE AS $$
  SELECT CASE WHEN p_level < 1 THEN 0 ELSE (CASE p_kind
    WHEN 'yield' THEN ARRAY[5,6,7,8,10,12,15,18,22,30]
    WHEN 'build' THEN ARRAY[5,8,10,12,15,20,30,45,60,90]
    WHEN 'train' THEN ARRAY[0,0,5,5,8,10,12,15,18,20]
    WHEN 'march' THEN ARRAY[0,0,0,0,5,6,7,8,10,15]
    WHEN 'beds'  THEN ARRAY[0,5,10,10,15,20,20,25,30,40]
    WHEN 'heal'  THEN ARRAY[0,5,5,10,10,15,15,20,20,25]
    WHEN 'atk'   THEN ARRAY[0,0,0,0,0,0,0,5,10,15]
    WHEN 'def'   THEN ARRAY[0,0,0,0,0,0,5,8,10,15]
    ELSE ARRAY[0,0,0,0,0,0,0,0,0,0] END)[LEAST(p_level, 10)] END
$$;

-- A player's live VIP bonus of one kind: 0 unless VIP time is running.
CREATE OR REPLACE FUNCTION cf_vip_pct(p_player uuid, p_kind text) RETURNS int
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT coalesce((SELECT cf_vip_table(cf_vip_level(vip_points), p_kind) FROM players
                    WHERE id = p_player AND vip_until > now()), 0)
$$;
REVOKE ALL ON FUNCTION cf_vip_pct(uuid, text) FROM PUBLIC, anon, authenticated;

-- Daily login: streak, VIP points and a free day of VIP time. Safe to call any number of times a day.
CREATE OR REPLACE FUNCTION vip_daily() RETURNS jsonb
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE me players := cf_me_for_update(); today date := (now() AT TIME ZONE 'utc')::date; s int; pts bigint;
BEGIN
  IF me.vip_last_login IS NOT DISTINCT FROM today THEN
    RETURN jsonb_build_object('claimed', false, 'streak', me.vip_streak);
  END IF;
  s := CASE WHEN me.vip_last_login = today - 1 THEN me.vip_streak + 1 ELSE 1 END;
  pts := cf_vip_login_points(s);
  UPDATE players SET vip_streak = s, vip_last_login = today, vip_points = vip_points + pts,
         vip_until = GREATEST(coalesce(vip_until, now()), now()) + interval '24 hours'
   WHERE id = me.id;
  RETURN jsonb_build_object('claimed', true, 'streak', s, 'points', pts);
END $$;

-- Buy VIP time: 1 or 7 days, paid with hourglasses (5 a day) or gold (400 a day).
CREATE OR REPLACE FUNCTION activate_vip(p_days int, p_pay text) RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE me players := cf_me_for_update(); d int := p_days;
BEGIN
  IF d NOT IN (1, 7) THEN RAISE EXCEPTION 'Choose 1 or 7 days.'; END IF;
  IF p_pay = 'HOURGLASS' THEN
    IF me.speedups < 5 * d THEN RAISE EXCEPTION '% days of VIP needs % hourglasses.', d, 5 * d; END IF;
    UPDATE players SET speedups = speedups - 5 * d WHERE id = me.id;
  ELSIF p_pay = 'GOLD' THEN
    IF me.gold < 400 * d THEN RAISE EXCEPTION '% days of VIP needs % gold.', d, 400 * d; END IF;
    UPDATE players SET gold = gold - 400 * d WHERE id = me.id;
  ELSE RAISE EXCEPTION 'Pay with HOURGLASS or GOLD.'; END IF;
  UPDATE players SET vip_until = GREATEST(coalesce(vip_until, now()), now()) + make_interval(days => d) WHERE id = me.id;
END $$;

-- VIP free finish: complete the current construction if it has at most your VIP minutes left.
CREATE OR REPLACE FUNCTION vip_finish_build() RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE me players := cf_me_for_update(); mins int := cf_vip_pct(me.id, 'build');
BEGIN
  IF me.build_key IS NULL THEN RAISE EXCEPTION 'Nothing is being built.'; END IF;
  IF mins = 0 THEN RAISE EXCEPTION 'Activate VIP to finish builds for free.'; END IF;
  IF me.build_ends_at > now() + make_interval(mins => mins) THEN
    RAISE EXCEPTION 'VIP finishes builds with % minutes or less left.', mins;
  END IF;
  UPDATE players SET build_ends_at = now() WHERE id = me.id;
  RETURN complete_building_upgrade(false);
END $$;

REVOKE ALL ON FUNCTION vip_daily(), activate_vip(int, text), vip_finish_build() FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION vip_daily(), activate_vip(int, text), vip_finish_build() TO authenticated;

-- ===== 39b: VIP bonuses take effect =====

-- Attack / defence: VIP rides on the royal-title hook (used by attack and castle defence).
CREATE OR REPLACE FUNCTION cf_title_pct(p_player uuid, p_kind text) RETURNS int
LANGUAGE sql STABLE AS $$
  SELECT coalesce(CASE cf_title_of(p_player)
    WHEN 'MARSHAL'   THEN CASE p_kind WHEN 'atk' THEN 15 END
    WHEN 'TRAITOR'   THEN CASE p_kind WHEN 'atk' THEN -15 END
    WHEN 'WARDEN'    THEN CASE p_kind WHEN 'def' THEN 15 END
    WHEN 'FOOL'      THEN CASE p_kind WHEN 'def' THEN -15 END
    WHEN 'ARCHITECT' THEN CASE p_kind WHEN 'eco' THEN 20 END
    WHEN 'TAXED'     THEN CASE p_kind WHEN 'eco' THEN -20 END END, 0)
  + CASE WHEN p_kind IN ('atk', 'def') THEN cf_vip_pct(p_player, p_kind) ELSE 0 END
$$;

-- Research-style bonuses: VIP adds resource yield, training speed and march speed.
CREATE OR REPLACE FUNCTION cf_research_bonus(p_player uuid, p_key text) RETURNS numeric
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT coalesce((research->>p_key)::int, 0) * (cf_research_def(p_key)).per_level
       + CASE p_key
           WHEN 'MASONRY'        THEN cf_talent_pct(talents, 'MASONS') + cf_title_pct(id, 'eco')
           WHEN 'DRILL_DOCTRINE' THEN cf_talent_pct(talents, 'DRILLMASTERS') + cf_vip_pct(id, 'train')
           WHEN 'CARTOGRAPHY'    THEN cf_talent_pct(talents, 'LOGISTICS') + cf_vip_pct(id, 'march')
           WHEN 'WEAPON_FORGING' THEN cf_talent_pct(talents, 'WARLORD')
           WHEN 'SIEGECRAFT'     THEN cf_talent_pct(talents, 'SIEGE_MASTER')
           WHEN 'FOOD_YIELD'     THEN cf_talent_pct(talents, 'STEWARDS') + cf_title_pct(id, 'eco') + cf_vip_pct(id, 'yield')
           WHEN 'TIMBER_YIELD'   THEN cf_talent_pct(talents, 'STEWARDS') + cf_title_pct(id, 'eco') + cf_vip_pct(id, 'yield')
           WHEN 'STONE_YIELD'    THEN cf_talent_pct(talents, 'STEWARDS') + cf_title_pct(id, 'eco') + cf_vip_pct(id, 'yield')
           WHEN 'GOLD_YIELD'     THEN cf_talent_pct(talents, 'STEWARDS') + cf_title_pct(id, 'eco') + cf_vip_pct(id, 'yield')
           ELSE 0 END
    FROM players WHERE id = p_player
$$;

-- Hospital: VIP adds beds (on top of the Surgeons talent) and cuts the healing cost.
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
  free := GREATEST(floor(cf_hospital_beds(pl.hospital_level) * (1 + (cf_talent_pct(pl.talents, 'SURGEONS') + cf_vip_pct(pl.id, 'beds')) / 100.0))::bigint
                   - cf_unit_count(pl.wounded), 0);
  IF free = 0 THEN RETURN 0; END IF;
  scale := LEAST(1, free::numeric / total);
  want := cf_scale_troops(want, scale);
  added := cf_unit_count(want);
  UPDATE players SET wounded = cf_add_troops(wounded, want) WHERE id = p_player;
  RETURN added;
END $$;
REVOKE ALL ON FUNCTION cf_hospitalize(uuid, jsonb, jsonb, numeric) FROM PUBLIC, anon, authenticated;

CREATE OR REPLACE FUNCTION heal_wounded() RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE p players := cf_me_for_update(); n bigint; cf bigint; cg bigint;
BEGIN
  n := cf_unit_count(p.wounded);
  IF n = 0 THEN RAISE EXCEPTION 'No wounded troops in the hospital.'; END IF;
  cf := ceil(n * 6 * (100 - cf_vip_pct(p.id, 'heal')) / 100.0); cg := ceil(n * 3 * (100 - cf_vip_pct(p.id, 'heal')) / 100.0);
  IF p.food < cf OR p.gold < cg THEN RAISE EXCEPTION 'Healing needs % Food and % Gold.', cf, cg; END IF;
  UPDATE players SET
    food = food - cf, gold = gold - cg,
    infantry = infantry + cf_tq(p.wounded, 'infantry'), cavalry = cavalry + cf_tq(p.wounded, 'cavalry'),
    archers  = archers  + cf_tq(p.wounded, 'archers'),  siege   = siege   + cf_tq(p.wounded, 'siege'),
    pikemen  = pikemen  + cf_tq(p.wounded, 'pikemen'),  mages   = mages   + cf_tq(p.wounded, 'mages'),
    wounded = '{}'::jsonb
  WHERE id = p.id RETURNING * INTO p;
  RETURN p;
END $$;
