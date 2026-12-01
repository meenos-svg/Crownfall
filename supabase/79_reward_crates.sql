-- Part 79: rewards come as bag crates. Monster hunts, rally bosses, alliance chests, campaign stages and the
-- expedition idle chest now pay sealed crates (safe from upkeep and raids until opened) instead of loose resources.
-- Gathering, plunder and city production stay loose.
-- Run after part 78.

-- Crates for an amount: the biggest crates that fit, and anything under the smallest crate goes in loose.
CREATE OR REPLACE FUNCTION cf_give_crate_amount(p_id uuid, p_res text, p_amount bigint) RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE sizes bigint[] := cf_crate_sizes(p_res); i int; n int; left_amt bigint := GREATEST(coalesce(p_amount, 0), 0);
BEGIN
  FOR i IN REVERSE 6..1 LOOP
    n := floor(left_amt / sizes[i]);
    IF n > 0 THEN PERFORM cf_give_crates(p_id, p_res, sizes[i], n); left_amt := left_amt - n * sizes[i]; END IF;
  END LOOP;
  IF left_amt > 0 THEN   -- part 79: the small change goes in loose
    EXECUTE format('UPDATE players SET %1$I = LEAST(%1$I + $1, 999999999) WHERE id = $2', lower(p_res)) USING left_amt, p_id;
  END IF;
END $$;
REVOKE ALL ON FUNCTION cf_give_crate_amount(uuid, text, bigint) FROM PUBLIC, anon, authenticated;

CREATE OR REPLACE FUNCTION cf_give_res_crates(p_id uuid, p_food bigint, p_timber bigint, p_stone bigint DEFAULT 0, p_gold bigint DEFAULT 0) RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
BEGIN
  IF coalesce(p_food, 0) > 0 THEN PERFORM cf_give_crate_amount(p_id, 'food', p_food); END IF;
  IF coalesce(p_timber, 0) > 0 THEN PERFORM cf_give_crate_amount(p_id, 'timber', p_timber); END IF;
  IF coalesce(p_stone, 0) > 0 THEN PERFORM cf_give_crate_amount(p_id, 'stone', p_stone); END IF;
  IF coalesce(p_gold, 0) > 0 THEN PERFORM cf_give_crate_amount(p_id, 'gold', p_gold); END IF;
END $$;
REVOKE ALL ON FUNCTION cf_give_res_crates(uuid, bigint, bigint, bigint, bigint) FROM PUBLIC, anon, authenticated;

CREATE OR REPLACE FUNCTION cf_resolve_monster_march(p_march uuid) RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE m marches; att players; s world_spawns; mr record; c record; v_atk numeric; weak text; share numeric;
        v_left jsonb; v_aw bigint := 0; mats jsonb := '{}'; spd jsonb := '{}'; f bigint := 0; t bigint := 0; lid uuid; hd jsonb := '{}';
BEGIN
  SELECT * INTO m FROM marches WHERE id = p_march AND status = 'MARCHING' FOR UPDATE SKIP LOCKED;
  IF NOT FOUND THEN RETURN; END IF;
  UPDATE marches SET status = 'COMPLETED', returns_at = now() WHERE id = m.id;
  SELECT * INTO att FROM players WHERE id = m.player_id FOR UPDATE;
  IF NOT FOUND THEN RETURN; END IF;
  SELECT * INTO s FROM world_spawns WHERE id::text = m.target_id AND kind = 'MONSTER' FOR UPDATE;
  IF NOT FOUND THEN   -- someone else got it first: home again, stamina back
    PERFORM cf_march_home(m, m.troops_json);
    PERFORM cf_refund_stamina(att.id, cf_hunt_stamina(att));
    RETURN;
  END IF;
  mr := cf_monster_row(s.level); weak := cf_monster_weak(s.level);
  share := cf_troop_power(jsonb_build_object(weak, cf_tq(m.troops_json, weak)))::numeric / GREATEST(cf_troop_power(m.troops_json), 1);
  v_atk := m.troop_power * (1 + 0.25 * share) * (1 + coalesce((cf_hero_bonus(att)->>'monster')::numeric, 0) / 100);   -- + hero monster damage (part 72)
  c := cf_combat(v_atk, s.power);
  v_left := cf_scale_troops(m.troops_json, 1 - c.att_loss);
  v_aw := cf_hospitalize(att.id, m.troops_json, v_left, 1.0);   -- PvE: every fallen troop is carried home wounded
  IF c.victory THEN
    PERFORM cf_emit(att.id, 'MONSTER', 1);
    f := mr.crate / 2; t := mr.crate - f;
    mats := cf_monster_materials(s.level); spd := jsonb_build_object(mr.sp_min::text, mr.sp_count);
    PERFORM cf_give_res_crates(att.id, f, t);   -- the monster's crate goes in the bag (part 79)
    UPDATE players SET honor = honor + mr.xp, monster_level = GREATEST(monster_level, s.level)
     WHERE id = att.id;
    PERFORM cf_give_speedups(att.id, spd);
    PERFORM cf_give_materials(att.id, mats);
    hd := cf_monster_hero_drop(att.id, s.level);   -- tomes, medals, maybe a shard
    PERFORM cf_give_hero_xp(att.id, mr.xp);         -- leading heroes earn the same XP
    DELETE FROM world_spawns WHERE id = s.id;
  END IF;
  -- VIP 3 multi-hit (part 74): a win with hits left walks on to the next monster
  IF NOT (c.victory AND cf_chain_hunt(m, s, v_left)) THEN PERFORM cf_march_home(m, v_left); END IF;
  INSERT INTO battle_logs (realm_id, battle_type, attacker_id, attacker_name, attacker_alliance_id,
    defender_name, defender_kind, victory, attacker_power, defender_power, attacker_losses, loot_food, loot_timber, march_id)
  VALUES (m.realm_id, 'RAID', att.id, att.username, att.alliance_id, cf_monster_family(s.level) || ' Lv ' || s.level, 'MONSTER',
    c.victory, round(v_atk), s.power, cf_unit_count(m.troops_json) - cf_unit_count(v_left), f, t, m.id)
  RETURNING id INTO lid;
  UPDATE battle_logs SET details = details || jsonb_build_object('monster', jsonb_build_object('level', s.level, 'weak', weak,
      'weak_share', round(share, 3), 'xp', CASE WHEN c.victory THEN mr.xp ELSE 0 END, 'speedups', spd, 'materials', mats, 'wounded', v_aw, 'hero', hd))
   WHERE id = lid;
END $$;

CREATE OR REPLACE FUNCTION cf_resolve_boss_rally(p_rally uuid) RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE r rallies; p rally_participants; s world_spawns; br record; c record; v_atk numeric; v_total numeric;
        v_left jsonb; v_lost bigint := 0; mats jsonb; lid uuid; n int;
BEGIN
  SELECT * INTO r FROM rallies WHERE id = p_rally AND status = 'MARCHING' FOR UPDATE SKIP LOCKED;
  IF NOT FOUND THEN RETURN; END IF;
  SELECT * INTO s FROM world_spawns WHERE id::text = r.target_id AND kind = 'BOSS' FOR UPDATE;
  IF NOT FOUND THEN
    UPDATE rallies SET status = 'MARCHING' WHERE id = r.id;
    PERFORM cf_cancel_boss_rally(r.id, 'the boss was already gone');
    RETURN;
  END IF;
  UPDATE rallies SET status = 'RESOLVED' WHERE id = r.id;
  UPDATE marches SET status = 'COMPLETED', returns_at = now() WHERE rally_id = r.id AND status = 'MARCHING';
  PERFORM 1 FROM players WHERE id IN (SELECT player_id FROM rally_participants WHERE rally_id = r.id) ORDER BY id FOR UPDATE;
  br := cf_boss_row(s.level);
  SELECT coalesce(sum(power), 0) INTO v_total FROM rally_participants WHERE rally_id = r.id;
  v_atk := v_total * (1 + cf_tech_level(r.alliance_id, 'ATTACK') * 0.06);
  c := cf_combat(v_atk, s.power);
  FOR p IN SELECT * FROM rally_participants WHERE rally_id = r.id LOOP
    v_left := cf_scale_troops(p.troops_json, 1 - c.att_loss);
    v_lost := v_lost + cf_unit_count(p.troops_json) - cf_unit_count(v_left);
    PERFORM cf_return_troops(p.player_id, v_left);
    PERFORM cf_hospitalize(p.player_id, p.troops_json, v_left, 1.0);
    IF c.victory THEN
      PERFORM cf_emit(p.player_id, 'BOSS_WIN', 1);   -- part 69
      PERFORM cf_duel_add(p.player_id, 'BOSS_' || LEAST(s.level, 5), 1);
      PERFORM cf_give_res_crates(p.player_id, br.res / 2, br.res - br.res / 2);   -- crates (part 79)
      UPDATE players SET honor = honor + br.xp
       WHERE id = p.player_id;
      PERFORM cf_give_speedups(p.player_id, jsonb_build_object(br.sp_min::text, br.sp_count));
      mats := br.mats || CASE WHEN br.chance_grade IS NOT NULL AND random() < br.chance THEN jsonb_build_object(br.chance_grade::text, 1) ELSE '{}' END;
      PERFORM cf_give_materials(p.player_id, mats);
      PERFORM cf_boss_hero_drop(p.player_id, s.level);
      PERFORM cf_give_hero_xp(p.player_id, br.xp);
    END IF;
  END LOOP;
  IF c.victory THEN
    DELETE FROM world_spawns WHERE id = s.id;
    INSERT INTO alliance_chests (player_id, tier, boss_name) SELECT id, br.chest, br.name FROM players WHERE alliance_id = r.alliance_id;
    GET DIAGNOSTICS n = ROW_COUNT;
  END IF;
  INSERT INTO battle_logs (realm_id, battle_type, attacker_id, attacker_name, attacker_alliance_id,
    defender_name, defender_kind, victory, attacker_power, defender_power, attacker_losses, rally_id)
  VALUES (r.realm_id, 'RALLY', r.leader_id, (SELECT username FROM players WHERE id = r.leader_id), r.alliance_id,
    br.name, 'BOSS', c.victory, round(v_atk), s.power, v_lost, r.id)
  RETURNING id INTO lid;
  UPDATE battle_logs SET details = details || jsonb_build_object('boss', jsonb_build_object('tier', s.level, 'name', br.name,
      'xp', CASE WHEN c.victory THEN br.xp ELSE 0 END, 'res', CASE WHEN c.victory THEN br.res ELSE 0 END,
      'speedups', CASE WHEN c.victory THEN jsonb_build_object(br.sp_min::text, br.sp_count) ELSE '{}' END,
      'materials', CASE WHEN c.victory THEN br.mats ELSE '{}' END, 'chest', CASE WHEN c.victory THEN br.chest END))
   WHERE id = lid;
  PERFORM cf_system_message(r.alliance_id, left(CASE WHEN c.victory
    THEN format('%s has fallen! Every member gets a %s Alliance Chest.', br.name, initcap(lower(br.chest)))
    ELSE format('The rally could not bring down %s.', br.name) END, 300), 'RALLY');
END $$;

CREATE OR REPLACE FUNCTION open_alliance_chests() RETURNS jsonb
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE me players := cf_me_for_update(); c alliance_chests; r record; tot jsonb := '{"chests": 0, "food": 0, "timber": 0, "stone": 0, "gold": 0}';
BEGIN
  FOR c IN SELECT * FROM alliance_chests WHERE player_id = me.id AND opened_at IS NULL ORDER BY created_at LIMIT 50 LOOP
    r := cf_chest_row(c.tier);
    PERFORM cf_give_res_crates(me.id, r.food, r.timber, r.stone, r.gold);   -- crates (part 79)
    PERFORM cf_give_speedups(me.id, r.speed);
    PERFORM cf_give_materials(me.id, r.mats);
    PERFORM cf_give_hero_items(me.id, '{}'::jsonb,   -- skill medals and XP tomes by chest tier
      CASE c.tier WHEN 'BRONZE' THEN 50 WHEN 'IRON' THEN 100 WHEN 'SILVER' THEN 200 WHEN 'GOLD' THEN 400 ELSE 800 END,
      CASE c.tier WHEN 'BRONZE' THEN 2 WHEN 'IRON' THEN 5 WHEN 'SILVER' THEN 10 WHEN 'GOLD' THEN 20 ELSE 40 END);
    PERFORM cf_give_gems(me.id, CASE c.tier WHEN 'BRONZE' THEN 10 WHEN 'IRON' THEN 20 WHEN 'SILVER' THEN 40 WHEN 'GOLD' THEN 80 ELSE 150 END);
    UPDATE alliance_chests SET opened_at = now() WHERE id = c.id;
    tot := tot || jsonb_build_object('chests', (tot->>'chests')::int + 1, 'food', (tot->>'food')::bigint + r.food,
      'timber', (tot->>'timber')::bigint + r.timber, 'stone', (tot->>'stone')::bigint + r.stone, 'gold', (tot->>'gold')::bigint + r.gold);
  END LOOP;
  RETURN tot;
END $$;

CREATE OR REPLACE FUNCTION campaign_attack() RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE
  p players := cf_me_for_update();
  st int; army jsonb; left_army jsonb; enemy jsonb; v_atk numeric; v_def bigint; v_edge numeric; c record; r record; aw bigint;
BEGIN
  st := p.campaign_stage + 1;
  IF st > 30 THEN RAISE EXCEPTION 'You have conquered the whole Campaign!'; END IF;
  army := cf_player_troops(p);
  IF cf_unit_count(army) = 0 THEN RAISE EXCEPTION 'You have no troops at home to fight with.'; END IF;
  enemy := cf_campaign_army(st);
  v_def := cf_campaign_power(st);
  v_edge := cf_counter_edge(army, enemy);
  v_atk := cf_tiered_power(army, p.troop_tiers) * cf_attack_bonus(p.id, 'CAMPAIGN') * v_edge;
  c := cf_combat(v_atk, v_def);
  left_army := cf_scale_troops(army, 1 - c.att_loss);

  UPDATE players SET infantry = cf_tq(left_army,'infantry'), cavalry = cf_tq(left_army,'cavalry'),
                     archers = cf_tq(left_army,'archers'), siege = cf_tq(left_army,'siege'),
                     pikemen = cf_tq(left_army,'pikemen'), mages = cf_tq(left_army,'mages')
   WHERE id = p.id;
  aw := cf_hospitalize(p.id, army, left_army, 1.0);

  r := cf_campaign_reward(st);
  IF c.victory THEN
    PERFORM cf_give_res_crates(p.id, r.food, r.timber, r.stone, r.gold);   -- crates (part 79)
    UPDATE players SET campaign_stage = st,
      speedups = speedups + r.hourglasses, honor = honor + r.honor
     WHERE id = p.id;
  ELSE
    UPDATE players SET honor = honor + 5 WHERE id = p.id;
  END IF;

  INSERT INTO battle_logs (realm_id, battle_type, attacker_id, attacker_name, attacker_alliance_id,
    defender_name, defender_kind, victory, attacker_power, defender_power, attacker_losses,
    loot_food, loot_timber, loot_stone, loot_gold, counter_pct, attacker_wounded)
  VALUES (p.home_realm_id, 'CAMPAIGN', p.id, p.username, p.alliance_id,
    left(format('Stage %s: %s', st, cf_campaign_name(st)), 48), 'CAMPAIGN', c.victory, round(v_atk), v_def,
    cf_unit_count(army) - cf_unit_count(left_army),
    CASE WHEN c.victory THEN r.food ELSE 0 END, CASE WHEN c.victory THEN r.timber ELSE 0 END,
    CASE WHEN c.victory THEN r.stone ELSE 0 END, CASE WHEN c.victory THEN r.gold ELSE 0 END,
    round((v_edge - 1) * 100), aw);

  SELECT * INTO p FROM players WHERE id = p.id;
  RETURN p;
END $$;

CREATE OR REPLACE FUNCTION claim_expedition_idle() RETURNS jsonb
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE me players := cf_me_for_update(); h numeric := LEAST(extract(epoch FROM now() - me.exp_idle_at) / 3600, 24); r record;
BEGIN
  IF me.exp_stage < 1 THEN RAISE EXCEPTION 'Clear stage 1 to start the idle chest.'; END IF;
  IF h < 1.0 / 6 THEN RAISE EXCEPTION 'The chest is nearly empty: come back in a few minutes.'; END IF;
  r := cf_exp_idle_rate(me.exp_stage);
  PERFORM cf_give_hero_xp(me.id, round(r.xp * h)::bigint);
  PERFORM cf_give_hero_items(me.id, '{}'::jsonb, round(r.medals * h)::int, 0);
  PERFORM cf_give_res_crates(me.id, 0, 0, 0, round(r.gold * h)::bigint);   -- crates (part 79)
  UPDATE players SET exp_idle_at = now() WHERE id = me.id;
  PERFORM cf_emit(me.id, 'EXPEDITION', 1);
  RETURN jsonb_build_object('hours', round(h, 2), 'xp', round(r.xp * h), 'medals', round(r.medals * h), 'gold', round(r.gold * h), 'expedition', my_expedition());
END $$;
