-- ===== 35a: first-time tutorial =====
-- New lords get a short guided tour. Finishing it pays 5 hourglasses and 5,000 of each resource, once.

ALTER TABLE players ADD COLUMN IF NOT EXISTS tutorial_done boolean NOT NULL DEFAULT false;
-- Lords who have clearly played already don't need the tour.
UPDATE players SET tutorial_done = true WHERE keep_level >= 3 OR is_bot;

CREATE OR REPLACE FUNCTION complete_tutorial(p_skip boolean DEFAULT false) RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE p players := cf_me_for_update();
BEGIN
  IF p.tutorial_done THEN RAISE EXCEPTION 'The tutorial is already finished.'; END IF;
  UPDATE players SET tutorial_done = true,
    speedups = speedups + CASE WHEN p_skip THEN 0 ELSE 5 END,
    food   = food   + CASE WHEN p_skip THEN 0 ELSE 5000 END,
    timber = timber + CASE WHEN p_skip THEN 0 ELSE 5000 END,
    stone  = stone  + CASE WHEN p_skip THEN 0 ELSE 5000 END,
    gold   = gold   + CASE WHEN p_skip THEN 0 ELSE 5000 END
  WHERE id = p.id RETURNING * INTO p;
  RETURN p;
END $$;
REVOKE ALL ON FUNCTION complete_tutorial(boolean) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION complete_tutorial(boolean) TO authenticated;
