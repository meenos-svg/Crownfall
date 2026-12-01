-- ===== 60: the Sovereign Throne War, the four Elemental Turrets, Black Soil, royal titles and decrees =====
-- Every realm's centre (map 700, 700) holds the Sovereign Citadel; the Fire, Frost, Storm and Obsidian Turrets
-- stand at (675|725, 675|725). The 40 x 40 Black Soil around the Citadel (680..720) halves march speed for the
-- stretch inside it and allows no Peace Shields.
-- War windows: first on server day 21, then every 2 weeks, Saturday 18:00 UTC, for 6 hours. Only then can the
-- Citadel and Turrets be attacked. The first alliance to hold the Citadel 3 cumulative hours wins (or the longest
-- holder when the window closes); its leader is crowned High Sovereign for 14 days.
-- The Citadel garrison holds up to 1,000,000 troops and fights with its captain's (first garrison lord's) stats.
-- Citadel battles: of the fallen, 75% go to hospital, 15% to the Sanctuary, 10% die.
-- Each Turret held by another alliance fires every 60 s at the Citadel's garrison: 3% casualties a bolt.
-- Titles (1 h cooldown each), set by the High Sovereign:
--   High Sovereign (self) +15% ATK/DEF/HP, +25,000 march   Queen (ally) +10% DEF/HP, +15% production
--   Grand Marshal (ally) +12% ATK, +10% rally capacity     Prime Architect (anyone) +15% build, +10% production
--   High Scholar (anyone) +15% research speed               Master of Arms (anyone) +15% training speed
--   Court Jester (rival) -8% training, -5% march speed      Branded Traitor (rival) -8% ATK, -10% gathering
-- Server Decree (once a week, 24 h, whole server): Builder's +15% build & research, Harvest +25% gathering,
-- Mobilization +15% training.

ALTER TABLE realms ADD COLUMN IF NOT EXISTS opened_at timestamptz;
UPDATE realms r SET opened_at = coalesce((SELECT min(created_at) FROM players p WHERE p.home_realm_id = r.id), now()) WHERE opened_at IS NULL;
ALTER TABLE realms ALTER COLUMN opened_at SET DEFAULT now();

ALTER TABLE landmarks DROP CONSTRAINT IF EXISTS landmarks_kind_check;
ALTER TABLE landmarks ADD CONSTRAINT landmarks_kind_check CHECK (kind IN ('MINE','QUARRY','LUMBER','FARM','SHRINE','CITADEL','TURRET'));

INSERT INTO landmarks (id, realm_id, name, kind, resource, map_x, map_y, yield_per_hour, guardian_power)
SELECT r.id || ':' || l.slug, r.id, l.name, l.kind, NULL, l.x, l.y, 0, l.guard
  FROM realms r
 CROSS JOIN (VALUES
   ('citadel',  'Sovereign Citadel', 'CITADEL', 50, 50, 250000),
   ('fire',     'Fire Turret',       'TURRET',  48, 48, 60000),
   ('frost',    'Frost Turret',      'TURRET',  52, 48, 60000),
   ('storm',    'Storm Turret',      'TURRET',  48, 52, 60000),
   ('obsidian', 'Obsidian Turret',   'TURRET',  52, 52, 60000)
 ) AS l(slug, name, kind, x, y, guard)
ON CONFLICT (id) DO UPDATE SET name = EXCLUDED.name, kind = EXCLUDED.kind, map_x = EXCLUDED.map_x, map_y = EXCLUDED.map_y,
  guardian_power = EXCLUDED.guardian_power;
-- the old Ancient Throne is a plain shrine again
UPDATE landmarks SET name = 'Ancient Shrine' WHERE id LIKE '%:shrine';

-- ===== 60a: the war calendar =====
CREATE TABLE IF NOT EXISTS throne_wars (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  realm_id text NOT NULL REFERENCES realms(id) ON DELETE CASCADE,
  starts_at timestamptz NOT NULL,
  ends_at timestamptz NOT NULL,
  holder_alliance_id uuid,
  hold_since timestamptz,
  holds jsonb NOT NULL DEFAULT '{}'::jsonb,         -- alliance id -> seconds held
  bolt_at timestamptz,
  winner_alliance_id uuid,
  status text NOT NULL DEFAULT 'SCHEDULED' CHECK (status IN ('SCHEDULED', 'ACTIVE', 'DONE')),
  UNIQUE (realm_id, starts_at)
);
ALTER TABLE throne_wars ENABLE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS "read throne wars" ON throne_wars;
CREATE POLICY "read throne wars" ON throne_wars FOR SELECT TO authenticated USING (true);
GRANT SELECT ON throne_wars TO authenticated;

CREATE TABLE IF NOT EXISTS throne_reigns (
  realm_id text NOT NULL REFERENCES realms(id) ON DELETE CASCADE,
  king_id uuid REFERENCES players(id) ON DELETE SET NULL,
  alliance_id uuid,
  crowned_at timestamptz NOT NULL DEFAULT now(),
  until timestamptz NOT NULL,
  decree_at timestamptz
);
CREATE INDEX IF NOT EXISTS throne_reigns_realm ON throne_reigns (realm_id, until DESC);
ALTER TABLE throne_reigns ENABLE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS "read reigns" ON throne_reigns;
CREATE POLICY "read reigns" ON throne_reigns FOR SELECT TO authenticated USING (true);
GRANT SELECT ON throne_reigns TO authenticated;

CREATE TABLE IF NOT EXISTS server_decrees (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  kind text NOT NULL CHECK (kind IN ('BUILDER', 'HARVEST', 'MOBILIZATION')),
  realm_id text,
  issued_by uuid,
  until timestamptz NOT NULL,
  created_at timestamptz NOT NULL DEFAULT now()
);
ALTER TABLE server_decrees ENABLE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS "read decrees" ON server_decrees;
CREATE POLICY "read decrees" ON server_decrees FOR SELECT TO authenticated USING (true);
GRANT SELECT ON server_decrees TO authenticated;

-- The first Saturday 18:00 UTC on or after server day 21, then every 14 days.
CREATE OR REPLACE FUNCTION cf_next_throne_war(p_realm text, p_after timestamptz DEFAULT now()) RETURNS timestamptz
LANGUAGE plpgsql STABLE SECURITY DEFINER SET search_path = public AS $$
DECLARE o timestamptz; d timestamp; first timestamptz; n int;
BEGIN
  SELECT coalesce(opened_at, now()) INTO o FROM realms WHERE id = p_realm;
  d := (o AT TIME ZONE 'UTC') + interval '20 days';
  d := date_trunc('day', d) + ((6 - extract(dow FROM d)::int + 7) % 7) * interval '1 day' + interval '18 hours';
  IF d < (o AT TIME ZONE 'UTC') + interval '20 days' THEN d := d + interval '7 days'; END IF;
  first := d AT TIME ZONE 'UTC';
  IF p_after <= first + interval '6 hours' THEN RETURN first; END IF;
  n := ceil(extract(epoch FROM p_after - interval '6 hours' - first) / (14 * 86400));
  RETURN first + make_interval(days => 14 * n);
END $$;

-- The war under way in a realm (ACTIVE), if any.
CREATE OR REPLACE FUNCTION cf_throne_war(p_realm text) RETURNS throne_wars
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT * FROM throne_wars WHERE realm_id = p_realm AND status = 'ACTIVE' AND now() BETWEEN starts_at AND ends_at LIMIT 1
$$;

-- The reigning High Sovereign of a realm.
CREATE OR REPLACE FUNCTION cf_reign(p_realm text) RETURNS throne_reigns
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT * FROM throne_reigns WHERE realm_id = p_realm AND until > now() ORDER BY crowned_at DESC LIMIT 1
$$;

CREATE OR REPLACE FUNCTION cf_realm_king(p_realm text) RETURNS uuid
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$ SELECT (cf_reign(p_realm)).king_id $$;

-- Black Soil: the 40 x 40 square around the Citadel (map units 680..720).
CREATE OR REPLACE FUNCTION cf_in_black_soil(x numeric, y numeric) RETURNS boolean
LANGUAGE sql IMMUTABLE AS $$ SELECT x BETWEEN 680 AND 720 AND y BETWEEN 680 AND 720 $$;

-- Close out the alliance holding the Citadel up to now.
CREATE OR REPLACE FUNCTION cf_throne_bank(w throne_wars) RETURNS jsonb
LANGUAGE sql STABLE AS $$
  SELECT CASE WHEN w.holder_alliance_id IS NULL OR w.hold_since IS NULL THEN w.holds
    ELSE w.holds || jsonb_build_object(w.holder_alliance_id::text,
      coalesce((w.holds->>w.holder_alliance_id::text)::numeric, 0) + extract(epoch FROM LEAST(now(), w.ends_at) - w.hold_since)) END
$$;

-- Crown the winner's leader for 14 days.
CREATE OR REPLACE FUNCTION cf_crown(p_realm text, p_alliance uuid) RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE k players; tag text;
BEGIN
  SELECT * INTO k FROM players WHERE alliance_id = p_alliance AND alliance_role = 'LEADER' LIMIT 1;
  SELECT a.tag INTO tag FROM alliances a WHERE a.id = p_alliance;
  UPDATE throne_reigns SET until = now() WHERE realm_id = p_realm AND until > now();
  INSERT INTO throne_reigns (realm_id, king_id, alliance_id, until) VALUES (p_realm, k.id, p_alliance, now() + interval '14 days');
  DELETE FROM royal_titles WHERE realm_id = p_realm;
  PERFORM cf_herald_with_allies(p_alliance, format('[%s] holds the Sovereign Citadel! %s is crowned High Sovereign for 14 days.', tag, coalesce(k.username, 'Their leader')));
END $$;

-- Schedules, opens, scores and closes wars; fires the Turrets. Runs with the battle resolver.
CREATE OR REPLACE FUNCTION cf_throne_tick() RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE rl record; w throne_wars; h jsonb; best text; bestv numeric; k text; v text; t record; g record; cit text;
BEGIN
  FOR rl IN SELECT id FROM realms LOOP
    cit := rl.id || ':citadel';
    -- keep the next war on the calendar
    INSERT INTO throne_wars (realm_id, starts_at, ends_at)
    SELECT rl.id, cf_next_throne_war(rl.id), cf_next_throne_war(rl.id) + interval '6 hours'
    ON CONFLICT (realm_id, starts_at) DO NOTHING;
    -- open
    UPDATE throne_wars SET status = 'ACTIVE', holder_alliance_id = (SELECT holder_alliance_id FROM landmarks WHERE id = cit),
           hold_since = CASE WHEN (SELECT holder_alliance_id FROM landmarks WHERE id = cit) IS NOT NULL THEN now() END, bolt_at = now()
     WHERE realm_id = rl.id AND status = 'SCHEDULED' AND starts_at <= now();
    SELECT * INTO w FROM throne_wars WHERE realm_id = rl.id AND status = 'ACTIVE' FOR UPDATE;
    CONTINUE WHEN NOT FOUND;
    -- turrets: every 60 s each Turret held by another alliance strikes the Citadel garrison for 3%
    WHILE w.bolt_at + interval '60 seconds' <= LEAST(now(), w.ends_at) LOOP
      w.bolt_at := w.bolt_at + interval '60 seconds';
      FOR t IN SELECT holder_alliance_id FROM landmarks WHERE realm_id = rl.id AND kind = 'TURRET' AND holder_alliance_id IS NOT NULL LOOP
        IF t.holder_alliance_id IS DISTINCT FROM (SELECT holder_alliance_id FROM landmarks WHERE id = cit) THEN
          FOR g IN SELECT * FROM landmark_garrisons WHERE landmark_id = cit FOR UPDATE LOOP
            PERFORM cf_hospitalize(g.player_id, g.troops_json, cf_scale_troops(g.troops_json, 0.97), 0.75);
            UPDATE landmark_garrisons SET troops_json = cf_scale_troops(g.troops_json, 0.97), troop_power = cf_troop_power(cf_scale_troops(g.troops_json, 0.97))
             WHERE id = g.id;
          END LOOP;
        END IF;
      END LOOP;
    END LOOP;
    UPDATE throne_wars SET bolt_at = w.bolt_at WHERE id = w.id;
    -- 3 cumulative hours wins at once; otherwise the longest holder when the window closes
    h := cf_throne_bank(w);
    best := NULL; bestv := 0;
    FOR k, v IN SELECT * FROM jsonb_each_text(h) LOOP
      IF v::numeric > bestv THEN best := k; bestv := v::numeric; END IF;
    END LOOP;
    IF bestv >= 3 * 3600 OR now() >= w.ends_at THEN
      UPDATE throne_wars SET status = 'DONE', holds = h, hold_since = NULL, winner_alliance_id = best::uuid WHERE id = w.id;
      IF best IS NOT NULL THEN PERFORM cf_crown(rl.id, best::uuid); END IF;
    END IF;
  END LOOP;
END $$;

-- The holder of the Citadel changed: bank the old holder's time.
CREATE OR REPLACE FUNCTION cf_throne_capture(p_realm text, p_alliance uuid) RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE w throne_wars;
BEGIN
  SELECT * INTO w FROM throne_wars WHERE realm_id = p_realm AND status = 'ACTIVE' FOR UPDATE;
  IF NOT FOUND THEN RETURN; END IF;
  UPDATE throne_wars SET holds = cf_throne_bank(w), holder_alliance_id = p_alliance, hold_since = CASE WHEN p_alliance IS NULL THEN NULL ELSE now() END
   WHERE id = w.id;
END $$;
REVOKE ALL ON FUNCTION cf_throne_tick(), cf_throne_capture(text, uuid), cf_crown(text, uuid) FROM PUBLIC, anon, authenticated;

-- ===== 60b: royal titles and decrees =====
DELETE FROM royal_titles;
ALTER TABLE royal_titles DROP CONSTRAINT IF EXISTS royal_titles_title_check;
ALTER TABLE royal_titles ADD CONSTRAINT royal_titles_title_check
  CHECK (title IN ('QUEEN','MARSHAL','ARCHITECT','SCHOLAR','MASTER_OF_ARMS','JESTER','TRAITOR'));

-- A lord's title: the reigning High Sovereign is SOVEREIGN; others hold titles granted in this reign.
CREATE OR REPLACE FUNCTION cf_title_of(p_player uuid) RETURNS text
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT CASE WHEN EXISTS (SELECT 1 FROM throne_reigns r WHERE r.king_id = p_player AND r.until > now()) THEN 'SOVEREIGN'
    ELSE (SELECT t.title FROM royal_titles t JOIN throne_reigns r ON r.realm_id = t.realm_id AND r.until > now() AND r.alliance_id IS NOT DISTINCT FROM t.alliance_id
           WHERE t.player_id = p_player ORDER BY r.crowned_at DESC LIMIT 1) END
$$;

-- The active decree effect (whole server) for a kind.
CREATE OR REPLACE FUNCTION cf_decree_pct(p_kind text) RETURNS int
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT coalesce(max(CASE
    WHEN d.kind = 'BUILDER' AND p_kind IN ('eco', 'research') THEN 15
    WHEN d.kind = 'HARVEST' AND p_kind = 'gather' THEN 25
    WHEN d.kind = 'MOBILIZATION' AND p_kind = 'train' THEN 15 END), 0)
    FROM server_decrees d WHERE d.until > now()
$$;

-- Title (+ decree, + VIP for atk/def) effect in percent. Kinds: atk, def, hp, eco (build speed), prod (production),
-- research, train, heal, march, gather, march_cap (flat troops), rally_cap.
CREATE OR REPLACE FUNCTION cf_title_pct(p_player uuid, p_kind text) RETURNS int
LANGUAGE sql STABLE AS $$
  SELECT coalesce(CASE cf_title_of(p_player)
    WHEN 'SOVEREIGN'      THEN CASE p_kind WHEN 'atk' THEN 15 WHEN 'def' THEN 15 WHEN 'hp' THEN 15 WHEN 'march_cap' THEN 25000 END
    WHEN 'QUEEN'          THEN CASE p_kind WHEN 'def' THEN 10 WHEN 'hp' THEN 10 WHEN 'prod' THEN 15 END
    WHEN 'MARSHAL'        THEN CASE p_kind WHEN 'atk' THEN 12 WHEN 'rally_cap' THEN 10 END
    WHEN 'ARCHITECT'      THEN CASE p_kind WHEN 'eco' THEN 15 WHEN 'prod' THEN 10 END
    WHEN 'SCHOLAR'        THEN CASE p_kind WHEN 'research' THEN 15 END
    WHEN 'MASTER_OF_ARMS' THEN CASE p_kind WHEN 'train' THEN 15 WHEN 'heal' THEN 10 END
    WHEN 'JESTER'         THEN CASE p_kind WHEN 'train' THEN -8 WHEN 'march' THEN -5 END
    WHEN 'TRAITOR'        THEN CASE p_kind WHEN 'atk' THEN -8 WHEN 'gather' THEN -10 END END, 0)
  + CASE WHEN p_kind IN ('atk', 'def') THEN cf_vip_pct(p_player, p_kind) ELSE 0 END
  + CASE WHEN p_kind IN ('eco', 'research', 'gather', 'train') THEN cf_decree_pct(p_kind) ELSE 0 END
$$;

CREATE OR REPLACE FUNCTION royal_court(p_realm text DEFAULT NULL) RETURNS jsonb
LANGUAGE plpgsql STABLE SECURITY DEFINER SET search_path = public AS $$
DECLARE r text; rg throne_reigns; w throne_wars; nxt throne_wars;
BEGIN
  r := coalesce(p_realm, (SELECT home_realm_id FROM players WHERE id = auth.uid()));
  rg := cf_reign(r);
  SELECT * INTO w FROM throne_wars WHERE realm_id = r AND status = 'ACTIVE' LIMIT 1;
  SELECT * INTO nxt FROM throne_wars WHERE realm_id = r AND status = 'SCHEDULED' ORDER BY starts_at LIMIT 1;
  RETURN jsonb_build_object(
    'realm_id', r,
    'king', (SELECT jsonb_build_object('id', p.id, 'name', p.username, 'tag', a.tag)
               FROM players p LEFT JOIN alliances a ON a.id = p.alliance_id WHERE p.id = rg.king_id),
    'reign_until', rg.until,
    'is_king', rg.king_id IS NOT NULL AND rg.king_id = auth.uid(),
    'titles', coalesce((SELECT jsonb_agg(jsonb_build_object('title', t.title, 'player_id', t.player_id, 'name', p.username, 'granted_at', t.granted_at))
                          FROM royal_titles t JOIN players p ON p.id = t.player_id
                         WHERE t.realm_id = r AND rg.king_id IS NOT NULL AND t.alliance_id IS NOT DISTINCT FROM rg.alliance_id), '[]'::jsonb),
    'my_title', cf_title_of(auth.uid()),
    'war', CASE WHEN w.id IS NOT NULL THEN jsonb_build_object('ends_at', w.ends_at,
             'holder', (SELECT tag FROM alliances WHERE id = w.holder_alliance_id), 'holds',
             (SELECT coalesce(jsonb_object_agg(coalesce(a.tag, e.key), round(e.value::numeric)), '{}'::jsonb)
                FROM jsonb_each_text(cf_throne_bank(w)) e LEFT JOIN alliances a ON a.id::text = e.key)) END,
    'next_war', coalesce(nxt.starts_at, cf_next_throne_war(r)),
    'decree', (SELECT jsonb_build_object('kind', kind, 'until', until) FROM server_decrees WHERE until > now() ORDER BY created_at DESC LIMIT 1),
    'decree_ready', rg.king_id = auth.uid() AND (rg.decree_at IS NULL OR rg.decree_at < now() - interval '7 days'));
END $$;

-- The High Sovereign grants a title (by name). Ally titles go to their own alliance, rival titles outside it.
-- Each title can be moved again after 1 hour.
CREATE OR REPLACE FUNCTION grant_title(p_title text, p_name text) RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE me players := cf_me_for_update(); t players; rg throne_reigns; prev royal_titles;
BEGIN
  rg := cf_reign(me.home_realm_id);
  IF rg.king_id IS DISTINCT FROM me.id THEN RAISE EXCEPTION 'Only the High Sovereign grants titles.'; END IF;
  IF p_title NOT IN ('QUEEN','MARSHAL','ARCHITECT','SCHOLAR','MASTER_OF_ARMS','JESTER','TRAITOR') THEN RAISE EXCEPTION 'Unknown title %', p_title; END IF;
  SELECT * INTO t FROM players WHERE lower(username) = lower(trim(p_name)) AND home_realm_id = me.home_realm_id AND NOT is_bot;
  IF NOT FOUND THEN RAISE EXCEPTION 'No lord named "%" lives in this realm.', p_name; END IF;
  IF t.id = me.id THEN RAISE EXCEPTION 'You already wear the crown.'; END IF;
  IF p_title IN ('QUEEN', 'MARSHAL') AND t.alliance_id IS DISTINCT FROM rg.alliance_id THEN
    RAISE EXCEPTION 'That title goes to a member of your alliance.';
  END IF;
  IF p_title IN ('JESTER', 'TRAITOR') AND t.alliance_id IS NOT DISTINCT FROM rg.alliance_id THEN
    RAISE EXCEPTION 'Debuffs are for rivals, not your own alliance.';
  END IF;
  SELECT * INTO prev FROM royal_titles WHERE realm_id = me.home_realm_id AND title = p_title;
  IF FOUND AND prev.granted_at > now() - interval '1 hour' AND prev.alliance_id IS NOT DISTINCT FROM rg.alliance_id THEN
    RAISE EXCEPTION 'That title can move again in % min.', ceil(extract(epoch FROM prev.granted_at + interval '1 hour' - now()) / 60);
  END IF;
  DELETE FROM royal_titles WHERE player_id = t.id OR (realm_id = me.home_realm_id AND title = p_title);
  INSERT INTO royal_titles (realm_id, title, player_id, granted_by, alliance_id) VALUES (me.home_realm_id, p_title, t.id, me.id, rg.alliance_id);
  PERFORM cf_system_mail(t.id, 'A royal title', format('High Sovereign %s named you %s.', me.username,
    CASE p_title WHEN 'QUEEN' THEN 'Queen / Regent' WHEN 'MARSHAL' THEN 'Grand Marshal' WHEN 'ARCHITECT' THEN 'Prime Architect'
                 WHEN 'SCHOLAR' THEN 'High Scholar' WHEN 'MASTER_OF_ARMS' THEN 'Master of Arms' WHEN 'JESTER' THEN 'Court Jester' ELSE 'Branded Traitor' END));
END $$;

CREATE OR REPLACE FUNCTION revoke_title(p_title text) RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE me players := cf_me_for_update();
BEGIN
  IF cf_realm_king(me.home_realm_id) IS DISTINCT FROM me.id THEN RAISE EXCEPTION 'Only the High Sovereign can revoke titles.'; END IF;
  DELETE FROM royal_titles WHERE realm_id = me.home_realm_id AND title = p_title;
END $$;

-- Server Decree: once a week, 24 hours, the whole server.
CREATE OR REPLACE FUNCTION issue_decree(p_kind text) RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE me players := cf_me_for_update(); rg throne_reigns;
BEGIN
  rg := cf_reign(me.home_realm_id);
  IF rg.king_id IS DISTINCT FROM me.id THEN RAISE EXCEPTION 'Only the High Sovereign issues decrees.'; END IF;
  IF upper(p_kind) NOT IN ('BUILDER', 'HARVEST', 'MOBILIZATION') THEN RAISE EXCEPTION 'Choose Builder, Harvest or Mobilization.'; END IF;
  IF rg.decree_at IS NOT NULL AND rg.decree_at > now() - interval '7 days' THEN RAISE EXCEPTION 'One decree a week.'; END IF;
  INSERT INTO server_decrees (kind, realm_id, issued_by, until) VALUES (upper(p_kind), me.home_realm_id, me.id, now() + interval '24 hours');
  UPDATE throne_reigns SET decree_at = now() WHERE realm_id = rg.realm_id AND crowned_at = rg.crowned_at;
END $$;
REVOKE ALL ON FUNCTION royal_court(text), grant_title(text, text), revoke_title(text), issue_decree(text) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION royal_court(text), grant_title(text, text), revoke_title(text), issue_decree(text) TO authenticated;

-- ===== 60c: Citadel battles =====
CREATE OR REPLACE FUNCTION cf_sanctuary_add(p_id uuid, p_troops jsonb) RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
BEGIN
  IF cf_unit_count(p_troops) <= 0 THEN RETURN; END IF;
  UPDATE players SET sanctuary = cf_add_troops(CASE WHEN sanctuary_until IS NULL OR sanctuary_until < now() THEN '{}'::jsonb ELSE sanctuary END, p_troops),
         sanctuary_size = cf_unit_count(cf_add_troops(CASE WHEN sanctuary_until IS NULL OR sanctuary_until < now() THEN '{}'::jsonb ELSE sanctuary END, p_troops)),
         sanctuary_until = now() + interval '7 days'
   WHERE id = p_id;
END $$;

-- Citadel casualties: of the fallen 75% to hospital, 15% to the Sanctuary, 10% dead.
CREATE OR REPLACE FUNCTION cf_citadel_casualties(p_id uuid, p_before jsonb, p_after jsonb) RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE lost jsonb;
BEGIN
  lost := cf_sub_troops(p_before, p_after);
  PERFORM cf_hospitalize(p_id, p_before, p_after, 0.75);
  PERFORM cf_sanctuary_add(p_id, cf_scale_troops(lost, 0.15));
END $$;

-- One fight for the Citadel. The attacking army fights the whole garrison, led by the garrison captain's stats.
-- Returns {victory, back (attackers left), def_losses, att_str, def_str}. On a win the garrison is routed and the
-- attacker's alliance takes the Citadel (its war clock starts).
CREATE OR REPLACE FUNCTION cf_citadel_battle(p_land text, p_army jsonb, p_mults jsonb, p_ab jsonb, p_alliance uuid, p_seed int) RETURNS jsonb
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE l landmarks; g landmark_garrisons; cap players; gar jsonb := '{}'::jsonb; sim jsonb; back jsonb; dleft jsonb; gl jsonb; c record;
        k text; dl bigint := 0; won boolean;
BEGIN
  SELECT * INTO l FROM landmarks WHERE id = p_land FOR UPDATE;
  FOR g IN SELECT * FROM landmark_garrisons WHERE landmark_id = l.id LOOP gar := cf_add_troops(gar, g.troops_json); END LOOP;
  IF l.holder_alliance_id IS NULL OR cf_unit_count(gar) = 0 THEN
    c := cf_combat(cf_troop_power(p_army) * (1 + coalesce((p_ab->>'atk')::numeric, 0) / 100), l.guardian_power);
    won := c.victory; back := cf_scale_troops(p_army, 1 - c.att_loss);
    sim := jsonb_build_object('att_str', cf_troop_power(p_army), 'def_str', l.guardian_power);
  ELSE
    SELECT p.* INTO cap FROM landmark_garrisons lg JOIN players p ON p.id = lg.player_id
     WHERE lg.landmark_id = l.id ORDER BY lg.joined_at LIMIT 1;       -- the garrison captain
    sim := cf_battle_sim(p_army, p_mults, p_ab, gar, cf_tier_mults(cap.troop_tiers), cf_sim_buffs(cap, 'KINGDOM', false, false),
                         0, '{}'::jsonb, 0, p_seed);
    won := (sim->>'victory')::boolean;
    back := cf_sim_back(p_army, sim->'att_left', 0);
    dleft := cf_sim_back(gar, sim->'def_left', 0);
    FOR g IN SELECT * FROM landmark_garrisons WHERE landmark_id = l.id FOR UPDATE LOOP
      SELECT coalesce(jsonb_object_agg(kk, floor(cf_tq(g.troops_json, kk) * cf_tq(dleft, kk)::numeric / GREATEST(cf_tq(gar, kk), 1))::bigint), '{}'::jsonb)
        INTO gl FROM unnest(cf_troop_keys()) kk;
      dl := dl + cf_unit_count(g.troops_json) - cf_unit_count(gl);
      PERFORM cf_citadel_casualties(g.player_id, g.troops_json, gl);
      IF won OR cf_unit_count(gl) = 0 THEN
        PERFORM cf_return_troops(g.player_id, gl);
        DELETE FROM landmark_garrisons WHERE id = g.id;
      ELSE
        UPDATE landmark_garrisons SET troops_json = gl, troop_power = cf_troop_power(gl) WHERE id = g.id;
      END IF;
    END LOOP;
  END IF;
  IF won THEN
    UPDATE landmarks SET holder_alliance_id = p_alliance, holder_since = now(), last_paid_at = now() WHERE id = l.id;
    DELETE FROM landmark_garrisons WHERE landmark_id = l.id;
    PERFORM cf_throne_capture(l.realm_id, p_alliance);
  END IF;
  RETURN jsonb_build_object('victory', won, 'back', back, 'def_losses', dl,
    'att_str', round(coalesce((sim->>'att_str')::numeric, 0)), 'def_str', round(coalesce((sim->>'def_str')::numeric, 0)));
END $$;

-- A solo march on the Citadel.
CREATE OR REPLACE FUNCTION cf_citadel_march(m marches, att players, l landmarks) RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE res jsonb; back jsonb; tag text;
BEGIN
  IF (cf_throne_war(l.realm_id)).id IS NULL THEN PERFORM cf_march_home(m, m.troops_json); RETURN; END IF;
  res := cf_citadel_battle(l.id, m.troops_json, cf_tier_mults(att.troop_tiers), cf_sim_buffs(att, 'KINGDOM', false, false),
                           att.alliance_id, hashtext(m.id::text));
  back := res->'back';
  PERFORM cf_citadel_casualties(att.id, m.troops_json, back);
  IF (res->>'victory')::boolean AND cf_unit_count(back) > 0 THEN   -- the victors hold the Citadel
    INSERT INTO landmark_garrisons (landmark_id, player_id, alliance_id, troops_json, troop_power)
    VALUES (l.id, att.id, att.alliance_id, back, cf_troop_power(back));
  ELSE
    PERFORM cf_march_home(m, back);
  END IF;
  IF (res->>'victory')::boolean THEN
    SELECT a.tag INTO tag FROM alliances a WHERE a.id = att.alliance_id;
    PERFORM cf_herald_with_allies(att.alliance_id, format('%s seized the Sovereign Citadel for [%s]!', att.username, tag));
  END IF;
  INSERT INTO battle_logs (realm_id, battle_type, attacker_id, attacker_name, attacker_alliance_id, defender_name, defender_alliance_id,
    defender_kind, victory, attacker_power, defender_power, attacker_losses, defender_losses, march_id)
  VALUES (m.realm_id, 'RAID', att.id, att.username, att.alliance_id, l.name, l.holder_alliance_id, 'LANDMARK', (res->>'victory')::boolean,
    (res->>'att_str')::bigint, (res->>'def_str')::bigint, cf_unit_count(m.troops_json) - cf_unit_count(back), (res->>'def_losses')::bigint, m.id);
END $$;

-- A rally on the Citadel: the leader's stats lead it; survivors go home.
CREATE OR REPLACE FUNCTION cf_resolve_citadel_rally(p_rally uuid) RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE r rallies; p rally_participants; lead players; army jsonb := '{}'::jsonb; res jsonb; back jsonb; left_p jsonb; l landmarks; tag text;
BEGIN
  SELECT * INTO r FROM rallies WHERE id = p_rally AND status = 'MARCHING' FOR UPDATE SKIP LOCKED;
  IF NOT FOUND THEN RETURN; END IF;
  UPDATE rallies SET status = 'RESOLVED' WHERE id = r.id;
  UPDATE marches SET status = 'COMPLETED', returns_at = now() WHERE rally_id = r.id AND status = 'MARCHING';
  SELECT * INTO l FROM landmarks WHERE id = r.target_id;
  SELECT * INTO lead FROM players WHERE id = r.leader_id;
  FOR p IN SELECT * FROM rally_participants WHERE rally_id = r.id LOOP army := cf_add_troops(army, p.troops_json); END LOOP;
  IF (cf_throne_war(l.realm_id)).id IS NULL OR l.holder_alliance_id IS NOT DISTINCT FROM r.alliance_id THEN
    FOR p IN SELECT * FROM rally_participants WHERE rally_id = r.id LOOP PERFORM cf_return_troops(p.player_id, p.troops_json); END LOOP;
    PERFORM cf_system_message(r.alliance_id, 'The rally on the Sovereign Citadel turned back: no war under way, or it is already yours.');
    RETURN;
  END IF;
  res := cf_citadel_battle(l.id, army, cf_tier_mults(lead.troop_tiers), cf_sim_buffs(lead, 'KINGDOM', true, false), r.alliance_id, hashtext(r.id::text));
  back := res->'back';
  FOR p IN SELECT * FROM rally_participants WHERE rally_id = r.id LOOP
    SELECT coalesce(jsonb_object_agg(kk, floor(cf_tq(p.troops_json, kk) * cf_tq(back, kk)::numeric / GREATEST(cf_tq(army, kk), 1))::bigint), '{}'::jsonb)
      INTO left_p FROM unnest(cf_troop_keys()) kk;
    PERFORM cf_citadel_casualties(p.player_id, p.troops_json, left_p);
    IF (res->>'victory')::boolean AND p.player_id = r.leader_id AND cf_unit_count(left_p) > 0 THEN   -- the leader's survivors hold it
      INSERT INTO landmark_garrisons (landmark_id, player_id, alliance_id, troops_json, troop_power)
      VALUES (l.id, p.player_id, r.alliance_id, left_p, cf_troop_power(left_p));
    ELSE
      PERFORM cf_return_troops(p.player_id, left_p);
    END IF;
  END LOOP;
  SELECT a.tag INTO tag FROM alliances a WHERE a.id = r.alliance_id;
  IF (res->>'victory')::boolean THEN
    PERFORM cf_herald_with_allies(r.alliance_id, format('A [%s] rally seized the Sovereign Citadel!', tag));
  ELSE
    PERFORM cf_system_message(r.alliance_id, 'The rally broke against the Sovereign Citadel.');
  END IF;
  INSERT INTO battle_logs (realm_id, battle_type, attacker_id, attacker_name, attacker_alliance_id, defender_name, defender_alliance_id,
    defender_kind, victory, attacker_power, defender_power, attacker_losses, defender_losses, rally_id)
  VALUES (r.realm_id, 'RALLY', r.leader_id, left(format('[%s] War Rally', tag), 28), r.alliance_id, l.name, l.holder_alliance_id, 'LANDMARK',
    (res->>'victory')::boolean, (res->>'att_str')::bigint, (res->>'def_str')::bigint,
    cf_unit_count(army) - cf_unit_count(back), (res->>'def_losses')::bigint, r.id);
END $$;
REVOKE ALL ON FUNCTION cf_sanctuary_add(uuid, jsonb), cf_citadel_casualties(uuid, jsonb, jsonb), cf_citadel_battle(text, jsonb, jsonb, jsonb, uuid, int),
  cf_citadel_march(marches, players, landmarks), cf_resolve_citadel_rally(uuid) FROM PUBLIC, anon, authenticated;

ALTER TABLE rallies DROP CONSTRAINT IF EXISTS rallies_target_type_check;
ALTER TABLE rallies ADD CONSTRAINT rallies_target_type_check
  CHECK (target_type IN ('KINGDOM','BASTION','STRONGHOLD','DRAGON','BOSS','LANDMARK'));

-- ===== 60d: marches, rallies, shields and the resolver =====
CREATE OR REPLACE FUNCTION cf_landmark_target(p_src players, p_type text, p_id text,
  OUT x int, OUT y int, OUT tname text)
LANGUAGE plpgsql STABLE SECURITY DEFINER SET search_path = public AS $$
DECLARE l landmarks; v_friend boolean;
BEGIN
  SELECT * INTO l FROM landmarks WHERE id = p_id;
  IF NOT FOUND THEN RAISE EXCEPTION 'Unknown landmark.'; END IF;
  IF l.realm_id <> p_src.home_realm_id THEN
    RAISE EXCEPTION '% is in another realm. Set up a camp there first.', l.name;
  END IF;
  IF p_src.alliance_id IS NULL THEN RAISE EXCEPTION 'Join an alliance to hold landmarks.'; END IF;
  v_friend := l.holder_alliance_id IS NOT NULL
    AND (l.holder_alliance_id = p_src.alliance_id OR cf_at_peace(p_src.alliance_id, l.holder_alliance_id));
  IF p_type = 'REINFORCE' AND NOT v_friend THEN
    RAISE EXCEPTION 'Only the holding alliance and its pact allies can reinforce %.', l.name;
  END IF;
  IF p_type = 'RAID' AND v_friend THEN
    RAISE EXCEPTION '% is held by your alliance or a pact ally. Reinforce it instead.', l.name;
  END IF;
  IF l.kind IN ('CITADEL', 'TURRET') AND p_type = 'RAID' AND (cf_throne_war(l.realm_id)).id IS NULL THEN
    RAISE EXCEPTION 'The Throne War opens % UTC.', to_char(cf_next_throne_war(l.realm_id) AT TIME ZONE 'UTC', 'Dy DD Mon HH24:MI');
  END IF;
  x := l.map_x * 14; y := l.map_y * 14; tname := l.name;
END $$;

CREATE OR REPLACE FUNCTION cf_resolve_landmark_march(p_march uuid)
 RETURNS void
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO 'public'
AS $function$
DECLARE
  m marches; att players; l landmarks; g landmark_garrisons; c record;
  v_atk numeric; v_def numeric; v_left jsonb; v_gleft jsonb; v_def_losses bigint := 0;
  v_old uuid; v_friend boolean; v_tag text; v_edge numeric := 1; v_gar jsonb := '{}'::jsonb;
BEGIN
  SELECT * INTO m FROM marches WHERE id = p_march AND status = 'MARCHING' FOR UPDATE SKIP LOCKED;
  IF NOT FOUND THEN RETURN; END IF;
  UPDATE marches SET status = 'COMPLETED', returns_at = now() WHERE id = m.id;
  SELECT * INTO att FROM players WHERE id = m.player_id FOR UPDATE;
  SELECT * INTO l FROM landmarks WHERE id = m.target_id FOR UPDATE;
  IF NOT FOUND OR att.alliance_id IS NULL THEN PERFORM cf_march_home(m, m.troops_json); RETURN; END IF;
  -- part 60: the Sovereign Citadel is fought round by round, led by the garrison captain
  IF l.kind = 'CITADEL' AND m.march_type <> 'REINFORCE' THEN PERFORM cf_citadel_march(m, att, l); RETURN; END IF;
  IF l.kind = 'CITADEL' AND (SELECT coalesce(sum(cf_unit_count(troops_json)), 0) FROM landmark_garrisons WHERE landmark_id = l.id)
                            + cf_unit_count(m.troops_json) > 1000000 THEN
    PERFORM cf_march_home(m, m.troops_json);   -- the Citadel holds 1,000,000 troops at most
    RETURN;
  END IF;

  v_friend := l.holder_alliance_id IS NOT NULL
    AND (l.holder_alliance_id = att.alliance_id OR cf_at_peace(att.alliance_id, l.holder_alliance_id));

  IF m.march_type = 'REINFORCE' THEN
    IF NOT v_friend THEN PERFORM cf_march_home(m, m.troops_json); RETURN; END IF;
    PERFORM cf_pay_landmark(l.id);
    INSERT INTO landmark_garrisons (landmark_id, player_id, alliance_id, troops_json, troop_power)
    VALUES (l.id, att.id, att.alliance_id, m.troops_json, m.troop_power)
    ON CONFLICT (landmark_id, player_id) DO UPDATE
      SET troops_json = cf_add_troops(landmark_garrisons.troops_json, EXCLUDED.troops_json),
          troop_power = landmark_garrisons.troop_power + EXCLUDED.troop_power;
    RETURN;
  END IF;

  -- An attack. If the landmark became friendly on the way, the army turns back.
  IF v_friend THEN PERFORM cf_march_home(m, m.troops_json); RETURN; END IF;

  v_old := l.holder_alliance_id;
  v_atk := (m.troop_power + cf_tq(m.troops_json, 'siege') * 12) * (1 + cf_tech_level(att.alliance_id, 'ATTACK') * 0.06);
  v_def := cf_landmark_defense(l.id);
  IF v_old IS NOT NULL THEN
    FOR g IN SELECT * FROM landmark_garrisons WHERE landmark_id = l.id LOOP
      v_gar := cf_add_troops(v_gar, g.troops_json);
    END LOOP;
    v_edge := cf_counter_edge(m.troops_json, v_gar);
    v_atk := v_atk * v_edge;
  END IF;
  c := cf_combat(v_atk, v_def);
  v_left := cf_scale_troops(m.troops_json, 1 - c.att_loss);

  IF v_old IS NOT NULL THEN
    PERFORM cf_pay_landmark(l.id);
    FOR g IN SELECT * FROM landmark_garrisons WHERE landmark_id = l.id FOR UPDATE LOOP
      v_gleft := cf_scale_troops(g.troops_json, 1 - c.def_loss);
      v_def_losses := v_def_losses + cf_unit_count(g.troops_json) - cf_unit_count(v_gleft);
      IF c.victory OR cf_unit_count(v_gleft) = 0 THEN
        PERFORM cf_return_troops(g.player_id, v_gleft);     -- routed: survivors go home
        DELETE FROM landmark_garrisons WHERE id = g.id;
      ELSE
        UPDATE landmark_garrisons SET troops_json = v_gleft, troop_power = cf_troop_power(v_gleft) WHERE id = g.id;
      END IF;
    END LOOP;
  END IF;

  IF c.victory THEN
    UPDATE landmarks SET holder_alliance_id = att.alliance_id, holder_since = now(), last_paid_at = now()
     WHERE id = l.id;
    DELETE FROM landmark_garrisons WHERE landmark_id = l.id;
    IF cf_unit_count(v_left) > 0 THEN      -- the victors stay on as the new garrison
      INSERT INTO landmark_garrisons (landmark_id, player_id, alliance_id, troops_json, troop_power)
      VALUES (l.id, att.id, att.alliance_id, v_left, cf_troop_power(v_left));
    END IF;
    SELECT tag INTO v_tag FROM alliances WHERE id = att.alliance_id;
    PERFORM cf_herald_with_allies(att.alliance_id, format('%s captured %s for [%s]! Garrison it to collect its riches.',
      att.username, l.name, v_tag));
    IF v_old IS NOT NULL THEN
      PERFORM cf_herald_with_allies(v_old, format('%s fell to %s of [%s]!', l.name, att.username, v_tag));
    END IF;
  ELSE
    PERFORM cf_march_home(m, v_left);
    IF v_old IS NOT NULL THEN
      PERFORM cf_system_message(v_old, left(format('%s held %s against %s.',
        (SELECT '[' || tag || ']' FROM alliances WHERE id = v_old), l.name, att.username), 300));
    END IF;
  END IF;

  UPDATE players SET honor = honor + CASE WHEN c.victory THEN 100 ELSE 10 END WHERE id = att.id;
  INSERT INTO battle_logs (realm_id, battle_type, attacker_id, attacker_name, attacker_alliance_id,
    defender_name, defender_alliance_id, defender_kind, victory,
    attacker_power, defender_power, attacker_losses, defender_losses, march_id)
  VALUES (m.realm_id, 'RAID', att.id, att.username, att.alliance_id,
    l.name, v_old, 'LANDMARK', c.victory,
    round(v_atk), round(v_def), cf_unit_count(m.troops_json) - cf_unit_count(v_left), v_def_losses, m.id);
  UPDATE battle_logs SET counter_pct = round((v_edge - 1) * 100) WHERE march_id = m.id;
END $function$
;

CREATE OR REPLACE FUNCTION launch_rally(p_target_type text, p_target_id text,
  p_infantry bigint, p_cavalry bigint, p_archers bigint, p_siege bigint,
  p_wait_seconds int DEFAULT 60) RETURNS uuid
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE
  me players := cf_me_for_update();
  t record; v_troops jsonb; v_secs int; v_wait int; v_id uuid; v_power bigint; v_def bigint;
BEGIN
  IF me.alliance_id IS NULL THEN RAISE EXCEPTION 'Join an alliance to sound a War Rally.'; END IF;
  IF p_target_type NOT IN ('KINGDOM','BASTION','DRAGON','BOSS','LANDMARK') THEN
    RAISE EXCEPTION 'Rallies target kingdoms, bastions, rally bosses, the Sovereign Citadel or the dragon.';
  END IF;
  IF (SELECT count(*) FROM rallies WHERE alliance_id = me.alliance_id
        AND status IN ('GATHERING','MARCHING')) >= 3 THEN
    RAISE EXCEPTION 'Your alliance already has 3 rallies under way.';
  END IF;
  IF EXISTS (SELECT 1 FROM rallies WHERE leader_id = me.id AND status IN ('GATHERING','MARCHING')) THEN
    RAISE EXCEPTION 'You are already leading a rally.';
  END IF;

  IF p_target_type = 'LANDMARK' THEN
    IF (SELECT kind FROM landmarks WHERE id = p_target_id) IS DISTINCT FROM 'CITADEL' THEN
      RAISE EXCEPTION 'Only the Sovereign Citadel can be rallied.';
    END IF;
    t := cf_landmark_target(me, 'RAID', p_target_id);
    v_def := cf_landmark_defense(p_target_id);
  ELSIF p_target_type = 'BOSS' THEN
    t := cf_spawn_target(me, 'RALLY', p_target_id);
    v_def := t.defense;
  ELSIF p_target_type = 'DRAGON' THEN
    t := cf_dragon_target(me, p_target_id);
    v_def := t.hp;
  ELSE
    t := cf_war_target(me, p_target_type, p_target_id);
    v_def := t.defense;
  END IF;
  v_troops := cf_take_troops(me, p_infantry, p_cavalry, p_archers, p_siege);
  IF p_target_type = 'KINGDOM' THEN
    UPDATE players SET shield_until = NULL WHERE id = me.id;
  END IF;
  v_wait := CASE WHEN p_target_type = 'BOSS' THEN CASE WHEN coalesce(p_wait_seconds, 300) > 450 THEN 600 ELSE 300 END   -- boss: 5 or 10 minutes
                ELSE LEAST(GREATEST(coalesce(p_wait_seconds, 60), 30), 300) END;
  v_secs := cf_travel_seconds(me.pos_x, me.pos_y, t.x, t.y, me.alliance_id);
  v_power := cf_troop_power(v_troops);

  INSERT INTO rallies (alliance_id, leader_id, realm_id, target_type, target_id, target_name,
                       target_x, target_y, total_power, target_power, launch_at, arrives_at, travel_seconds)
  VALUES (me.alliance_id, me.id, me.home_realm_id, p_target_type, p_target_id, left(t.tname, 48),
          t.x, t.y, v_power, v_def, now() + make_interval(secs => v_wait),
          now() + make_interval(secs => v_wait + v_secs), v_secs)
  RETURNING id INTO v_id;
  INSERT INTO rally_participants (rally_id, player_id, troops_json, power) VALUES (v_id, me.id, v_troops, v_power);

  PERFORM cf_system_message(me.alliance_id,
    left(format('WAR RALLY! %s calls the alliance against %s. Join within %s seconds!', me.username, t.tname, v_wait), 300),
    'RALLY');
  RETURN v_id;
END $$;

CREATE OR REPLACE FUNCTION resolve_due_battles() RETURNS int
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE r rallies; v_id uuid; v_lid text; n int := 0; lx int; ly int; v_tt text;
BEGIN
  IF auth.uid() IS NULL THEN RAISE EXCEPTION 'Not signed in'; END IF;

  -- expeditions arriving at camp, and camps arriving back home
  UPDATE camps SET status = 'CAMPED' WHERE status = 'TRAVELING' AND arrives_at <= now();
  FOR v_id IN SELECT id FROM camps WHERE status = 'RETURNING' AND arrives_at <= now() LIMIT 50 LOOP
    PERFORM cf_return_troops(player_id, troops_json) FROM camps WHERE id = v_id;
    DELETE FROM camps WHERE id = v_id;
  END LOOP;

  -- 30 quiet minutes ends a siege: walls are repaired and the call for aid lowered
  UPDATE strongholds SET is_under_siege = false, siege_started_at = NULL, durability = max_durability,
         call_for_aid_active = false, aid_message = NULL
   WHERE is_under_siege AND last_attacked_at < now() - interval '30 minutes';

  FOR r IN SELECT * FROM rallies WHERE status = 'GATHERING' AND launch_at <= now()
           ORDER BY launch_at LIMIT 20 FOR UPDATE SKIP LOCKED LOOP
    IF r.target_type = 'BOSS' AND (SELECT count(*) FROM rally_participants WHERE rally_id = r.id) < 2 THEN
      PERFORM cf_cancel_boss_rally(r.id, 'rally bosses need at least 2 alliance members');
      CONTINUE;
    END IF;
    SELECT pos_x, pos_y INTO lx, ly FROM players WHERE id = r.leader_id;
    UPDATE rallies SET status = 'MARCHING' WHERE id = r.id;
    INSERT INTO marches (player_id, realm_id, march_type, target_type, target_id, rally_id,
                         start_x, start_y, target_x, target_y, departed_at, arrives_at,
                         troop_power, status)
    VALUES (r.leader_id, r.realm_id, 'RALLY', r.target_type, r.target_id, r.id,
            coalesce(lx, r.target_x), coalesce(ly, r.target_y), r.target_x, r.target_y,
            r.launch_at, GREATEST(coalesce(r.arrives_at, r.launch_at), r.launch_at), r.total_power, 'MARCHING');
  END LOOP;

  FOR v_id IN SELECT id FROM rallies WHERE status = 'MARCHING' AND arrives_at <= now()
              ORDER BY arrives_at LIMIT 20 LOOP
    IF (SELECT target_type FROM rallies WHERE id = v_id) = 'LANDMARK' THEN
      PERFORM cf_resolve_citadel_rally(v_id);
    ELSIF (SELECT target_type FROM rallies WHERE id = v_id) = 'BOSS' THEN
      PERFORM cf_resolve_boss_rally(v_id);
    ELSIF (SELECT target_type FROM rallies WHERE id = v_id) = 'DRAGON' THEN
      PERFORM cf_resolve_dragon_rally(v_id);
    ELSE
      PERFORM cf_resolve_rally(v_id);
    END IF;
    n := n + 1;
  END LOOP;

  FOR v_id IN SELECT id FROM marches WHERE status = 'MARCHING' AND march_type <> 'RALLY' AND arrives_at <= now()
              ORDER BY arrives_at LIMIT 50 LOOP
    SELECT target_type INTO v_tt FROM marches WHERE id = v_id;
    IF v_tt = 'MONSTER' THEN
      PERFORM cf_resolve_monster_march(v_id);
    ELSIF v_tt = 'RTILE' THEN
      PERFORM cf_resolve_tile_march(v_id);
    ELSIF v_tt = 'LANDMARK' THEN
      PERFORM cf_resolve_landmark_march(v_id);
    ELSIF v_tt = 'DRAGON' THEN
      PERFORM cf_resolve_dragon_march(v_id);
    ELSE
      PERFORM cf_resolve_march(v_id);
    END IF;
    n := n + 1;
  END LOOP;

  -- landmarks pay their garrisons every few minutes
  FOR v_lid IN SELECT id FROM landmarks
               WHERE holder_alliance_id IS NOT NULL AND last_paid_at < now() - interval '5 minutes'
               LIMIT 50 LOOP
    PERFORM cf_pay_landmark(v_lid);
  END LOOP;
  -- dragons land and fly off
  PERFORM cf_dragon_tick();
  -- monsters, bosses and tiles restock (part 57)
  PERFORM cf_spawn_tick();
  -- scouts that arrived, and burning walls (part 59)
  FOR v_id IN SELECT id FROM scout_missions WHERE status = 'OUT' AND arrives_at <= now() ORDER BY arrives_at LIMIT 30 LOOP
    PERFORM cf_resolve_scout(v_id);
  END LOOP;
  PERFORM cf_fire_tick();
  PERFORM cf_throne_tick();   -- Throne War calendar, scoring and Turret bolts (part 60)
  -- AI lords take their turns
  PERFORM cf_bot_tick();
  RETURN n;
END $$;

CREATE OR REPLACE FUNCTION dispatch_march(p_type text, p_target_type text, p_target_id text,
  p_troops jsonb, p_from_camp boolean DEFAULT false) RETURNS uuid
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE v_id uuid; me players; node world_nodes; res text; pct numeric; sp world_spawns; mm marches; amt bigint;
BEGIN
  SELECT * INTO me FROM players WHERE id = auth.uid();
  IF FOUND AND cf_unit_count(p_troops) > cf_march_cap(me) THEN   -- the snapshot's march capacity
    RAISE EXCEPTION 'A march holds at most % troops. Banner Command research raises it.', cf_march_cap(me);
  END IF;
  IF upper(p_type) = 'REINFORCE' AND p_target_type = 'KINGDOM' THEN
    DECLARE h players; BEGIN
      SELECT * INTO h FROM players WHERE id::text = p_target_id;
      IF FOUND AND cf_embassy_used(h.id) + cf_unit_count(p_troops) > cf_embassy_cap(h) THEN
        RAISE EXCEPTION 'Their castle has room for % more allied troops.', GREATEST(cf_embassy_cap(h) - cf_embassy_used(h.id), 0);
      END IF;
    END;
  END IF;
  PERFORM cf_set_extra_troops(p_troops);
  v_id := dispatch_march(p_type, p_target_type, p_target_id, cf_tq(p_troops,'infantry'), cf_tq(p_troops,'cavalry'),
                         cf_tq(p_troops,'archers'), cf_tq(p_troops,'siege'), p_from_camp);
  UPDATE marches SET troop_power = round(troop_power * cf_tier_factor(player_id, troops_json)
         * CASE WHEN p_type IN ('RAID','ATTACK') THEN cf_attack_bonus(player_id, target_type) ELSE 1 END) WHERE id = v_id;
  -- the slowest unit sets the pace (speed 120 = the old pace)
  UPDATE marches SET arrives_at = departed_at + (arrives_at - departed_at) * (120.0 / cf_army_speed(troops_json, me.troop_tiers))
   WHERE id = v_id;
  -- gathering takes time at the site: amount / (5 a second x (1 + gathering speed research))
  IF upper(p_type) = 'GATHER' THEN
    SELECT * INTO node FROM world_nodes WHERE id = p_target_id;
    IF FOUND THEN
      res := CASE GREATEST(coalesce(node.reward_food, 0), coalesce(node.reward_timber, 0), coalesce(node.reward_stone, 0), coalesce(node.reward_gold, 0))
               WHEN coalesce(node.reward_gold, 0) THEN 'gold' WHEN coalesce(node.reward_stone, 0) THEN 'stone'
               WHEN coalesce(node.reward_timber, 0) THEN 'timber' ELSE 'food' END;
      pct := (cf_stat_snapshot(me)->>('gather_' || res))::numeric;   -- research + Stewards + gear
      UPDATE marches SET arrives_at = arrives_at + make_interval(secs => ceil(cf_gather_seconds(node, pct)))
       WHERE id = v_id;
    END IF;
  END IF;
  -- Black Soil (part 60): the stretch inside the 40 x 40 square round the Citadel goes at half speed;
  -- the Citadel garrison holds 1,000,000 troops at most
  IF p_target_type = 'LANDMARK' AND (SELECT kind FROM landmarks WHERE id = p_target_id) = 'CITADEL' THEN
    SELECT * INTO mm FROM marches WHERE id = v_id;
    IF NOT cf_in_black_soil(mm.start_x, mm.start_y) AND GREATEST(abs(mm.start_x - mm.target_x), abs(mm.start_y - mm.target_y)) > 0 THEN
      UPDATE marches SET arrives_at = arrives_at + (arrives_at - departed_at)
             * (20.0 / GREATEST(abs(mm.start_x - mm.target_x), abs(mm.start_y - mm.target_y))) WHERE id = v_id;
    END IF;
    IF upper(p_type) = 'REINFORCE' AND (SELECT coalesce(sum(cf_unit_count(troops_json)), 0) FROM landmark_garrisons WHERE landmark_id = p_target_id)
         + cf_unit_count(mm.troops_json) > 1000000 THEN
      RAISE EXCEPTION 'The Sovereign Citadel holds at most 1,000,000 troops.';
    END IF;
  END IF;
  -- hunting costs stamina (part 57)
  IF upper(p_type) IN ('RAID', 'ATTACK') AND p_target_type = 'MONSTER' THEN
    PERFORM cf_spend_stamina(me.id, cf_hunt_stamina(me));
  END IF;
  -- resource tiles: the army carries what it can, gathering at 16.67 Food or Wood a second (Stone 7.5, Gold 2)
  -- x (1 + gathering speed), and holds the tile while it works
  IF upper(p_type) = 'GATHER' AND p_target_type = 'RTILE' THEN
    SELECT * INTO sp FROM world_spawns WHERE id::text = p_target_id FOR UPDATE;
    IF sp.gatherer IS NOT NULL THEN RAISE EXCEPTION 'Someone is already gathering there.'; END IF;
    SELECT * INTO mm FROM marches WHERE id = v_id;
    amt := LEAST(sp.remaining, round(cf_army_load(mm.troops_json, me.troop_tiers) * (1 + cf_rstat(me.research, 'load') / 100)));
    IF amt <= 0 THEN RAISE EXCEPTION 'That army cannot carry anything.'; END IF;
    pct := coalesce((cf_stat_snapshot(me)->>('gather_' || lower(sp.resource)))::numeric, 0);
    UPDATE world_spawns SET gatherer = v_id, gather_amount = amt, idle_since = NULL WHERE id = sp.id;
    UPDATE marches SET arrives_at = arrives_at + make_interval(secs => ceil(amt / (cf_tile_rate(sp.resource) * (1 + pct / 100))))
     WHERE id = v_id;
  END IF;
  RETURN v_id;
END $$;

CREATE OR REPLACE FUNCTION activate_shield(p_hours int) RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE
  p players := cf_me_for_update();
  v_gold bigint := 0; v_glass int := 0;
  v_from timestamptz; v_end timestamptz;
BEGIN
  IF (SELECT cf_in_black_soil(pos_x, pos_y) FROM players WHERE id = auth.uid()) THEN
    RAISE EXCEPTION 'No Peace Shields on the Black Soil.';
  END IF;
  IF (SELECT frenzy_until FROM players WHERE id = auth.uid()) > now() THEN
    RAISE EXCEPTION 'War Frenzy: no Peace Shield until % min after your last scout or attack.',
      ceil(extract(epoch FROM (SELECT frenzy_until FROM players WHERE id = auth.uid()) - now()) / 60);
  END IF;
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

-- ===== 60e: titles and decrees in the stat snapshot =====
CREATE OR REPLACE FUNCTION cf_research_bonus(p_player uuid, p_key text) RETURNS numeric
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT coalesce((research->>p_key)::int, 0)
         * coalesce((SELECT per_level FROM research_nodes WHERE key = p_key), (cf_research_def(p_key)).per_level)
       + CASE p_key
           WHEN 'MASONRY'        THEN cf_talent_pct(talents, 'MASONS') + cf_title_pct(id, 'eco') + cf_rstat(research, 'build_speed') + cf_gear_stat(gear_stats, 'build_speed')
                                  + LEAST(GREATEST(academy_level, 1), 5)   -- Academy passive
           WHEN 'DRILL_DOCTRINE' THEN cf_talent_pct(talents, 'DRILLMASTERS') + cf_vip_pct(id, 'train') + cf_title_pct(id, 'train') + cf_rstat(research, 'train_speed') + cf_gear_stat(gear_stats, 'train_speed')
           WHEN 'CARTOGRAPHY'    THEN cf_talent_pct(talents, 'LOGISTICS') + cf_vip_pct(id, 'march') + cf_title_pct(id, 'march') + cf_rstat(research, 'march_speed') + cf_gear_stat(gear_stats, 'march_speed')
           WHEN 'WEAPON_FORGING' THEN cf_talent_pct(talents, 'WARLORD')
           WHEN 'SIEGECRAFT'     THEN cf_talent_pct(talents, 'SIEGE_MASTER')
           WHEN 'DRAGONLORE'     THEN cf_rstat(research, 'monster')
           WHEN 'HERBOLOGY'      THEN cf_rstat(research, 'heal_cost')
           WHEN 'FOOD_YIELD'     THEN cf_talent_pct(talents, 'STEWARDS') + cf_title_pct(id, 'prod') + cf_vip_pct(id, 'yield') + cf_rstat(research, 'food_yield')
           WHEN 'TIMBER_YIELD'   THEN cf_talent_pct(talents, 'STEWARDS') + cf_title_pct(id, 'prod') + cf_vip_pct(id, 'yield') + cf_rstat(research, 'timber_yield')
           WHEN 'STONE_YIELD'    THEN cf_talent_pct(talents, 'STEWARDS') + cf_title_pct(id, 'prod') + cf_vip_pct(id, 'yield') + cf_rstat(research, 'stone_yield')
           WHEN 'GOLD_YIELD'     THEN cf_talent_pct(talents, 'STEWARDS') + cf_title_pct(id, 'prod') + cf_vip_pct(id, 'yield') + cf_rstat(research, 'gold_yield')
           ELSE 0 END
    FROM players WHERE id = p_player
$$;

CREATE OR REPLACE FUNCTION cf_stat_snapshot(p players, p_target text DEFAULT 'KINGDOM', p_rally boolean DEFAULT false, p_home boolean DEFAULT false)
RETURNS jsonb LANGUAGE plpgsql STABLE SECURITY DEFINER SET search_path = public AS $$
DECLARE
  r jsonb := coalesce(p.research, '{}'::jsonb); g jsonb := coalesce(p.gear_stats, '{}'::jsonb); t jsonb := coalesce(p.talents, '{}'::jsonb);
  b jsonb; cap jsonb; tot jsonb := '{}'::jsonb; k text; atk0 numeric; def0 numeric; hp0 numeric; heroes numeric := 0; hb jsonb;
BEGIN
  hb := cf_hero_bonus(p, p_home);   -- the leading heroes (part 58)
  -- Lv 25 resource plots: Sawmill +1.5% ranged & siege DEF, Quarry +1.5% infantry & trap HP, Gold Mine +1.5% cavalry & mage ATK
  cap := jsonb_build_object(
    'def_archers', CASE WHEN p.lumber_level >= 25 THEN 1.5 ELSE 0 END, 'def_siege', CASE WHEN p.lumber_level >= 25 THEN 1.5 ELSE 0 END,
    'hp_infantry', CASE WHEN p.quarry_level >= 25 THEN 1.5 ELSE 0 END, 'trap_hp', CASE WHEN p.quarry_level >= 25 THEN 1.5 ELSE 0 END,
    'atk_cavalry', CASE WHEN p.mint_level >= 25 THEN 1.5 ELSE 0 END, 'atk_mages', CASE WHEN p.mint_level >= 25 THEN 1.5 ELSE 0 END);
  atk0 := cf_parts_sum(cf_atk_parts(p, p_target)) + cf_rstat(r, 'atk_global')
          + CASE WHEN p.frenzy_until > now() THEN 5 ELSE 0 END;   -- War Frenzy (part 59)                      -- research, talents, gear, title, VIP, alliance
  def0 := cf_parts_sum(cf_def_parts(p)) + cf_rstat(r, 'def_global');
  hp0  := cf_lord_level(p.honor) + CASE WHEN p_home THEN p.keep_level ELSE 0 END                    -- building passive: the Keep guards its own
          + cf_rstat(r, 'hp_global') + cf_gear_stat(g, 'hp_all') + cf_talent_pct(t, 'VITALITY') + heroes
          + cf_title_pct(p.id, 'hp');   -- royal titles (part 60)
  b := jsonb_build_object('atk', atk0 + heroes, 'def', def0 + heroes, 'hp', hp0,
    'dealt', CASE WHEN p_rally THEN 18 ELSE 0 END + cf_rstat(r, 'dealt'),
    'red', cf_rstat(r, 'red'),
    'pierce', cf_rstat(r, 'pierce') + cf_gear_stat(g, 'lethality'),
    'charge', cf_rstat(r, 'charge'), 'breach', cf_rstat(r, 'breach'),
    'trap_hp', cf_rstat(r, 'trap_hp') + (cap->>'trap_hp')::numeric, 'hp_infantry', (cap->>'hp_infantry')::numeric, 'wall_buff', p.wall_level * 3,
    'hp_mages', cf_rstat(r, 'hp_mages'), 'pierce_mages', cf_rstat(r, 'pierce_mages'), 'dealt_mages', cf_rstat(r, 'spell'), 'skill_names', coalesce(hb->'names', '[]'::jsonb));
  FOREACH k IN ARRAY cf_troop_keys() LOOP
    b := b || jsonb_build_object('atk_' || k, cf_rstat(r, 'atk_' || k) + cf_gear_stat(g, 'atk_' || k) + coalesce((cap->>('atk_' || k))::numeric, 0)
                                                + coalesce((hb->>('atk_' || k))::numeric, 0),
                                 'def_' || k, cf_rstat(r, 'def_' || k) + cf_gear_stat(g, 'def_' || k) + coalesce((cap->>('def_' || k))::numeric, 0)
                                                + coalesce((hb->>('def_' || k))::numeric, 0),
                                 'hp_' || k, coalesce((b->>('hp_' || k))::numeric, 0) + coalesce((hb->>('hp_' || k))::numeric, 0),
                                 'dealt_' || k, coalesce((b->>('dealt_' || k))::numeric, 0) + coalesce((hb->>('dealt_' || k))::numeric, 0),
                                 'skill_' || k, coalesce((hb->>('skill_' || k))::numeric, 0));
    tot := tot || jsonb_build_object('atk_' || k, atk0 + (b->>('atk_' || k))::numeric, 'def_' || k, def0 + (b->>('def_' || k))::numeric,
                                     'hp_' || k, hp0 + coalesce((b->>('hp_' || k))::numeric, 0));
  END LOOP;
  RETURN tot || jsonb_build_object(
    'battle', b,
    'build_speed', cf_research_bonus(p.id, 'MASONRY'),                                                -- research + Masons + gear + Academy passive + title
    'research_speed', cf_rstat(r, 'research_speed') + GREATEST(p.academy_level, 1)   -- Academy: +1% per level
                      + cf_talent_pct(t, 'SCHOLARS') + cf_gear_stat(g, 'research_speed') + cf_title_pct(p.id, 'research'),
    'train_speed', cf_research_bonus(p.id, 'DRILL_DOCTRINE'),                                         -- research + Drillmasters + gear + VIP
    'march_speed', cf_research_bonus(p.id, 'CARTOGRAPHY'),                                            -- research + gear + VIP
    'march_cap', cf_march_base(p.keep_level) + cf_rstat(r, 'march_cap') + cf_talent_pct(t, 'MARSHAL') + coalesce((hb->>'march_cap')::numeric, 0) + cf_title_pct(p.id, 'march_cap'),
    'rally_cap', round((cf_rally_base(p.alliance_hall_level) + cf_rstat(r, 'rally_cap')) * (1 + cf_title_pct(p.id, 'rally_cap') / 100.0)),
    'reinforce_cap', cf_embassy_cap(p), 'helps', cf_max_helps(p.embassy_level), 'hero_slots', cf_hero_slots(p.keep_level),
    'watch', p.watchtower_level, 'upkeep', CASE WHEN p.farm_level >= 25 THEN -2 ELSE 0 END, 'free_finish', cf_free_finish_secs(p),
    'trap_cap', cf_player_trap_cap(p), 'wall_hp', cf_wall_hp(p),
    'gather_food', cf_rstat(r, 'gather_food') + cf_talent_pct(t, 'STEWARDS') + cf_gear_stat(g, 'gather_speed') + coalesce((hb->>'gather')::numeric, 0) + cf_title_pct(p.id, 'gather'),
    'gather_timber', cf_rstat(r, 'gather_timber') + cf_talent_pct(t, 'STEWARDS') + cf_gear_stat(g, 'gather_speed') + coalesce((hb->>'gather')::numeric, 0) + cf_title_pct(p.id, 'gather'),
    'gather_stone', cf_rstat(r, 'gather_stone') + cf_talent_pct(t, 'STEWARDS') + cf_gear_stat(g, 'gather_speed') + coalesce((hb->>'gather')::numeric, 0) + cf_title_pct(p.id, 'gather'),
    'gather_gold', cf_rstat(r, 'gather_gold') + cf_talent_pct(t, 'STEWARDS') + cf_gear_stat(g, 'gather_speed') + coalesce((hb->>'gather')::numeric, 0) + cf_title_pct(p.id, 'gather'),
    'production', cf_rstat(r, 'food_yield') + cf_talent_pct(t, 'STEWARDS'),
    'trap_atk', cf_gear_stat(g, 'trap_atk'), 'lethality', cf_rstat(r, 'pierce') + cf_gear_stat(g, 'lethality'),
    'beds', cf_player_beds(p), 'lord_level', cf_lord_level(p.honor), 'heroes', cf_heroes_power(p.id), 'frenzy', p.frenzy_until > now(), 'title', cf_title_of(p.id), 'hero_bonus', hb, 'gear_power', cf_gear_stat(g, 'power'));
END $$;

SELECT cf_throne_tick();   -- put the first wars on the calendar
