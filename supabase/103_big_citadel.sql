-- ===== 103: the Sovereign Citadel is the realm's centrepiece =====
-- Like the throne in other 4X games, the Citadel at the realm's heart is now the biggest thing on the map:
-- 9 x 9 squares centred on its square (it was 3 x 3). Other landmarks stay 3 x 3.
-- Round it lies the Black Soil, a no-man's-land marsh that now covers squares 137-165 (29 x 29, it was 9 x 9) with the
-- four turrets inside it. Its rules are unchanged (no castles, no shields, no banners); now also no monsters or
-- resource tiles spawn on it. Castles and strongholds on the Black Soil, and camps on the Citadel, move to the nearest
-- open spot; idle monsters and tiles on it are cleared.

-- The Black Soil (map units; squares 137-165).
CREATE OR REPLACE FUNCTION cf_in_black_soil(x numeric, y numeric) RETURNS boolean
LANGUAGE sql IMMUTABLE AS $$ SELECT x BETWEEN 1918 AND 2323 AND y BETWEEN 1918 AND 2323 $$;

-- cf_spawn_spot (from 100_iso_footprints.sql): never on the Black Soil.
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
    CONTINUE WHEN cf_in_black_soil(cf_units_of(x), cf_units_of(y));   -- part 103: nothing grows on the Black Soil
    CONTINUE WHEN NOT cf_foot_land(p_realm, sx - h, sy - h, p_size);
    CONTINUE WHEN NOT cf_foot_clear(p_realm, sx - h, sy - h, p_size);
    gx := x; gy := y; RETURN;
  END LOOP;
END $$;
REVOKE ALL ON FUNCTION cf_spawn_spot(text, int, int) FROM PUBLIC, anon, authenticated;

-- Footprint size of a landmark.
CREATE OR REPLACE FUNCTION cf_landmark_size(p_kind text) RETURNS int
LANGUAGE sql IMMUTABLE AS $$ SELECT CASE WHEN p_kind = 'CITADEL' THEN 9 ELSE 3 END $$;

-- cf_foot_clear (from 100_iso_footprints.sql): landmarks by their own size.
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
                       AND cf_rect_hit(p_x, p_y, p_n, map_x - cf_landmark_size(kind) / 2, map_y - cf_landmark_size(kind) / 2,
                                       cf_landmark_size(kind), p_ring))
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

-- ---- one-off: make room around each Citadel
DO $$
DECLARE c record; p record; s record; cleared int := 0; moved int := 0; r int; dx int; dy int; bx int; by_ int; best int; d int;
BEGIN
  FOR c IN SELECT realm_id, map_x - 4 AS x, map_y - 4 AS y FROM landmarks WHERE kind = 'CITADEL' LOOP
    cleared := cleared + cf_clear_idle_spawns(c.realm_id, c.x, c.y, 9, 0);
    cleared := cleared + cf_clear_idle_spawns(c.realm_id, 137, 137, 29, 0);     -- the whole Black Soil

    -- castles on or flush against it: the nearest spot where a castle may stand
    FOR p IN SELECT id, pos_x / 14 AS x, pos_y / 14 AS y FROM players
              WHERE home_realm_id = c.realm_id
                AND (cf_in_black_soil(pos_x, pos_y) OR cf_rect_hit(pos_x / 14, pos_y / 14, 2, c.x, c.y, 9, 1)) LOOP
      best := NULL;
      FOR r IN 1..30 LOOP
        FOR dx IN -r..r LOOP FOR dy IN -r..r LOOP
          CONTINUE WHEN greatest(abs(dx), abs(dy)) <> r;
          d := dx * dx + dy * dy;
          CONTINUE WHEN best IS NOT NULL AND d >= best;
          IF cf_castle_spot_ok(c.realm_id, p.id, (p.x + dx) * 14 + 7, (p.y + dy) * 14 + 7) THEN best := d; bx := p.x + dx; by_ := p.y + dy; END IF;
        END LOOP; END LOOP;
        EXIT WHEN best IS NOT NULL;
      END LOOP;
      IF best IS NOT NULL THEN
        UPDATE players SET pos_x = bx * 14 + 7, pos_y = by_ * 14 + 7 WHERE id = p.id;
        moved := moved + 1;
      END IF;
    END LOOP;

    -- strongholds likewise (2x2 + ring, open land)
    FOR s IN SELECT id, pos_x / 14 AS x, pos_y / 14 AS y FROM strongholds
              WHERE home_realm_id = c.realm_id
                AND (cf_in_black_soil(pos_x, pos_y) OR cf_rect_hit(pos_x / 14, pos_y / 14, 2, c.x, c.y, 9, 1)) LOOP
      best := NULL;
      FOR r IN 1..30 LOOP
        FOR dx IN -r..r LOOP FOR dy IN -r..r LOOP
          CONTINUE WHEN greatest(abs(dx), abs(dy)) <> r;
          d := dx * dx + dy * dy;
          CONTINUE WHEN best IS NOT NULL AND d >= best;
          IF NOT cf_in_black_soil((s.x + dx) * 14 + 7, (s.y + dy) * 14 + 7)
             AND cf_foot_land(c.realm_id, s.x + dx, s.y + dy, 2) AND cf_foot_clear(c.realm_id, s.x + dx, s.y + dy, 2, 1, s.id::text, true) THEN
            best := d; bx := s.x + dx; by_ := s.y + dy;
          END IF;
        END LOOP; END LOOP;
        EXIT WHEN best IS NOT NULL;
      END LOOP;
      IF best IS NOT NULL THEN
        UPDATE strongholds SET pos_x = bx * 14 + 7, pos_y = by_ * 14 + 7 WHERE id = s.id;
        moved := moved + 1;
      END IF;
    END LOOP;

    -- visitor camps likewise (2x2)
    FOR s IN SELECT id, pos_x / 14 AS x, pos_y / 14 AS y FROM camps
              WHERE realm_id = c.realm_id AND status IN ('TRAVELING', 'CAMPED') AND cf_rect_hit(pos_x / 14, pos_y / 14, 2, c.x, c.y, 9, 0) LOOP
      best := NULL;
      FOR r IN 1..25 LOOP
        FOR dx IN -r..r LOOP FOR dy IN -r..r LOOP
          CONTINUE WHEN greatest(abs(dx), abs(dy)) <> r;
          d := dx * dx + dy * dy;
          CONTINUE WHEN best IS NOT NULL AND d >= best;
          IF cf_foot_land(c.realm_id, s.x + dx, s.y + dy, 2) AND cf_foot_clear(c.realm_id, s.x + dx, s.y + dy, 2, 0, s.id::text, true) THEN
            best := d; bx := s.x + dx; by_ := s.y + dy;
          END IF;
        END LOOP; END LOOP;
        EXIT WHEN best IS NOT NULL;
      END LOOP;
      IF best IS NOT NULL THEN
        UPDATE camps SET pos_x = bx * 14 + 7, pos_y = by_ * 14 + 7 WHERE id = s.id;
        moved := moved + 1;
      END IF;
    END LOOP;
  END LOOP;
  RAISE NOTICE 'part 103: % castles / strongholds / camps moved off the Citadels and the Black Soil, % idle monsters and tiles cleared', moved, cleared;
END $$;
