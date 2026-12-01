-- ===== 49: VIP Store =====
-- A shop that only opens while VIP time is running. Pay with Gold; each item has a daily limit
-- (resets at midnight UTC) and some unlock at higher VIP levels.

CREATE TABLE IF NOT EXISTS vip_store_buys (
  player_id uuid NOT NULL REFERENCES players(id) ON DELETE CASCADE,
  day date NOT NULL,
  item text NOT NULL,
  n int NOT NULL DEFAULT 0,
  PRIMARY KEY (player_id, day, item)
);
ALTER TABLE vip_store_buys ENABLE ROW LEVEL SECURITY;   -- only reached through the functions below

-- The shelf: price in Gold, VIP level needed, buys a day (some grow with VIP level).
CREATE OR REPLACE FUNCTION cf_vip_item(p_item text, p_level int,
  OUT gold bigint, OUT min_level int, OUT daily int)
LANGUAGE sql IMMUTABLE AS $$
  SELECT v.g, v.l, v.d FROM (VALUES
    ('HOURGLASS',    8000::bigint, 1, 2 + GREATEST(p_level, 1) / 2),
    ('HOURGLASS_5', 35000, 3, 1),
    ('FOOD_100K',   15000, 1, 3),
    ('TIMBER_100K', 16000, 1, 3),
    ('STONE_100K',  18000, 2, 3),
    ('SHIELD_8H',    6000, 2, 1),
    ('VIP_POINTS',  20000, 1, 1),
    ('FIELD_SURGEON',10000, 5, 1),
    ('RECRUITS',    30000, 4, 1),
    ('ELITE_RIDERS',40000, 6, 1)) v(k, g, l, d)
  WHERE v.k = p_item
$$;

-- What you've bought today, e.g. {"HOURGLASS": 2}.
CREATE OR REPLACE FUNCTION my_vip_store() RETURNS jsonb
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT coalesce(jsonb_object_agg(item, n), '{}'::jsonb) FROM vip_store_buys
   WHERE player_id = auth.uid() AND day = (now() AT TIME ZONE 'utc')::date
$$;
REVOKE ALL ON FUNCTION my_vip_store() FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION my_vip_store() TO authenticated;

CREATE OR REPLACE FUNCTION buy_vip_item(p_item text) RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE
  p players := cf_me_for_update(); lvl int := cf_vip_level(p.vip_points); it record;
  today date := (now() AT TIME ZONE 'utc')::date; bought int; w bigint; frac numeric;
BEGIN
  IF p.vip_until IS NULL OR p.vip_until <= now() THEN RAISE EXCEPTION 'The VIP Store is open only while VIP is active.'; END IF;
  SELECT * INTO it FROM cf_vip_item(p_item, lvl);
  IF it.gold IS NULL THEN RAISE EXCEPTION 'Unknown item.'; END IF;
  IF lvl < it.min_level THEN RAISE EXCEPTION 'Unlocks at VIP %.', it.min_level; END IF;
  SELECT coalesce(n, 0) INTO bought FROM vip_store_buys WHERE player_id = p.id AND day = today AND item = p_item;
  IF coalesce(bought, 0) >= it.daily THEN RAISE EXCEPTION 'Sold out for today. Come back tomorrow.'; END IF;
  IF p.gold < it.gold THEN RAISE EXCEPTION 'Need % Gold.', it.gold; END IF;

  CASE p_item
    WHEN 'HOURGLASS'   THEN UPDATE players SET speedups = speedups + 1 WHERE id = p.id;
    WHEN 'HOURGLASS_5' THEN UPDATE players SET speedups = speedups + 5 WHERE id = p.id;
    WHEN 'FOOD_100K'   THEN UPDATE players SET food   = LEAST(food   + 100000, 999999999) WHERE id = p.id;
    WHEN 'TIMBER_100K' THEN UPDATE players SET timber = LEAST(timber + 100000, 999999999) WHERE id = p.id;
    WHEN 'STONE_100K'  THEN UPDATE players SET stone  = LEAST(stone  + 100000, 999999999) WHERE id = p.id;
    WHEN 'VIP_POINTS'  THEN UPDATE players SET vip_points = vip_points + 200 WHERE id = p.id;
    WHEN 'RECRUITS'    THEN UPDATE players SET infantry = infantry + 500 WHERE id = p.id;
    WHEN 'ELITE_RIDERS' THEN UPDATE players SET cavalry = cavalry + 300 WHERE id = p.id;
    WHEN 'SHIELD_8H' THEN
      IF GREATEST(coalesce(p.shield_until, now()), now()) + interval '8 hours' > now() + interval '30 days' THEN
        RAISE EXCEPTION 'Shields stack up to 30 days.';
      END IF;
      UPDATE players SET shield_until = GREATEST(coalesce(shield_until, now()), now()) + interval '8 hours' WHERE id = p.id;
    WHEN 'FIELD_SURGEON' THEN   -- heals up to 1,000 wounded at once, evenly across troop types
      w := cf_unit_count(p.wounded);
      IF w = 0 THEN RAISE EXCEPTION 'You have no wounded to heal.'; END IF;
      frac := LEAST(1, 1000.0 / w);
      UPDATE players SET
        infantry = infantry + floor(cf_tq(p.wounded, 'infantry') * frac), cavalry = cavalry + floor(cf_tq(p.wounded, 'cavalry') * frac),
        archers  = archers  + floor(cf_tq(p.wounded, 'archers')  * frac), siege   = siege   + floor(cf_tq(p.wounded, 'siege')   * frac),
        pikemen  = pikemen  + floor(cf_tq(p.wounded, 'pikemen')  * frac), mages   = mages   + floor(cf_tq(p.wounded, 'mages')   * frac),
        wounded = cf_add_troops(wounded, cf_scale_troops(cf_scale_troops(p.wounded, frac), -1))
      WHERE id = p.id;
  END CASE;

  UPDATE players SET gold = gold - it.gold WHERE id = p.id RETURNING * INTO p;
  INSERT INTO vip_store_buys (player_id, day, item, n) VALUES (p.id, today, p_item, 1)
  ON CONFLICT (player_id, day, item) DO UPDATE SET n = vip_store_buys.n + 1;
  DELETE FROM vip_store_buys WHERE player_id = p.id AND day < today - 7;   -- keep it small
  RETURN p;
END $$;
REVOKE ALL ON FUNCTION buy_vip_item(text) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION buy_vip_item(text) TO authenticated;
