-- Part 119: Fast / Faster Pace work for everyone. Run after part 118.
-- Before, both cost 60-minute speed-ups (1 or 2), so lords without them saw greyed-out buttons.
-- Now each pace pays with the first thing you have:
--   Fast Pace (25% off the time left):   a Fast Pace item, a 25% March Recall item, one 60m speed-up, or 150 Gems
--   Faster Pace (50% off the time left): a Faster Pace item, two 60m speed-ups, or 300 Gems
-- p_pay forces one way ('ITEM', 'SPEEDUP' or 'GEMS'); NULL picks in that order.

DROP FUNCTION IF EXISTS speedup_march(uuid, text);
CREATE OR REPLACE FUNCTION speedup_march(p_march uuid, p_pace text, p_pay text DEFAULT NULL) RETURNS timestamptz
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE me players := cf_me_for_update(); m marches; cut numeric; hg int; gems int; t timestamptz; it text; pay text := upper(coalesce(p_pay, ''));
BEGIN
  IF p_pace = 'FAST' THEN cut := 0.25; hg := 1; gems := 150;
  ELSIF p_pace = 'FASTER' THEN cut := 0.50; hg := 2; gems := 300;
  ELSE RAISE EXCEPTION 'Choose FAST or FASTER.'; END IF;
  SELECT * INTO m FROM marches WHERE id = p_march AND player_id = me.id AND status = 'MARCHING' FOR UPDATE;
  IF NOT FOUND THEN RAISE EXCEPTION 'That army is not on the march.'; END IF;
  IF m.arrives_at <= now() THEN RAISE EXCEPTION 'Your army has already arrived.'; END IF;

  -- an item in the bag
  IF pay IN ('', 'ITEM') THEN
    it := CASE WHEN p_pace = 'FASTER' THEN
            CASE WHEN coalesce((me.items->>'FASTER_PACE')::int, 0) > 0 THEN 'FASTER_PACE' END
          ELSE CASE WHEN coalesce((me.items->>'FAST_PACE')::int, 0) > 0 THEN 'FAST_PACE'
                    WHEN coalesce((me.items->>'MARCH_RECALL')::int, 0) > 0 THEN 'MARCH_RECALL' END END;
    IF it IS NOT NULL THEN
      UPDATE players SET items = items || jsonb_build_object(it, (items->>it)::int - 1) WHERE id = me.id;
    ELSIF pay = 'ITEM' THEN RAISE EXCEPTION 'You have no % item.', CASE WHEN p_pace = 'FASTER' THEN 'Faster Pace' ELSE 'Fast Pace' END;
    END IF;
  END IF;
  -- 60-minute speed-ups
  IF it IS NULL AND pay IN ('', 'SPEEDUP') THEN
    IF me.speedups >= hg THEN
      UPDATE players SET speedups = speedups - hg WHERE id = me.id; it := 'SPEEDUP';
    ELSIF pay = 'SPEEDUP' THEN RAISE EXCEPTION 'You need % 60m speed-up(s).', hg;
    END IF;
  END IF;
  -- Gems
  IF it IS NULL THEN
    IF me.gems < gems THEN RAISE EXCEPTION 'Not enough Gems: this costs %.', gems; END IF;
    PERFORM cf_spend_gems(me.id, gems);
  END IF;

  t := now() + (m.arrives_at - now()) * (1 - cut);
  UPDATE marches SET arrives_at = GREATEST(t, departed_at) WHERE id = m.id;
  RETURN t;
END $$;
REVOKE ALL ON FUNCTION speedup_march(uuid, text, text) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION speedup_march(uuid, text, text) TO authenticated;
