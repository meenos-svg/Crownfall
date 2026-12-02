-- ===== 100: isometric map footprints =====
-- The realm map is now a 2:1 isometric 4X map where everything covers whole squares, so the server places things
-- by the same footprints the map draws (map squares; a square is pos / 14, or grid / 6 for spawns):
--   castles 2x2 from their square + a 1-square clearance ring; alliance strongholds 2x2 + ring; camps 2x2;
--   landmarks, Shadow Bastions, the dragon and rally bosses 3x3 centred on their square;
--   monsters, resource tiles and resource nodes 1x1.
-- Footprints never overlap, and nothing stands on water, lava or mountains. Spawns snap to the middle of their
-- square. Idle monsters and tiles make way: a castle, stronghold, camp or dragon that lands on one clears it
-- (one being gathered, marched on or rallied against blocks the spot instead). Existing overlaps are cleared once.

-- Do two footprints overlap? (x, y) anchors are each footprint's top (north) square; e = clearance between them.
CREATE OR REPLACE FUNCTION cf_rect_hit(p_ax int, p_ay int, p_an int, p_bx int, p_by int, p_bn int, p_e int) RETURNS boolean
LANGUAGE sql IMMUTABLE AS $$
  SELECT p_ax <= p_bx + p_bn - 1 + p_e AND p_bx <= p_ax + p_an - 1 + p_e
     AND p_ay <= p_by + p_bn - 1 + p_e AND p_by <= p_ay + p_an - 1 + p_e
$$;

-- Every square of an N x N footprint is open land.
CREATE OR REPLACE FUNCTION cf_foot_land(p_realm text, p_x int, p_y int, p_n int) RETURNS boolean
LANGUAGE sql STABLE AS $$
  SELECT bool_and(cf_is_land(p_realm, p_x + dx, p_y + dy))
    FROM generate_series(0, p_n - 1) dx, generate_series(0, p_n - 1) dy
$$;

-- Is a monster or tile tied up: being gathered, marched on, or the target of a rally?
CREATE OR REPLACE FUNCTION cf_spawn_busy(p_id uuid) RETURNS boolean
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT EXISTS (SELECT 1 FROM world_spawns WHERE id = p_id AND gatherer IS NOT NULL)
      OR EXISTS (SELECT 1 FROM marches WHERE target_id = p_id::text AND status IN ('MARCHING', 'ARRIVED'))
      OR EXISTS (SELECT 1 FROM rallies WHERE target_id::text = p_id::text AND status IN ('GATHERING', 'MARCHING'))
$$;
REVOKE ALL ON FUNCTION cf_spawn_busy(uuid) FROM PUBLIC, anon, authenticated;

-- Spawn footprint: bosses 3x3 centred on their square, everything else 1x1.
CREATE OR REPLACE FUNCTION cf_spawn_anchor(p_kind text, p_pos int) RETURNS int
LANGUAGE sql IMMUTABLE AS $$ SELECT p_pos / 14 - CASE WHEN p_kind = 'BOSS' THEN 1 ELSE 0 END $$;
CREATE OR REPLACE FUNCTION cf_spawn_size(p_kind text) RETURNS int
LANGUAGE sql IMMUTABLE AS $$ SELECT CASE WHEN p_kind = 'BOSS' THEN 3 ELSE 1 END $$;

-- Is the N x N footprint at (x, y) (plus its own clearance [p_ring]) clear of every other footprint?
-- Castles and strongholds always keep their 1-square ring. [p_skip] is the id of the thing being placed (a player
-- moving their castle). With p_idle_spawns_ok, monsters and tiles that aren't busy don't count (they make way).
CREATE OR REPLACE FUNCTION cf_foot_clear(p_realm text, p_x int, p_y int, p_n int, p_ring int DEFAULT 0,
                                         p_skip text DEFAULT NULL, p_idle_spawns_ok boolean DEFAULT false)
RETURNS boolean
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT NOT EXISTS (SELECT 1 FROM players WHERE home_realm_id = p_realm AND id::text IS DISTINCT FROM p_skip
                       AND cf_rect_hit(p_x, p_y, p_n, pos_x / 14, pos_y / 14, 2, greatest(p_ring, 1)))
     AND NOT EXISTS (SELECT 1 FROM strongholds WHERE home_realm_id = p_realm AND id::text IS DISTINCT FROM p_skip
                       AND cf_rect_hit(p_x, p_y, p_n, pos_x / 14, pos_y / 14, 2, greatest(p_ring, 1)))
     AND NOT EXISTS (SELECT 1 FROM camps WHERE realm_id = p_realm AND id::text IS DISTINCT FROM p_skip
                       AND status IN ('TRAVELING', 'CAMPED')
                       AND cf_rect_hit(p_x, p_y, p_n, pos_x / 14, pos_y / 14, 2, p_ring))
     AND NOT EXISTS (SELECT 1 FROM landmarks WHERE realm_id = p_realm
                       AND cf_rect_hit(p_x, p_y, p_n, map_x - 1, map_y - 1, 3, p_ring))
     AND NOT EXISTS (SELECT 1 FROM dragons WHERE realm_id = p_realm AND status = 'ALIVE' AND id::text IS DISTINCT FROM p_skip
                       AND cf_rect_hit(p_x, p_y, p_n, map_x - 1, map_y - 1, 3, p_ring))
     AND NOT EXISTS (SELECT 1 FROM world_nodes WHERE
                       CASE WHEN node_type = 'BASTION' THEN cf_rect_hit(p_x, p_y, p_n, map_x - 1, map_y - 1, 3, p_ring)
                            ELSE cf_rect_hit(p_x, p_y, p_n, map_x, map_y, 1, p_ring) END)
     AND NOT EXISTS (SELECT 1 FROM world_spawns s WHERE s.realm_id = p_realm AND s.id::text IS DISTINCT FROM p_skip
                       AND cf_rect_hit(p_x, p_y, p_n, cf_spawn_anchor(s.kind, s.pos_x), cf_spawn_anchor(s.kind, s.pos_y),
                                       cf_spawn_size(s.kind), p_ring)
                       AND (NOT p_idle_spawns_ok OR cf_spawn_busy(s.id)))
$$;
REVOKE ALL ON FUNCTION cf_foot_clear(text, int, int, int, int, text, boolean) FROM PUBLIC, anon, authenticated;

-- A spawn spot for an N x N monster / tile / boss: open land, its footprint clear, returned as the grid point
-- (6 per square) in the middle of its centre square.
CREATE OR REPLACE FUNCTION cf_spawn_spot(p_realm text, p_zone int, p_size int, OUT gx int, OUT gy int)
LANGUAGE plpgsql VOLATILE SECURITY DEFINER SET search_path = public AS $$
DECLARE rmin numeric; rmax numeric; a numeric; r numeric; x int; y int; i int; sx int; sy int; h int := p_size / 2;
BEGIN
  rmin := CASE p_zone WHEN 4 THEN 0 WHEN 3 THEN 120 WHEN 2 THEN 330 ELSE 601 END;
  rmax := CASE p_zone WHEN 4 THEN 119.5 WHEN 3 THEN 329.5 WHEN 2 THEN 600 ELSE 1260 END;
  FOR i IN 1..40 LOOP
    a := random() * 2 * pi(); r := sqrt(rmin * rmin + random() * (rmax * rmax - rmin * rmin));
    x := round(900 + r * cos(a)); y := round(900 + r * sin(a));
    sx := x / 6; sy := y / 6; x := sx * 6 + 3; y := sy * 6 + 3;      -- the middle of its square
    CONTINUE WHEN x < 18 OR y < 18 OR x > 1781 OR y > 1781 OR cf_zone(x, y) <> p_zone;
    CONTINUE WHEN NOT cf_foot_land(p_realm, sx - h, sy - h, p_size);
    CONTINUE WHEN NOT cf_foot_clear(p_realm, sx - h, sy - h, p_size);
    gx := x; gy := y; RETURN;
  END LOOP;
END $$;
REVOKE ALL ON FUNCTION cf_spawn_spot(text, int, int) FROM PUBLIC, anon, authenticated;

-- The old two-argument form (scouting targets, summoned monsters): a 1x1 spot.
CREATE OR REPLACE FUNCTION cf_spawn_spot(p_realm text, p_zone int, OUT gx int, OUT gy int)
LANGUAGE sql VOLATILE SECURITY DEFINER SET search_path = public AS $$
  SELECT s.gx, s.gy FROM cf_spawn_spot(p_realm, p_zone, 1) s
$$;
REVOKE ALL ON FUNCTION cf_spawn_spot(text, int) FROM PUBLIC, anon, authenticated;

-- cf_spawn_one (from 57_monsters_bosses_tiles.sql): rally bosses take a 3x3 spot.
CREATE OR REPLACE FUNCTION cf_spawn_one(p_realm text, p_kind text, p_zone int, p_level int) RETURNS void
LANGUAGE plpgsql VOLATILE SECURITY DEFINER SET search_path = public AS $$
DECLARE s record; res text; r numeric := random(); pw bigint := 0; amt bigint := 0;
BEGIN
  s := cf_spawn_spot(p_realm, p_zone, cf_spawn_size(p_kind));
  IF s.gx IS NULL THEN RETURN; END IF;
  IF p_kind = 'TILE' THEN
    res := CASE WHEN r < 0.35 THEN 'FOOD' WHEN r < 0.70 THEN 'TIMBER' WHEN r < 0.90 OR p_level < 2 THEN 'STONE' ELSE 'GOLD' END;
    amt := cf_tile_reserve(res, p_level);
  ELSIF p_kind = 'MONSTER' THEN pw := (cf_monster_row(p_level)).power;
  ELSE pw := (cf_boss_row(p_level)).power; END IF;
  INSERT INTO world_spawns (realm_id, kind, level, zone, grid_x, grid_y, pos_x, pos_y, resource, reserve, remaining, power)
  VALUES (p_realm, p_kind, p_level, p_zone, s.gx, s.gy, cf_units_of(s.gx), cf_units_of(s.gy), res, amt, amt, pw);
END $$;

-- cf_castle_spot_ok (from 61_gems_vip.sql): the 2x2 castle on open land, its ring clear of other castles and
-- strongholds (3 squares apart, as before), and clear of landmarks, bastions, camps and busy monsters.
CREATE OR REPLACE FUNCTION cf_castle_spot_ok(p_realm text, p_me uuid, p_x int, p_y int) RETURNS boolean
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT p_x BETWEEN 0 AND r.map_width - 1 AND p_y BETWEEN 0 AND r.map_height - 1
     AND cf_foot_land(r.id, p_x / 14, p_y / 14, 2) AND NOT cf_in_black_soil(p_x, p_y)
     AND cf_foot_clear(r.id, p_x / 14, p_y / 14, 2, 1, p_me::text, true)
    FROM realms r WHERE r.id = p_realm
$$;

-- cf_random_castle_spot (from 96_bigger_realm.sql): new castles follow the footprint rules too.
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
    CONTINUE WHEN NOT cf_foot_land(p_realm, x, y, 2);                                  -- part 100
    CONTINUE WHEN NOT cf_foot_clear(p_realm, x, y, 2, 1, NULL, true);
    px := x * 14 + 7; py := y * 14 + 7;
    RETURN;
  END LOOP;
  -- crowded realm: settle for any land spot
  FOR i IN 1..400 LOOP
    x := 12 + floor(random() * 276)::int;
    y := 12 + floor(random() * 276)::int;
    IF cf_foot_land(p_realm, x, y, 2) THEN px := x * 14 + 7; py := y * 14 + 7; RETURN; END IF;
  END LOOP;
  px := 2100; py := 2100;
END $$;

-- Idle monsters and tiles under a footprint (plus ring) make way for what just landed there.
CREATE OR REPLACE FUNCTION cf_clear_idle_spawns(p_realm text, p_x int, p_y int, p_n int, p_ring int) RETURNS int
LANGUAGE plpgsql VOLATILE SECURITY DEFINER SET search_path = public AS $$
DECLARE n int;
BEGIN
  DELETE FROM world_spawns s WHERE s.realm_id = p_realm
    AND cf_rect_hit(p_x, p_y, p_n, cf_spawn_anchor(s.kind, s.pos_x), cf_spawn_anchor(s.kind, s.pos_y), cf_spawn_size(s.kind), p_ring)
    AND NOT cf_spawn_busy(s.id);
  GET DIAGNOSTICS n = ROW_COUNT;
  RETURN n;
END $$;
REVOKE ALL ON FUNCTION cf_clear_idle_spawns(text, int, int, int, int) FROM PUBLIC, anon, authenticated;

CREATE OR REPLACE FUNCTION cf_tg_clear_under_castle() RETURNS trigger
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
BEGIN
  IF NEW.home_realm_id IS NOT NULL AND NEW.pos_x IS NOT NULL THEN
    PERFORM cf_clear_idle_spawns(NEW.home_realm_id, NEW.pos_x / 14, NEW.pos_y / 14, 2, 1);
  END IF;
  RETURN NULL;
END $$;
DROP TRIGGER IF EXISTS tg_clear_under_castle ON players;
CREATE TRIGGER tg_clear_under_castle AFTER INSERT OR UPDATE OF pos_x, pos_y, home_realm_id ON players
  FOR EACH ROW EXECUTE FUNCTION cf_tg_clear_under_castle();

CREATE OR REPLACE FUNCTION cf_tg_clear_under_stronghold() RETURNS trigger
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
BEGIN
  PERFORM cf_clear_idle_spawns(NEW.home_realm_id, NEW.pos_x / 14, NEW.pos_y / 14, 2, 1);
  RETURN NULL;
END $$;
DROP TRIGGER IF EXISTS tg_clear_under_stronghold ON strongholds;
CREATE TRIGGER tg_clear_under_stronghold AFTER INSERT OR UPDATE OF pos_x, pos_y ON strongholds
  FOR EACH ROW EXECUTE FUNCTION cf_tg_clear_under_stronghold();

CREATE OR REPLACE FUNCTION cf_tg_clear_under_camp() RETURNS trigger
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
BEGIN
  IF NEW.status IN ('TRAVELING', 'CAMPED') THEN PERFORM cf_clear_idle_spawns(NEW.realm_id, NEW.pos_x / 14, NEW.pos_y / 14, 2, 0); END IF;
  RETURN NULL;
END $$;
DROP TRIGGER IF EXISTS tg_clear_under_camp ON camps;
CREATE TRIGGER tg_clear_under_camp AFTER INSERT OR UPDATE OF pos_x, pos_y, status ON camps
  FOR EACH ROW EXECUTE FUNCTION cf_tg_clear_under_camp();

CREATE OR REPLACE FUNCTION cf_tg_clear_under_dragon() RETURNS trigger
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
BEGIN
  IF NEW.status = 'ALIVE' THEN PERFORM cf_clear_idle_spawns(NEW.realm_id, NEW.map_x - 1, NEW.map_y - 1, 3, 0); END IF;
  RETURN NULL;
END $$;
DROP TRIGGER IF EXISTS tg_clear_under_dragon ON dragons;
CREATE TRIGGER tg_clear_under_dragon AFTER INSERT OR UPDATE OF map_x, map_y, status ON dragons
  FOR EACH ROW EXECUTE FUNCTION cf_tg_clear_under_dragon();

-- ---- one-off tidy-up of what's already on the map
DO $$
DECLARE moved int; cleared int := 0; dup int; n int; r record;
BEGIN
  -- 1. every monster / tile / boss stands in the middle of its square (pos / 14 doesn't change)
  UPDATE world_spawns
     SET grid_x = (pos_x / 14) * 6 + 3, grid_y = (pos_y / 14) * 6 + 3,
         pos_x = cf_units_of((pos_x / 14) * 6 + 3), pos_y = cf_units_of((pos_y / 14) * 6 + 3)
   WHERE grid_x <> (pos_x / 14) * 6 + 3 OR grid_y <> (pos_y / 14) * 6 + 3;
  GET DIAGNOSTICS moved = ROW_COUNT;

  -- 2. idle spawns under castles, strongholds, camps, landmarks, bastions, nodes and the dragon, or on blocked land
  FOR r IN SELECT home_realm_id AS realm, pos_x / 14 AS x, pos_y / 14 AS y FROM players WHERE home_realm_id IS NOT NULL LOOP
    cleared := cleared + cf_clear_idle_spawns(r.realm, r.x, r.y, 2, 1);
  END LOOP;
  FOR r IN SELECT home_realm_id AS realm, pos_x / 14 AS x, pos_y / 14 AS y FROM strongholds LOOP
    cleared := cleared + cf_clear_idle_spawns(r.realm, r.x, r.y, 2, 1);
  END LOOP;
  FOR r IN SELECT realm_id AS realm, pos_x / 14 AS x, pos_y / 14 AS y FROM camps WHERE status IN ('TRAVELING', 'CAMPED') LOOP
    cleared := cleared + cf_clear_idle_spawns(r.realm, r.x, r.y, 2, 0);
  END LOOP;
  FOR r IN SELECT realm_id AS realm, map_x - 1 AS x, map_y - 1 AS y FROM landmarks
           UNION ALL SELECT realm_id, map_x - 1, map_y - 1 FROM dragons WHERE status = 'ALIVE' LOOP
    cleared := cleared + cf_clear_idle_spawns(r.realm, r.x, r.y, 3, 0);
  END LOOP;
  FOR r IN SELECT re.id AS realm, CASE WHEN w.node_type = 'BASTION' THEN w.map_x - 1 ELSE w.map_x END AS x,
                  CASE WHEN w.node_type = 'BASTION' THEN w.map_y - 1 ELSE w.map_y END AS y,
                  CASE WHEN w.node_type = 'BASTION' THEN 3 ELSE 1 END AS n
             FROM world_nodes w CROSS JOIN realms re LOOP
    cleared := cleared + cf_clear_idle_spawns(r.realm, r.x, r.y, r.n, 0);
  END LOOP;
  DELETE FROM world_spawns s
   WHERE NOT cf_foot_land(s.realm_id, cf_spawn_anchor(s.kind, s.pos_x), cf_spawn_anchor(s.kind, s.pos_y), cf_spawn_size(s.kind))
     AND NOT cf_spawn_busy(s.id);
  GET DIAGNOSTICS n = ROW_COUNT; cleared := cleared + n;

  -- 3. overlapping spawns: the older one stays (bosses first), the idle newcomer goes
  DELETE FROM world_spawns s
   WHERE NOT cf_spawn_busy(s.id)
     AND EXISTS (SELECT 1 FROM world_spawns o
                  WHERE o.realm_id = s.realm_id AND o.id <> s.id
                    AND (cf_spawn_size(o.kind) > cf_spawn_size(s.kind)
                         OR (cf_spawn_size(o.kind) = cf_spawn_size(s.kind) AND (o.created_at, o.id) < (s.created_at, s.id)))
                    AND cf_rect_hit(cf_spawn_anchor(s.kind, s.pos_x), cf_spawn_anchor(s.kind, s.pos_y), cf_spawn_size(s.kind),
                                    cf_spawn_anchor(o.kind, o.pos_x), cf_spawn_anchor(o.kind, o.pos_y), cf_spawn_size(o.kind), 0));
  GET DIAGNOSTICS dup = ROW_COUNT;
  RAISE NOTICE 'part 100: % spawns centred, % cleared from under other things, % overlapping removed (they respawn elsewhere)',
    moved, cleared, dup;
END $$;
