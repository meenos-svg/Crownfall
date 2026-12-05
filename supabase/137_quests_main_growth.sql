-- Part 137: Main Quests and Growth Quests.
--
-- Main Quests = the 15 chapters, rebuilt: the Castle task is the chapter's Core quest, the rest are side quests,
-- and every task now claims its own reward (gems, crates, speed-ups) as soon as it's done. The chapter's grand
-- reward still comes when every task is done (it pays any task rewards not yet claimed, then opens the next chapter).
--
-- Growth Quests = long-term tracks that level up: troops & combat, economy, power & heroes, alliance. Each shows
-- its next tier; claim it and the next appears.
--
-- Run after part 136.

ALTER TABLE players ADD COLUMN IF NOT EXISTS chapter_claimed jsonb NOT NULL DEFAULT '[]'::jsonb;   -- task keys claimed this chapter
ALTER TABLE players ADD COLUMN IF NOT EXISTS growth jsonb NOT NULL DEFAULT '{}'::jsonb;            -- track -> tiers claimed

-- ---------------------------------------------------------------- rewards
-- A task reward: {gems, food, timber, s5, s15} (crates for food/timber; speed-ups by minutes).
CREATE OR REPLACE FUNCTION cf_task_reward(p_ch int, p_core boolean) RETURNS jsonb LANGUAGE sql IMMUTABLE AS $$
  SELECT CASE WHEN p_core
    THEN jsonb_build_object('gems', 30 + p_ch * 10, 'food', p_ch * 8000, 'timber', p_ch * 8000, 's15', 2 + p_ch / 3)
    ELSE jsonb_build_object('food', p_ch * 4000, 'timber', p_ch * 4000, 's5', 2 + p_ch / 2) END
$$;

-- A growth tier reward (tier 1, 2, ...).
CREATE OR REPLACE FUNCTION cf_growth_reward(p_tier int) RETURNS jsonb LANGUAGE sql IMMUTABLE AS $$
  SELECT jsonb_build_object('gems', 25 * p_tier, 'food', 10000 * p_tier * p_tier, 'timber', 10000 * p_tier * p_tier, 's15', p_tier)
$$;

CREATE OR REPLACE FUNCTION cf_pay_reward(p_id uuid, r jsonb) RETURNS void LANGUAGE plpgsql AS $$
BEGIN
  IF coalesce((r->>'gems')::int, 0) > 0 THEN PERFORM cf_give_gems(p_id, (r->>'gems')::int); END IF;
  IF coalesce((r->>'food')::bigint, 0) > 0 THEN PERFORM cf_give_crate_amount(p_id, 'food', (r->>'food')::bigint); END IF;
  IF coalesce((r->>'timber')::bigint, 0) > 0 THEN PERFORM cf_give_crate_amount(p_id, 'timber', (r->>'timber')::bigint); END IF;
  IF coalesce((r->>'s5')::int, 0) + coalesce((r->>'s15')::int, 0) > 0 THEN
    PERFORM cf_give_speedups(p_id, jsonb_build_object('5', coalesce((r->>'s5')::int, 0), '15', coalesce((r->>'s15')::int, 0)));
  END IF;
END $$;
REVOKE ALL ON FUNCTION cf_pay_reward(uuid, jsonb) FROM PUBLIC, anon, authenticated;

-- ---------------------------------------------------------------- main quests (chapters)
CREATE OR REPLACE FUNCTION my_chapter() RETURNS jsonb LANGUAGE plpgsql STABLE SECURITY DEFINER SET search_path TO 'public' AS $$
DECLARE p players; k text; c record; tasks jsonb := '[]'::jsonb; all_done boolean := true; i int := 0;
BEGIN
  SELECT * INTO p FROM players WHERE id = auth.uid();
  IF p.chapter > 15 THEN RETURN jsonb_build_object('chapter', 16, 'done', true); END IF;
  FOREACH k IN ARRAY cf_chapter_tasks(p.chapter) LOOP
    i := i + 1;
    c := cf_task_check(p, k);
    tasks := tasks || jsonb_build_object('key', k, 'label', c.label, 'have', LEAST(c.have, c.need), 'need', c.need, 'done', c.have >= c.need,
      'core', i = 1, 'claimed', coalesce(p.chapter_claimed, '[]'::jsonb) ? k, 'reward', cf_task_reward(p.chapter, i = 1));
    all_done := all_done AND c.have >= c.need;
  END LOOP;
  RETURN jsonb_build_object('chapter', p.chapter, 'title', cf_chapter_title(p.chapter), 'reward', cf_chapter_reward(p.chapter),
                            'tasks', tasks, 'ready', all_done);
END $$;

CREATE OR REPLACE FUNCTION claim_chapter_task(p_key text) RETURNS jsonb LANGUAGE plpgsql SECURITY DEFINER SET search_path TO 'public' AS $$
DECLARE me players := cf_me_for_update(); c record; core boolean;
BEGIN
  IF me.chapter > 15 THEN RAISE EXCEPTION 'Every chapter is done.'; END IF;
  IF NOT (p_key = ANY (cf_chapter_tasks(me.chapter))) THEN RAISE EXCEPTION 'That quest is not in this chapter.'; END IF;
  IF coalesce(me.chapter_claimed, '[]'::jsonb) ? p_key THEN RAISE EXCEPTION 'Already claimed.'; END IF;
  c := cf_task_check(me, p_key);
  IF c.have < c.need THEN RAISE EXCEPTION 'Not yet: %.', c.label; END IF;
  core := p_key = (cf_chapter_tasks(me.chapter))[1];
  PERFORM cf_pay_reward(me.id, cf_task_reward(me.chapter, core));
  UPDATE players SET chapter_claimed = coalesce(chapter_claimed, '[]'::jsonb) || to_jsonb(p_key) WHERE id = me.id;
  RETURN my_chapter();
END $$;
GRANT EXECUTE ON FUNCTION claim_chapter_task(text) TO authenticated;

-- the chapter reward also pays task rewards not claimed yet, then clears the claims for the next chapter
DO $$
DECLARE d text; d2 text;
BEGIN
  d := pg_get_functiondef('claim_chapter'::regproc);
  IF position('chapter_claimed' IN d) = 0 THEN
    d2 := replace(d, 'UPDATE players SET chapter = ch + 1 WHERE id = me.id;',
      'FOR i IN 1..array_length(cf_chapter_tasks(ch), 1) LOOP
         IF NOT (coalesce(me.chapter_claimed, ''[]''::jsonb) ? (cf_chapter_tasks(ch))[i]) THEN PERFORM cf_pay_reward(me.id, cf_task_reward(ch, i = 1)); END IF;
       END LOOP;
       UPDATE players SET chapter = ch + 1, chapter_claimed = ''[]''::jsonb WHERE id = me.id;');
    IF d2 = d THEN RAISE EXCEPTION 'part 137: chapter advance not found in claim_chapter'; END IF;
    EXECUTE d2;
  END IF;
END $$;

-- ---------------------------------------------------------------- growth quests
-- (track, category, task-check key prefix, tiers)
CREATE OR REPLACE FUNCTION cf_growth_tracks() RETURNS TABLE(track text, cat text, metric text, tiers bigint[]) LANGUAGE sql IMMUTABLE AS $$
  VALUES
    ('TRAIN',    'TROOPS',   'LIFE:TRAIN',      ARRAY[1000, 5000, 20000, 50000, 100000, 250000, 500000, 1000000, 2500000, 5000000]::bigint[]),
    ('MONSTER',  'TROOPS',   'LIFE:MONSTER',    ARRAY[5, 20, 50, 100, 250, 500, 1000, 2500]::bigint[]),
    ('MONLV',    'TROOPS',   'MONLV',           ARRAY[3, 5, 8, 10, 12, 15, 18, 20, 23, 25]::bigint[]),
    ('BOSS_WIN', 'TROOPS',   'LIFE:BOSS_WIN',   ARRAY[1, 5, 15, 40, 100]::bigint[]),
    ('ARENA',    'TROOPS',   'LIFE:ARENA',      ARRAY[5, 25, 100, 250, 500, 1000]::bigint[]),
    ('GATHER',   'ECONOMY',  'LIFE:GATHER',     ARRAY[100000, 500000, 2000000, 10000000, 50000000, 100000000, 500000000, 1000000000]::bigint[]),
    ('BUILD',    'ECONOMY',  'LIFE:BUILD',      ARRAY[10, 25, 50, 100, 200, 400]::bigint[]),
    ('RESEARCH', 'ECONOMY',  'LIFE:RESEARCH',   ARRAY[5, 15, 40, 80, 150, 300]::bigint[]),
    ('POWER',    'HEROES',   'POWER',           ARRAY[10000, 50000, 100000, 250000, 500000, 1000000, 2500000, 5000000, 10000000, 25000000]::bigint[]),
    ('HEROES',   'HEROES',   'HEROES',          ARRAY[2, 4, 6, 8, 10, 12, 15]::bigint[]),
    ('STARS',    'HEROES',   'STARS',           ARRAY[2, 3, 4, 5]::bigint[]),
    ('HEROLV',   'HEROES',   'HEROLV',          ARRAY[10, 20, 30, 40, 50]::bigint[]),
    ('GEAR',     'HEROES',   'GEAR:1',          ARRAY[1, 3, 6, 12, 18, 24]::bigint[]),
    ('SUMMON',   'HEROES',   'LIFE:SUMMON',     ARRAY[10, 50, 100, 250, 500]::bigint[]),
    ('HELP',     'ALLIANCE', 'LIFE:HELP',       ARRAY[10, 50, 200, 500, 1000, 2500]::bigint[]),
    ('DONATE',   'ALLIANCE', 'LIFE:DONATE',     ARRAY[10, 50, 200, 500, 1000]::bigint[]),
    ('RALLY',    'ALLIANCE', 'LIFE:RALLY_BOSS', ARRAY[3, 10, 30, 75, 150]::bigint[])
$$;

CREATE OR REPLACE FUNCTION my_growth() RETURNS jsonb LANGUAGE plpgsql STABLE SECURITY DEFINER SET search_path TO 'public' AS $$
DECLARE p players; t record; claimed int; c record; out jsonb := '[]'::jsonb; need bigint;
BEGIN
  SELECT * INTO p FROM players WHERE id = auth.uid();
  FOR t IN SELECT * FROM cf_growth_tracks() LOOP
    claimed := coalesce((p.growth->>t.track)::int, 0);
    IF claimed >= array_length(t.tiers, 1) THEN
      out := out || jsonb_build_object('track', t.track, 'cat', t.cat, 'tier', claimed, 'tiers', array_length(t.tiers, 1), 'complete', true);
      CONTINUE;
    END IF;
    need := t.tiers[claimed + 1];
    c := cf_task_check(p, t.metric || ':' || need);
    out := out || jsonb_build_object('track', t.track, 'cat', t.cat, 'tier', claimed, 'tiers', array_length(t.tiers, 1), 'key', t.metric || ':' || need,
      'label', c.label, 'have', LEAST(c.have, c.need), 'need', c.need, 'done', c.have >= c.need, 'reward', cf_growth_reward(claimed + 1));
  END LOOP;
  RETURN out;
END $$;
GRANT EXECUTE ON FUNCTION my_growth() TO authenticated;

CREATE OR REPLACE FUNCTION claim_growth(p_track text) RETURNS jsonb LANGUAGE plpgsql SECURITY DEFINER SET search_path TO 'public' AS $$
DECLARE me players := cf_me_for_update(); t record; claimed int; c record;
BEGIN
  SELECT * INTO t FROM cf_growth_tracks() g WHERE g.track = upper(p_track);
  IF NOT FOUND THEN RAISE EXCEPTION 'Unknown growth quest.'; END IF;
  claimed := coalesce((me.growth->>t.track)::int, 0);
  IF claimed >= array_length(t.tiers, 1) THEN RAISE EXCEPTION 'This growth quest is complete.'; END IF;
  c := cf_task_check(me, t.metric || ':' || t.tiers[claimed + 1]);
  IF c.have < c.need THEN RAISE EXCEPTION 'Not yet: %.', c.label; END IF;
  PERFORM cf_pay_reward(me.id, cf_growth_reward(claimed + 1));
  UPDATE players SET growth = coalesce(growth, '{}'::jsonb) || jsonb_build_object(t.track, claimed + 1) WHERE id = me.id;
  RETURN my_growth();
END $$;
GRANT EXECUTE ON FUNCTION claim_growth(text) TO authenticated;
