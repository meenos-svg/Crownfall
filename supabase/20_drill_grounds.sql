-- ===== Crownfall part 20: Drill Grounds =====
-- A new military building. Each level lets you train 50 more troops per batch
-- (level 1 = 250 per batch, level 10 = 700, level 25 = 1,450).

ALTER TABLE players ADD COLUMN IF NOT EXISTS drill_level int NOT NULL DEFAULT 1 CHECK (drill_level BETWEEN 1 AND 25);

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
    WHEN 'FARM'          THEN food:=120; timber:=180; stone:=120; gold:=40;  dur:=12;
    WHEN 'LUMBER'        THEN food:=160; timber:=120; stone:=140; gold:=40;  dur:=12;
    WHEN 'QUARRY'        THEN food:=180; timber:=180; stone:=120; gold:=60;  dur:=14;
    WHEN 'MINT'          THEN food:=200; timber:=200; stone:=180; gold:=80;  dur:=16;
    ELSE RAISE EXCEPTION 'Unknown building %', p_key;
  END CASE;
END $$;

-- Most troops one training batch can hold.
CREATE OR REPLACE FUNCTION cf_train_batch_cap(p_drill_level int) RETURNS int
LANGUAGE sql IMMUTABLE AS $$ SELECT 200 + 50 * GREATEST(coalesce(p_drill_level, 1), 1) $$;

CREATE OR REPLACE FUNCTION cf_power_trigger() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
  NEW.power := NEW.keep_level * 450
    + (NEW.barracks_level + NEW.stables_level + NEW.archery_level + NEW.siege_level + NEW.alliance_hall_level
       + NEW.drill_level) * 160
    + (NEW.farm_level + NEW.lumber_level + NEW.quarry_level + NEW.mint_level) * 110
    + NEW.infantry * 10 + NEW.cavalry * 16 + NEW.archers * 12 + NEW.siege * 30
    + NEW.pikemen * 11 + NEW.mages * 22
    + NEW.honor;
  RETURN NEW;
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
  speed := GREATEST(1 - (blvl - 1) * 0.04, 0.45);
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

-- AI lords grow their Drill Grounds along with everything else.
UPDATE players SET drill_level = LEAST(keep_level + 1, 25) WHERE is_bot;
