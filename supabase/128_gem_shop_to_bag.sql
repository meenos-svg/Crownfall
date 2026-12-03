-- Part 128: buy Gem Shop items into the bag to use later (testers expected a shield bought
-- in the shop to show up in the bag). Speed-ups already go to the bag through gem_shop_buy.
-- Using an item from the bag is unchanged: gem_shop_buy(item, arg, 'ITEM').

CREATE OR REPLACE FUNCTION gem_shop_stock(p_item text, p_count int DEFAULT 1) RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE me players := cf_me_for_update(); it text := upper(coalesce(p_item, ''));
        n int := LEAST(GREATEST(coalesce(p_count, 1), 1), 100); price bigint;
BEGIN
  IF it LIKE 'SPEEDUP_%' OR it ~ '^(BUILD|RESEARCH|TRAIN|HEAL)_SPEEDUP_' THEN
    RAISE EXCEPTION 'Speed-ups go to your bag when you buy them.';
  END IF;
  IF it IN ('VIP_100', 'VIP_1000') THEN RAISE EXCEPTION 'VIP points are added when you buy them.'; END IF;
  price := cf_gem_price(it)::bigint * n;
  IF price IS NULL THEN RAISE EXCEPTION 'The Gem shop doesn''t sell %.', p_item; END IF;
  IF me.gems < price THEN RAISE EXCEPTION 'Not enough Gems: this costs %.', to_char(price, 'FM999,999,999'); END IF;
  PERFORM cf_spend_gems(me.id, price::int);
  UPDATE players SET items = items || jsonb_build_object(it, coalesce((items->>it)::int, 0) + n) WHERE id = me.id;
  SELECT * INTO me FROM players WHERE id = me.id;
  RETURN me;
END $$;
REVOKE ALL ON FUNCTION gem_shop_stock(text, int) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION gem_shop_stock(text, int) TO authenticated;

SELECT 'part 128 ok' AS done;
