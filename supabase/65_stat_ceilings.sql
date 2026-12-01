-- Part 65: the master stat ceilings (phase 2) and open-field casualties at landmarks (phase 4). Run after part 64.
-- Ceilings (all sources combined): ATK +425%, DEF +361%, HP +350.5% per class; damage mitigation 40%; lethality 58%
-- (73% for mages); construction / research speed +301%; training speed +267.5%; march 256,000 troops; rally 1,000,000;
-- 6 march queues; Battlefield Triage 15%; upkeep cut 50% (part 64).

CREATE OR REPLACE FUNCTION cf_cap(p_kind text) RETURNS numeric
LANGUAGE sql IMMUTABLE AS $$
  SELECT CASE p_kind WHEN 'atk' THEN 425 WHEN 'def' THEN 361 WHEN 'hp' THEN 350.5 WHEN 'red' THEN 40 WHEN 'pierce' THEN 58
    WHEN 'pierce_mages' THEN 73 WHEN 'build_speed' THEN 301 WHEN 'research_speed' THEN 301 WHEN 'train_speed' THEN 267.5
    WHEN 'march_cap' THEN 256000 WHEN 'rally_cap' THEN 1000000 WHEN 'march_slots' THEN 6 WHEN 'triage' THEN 15 END
$$;

-- Rally capacity: Hall of War base + research, with titles, capped at 1,000,000.
CREATE OR REPLACE FUNCTION cf_rally_cap(p players) RETURNS bigint
LANGUAGE sql STABLE AS $$
  SELECT LEAST(round((cf_rally_base(p.alliance_hall_level) + cf_rstat(p.research, 'rally_cap')) * (1 + cf_title_pct(p.id, 'rally_cap') / 100.0)),
               cf_cap('rally_cap'))::bigint
$$;

CREATE OR REPLACE FUNCTION cf_march_slots_of(p players) RETURNS int
LANGUAGE sql STABLE AS $$ SELECT LEAST(cf_march_slots(p.research) + cf_vip_table(cf_vip_level(p.vip_points), 'marches'), cf_cap('march_slots')::int) $$;

-- Construction, training and research speed bonuses stop at their ceilings.
CREATE OR REPLACE FUNCTION cf_research_bonus_raw(p_player uuid, p_key text) RETURNS numeric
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

CREATE OR REPLACE FUNCTION cf_research_bonus(p_player uuid, p_key text) RETURNS numeric
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT CASE p_key WHEN 'MASONRY' THEN LEAST(b, cf_cap('build_speed')) WHEN 'DRILL_DOCTRINE' THEN LEAST(b, cf_cap('train_speed')) ELSE b END
    FROM (SELECT cf_research_bonus_raw(p_player, p_key) AS b) x
$$;

-- The snapshot applies every ceiling once, at the end.
CREATE OR REPLACE FUNCTION cf_stat_snapshot(p players, p_target text DEFAULT 'KINGDOM', p_rally boolean DEFAULT false, p_home boolean DEFAULT false)
RETURNS jsonb LANGUAGE plpgsql STABLE SECURITY DEFINER SET search_path = public AS $$
DECLARE
  r jsonb := coalesce(p.research, '{}'::jsonb); g jsonb := coalesce(p.gear_stats, '{}'::jsonb); t jsonb := coalesce(p.talents, '{}'::jsonb);
  b jsonb; res jsonb; c text; cap jsonb; tot jsonb := '{}'::jsonb; k text; atk0 numeric; def0 numeric; hp0 numeric; heroes numeric := 0; hb jsonb;
BEGIN
  hb := cf_hero_bonus(p, p_home);   -- the leading heroes (part 58)
  -- Lv 25 resource plots: Sawmill +1.5% ranged & siege DEF, Quarry +1.5% infantry & trap HP, Gold Mine +1.5% cavalry & mage ATK
  cap := jsonb_build_object(
    'def_archers', CASE WHEN p.lumber_level >= 25 THEN 1.5 ELSE 0 END, 'def_siege', CASE WHEN p.lumber_level >= 25 THEN 1.5 ELSE 0 END,
    'hp_infantry', CASE WHEN p.quarry_level >= 25 THEN 1.5 ELSE 0 END, 'trap_hp', CASE WHEN p.quarry_level >= 25 THEN 1.5 ELSE 0 END,
    'atk_cavalry', CASE WHEN p.mint_level >= 25 THEN 1.5 ELSE 0 END, 'atk_mages', CASE WHEN p.mint_level >= 25 THEN 1.5 ELSE 0 END);
  atk0 := cf_parts_sum(cf_atk_parts(p, p_target)) + cf_rstat(r, 'atk_global')
          + CASE WHEN p.frenzy_until > now() THEN 5 ELSE 0 END
          + CASE WHEN p.horn_until > now() THEN 10 ELSE 0 END;   -- War Horn (part 61)   -- War Frenzy (part 59)                      -- research, talents, gear, title, VIP, alliance
  def0 := cf_parts_sum(cf_def_parts(p)) + cf_rstat(r, 'def_global') + CASE WHEN p.ward_until > now() THEN 10 ELSE 0 END;   -- Iron Ward
  hp0  := cf_lord_level(p.honor) + CASE WHEN p_home THEN p.keep_level ELSE 0 END                    -- building passive: the Keep guards its own
          + cf_rstat(r, 'hp_global') + cf_gear_stat(g, 'hp_all') + cf_talent_pct(t, 'VITALITY') + heroes
          + cf_title_pct(p.id, 'hp');   -- royal titles (part 60)
  b := jsonb_build_object('atk', atk0 + heroes, 'def', def0 + heroes, 'hp', hp0,
    'dealt', CASE WHEN p_rally THEN 18 ELSE 0 END + cf_rstat(r, 'dealt'),
    'red', cf_rstat(r, 'red'),
    'pierce', cf_rstat(r, 'pierce') + cf_gear_stat(g, 'lethality') + coalesce((hb->>'lethality')::numeric, 0),   -- + hero lethality (part 63)
    'charge', cf_rstat(r, 'charge'), 'breach', cf_rstat(r, 'breach'),
    'trap_hp', cf_rstat(r, 'trap_hp') + (cap->>'trap_hp')::numeric + coalesce((hb->>'trap_hp')::numeric, 0), 'hp_infantry', (cap->>'hp_infantry')::numeric, 'wall_buff', p.wall_level * 3,
    'hp_mages', cf_rstat(r, 'hp_mages'), 'pierce_mages', cf_rstat(r, 'pierce_mages') + coalesce((hb->>'pierce_mages')::numeric, 0), 'dealt_mages', cf_rstat(r, 'spell'), 'skill_names', coalesce(hb->'names', '[]'::jsonb));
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
  res := tot || jsonb_build_object(
    'battle', b,
    'build_speed', cf_research_bonus(p.id, 'MASONRY'),                                                -- research + Masons + gear + Academy passive + title
    'research_speed', cf_rstat(r, 'research_speed') + GREATEST(p.academy_level, 1)   -- Academy: +1% per level
                      + cf_talent_pct(t, 'SCHOLARS') + cf_gear_stat(g, 'research_speed') + cf_title_pct(p.id, 'research'),
    'train_speed', cf_research_bonus(p.id, 'DRILL_DOCTRINE'),                                         -- research + Drillmasters + gear + VIP
    'march_speed', cf_research_bonus(p.id, 'CARTOGRAPHY') + coalesce((hb->>'march_speed')::numeric, 0),                                            -- research + gear + VIP
    'march_cap', round((cf_march_base(p.keep_level) + cf_rstat(r, 'march_cap') + cf_talent_pct(t, 'MARSHAL') + coalesce((hb->>'march_cap')::numeric, 0) + cf_title_pct(p.id, 'march_cap'))
                 * (1 + cf_vip_pct(p.id, 'march_cap') / 100.0)),   -- VIP 11: +10%
    'rally_cap', round((cf_rally_base(p.alliance_hall_level) + cf_rstat(r, 'rally_cap')) * (1 + cf_title_pct(p.id, 'rally_cap') / 100.0)),
    'reinforce_cap', cf_embassy_cap(p), 'helps', cf_max_helps(p.embassy_level), 'hero_slots', cf_hero_slots(p.keep_level),
    'watch', p.watchtower_level, 'upkeep', CASE WHEN p.farm_level >= 25 THEN -2 ELSE 0 END, 'free_finish', cf_free_finish_secs(p),
    'trap_cap', cf_player_trap_cap(p), 'wall_hp', cf_wall_hp(p),
    'gather_food', cf_rstat(r, 'gather_food') + cf_talent_pct(t, 'STEWARDS') + cf_gear_stat(g, 'gather_speed') + coalesce((hb->>'gather_food')::numeric, 0) + cf_title_pct(p.id, 'gather'),
    'gather_timber', cf_rstat(r, 'gather_timber') + cf_talent_pct(t, 'STEWARDS') + cf_gear_stat(g, 'gather_speed') + coalesce((hb->>'gather_timber')::numeric, 0) + cf_title_pct(p.id, 'gather'),
    'gather_stone', cf_rstat(r, 'gather_stone') + cf_talent_pct(t, 'STEWARDS') + cf_gear_stat(g, 'gather_speed') + coalesce((hb->>'gather_stone')::numeric, 0) + cf_title_pct(p.id, 'gather'),
    'gather_gold', cf_rstat(r, 'gather_gold') + cf_talent_pct(t, 'STEWARDS') + cf_gear_stat(g, 'gather_speed') + coalesce((hb->>'gather_gold')::numeric, 0) + cf_title_pct(p.id, 'gather'),
    'production', cf_rstat(r, 'food_yield') + cf_talent_pct(t, 'STEWARDS'),
    'trap_atk', cf_gear_stat(g, 'trap_atk') + coalesce((hb->>'trap_atk')::numeric, 0),
    'lethality', cf_rstat(r, 'pierce') + cf_gear_stat(g, 'lethality') + coalesce((hb->>'lethality')::numeric, 0),
    'beds', cf_player_beds(p), 'lord_level', cf_lord_level(p.honor), 'heroes', cf_heroes_power(p.id), 'frenzy', p.frenzy_until > now(), 'title', cf_title_of(p.id), 'vip', cf_vip_level(p.vip_points), 'march_slots', cf_march_slots_of(p), 'builder2', cf_has_builder2(p), 'hero_bonus', hb, 'gear_power', cf_gear_stat(g, 'power'));
  -- master stat ceilings (part 65)
  FOREACH k IN ARRAY cf_troop_keys() LOOP
    FOREACH c IN ARRAY ARRAY['atk', 'def', 'hp'] LOOP
      res := res || jsonb_build_object(c || '_' || k, LEAST((res->>(c || '_' || k))::numeric, cf_cap(c)));
    END LOOP;
  END LOOP;
  b := res->'battle';
  b := b || jsonb_build_object('red', LEAST((b->>'red')::numeric, cf_cap('red')),
                               'pierce', LEAST((b->>'pierce')::numeric, cf_cap('pierce')),
                               'pierce_mages', LEAST((b->>'pierce_mages')::numeric, cf_cap('pierce_mages') - LEAST((b->>'pierce')::numeric, cf_cap('pierce'))));
  RETURN res || jsonb_build_object('battle', b,
    'research_speed', LEAST((res->>'research_speed')::numeric, cf_cap('research_speed')),
    'march_cap', LEAST((res->>'march_cap')::numeric, cf_cap('march_cap')),
    'rally_cap', LEAST((res->>'rally_cap')::numeric, cf_cap('rally_cap')),
    'lethality', LEAST((res->>'lethality')::numeric, cf_cap('pierce')),
    'caps', jsonb_build_object('atk', cf_cap('atk'), 'def', cf_cap('def'), 'hp', cf_cap('hp'), 'red', cf_cap('red'),
      'march_cap', cf_cap('march_cap'), 'rally_cap', cf_cap('rally_cap'), 'march_slots', cf_cap('march_slots')));
END $$;

-- Battlefield Triage returns at most 15% of the dead.
CREATE OR REPLACE FUNCTION cf_hospitalize(p_player uuid, p_before jsonb, p_after jsonb, p_frac numeric) RETURNS bigint
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE
  pl players; k text; lost bigint; want jsonb := '{}'::jsonb; total bigint := 0; free bigint; scale numeric;
  adm jsonb; added bigint; extra jsonb := '{}'::jsonb; etotal bigint := 0; tri numeric;
BEGIN
  SELECT * INTO pl FROM players WHERE id = p_player;
  IF NOT FOUND THEN RETURN 0; END IF;
  FOREACH k IN ARRAY cf_troop_keys() LOOP
    lost := GREATEST(cf_tq(p_before, k) - cf_tq(p_after, k), 0);
    IF floor(lost * p_frac) > 0 THEN want := want || jsonb_build_object(k, floor(lost * p_frac)::bigint); total := total + floor(lost * p_frac); END IF;
  END LOOP;
  free := GREATEST(cf_player_beds(pl) - cf_unit_count(pl.wounded) - cf_unit_count(pl.heal_troops), 0);
  scale := CASE WHEN total = 0 THEN 0 ELSE LEAST(1, free::numeric / total) END;
  adm := cf_scale_troops(want, scale);
  added := cf_unit_count(adm);
  -- Battlefield Triage: some of the dead come back wounded while beds remain
  tri := LEAST(cf_rstat(pl.research, 'triage'), cf_cap('triage'));
  IF p_frac < 1 AND tri > 0 AND free - added > 0 THEN
    FOREACH k IN ARRAY cf_troop_keys() LOOP
      lost := GREATEST(cf_tq(p_before, k) - cf_tq(p_after, k), 0) - cf_tq(adm, k);
      IF floor(lost * tri / 100) > 0 THEN extra := extra || jsonb_build_object(k, floor(lost * tri / 100)::bigint); etotal := etotal + floor(lost * tri / 100); END IF;
    END LOOP;
    IF etotal > 0 THEN
      extra := cf_scale_troops(extra, LEAST(1, (free - added)::numeric / etotal));
      adm := cf_add_troops(adm, extra); added := cf_unit_count(adm);
    END IF;
  END IF;
  IF added = 0 THEN RETURN 0; END IF;
  UPDATE players SET wounded = cf_add_troops(wounded, adm) WHERE id = p_player;
  RETURN added;
END $$;

-- Landmark fights are open-field battles: 60% of the fallen go to hospital (guardian fights are PvE: all of them).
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
  PERFORM cf_hospitalize(att.id, m.troops_json, v_left, CASE WHEN v_old IS NULL THEN 1.0 ELSE 0.6 END);   -- part 65

  IF v_old IS NOT NULL THEN
    PERFORM cf_pay_landmark(l.id);
    FOR g IN SELECT * FROM landmark_garrisons WHERE landmark_id = l.id FOR UPDATE LOOP
      v_gleft := cf_scale_troops(g.troops_json, 1 - c.def_loss);
      v_def_losses := v_def_losses + cf_unit_count(g.troops_json) - cf_unit_count(v_gleft);
      PERFORM cf_hospitalize(g.player_id, g.troops_json, v_gleft, 0.6);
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
