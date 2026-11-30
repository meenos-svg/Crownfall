-- ===== 37a: Mail: private messages between lords, and system mail from the game =====

CREATE TABLE IF NOT EXISTS mail (
  id           uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  recipient_id uuid NOT NULL REFERENCES players(id) ON DELETE CASCADE,
  sender_id    uuid REFERENCES players(id) ON DELETE SET NULL,   -- NULL for system mail
  sender_name  text NOT NULL,
  recipient_name text NOT NULL DEFAULT '',
  kind         text NOT NULL DEFAULT 'PLAYER' CHECK (kind IN ('PLAYER','SYSTEM')),
  subject      text NOT NULL,
  body         text NOT NULL,
  read_at      timestamptz,
  deleted_by_recipient boolean NOT NULL DEFAULT false,
  created_at   timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS idx_mail_recipient ON mail (recipient_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_mail_sender ON mail (sender_id, created_at DESC);
ALTER TABLE mail ENABLE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS "read own mail" ON mail;
CREATE POLICY "read own mail" ON mail FOR SELECT TO authenticated
  USING ((recipient_id = auth.uid() AND NOT deleted_by_recipient) OR sender_id = auth.uid());
GRANT SELECT ON mail TO authenticated;

-- Game-sent mail (event prizes, titles, welcome...).
CREATE OR REPLACE FUNCTION cf_system_mail(p_player uuid, p_subject text, p_body text) RETURNS void
LANGUAGE sql SECURITY DEFINER SET search_path = public AS $$
  INSERT INTO mail (recipient_id, sender_name, kind, subject, body)
  SELECT p_player, 'Crownfall', 'SYSTEM', left(p_subject, 80), left(p_body, 2000)
   WHERE EXISTS (SELECT 1 FROM players WHERE id = p_player AND NOT is_bot)
$$;
REVOKE ALL ON FUNCTION cf_system_mail(uuid, text, text) FROM PUBLIC, anon, authenticated;

-- Send a private message to a lord by name. Up to 30 an hour.
CREATE OR REPLACE FUNCTION send_mail(p_to text, p_subject text, p_body text) RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE me players := cf_me_for_update(); t players;
BEGIN
  IF length(trim(coalesce(p_body, ''))) = 0 THEN RAISE EXCEPTION 'Write a message first.'; END IF;
  SELECT * INTO t FROM players WHERE lower(username) = lower(trim(p_to)) AND NOT is_bot LIMIT 1;
  IF NOT FOUND THEN RAISE EXCEPTION 'No lord named "%".', trim(p_to); END IF;
  IF t.id = me.id THEN RAISE EXCEPTION 'You cannot write to yourself.'; END IF;
  IF (SELECT count(*) FROM mail WHERE sender_id = me.id AND created_at > now() - interval '1 hour') >= 30 THEN
    RAISE EXCEPTION 'Your messengers are exhausted. Try again in a while.';
  END IF;
  INSERT INTO mail (recipient_id, recipient_name, sender_id, sender_name, kind, subject, body)
  VALUES (t.id, t.username, me.id, me.username, 'PLAYER',
          left(coalesce(nullif(trim(p_subject), ''), '(no subject)'), 80), left(trim(p_body), 2000));
END $$;

CREATE OR REPLACE FUNCTION mark_mail_read(p_id uuid) RETURNS void
LANGUAGE sql SECURITY DEFINER SET search_path = public AS $$
  UPDATE mail SET read_at = coalesce(read_at, now()) WHERE id = p_id AND recipient_id = auth.uid()
$$;

CREATE OR REPLACE FUNCTION delete_mail(p_id uuid) RETURNS void
LANGUAGE sql SECURITY DEFINER SET search_path = public AS $$
  UPDATE mail SET deleted_by_recipient = true WHERE id = p_id AND recipient_id = auth.uid()
$$;

REVOKE ALL ON FUNCTION send_mail(text, text, text), mark_mail_read(uuid), delete_mail(uuid) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION send_mail(text, text, text), mark_mail_read(uuid), delete_mail(uuid) TO authenticated;

-- Welcome letter for every lord now, and for each new lord.
CREATE OR REPLACE FUNCTION cf_welcome_mail() RETURNS trigger
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
BEGIN
  IF NOT NEW.is_bot THEN
    PERFORM cf_system_mail(NEW.id, 'Welcome to Crownfall',
      'Greetings, Lord ' || NEW.username || E'.\n\nYour citadel is yours to raise. Farms and mines fill your stores on their own; '
      || 'build, train your army, research at the Academy and join an alliance. Battle and scout reports arrive here in your Mail.'
      || E'\n\nMay your banners never fall.');
  END IF;
  RETURN NEW;
END $$;
DROP TRIGGER IF EXISTS trg_players_welcome ON players;
CREATE TRIGGER trg_players_welcome AFTER INSERT ON players FOR EACH ROW EXECUTE FUNCTION cf_welcome_mail();

INSERT INTO mail (recipient_id, sender_name, kind, subject, body)
SELECT p.id, 'Crownfall', 'SYSTEM', 'Your Mail has arrived',
  E'Lord ' || p.username || E', your citadel now has a Mail tab.\n\nPrivate messages from other lords, war reports, scout reports, '
  || 'alliance news and letters from the realm all gather here.'
  FROM players p WHERE NOT p.is_bot
   AND NOT EXISTS (SELECT 1 FROM mail m WHERE m.recipient_id = p.id AND m.subject = 'Your Mail has arrived');

-- ===== 37b: the game sends mail: event prizes and royal titles =====

CREATE OR REPLACE FUNCTION cf_pay_event_prizes() RETURNS int
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE ev text := cf_last_event_id(); r record; pz record; n int := 0;
BEGIN
  INSERT INTO event_payouts (event_id) VALUES (ev) ON CONFLICT DO NOTHING;
  IF NOT FOUND THEN RETURN 0; END IF;     -- already paid
  FOR r IN SELECT player_id, row_number() OVER (ORDER BY points DESC, updated_at) AS rk
             FROM event_scores WHERE event_id = ev AND points > 0 ORDER BY points DESC, updated_at LIMIT 10 LOOP
    pz := cf_event_prize(r.rk::int);
    UPDATE event_scores SET final_rank = r.rk WHERE event_id = ev AND player_id = r.player_id;
    UPDATE players SET speedups = speedups + pz.hourglasses, gold = LEAST(gold + pz.gold, 999999999), honor = honor + pz.honor
     WHERE id = r.player_id;
    PERFORM cf_system_mail(r.player_id, format('Weekly event: you finished #%s', r.rk),
      format(E'Congratulations! You placed #%s in last week''s event.\n\nYour prize has been added to your stores:\n%s hourglasses, %s gold and %s honor.',
             r.rk, pz.hourglasses, pz.gold, pz.honor));
    n := n + 1;
  END LOOP;
  RETURN n;
END $$;
REVOKE ALL ON FUNCTION cf_pay_event_prizes() FROM PUBLIC, anon, authenticated;

CREATE OR REPLACE FUNCTION grant_title(p_title text, p_name text) RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE me players := cf_me_for_update(); t players; ka uuid; nm text;
BEGIN
  IF cf_realm_king(me.home_realm_id) IS DISTINCT FROM me.id THEN
    RAISE EXCEPTION 'Only the King, the leader of the alliance holding the Ancient Throne, grants titles.';
  END IF;
  IF p_title NOT IN ('MARSHAL','WARDEN','ARCHITECT','TRAITOR','FOOL','TAXED') THEN RAISE EXCEPTION 'Unknown title %', p_title; END IF;
  SELECT * INTO t FROM players WHERE lower(username) = lower(trim(p_name)) AND home_realm_id = me.home_realm_id AND NOT is_bot;
  IF NOT FOUND THEN RAISE EXCEPTION 'No lord named "%" lives in this realm.', p_name; END IF;
  SELECT holder_alliance_id INTO ka FROM landmarks WHERE id = me.home_realm_id || ':shrine';
  DELETE FROM royal_titles WHERE player_id = t.id OR (realm_id = me.home_realm_id AND title = p_title);
  INSERT INTO royal_titles (realm_id, title, player_id, granted_by, alliance_id) VALUES (me.home_realm_id, p_title, t.id, me.id, ka);
  nm := CASE p_title WHEN 'MARSHAL' THEN 'Grand Marshal' WHEN 'WARDEN' THEN 'High Warden' WHEN 'ARCHITECT' THEN 'Royal Architect'
                     WHEN 'TRAITOR' THEN 'Exiled Traitor' WHEN 'FOOL' THEN 'Branded Fool' ELSE 'Taxed Vassal' END;
  IF t.alliance_id IS NOT NULL THEN
    PERFORM cf_system_message(t.alliance_id, left(format('King %s named %s the realm''s %s.', me.username, t.username, nm), 300));
  END IF;
  PERFORM cf_system_mail(t.id, format('You are now the %s', nm),
    format(E'King %s has named you the realm''s %s.\n\nThe title lasts while their alliance holds the Ancient Throne. See the Royal Court for its effect.', me.username, nm));
END $$;
