-- ===== 33a: lock down player data =====
-- Until now any signed-in app could read every column of every player: resources, troops, gear and
-- more. From here other lords' rows only show public facts (name, castle, keep, power, alliance, avatar);
-- the rest is yours alone, through my_player(). Scouting is now the only way to see an enemy's secrets.

CREATE OR REPLACE FUNCTION my_player() RETURNS players
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT * FROM players WHERE id = auth.uid()
$$;
REVOKE ALL ON FUNCTION my_player() FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION my_player() TO authenticated;

REVOKE SELECT ON players FROM anon, authenticated;
GRANT SELECT (id, username, home_realm_id, pos_x, pos_y, keep_level, power, honor, shield_until,
              alliance_id, alliance_role, alliance_rank, alliance_joined_at,
              active_visit_realm_id, visit_expires_at, created_at, is_bot,
              avatar, avatar_url, motto, last_seen_at, campaign_stage)
  ON players TO authenticated;
