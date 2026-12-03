-- Part 120: march formations I-V. Run after part 119.
-- Five saved march layouts per lord (troops by type and tier). The Dispatch screen fills a march
-- from one in a tap; Troop Details (the Drill Yard flag) edits them.
-- players.march_formations = {"1": {"name": "Raid", "army": {"infantry": 5000, ..., "_t": {"infantry": {"4": 5000}}}}, ...}

ALTER TABLE players ADD COLUMN IF NOT EXISTS march_formations jsonb NOT NULL DEFAULT '{}'::jsonb;

-- Save (or with p_army NULL / empty, clear) formation p_slot 1-5.
CREATE OR REPLACE FUNCTION save_march_formation(p_slot int, p_name text, p_army jsonb) RETURNS jsonb
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE me players := cf_me_for_update(); k text; v jsonb; tr text; n jsonb; clean jsonb := '{}'::jsonb; tiers jsonb := '{}'::jsonb; total bigint := 0;
        nm text := left(btrim(coalesce(p_name, '')), 20);
BEGIN
  IF p_slot IS NULL OR p_slot NOT BETWEEN 1 AND 5 THEN RAISE EXCEPTION 'Pick formation I to V.'; END IF;
  IF p_army IS NULL OR jsonb_typeof(p_army) <> 'object' OR p_army = '{}'::jsonb THEN
    UPDATE players SET march_formations = march_formations - p_slot::text WHERE id = me.id;
    RETURN (SELECT march_formations FROM players WHERE id = me.id);
  END IF;
  -- keep only troop counts (whole, 0..100M) and their tiers 1-4
  FOREACH k IN ARRAY cf_troop_keys() LOOP
    clean := clean || jsonb_build_object(k, LEAST(GREATEST(coalesce((p_army->>k)::numeric, 0), 0), 100000000)::bigint);
    total := total + (clean->>k)::bigint;
    v := p_army->'_t'->k;
    IF v IS NOT NULL AND jsonb_typeof(v) = 'object' THEN
      n := '{}'::jsonb;
      FOR tr IN SELECT jsonb_object_keys(v) LOOP
        IF tr ~ '^[1-4]$' AND coalesce((v->>tr)::numeric, 0) > 0 THEN
          n := n || jsonb_build_object(tr, LEAST((v->>tr)::numeric, 100000000)::bigint);
        END IF;
      END LOOP;
      IF n <> '{}'::jsonb THEN tiers := tiers || jsonb_build_object(k, n); END IF;
    END IF;
  END LOOP;
  IF total <= 0 THEN RAISE EXCEPTION 'A formation needs some troops.'; END IF;
  IF tiers <> '{}'::jsonb THEN clean := clean || jsonb_build_object('_t', tiers); END IF;
  UPDATE players SET march_formations = march_formations || jsonb_build_object(p_slot::text,
           jsonb_build_object('name', CASE WHEN nm = '' THEN 'Formation ' || (ARRAY['I','II','III','IV','V'])[p_slot] ELSE nm END, 'army', clean))
   WHERE id = me.id;
  RETURN (SELECT march_formations FROM players WHERE id = me.id);
END $$;
REVOKE ALL ON FUNCTION save_march_formation(int, text, jsonb) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION save_march_formation(int, text, jsonb) TO authenticated;
