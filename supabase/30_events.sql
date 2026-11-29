-- ===== 30a: weekly events with leaderboards (from Iron Crown) =====
-- A new event every week (Monday 00:00 UTC), rotating through four:
--   TRAIN   Call to Arms      1 point per troop you start training
--   BUILD   Master Builders   100 per building upgrade, 150 per research started
--   BLOOD   Blood and Glory   2 per enemy troop you defeat (attacking or defending), 200 per Campaign win
--   HARVEST Harvest Festival  1 per 100 resources collected
-- Three personal milestone chests per event, and a leaderboard of the week.

CREATE TABLE IF NOT EXISTS event_scores (
  event_id   text NOT NULL,
  player_id  uuid NOT NULL REFERENCES players(id) ON DELETE CASCADE,
  points     bigint NOT NULL DEFAULT 0,
  claimed    int NOT NULL DEFAULT 0,
  updated_at timestamptz NOT NULL DEFAULT now(),
  PRIMARY KEY (event_id, player_id)
);
CREATE INDEX IF NOT EXISTS idx_event_scores_top ON event_scores (event_id, points DESC);
ALTER TABLE event_scores ENABLE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS "event scores are public" ON event_scores;
CREATE POLICY "event scores are public" ON event_scores FOR SELECT TO authenticated USING (true);
GRANT SELECT ON event_scores TO authenticated;

CREATE OR REPLACE FUNCTION cf_event_id() RETURNS text
LANGUAGE sql STABLE AS $$ SELECT to_char(now() AT TIME ZONE 'UTC', 'IYYY-"W"IW') $$;

CREATE OR REPLACE FUNCTION cf_event_kind() RETURNS text
LANGUAGE sql STABLE AS $$
  SELECT (ARRAY['TRAIN','BUILD','BLOOD','HARVEST'])[1 + (extract(week FROM now() AT TIME ZONE 'UTC')::int % 4)]
$$;

CREATE OR REPLACE FUNCTION cf_event_ends_at() RETURNS timestamptz
LANGUAGE sql STABLE AS $$ SELECT (date_trunc('week', now() AT TIME ZONE 'UTC') + interval '7 days') AT TIME ZONE 'UTC' $$;

-- Milestone points for chest 1..3 of an event kind.
CREATE OR REPLACE FUNCTION cf_event_milestone(p_kind text, p_n int) RETURNS bigint
LANGUAGE sql IMMUTABLE AS $$
  SELECT (CASE p_kind WHEN 'TRAIN' THEN ARRAY[500,2000,6000] WHEN 'BUILD' THEN ARRAY[1000,3000,8000]
                      ELSE ARRAY[1000,5000,15000] END)[p_n]::bigint
$$;

-- Adds points if this week's event is of that kind.
CREATE OR REPLACE FUNCTION cf_event_add(p_player uuid, p_kind text, p_points bigint) RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
BEGIN
  IF p_player IS NULL OR coalesce(p_points, 0) <= 0 OR p_kind <> cf_event_kind() THEN RETURN; END IF;
  IF (SELECT is_bot FROM players WHERE id = p_player) THEN RETURN; END IF;
  INSERT INTO event_scores (event_id, player_id, points) VALUES (cf_event_id(), p_player, p_points)
  ON CONFLICT (event_id, player_id) DO UPDATE SET points = event_scores.points + EXCLUDED.points, updated_at = now();
END $$;
REVOKE ALL ON FUNCTION cf_event_add(uuid, text, bigint) FROM PUBLIC, anon, authenticated;

-- Daily quest tracking, now also feeding the weekly event.
CREATE OR REPLACE FUNCTION cf_daily_track() RETURNS trigger
LANGUAGE plpgsql AS $$
DECLARE pr jsonb; gained bigint;
BEGIN
  IF NEW.is_bot THEN RETURN NEW; END IF;
  IF NEW.daily_day IS DISTINCT FROM cf_today() THEN
    NEW.daily_day := cf_today(); NEW.daily_progress := '{}'::jsonb; NEW.daily_claimed := '[]'::jsonb;
  END IF;
  pr := NEW.daily_progress;
  IF NEW.harvest_food_at > OLD.harvest_food_at OR NEW.harvest_timber_at > OLD.harvest_timber_at
     OR NEW.harvest_stone_at > OLD.harvest_stone_at OR NEW.harvest_gold_at > OLD.harvest_gold_at THEN
    pr := pr || jsonb_build_object('COLLECT', coalesce((pr->>'COLLECT')::int, 0) + 1);
    gained := GREATEST(NEW.food - OLD.food, 0) + GREATEST(NEW.timber - OLD.timber, 0)
            + GREATEST(NEW.stone - OLD.stone, 0) + GREATEST(NEW.gold - OLD.gold, 0);
    PERFORM cf_event_add(NEW.id, 'HARVEST', gained / 100);
  END IF;
  IF OLD.build_key IS NULL AND NEW.build_key IS NOT NULL THEN
    pr := pr || jsonb_build_object('BUILD', coalesce((pr->>'BUILD')::int, 0) + 1);
    PERFORM cf_event_add(NEW.id, 'BUILD', 100);
  END IF;
  IF OLD.train_key IS NULL AND NEW.train_key IS NOT NULL THEN
    pr := pr || jsonb_build_object('TRAIN', coalesce((pr->>'TRAIN')::int, 0) + coalesce(NEW.train_qty, 0));
    PERFORM cf_event_add(NEW.id, 'TRAIN', coalesce(NEW.train_qty, 0));
  END IF;
  IF OLD.research_key IS NULL AND NEW.research_key IS NOT NULL THEN
    pr := pr || jsonb_build_object('RESEARCH', coalesce((pr->>'RESEARCH')::int, 0) + 1);
    PERFORM cf_event_add(NEW.id, 'BUILD', 150);
  END IF;
  NEW.daily_progress := pr;
  RETURN NEW;
END $$;

-- Battles feed Blood and Glory.
CREATE OR REPLACE FUNCTION cf_event_on_battle() RETURNS trigger
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
BEGIN
  IF NEW.battle_type = 'CAMPAIGN' THEN
    IF NEW.victory THEN PERFORM cf_event_add(NEW.attacker_id, 'BLOOD', 200); END IF;
  ELSIF NEW.battle_type IN ('RAID','ATTACK','RALLY','SIEGE') THEN
    PERFORM cf_event_add(NEW.attacker_id, 'BLOOD', NEW.defender_losses * 2);
    PERFORM cf_event_add(NEW.defender_id, 'BLOOD', NEW.attacker_losses * 2);
  END IF;
  RETURN NEW;
END $$;
DROP TRIGGER IF EXISTS trg_battle_event ON battle_logs;
CREATE TRIGGER trg_battle_event AFTER INSERT ON battle_logs FOR EACH ROW EXECUTE FUNCTION cf_event_on_battle();

-- ===== 30b: event status, leaderboard and milestone chests =====

CREATE OR REPLACE FUNCTION event_status() RETURNS jsonb
LANGUAGE plpgsql STABLE SECURITY DEFINER SET search_path = public AS $$
DECLARE me uuid := auth.uid(); s event_scores; v_rank bigint;
BEGIN
  SELECT * INTO s FROM event_scores WHERE event_id = cf_event_id() AND player_id = me;
  SELECT count(*) + 1 INTO v_rank FROM event_scores WHERE event_id = cf_event_id() AND points > coalesce(s.points, 0);
  RETURN jsonb_build_object(
    'event_id', cf_event_id(), 'kind', cf_event_kind(), 'ends_at', cf_event_ends_at(),
    'points', coalesce(s.points, 0), 'claimed', coalesce(s.claimed, 0),
    'rank', CASE WHEN coalesce(s.points, 0) > 0 THEN v_rank END,
    'top', coalesce((SELECT jsonb_agg(jsonb_build_object('name', p.username, 'points', e.points, 'me', e.player_id = me) ORDER BY e.points DESC)
                       FROM (SELECT * FROM event_scores WHERE event_id = cf_event_id() ORDER BY points DESC LIMIT 20) e
                       JOIN players p ON p.id = e.player_id), '[]'::jsonb));
END $$;

-- Chest n pays: 1) 2 hourglasses + 2,000 gold  2) 4 + 6,000  3) 8 + 15,000 + 200 honor.
CREATE OR REPLACE FUNCTION claim_event_chest() RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE p players := cf_me_for_update(); s event_scores; n int;
BEGIN
  SELECT * INTO s FROM event_scores WHERE event_id = cf_event_id() AND player_id = p.id FOR UPDATE;
  IF NOT FOUND THEN RAISE EXCEPTION 'Earn event points to open the first chest.'; END IF;
  n := s.claimed + 1;
  IF n > 3 THEN RAISE EXCEPTION 'You opened every chest this week.'; END IF;
  IF s.points < cf_event_milestone(cf_event_kind(), n) THEN
    RAISE EXCEPTION 'Chest % needs % points.', n, cf_event_milestone(cf_event_kind(), n);
  END IF;
  UPDATE event_scores SET claimed = n WHERE event_id = s.event_id AND player_id = p.id;
  UPDATE players SET
    speedups = speedups + (ARRAY[2,4,8])[n],
    gold = LEAST(gold + (ARRAY[2000,6000,15000])[n], 999999999),
    honor = honor + CASE WHEN n = 3 THEN 200 ELSE 0 END
  WHERE id = p.id RETURNING * INTO p;
  RETURN p;
END $$;

REVOKE ALL ON FUNCTION event_status(), claim_event_chest() FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION event_status(), claim_event_chest() TO authenticated;
