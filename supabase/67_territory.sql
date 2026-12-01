-- Part 67: alliance territory: banners (9 x 9 tiles each), turf buffs and the Alliance Resource Mine. Run after part 66.

-- ===== 67a: banners =====
CREATE TABLE IF NOT EXISTS alliance_banners (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  alliance_id uuid NOT NULL REFERENCES alliances(id) ON DELETE CASCADE,
  realm_id text NOT NULL REFERENCES realms(id) ON DELETE CASCADE,
  gx int NOT NULL, gy int NOT NULL,                 -- centre tile on the 600 x 600 grid
  placed_by uuid REFERENCES players(id) ON DELETE SET NULL,
  created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS alliance_banners_realm ON alliance_banners (realm_id);
ALTER TABLE alliance_banners ENABLE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS "read banners" ON alliance_banners;
CREATE POLICY "read banners" ON alliance_banners FOR SELECT TO authenticated USING (true);
GRANT SELECT ON alliance_banners TO authenticated;

-- Banners an alliance may plant: 10 + Banner Expansion (up to 40).
CREATE OR REPLACE FUNCTION cf_banner_cap(p_alliance uuid) RETURNS int
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT 10 + cf_atech_value('BANNER_EXPANSION', cf_atech_level(p_alliance, 'BANNER_EXPANSION'))::int
$$;

-- Whose turf is this spot (map units)? Banners cover their 9 x 9 tiles; strongholds count as banners.
CREATE OR REPLACE FUNCTION cf_turf_owner(p_realm text, p_x numeric, p_y numeric) RETURNS uuid
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT a FROM (
    SELECT alliance_id AS a FROM alliance_banners
     WHERE realm_id = p_realm AND abs(gx - cf_tile_of(p_x)) <= 4 AND abs(gy - cf_tile_of(p_y)) <= 4
    UNION ALL
    SELECT alliance_id FROM strongholds
     WHERE home_realm_id = p_realm AND abs(cf_tile_of(pos_x) - cf_tile_of(p_x)) <= 4 AND abs(cf_tile_of(pos_y) - cf_tile_of(p_y)) <= 4
  ) x LIMIT 1
$$;
CREATE OR REPLACE FUNCTION cf_in_own_turf(p players) RETURNS boolean
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT p.alliance_id IS NOT NULL AND cf_turf_owner(p.home_realm_id, p.pos_x, p.pos_y) IS NOT DISTINCT FROM p.alliance_id
$$;
REVOKE ALL ON FUNCTION cf_turf_owner(text, numeric, numeric), cf_in_own_turf(players) FROM PUBLIC, anon, authenticated;

-- Officers and the leader plant a banner at a spot (map units). It costs the planter 25,000 Stone.
-- Not on another alliance's land (9 tiles apart), not on the Black Soil.
CREATE OR REPLACE FUNCTION plant_banner(p_x int, p_y int) RETURNS jsonb
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE me players := cf_me_for_update(); v_gx int := cf_tile_of(p_x); v_gy int := cf_tile_of(p_y); n int;
BEGIN
  IF me.alliance_id IS NULL OR me.alliance_role NOT IN ('LEADER', 'OFFICER') THEN RAISE EXCEPTION 'Only officers and the leader plant banners.'; END IF;
  IF v_gx NOT BETWEEN 4 AND 595 OR v_gy NOT BETWEEN 4 AND 595 THEN RAISE EXCEPTION 'Too close to the edge of the realm.'; END IF;
  IF cf_in_black_soil(p_x, p_y) THEN RAISE EXCEPTION 'The Black Soil can''t be claimed.'; END IF;
  SELECT count(*) INTO n FROM alliance_banners WHERE alliance_id = me.alliance_id;
  IF n >= cf_banner_cap(me.alliance_id) THEN RAISE EXCEPTION 'Your alliance has all % banners up (Banner Expansion adds more).', cf_banner_cap(me.alliance_id); END IF;
  IF EXISTS (SELECT 1 FROM alliance_banners WHERE realm_id = me.home_realm_id AND alliance_id <> me.alliance_id AND abs(alliance_banners.gx - v_gx) < 9 AND abs(alliance_banners.gy - v_gy) < 9)
     OR EXISTS (SELECT 1 FROM strongholds s WHERE s.home_realm_id = me.home_realm_id AND s.alliance_id <> me.alliance_id
                AND abs(cf_tile_of(s.pos_x) - v_gx) < 9 AND abs(cf_tile_of(s.pos_y) - v_gy) < 9) THEN
    RAISE EXCEPTION 'Another alliance holds that land.';
  END IF;
  IF EXISTS (SELECT 1 FROM alliance_banners WHERE alliance_id = me.alliance_id AND alliance_banners.gx = v_gx AND alliance_banners.gy = v_gy) THEN
    RAISE EXCEPTION 'A banner already stands there.';
  END IF;
  IF me.stone < 25000 THEN RAISE EXCEPTION 'A banner costs 25,000 Stone.'; END IF;
  UPDATE players SET stone = stone - 25000 WHERE id = me.id;
  INSERT INTO alliance_banners (alliance_id, realm_id, gx, gy, placed_by) VALUES (me.alliance_id, me.home_realm_id, v_gx, v_gy, me.id);
  PERFORM cf_system_message(me.alliance_id, format('%s planted a banner at (%s, %s).', me.username, round(p_x / 14.0), round(p_y / 14.0)));
  RETURN jsonb_build_object('banners', n + 1, 'cap', cf_banner_cap(me.alliance_id));
END $$;

CREATE OR REPLACE FUNCTION remove_banner(p_banner uuid) RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE me players := cf_me_for_update();
BEGIN
  IF me.alliance_role NOT IN ('LEADER', 'OFFICER') THEN RAISE EXCEPTION 'Only officers and the leader take banners down.'; END IF;
  DELETE FROM alliance_banners WHERE id = p_banner AND alliance_id = me.alliance_id;
  IF NOT FOUND THEN RAISE EXCEPTION 'That banner isn''t yours.'; END IF;
END $$;

CREATE OR REPLACE FUNCTION my_turf() RETURNS jsonb
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT jsonb_build_object('in_turf', cf_in_own_turf(p),
    'banners', (SELECT count(*) FROM alliance_banners WHERE alliance_id = p.alliance_id),
    'cap', CASE WHEN p.alliance_id IS NOT NULL THEN cf_banner_cap(p.alliance_id) ELSE 0 END,
    'can_plant', p.alliance_role IN ('LEADER', 'OFFICER'),
    'mine', (SELECT jsonb_build_object('id', id, 'resource', resource, 'x', pos_x, 'y', pos_y) FROM world_spawns WHERE alliance_id = p.alliance_id LIMIT 1))
    FROM players p WHERE p.id = auth.uid()
$$;
REVOKE ALL ON FUNCTION plant_banner(int, int), remove_banner(uuid), my_turf() FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION plant_banner(int, int), remove_banner(uuid), my_turf() TO authenticated;

-- ===== 67b: the Alliance Resource Mine =====
-- One per alliance, inside its own turf. Members gather from it (one march each); it never runs dry and
-- gathering there is safe.
ALTER TABLE world_spawns ADD COLUMN IF NOT EXISTS alliance_id uuid REFERENCES alliances(id) ON DELETE CASCADE;

CREATE OR REPLACE FUNCTION build_alliance_mine(p_x int, p_y int, p_resource text) RETURNS jsonb
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE me players := cf_me_for_update(); r text := upper(coalesce(p_resource, ''));
BEGIN
  IF me.alliance_id IS NULL OR me.alliance_role NOT IN ('LEADER', 'OFFICER') THEN RAISE EXCEPTION 'Only officers and the leader build the mine.'; END IF;
  IF r NOT IN ('FOOD', 'TIMBER', 'STONE', 'GOLD') THEN RAISE EXCEPTION 'Pick Food, Wood, Stone or Gold.'; END IF;
  IF cf_turf_owner(me.home_realm_id, p_x, p_y) IS DISTINCT FROM me.alliance_id THEN RAISE EXCEPTION 'Build the mine on your own turf.'; END IF;
  IF EXISTS (SELECT 1 FROM marches m JOIN world_spawns s ON s.id::text = m.target_id
              WHERE s.alliance_id = me.alliance_id AND m.status = 'MARCHING') THEN
    RAISE EXCEPTION 'Wait for everyone to finish gathering at the old mine.';
  END IF;
  DELETE FROM world_spawns WHERE alliance_id = me.alliance_id;
  INSERT INTO world_spawns (realm_id, kind, level, zone, grid_x, grid_y, pos_x, pos_y, resource, reserve, remaining, power, alliance_id)
  VALUES (me.home_realm_id, 'TILE', 7, cf_zone(cf_tile_of(p_x), cf_tile_of(p_y)), cf_tile_of(p_x), cf_tile_of(p_y), p_x, p_y, r,
          999999999, 999999999, 0, me.alliance_id);
  PERFORM cf_system_message(me.alliance_id, format('%s built the Alliance %s Mine.', me.username, CASE r WHEN 'TIMBER' THEN 'Wood' ELSE initcap(r) END));
  RETURN my_turf();
END $$;
REVOKE ALL ON FUNCTION build_alliance_mine(int, int, text) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION build_alliance_mine(int, int, text) TO authenticated;

-- ===== 67c: turf at work =====
CREATE OR REPLACE FUNCTION dispatch_march(p_type text, p_target_type text, p_target_id text,
  p_troops jsonb, p_from_camp boolean DEFAULT false) RETURNS uuid
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE v_id uuid; me players; node world_nodes; res text; pct numeric; sp world_spawns; mm marches; amt bigint;
BEGIN
  SELECT * INTO me FROM players WHERE id = auth.uid();
  IF FOUND AND cf_unit_count(p_troops) > cf_march_cap(me) THEN   -- the snapshot's march capacity
    RAISE EXCEPTION 'A march holds at most % troops. Banner Command research raises it.', cf_march_cap(me);
  END IF;
  IF upper(p_type) = 'REINFORCE' AND p_target_type = 'KINGDOM' THEN
    DECLARE h players; BEGIN
      SELECT * INTO h FROM players WHERE id::text = p_target_id;
      IF FOUND AND cf_embassy_used(h.id) + cf_unit_count(p_troops) > cf_embassy_cap(h) THEN
        RAISE EXCEPTION 'Their castle has room for % more allied troops.', GREATEST(cf_embassy_cap(h) - cf_embassy_used(h.id), 0);
      END IF;
    END;
  END IF;
  PERFORM cf_set_extra_troops(p_troops);
  v_id := dispatch_march(p_type, p_target_type, p_target_id, cf_tq(p_troops,'infantry'), cf_tq(p_troops,'cavalry'),
                         cf_tq(p_troops,'archers'), cf_tq(p_troops,'siege'), p_from_camp);
  UPDATE marches SET troop_power = round(troop_power * cf_tier_factor(player_id, troops_json)
         * CASE WHEN p_type IN ('RAID','ATTACK') THEN cf_attack_bonus(player_id, target_type) ELSE 1 END) WHERE id = v_id;
  -- the slowest unit sets the pace (speed 120 = the old pace)
  UPDATE marches SET arrives_at = departed_at + (arrives_at - departed_at) * (120.0 / cf_army_speed(troops_json, me.troop_tiers))
   WHERE id = v_id;
  -- gathering takes time at the site: amount / (5 a second x (1 + gathering speed research))
  IF upper(p_type) = 'GATHER' THEN
    SELECT * INTO node FROM world_nodes WHERE id = p_target_id;
    IF FOUND THEN
      res := CASE GREATEST(coalesce(node.reward_food, 0), coalesce(node.reward_timber, 0), coalesce(node.reward_stone, 0), coalesce(node.reward_gold, 0))
               WHEN coalesce(node.reward_gold, 0) THEN 'gold' WHEN coalesce(node.reward_stone, 0) THEN 'stone'
               WHEN coalesce(node.reward_timber, 0) THEN 'timber' ELSE 'food' END;
      pct := (cf_stat_snapshot(me)->>('gather_' || res))::numeric;   -- research + Stewards + gear
      UPDATE marches SET arrives_at = arrives_at + make_interval(secs => ceil(cf_gather_seconds(node, pct)))
       WHERE id = v_id;
    END IF;
  END IF;
  -- Black Soil (part 60): the stretch inside the 40 x 40 square round the Citadel goes at half speed;
  -- the Citadel garrison holds 1,000,000 troops at most
  IF p_target_type = 'LANDMARK' AND (SELECT kind FROM landmarks WHERE id = p_target_id) = 'CITADEL' THEN
    SELECT * INTO mm FROM marches WHERE id = v_id;
    IF NOT cf_in_black_soil(mm.start_x, mm.start_y) AND GREATEST(abs(mm.start_x - mm.target_x), abs(mm.start_y - mm.target_y)) > 0 THEN
      UPDATE marches SET arrives_at = arrives_at + (arrives_at - departed_at)
             * (20.0 / GREATEST(abs(mm.start_x - mm.target_x), abs(mm.start_y - mm.target_y))) WHERE id = v_id;
    END IF;
    IF upper(p_type) = 'REINFORCE' AND (SELECT coalesce(sum(cf_unit_count(troops_json)), 0) FROM landmark_garrisons WHERE landmark_id = p_target_id)
         + cf_unit_count(mm.troops_json) > 1000000 THEN
      RAISE EXCEPTION 'The Sovereign Citadel holds at most 1,000,000 troops.';
    END IF;
  END IF;
  -- hunting costs stamina (part 57)
  IF upper(p_type) IN ('RAID', 'ATTACK') AND p_target_type = 'MONSTER' THEN
    PERFORM cf_spend_stamina(me.id, cf_hunt_stamina(me));
  END IF;
  -- resource tiles: the army carries what it can, gathering at 16.67 Food or Wood a second (Stone 7.5, Gold 2)
  -- x (1 + gathering speed), and holds the tile while it works
  IF upper(p_type) = 'GATHER' AND p_target_type = 'RTILE' THEN
    SELECT * INTO sp FROM world_spawns WHERE id::text = p_target_id FOR UPDATE;
    IF sp.alliance_id IS NULL AND sp.gatherer IS NOT NULL THEN RAISE EXCEPTION 'Someone is already gathering there.'; END IF;
    SELECT * INTO mm FROM marches WHERE id = v_id;
    amt := LEAST(sp.remaining, round(cf_army_load(mm.troops_json, me.troop_tiers)
             * (1 + (cf_rstat(me.research, 'load') + coalesce((cf_hero_bonus(me)->>'load')::numeric, 0)) / 100)));   -- + hero load (part 67)
    IF amt <= 0 THEN RAISE EXCEPTION 'That army cannot carry anything.'; END IF;
    pct := coalesce((cf_stat_snapshot(me)->>('gather_' || lower(sp.resource)))::numeric, 0);
    IF me.alliance_id IS NOT NULL AND cf_turf_owner(me.home_realm_id, sp.pos_x, sp.pos_y) = me.alliance_id THEN
      pct := pct + 20 + cf_atech(me.id, 'HOMELAND_HARVEST');   -- own turf: +20% and Homeland Harvest (part 67)
    END IF;
    IF sp.alliance_id IS NULL THEN
      UPDATE world_spawns SET gatherer = v_id, gather_amount = amt, idle_since = NULL WHERE id = sp.id;
    END IF;
    UPDATE marches SET arrives_at = arrives_at + make_interval(secs => ceil(amt / (cf_tile_rate(sp.resource) * (1 + pct / 100))))
     WHERE id = v_id;
  END IF;
  RETURN v_id;
END $$;

CREATE OR REPLACE FUNCTION cf_spawn_target(p_src players, p_type text, p_id text, OUT x int, OUT y int, OUT tname text, OUT defense bigint)
LANGUAGE plpgsql STABLE SECURITY DEFINER SET search_path = public AS $$
DECLARE s world_spawns;
BEGIN
  SELECT * INTO s FROM world_spawns WHERE id::text = p_id;
  IF NOT FOUND THEN RAISE EXCEPTION 'That target is gone.'; END IF;
  IF s.realm_id <> p_src.home_realm_id THEN RAISE EXCEPTION 'That is in another realm.'; END IF;
  IF p_type = 'RAID' THEN
    IF s.kind = 'BOSS' THEN RAISE EXCEPTION 'Rally bosses can only be attacked with an alliance rally.'; END IF;
    IF s.kind <> 'MONSTER' THEN RAISE EXCEPTION 'Only monsters can be hunted.'; END IF;
    IF s.level > p_src.monster_level + 1 THEN
      RAISE EXCEPTION 'Beat a Level % monster first (your best is Level %).', s.level - 1, p_src.monster_level;
    END IF;
    tname := cf_monster_family(s.level) || ' Lv ' || s.level;
  ELSIF p_type = 'GATHER' THEN
    IF s.kind <> 'TILE' THEN RAISE EXCEPTION 'Gathering only works on resource tiles.'; END IF;
    IF s.alliance_id IS NOT NULL THEN   -- the Alliance Resource Mine (part 67)
      IF s.alliance_id IS DISTINCT FROM p_src.alliance_id THEN RAISE EXCEPTION 'That mine belongs to another alliance.'; END IF;
      IF EXISTS (SELECT 1 FROM marches WHERE player_id = p_src.id AND target_id = p_id AND status = 'MARCHING') THEN
        RAISE EXCEPTION 'You already have a march at the Alliance Mine.';
      END IF;
      tname := 'Alliance ' || CASE s.resource WHEN 'TIMBER' THEN 'Wood' ELSE initcap(lower(s.resource)) END || ' Mine';
    ELSE
      IF s.gatherer IS NOT NULL THEN RAISE EXCEPTION 'Someone is already gathering there.'; END IF;
      tname := initcap(lower(s.resource)) || ' tile Lv ' || s.level;
    END IF;
  ELSE   -- RALLY
    IF s.kind <> 'BOSS' THEN RAISE EXCEPTION 'Rallies on the map target rally bosses.'; END IF;
    tname := (cf_boss_row(s.level)).name;
  END IF;
  x := s.pos_x; y := s.pos_y; defense := s.power;
END $$;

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
    amt := round(cf_army_load(m.troops_json, att.troop_tiers) * (1 + (cf_rstat(att.research, 'load') + coalesce((cf_hero_bonus(att)->>'load')::numeric, 0)) / 100));
    sweep := false;
  ELSE
    amt := LEAST(s.remaining, s.gather_amount);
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
  INSERT INTO battle_logs (realm_id, battle_type, attacker_id, attacker_name, attacker_alliance_id,
    defender_name, defender_kind, victory, attacker_power, march_id, loot_food, loot_timber, loot_stone, loot_gold)
  VALUES (m.realm_id, 'GATHER', att.id, att.username, att.alliance_id, CASE WHEN s.alliance_id IS NOT NULL THEN 'Alliance Mine' ELSE initcap(lower(s.resource)) || ' tile Lv ' || s.level END, 'RESOURCE',
    true, m.troop_power, m.id, f, t, st, g)
  RETURNING id INTO lid;
  UPDATE battle_logs SET details = details || jsonb_build_object('tile', jsonb_build_object('level', s.level, 'resource', s.resource,
      'gathered', amt, 'bonus', bonus, 'sweep', sweep, 'left', CASE WHEN sweep THEN 0 ELSE s.remaining - amt END, 'materials', mats))
   WHERE id = lid;
END $$;

CREATE OR REPLACE FUNCTION cf_accrue_player(p_id uuid) RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE
  p players; y numeric := 1;
  f bigint := 0; t bigint := 0; s bigint := 0; g bigint := 0; eat bigint := 0;
BEGIN
  SELECT * INTO p FROM players WHERE id = p_id FOR UPDATE;
  IF NOT FOUND OR p.is_bot THEN RETURN; END IF;
  -- at most every 30 seconds, so rounding never eats production
  IF LEAST(p.harvest_food_at, p.harvest_timber_at, p.harvest_stone_at, p.harvest_gold_at) > now() - interval '30 seconds' THEN RETURN; END IF;
  IF cf_in_own_turf(p) THEN y := 1.15; END IF;   -- castle inside alliance turf: +15% city output (part 67)
  f := cf_made_since(round(cf_yield_base('FOOD',   p.farm_level)   * (y + cf_research_bonus(p.id, 'FOOD_YIELD')   / 100))::bigint, p.harvest_food_at);
  t := cf_made_since(round(cf_yield_base('TIMBER', p.lumber_level) * (y + cf_research_bonus(p.id, 'TIMBER_YIELD') / 100))::bigint, p.harvest_timber_at);
  s := cf_made_since(round(cf_yield_base('STONE',  p.quarry_level) * (p.keep_level >= 5)::int * (y + cf_research_bonus(p.id, 'STONE_YIELD')  / 100))::bigint, p.harvest_stone_at);
  g := cf_made_since(round(cf_yield_base('GOLD',   p.mint_level) * (p.keep_level >= 12)::int   * (y + cf_research_bonus(p.id, 'GOLD_YIELD')   / 100))::bigint, p.harvest_gold_at);
  -- army upkeep over the same stretch (at most 10 hours, like production); loose Food stops at 0 (part 64)
  eat := round(cf_upkeep_hour(p) * LEAST(GREATEST(extract(epoch FROM now() - p.harvest_food_at), 0), 36000) / 3600.0)::bigint;
  UPDATE players SET
    food   = GREATEST(LEAST(food + GREATEST(f, 0), 999999999) - eat, 0),
    timber = LEAST(timber + GREATEST(t, 0), 999999999),
    stone  = LEAST(stone  + GREATEST(s, 0), 999999999),
    gold   = LEAST(gold   + GREATEST(g, 0), 999999999),
    harvest_food_at = now(), harvest_timber_at = now(), harvest_stone_at = now(), harvest_gold_at = now(),
    last_harvest_at = now()
  WHERE id = p.id;
END $$;

CREATE OR REPLACE FUNCTION cf_trap_buff(p players) RETURNS float8
LANGUAGE sql STABLE AS $$
  SELECT p.wall_level * 3 + coalesce((p.research->>'TRAPCRAFT')::int, 0) * 5.0 + cf_rstat(p.research, 'trap_atk')::float8
         + cf_gear_stat(p.gear_stats, 'trap_atk')::float8
         + coalesce((cf_hero_bonus(p, true)->>'trap_atk')::float8, 0)          -- heroes (part 67)
         + CASE WHEN cf_in_own_turf(p) THEN 10 ELSE 0 END                       -- alliance turf (part 67)
$$;

CREATE OR REPLACE FUNCTION cf_stat_snapshot(p players, p_target text DEFAULT 'KINGDOM', p_rally boolean DEFAULT false, p_home boolean DEFAULT false)
RETURNS jsonb LANGUAGE plpgsql STABLE SECURITY DEFINER SET search_path = public AS $$
DECLARE
  r jsonb := coalesce(p.research, '{}'::jsonb); g jsonb := coalesce(p.gear_stats, '{}'::jsonb); t jsonb := coalesce(p.talents, '{}'::jsonb);
  b jsonb; res jsonb; c text; cap jsonb; tot jsonb := '{}'::jsonb; k text; atk0 numeric; turf numeric := 0; def0 numeric; hp0 numeric; heroes numeric := 0; hb jsonb;
BEGIN
  hb := cf_hero_bonus(p, p_home);   -- the leading heroes (part 58)
  turf := CASE WHEN p_home AND cf_in_own_turf(p) THEN cf_atech(p.id, 'TURF_SUPREMACY') ELSE 0 END;   -- part 67
  -- Lv 25 resource plots: Sawmill +1.5% ranged & siege DEF, Quarry +1.5% infantry & trap HP, Gold Mine +1.5% cavalry & mage ATK
  cap := jsonb_build_object(
    'def_archers', CASE WHEN p.lumber_level >= 25 THEN 1.5 ELSE 0 END, 'def_siege', CASE WHEN p.lumber_level >= 25 THEN 1.5 ELSE 0 END,
    'hp_infantry', CASE WHEN p.quarry_level >= 25 THEN 1.5 ELSE 0 END, 'trap_hp', CASE WHEN p.quarry_level >= 25 THEN 1.5 ELSE 0 END,
    'atk_cavalry', CASE WHEN p.mint_level >= 25 THEN 1.5 ELSE 0 END, 'atk_mages', CASE WHEN p.mint_level >= 25 THEN 1.5 ELSE 0 END);
  atk0 := cf_parts_sum(cf_atk_parts(p, p_target)) + cf_rstat(r, 'atk_global')
          + CASE WHEN p.frenzy_until > now() THEN 5 ELSE 0 END
          + CASE WHEN p.horn_until > now() THEN 10 ELSE 0 END + turf;   -- War Horn (part 61), Turf Supremacy (part 67)   -- War Frenzy (part 59)                      -- research, talents, gear, title, VIP, alliance
  def0 := cf_parts_sum(cf_def_parts(p)) + cf_rstat(r, 'def_global') + CASE WHEN p.ward_until > now() THEN 10 ELSE 0 END + turf;   -- Iron Ward, Turf Supremacy
  hp0  := cf_lord_level(p.honor) + CASE WHEN p_home THEN p.keep_level ELSE 0 END                    -- building passive: the Keep guards its own
          + cf_rstat(r, 'hp_global') + cf_gear_stat(g, 'hp_all') + cf_talent_pct(t, 'VITALITY') + heroes
          + cf_title_pct(p.id, 'hp') + turf;   -- royal titles (part 60), Turf Supremacy (part 67)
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
                      + cf_talent_pct(t, 'SCHOLARS') + cf_gear_stat(g, 'research_speed') + cf_title_pct(p.id, 'research') + cf_atech(p.id, 'SHARED_BLUEPRINTS'),
    'train_speed', cf_research_bonus(p.id, 'DRILL_DOCTRINE'),                                         -- research + Drillmasters + gear + VIP
    'march_speed', cf_research_bonus(p.id, 'CARTOGRAPHY') + coalesce((hb->>'march_speed')::numeric, 0),                                            -- research + gear + VIP
    'march_cap', round((cf_march_base(p.keep_level) + cf_rstat(r, 'march_cap') + cf_talent_pct(t, 'MARSHAL') + coalesce((hb->>'march_cap')::numeric, 0) + cf_title_pct(p.id, 'march_cap'))
                 * (1 + cf_vip_pct(p.id, 'march_cap') / 100.0)),   -- VIP 11: +10%
    'rally_cap', round((cf_rally_base(p.alliance_hall_level) + cf_rstat(r, 'rally_cap')) * (1 + (cf_title_pct(p.id, 'rally_cap') + cf_atech(p.id, 'COALITION_PHALANX')) / 100.0)),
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
    'beds', cf_player_beds(p), 'lord_level', cf_lord_level(p.honor), 'heroes', cf_heroes_power(p.id), 'frenzy', p.frenzy_until > now(), 'title', cf_title_of(p.id), 'in_turf', cf_in_own_turf(p), 'rally_speed', cf_atech(p.id, 'WARHORN_ASSEMBLY'), 'vip', cf_vip_level(p.vip_points), 'march_slots', cf_march_slots_of(p), 'builder2', cf_has_builder2(p), 'hero_bonus', hb, 'gear_power', cf_gear_stat(g, 'power'));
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
