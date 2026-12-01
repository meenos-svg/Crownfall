-- Part 74: the VIP perks still missing: instant-return gatherers (VIP 2), monster multi-hit (VIP 3),
-- batch hospital quick-heal (VIP 5), and a third gear preset (VIP 9).
-- Run after part 73.

-- ===== 74a: VIP 2: instant-return gatherers, once a day =====
-- A tile gatherer comes home now with its share of the load: the part of the trip already done
-- (time since it set out / its whole trip). Ours: the spec gives "instant return" only.
ALTER TABLE players ADD COLUMN IF NOT EXISTS vip_return_day date;

CREATE OR REPLACE FUNCTION vip_instant_return(p_march uuid) RETURNS jsonb
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE me players := cf_me_for_update(); m marches; frac numeric;
BEGIN
  IF cf_vip_level(me.vip_points) < 2 THEN RAISE EXCEPTION 'Instant return unlocks at VIP 2.'; END IF;
  IF me.vip_return_day IS NOT DISTINCT FROM cf_today() THEN RAISE EXCEPTION 'You already used today''s instant return.'; END IF;
  SELECT * INTO m FROM marches WHERE id = p_march AND player_id = me.id AND status = 'MARCHING'
     AND march_type = 'GATHER' AND target_type = 'RTILE' FOR UPDATE;
  IF NOT FOUND THEN RAISE EXCEPTION 'Pick one of your gatherers out on a resource tile.'; END IF;
  frac := LEAST(GREATEST(extract(epoch FROM now() - m.departed_at) / GREATEST(extract(epoch FROM m.arrives_at - m.departed_at), 1), 0), 1);
  UPDATE players SET vip_return_day = cf_today() WHERE id = me.id;
  UPDATE marches SET arrives_at = now() WHERE id = m.id;
  PERFORM set_config('cf.gather_frac', frac::text, true);
  PERFORM cf_resolve_tile_march(m.id);
  PERFORM set_config('cf.gather_frac', '1', true);
  RETURN jsonb_build_object('share', round(frac * 100));
END $$;
REVOKE ALL ON FUNCTION vip_instant_return(uuid) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION vip_instant_return(uuid) TO authenticated;

-- ===== 74b: VIP 3: monster multi-hit =====
-- After dispatching on a monster, set 2-5 hits: after each win the march walks on to the nearest free monster of the
-- same level (within 100 map units) and fights again, paying stamina each time. A loss, no stamina or no monster
-- nearby sends it home.
ALTER TABLE marches ADD COLUMN IF NOT EXISTS hits_left int NOT NULL DEFAULT 0;

CREATE OR REPLACE FUNCTION set_march_hits(p_march uuid, p_hits int) RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE me players := cf_me_for_update();
BEGIN
  IF cf_vip_level(me.vip_points) < 3 THEN RAISE EXCEPTION 'Monster multi-hit unlocks at VIP 3.'; END IF;
  IF coalesce(p_hits, 0) NOT BETWEEN 1 AND 5 THEN RAISE EXCEPTION 'Pick 1 to 5 hits.'; END IF;
  UPDATE marches SET hits_left = p_hits - 1
   WHERE id = p_march AND player_id = me.id AND status = 'MARCHING' AND target_type = 'MONSTER';
  IF NOT FOUND THEN RAISE EXCEPTION 'Pick one of your marches on its way to a monster.'; END IF;
END $$;
REVOKE ALL ON FUNCTION set_march_hits(uuid, int) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION set_march_hits(uuid, int) TO authenticated;

-- Send a winning march on to the next monster; false = it goes home.
CREATE OR REPLACE FUNCTION cf_chain_hunt(m marches, s world_spawns, p_left jsonb) RETURNS boolean
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE nx world_spawns; d0 numeric; d1 numeric; secs numeric;
BEGIN
  IF m.hits_left < 1 OR cf_unit_count(p_left) < 1 THEN RETURN false; END IF;
  SELECT * INTO nx FROM world_spawns w
   WHERE w.realm_id = s.realm_id AND w.kind = 'MONSTER' AND w.level = s.level AND w.id <> s.id
     AND GREATEST(abs(w.pos_x - s.pos_x), abs(w.pos_y - s.pos_y)) <= 100
     AND NOT EXISTS (SELECT 1 FROM marches x WHERE x.target_id = w.id::text AND x.status = 'MARCHING')
   ORDER BY GREATEST(abs(w.pos_x - s.pos_x), abs(w.pos_y - s.pos_y)) LIMIT 1 FOR UPDATE SKIP LOCKED;
  IF NOT FOUND THEN RETURN false; END IF;
  BEGIN
    PERFORM cf_spend_stamina(m.player_id, cf_hunt_stamina((SELECT p FROM players p WHERE p.id = m.player_id)));
  EXCEPTION WHEN OTHERS THEN RETURN false;
  END;
  d0 := GREATEST(abs(m.target_x - m.start_x), abs(m.target_y - m.start_y), 1);
  d1 := GREATEST(abs(nx.pos_x - s.pos_x), abs(nx.pos_y - s.pos_y), 1);
  secs := GREATEST(extract(epoch FROM m.arrives_at - m.departed_at) * d1 / d0, 10);
  UPDATE marches SET status = 'MARCHING', target_id = nx.id::text, start_x = m.target_x, start_y = m.target_y,
         target_x = nx.pos_x, target_y = nx.pos_y, departed_at = now(), arrives_at = now() + make_interval(secs => secs),
         returns_at = NULL, troops_json = p_left,
         troop_power = round(m.troop_power * cf_troop_power(p_left)::numeric / GREATEST(cf_troop_power(m.troops_json), 1)),
         hits_left = m.hits_left - 1
   WHERE id = m.id;
  RETURN true;
END $$;
REVOKE ALL ON FUNCTION cf_chain_hunt(marches, world_spawns, jsonb) FROM PUBLIC, anon, authenticated;

-- ===== 74c: VIP 5: batch hospital quick-heal =====
-- Heal the troops you pick (the app sends as many as you can pay for) and finish it with speed-ups in one tap.
CREATE OR REPLACE FUNCTION vip_quick_heal(p_troops jsonb) RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE me players := cf_me_for_update();
BEGIN
  IF cf_vip_level(me.vip_points) < 5 THEN RAISE EXCEPTION 'Batch quick-heal unlocks at VIP 5.'; END IF;
  PERFORM start_heal(p_troops);
  RETURN complete_heal(true);
END $$;
REVOKE ALL ON FUNCTION vip_quick_heal(jsonb) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION vip_quick_heal(jsonb) TO authenticated;

-- ===== 74d: VIP 9: a third gear preset =====
CREATE OR REPLACE FUNCTION save_preset(p_name text) RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE p players := cf_me_for_update(); n text := upper(coalesce(p_name, ''));
BEGIN
  IF n NOT IN ('WAR', 'ECONOMY', 'CUSTOM') THEN RAISE EXCEPTION 'Presets are WAR, ECONOMY and CUSTOM.'; END IF;
  IF n = 'CUSTOM' AND cf_vip_level(p.vip_points) < 9 THEN RAISE EXCEPTION 'The third preset unlocks at VIP 9.'; END IF;
  UPDATE players SET presets = presets || jsonb_build_object(n, jsonb_build_object('gear', equipped, 'talents', talents)), active_preset = n
   WHERE id = p.id RETURNING * INTO p;
  RETURN p;
END $$;

CREATE OR REPLACE FUNCTION apply_preset(p_name text) RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE p players := cf_me_for_update(); n text := upper(coalesce(p_name, '')); pr jsonb; t jsonb;
BEGIN
  pr := p.presets -> n;
  IF n = 'CUSTOM' AND cf_vip_level(p.vip_points) < 9 THEN RAISE EXCEPTION 'The third preset unlocks at VIP 9.'; END IF;   -- part 74
  IF pr IS NULL THEN RAISE EXCEPTION 'Save the % preset first.', initcap(n); END IF;
  t := coalesce(pr->'talents', '{}'::jsonb);
  IF cf_talents_spent(t) > cf_talent_points(cf_lord_level(p.honor)) THEN t := p.talents; END IF;
  UPDATE players SET equipped = (SELECT coalesce(jsonb_object_agg(e.key, e.value), '{}'::jsonb) FROM jsonb_each(coalesce(pr->'gear', '{}'::jsonb)) e
                                  WHERE EXISTS (SELECT 1 FROM gear_items gi WHERE gi.id::text = e.value #>> '{}' AND gi.player_id = p.id
                                                  AND cf_grade_lord_level(gi.grade) <= cf_lord_level(p.honor))),
                     talents = t - 'SIEGE_MASTER' - 'SURGEONS' - 'LOGISTICS', active_preset = n
   WHERE id = p.id;
  PERFORM cf_gear_refresh(p.id);
  SELECT * INTO p FROM players WHERE id = p.id;
  RETURN p;
END $$;

-- ===== 74e: resolvers =====
CREATE OR REPLACE FUNCTION cf_resolve_tile_march(p_march uuid) RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE m marches; att players; s world_spawns; amt bigint; bonus bigint := 0; sweep boolean; mats jsonb := '{}'; lid uuid;
        f bigint := 0; t bigint := 0; st bigint := 0; g bigint := 0;
BEGIN
  SELECT * INTO m FROM marches WHERE id = p_march AND status = 'MARCHING' FOR UPDATE SKIP LOCKED;
  IF NOT FOUND THEN RETURN; END IF;
  UPDATE marches SET status = 'COMPLETED', returns_at = now() WHERE id = m.id;
  SELECT * INTO att FROM players WHERE id = m.player_id FOR UPDATE;
  PERFORM cf_march_home(m, m.troops_json);
  IF att.id IS NULL THEN RETURN; END IF;
  SELECT * INTO s FROM world_spawns WHERE id::text = m.target_id AND (gatherer = m.id OR alliance_id IS NOT NULL) FOR UPDATE;
  IF NOT FOUND THEN RETURN; END IF;
  IF s.alliance_id IS NOT NULL THEN   -- the Alliance Mine never runs dry
    amt := round(cf_army_load(m.troops_json, att.troop_tiers) * (1 + (cf_rstat(att.research, 'load') + coalesce((cf_hero_bonus(att)->>'load')::numeric, 0)) / 100)
                 * coalesce(nullif(current_setting('cf.gather_frac', true), '')::numeric, 1));
    sweep := false;
  ELSE
    amt := LEAST(s.remaining, floor(s.gather_amount * coalesce(nullif(current_setting('cf.gather_frac', true), '')::numeric, 1)));   -- VIP 2 instant return (part 74)
    sweep := amt >= s.remaining;
  END IF;
  IF s.alliance_id IS NOT NULL THEN
    NULL;
  ELSIF sweep THEN
    bonus := floor(amt * 0.10);
    IF random() < 0.5 THEN mats := jsonb_build_object(CASE WHEN s.level <= 3 THEN '1' WHEN s.level <= 5 THEN '2' ELSE '3' END, 1); END IF;
    DELETE FROM world_spawns WHERE id = s.id;
  ELSE
    UPDATE world_spawns SET remaining = remaining - amt, gatherer = NULL, gather_amount = 0, idle_since = now() WHERE id = s.id;
  END IF;
  CASE s.resource WHEN 'FOOD' THEN f := amt + bonus; WHEN 'TIMBER' THEN t := amt + bonus;
                  WHEN 'STONE' THEN st := amt + bonus; ELSE g := amt + bonus; END CASE;
  UPDATE players SET food = LEAST(food + f, 999999999), timber = LEAST(timber + t, 999999999),
                     stone = LEAST(stone + st, 999999999), gold = LEAST(gold + g, 999999999), honor = honor + 10
   WHERE id = att.id;
  PERFORM cf_give_materials(att.id, mats);
  PERFORM cf_emit(att.id, 'GATHER', f + t + st + g);
  PERFORM cf_duel_add(att.id, 'GATHER_FOOD', f); PERFORM cf_duel_add(att.id, 'GATHER_TIMBER', t);
  PERFORM cf_duel_add(att.id, 'GATHER_STONE', st); PERFORM cf_duel_add(att.id, 'GATHER_GOLD', g);
  INSERT INTO battle_logs (realm_id, battle_type, attacker_id, attacker_name, attacker_alliance_id,
    defender_name, defender_kind, victory, attacker_power, march_id, loot_food, loot_timber, loot_stone, loot_gold)
  VALUES (m.realm_id, 'GATHER', att.id, att.username, att.alliance_id, CASE WHEN s.alliance_id IS NOT NULL THEN 'Alliance Mine' ELSE initcap(lower(s.resource)) || ' tile Lv ' || s.level END, 'RESOURCE',
    true, m.troop_power, m.id, f, t, st, g)
  RETURNING id INTO lid;
  UPDATE battle_logs SET details = details || jsonb_build_object('tile', jsonb_build_object('level', s.level, 'resource', s.resource,
      'gathered', amt, 'bonus', bonus, 'sweep', sweep, 'left', CASE WHEN sweep THEN 0 ELSE s.remaining - amt END, 'materials', mats))
   WHERE id = lid;
END $$;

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
    UPDATE players SET food = LEAST(food + f, 999999999), timber = LEAST(timber + t, 999999999),
           honor = honor + mr.xp, monster_level = GREATEST(monster_level, s.level)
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
