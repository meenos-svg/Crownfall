-- Part 77: Throne War rewards: war points, an alliance ranking and war chests.
-- Ours (the spec names the war only):
--   * War points: 5 a troop knocked out in a fight at the Citadel or a Turret while a war is on (the attacker
--     scores; garrison kills score for the holding alliance), plus 100 a minute the alliance holds the Citadel.
--   * When the war closes, the top 3 alliances' members get war chests:
--       1st 1,500 Gems + 2 x 60m speed-ups + 1 Legendary material, 2nd 1,000 Gems + 60m + 1 Epic material,
--       3rd 600 Gems + 3 x 15m; every other alliance that scored 200 Gems.
--     The 10 best lords by war points get a personal 1,000 (1st) / 600 (2nd-3rd) / 300 (4th-10th) Gems.
-- Run after part 76.

CREATE TABLE IF NOT EXISTS throne_war_points (
  war_id uuid NOT NULL REFERENCES throne_wars(id) ON DELETE CASCADE,
  alliance_id uuid NOT NULL,
  player_id uuid NOT NULL DEFAULT '00000000-0000-0000-0000-000000000000',   -- zero = the garrison (no single lord)
  points bigint NOT NULL DEFAULT 0,
  PRIMARY KEY (war_id, alliance_id, player_id)
);
ALTER TABLE throne_war_points ENABLE ROW LEVEL SECURITY;
ALTER TABLE throne_wars ADD COLUMN IF NOT EXISTS rewarded boolean NOT NULL DEFAULT false;
ALTER TABLE throne_wars ADD COLUMN IF NOT EXISTS ranking jsonb;

CREATE OR REPLACE FUNCTION cf_war_add(p_war uuid, p_alliance uuid, p_player uuid, p_points bigint) RETURNS void
LANGUAGE sql SECURITY DEFINER SET search_path = public AS $$
  INSERT INTO throne_war_points (war_id, alliance_id, player_id, points)
  SELECT p_war, p_alliance, coalesce(p_player, '00000000-0000-0000-0000-000000000000'), p_points
   WHERE p_war IS NOT NULL AND p_alliance IS NOT NULL AND coalesce(p_points, 0) > 0
  ON CONFLICT (war_id, alliance_id, player_id) DO UPDATE SET points = throne_war_points.points + EXCLUDED.points
$$;

-- Fights at the Citadel and the Turrets during a war score war points.
CREATE OR REPLACE FUNCTION cf_war_on_battle() RETURNS trigger
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE w throne_wars;
BEGIN
  IF NEW.defender_kind IS DISTINCT FROM 'LANDMARK' THEN RETURN NEW; END IF;
  w := cf_throne_war(NEW.realm_id);
  IF w.id IS NULL OR NOT EXISTS (SELECT 1 FROM landmarks WHERE realm_id = NEW.realm_id AND kind IN ('CITADEL', 'TURRET') AND name = NEW.defender_name) THEN
    RETURN NEW;
  END IF;
  IF NEW.rally_id IS NOT NULL THEN   -- a rally: every member scores their share of the kills
    PERFORM cf_war_add(w.id, rp.alliance_id, rp.player_id,
                       round(coalesce(NEW.defender_losses, 0) * 5.0 * cf_unit_count(rp.troops_json)
                             / GREATEST((SELECT sum(cf_unit_count(x.troops_json)) FROM rally_participants x WHERE x.rally_id = NEW.rally_id), 1))::bigint)
       FROM (SELECT r.player_id, p.alliance_id, r.troops_json FROM rally_participants r JOIN players p ON p.id = r.player_id
              WHERE r.rally_id = NEW.rally_id) rp;
  ELSE
    PERFORM cf_war_add(w.id, NEW.attacker_alliance_id, NEW.attacker_id, coalesce(NEW.defender_losses, 0) * 5);
  END IF;
  PERFORM cf_war_add(w.id, NEW.defender_alliance_id, NULL, coalesce(NEW.attacker_losses, 0) * 5);
  RETURN NEW;
END $$;
DROP TRIGGER IF EXISTS trg_war_battle ON battle_logs;
CREATE TRIGGER trg_war_battle AFTER INSERT ON battle_logs FOR EACH ROW EXECUTE FUNCTION cf_war_on_battle();

-- The board of a war: alliances (kills + 100 a minute held) and the 10 best lords.
CREATE OR REPLACE FUNCTION cf_war_board(p_war uuid) RETURNS jsonb
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  WITH w AS (SELECT * FROM throne_wars WHERE id = p_war),
  holds AS (SELECT e.key::uuid AS alliance_id, e.value::numeric AS secs FROM w, jsonb_each_text(CASE WHEN w.status = 'DONE' THEN w.holds ELSE cf_throne_bank(w) END) e),
  kills AS (SELECT alliance_id, sum(points) AS kp FROM throne_war_points WHERE war_id = p_war GROUP BY alliance_id),
  al AS (SELECT coalesce(k.alliance_id, h.alliance_id) AS alliance_id, coalesce(k.kp, 0) AS kp, coalesce(h.secs, 0) AS secs
           FROM kills k FULL JOIN holds h ON h.alliance_id = k.alliance_id),
  ranked AS (SELECT al.*, kp + floor(secs / 60) * 100 AS pts, row_number() OVER (ORDER BY kp + floor(secs / 60) * 100 DESC) AS rk FROM al)
  SELECT jsonb_build_object('status', (SELECT status FROM w), 'ends_at', (SELECT ends_at FROM w),
    'winner', (SELECT a.tag FROM w JOIN alliances a ON a.id = w.winner_alliance_id),
    'alliances', coalesce((SELECT jsonb_agg(jsonb_build_object('rank', rk, 'alliance_id', r.alliance_id, 'tag', a.tag, 'kills', kp,
                   'held', round(secs), 'points', pts) ORDER BY rk) FROM ranked r LEFT JOIN alliances a ON a.id = r.alliance_id), '[]'::jsonb),
    'lords', coalesce((SELECT jsonb_agg(x ORDER BY (x->>'points')::bigint DESC) FROM (
                   SELECT jsonb_build_object('player_id', t.player_id, 'name', p.username, 'tag', a.tag, 'points', sum(t.points)) x
                     FROM throne_war_points t JOIN players p ON p.id = t.player_id LEFT JOIN alliances a ON a.id = t.alliance_id
                    WHERE t.war_id = p_war GROUP BY t.player_id, p.username, a.tag ORDER BY sum(t.points) DESC LIMIT 10) s), '[]'::jsonb))
$$;
REVOKE ALL ON FUNCTION cf_war_add(uuid, uuid, uuid, bigint), cf_war_board(uuid) FROM PUBLIC, anon, authenticated;

-- War chests when a war closes.
CREATE OR REPLACE FUNCTION cf_throne_rewards(p_war uuid) RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE w throne_wars; b jsonb; e jsonb; rk int; m record; tag text; i int := 0;
BEGIN
  SELECT * INTO w FROM throne_wars WHERE id = p_war FOR UPDATE;
  IF NOT FOUND OR w.rewarded THEN RETURN; END IF;
  b := cf_war_board(p_war);
  UPDATE throne_wars SET rewarded = true, ranking = b WHERE id = p_war;
  FOR e IN SELECT * FROM jsonb_array_elements(b->'alliances') LOOP
    CONTINUE WHEN (e->>'alliance_id') IS NULL OR (e->>'points')::bigint <= 0;
    rk := (e->>'rank')::int;
    FOR m IN SELECT id FROM players WHERE alliance_id = (e->>'alliance_id')::uuid AND NOT is_bot LOOP
      CASE rk
        WHEN 1 THEN PERFORM cf_give_gems(m.id, 1500); PERFORM cf_give_speedups(m.id, '{"60": 2}'); PERFORM cf_give_materials(m.id, '{"4": 1}');
        WHEN 2 THEN PERFORM cf_give_gems(m.id, 1000); PERFORM cf_give_speedups(m.id, '{"60": 1}'); PERFORM cf_give_materials(m.id, '{"3": 1}');
        WHEN 3 THEN PERFORM cf_give_gems(m.id, 600);  PERFORM cf_give_speedups(m.id, '{"15": 3}');
        ELSE        PERFORM cf_give_gems(m.id, 200);
      END CASE;
    END LOOP;
    PERFORM cf_system_message((e->>'alliance_id')::uuid, format('The Throne War is over: we finished #%s with %s war points. War chests are in every member''s vault.',
      rk, to_char((e->>'points')::bigint, 'FM999,999,999')));
  END LOOP;
  FOR e IN SELECT * FROM jsonb_array_elements(b->'lords') LOOP
    i := i + 1;
    CONTINUE WHEN (e->>'player_id')::uuid = '00000000-0000-0000-0000-000000000000';
    PERFORM cf_give_gems((e->>'player_id')::uuid, CASE WHEN i = 1 THEN 1000 WHEN i <= 3 THEN 600 ELSE 300 END);
  END LOOP;
END $$;
REVOKE ALL ON FUNCTION cf_throne_rewards(uuid) FROM PUBLIC, anon, authenticated;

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
      PERFORM cf_throne_rewards(w.id);   -- war chests (part 77)
    END IF;
  END LOOP;
END $$;

CREATE OR REPLACE FUNCTION royal_court(p_realm text DEFAULT NULL) RETURNS jsonb
LANGUAGE plpgsql STABLE SECURITY DEFINER SET search_path = public AS $$
DECLARE r text; rg throne_reigns; w throne_wars; nxt throne_wars; lastw uuid;
BEGIN
  r := coalesce(p_realm, (SELECT home_realm_id FROM players WHERE id = auth.uid()));
  rg := cf_reign(r);
  SELECT * INTO w FROM throne_wars WHERE realm_id = r AND status = 'ACTIVE' LIMIT 1;
  SELECT id INTO lastw FROM throne_wars WHERE realm_id = r AND status IN ('ACTIVE', 'DONE') ORDER BY starts_at DESC LIMIT 1;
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
    'ranking', CASE WHEN lastw IS NOT NULL THEN cf_war_board(lastw) END,   -- part 77
    'decree', (SELECT jsonb_build_object('kind', kind, 'until', until) FROM server_decrees WHERE until > now() ORDER BY created_at DESC LIMIT 1),
    'decree_ready', rg.king_id = auth.uid() AND (rg.decree_at IS NULL OR rg.decree_at < now() - interval '7 days'));
END $$;
