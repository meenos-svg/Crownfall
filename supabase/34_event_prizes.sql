-- ===== 34a: weekly event leaderboard prizes =====
-- After each week ends the server pays the top 10 once:
--   #1 20 hourglasses + 50,000 gold + 500 honor   #2 15 + 35,000 + 350   #3 10 + 25,000 + 250   #4-10 5 + 10,000 + 100
-- Final ranks and prizes stay on the scoreboard so the app can show last week's results.

ALTER TABLE event_scores ADD COLUMN IF NOT EXISTS final_rank int;
CREATE TABLE IF NOT EXISTS event_payouts (event_id text PRIMARY KEY, paid_at timestamptz NOT NULL DEFAULT now());
ALTER TABLE event_payouts ENABLE ROW LEVEL SECURITY;

CREATE OR REPLACE FUNCTION cf_event_prize(p_rank int, OUT hourglasses int, OUT gold int, OUT honor int)
LANGUAGE sql IMMUTABLE AS $$
  SELECT CASE p_rank WHEN 1 THEN 20 WHEN 2 THEN 15 WHEN 3 THEN 10 ELSE 5 END,
         CASE p_rank WHEN 1 THEN 50000 WHEN 2 THEN 35000 WHEN 3 THEN 25000 ELSE 10000 END,
         CASE p_rank WHEN 1 THEN 500 WHEN 2 THEN 350 WHEN 3 THEN 250 ELSE 100 END
$$;

CREATE OR REPLACE FUNCTION cf_last_event_id() RETURNS text
LANGUAGE sql STABLE AS $$ SELECT to_char((now() - interval '7 days') AT TIME ZONE 'UTC', 'IYYY-"W"IW') $$;

-- Pays last week's event once. Safe to run any number of times.
CREATE OR REPLACE FUNCTION cf_pay_event_prizes() RETURNS int
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE ev text := cf_last_event_id(); r record; pz record; n int := 0;
BEGIN
  INSERT INTO event_payouts (event_id) VALUES (ev) ON CONFLICT DO NOTHING;
  IF NOT FOUND THEN RETURN 0; END IF;     -- already paid
  FOR r IN SELECT player_id, row_number() OVER (ORDER BY points DESC, updated_at) AS rk
             FROM event_scores WHERE event_id = ev AND points > 0 ORDER BY points DESC, updated_at LIMIT 10 LOOP
    pz := cf_event_prize(r.rk::int);
    UPDATE event_scores SET final_rank = r.rk WHERE event_id = ev AND player_id = r.player_id;
    UPDATE players SET speedups = speedups + pz.hourglasses, gold = LEAST(gold + pz.gold, 999999999), honor = honor + pz.honor
     WHERE id = r.player_id;
    n := n + 1;
  END LOOP;
  RETURN n;
END $$;
REVOKE ALL ON FUNCTION cf_pay_event_prizes() FROM PUBLIC, anon, authenticated;

DO $$
BEGIN
  BEGIN PERFORM cron.unschedule('crownfall-event-prizes'); EXCEPTION WHEN OTHERS THEN NULL; END;
  PERFORM cron.schedule('crownfall-event-prizes', '*/10 * * * *', 'SELECT cf_pay_event_prizes()');
EXCEPTION WHEN OTHERS THEN RAISE NOTICE 'pg_cron not available: run SELECT cf_pay_event_prizes() by hand each week';
END $$;

-- ===== 34b: event status now includes last week's results =====

CREATE OR REPLACE FUNCTION event_status() RETURNS jsonb
LANGUAGE plpgsql STABLE SECURITY DEFINER SET search_path = public AS $$
DECLARE me uuid := auth.uid(); s event_scores; v_rank bigint; last text := cf_last_event_id(); mine event_scores;
BEGIN
  SELECT * INTO s FROM event_scores WHERE event_id = cf_event_id() AND player_id = me;
  SELECT count(*) + 1 INTO v_rank FROM event_scores WHERE event_id = cf_event_id() AND points > coalesce(s.points, 0);
  SELECT * INTO mine FROM event_scores WHERE event_id = last AND player_id = me;
  RETURN jsonb_build_object(
    'event_id', cf_event_id(), 'kind', cf_event_kind(), 'ends_at', cf_event_ends_at(),
    'points', coalesce(s.points, 0), 'claimed', coalesce(s.claimed, 0),
    'rank', CASE WHEN coalesce(s.points, 0) > 0 THEN v_rank END,
    'top', coalesce((SELECT jsonb_agg(jsonb_build_object('name', p.username, 'points', e.points, 'me', e.player_id = me) ORDER BY e.points DESC)
                       FROM (SELECT * FROM event_scores WHERE event_id = cf_event_id() ORDER BY points DESC LIMIT 20) e
                       JOIN players p ON p.id = e.player_id), '[]'::jsonb),
    'last_paid', EXISTS (SELECT 1 FROM event_payouts WHERE event_id = last),
    'last_top', coalesce((SELECT jsonb_agg(jsonb_build_object('name', p.username, 'points', e.points, 'me', e.player_id = me) ORDER BY e.final_rank)
                       FROM event_scores e JOIN players p ON p.id = e.player_id
                      WHERE e.event_id = last AND e.final_rank IS NOT NULL AND e.final_rank <= 3), '[]'::jsonb),
    'last_rank', mine.final_rank);
END $$;
