-- ===== 96: the realm is three times bigger =====
-- Every realm grows from 1,400 x 1,400 units to 4,200 x 4,200: 300 x 300 map squares (was 100 x 100) and an
-- 1,800 x 1,800 tile grid (was 600 x 600), centre tile (900, 900). Everything already on the map keeps its
-- place relative to the realm: every stored position is multiplied by 3 once (castles, strongholds, camps,
-- marches, rallies, monsters, tiles, bosses, banners, world sites, landmarks and the dragon).
-- Sizes stay the same (a castle is still 3 x 3 squares, a banner claims 9 x 9 tiles), so there is 3x the room.
-- Zones scale with it (Sovereign Center 0-120 tiles, Royal Inner Ring 120-330, Heartland 330-600).
-- Marches move twice as fast per tile, so a trip across the same share of the map takes 1.5x as long as before.
-- Spawns: 3x the monsters and resource tiles, 2x the rally bosses (the map still feels three times roomier).
-- The land mask (100 x 100) is read at a third of the scale.

CREATE TABLE IF NOT EXISTS cf_flags (key text PRIMARY KEY, set_at timestamptz NOT NULL DEFAULT now());

DO $do$
BEGIN
  IF NOT EXISTS (SELECT 1 FROM cf_flags WHERE key = 'realm_x3') THEN
    UPDATE realms SET map_width = 4200, map_height = 4200;
    UPDATE players SET pos_x = LEAST(pos_x * 3, 4199), pos_y = LEAST(pos_y * 3, 4199);
    UPDATE strongholds SET pos_x = pos_x * 3, pos_y = pos_y * 3;
    UPDATE camps SET pos_x = pos_x * 3, pos_y = pos_y * 3;
    UPDATE marches SET start_x = start_x * 3, start_y = start_y * 3, target_x = target_x * 3, target_y = target_y * 3;
    UPDATE rallies SET target_x = target_x * 3, target_y = target_y * 3;
    UPDATE world_spawns SET grid_x = grid_x * 3 + 1, grid_y = grid_y * 3 + 1, pos_x = pos_x * 3, pos_y = pos_y * 3;
    UPDATE alliance_banners SET gx = gx * 3 + 1, gy = gy * 3 + 1;
    UPDATE world_nodes SET map_x = map_x * 3 + 1, map_y = map_y * 3 + 1;
    UPDATE landmarks SET map_x = map_x * 3 + 1, map_y = map_y * 3 + 1;
    UPDATE dragons SET map_x = map_x * 3 + 1, map_y = map_y * 3 + 1;
    INSERT INTO cf_flags (key) VALUES ('realm_x3');
  END IF;
END $do$;
ALTER TABLE realms ALTER COLUMN map_width SET DEFAULT 4200, ALTER COLUMN map_height SET DEFAULT 4200;
REVOKE ALL ON TABLE cf_flags FROM anon, authenticated;
ALTER TABLE cf_flags ENABLE ROW LEVEL SECURITY;

-- ===== 96b: land, castle spots, strongholds, expeditions (map squares 0-299) =====
CREATE OR REPLACE FUNCTION cf_is_land(p_realm text, x int, y int) RETURNS boolean
LANGUAGE plpgsql STABLE AS $$
DECLARE m text; idx int; nib int; mx int := x / 3; my int := y / 3;   -- part 96: the 100 x 100 mask covers 300 x 300 squares
BEGIN
  IF x < 6 OR y < 6 OR x > 293 OR y > 293 THEN RETURN false; END IF;
  SELECT land_mask INTO m FROM realms WHERE id = p_realm;
  IF m IS NULL OR length(m) < 2500 THEN RETURN true; END IF;
  idx := my * 100 + mx;
  nib := position(substr(m, idx / 4 + 1, 1) IN '0123456789abcdef') - 1;
  RETURN ((nib >> (3 - idx % 4)) & 1) = 0;
END $$;

-- cf_random_castle_spot (from 11_land.sql)
CREATE OR REPLACE FUNCTION cf_random_castle_spot(p_realm text, OUT px int, OUT py int)
LANGUAGE plpgsql VOLATILE SECURITY DEFINER SET search_path = public AS $$
DECLARE x int; y int; i int;
BEGIN
  FOR i IN 1..400 LOOP
    x := 18 + floor(random() * 264)::int;
    y := 18 + floor(random() * 264)::int;
    CONTINUE WHEN NOT cf_spot_ok(p_realm, x, y);
    CONTINUE WHEN EXISTS (SELECT 1 FROM players WHERE home_realm_id = p_realm
                            AND abs(pos_x / 14 - x) < 3 AND abs(pos_y / 14 - y) < 3);
    CONTINUE WHEN EXISTS (SELECT 1 FROM strongholds WHERE home_realm_id = p_realm
                            AND abs(pos_x / 14 - x) < 5 AND abs(pos_y / 14 - y) < 5);
    CONTINUE WHEN EXISTS (SELECT 1 FROM world_nodes WHERE abs(map_x - x) < 3 AND abs(map_y - y) < 3);
    CONTINUE WHEN EXISTS (SELECT 1 FROM landmarks WHERE realm_id = p_realm
                            AND abs(map_x - x) < 4 AND abs(map_y - y) < 4);
    px := x * 14 + 7; py := y * 14 + 7;
    RETURN;
  END LOOP;
  -- crowded realm: settle for any land spot
  FOR i IN 1..400 LOOP
    x := 12 + floor(random() * 276)::int;
    y := 12 + floor(random() * 276)::int;
    IF cf_is_land(p_realm, x, y) THEN px := x * 14 + 7; py := y * 14 + 7; RETURN; END IF;
  END LOOP;
  px := 2100; py := 2100;
END $$;

-- found_stronghold (from 11_land.sql)
CREATE OR REPLACE FUNCTION found_stronghold(p_x int, p_y int, p_realm text DEFAULT NULL) RETURNS uuid
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE me players := cf_me_for_update(); v_id uuid; v_near text; v_realm text;
BEGIN
  v_realm := coalesce(nullif(p_realm, ''), me.home_realm_id);
  IF v_realm <> me.home_realm_id AND NOT EXISTS (
       SELECT 1 FROM camps WHERE player_id = me.id AND realm_id = v_realm AND status = 'CAMPED') THEN
    RAISE EXCEPTION 'Set up your camp in that realm before raising a stronghold there.';
  END IF;
  IF me.alliance_role <> 'LEADER' THEN RAISE EXCEPTION 'Only the alliance leader can found a stronghold.'; END IF;
  IF EXISTS (SELECT 1 FROM strongholds WHERE alliance_id = me.alliance_id) THEN
    RAISE EXCEPTION 'Your alliance already has a stronghold.';
  END IF;
  IF p_x NOT BETWEEN 9 AND 290 OR p_y NOT BETWEEN 9 AND 290 THEN RAISE EXCEPTION 'Too close to the edge of the realm.'; END IF;
  IF NOT cf_spot_ok(v_realm, p_x, p_y) THEN
    RAISE EXCEPTION 'You can''t build there: pick open ground away from water, lava and mountains.';
  END IF;
  IF me.stone < 3000 OR me.gold < 2000 THEN RAISE EXCEPTION 'A stronghold costs 3,000 Stone and 2,000 Gold.'; END IF;

  SELECT name INTO v_near FROM world_nodes WHERE sqrt(power(map_x - p_x, 2) + power(map_y - p_y, 2)) < 4 LIMIT 1;
  IF v_near IS NOT NULL THEN RAISE EXCEPTION 'Too close to %.', v_near; END IF;
  SELECT username INTO v_near FROM players
   WHERE home_realm_id = v_realm AND sqrt(power(pos_x / 14.0 - p_x, 2) + power(pos_y / 14.0 - p_y, 2)) < 3 LIMIT 1;
  IF v_near IS NOT NULL THEN RAISE EXCEPTION 'Too close to the castle of %.', v_near; END IF;
  IF EXISTS (SELECT 1 FROM strongholds WHERE home_realm_id = v_realm
               AND sqrt(power(pos_x / 14.0 - p_x, 2) + power(pos_y / 14.0 - p_y, 2)) < 8) THEN
    RAISE EXCEPTION 'Too close to another stronghold.';
  END IF;

  UPDATE players SET stone = stone - 3000, gold = gold - 2000 WHERE id = me.id;
  INSERT INTO strongholds (alliance_id, home_realm_id, pos_x, pos_y, level, durability, max_durability)
  VALUES (me.alliance_id, v_realm, p_x * 14, p_y * 14, 1, 15000, 15000)
  RETURNING id INTO v_id;
  PERFORM cf_system_message(me.alliance_id,
    format('%s raised the alliance stronghold at (%s, %s)! Send troops to garrison it.', me.username, p_x, p_y));
  RETURN v_id;
END $$;

-- send_expedition (from 11_land.sql)
CREATE OR REPLACE FUNCTION send_expedition(p_realm text, p_x int, p_y int,
  p_infantry bigint, p_cavalry bigint, p_archers bigint, p_siege bigint) RETURNS uuid
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE me players := cf_me_for_update(); v_troops jsonb; v_id uuid; v_name text;
BEGIN
  SELECT name INTO v_name FROM realms WHERE id = p_realm;
  IF NOT FOUND THEN RAISE EXCEPTION 'Unknown realm.'; END IF;
  IF p_realm = me.home_realm_id THEN RAISE EXCEPTION 'Expeditions go to other realms. This is your home.'; END IF;
  IF EXISTS (SELECT 1 FROM camps WHERE player_id = me.id) THEN
    RAISE EXCEPTION 'You already have an expedition out. Recall it first.';
  END IF;
  IF p_x NOT BETWEEN 9 AND 290 OR p_y NOT BETWEEN 9 AND 290 THEN RAISE EXCEPTION 'Too close to the edge of the realm.'; END IF;
  IF NOT cf_is_land(p_realm, p_x, p_y) THEN
    RAISE EXCEPTION 'You can''t camp there: pick open ground away from water, lava and mountains.';
  END IF;
  v_troops := cf_take_troops(me, p_infantry, p_cavalry, p_archers, p_siege);
  INSERT INTO camps (player_id, realm_id, pos_x, pos_y, troops_json, troop_power, status, arrives_at)
  VALUES (me.id, p_realm, p_x * 14, p_y * 14, v_troops, cf_troop_power(v_troops), 'TRAVELING',
          now() + make_interval(secs => cf_waygate_seconds(me)))
  RETURNING id INTO v_id;
  IF me.alliance_id IS NOT NULL THEN
    PERFORM cf_system_message(me.alliance_id, left(format('%s led an expedition through the Waygate to %s.', me.username, v_name), 300));
  END IF;
  RETURN v_id;
END $$;

-- ===== 96c: zones, spawn spots, Black Soil, travel =====

-- cf_zone (from 57_monsters_bosses_tiles.sql)
CREATE OR REPLACE FUNCTION cf_zone(gx numeric, gy numeric) RETURNS int
LANGUAGE sql IMMUTABLE AS $$
  SELECT CASE WHEN d < 120 THEN 4 WHEN d < 330 THEN 3 WHEN d <= 600 THEN 2 ELSE 1 END
    FROM (SELECT sqrt(power(gx - 900, 2) + power(gy - 900, 2)) AS d) x
$$;

-- cf_spawn_spot (from 57_monsters_bosses_tiles.sql)
CREATE OR REPLACE FUNCTION cf_spawn_spot(p_realm text, p_zone int, OUT gx int, OUT gy int)
LANGUAGE plpgsql VOLATILE SECURITY DEFINER SET search_path = public AS $$
DECLARE rmin numeric; rmax numeric; a numeric; r numeric; x int; y int; i int;
BEGIN
  rmin := CASE p_zone WHEN 4 THEN 0 WHEN 3 THEN 120 WHEN 2 THEN 330 ELSE 601 END;
  rmax := CASE p_zone WHEN 4 THEN 119.5 WHEN 3 THEN 329.5 WHEN 2 THEN 600 ELSE 1260 END;
  FOR i IN 1..30 LOOP
    a := random() * 2 * pi(); r := sqrt(rmin * rmin + random() * (rmax * rmax - rmin * rmin));
    x := round(900 + r * cos(a)); y := round(900 + r * sin(a));
    CONTINUE WHEN x < 18 OR y < 18 OR x > 1781 OR y > 1781 OR cf_zone(x, y) <> p_zone;
    CONTINUE WHEN EXISTS (SELECT 1 FROM players WHERE home_realm_id = p_realm
                           AND abs(pos_x - cf_units_of(x)) < 16 AND abs(pos_y - cf_units_of(y)) < 16);
    CONTINUE WHEN EXISTS (SELECT 1 FROM world_spawns WHERE realm_id = p_realm AND abs(grid_x - x) < 3 AND abs(grid_y - y) < 3);
    gx := x; gy := y; RETURN;
  END LOOP;
END $$;

-- cf_in_black_soil (from 60_throne_war.sql)
CREATE OR REPLACE FUNCTION cf_in_black_soil(x numeric, y numeric) RETURNS boolean
LANGUAGE sql IMMUTABLE AS $$ SELECT x BETWEEN 2040 AND 2160 AND y BETWEEN 2040 AND 2160 $$;

-- cf_travel_seconds (from 57_monsters_bosses_tiles.sql)
CREATE OR REPLACE FUNCTION cf_travel_seconds(x1 int, y1 int, x2 int, y2 int, p_alliance uuid) RETURNS int
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT GREATEST(ceil(sqrt(power(x2 - x1, 2) + power(y2 - y1, 2)) * 3 / 7.0
    / (240 * (1 + (cf_tech_level(p_alliance, 'MARCH') * 5
                   + coalesce((SELECT (cf_stat_snapshot(pl)->>'march_speed')::numeric FROM players pl WHERE pl.id = auth.uid()), 0)) / 100) * 0.01))::int, 3)
$$;

-- scout_castle (from 59_scouting_siege.sql)
CREATE OR REPLACE FUNCTION scout_castle(p_target uuid) RETURNS uuid
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE p players := cf_me_for_update(); t players; cost int; secs int; mid uuid;
BEGIN
  SELECT * INTO t FROM players WHERE id = p_target;
  IF NOT FOUND THEN RAISE EXCEPTION 'That castle no longer exists.'; END IF;
  IF t.id = p.id THEN RAISE EXCEPTION 'You cannot scout your own castle.'; END IF;
  IF p.alliance_id IS NOT NULL AND t.alliance_id = p.alliance_id THEN RAISE EXCEPTION 'That lord is in your alliance.'; END IF;
  IF t.shield_until IS NOT NULL AND t.shield_until > now() THEN RAISE EXCEPTION 'A Peace Shield hides that castle from your scouts.'; END IF;
  IF t.cloak_until IS NOT NULL AND t.cloak_until > now() THEN RAISE EXCEPTION 'An Anti-Scout Cloak hides that castle.'; END IF;
  cost := cf_scout_cost(t.keep_level);
  IF p.gold < cost THEN RAISE EXCEPTION 'Scouting costs % Gold.', cost; END IF;
  -- tiles / (450 x (1 + march speed) x 0.01)
  secs := GREATEST(ceil(sqrt(power(t.pos_x - p.pos_x, 2) + power(t.pos_y - p.pos_y, 2)) * 3 / 7.0
          / (900 * (1 + coalesce((cf_stat_snapshot(p)->>'march_speed')::numeric, 0) / 100) * 0.01))::int, 3);
  UPDATE players SET gold = gold - cost WHERE id = p.id;
  INSERT INTO scout_missions (scout_id, target_id, start_x, start_y, arrives_at)
  VALUES (p.id, t.id, p.pos_x, p.pos_y, now() + make_interval(secs => secs)) RETURNING id INTO mid;
  PERFORM cf_war_frenzy(p.id);
  RETURN mid;
END $$;

-- cf_chain_hunt (from 74_vip_perks.sql)
CREATE OR REPLACE FUNCTION cf_chain_hunt(m marches, s world_spawns, p_left jsonb) RETURNS boolean
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE nx world_spawns; d0 numeric; d1 numeric; secs numeric;
BEGIN
  IF m.hits_left < 1 OR cf_unit_count(p_left) < 1 THEN RETURN false; END IF;
  SELECT * INTO nx FROM world_spawns w
   WHERE w.realm_id = s.realm_id AND w.kind = 'MONSTER' AND w.level = s.level AND w.id <> s.id
     AND GREATEST(abs(w.pos_x - s.pos_x), abs(w.pos_y - s.pos_y)) <= 300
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

-- ===== 96d: more spawns for the bigger realm =====

-- cf_spawn_tick (from 57_monsters_bosses_tiles.sql)
CREATE OR REPLACE FUNCTION cf_spawn_tick(p_force boolean DEFAULT false) RETURNS int
LANGUAGE plpgsql VOLATILE SECURITY DEFINER SET search_path = public AS $$
DECLARE rl record; z int; n int; made int := 0; want int; lvl int; t int; tiers int[];
BEGIN
  FOR rl IN SELECT id FROM realms LOOP
    IF NOT p_force AND EXISTS (SELECT 1 FROM spawn_ticks WHERE realm_id = rl.id AND ticked_at > now() - interval '60 seconds') THEN CONTINUE; END IF;
    INSERT INTO spawn_ticks (realm_id, ticked_at) VALUES (rl.id, now())
      ON CONFLICT (realm_id) DO UPDATE SET ticked_at = now();
    -- gatherers that left (recalled, finished): the tile goes idle
    UPDATE world_spawns s SET gatherer = NULL, gather_amount = 0, idle_since = now()
     WHERE s.realm_id = rl.id AND s.gatherer IS NOT NULL
       AND NOT EXISTS (SELECT 1 FROM marches m WHERE m.id = s.gatherer AND m.status = 'MARCHING');
    DELETE FROM world_spawns WHERE realm_id = rl.id AND kind = 'TILE' AND gatherer IS NULL
       AND remaining < reserve AND idle_since < now() - interval '30 minutes';
    FOR z IN 1..4 LOOP
      want := (ARRAY[210, 150, 90, 36])[z];
      SELECT count(*) INTO n FROM world_spawns WHERE realm_id = rl.id AND kind = 'MONSTER' AND zone = z;
      FOR t IN 1..LEAST(GREATEST(want - n, 0), 120) LOOP
        lvl := (ARRAY[1, 8, 15, 20])[z] + floor(random() * ((ARRAY[9, 16, 22, 25])[z] - (ARRAY[1, 8, 15, 20])[z] + 1))::int;
        PERFORM cf_spawn_one(rl.id, 'MONSTER', z, lvl); made := made + 1;
      END LOOP;
      want := (ARRAY[180, 135, 75, 30])[z];
      SELECT count(*) INTO n FROM world_spawns WHERE realm_id = rl.id AND kind = 'TILE' AND zone = z;
      FOR t IN 1..LEAST(GREATEST(want - n, 0), 120) LOOP
        lvl := (ARRAY[1, 2, 4, 5])[z] + floor(random() * ((ARRAY[3, 5, 6, 7])[z] - (ARRAY[1, 2, 4, 5])[z] + 1))::int;
        PERFORM cf_spawn_one(rl.id, 'TILE', z, lvl); made := made + 1;
      END LOOP;
      tiers := CASE z WHEN 1 THEN ARRAY[1, 1, 1, 1] WHEN 2 THEN ARRAY[1, 1, 2, 2, 2, 2] WHEN 3 THEN ARRAY[3, 3, 3, 3, 4, 4] ELSE ARRAY[4, 4, 5, 5] END;
      FOR t IN 1..array_length(tiers, 1) LOOP
        SELECT count(*) INTO n FROM world_spawns WHERE realm_id = rl.id AND kind = 'BOSS' AND zone = z AND level = tiers[t];
        IF n < (SELECT count(*) FROM unnest(tiers) u WHERE u = tiers[t]) THEN
          PERFORM cf_spawn_one(rl.id, 'BOSS', z, tiers[t]); made := made + 1;
        END IF;
      END LOOP;
    END LOOP;
  END LOOP;
  RETURN made;
END $$;

-- spread the existing realm out now rather than waiting for the next tick
SELECT cf_spawn_tick(true);
