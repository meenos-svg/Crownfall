-- Part 127: read-only lookups for the Discord bot (!player, !alliance, weekly leaderboard).
-- Public info only (name, power, castle, realm, alliance). No coordinates, resources or ids.
-- Callable with the anon key, the same public key the app ships with.

CREATE OR REPLACE FUNCTION bot_player(p_name text) RETURNS jsonb
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT coalesce(jsonb_agg(x ORDER BY (x->>'exact')::boolean DESC,
    (x->>'power')::bigint DESC), '[]'::jsonb)
  FROM (
    SELECT jsonb_build_object(
      'name', p.username, 'power', p.power, 'castle', p.keep_level,
      'realm', r.name, 'role', p.alliance_role,
      'alliance', a.name, 'tag', a.tag,
      'rank', (SELECT count(*) + 1 FROM players q
               WHERE q.home_realm_id = p.home_realm_id AND NOT q.is_bot
                 AND q.power > p.power),
      'exact', lower(p.username) = lower(trim(p_name))
    ) AS x
    FROM players p
    JOIN realms r ON r.id = p.home_realm_id
    LEFT JOIN alliances a ON a.id = p.alliance_id
    WHERE NOT p.is_bot AND length(trim(p_name)) >= 2
      AND p.username ILIKE '%' || replace(replace(trim(p_name), '%', ''), '_', '\_') || '%'
    ORDER BY lower(p.username) = lower(trim(p_name)) DESC, p.power DESC
    LIMIT 5
  ) s
$$;

CREATE OR REPLACE FUNCTION bot_alliance(p_tag text) RETURNS jsonb
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT coalesce(jsonb_agg(x ORDER BY (x->>'power')::bigint DESC), '[]'::jsonb)
  FROM (
    SELECT jsonb_build_object(
      'name', a.name, 'tag', a.tag, 'motto', a.motto, 'realm', r.name,
      'members', a.member_count, 'power', a.total_power,
      'open', a.open_join, 'min_power', a.min_power,
      'leader', (SELECT username FROM players WHERE id = a.leader_id),
      'rank', (SELECT count(*) + 1 FROM alliances b
               WHERE b.realm_id = a.realm_id AND b.total_power > a.total_power)
    ) AS x
    FROM alliances a JOIN realms r ON r.id = a.realm_id
    WHERE length(trim(p_tag)) >= 2
      AND (lower(a.tag) = lower(trim(p_tag))
           OR a.name ILIKE '%' || replace(replace(trim(p_tag), '%', ''), '_', '\_') || '%')
    ORDER BY lower(a.tag) = lower(trim(p_tag)) DESC, a.total_power DESC
    LIMIT 5
  ) s
$$;

CREATE OR REPLACE FUNCTION bot_leaderboard() RETURNS jsonb
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT jsonb_build_object(
    'lords', (SELECT coalesce(jsonb_agg(x), '[]'::jsonb) FROM (
      SELECT jsonb_build_object('name', p.username, 'power', p.power,
        'castle', p.keep_level, 'realm', r.name, 'tag', a.tag) AS x
      FROM players p JOIN realms r ON r.id = p.home_realm_id
      LEFT JOIN alliances a ON a.id = p.alliance_id
      WHERE NOT p.is_bot ORDER BY p.power DESC LIMIT 10) s),
    'alliances', (SELECT coalesce(jsonb_agg(x), '[]'::jsonb) FROM (
      SELECT jsonb_build_object('name', a.name, 'tag', a.tag, 'power', a.total_power,
        'members', a.member_count, 'realm', r.name) AS x
      FROM alliances a JOIN realms r ON r.id = a.realm_id
      ORDER BY a.total_power DESC LIMIT 10) s),
    'lords_total', (SELECT count(*) FROM players WHERE NOT is_bot)
  )
$$;

REVOKE ALL ON FUNCTION bot_player(text), bot_alliance(text), bot_leaderboard() FROM public;
GRANT EXECUTE ON FUNCTION bot_player(text), bot_alliance(text), bot_leaderboard()
  TO anon, authenticated;

SELECT 'part 127 ok' AS done;
