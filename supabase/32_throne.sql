-- ===== 32a: Throne War (from Iron Crown), merged with Landmarks =====
-- Each realm's Ancient Shrine becomes the Ancient Throne. The leader of the alliance holding it is the
-- realm's King and can hand out six royal titles to lords of the realm:
--   MARSHAL +15% attack     WARDEN +15% castle defence     ARCHITECT +20% build speed and production
--   TRAITOR -15% attack     FOOL -15% castle defence       TAXED -20% build speed and production
-- Lose the Throne and the titles fall with it.

UPDATE landmarks SET name = 'Ancient Throne', guardian_power = GREATEST(guardian_power, 5000) WHERE id LIKE '%:shrine';

CREATE TABLE IF NOT EXISTS royal_titles (
  realm_id    text NOT NULL REFERENCES realms(id) ON DELETE CASCADE,
  title       text NOT NULL CHECK (title IN ('MARSHAL','WARDEN','ARCHITECT','TRAITOR','FOOL','TAXED')),
  player_id   uuid NOT NULL REFERENCES players(id) ON DELETE CASCADE,
  granted_by  uuid REFERENCES players(id) ON DELETE SET NULL,
  alliance_id uuid,              -- the throne-holding alliance that granted it
  granted_at  timestamptz NOT NULL DEFAULT now(),
  PRIMARY KEY (realm_id, title),
  UNIQUE (player_id)
);
ALTER TABLE royal_titles ENABLE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS "royal titles are public" ON royal_titles;
CREATE POLICY "royal titles are public" ON royal_titles FOR SELECT TO authenticated USING (true);
GRANT SELECT ON royal_titles TO authenticated;

-- The King of a realm: the leader of the alliance holding its Ancient Throne (or nobody).
CREATE OR REPLACE FUNCTION cf_realm_king(p_realm text) RETURNS uuid
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT p.id FROM landmarks l JOIN players p ON p.alliance_id = l.holder_alliance_id AND p.alliance_role = 'LEADER'
   WHERE l.id = p_realm || ':shrine' AND l.holder_alliance_id IS NOT NULL LIMIT 1
$$;

-- A lord's title, if it is still valid (granted by the alliance that holds the Throne now).
CREATE OR REPLACE FUNCTION cf_title_of(p_player uuid) RETURNS text
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT t.title FROM royal_titles t JOIN landmarks l ON l.id = t.realm_id || ':shrine'
   WHERE t.player_id = p_player AND l.holder_alliance_id IS NOT DISTINCT FROM t.alliance_id AND l.holder_alliance_id IS NOT NULL
$$;

-- Title effect in percent: kind = 'atk', 'def' or 'eco'.
CREATE OR REPLACE FUNCTION cf_title_pct(p_player uuid, p_kind text) RETURNS int
LANGUAGE sql STABLE AS $$
  SELECT coalesce(CASE cf_title_of(p_player)
    WHEN 'MARSHAL'   THEN CASE p_kind WHEN 'atk' THEN 15 END
    WHEN 'TRAITOR'   THEN CASE p_kind WHEN 'atk' THEN -15 END
    WHEN 'WARDEN'    THEN CASE p_kind WHEN 'def' THEN 15 END
    WHEN 'FOOL'      THEN CASE p_kind WHEN 'def' THEN -15 END
    WHEN 'ARCHITECT' THEN CASE p_kind WHEN 'eco' THEN 20 END
    WHEN 'TAXED'     THEN CASE p_kind WHEN 'eco' THEN -20 END END, 0)
$$;

-- The royal court of a realm (yours if none given): king, titles, and whether you are the king.
CREATE OR REPLACE FUNCTION royal_court(p_realm text DEFAULT NULL) RETURNS jsonb
LANGUAGE plpgsql STABLE SECURITY DEFINER SET search_path = public AS $$
DECLARE r text; k uuid; ka uuid;
BEGIN
  r := coalesce(p_realm, (SELECT home_realm_id FROM players WHERE id = auth.uid()));
  k := cf_realm_king(r);
  SELECT holder_alliance_id INTO ka FROM landmarks WHERE id = r || ':shrine';
  RETURN jsonb_build_object(
    'realm_id', r,
    'king', (SELECT jsonb_build_object('id', p.id, 'name', p.username, 'tag', a.tag)
               FROM players p LEFT JOIN alliances a ON a.id = p.alliance_id WHERE p.id = k),
    'is_king', k IS NOT NULL AND k = auth.uid(),
    'titles', coalesce((SELECT jsonb_agg(jsonb_build_object('title', t.title, 'player_id', t.player_id, 'name', p.username))
                          FROM royal_titles t JOIN players p ON p.id = t.player_id
                         WHERE t.realm_id = r AND t.alliance_id IS NOT DISTINCT FROM ka AND ka IS NOT NULL), '[]'::jsonb),
    'my_title', cf_title_of(auth.uid()));
END $$;

-- The King grants a title to a lord of the realm (by name). Granting it again moves it.
CREATE OR REPLACE FUNCTION grant_title(p_title text, p_name text) RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE me players := cf_me_for_update(); t players; ka uuid;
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
  IF t.alliance_id IS NOT NULL THEN
    PERFORM cf_system_message(t.alliance_id, left(format('King %s named %s the realm''s %s.', me.username, t.username,
      CASE p_title WHEN 'MARSHAL' THEN 'Grand Marshal' WHEN 'WARDEN' THEN 'High Warden' WHEN 'ARCHITECT' THEN 'Royal Architect'
                   WHEN 'TRAITOR' THEN 'Exiled Traitor' WHEN 'FOOL' THEN 'Branded Fool' ELSE 'Taxed Vassal' END), 300));
  END IF;
END $$;

CREATE OR REPLACE FUNCTION revoke_title(p_title text) RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE me players := cf_me_for_update();
BEGIN
  IF cf_realm_king(me.home_realm_id) IS DISTINCT FROM me.id THEN RAISE EXCEPTION 'Only the King can revoke titles.'; END IF;
  DELETE FROM royal_titles WHERE realm_id = me.home_realm_id AND title = p_title;
END $$;

REVOKE ALL ON FUNCTION royal_court(text), grant_title(text, text), revoke_title(text) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION royal_court(text), grant_title(text, text), revoke_title(text) TO authenticated;

-- ===== 32b: royal titles take effect =====

-- Research bonuses (build speed and production) include talents and the Architect / Taxed titles.
CREATE OR REPLACE FUNCTION cf_research_bonus(p_player uuid, p_key text) RETURNS numeric
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT coalesce((research->>p_key)::int, 0) * (cf_research_def(p_key)).per_level
       + CASE p_key
           WHEN 'MASONRY'        THEN cf_talent_pct(talents, 'MASONS') + cf_title_pct(id, 'eco')
           WHEN 'DRILL_DOCTRINE' THEN cf_talent_pct(talents, 'DRILLMASTERS')
           WHEN 'CARTOGRAPHY'    THEN cf_talent_pct(talents, 'LOGISTICS')
           WHEN 'WEAPON_FORGING' THEN cf_talent_pct(talents, 'WARLORD')
           WHEN 'SIEGECRAFT'     THEN cf_talent_pct(talents, 'SIEGE_MASTER')
           WHEN 'FOOD_YIELD'     THEN cf_talent_pct(talents, 'STEWARDS') + cf_title_pct(id, 'eco')
           WHEN 'TIMBER_YIELD'   THEN cf_talent_pct(talents, 'STEWARDS') + cf_title_pct(id, 'eco')
           WHEN 'STONE_YIELD'    THEN cf_talent_pct(talents, 'STEWARDS') + cf_title_pct(id, 'eco')
           WHEN 'GOLD_YIELD'     THEN cf_talent_pct(talents, 'STEWARDS') + cf_title_pct(id, 'eco')
           ELSE 0 END
    FROM players WHERE id = p_player
$$;

-- Attack bonus: research, talents, gear, and the Marshal / Traitor titles.
CREATE OR REPLACE FUNCTION cf_attack_bonus(p_player uuid, p_target_type text) RETURNS numeric
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT GREATEST(0.1, 1 + (cf_research_bonus(p_player, 'WEAPON_FORGING')
            + CASE WHEN p_target_type IN ('STRONGHOLD','LANDMARK','CAMP') THEN cf_research_bonus(p_player, 'SIEGECRAFT') ELSE 0 END
            + CASE WHEN p_target_type = 'DRAGON' THEN cf_research_bonus(p_player, 'DRAGONLORE') ELSE 0 END
            + (SELECT cf_gear_total(gear, 'atk')
                    + CASE WHEN p_target_type IN ('STRONGHOLD','LANDMARK','CAMP') THEN cf_gear_total(gear, 'siege') ELSE 0 END
                 FROM players WHERE id = p_player)
            + cf_title_pct(p_player, 'atk')) / 100)
$$;

-- Castle defence on top of the troops: wall, traps, gear, Shieldwall, and the Warden / Fool titles.
CREATE OR REPLACE FUNCTION cf_wall_defense(d players, army jsonb) RETURNS numeric
LANGUAGE plpgsql STABLE AS $$
DECLARE n numeric := GREATEST(cf_unit_count(army), 1);
BEGIN
  RETURN d.wall_level * 120
    + cf_trap_count(d.traps, 'SPIKES')    * 14 * (1 + 0.5 * cf_tq(army, 'cavalry') / n)
    + cf_trap_count(d.traps, 'OIL')       * 20 * (1 + 0.5 * (cf_tq(army, 'infantry') + cf_tq(army, 'pikemen')) / n)
    + cf_trap_count(d.traps, 'CROSSBOWS') * 30 * (1 + 0.5 * (cf_tq(army, 'archers') + cf_tq(army, 'siege') + cf_tq(army, 'mages')) / n)
    + cf_tiered_power(cf_player_troops(d), d.troop_tiers)
      * (cf_gear_total(d.gear, 'def') + cf_talent_pct(d.talents, 'SHIELDWALL') + cf_title_pct(d.id, 'def')) / 100;
END $$;
