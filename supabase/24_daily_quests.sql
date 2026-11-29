-- ===== 24a: daily quests: columns, quest list, progress tracking =====
-- Days roll over at midnight UTC (7 PM New York time).

ALTER TABLE players ADD COLUMN IF NOT EXISTS daily_day        date;
ALTER TABLE players ADD COLUMN IF NOT EXISTS daily_progress   jsonb NOT NULL DEFAULT '{}'::jsonb;
ALTER TABLE players ADD COLUMN IF NOT EXISTS daily_claimed    jsonb NOT NULL DEFAULT '[]'::jsonb;
ALTER TABLE players ADD COLUMN IF NOT EXISTS login_streak     int   NOT NULL DEFAULT 0;
ALTER TABLE players ADD COLUMN IF NOT EXISTS login_claimed_on date;

CREATE OR REPLACE FUNCTION cf_today() RETURNS date
LANGUAGE sql STABLE AS $$ SELECT (now() AT TIME ZONE 'UTC')::date $$;

-- The quest list. Resource rewards grow with the Keep: x (1 + keep/10). Hourglasses don't.
CREATE OR REPLACE FUNCTION cf_daily_quest(p_key text,
  OUT target int, OUT food int, OUT timber int, OUT stone int, OUT gold int, OUT hourglasses int, OUT honor int)
LANGUAGE plpgsql IMMUTABLE AS $$
BEGIN
  food := 0; timber := 0; stone := 0; gold := 0; hourglasses := 0; honor := 5;
  CASE p_key
    WHEN 'COLLECT'  THEN target := 3;   food := 1500; timber := 1500;
    WHEN 'BUILD'    THEN target := 2;   stone := 1500; gold := 800;
    WHEN 'TRAIN'    THEN target := 200; food := 2000; timber := 1000;
    WHEN 'RESEARCH' THEN target := 1;   hourglasses := 1;
    WHEN 'MARCH'    THEN target := 2;   gold := 1000;
    WHEN 'SCOUT'    THEN target := 1;   gold := 600;
    WHEN 'CHAT'     THEN target := 1;   food := 500; timber := 500;
    ELSE RAISE EXCEPTION 'Unknown quest %', p_key;
  END CASE;
END $$;

CREATE OR REPLACE FUNCTION cf_daily_keys() RETURNS text[]
LANGUAGE sql IMMUTABLE AS $$ SELECT ARRAY['COLLECT','BUILD','TRAIN','RESEARCH','MARCH','SCOUT','CHAT'] $$;

-- Adds progress from another table's trigger (marches, scouts, chat).
CREATE OR REPLACE FUNCTION cf_daily_bump(p_player uuid, p_key text, p_n int DEFAULT 1) RETURNS void
LANGUAGE sql SECURITY DEFINER SET search_path = public AS $$
  UPDATE players SET
    daily_claimed  = CASE WHEN daily_day = cf_today() THEN daily_claimed ELSE '[]'::jsonb END,
    daily_progress = (CASE WHEN daily_day = cf_today() THEN daily_progress ELSE '{}'::jsonb END)
                     || jsonb_build_object(p_key,
                          coalesce((CASE WHEN daily_day = cf_today() THEN daily_progress ->> p_key END)::int, 0) + p_n),
    daily_day      = cf_today()
  WHERE id = p_player AND NOT is_bot;
$$;
REVOKE ALL ON FUNCTION cf_daily_bump(uuid, text, int) FROM PUBLIC, anon, authenticated;

-- Spots collecting, building, training and research as the player row changes.
CREATE OR REPLACE FUNCTION cf_daily_track() RETURNS trigger
LANGUAGE plpgsql AS $$
DECLARE pr jsonb;
BEGIN
  IF NEW.is_bot THEN RETURN NEW; END IF;
  IF NEW.daily_day IS DISTINCT FROM cf_today() THEN
    NEW.daily_day := cf_today(); NEW.daily_progress := '{}'::jsonb; NEW.daily_claimed := '[]'::jsonb;
  END IF;
  pr := NEW.daily_progress;
  IF NEW.harvest_food_at > OLD.harvest_food_at OR NEW.harvest_timber_at > OLD.harvest_timber_at
     OR NEW.harvest_stone_at > OLD.harvest_stone_at OR NEW.harvest_gold_at > OLD.harvest_gold_at THEN
    pr := pr || jsonb_build_object('COLLECT', coalesce((pr->>'COLLECT')::int, 0) + 1);
  END IF;
  IF OLD.build_key IS NULL AND NEW.build_key IS NOT NULL THEN
    pr := pr || jsonb_build_object('BUILD', coalesce((pr->>'BUILD')::int, 0) + 1);
  END IF;
  IF OLD.train_key IS NULL AND NEW.train_key IS NOT NULL THEN
    pr := pr || jsonb_build_object('TRAIN', coalesce((pr->>'TRAIN')::int, 0) + coalesce(NEW.train_qty, 0));
  END IF;
  IF OLD.research_key IS NULL AND NEW.research_key IS NOT NULL THEN
    pr := pr || jsonb_build_object('RESEARCH', coalesce((pr->>'RESEARCH')::int, 0) + 1);
  END IF;
  NEW.daily_progress := pr;
  RETURN NEW;
END $$;
DROP TRIGGER IF EXISTS trg_players_daily ON players;
CREATE TRIGGER trg_players_daily BEFORE UPDATE ON players FOR EACH ROW EXECUTE FUNCTION cf_daily_track();

CREATE OR REPLACE FUNCTION cf_daily_on_march() RETURNS trigger
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
BEGIN PERFORM cf_daily_bump(NEW.player_id, 'MARCH'); RETURN NEW; END $$;
DROP TRIGGER IF EXISTS trg_marches_daily ON marches;
CREATE TRIGGER trg_marches_daily AFTER INSERT ON marches FOR EACH ROW EXECUTE FUNCTION cf_daily_on_march();

CREATE OR REPLACE FUNCTION cf_daily_on_scout() RETURNS trigger
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
BEGIN PERFORM cf_daily_bump(NEW.scout_id, 'SCOUT'); RETURN NEW; END $$;
DROP TRIGGER IF EXISTS trg_scout_daily ON scout_reports;
CREATE TRIGGER trg_scout_daily AFTER INSERT ON scout_reports FOR EACH ROW EXECUTE FUNCTION cf_daily_on_scout();

CREATE OR REPLACE FUNCTION cf_daily_on_chat() RETURNS trigger
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
BEGIN
  IF NEW.sender_id IS NOT NULL AND NEW.message_type = 'CHAT' THEN PERFORM cf_daily_bump(NEW.sender_id, 'CHAT'); END IF;
  RETURN NEW;
END $$;
DROP TRIGGER IF EXISTS trg_chat_daily ON alliance_messages;
CREATE TRIGGER trg_chat_daily AFTER INSERT ON alliance_messages FOR EACH ROW EXECUTE FUNCTION cf_daily_on_chat();

-- ===== 24b: claiming daily quests, the daily chest and the 7-day login calendar =====

CREATE OR REPLACE FUNCTION claim_daily_quest(p_key text) RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE
  p players := cf_me_for_update();
  q record; m numeric;
BEGIN
  IF NOT (p_key = ANY (cf_daily_keys())) THEN RAISE EXCEPTION 'Unknown quest %', p_key; END IF;
  IF p.daily_day IS DISTINCT FROM cf_today() THEN RAISE EXCEPTION 'That quest is not finished yet.'; END IF;
  IF p.daily_claimed ? p_key THEN RAISE EXCEPTION 'Already claimed today.'; END IF;
  q := cf_daily_quest(p_key);
  IF coalesce((p.daily_progress ->> p_key)::int, 0) < q.target THEN RAISE EXCEPTION 'That quest is not finished yet.'; END IF;
  m := 1 + p.keep_level / 10.0;
  UPDATE players SET
    food   = LEAST(food   + round(q.food   * m)::bigint, 999999999),
    timber = LEAST(timber + round(q.timber * m)::bigint, 999999999),
    stone  = LEAST(stone  + round(q.stone  * m)::bigint, 999999999),
    gold   = LEAST(gold   + round(q.gold   * m)::bigint, 999999999),
    speedups = speedups + q.hourglasses,
    honor  = honor + q.honor,
    daily_claimed = daily_claimed || to_jsonb(p_key)
  WHERE id = p.id RETURNING * INTO p;
  RETURN p;
END $$;

-- The chest opens once 5 of today's quests have been claimed.
CREATE OR REPLACE FUNCTION claim_daily_chest() RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE p players := cf_me_for_update(); m numeric;
BEGIN
  IF p.daily_day IS DISTINCT FROM cf_today() OR jsonb_array_length(p.daily_claimed) - (CASE WHEN p.daily_claimed ? 'CHEST' THEN 1 ELSE 0 END) < 5 THEN
    RAISE EXCEPTION 'Claim 5 daily quests to open the chest.';
  END IF;
  IF p.daily_claimed ? 'CHEST' THEN RAISE EXCEPTION 'You already opened today''s chest.'; END IF;
  m := 1 + p.keep_level / 10.0;
  UPDATE players SET
    gold = LEAST(gold + round(2000 * m)::bigint, 999999999),
    speedups = speedups + 3,
    honor = honor + 50,
    daily_claimed = daily_claimed || '"CHEST"'::jsonb
  WHERE id = p.id RETURNING * INTO p;
  RETURN p;
END $$;

-- Day 1..7 of the login calendar. Missing a day starts again at day 1; after day 7 it loops.
CREATE OR REPLACE FUNCTION cf_login_reward(p_day int,
  OUT food int, OUT timber int, OUT stone int, OUT gold int, OUT hourglasses int, OUT honor int)
LANGUAGE plpgsql IMMUTABLE AS $$
BEGIN
  food := 0; timber := 0; stone := 0; gold := 0; hourglasses := 0; honor := 0;
  CASE p_day
    WHEN 1 THEN food := 2000; timber := 2000;
    WHEN 2 THEN stone := 2000; gold := 1000;
    WHEN 3 THEN hourglasses := 2;
    WHEN 4 THEN food := 4000; timber := 4000; stone := 3000;
    WHEN 5 THEN gold := 3000;
    WHEN 6 THEN hourglasses := 3;
    ELSE        gold := 5000; hourglasses := 5; honor := 100;
  END CASE;
END $$;

CREATE OR REPLACE FUNCTION claim_login_reward() RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE p players := cf_me_for_update(); d int; r record;
BEGIN
  IF p.login_claimed_on = cf_today() THEN RAISE EXCEPTION 'Come back tomorrow for the next reward.'; END IF;
  d := CASE WHEN p.login_claimed_on = cf_today() - 1 THEN p.login_streak % 7 + 1 ELSE 1 END;
  r := cf_login_reward(d);
  UPDATE players SET
    food   = LEAST(food   + r.food,   999999999),
    timber = LEAST(timber + r.timber, 999999999),
    stone  = LEAST(stone  + r.stone,  999999999),
    gold   = LEAST(gold   + r.gold,   999999999),
    speedups = speedups + r.hourglasses,
    honor  = honor + r.honor,
    login_streak = d,
    login_claimed_on = cf_today()
  WHERE id = p.id RETURNING * INTO p;
  RETURN p;
END $$;

REVOKE ALL ON FUNCTION claim_daily_quest(text), claim_daily_chest(), claim_login_reward() FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION claim_daily_quest(text), claim_daily_chest(), claim_login_reward() TO authenticated;
