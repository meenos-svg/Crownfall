-- ===== 23a: the Watchtower building and the scout_reports table =====

ALTER TABLE players ADD COLUMN IF NOT EXISTS watchtower_level int NOT NULL DEFAULT 1 CHECK (watchtower_level BETWEEN 1 AND 25);

CREATE TABLE IF NOT EXISTS scout_reports (
  id           uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  scout_id     uuid REFERENCES players(id) ON DELETE CASCADE,
  scout_name   text NOT NULL,
  target_id    uuid REFERENCES players(id) ON DELETE CASCADE,
  target_name  text NOT NULL,
  intel_level  int  NOT NULL,
  report       jsonb NOT NULL DEFAULT '{}'::jsonb,
  created_at   timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS idx_scout_scout  ON scout_reports (scout_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_scout_target ON scout_reports (target_id, created_at DESC);
ALTER TABLE scout_reports ENABLE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS "read own scout reports" ON scout_reports;
-- the scout sees the report; the lord who was scouted sees it too (it's about their own castle)
CREATE POLICY "read own scout reports" ON scout_reports FOR SELECT TO authenticated
  USING (scout_id = auth.uid() OR target_id = auth.uid());
GRANT SELECT ON scout_reports TO authenticated;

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
       + NEW.drill_level + NEW.academy_level + NEW.watchtower_level) * 160
    + (NEW.farm_level + NEW.lumber_level + NEW.quarry_level + NEW.mint_level) * 110
    + NEW.infantry * 10 + NEW.cavalry * 16 + NEW.archers * 12 + NEW.siege * 30
    + NEW.pikemen * 11 + NEW.mages * 22
    + NEW.honor;
  RETURN NEW;
END $$;

UPDATE players SET watchtower_level = LEAST(keep_level, 25) WHERE is_bot;

-- ===== 23b: scouting another lord's castle =====
-- What a scout report shows depends on your Watchtower level:
--   1 lord, keep, power, alliance   3 rough resources    5 exact resources
--   7 rough army size               10 rough troops by type   13 exact troops
--   16 building levels              19 research levels   22 what they're building / training, hourglasses
-- A target whose Watchtower is higher than yours hides some of it: you lose 1 level of intel
-- for every 2 levels their tower is above yours.

CREATE OR REPLACE FUNCTION cf_rough(v bigint) RETURNS bigint
LANGUAGE sql IMMUTABLE AS $$
  SELECT CASE WHEN v < 100 THEN v ELSE round(v, -(length(v::text) - 2))::bigint END
$$;

CREATE OR REPLACE FUNCTION cf_scout_cost(p_keep int) RETURNS int
LANGUAGE sql IMMUTABLE AS $$ SELECT 25 * GREATEST(coalesce(p_keep, 1), 1) $$;

CREATE OR REPLACE FUNCTION scout_castle(p_target uuid) RETURNS uuid
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE
  p players := cf_me_for_update();
  t players;
  lv int; cost int; r jsonb; tr jsonb; tag text; rid uuid;
BEGIN
  SELECT * INTO t FROM players WHERE id = p_target;
  IF NOT FOUND THEN RAISE EXCEPTION 'That castle no longer exists.'; END IF;
  IF t.id = p.id THEN RAISE EXCEPTION 'You cannot scout your own castle.'; END IF;
  IF p.alliance_id IS NOT NULL AND t.alliance_id = p.alliance_id THEN
    RAISE EXCEPTION 'That lord is in your alliance.';
  END IF;
  IF t.shield_until IS NOT NULL AND t.shield_until > now() THEN
    RAISE EXCEPTION 'A Peace Shield hides that castle from your scouts.';
  END IF;
  cost := cf_scout_cost(t.keep_level);
  IF p.gold < cost THEN RAISE EXCEPTION 'Scouting costs % Gold.', cost; END IF;

  lv := GREATEST(1, p.watchtower_level - GREATEST(0, t.watchtower_level - p.watchtower_level) / 2);
  SELECT a.tag INTO tag FROM alliances a WHERE a.id = t.alliance_id;
  tr := cf_player_troops(t);

  r := jsonb_build_object('keep', t.keep_level, 'power', t.power, 'tag', coalesce(tag, ''),
                          'x', t.pos_x, 'y', t.pos_y, 'bot', t.is_bot);
  IF lv >= 3 THEN
    r := r || jsonb_build_object('exact_res', lv >= 5, 'res', jsonb_build_object(
      'food',   CASE WHEN lv >= 5 THEN t.food   ELSE cf_rough(t.food)   END,
      'timber', CASE WHEN lv >= 5 THEN t.timber ELSE cf_rough(t.timber) END,
      'stone',  CASE WHEN lv >= 5 THEN t.stone  ELSE cf_rough(t.stone)  END,
      'gold',   CASE WHEN lv >= 5 THEN t.gold   ELSE cf_rough(t.gold)   END));
  END IF;
  IF lv >= 7 THEN
    r := r || jsonb_build_object('army', CASE WHEN lv >= 13 THEN cf_unit_count(tr) ELSE cf_rough(cf_unit_count(tr)) END);
  END IF;
  IF lv >= 10 THEN
    r := r || jsonb_build_object('exact_troops', lv >= 13, 'troops',
      (SELECT jsonb_object_agg(k, CASE WHEN lv >= 13 THEN cf_tq(tr, k) ELSE cf_rough(cf_tq(tr, k)) END)
         FROM unnest(cf_troop_keys()) k));
  END IF;
  IF lv >= 16 THEN
    r := r || jsonb_build_object('buildings', jsonb_build_object(
      'KEEP', t.keep_level, 'BARRACKS', t.barracks_level, 'STABLES', t.stables_level, 'ARCHERY', t.archery_level,
      'SIEGE', t.siege_level, 'ALLIANCE_HALL', t.alliance_hall_level, 'DRILL', t.drill_level,
      'ACADEMY', t.academy_level, 'WATCHTOWER', t.watchtower_level, 'FARM', t.farm_level,
      'LUMBER', t.lumber_level, 'QUARRY', t.quarry_level, 'MINT', t.mint_level));
  END IF;
  IF lv >= 19 THEN r := r || jsonb_build_object('research', coalesce(t.research, '{}'::jsonb)); END IF;
  IF lv >= 22 THEN
    r := r || jsonb_build_object('activity', jsonb_build_object(
      'build', CASE WHEN t.build_ends_at > now() THEN t.build_key END,
      'train', CASE WHEN t.train_ends_at > now() THEN t.train_key END,
      'train_qty', CASE WHEN t.train_ends_at > now() THEN t.train_qty END,
      'research', CASE WHEN t.research_ends_at > now() THEN t.research_key END,
      'speedups', t.speedups));
  END IF;

  UPDATE players SET gold = gold - cost WHERE id = p.id;
  INSERT INTO scout_reports (scout_id, scout_name, target_id, target_name, intel_level, report)
  VALUES (p.id, p.username, t.id, t.username, lv, r) RETURNING id INTO rid;
  -- keep each lord's 30 newest reports
  DELETE FROM scout_reports WHERE scout_id = p.id AND id NOT IN
    (SELECT id FROM scout_reports WHERE scout_id = p.id ORDER BY created_at DESC LIMIT 30);
  RETURN rid;
END $$;

REVOKE ALL ON FUNCTION scout_castle(uuid) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION scout_castle(uuid) TO authenticated;
