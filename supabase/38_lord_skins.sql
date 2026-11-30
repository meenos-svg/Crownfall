-- ===== 38: lord portraits: each lord picks which painted lord they appear as =====

ALTER TABLE players ADD COLUMN IF NOT EXISTS lord_skin text NOT NULL DEFAULT 'IRON_LORD';
GRANT SELECT (lord_skin) ON players TO authenticated;

CREATE OR REPLACE FUNCTION set_lord_skin(p_skin text) RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE me players := cf_me_for_update();
BEGIN
  IF p_skin !~ '^[A-Z_]{2,24}$' THEN RAISE EXCEPTION 'Unknown lord portrait.'; END IF;
  UPDATE players SET lord_skin = p_skin WHERE id = me.id;
END $$;
REVOKE ALL ON FUNCTION set_lord_skin(text) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION set_lord_skin(text) TO authenticated;

-- lord_profile from part 16, now with the lord's portrait
CREATE OR REPLACE FUNCTION lord_profile(p_player uuid) RETURNS jsonb
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT jsonb_build_object(
    'id', p.id, 'username', p.username, 'avatar', p.avatar, 'avatar_url', p.avatar_url,
    'motto', p.motto, 'lord_skin', p.lord_skin, 'keep_level', p.keep_level, 'power', p.power, 'honor', p.honor,
    'is_bot', p.is_bot, 'realm_id', p.home_realm_id, 'realm_name', r.name,
    'x', p.pos_x / 14, 'y', p.pos_y / 14,
    'alliance_id', a.id, 'alliance_tag', a.tag, 'alliance_name', a.name, 'alliance_role', p.alliance_role,
    'created_at', p.created_at,
    'attacks_won',   (SELECT count(*) FROM battle_logs WHERE attacker_id = p.id AND victory AND battle_type <> 'GATHER'),
    'attacks_lost',  (SELECT count(*) FROM battle_logs WHERE attacker_id = p.id AND NOT victory AND battle_type <> 'GATHER'),
    'defenses_won',  (SELECT count(*) FROM battle_logs WHERE defender_id = p.id AND NOT victory),
    'defenses_lost', (SELECT count(*) FROM battle_logs WHERE defender_id = p.id AND victory),
    'troops_slain',  coalesce((SELECT sum(defender_losses) FROM battle_logs WHERE attacker_id = p.id), 0)
                   + coalesce((SELECT sum(attacker_losses) FROM battle_logs WHERE defender_id = p.id), 0),
    'troops_lost',   coalesce((SELECT sum(attacker_losses) FROM battle_logs WHERE attacker_id = p.id), 0)
                   + coalesce((SELECT sum(defender_losses) FROM battle_logs WHERE defender_id = p.id), 0),
    'gathers',       (SELECT count(*) FROM battle_logs WHERE attacker_id = p.id AND battle_type = 'GATHER'),
    'rallies_joined',(SELECT count(*) FROM rally_participants WHERE player_id = p.id),
    'landmarks_garrisoned', (SELECT count(*) FROM landmark_garrisons WHERE player_id = p.id)
  )
  FROM players p
  LEFT JOIN realms r ON r.id = p.home_realm_id
  LEFT JOIN alliances a ON a.id = p.alliance_id
  WHERE p.id = p_player
$$;
REVOKE ALL ON FUNCTION lord_profile(uuid) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION lord_profile(uuid) TO authenticated;
