-- ===== Crownfall part 22: the Research Academy =====
-- A new building. Its research gives your own estate permanent boosts (separate from alliance tech).
-- Research levels are kept on the player as {"FOOD_YIELD": 3, ...}. One research runs at a time.

-- ===== 22a: columns and the research catalogue =====
ALTER TABLE players ADD COLUMN IF NOT EXISTS academy_level int NOT NULL DEFAULT 1 CHECK (academy_level BETWEEN 1 AND 25);
ALTER TABLE players ADD COLUMN IF NOT EXISTS research jsonb NOT NULL DEFAULT '{}'::jsonb;
ALTER TABLE players ADD COLUMN IF NOT EXISTS research_key text;
ALTER TABLE players ADD COLUMN IF NOT EXISTS research_ends_at timestamptz;

-- Every research: its tier, the Academy level it needs, and how much each level gives (percent).
CREATE OR REPLACE FUNCTION cf_research_def(p_key text, OUT tier int, OUT req_academy int, OUT per_level numeric, OUT max_level int)
LANGUAGE plpgsql IMMUTABLE AS $$
BEGIN
  max_level := 10;
  CASE p_key
    WHEN 'FOOD_YIELD'     THEN tier := 1; per_level := 5;
    WHEN 'TIMBER_YIELD'   THEN tier := 1; per_level := 5;
    WHEN 'STONE_YIELD'    THEN tier := 1; per_level := 5;
    WHEN 'GOLD_YIELD'     THEN tier := 1; per_level := 5;
    WHEN 'MASONRY'        THEN tier := 1; per_level := 3;   -- faster building upgrades
    WHEN 'DRILL_DOCTRINE' THEN tier := 2; per_level := 3;   -- faster troop training
    WHEN 'CARTOGRAPHY'    THEN tier := 2; per_level := 4;   -- faster marches
    WHEN 'WEAPON_FORGING' THEN tier := 2; per_level := 3;   -- stronger attacks
    WHEN 'SIEGECRAFT'     THEN tier := 3; per_level := 5;   -- extra attack on strongholds, landmarks, camps
    WHEN 'DRAGONLORE'     THEN tier := 3; per_level := 6;   -- extra damage to the Red Dragon
    ELSE RAISE EXCEPTION 'Unknown research %', p_key;
  END CASE;
  req_academy := CASE tier WHEN 1 THEN 1 WHEN 2 THEN 5 ELSE 10 END;
END $$;

-- A lord's bonus from one research, in percent (0 if none).
CREATE OR REPLACE FUNCTION cf_research_bonus(p_player uuid, p_key text) RETURNS numeric
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT coalesce((SELECT (research->>p_key)::int FROM players WHERE id = p_player), 0) * (cf_research_def(p_key)).per_level
$$;

-- Cost and time to research the next level (p_level = the level being reached).
CREATE OR REPLACE FUNCTION cf_research_cost(p_key text, p_level int,
  OUT food bigint, OUT timber bigint, OUT stone bigint, OUT gold bigint, OUT secs int)
LANGUAGE plpgsql IMMUTABLE AS $$
DECLARE d record; m numeric;
BEGIN
  d := cf_research_def(p_key);
  m := (CASE d.tier WHEN 1 THEN 1 WHEN 2 THEN 3 ELSE 6 END) * (1 + (p_level - 1) * 0.6);
  food := round(300 * m); timber := round(300 * m); stone := round(200 * m); gold := round(150 * m);
  secs := LEAST(round(20 * d.tier * (1 + (p_level - 1) * 0.5))::int, 300);
END $$;

REVOKE ALL ON FUNCTION cf_research_bonus(uuid, text) FROM PUBLIC, anon, authenticated;

-- ===== 22b: starting and finishing research, and the Academy as a building =====

CREATE OR REPLACE FUNCTION start_research(p_key text) RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE p players := cf_me_for_update(); d record; c record; cur int;
BEGIN
  d := cf_research_def(p_key);
  IF p.research_key IS NOT NULL THEN RAISE EXCEPTION 'Your scholars are already researching.'; END IF;
  IF p.academy_level < d.req_academy THEN
    RAISE EXCEPTION 'Needs the Research Academy at level %.', d.req_academy;
  END IF;
  cur := coalesce((p.research->>p_key)::int, 0);
  IF cur >= d.max_level THEN RAISE EXCEPTION 'Already fully researched.'; END IF;
  IF cur >= p.academy_level THEN RAISE EXCEPTION 'Upgrade the Research Academy to research further.'; END IF;
  c := cf_research_cost(p_key, cur + 1);
  IF p.food < c.food OR p.timber < c.timber OR p.stone < c.stone OR p.gold < c.gold THEN
    RAISE EXCEPTION 'Insufficient resources for this research.';
  END IF;
  UPDATE players SET food = food - c.food, timber = timber - c.timber, stone = stone - c.stone, gold = gold - c.gold,
         research_key = p_key, research_ends_at = now() + make_interval(secs => c.secs)
   WHERE id = p.id RETURNING * INTO p;
  RETURN p;
END $$;

CREATE OR REPLACE FUNCTION complete_research(p_use_speedup boolean DEFAULT false) RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE p players := cf_me_for_update(); k text;
BEGIN
  IF p.research_key IS NULL THEN RAISE EXCEPTION 'No research under way.'; END IF;
  IF p_use_speedup THEN
    IF p.speedups > 0 THEN UPDATE players SET speedups = speedups - 1 WHERE id = p.id;
    ELSIF p.gold >= 100 THEN UPDATE players SET gold = gold - 100 WHERE id = p.id;
    ELSE RAISE EXCEPTION 'Need 1 Speedup Hourglass or 100 Gold.';
    END IF;
  ELSIF p.research_ends_at > now() + interval '2 seconds' THEN
    RAISE EXCEPTION 'Research is not finished yet.';
  END IF;
  k := p.research_key;
  UPDATE players SET research = research || jsonb_build_object(k, coalesce((research->>k)::int, 0) + 1),
         research_key = NULL, research_ends_at = NULL, honor = honor + 10
   WHERE id = p.id RETURNING * INTO p;
  RETURN p;
END $$;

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
       + NEW.drill_level + NEW.academy_level) * 160
    + (NEW.farm_level + NEW.lumber_level + NEW.quarry_level + NEW.mint_level) * 110
    + NEW.infantry * 10 + NEW.cavalry * 16 + NEW.archers * 12 + NEW.siege * 30
    + NEW.pikemen * 11 + NEW.mages * 22
    + NEW.honor;
  RETURN NEW;
END $$;

GRANT EXECUTE ON FUNCTION start_research(text), complete_research(boolean) TO authenticated;
UPDATE players SET academy_level = LEAST(keep_level, 25) WHERE is_bot;

-- ===== 22c: research takes effect on harvests, building and training time, and march speed =====

CREATE OR REPLACE FUNCTION collect_resources(p_resource text DEFAULT NULL) RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE
  p players := cf_me_for_update();
  y numeric := 1;
  f bigint := 0; t bigint := 0; s bigint := 0; g bigint := 0;
BEGIN
  IF p_resource IS NOT NULL AND p_resource NOT IN ('FOOD','TIMBER','STONE','GOLD') THEN
    RAISE EXCEPTION 'Unknown resource %', p_resource;
  END IF;
  IF p.alliance_id IS NOT NULL THEN
    SELECT 1 + tech_yield_level * 0.08 INTO y FROM alliances WHERE id = p.alliance_id;
    y := coalesce(y, 1);
  END IF;
  -- research bonuses add on top of the alliance yield
  IF p_resource IS NULL OR p_resource = 'FOOD'   THEN f := cf_accrued(round((360 + p.farm_level   * 220) * (y + cf_research_bonus(p.id, 'FOOD_YIELD') / 100))::bigint, p.harvest_food_at);   END IF;
  IF p_resource IS NULL OR p_resource = 'TIMBER' THEN t := cf_accrued(round((340 + p.lumber_level * 210) * (y + cf_research_bonus(p.id, 'TIMBER_YIELD') / 100))::bigint, p.harvest_timber_at); END IF;
  IF p_resource IS NULL OR p_resource = 'STONE'  THEN s := cf_accrued(round((280 + p.quarry_level * 185) * (y + cf_research_bonus(p.id, 'STONE_YIELD') / 100))::bigint, p.harvest_stone_at);  END IF;
  IF p_resource IS NULL OR p_resource = 'GOLD'   THEN g := cf_accrued(round((180 + p.mint_level   * 135) * (y + cf_research_bonus(p.id, 'GOLD_YIELD') / 100))::bigint, p.harvest_gold_at);   END IF;

  UPDATE players SET
    food   = LEAST(food   + f, 999999999),
    timber = LEAST(timber + t, 999999999),
    stone  = LEAST(stone  + s, 999999999),
    gold   = LEAST(gold   + g, 999999999),
    harvest_food_at   = CASE WHEN p_resource IS NULL OR p_resource = 'FOOD'   THEN now() ELSE harvest_food_at   END,
    harvest_timber_at = CASE WHEN p_resource IS NULL OR p_resource = 'TIMBER' THEN now() ELSE harvest_timber_at END,
    harvest_stone_at  = CASE WHEN p_resource IS NULL OR p_resource = 'STONE'  THEN now() ELSE harvest_stone_at  END,
    harvest_gold_at   = CASE WHEN p_resource IS NULL OR p_resource = 'GOLD'   THEN now() ELSE harvest_gold_at   END,
    last_harvest_at   = CASE WHEN p_resource IS NULL THEN now() ELSE last_harvest_at END
  WHERE id = p.id
  RETURNING * INTO p;
  RETURN p;
END $$;

CREATE OR REPLACE FUNCTION start_building_upgrade(p_building text) RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE
  p players := cf_me_for_update();
  b record;
  col text := lower(p_building) || '_level';
  lvl int;
  factor numeric;
  c_food bigint; c_timber bigint; c_stone bigint; c_gold bigint;
  secs int;
BEGIN
  b := cf_building_base(p_building);
  IF p.build_key IS NOT NULL THEN RAISE EXCEPTION 'A construction queue is already active.'; END IF;
  EXECUTE format('SELECT %I FROM players WHERE id = $1', col) INTO lvl USING p.id;
  IF lvl >= 25 THEN RAISE EXCEPTION 'Already at max level 25.'; END IF;
  IF p_building <> 'KEEP' AND lvl >= p.keep_level + 2 THEN
    RAISE EXCEPTION 'Upgrade your Keep first.';
  END IF;

  factor   := 1 + (lvl - 1) * 0.55;
  c_food   := round(b.food * factor);
  c_timber := round(b.timber * factor);
  c_stone  := round(b.stone * factor);
  c_gold   := round(b.gold * factor);
  IF p.food < c_food OR p.timber < c_timber OR p.stone < c_stone OR p.gold < c_gold THEN
    RAISE EXCEPTION 'Insufficient resources for upgrade.';
  END IF;
  secs := LEAST(GREATEST(round(b.dur * (1 + (lvl - 1) * 0.45)
                * (1 - cf_research_bonus(p.id, 'MASONRY') / 100))::int, 10), 180);

  UPDATE players SET
    food = food - c_food, timber = timber - c_timber, stone = stone - c_stone, gold = gold - c_gold,
    build_key = p_building,
    build_ends_at = now() + make_interval(secs => secs)
  WHERE id = p.id
  RETURNING * INTO p;
  RETURN p;
END $$;

CREATE OR REPLACE FUNCTION start_troop_training(p_troop text, p_qty int) RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE
  p players := cf_me_for_update();
  t record; u record;
  q int;
  blvl int; ulvl int;
  speed numeric;
  secs int;
BEGIN
  q := LEAST(GREATEST(coalesce(p_qty, 1), 1), cf_train_batch_cap(p.drill_level));
  t := cf_troop_base(p_troop);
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

-- Marches: alliance March tech plus the marching lord's Cartography research.
CREATE OR REPLACE FUNCTION cf_travel_seconds(x1 int, y1 int, x2 int, y2 int, p_alliance uuid) RETURNS int
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT LEAST(GREATEST(round(
    (10 + sqrt(power(x2 - x1, 2) + power(y2 - y1, 2)) / 14.0 * 0.45)
    * (1 - LEAST(cf_tech_level(p_alliance, 'MARCH') * 0.05 + coalesce(cf_research_bonus(auth.uid(), 'CARTOGRAPHY'), 0) / 100, 0.6)))::int, 8), 45)
$$;

-- ===== 22d: Weapon Forging, Siegecraft and Dragonlore strengthen your attacks =====
-- The app sends armies through these versions; they add your research bonus to the army's strength.

CREATE OR REPLACE FUNCTION cf_attack_bonus(p_player uuid, p_target_type text) RETURNS numeric
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT 1 + (cf_research_bonus(p_player, 'WEAPON_FORGING')
            + CASE WHEN p_target_type IN ('STRONGHOLD','LANDMARK','CAMP') THEN cf_research_bonus(p_player, 'SIEGECRAFT') ELSE 0 END
            + CASE WHEN p_target_type = 'DRAGON' THEN cf_research_bonus(p_player, 'DRAGONLORE') ELSE 0 END) / 100
$$;

CREATE OR REPLACE FUNCTION dispatch_march(p_type text, p_target_type text, p_target_id text,
  p_troops jsonb, p_from_camp boolean DEFAULT false) RETURNS uuid
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE v_id uuid;
BEGIN
  PERFORM cf_set_extra_troops(p_troops);
  v_id := dispatch_march(p_type, p_target_type, p_target_id, cf_tq(p_troops,'infantry'), cf_tq(p_troops,'cavalry'),
                         cf_tq(p_troops,'archers'), cf_tq(p_troops,'siege'), p_from_camp);
  IF p_type IN ('RAID','ATTACK') THEN
    UPDATE marches SET troop_power = round(troop_power * cf_attack_bonus(player_id, target_type)) WHERE id = v_id;
  END IF;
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
  v_new := round(v_old * cf_attack_bonus(auth.uid(), p_target_type));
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
  v_new := round(v_old * cf_attack_bonus(auth.uid(), v_tt));
  UPDATE rally_participants SET power = v_new WHERE rally_id = p_rally AND player_id = auth.uid();
  UPDATE rallies SET total_power = total_power + (v_new - v_old) WHERE id = p_rally;
END $$;

REVOKE ALL ON FUNCTION cf_attack_bonus(uuid, text) FROM PUBLIC, anon, authenticated;
