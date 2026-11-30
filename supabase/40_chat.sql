-- ===== 40a: Chat: World and Kingdom channels, private rooms with many lords =====

CREATE TABLE IF NOT EXISTS chat_rooms (
  id         uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  name       text NOT NULL CHECK (char_length(name) BETWEEN 1 AND 40),
  owner_id   uuid REFERENCES players(id) ON DELETE SET NULL,
  created_at timestamptz NOT NULL DEFAULT now()
);
CREATE TABLE IF NOT EXISTS chat_room_members (
  room_id   uuid NOT NULL REFERENCES chat_rooms(id) ON DELETE CASCADE,
  player_id uuid NOT NULL REFERENCES players(id) ON DELETE CASCADE,
  joined_at timestamptz NOT NULL DEFAULT now(),
  last_read_at timestamptz NOT NULL DEFAULT now(),
  PRIMARY KEY (room_id, player_id)
);
CREATE INDEX IF NOT EXISTS idx_room_members_player ON chat_room_members (player_id);

CREATE TABLE IF NOT EXISTS chat_messages (
  id            uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  channel       text NOT NULL CHECK (channel IN ('WORLD','REALM','ROOM')),
  realm_id      text,
  room_id       uuid REFERENCES chat_rooms(id) ON DELETE CASCADE,
  sender_id     uuid REFERENCES players(id) ON DELETE SET NULL,
  sender_name   text NOT NULL,
  sender_tag    text,
  sender_avatar text,
  sender_vip    int NOT NULL DEFAULT 0,
  kind          text NOT NULL DEFAULT 'CHAT' CHECK (kind IN ('CHAT','SYSTEM')),
  body          text NOT NULL CHECK (char_length(body) BETWEEN 1 AND 300),
  created_at    timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS idx_chat_world ON chat_messages (channel, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_chat_realm ON chat_messages (realm_id, created_at DESC) WHERE channel = 'REALM';
CREATE INDEX IF NOT EXISTS idx_chat_room  ON chat_messages (room_id, created_at DESC) WHERE channel = 'ROOM';

CREATE OR REPLACE FUNCTION cf_in_room(p_room uuid) RETURNS boolean
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT EXISTS (SELECT 1 FROM chat_room_members WHERE room_id = p_room AND player_id = auth.uid())
$$;

ALTER TABLE chat_rooms ENABLE ROW LEVEL SECURITY;
ALTER TABLE chat_room_members ENABLE ROW LEVEL SECURITY;
ALTER TABLE chat_messages ENABLE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS "rooms I'm in" ON chat_rooms;
CREATE POLICY "rooms I'm in" ON chat_rooms FOR SELECT TO authenticated USING (cf_in_room(id));
DROP POLICY IF EXISTS "members of my rooms" ON chat_room_members;
CREATE POLICY "members of my rooms" ON chat_room_members FOR SELECT TO authenticated USING (cf_in_room(room_id));
DROP POLICY IF EXISTS "chat I can see" ON chat_messages;
CREATE POLICY "chat I can see" ON chat_messages FOR SELECT TO authenticated USING (
  channel = 'WORLD'
  OR (channel = 'REALM' AND realm_id = (SELECT home_realm_id FROM players WHERE id = auth.uid()))
  OR (channel = 'ROOM' AND cf_in_room(room_id)));
GRANT SELECT ON chat_rooms, chat_room_members, chat_messages TO authenticated;

-- Post to WORLD, REALM (your home realm) or ROOM (p_room). 12 messages a minute.
CREATE OR REPLACE FUNCTION send_chat(p_channel text, p_body text, p_room uuid DEFAULT NULL) RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE me players := cf_me_for_update(); b text := left(trim(coalesce(p_body, '')), 300); tag text;
BEGIN
  IF b = '' THEN RAISE EXCEPTION 'Write something first.'; END IF;
  IF p_channel NOT IN ('WORLD','REALM','ROOM') THEN RAISE EXCEPTION 'Unknown chat channel.'; END IF;
  IF p_channel = 'ROOM' AND NOT cf_in_room(p_room) THEN RAISE EXCEPTION 'You are not in that chat room.'; END IF;
  IF (SELECT count(*) FROM chat_messages WHERE sender_id = me.id AND created_at > now() - interval '1 minute') >= 12 THEN
    RAISE EXCEPTION 'Slow down, my lord: too many messages this minute.';
  END IF;
  SELECT a.tag INTO tag FROM alliances a WHERE a.id = me.alliance_id;
  INSERT INTO chat_messages (channel, realm_id, room_id, sender_id, sender_name, sender_tag, sender_avatar, sender_vip, body)
  VALUES (p_channel, CASE WHEN p_channel = 'REALM' THEN me.home_realm_id END, CASE WHEN p_channel = 'ROOM' THEN p_room END,
          me.id, me.username, tag, me.avatar, cf_vip_level(me.vip_points), b);
  IF p_channel = 'ROOM' THEN
    UPDATE chat_room_members SET last_read_at = now() WHERE room_id = p_room AND player_id = me.id;
  END IF;
END $$;

CREATE OR REPLACE FUNCTION cf_room_note(p_room uuid, p_text text) RETURNS void
LANGUAGE sql SECURITY DEFINER SET search_path = public AS $$
  INSERT INTO chat_messages (channel, room_id, sender_name, kind, body) VALUES ('ROOM', p_room, 'Crownfall', 'SYSTEM', left(p_text, 300))
$$;
REVOKE ALL ON FUNCTION cf_room_note(uuid, text) FROM PUBLIC, anon, authenticated;

-- Add lords to a room by name (skips unknown names, bots, and lords who blocked you). Up to 30 per room.
CREATE OR REPLACE FUNCTION cf_room_add(p_room uuid, me players, p_names text[]) RETURNS text[]
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE n text; t players; added text[] := '{}';
BEGIN
  FOREACH n IN ARRAY coalesce(p_names, '{}') LOOP
    SELECT * INTO t FROM players WHERE lower(username) = lower(trim(n)) AND NOT is_bot LIMIT 1;
    CONTINUE WHEN NOT FOUND OR t.id = me.id;
    CONTINUE WHEN EXISTS (SELECT 1 FROM chat_blocks WHERE player_id = t.id AND blocked_id = me.id);
    CONTINUE WHEN (SELECT count(*) FROM chat_room_members WHERE room_id = p_room) >= 30;
    INSERT INTO chat_room_members (room_id, player_id) VALUES (p_room, t.id) ON CONFLICT DO NOTHING;
    IF FOUND THEN added := added || t.username; END IF;
  END LOOP;
  RETURN added;
END $$;
REVOKE ALL ON FUNCTION cf_room_add(uuid, players, text[]) FROM PUBLIC, anon, authenticated;

CREATE TABLE IF NOT EXISTS chat_blocks (
  player_id  uuid NOT NULL REFERENCES players(id) ON DELETE CASCADE,
  blocked_id uuid NOT NULL REFERENCES players(id) ON DELETE CASCADE,
  created_at timestamptz NOT NULL DEFAULT now(),
  PRIMARY KEY (player_id, blocked_id)
);
ALTER TABLE chat_blocks ENABLE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS "my blocks" ON chat_blocks;
CREATE POLICY "my blocks" ON chat_blocks FOR SELECT TO authenticated USING (player_id = auth.uid());
GRANT SELECT ON chat_blocks TO authenticated;

CREATE OR REPLACE FUNCTION create_chat_room(p_name text, p_members text[]) RETURNS uuid
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE me players := cf_me_for_update(); r uuid; added text[];
BEGIN
  IF (SELECT count(*) FROM chat_rooms WHERE owner_id = me.id AND created_at > now() - interval '1 hour') >= 5 THEN
    RAISE EXCEPTION 'You have opened enough chat rooms for now.';
  END IF;
  INSERT INTO chat_rooms (name, owner_id) VALUES (left(coalesce(nullif(trim(p_name), ''), me.username || '''s room'), 40), me.id) RETURNING id INTO r;
  INSERT INTO chat_room_members (room_id, player_id) VALUES (r, me.id);
  added := cf_room_add(r, me, p_members);
  PERFORM cf_room_note(r, me.username || ' opened the room' ||
    CASE WHEN cardinality(added) > 0 THEN ' with ' || array_to_string(added, ', ') ELSE '' END || '.');
  RETURN r;
END $$;

CREATE OR REPLACE FUNCTION add_chat_members(p_room uuid, p_members text[]) RETURNS int
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE me players := cf_me_for_update(); added text[];
BEGIN
  IF NOT cf_in_room(p_room) THEN RAISE EXCEPTION 'You are not in that chat room.'; END IF;
  added := cf_room_add(p_room, me, p_members);
  IF cardinality(added) = 0 THEN RAISE EXCEPTION 'No one was added (check the names).'; END IF;
  PERFORM cf_room_note(p_room, me.username || ' added ' || array_to_string(added, ', ') || '.');
  RETURN cardinality(added);
END $$;

CREATE OR REPLACE FUNCTION leave_chat_room(p_room uuid) RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE me players := cf_me_for_update();
BEGIN
  DELETE FROM chat_room_members WHERE room_id = p_room AND player_id = me.id;
  IF NOT EXISTS (SELECT 1 FROM chat_room_members WHERE room_id = p_room) THEN
    DELETE FROM chat_rooms WHERE id = p_room;
  ELSE
    PERFORM cf_room_note(p_room, me.username || ' left the room.');
  END IF;
END $$;

-- Rooms I'm in: name, members, last message and unread count.
CREATE OR REPLACE FUNCTION my_chat_rooms() RETURNS jsonb
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT coalesce(jsonb_agg(x ORDER BY x->>'last_at' DESC NULLS LAST), '[]'::jsonb) FROM (
    SELECT jsonb_build_object(
      'id', r.id, 'name', r.name, 'owner_id', r.owner_id,
      'members', (SELECT jsonb_agg(jsonb_build_object('id', p.id, 'username', p.username, 'avatar', p.avatar) ORDER BY p.username)
                    FROM chat_room_members mm JOIN players p ON p.id = mm.player_id WHERE mm.room_id = r.id),
      'last_body', (SELECT sender_name || ': ' || body FROM chat_messages WHERE room_id = r.id ORDER BY created_at DESC LIMIT 1),
      'last_at',   (SELECT max(created_at) FROM chat_messages WHERE room_id = r.id),
      'unread',    (SELECT count(*) FROM chat_messages c WHERE c.room_id = r.id AND c.created_at > m.last_read_at
                      AND c.sender_id IS DISTINCT FROM auth.uid())) AS x
      FROM chat_room_members m JOIN chat_rooms r ON r.id = m.room_id
     WHERE m.player_id = auth.uid()) q
$$;

CREATE OR REPLACE FUNCTION read_chat_room(p_room uuid) RETURNS void
LANGUAGE sql SECURITY DEFINER SET search_path = public AS $$
  UPDATE chat_room_members SET last_read_at = now() WHERE room_id = p_room AND player_id = auth.uid()
$$;

REVOKE ALL ON FUNCTION send_chat(text, text, uuid), create_chat_room(text, text[]), add_chat_members(uuid, text[]),
  leave_chat_room(uuid), my_chat_rooms(), read_chat_room(uuid) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION send_chat(text, text, uuid), create_chat_room(text, text[]), add_chat_members(uuid, text[]),
  leave_chat_room(uuid), my_chat_rooms(), read_chat_room(uuid) TO authenticated;

-- ===== 40b: Friends and blocking =====

CREATE TABLE IF NOT EXISTS friends (
  player_id  uuid NOT NULL REFERENCES players(id) ON DELETE CASCADE,   -- who asked
  friend_id  uuid NOT NULL REFERENCES players(id) ON DELETE CASCADE,   -- who was asked
  status     text NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING','ACCEPTED')),
  created_at timestamptz NOT NULL DEFAULT now(),
  PRIMARY KEY (player_id, friend_id)
);
ALTER TABLE friends ENABLE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS "my friendships" ON friends;
CREATE POLICY "my friendships" ON friends FOR SELECT TO authenticated USING (player_id = auth.uid() OR friend_id = auth.uid());
GRANT SELECT ON friends TO authenticated;

CREATE OR REPLACE FUNCTION friend_request(p_name text) RETURNS text
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE me players := cf_me_for_update(); t players;
BEGIN
  SELECT * INTO t FROM players WHERE lower(username) = lower(trim(p_name)) AND NOT is_bot LIMIT 1;
  IF NOT FOUND THEN RAISE EXCEPTION 'No lord named "%".', trim(p_name); END IF;
  IF t.id = me.id THEN RAISE EXCEPTION 'You are already your own best friend.'; END IF;
  IF EXISTS (SELECT 1 FROM chat_blocks WHERE player_id = t.id AND blocked_id = me.id) THEN
    RAISE EXCEPTION '% is not taking friend requests.', t.username;
  END IF;
  -- they already asked me: accept
  IF EXISTS (SELECT 1 FROM friends WHERE player_id = t.id AND friend_id = me.id) THEN
    UPDATE friends SET status = 'ACCEPTED' WHERE player_id = t.id AND friend_id = me.id;
    RETURN 'You and ' || t.username || ' are now friends.';
  END IF;
  IF EXISTS (SELECT 1 FROM friends WHERE player_id = me.id AND friend_id = t.id) THEN
    RETURN 'Request to ' || t.username || ' already sent.';
  END IF;
  IF (SELECT count(*) FROM friends WHERE player_id = me.id OR friend_id = me.id) >= 200 THEN
    RAISE EXCEPTION 'Your friends list is full.';
  END IF;
  INSERT INTO friends (player_id, friend_id) VALUES (me.id, t.id);
  RETURN 'Friend request sent to ' || t.username || '.';
END $$;

CREATE OR REPLACE FUNCTION respond_friend(p_from uuid, p_accept boolean) RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
BEGIN
  IF p_accept THEN
    UPDATE friends SET status = 'ACCEPTED' WHERE player_id = p_from AND friend_id = auth.uid() AND status = 'PENDING';
  ELSE
    DELETE FROM friends WHERE player_id = p_from AND friend_id = auth.uid() AND status = 'PENDING';
  END IF;
END $$;

CREATE OR REPLACE FUNCTION remove_friend(p_other uuid) RETURNS void
LANGUAGE sql SECURITY DEFINER SET search_path = public AS $$
  DELETE FROM friends WHERE (player_id = auth.uid() AND friend_id = p_other) OR (player_id = p_other AND friend_id = auth.uid())
$$;

CREATE OR REPLACE FUNCTION block_user(p_name text) RETURNS text
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE me players := cf_me_for_update(); t players;
BEGIN
  SELECT * INTO t FROM players WHERE lower(username) = lower(trim(p_name)) LIMIT 1;
  IF NOT FOUND THEN RAISE EXCEPTION 'No lord named "%".', trim(p_name); END IF;
  IF t.id = me.id THEN RAISE EXCEPTION 'You cannot block yourself.'; END IF;
  INSERT INTO chat_blocks (player_id, blocked_id) VALUES (me.id, t.id) ON CONFLICT DO NOTHING;
  DELETE FROM friends WHERE (player_id = me.id AND friend_id = t.id) OR (player_id = t.id AND friend_id = me.id);
  RETURN t.username || ' is blocked. You will not see their messages.';
END $$;

CREATE OR REPLACE FUNCTION unblock_user(p_other uuid) RETURNS void
LANGUAGE sql SECURITY DEFINER SET search_path = public AS $$
  DELETE FROM chat_blocks WHERE player_id = auth.uid() AND blocked_id = p_other
$$;

-- Friends (accepted), requests to me, requests I sent, and lords I blocked, with names and avatars.
CREATE OR REPLACE FUNCTION my_social() RETURNS jsonb
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT jsonb_build_object(
    'friends', coalesce((SELECT jsonb_agg(jsonb_build_object('id', p.id, 'username', p.username, 'avatar', p.avatar,
                   'power', p.power, 'last_seen_at', p.last_seen_at) ORDER BY p.username)
                 FROM friends f JOIN players p ON p.id = CASE WHEN f.player_id = auth.uid() THEN f.friend_id ELSE f.player_id END
                WHERE f.status = 'ACCEPTED' AND (f.player_id = auth.uid() OR f.friend_id = auth.uid())), '[]'::jsonb),
    'incoming', coalesce((SELECT jsonb_agg(jsonb_build_object('id', p.id, 'username', p.username, 'avatar', p.avatar, 'power', p.power))
                 FROM friends f JOIN players p ON p.id = f.player_id
                WHERE f.status = 'PENDING' AND f.friend_id = auth.uid()), '[]'::jsonb),
    'outgoing', coalesce((SELECT jsonb_agg(jsonb_build_object('id', p.id, 'username', p.username, 'avatar', p.avatar, 'power', p.power))
                 FROM friends f JOIN players p ON p.id = f.friend_id
                WHERE f.status = 'PENDING' AND f.player_id = auth.uid()), '[]'::jsonb),
    'blocked', coalesce((SELECT jsonb_agg(jsonb_build_object('id', p.id, 'username', p.username, 'avatar', p.avatar, 'power', p.power))
                 FROM chat_blocks b JOIN players p ON p.id = b.blocked_id WHERE b.player_id = auth.uid()), '[]'::jsonb))
$$;

REVOKE ALL ON FUNCTION friend_request(text), respond_friend(uuid, boolean), remove_friend(uuid), block_user(text),
  unblock_user(uuid), my_social() FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION friend_request(text), respond_friend(uuid, boolean), remove_friend(uuid), block_user(text),
  unblock_user(uuid), my_social() TO authenticated;
