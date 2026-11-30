-- ===== 42: speed up a marching army with hourglasses =====
-- FAST (-25% of the time left) costs 1 hourglass, FASTER (-50%) costs 2.

CREATE OR REPLACE FUNCTION speedup_march(p_march uuid, p_pace text) RETURNS timestamptz
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE me players := cf_me_for_update(); m marches; cost int; cut numeric; t timestamptz;
BEGIN
  IF p_pace = 'FAST' THEN cost := 1; cut := 0.25;
  ELSIF p_pace = 'FASTER' THEN cost := 2; cut := 0.50;
  ELSE RAISE EXCEPTION 'Choose FAST or FASTER.'; END IF;
  SELECT * INTO m FROM marches WHERE id = p_march AND player_id = me.id AND status = 'MARCHING' FOR UPDATE;
  IF NOT FOUND THEN RAISE EXCEPTION 'That army is not on the march.'; END IF;
  IF m.arrives_at <= now() THEN RAISE EXCEPTION 'Your army has already arrived.'; END IF;
  IF me.speedups < cost THEN RAISE EXCEPTION 'You need % hourglass(es).', cost; END IF;
  t := now() + (m.arrives_at - now()) * (1 - cut);
  UPDATE players SET speedups = speedups - cost WHERE id = me.id;
  UPDATE marches SET arrives_at = GREATEST(t, departed_at) WHERE id = m.id;
  RETURN t;
END $$;
REVOKE ALL ON FUNCTION speedup_march(uuid, text) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION speedup_march(uuid, text) TO authenticated;
