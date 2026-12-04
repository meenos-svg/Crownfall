-- Part 130: every troop building trains at the same time (testers: "should be able to train all
-- troop types together, not just one"). One queue per troop type, kept in players.train_queues:
--   {"CAVALRY": {"q": 500, "t": 4, "e": "<ends at>"}, "SIEGE": {...}}
-- The old single queue (train_key / train_qty / train_tier / train_ends_at) is moved over and no
-- longer used. Quests, events and the Duel count training from the queues (trigger below).

ALTER TABLE players ADD COLUMN IF NOT EXISTS train_queues jsonb NOT NULL DEFAULT '{}'::jsonb;

-- what's training now moves into the queues (keeps its finish time)
UPDATE players
   SET train_queues = jsonb_build_object(upper(train_key), jsonb_build_object(
         'q', train_qty, 't', coalesce(train_tier, cf_troop_tier(troop_tiers, lower(train_key))),
         'e', train_ends_at)),
       train_key = NULL, train_qty = NULL, train_tier = NULL, train_ends_at = NULL
 WHERE train_key IS NOT NULL;

CREATE OR REPLACE FUNCTION start_troop_training(p_troop text, p_qty integer, p_tier integer DEFAULT NULL)
RETURNS players LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE
  p players := cf_me_for_update(); k text := lower(coalesce(p_troop, '')); b record; u record; s record;
  q int; blvl int; ulvl int; speed numeric; secs int; tr int; top int;
BEGIN
  IF k = 'pikemen' THEN RAISE EXCEPTION 'Pikemen have joined the Infantry.'; END IF;
  IF NOT (k = ANY (cf_troop_keys())) THEN RAISE EXCEPTION 'Unknown troop type %', p_troop; END IF;
  top := cf_troop_tier(p.troop_tiers, k);
  tr := coalesce(p_tier, top);
  IF tr < 1 OR tr > top THEN
    RAISE EXCEPTION 'Tier % % is not unlocked yet. Unlock it in the Academy.', tr, initcap(k);
  END IF;
  q := LEAST(GREATEST(coalesce(p_qty, 1), 1), cf_batch_cap(p, k));
  b := cf_troop_base(k);
  s := cf_troop_stats(k, tr);
  u := cf_troop_unlock(k);
  EXECUTE format('SELECT %I FROM players WHERE id = $1', lower(u.building) || '_level') INTO ulvl USING p.id;
  IF ulvl < u.min_level THEN
    RAISE EXCEPTION '% need the % at level %.', s.name, initcap(replace(lower(u.building), '_', ' ')), u.min_level;
  END IF;
  -- one queue per building: only this building has to be free
  IF p.train_queues ? upper(k) OR upper(coalesce(p.train_key, '')) = upper(k) THEN
    RAISE EXCEPTION 'This building is already training. Speed it up or wait for it to finish.';
  END IF;
  IF p.food < s.food * q OR p.timber < s.timber * q OR p.stone < s.stone * q OR p.gold < s.gold * q THEN
    RAISE EXCEPTION 'Insufficient resources to train % troops.', q;
  END IF;
  EXECUTE format('SELECT %I FROM players WHERE id = $1', lower(b.building) || '_level') INTO blvl USING p.id;
  speed := 1 + (blvl + GREATEST(cf_research_bonus(p.id, 'DRILL_DOCTRINE'), 0)) / 100.0;
  secs := GREATEST(ceil(q * s.secs / speed)::int, 1);
  UPDATE players SET
      food = food - s.food * q, timber = timber - s.timber * q, stone = stone - s.stone * q, gold = gold - s.gold * q,
      train_queues = train_queues || jsonb_build_object(upper(k),
        jsonb_build_object('q', q, 't', tr, 'e', now() + make_interval(secs => secs)))
    WHERE id = p.id RETURNING * INTO p;
  RETURN p;
END $$;

-- Finish (or speed up) one building's training. With no troop given: the queue that ends first.
DROP FUNCTION IF EXISTS complete_troop_training(boolean);
CREATE OR REPLACE FUNCTION complete_troop_training(p_use_speedup boolean DEFAULT false, p_troop text DEFAULT NULL)
RETURNS players LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE p players := cf_me_for_update(); cut int; k text; n bigint; v jsonb; ends timestamptz;
BEGIN
  IF p_troop IS NOT NULL THEN k := upper(p_troop);
  ELSE SELECT key INTO k FROM jsonb_each(p.train_queues) ORDER BY (value->>'e')::timestamptz LIMIT 1;
  END IF;
  v := p.train_queues -> k;
  IF v IS NULL THEN RAISE EXCEPTION 'No active training queue.'; END IF;
  ends := (v->>'e')::timestamptz;
  IF ends <= now() + interval '2 seconds' THEN
    NULL;
  ELSIF p_use_speedup THEN
    cut := cf_use_speedups(p.id, extract(epoch FROM ends - now()), 'TRAIN');
    IF cut = 0 THEN RAISE EXCEPTION 'No speed-ups left. Hunt monsters and join rally bosses to earn more.'; END IF;
    ends := ends - make_interval(secs => cut);
    IF cf_duel_day() <= 6 THEN PERFORM cf_duel_add(p.id, 'SPEED_TRAIN', cut / 60.0); END IF;
    UPDATE players SET train_queues = jsonb_set(train_queues, ARRAY[k, 'e'], to_jsonb(ends))
     WHERE id = p.id RETURNING * INTO p;
    IF ends > now() + interval '2 seconds' THEN RETURN p; END IF;
  ELSE
    RAISE EXCEPTION 'Training is not finished yet.';
  END IF;

  SELECT * INTO p FROM players WHERE id = p.id;
  n := LEAST((v->>'q')::bigint, GREATEST(9999999 - cf_tq(cf_player_troops(p), lower(k)), 0));
  UPDATE players SET
      troop_stacks = cf_stack_add(cf_stacks_fit(troop_stacks, cf_player_troops(players), troop_tiers), lower(k),
                                  coalesce((v->>'t')::int, cf_troop_tier(troop_tiers, lower(k))), n),
      train_queues = train_queues - k
    WHERE id = p.id RETURNING * INTO p;
  RETURN p;
END $$;
REVOKE ALL ON FUNCTION complete_troop_training(boolean, text) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION complete_troop_training(boolean, text) TO authenticated;
GRANT EXECUTE ON FUNCTION start_troop_training(text, integer, integer) TO authenticated;

-- Quests, events, lifetime stats and the Duel: count each queue when it starts.
-- Runs after the other BEFORE triggers (name). Duel speed-up points are added in complete_troop_training.
CREATE OR REPLACE FUNCTION cf_train_queue_track() RETURNS trigger
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE k text; v jsonb; q bigint; tr int; duel boolean;
BEGIN
  IF NEW.is_bot OR NEW.train_queues IS NOT DISTINCT FROM OLD.train_queues THEN RETURN NEW; END IF;
  duel := cf_duel_day() <= 6;
  FOR k, v IN SELECT * FROM jsonb_each(NEW.train_queues) LOOP
    IF NOT (OLD.train_queues ? k) THEN
      q := coalesce((v->>'q')::bigint, 0); tr := coalesce((v->>'t')::int, 1);
      NEW.activity := cf_act_apply(NEW.activity, 'TRAIN_' || k, q, NEW.keep_level);
      NEW.lifetime := cf_life_add(NEW.lifetime, 'TRAIN', q);
      NEW.daily_progress := NEW.daily_progress
        || jsonb_build_object('TRAIN', coalesce((NEW.daily_progress->>'TRAIN')::int, 0) + q);
      PERFORM cf_event_add(NEW.id, 'TRAIN', q);
      IF duel THEN PERFORM cf_duel_add(NEW.id, 'TRAIN_' || LEAST(tr, 4), q); END IF;
    END IF;
  END LOOP;
  RETURN NEW;
END $$;
REVOKE ALL ON FUNCTION cf_train_queue_track() FROM PUBLIC, anon, authenticated;
DROP TRIGGER IF EXISTS trg_zz_train_queues ON players;
CREATE TRIGGER trg_zz_train_queues BEFORE UPDATE OF train_queues ON players
  FOR EACH ROW EXECUTE FUNCTION cf_train_queue_track();

SELECT 'part 130 ok' AS done,
       (SELECT count(*) FROM players WHERE train_queues <> '{}'::jsonb) AS training_now;
