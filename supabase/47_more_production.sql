-- ===== 47: farms and mines produce more =====
-- Resources bank themselves (part 36), so the estate is your steady income: production is about
-- 2.2x what it was, and grows faster with each level. The rates below are real per-hour figures
-- (the old ones were shown as 1/10 of what they really made).
--   Food   6,000 + 5,000 a Farm level        Timber 5,600 + 4,800 a Lumber Mill level
--   Stone  4,600 + 4,200 a Quarry level      Gold   3,000 + 3,000 a Mint level
-- Alliance yield tech and research still add on top. Time away still counts up to 8 hours.

CREATE OR REPLACE FUNCTION cf_yield_base(p_res text, p_level int) RETURNS bigint
LANGUAGE sql IMMUTABLE AS $$
  SELECT CASE p_res
    WHEN 'FOOD'   THEN 6000 + p_level * 5000
    WHEN 'TIMBER' THEN 5600 + p_level * 4800
    WHEN 'STONE'  THEN 4600 + p_level * 4200
    WHEN 'GOLD'   THEN 3000 + p_level * 3000
    ELSE 0 END::bigint
$$;

-- Amount made at p_rate per hour since p_since (at most 8 hours).
CREATE OR REPLACE FUNCTION cf_made_since(p_rate bigint, p_since timestamptz) RETURNS bigint
LANGUAGE sql STABLE AS $$
  SELECT round(p_rate * LEAST(GREATEST(extract(epoch FROM now() - p_since), 0), 8 * 3600) / 3600.0)::bigint
$$;

CREATE OR REPLACE FUNCTION cf_accrue_player(p_id uuid) RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE
  p players; y numeric := 1;
  f bigint := 0; t bigint := 0; s bigint := 0; g bigint := 0;
BEGIN
  SELECT * INTO p FROM players WHERE id = p_id FOR UPDATE;
  IF NOT FOUND OR p.is_bot THEN RETURN; END IF;
  -- at most every 30 seconds, so rounding never eats production
  IF LEAST(p.harvest_food_at, p.harvest_timber_at, p.harvest_stone_at, p.harvest_gold_at) > now() - interval '30 seconds' THEN RETURN; END IF;
  IF p.alliance_id IS NOT NULL THEN
    SELECT 1 + tech_yield_level * 0.08 INTO y FROM alliances WHERE id = p.alliance_id;
    y := coalesce(y, 1);
  END IF;
  f := cf_made_since(round(cf_yield_base('FOOD',   p.farm_level)   * (y + cf_research_bonus(p.id, 'FOOD_YIELD')   / 100))::bigint, p.harvest_food_at);
  t := cf_made_since(round(cf_yield_base('TIMBER', p.lumber_level) * (y + cf_research_bonus(p.id, 'TIMBER_YIELD') / 100))::bigint, p.harvest_timber_at);
  s := cf_made_since(round(cf_yield_base('STONE',  p.quarry_level) * (y + cf_research_bonus(p.id, 'STONE_YIELD')  / 100))::bigint, p.harvest_stone_at);
  g := cf_made_since(round(cf_yield_base('GOLD',   p.mint_level)   * (y + cf_research_bonus(p.id, 'GOLD_YIELD')   / 100))::bigint, p.harvest_gold_at);
  UPDATE players SET
    food   = LEAST(food   + GREATEST(f, 0), 999999999),
    timber = LEAST(timber + GREATEST(t, 0), 999999999),
    stone  = LEAST(stone  + GREATEST(s, 0), 999999999),
    gold   = LEAST(gold   + GREATEST(g, 0), 999999999),
    harvest_food_at = now(), harvest_timber_at = now(), harvest_stone_at = now(), harvest_gold_at = now(),
    last_harvest_at = now()
  WHERE id = p.id;
END $$;
REVOKE ALL ON FUNCTION cf_accrue_player(uuid) FROM PUBLIC, anon, authenticated;
