-- Part 138: the Loot Engine.
--
-- Every monster, rally boss and gathered tile now rolls its rewards from ONE table, loot_tables, through ONE
-- function, cf_roll_loot. Drop rates can be tuned live by editing rows; the app's "Possible drops" list reads
-- the same rows, so what players see is always what they get.
--
-- New on top of the old rewards (same expected value for crates, XP, speed-ups, medals, tomes, materials):
--   * Family materials: each monster family drops its own (Beast Hide, Stolen Silver, Harpy Feather, Golem Ore,
--     Outpost Rune). Forging grade 2+ needs the slot's family material: 2 / 4 / 6 / 8 for grades 2-5.
--   * Sovereign Sigil: grade-5 forging needs one; only the Sovereign Behemoth (tier-5 boss) drops it.
--   * Rare finished gear straight from high monsters and bosses (grade 3-5, random slot).
--   * Bad-luck protection: a dry streak on hero shards / top materials forces a drop.
--   * First-kill chest: a one-time bonus the first time you beat each monster level.
--   * Boss loot scales with each member's share of the rally (0.5x - 2x); the strongest member is the MVP and
--     gets an extra roll.
--   * Luck: +1% per VIP level (and the 'loot_luck' talent stat) raises the chance of Epic-and-up drops.
--   * Loot events: rows in loot_events multiply drops for a window (double-drop weekends).
--   * Loot log (last 50 drops) and lucky Legendary+ drops announced in realm chat and alliance chat.
--
-- Run after part 137.

-- ---------------------------------------------------------------- tables
CREATE TABLE IF NOT EXISTS loot_tables (
  id       serial PRIMARY KEY,
  source   text NOT NULL,                 -- MONSTER, FIRST_KILL, BOSS, BOSS_MVP, GATHER
  lv_min   int  NOT NULL DEFAULT 1,
  lv_max   int  NOT NULL DEFAULT 99,
  item     text NOT NULL,                 -- see cf_loot_grant
  qty_lo   numeric NOT NULL DEFAULT 1,    -- amount at lv_min ...
  qty_hi   numeric,                       -- ... and at lv_max (null = same); in between it's a straight line
  chance   numeric NOT NULL DEFAULT 1 CHECK (chance > 0 AND chance <= 1),
  grp      text,                          -- rows sharing a grp roll once together, then one is picked by weight
  weight   int  NOT NULL DEFAULT 1 CHECK (weight > 0),
  rarity   int  NOT NULL DEFAULT 1 CHECK (rarity BETWEEN 1 AND 5),   -- 1 Common .. 5 Sovereign
  pity     int,                           -- a miss streak this long forces a hit
  scaled   boolean NOT NULL DEFAULT true, -- boss share and loot events apply
  enabled  boolean NOT NULL DEFAULT true,
  note     text
);
CREATE INDEX IF NOT EXISTS idx_loot_tables_src ON loot_tables (source, lv_min, lv_max);

CREATE TABLE IF NOT EXISTS loot_events (
  id          serial PRIMARY KEY,
  name        text NOT NULL,
  source      text,                       -- null = every source
  qty_mult    numeric NOT NULL DEFAULT 1, -- Common..Rare amounts
  chance_mult numeric NOT NULL DEFAULT 1, -- every chance roll
  starts_at   timestamptz NOT NULL,
  ends_at     timestamptz NOT NULL
);

CREATE TABLE IF NOT EXISTS loot_log (
  id         bigserial PRIMARY KEY,
  player_id  uuid NOT NULL REFERENCES players(id) ON DELETE CASCADE,
  source     text NOT NULL,
  label      text,
  items      jsonb NOT NULL DEFAULT '[]'::jsonb,
  best       int NOT NULL DEFAULT 1,
  created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS idx_loot_log_player ON loot_log (player_id, id DESC);

ALTER TABLE loot_tables ENABLE ROW LEVEL SECURITY;
ALTER TABLE loot_events ENABLE ROW LEVEL SECURITY;
ALTER TABLE loot_log    ENABLE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS "loot log mine" ON loot_log;
CREATE POLICY "loot log mine" ON loot_log FOR SELECT TO authenticated USING (player_id = auth.uid());
GRANT SELECT ON loot_log TO authenticated;

ALTER TABLE players ADD COLUMN IF NOT EXISTS loot_pity   jsonb NOT NULL DEFAULT '{}'::jsonb;   -- slot -> misses
ALTER TABLE players ADD COLUMN IF NOT EXISTS loot_firsts jsonb NOT NULL DEFAULT '[]'::jsonb;   -- 'M<level>' first kills

-- ---------------------------------------------------------------- names
CREATE OR REPLACE FUNCTION cf_loot_family(p_level int) RETURNS text LANGUAGE sql IMMUTABLE AS $$
  SELECT (ARRAY['HIDE', 'SILVER', 'FEATHER', 'ORE', 'RUNE'])[((GREATEST(coalesce(p_level, 1), 1) - 1) % 5) + 1]
$$;

-- Which family material each gear slot needs.
CREATE OR REPLACE FUNCTION cf_slot_family(p_slot text) RETURNS text LANGUAGE sql IMMUTABLE AS $$
  SELECT CASE p_slot WHEN 'MAIN_HAND' THEN 'ORE' WHEN 'OFF_HAND' THEN 'RUNE' WHEN 'HELMET' THEN 'FEATHER'
                     WHEN 'ACCESSORY' THEN 'SILVER' ELSE 'HIDE' END
$$;

CREATE OR REPLACE FUNCTION cf_forge_family_cost(p_grade int) RETURNS int LANGUAGE sql IMMUTABLE AS $$
  SELECT 2 * (LEAST(GREATEST(coalesce(p_grade, 1), 1), 5) - 1)
$$;

CREATE OR REPLACE FUNCTION cf_loot_label(p_item text) RETURNS text LANGUAGE sql IMMUTABLE AS $$
  SELECT CASE
    WHEN p_item = 'CRATE_FT' THEN 'Food & Wood crates'
    WHEN p_item LIKE 'CRATE_%' THEN initcap(lower(replace(substr(p_item, 7), 'TIMBER', 'WOOD'))) || ' crates'
    WHEN p_item = 'XP' THEN 'Lord & hero XP'
    WHEN p_item LIKE 'SPEEDUP_%' THEN substr(p_item, 9) || 'm Speed-up'
    WHEN p_item LIKE 'MAT_%' THEN (ARRAY['Common', 'Rare', 'Epic', 'Legendary', 'Sovereign'])[substr(p_item, 5)::int] || ' material'
    WHEN p_item = 'FAM_HIDE' THEN 'Beast Hide'
    WHEN p_item = 'FAM_SILVER' THEN 'Stolen Silver'
    WHEN p_item = 'FAM_FEATHER' THEN 'Harpy Feather'
    WHEN p_item = 'FAM_ORE' THEN 'Golem Ore'
    WHEN p_item = 'FAM_RUNE' THEN 'Outpost Rune'
    WHEN p_item = 'FAM' THEN 'Family material'
    WHEN p_item = 'FAM_ANY' THEN 'Random family material'
    WHEN p_item = 'SIGIL' THEN 'Sovereign Sigil'
    WHEN p_item = 'MEDALS' THEN 'Hero medals'
    WHEN p_item = 'TOMES' THEN 'Hero tomes'
    WHEN p_item LIKE 'SHARD_%' THEN (ARRAY['Rare', 'Epic', 'Legendary', 'Sovereign'])[substr(p_item, 7)::int] || ' hero shard'
    WHEN p_item = 'GEMS' THEN 'Gems'
    WHEN p_item LIKE 'GEAR_%' THEN (ARRAY['Common', 'Rare', 'Epic', 'Legendary', 'Sovereign'])[substr(p_item, 6)::int] || ' gear piece'
    ELSE p_item END
$$;

-- Luck in percent: raises Epic-and-up chances by that share.
CREATE OR REPLACE FUNCTION cf_loot_luck(p players) RETURNS numeric LANGUAGE sql STABLE AS $$
  SELECT coalesce(cf_vip_level(p.vip_points), 0)::numeric + coalesce(cf_tstat(p.talents, 'loot_luck'), 0)
$$;

-- ---------------------------------------------------------------- grant one item
-- Gives [p_qty] of [p_item] (FAM resolves to [p_fam]) and adds it to the running summary [acc].
CREATE OR REPLACE FUNCTION cf_loot_grant(p_id uuid, p_item text, p_qty int, p_fam text, acc jsonb)
RETURNS jsonb LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE it text := p_item; k text; i int; slot text; nid uuid; g int; eq jsonb; tmp jsonb;
BEGIN
  IF coalesce(p_qty, 0) <= 0 THEN RETURN acc; END IF;
  IF it = 'FAM' THEN it := 'FAM_' || coalesce(p_fam, 'HIDE'); END IF;
  IF it = 'FAM_ANY' THEN it := 'FAM_' || (ARRAY['HIDE', 'SILVER', 'FEATHER', 'ORE', 'RUNE'])[1 + floor(random() * 5)::int]; END IF;
  IF it = 'CRATE_FT' THEN
    PERFORM cf_give_res_crates(p_id, p_qty / 2, p_qty - p_qty / 2, 0, 0);
    acc := jsonb_set(acc, '{res,food}', to_jsonb(coalesce((acc#>>'{res,food}')::bigint, 0) + p_qty / 2), true);
    acc := jsonb_set(acc, '{res,timber}', to_jsonb(coalesce((acc#>>'{res,timber}')::bigint, 0) + p_qty - p_qty / 2), true);
  ELSIF it IN ('CRATE_FOOD', 'CRATE_TIMBER', 'CRATE_STONE', 'CRATE_GOLD') THEN
    k := lower(substr(it, 7));
    PERFORM cf_give_crate_amount(p_id, k, p_qty);
    acc := jsonb_set(acc, ARRAY['res', k], to_jsonb(coalesce((acc->'res'->>k)::bigint, 0) + p_qty), true);
  ELSIF it = 'XP' THEN
    UPDATE players SET honor = honor + p_qty WHERE id = p_id;
    PERFORM cf_give_hero_xp(p_id, p_qty);
    acc := acc || jsonb_build_object('xp', coalesce((acc->>'xp')::bigint, 0) + p_qty);
  ELSIF it LIKE 'SPEEDUP_%' THEN
    k := substr(it, 9);
    PERFORM cf_give_speedups(p_id, jsonb_build_object(k, p_qty));
    acc := jsonb_set(acc, ARRAY['speedups', k], to_jsonb(coalesce((acc->'speedups'->>k)::int, 0) + p_qty), true);
  ELSIF it LIKE 'MAT_%' OR it LIKE 'FAM_%' OR it = 'SIGIL' THEN
    k := CASE WHEN it LIKE 'MAT_%' THEN substr(it, 5) WHEN it = 'SIGIL' THEN 'SIGIL' ELSE substr(it, 5) END;
    PERFORM cf_give_materials(p_id, jsonb_build_object(k, p_qty));
    acc := jsonb_set(acc, ARRAY['materials', k], to_jsonb(coalesce((acc->'materials'->>k)::int, 0) + p_qty), true);
  ELSIF it = 'MEDALS' OR it = 'TOMES' THEN
    PERFORM cf_give_hero_items(p_id, '{}'::jsonb, CASE WHEN it = 'MEDALS' THEN p_qty ELSE 0 END, CASE WHEN it = 'TOMES' THEN p_qty ELSE 0 END);
    k := lower(it);
    acc := jsonb_set(acc, ARRAY['hero', k], to_jsonb(coalesce((acc->'hero'->>k)::int, 0) + p_qty), true);
  ELSIF it LIKE 'SHARD_%' THEN
    k := cf_random_hero(substr(it, 7)::int);
    IF k IS NOT NULL THEN
      PERFORM cf_give_hero_items(p_id, jsonb_build_object(k, p_qty), 0, 0);
      acc := jsonb_set(acc, ARRAY['hero', 'shards', k], to_jsonb(coalesce((acc->'hero'->'shards'->>k)::int, 0) + p_qty), true);
    END IF;
  ELSIF it = 'GEMS' THEN
    PERFORM cf_give_gems(p_id, p_qty);
    acc := acc || jsonb_build_object('gems', coalesce((acc->>'gems')::int, 0) + p_qty);
  ELSIF it LIKE 'GEAR_%' THEN
    g := substr(it, 6)::int;
    FOR i IN 1..p_qty LOOP
      IF (SELECT count(*) FROM gear_items WHERE player_id = p_id) >= 60 THEN   -- armory full: what dismantling would give
        PERFORM cf_give_materials(p_id, jsonb_build_object(g::text, 2));
        acc := jsonb_set(acc, ARRAY['materials', g::text], to_jsonb(coalesce((acc->'materials'->>g::text)::int, 0) + 2), true);
        CONTINUE;
      END IF;
      slot := (cf_gear_slots())[1 + floor(random() * 6)::int];
      INSERT INTO gear_items (player_id, slot, grade, focus, stats)
        VALUES (p_id, slot, g, 'WAR', cf_gear_roll(slot, g, 'WAR')) RETURNING id INTO nid;
      SELECT equipped INTO eq FROM players WHERE id = p_id;
      IF NOT (coalesce(eq, '{}'::jsonb) ? slot) THEN
        UPDATE players SET equipped = coalesce(equipped, '{}'::jsonb) || jsonb_build_object(slot, nid::text) WHERE id = p_id;
        PERFORM cf_gear_refresh(p_id);
      END IF;
      tmp := coalesce(acc->'gear', '[]'::jsonb) || jsonb_build_object('slot', slot, 'grade', g);
      acc := acc || jsonb_build_object('gear', tmp);
    END LOOP;
  END IF;
  acc := acc || jsonb_build_object('items', coalesce(acc->'items', '[]'::jsonb)
           || jsonb_build_object('item', it, 'label', cf_loot_label(it), 'qty', p_qty));
  RETURN acc;
END $$;

-- ---------------------------------------------------------------- the roll
-- Rolls [p_source] at [p_level] for [p_id] and gives everything.
-- ctx: fam (family key for FAM rows), scale (boss share, default 1), label (what dropped it, for the log),
--      log (default true).
-- Returns {items:[{item,label,qty,rarity}], res:{food,timber..}, xp, speedups:{min:n}, materials:{key:n},
--          hero:{medals,tomes,shards:{hero:n}}, gems, gear:[{slot,grade}], best}.
CREATE OR REPLACE FUNCTION cf_roll_loot(p_id uuid, p_source text, p_level int, p_ctx jsonb DEFAULT '{}'::jsonb)
RETURNS jsonb LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE
  p players; sl record; rw loot_tables; out_items jsonb := '[]'::jsonb;
  v_pity jsonb; luck numeric; ev_q numeric := 1; ev_c numeric := 1; scale numeric := coalesce((p_ctx->>'scale')::numeric, 1);
  fam text := coalesce(p_ctx->>'fam', cf_loot_family(p_level)); ch numeric; pk text; hit boolean; miss int;
  acc jsonb := '{"res": {}, "speedups": {}, "materials": {}, "hero": {"shards": {}}, "items": []}'::jsonb;
  q numeric; n int; before int; best int := 0; lbl text; body text; v_log boolean := coalesce((p_ctx->>'log')::boolean, true);
BEGIN
  SELECT * INTO p FROM players WHERE id = p_id;
  IF NOT FOUND THEN RETURN '{"items": []}'::jsonb; END IF;
  v_pity := coalesce(p.loot_pity, '{}'::jsonb);
  luck := cf_loot_luck(p);
  SELECT coalesce(exp(sum(ln(GREATEST(qty_mult, 0.01)))), 1), coalesce(exp(sum(ln(GREATEST(chance_mult, 0.01)))), 1)
    INTO ev_q, ev_c FROM loot_events WHERE (source IS NULL OR source = p_source) AND now() BETWEEN starts_at AND ends_at;

  FOR sl IN
    SELECT coalesce(grp, 'r' || id) AS k, max(chance) AS ch, max(pity) AS pity, max(rarity) AS rar, bool_and(scaled) AS sc
      FROM loot_tables WHERE enabled AND source = p_source AND p_level BETWEEN lv_min AND lv_max
     GROUP BY 1 ORDER BY min(id)
  LOOP
    ch := sl.ch;
    IF ch < 1 THEN
      IF sl.rar >= 3 THEN ch := ch * (1 + luck / 100.0); END IF;
      IF sl.sc THEN ch := ch * ev_c; END IF;
    END IF;
    pk := p_source || ':' || sl.k;
    hit := random() < ch;
    IF ch < 1 AND sl.pity IS NOT NULL THEN
      IF hit THEN v_pity := v_pity - pk;
      ELSE
        miss := coalesce((v_pity->>pk)::int, 0) + 1;
        IF miss >= sl.pity THEN hit := true; v_pity := v_pity - pk; ELSE v_pity := v_pity || jsonb_build_object(pk, miss); END IF;
      END IF;
    END IF;
    CONTINUE WHEN NOT hit;

    SELECT * INTO rw FROM loot_tables
     WHERE enabled AND source = p_source AND p_level BETWEEN lv_min AND lv_max AND coalesce(grp, 'r' || id) = sl.k
     ORDER BY -ln(1 - random()) / weight LIMIT 1;
    q := rw.qty_lo + (coalesce(rw.qty_hi, rw.qty_lo) - rw.qty_lo)
         * CASE WHEN rw.lv_max > rw.lv_min THEN (LEAST(GREATEST(p_level, rw.lv_min), rw.lv_max) - rw.lv_min)::numeric / (rw.lv_max - rw.lv_min) ELSE 0 END;
    IF rw.scaled THEN
      q := q * scale;
      IF rw.rarity < 3 THEN q := q * ev_q; END IF;
    END IF;
    n := floor(q)::int + CASE WHEN random() < q - floor(q) THEN 1 ELSE 0 END;   -- 2.4 -> 2 or 3 (40%)
    CONTINUE WHEN n <= 0;
    before := jsonb_array_length(coalesce(acc->'items', '[]'::jsonb));
    acc := cf_loot_grant(p_id, rw.item, n, fam, acc);
    IF jsonb_array_length(coalesce(acc->'items', '[]'::jsonb)) > before THEN
      out_items := out_items || ((acc->'items'->before) || jsonb_build_object('rarity', rw.rarity, 'lucky', sl.ch < 1));
      best := GREATEST(best, rw.rarity);
    END IF;
  END LOOP;

  UPDATE players SET loot_pity = v_pity WHERE id = p_id;
  acc := acc || jsonb_build_object('items', out_items, 'best', best);

  IF NOT p.is_bot AND jsonb_array_length(out_items) > 0 THEN
    IF v_log THEN
      INSERT INTO loot_log (player_id, source, label, items, best) VALUES (p_id, p_source, p_ctx->>'label', out_items, GREATEST(best, 1));
      DELETE FROM loot_log WHERE player_id = p_id
         AND id < (SELECT id FROM loot_log WHERE player_id = p_id ORDER BY id DESC OFFSET 49 LIMIT 1);
    END IF;
    -- a lucky (chance) drop of Legendary and up: tell the realm and the alliance
    SELECT string_agg(format('%s x%s', x->>'label', x->>'qty'), ', ') INTO lbl
      FROM jsonb_array_elements(out_items) x WHERE (x->>'rarity')::int >= 4 AND (x->>'lucky')::boolean;
    IF lbl IS NOT NULL THEN
      body := left(format('⚜ %s found %s%s!', p.username, lbl,
                   CASE WHEN p_ctx->>'label' IS NOT NULL THEN ' from ' || (p_ctx->>'label') ELSE '' END), 300);
      INSERT INTO chat_messages (channel, realm_id, sender_name, kind, body) VALUES ('REALM', p.home_realm_id, 'Herald', 'SYSTEM', body);
      IF p.alliance_id IS NOT NULL THEN PERFORM cf_system_message(p.alliance_id, body, 'SYSTEM'); END IF;
    END IF;
  END IF;
  RETURN acc;
END $$;

-- ---------------------------------------------------------------- previews & log (app)
-- What [p_source] at [p_level] can drop: [{item,label,lo,hi,chance,rarity,first}]. lo/hi are the amounts at
-- that level (before boss share / events); chance is per kill (a grp's chance is shared, split by weight).
CREATE OR REPLACE FUNCTION loot_preview(p_source text, p_level int)
RETURNS jsonb LANGUAGE plpgsql STABLE SECURITY DEFINER SET search_path = public AS $$
DECLARE p players; luck numeric := 0; firsts jsonb := '[]'; res jsonb; fam text := cf_loot_family(p_level);
BEGIN
  SELECT * INTO p FROM players WHERE id = auth.uid();
  IF FOUND THEN luck := cf_loot_luck(p); firsts := coalesce(p.loot_firsts, '[]'::jsonb); END IF;
  WITH rows AS (
    SELECT t.*, (p_source = 'MONSTER' AND t.source = 'FIRST_KILL') AS is_first
      FROM loot_tables t
     WHERE t.enabled AND p_level BETWEEN t.lv_min AND t.lv_max
       AND (t.source = p_source OR (p_source = 'MONSTER' AND t.source = 'FIRST_KILL' AND NOT firsts ? ('M' || p_level))
            OR (p_source = 'BOSS' AND t.source = 'BOSS_MVP'))
  ), g AS (
    SELECT r.*, sum(weight) OVER (PARTITION BY source, coalesce(grp, 'r' || id)) AS wsum,
           max(chance) OVER (PARTITION BY source, coalesce(grp, 'r' || id)) AS gch,
           round(qty_lo + (coalesce(qty_hi, qty_lo) - qty_lo)
             * CASE WHEN lv_max > lv_min THEN (LEAST(GREATEST(p_level, lv_min), lv_max) - lv_min)::numeric / (lv_max - lv_min) ELSE 0 END, 1) AS q
      FROM rows r
  )
  SELECT coalesce(jsonb_agg(jsonb_build_object(
           'item', CASE WHEN item = 'FAM' THEN 'FAM_' || fam ELSE item END,
           'label', cf_loot_label(CASE WHEN item = 'FAM' THEN 'FAM_' || fam ELSE item END),
           'lo', floor(q), 'hi', ceil(q),
           'chance', round(LEAST(1, gch * CASE WHEN gch < 1 AND rarity >= 3 THEN 1 + luck / 100.0 ELSE 1 END) * weight / wsum, 4),
           'rarity', rarity, 'pity', pity, 'first', is_first, 'mvp', source = 'BOSS_MVP')
           ORDER BY is_first DESC, (source = 'BOSS_MVP'), (gch >= 1) DESC, rarity DESC, id), '[]'::jsonb)
    INTO res FROM g;
  RETURN res;
END $$;

CREATE OR REPLACE FUNCTION my_loot_log()
RETURNS jsonb LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT coalesce(jsonb_agg(jsonb_build_object('id', id, 'source', source, 'label', label, 'items', items, 'best', best,
           'at', created_at) ORDER BY id DESC), '[]'::jsonb)
    FROM (SELECT * FROM loot_log WHERE player_id = auth.uid() ORDER BY id DESC LIMIT 50) x
$$;
GRANT EXECUTE ON FUNCTION loot_preview(text, int), my_loot_log() TO authenticated;
REVOKE EXECUTE ON FUNCTION cf_roll_loot(uuid, text, int, jsonb), cf_loot_grant(uuid, text, int, text, jsonb) FROM PUBLIC, anon, authenticated;

-- ---------------------------------------------------------------- the drop table
DELETE FROM loot_tables WHERE source IN ('MONSTER', 'FIRST_KILL', 'BOSS', 'BOSS_MVP', 'GATHER');

-- Monsters 1-25: the per-level crate, XP, speed-ups, medals and tomes (same as before)
INSERT INTO loot_tables (source, lv_min, lv_max, item, qty_lo, rarity, scaled, note)
SELECT 'MONSTER', l, l, x.item, x.q, x.r, x.sc, 'per level'
  FROM generate_series(1, 25) l, LATERAL cf_monster_row(l) mr,
       LATERAL (VALUES ('CRATE_FT', mr.crate::numeric, 1, true), ('XP', mr.xp::numeric, 1, false),
                       ('SPEEDUP_' || mr.sp_min, mr.sp_count::numeric, 1, true),
                       ('MEDALS', (10 * (1 + (l - 1) / 5))::numeric, 2, true), ('TOMES', ceil(l / 2.0), 2, true)) x(item, q, r, sc);

INSERT INTO loot_tables (source, lv_min, lv_max, item, qty_lo, qty_hi, chance, grp, weight, rarity, pity, note) VALUES
  -- grade materials (same odds as before)
  ('MONSTER', 1, 5,   'MAT_1', 1, 2, 1,    NULL, 1, 1, NULL, NULL),
  ('MONSTER', 6, 10,  'MAT_1', 2, 3, 1,    NULL, 1, 1, NULL, NULL),
  ('MONSTER', 6, 10,  'MAT_2', 1, 1, 0.25, NULL, 1, 2, NULL, NULL),
  ('MONSTER', 11, 15, 'MAT_2', 1, 2, 1,    NULL, 1, 2, NULL, NULL),
  ('MONSTER', 11, 15, 'MAT_3', 1, 1, 0.15, NULL, 1, 3, 12,   NULL),
  ('MONSTER', 16, 20, 'MAT_2', 2, 2, 1,    NULL, 1, 2, NULL, NULL),
  ('MONSTER', 16, 20, 'MAT_3', 1, 1, 0.35, NULL, 1, 3, 6,    NULL),
  ('MONSTER', 21, 25, 'MAT_3', 1, 1, 1,    NULL, 1, 3, NULL, NULL),
  ('MONSTER', 21, 25, 'MAT_4', 1, 1, 0.25, 'm45', 4, 4, 10,  'one roll: 20% Legendary, 5% Sovereign'),
  ('MONSTER', 21, 25, 'MAT_5', 1, 1, 0.25, 'm45', 1, 5, 10,  NULL),
  -- the family's own material, 1 -> 5
  ('MONSTER', 1, 25,  'FAM',   1, 5, 1,    NULL, 1, 2, NULL, 'Beast Hide / Stolen Silver / Harpy Feather / Golem Ore / Outpost Rune'),
  -- hero shards: 30% a kill, never more than 6 kills dry
  ('MONSTER', 1, 10,  'SHARD_1', 1, 1, 0.30, 'shard', 1, 2, 6, NULL),
  ('MONSTER', 1, 10,  'SHARD_2', 1, 1, 0.30, 'shard', 1, 3, 6, NULL),
  ('MONSTER', 11, 20, 'SHARD_2', 1, 1, 0.30, 'shard', 1, 3, 6, NULL),
  ('MONSTER', 21, 25, 'SHARD_2', 1, 1, 0.30, 'shard', 4, 3, 6, NULL),
  ('MONSTER', 21, 25, 'SHARD_3', 1, 1, 0.30, 'shard', 1, 4, 6, NULL),
  -- rare finished gear
  ('MONSTER', 16, 20, 'GEAR_3', 1, 1, 0.005, NULL, 1, 3, NULL, NULL),
  ('MONSTER', 21, 25, 'GEAR_4', 1, 1, 0.01,  NULL, 1, 4, NULL, NULL),

  -- first kill of each monster level, once
  ('FIRST_KILL', 1, 25,  'GEMS', 25, 150, 1, NULL, 1, 2, NULL, NULL),
  ('FIRST_KILL', 1, 25,  'SPEEDUP_15', 1, 3, 1, NULL, 1, 1, NULL, NULL),
  ('FIRST_KILL', 1, 25,  'FAM', 2, 6, 1, NULL, 1, 2, NULL, NULL),
  ('FIRST_KILL', 1, 10,  'MAT_1', 3, 3, 1, NULL, 1, 1, NULL, NULL),
  ('FIRST_KILL', 11, 20, 'MAT_2', 3, 3, 1, NULL, 1, 2, NULL, NULL),
  ('FIRST_KILL', 21, 25, 'MAT_3', 3, 3, 1, NULL, 1, 3, NULL, NULL),

  -- gathering: only when the tile is emptied
  ('GATHER', 1, 3, 'MAT_1', 1, 1, 0.5, NULL, 1, 1, NULL, NULL),
  ('GATHER', 4, 5, 'MAT_2', 1, 1, 0.5, NULL, 1, 2, NULL, NULL),
  ('GATHER', 6, 9, 'MAT_3', 1, 1, 0.5, NULL, 1, 3, NULL, NULL),
  ('GATHER', 1, 9, 'FAM_ANY', 1, 1, 0.25, NULL, 1, 2, NULL, NULL);

-- Bosses, tiers 1-5 (each member, before their rally share)
INSERT INTO loot_tables (source, lv_min, lv_max, item, qty_lo, chance, rarity, scaled)
SELECT 'BOSS', t, t, x.item, x.q, x.ch, x.r, x.sc
  FROM generate_series(1, 5) t, LATERAL cf_boss_row(t) br,
       LATERAL (VALUES ('CRATE_FT', br.res::numeric, 1::numeric, 1, true), ('XP', br.xp::numeric, 1, 1, false),
                       ('SPEEDUP_' || br.sp_min, br.sp_count::numeric, 1, 1, true),
                       ('MEDALS', 100 * t, 1, 2, true), ('TOMES', 10 * t, 1, 2, true),
                       ('FAM_ANY', 2 * t, 1, 2, true)) x(item, q, ch, r, sc);
INSERT INTO loot_tables (source, lv_min, lv_max, item, qty_lo, chance, rarity, pity) VALUES
  ('BOSS', 1, 1, 'MAT_1', 2, 1, 1, NULL),   ('BOSS', 2, 2, 'MAT_2', 2, 1, 2, NULL),
  ('BOSS', 3, 3, 'MAT_3', 1, 1, 3, NULL),   ('BOSS', 4, 4, 'MAT_3', 2, 1, 3, NULL),
  ('BOSS', 5, 5, 'MAT_4', 1, 1, 4, NULL),
  ('BOSS', 4, 4, 'MAT_4', 1, 0.25, 4, 4),   ('BOSS', 5, 5, 'MAT_5', 1, 0.20, 5, 5),
  ('BOSS', 1, 1, 'SHARD_2', 2, 1, 3, NULL), ('BOSS', 2, 2, 'SHARD_2', 3, 1, 3, NULL),
  ('BOSS', 3, 3, 'SHARD_3', 2, 1, 4, NULL), ('BOSS', 4, 4, 'SHARD_3', 3, 1, 4, NULL),
  ('BOSS', 5, 5, 'SHARD_4', 2, 1, 5, NULL),
  ('BOSS', 3, 3, 'GEAR_3', 1, 0.10, 3, NULL), ('BOSS', 4, 4, 'GEAR_4', 1, 0.10, 4, NULL),
  ('BOSS', 5, 5, 'GEAR_5', 1, 0.05, 5, NULL),
  ('BOSS', 5, 5, 'SIGIL', 1, 0.25, 5, 4),
  -- the MVP (strongest member) rolls these too
  ('BOSS_MVP', 1, 5, 'GEMS', 50, 1, 2, NULL),
  ('BOSS_MVP', 1, 1, 'MAT_1', 1, 1, 1, NULL), ('BOSS_MVP', 2, 2, 'MAT_2', 1, 1, 2, NULL),
  ('BOSS_MVP', 3, 3, 'MAT_3', 1, 1, 3, NULL), ('BOSS_MVP', 4, 4, 'MAT_4', 1, 1, 4, NULL),
  ('BOSS_MVP', 5, 5, 'SIGIL', 1, 1, 5, NULL);
UPDATE loot_tables SET qty_lo = 50, qty_hi = 250, lv_max = 5 WHERE source = 'BOSS_MVP' AND item = 'GEMS';
UPDATE loot_tables SET scaled = false WHERE source = 'BOSS_MVP';

-- ---------------------------------------------------------------- monsters
CREATE OR REPLACE FUNCTION cf_resolve_monster_march(p_march uuid) RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE m marches; att players; s world_spawns; c record; v_atk numeric; weak text; share numeric;
        v_left jsonb; v_aw bigint := 0; lid uuid; lbl text; loot jsonb := '{}'::jsonb; v_first jsonb := '{}'::jsonb;
BEGIN
  SELECT * INTO m FROM marches WHERE id = p_march AND status = 'MARCHING' FOR UPDATE SKIP LOCKED;
  IF NOT FOUND THEN RETURN; END IF;
  UPDATE marches SET status = 'COMPLETED', returns_at = now() WHERE id = m.id;
  SELECT * INTO att FROM players WHERE id = m.player_id FOR UPDATE;
  IF NOT FOUND THEN RETURN; END IF;
  SELECT * INTO s FROM world_spawns WHERE id::text = m.target_id AND kind = 'MONSTER' FOR UPDATE;
  IF NOT FOUND THEN   -- someone else got it first: home again, stamina back
    PERFORM cf_march_home(m, m.troops_json);
    PERFORM cf_refund_stamina(att.id, cf_hunt_stamina(att));
    RETURN;
  END IF;
  weak := cf_monster_weak(s.level);
  lbl := cf_monster_family(s.level) || ' Lv ' || s.level;
  share := cf_troop_power(jsonb_build_object(weak, cf_tq(m.troops_json, weak)))::numeric / GREATEST(cf_troop_power(m.troops_json), 1);
  v_atk := m.troop_power * (1 + 0.25 * share) * (1 + coalesce((cf_hero_bonus(att)->>'monster')::numeric, 0) / 100)
           * (1 + cf_atech(att.id, 'pve_monster_dmg_pct') / 100.0) * (1 + cf_tstat(att.talents, 'pve_dmg') / 100.0);
  c := cf_combat(v_atk, s.power);
  v_left := cf_scale_troops(m.troops_json, 1 - c.att_loss);
  v_aw := cf_hospitalize(att.id, m.troops_json, v_left, 1.0);   -- PvE: every fallen troop is carried home wounded
  IF c.victory THEN
    PERFORM cf_emit(att.id, 'MONSTER', 1);
    UPDATE players SET monster_level = GREATEST(monster_level, s.level) WHERE id = att.id;
    loot := cf_roll_loot(att.id, 'MONSTER', s.level, jsonb_build_object('label', lbl, 'fam', cf_loot_family(s.level)));
    IF NOT coalesce(att.loot_firsts, '[]'::jsonb) ? ('M' || s.level) THEN   -- first kill of this level
      UPDATE players SET loot_firsts = coalesce(loot_firsts, '[]'::jsonb) || to_jsonb('M' || s.level) WHERE id = att.id;
      v_first := cf_roll_loot(att.id, 'FIRST_KILL', s.level, jsonb_build_object('label', 'First kill: ' || lbl, 'fam', cf_loot_family(s.level)));
    END IF;
    DELETE FROM world_spawns WHERE id = s.id;
  END IF;
  -- VIP 3 multi-hit (part 74): a win with hits left walks on to the next monster
  IF NOT (c.victory AND cf_chain_hunt(m, s, v_left)) THEN PERFORM cf_march_home(m, v_left); END IF;
  INSERT INTO battle_logs (realm_id, battle_type, attacker_id, attacker_name, attacker_alliance_id,
      defender_name, defender_kind, victory, attacker_power, defender_power, attacker_losses, loot_food, loot_timber, march_id)
    VALUES (m.realm_id, 'RAID', att.id, att.username, att.alliance_id, lbl, 'MONSTER',
      c.victory, round(v_atk), s.power, cf_unit_count(m.troops_json) - cf_unit_count(v_left),
      coalesce((loot#>>'{res,food}')::bigint, 0), coalesce((loot#>>'{res,timber}')::bigint, 0), m.id)
    RETURNING id INTO lid;
  UPDATE battle_logs SET details = details || jsonb_build_object('monster', jsonb_build_object('level', s.level, 'weak', weak,
      'weak_share', round(share, 3), 'xp', coalesce((loot->>'xp')::bigint, 0), 'speedups', coalesce(loot->'speedups', '{}'::jsonb),
      'materials', coalesce(loot->'materials', '{}'::jsonb), 'wounded', v_aw,
      'hero', jsonb_build_object('medals', coalesce((loot#>>'{hero,medals}')::int, 0), 'tomes', coalesce((loot#>>'{hero,tomes}')::int, 0),
                                 'shards', coalesce(loot#>'{hero,shards}', '{}'::jsonb)),
      'loot', coalesce(loot->'items', '[]'::jsonb), 'first', coalesce(v_first->'items', '[]'::jsonb)))
   WHERE id = lid;
END $$;

-- ---------------------------------------------------------------- bosses
CREATE OR REPLACE FUNCTION cf_resolve_boss_rally(p_rally uuid) RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE r rallies; p rally_participants; s world_spawns; br record; c record; v_atk numeric; v_total numeric;
        v_left jsonb; v_lost bigint := 0; lid uuid; n int; v_n int; v_mvp uuid; v_mine numeric; v_scale numeric;
        loot jsonb; v_mvp_name text;
BEGIN
  SELECT * INTO r FROM rallies WHERE id = p_rally AND status = 'MARCHING' FOR UPDATE SKIP LOCKED;
  IF NOT FOUND THEN RETURN; END IF;
  SELECT * INTO s FROM world_spawns WHERE id::text = r.target_id AND kind = 'BOSS' FOR UPDATE;
  IF NOT FOUND THEN
    UPDATE rallies SET status = 'MARCHING' WHERE id = r.id;
    PERFORM cf_cancel_boss_rally(r.id, 'the boss was already gone');
    RETURN;
  END IF;
  UPDATE rallies SET status = 'RESOLVED' WHERE id = r.id;
  UPDATE marches SET status = 'COMPLETED', returns_at = now() WHERE rally_id = r.id AND status = 'MARCHING';
  PERFORM 1 FROM players WHERE id IN (SELECT player_id FROM rally_participants WHERE rally_id = r.id) ORDER BY id FOR UPDATE;
  br := cf_boss_row(s.level);
  SELECT coalesce(sum(rp.power * (1 + coalesce(cf_tstat(pl.talents, 'pve_dmg'), 0) / 100.0)), 0), count(*)
    INTO v_total, v_n FROM rally_participants rp LEFT JOIN players pl ON pl.id = rp.player_id WHERE rp.rally_id = r.id;
  SELECT rp.player_id INTO v_mvp FROM rally_participants rp LEFT JOIN players pl ON pl.id = rp.player_id
   WHERE rp.rally_id = r.id ORDER BY rp.power * (1 + coalesce(cf_tstat(pl.talents, 'pve_dmg'), 0) / 100.0) DESC LIMIT 1;
  v_atk := v_total * (1 + cf_tech_level(r.alliance_id, 'ATTACK') * 0.06);
  c := cf_combat(v_atk, s.power);
  FOR p IN SELECT * FROM rally_participants WHERE rally_id = r.id LOOP
    v_left := cf_scale_troops(p.troops_json, 1 - c.att_loss);
    v_lost := v_lost + cf_unit_count(p.troops_json) - cf_unit_count(v_left);
    PERFORM cf_return_troops(p.player_id, v_left);
    PERFORM cf_hospitalize(p.player_id, p.troops_json, v_left, 1.0);
    IF c.victory THEN
      PERFORM cf_emit(p.player_id, 'BOSS_WIN', 1);   -- part 69
      PERFORM cf_duel_add(p.player_id, 'BOSS_' || LEAST(s.level, 5), 1);
      -- loot by share of the rally: an even share = 1x, from 0.5x up to 2x
      SELECT p.power * (1 + coalesce(cf_tstat(pl.talents, 'pve_dmg'), 0) / 100.0) INTO v_mine FROM players pl WHERE pl.id = p.player_id;
      v_scale := LEAST(GREATEST(coalesce(v_mine, 0) / GREATEST(v_total, 1) * GREATEST(v_n, 1), 0.5), 2.0);
      loot := cf_roll_loot(p.player_id, 'BOSS', s.level, jsonb_build_object('label', br.name, 'scale', v_scale));
      IF p.player_id = v_mvp THEN
        PERFORM cf_roll_loot(p.player_id, 'BOSS_MVP', s.level, jsonb_build_object('label', 'MVP: ' || br.name));
      END IF;
    END IF;
  END LOOP;
  IF c.victory THEN
    DELETE FROM world_spawns WHERE id = s.id;
    INSERT INTO alliance_chests (player_id, tier, boss_name) SELECT id, br.chest, br.name FROM players WHERE alliance_id = r.alliance_id;
    GET DIAGNOSTICS n = ROW_COUNT;
  END IF;
  SELECT username INTO v_mvp_name FROM players WHERE id = v_mvp;
  INSERT INTO battle_logs (realm_id, battle_type, attacker_id, attacker_name, attacker_alliance_id,
      defender_name, defender_kind, victory, attacker_power, defender_power, attacker_losses, rally_id)
    VALUES (r.realm_id, 'RALLY', r.leader_id, (SELECT username FROM players WHERE id = r.leader_id), r.alliance_id,
      br.name, 'BOSS', c.victory, round(v_atk), s.power, v_lost, r.id)
    RETURNING id INTO lid;
  UPDATE battle_logs SET details = details || jsonb_build_object('boss', jsonb_build_object('tier', s.level, 'name', br.name,
      'xp', CASE WHEN c.victory THEN br.xp ELSE 0 END, 'res', CASE WHEN c.victory THEN br.res ELSE 0 END,
      'speedups', CASE WHEN c.victory THEN jsonb_build_object(br.sp_min::text, br.sp_count) ELSE '{}' END,
      'materials', CASE WHEN c.victory THEN br.mats ELSE '{}' END, 'chest', CASE WHEN c.victory THEN br.chest END,
      'mvp', CASE WHEN c.victory THEN v_mvp_name END))
   WHERE id = lid;
  PERFORM cf_system_message(r.alliance_id, left(CASE WHEN c.victory
      THEN format('%s has fallen! Every member gets a %s Alliance Chest. MVP: %s.', br.name, initcap(lower(br.chest)), coalesce(v_mvp_name, '?'))
      ELSE format('The rally could not bring down %s.', br.name) END, 300), 'RALLY');
END $$;

-- ---------------------------------------------------------------- gathering: the emptied tile rolls GATHER
DO $$
DECLARE src text;
BEGIN
  src := pg_get_functiondef('cf_resolve_tile_march'::regproc);
  src := regexp_replace(src, 'IF random\(\) < 0\.5 THEN\s+mats := jsonb_build_object\(CASE WHEN s\.level <= 3 THEN ''1'' WHEN s\.level <= 5 THEN ''2'' ELSE ''3'' END, 1\);\s+END IF;',
                        'PERFORM cf_roll_loot(att.id, ''GATHER'', s.level, jsonb_build_object(''label'', initcap(lower(s.resource)) || '' tile Lv '' || s.level));');
  IF position('cf_roll_loot(att.id, ''GATHER''' IN src) = 0 THEN
    IF position('cf_roll_loot' IN pg_get_functiondef('cf_resolve_tile_march'::regproc)) > 0 THEN RETURN; END IF;   -- already done
    RAISE EXCEPTION 'part 138: could not find the gathering materials roll in cf_resolve_tile_march';
  END IF;
  EXECUTE src;
END $$;

-- ---------------------------------------------------------------- forge: family materials and the Sigil
CREATE OR REPLACE FUNCTION forge_gear(p_slot text, p_grade integer, p_focus text DEFAULT 'WAR') RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE p players := cf_me_for_update(); g int := LEAST(GREATEST(coalesce(p_grade, 1), 1), 5); mat int; cost int; lvl int; new_id uuid;
        fam text; fneed int; fhave int; sig int;
BEGIN
  IF NOT (p_slot = ANY (cf_gear_slots())) THEN RAISE EXCEPTION 'Unknown gear slot %', p_slot; END IF;
  lvl := cf_lord_level(p.honor);
  IF lvl < cf_grade_lord_level(g) THEN RAISE EXCEPTION 'That grade needs Lord level %.', cf_grade_lord_level(g); END IF;
  mat := coalesce((p.materials->>g::text)::int, 0);
  cost := round(cf_gear_forge_gold(g) * (1 - LEAST(GREATEST(p.forge_level, 1), 25) / 100.0));
  IF mat < 6 THEN RAISE EXCEPTION 'Forging needs 6 grade-% materials (you have %). Hunt monsters or fuse lower ones.', g, mat; END IF;
  fam := cf_slot_family(p_slot); fneed := cf_forge_family_cost(g); fhave := coalesce((p.materials->>fam)::int, 0);
  IF fhave < fneed THEN
    RAISE EXCEPTION 'Forging this needs % % (you have %). Hunt % monsters.', fneed, cf_loot_label('FAM_' || fam), fhave,
      CASE fam WHEN 'HIDE' THEN 'Beast Pack' WHEN 'SILVER' THEN 'Bandit Raiders' WHEN 'FEATHER' THEN 'Harpy Brood'
               WHEN 'ORE' THEN 'Iron Golem' ELSE 'Fortified Outpost' END;
  END IF;
  sig := coalesce((p.materials->>'SIGIL')::int, 0);
  IF g = 5 AND sig < 1 THEN RAISE EXCEPTION 'Sovereign gear needs a Sovereign Sigil. Only the Sovereign Behemoth drops them.'; END IF;
  IF p.gold < cost THEN RAISE EXCEPTION 'Forging needs % Gold.', cost; END IF;
  IF (SELECT count(*) FROM gear_items WHERE player_id = p.id) >= 60 THEN RAISE EXCEPTION 'Your armory is full (60). Dismantle some pieces.'; END IF;
  INSERT INTO gear_items (player_id, slot, grade, focus, stats)
    VALUES (p.id, p_slot, g, upper(coalesce(p_focus, 'WAR')), cf_gear_roll(p_slot, g, p_focus)) RETURNING id INTO new_id;
  UPDATE players SET gold = gold - cost,
         materials = materials || jsonb_build_object(g::text, mat - 6, fam, fhave - fneed)
                     || CASE WHEN g = 5 THEN jsonb_build_object('SIGIL', sig - 1) ELSE '{}'::jsonb END
   WHERE id = p.id;
  -- an empty slot takes the new piece at once
  IF NOT (p.equipped ? p_slot) THEN
    UPDATE players SET equipped = equipped || jsonb_build_object(p_slot, new_id::text) WHERE id = p.id;
    PERFORM cf_gear_refresh(p.id);
  END IF;
  SELECT * INTO p FROM players WHERE id = p.id;
  RETURN p;
END $$;
