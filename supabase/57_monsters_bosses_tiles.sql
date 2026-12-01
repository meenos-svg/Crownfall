-- ===== 57: the realm map spawner, solo monsters, rally bosses, resource tiles, stamina and timed speed-ups =====
-- The realm map (1400 x 1400 units) is read as a 600 x 600 grid: 1 tile = 7/3 units, the Center Citadel at
-- tile (300, 300). Distances are counted in tiles, so marches take about 6x longer than before.
-- Zones by distance from the center:  Zone 4 Sovereign Center 0-40, Zone 3 Royal Inner Ring 40-110,
-- Zone 2 Heartland Plains 110-200, Zone 1 Outer Borderlands beyond 200.
--   Monsters  Z1 Lv 1-9, Z2 Lv 8-16, Z3 Lv 15-22, Z4 Lv 20-25      Tiles  Z1 Lv 1-3, Z2 2-5, Z3 4-6, Z4 5-7
--   Rally bosses: Z1 tier 1, Z2 tiers 1-2, Z3 tiers 3-4, Z4 tiers 4-5
-- Stamina: 100 max, +1 every 5 minutes. A solo hunt costs 10 (8 with Monster Tracking 5); a boss rally 20 for
-- the leader and 10 per joiner (refunded if the rally is called off or misses).
-- Speed-ups: hourglasses become 60-minute speed-ups; monsters and bosses also drop 5- and 15-minute ones.
-- "Speed Up" now spends them to cut the timer (largest first) instead of finishing it at once.
-- The old 8 bastions and 12 resource sites stay as they are.

-- ===== 57a: grid, zones, stamina, speed-up items =====
CREATE OR REPLACE FUNCTION cf_tile_of(p_units numeric) RETURNS int
LANGUAGE sql IMMUTABLE AS $$ SELECT round(p_units * 3 / 7.0)::int $$;
CREATE OR REPLACE FUNCTION cf_units_of(p_tile numeric) RETURNS int
LANGUAGE sql IMMUTABLE AS $$ SELECT round(p_tile * 7 / 3.0)::int $$;

-- Zone 1..4 of a grid tile.
CREATE OR REPLACE FUNCTION cf_zone(gx numeric, gy numeric) RETURNS int
LANGUAGE sql IMMUTABLE AS $$
  SELECT CASE WHEN d < 40 THEN 4 WHEN d < 110 THEN 3 WHEN d <= 200 THEN 2 ELSE 1 END
    FROM (SELECT sqrt(power(gx - 300, 2) + power(gy - 300, 2)) AS d) x
$$;

-- Travel: distance in tiles / (120 x (1 + march speed) x 0.01).
CREATE OR REPLACE FUNCTION cf_travel_seconds(x1 int, y1 int, x2 int, y2 int, p_alliance uuid) RETURNS int
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT GREATEST(ceil(sqrt(power(x2 - x1, 2) + power(y2 - y1, 2)) * 3 / 7.0
    / (120 * (1 + (cf_tech_level(p_alliance, 'MARCH') * 5
                   + coalesce((SELECT (cf_stat_snapshot(pl)->>'march_speed')::numeric FROM players pl WHERE pl.id = auth.uid()), 0)) / 100) * 0.01))::int, 3)
$$;

ALTER TABLE players ADD COLUMN IF NOT EXISTS stamina int NOT NULL DEFAULT 100;
ALTER TABLE players ADD COLUMN IF NOT EXISTS stamina_at timestamptz NOT NULL DEFAULT now();
ALTER TABLE players ADD COLUMN IF NOT EXISTS monster_level int NOT NULL DEFAULT 0;   -- highest monster level beaten
ALTER TABLE players ADD COLUMN IF NOT EXISTS speedup_5 int NOT NULL DEFAULT 0;
ALTER TABLE players ADD COLUMN IF NOT EXISTS speedup_15 int NOT NULL DEFAULT 0;
-- speedups (the old hourglasses) now count 60-minute speed-ups.

CREATE OR REPLACE FUNCTION cf_stamina_max(p players) RETURNS int LANGUAGE sql STABLE AS $$ SELECT 100 $$;
-- Seconds per stamina point.
CREATE OR REPLACE FUNCTION cf_stamina_secs(p players) RETURNS numeric LANGUAGE sql STABLE AS $$ SELECT 300::numeric $$;

CREATE OR REPLACE FUNCTION cf_stamina_now(p players) RETURNS int
LANGUAGE sql STABLE AS $$
  SELECT CASE WHEN p.stamina >= cf_stamina_max(p) THEN p.stamina
              ELSE LEAST(cf_stamina_max(p), p.stamina + floor(GREATEST(extract(epoch FROM now() - p.stamina_at), 0) / cf_stamina_secs(p))::int) END
$$;

-- Spend stamina (raises if short). Keeps the part-filled point.
CREATE OR REPLACE FUNCTION cf_spend_stamina(p_id uuid, p_n int) RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE p players; cur int; gained int;
BEGIN
  SELECT * INTO p FROM players WHERE id = p_id FOR UPDATE;
  cur := cf_stamina_now(p);
  IF cur < p_n THEN
    RAISE EXCEPTION 'Not enough stamina (% of %). It refills 1 every 5 minutes.', cur, p_n;
  END IF;
  IF p.stamina >= cf_stamina_max(p) OR cur >= cf_stamina_max(p) THEN
    UPDATE players SET stamina = cur - p_n, stamina_at = now() WHERE id = p_id;
  ELSE
    gained := cur - p.stamina;
    UPDATE players SET stamina = cur - p_n, stamina_at = stamina_at + make_interval(secs => gained * cf_stamina_secs(p)) WHERE id = p_id;
  END IF;
END $$;

CREATE OR REPLACE FUNCTION cf_refund_stamina(p_id uuid, p_n int) RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE p players; cur int;
BEGIN
  IF coalesce(p_n, 0) <= 0 THEN RETURN; END IF;
  SELECT * INTO p FROM players WHERE id = p_id FOR UPDATE;
  IF NOT FOUND THEN RETURN; END IF;
  cur := cf_stamina_now(p);
  UPDATE players SET stamina = LEAST(cur + p_n, cf_stamina_max(p)),
         stamina_at = CASE WHEN cur + p_n >= cf_stamina_max(p) THEN now() ELSE stamina_at + make_interval(secs => (cur - p.stamina) * cf_stamina_secs(p)) END
   WHERE id = p_id;
END $$;

-- Solo hunt cost: 10, minus 1 per 2.5 Monster Tracking levels (8 at level 5).
CREATE OR REPLACE FUNCTION cf_hunt_stamina(p players) RETURNS int
LANGUAGE sql STABLE AS $$ SELECT 10 - floor(coalesce((p.research->>'MONSTER_TRACKING')::int, 0) * 2 / 5.0)::int $$;

-- Give speed-ups: {"5": n, "15": n, "60": n}.
CREATE OR REPLACE FUNCTION cf_give_speedups(p_id uuid, p_items jsonb) RETURNS void
LANGUAGE sql SECURITY DEFINER SET search_path = public AS $$
  UPDATE players SET speedup_5 = speedup_5 + coalesce((p_items->>'5')::int, 0),
                     speedup_15 = speedup_15 + coalesce((p_items->>'15')::int, 0),
                     speedups = speedups + coalesce((p_items->>'60')::int, 0)
   WHERE id = p_id
$$;

-- Spend speed-ups on a timer with p_left seconds to go: 60-minute ones while an hour or more is left,
-- then 15s while 15 minutes are left, then 5s (then anything left). Returns the seconds cut (0 = none left).
CREATE OR REPLACE FUNCTION cf_use_speedups(p_id uuid, p_left numeric) RETURNS int
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE p players; l numeric := GREATEST(p_left, 0); a int := 0; b int := 0; c int := 0; cut int := 0;
BEGIN
  SELECT * INTO p FROM players WHERE id = p_id FOR UPDATE;
  WHILE l > 0 LOOP
    IF l >= 3600 AND p.speedups - c > 0 THEN c := c + 1; l := l - 3600; cut := cut + 3600;
    ELSIF l >= 900 AND p.speedup_15 - b > 0 THEN b := b + 1; l := l - 900; cut := cut + 900;
    ELSIF p.speedup_5 - a > 0 THEN a := a + 1; l := l - 300; cut := cut + 300;
    ELSIF p.speedup_15 - b > 0 THEN b := b + 1; l := l - 900; cut := cut + 900;
    ELSIF p.speedups - c > 0 THEN c := c + 1; l := l - 3600; cut := cut + 3600;
    ELSE EXIT; END IF;
  END LOOP;
  UPDATE players SET speedup_5 = speedup_5 - a, speedup_15 = speedup_15 - b, speedups = speedups - c WHERE id = p_id;
  RETURN cut;
END $$;
REVOKE ALL ON FUNCTION cf_spend_stamina(uuid, int), cf_refund_stamina(uuid, int), cf_give_speedups(uuid, jsonb), cf_use_speedups(uuid, numeric)
  FROM PUBLIC, anon, authenticated;

-- ===== 57b: what lives on the map =====
CREATE TABLE IF NOT EXISTS world_spawns (
  id          uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  realm_id    text NOT NULL REFERENCES realms(id) ON DELETE CASCADE,
  kind        text NOT NULL CHECK (kind IN ('MONSTER', 'BOSS', 'TILE')),
  level       int  NOT NULL,
  zone        int  NOT NULL,
  grid_x      int  NOT NULL,
  grid_y      int  NOT NULL,
  pos_x       int  NOT NULL,       -- map units, like castles
  pos_y       int  NOT NULL,
  resource    text,                -- tiles: FOOD / TIMBER / STONE / GOLD
  reserve     bigint NOT NULL DEFAULT 0,
  remaining   bigint NOT NULL DEFAULT 0,
  gatherer    uuid,                -- the march gathering here
  gather_amount bigint NOT NULL DEFAULT 0,
  idle_since  timestamptz,
  power       bigint NOT NULL DEFAULT 0,
  created_at  timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS world_spawns_realm ON world_spawns (realm_id, kind);
ALTER TABLE world_spawns ENABLE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS "read spawns" ON world_spawns;
CREATE POLICY "read spawns" ON world_spawns FOR SELECT TO authenticated USING (true);
GRANT SELECT ON world_spawns TO authenticated;

CREATE TABLE IF NOT EXISTS spawn_ticks (realm_id text PRIMARY KEY, ticked_at timestamptz NOT NULL DEFAULT now());
ALTER TABLE spawn_ticks ENABLE ROW LEVEL SECURITY;

ALTER TABLE marches DROP CONSTRAINT IF EXISTS marches_target_type_check;
ALTER TABLE marches ADD CONSTRAINT marches_target_type_check
  CHECK (target_type IN ('KINGDOM','BASTION','RESOURCE','STRONGHOLD','TILE','CAMP','LANDMARK','DRAGON','MONSTER','BOSS','RTILE'));
ALTER TABLE rallies DROP CONSTRAINT IF EXISTS rallies_target_type_check;
ALTER TABLE rallies ADD CONSTRAINT rallies_target_type_check
  CHECK (target_type IN ('KINGDOM','BASTION','STRONGHOLD','DRAGON','BOSS'));
ALTER TABLE rally_participants ADD COLUMN IF NOT EXISTS stamina_paid int NOT NULL DEFAULT 0;

-- ===== 57c: monster, boss and tile numbers =====
-- Monsters Lv 1-25 (log-linear inside each bracket):
--   power 2,500 -> 6,500,000; Lord XP 350 -> 32,000; crate (half Food, half Wood) 8K -> 3.5M
--   speed-ups: Lv 1-5 1-3x 5m, 6-10 2-5x 5m, 11-15 1-3x 15m, 16-20 2-5x 15m, 21-25 1-3x 60m
--   materials: Lv 1-5 1-2 Common, 6-10 2-3 Common + 25% Rare, 11-15 1-2 Rare + 15% Epic,
--              16-20 2 Rare + 35% Epic, 21-25 1 Epic + 20% Legendary / 5% Sovereign
-- Families rotate every level (weak to one class, 1.25x damage taken from it):
--   1,6,11,16,21 Beast Pack (Infantry)  2,7,.. Bandit Raiders (Cavalry)  3,8,.. Harpy / Drake Brood (Ranged)
--   4,9,.. Iron Golem / Construct (Mages)  5,10,.. Fortified Outpost (Siege)
CREATE OR REPLACE FUNCTION cf_monster_row(p_level int,
  OUT power bigint, OUT xp bigint, OUT crate bigint, OUT sp_min int, OUT sp_count int)
LANGUAGE plpgsql IMMUTABLE AS $$
DECLARE i int := LEAST(GREATEST(coalesce(p_level, 1), 1), 25);
BEGIN
  power := (ARRAY[2500, 4100, 6710, 11000, 18000, 28000, 39400, 55500, 78100, 110000, 150000, 201000, 268000, 359000, 480000, 650000, 844000, 1100000, 1420000, 1850000, 2400000, 3080000, 3950000, 5070000, 6500000])[i]; xp := (ARRAY[350, 490, 700, 990, 1400, 1800, 2170, 2620, 3150, 3800, 4500, 5280, 6180, 7250, 8500, 10000, 11200, 12600, 14200, 16000, 19000, 21600, 24700, 28100, 32000])[i]; crate := (ARRAY[8000, 11600, 16700, 24200, 35000, 50000, 64700, 83700, 108000, 140000, 180000, 222000, 275000, 340000, 420000, 550000, 668000, 812000, 987000, 1200000, 1600000, 1950000, 2370000, 2880000, 3500000])[i];
  sp_min := (ARRAY[5, 5, 5, 5, 5, 5, 5, 5, 5, 5, 15, 15, 15, 15, 15, 15, 15, 15, 15, 15, 60, 60, 60, 60, 60])[i]; sp_count := (ARRAY[1, 2, 2, 3, 3, 2, 3, 4, 4, 5, 1, 2, 2, 3, 3, 2, 3, 4, 4, 5, 1, 2, 2, 3, 3])[i];
END $$;

CREATE OR REPLACE FUNCTION cf_monster_weak(p_level int) RETURNS text
LANGUAGE sql IMMUTABLE AS $$ SELECT (ARRAY['infantry', 'cavalry', 'archers', 'mages', 'siege'])[((GREATEST(p_level, 1) - 1) % 5) + 1] $$;

CREATE OR REPLACE FUNCTION cf_monster_family(p_level int) RETURNS text
LANGUAGE sql IMMUTABLE AS $$ SELECT (ARRAY['Beast Pack', 'Bandit Raiders', 'Harpy Brood', 'Iron Golem', 'Fortified Outpost'])[((GREATEST(p_level, 1) - 1) % 5) + 1] $$;

-- Rolled forge materials for a monster level: {"grade": count}.
CREATE OR REPLACE FUNCTION cf_monster_materials(p_level int) RETURNS jsonb
LANGUAGE plpgsql VOLATILE AS $$
DECLARE b int := (LEAST(GREATEST(p_level, 1), 25) - 1) / 5; t numeric := ((LEAST(GREATEST(p_level, 1), 25) - 1) % 5) / 4.0; r numeric := random();
BEGIN
  RETURN CASE b
    WHEN 0 THEN jsonb_build_object('1', 1 + round(t)::int)
    WHEN 1 THEN jsonb_build_object('1', 2 + round(t)::int) || CASE WHEN r < 0.25 THEN '{"2": 1}'::jsonb ELSE '{}' END
    WHEN 2 THEN jsonb_build_object('2', 1 + round(t)::int) || CASE WHEN r < 0.15 THEN '{"3": 1}'::jsonb ELSE '{}' END
    WHEN 3 THEN '{"2": 2}'::jsonb || CASE WHEN r < 0.35 THEN '{"3": 1}'::jsonb ELSE '{}' END
    ELSE '{"3": 1}'::jsonb || CASE WHEN r < 0.05 THEN '{"5": 1}'::jsonb WHEN r < 0.25 THEN '{"4": 1}'::jsonb ELSE '{}' END END;
END $$;

-- Add materials {"grade": n} to a lord.
CREATE OR REPLACE FUNCTION cf_give_materials(p_id uuid, p_mats jsonb) RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE k text; v text;
BEGIN
  FOR k, v IN SELECT * FROM jsonb_each_text(coalesce(p_mats, '{}'::jsonb)) LOOP
    UPDATE players SET materials = materials || jsonb_build_object(k, coalesce((materials->>k)::int, 0) + v::int) WHERE id = p_id;
  END LOOP;
END $$;
REVOKE ALL ON FUNCTION cf_give_materials(uuid, jsonb) FROM PUBLIC, anon, authenticated;

-- Rally bosses, tiers 1-5.
CREATE OR REPLACE FUNCTION cf_boss_row(p_tier int,
  OUT name text, OUT power bigint, OUT xp bigint, OUT res bigint, OUT sp_min int, OUT sp_count int, OUT mats jsonb,
  OUT chance_grade int, OUT chance numeric, OUT chest text)
LANGUAGE plpgsql IMMUTABLE AS $$
BEGIN
  CASE LEAST(GREATEST(coalesce(p_tier, 1), 1), 5)
    WHEN 1 THEN name := 'Dreadfang Alpha';    power := 120000;   xp := 2500;  res := 75000;   sp_min := 5;  sp_count := 3; mats := '{"1": 2}'; chest := 'BRONZE';
    WHEN 2 THEN name := 'Cursed Warlord';     power := 550000;   xp := 6000;  res := 220000;  sp_min := 15; sp_count := 2; mats := '{"2": 2}'; chest := 'IRON';
    WHEN 3 THEN name := 'Abyssal Wyrm';       power := 2200000;  xp := 14000; res := 650000;  sp_min := 15; sp_count := 4; mats := '{"3": 1}'; chest := 'SILVER';
    WHEN 4 THEN name := 'Runebound Colossus'; power := 6800000;  xp := 26000; res := 1800000; sp_min := 60; sp_count := 2; mats := '{"3": 2}'; chest := 'GOLD';
                chance_grade := 4; chance := 0.25;
    ELSE        name := 'Sovereign Behemoth'; power := 15000000; xp := 45000; res := 4200000; sp_min := 60; sp_count := 4; mats := '{"4": 1}'; chest := 'SOVEREIGN';
                chance_grade := 5; chance := 0.20;
  END CASE;
END $$;

-- Alliance chests: what each tier holds.
CREATE OR REPLACE FUNCTION cf_chest_row(p_tier text,
  OUT food bigint, OUT timber bigint, OUT stone bigint, OUT gold bigint, OUT speed jsonb, OUT mats jsonb)
LANGUAGE plpgsql IMMUTABLE AS $$
BEGIN
  CASE p_tier
    WHEN 'BRONZE' THEN food := 15000;  timber := 15000;  stone := 0;      gold := 0;     speed := '{"5": 1}';  mats := '{}';
    WHEN 'IRON'   THEN food := 40000;  timber := 40000;  stone := 10000;  gold := 0;     speed := '{"15": 1}'; mats := '{"1": 1}';
    WHEN 'SILVER' THEN food := 100000; timber := 100000; stone := 30000;  gold := 5000;  speed := '{"15": 2}'; mats := '{"2": 1}';
    WHEN 'GOLD'   THEN food := 250000; timber := 250000; stone := 80000;  gold := 15000; speed := '{"60": 1}'; mats := '{"3": 1}';
    ELSE               food := 600000; timber := 600000; stone := 200000; gold := 40000; speed := '{"60": 2}'; mats := '{"4": 1}';
  END CASE;
END $$;

-- Tiles Lv 1-7: Food / Wood reserve, Stone 0.45x, Gold 0.12x (Gold from Lv 2).
CREATE OR REPLACE FUNCTION cf_tile_reserve(p_res text, p_level int) RETURNS bigint
LANGUAGE sql IMMUTABLE AS $$
  SELECT round((ARRAY[30000, 75000, 160000, 320000, 650000, 1350000, 2800000])[LEAST(GREATEST(p_level, 1), 7)] * CASE upper(p_res)
    WHEN 'STONE' THEN 0.45 WHEN 'GOLD' THEN 0.12 ELSE 1 END)::bigint
$$;

-- Gathering per second before buffs: Food / Wood 60,000 an hour, Stone 27,000, Gold 7,200.
CREATE OR REPLACE FUNCTION cf_tile_rate(p_res text) RETURNS numeric
LANGUAGE sql IMMUTABLE AS $$ SELECT CASE upper(p_res) WHEN 'STONE' THEN 7.5 WHEN 'GOLD' THEN 2.0 ELSE 60000 / 3600.0 END $$;

-- ===== 57d: the spawner =====
-- A random free tile in a zone (not on a castle or another spawn). NULL if none found.
CREATE OR REPLACE FUNCTION cf_spawn_spot(p_realm text, p_zone int, OUT gx int, OUT gy int)
LANGUAGE plpgsql VOLATILE SECURITY DEFINER SET search_path = public AS $$
DECLARE rmin numeric; rmax numeric; a numeric; r numeric; x int; y int; i int;
BEGIN
  rmin := CASE p_zone WHEN 4 THEN 0 WHEN 3 THEN 40 WHEN 2 THEN 110 ELSE 201 END;
  rmax := CASE p_zone WHEN 4 THEN 39.5 WHEN 3 THEN 109.5 WHEN 2 THEN 200 ELSE 420 END;
  FOR i IN 1..30 LOOP
    a := random() * 2 * pi(); r := sqrt(rmin * rmin + random() * (rmax * rmax - rmin * rmin));
    x := round(300 + r * cos(a)); y := round(300 + r * sin(a));
    CONTINUE WHEN x < 6 OR y < 6 OR x > 593 OR y > 593 OR cf_zone(x, y) <> p_zone;
    CONTINUE WHEN EXISTS (SELECT 1 FROM players WHERE home_realm_id = p_realm
                           AND abs(pos_x - cf_units_of(x)) < 16 AND abs(pos_y - cf_units_of(y)) < 16);
    CONTINUE WHEN EXISTS (SELECT 1 FROM world_spawns WHERE realm_id = p_realm AND abs(grid_x - x) < 3 AND abs(grid_y - y) < 3);
    gx := x; gy := y; RETURN;
  END LOOP;
END $$;

CREATE OR REPLACE FUNCTION cf_spawn_one(p_realm text, p_kind text, p_zone int, p_level int) RETURNS void
LANGUAGE plpgsql VOLATILE SECURITY DEFINER SET search_path = public AS $$
DECLARE s record; res text; r numeric := random(); pw bigint := 0; amt bigint := 0;
BEGIN
  s := cf_spawn_spot(p_realm, p_zone);
  IF s.gx IS NULL THEN RETURN; END IF;
  IF p_kind = 'TILE' THEN
    res := CASE WHEN r < 0.35 THEN 'FOOD' WHEN r < 0.70 THEN 'TIMBER' WHEN r < 0.90 OR p_level < 2 THEN 'STONE' ELSE 'GOLD' END;
    amt := cf_tile_reserve(res, p_level);
  ELSIF p_kind = 'MONSTER' THEN pw := (cf_monster_row(p_level)).power;
  ELSE pw := (cf_boss_row(p_level)).power; END IF;
  INSERT INTO world_spawns (realm_id, kind, level, zone, grid_x, grid_y, pos_x, pos_y, resource, reserve, remaining, power)
  VALUES (p_realm, p_kind, p_level, p_zone, s.gx, s.gy, cf_units_of(s.gx), cf_units_of(s.gy), res, amt, amt, pw);
END $$;

-- Keep each realm stocked. Per realm:
--   monsters  Z1 70, Z2 50, Z3 30, Z4 12        tiles  Z1 60, Z2 45, Z3 25, Z4 10
--   bosses    Z1 tiers 1,1 / Z2 1,2,2 / Z3 3,3,4 / Z4 4,5
-- Partly gathered tiles nobody is on vanish after 30 idle minutes. At most once a minute per realm.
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
      want := (ARRAY[70, 50, 30, 12])[z];
      SELECT count(*) INTO n FROM world_spawns WHERE realm_id = rl.id AND kind = 'MONSTER' AND zone = z;
      FOR t IN 1..LEAST(GREATEST(want - n, 0), 40) LOOP
        lvl := (ARRAY[1, 8, 15, 20])[z] + floor(random() * ((ARRAY[9, 16, 22, 25])[z] - (ARRAY[1, 8, 15, 20])[z] + 1))::int;
        PERFORM cf_spawn_one(rl.id, 'MONSTER', z, lvl); made := made + 1;
      END LOOP;
      want := (ARRAY[60, 45, 25, 10])[z];
      SELECT count(*) INTO n FROM world_spawns WHERE realm_id = rl.id AND kind = 'TILE' AND zone = z;
      FOR t IN 1..LEAST(GREATEST(want - n, 0), 40) LOOP
        lvl := (ARRAY[1, 2, 4, 5])[z] + floor(random() * ((ARRAY[3, 5, 6, 7])[z] - (ARRAY[1, 2, 4, 5])[z] + 1))::int;
        PERFORM cf_spawn_one(rl.id, 'TILE', z, lvl); made := made + 1;
      END LOOP;
      tiers := CASE z WHEN 1 THEN ARRAY[1, 1] WHEN 2 THEN ARRAY[1, 2, 2] WHEN 3 THEN ARRAY[3, 3, 4] ELSE ARRAY[4, 5] END;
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
REVOKE ALL ON FUNCTION cf_spawn_spot(text, int), cf_spawn_one(text, text, int, int), cf_spawn_tick(boolean) FROM PUBLIC, anon, authenticated;

-- Where a march aimed at a spawn goes, after the checks (realm, still there, unlocked, free).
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
    IF s.gatherer IS NOT NULL THEN RAISE EXCEPTION 'Someone is already gathering there.'; END IF;
    tname := initcap(lower(s.resource)) || ' tile Lv ' || s.level;
  ELSE   -- RALLY
    IF s.kind <> 'BOSS' THEN RAISE EXCEPTION 'Rallies on the map target rally bosses.'; END IF;
    tname := (cf_boss_row(s.level)).name;
  END IF;
  x := s.pos_x; y := s.pos_y; defense := s.power;
END $$;
REVOKE ALL ON FUNCTION cf_spawn_target(players, text, text) FROM PUBLIC, anon, authenticated;

-- Alliance chests from rally bosses.
CREATE TABLE IF NOT EXISTS alliance_chests (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  player_id uuid NOT NULL REFERENCES players(id) ON DELETE CASCADE,
  tier text NOT NULL,
  boss_name text NOT NULL,
  created_at timestamptz NOT NULL DEFAULT now(),
  opened_at timestamptz
);
CREATE INDEX IF NOT EXISTS alliance_chests_player ON alliance_chests (player_id) WHERE opened_at IS NULL;
ALTER TABLE alliance_chests ENABLE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS "own chests" ON alliance_chests;
CREATE POLICY "own chests" ON alliance_chests FOR SELECT TO authenticated USING (player_id = auth.uid());
GRANT SELECT ON alliance_chests TO authenticated;

-- What the map needs about spawns, plus my stamina and hunting progress.
CREATE OR REPLACE FUNCTION my_hunting() RETURNS jsonb
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT jsonb_build_object('stamina', cf_stamina_now(p), 'stamina_max', cf_stamina_max(p),
    'next_in', CASE WHEN cf_stamina_now(p) >= cf_stamina_max(p) THEN 0
                    ELSE ceil(cf_stamina_secs(p) - mod(extract(epoch FROM now() - p.stamina_at)::numeric, cf_stamina_secs(p))) END,
    'hunt_cost', cf_hunt_stamina(p), 'monster_level', p.monster_level,
    'chests', (SELECT count(*) FROM alliance_chests c WHERE c.player_id = p.id AND c.opened_at IS NULL),
    'speedups', jsonb_build_object('5', p.speedup_5, '15', p.speedup_15, '60', p.speedups))
    FROM players p WHERE p.id = auth.uid()
$$;
REVOKE ALL ON FUNCTION my_hunting() FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION my_hunting() TO authenticated;


CREATE OR REPLACE FUNCTION open_alliance_chests() RETURNS jsonb
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE me players := cf_me_for_update(); c alliance_chests; r record; tot jsonb := '{"chests": 0, "food": 0, "timber": 0, "stone": 0, "gold": 0}';
BEGIN
  FOR c IN SELECT * FROM alliance_chests WHERE player_id = me.id AND opened_at IS NULL ORDER BY created_at LIMIT 50 LOOP
    r := cf_chest_row(c.tier);
    UPDATE players SET food = LEAST(food + r.food, 999999999), timber = LEAST(timber + r.timber, 999999999),
                       stone = LEAST(stone + r.stone, 999999999), gold = LEAST(gold + r.gold, 999999999) WHERE id = me.id;
    PERFORM cf_give_speedups(me.id, r.speed);
    PERFORM cf_give_materials(me.id, r.mats);
    UPDATE alliance_chests SET opened_at = now() WHERE id = c.id;
    tot := tot || jsonb_build_object('chests', (tot->>'chests')::int + 1, 'food', (tot->>'food')::bigint + r.food,
      'timber', (tot->>'timber')::bigint + r.timber, 'stone', (tot->>'stone')::bigint + r.stone, 'gold', (tot->>'gold')::bigint + r.gold);
  END LOOP;
  RETURN tot;
END $$;
REVOKE ALL ON FUNCTION open_alliance_chests() FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION open_alliance_chests() TO authenticated;

-- ===== 57e: resolving hunts, gathering and boss rallies =====
-- Solo monster: power vs the monster's power, the weak class's share of the army hits 1.25x.
-- Every fallen troop goes to the hospital (PvE). A win pays the crate, Lord XP, speed-ups and materials,
-- unlocks the next level and clears the monster.
CREATE OR REPLACE FUNCTION cf_resolve_monster_march(p_march uuid) RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE m marches; att players; s world_spawns; mr record; c record; v_atk numeric; weak text; share numeric;
        v_left jsonb; v_aw bigint := 0; mats jsonb := '{}'; spd jsonb := '{}'; f bigint := 0; t bigint := 0; lid uuid;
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
  v_atk := m.troop_power * (1 + 0.25 * share) * (1 + cf_tech_level(att.alliance_id, 'ATTACK') * 0.06);
  c := cf_combat(v_atk, s.power);
  v_left := cf_scale_troops(m.troops_json, 1 - c.att_loss);
  PERFORM cf_march_home(m, v_left);
  v_aw := cf_hospitalize(att.id, m.troops_json, v_left, 1.0);   -- PvE: every fallen troop is carried home wounded
  IF c.victory THEN
    f := mr.crate / 2; t := mr.crate - f;
    mats := cf_monster_materials(s.level); spd := jsonb_build_object(mr.sp_min::text, mr.sp_count);
    UPDATE players SET food = LEAST(food + f, 999999999), timber = LEAST(timber + t, 999999999),
           honor = honor + mr.xp, monster_level = GREATEST(monster_level, s.level)
     WHERE id = att.id;
    PERFORM cf_give_speedups(att.id, spd);
    PERFORM cf_give_materials(att.id, mats);
    DELETE FROM world_spawns WHERE id = s.id;
  END IF;
  INSERT INTO battle_logs (realm_id, battle_type, attacker_id, attacker_name, attacker_alliance_id,
    defender_name, defender_kind, victory, attacker_power, defender_power, attacker_losses, loot_food, loot_timber, march_id)
  VALUES (m.realm_id, 'RAID', att.id, att.username, att.alliance_id, cf_monster_family(s.level) || ' Lv ' || s.level, 'MONSTER',
    c.victory, round(v_atk), s.power, cf_unit_count(m.troops_json) - cf_unit_count(v_left), f, t, m.id)
  RETURNING id INTO lid;
  UPDATE battle_logs SET details = details || jsonb_build_object('monster', jsonb_build_object('level', s.level, 'weak', weak,
      'weak_share', round(share, 3), 'xp', CASE WHEN c.victory THEN mr.xp ELSE 0 END, 'speedups', spd, 'materials', mats, 'wounded', v_aw))
   WHERE id = lid;
END $$;

-- Gathering a tile: bring home what was gathered. Emptying it gives the Clean-Sweep bonus
-- (+10% and a 50% material roll) and the tile vanishes; otherwise it waits (30 minutes idle, then vanishes).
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
  SELECT * INTO s FROM world_spawns WHERE id::text = m.target_id AND gatherer = m.id FOR UPDATE;
  IF NOT FOUND THEN RETURN; END IF;
  amt := LEAST(s.remaining, s.gather_amount);
  sweep := amt >= s.remaining;
  IF sweep THEN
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
  VALUES (m.realm_id, 'GATHER', att.id, att.username, att.alliance_id, initcap(lower(s.resource)) || ' tile Lv ' || s.level, 'RESOURCE',
    true, m.troop_power, m.id, f, t, st, g)
  RETURNING id INTO lid;
  UPDATE battle_logs SET details = details || jsonb_build_object('tile', jsonb_build_object('level', s.level, 'resource', s.resource,
      'gathered', amt, 'bonus', bonus, 'sweep', sweep, 'left', CASE WHEN sweep THEN 0 ELSE s.remaining - amt END, 'materials', mats))
   WHERE id = lid;
END $$;

-- A boss rally that can't go ahead: troops home, stamina back.
CREATE OR REPLACE FUNCTION cf_cancel_boss_rally(p_rally uuid, p_reason text) RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE r rallies; p rally_participants;
BEGIN
  SELECT * INTO r FROM rallies WHERE id = p_rally FOR UPDATE;
  IF NOT FOUND THEN RETURN; END IF;
  FOR p IN SELECT * FROM rally_participants WHERE rally_id = r.id LOOP
    PERFORM cf_return_troops(p.player_id, p.troops_json);
    PERFORM cf_refund_stamina(p.player_id, p.stamina_paid);
  END LOOP;
  UPDATE rallies SET status = 'CANCELLED' WHERE id = r.id;
  UPDATE marches SET status = 'COMPLETED', returns_at = now() WHERE rally_id = r.id AND status = 'MARCHING';
  PERFORM cf_system_message(r.alliance_id, left(format('The rally against %s was called off: %s. Troops and stamina are back.', r.target_name, p_reason), 300));
END $$;

-- Boss rally: the whole rally's power vs the boss. A win pays every participant (resources, XP, speed-ups,
-- materials) and drops an Alliance Chest to every member of the alliance.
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
      UPDATE players SET food = LEAST(food + br.res / 2, 999999999), timber = LEAST(timber + (br.res - br.res / 2), 999999999),
             honor = honor + br.xp
       WHERE id = p.player_id;
      PERFORM cf_give_speedups(p.player_id, jsonb_build_object(br.sp_min::text, br.sp_count));
      mats := br.mats || CASE WHEN br.chance_grade IS NOT NULL AND random() < br.chance THEN jsonb_build_object(br.chance_grade::text, 1) ELSE '{}' END;
      PERFORM cf_give_materials(p.player_id, mats);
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
REVOKE ALL ON FUNCTION cf_resolve_monster_march(uuid), cf_resolve_tile_march(uuid), cf_cancel_boss_rally(uuid, text), cf_resolve_boss_rally(uuid)
  FROM PUBLIC, anon, authenticated;

-- ===== 57f: marches, rallies and the resolver know the new targets =====
CREATE OR REPLACE FUNCTION dispatch_march(p_type text, p_target_type text, p_target_id text,
  p_infantry bigint, p_cavalry bigint, p_archers bigint, p_siege bigint,
  p_from_camp boolean DEFAULT false) RETURNS uuid
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE
  me players := cf_me_for_update();
  t record; v_troops jsonb; v_secs int; v_id uuid; sh strongholds;
  v_camp camps; src players;
BEGIN
  src := me;
  IF p_from_camp THEN
    SELECT * INTO v_camp FROM camps WHERE player_id = me.id AND status = 'CAMPED' FOR UPDATE;
    IF NOT FOUND THEN RAISE EXCEPTION 'You have no camp set up in another realm.'; END IF;
    src.home_realm_id := v_camp.realm_id; src.pos_x := v_camp.pos_x; src.pos_y := v_camp.pos_y;
  END IF;

  IF p_type = 'ATTACK' THEN p_type := 'RAID'; END IF;
  IF p_type = 'GATHER' AND p_target_type NOT IN ('RESOURCE', 'RTILE') THEN
    RAISE EXCEPTION 'Gathering only works on resource sites and tiles.';
  END IF;
  IF p_type = 'RAID' AND p_target_type NOT IN ('KINGDOM','BASTION','STRONGHOLD','CAMP','LANDMARK','DRAGON','MONSTER') THEN
    RAISE EXCEPTION 'Raids target kingdoms, bastions, strongholds, camps, landmarks, monsters or the dragon.';
  END IF;
  IF p_type = 'REINFORCE' AND p_target_type NOT IN ('STRONGHOLD','LANDMARK','KINGDOM') THEN
    RAISE EXCEPTION 'Only strongholds, landmarks and allied castles can be reinforced.';
  END IF;
  IF p_type NOT IN ('RAID','GATHER','REINFORCE') THEN RAISE EXCEPTION 'Unknown march type %', p_type; END IF;
  IF (SELECT count(*) FROM marches WHERE player_id = me.id AND status = 'MARCHING') >= cf_march_slots(me.research) THEN
    RAISE EXCEPTION 'All % march slots are busy. Wait for an army to return.', cf_march_slots(me.research);
  END IF;

  IF p_target_type IN ('MONSTER', 'RTILE') THEN
    t := cf_spawn_target(src, p_type, p_target_id);
  ELSIF p_target_type = 'DRAGON' THEN
    t := cf_dragon_target(src, p_target_id);
  ELSIF p_target_type = 'LANDMARK' THEN
    t := cf_landmark_target(src, p_type, p_target_id);
  ELSIF p_type = 'REINFORCE' AND p_target_type = 'KINGDOM' THEN
    t := cf_embassy_target(src, p_target_id);
  ELSIF p_type = 'REINFORCE' THEN
    SELECT * INTO sh FROM strongholds WHERE id::text = p_target_id;
    IF NOT FOUND THEN RAISE EXCEPTION 'That stronghold has already fallen.'; END IF;
    IF sh.home_realm_id <> src.home_realm_id THEN
      RAISE EXCEPTION 'That stronghold is in another realm. Set up a camp there first.';
    END IF;
    IF NOT cf_can_reinforce(me, sh) THEN
      RAISE EXCEPTION 'Only their alliance and pact allies can reinforce, unless they call for aid.';
    END IF;
    SELECT sh.pos_x AS x, sh.pos_y AS y INTO t;
  ELSE
    t := cf_war_target(src, p_target_type, p_target_id);
  END IF;
  IF p_from_camp THEN
    v_troops := cf_take_camp_troops(v_camp, p_infantry, p_cavalry, p_archers, p_siege);
  ELSE
    v_troops := cf_take_troops(me, p_infantry, p_cavalry, p_archers, p_siege);
  END IF;
  IF p_target_type IN ('KINGDOM','STRONGHOLD','CAMP') AND p_type = 'RAID' THEN
    UPDATE players SET shield_until = NULL WHERE id = me.id;  -- attacking drops your own shield
  END IF;
  v_secs := cf_travel_seconds(src.pos_x, src.pos_y, t.x, t.y, me.alliance_id);

  INSERT INTO marches (player_id, realm_id, march_type, target_type, target_id,
                       start_x, start_y, target_x, target_y, departed_at, arrives_at,
                       troops_json, troop_power, status, camp_id)
  VALUES (me.id, src.home_realm_id, p_type, p_target_type, p_target_id,
          src.pos_x, src.pos_y, t.x, t.y, now(), now() + make_interval(secs => v_secs),
          v_troops, cf_troop_power(v_troops), 'MARCHING', v_camp.id)
  RETURNING id INTO v_id;
  RETURN v_id;
END $$;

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
  -- hunting costs stamina (part 57)
  IF upper(p_type) IN ('RAID', 'ATTACK') AND p_target_type = 'MONSTER' THEN
    PERFORM cf_spend_stamina(me.id, cf_hunt_stamina(me));
  END IF;
  -- resource tiles: the army carries what it can, gathering at 16.67 Food or Wood a second (Stone 7.5, Gold 2)
  -- x (1 + gathering speed), and holds the tile while it works
  IF upper(p_type) = 'GATHER' AND p_target_type = 'RTILE' THEN
    SELECT * INTO sp FROM world_spawns WHERE id::text = p_target_id FOR UPDATE;
    IF sp.gatherer IS NOT NULL THEN RAISE EXCEPTION 'Someone is already gathering there.'; END IF;
    SELECT * INTO mm FROM marches WHERE id = v_id;
    amt := LEAST(sp.remaining, round(cf_army_load(mm.troops_json, me.troop_tiers) * (1 + cf_rstat(me.research, 'load') / 100)));
    IF amt <= 0 THEN RAISE EXCEPTION 'That army cannot carry anything.'; END IF;
    pct := coalesce((cf_stat_snapshot(me)->>('gather_' || lower(sp.resource)))::numeric, 0);
    UPDATE world_spawns SET gatherer = v_id, gather_amount = amt, idle_since = NULL WHERE id = sp.id;
    UPDATE marches SET arrives_at = arrives_at + make_interval(secs => ceil(amt / (cf_tile_rate(sp.resource) * (1 + pct / 100))))
     WHERE id = v_id;
  END IF;
  RETURN v_id;
END $$;

CREATE OR REPLACE FUNCTION launch_rally(p_target_type text, p_target_id text,
  p_infantry bigint, p_cavalry bigint, p_archers bigint, p_siege bigint,
  p_wait_seconds int DEFAULT 60) RETURNS uuid
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE
  me players := cf_me_for_update();
  t record; v_troops jsonb; v_secs int; v_wait int; v_id uuid; v_power bigint; v_def bigint;
BEGIN
  IF me.alliance_id IS NULL THEN RAISE EXCEPTION 'Join an alliance to sound a War Rally.'; END IF;
  IF p_target_type NOT IN ('KINGDOM','BASTION','DRAGON','BOSS') THEN
    RAISE EXCEPTION 'Rallies target kingdoms, bastions, rally bosses or the dragon.';
  END IF;
  IF (SELECT count(*) FROM rallies WHERE alliance_id = me.alliance_id
        AND status IN ('GATHERING','MARCHING')) >= 3 THEN
    RAISE EXCEPTION 'Your alliance already has 3 rallies under way.';
  END IF;
  IF EXISTS (SELECT 1 FROM rallies WHERE leader_id = me.id AND status IN ('GATHERING','MARCHING')) THEN
    RAISE EXCEPTION 'You are already leading a rally.';
  END IF;

  IF p_target_type = 'BOSS' THEN
    t := cf_spawn_target(me, 'RALLY', p_target_id);
    v_def := t.defense;
  ELSIF p_target_type = 'DRAGON' THEN
    t := cf_dragon_target(me, p_target_id);
    v_def := t.hp;
  ELSE
    t := cf_war_target(me, p_target_type, p_target_id);
    v_def := t.defense;
  END IF;
  v_troops := cf_take_troops(me, p_infantry, p_cavalry, p_archers, p_siege);
  IF p_target_type = 'KINGDOM' THEN
    UPDATE players SET shield_until = NULL WHERE id = me.id;
  END IF;
  v_wait := CASE WHEN p_target_type = 'BOSS' THEN CASE WHEN coalesce(p_wait_seconds, 300) > 450 THEN 600 ELSE 300 END   -- boss: 5 or 10 minutes
                ELSE LEAST(GREATEST(coalesce(p_wait_seconds, 60), 30), 300) END;
  v_secs := cf_travel_seconds(me.pos_x, me.pos_y, t.x, t.y, me.alliance_id);
  v_power := cf_troop_power(v_troops);

  INSERT INTO rallies (alliance_id, leader_id, realm_id, target_type, target_id, target_name,
                       target_x, target_y, total_power, target_power, launch_at, arrives_at, travel_seconds)
  VALUES (me.alliance_id, me.id, me.home_realm_id, p_target_type, p_target_id, left(t.tname, 48),
          t.x, t.y, v_power, v_def, now() + make_interval(secs => v_wait),
          now() + make_interval(secs => v_wait + v_secs), v_secs)
  RETURNING id INTO v_id;
  INSERT INTO rally_participants (rally_id, player_id, troops_json, power) VALUES (v_id, me.id, v_troops, v_power);

  PERFORM cf_system_message(me.alliance_id,
    left(format('WAR RALLY! %s calls the alliance against %s. Join within %s seconds!', me.username, t.tname, v_wait), 300),
    'RALLY');
  RETURN v_id;
END $$;

CREATE OR REPLACE FUNCTION launch_rally(p_target_type text, p_target_id text, p_troops jsonb,
  p_wait_seconds int DEFAULT 60) RETURNS uuid
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE v_id uuid; v_old bigint; v_new bigint; me players;
BEGIN
  SELECT * INTO me FROM players WHERE id = auth.uid();
  IF FOUND AND cf_unit_count(p_troops) > LEAST(cf_march_cap(me), cf_rally_cap(me)) THEN
    RAISE EXCEPTION 'You can lead at most % troops yourself.', LEAST(cf_march_cap(me), cf_rally_cap(me));
  END IF;
  PERFORM cf_set_extra_troops(p_troops);
  v_id := launch_rally(p_target_type, p_target_id, cf_tq(p_troops,'infantry'), cf_tq(p_troops,'cavalry'),
                       cf_tq(p_troops,'archers'), cf_tq(p_troops,'siege'), p_wait_seconds);
  SELECT power INTO v_old FROM rally_participants WHERE rally_id = v_id AND player_id = auth.uid();
  v_new := round(v_old * cf_attack_bonus(auth.uid(), p_target_type) * cf_tier_factor(auth.uid(), p_troops));
  UPDATE rally_participants SET power = v_new WHERE rally_id = v_id AND player_id = auth.uid();
  UPDATE rallies SET total_power = total_power + (v_new - v_old) WHERE id = v_id;
  IF p_target_type = 'BOSS' THEN   -- the leader pays 20 stamina (back if it's called off)
    PERFORM cf_spend_stamina(auth.uid(), 20);
    UPDATE rally_participants SET stamina_paid = 20 WHERE rally_id = v_id AND player_id = auth.uid();
  END IF;
  RETURN v_id;
END $$;

CREATE OR REPLACE FUNCTION join_rally(p_rally uuid, p_troops jsonb) RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE v_old bigint; v_new bigint; v_tt text; me players; lead players; v_total bigint;
BEGIN
  SELECT * INTO me FROM players WHERE id = auth.uid();
  IF FOUND AND cf_unit_count(p_troops) > cf_march_cap(me) THEN
    RAISE EXCEPTION 'A march holds at most % troops. Banner Command research raises it.', cf_march_cap(me);
  END IF;
  PERFORM cf_set_extra_troops(p_troops);
  PERFORM join_rally(p_rally, cf_tq(p_troops,'infantry'), cf_tq(p_troops,'cavalry'),
                     cf_tq(p_troops,'archers'), cf_tq(p_troops,'siege'));
  SELECT target_type INTO v_tt FROM rallies WHERE id = p_rally;
  IF v_tt = 'BOSS' THEN   -- joiners pay 10 stamina
    PERFORM cf_spend_stamina(auth.uid(), 10);
    UPDATE rally_participants SET stamina_paid = 10 WHERE rally_id = p_rally AND player_id = auth.uid();
  END IF;
  SELECT * INTO lead FROM players WHERE id = (SELECT leader_id FROM rallies WHERE id = p_rally);
  SELECT coalesce(sum(cf_unit_count(troops_json)), 0) INTO v_total FROM rally_participants WHERE rally_id = p_rally;
  IF lead.id IS NOT NULL AND v_total > cf_rally_cap(lead) THEN
    RAISE EXCEPTION 'This rally holds % troops and has room for % more.', cf_rally_cap(lead),
      GREATEST(cf_rally_cap(lead) - (v_total - cf_unit_count(p_troops)), 0);
  END IF;
  SELECT power INTO v_old FROM rally_participants WHERE rally_id = p_rally AND player_id = auth.uid();
  IF v_old IS NULL THEN RETURN; END IF;
  v_new := round(v_old * cf_attack_bonus(auth.uid(), v_tt) * cf_tier_factor(auth.uid(), p_troops));
  UPDATE rally_participants SET power = v_new WHERE rally_id = p_rally AND player_id = auth.uid();
  UPDATE rallies SET total_power = total_power + (v_new - v_old) WHERE id = p_rally;
END $$;

CREATE OR REPLACE FUNCTION cancel_rally(p_rally uuid) RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE r rallies; p rally_participants;
BEGIN
  SELECT * INTO r FROM rallies WHERE id = p_rally FOR UPDATE;
  IF NOT FOUND OR r.leader_id <> auth.uid() THEN RAISE EXCEPTION 'Only the rally leader can cancel it.'; END IF;
  IF r.status <> 'GATHERING' THEN RAISE EXCEPTION 'That rally has already marched.'; END IF;
  FOR p IN SELECT * FROM rally_participants WHERE rally_id = r.id LOOP
    PERFORM cf_return_troops(p.player_id, p.troops_json);
    PERFORM cf_refund_stamina(p.player_id, p.stamina_paid);
  END LOOP;
  UPDATE rallies SET status = 'CANCELLED' WHERE id = r.id;
  PERFORM cf_system_message(r.alliance_id, left(format('The rally against %s was called off.', r.target_name), 300));
END $$;

CREATE OR REPLACE FUNCTION resolve_due_battles() RETURNS int
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE r rallies; v_id uuid; v_lid text; n int := 0; lx int; ly int; v_tt text;
BEGIN
  IF auth.uid() IS NULL THEN RAISE EXCEPTION 'Not signed in'; END IF;

  -- expeditions arriving at camp, and camps arriving back home
  UPDATE camps SET status = 'CAMPED' WHERE status = 'TRAVELING' AND arrives_at <= now();
  FOR v_id IN SELECT id FROM camps WHERE status = 'RETURNING' AND arrives_at <= now() LIMIT 50 LOOP
    PERFORM cf_return_troops(player_id, troops_json) FROM camps WHERE id = v_id;
    DELETE FROM camps WHERE id = v_id;
  END LOOP;

  -- 30 quiet minutes ends a siege: walls are repaired and the call for aid lowered
  UPDATE strongholds SET is_under_siege = false, siege_started_at = NULL, durability = max_durability,
         call_for_aid_active = false, aid_message = NULL
   WHERE is_under_siege AND last_attacked_at < now() - interval '30 minutes';

  FOR r IN SELECT * FROM rallies WHERE status = 'GATHERING' AND launch_at <= now()
           ORDER BY launch_at LIMIT 20 FOR UPDATE SKIP LOCKED LOOP
    IF r.target_type = 'BOSS' AND (SELECT count(*) FROM rally_participants WHERE rally_id = r.id) < 2 THEN
      PERFORM cf_cancel_boss_rally(r.id, 'rally bosses need at least 2 alliance members');
      CONTINUE;
    END IF;
    SELECT pos_x, pos_y INTO lx, ly FROM players WHERE id = r.leader_id;
    UPDATE rallies SET status = 'MARCHING' WHERE id = r.id;
    INSERT INTO marches (player_id, realm_id, march_type, target_type, target_id, rally_id,
                         start_x, start_y, target_x, target_y, departed_at, arrives_at,
                         troop_power, status)
    VALUES (r.leader_id, r.realm_id, 'RALLY', r.target_type, r.target_id, r.id,
            coalesce(lx, r.target_x), coalesce(ly, r.target_y), r.target_x, r.target_y,
            r.launch_at, GREATEST(coalesce(r.arrives_at, r.launch_at), r.launch_at), r.total_power, 'MARCHING');
  END LOOP;

  FOR v_id IN SELECT id FROM rallies WHERE status = 'MARCHING' AND arrives_at <= now()
              ORDER BY arrives_at LIMIT 20 LOOP
    IF (SELECT target_type FROM rallies WHERE id = v_id) = 'BOSS' THEN
      PERFORM cf_resolve_boss_rally(v_id);
    ELSIF (SELECT target_type FROM rallies WHERE id = v_id) = 'DRAGON' THEN
      PERFORM cf_resolve_dragon_rally(v_id);
    ELSE
      PERFORM cf_resolve_rally(v_id);
    END IF;
    n := n + 1;
  END LOOP;

  FOR v_id IN SELECT id FROM marches WHERE status = 'MARCHING' AND march_type <> 'RALLY' AND arrives_at <= now()
              ORDER BY arrives_at LIMIT 50 LOOP
    SELECT target_type INTO v_tt FROM marches WHERE id = v_id;
    IF v_tt = 'MONSTER' THEN
      PERFORM cf_resolve_monster_march(v_id);
    ELSIF v_tt = 'RTILE' THEN
      PERFORM cf_resolve_tile_march(v_id);
    ELSIF v_tt = 'LANDMARK' THEN
      PERFORM cf_resolve_landmark_march(v_id);
    ELSIF v_tt = 'DRAGON' THEN
      PERFORM cf_resolve_dragon_march(v_id);
    ELSE
      PERFORM cf_resolve_march(v_id);
    END IF;
    n := n + 1;
  END LOOP;

  -- landmarks pay their garrisons every few minutes
  FOR v_lid IN SELECT id FROM landmarks
               WHERE holder_alliance_id IS NOT NULL AND last_paid_at < now() - interval '5 minutes'
               LIMIT 50 LOOP
    PERFORM cf_pay_landmark(v_lid);
  END LOOP;
  -- dragons land and fly off
  PERFORM cf_dragon_tick();
  -- monsters, bosses and tiles restock (part 57)
  PERFORM cf_spawn_tick();
  -- AI lords take their turns
  PERFORM cf_bot_tick();
  RETURN n;
END $$;

-- ===== 57g: speed-ups cut timers instead of finishing them =====
-- Construction: finishes once it is inside the free window (5 minutes + VIP).
CREATE OR REPLACE FUNCTION complete_building_upgrade(p_use_speedup boolean DEFAULT false) RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE
  p players := cf_me_for_update();
  col text; cut int;
BEGIN
  IF p.build_key IS NULL THEN RAISE EXCEPTION 'No active construction.'; END IF;
  IF p.build_ends_at <= now() + make_interval(secs => cf_free_finish_secs(p)) THEN
    NULL;   -- done, or inside the free window
  ELSIF p_use_speedup THEN
    cut := cf_use_speedups(p.id, extract(epoch FROM p.build_ends_at - now()) - cf_free_finish_secs(p));
    IF cut = 0 THEN RAISE EXCEPTION 'No speed-ups left. Hunt monsters and join rally bosses to earn more.'; END IF;
    UPDATE players SET build_ends_at = build_ends_at - make_interval(secs => cut) WHERE id = p.id RETURNING * INTO p;
    IF p.build_ends_at > now() + make_interval(secs => cf_free_finish_secs(p)) THEN RETURN p; END IF;
  ELSE
    RAISE EXCEPTION 'Construction is not finished yet.';
  END IF;
  col := lower(p.build_key) || '_level';
  EXECUTE format(
    'UPDATE players SET %1$I = LEAST(%1$I + 1, 25), build_key = NULL, build_ends_at = NULL WHERE id = $1 RETURNING *',
    col) INTO p USING p.id;
  DELETE FROM alliance_helps WHERE player_id = p.id AND kind = 'BUILD';
  RETURN p;
END $$;

CREATE OR REPLACE FUNCTION complete_research(p_use_speedup boolean DEFAULT false) RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE p players := cf_me_for_update(); k text; cut int;
BEGIN
  IF p.research_key IS NULL THEN RAISE EXCEPTION 'No research under way.'; END IF;
  IF p.research_ends_at <= now() + interval '2 seconds' THEN
    NULL;
  ELSIF p_use_speedup THEN
    cut := cf_use_speedups(p.id, extract(epoch FROM p.research_ends_at - now()));
    IF cut = 0 THEN RAISE EXCEPTION 'No speed-ups left. Hunt monsters and join rally bosses to earn more.'; END IF;
    UPDATE players SET research_ends_at = research_ends_at - make_interval(secs => cut) WHERE id = p.id RETURNING * INTO p;
    IF p.research_ends_at > now() + interval '2 seconds' THEN RETURN p; END IF;
  ELSIF p.research_ends_at > now() + interval '2 seconds' THEN
    RAISE EXCEPTION 'Research is not finished yet.';
  END IF;
  k := p.research_key;
  UPDATE players SET research = research || jsonb_build_object(k, coalesce((research->>k)::int, 0) + 1),
         research_key = NULL, research_ends_at = NULL, honor = honor + 10
   WHERE id = p.id RETURNING * INTO p;
  RETURN p;
END $$;

CREATE OR REPLACE FUNCTION complete_troop_training(p_use_speedup boolean DEFAULT false) RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE
  p players := cf_me_for_update(); cut int;
BEGIN
  IF p.train_key IS NULL THEN RAISE EXCEPTION 'No active training queue.'; END IF;
  IF p.train_ends_at <= now() + interval '2 seconds' THEN
    NULL;
  ELSIF p_use_speedup THEN
    cut := cf_use_speedups(p.id, extract(epoch FROM p.train_ends_at - now()));
    IF cut = 0 THEN RAISE EXCEPTION 'No speed-ups left. Hunt monsters and join rally bosses to earn more.'; END IF;
    UPDATE players SET train_ends_at = train_ends_at - make_interval(secs => cut) WHERE id = p.id RETURNING * INTO p;
    IF p.train_ends_at > now() + interval '2 seconds' THEN RETURN p; END IF;
  ELSIF p.train_ends_at > now() + interval '2 seconds' THEN
    RAISE EXCEPTION 'Training is not finished yet.';
  END IF;

  EXECUTE format(
    'UPDATE players SET %1$I = LEAST(%1$I + $2, 9999999), train_key = NULL, train_qty = NULL, train_ends_at = NULL WHERE id = $1 RETURNING *',
    lower(p.train_key)) INTO p USING p.id, p.train_qty;
  RETURN p;
END $$;

CREATE OR REPLACE FUNCTION complete_heal(p_use_speedup boolean DEFAULT false) RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE p players := cf_me_for_update(); cost int;
BEGIN
  IF p.heal_ends_at IS NULL THEN RAISE EXCEPTION 'Nobody is being healed.'; END IF;
  IF p.heal_ends_at > now() THEN
    IF NOT p_use_speedup THEN RAISE EXCEPTION 'Your troops are still healing.'; END IF;
    cost := cf_use_speedups(p.id, extract(epoch FROM p.heal_ends_at - now()));
    IF cost = 0 THEN RAISE EXCEPTION 'No speed-ups left. Hunt monsters and join rally bosses to earn more.'; END IF;
    UPDATE players SET heal_ends_at = heal_ends_at - make_interval(secs => cost) WHERE id = p.id RETURNING * INTO p;
    IF p.heal_ends_at > now() THEN RETURN p; END IF;
  END IF;
  RETURN cf_heal_release(p);
END $$;

CREATE OR REPLACE FUNCTION complete_traps(p_use_speedup boolean DEFAULT false) RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE p players := cf_me_for_update(); cost int;
BEGIN
  IF p.trap_key IS NULL THEN RAISE EXCEPTION 'No traps are being built.'; END IF;
  IF p.trap_ends_at > now() THEN
    IF NOT p_use_speedup THEN RAISE EXCEPTION 'The traps are still being built.'; END IF;
    cost := cf_use_speedups(p.id, extract(epoch FROM p.trap_ends_at - now()));
    IF cost = 0 THEN RAISE EXCEPTION 'No speed-ups left. Hunt monsters and join rally bosses to earn more.'; END IF;
    UPDATE players SET trap_ends_at = trap_ends_at - make_interval(secs => cost) WHERE id = p.id RETURNING * INTO p;
    IF p.trap_ends_at > now() THEN RETURN p; END IF;
  END IF;
  RETURN cf_trap_release(p);
END $$;

-- Stock the map now.
SELECT cf_spawn_tick(true);
