-- Part 140: alliance turf sized for the 300 x 300 realm.
--
-- The realm grew to 300 squares (1,800 tiles) in parts 96-97, but turf kept its old size: a stronghold or
-- banner claimed only 9 x 9 tiles (1.5 squares), and plant_banner refused anything past tile 595 as "too
-- close to the edge". So banners couldn't be planted in most of the realm, and the Alliance Mine was refused
-- anywhere but on the stronghold's own square, though the map draws 13 x 13 squares of turf round it.
--
-- Now, in map squares:
--   stronghold  claims 13 x 13 (6 each way), the same land the map draws
--   banner      claims  5 x  5 (2 each way); a new banner must touch your land once you hold any
--   rival land  may not overlap: banners 5+ squares from rival banners, 9+ from rival strongholds;
--               new strongholds 13+ squares apart
-- cf_turf_owner is the one check behind the mine, the +15% turf output, turf gathering and the trap buff.
--
-- Run after part 139.

CREATE OR REPLACE FUNCTION cf_turf_owner(p_realm text, p_x numeric, p_y numeric) RETURNS uuid
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT a FROM (
    SELECT alliance_id AS a, GREATEST(abs(floor(pos_x / 14.0) - floor(p_x / 14.0)), abs(floor(pos_y / 14.0) - floor(p_y / 14.0))) AS d
      FROM strongholds WHERE home_realm_id = p_realm
       AND abs(floor(pos_x / 14.0) - floor(p_x / 14.0)) <= 6 AND abs(floor(pos_y / 14.0) - floor(p_y / 14.0)) <= 6
    UNION ALL
    SELECT alliance_id, GREATEST(abs(floor(gx / 6.0) - floor(p_x / 14.0)), abs(floor(gy / 6.0) - floor(p_y / 14.0)))
      FROM alliance_banners WHERE realm_id = p_realm
       AND abs(floor(gx / 6.0) - floor(p_x / 14.0)) <= 2 AND abs(floor(gy / 6.0) - floor(p_y / 14.0)) <= 2
  ) x ORDER BY d LIMIT 1
$$;

CREATE OR REPLACE FUNCTION plant_banner(p_x integer, p_y integer) RETURNS jsonb
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE me players := cf_me_for_update(); sx int := floor(p_x / 14.0); sy int := floor(p_y / 14.0); n int;
BEGIN
  IF me.alliance_id IS NULL OR me.alliance_role NOT IN ('LEADER', 'OFFICER') THEN RAISE EXCEPTION 'Only officers and the leader plant banners.'; END IF;
  IF sx NOT BETWEEN 2 AND 297 OR sy NOT BETWEEN 2 AND 297 THEN RAISE EXCEPTION 'Too close to the edge of the realm.'; END IF;
  IF cf_in_black_soil(p_x, p_y) THEN RAISE EXCEPTION 'The Black Soil can''t be claimed.'; END IF;
  SELECT count(*) INTO n FROM alliance_banners WHERE alliance_id = me.alliance_id;
  IF n >= cf_banner_cap(me.alliance_id) THEN
    RAISE EXCEPTION 'Your alliance has all % banners up (Banner Expansion adds more).', cf_banner_cap(me.alliance_id);
  END IF;
  -- rival land may not overlap
  IF EXISTS (SELECT 1 FROM alliance_banners b WHERE b.realm_id = me.home_realm_id AND b.alliance_id <> me.alliance_id
               AND abs(floor(b.gx / 6.0) - sx) <= 4 AND abs(floor(b.gy / 6.0) - sy) <= 4)
     OR EXISTS (SELECT 1 FROM strongholds s WHERE s.home_realm_id = me.home_realm_id AND s.alliance_id <> me.alliance_id
               AND abs(floor(s.pos_x / 14.0) - sx) <= 8 AND abs(floor(s.pos_y / 14.0) - sy) <= 8) THEN
    RAISE EXCEPTION 'Another alliance holds land there.';
  END IF;
  IF EXISTS (SELECT 1 FROM alliance_banners b WHERE b.alliance_id = me.alliance_id
               AND abs(floor(b.gx / 6.0) - sx) <= 2 AND abs(floor(b.gy / 6.0) - sy) <= 2) THEN
    RAISE EXCEPTION 'One of your banners already claims that spot: plant further out.';
  END IF;
  -- once the alliance holds land in this realm, a new banner must touch it
  IF (EXISTS (SELECT 1 FROM alliance_banners WHERE alliance_id = me.alliance_id AND realm_id = me.home_realm_id)
      OR EXISTS (SELECT 1 FROM strongholds WHERE alliance_id = me.alliance_id AND home_realm_id = me.home_realm_id))
     AND NOT EXISTS (SELECT 1 FROM alliance_banners b WHERE b.alliance_id = me.alliance_id AND b.realm_id = me.home_realm_id
               AND abs(floor(b.gx / 6.0) - sx) <= 5 AND abs(floor(b.gy / 6.0) - sy) <= 5)
     AND NOT EXISTS (SELECT 1 FROM strongholds s WHERE s.alliance_id = me.alliance_id AND s.home_realm_id = me.home_realm_id
               AND abs(floor(s.pos_x / 14.0) - sx) <= 9 AND abs(floor(s.pos_y / 14.0) - sy) <= 9) THEN
    RAISE EXCEPTION 'A banner must touch your alliance''s land.';
  END IF;
  IF me.stone < 25000 THEN RAISE EXCEPTION 'A banner costs 25,000 Stone.'; END IF;
  UPDATE players SET stone = stone - 25000 WHERE id = me.id;
  INSERT INTO alliance_banners (alliance_id, realm_id, gx, gy, placed_by) VALUES (me.alliance_id, me.home_realm_id, sx * 6 + 3, sy * 6 + 3, me.id);
  PERFORM cf_system_message(me.alliance_id, format('%s planted a banner at (%s, %s).', me.username, sx, sy));
  RETURN jsonb_build_object('banners', n + 1, 'cap', cf_banner_cap(me.alliance_id));
END $$;

-- New strongholds far enough apart that their 13 x 13 land never overlaps.
DO $$
DECLARE src text;
BEGIN
  src := pg_get_functiondef('found_stronghold(integer,integer,text)'::regprocedure);
  IF position('p_y, 2)) < 13)' IN src) > 0 THEN RETURN; END IF;
  src := replace(src, 'p_y, 2)) < 8)', 'p_y, 2)) < 13)');
  IF position('p_y, 2)) < 13)' IN src) = 0 THEN RAISE EXCEPTION 'part 140: stronghold spacing check not found in found_stronghold'; END IF;
  EXECUTE src;
END $$;
