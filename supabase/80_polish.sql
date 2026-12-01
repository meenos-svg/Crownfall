-- Part 80: polish from the backlog: battle reports give 600-tile grid coordinates, Lv 24 scout reports list
-- buildings and research again, and the Daily Activity research task counts as done once every research is maxed.
-- Run after part 79.

-- Every Academy research at its top level (the research task then counts as done, like a maxed Castle 25 for building).
CREATE OR REPLACE FUNCTION cf_research_maxed(p players) RETURNS boolean
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT NOT EXISTS (SELECT 1 FROM research_nodes n WHERE coalesce((coalesce(p.research, '{}'::jsonb) ->> n.key)::int, 0) < n.max_level)
$$;
REVOKE ALL ON FUNCTION cf_research_maxed(players) FROM PUBLIC, anon, authenticated;

-- Today's activity with the automatic tasks applied.
CREATE OR REPLACE FUNCTION cf_act_now(p players) RETURNS jsonb
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT CASE WHEN cf_research_maxed(p) AND NOT coalesce(a->'done' ? 'RESEARCH', false)
              THEN cf_act_apply(a, 'RESEARCH', 1, p.keep_level) ELSE a END
    FROM (SELECT cf_act_apply(p.activity, 'NONE', 0, p.keep_level) AS a) x
$$;
REVOKE ALL ON FUNCTION cf_act_now(players) FROM PUBLIC, anon, authenticated;

CREATE OR REPLACE FUNCTION my_activity() RETURNS jsonb
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT jsonb_build_object('pts', coalesce((a->>'pts')::int, 0), 'claimed', a->'claimed', 'done', a->'done',
    'bracket', CASE WHEN p.keep_level >= 20 THEN 18 WHEN p.keep_level >= 13 THEN 8 WHEN p.keep_level >= 7 THEN 3 ELSE 1 END,
    'tasks', (SELECT jsonb_agg(jsonb_build_object('key', k, 'target', (cf_act_task(k)).target, 'pts', (cf_act_task(k)).pts,
        'progress', coalesce((a->'p'->>k)::numeric, 0), 'traps', CASE WHEN k = 'TRAIN' THEN coalesce((a->'p'->>'TRAPS')::numeric, 0) END,
        'done', a->'done' ? k) ORDER BY o) FROM unnest(cf_act_keys()) WITH ORDINALITY u(k, o)))
    FROM players p, LATERAL (SELECT cf_act_now(p) AS a) x
   WHERE p.id = auth.uid()
$$;

CREATE OR REPLACE FUNCTION claim_activity_chest(p_tier int) RETURNS jsonb
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE me players := cf_me_for_update(); a jsonb := cf_act_now(me);
        m int := CASE WHEN me.keep_level >= 20 THEN 18 WHEN me.keep_level >= 13 THEN 8 WHEN me.keep_level >= 7 THEN 3 ELSE 1 END; h text;
BEGIN
  IF p_tier NOT IN (20, 40, 60, 80, 100) THEN RAISE EXCEPTION 'Pick the 20, 40, 60, 80 or 100 point chest.'; END IF;
  IF coalesce((a->>'pts')::int, 0) < p_tier THEN RAISE EXCEPTION 'Reach % activity points first.', p_tier; END IF;
  IF a->'claimed' @> to_jsonb(p_tier) THEN RAISE EXCEPTION 'You already opened that chest today.'; END IF;
  CASE p_tier
    WHEN 20 THEN
      PERFORM cf_give_gems(me.id, 30); UPDATE players SET vip_points = vip_points + 25 WHERE id = me.id;
      PERFORM cf_give_speedups(me.id, '{"5": 2}'); PERFORM cf_give_materials(me.id, '{"1": 1}');
      PERFORM cf_give_crate_amount(me.id, 'food', 15000 * m); PERFORM cf_give_crate_amount(me.id, 'timber', 15000 * m);
    WHEN 40 THEN
      PERFORM cf_give_gems(me.id, 50); UPDATE players SET vip_points = vip_points + 50 WHERE id = me.id;
      PERFORM cf_give_speedups(me.id, '{"5": 3}'); PERFORM cf_give_hero_items(me.id, jsonb_build_object(cf_random_hero(1), 2), 0, 0);
      PERFORM cf_give_crate_amount(me.id, 'food', 25000 * m); PERFORM cf_give_crate_amount(me.id, 'timber', 25000 * m);
      PERFORM cf_give_crate_amount(me.id, 'stone', 10000 * m);
    WHEN 60 THEN
      PERFORM cf_give_gems(me.id, 80); UPDATE players SET vip_points = vip_points + 75, stamina = cf_stamina_now(players) + 10, stamina_at = now() WHERE id = me.id;
      PERFORM cf_give_speedups(me.id, '{"15": 2}'); PERFORM cf_give_hero_items(me.id, jsonb_build_object(cf_random_hero(2), 2), 0, 0);
      PERFORM cf_give_crate_amount(me.id, 'food', 40000 * m); PERFORM cf_give_crate_amount(me.id, 'timber', 40000 * m);
      PERFORM cf_give_crate_amount(me.id, 'stone', 18000 * m);
    WHEN 80 THEN
      PERFORM cf_give_gems(me.id, 120); UPDATE players SET vip_points = vip_points + 100 WHERE id = me.id;
      PERFORM cf_give_speedups(me.id, '{"15": 3}'); PERFORM cf_give_materials(me.id, '{"2": 1}'); PERFORM cf_give_hero_items(me.id, '{}'::jsonb, 25, 0);
      PERFORM cf_give_crate_amount(me.id, 'food', 60000 * m); PERFORM cf_give_crate_amount(me.id, 'timber', 60000 * m);
      PERFORM cf_give_crate_amount(me.id, 'stone', 28000 * m); PERFORM cf_give_crate_amount(me.id, 'gold', 6000 * m);
    ELSE
      PERFORM cf_give_gems(me.id, 220); UPDATE players SET vip_points = vip_points + 150, gold_keys = gold_keys + 1 WHERE id = me.id;
      PERFORM cf_give_speedups(me.id, '{"60": 1}'); PERFORM cf_give_hero_items(me.id, jsonb_build_object(cf_random_hero(3), 1), 0, 0);
      PERFORM cf_give_crate_amount(me.id, 'food', 100000 * m); PERFORM cf_give_crate_amount(me.id, 'timber', 100000 * m);
      PERFORM cf_give_crate_amount(me.id, 'stone', 45000 * m); PERFORM cf_give_crate_amount(me.id, 'gold', 12000 * m);
  END CASE;
  UPDATE players SET activity = a || jsonb_build_object('claimed', (a->'claimed') || to_jsonb(p_tier)) WHERE id = me.id;
  RETURN my_activity();
END $$;

-- ===== 80b: report coordinates on the 600-tile grid (the old 100-square ones stay for older apps) =====
CREATE OR REPLACE FUNCTION cf_battle_details() RETURNS trigger
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE
  att players; def players; m marches; sent jsonb; left_ jsonb; d_after jsonb; d_before jsonb;
  n bigint; frac numeric; tgt text := 'KINGDOM'; ax int; ay int; dx int; dy int; v_note text;
BEGIN
  BEGIN
    IF NEW.battle_type = 'GATHER' THEN RETURN NEW; END IF;
    SELECT * INTO att FROM players WHERE id = NEW.attacker_id;
    IF NEW.defender_id IS NOT NULL THEN SELECT * INTO def FROM players WHERE id = NEW.defender_id; END IF;

    -- attacking army: from the march, or every rally member
    IF NEW.march_id IS NOT NULL THEN
      SELECT * INTO m FROM marches WHERE id = NEW.march_id;
      sent := m.troops_json; tgt := coalesce(m.target_type, tgt);
      ax := m.start_x; ay := m.start_y; dx := m.target_x; dy := m.target_y;
    ELSIF NEW.rally_id IS NOT NULL THEN
      SELECT coalesce(jsonb_object_agg(k, s), '{}'::jsonb) INTO sent FROM (
        SELECT k, sum(cf_tq(rp.troops_json, k)) s FROM rally_participants rp, unnest(cf_troop_keys()) k
         WHERE rp.rally_id = NEW.rally_id GROUP BY k) q;
      SELECT target_type, target_x, target_y INTO tgt, dx, dy FROM rallies WHERE id = NEW.rally_id;
    END IF;
    IF sent IS NOT NULL THEN
      n := GREATEST(cf_unit_count(sent), 1);
      left_ := cf_scale_troops(sent, GREATEST(1 - NEW.attacker_losses::numeric / n, 0));
    END IF;

    -- defending army (player castles): what is left now, and what stood before the fight
    IF def.id IS NOT NULL AND NEW.defender_kind = 'PLAYER' THEN
      d_after := cf_player_troops(def);
      frac := NEW.defender_losses::numeric / GREATEST(cf_unit_count(d_after) + NEW.defender_losses, 1);
      d_before := CASE WHEN frac >= 1 THEN d_after ELSE cf_scale_troops(d_after, 1 / (1 - frac)) END;
    END IF;

    NEW.details := jsonb_strip_nulls(jsonb_build_object(
      'target', tgt,
      'att_xy', CASE WHEN ax IS NOT NULL THEN jsonb_build_array(ax / 14, ay / 14) END,
      'att_tile', CASE WHEN ax IS NOT NULL THEN jsonb_build_array(cf_tile_of(ax), cf_tile_of(ay)) END,
      'def_tile', CASE WHEN dx IS NOT NULL THEN jsonb_build_array(cf_tile_of(dx), cf_tile_of(dy)) END,
      'def_xy', CASE WHEN dx IS NOT NULL THEN jsonb_build_array(dx / 14, dy / 14) END,
      'att_sent', sent, 'att_left', left_,
      'att_tier', CASE WHEN sent IS NOT NULL AND cf_troop_power(sent) > 0 AND att.id IS NOT NULL
                       THEN round(cf_tiered_power(sent, att.troop_tiers)::numeric / cf_troop_power(sent), 2) END,
      'att_bonus', CASE WHEN att.id IS NOT NULL THEN cf_atk_parts(att, tgt) END,
      'def_before', d_before, 'def_left', d_after,
      'def_tier', CASE WHEN d_before IS NOT NULL AND cf_troop_power(d_before) > 0
                       THEN round(cf_tiered_power(d_before, def.troop_tiers)::numeric / cf_troop_power(d_before), 2) END,
      'def_bonus', CASE WHEN def.id IS NOT NULL AND NEW.defender_kind = 'PLAYER' THEN cf_def_parts(def) END,
      'att_avatar', att.avatar, 'def_avatar', def.avatar,
      -- part 45: both sides in full
      'att_def', CASE WHEN att.id IS NOT NULL THEN cf_def_parts(att) - 'traps' - 'wall_level' - 'wall_power' - 'keep_power' END,
      'def_atk', CASE WHEN def.id IS NOT NULL AND NEW.defender_kind = 'PLAYER' THEN cf_atk_parts(def, 'KINGDOM') END,
      'att_tiers', CASE WHEN att.id IS NOT NULL THEN att.troop_tiers END,
      'def_tiers', CASE WHEN def.id IS NOT NULL AND NEW.defender_kind = 'PLAYER' THEN def.troop_tiers END,
      'att_lord', CASE WHEN att.id IS NOT NULL THEN cf_lord_level(att.honor) END,
      'def_lord', CASE WHEN def.id IS NOT NULL AND NEW.defender_kind = 'PLAYER' THEN cf_lord_level(def.honor) END,
      'att_power_lost', CASE WHEN sent IS NOT NULL THEN cf_tiered_power(cf_add_troops(sent, cf_scale_troops(left_, -1)), coalesce(att.troop_tiers, '{}'::jsonb)) END,
      'def_power_lost', CASE WHEN d_before IS NOT NULL THEN cf_tiered_power(cf_add_troops(d_before, cf_scale_troops(d_after, -1)), coalesce(def.troop_tiers, '{}'::jsonb)) END));
    -- part 46: a round-by-round battle left its full story; survivors come from it exactly
    v_note := nullif(current_setting('cf.battle_sim', true), '');
    IF v_note IS NOT NULL THEN
      PERFORM set_config('cf.battle_sim', '', true);
      NEW.details := NEW.details || jsonb_build_object('sim', v_note::jsonb - 'back_att' - 'back_def',
        'att_left', v_note::jsonb -> 'back_att', 'def_left', v_note::jsonb -> 'back_def');
    END IF;
  EXCEPTION WHEN OTHERS THEN
    NEW.details := '{}'::jsonb;   -- never let the report details stop a battle
    PERFORM set_config('cf.battle_sim', '', true);
  END;
  RETURN NEW;
END $$;

-- ===== 80c: Lv 24 scouting also lists buildings and research =====
CREATE OR REPLACE FUNCTION cf_scout_intel(t players, lv int) RETURNS jsonb
LANGUAGE plpgsql VOLATILE SECURITY DEFINER SET search_path = public AS $$
DECLARE r jsonb; tr jsonb; tag text; traps bigint; emb jsonb; snap jsonb;
BEGIN
  SELECT a.tag INTO tag FROM alliances a WHERE a.id = t.alliance_id;
  tr := cf_player_troops(t); traps := cf_traps_total(t.traps); emb := cf_embassy_troops(t.id);
  r := jsonb_build_object('keep', t.keep_level, 'power', t.power, 'tag', coalesce(tag, ''), 'x', t.pos_x, 'y', t.pos_y, 'bot', t.is_bot,
    -- Lv 1-3: what can be plundered (above the Storehouse)
    'exact_res', true, 'res', jsonb_build_object(
      'food', GREATEST(t.food - cf_vault_safe(t, 'food'), 0), 'timber', GREATEST(t.timber - cf_vault_safe(t, 'timber'), 0),
      'stone', GREATEST(t.stone - cf_vault_safe(t, 'stone'), 0), 'gold', GREATEST(t.gold - cf_vault_safe(t, 'gold'), 0)));
  IF lv >= 4 THEN   -- rough defenders and traps (+/- 25%)
    r := r || jsonb_build_object('army', cf_fuzz(cf_unit_count(tr) + cf_unit_count(emb), 0.25), 'traps_total', cf_fuzz(traps, 0.25));
  END IF;
  IF lv >= 8 THEN   -- wall, trap classes, garrison heroes
    r := r || jsonb_build_object('wall', jsonb_build_object('hp', round(cf_wall_now(t)), 'max', round(cf_wall_hp(t)), 'level', t.wall_level),
      'trap_classes', (SELECT coalesce(jsonb_agg(e.key), '[]'::jsonb) FROM jsonb_each_text(coalesce(t.traps, '{}'::jsonb)) e WHERE e.value::bigint > 0),
      'heroes', (SELECT coalesce(jsonb_agg(d.name), '[]'::jsonb) FROM hero_defs d WHERE d.key = ANY (t.march_heroes[1:cf_hero_slots(t.keep_level)])));
  END IF;
  IF lv >= 12 THEN   -- troops by class (rough until 16)
    r := r || jsonb_build_object('exact_troops', lv >= 16, 'troops',
      (SELECT jsonb_object_agg(k, CASE WHEN lv >= 16 THEN cf_tq(tr, k) ELSE cf_rough(cf_tq(tr, k)) END) FROM unnest(cf_troop_keys()) k));
  END IF;
  IF lv >= 16 THEN   -- exact counts with tiers, traps, reinforcements
    r := r || jsonb_build_object('army', cf_unit_count(tr) + cf_unit_count(emb), 'tiers', coalesce(t.troop_tiers, '{}'::jsonb),
      'traps', coalesce(t.traps, '{}'::jsonb), 'traps_total', traps, 'reinforcements', cf_unit_count(emb));
  END IF;
  IF lv >= 20 THEN   -- hospital and war buffs
    r := r || jsonb_build_object('wounded', cf_unit_count(t.wounded) + cf_unit_count(t.heal_troops),
      'buffs', jsonb_build_object('frenzy', t.frenzy_until IS NOT NULL AND t.frenzy_until > now()));
  END IF;
  IF lv >= 24 THEN   -- full ledger: final ATK / DEF / HP % by class
    r := r || jsonb_build_object(   -- buildings and research (part 80)
      'buildings', jsonb_build_object('KEEP', t.keep_level, 'WALL', t.wall_level, 'WATCHTOWER', t.watchtower_level, 'HOSPITAL', t.hospital_level,
        'ACADEMY', t.academy_level, 'STOREHOUSE', t.storehouse_level, 'BARRACKS', t.barracks_level, 'STABLES', t.stables_level,
        'ARCHERY', t.archery_level, 'SIEGE', t.siege_level, 'MAGE_SPIRE', t.mage_spire_level, 'DRILL', t.drill_level,
        'ALLIANCE_HALL', t.alliance_hall_level, 'EMBASSY', t.embassy_level, 'FORGE', t.forge_level),
      'research', jsonb_build_object('levels', (SELECT coalesce(sum(e.value::int), 0) FROM jsonb_each_text(coalesce(t.research, '{}'::jsonb)) e
                                                 WHERE e.value ~ '^[0-9]+$'),
                                     'power', cf_research_power(t.research),
                                     'top', (SELECT coalesce(jsonb_agg(x ORDER BY (x->>'level')::int DESC), '[]'::jsonb) FROM (
                                              SELECT jsonb_build_object('key', e.key, 'title', coalesce(n.title, initcap(replace(e.key, '_', ' '))), 'level', e.value::int) x
                                                FROM jsonb_each_text(coalesce(t.research, '{}'::jsonb)) e LEFT JOIN research_nodes n ON n.key = e.key
                                               WHERE e.value ~ '^[0-9]+$' AND e.value::int > 0 ORDER BY e.value::int DESC LIMIT 6) s)));
    snap := cf_stat_snapshot(t, 'KINGDOM', false, true);
    r := r || jsonb_build_object('ledger', (SELECT jsonb_object_agg(k, jsonb_build_object('atk', snap->('atk_' || k), 'def', snap->('def_' || k), 'hp', snap->('hp_' || k)))
                                              FROM unnest(cf_troop_keys()) k));
  END IF;
  RETURN r;
END $$;
