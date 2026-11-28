-- ===== Crownfall part 21: alliance upgrades =====
-- Ranks R1-R5, join requests, leader settings, pinned announcement, member stats,
-- alliance overview and rankings.

-- ===== 21a: new columns, join requests =====
ALTER TABLE players ADD COLUMN IF NOT EXISTS alliance_rank smallint NOT NULL DEFAULT 1 CHECK (alliance_rank BETWEEN 1 AND 3);
ALTER TABLE players ADD COLUMN IF NOT EXISTS alliance_joined_at timestamptz;
ALTER TABLE players ADD COLUMN IF NOT EXISTS last_seen_at timestamptz NOT NULL DEFAULT now();
ALTER TABLE players ADD COLUMN IF NOT EXISTS aid_given bigint NOT NULL DEFAULT 0;
ALTER TABLE players ADD COLUMN IF NOT EXISTS tech_given int NOT NULL DEFAULT 0;

ALTER TABLE alliances ADD COLUMN IF NOT EXISTS announcement text NOT NULL DEFAULT '' CHECK (char_length(announcement) <= 300);
ALTER TABLE alliances ADD COLUMN IF NOT EXISTS announcement_by text;
ALTER TABLE alliances ADD COLUMN IF NOT EXISTS announcement_at timestamptz;

UPDATE players SET alliance_joined_at = coalesce(alliance_joined_at, created_at) WHERE alliance_id IS NOT NULL;

-- Joining, leaving or switching alliance resets your rank and starts the "member since" clock.
CREATE OR REPLACE FUNCTION cf_alliance_join_trigger() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
  IF NEW.alliance_id IS DISTINCT FROM OLD.alliance_id THEN
    NEW.alliance_rank := 1;
    NEW.alliance_joined_at := CASE WHEN NEW.alliance_id IS NULL THEN NULL ELSE now() END;
  END IF;
  RETURN NEW;
END $$;
DROP TRIGGER IF EXISTS trg_alliance_join ON players;
CREATE TRIGGER trg_alliance_join BEFORE UPDATE OF alliance_id ON players
  FOR EACH ROW EXECUTE FUNCTION cf_alliance_join_trigger();

-- Every action a lord takes marks them as recently active (at most once a minute).
CREATE OR REPLACE FUNCTION cf_me_for_update() RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE v players;
BEGIN
  IF auth.uid() IS NULL THEN RAISE EXCEPTION 'Not signed in'; END IF;
  SELECT * INTO v FROM players WHERE id = auth.uid() FOR UPDATE;
  IF NOT FOUND THEN RAISE EXCEPTION 'No empire found. Restart the app.'; END IF;
  IF v.last_seen_at < now() - interval '1 minute' AND NOT v.is_bot THEN
    UPDATE players SET last_seen_at = now() WHERE id = v.id RETURNING * INTO v;
  END IF;
  RETURN v;
END $$;

CREATE TABLE IF NOT EXISTS alliance_applications (
  id          uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  alliance_id uuid NOT NULL REFERENCES alliances(id) ON DELETE CASCADE,
  player_id   uuid NOT NULL REFERENCES players(id) ON DELETE CASCADE,
  message     text NOT NULL DEFAULT '' CHECK (char_length(message) <= 200),
  status      text NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING','ACCEPTED','DECLINED','CANCELLED')),
  created_at  timestamptz NOT NULL DEFAULT now(),
  decided_by  text
);
CREATE UNIQUE INDEX IF NOT EXISTS uq_application_pending ON alliance_applications (alliance_id, player_id) WHERE status = 'PENDING';
CREATE INDEX IF NOT EXISTS idx_applications_alliance ON alliance_applications (alliance_id) WHERE status = 'PENDING';

ALTER TABLE alliance_applications ENABLE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS "read relevant applications" ON alliance_applications;
CREATE POLICY "read relevant applications" ON alliance_applications FOR SELECT TO authenticated
  USING (player_id = auth.uid()
         OR alliance_id = (SELECT alliance_id FROM players WHERE id = auth.uid()));
GRANT SELECT ON alliance_applications TO authenticated;

-- ===== 21b: leader settings, announcement, ranks, join requests =====

-- R5 = leader, R4 = officer, R3-R1 = members (rank set by leader/officers).
CREATE OR REPLACE FUNCTION cf_rank_of(p players) RETURNS int
LANGUAGE sql IMMUTABLE AS $$
  SELECT CASE p.alliance_role WHEN 'LEADER' THEN 5 WHEN 'OFFICER' THEN 4 WHEN 'MEMBER' THEN p.alliance_rank ELSE 0 END
$$;

CREATE OR REPLACE FUNCTION update_alliance(p_name text, p_motto text, p_crest text, p_open boolean)
RETURNS void LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE p players := cf_me_for_update(); a alliances; v_name text := btrim(coalesce(p_name, ''));
BEGIN
  IF p.alliance_role <> 'LEADER' THEN RAISE EXCEPTION 'Only the leader can change alliance settings.'; END IF;
  SELECT * INTO a FROM alliances WHERE id = p.alliance_id FOR UPDATE;
  IF char_length(v_name) NOT BETWEEN 3 AND 32 THEN RAISE EXCEPTION 'Names are 3 to 32 characters.'; END IF;
  IF EXISTS (SELECT 1 FROM alliances WHERE realm_id = a.realm_id AND lower(name) = lower(v_name) AND id <> a.id) THEN
    RAISE EXCEPTION 'Another alliance in this realm already uses that name.';
  END IF;
  IF p_crest NOT IN ('CRIMSON','GOLD','OBSIDIAN','EMERALD','ROYAL') THEN RAISE EXCEPTION 'Unknown crest colour.'; END IF;
  UPDATE alliances SET name = v_name, motto = left(btrim(coalesce(p_motto, '')), 120),
         crest_color = p_crest, open_join = coalesce(p_open, open_join)
   WHERE id = a.id;
  IF v_name <> a.name THEN
    PERFORM cf_system_message(a.id, format('%s renamed the alliance to %s.', p.username, v_name));
  END IF;
  IF coalesce(p_open, a.open_join) <> a.open_join THEN
    PERFORM cf_system_message(a.id, CASE WHEN p_open THEN 'The gates are open: anyone can now join.'
                                         ELSE 'The gates are closed: lords must now ask to join.' END);
  END IF;
END $$;

CREATE OR REPLACE FUNCTION set_announcement(p_text text)
RETURNS void LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE p players := cf_me_for_update(); v text := left(btrim(coalesce(p_text, '')), 300);
BEGIN
  IF cf_rank_of(p) < 4 THEN RAISE EXCEPTION 'Only R4 and R5 can pin announcements.'; END IF;
  UPDATE alliances SET announcement = v,
         announcement_by = CASE WHEN v = '' THEN NULL ELSE p.username END,
         announcement_at = CASE WHEN v = '' THEN NULL ELSE now() END
   WHERE id = p.alliance_id;
  IF v <> '' THEN PERFORM cf_system_message(p.alliance_id, p.username || ' pinned a new announcement.'); END IF;
END $$;

CREATE OR REPLACE FUNCTION set_member_rank(p_target uuid, p_rank int)
RETURNS void LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE p players := cf_me_for_update(); t players;
BEGIN
  IF cf_rank_of(p) < 4 THEN RAISE EXCEPTION 'Only R4 and R5 can set ranks.'; END IF;
  IF p_rank NOT BETWEEN 1 AND 3 THEN RAISE EXCEPTION 'Members can be R1 to R3. Use Promote for R4.'; END IF;
  SELECT * INTO t FROM players WHERE id = p_target AND alliance_id = p.alliance_id FOR UPDATE;
  IF NOT FOUND THEN RAISE EXCEPTION 'That lord is not in your alliance.'; END IF;
  IF t.alliance_role <> 'MEMBER' THEN RAISE EXCEPTION 'Only members (R1-R3) can be given a rank here.'; END IF;
  UPDATE players SET alliance_rank = p_rank WHERE id = t.id;
  IF p_rank > t.alliance_rank THEN
    PERFORM cf_system_message(p.alliance_id, format('%s was raised to R%s.', t.username, p_rank));
  END IF;
END $$;

CREATE OR REPLACE FUNCTION apply_to_alliance(p_alliance uuid, p_message text DEFAULT '')
RETURNS void LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE p players := cf_me_for_update(); a alliances;
BEGIN
  IF p.alliance_id IS NOT NULL THEN RAISE EXCEPTION 'You are already in an alliance.'; END IF;
  SELECT * INTO a FROM alliances WHERE id = p_alliance;
  IF NOT FOUND THEN RAISE EXCEPTION 'That alliance no longer exists.'; END IF;
  IF a.realm_id <> p.home_realm_id THEN RAISE EXCEPTION 'That alliance is in another realm.'; END IF;
  IF a.open_join THEN RAISE EXCEPTION 'This alliance is open. Just join!'; END IF;
  IF (SELECT count(*) FROM alliance_applications WHERE player_id = p.id AND status = 'PENDING') >= 3 THEN
    RAISE EXCEPTION 'You can have 3 requests waiting at once.';
  END IF;
  INSERT INTO alliance_applications (alliance_id, player_id, message)
  VALUES (a.id, p.id, left(btrim(coalesce(p_message, '')), 200))
  ON CONFLICT DO NOTHING;
  PERFORM cf_system_message(a.id, format('%s (power %s) asks to join. R4/R5 can answer in the Members tab.', p.username, p.power));
END $$;

CREATE OR REPLACE FUNCTION cancel_application(p_application uuid)
RETURNS void LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
BEGIN
  UPDATE alliance_applications SET status = 'CANCELLED'
   WHERE id = p_application AND player_id = auth.uid() AND status = 'PENDING';
END $$;

CREATE OR REPLACE FUNCTION respond_application(p_application uuid, p_accept boolean)
RETURNS void LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE p players := cf_me_for_update(); ap alliance_applications; t players; a alliances;
BEGIN
  IF cf_rank_of(p) < 4 THEN RAISE EXCEPTION 'Only R4 and R5 can answer join requests.'; END IF;
  SELECT * INTO ap FROM alliance_applications WHERE id = p_application AND status = 'PENDING' FOR UPDATE;
  IF NOT FOUND OR ap.alliance_id <> p.alliance_id THEN RAISE EXCEPTION 'That request has already been answered.'; END IF;
  IF NOT p_accept THEN
    UPDATE alliance_applications SET status = 'DECLINED', decided_by = p.username WHERE id = ap.id;
    RETURN;
  END IF;
  SELECT * INTO a FROM alliances WHERE id = ap.alliance_id FOR UPDATE;
  SELECT * INTO t FROM players WHERE id = ap.player_id FOR UPDATE;
  IF t.alliance_id IS NOT NULL THEN
    UPDATE alliance_applications SET status = 'CANCELLED' WHERE id = ap.id;
    RAISE EXCEPTION '% has already joined another alliance.', t.username;
  END IF;
  IF (SELECT count(*) FROM players WHERE alliance_id = a.id) >= 30 THEN
    RAISE EXCEPTION 'The alliance is full (30/30).';
  END IF;
  UPDATE players SET alliance_id = a.id, alliance_role = 'MEMBER' WHERE id = t.id;
  UPDATE alliance_applications SET status = 'ACCEPTED', decided_by = p.username WHERE id = ap.id;
  UPDATE alliance_applications SET status = 'CANCELLED' WHERE player_id = t.id AND status = 'PENDING';
  UPDATE alliance_invites SET status = 'EXPIRED' WHERE target_id = t.id AND status = 'PENDING';
  PERFORM cf_system_message(a.id, format('%s welcomed %s into [%s]!', p.username, t.username, a.tag));
END $$;

REVOKE ALL ON FUNCTION cf_rank_of(players) FROM PUBLIC, anon, authenticated;

-- ===== 21c: count each lord's aid and research for the member list =====

CREATE OR REPLACE FUNCTION donate_aid(p_request uuid)
RETURNS text LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE
  p players := cf_me_for_update();
  r aid_requests;
  v_have bigint;
  v_gift bigint;
  v_col text;
BEGIN
  SELECT * INTO r FROM aid_requests WHERE id = p_request FOR UPDATE;
  IF NOT FOUND OR r.status <> 'OPEN' THEN RAISE EXCEPTION 'That request is no longer open.'; END IF;
  IF r.alliance_id IS DISTINCT FROM p.alliance_id THEN RAISE EXCEPTION 'That request is from another alliance.'; END IF;
  IF r.requester_id = p.id THEN RAISE EXCEPTION 'You cannot donate to your own request.'; END IF;
  v_col := lower(r.resource_type);
  EXECUTE format('SELECT %I FROM players WHERE id = $1', v_col) INTO v_have USING p.id;
  v_gift := LEAST(250, r.requested_amount - r.fulfilled_amount, v_have);
  IF v_gift <= 0 THEN RAISE EXCEPTION 'You have no % to give.', v_col; END IF;
  EXECUTE format('UPDATE players SET %1$I = %1$I - $2, honor = honor + 45 WHERE id = $1', v_col) USING p.id, v_gift;
  UPDATE players SET aid_given = aid_given + v_gift WHERE id = p.id;
  EXECUTE format('UPDATE players SET %1$I = LEAST(%1$I + $2, 999999999) WHERE id = $1', v_col) USING r.requester_id, v_gift;
  UPDATE aid_requests SET
    fulfilled_amount = fulfilled_amount + v_gift,
    status = CASE WHEN fulfilled_amount + v_gift >= requested_amount THEN 'FULFILLED' ELSE status END,
    donor_ids = CASE WHEN p.id = ANY(donor_ids) THEN donor_ids ELSE donor_ids || p.id END
  WHERE id = r.id;
  UPDATE alliances SET tech_xp = tech_xp + 75 WHERE id = r.alliance_id;
  RETURN 'Sent ' || v_gift || ' ' || v_col || '. +45 Honor, +75 alliance Tech XP!';
END $$;

CREATE OR REPLACE FUNCTION contribute_alliance_tech(p_tech text)
RETURNS text LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE
  p players := cf_me_for_update();
  a alliances;
  v_col text;
  v_level int;
  v_xp bigint;
  v_need bigint;
BEGIN
  IF p.alliance_id IS NULL THEN RAISE EXCEPTION 'Join an alliance first.'; END IF;
  v_col := CASE p_tech
    WHEN 'MARCH_SPEED' THEN 'tech_march_level'
    WHEN 'RESOURCE_YIELD' THEN 'tech_yield_level'
    WHEN 'RALLY_ATTACK' THEN 'tech_attack_level'
    WHEN 'CITADEL_DEFENSE' THEN 'tech_defense_level'
    ELSE NULL END;
  IF v_col IS NULL THEN RAISE EXCEPTION 'Unknown alliance tech.'; END IF;
  IF p.gold < 150 THEN RAISE EXCEPTION 'Contributing costs 150 Gold.'; END IF;
  SELECT * INTO a FROM alliances WHERE id = p.alliance_id FOR UPDATE;
  EXECUTE format('SELECT %I FROM alliances WHERE id = $1', v_col) INTO v_level USING a.id;
  IF v_level >= 10 THEN RAISE EXCEPTION 'That tech is already at max level.'; END IF;
  UPDATE players SET gold = gold - 150, honor = honor + 20, tech_given = tech_given + 1 WHERE id = p.id;
  v_xp := a.tech_xp + 25;
  v_need := 100 + v_level * 50;
  IF v_xp >= v_need THEN
    EXECUTE format('UPDATE alliances SET %1$I = %1$I + 1, tech_xp = $2 WHERE id = $1', v_col) USING a.id, v_xp - v_need;
    PERFORM cf_system_message(a.id, p.username || ' completed research: ' || replace(initcap(replace(p_tech, '_', ' ')), '_', ' ') || ' level ' || (v_level + 1) || '!');
    RETURN 'Research complete! Level ' || (v_level + 1) || ' unlocked.';
  END IF;
  UPDATE alliances SET tech_xp = v_xp WHERE id = a.id;
  RETURN 'Contributed 150 Gold: ' || v_xp || '/' || v_need || ' Tech XP.';
END $$;

-- ===== 21d: overview, members and rankings =====

-- One alliance at a glance: strength, territory, dragon record, rank and the latest battles.
CREATE OR REPLACE FUNCTION alliance_overview(p_alliance uuid) RETURNS jsonb
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT jsonb_build_object(
    'id', a.id, 'name', a.name, 'tag', a.tag, 'motto', a.motto, 'crest', a.crest_color,
    'realm_id', a.realm_id, 'realm_name', (SELECT name FROM realms WHERE id = a.realm_id),
    'open_join', a.open_join, 'created_at', a.created_at,
    'announcement', a.announcement, 'announcement_by', a.announcement_by, 'announcement_at', a.announcement_at,
    'leader', (SELECT username FROM players WHERE id = a.leader_id),
    'members', (SELECT count(*) FROM players WHERE alliance_id = a.id),
    'power', (SELECT coalesce(sum(power), 0) FROM players WHERE alliance_id = a.id),
    'rank_global', (SELECT count(*) + 1 FROM alliances o WHERE o.total_power > a.total_power),
    'rank_realm', (SELECT count(*) + 1 FROM alliances o WHERE o.realm_id = a.realm_id AND o.total_power > a.total_power),
    'landmarks', coalesce((SELECT jsonb_agg(name ORDER BY name) FROM landmarks WHERE holder_alliance_id = a.id), '[]'::jsonb),
    'strongholds', (SELECT count(*) FROM strongholds WHERE alliance_id = a.id),
    'dragon_damage', (SELECT coalesce(sum(damage), 0) FROM dragon_damage WHERE alliance_id = a.id),
    'dragon_kills', (SELECT count(*) FROM dragons WHERE slain_by_alliance = a.id),
    'wins', (SELECT count(*) FROM battle_logs WHERE attacker_alliance_id = a.id AND victory AND battle_type <> 'GATHER'),
    'losses', (SELECT count(*) FROM battle_logs WHERE attacker_alliance_id = a.id AND NOT victory AND battle_type <> 'GATHER'),
    'tech', jsonb_build_object('march', a.tech_march_level, 'yield', a.tech_yield_level,
                               'attack', a.tech_attack_level, 'defense', a.tech_defense_level),
    'activity', coalesce((SELECT jsonb_agg(x ORDER BY (x->>'at') DESC) FROM (
        SELECT jsonb_build_object('at', b.created_at, 'type', b.battle_type, 'kind', b.defender_kind,
                 'attacker', b.attacker_name, 'defender', b.defender_name, 'victory', b.victory,
                 'ours_attacking', b.attacker_alliance_id = a.id) AS x
          FROM battle_logs b
         WHERE (b.attacker_alliance_id = a.id OR b.defender_alliance_id = a.id) AND b.battle_type <> 'GATHER'
         ORDER BY b.created_at DESC LIMIT 12) s), '[]'::jsonb)
  )
  FROM alliances a WHERE a.id = p_alliance
$$;

-- Everyone in the alliance with their rank, activity and what they've given.
CREATE OR REPLACE FUNCTION alliance_members(p_alliance uuid) RETURNS jsonb
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT coalesce(jsonb_agg(x ORDER BY (x->>'rank')::int DESC, (x->>'power')::bigint DESC), '[]'::jsonb) FROM (
    SELECT jsonb_build_object(
      'id', p.id, 'name', p.username, 'avatar', p.avatar, 'avatar_url', p.avatar_url,
      'role', p.alliance_role, 'rank', cf_rank_of(p), 'power', p.power, 'keep_level', p.keep_level,
      'is_bot', p.is_bot, 'last_seen_at', p.last_seen_at, 'joined_at', p.alliance_joined_at,
      'aid_given', p.aid_given, 'tech_given', p.tech_given,
      'rallies', (SELECT count(*) FROM rally_participants rp JOIN rallies r ON r.id = rp.rally_id
                   WHERE rp.player_id = p.id AND r.alliance_id = p_alliance),
      'dragon_damage', (SELECT coalesce(sum(damage), 0) FROM dragon_damage d
                         WHERE d.player_id = p.id AND d.alliance_id = p_alliance)
    ) AS x
    FROM players p WHERE p.alliance_id = p_alliance
  ) s
$$;

-- The top alliances, across every realm or just one.
CREATE OR REPLACE FUNCTION alliance_leaderboard(p_realm text DEFAULT NULL) RETURNS jsonb
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT coalesce(jsonb_agg(x ORDER BY (x->>'power')::bigint DESC), '[]'::jsonb) FROM (
    SELECT jsonb_build_object(
      'id', a.id, 'name', a.name, 'tag', a.tag, 'crest', a.crest_color, 'realm_id', a.realm_id,
      'realm_name', r.name, 'members', a.member_count, 'power', a.total_power, 'open_join', a.open_join,
      'landmarks', (SELECT count(*) FROM landmarks WHERE holder_alliance_id = a.id),
      'dragon_kills', (SELECT count(*) FROM dragons WHERE slain_by_alliance = a.id)
    ) AS x
    FROM alliances a JOIN realms r ON r.id = a.realm_id
    WHERE p_realm IS NULL OR a.realm_id = p_realm
    ORDER BY a.total_power DESC LIMIT 50
  ) s
$$;

GRANT EXECUTE ON FUNCTION alliance_overview(uuid), alliance_members(uuid), alliance_leaderboard(text) TO authenticated;
