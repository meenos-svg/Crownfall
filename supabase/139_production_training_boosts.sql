-- Part 139: Production Boost and Training Boost items.
--
--   PROD_BOOST_1D / PROD_BOOST_7D    +25% estate production (food, timber, stone, gold) for 1 / 7 days
--   TRAIN_BOOST_1D / TRAIN_BOOST_7D  +30% troop training speed for 1 / 7 days
--
-- Gems 400 / 2,000 (production) and 600 / 3,000 (training); the 1-day ones also cost Honor Coins in the
-- Alliance Store. Using one while it runs adds its time on top. Both can be bought into the bag.
-- The boost sits on top of the stat ceilings (part 65), so a lord at the training-speed cap still gets it.
--
-- Run after part 138.

ALTER TABLE players ADD COLUMN IF NOT EXISTS prod_boost_until  timestamptz;
ALTER TABLE players ADD COLUMN IF NOT EXISTS train_boost_until timestamptz;

CREATE OR REPLACE FUNCTION cf_boost_pct(p_player uuid, p_kind text) RETURNS numeric
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT CASE p_kind
    WHEN 'prod'  THEN CASE WHEN prod_boost_until  > now() THEN 25 ELSE 0 END
    WHEN 'train' THEN CASE WHEN train_boost_until > now() THEN 30 ELSE 0 END
    ELSE 0 END
  FROM players WHERE id = p_player
$$;

-- The boosts ride on top of the ceilings.
CREATE OR REPLACE FUNCTION cf_research_bonus(p_player uuid, p_key text) RETURNS numeric
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT CASE p_key
    WHEN 'MASONRY' THEN LEAST(b + cf_atech(p_player, 'construction_speed_pct'), cf_cap('build_speed'))
    WHEN 'DRILL_DOCTRINE' THEN LEAST(b, cf_cap('train_speed')) + coalesce(cf_boost_pct(p_player, 'train'), 0)
    WHEN 'CARTOGRAPHY' THEN b + coalesce((SELECT (cf_hero_bonus(p)->>'march_speed')::numeric FROM players p WHERE p.id = p_player), 0)
    WHEN 'FOOD_YIELD' THEN b + coalesce(cf_boost_pct(p_player, 'prod'), 0)
    WHEN 'TIMBER_YIELD' THEN b + coalesce(cf_boost_pct(p_player, 'prod'), 0)
    WHEN 'STONE_YIELD' THEN b + coalesce(cf_boost_pct(p_player, 'prod'), 0)
    WHEN 'GOLD_YIELD' THEN b + coalesce(cf_boost_pct(p_player, 'prod'), 0)
    ELSE b END
  FROM (SELECT cf_research_bonus_raw(p_player, p_key) AS b) x
$$;

-- Prices
DO $$
DECLARE src text;
BEGIN
  src := pg_get_functiondef('cf_gem_price'::regproc);
  IF position('PROD_BOOST_1D' IN src) = 0 THEN
    src := regexp_replace(src, 'WHEN ''TALENT_RESET'' THEN 1000', 'WHEN ''TALENT_RESET'' THEN 1000 WHEN ''PROD_BOOST_1D'' THEN 400 WHEN ''PROD_BOOST_7D'' THEN 2000 WHEN ''TRAIN_BOOST_1D'' THEN 600 WHEN ''TRAIN_BOOST_7D'' THEN 3000');
    IF position('PROD_BOOST_1D' IN src) = 0 THEN RAISE EXCEPTION 'part 139: TALENT_RESET price not found in cf_gem_price'; END IF;
    EXECUTE src;
  END IF;
  src := pg_get_functiondef('cf_honor_price'::regproc);
  IF position('PROD_BOOST_1D' IN src) = 0 THEN
    src := regexp_replace(src, 'WHEN ''TALENT_RESET'' THEN 40000', 'WHEN ''TALENT_RESET'' THEN 40000 WHEN ''PROD_BOOST_1D'' THEN 20000 WHEN ''TRAIN_BOOST_1D'' THEN 30000');
    IF position('PROD_BOOST_1D' IN src) = 0 THEN RAISE EXCEPTION 'part 139: TALENT_RESET price not found in cf_honor_price'; END IF;
    EXECUTE src;
  END IF;
END $$;

-- Using one: production is settled first so the boost never counts backwards.
DO $$
DECLARE src text;
BEGIN
  src := pg_get_functiondef('gem_shop_buy(text,jsonb,text)'::regprocedure);
  IF position('PROD_BOOST_' IN src) > 0 THEN RETURN; END IF;
  src := regexp_replace(src, 'WHEN it = ''RATION_SEAL'' THEN',
    'WHEN it LIKE ''PROD_BOOST_%'' THEN PERFORM cf_accrue_player(me.id); '
    || 'UPDATE players SET prod_boost_until = GREATEST(coalesce(prod_boost_until, now()), now()) + CASE WHEN it LIKE ''%_7D'' THEN interval ''7 days'' ELSE interval ''1 day'' END WHERE id = me.id; '
    || 'WHEN it LIKE ''TRAIN_BOOST_%'' THEN '
    || 'UPDATE players SET train_boost_until = GREATEST(coalesce(train_boost_until, now()), now()) + CASE WHEN it LIKE ''%_7D'' THEN interval ''7 days'' ELSE interval ''1 day'' END WHERE id = me.id; '
    || 'WHEN it = ''RATION_SEAL'' THEN');
  IF position('PROD_BOOST_' IN src) = 0 THEN RAISE EXCEPTION 'part 139: RATION_SEAL branch not found in gem_shop_buy'; END IF;
  EXECUTE src;
END $$;
