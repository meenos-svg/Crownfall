-- Part 118: the Event Center calendar. Run after part 117.
-- One read for the app: every scheduled event's windows that touch the next p_days days,
-- worked out from the same schedule functions the events themselves use.
--   RISE    Rise of the Citadel: your first 7 days
--   DUEL    Kingdom / Alliance Duel: Monday 00:00 -> Sunday 00:00 UTC (6 days)
--   WYRM    Ancient Wyrm: Friday 20:00 New York, 24 h
--   THRONE  Sovereign Throne War: Saturday 18:00 UTC every 2 weeks from server day 21, 6 h
--   ARENA   Hero Arena week: Monday 00:00 UTC to the next (weekly prize at the turn)
--   DRAGON  Red Dragon and CAMPAIGN: always on (no windows)

CREATE OR REPLACE FUNCTION event_calendar(p_days int DEFAULT 14) RETURNS jsonb
LANGUAGE plpgsql STABLE SECURITY DEFINER SET search_path = public AS $$
DECLARE p players; lo timestamptz := now() - interval '2 days'; hi timestamptz := now() + make_interval(days => LEAST(GREATEST(coalesce(p_days, 14), 1), 31));
        out jsonb := '[]'::jsonb; w jsonb; t timestamptz; s timestamptz; e timestamptz; wk timestamptz; i int;
BEGIN
  SELECT * INTO p FROM players WHERE id = auth.uid();

  -- Rise of the Citadel (only while it can still be seen)
  IF p.id IS NOT NULL AND p.created_at + interval '7 days' > lo THEN
    out := out || jsonb_build_array(jsonb_build_object('key', 'RISE', 'windows',
      jsonb_build_array(jsonb_build_object('starts', p.created_at, 'ends', p.created_at + interval '7 days'))));
  END IF;

  -- the Duel and the Arena week, Monday to Monday (UTC)
  wk := date_trunc('week', lo AT TIME ZONE 'UTC') AT TIME ZONE 'UTC';
  w := '[]'::jsonb;
  FOR i IN 0..6 LOOP
    s := wk + make_interval(days => 7 * i);
    EXIT WHEN s > hi;
    w := w || jsonb_build_array(jsonb_build_object('starts', s, 'ends', s + interval '6 days'));
  END LOOP;
  out := out || jsonb_build_array(jsonb_build_object('key', 'DUEL', 'windows', w));
  w := '[]'::jsonb;
  FOR i IN 0..6 LOOP
    s := wk + make_interval(days => 7 * i);
    EXIT WHEN s > hi;
    w := w || jsonb_build_array(jsonb_build_object('starts', s, 'ends', s + interval '7 days'));
  END LOOP;
  out := out || jsonb_build_array(jsonb_build_object('key', 'ARENA', 'windows', w));

  -- the Ancient Wyrm
  w := '[]'::jsonb; t := lo;
  FOR i IN 1..8 LOOP
    SELECT x.starts, x.ends INTO s, e FROM cf_wyrm_window(t) x;
    EXIT WHEN s > hi;
    w := w || jsonb_build_array(jsonb_build_object('starts', s, 'ends', e));
    t := e + interval '1 second';
  END LOOP;
  out := out || jsonb_build_array(jsonb_build_object('key', 'WYRM', 'windows', w));

  -- the Throne War in my realm
  IF p.home_realm_id IS NOT NULL THEN
    w := '[]'::jsonb; t := lo;
    FOR i IN 1..6 LOOP
      s := cf_next_throne_war(p.home_realm_id, t);
      EXIT WHEN s IS NULL OR s > hi;
      w := w || jsonb_build_array(jsonb_build_object('starts', s, 'ends', s + interval '6 hours'));
      t := s + interval '6 hours 1 second';
    END LOOP;
    out := out || jsonb_build_array(jsonb_build_object('key', 'THRONE', 'windows', w));
  END IF;

  out := out || jsonb_build_array(jsonb_build_object('key', 'DRAGON', 'windows', '[]'::jsonb, 'always', true),
                                  jsonb_build_object('key', 'CAMPAIGN', 'windows', '[]'::jsonb, 'always', true));
  RETURN jsonb_build_object('now', now(), 'events', out);
END $$;
REVOKE ALL ON FUNCTION event_calendar(int) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION event_calendar(int) TO authenticated;
