-- ===== 48: stackable Peace Shields =====
-- Pick 8 hours, 24 hours or 3 days. Each one adds on top of the shield you already have,
-- up to 30 days in total. Attacking anyone still drops your whole shield.
--   8 hours  10,000 Gold     24 hours  25,000 Gold     3 days  3 hourglasses

CREATE OR REPLACE FUNCTION activate_shield(p_hours int) RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE
  p players := cf_me_for_update();
  v_gold bigint := 0; v_glass int := 0;
  v_from timestamptz; v_end timestamptz;
BEGIN
  CASE p_hours
    WHEN 8  THEN v_gold := 10000;
    WHEN 24 THEN v_gold := 25000;
    WHEN 72 THEN v_glass := 3;
    ELSE RAISE EXCEPTION 'Choose an 8-hour, 24-hour or 3-day shield.';
  END CASE;
  v_from := GREATEST(coalesce(p.shield_until, now()), now());
  v_end := v_from + make_interval(hours => p_hours);
  IF v_end > now() + interval '30 days' THEN
    RAISE EXCEPTION 'Shields stack up to 30 days. You have % left.', to_char(v_from - now(), 'DD"d" HH24"h"');
  END IF;
  IF p.gold < v_gold THEN RAISE EXCEPTION 'Need % Gold for this shield.', v_gold; END IF;
  IF p.speedups < v_glass THEN RAISE EXCEPTION 'Need % hourglasses for this shield.', v_glass; END IF;
  UPDATE players SET gold = gold - v_gold, speedups = speedups - v_glass, shield_until = v_end
   WHERE id = p.id RETURNING * INTO p;
  RETURN p;
END $$;
REVOKE ALL ON FUNCTION activate_shield(int) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION activate_shield(int) TO authenticated;

-- Older app versions: an 8-hour shield.
CREATE OR REPLACE FUNCTION activate_peace_shield() RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
BEGIN
  RETURN activate_shield(8);
END $$;
