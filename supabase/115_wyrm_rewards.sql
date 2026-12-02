-- ===== 115: the Ancient Wyrm, part 2 of 3: rewards, cosmetics and the Scales shop =====
-- When the Wyrm falls or leaves (cf_wyrm_finish), everyone who struck it is paid, by mail:
--   * Everyone chest: anyone who hit it at least once (100 Scales, 3 x 15-minute speed-ups, 50K Food + 50K Wood in crates).
--   * Player ranks by damage: 1st, 2nd-3rd, 4th-10th, 11th-50th (Gems, Scales, materials, Legendary hero shards).
--   * Alliance ranks by damage: every member of the top 3 alliances who struck it.
--   * Slain: every reward is 50% bigger, and the "Wyrmslayer" title plus the Wyrmscale avatar frame go to whoever
--     struck the killing blow (a rally: its leader) and the top 3 by damage. Cosmetics are kept for good.
--   * The Scales shop (wyrm_shop / buy_wyrm_item): speed-ups, materials, hero shards and Gems for Wyrm Scales, with
--     weekly limits that reset when the next Wyrm rises.
-- Safe to run again.

ALTER TABLE players ADD COLUMN IF NOT EXISTS titles text[] NOT NULL DEFAULT '{}';
ALTER TABLE players ADD COLUMN IF NOT EXISTS frames text[] NOT NULL DEFAULT '{}';
ALTER TABLE players ADD COLUMN IF NOT EXISTS title text;          -- the one shown, or none
ALTER TABLE players ADD COLUMN IF NOT EXISTS frame text;
ALTER TABLE players ADD COLUMN IF NOT EXISTS wyrm_buys jsonb NOT NULL DEFAULT '{}'::jsonb;   -- {"week": "...", "items": {...}}
GRANT SELECT (title, frame) ON players TO authenticated;   -- other lords see them

-- A cosmetic for good; it's shown at once if nothing else is.
CREATE OR REPLACE FUNCTION cf_give_cosmetic(p_id uuid, p_title text, p_frame text) RETURNS void
LANGUAGE sql SECURITY DEFINER SET search_path = public AS $$
  UPDATE players SET
    titles = CASE WHEN p_title IS NULL OR p_title = ANY (titles) THEN titles ELSE titles || p_title END,
    frames = CASE WHEN p_frame IS NULL OR p_frame = ANY (frames) THEN frames ELSE frames || p_frame END,
    title = coalesce(title, p_title), frame = coalesce(frame, p_frame)
   WHERE id = p_id
$$;
REVOKE ALL ON FUNCTION cf_give_cosmetic(uuid, text, text) FROM PUBLIC, anon, authenticated;

-- Show one of your titles / frames (or none: null).
CREATE OR REPLACE FUNCTION set_cosmetics(p_title text, p_frame text) RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE me players := cf_me_for_update();
BEGIN
  IF p_title IS NOT NULL AND NOT (p_title = ANY (me.titles)) THEN RAISE EXCEPTION 'You have not earned that title.'; END IF;
  IF p_frame IS NOT NULL AND NOT (p_frame = ANY (me.frames)) THEN RAISE EXCEPTION 'You have not earned that frame.'; END IF;
  UPDATE players SET title = p_title, frame = p_frame WHERE id = me.id RETURNING * INTO me;
  RETURN me;
END $$;
REVOKE ALL ON FUNCTION set_cosmetics(text, text) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION set_cosmetics(text, text) TO authenticated;

-- One reward bundle; returns a line for the mail. p_mult 1.5 when the Wyrm was slain.
CREATE OR REPLACE FUNCTION cf_wyrm_bundle(p_id uuid, p_gems int, p_scales int, p_mats jsonb, p_shards int, p_mult numeric)
RETURNS text LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE g int := round(p_gems * p_mult); s int := round(p_scales * p_mult); i int; parts text[] := '{}';
BEGIN
  IF g > 0 THEN PERFORM cf_give_gems(p_id, g); parts := parts || format('%s Gems', g); END IF;
  IF s > 0 THEN UPDATE players SET wyrm_scales = wyrm_scales + s WHERE id = p_id; parts := parts || format('%s Wyrm Scales', s); END IF;
  IF p_mats IS NOT NULL AND p_mats <> '{}'::jsonb THEN
    PERFORM cf_give_materials(p_id, p_mats);
    parts := parts || (SELECT string_agg(format('%s %s material', v, CASE k WHEN '2' THEN 'Rare' WHEN '3' THEN 'Epic' ELSE 'Legendary' END), ', ')
                         FROM jsonb_each_text(p_mats) e(k, v));
  END IF;
  IF p_shards > 0 THEN
    FOR i IN 1..round(p_shards * p_mult)::int LOOP PERFORM cf_give_hero_items(p_id, jsonb_build_object(cf_random_hero(3), 1), 0, 0); END LOOP;
    parts := parts || format('%s Legendary hero shards', round(p_shards * p_mult));
  END IF;
  RETURN array_to_string(parts, ', ');
END $$;
REVOKE ALL ON FUNCTION cf_wyrm_bundle(uuid, int, int, jsonb, int, numeric) FROM PUBLIC, anon, authenticated;

-- Pays everyone once the Wyrm has fallen or gone (called by part 114's strike and tick).
CREATE OR REPLACE FUNCTION cf_wyrm_finish(p_wyrm uuid) RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE w wyrms; d record; rank_ int := 0; mult numeric; lines text[]; line text; aw record; arank int := 0; top3 uuid[];
BEGIN
  SELECT * INTO w FROM wyrms WHERE id = p_wyrm FOR UPDATE;
  IF NOT FOUND OR w.rewarded THEN RETURN; END IF;
  UPDATE wyrms SET rewarded = true WHERE id = w.id;
  mult := CASE WHEN w.status = 'SLAIN' THEN 1.5 ELSE 1.0 END;
  SELECT array_agg(player_id ORDER BY damage DESC) INTO top3 FROM (SELECT player_id, damage FROM wyrm_damage WHERE wyrm_id = w.id ORDER BY damage DESC LIMIT 3) t;

  FOR d IN SELECT * FROM wyrm_damage WHERE wyrm_id = w.id ORDER BY damage DESC LOOP
    rank_ := rank_ + 1;
    lines := '{}';
    -- everyone chest
    PERFORM cf_give_speedups(d.player_id, '{"15": 3}');
    PERFORM cf_give_res_crates(d.player_id, 50000, 50000);
    lines := lines || ('Everyone chest: ' || cf_wyrm_bundle(d.player_id, 0, 100, NULL, 0, mult) || ', 3 x 15-minute speed-ups, 50K Food + 50K Wood');
    -- rank
    line := CASE
      WHEN rank_ = 1 THEN cf_wyrm_bundle(d.player_id, 1000, 2000, '{"4": 1}', 5, mult)
      WHEN rank_ <= 3 THEN cf_wyrm_bundle(d.player_id, 600, 1200, '{"3": 2}', 3, mult)
      WHEN rank_ <= 10 THEN cf_wyrm_bundle(d.player_id, 300, 600, '{"3": 1}', 1, mult)
      WHEN rank_ <= 50 THEN cf_wyrm_bundle(d.player_id, 100, 250, '{"2": 2}', 0, mult)
      ELSE NULL END;
    IF line IS NOT NULL THEN lines := lines || format('Rank %s by damage: %s', rank_, line); END IF;
    -- slayer cosmetics
    IF w.status = 'SLAIN' AND (d.player_id = w.slain_by OR d.player_id = ANY (top3)) THEN
      PERFORM cf_give_cosmetic(d.player_id, 'WYRMSLAYER', 'WYRMSCALE');
      lines := lines || 'The "Wyrmslayer" title and the Wyrmscale avatar frame are yours for good.'::text;
    END IF;
    PERFORM cf_system_mail(d.player_id,
      CASE WHEN w.status = 'SLAIN' THEN format('%s is slain! Your rewards', w.name) ELSE format('%s has gone. Your rewards', w.name) END,
      format('You struck %s %s times for %s damage (rank %s).%s', w.name, d.hits, to_char(d.damage, 'FM999,999,999,999'), rank_,
        CASE WHEN w.status = 'SLAIN' THEN ' It was slain, so every reward is 50% bigger.' ELSE '' END)
      || E'\n\n' || array_to_string(lines, E'\n'));
  END LOOP;

  -- alliances: every member of the top 3 who struck it
  FOR aw IN SELECT alliance_id, sum(damage) AS dmg FROM wyrm_damage WHERE wyrm_id = w.id AND alliance_id IS NOT NULL
             GROUP BY alliance_id ORDER BY sum(damage) DESC LIMIT 3 LOOP
    arank := arank + 1;
    FOR d IN SELECT * FROM wyrm_damage WHERE wyrm_id = w.id AND alliance_id = aw.alliance_id LOOP
      line := cf_wyrm_bundle(d.player_id, CASE arank WHEN 1 THEN 500 WHEN 2 THEN 300 ELSE 150 END,
                                          CASE arank WHEN 1 THEN 500 WHEN 2 THEN 300 ELSE 150 END, NULL, 0, mult);
      PERFORM cf_system_mail(d.player_id, format('Alliance rank %s against %s', arank, w.name),
        format('Your alliance dealt %s damage, rank %s in the realm. Every member who struck it gets: %s.',
               to_char(aw.dmg, 'FM999,999,999,999'), arank, line));
    END LOOP;
  END LOOP;
END $$;
REVOKE ALL ON FUNCTION cf_wyrm_finish(uuid) FROM PUBLIC, anon, authenticated;

-- ---------- the Scales shop

-- key, title, price, weekly limit
CREATE OR REPLACE FUNCTION cf_wyrm_shop_items() RETURNS TABLE (key text, title text, price int, weekly int)
LANGUAGE sql IMMUTABLE AS $$
  VALUES ('SPEED_60', '60-minute speed-up', 150, 10),
         ('TRAIN_60', '60-minute Training speed-up', 120, 10),
         ('HEAL_60', '60-minute Healing speed-up', 100, 10),
         ('CRATE_RES', '100K Food + 100K Wood crates', 80, 10),
         ('MAT_EPIC', 'Epic material', 800, 2),
         ('MAT_LEGEND', 'Legendary material', 2500, 1),
         ('SHARD_LEGEND', 'Legendary hero shard', 400, 5),
         ('GEMS_100', '100 Gems', 600, 3)
$$;

-- This shop week: the start of the current (or last) Wyrm window.
CREATE OR REPLACE FUNCTION cf_wyrm_shop_week() RETURNS text
LANGUAGE sql STABLE AS $$
  SELECT to_char(CASE WHEN now() >= w.starts THEN w.starts ELSE w.starts - interval '7 days' END AT TIME ZONE 'UTC', 'YYYY-MM-DD')
    FROM cf_wyrm_window(now()) w
$$;

CREATE OR REPLACE FUNCTION wyrm_shop() RETURNS jsonb
LANGUAGE plpgsql STABLE SECURITY DEFINER SET search_path = public AS $$
DECLARE me players; bought jsonb;
BEGIN
  SELECT * INTO me FROM players WHERE id = auth.uid();
  IF NOT FOUND THEN RAISE EXCEPTION 'Not signed in'; END IF;
  bought := CASE WHEN me.wyrm_buys->>'week' = cf_wyrm_shop_week() THEN coalesce(me.wyrm_buys->'items', '{}'::jsonb) ELSE '{}'::jsonb END;
  RETURN jsonb_build_object('scales', me.wyrm_scales, 'titles', to_jsonb(me.titles), 'frames', to_jsonb(me.frames),
    'title', me.title, 'frame', me.frame,
    'items', (SELECT jsonb_agg(jsonb_build_object('key', i.key, 'title', i.title, 'price', i.price, 'weekly', i.weekly,
                'bought', coalesce((bought->>i.key)::int, 0))) FROM cf_wyrm_shop_items() i));
END $$;
GRANT EXECUTE ON FUNCTION wyrm_shop() TO authenticated;

CREATE OR REPLACE FUNCTION buy_wyrm_item(p_key text, p_qty int DEFAULT 1) RETURNS jsonb
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE me players := cf_me_for_update(); it record; q int := GREATEST(coalesce(p_qty, 1), 1); wk text := cf_wyrm_shop_week();
        bought jsonb; have int; i int;
BEGIN
  SELECT * INTO it FROM cf_wyrm_shop_items() x WHERE x.key = p_key;
  IF NOT FOUND THEN RAISE EXCEPTION 'Unknown item.'; END IF;
  bought := CASE WHEN me.wyrm_buys->>'week' = wk THEN coalesce(me.wyrm_buys->'items', '{}'::jsonb) ELSE '{}'::jsonb END;
  have := coalesce((bought->>p_key)::int, 0);
  IF have + q > it.weekly THEN RAISE EXCEPTION 'Only % a week (% left).', it.weekly, GREATEST(it.weekly - have, 0); END IF;
  IF me.wyrm_scales < it.price * q THEN RAISE EXCEPTION 'You need % Wyrm Scales.', it.price * q; END IF;
  UPDATE players SET wyrm_scales = wyrm_scales - it.price * q,
         wyrm_buys = jsonb_build_object('week', wk, 'items', bought || jsonb_build_object(p_key, have + q))
   WHERE id = me.id;
  CASE p_key
    WHEN 'SPEED_60' THEN PERFORM cf_give_speedups(me.id, jsonb_build_object('60', q));
    WHEN 'TRAIN_60' THEN PERFORM cf_give_typed(me.id, 'TRAIN', 60, q);
    WHEN 'HEAL_60' THEN PERFORM cf_give_typed(me.id, 'HEAL', 60, q);
    WHEN 'CRATE_RES' THEN PERFORM cf_give_res_crates(me.id, 100000 * q, 100000 * q);
    WHEN 'MAT_EPIC' THEN PERFORM cf_give_materials(me.id, jsonb_build_object('3', q));
    WHEN 'MAT_LEGEND' THEN PERFORM cf_give_materials(me.id, jsonb_build_object('4', q));
    WHEN 'SHARD_LEGEND' THEN FOR i IN 1..q LOOP PERFORM cf_give_hero_items(me.id, jsonb_build_object(cf_random_hero(3), 1), 0, 0); END LOOP;
    WHEN 'GEMS_100' THEN PERFORM cf_give_gems(me.id, 100 * q);
  END CASE;
  RETURN wyrm_shop();
END $$;
REVOKE ALL ON FUNCTION buy_wyrm_item(text, int) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION buy_wyrm_item(text, int) TO authenticated;

-- Lord profiles show the title and frame.
DO $patch$
DECLARE d text; n text;
BEGIN
  d := pg_get_functiondef('lord_profile'::regproc);
  IF position('''title'', p.title' IN d) > 0 THEN RETURN; END IF;
  n := replace(d, '''lord_skin'', p.lord_skin,', '''lord_skin'', p.lord_skin, ''title'', p.title, ''frame'', p.frame,');
  IF n = d THEN RAISE EXCEPTION 'part 115: lord_profile did not match'; END IF;
  EXECUTE n;
END $patch$;
