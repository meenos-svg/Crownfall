-- Part 134: Lord active skills, Stage 2 (cast them from the skill drawer).
--
-- The 10 active nodes of the talent trees (part 133) can be cast once learned. players.skill_state holds,
-- per skill: "cd" (cooldown ends), "until" (timed buff ends) and "armed" (waits for your next battle).
--   cast_lord_skill(skill) -> {skill, cd, until, armed, ...}
--   * Immediate Return:   every march out (not rallies) comes home now; gatherers bring what they have so far.
--   * Total Mobilization: +10% march capacity for 1 hour.
--   * Rescue:             your next battle where troops would die sends them to the hospital instead (up to beds).
--   * Arcane Cataclysm:   your next attack: +15% damage for every troop class and +15% Mage defense penetration.
--   * Bumper Harvest:     5 hours of your city's output at once.
--   * Crazy Gathering:    +100% gathering speed for 2 hours (marches sent while it runs).
--   * Instant Gather:     your gatherers finish at once with a full load and head home.
--   * Energetic Surge:    +50 stamina (over the cap, up to 200).
--   * Trap & Mana Surge:  500 wall traps of your best kind (room allowing) and +20% training speed for 1 hour.
--   * Sovereign's Sanctuary: storehouse protection x2 and +20% wall trap damage for 2 hours.
-- Cooldowns shrink with cf_skill_cdr (the Command Sanctum, part 135; 0 until then).
--
-- Run after part 133.

ALTER TABLE players ADD COLUMN IF NOT EXISTS skill_state jsonb NOT NULL DEFAULT '{}'::jsonb;

CREATE OR REPLACE FUNCTION cf_skill_live(s jsonb, p_id text) RETURNS boolean LANGUAGE sql STABLE AS $$
  SELECT coalesce((s -> p_id ->> 'until')::timestamptz > now(), false)
$$;

CREATE OR REPLACE FUNCTION cf_skill_armed(s jsonb, p_id text) RETURNS boolean LANGUAGE sql IMMUTABLE AS $$
  SELECT coalesce((s -> p_id ->> 'armed')::boolean, false)
$$;

-- Cooldown reduction in percent (the Command Sanctum adds it in part 135).
CREATE OR REPLACE FUNCTION cf_skill_cdr(p players) RETURNS numeric LANGUAGE sql STABLE AS $$ SELECT 0::numeric $$;

-- Battle sheet extras from skills: Arcane Cataclysm when attacking, Sovereign's Sanctuary when defending at home.
CREATE OR REPLACE FUNCTION cf_skill_battle(p players, p_home boolean) RETURNS jsonb LANGUAGE sql STABLE AS $$
  SELECT CASE WHEN NOT p_home AND cf_skill_armed(p.skill_state, 'ACT_W03B') THEN
           jsonb_build_object('dealt_infantry', 15, 'dealt_cavalry', 15, 'dealt_archers', 15, 'dealt_siege', 15,
                              'dealt_pikemen', 15, 'dealt_mages', 15, 'pierce_mages', 15)
         ELSE '{}'::jsonb END
      || CASE WHEN p_home AND cf_skill_live(p.skill_state, 'ACT_B03') THEN jsonb_build_object('trap_atk', 20) ELSE '{}'::jsonb END
$$;

DO $$ DECLARE f text;
BEGIN
  FOREACH f IN ARRAY ARRAY['cf_skill_live(jsonb,text)', 'cf_skill_armed(jsonb,text)', 'cf_skill_cdr(players)', 'cf_skill_battle(players,boolean)'] LOOP
    EXECUTE 'REVOKE EXECUTE ON FUNCTION ' || f || ' FROM PUBLIC, anon';
  END LOOP;
END $$;

-- ---------------------------------------------------------------- hooks (each must find its spot)
DO $$
DECLARE d text; d2 text; k text;
BEGIN
  d := pg_get_functiondef('cf_stat_snapshot(players,text,boolean,boolean)'::regprocedure);
  IF position('cf_skill_battle' IN d) = 0 THEN
    -- Arcane Cataclysm / Sanctuary ride with the heroes' and talents' bonus
    d2 := replace(d, 'hb := cf_stats_add(cf_hero_bonus(p, p_home), cf_talent_battle(t));',
                     'hb := cf_stats_add(cf_stats_add(cf_hero_bonus(p, p_home), cf_talent_battle(t)), cf_skill_battle(p, p_home));');
    IF d2 = d THEN RAISE EXCEPTION 'part 134: talent bonus line (part 133) not found in cf_stat_snapshot'; END IF;
    d := d2;
    -- Total Mobilization: +10% march capacity
    d2 := regexp_replace(d, '\(1 \+ cf_vip_pct\(p\.id, ''march_cap''\) / 100\.0\)',
                         '(1 + cf_vip_pct(p.id, ''march_cap'') / 100.0 + CASE WHEN cf_skill_live(p.skill_state, ''ACT_W02'') THEN 0.10 ELSE 0 END)');
    IF d2 = d THEN RAISE EXCEPTION 'part 134: march capacity line not found in cf_stat_snapshot'; END IF;
    d := d2;
    -- Crazy Gathering: +100% gathering speed
    FOREACH k IN ARRAY ARRAY['food', 'timber', 'stone', 'gold'] LOOP
      d2 := regexp_replace(d, '''gather_' || k || ''',\s*', '''gather_' || k || ''', CASE WHEN cf_skill_live(p.skill_state, ''ACT_E02'') THEN 100 ELSE 0 END + ');
      IF d2 = d THEN RAISE EXCEPTION 'part 134: gather_% line not found in cf_stat_snapshot', k; END IF;
      d := d2;
    END LOOP;
    EXECUTE d;
  END IF;

  -- Trap & Mana Surge: +20% training speed
  d := pg_get_functiondef('cf_research_bonus_raw(uuid,text)'::regprocedure);
  IF position('ACT_B02' IN d) = 0 THEN
    d2 := regexp_replace(d, '(WHEN\s+''DRILL_DOCTRINE''\s+THEN\s+cf_talent_pct\(talents,\s*''DRILLMASTERS''\))',
                         '\1 + CASE WHEN cf_skill_live(skill_state, ''ACT_B02'') THEN 20 ELSE 0 END');
    IF d2 = d THEN RAISE EXCEPTION 'part 134: training line not found in cf_research_bonus_raw'; END IF;
    EXECUTE d2;
  END IF;

  -- Rescue: the next battle where troops would die sends them all to the hospital (beds allowing)
  d := pg_get_functiondef('cf_hospitalize(uuid,jsonb,jsonb,numeric)'::regprocedure);
  IF position('ACT_W03A' IN d) = 0 THEN
    d2 := regexp_replace(d, '(SELECT \* INTO pl FROM players WHERE id = p_player;\s*IF NOT FOUND THEN RETURN 0; END IF;)',
      '\1 IF p_frac < 1 AND cf_skill_armed(pl.skill_state, ''ACT_W03A'') AND EXISTS (SELECT 1 FROM unnest(cf_troop_keys()) kk WHERE cf_tq(p_before, kk) > cf_tq(p_after, kk)) THEN '
      || 'p_frac := 1; UPDATE players SET skill_state = jsonb_set(skill_state, ''{ACT_W03A,armed}'', ''false'') WHERE id = p_player; '
      || 'SELECT * INTO pl FROM players WHERE id = p_player; END IF;   -- Rescue (part 134)');
    IF d2 = d THEN RAISE EXCEPTION 'part 134: player lookup not found in cf_hospitalize'; END IF;
    EXECUTE d2;
  END IF;
END $$;

-- Sovereign's Sanctuary: storehouse protection doubles.
CREATE OR REPLACE FUNCTION cf_vault_safe(p players) RETURNS bigint LANGUAGE sql STABLE AS $$
  SELECT round(cf_storehouse_safe(p.storehouse_level) * (1 + cf_rstat(p.research, 'vault') / 100)
               * CASE WHEN cf_skill_live(p.skill_state, 'ACT_B03') THEN 2 ELSE 1 END)::bigint
$$;
CREATE OR REPLACE FUNCTION cf_vault_safe(p players, p_res text) RETURNS bigint LANGUAGE sql STABLE AS $$
  SELECT round(cf_lvl_value(CASE lower(p_res) WHEN 'stone' THEN 'vault_stone' WHEN 'gold' THEN 'vault_gold' ELSE 'vault_fw' END, p.storehouse_level)
               * (1 + cf_rstat(p.research, 'vault') / 100) * CASE WHEN cf_skill_live(p.skill_state, 'ACT_B03') THEN 2 ELSE 1 END)::bigint
$$;

-- Sovereign's Sanctuary: +20% wall trap damage.
CREATE OR REPLACE FUNCTION cf_trap_buff(p players) RETURNS double precision LANGUAGE sql STABLE AS $$
  SELECT p.wall_level * 3 + coalesce((p.research->>'TRAPCRAFT')::int, 0) * 5.0
       + cf_rstat(p.research, 'trap_atk')::float8 + cf_gear_stat(p.gear_stats, 'trap_atk')::float8
       + coalesce((cf_hero_bonus(p, true)->>'trap_atk')::float8, 0)   -- heroes (part 67)
       + CASE WHEN cf_in_own_turf(p) THEN 10 ELSE 0 END + cf_atech(p.id, 'trap_atk_pct')::float8   -- alliance turf (part 67)
       + cf_tstat(p.talents, 'trap_atk')::float8   -- Bastion Engineer (part 133)
       + CASE WHEN cf_skill_live(p.skill_state, 'ACT_B03') THEN 20 ELSE 0 END   -- Sovereign's Sanctuary (part 134)
$$;

-- Arcane Cataclysm is spent by the attack it powered.
CREATE OR REPLACE FUNCTION cf_skill_on_battle() RETURNS trigger LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
BEGIN
  IF NEW.attacker_id IS NOT NULL AND coalesce(NEW.battle_type, '') NOT IN ('GATHER', 'CAMPAIGN') THEN
    UPDATE players SET skill_state = jsonb_set(skill_state, '{ACT_W03B,armed}', 'false')
     WHERE id = NEW.attacker_id AND cf_skill_armed(skill_state, 'ACT_W03B');
  END IF;
  RETURN NEW;
END $$;
REVOKE EXECUTE ON FUNCTION cf_skill_on_battle() FROM PUBLIC, anon, authenticated;
DROP TRIGGER IF EXISTS trg_skill_on_battle ON battle_logs;
CREATE TRIGGER trg_skill_on_battle AFTER INSERT ON battle_logs FOR EACH ROW EXECUTE FUNCTION cf_skill_on_battle();

-- ---------------------------------------------------------------- casting
CREATE OR REPLACE FUNCTION cast_lord_skill(p_skill text) RETURNS jsonb
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE
  p players := cf_me_for_update(); n talent_nodes; st jsonb; cd timestamptz; m marches; frac numeric; cnt int := 0;
  y numeric := 1; f bigint := 0; t bigint := 0; s bigint := 0; g bigint := 0; cur int; nw int; tk text; room bigint; add bigint := 0;
  res jsonb := '{}'::jsonb;
BEGIN
  SELECT * INTO n FROM talent_nodes WHERE id = p_skill AND kind <> 'PASSIVE';
  IF NOT FOUND THEN RAISE EXCEPTION 'Unknown skill %', p_skill; END IF;
  IF cf_talent_rank(p.talents, n.id) < 1 THEN RAISE EXCEPTION 'Learn % in your talent tree first.', n.name; END IF;
  st := coalesce(p.skill_state -> n.id, '{}'::jsonb);
  cd := (st ->> 'cd')::timestamptz;
  IF cd > now() THEN
    RAISE EXCEPTION '% is cooling down: % left.', n.name,
      to_char(make_interval(secs => ceil(extract(epoch FROM cd - now()))), 'HH24"h "MI"m"');
  END IF;

  CASE n.id
  WHEN 'ACT_W01' THEN   -- Immediate Return
    FOR m IN SELECT * FROM marches WHERE player_id = p.id AND status = 'MARCHING' AND march_type <> 'RALLY' FOR UPDATE LOOP
      IF m.march_type = 'GATHER' AND m.target_type = 'RTILE' THEN
        frac := LEAST(GREATEST(extract(epoch FROM now() - m.departed_at) / GREATEST(extract(epoch FROM m.arrives_at - m.departed_at), 1), 0), 1);
        UPDATE marches SET arrives_at = now() WHERE id = m.id;
        PERFORM set_config('cf.gather_frac', frac::text, true);
        PERFORM cf_resolve_tile_march(m.id);
        PERFORM set_config('cf.gather_frac', '1', true);
      ELSE
        UPDATE marches SET status = 'RECALLED', returns_at = now() WHERE id = m.id;
        PERFORM cf_march_home(m, m.troops_json);
      END IF;
      cnt := cnt + 1;
    END LOOP;
    IF cnt = 0 THEN RAISE EXCEPTION 'You have no marches out to call home.'; END IF;
    res := jsonb_build_object('marches', cnt);
  WHEN 'ACT_E01' THEN   -- Bumper Harvest: 5 hours of output
    IF cf_in_own_turf(p) THEN y := 1.15; END IF;
    f := round(cf_plot_yield(p, 'FOOD') * (y + cf_research_bonus(p.id, 'FOOD_YIELD') / 100) * 5);
    t := round(cf_plot_yield(p, 'TIMBER') * (y + cf_research_bonus(p.id, 'TIMBER_YIELD') / 100) * 5);
    s := round(cf_plot_yield(p, 'STONE') * (p.keep_level >= 5)::int * (y + cf_research_bonus(p.id, 'STONE_YIELD') / 100) * 5);
    g := round(cf_plot_yield(p, 'GOLD') * (p.keep_level >= 12)::int * (y + cf_research_bonus(p.id, 'GOLD_YIELD') / 100) * 5);
    UPDATE players SET food = LEAST(food + f, 999999999), timber = LEAST(timber + t, 999999999),
                       stone = LEAST(stone + s, 999999999), gold = LEAST(gold + g, 999999999) WHERE id = p.id;
    res := jsonb_build_object('food', f, 'timber', t, 'stone', s, 'gold', g);
  WHEN 'ACT_E03' THEN   -- Instant Gather
    FOR m IN SELECT * FROM marches WHERE player_id = p.id AND status = 'MARCHING' AND march_type = 'GATHER' AND target_type = 'RTILE' FOR UPDATE LOOP
      UPDATE marches SET arrives_at = now() WHERE id = m.id;
      PERFORM set_config('cf.gather_frac', '1', true);
      PERFORM cf_resolve_tile_march(m.id);
      cnt := cnt + 1;
    END LOOP;
    IF cnt = 0 THEN RAISE EXCEPTION 'You have no gatherers out on resource tiles.'; END IF;
    res := jsonb_build_object('marches', cnt);
  WHEN 'ACT_B01' THEN   -- Energetic Surge
    cur := cf_stamina_now(p);
    IF cur >= 200 THEN RAISE EXCEPTION 'Your stamina is already full (200).'; END IF;
    nw := LEAST(cur + 50, 200);
    UPDATE players SET stamina = nw,
      stamina_at = CASE WHEN nw >= cf_stamina_max(p) THEN now() ELSE stamina_at + make_interval(secs => (cur - p.stamina) * cf_stamina_secs(p)) END
     WHERE id = p.id;
    res := jsonb_build_object('stamina', nw);
  WHEN 'ACT_B02' THEN   -- Trap & Mana Surge: traps now, training buff below
    SELECT k INTO tk FROM unnest(cf_trap_keys()) k WHERE cf_trap_count(p.traps, k) > 0 ORDER BY (cf_trap_stats(k)).tier DESC LIMIT 1;
    tk := coalesce(tk, 'SPIKE_STAKES');
    room := GREATEST(cf_player_trap_cap(p) - cf_traps_total(p.traps), 0);
    add := LEAST(500, room);
    IF add > 0 THEN
      UPDATE players SET traps = coalesce(traps, '{}'::jsonb) || jsonb_build_object(tk, cf_trap_count(traps, tk) + add) WHERE id = p.id;
    END IF;
    res := jsonb_build_object('trap', tk, 'traps', add);
  ELSE NULL;   -- the rest are timed buffs or armed for the next battle
  END CASE;

  st := jsonb_build_object('cd', now() + make_interval(secs => ceil(coalesce(n.cooldown_secs, 0) * (1 - LEAST(cf_skill_cdr(p), 50) / 100.0))));
  IF n.duration_secs IS NOT NULL THEN st := st || jsonb_build_object('until', now() + make_interval(secs => n.duration_secs)); END IF;
  IF n.id IN ('ACT_W03A', 'ACT_W03B') THEN st := st || jsonb_build_object('armed', true); END IF;
  UPDATE players SET skill_state = coalesce(skill_state, '{}'::jsonb) || jsonb_build_object(n.id, st) WHERE id = p.id;
  RETURN jsonb_build_object('skill', n.id, 'name', n.name) || st || res;
END $$;
REVOKE EXECUTE ON FUNCTION cast_lord_skill(text) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION cast_lord_skill(text) TO authenticated;
