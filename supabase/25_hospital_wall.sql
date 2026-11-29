-- ===== 25a: Field Hospital (wounded troops) and Castle Wall with traps: columns and helpers =====
-- From Iron Crown: troops lost in battle can be wounded instead of killed (up to your hospital's beds),
-- and the Castle Wall holds traps that fight attackers at your gates.

ALTER TABLE players ADD COLUMN IF NOT EXISTS hospital_level int NOT NULL DEFAULT 1 CHECK (hospital_level BETWEEN 1 AND 25);
ALTER TABLE players ADD COLUMN IF NOT EXISTS wall_level     int NOT NULL DEFAULT 1 CHECK (wall_level BETWEEN 1 AND 25);
ALTER TABLE players ADD COLUMN IF NOT EXISTS wounded jsonb NOT NULL DEFAULT '{}'::jsonb;
ALTER TABLE players ADD COLUMN IF NOT EXISTS traps   jsonb NOT NULL DEFAULT '{}'::jsonb;

ALTER TABLE battle_logs ADD COLUMN IF NOT EXISTS attacker_wounded bigint NOT NULL DEFAULT 0;
ALTER TABLE battle_logs ADD COLUMN IF NOT EXISTS defender_wounded bigint NOT NULL DEFAULT 0;
ALTER TABLE battle_logs ADD COLUMN IF NOT EXISTS traps_lost       bigint NOT NULL DEFAULT 0;
ALTER TABLE battle_logs ADD COLUMN IF NOT EXISTS trap_power       bigint NOT NULL DEFAULT 0;

CREATE OR REPLACE FUNCTION cf_hospital_beds(p_level int) RETURNS bigint
LANGUAGE sql IMMUTABLE AS $$ SELECT 400::bigint * GREATEST(p_level, 1) $$;

CREATE OR REPLACE FUNCTION cf_trap_capacity(p_wall int) RETURNS bigint
LANGUAGE sql IMMUTABLE AS $$ SELECT 150::bigint * GREATEST(p_wall, 1) $$;

-- Trap stats: defense per trap, wall level to unlock, power, and the cost of one trap.
CREATE OR REPLACE FUNCTION cf_trap_def(p_key text,
  OUT defense int, OUT unlock_wall int, OUT power int, OUT food int, OUT timber int, OUT stone int, OUT gold int)
LANGUAGE plpgsql IMMUTABLE AS $$
BEGIN
  CASE p_key
    WHEN 'SPIKES'    THEN defense := 14; unlock_wall := 1; power := 3; food := 0;  timber := 60; stone := 30; gold := 0;
    WHEN 'OIL'       THEN defense := 20; unlock_wall := 4; power := 4; food := 40; timber := 60; stone := 50; gold := 0;
    WHEN 'CROSSBOWS' THEN defense := 30; unlock_wall := 7; power := 6; food := 0;  timber := 90; stone := 60; gold := 25;
    ELSE RAISE EXCEPTION 'Unknown trap %', p_key;
  END CASE;
END $$;

CREATE OR REPLACE FUNCTION cf_trap_count(t jsonb, k text) RETURNS bigint
LANGUAGE sql IMMUTABLE AS $$ SELECT GREATEST(coalesce((t ->> k)::bigint, 0), 0) $$;

-- What the wall and its traps add to a castle's defense. Each trap is +50% against the troops it counters:
-- spikes vs cavalry, boiling oil vs infantry and pikemen, crossbows vs archers, siege and mages.
CREATE OR REPLACE FUNCTION cf_wall_defense(d players, army jsonb) RETURNS numeric
LANGUAGE plpgsql STABLE AS $$
DECLARE n numeric := GREATEST(cf_unit_count(army), 1);
BEGIN
  RETURN d.wall_level * 120
    + cf_trap_count(d.traps, 'SPIKES')    * 14 * (1 + 0.5 * cf_tq(army, 'cavalry') / n)
    + cf_trap_count(d.traps, 'OIL')       * 20 * (1 + 0.5 * (cf_tq(army, 'infantry') + cf_tq(army, 'pikemen')) / n)
    + cf_trap_count(d.traps, 'CROSSBOWS') * 30 * (1 + 0.5 * (cf_tq(army, 'archers') + cf_tq(army, 'siege') + cf_tq(army, 'mages')) / n);
END $$;

-- Moves part of an army's losses into the player's hospital, as far as free beds allow. Returns how many.
CREATE OR REPLACE FUNCTION cf_hospitalize(p_player uuid, p_before jsonb, p_after jsonb, p_frac numeric) RETURNS bigint
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE
  pl players; k text; want jsonb := '{}'::jsonb; total bigint := 0; free bigint; scale numeric; added bigint := 0; n bigint;
BEGIN
  SELECT * INTO pl FROM players WHERE id = p_player;
  IF NOT FOUND THEN RETURN 0; END IF;
  FOREACH k IN ARRAY cf_troop_keys() LOOP
    n := floor(GREATEST(cf_tq(p_before, k) - cf_tq(p_after, k), 0) * p_frac);
    IF n > 0 THEN want := want || jsonb_build_object(k, n); total := total + n; END IF;
  END LOOP;
  IF total = 0 THEN RETURN 0; END IF;
  free := GREATEST(cf_hospital_beds(pl.hospital_level) - cf_unit_count(pl.wounded), 0);
  IF free = 0 THEN RETURN 0; END IF;
  scale := LEAST(1, free::numeric / total);
  want := cf_scale_troops(want, scale);
  added := cf_unit_count(want);
  UPDATE players SET wounded = cf_add_troops(wounded, want) WHERE id = p_player;
  RETURN added;
END $$;

-- Traps destroyed in a defense: the same share as the troops lost, x1.5. Returns how many.
CREATE OR REPLACE FUNCTION cf_traps_lost(p_player uuid, p_def_loss numeric) RETURNS bigint
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE t jsonb; keep numeric := 1 - LEAST(coalesce(p_def_loss, 0) * 1.5, 1); before bigint; nt jsonb := '{}'::jsonb; k text;
BEGIN
  SELECT traps INTO t FROM players WHERE id = p_player;
  before := cf_trap_count(t,'SPIKES') + cf_trap_count(t,'OIL') + cf_trap_count(t,'CROSSBOWS');
  IF before = 0 THEN RETURN 0; END IF;
  FOREACH k IN ARRAY ARRAY['SPIKES','OIL','CROSSBOWS'] LOOP
    nt := nt || jsonb_build_object(k, floor(cf_trap_count(t, k) * keep));
  END LOOP;
  UPDATE players SET traps = nt WHERE id = p_player;
  RETURN before - (cf_trap_count(nt,'SPIKES') + cf_trap_count(nt,'OIL') + cf_trap_count(nt,'CROSSBOWS'));
END $$;
REVOKE ALL ON FUNCTION cf_hospitalize(uuid, jsonb, jsonb, numeric), cf_traps_lost(uuid, numeric) FROM PUBLIC, anon, authenticated;

-- ===== 25b: single-army battles use the wall, traps and hospital =====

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
  v_def := round(cf_troop_power(cf_player_troops(def))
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

-- ===== 25c: rallies use the wall, traps and hospital =====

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
    v_def := round(cf_troop_power(cf_player_troops(def))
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

-- ===== 25d: healing, building traps, the two new buildings and power =====

-- Heal every wounded troop now. Costs a quarter of what training them cost (food + gold).
CREATE OR REPLACE FUNCTION heal_wounded() RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE p players := cf_me_for_update(); n bigint; cf bigint; cg bigint;
BEGIN
  n := cf_unit_count(p.wounded);
  IF n = 0 THEN RAISE EXCEPTION 'No wounded troops in the hospital.'; END IF;
  cf := n * 6; cg := n * 3;
  IF p.food < cf OR p.gold < cg THEN RAISE EXCEPTION 'Healing needs % Food and % Gold.', cf, cg; END IF;
  UPDATE players SET
    food = food - cf, gold = gold - cg,
    infantry = infantry + cf_tq(p.wounded, 'infantry'), cavalry = cavalry + cf_tq(p.wounded, 'cavalry'),
    archers  = archers  + cf_tq(p.wounded, 'archers'),  siege   = siege   + cf_tq(p.wounded, 'siege'),
    pikemen  = pikemen  + cf_tq(p.wounded, 'pikemen'),  mages   = mages   + cf_tq(p.wounded, 'mages'),
    wounded = '{}'::jsonb
  WHERE id = p.id RETURNING * INTO p;
  RETURN p;
END $$;

-- Build traps for the Castle Wall (instant, paid in resources).
CREATE OR REPLACE FUNCTION build_traps(p_type text, p_qty int) RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE p players := cf_me_for_update(); d record; have bigint; q bigint := coalesce(p_qty, 0);
BEGIN
  d := cf_trap_def(p_type);
  IF q < 1 THEN RAISE EXCEPTION 'Choose how many traps to build.'; END IF;
  IF p.wall_level < d.unlock_wall THEN RAISE EXCEPTION 'Unlocks at Castle Wall Lv %.', d.unlock_wall; END IF;
  have := cf_trap_count(p.traps,'SPIKES') + cf_trap_count(p.traps,'OIL') + cf_trap_count(p.traps,'CROSSBOWS');
  IF have + q > cf_trap_capacity(p.wall_level) THEN
    RAISE EXCEPTION 'Your wall holds % traps (% room left).', cf_trap_capacity(p.wall_level), GREATEST(cf_trap_capacity(p.wall_level) - have, 0);
  END IF;
  IF p.food < d.food * q OR p.timber < d.timber * q OR p.stone < d.stone * q OR p.gold < d.gold * q THEN
    RAISE EXCEPTION 'Not enough resources for % traps.', q;
  END IF;
  UPDATE players SET
    food = food - d.food * q, timber = timber - d.timber * q, stone = stone - d.stone * q, gold = gold - d.gold * q,
    traps = traps || jsonb_build_object(p_type, cf_trap_count(traps, p_type) + q)
  WHERE id = p.id RETURNING * INTO p;
  RETURN p;
END $$;

REVOKE ALL ON FUNCTION heal_wounded(), build_traps(text, int) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION heal_wounded(), build_traps(text, int) TO authenticated;

CREATE OR REPLACE FUNCTION cf_building_base(p_key text,
  OUT food int, OUT timber int, OUT stone int, OUT gold int, OUT dur int)
LANGUAGE plpgsql IMMUTABLE AS $$
BEGIN
  CASE p_key
    WHEN 'KEEP'          THEN food:=320; timber:=320; stone:=280; gold:=150; dur:=20;
    WHEN 'BARRACKS'      THEN food:=240; timber:=220; stone:=180; gold:=90;  dur:=15;
    WHEN 'STABLES'       THEN food:=260; timber:=240; stone:=160; gold:=110; dur:=16;
    WHEN 'ARCHERY'       THEN food:=220; timber:=260; stone:=160; gold:=100; dur:=15;
    WHEN 'SIEGE'         THEN food:=240; timber:=300; stone:=260; gold:=160; dur:=22;
    WHEN 'ALLIANCE_HALL' THEN food:=200; timber:=240; stone:=220; gold:=140; dur:=18;
    WHEN 'DRILL'         THEN food:=260; timber:=240; stone:=200; gold:=120; dur:=16;
    WHEN 'ACADEMY'       THEN food:=240; timber:=260; stone:=240; gold:=180; dur:=18;
    WHEN 'WATCHTOWER'    THEN food:=200; timber:=260; stone:=280; gold:=120; dur:=16;
    WHEN 'HOSPITAL'      THEN food:=260; timber:=240; stone:=200; gold:=100; dur:=15;
    WHEN 'WALL'          THEN food:=200; timber:=300; stone:=340; gold:=120; dur:=20;
    WHEN 'FARM'          THEN food:=120; timber:=180; stone:=120; gold:=40;  dur:=12;
    WHEN 'LUMBER'        THEN food:=160; timber:=120; stone:=140; gold:=40;  dur:=12;
    WHEN 'QUARRY'        THEN food:=180; timber:=180; stone:=120; gold:=60;  dur:=14;
    WHEN 'MINT'          THEN food:=200; timber:=200; stone:=180; gold:=80;  dur:=16;
    ELSE RAISE EXCEPTION 'Unknown building %', p_key;
  END CASE;
END $$;

CREATE OR REPLACE FUNCTION cf_power_trigger() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
  NEW.power := NEW.keep_level * 450
    + (NEW.barracks_level + NEW.stables_level + NEW.archery_level + NEW.siege_level + NEW.alliance_hall_level
       + NEW.drill_level + NEW.academy_level + NEW.watchtower_level + NEW.hospital_level + NEW.wall_level) * 160
    + (NEW.farm_level + NEW.lumber_level + NEW.quarry_level + NEW.mint_level) * 110
    + NEW.infantry * 10 + NEW.cavalry * 16 + NEW.archers * 12 + NEW.siege * 30
    + NEW.pikemen * 11 + NEW.mages * 22
    + cf_trap_count(NEW.traps, 'SPIKES') * 3 + cf_trap_count(NEW.traps, 'OIL') * 4 + cf_trap_count(NEW.traps, 'CROSSBOWS') * 6
    + NEW.honor;
  RETURN NEW;
END $$;

-- bots get matching walls and hospitals, and a few spikes
UPDATE players SET hospital_level = LEAST(keep_level, 25), wall_level = LEAST(keep_level, 25),
  traps = jsonb_build_object('SPIKES', 40 * keep_level) WHERE is_bot;
