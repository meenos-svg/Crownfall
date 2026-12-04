-- Part 136: the last lord talent passives get their server hooks (they showed "arrives in a later update").
--
--   stamina_regen        Stamina Recovery I          cf_stamina_secs: 300 s / (1 + VIP % + talent %)
--   load                 Caravan Load Capacity       every troop-load formula (gathering, plunder, rally plunder)
--   monster_march_speed  Monster Slayer March        cf_atech_travel: marches to monsters and dragons
--   pve_dmg              Monster Slayer March        monster hunts; boss rallies (each joiner's share)
--   heal_cost            Expanded Infirmary          cf_heal_price_pct (the stat is negative: -1% per rank)
--   heal_speed           Field Medic                 start_heal
--   trap_build_speed     Bastion Engineer            build_traps
--   garrison_def         Garrison Arcane Watch       +DEF for every troop class when defending at home
--   siege_vs_walls       Siege Demolition            cf_battle_sim: siege damage to the wall and its traps
-- Also: Sovereign's Sanctuary's "+20% Mage damage when defending" (part 134 only gave the trap half).
--
-- Run after part 135. Each hook must find its spot, or the whole part stops.

-- talent load of a player (used where only the id is at hand)
CREATE OR REPLACE FUNCTION cf_tload(p_id uuid) RETURNS numeric LANGUAGE sql STABLE AS $$
  SELECT coalesce((SELECT cf_tstat(talents, 'load') FROM players WHERE id = p_id), 0)
$$;
REVOKE EXECUTE ON FUNCTION cf_tload(uuid) FROM PUBLIC, anon;

-- stamina: VIP and Stamina Recovery together
CREATE OR REPLACE FUNCTION cf_stamina_secs(p players) RETURNS numeric LANGUAGE sql STABLE AS $$
  SELECT 300 / (1 + (cf_vip_table(cf_vip_level(p.vip_points), 'stamina') + cf_tstat(p.talents, 'stamina_regen')) / 100.0)
$$;

-- healing price: Expanded Infirmary's heal_cost is negative
CREATE OR REPLACE FUNCTION cf_heal_price_pct(p players) RETURNS numeric LANGUAGE sql STABLE SECURITY DEFINER SET search_path TO 'public' AS $$
  SELECT GREATEST(100 - cf_vip_pct(p.id, 'heal') - cf_research_bonus(p.id, 'HERBOLOGY') + round(cf_tstat(p.talents, 'heal_cost')), 25)::numeric
$$;

-- battle sheet extras at home: Garrison Arcane Watch DEF, Sanctuary's Mage damage
CREATE OR REPLACE FUNCTION cf_skill_battle(p players, p_home boolean) RETURNS jsonb LANGUAGE sql STABLE AS $$
  SELECT CASE WHEN NOT p_home AND cf_skill_armed(p.skill_state, 'ACT_W03B') THEN
           jsonb_build_object('dealt_infantry', 15, 'dealt_cavalry', 15, 'dealt_archers', 15, 'dealt_siege', 15,
                              'dealt_pikemen', 15, 'dealt_mages', 15, 'pierce_mages', 15)
         ELSE '{}'::jsonb END
      || CASE WHEN p_home AND cf_skill_live(p.skill_state, 'ACT_B03') THEN jsonb_build_object('trap_atk', 20, 'dealt_mages', 20) ELSE '{}'::jsonb END
      || CASE WHEN p_home AND cf_tstat(p.talents, 'garrison_def') > 0 THEN
           (SELECT jsonb_object_agg('def_' || k, cf_tstat(p.talents, 'garrison_def')) FROM unnest(cf_troop_keys()) k)
         ELSE '{}'::jsonb END
$$;

-- ---------------------------------------------------------------- hooks (each must find its spot)
DO $$
DECLARE d text; d2 text; f text;
BEGIN
  -- troop load: every "alliance load" term gains the talent load of the same player
  -- (dispatch_march has an old 8-argument overload with no load term; only the versions with one are touched)
  FOREACH f IN ARRAY ARRAY['dispatch_march', 'cf_resolve_tile_march', 'cf_resolve_march', 'cf_resolve_rally'] LOOP
    SELECT pg_get_functiondef(p.oid) INTO d FROM pg_proc p JOIN pg_namespace n ON n.oid = p.pronamespace
     WHERE n.nspname = 'public' AND p.proname = f AND p.prosrc ~ 'troop_load_pct';
    IF d IS NULL THEN RAISE EXCEPTION 'part 136: % with a load term not found', f; END IF;
    IF position('cf_tload' IN d) = 0 THEN
      d2 := regexp_replace(d, 'cf_atech\(([a-z_.]+), ''troop_load_pct''\)', '(cf_atech(\1, ''troop_load_pct'') + cf_tload(\1))', 'g');
      IF d2 = d THEN RAISE EXCEPTION 'part 136: load term not found in %', f; END IF;
      EXECUTE d2;
    END IF;
    d := NULL;
  END LOOP;

  -- march speed to monsters and dragons
  d := pg_get_functiondef('cf_atech_travel'::regproc);
  IF position('monster_march_speed''' IN d) = 0 THEN
    d2 := replace(d, 'cf_atech(p_player, ''monster_march_speed_pct'')',
                     '(cf_atech(p_player, ''monster_march_speed_pct'') + coalesce((SELECT cf_tstat(talents, ''monster_march_speed'') FROM players WHERE id = p_player), 0))');
    IF d2 = d THEN RAISE EXCEPTION 'part 136: monster march term not found in cf_atech_travel'; END IF;
    EXECUTE d2;
  END IF;

  -- damage to monsters (hunts)
  d := pg_get_functiondef('cf_resolve_monster_march'::regproc);
  IF position('pve_dmg' IN d) = 0 THEN
    d2 := replace(d, '* (1 + cf_atech(att.id, ''pve_monster_dmg_pct'') / 100.0);',
                     '* (1 + cf_atech(att.id, ''pve_monster_dmg_pct'') / 100.0) * (1 + cf_tstat(att.talents, ''pve_dmg'') / 100.0);');
    IF d2 = d THEN RAISE EXCEPTION 'part 136: hunt damage line not found in cf_resolve_monster_march'; END IF;
    EXECUTE d2;
  END IF;

  -- damage to bosses (rallies): each joiner's share counts with their own talent
  d := pg_get_functiondef('cf_resolve_boss_rally'::regproc);
  IF position('pve_dmg' IN d) = 0 THEN
    d2 := replace(d, 'SELECT coalesce(sum(power), 0) INTO v_total FROM rally_participants WHERE rally_id = r.id;',
                     'SELECT coalesce(sum(rp.power * (1 + coalesce(cf_tstat(pl.talents, ''pve_dmg''), 0) / 100.0)), 0) INTO v_total FROM rally_participants rp LEFT JOIN players pl ON pl.id = rp.player_id WHERE rp.rally_id = r.id;');
    IF d2 = d THEN RAISE EXCEPTION 'part 136: boss rally total not found in cf_resolve_boss_rally'; END IF;
    EXECUTE d2;
  END IF;

  -- healing speed
  d := pg_get_functiondef('start_heal'::regproc);
  IF position('''heal_speed'') + cf_tstat' IN d) = 0 THEN
    d2 := replace(d, 'cf_rstat(p.research, ''heal_speed'')', 'cf_rstat(p.research, ''heal_speed'') + cf_tstat(p.talents, ''heal_speed'')');
    IF d2 = d THEN RAISE EXCEPTION 'part 136: heal speed term not found in start_heal'; END IF;
    EXECUTE d2;
  END IF;

  -- trap building speed
  d := pg_get_functiondef('build_traps'::regproc);
  IF position('cf_tstat(p.talents, ''trap_build_speed'')' IN d) = 0 THEN
    d2 := replace(d, 'cf_rstat(p.research, ''trap_build_speed'')', '(cf_rstat(p.research, ''trap_build_speed'') + cf_tstat(p.talents, ''trap_build_speed''))');
    IF d2 = d THEN RAISE EXCEPTION 'part 136: trap speed term not found in build_traps'; END IF;
    EXECUTE d2;
  END IF;

  -- Siege Demolition: carried on the battle sheet ...
  d := pg_get_functiondef('cf_stat_snapshot(players,text,boolean,boolean)'::regprocedure);
  IF position('siege_walls' IN d) = 0 THEN
    d2 := replace(d, '''skill_names'', coalesce(hb->''names''', '''siege_walls'', cf_tstat(t, ''siege_vs_walls''), ''skill_names'', coalesce(hb->''names''');
    IF d2 = d THEN RAISE EXCEPTION 'part 136: battle sheet end not found in cf_stat_snapshot'; END IF;
    EXECUTE d2;
  END IF;

  -- ... and used where siege hits the wall and the wall traps
  SELECT pg_get_functiondef(p.oid) INTO d FROM pg_proc p JOIN pg_namespace n ON n.oid = p.pronamespace
   WHERE n.nspname = 'public' AND p.proname = 'cf_battle_sim';
  IF position('siege_walls' IN d) = 0 THEN
    d2 := replace(d, 'floor(cf_sim_dmg(eff, ea[i], 18, 3, dx, red) * brk)',
                     'floor(cf_sim_dmg(eff, ea[i], 18, 3, dx, red) * brk * (1 + coalesce((p_att_buff->>''siege_walls'')::float8, 0) / 100))');
    IF d2 = d THEN RAISE EXCEPTION 'part 136: wall damage not found in cf_battle_sim'; END IF;
    d := d2;
    d2 := replace(d, 'cf_bq_counter(''siege'', ''traps'') * cad, dx, red) * brk / teh[t]',
                     'cf_bq_counter(''siege'', ''traps'') * cad, dx, red) * brk * (1 + coalesce((p_att_buff->>''siege_walls'')::float8, 0) / 100) / teh[t]');
    IF d2 = d THEN RAISE EXCEPTION 'part 136: trap damage not found in cf_battle_sim'; END IF;
    EXECUTE d2;
  END IF;
END $$;
