-- Part 122: alliance settings. Run after part 121.
-- The leader can now change the alliance tag, pick Open to all / Ask to join,
-- and set a minimum power to join. Invites skip the power requirement.

ALTER TABLE alliances ADD COLUMN IF NOT EXISTS min_power bigint NOT NULL DEFAULT 0;
ALTER TABLE alliances DROP CONSTRAINT IF EXISTS alliances_min_power_check;
ALTER TABLE alliances ADD CONSTRAINT alliances_min_power_check CHECK (min_power >= 0);

-- All settings in one call (the old update_alliance stays for older app builds)
CREATE OR REPLACE FUNCTION update_alliance_settings(
  p_name text, p_tag text, p_motto text, p_crest text, p_open boolean, p_min_power bigint DEFAULT 0)
RETURNS void LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE
  p players := cf_me_for_update();
  a alliances;
  v_name text := btrim(coalesce(p_name, ''));
  v_tag  text := upper(btrim(coalesce(p_tag, '')));
  v_min  bigint := greatest(coalesce(p_min_power, 0), 0);
  v_open boolean;
BEGIN
  IF p.alliance_id IS NULL OR p.alliance_role <> 'LEADER' THEN
    RAISE EXCEPTION 'Only the leader can change alliance settings.';
  END IF;
  SELECT * INTO a FROM alliances WHERE id = p.alliance_id FOR UPDATE;
  v_open := coalesce(p_open, a.open_join);
  IF char_length(v_name) NOT BETWEEN 3 AND 32 THEN RAISE EXCEPTION 'Names are 3 to 32 characters.'; END IF;
  IF v_tag !~ '^[A-Z0-9]{2,5}$' THEN RAISE EXCEPTION 'Tag must be 2-5 letters or numbers.'; END IF;
  IF EXISTS (SELECT 1 FROM alliances WHERE realm_id = a.realm_id AND lower(name) = lower(v_name) AND id <> a.id) THEN
    RAISE EXCEPTION 'Another alliance in this realm already uses that name.';
  END IF;
  IF EXISTS (SELECT 1 FROM alliances WHERE realm_id = a.realm_id AND tag = v_tag AND id <> a.id) THEN
    RAISE EXCEPTION 'Another alliance in this realm already uses the tag [%].', v_tag;
  END IF;
  IF p_crest NOT IN ('CRIMSON','GOLD','OBSIDIAN','EMERALD','ROYAL') THEN RAISE EXCEPTION 'Unknown crest colour.'; END IF;
  IF v_min > 1000000000000 THEN RAISE EXCEPTION 'That power requirement is too high.'; END IF;

  UPDATE alliances SET name = v_name, tag = v_tag, motto = left(btrim(coalesce(p_motto, '')), 120),
         crest_color = p_crest, open_join = v_open, min_power = v_min
   WHERE id = a.id;

  IF v_name <> a.name THEN
    PERFORM cf_system_message(a.id, format('%s renamed the alliance to %s.', p.username, v_name));
  END IF;
  IF v_tag <> a.tag THEN
    PERFORM cf_system_message(a.id, format('%s changed the tag from [%s] to [%s].', p.username, a.tag, v_tag));
  END IF;
  IF v_open <> a.open_join THEN
    PERFORM cf_system_message(a.id, CASE WHEN v_open THEN 'The gates are open: anyone can now join.'
                                         ELSE 'The gates are closed: lords must now ask to join.' END);
  END IF;
  IF v_min <> a.min_power THEN
    PERFORM cf_system_message(a.id, CASE WHEN v_min = 0 THEN 'There is no longer a power requirement to join.'
                                         ELSE format('Lords now need %s power to join.', to_char(v_min, 'FM999,999,999,999')) END);
  END IF;
END $$;
GRANT EXECUTE ON FUNCTION update_alliance_settings(text,text,text,text,boolean,bigint) TO authenticated;

-- The power requirement when joining or asking to join (an invite skips it)
DO $patch$
DECLARE d text; n text;
BEGIN
  d := pg_get_functiondef('join_alliance(uuid,uuid)'::regprocedure);
  IF position('min_power' IN d) = 0 THEN
    n := regexp_replace(d,
      '(IF NOT a\.open_join AND NOT v_invited THEN RAISE EXCEPTION [^;]+; END IF;)',
      E'\\1\n  IF NOT v_invited AND coalesce(p.power, 0) < a.min_power THEN\n    RAISE EXCEPTION ''[%] needs % power to join. You have %.'', a.tag, to_char(a.min_power, ''FM999,999,999,999''), to_char(coalesce(p.power, 0), ''FM999,999,999,999'');\n  END IF;');
    IF n = d THEN RAISE EXCEPTION 'part 122: join_alliance did not match'; END IF;
    EXECUTE n;
  END IF;

  d := pg_get_functiondef('apply_to_alliance(uuid,text)'::regprocedure);
  IF position('min_power' IN d) = 0 THEN
    n := regexp_replace(d,
      '(IF a\.open_join THEN RAISE EXCEPTION [^;]+; END IF;)',
      E'\\1\n  IF coalesce(p.power, 0) < a.min_power THEN\n    RAISE EXCEPTION ''[%] needs % power to join. You have %.'', a.tag, to_char(a.min_power, ''FM999,999,999,999''), to_char(coalesce(p.power, 0), ''FM999,999,999,999'');\n  END IF;');
    IF n = d THEN RAISE EXCEPTION 'part 122: apply_to_alliance did not match'; END IF;
    EXECUTE n;
  END IF;

  -- the overview shows the requirement
  d := pg_get_functiondef('alliance_overview(uuid)'::regprocedure);
  IF position('min_power' IN d) = 0 THEN
    n := replace(d, '''open_join'', a.open_join,', '''open_join'', a.open_join, ''min_power'', a.min_power,');
    IF n = d THEN RAISE EXCEPTION 'part 122: alliance_overview did not match'; END IF;
    EXECUTE n;
  END IF;
END $patch$;
