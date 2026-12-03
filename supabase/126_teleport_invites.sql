-- Part 126: alliance teleport invites. Run after part 125.
-- An R4/R5 (officer or leader) taps an open spot on the map and invites a member of their alliance to it.
-- The member gets a mail and a banner on the map; accepting moves their castle there for free (to the nearest
-- open spot within 3 squares). An invite lasts 24 hours; a newer invite from the alliance replaces an older one.

CREATE TABLE IF NOT EXISTS teleport_invites (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  alliance_id uuid NOT NULL REFERENCES alliances(id) ON DELETE CASCADE,
  inviter_id uuid NOT NULL REFERENCES players(id) ON DELETE CASCADE,
  target_id uuid NOT NULL REFERENCES players(id) ON DELETE CASCADE,
  realm_id text NOT NULL,
  sq_x int NOT NULL,
  sq_y int NOT NULL,
  created_at timestamptz NOT NULL DEFAULT now(),
  expires_at timestamptz NOT NULL DEFAULT now() + interval '24 hours'
);
CREATE UNIQUE INDEX IF NOT EXISTS teleport_invites_target_alliance ON teleport_invites (target_id, alliance_id);
ALTER TABLE teleport_invites ENABLE ROW LEVEL SECURITY;   -- read through the functions below only

CREATE OR REPLACE FUNCTION send_teleport_invite(p_target uuid, p_x int, p_y int) RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE me players := cf_me_for_update(); t players;
BEGIN
  IF me.alliance_id IS NULL OR me.alliance_role NOT IN ('LEADER', 'OFFICER') THEN
    RAISE EXCEPTION 'Only R4 and R5 can send teleport invites.';
  END IF;
  IF p_x IS NULL OR p_y IS NULL OR p_x NOT BETWEEN 6 AND 293 OR p_y NOT BETWEEN 6 AND 293 THEN
    RAISE EXCEPTION 'Pick a spot on the map.';
  END IF;
  SELECT * INTO t FROM players WHERE id = p_target;
  IF NOT FOUND OR t.alliance_id IS DISTINCT FROM me.alliance_id OR t.id = me.id THEN
    RAISE EXCEPTION 'Invite another member of your alliance.';
  END IF;
  IF t.home_realm_id <> me.home_realm_id THEN RAISE EXCEPTION '% lives in another realm.', t.username; END IF;
  IF NOT cf_is_land(me.home_realm_id, p_x, p_y) THEN RAISE EXCEPTION 'That spot is water, lava or rock.'; END IF;
  INSERT INTO teleport_invites (alliance_id, inviter_id, target_id, realm_id, sq_x, sq_y)
  VALUES (me.alliance_id, me.id, t.id, me.home_realm_id, p_x, p_y)
  ON CONFLICT (target_id, alliance_id) DO UPDATE
    SET inviter_id = EXCLUDED.inviter_id, realm_id = EXCLUDED.realm_id, sq_x = EXCLUDED.sq_x, sq_y = EXCLUDED.sq_y,
        created_at = now(), expires_at = now() + interval '24 hours';
  PERFORM cf_system_mail(t.id, 'Teleport invite',
    format('%s invites you to move your castle to X:%s Y:%s. Accept from the banner on the Realm map within 24 hours: the move is free.',
           me.username, p_x, p_y));
END $$;

CREATE OR REPLACE FUNCTION my_teleport_invites() RETURNS jsonb
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT coalesce(jsonb_agg(jsonb_build_object('id', i.id, 'inviter', p.username, 'x', i.sq_x, 'y', i.sq_y,
           'expires_at', i.expires_at) ORDER BY i.created_at DESC), '[]'::jsonb)
    FROM teleport_invites i JOIN players p ON p.id = i.inviter_id JOIN players me ON me.id = i.target_id
   WHERE i.target_id = auth.uid() AND i.expires_at > now() AND i.alliance_id = me.alliance_id AND i.realm_id = me.home_realm_id
$$;

CREATE OR REPLACE FUNCTION answer_teleport_invite(p_invite uuid, p_accept boolean) RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE me players := cf_me_for_update(); inv teleport_invites; s record; x int; y int;
BEGIN
  SELECT * INTO inv FROM teleport_invites WHERE id = p_invite AND target_id = me.id FOR UPDATE;
  IF NOT FOUND OR inv.expires_at <= now() THEN RAISE EXCEPTION 'That invite has expired.'; END IF;
  IF NOT coalesce(p_accept, false) THEN
    DELETE FROM teleport_invites WHERE id = inv.id;
    RETURN me;
  END IF;
  IF inv.alliance_id IS DISTINCT FROM me.alliance_id OR inv.realm_id <> me.home_realm_id THEN
    DELETE FROM teleport_invites WHERE id = inv.id;
    RAISE EXCEPTION 'That invite is from an alliance or realm you are no longer in.';
  END IF;
  IF NOT cf_all_home(me.id) THEN RAISE EXCEPTION 'Bring every march, garrison and reinforcement home before you teleport.'; END IF;
  IF cf_castle_spot_ok(me.home_realm_id, me.id, inv.sq_x * 14 + 7, inv.sq_y * 14 + 7) THEN
    x := inv.sq_x * 14 + 7; y := inv.sq_y * 14 + 7;
  ELSE
    s := cf_castle_spot_near(me.home_realm_id, me.id, inv.sq_x, inv.sq_y, 1, 3);
    x := s.x; y := s.y;
  END IF;
  IF x IS NULL THEN RAISE EXCEPTION 'That spot is taken now. Ask for a new invite.'; END IF;
  UPDATE players SET pos_x = x, pos_y = y WHERE id = me.id RETURNING * INTO me;
  DELETE FROM teleport_invites WHERE id = inv.id;
  RETURN me;
END $$;

REVOKE ALL ON FUNCTION send_teleport_invite(uuid, int, int), my_teleport_invites(), answer_teleport_invite(uuid, boolean) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION send_teleport_invite(uuid, int, int), my_teleport_invites(), answer_teleport_invite(uuid, boolean) TO authenticated;
