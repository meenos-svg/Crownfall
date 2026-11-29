-- ===== 26a: troop tiers T1-T5 (from Iron Crown): tiers, promotion, power =====
-- Each troop type has a tier. Promoting raises every unit of that type (and all you train later):
--   T1 x1.00  T2 x1.25  T3 x1.55  T4 x1.90  T5 x2.30 strength.
-- Tier N needs its training building at level 5 / 10 / 15 / 20 (T2..T5). Higher tiers cost more to train.

ALTER TABLE players ADD COLUMN IF NOT EXISTS troop_tiers jsonb NOT NULL DEFAULT '{}'::jsonb;

CREATE OR REPLACE FUNCTION cf_troop_tier(t jsonb, k text) RETURNS int
LANGUAGE sql IMMUTABLE AS $$ SELECT LEAST(GREATEST(coalesce((t ->> k)::int, 1), 1), 5) $$;

CREATE OR REPLACE FUNCTION cf_tier_mult(p_tier int) RETURNS numeric
LANGUAGE sql IMMUTABLE AS $$
  SELECT CASE LEAST(GREATEST(p_tier, 1), 5) WHEN 1 THEN 1.00 WHEN 2 THEN 1.25 WHEN 3 THEN 1.55 WHEN 4 THEN 1.90 ELSE 2.30 END
$$;

CREATE OR REPLACE FUNCTION cf_tier_unlock_level(p_tier int) RETURNS int
LANGUAGE sql IMMUTABLE AS $$ SELECT CASE WHEN p_tier <= 1 THEN 1 ELSE (p_tier - 1) * 5 END $$;

-- Troop power with each type's tier applied.
CREATE OR REPLACE FUNCTION cf_tiered_power(t jsonb, tiers jsonb) RETURNS bigint
LANGUAGE sql IMMUTABLE AS $$
  SELECT coalesce(round(sum(cf_tq(t, k) * cf_unit_power(k) * cf_tier_mult(cf_troop_tier(tiers, k)))), 0)::bigint
    FROM unnest(cf_troop_keys()) k
$$;

-- How much stronger this army is than plain T1 troops (1.0 .. 2.3).
CREATE OR REPLACE FUNCTION cf_tier_factor(p_player uuid, t jsonb) RETURNS numeric
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT CASE WHEN cf_troop_power(t) = 0 THEN 1
    ELSE cf_tiered_power(t, (SELECT troop_tiers FROM players WHERE id = p_player))::numeric / cf_troop_power(t) END
$$;

CREATE OR REPLACE FUNCTION promote_troops(p_troop text) RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE
  p players := cf_me_for_update();
  k text := lower(p_troop); b record; cur int; nxt int; blvl int; m int;
BEGIN
  IF NOT (k = ANY (cf_troop_keys())) THEN RAISE EXCEPTION 'Unknown troop type %', p_troop; END IF;
  b := cf_troop_base(upper(k));
  cur := cf_troop_tier(p.troop_tiers, k);
  IF cur >= 5 THEN RAISE EXCEPTION 'Already at the highest tier.'; END IF;
  nxt := cur + 1;
  EXECUTE format('SELECT %I FROM players WHERE id = $1', lower(b.building) || '_level') INTO blvl USING p.id;
  IF blvl < cf_tier_unlock_level(nxt) THEN
    RAISE EXCEPTION 'Tier % needs your % at level %.', nxt, initcap(replace(lower(b.building), '_', ' ')), cf_tier_unlock_level(nxt);
  END IF;
  m := 300 * nxt * nxt;
  IF p.food < b.food * m OR p.timber < b.timber * m OR p.stone < b.stone * m OR p.gold < b.gold * m THEN
    RAISE EXCEPTION 'Promoting to tier % needs % Food, % Timber, % Stone and % Gold.', nxt, b.food * m, b.timber * m, b.stone * m, b.gold * m;
  END IF;
  UPDATE players SET
    food = food - b.food * m, timber = timber - b.timber * m, stone = stone - b.stone * m, gold = gold - b.gold * m,
    troop_tiers = troop_tiers || jsonb_build_object(k, nxt),
    honor = honor + 25 * nxt
  WHERE id = p.id RETURNING * INTO p;
  RETURN p;
END $$;
REVOKE ALL ON FUNCTION promote_troops(text) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION promote_troops(text) TO authenticated;

CREATE OR REPLACE FUNCTION cf_power_trigger() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
  NEW.power := NEW.keep_level * 450
    + (NEW.barracks_level + NEW.stables_level + NEW.archery_level + NEW.siege_level + NEW.alliance_hall_level
       + NEW.drill_level + NEW.academy_level + NEW.watchtower_level + NEW.hospital_level + NEW.wall_level) * 160
    + (NEW.farm_level + NEW.lumber_level + NEW.quarry_level + NEW.mint_level) * 110
    + cf_tiered_power(cf_player_troops(NEW), NEW.troop_tiers)
    + cf_trap_count(NEW.traps, 'SPIKES') * 3 + cf_trap_count(NEW.traps, 'OIL') * 4 + cf_trap_count(NEW.traps, 'CROSSBOWS') * 6
    + NEW.honor;
  RETURN NEW;
END $$;

-- bots: tier follows their keep
UPDATE players SET troop_tiers = (SELECT jsonb_object_agg(k, LEAST(1 + keep_level / 5, 5)) FROM unnest(cf_troop_keys()) k)
 WHERE is_bot;

-- ===== 26b: tiers raise training costs and the strength of every army you send =====

CREATE OR REPLACE FUNCTION start_troop_training(p_troop text, p_qty int) RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE
  p players := cf_me_for_update();
  t record; u record;
  q int;
  blvl int; ulvl int;
  speed numeric;
  secs int;
  tm numeric;
BEGIN
  q := LEAST(GREATEST(coalesce(p_qty, 1), 1), cf_train_batch_cap(p.drill_level));
  t := cf_troop_base(p_troop);
  -- higher tiers cost more: +40% per tier above T1
  tm := 1 + 0.4 * (cf_troop_tier(p.troop_tiers, lower(p_troop)) - 1);
  t.food := ceil(t.food * tm); t.timber := ceil(t.timber * tm); t.stone := ceil(t.stone * tm); t.gold := ceil(t.gold * tm);
  u := cf_troop_unlock(p_troop);
  IF u.building IS NOT NULL THEN
    EXECUTE format('SELECT %I FROM players WHERE id = $1', lower(u.building) || '_level') INTO ulvl USING p.id;
    IF ulvl < u.min_level THEN
      RAISE EXCEPTION '% unlock at % level %.', initcap(lower(p_troop)),
        CASE u.building WHEN 'KEEP' THEN 'Keep' ELSE 'Barracks' END, u.min_level;
    END IF;
  END IF;
  IF p.train_key IS NOT NULL THEN RAISE EXCEPTION 'Troops are already training.'; END IF;
  IF p.food < t.food * q OR p.timber < t.timber * q OR p.stone < t.stone * q OR p.gold < t.gold * q THEN
    RAISE EXCEPTION 'Insufficient resources to train % troops.', q;
  END IF;
  EXECUTE format('SELECT %I FROM players WHERE id = $1', lower(t.building) || '_level') INTO blvl USING p.id;
  speed := GREATEST(1 - (blvl - 1) * 0.04, 0.45) * (1 - cf_research_bonus(p.id, 'DRILL_DOCTRINE') / 100);
  secs  := LEAST(GREATEST(round(q * t.sec_per_unit * 0.65 * speed)::int, 8), 180);

  UPDATE players SET
    food = food - t.food * q, timber = timber - t.timber * q,
    stone = stone - t.stone * q, gold = gold - t.gold * q,
    train_key = p_troop, train_qty = q,
    train_ends_at = now() + make_interval(secs => secs)
  WHERE id = p.id
  RETURNING * INTO p;
  RETURN p;
END $$;

CREATE OR REPLACE FUNCTION dispatch_march(p_type text, p_target_type text, p_target_id text,
  p_troops jsonb, p_from_camp boolean DEFAULT false) RETURNS uuid
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE v_id uuid;
BEGIN
  PERFORM cf_set_extra_troops(p_troops);
  v_id := dispatch_march(p_type, p_target_type, p_target_id, cf_tq(p_troops,'infantry'), cf_tq(p_troops,'cavalry'),
                         cf_tq(p_troops,'archers'), cf_tq(p_troops,'siege'), p_from_camp);
  UPDATE marches SET troop_power = round(troop_power * cf_tier_factor(player_id, troops_json)
         * CASE WHEN p_type IN ('RAID','ATTACK') THEN cf_attack_bonus(player_id, target_type) ELSE 1 END) WHERE id = v_id;
  RETURN v_id;
END $$;

CREATE OR REPLACE FUNCTION launch_rally(p_target_type text, p_target_id text, p_troops jsonb,
  p_wait_seconds int DEFAULT 60) RETURNS uuid
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE v_id uuid; v_old bigint; v_new bigint;
BEGIN
  PERFORM cf_set_extra_troops(p_troops);
  v_id := launch_rally(p_target_type, p_target_id, cf_tq(p_troops,'infantry'), cf_tq(p_troops,'cavalry'),
                       cf_tq(p_troops,'archers'), cf_tq(p_troops,'siege'), p_wait_seconds);
  SELECT power INTO v_old FROM rally_participants WHERE rally_id = v_id AND player_id = auth.uid();
  v_new := round(v_old * cf_attack_bonus(auth.uid(), p_target_type) * cf_tier_factor(auth.uid(), p_troops));
  UPDATE rally_participants SET power = v_new WHERE rally_id = v_id AND player_id = auth.uid();
  UPDATE rallies SET total_power = total_power + (v_new - v_old) WHERE id = v_id;
  RETURN v_id;
END $$;

CREATE OR REPLACE FUNCTION join_rally(p_rally uuid, p_troops jsonb) RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE v_old bigint; v_new bigint; v_tt text;
BEGIN
  PERFORM cf_set_extra_troops(p_troops);
  PERFORM join_rally(p_rally, cf_tq(p_troops,'infantry'), cf_tq(p_troops,'cavalry'),
                     cf_tq(p_troops,'archers'), cf_tq(p_troops,'siege'));
  SELECT target_type INTO v_tt FROM rallies WHERE id = p_rally;
  SELECT power INTO v_old FROM rally_participants WHERE rally_id = p_rally AND player_id = auth.uid();
  IF v_old IS NULL THEN RETURN; END IF;
  v_new := round(v_old * cf_attack_bonus(auth.uid(), v_tt) * cf_tier_factor(auth.uid(), p_troops));
  UPDATE rally_participants SET power = v_new WHERE rally_id = p_rally AND player_id = auth.uid();
  UPDATE rallies SET total_power = total_power + (v_new - v_old) WHERE id = p_rally;
END $$;

-- ===== 26c: defenders fight at their troop tiers (same as 25b otherwise) =====

CREATE OR REPLACE FUNCTION cf_resolve_march(p_march uuid)
 RETURNS void
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO 'public'
AS $function$
DECLARE
  m marches; att players; def players; node world_nodes; c record; sh strongholds; sb record; v_sh_alliance uuid; v_camp camps;
  v_atk numeric; v_def numeric; v_left jsonb; v_def_left jsonb; v_carry bigint;
  lf bigint := 0; lt bigint := 0; ls bigint := 0; lg bigint := 0;
  v_def_losses bigint := 0; v_edge numeric := 1;
  v_aw bigint := 0; v_dw bigint := 0; v_tl bigint := 0; v_tp numeric := 0;
BEGIN
  SELECT * INTO m FROM marches WHERE id = p_march AND status = 'MARCHING' FOR UPDATE SKIP LOCKED;
  IF NOT FOUND THEN RETURN; END IF;

  IF m.target_type = 'KINGDOM' THEN
    -- lock both castles in a fixed order so two crossing attacks can't deadlock
    PERFORM 1 FROM players WHERE id IN (m.player_id, m.target_id::uuid) ORDER BY id FOR UPDATE;
  ELSIF m.target_type = 'CAMP' THEN
    PERFORM 1 FROM players WHERE id = m.player_id OR id = (SELECT player_id FROM camps WHERE id::text = m.target_id)
      ORDER BY id FOR UPDATE;
  END IF;
  SELECT * INTO att FROM players WHERE id = m.player_id FOR UPDATE;
  IF NOT FOUND THEN UPDATE marches SET status = 'COMPLETED' WHERE id = m.id; RETURN; END IF;
  UPDATE marches SET status = 'COMPLETED', returns_at = now() WHERE id = m.id;

  -- Reinforcement: join the stronghold garrison
  IF m.march_type = 'REINFORCE' THEN
    SELECT * INTO sh FROM strongholds WHERE id::text = m.target_id FOR UPDATE;
    IF NOT FOUND OR NOT cf_can_reinforce(att, sh) THEN
      PERFORM cf_march_home(m, m.troops_json);
      RETURN;
    END IF;
    INSERT INTO stronghold_garrisons (stronghold_id, player_id, alliance_id, march_id, troops_json, troop_power, is_allied_relief)
    VALUES (sh.id, att.id, att.alliance_id, m.id, m.troops_json, m.troop_power, att.alliance_id IS DISTINCT FROM sh.alliance_id)
    ON CONFLICT (stronghold_id, player_id) DO UPDATE
      SET troops_json = cf_add_troops(stronghold_garrisons.troops_json, EXCLUDED.troops_json),
          troop_power = stronghold_garrisons.troop_power + EXCLUDED.troop_power,
          march_id = EXCLUDED.march_id, alliance_id = EXCLUDED.alliance_id;
    PERFORM cf_system_message(sh.alliance_id, left(format('%s %s the stronghold with %s power.', att.username,
      CASE WHEN att.alliance_id IS DISTINCT FROM sh.alliance_id THEN 'brought relief to' ELSE 'reinforced' END,
      m.troop_power), 300));
    RETURN;
  END IF;

  -- Gathering: no fight, collect the site's reward
  IF m.march_type = 'GATHER' THEN
    SELECT * INTO node FROM world_nodes WHERE id = m.target_id;
    PERFORM cf_march_home(m, m.troops_json);
    UPDATE players SET food = food + coalesce(node.reward_food, 0), timber = timber + coalesce(node.reward_timber, 0),
                       stone = stone + coalesce(node.reward_stone, 0), gold = gold + coalesce(node.reward_gold, 0),
                       honor = honor + 10
     WHERE id = att.id;
    INSERT INTO battle_logs (realm_id, battle_type, attacker_id, attacker_name, attacker_alliance_id,
      defender_name, defender_kind, victory, attacker_power, march_id,
      loot_food, loot_timber, loot_stone, loot_gold)
    VALUES (m.realm_id, 'GATHER', att.id, att.username, att.alliance_id,
      coalesce(node.name, 'Resource site'), 'RESOURCE', true, m.troop_power, m.id,
      coalesce(node.reward_food,0), coalesce(node.reward_timber,0), coalesce(node.reward_stone,0), coalesce(node.reward_gold,0));
    RETURN;
  END IF;

  v_atk := (m.troop_power + CASE WHEN m.target_type IN ('KINGDOM','BASTION','STRONGHOLD','CAMP') THEN cf_tq(m.troops_json,'siege') * 12 ELSE 0 END)
           * (1 + cf_tech_level(att.alliance_id, 'ATTACK') * 0.06);

  IF m.target_type = 'BASTION' THEN
    SELECT * INTO node FROM world_nodes WHERE id = m.target_id;
    v_def := coalesce(node.garrison_power, 1200);
    c := cf_combat(v_atk, v_def);
    v_left := cf_scale_troops(m.troops_json, 1 - c.att_loss);
    IF c.victory THEN
      lf := node.reward_food; lt := node.reward_timber; ls := node.reward_stone; lg := node.reward_gold;
    END IF;
    PERFORM cf_march_home(m, v_left);
    v_aw := cf_hospitalize(att.id, m.troops_json, v_left, 0.5);   -- some of the fallen are carried home wounded
    UPDATE players SET food = food + lf, timber = timber + lt, stone = stone + ls, gold = gold + lg,
                       honor = honor + CASE WHEN c.victory THEN 80 + coalesce(node.level, 1) * 40 ELSE 15 END
     WHERE id = att.id;
    INSERT INTO battle_logs (realm_id, battle_type, attacker_id, attacker_name, attacker_alliance_id,
      defender_name, defender_kind, victory, attacker_power, defender_power, attacker_losses,
      loot_food, loot_timber, loot_stone, loot_gold, march_id)
    VALUES (m.realm_id, 'RAID', att.id, att.username, att.alliance_id,
      coalesce(node.name, 'Shadow Bastion'), 'BASTION', c.victory, round(v_atk), round(v_def),
      cf_unit_count(m.troops_json) - cf_unit_count(v_left), lf, lt, ls, lg, m.id);
    RETURN;
  END IF;

  IF m.target_type = 'STRONGHOLD' THEN
    SELECT alliance_id INTO v_sh_alliance FROM strongholds WHERE id::text = m.target_id;
    IF v_sh_alliance IS NULL OR v_sh_alliance = att.alliance_id OR cf_at_peace(att.alliance_id, v_sh_alliance) THEN
      PERFORM cf_march_home(m, m.troops_json);   -- fallen, or now a friend: army turns back
      RETURN;
    END IF;
    v_edge := cf_counter_edge(m.troops_json, cf_garrison_troops(m.target_id::uuid));
    v_atk := v_atk * v_edge;
    sb := cf_stronghold_battle(m.target_id::uuid, v_atk, att.username);
    v_left := cf_scale_troops(m.troops_json, 1 - sb.att_loss);
    PERFORM cf_march_home(m, v_left);
    v_aw := cf_hospitalize(att.id, m.troops_json, v_left, 0.5);   -- some of the fallen are carried home wounded
    UPDATE players SET honor = honor + CASE WHEN sb.destroyed THEN 400 WHEN sb.victory THEN 120 ELSE 15 END,
                       gold = gold + CASE WHEN sb.destroyed THEN 1500 ELSE 0 END
     WHERE id = att.id;
    INSERT INTO battle_logs (realm_id, battle_type, attacker_id, attacker_name, attacker_alliance_id,
      defender_name, defender_alliance_id, defender_kind, stronghold_id, victory,
      attacker_power, defender_power, attacker_losses, defender_losses, loot_gold, march_id)
    VALUES (m.realm_id, 'SIEGE', att.id, att.username, att.alliance_id,
      sb.sh_name, sb.owner_alliance, 'STRONGHOLD', CASE WHEN sb.destroyed THEN NULL ELSE m.target_id::uuid END, sb.victory,
      round(v_atk), round(sb.d), cf_unit_count(m.troops_json) - cf_unit_count(v_left), sb.def_losses,
      CASE WHEN sb.destroyed THEN 1500 ELSE 0 END, m.id);
    UPDATE battle_logs SET counter_pct = round((v_edge - 1) * 100) WHERE march_id = m.id;
    RETURN;
  END IF;

  IF m.target_type = 'CAMP' THEN
    SELECT * INTO v_camp FROM camps WHERE id::text = m.target_id AND status = 'CAMPED' FOR UPDATE;
    IF NOT FOUND THEN PERFORM cf_march_home(m, m.troops_json); RETURN; END IF;
    SELECT * INTO def FROM players WHERE id = v_camp.player_id FOR UPDATE;
    IF (att.alliance_id IS NOT NULL AND def.alliance_id = att.alliance_id) OR cf_at_peace(att.alliance_id, def.alliance_id) THEN
      PERFORM cf_march_home(m, m.troops_json); RETURN;
    END IF;
    v_def := round(v_camp.troop_power * (1 + cf_tech_level(def.alliance_id, 'DEFENSE') * 0.06));
    v_edge := cf_counter_edge(m.troops_json, v_camp.troops_json);
    v_atk := v_atk * v_edge;
    c := cf_combat(v_atk, v_def);
    v_left := cf_scale_troops(m.troops_json, 1 - c.att_loss);
    v_def_left := cf_scale_troops(v_camp.troops_json, 1 - c.def_loss);
    v_def_losses := cf_unit_count(v_camp.troops_json) - cf_unit_count(v_def_left);
    IF c.victory OR cf_unit_count(v_def_left) = 0 THEN
      PERFORM cf_return_troops(def.id, v_def_left);     -- routed: survivors flee home through the Waygate
      DELETE FROM camps WHERE id = v_camp.id;
    ELSE
      UPDATE camps SET troops_json = v_def_left, troop_power = cf_troop_power(v_def_left) WHERE id = v_camp.id;
      UPDATE players SET honor = honor + 40 WHERE id = def.id;
    END IF;
    PERFORM cf_march_home(m, v_left);
    v_aw := cf_hospitalize(att.id, m.troops_json, v_left, 0.5);   -- some of the fallen are carried home wounded
    UPDATE players SET honor = honor + CASE WHEN c.victory THEN 80 ELSE 10 END WHERE id = att.id;
    INSERT INTO battle_logs (realm_id, battle_type, attacker_id, attacker_name, attacker_alliance_id,
      defender_id, defender_name, defender_alliance_id, defender_kind, victory,
      attacker_power, defender_power, attacker_losses, defender_losses, march_id)
    VALUES (m.realm_id, 'RAID', att.id, att.username, att.alliance_id,
      def.id, left(def.username || '''s camp', 48), def.alliance_id, 'CAMP', c.victory,
      round(v_atk), round(v_def), cf_unit_count(m.troops_json) - cf_unit_count(v_left), v_def_losses, m.id);
    UPDATE battle_logs SET counter_pct = round((v_edge - 1) * 100) WHERE march_id = m.id;
    IF def.alliance_id IS NOT NULL THEN
      PERFORM cf_system_message(def.alliance_id, left(format('%s''s camp abroad was raided by %s and %s!',
        def.username, att.username, CASE WHEN c.victory THEN 'routed' ELSE 'held firm' END), 300));
    END IF;
    RETURN;
  END IF;

  -- Kingdom raid
  SELECT * INTO def FROM players WHERE id::text = m.target_id;
  IF NOT FOUND OR (def.shield_until IS NOT NULL AND def.shield_until > now())
     OR (att.alliance_id IS NOT NULL AND def.alliance_id = att.alliance_id)
     OR cf_at_peace(att.alliance_id, def.alliance_id) THEN
    PERFORM cf_march_home(m, m.troops_json);   -- target gone, shielded or now an ally: army turns back
    RETURN;
  END IF;

  v_tp := cf_wall_defense(def, m.troops_json);   -- the Castle Wall and its traps
  v_def := round(cf_tiered_power(cf_player_troops(def), def.troop_tiers)
                 * (1 + cf_tech_level(def.alliance_id, 'DEFENSE') * 0.06)) + def.keep_level * 60 + round(v_tp);
  v_edge := cf_counter_edge(m.troops_json, cf_player_troops(def));
  v_atk := v_atk * v_edge;
  c := cf_combat(v_atk, v_def);
  v_left := cf_scale_troops(m.troops_json, 1 - c.att_loss);
  v_def_left := cf_scale_troops(cf_player_troops(def), 1 - c.def_loss);
  v_def_losses := cf_unit_count(cf_player_troops(def)) - cf_unit_count(v_def_left);
  v_dw := cf_hospitalize(def.id, cf_player_troops(def), v_def_left, 0.9);   -- defenders mostly survive, wounded
  v_tl := cf_traps_lost(def.id, c.def_loss);

  IF c.victory THEN
    v_carry := GREATEST(cf_unit_count(v_left) * 20, 200) / 4;   -- each resource up to a quarter of carry
    lf := LEAST(floor(def.food * 0.15)::bigint, v_carry);
    lt := LEAST(floor(def.timber * 0.15)::bigint, v_carry);
    ls := LEAST(floor(def.stone * 0.15)::bigint, v_carry);
    lg := LEAST(floor(def.gold * 0.15)::bigint, v_carry);
  END IF;

  UPDATE players SET infantry = cf_tq(v_def_left,'infantry'), cavalry = cf_tq(v_def_left,'cavalry'),
                     archers = cf_tq(v_def_left,'archers'), siege = cf_tq(v_def_left,'siege'),
                     pikemen = cf_tq(v_def_left,'pikemen'), mages = cf_tq(v_def_left,'mages'),
                     food = food - lf, timber = timber - lt, stone = stone - ls, gold = gold - lg,
                     honor = honor + CASE WHEN c.victory THEN 0 ELSE 60 END
   WHERE id = def.id;
  PERFORM cf_march_home(m, v_left);
    v_aw := cf_hospitalize(att.id, m.troops_json, v_left, 0.5);   -- some of the fallen are carried home wounded
  UPDATE players SET food = food + lf, timber = timber + lt, stone = stone + ls, gold = gold + lg,
                     honor = honor + CASE WHEN c.victory THEN 120 ELSE 15 END
   WHERE id = att.id;

  INSERT INTO battle_logs (realm_id, battle_type, attacker_id, attacker_name, attacker_alliance_id,
    defender_id, defender_name, defender_alliance_id, defender_kind, victory,
    attacker_power, defender_power, attacker_losses, defender_losses,
    loot_food, loot_timber, loot_stone, loot_gold, march_id)
  VALUES (m.realm_id, 'RAID', att.id, att.username, att.alliance_id,
    def.id, def.username, def.alliance_id, 'PLAYER', c.victory,
    round(v_atk), round(v_def), cf_unit_count(m.troops_json) - cf_unit_count(v_left), v_def_losses,
    lf, lt, ls, lg, m.id);
  UPDATE battle_logs SET counter_pct = round((v_edge - 1) * 100) WHERE march_id = m.id;
  UPDATE battle_logs SET attacker_wounded = v_aw, defender_wounded = v_dw, traps_lost = v_tl, trap_power = round(v_tp)
   WHERE march_id = m.id;

  IF def.alliance_id IS NOT NULL THEN
    PERFORM cf_system_message(def.alliance_id,
      left(format('%s was raided by %s and %s!', def.username, att.username,
                  CASE WHEN c.victory THEN 'fell' ELSE 'held the walls' END), 300));
  END IF;
END $function$
;

-- ===== 26d: rally defenders fight at their troop tiers (same as 25c otherwise) =====

CREATE OR REPLACE FUNCTION cf_resolve_rally(p_rally uuid)
 RETURNS void
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO 'public'
AS $function$
DECLARE
  r rallies; p rally_participants; def players; node world_nodes; c record; v_tag text;
  v_siege bigint := 0; v_units bigint := 0; v_left_units bigint := 0;
  v_atk numeric; v_def numeric; v_def_left jsonb; v_def_losses bigint := 0; v_left jsonb;
  lf bigint := 0; lt bigint := 0; ls bigint := 0; lg bigint := 0; v_share numeric; v_carry bigint;
  sb record; v_sh_alliance uuid; v_def_alliance uuid; v_sh_id uuid; v_kind text;
  v_army jsonb := '{}'::jsonb; v_edge numeric := 1;
  v_aw bigint := 0; v_dw bigint := 0; v_tl bigint := 0; v_tp numeric := 0;
BEGIN
  SELECT * INTO r FROM rallies WHERE id = p_rally AND status = 'MARCHING' FOR UPDATE SKIP LOCKED;
  IF NOT FOUND THEN RETURN; END IF;
  UPDATE rallies SET status = 'RESOLVED' WHERE id = r.id;
  UPDATE marches SET status = 'COMPLETED', returns_at = now() WHERE rally_id = r.id AND status = 'MARCHING';
  SELECT tag INTO v_tag FROM alliances WHERE id = r.alliance_id;

  -- lock every castle involved in id order
  PERFORM 1 FROM players
   WHERE id IN (SELECT player_id FROM rally_participants WHERE rally_id = r.id)
      OR (r.target_type = 'KINGDOM' AND id::text = r.target_id)
   ORDER BY id FOR UPDATE;

  SELECT coalesce(sum(cf_tq(troops_json,'siege')), 0), coalesce(sum(cf_unit_count(troops_json)), 0)
    INTO v_siege, v_units FROM rally_participants WHERE rally_id = r.id;
  r.total_power := (SELECT coalesce(sum(power), 0) FROM rally_participants WHERE rally_id = r.id);
  FOR p IN SELECT * FROM rally_participants WHERE rally_id = r.id LOOP
    v_army := cf_add_troops(v_army, p.troops_json);
  END LOOP;
  v_atk := (r.total_power + v_siege * 12) * (1 + cf_tech_level(r.alliance_id, 'ATTACK') * 0.06);

  IF r.target_type = 'BASTION' THEN
    SELECT * INTO node FROM world_nodes WHERE id = r.target_id;
    v_def := coalesce(node.garrison_power, 1200);
    v_kind := 'BASTION';
  ELSIF r.target_type = 'STRONGHOLD' THEN
    SELECT alliance_id INTO v_sh_alliance FROM strongholds WHERE id::text = r.target_id;
    IF v_sh_alliance IS NULL OR v_sh_alliance = r.alliance_id OR cf_at_peace(r.alliance_id, v_sh_alliance) THEN
      FOR p IN SELECT * FROM rally_participants WHERE rally_id = r.id LOOP
        PERFORM cf_return_troops(p.player_id, p.troops_json);
      END LOOP;
      PERFORM cf_system_message(r.alliance_id,
        left(format('The rally on %s turned back: the stronghold has fallen or is now an ally.', r.target_name), 300));
      RETURN;
    END IF;
    v_edge := cf_counter_edge(v_army, cf_garrison_troops(r.target_id::uuid));
    v_atk := v_atk * v_edge;
    sb := cf_stronghold_battle(r.target_id::uuid, v_atk, left(format('[%s] War Rally', v_tag), 28));
    v_def := sb.d; v_def_alliance := sb.owner_alliance; v_kind := 'STRONGHOLD';
    v_sh_id := CASE WHEN sb.destroyed THEN NULL ELSE r.target_id::uuid END;
  ELSE
    SELECT * INTO def FROM players WHERE id::text = r.target_id;
    IF NOT FOUND OR (def.shield_until IS NOT NULL AND def.shield_until > now()) OR def.alliance_id = r.alliance_id
       OR cf_at_peace(r.alliance_id, def.alliance_id) THEN
      FOR p IN SELECT * FROM rally_participants WHERE rally_id = r.id LOOP
        PERFORM cf_return_troops(p.player_id, p.troops_json);
      END LOOP;
      PERFORM cf_system_message(r.alliance_id,
        left(format('The rally on %s turned back: the target was shielded or gone.', r.target_name), 300));
      RETURN;
    END IF;
    v_tp := cf_wall_defense(def, v_army);   -- the Castle Wall and its traps
    v_def := round(cf_tiered_power(cf_player_troops(def), def.troop_tiers)
                   * (1 + cf_tech_level(def.alliance_id, 'DEFENSE') * 0.06)) + def.keep_level * 60 + round(v_tp);
    v_def_alliance := def.alliance_id; v_kind := 'PLAYER';
    v_edge := cf_counter_edge(v_army, cf_player_troops(def));
    v_atk := v_atk * v_edge;
  END IF;

  IF r.target_type = 'STRONGHOLD' THEN
    SELECT sb.victory AS victory, sb.att_loss AS att_loss, 0::numeric AS def_loss INTO c;
    v_def_losses := sb.def_losses;
    IF sb.destroyed THEN lg := 3000; END IF;   -- spoils of a fallen stronghold, shared out
  ELSE
    c := cf_combat(v_atk, v_def);
  END IF;

  IF c.victory AND r.target_type <> 'STRONGHOLD' THEN
    IF r.target_type = 'BASTION' THEN
      -- rallies on bastions pay out 1.5x, shared between everyone who joined
      lf := round(node.reward_food * 1.5); lt := round(node.reward_timber * 1.5);
      ls := round(node.reward_stone * 1.5); lg := round(node.reward_gold * 1.5);
    ELSE
      v_carry := GREATEST(round(v_units * (1 - c.att_loss)) * 20, 200)::bigint / 4;
      lf := LEAST(floor(def.food * 0.25)::bigint, v_carry);
      lt := LEAST(floor(def.timber * 0.25)::bigint, v_carry);
      ls := LEAST(floor(def.stone * 0.25)::bigint, v_carry);
      lg := LEAST(floor(def.gold * 0.25)::bigint, v_carry);
    END IF;
  END IF;

  IF r.target_type = 'KINGDOM' THEN
    v_def_left := cf_scale_troops(cf_player_troops(def), 1 - c.def_loss);
    v_def_losses := cf_unit_count(cf_player_troops(def)) - cf_unit_count(v_def_left);
    v_dw := cf_hospitalize(def.id, cf_player_troops(def), v_def_left, 0.9);
    v_tl := cf_traps_lost(def.id, c.def_loss);
    UPDATE players SET infantry = cf_tq(v_def_left,'infantry'), cavalry = cf_tq(v_def_left,'cavalry'),
                       archers = cf_tq(v_def_left,'archers'), siege = cf_tq(v_def_left,'siege'),
                       pikemen = cf_tq(v_def_left,'pikemen'), mages = cf_tq(v_def_left,'mages'),
                       food = food - lf, timber = timber - lt, stone = stone - ls, gold = gold - lg,
                       honor = honor + CASE WHEN c.victory THEN 0 ELSE 100 END
     WHERE id = def.id;
  END IF;

  FOR p IN SELECT * FROM rally_participants WHERE rally_id = r.id LOOP
    v_left := cf_scale_troops(p.troops_json, 1 - c.att_loss);
    v_left_units := v_left_units + cf_unit_count(v_left);
    v_share := p.power::numeric / GREATEST(r.total_power, 1);
    PERFORM cf_return_troops(p.player_id, v_left);
    v_aw := v_aw + cf_hospitalize(p.player_id, p.troops_json, v_left, 0.5);
    UPDATE players SET food = food + floor(lf * v_share), timber = timber + floor(lt * v_share),
                       stone = stone + floor(ls * v_share), gold = gold + floor(lg * v_share),
                       honor = honor + CASE WHEN c.victory THEN 60 ELSE 10 END
     WHERE id = p.player_id;
  END LOOP;

  INSERT INTO battle_logs (realm_id, battle_type, attacker_id, attacker_name, attacker_alliance_id,
    defender_id, defender_name, defender_alliance_id, defender_kind, victory,
    attacker_power, defender_power, attacker_losses, defender_losses,
    loot_food, loot_timber, loot_stone, loot_gold, rally_id)
  VALUES (r.realm_id, 'RALLY', r.leader_id, left(format('[%s] War Rally', v_tag), 28), r.alliance_id,
    def.id, r.target_name, v_def_alliance, v_kind,
    c.victory, round(v_atk), round(v_def), v_units - v_left_units, v_def_losses, lf, lt, ls, lg, r.id);
  UPDATE battle_logs SET stronghold_id = v_sh_id WHERE rally_id = r.id AND v_sh_id IS NOT NULL;
  UPDATE battle_logs SET counter_pct = round((v_edge - 1) * 100) WHERE rally_id = r.id;
  UPDATE battle_logs SET attacker_wounded = v_aw, defender_wounded = v_dw, traps_lost = v_tl, trap_power = round(v_tp)
   WHERE rally_id = r.id;

  PERFORM cf_system_message(r.alliance_id, left(format('Rally %s against %s! Plunder: %s food, %s timber, %s stone, %s gold.',
    CASE WHEN c.victory THEN 'VICTORY' ELSE 'DEFEAT' END, r.target_name, lf, lt, ls, lg), 300));
  IF def.alliance_id IS NOT NULL THEN
    PERFORM cf_system_message(def.alliance_id, left(format('%s was hit by a [%s] rally and %s!',
      def.username, v_tag, CASE WHEN c.victory THEN 'fell' ELSE 'held the walls' END), 300));
  END IF;
END $function$
;
