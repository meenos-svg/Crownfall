-- Part 125: teleports that work, and moving to another realm. Run after part 124.
-- Territory teleport looked in a 3 x 3 square patch round a stronghold (mostly the stronghold itself), so it
-- nearly always said "No open ground found". Random teleport now searches the whole outer ring properly.
-- Territory teleport lands 2-8 squares from one of your alliance's strongholds, or near your leader (or another
-- member) when the alliance has no stronghold.
-- Realm Passage: move your castle to another realm. Free once while your Castle is level 6 or lower, then
-- 2,000 Gems (or a Realm Passage item). Everything must be home; you leave your alliance (a leader hands it to the
-- next officer, or it disbands if they were alone); 7 days between moves; an 8-hour shield on arrival.

ALTER TABLE players ADD COLUMN IF NOT EXISTS realm_moved_at timestamptz;
ALTER TABLE players ADD COLUMN IF NOT EXISTS realm_free_used boolean NOT NULL DEFAULT false;

-- An open castle spot (in map units) whose square is within p_rmin..p_rmax squares of square (p_cx, p_cy).
-- NULL when none turns up.
CREATE OR REPLACE FUNCTION cf_castle_spot_near(p_realm text, p_me uuid, p_cx int, p_cy int, p_rmin int, p_rmax int,
                                               OUT x int, OUT y int)
LANGUAGE plpgsql VOLATILE SECURITY DEFINER SET search_path = public AS $$
DECLARE i int; a numeric; r numeric; sx int; sy int;
BEGIN
  FOR i IN 1..160 LOOP
    a := random() * 2 * pi(); r := p_rmin + random() * (p_rmax - p_rmin);
    sx := round(p_cx + r * cos(a)); sy := round(p_cy + r * sin(a));
    CONTINUE WHEN sx < 6 OR sy < 6 OR sx > 293 OR sy > 293;
    IF cf_castle_spot_ok(p_realm, p_me, sx * 14 + 7, sy * 14 + 7) THEN x := sx * 14 + 7; y := sy * 14 + 7; RETURN; END IF;
  END LOOP;
END $$;
REVOKE ALL ON FUNCTION cf_castle_spot_near(text, uuid, int, int, int, int) FROM PUBLIC, anon, authenticated;

-- A random open castle spot in the outer zones (1 and 2) of a realm, in map units. NULL when none turns up.
CREATE OR REPLACE FUNCTION cf_castle_spot_outer(p_realm text, p_me uuid, OUT x int, OUT y int)
LANGUAGE plpgsql VOLATILE SECURITY DEFINER SET search_path = public AS $$
DECLARE i int; sx int; sy int;
BEGIN
  FOR i IN 1..400 LOOP
    sx := 6 + floor(random() * 288)::int; sy := 6 + floor(random() * 288)::int;
    CONTINUE WHEN cf_zone(sx * 6 + 3, sy * 6 + 3) NOT IN (1, 2);
    IF cf_castle_spot_ok(p_realm, p_me, sx * 14 + 7, sy * 14 + 7) THEN x := sx * 14 + 7; y := sy * 14 + 7; RETURN; END IF;
  END LOOP;
END $$;
REVOKE ALL ON FUNCTION cf_castle_spot_outer(text, uuid) FROM PUBLIC, anon, authenticated;

CREATE OR REPLACE FUNCTION cf_teleport(me players, p_kind text, p_x int, p_y int) RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE s record; x int; y int; sh record; anchor record;
BEGIN
  IF NOT cf_all_home(me.id) THEN RAISE EXCEPTION 'Bring every march, garrison and reinforcement home before you teleport.'; END IF;
  IF p_kind = 'PRECISE' THEN
    IF p_x IS NULL OR p_y IS NULL THEN RAISE EXCEPTION 'Pick the square to land on.'; END IF;
    IF me.keep_level < cf_zone_pass(cf_zone(cf_tile_of(p_x), cf_tile_of(p_y))) THEN   -- zone pass (part 76)
      RAISE EXCEPTION 'Zone % needs Castle level % to teleport into.', cf_zone(cf_tile_of(p_x), cf_tile_of(p_y)),
        cf_zone_pass(cf_zone(cf_tile_of(p_x), cf_tile_of(p_y)));
    END IF;
    IF NOT cf_castle_spot_ok(me.home_realm_id, me.id, p_x, p_y) THEN
      RAISE EXCEPTION 'You can''t land there: pick open ground away from water, lava, mountains, other castles and the Black Soil.';
    END IF;
    x := p_x; y := p_y;
  ELSIF p_kind = 'RANDOM' THEN
    s := cf_castle_spot_outer(me.home_realm_id, me.id);
    x := s.x; y := s.y;
  ELSE   -- TERRITORY: by a stronghold, else by the leader or another member
    IF me.alliance_id IS NULL THEN RAISE EXCEPTION 'Join an alliance first.'; END IF;
    FOR sh IN SELECT pos_x, pos_y FROM strongholds WHERE alliance_id = me.alliance_id AND home_realm_id = me.home_realm_id
               ORDER BY random() LOOP
      s := cf_castle_spot_near(me.home_realm_id, me.id, sh.pos_x / 14, sh.pos_y / 14, 2, 8);
      x := s.x; y := s.y;
      EXIT WHEN x IS NOT NULL;
    END LOOP;
    IF x IS NULL THEN
      FOR anchor IN SELECT pos_x, pos_y FROM players
                     WHERE alliance_id = me.alliance_id AND home_realm_id = me.home_realm_id AND id <> me.id
                     ORDER BY (alliance_role = 'LEADER') DESC, (alliance_role = 'OFFICER') DESC, random() LIMIT 5 LOOP
        s := cf_castle_spot_near(me.home_realm_id, me.id, anchor.pos_x / 14, anchor.pos_y / 14, 2, 8);
        x := s.x; y := s.y;
        EXIT WHEN x IS NOT NULL;
      END LOOP;
    END IF;
    IF x IS NULL AND NOT EXISTS (SELECT 1 FROM players WHERE alliance_id = me.alliance_id AND home_realm_id = me.home_realm_id AND id <> me.id)
       AND NOT EXISTS (SELECT 1 FROM strongholds WHERE alliance_id = me.alliance_id AND home_realm_id = me.home_realm_id) THEN
      RAISE EXCEPTION 'Your alliance has no stronghold or other lords in this realm to teleport to.';
    END IF;
  END IF;
  IF x IS NULL THEN RAISE EXCEPTION 'No open ground found nearby. Try again.'; END IF;
  UPDATE players SET pos_x = x, pos_y = y WHERE id = me.id;
END $$;

-- ===== Realm Passage =====
CREATE OR REPLACE FUNCTION migrate_realm(p_realm text, p_pay text DEFAULT 'GEMS') RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE me players := cf_me_for_update(); target realms; s record; heir players; n int; old_realm text := me.home_realm_id;
        free boolean; pay text := upper(coalesce(p_pay, 'GEMS')); a alliances;
BEGIN
  SELECT * INTO target FROM realms WHERE id = p_realm;
  IF NOT FOUND THEN RAISE EXCEPTION 'That realm doesn''t exist.'; END IF;
  IF p_realm = me.home_realm_id THEN RAISE EXCEPTION 'You already live in %.', target.name; END IF;
  IF me.realm_moved_at > now() - interval '7 days' THEN
    RAISE EXCEPTION 'You can move realms again in %.',
      CASE WHEN me.realm_moved_at + interval '7 days' - now() > interval '1 day'
           THEN extract(day FROM me.realm_moved_at + interval '7 days' - now())::int || ' days'
           ELSE ceil(extract(epoch FROM me.realm_moved_at + interval '7 days' - now()) / 3600)::int || ' hours' END;
  END IF;
  IF NOT cf_all_home(me.id) THEN RAISE EXCEPTION 'Bring every march, garrison and reinforcement home first.'; END IF;
  IF EXISTS (SELECT 1 FROM camps WHERE player_id = me.id) THEN RAISE EXCEPTION 'Bring your camp home first.'; END IF;
  IF EXISTS (SELECT 1 FROM castle_reinforcements WHERE host_id = me.id) THEN
    RAISE EXCEPTION 'Send home the troops reinforcing your castle first.';
  END IF;
  IF EXISTS (SELECT 1 FROM throne_reigns WHERE king_id = me.id AND (until IS NULL OR until > now())) THEN
    RAISE EXCEPTION 'A reigning sovereign can''t leave the realm.';
  END IF;

  -- where to land
  s := cf_castle_spot_outer(p_realm, me.id);
  IF s.x IS NULL THEN RAISE EXCEPTION 'No open ground found in %. Try again.', target.name; END IF;

  -- the price
  free := me.keep_level <= 6 AND NOT me.realm_free_used;
  IF NOT free THEN
    IF pay = 'ITEM' THEN
      IF coalesce((me.items->>'REALM_PASSAGE')::int, 0) < 1 THEN RAISE EXCEPTION 'You have no Realm Passage.'; END IF;
      UPDATE players SET items = items || jsonb_build_object('REALM_PASSAGE', (items->>'REALM_PASSAGE')::int - 1) WHERE id = me.id;
    ELSE
      PERFORM cf_spend_gems(me.id, 2000);
    END IF;
  END IF;

  -- leave the alliance (alliances live in one realm)
  IF me.alliance_id IS NOT NULL THEN
    SELECT * INTO a FROM alliances WHERE id = me.alliance_id FOR UPDATE;
    SELECT count(*) INTO n FROM players WHERE alliance_id = me.alliance_id AND id <> me.id;
    UPDATE players SET alliance_id = NULL, alliance_role = 'NONE' WHERE id = me.id;
    IF me.alliance_role = 'LEADER' THEN
      IF n = 0 THEN
        DELETE FROM alliances WHERE id = a.id;
      ELSE
        SELECT * INTO heir FROM players WHERE alliance_id = a.id
         ORDER BY (alliance_role = 'OFFICER') DESC, alliance_rank DESC NULLS LAST, power DESC LIMIT 1 FOR UPDATE;
        UPDATE players SET alliance_role = 'LEADER' WHERE id = heir.id;
        UPDATE alliances SET leader_id = heir.id WHERE id = a.id;
        PERFORM cf_system_message(a.id, format('%s left for %s. %s now leads the alliance.', me.username, target.name, heir.username));
      END IF;
    ELSE
      PERFORM cf_system_message(a.id, format('%s left for %s.', me.username, target.name));
    END IF;
  END IF;
  UPDATE alliance_invites SET status = 'EXPIRED' WHERE target_id = me.id AND status = 'PENDING';
  DELETE FROM alliance_applications WHERE player_id = me.id AND status = 'PENDING';
  DELETE FROM royal_titles WHERE player_id = me.id AND realm_id = old_realm;
  UPDATE arena_teams SET realm_id = p_realm WHERE player_id = me.id;

  UPDATE players SET home_realm_id = p_realm, pos_x = s.x, pos_y = s.y, active_visit_realm_id = NULL,
         realm_moved_at = now(), realm_free_used = realm_free_used OR free
   WHERE id = me.id;
  PERFORM cf_apply_shield(me.id, 8);
  PERFORM cf_system_mail(me.id, format('Welcome to %s', target.name),
    format('Your castle now stands in %s. An 8-hour shield guards your arrival. Find a new alliance from the Alliance tab.', target.name));
  SELECT * INTO me FROM players WHERE id = me.id;
  RETURN me;
END $$;
REVOKE ALL ON FUNCTION migrate_realm(text, text) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION migrate_realm(text, text) TO authenticated;
