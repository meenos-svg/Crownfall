-- ===== 116: the map search remembers your last choice =====
-- The realm map's search panel (Farm / Lumber Mill / Quarry / Gold Mine / Monster + a level) now opens on the kind you
-- searched last, and each kind keeps its own level, on any device: {"kind": "MONSTER", "levels": {"MONSTER": 7, "FARM": 3}}.
-- Safe to run again.

ALTER TABLE players ADD COLUMN IF NOT EXISTS map_search jsonb NOT NULL DEFAULT '{}'::jsonb;

CREATE OR REPLACE FUNCTION save_map_search(p_kind text, p_level int) RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE k text := upper(coalesce(p_kind, ''));
BEGIN
  IF k NOT IN ('FARM', 'LUMBER', 'QUARRY', 'GOLD', 'MONSTER') THEN RAISE EXCEPTION 'Unknown search.'; END IF;
  UPDATE players
     SET map_search = jsonb_build_object('kind', k,
           'levels', coalesce(map_search->'levels', '{}'::jsonb) || jsonb_build_object(k, LEAST(GREATEST(coalesce(p_level, 1), 1), 50)))
   WHERE id = auth.uid();
END $$;
REVOKE ALL ON FUNCTION save_map_search(text, int) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION save_map_search(text, int) TO authenticated;
