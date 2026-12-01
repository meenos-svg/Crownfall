-- Part 63: the 15 launch heroes and the Tavern. Run after part 62.

-- ===== 63a: the launch roster =====
-- passive: what each hero adds at Lv 50, 5 stars and skill 2 at Lv 10 (scaled down like the old class stat).
--   atk_/def_/hp_<class>, gather_<res>, all (every class ATK/DEF/HP), march_speed, load, trap_hp, trap_atk, monster,
--   vs_infantry, flank, pierce_mages (spell pen), lethality.
-- skill_classes: whose damage the active skill (every 4th round) and the awakened skill boost.
ALTER TABLE hero_defs ADD COLUMN IF NOT EXISTS passive jsonb NOT NULL DEFAULT '{}'::jsonb;
ALTER TABLE hero_defs ADD COLUMN IF NOT EXISTS skill_classes text[] NOT NULL DEFAULT '{}';
ALTER TABLE hero_defs ADD COLUMN IF NOT EXISTS source text NOT NULL DEFAULT '';

INSERT INTO hero_defs (key, name, rarity, class, title, skills, sort, passive, skill_classes, source) VALUES
 ('BRAM',      'Bram Ironhand',       1, 'infantry', 'Infantry · Gathering', ARRAY['Shield Bash', 'Stonehand', 'Pack Column', ''], 0,
   '{"def_infantry": 10, "gather_stone": 18}', ARRAY['infantry'], 'Tutorial'),
 ('ROWAN',     'Rowan Swift',         1, 'cavalry',  'Cavalry · Scouting',   ARRAY['Outrider Slash', 'Swift Hooves', 'Pack Column', ''], 1,
   '{"march_speed": 10, "gather_food": 18}', ARRAY['cavalry'], 'Silver Key'),
 ('MIRA',      'Mira Timberbow',      1, 'archers',  'Ranged · Gathering',   ARRAY['Splitting Volley', 'Timber Sense', 'Pack Column', ''], 2,
   '{"atk_archers": 10, "gather_timber": 18}', ARRAY['archers'], 'Silver Key'),
 ('DELVER',    'Aldric Delver',       1, 'siege',    'Siege · Load',         ARRAY['Sapper Charge', 'Deep Packs', 'Pack Column', ''], 3,
   '{"load": 25, "gather_gold": 18}', ARRAY['siege'], 'Silver Key'),
 ('GARRICK',   'Sir Garrick',         2, 'infantry', 'Infantry · Wall',      ARRAY['Bastion Phalanx', 'Shieldwall', 'Iron Column', 'Unyielding'], 4,
   '{"def_infantry": 16, "hp_infantry": 16, "trap_hp": 10}', ARRAY['infantry'], 'Chapter 1'),
 ('VAELEN',    'Vaelen Thorne',       2, 'cavalry',  'Cavalry · Monsters',   ARRAY['Flank Skewer', 'Beastbane', 'Iron Column', 'Hunter Unbound'], 5,
   '{"atk_cavalry": 16, "monster": 25}', ARRAY['cavalry'], 'Chapter 3'),
 ('LYRA',      'Lyra Stormfeather',   2, 'archers',  'Ranged',               ARRAY['Pinning Rain', 'Stormfletch', 'Iron Column', 'Tempest Quiver'], 6,
   '{"atk_archers": 16, "hp_archers": 16, "vs_infantry": 8}', ARRAY['archers'], 'Gold Key · 7-Day Event'),
 ('SERAPHINA', 'Seraphina Hex',       2, 'mages',    'Mage',                 ARRAY['Void Nova', 'Hexcraft', 'Iron Column', 'Null Crown'], 7,
   '{"atk_mages": 16, "pierce_mages": 8}', ARRAY['mages'], 'Chapter 9'),
 ('TORVIN',    'Torvin Crank',        2, 'siege',    'Siege · Traps',        ARRAY['Breaching Shot', 'Gearwright', 'Iron Column', 'Wallsplitter'], 8,
   '{"atk_siege": 16, "trap_atk": 15}', ARRAY['siege'], 'Gold Key'),
 ('KAELOR',    'Thane Kaelor',        3, 'infantry', 'Infantry · Garrison',  ARRAY['Iron Judgment', 'Thane''s Oath', 'Grand Column', 'Unbroken'], 9,
   '{"atk_infantry": 24, "def_infantry": 24, "hp_infantry": 24}', ARRAY['infantry'], 'Chapter 12 · Gold Key'),
 ('DRAVEN',    'Lord Draven',         3, 'cavalry',  'Cavalry · Rally',      ARRAY['Dread Stampede', 'Dread Riders', 'Grand Column', 'Trample'], 10,
   '{"atk_cavalry": 24, "hp_cavalry": 24, "flank": 15}', ARRAY['cavalry'], 'Gold Key · Arena'),
 ('SYLVA',     'Sylva Hawkseye',      3, 'archers',  'Ranged',               ARRAY['Heartseeker Barrage', 'Hawk''s Eye', 'Grand Column', 'Deadeye'], 11,
   '{"atk_archers": 24, "def_archers": 24, "lethality": 10}', ARRAY['archers'], 'Gold Key · Duel'),
 ('MALAKOR',   'Malakor Runebinder',  3, 'mages',    'Mage',                 ARRAY['Arcane Cataclysm', 'Runebound', 'Grand Column', 'Rune Storm'], 12,
   '{"atk_mages": 24, "hp_mages": 24, "pierce_mages": 12}', ARRAY['mages'], 'Gold Key · Expedition'),
 ('VULKAN',    'Vulkan Ironmaw',      4, 'cavalry',  'Cavalry & Infantry · Rally', ARRAY['Sovereign Cleave', 'Ironmaw', 'Sovereign Host', 'Sovereign Aura'], 13,
   '{"atk_cavalry": 32, "def_cavalry": 32, "hp_cavalry": 32, "atk_infantry": 32, "def_infantry": 32, "hp_infantry": 32}',
   ARRAY['cavalry', 'infantry'], 'Throne War · Sovereign Key'),
 ('AURELIA',   'Empress Aurelia',     4, 'mages',    'Mage & Ranged · All',  ARRAY['Crimson Eclipse', 'Empress''s Gaze', 'Sovereign Host', 'Sovereign Aura'], 14,
   '{"atk_mages": 32, "def_mages": 32, "hp_mages": 32, "atk_archers": 32, "def_archers": 32, "hp_archers": 32, "all": 5}',
   ARRAY['mages', 'archers'], 'Sovereign Key · VIP')
ON CONFLICT (key) DO UPDATE SET name = EXCLUDED.name, rarity = EXCLUDED.rarity, class = EXCLUDED.class, title = EXCLUDED.title,
  skills = EXCLUDED.skills, sort = EXCLUDED.sort, passive = EXCLUDED.passive, skill_classes = EXCLUDED.skill_classes, source = EXCLUDED.source;

-- Move everyone's old heroes onto the new roster (same rarity; two old heroes sharing a new one merge: best stars, level,
-- XP and skills, shards added).
DROP TABLE IF EXISTS hero_map; CREATE TEMP TABLE hero_map (old text PRIMARY KEY, new text);
INSERT INTO hero_map VALUES ('BRAMBLE', 'BRAM'), ('OSRIC', 'ROWAN'),
  ('HALDOR', 'GARRICK'), ('SELA', 'VAELEN'), ('MARA', 'VAELEN'), ('WREN', 'LYRA'), ('ILVARA', 'SERAPHINA'), ('BROKK', 'TORVIN'),
  ('ALDRIC', 'KAELOR'), ('RURIK', 'KAELOR'), ('VARKA', 'DRAVEN'), ('ELOWEN', 'SYLVA'), ('MORVANE', 'MALAKOR'),
  ('SERAPHINE', 'VULKAN'), ('VORTHAK', 'AURELIA');
INSERT INTO player_heroes (player_id, hero_key, stars, shards, level, xp, skills)
SELECT h.player_id, m.new, max(h.stars), sum(h.shards), max(h.level), max(h.xp),
       ARRAY[max(h.skills[1]), max(h.skills[2]), max(h.skills[3]), max(h.skills[4])]
  FROM player_heroes h JOIN hero_map m ON m.old = h.hero_key
 GROUP BY h.player_id, m.new
ON CONFLICT (player_id, hero_key) DO UPDATE SET stars = GREATEST(player_heroes.stars, EXCLUDED.stars),
  shards = player_heroes.shards + EXCLUDED.shards, level = GREATEST(player_heroes.level, EXCLUDED.level), xp = GREATEST(player_heroes.xp, EXCLUDED.xp);
DELETE FROM player_heroes WHERE hero_key IN (SELECT old FROM hero_map);
UPDATE players p SET march_heroes = (
  SELECT coalesce(array_agg(DISTINCT coalesce(m.new, k)), '{}') FROM unnest(p.march_heroes) k LEFT JOIN hero_map m ON m.old = k)
 WHERE cardinality(march_heroes) > 0;
DELETE FROM hero_defs WHERE key IN (SELECT old FROM hero_map);
DROP TABLE hero_map;

-- One hero's numbers. The passive follows the hero's sheet; the active skill factor and march capacity stay by rarity.
CREATE OR REPLACE FUNCTION cf_hero_stats(h player_heroes, d hero_defs) RETURNS jsonb
LANGUAGE plpgsql IMMUTABLE AS $$
DECLARE r int := d.rarity; lf numeric; sf numeric; s1 int := h.skills[1]; s2 int := h.skills[2]; s3 int := h.skills[3]; s4 int := h.skills[4];
        base numeric; scale numeric; skill numeric := 0; maxsk int; pas jsonb := '{}'::jsonb; k text; v text;
BEGIN
  IF h.stars < 1 THEN RETURN jsonb_build_object('power', 0, 'class', d.class); END IF;
  lf := LEAST(h.level, cf_hero_max_level(r))::numeric / cf_hero_max_level(r);
  sf := cf_hero_star_factor(h.stars);
  base := lf * sf;
  scale := base * (0.5 + 0.05 * coalesce(s2, 0));
  FOR k, v IN SELECT * FROM jsonb_each_text(d.passive) LOOP
    pas := pas || jsonb_build_object(k, round(v::numeric * CASE WHEN k = 'all' THEN base ELSE scale END, 2));
  END LOOP;
  IF coalesce(s1, 0) >= 1 THEN
    skill := ((ARRAY[250, 400, 600, 800])[r] + ((ARRAY[500, 850, 1300, 1750])[r] - (ARRAY[250, 400, 600, 800])[r]) * (s1 - 1) / 9.0) * 0.2;
  END IF;
  maxsk := CASE WHEN r = 1 THEN 30 ELSE 40 END;
  RETURN jsonb_build_object('class', d.class, 'passive', pas, 'skill_classes', to_jsonb(d.skill_classes),
    'stat', round((ARRAY[10, 16, 24, 32])[r] * scale, 2),
    'march', round((ARRAY[3000, 6000, 10000, 15000])[r] * coalesce(s3, 0) / 10.0),
    'skill', round(skill, 1), 'awaken', CASE WHEN r > 1 THEN 0.5 * coalesce(s4, 0) ELSE 0 END,
    'power', round((ARRAY[18000, 42000, 85000, 140000])[r]
                   * (0.4 * lf + 0.3 * h.stars / 5.0 + 0.3 * (coalesce(s1, 0) + coalesce(s2, 0) + coalesce(s3, 0) + CASE WHEN r > 1 THEN coalesce(s4, 0) ELSE 0 END)::numeric / maxsk)));
END $$;

-- What the leading heroes add: every passive key, the active skill and awakened damage for the hero's classes,
-- and "all" on every class's ATK / DEF / HP.
CREATE OR REPLACE FUNCTION cf_hero_bonus(p players, p_home boolean DEFAULT false) RETURNS jsonb
LANGUAGE plpgsql STABLE SECURITY DEFINER SET search_path = public AS $$
DECLARE out jsonb := '{}'::jsonb; hh player_heroes; dd hero_defs; s jsonb; k text; v text; c text; names jsonb := '[]'::jsonb; allv numeric;
BEGIN
  FOR hh IN SELECT * FROM player_heroes h
              WHERE h.player_id = p.id AND h.stars >= 1 AND h.hero_key = ANY (p.march_heroes[1:cf_hero_slots(p.keep_level)]) LOOP
    SELECT * INTO dd FROM hero_defs WHERE key = hh.hero_key;
    s := cf_hero_stats(hh, dd);
    names := names || to_jsonb(dd.name);
    out := out || jsonb_build_object('march_cap', coalesce((out->>'march_cap')::numeric, 0) + (s->>'march')::numeric);
    FOR k, v IN SELECT * FROM jsonb_each_text(s->'passive') LOOP
      CONTINUE WHEN k = 'all';
      out := out || jsonb_build_object(k, coalesce((out->>k)::numeric, 0) + v::numeric);
    END LOOP;
    allv := coalesce((s->'passive'->>'all')::numeric, 0);
    FOREACH c IN ARRAY ARRAY['infantry', 'cavalry', 'archers', 'siege', 'mages'] LOOP
      IF allv > 0 THEN
        out := out || jsonb_build_object('atk_' || c, coalesce((out->>('atk_' || c))::numeric, 0) + allv,
          'def_' || c, coalesce((out->>('def_' || c))::numeric, 0) + allv, 'hp_' || c, coalesce((out->>('hp_' || c))::numeric, 0) + allv);
      END IF;
      IF c = ANY (dd.skill_classes) THEN
        out := out || jsonb_build_object('skill_' || c, coalesce((out->>('skill_' || c))::numeric, 0) + (s->>'skill')::numeric,
          'dealt_' || c, coalesce((out->>('dealt_' || c))::numeric, 0) + (s->>'awaken')::numeric);
      END IF;
    END LOOP;
  END LOOP;
  RETURN out || jsonb_build_object('names', names);
END $$;
REVOKE ALL ON FUNCTION cf_hero_bonus(players, boolean) FROM PUBLIC, anon, authenticated;

-- New lords start with Bram (tutorial) and Sir Garrick (Chapter 1, until chapters exist).
CREATE OR REPLACE FUNCTION cf_hero_starter() RETURNS trigger
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
BEGIN
  PERFORM cf_give_hero_items(NEW.id, '{"BRAM": 10, "GARRICK": 10}'::jsonb, 500, 20);
  RETURN NEW;
END $$;

-- ===== 63b: the Tavern =====
ALTER TABLE players ADD COLUMN IF NOT EXISTS silver_keys int NOT NULL DEFAULT 0;
ALTER TABLE players ADD COLUMN IF NOT EXISTS gold_keys int NOT NULL DEFAULT 0;
ALTER TABLE players ADD COLUMN IF NOT EXISTS ember_keys int NOT NULL DEFAULT 0;
ALTER TABLE players ADD COLUMN IF NOT EXISTS silver_free_day date;
ALTER TABLE players ADD COLUMN IF NOT EXISTS silver_free_used int NOT NULL DEFAULT 0;
ALTER TABLE players ADD COLUMN IF NOT EXISTS silver_free_at timestamptz;
ALTER TABLE players ADD COLUMN IF NOT EXISTS gold_free_day date;
ALTER TABLE players ADD COLUMN IF NOT EXISTS gold_pity int NOT NULL DEFAULT 0;    -- Gold pulls since the last guarantee
ALTER TABLE players ADD COLUMN IF NOT EXISTS ember_pity int NOT NULL DEFAULT 0;

-- The Sovereign Ember banner: realm day 21 and Castle 20.
CREATE OR REPLACE FUNCTION cf_ember_open(p players) RETURNS boolean
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT p.keep_level >= 20 AND coalesce((SELECT opened_at FROM realms WHERE id = p.home_realm_id), now()) <= now() - interval '21 days'
$$;

-- One pull. Applies the reward and returns what it was.
CREATE OR REPLACE FUNCTION cf_tavern_pull(p_id uuid, p_banner text, p_pity boolean) RETURNS jsonb
LANGUAGE plpgsql VOLATILE SECURITY DEFINER SET search_path = public AS $$
DECLARE r numeric := random(); h text; n int; out jsonb; b int := floor(random() * 4)::int;
BEGIN
  IF p_banner = 'SILVER' THEN
    IF r < 0.65 THEN   -- a resource or speed-up crate
      CASE b
        WHEN 0 THEN UPDATE players SET food = LEAST(food + 10000, 999999999) WHERE id = p_id; out := '{"kind": "crate", "food": 10000}';
        WHEN 1 THEN UPDATE players SET timber = LEAST(timber + 10000, 999999999) WHERE id = p_id; out := '{"kind": "crate", "timber": 10000}';
        WHEN 2 THEN UPDATE players SET stone = LEAST(stone + 5000, 999999999) WHERE id = p_id; out := '{"kind": "crate", "stone": 5000}';
        ELSE PERFORM cf_give_speedups(p_id, '{"5": 1}'); out := '{"kind": "speedup", "minutes": 5}';
      END CASE;
      RETURN out;
    ELSIF r < 0.90 THEN h := cf_random_hero(1); n := 1 + floor(random() * 3)::int;
    ELSIF r < 0.99 THEN h := cf_random_hero(2); n := 1 + floor(random() * 2)::int;
    ELSE h := cf_random_hero(2); n := 10; END IF;   -- a full Epic hero (10 shards summon it)
  ELSIF p_banner = 'GOLD' THEN
    IF p_pity THEN h := cf_random_hero(3); n := 10;   -- every 30th Gold pull
    ELSIF r < 0.45 THEN
      CASE b
        WHEN 0 THEN PERFORM cf_give_speedups(p_id, '{"15": 2}'); out := '{"kind": "speedup", "minutes": 30}';
        WHEN 1 THEN PERFORM cf_give_hero_items(p_id, '{}'::jsonb, 100, 0); out := '{"kind": "medals", "medals": 100}';
        WHEN 2 THEN PERFORM cf_give_materials(p_id, '{"2": 1}'); out := '{"kind": "material", "grade": 2}';
        ELSE PERFORM cf_give_speedups(p_id, '{"60": 1}'); out := '{"kind": "speedup", "minutes": 60}';
      END CASE;
      RETURN out;
    ELSIF r < 0.77 THEN h := cf_random_hero(2); n := 2 + floor(random() * 4)::int;
    ELSIF r < 0.95 THEN h := cf_random_hero(3); n := 1 + floor(random() * 3)::int;
    ELSIF r < 0.99 THEN h := cf_random_hero(3); n := 10;
    ELSE h := cf_random_hero(4); n := 1 + floor(random() * 2)::int; END IF;
  ELSE   -- EMBER: rates are ours (the spec gives only the pity)
    IF p_pity THEN h := cf_random_hero(4); n := 10;   -- every 40th Ember pull
    ELSIF r < 0.55 THEN
      PERFORM cf_give_speedups(p_id, '{"60": 2}'); PERFORM cf_give_hero_items(p_id, '{}'::jsonb, 300, 0);
      RETURN '{"kind": "bundle", "minutes": 120, "medals": 300}';
    ELSIF r < 0.85 THEN h := cf_random_hero(3); n := 2 + floor(random() * 4)::int;
    ELSIF r < 0.98 THEN h := cf_random_hero(4); n := 1 + floor(random() * 2)::int;
    ELSE h := cf_random_hero(4); n := 5; END IF;
  END IF;
  PERFORM cf_give_hero_items(p_id, jsonb_build_object(h, n), 0, 0);
  RETURN jsonb_build_object('kind', 'shards', 'hero', h, 'shards', n, 'rarity', (SELECT rarity FROM hero_defs WHERE key = h), 'pity', p_pity);
END $$;
REVOKE ALL ON FUNCTION cf_tavern_pull(uuid, text, boolean), cf_ember_open(players) FROM PUBLIC, anon, authenticated;

CREATE OR REPLACE FUNCTION tavern_status() RETURNS jsonb
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT jsonb_build_object('silver_keys', p.silver_keys, 'gold_keys', p.gold_keys, 'ember_keys', p.ember_keys, 'gems', p.gems,
    'silver_free_left', CASE WHEN p.silver_free_day IS NOT DISTINCT FROM cf_today() THEN GREATEST(5 - p.silver_free_used, 0) ELSE 5 END,
    'silver_free_at', CASE WHEN p.silver_free_day IS NOT DISTINCT FROM cf_today() THEN p.silver_free_at + interval '5 minutes' END,
    'gold_free', p.gold_free_day IS DISTINCT FROM cf_today(),
    'gold_pity', 30 - p.gold_pity, 'ember_pity', 40 - p.ember_pity, 'ember_open', cf_ember_open(p))
    FROM players p WHERE p.id = auth.uid()
$$;

-- Summon 1 or 10 on SILVER, GOLD or EMBER. One pull uses the free summon if it's ready, then a key, then Gems;
-- ten pulls use 10 keys or Gems (Silver 1,000, Gold 2,700, Ember 5,000).
CREATE OR REPLACE FUNCTION tavern_summon(p_banner text, p_count int DEFAULT 1) RETURNS jsonb
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE me players := cf_me_for_update(); bn text := upper(coalesce(p_banner, '')); n int := CASE WHEN p_count >= 10 THEN 10 ELSE 1 END;
        paid text; keys int; res jsonb := '[]'::jsonb; i int; pity boolean; today date := cf_today(); used int;
BEGIN
  IF bn NOT IN ('SILVER', 'GOLD', 'EMBER') THEN RAISE EXCEPTION 'Pick the Silver, Gold or Sovereign Ember banner.'; END IF;
  IF bn = 'EMBER' AND NOT cf_ember_open(me) THEN RAISE EXCEPTION 'The Sovereign Ember banner opens on realm day 21 for Castle 20 lords.'; END IF;
  keys := CASE bn WHEN 'SILVER' THEN me.silver_keys WHEN 'GOLD' THEN me.gold_keys ELSE me.ember_keys END;
  used := CASE WHEN me.silver_free_day IS NOT DISTINCT FROM today THEN me.silver_free_used ELSE 0 END;
  IF n = 1 AND bn = 'SILVER' AND used < 5 AND (me.silver_free_day IS DISTINCT FROM today OR me.silver_free_at <= now() - interval '5 minutes') THEN
    paid := 'free';
    UPDATE players SET silver_free_day = today, silver_free_used = used + 1, silver_free_at = now() WHERE id = me.id;
  ELSIF n = 1 AND bn = 'GOLD' AND me.gold_free_day IS DISTINCT FROM today THEN
    paid := 'free';
    UPDATE players SET gold_free_day = today WHERE id = me.id;
  ELSIF keys >= n THEN
    paid := 'keys';
    IF bn = 'SILVER' THEN UPDATE players SET silver_keys = silver_keys - n WHERE id = me.id;
    ELSIF bn = 'GOLD' THEN UPDATE players SET gold_keys = gold_keys - n WHERE id = me.id;
    ELSE UPDATE players SET ember_keys = ember_keys - n WHERE id = me.id; END IF;
  ELSE
    paid := 'gems';
    PERFORM cf_spend_gems(me.id, CASE bn WHEN 'SILVER' THEN 100 * n WHEN 'GOLD' THEN CASE WHEN n = 10 THEN 2700 ELSE 300 END
                                         ELSE 500 * n END);
  END IF;
  FOR i IN 1..n LOOP
    pity := false;
    IF bn = 'GOLD' THEN
      UPDATE players SET gold_pity = gold_pity + 1 WHERE id = me.id RETURNING gold_pity >= 30 INTO pity;
      IF pity THEN UPDATE players SET gold_pity = 0 WHERE id = me.id; END IF;
    ELSIF bn = 'EMBER' THEN
      UPDATE players SET ember_pity = ember_pity + 1 WHERE id = me.id RETURNING ember_pity >= 40 INTO pity;
      IF pity THEN UPDATE players SET ember_pity = 0 WHERE id = me.id; END IF;
    END IF;
    res := res || jsonb_build_array(cf_tavern_pull(me.id, bn, pity));
  END LOOP;
  UPDATE players SET power = power WHERE id = me.id;
  RETURN jsonb_build_object('paid', paid, 'results', res, 'status', tavern_status());
END $$;
REVOKE ALL ON FUNCTION tavern_status(), tavern_summon(text, int) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION tavern_status(), tavern_summon(text, int) TO authenticated;



-- ===== 63c: hero passives in the stat snapshot; a Gold key in the daily chest =====
CREATE OR REPLACE FUNCTION cf_stat_snapshot(p players, p_target text DEFAULT 'KINGDOM', p_rally boolean DEFAULT false, p_home boolean DEFAULT false)
RETURNS jsonb LANGUAGE plpgsql STABLE SECURITY DEFINER SET search_path = public AS $$
DECLARE
  r jsonb := coalesce(p.research, '{}'::jsonb); g jsonb := coalesce(p.gear_stats, '{}'::jsonb); t jsonb := coalesce(p.talents, '{}'::jsonb);
  b jsonb; cap jsonb; tot jsonb := '{}'::jsonb; k text; atk0 numeric; def0 numeric; hp0 numeric; heroes numeric := 0; hb jsonb;
BEGIN
  hb := cf_hero_bonus(p, p_home);   -- the leading heroes (part 58)
  -- Lv 25 resource plots: Sawmill +1.5% ranged & siege DEF, Quarry +1.5% infantry & trap HP, Gold Mine +1.5% cavalry & mage ATK
  cap := jsonb_build_object(
    'def_archers', CASE WHEN p.lumber_level >= 25 THEN 1.5 ELSE 0 END, 'def_siege', CASE WHEN p.lumber_level >= 25 THEN 1.5 ELSE 0 END,
    'hp_infantry', CASE WHEN p.quarry_level >= 25 THEN 1.5 ELSE 0 END, 'trap_hp', CASE WHEN p.quarry_level >= 25 THEN 1.5 ELSE 0 END,
    'atk_cavalry', CASE WHEN p.mint_level >= 25 THEN 1.5 ELSE 0 END, 'atk_mages', CASE WHEN p.mint_level >= 25 THEN 1.5 ELSE 0 END);
  atk0 := cf_parts_sum(cf_atk_parts(p, p_target)) + cf_rstat(r, 'atk_global')
          + CASE WHEN p.frenzy_until > now() THEN 5 ELSE 0 END
          + CASE WHEN p.horn_until > now() THEN 10 ELSE 0 END;   -- War Horn (part 61)   -- War Frenzy (part 59)                      -- research, talents, gear, title, VIP, alliance
  def0 := cf_parts_sum(cf_def_parts(p)) + cf_rstat(r, 'def_global') + CASE WHEN p.ward_until > now() THEN 10 ELSE 0 END;   -- Iron Ward
  hp0  := cf_lord_level(p.honor) + CASE WHEN p_home THEN p.keep_level ELSE 0 END                    -- building passive: the Keep guards its own
          + cf_rstat(r, 'hp_global') + cf_gear_stat(g, 'hp_all') + cf_talent_pct(t, 'VITALITY') + heroes
          + cf_title_pct(p.id, 'hp');   -- royal titles (part 60)
  b := jsonb_build_object('atk', atk0 + heroes, 'def', def0 + heroes, 'hp', hp0,
    'dealt', CASE WHEN p_rally THEN 18 ELSE 0 END + cf_rstat(r, 'dealt'),
    'red', cf_rstat(r, 'red'),
    'pierce', cf_rstat(r, 'pierce') + cf_gear_stat(g, 'lethality') + coalesce((hb->>'lethality')::numeric, 0),   -- + hero lethality (part 63)
    'charge', cf_rstat(r, 'charge'), 'breach', cf_rstat(r, 'breach'),
    'trap_hp', cf_rstat(r, 'trap_hp') + (cap->>'trap_hp')::numeric + coalesce((hb->>'trap_hp')::numeric, 0), 'hp_infantry', (cap->>'hp_infantry')::numeric, 'wall_buff', p.wall_level * 3,
    'hp_mages', cf_rstat(r, 'hp_mages'), 'pierce_mages', cf_rstat(r, 'pierce_mages') + coalesce((hb->>'pierce_mages')::numeric, 0), 'dealt_mages', cf_rstat(r, 'spell'), 'skill_names', coalesce(hb->'names', '[]'::jsonb));
  FOREACH k IN ARRAY cf_troop_keys() LOOP
    b := b || jsonb_build_object('atk_' || k, cf_rstat(r, 'atk_' || k) + cf_gear_stat(g, 'atk_' || k) + coalesce((cap->>('atk_' || k))::numeric, 0)
                                                + coalesce((hb->>('atk_' || k))::numeric, 0),
                                 'def_' || k, cf_rstat(r, 'def_' || k) + cf_gear_stat(g, 'def_' || k) + coalesce((cap->>('def_' || k))::numeric, 0)
                                                + coalesce((hb->>('def_' || k))::numeric, 0),
                                 'hp_' || k, coalesce((b->>('hp_' || k))::numeric, 0) + coalesce((hb->>('hp_' || k))::numeric, 0),
                                 'dealt_' || k, coalesce((b->>('dealt_' || k))::numeric, 0) + coalesce((hb->>('dealt_' || k))::numeric, 0),
                                 'skill_' || k, coalesce((hb->>('skill_' || k))::numeric, 0));
    tot := tot || jsonb_build_object('atk_' || k, atk0 + (b->>('atk_' || k))::numeric, 'def_' || k, def0 + (b->>('def_' || k))::numeric,
                                     'hp_' || k, hp0 + coalesce((b->>('hp_' || k))::numeric, 0));
  END LOOP;
  RETURN tot || jsonb_build_object(
    'battle', b,
    'build_speed', cf_research_bonus(p.id, 'MASONRY'),                                                -- research + Masons + gear + Academy passive + title
    'research_speed', cf_rstat(r, 'research_speed') + GREATEST(p.academy_level, 1)   -- Academy: +1% per level
                      + cf_talent_pct(t, 'SCHOLARS') + cf_gear_stat(g, 'research_speed') + cf_title_pct(p.id, 'research'),
    'train_speed', cf_research_bonus(p.id, 'DRILL_DOCTRINE'),                                         -- research + Drillmasters + gear + VIP
    'march_speed', cf_research_bonus(p.id, 'CARTOGRAPHY') + coalesce((hb->>'march_speed')::numeric, 0),                                            -- research + gear + VIP
    'march_cap', round((cf_march_base(p.keep_level) + cf_rstat(r, 'march_cap') + cf_talent_pct(t, 'MARSHAL') + coalesce((hb->>'march_cap')::numeric, 0) + cf_title_pct(p.id, 'march_cap'))
                 * (1 + cf_vip_pct(p.id, 'march_cap') / 100.0)),   -- VIP 11: +10%
    'rally_cap', round((cf_rally_base(p.alliance_hall_level) + cf_rstat(r, 'rally_cap')) * (1 + cf_title_pct(p.id, 'rally_cap') / 100.0)),
    'reinforce_cap', cf_embassy_cap(p), 'helps', cf_max_helps(p.embassy_level), 'hero_slots', cf_hero_slots(p.keep_level),
    'watch', p.watchtower_level, 'upkeep', CASE WHEN p.farm_level >= 25 THEN -2 ELSE 0 END, 'free_finish', cf_free_finish_secs(p),
    'trap_cap', cf_player_trap_cap(p), 'wall_hp', cf_wall_hp(p),
    'gather_food', cf_rstat(r, 'gather_food') + cf_talent_pct(t, 'STEWARDS') + cf_gear_stat(g, 'gather_speed') + coalesce((hb->>'gather_food')::numeric, 0) + cf_title_pct(p.id, 'gather'),
    'gather_timber', cf_rstat(r, 'gather_timber') + cf_talent_pct(t, 'STEWARDS') + cf_gear_stat(g, 'gather_speed') + coalesce((hb->>'gather_timber')::numeric, 0) + cf_title_pct(p.id, 'gather'),
    'gather_stone', cf_rstat(r, 'gather_stone') + cf_talent_pct(t, 'STEWARDS') + cf_gear_stat(g, 'gather_speed') + coalesce((hb->>'gather_stone')::numeric, 0) + cf_title_pct(p.id, 'gather'),
    'gather_gold', cf_rstat(r, 'gather_gold') + cf_talent_pct(t, 'STEWARDS') + cf_gear_stat(g, 'gather_speed') + coalesce((hb->>'gather_gold')::numeric, 0) + cf_title_pct(p.id, 'gather'),
    'production', cf_rstat(r, 'food_yield') + cf_talent_pct(t, 'STEWARDS'),
    'trap_atk', cf_gear_stat(g, 'trap_atk') + coalesce((hb->>'trap_atk')::numeric, 0),
    'lethality', cf_rstat(r, 'pierce') + cf_gear_stat(g, 'lethality') + coalesce((hb->>'lethality')::numeric, 0),
    'beds', cf_player_beds(p), 'lord_level', cf_lord_level(p.honor), 'heroes', cf_heroes_power(p.id), 'frenzy', p.frenzy_until > now(), 'title', cf_title_of(p.id), 'vip', cf_vip_level(p.vip_points), 'march_slots', cf_march_slots_of(p), 'builder2', cf_has_builder2(p), 'hero_bonus', hb, 'gear_power', cf_gear_stat(g, 'power'));
END $$;

CREATE OR REPLACE FUNCTION claim_daily_chest() RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE p players := cf_me_for_update(); m numeric;
BEGIN
  IF p.daily_day IS DISTINCT FROM cf_today() OR jsonb_array_length(p.daily_claimed) - (CASE WHEN p.daily_claimed ? 'CHEST' THEN 1 ELSE 0 END) < 5 THEN
    RAISE EXCEPTION 'Claim 5 daily quests to open the chest.';
  END IF;
  IF p.daily_claimed ? 'CHEST' THEN RAISE EXCEPTION 'You already opened today''s chest.'; END IF;
  m := 1 + p.keep_level / 10.0;
  PERFORM cf_give_hero_items(p.id, jsonb_build_object(cf_random_hero(2), 1), 100, 5);   -- heroes: an Epic shard, 100 medals, 5 tomes
  UPDATE players SET
    gold = LEAST(gold + round(2000 * m)::bigint, 999999999),
    speedups = speedups + 3,
    gems = LEAST(gems + 300, 999999999),   -- part 61: 300 Gems
    gold_keys = gold_keys + 1, silver_keys = silver_keys + 2,   -- part 63: Tavern keys
    honor = honor + 2 * cf_quest_xp(cf_lord_level(p.honor)),
    daily_claimed = daily_claimed || '"CHEST"'::jsonb
  WHERE id = p.id RETURNING * INTO p;
  RETURN p;
END $$;

UPDATE players SET power = power;   -- hero power with the new roster
