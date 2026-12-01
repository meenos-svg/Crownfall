-- ===== 58: heroes =====
-- 4 rarities: Rare (blue, max Lv 40, 3 skills), Epic (purple), Legendary (gold), Sovereign (crimson, + Sovereign Aura),
-- all Lv 50 and 4 skills. Each leads one class (infantry / cavalry / archers / mages / siege), all classes
-- ("universal", at half strength) or your castle's defenders ("garrison", half strength, at home only).
-- XP: 1,850,000 to Lv 50, never above the Lord's level. XP Tomes are 1,000 XP each.
-- Stars (shards): 1* summon 10, then +20 / +50 / +120 / +250 for Legendary (450 in all); Rare 250, Epic 350,
-- Sovereign 600 in all, same proportions. Skill caps by stars: 3 / 5 / 7 / 9 / 10.
--   Skill 1 (1*) active: every 4th battle round the hero's class hits for +factor x 20% damage
--            (factor Lv 1 -> 10: Rare 250 -> 500%, Epic 400 -> 850%, Legendary 600 -> 1,300%, Sovereign 800 -> 1,750%)
--   Skill 2 (2*) class ATK / DEF / HP: max at Lv 50, 5*, skill 10 = Rare 10% (+18% gathering), Epic 16%, Legendary 24%,
--            Sovereign 32% (+5% all troops). Value = max x level/max level x star factor x (0.5 + 0.05 x skill 2 level).
--            Star factor 1-5*: 0.55 / 0.65 / 0.75 / 0.87 (4* is +15%) / 1.0
--   Skill 3 (3*) march capacity: Rare 3,000, Epic 6,000, Legendary 10,000, Sovereign 15,000 x skill level / 10
--   Skill 4 (5*, not Rare) awakened: +0.5% damage per level for the hero's class
-- Skill medals per level (to Lv 2..10): 50, 120, 250, 500, 900, 1,500, 2,500, 4,000, 6,500 x 0.5 / 0.75 / 1.0 / 1.35.
-- Power at max: 18,000 / 42,000 / 85,000 / 140,000, from level (40%), stars (30%) and skills (30%).
-- Heroes lead from the Castle's March Hero slots (1 / 2 / 3 at Castle 1 / 10 / 20): their bonuses join the stat snapshot.
-- Lord power: 2,000 per Lord level (100,000 at Lv 50), per the power sanity check.

CREATE TABLE IF NOT EXISTS hero_defs (
  key text PRIMARY KEY,
  name text NOT NULL,
  rarity int NOT NULL CHECK (rarity BETWEEN 1 AND 4),
  class text NOT NULL,
  title text NOT NULL DEFAULT '',
  skills text[] NOT NULL,
  sort int NOT NULL DEFAULT 0
);
ALTER TABLE hero_defs ENABLE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS "read hero defs" ON hero_defs;
CREATE POLICY "read hero defs" ON hero_defs FOR SELECT TO authenticated USING (true);
GRANT SELECT ON hero_defs TO authenticated;

INSERT INTO hero_defs (key, name, rarity, class, title, skills, sort) VALUES
  ('BRAMBLE', 'Bramble the Forager', 1, 'universal', 'Quartermaster of the Wilds', ARRAY['Forager''s Ambush', 'Bountiful Hands', 'Pack Mules', ''], 0),
  ('OSRIC', 'Captain Osric', 1, 'garrison', 'Warden of the Gate', ARRAY['Shield Bash', 'Hold the Line', 'Gatehouse Watch', ''], 1),
  ('HALDOR', 'Haldor Ironwall', 2, 'infantry', 'Shieldbearer of the North', ARRAY['Iron Advance', 'Phalanx Drill', 'Bulwark March', 'Unbreakable'], 2),
  ('SELA', 'Sela Stormrider', 2, 'cavalry', 'Wind of the Steppe', ARRAY['Thunder Charge', 'Horsemaster', 'Swift Columns', 'Storm Breaker'], 3),
  ('WREN', 'Wren Ashbow', 2, 'archers', 'Sharpshooter of Ashwood', ARRAY['Volley of Ash', 'Eagle Eye', 'Quiver Train', 'Hundred Arrows'], 4),
  ('ILVARA', 'Ilvara Emberveil', 2, 'mages', 'Ember Adept', ARRAY['Ember Nova', 'Kindled Focus', 'Leyline Walk', 'Pyre Heart'], 5),
  ('BROKK', 'Brokk Gearwright', 2, 'siege', 'Master of Engines', ARRAY['Boulder Barrage', 'Reinforced Frames', 'Engine Corps', 'Wallsplitter'], 6),
  ('MARA', 'Mara the Huntress', 2, 'universal', 'Monster Hunter', ARRAY['Hunter''s Mark', 'Trailcraft', 'Hunting Party', 'Apex Predator'], 7),
  ('ALDRIC', 'King Aldric the Unbroken', 3, 'infantry', 'Lion of the Old Crown', ARRAY['Royal Onslaught', 'Lionheart', 'Banner of Kings', 'Unbroken Crown'], 8),
  ('VARKA', 'Varka Dreadlance', 3, 'cavalry', 'Terror of the Plains', ARRAY['Dread Lance', 'Iron Stirrups', 'Endless Riders', 'Trample the Fallen'], 9),
  ('ELOWEN', 'Elowen Starshot', 3, 'archers', 'Moonlit Marksman', ARRAY['Starfall Volley', 'Silver Fletching', 'Moonlit March', 'Comet Arrow'], 10),
  ('MORVANE', 'Morvane the Pyre-Sage', 3, 'mages', 'Keeper of the Pyre', ARRAY['Pyre Storm', 'Ashen Wisdom', 'Cinder Procession', 'Cataclysm'], 11),
  ('RURIK', 'Thane Rurik Wallbreaker', 3, 'siege', 'Breaker of Gates', ARRAY['Ram''s Fury', 'Siegewright', 'Iron Caravan', 'Fall of Walls'], 12),
  ('SERAPHINE', 'Seraphine, the Crimson Crown', 4, 'universal', 'Sovereign of the Realm', ARRAY['Crimson Decree', 'Royal Command', 'Grand Host', 'Sovereign Aura'], 13),
  ('VORTHAK', 'Vorthak the Abyss King', 4, 'mages', 'Lord of the Abyss', ARRAY['Abyssal Rift', 'Void Mantle', 'Legion of Shadow', 'Abyss Unbound'], 14)
ON CONFLICT (key) DO UPDATE SET name = EXCLUDED.name, rarity = EXCLUDED.rarity, class = EXCLUDED.class,
  title = EXCLUDED.title, skills = EXCLUDED.skills, sort = EXCLUDED.sort;

CREATE TABLE IF NOT EXISTS player_heroes (
  player_id uuid NOT NULL REFERENCES players(id) ON DELETE CASCADE,
  hero_key text NOT NULL REFERENCES hero_defs(key),
  stars int NOT NULL DEFAULT 0 CHECK (stars BETWEEN 0 AND 5),
  shards int NOT NULL DEFAULT 0,
  level int NOT NULL DEFAULT 1,
  xp bigint NOT NULL DEFAULT 0,
  skills int[] NOT NULL DEFAULT '{0,0,0,0}',
  PRIMARY KEY (player_id, hero_key)
);
ALTER TABLE player_heroes ENABLE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS "own heroes" ON player_heroes;
CREATE POLICY "own heroes" ON player_heroes FOR SELECT TO authenticated USING (player_id = auth.uid());
GRANT SELECT ON player_heroes TO authenticated;

ALTER TABLE players ADD COLUMN IF NOT EXISTS hero_medals int NOT NULL DEFAULT 0;
ALTER TABLE players ADD COLUMN IF NOT EXISTS hero_tomes int NOT NULL DEFAULT 0;
ALTER TABLE players ADD COLUMN IF NOT EXISTS march_heroes text[] NOT NULL DEFAULT '{}';

-- ===== 58a: hero numbers =====
CREATE OR REPLACE FUNCTION cf_hero_xp_for(p_level int) RETURNS bigint
LANGUAGE sql IMMUTABLE AS $$ SELECT (ARRAY[0,2480,5180,8120,11330,14830,18640,22790,27320,32260,37640,43500,49890,56860,64450,72730,81750,91580,102300,113980,126720,140600,155730,172220,190200,209800,231160,254440,279820,307480,337630,370490,406310,445360,487920,534310,584880,640000,700080,765560,836940,914740,999540,1091980,1192740,1302560,1422270,1552750,1694970,1850000])[LEAST(GREATEST(coalesce(p_level, 1), 1), 50)]::bigint $$;
CREATE OR REPLACE FUNCTION cf_hero_max_level(p_rarity int) RETURNS int LANGUAGE sql IMMUTABLE AS $$ SELECT CASE WHEN p_rarity = 1 THEN 40 ELSE 50 END $$;

-- Shards to go from star s-1 to s (s = 1 is the summon).
CREATE OR REPLACE FUNCTION cf_hero_star_cost(p_rarity int, p_star int) RETURNS int
LANGUAGE sql IMMUTABLE AS $$
  SELECT (CASE LEAST(GREATEST(p_rarity, 1), 4)
    WHEN 1 THEN ARRAY[10, 11, 27, 65, 137] WHEN 2 THEN ARRAY[10, 15, 39, 93, 193]
    WHEN 3 THEN ARRAY[10, 20, 50, 120, 250] ELSE ARRAY[10, 27, 67, 161, 335] END)[LEAST(GREATEST(p_star, 1), 5)]
$$;
CREATE OR REPLACE FUNCTION cf_hero_skill_cap(p_stars int) RETURNS int
LANGUAGE sql IMMUTABLE AS $$ SELECT (ARRAY[0, 3, 5, 7, 9, 10])[LEAST(GREATEST(p_stars, 0), 5) + 1] $$;
-- Skill 1 at 1*, 2 at 2*, 3 at 3*, 4 at 5* (not for Rare).
CREATE OR REPLACE FUNCTION cf_hero_skill_open(p_rarity int, p_stars int, p_idx int) RETURNS boolean
LANGUAGE sql IMMUTABLE AS $$ SELECT CASE p_idx WHEN 4 THEN p_rarity > 1 AND p_stars >= 5 ELSE p_stars >= p_idx END $$;
-- Medals to raise a skill to p_to (2..10).
CREATE OR REPLACE FUNCTION cf_hero_medal_cost(p_rarity int, p_to int) RETURNS int
LANGUAGE sql IMMUTABLE AS $$
  SELECT round((ARRAY[0, 50, 120, 250, 500, 900, 1500, 2500, 4000, 6500])[LEAST(GREATEST(p_to, 1), 10)]
               * (ARRAY[0.5, 0.75, 1.0, 1.35])[LEAST(GREATEST(p_rarity, 1), 4)])::int
$$;
CREATE OR REPLACE FUNCTION cf_hero_star_factor(p_stars int) RETURNS numeric
LANGUAGE sql IMMUTABLE AS $$ SELECT (ARRAY[0, 0.55, 0.65, 0.75, 0.87, 1.0])[LEAST(GREATEST(p_stars, 0), 5) + 1]::numeric $$;

-- One hero's numbers: class, stat % (ATK/DEF/HP), gather %, all-troop %, march capacity, skill-round damage %,
-- awakened damage %, power.
CREATE OR REPLACE FUNCTION cf_hero_stats(h player_heroes, d hero_defs) RETURNS jsonb
LANGUAGE plpgsql IMMUTABLE AS $$
DECLARE r int := d.rarity; lf numeric; sf numeric; s1 int := h.skills[1]; s2 int := h.skills[2]; s3 int := h.skills[3]; s4 int := h.skills[4];
        base numeric; stat numeric; skill numeric := 0; maxsk int;
BEGIN
  IF h.stars < 1 THEN RETURN jsonb_build_object('power', 0, 'class', d.class); END IF;
  lf := LEAST(h.level, cf_hero_max_level(r))::numeric / cf_hero_max_level(r);
  sf := cf_hero_star_factor(h.stars);
  base := lf * sf;
  stat := (ARRAY[10, 16, 24, 32])[r] * base * (0.5 + 0.05 * coalesce(s2, 0));
  IF coalesce(s1, 0) >= 1 THEN
    skill := ((ARRAY[250, 400, 600, 800])[r] + ((ARRAY[500, 850, 1300, 1750])[r] - (ARRAY[250, 400, 600, 800])[r]) * (s1 - 1) / 9.0) * 0.2;
  END IF;
  maxsk := CASE WHEN r = 1 THEN 30 ELSE 40 END;
  RETURN jsonb_build_object('class', d.class, 'stat', round(stat, 2),
    'gather', CASE WHEN r = 1 THEN round(18 * base * (0.5 + 0.05 * coalesce(s2, 0)), 2) ELSE 0 END,
    'all', CASE WHEN r = 4 THEN round(5 * base, 2) ELSE 0 END,
    'march', round((ARRAY[3000, 6000, 10000, 15000])[r] * coalesce(s3, 0) / 10.0),
    'skill', round(skill, 1), 'awaken', CASE WHEN r > 1 THEN 0.5 * coalesce(s4, 0) ELSE 0 END,
    'power', round((ARRAY[18000, 42000, 85000, 140000])[r]
                   * (0.4 * lf + 0.3 * h.stars / 5.0 + 0.3 * (coalesce(s1, 0) + coalesce(s2, 0) + coalesce(s3, 0) + CASE WHEN r > 1 THEN coalesce(s4, 0) ELSE 0 END)::numeric / maxsk)));
END $$;

CREATE OR REPLACE FUNCTION cf_heroes_power(p_id uuid) RETURNS bigint
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT coalesce(sum((cf_hero_stats(h, d)->>'power')::bigint), 0)::bigint
    FROM player_heroes h JOIN hero_defs d ON d.key = h.hero_key WHERE h.player_id = p_id AND h.stars >= 1
$$;

-- What the leading heroes add (up to the Castle's hero slots). Universal heroes give half to every class;
-- garrison heroes give half to every class when defending at home.
CREATE OR REPLACE FUNCTION cf_hero_bonus(p players, p_home boolean DEFAULT false) RETURNS jsonb
LANGUAGE plpgsql STABLE SECURITY DEFINER SET search_path = public AS $$
DECLARE out jsonb := '{}'::jsonb; hh player_heroes; dd hero_defs; s jsonb; k text; f numeric; names jsonb := '[]'::jsonb;
BEGIN
  FOR hh IN SELECT * FROM player_heroes h
              WHERE h.player_id = p.id AND h.stars >= 1 AND h.hero_key = ANY (p.march_heroes[1:cf_hero_slots(p.keep_level)]) LOOP
    SELECT * INTO dd FROM hero_defs WHERE key = hh.hero_key;
    s := cf_hero_stats(hh, dd);
    names := names || to_jsonb(dd.name);
    out := out || jsonb_build_object('march_cap', coalesce((out->>'march_cap')::numeric, 0) + (s->>'march')::numeric,
                                     'gather', coalesce((out->>'gather')::numeric, 0) + (s->>'gather')::numeric);
    FOREACH k IN ARRAY ARRAY['infantry', 'cavalry', 'archers', 'siege', 'mages'] LOOP
      f := CASE WHEN dd.class = k THEN 1 WHEN dd.class = 'universal' THEN 0.5
                WHEN dd.class = 'garrison' AND p_home THEN 0.5 ELSE 0 END;
      out := out || jsonb_build_object(
        'atk_' || k, coalesce((out->>('atk_' || k))::numeric, 0) + f * (s->>'stat')::numeric + (s->>'all')::numeric,
        'def_' || k, coalesce((out->>('def_' || k))::numeric, 0) + f * (s->>'stat')::numeric + (s->>'all')::numeric,
        'hp_' || k, coalesce((out->>('hp_' || k))::numeric, 0) + f * (s->>'stat')::numeric + (s->>'all')::numeric,
        'skill_' || k, coalesce((out->>('skill_' || k))::numeric, 0) + f * (s->>'skill')::numeric,
        'dealt_' || k, coalesce((out->>('dealt_' || k))::numeric, 0) + f * (s->>'awaken')::numeric);
    END LOOP;
  END LOOP;
  RETURN out || jsonb_build_object('names', names);
END $$;

-- Hero XP to every leading hero (capped by the Lord's level and the hero's max level).
CREATE OR REPLACE FUNCTION cf_give_hero_xp(p_id uuid, p_xp bigint) RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE p players; rec record; cap int; nx bigint; nl int;
BEGIN
  IF coalesce(p_xp, 0) <= 0 THEN RETURN; END IF;
  SELECT * INTO p FROM players WHERE id = p_id;
  IF NOT FOUND THEN RETURN; END IF;
  FOR rec IN SELECT h.hero_key, h.xp, d.rarity FROM player_heroes h JOIN hero_defs d ON d.key = h.hero_key
              WHERE h.player_id = p_id AND h.stars >= 1 AND h.hero_key = ANY (p.march_heroes[1:cf_hero_slots(p.keep_level)]) LOOP
    cap := LEAST(cf_hero_max_level(rec.rarity), cf_lord_level(p.honor));
    nx := LEAST(rec.xp + p_xp, cf_hero_xp_for(cap));
    SELECT max(l) INTO nl FROM generate_series(1, cap) l WHERE cf_hero_xp_for(l) <= nx;
    UPDATE player_heroes SET xp = nx, level = GREATEST(nl, 1) WHERE player_id = p_id AND hero_key = rec.hero_key;
  END LOOP;
END $$;

-- Shards {"hero_key": n}, medals, tomes.
CREATE OR REPLACE FUNCTION cf_give_hero_items(p_id uuid, p_shards jsonb, p_medals int, p_tomes int) RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE k text; v text;
BEGIN
  FOR k, v IN SELECT * FROM jsonb_each_text(coalesce(p_shards, '{}'::jsonb)) LOOP
    INSERT INTO player_heroes (player_id, hero_key, shards) VALUES (p_id, k, v::int)
      ON CONFLICT (player_id, hero_key) DO UPDATE SET shards = player_heroes.shards + EXCLUDED.shards;
  END LOOP;
  UPDATE players SET hero_medals = hero_medals + coalesce(p_medals, 0), hero_tomes = hero_tomes + coalesce(p_tomes, 0) WHERE id = p_id;
END $$;

-- A random hero of a rarity.
CREATE OR REPLACE FUNCTION cf_random_hero(p_rarity int) RETURNS text
LANGUAGE sql VOLATILE AS $$ SELECT key FROM hero_defs WHERE rarity = p_rarity ORDER BY random() LIMIT 1 $$;

-- What a monster win drops for heroes: tomes ceil(Lv / 2), medals 10 per bracket, 30% chance of a shard
-- (Lv 1-10 Rare or Epic, 11-20 Epic, 21+ Epic or 20% Legendary).
CREATE OR REPLACE FUNCTION cf_monster_hero_drop(p_id uuid, p_level int) RETURNS jsonb
LANGUAGE plpgsql VOLATILE SECURITY DEFINER SET search_path = public AS $$
DECLARE tomes int := ceil(p_level / 2.0); medals int := 10 * (1 + (LEAST(p_level, 25) - 1) / 5); sh jsonb := '{}'; k text;
BEGIN
  IF random() < 0.30 THEN
    k := cf_random_hero(CASE WHEN p_level <= 10 THEN CASE WHEN random() < 0.5 THEN 1 ELSE 2 END
                             WHEN p_level <= 20 THEN 2 ELSE CASE WHEN random() < 0.2 THEN 3 ELSE 2 END END);
    sh := jsonb_build_object(k, 1);
  END IF;
  PERFORM cf_give_hero_items(p_id, sh, medals, tomes);
  RETURN jsonb_build_object('tomes', tomes, 'medals', medals, 'shards', sh);
END $$;

-- Rally boss win, per participant: shards (tier 1: 2 Epic, 2: 3 Epic, 3: 2 Legendary, 4: 3 Legendary, 5: 2 Sovereign),
-- 100 medals and 10 tomes per tier.
CREATE OR REPLACE FUNCTION cf_boss_hero_drop(p_id uuid, p_tier int) RETURNS jsonb
LANGUAGE plpgsql VOLATILE SECURITY DEFINER SET search_path = public AS $$
DECLARE sh jsonb;
BEGIN
  sh := jsonb_build_object(cf_random_hero(CASE WHEN p_tier <= 2 THEN 2 WHEN p_tier <= 4 THEN 3 ELSE 4 END),
                           (ARRAY[2, 3, 2, 3, 2])[LEAST(GREATEST(p_tier, 1), 5)]);
  PERFORM cf_give_hero_items(p_id, sh, 100 * p_tier, 10 * p_tier);
  RETURN jsonb_build_object('tomes', 10 * p_tier, 'medals', 100 * p_tier, 'shards', sh);
END $$;
REVOKE ALL ON FUNCTION cf_give_hero_xp(uuid, bigint), cf_give_hero_items(uuid, jsonb, int, int), cf_random_hero(int),
  cf_monster_hero_drop(uuid, int), cf_boss_hero_drop(uuid, int), cf_hero_bonus(players, boolean), cf_heroes_power(uuid)
  FROM PUBLIC, anon, authenticated;

-- ===== 58b: what the app calls =====
CREATE OR REPLACE FUNCTION my_heroes() RETURNS jsonb
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT jsonb_build_object('medals', p.hero_medals, 'tomes', p.hero_tomes, 'march', to_jsonb(p.march_heroes),
    'slots', cf_hero_slots(p.keep_level), 'lord_level', cf_lord_level(p.honor),
    'heroes', coalesce((SELECT jsonb_agg(jsonb_build_object('key', h.hero_key, 'stars', h.stars, 'shards', h.shards,
        'level', h.level, 'xp', h.xp, 'skills', to_jsonb(h.skills), 'stats', cf_hero_stats(h, d)) ORDER BY d.sort)
      FROM player_heroes h JOIN hero_defs d ON d.key = h.hero_key WHERE h.player_id = p.id), '[]'::jsonb))
    FROM players p WHERE p.id = auth.uid()
$$;

-- Summon (0 -> 1*) or ascend one star.
CREATE OR REPLACE FUNCTION ascend_hero(p_hero text) RETURNS jsonb
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE me players := cf_me_for_update(); h player_heroes; d hero_defs; cost int; sk int[];
BEGIN
  SELECT * INTO d FROM hero_defs WHERE key = p_hero;
  IF NOT FOUND THEN RAISE EXCEPTION 'Unknown hero.'; END IF;
  SELECT * INTO h FROM player_heroes WHERE player_id = me.id AND hero_key = p_hero FOR UPDATE;
  IF NOT FOUND THEN RAISE EXCEPTION 'You have no % shards yet.', d.name; END IF;
  IF h.stars >= 5 THEN RAISE EXCEPTION '% is already awakened (5 stars).', d.name; END IF;
  cost := cf_hero_star_cost(d.rarity, h.stars + 1);
  IF h.shards < cost THEN RAISE EXCEPTION 'Needs % shards (you have %).', cost, h.shards; END IF;
  sk := h.skills;
  IF h.stars + 1 = 1 THEN sk[1] := GREATEST(sk[1], 1); END IF;
  IF h.stars + 1 = 2 THEN sk[2] := GREATEST(sk[2], 1); END IF;
  IF h.stars + 1 = 3 THEN sk[3] := GREATEST(sk[3], 1); END IF;
  IF h.stars + 1 = 5 AND d.rarity > 1 THEN sk[4] := GREATEST(sk[4], 1); END IF;
  UPDATE player_heroes SET stars = stars + 1, shards = shards - cost, skills = sk WHERE player_id = me.id AND hero_key = p_hero;
  UPDATE players SET power = power WHERE id = me.id;
  RETURN my_heroes();
END $$;

-- Feed XP Tomes (1,000 XP each), up to the Lord's level.
CREATE OR REPLACE FUNCTION use_hero_tomes(p_hero text, p_count int) RETURNS jsonb
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE me players := cf_me_for_update(); h player_heroes; d hero_defs; cap int; need bigint; n int; nx bigint; nl int;
BEGIN
  SELECT * INTO d FROM hero_defs WHERE key = p_hero;
  SELECT * INTO h FROM player_heroes WHERE player_id = me.id AND hero_key = p_hero FOR UPDATE;
  IF NOT FOUND OR h.stars < 1 THEN RAISE EXCEPTION 'Summon the hero first.'; END IF;
  cap := LEAST(cf_hero_max_level(d.rarity), cf_lord_level(me.honor));
  need := cf_hero_xp_for(cap) - h.xp;
  IF need <= 0 THEN RAISE EXCEPTION 'Level % is the cap (hero max, or your Lord level).', cap; END IF;
  n := LEAST(GREATEST(coalesce(p_count, 1), 1), me.hero_tomes, ceil(need / 1000.0)::int);
  IF n <= 0 THEN RAISE EXCEPTION 'No XP Tomes left. Hunt monsters and rally bosses for more.'; END IF;
  nx := LEAST(h.xp + n * 1000, cf_hero_xp_for(cap));
  SELECT max(l) INTO nl FROM generate_series(1, cap) l WHERE cf_hero_xp_for(l) <= nx;
  UPDATE player_heroes SET xp = nx, level = nl WHERE player_id = me.id AND hero_key = p_hero;
  UPDATE players SET hero_tomes = hero_tomes - n WHERE id = me.id;
  UPDATE players SET power = power WHERE id = me.id;
  RETURN my_heroes();
END $$;

CREATE OR REPLACE FUNCTION upgrade_hero_skill(p_hero text, p_skill int) RETURNS jsonb
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE me players := cf_me_for_update(); h player_heroes; d hero_defs; lv int; cost int;
BEGIN
  SELECT * INTO d FROM hero_defs WHERE key = p_hero;
  SELECT * INTO h FROM player_heroes WHERE player_id = me.id AND hero_key = p_hero FOR UPDATE;
  IF NOT FOUND OR p_skill NOT BETWEEN 1 AND 4 OR NOT cf_hero_skill_open(d.rarity, h.stars, p_skill) THEN
    RAISE EXCEPTION 'That skill is locked.';
  END IF;
  lv := h.skills[p_skill];
  IF lv >= cf_hero_skill_cap(h.stars) THEN RAISE EXCEPTION 'Skill level % is the cap at % stars.', lv, h.stars; END IF;
  cost := cf_hero_medal_cost(d.rarity, lv + 1);
  IF me.hero_medals < cost THEN RAISE EXCEPTION 'Needs % skill medals (you have %).', cost, me.hero_medals; END IF;
  UPDATE player_heroes SET skills[p_skill] = lv + 1 WHERE player_id = me.id AND hero_key = p_hero;
  UPDATE players SET hero_medals = hero_medals - cost WHERE id = me.id;
  UPDATE players SET power = power WHERE id = me.id;
  RETURN my_heroes();
END $$;

-- Choose who leads (up to the Castle's hero slots, in order).
CREATE OR REPLACE FUNCTION set_march_heroes(p_heroes text[]) RETURNS jsonb
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE me players := cf_me_for_update(); k text; picked text[] := '{}';
BEGIN
  FOREACH k IN ARRAY coalesce(p_heroes, '{}') LOOP
    CONTINUE WHEN k = ANY (picked);
    IF NOT EXISTS (SELECT 1 FROM player_heroes WHERE player_id = me.id AND hero_key = k AND stars >= 1) THEN
      RAISE EXCEPTION 'You have not summoned that hero.';
    END IF;
    picked := picked || k;
  END LOOP;
  IF cardinality(picked) > cf_hero_slots(me.keep_level) THEN
    RAISE EXCEPTION 'Your Castle has % hero slot(s) (2 at Castle 10, 3 at Castle 20).', cf_hero_slots(me.keep_level);
  END IF;
  UPDATE players SET march_heroes = picked WHERE id = me.id;
  RETURN my_heroes();
END $$;
REVOKE ALL ON FUNCTION my_heroes(), ascend_hero(text), use_hero_tomes(text, int), upgrade_hero_skill(text, int), set_march_heroes(text[]) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION my_heroes(), ascend_hero(text), use_hero_tomes(text, int), upgrade_hero_skill(text, int), set_march_heroes(text[]) TO authenticated;

-- ===== 58c: heroes in the stat snapshot and the battle engine =====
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
  atk0 := cf_parts_sum(cf_atk_parts(p, p_target)) + cf_rstat(r, 'atk_global');                      -- research, talents, gear, title, VIP, alliance
  def0 := cf_parts_sum(cf_def_parts(p)) + cf_rstat(r, 'def_global');
  hp0  := cf_lord_level(p.honor) + CASE WHEN p_home THEN p.keep_level ELSE 0 END                    -- building passive: the Keep guards its own
          + cf_rstat(r, 'hp_global') + cf_gear_stat(g, 'hp_all') + cf_talent_pct(t, 'VITALITY') + heroes;
  b := jsonb_build_object('atk', atk0 + heroes, 'def', def0 + heroes, 'hp', hp0,
    'dealt', CASE WHEN p_rally THEN 18 ELSE 0 END + cf_rstat(r, 'dealt'),
    'red', cf_rstat(r, 'red'),
    'pierce', cf_rstat(r, 'pierce') + cf_gear_stat(g, 'lethality'),
    'charge', cf_rstat(r, 'charge'), 'breach', cf_rstat(r, 'breach'),
    'trap_hp', cf_rstat(r, 'trap_hp') + (cap->>'trap_hp')::numeric, 'hp_infantry', (cap->>'hp_infantry')::numeric, 'wall_buff', p.wall_level * 3,
    'hp_mages', cf_rstat(r, 'hp_mages'), 'pierce_mages', cf_rstat(r, 'pierce_mages'), 'dealt_mages', cf_rstat(r, 'spell'), 'skill_names', coalesce(hb->'names', '[]'::jsonb));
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
                      + cf_talent_pct(t, 'SCHOLARS') + cf_gear_stat(g, 'research_speed'),
    'train_speed', cf_research_bonus(p.id, 'DRILL_DOCTRINE'),                                         -- research + Drillmasters + gear + VIP
    'march_speed', cf_research_bonus(p.id, 'CARTOGRAPHY'),                                            -- research + gear + VIP
    'march_cap', cf_march_base(p.keep_level) + cf_rstat(r, 'march_cap') + cf_talent_pct(t, 'MARSHAL') + coalesce((hb->>'march_cap')::numeric, 0),
    'rally_cap', cf_rally_base(p.alliance_hall_level) + cf_rstat(r, 'rally_cap'),
    'reinforce_cap', cf_embassy_cap(p), 'helps', cf_max_helps(p.embassy_level), 'hero_slots', cf_hero_slots(p.keep_level),
    'watch', p.watchtower_level, 'upkeep', CASE WHEN p.farm_level >= 25 THEN -2 ELSE 0 END, 'free_finish', cf_free_finish_secs(p),
    'trap_cap', cf_player_trap_cap(p), 'wall_hp', cf_wall_hp(p),
    'gather_food', cf_rstat(r, 'gather_food') + cf_talent_pct(t, 'STEWARDS') + cf_gear_stat(g, 'gather_speed') + coalesce((hb->>'gather')::numeric, 0),
    'gather_timber', cf_rstat(r, 'gather_timber') + cf_talent_pct(t, 'STEWARDS') + cf_gear_stat(g, 'gather_speed') + coalesce((hb->>'gather')::numeric, 0),
    'gather_stone', cf_rstat(r, 'gather_stone') + cf_talent_pct(t, 'STEWARDS') + cf_gear_stat(g, 'gather_speed') + coalesce((hb->>'gather')::numeric, 0),
    'gather_gold', cf_rstat(r, 'gather_gold') + cf_talent_pct(t, 'STEWARDS') + cf_gear_stat(g, 'gather_speed') + coalesce((hb->>'gather')::numeric, 0),
    'production', cf_rstat(r, 'food_yield') + cf_talent_pct(t, 'STEWARDS'),
    'trap_atk', cf_gear_stat(g, 'trap_atk'), 'lethality', cf_rstat(r, 'pierce') + cf_gear_stat(g, 'lethality'),
    'beds', cf_player_beds(p), 'lord_level', cf_lord_level(p.honor), 'heroes', cf_heroes_power(p.id), 'hero_bonus', hb, 'gear_power', cf_gear_stat(g, 'power'));
END $$;

CREATE OR REPLACE FUNCTION cf_battle_sim(p_att jsonb, p_att_mult jsonb, p_att_buff jsonb,
  p_def jsonb, p_def_mult jsonb, p_def_buff jsonb, p_wall float8, p_traps jsonb, p_trap_buff float8, p_seed bigint)
RETURNS jsonb LANGUAGE plpgsql IMMUTABLE AS $$
DECLARE
  keys text[] := cf_troop_keys();
  rw int[] := array_fill(9, ARRAY[12]); cnt float8[] := array_fill(0::float8, ARRAY[12]);
  alive float8[]; ea float8[] := array_fill(1::float8, ARRAY[12]); ed float8[] := array_fill(1::float8, ARRAY[12]);
  eh float8[] := array_fill(1::float8, ARRAY[12]); pend float8[]; kills float8[] := array_fill(0::float8, ARRAY[12]);
  tk text[] := cf_trap_keys(); nt int := array_length(cf_trap_keys(), 1); ts record; tr2 record;
  t0 float8[] := (SELECT array_agg(cf_trap_count(p_traps, u.k)::float8 ORDER BY u.o) FROM unnest(cf_trap_keys()) WITH ORDINALITY u(k, o));
  ta float8[]; tpend float8[]; tkills float8 := 0;
  tea float8[] := array_fill(1::float8, ARRAY[8]); ted float8[] := array_fill(1::float8, ARRAY[8]); teh float8[] := array_fill(1::float8, ARRAY[8]);
  i int; j int; s int; me int; en int; rnd int; x int; t int; b record; buf jsonb; sbuf jsonb; mult float8;
  wall float8 := GREATEST(coalesce(p_wall, 0), 0); wall0 float8; rwall float8;
  rounds jsonb := '[]'::jsonb; ev jsonb; flank boolean[]; dealt float8; red float8; lowest int; pierce float8;
  tr int[]; tw float8[]; rowalive float8; share float8; n float8; dmg float8; kk float8; b3 float8; b4 float8;
  rdmg float8[]; rk float8[]; fdmg float8[]; fk float8[]; mdmg float8[]; mk float8[];
  vol float8; vdmg float8; vk float8; tbroken float8; tot_fired float8 := 0; tot_broken float8 := 0;
  a_alive float8; d_alive float8; a0 float8 := 0; d0 float8 := 0; win boolean; anyfav boolean;
  att_str float8 := 0; def_str float8 := 0;
  brk float8 := 1.25 * (1 + coalesce((p_att_buff->>'breach')::float8, 0) / 100);   -- siege vs structures, Wall-Breakers
  thp float8 := 1 + (coalesce((p_def_buff->>'trap_hp')::float8, 0) + coalesce((p_def_buff->>'wall_buff')::float8, 0)) / 100;
BEGIN
  -- build both armies: 1..6 attacker, 7..12 defender
  FOR i IN 1..12 LOOP
    s := CASE WHEN i <= 6 THEN 0 ELSE 1 END;
    b := cf_sim_base(keys[i - s * 6]);
    buf := CASE WHEN s = 0 THEN p_att_buff ELSE p_def_buff END;
    mult := coalesce(((CASE WHEN s = 0 THEN p_att_mult ELSE p_def_mult END) ->> keys[i - s * 6])::float8, 1);   -- the (average) tier
    ts := cf_troop_stat_at(keys[i - s * 6], mult::numeric);
    rw[i] := b.b_row;
    cnt[i] := cf_tq(CASE WHEN s = 0 THEN p_att ELSE p_def END, keys[i - s * 6]);
    ea[i] := GREATEST(1, ts.a * (1 + (coalesce((buf->>'atk')::float8, 0) + coalesce((buf->>('atk_' || keys[i - s * 6]))::float8, 0)) / 100));
    ed[i] := GREATEST(0, ts.d * (1 + (coalesce((buf->>'def')::float8, 0) + coalesce((buf->>('def_' || keys[i - s * 6]))::float8, 0)) / 100));
    eh[i] := GREATEST(1, ts.h * (1 + (coalesce((buf->>'hp')::float8, 0) + coalesce((buf->>('hp_' || keys[i - s * 6]))::float8, 0)) / 100));
    IF s = 0 THEN a0 := a0 + cnt[i]; att_str := att_str + cnt[i] * ea[i] * eh[i] / 10;
    ELSE d0 := d0 + cnt[i]; def_str := def_str + cnt[i] * ea[i] * eh[i] / 10; END IF;
  END LOOP;
  alive := cnt; ta := t0; wall0 := wall;
  FOR t IN 1..nt LOOP
    tr2 := cf_trap_stats(tk[t]);
    tea[t] := tr2.atk * (1 + coalesce(p_trap_buff, 0) / 100);   -- trap research + wall bonus
    ted[t] := tr2.atk * 0.6;
    teh[t] := GREATEST(1, tr2.hp * thp);
  END LOOP;   -- strength counts troops only; the wall and traps are reported on their own

  FOR rnd IN 1..20 LOOP
    a_alive := alive[1] + alive[2] + alive[3] + alive[4] + alive[5] + alive[6];
    d_alive := alive[7] + alive[8] + alive[9] + alive[10] + alive[11] + alive[12];
    EXIT WHEN a_alive <= 0 OR (d_alive <= 0 AND wall <= 0 AND (cf_fsum(ta) <= 0 OR rnd > 5));
    pend := array_fill(0::float8, ARRAY[12]); tpend := array_fill(0::float8, ARRAY[8]);
    rdmg := '{0,0}'; rk := '{0,0}'; fdmg := '{0,0}'; fk := '{0,0}'; mdmg := '{0,0}'; mk := '{0,0}';
    flank := '{f,f}'; rwall := 0; vol := 0; vdmg := 0; vk := 0; tbroken := 0; ev := '[]'::jsonb;

    FOR s IN 0..1 LOOP
      me := s * 6; en := (1 - s) * 6;
      sbuf := CASE WHEN s = 0 THEN p_att_buff ELSE p_def_buff END;
      dealt := coalesce((sbuf->>'dealt')::float8, 0);
      red := coalesce(((CASE WHEN s = 0 THEN p_def_buff ELSE p_att_buff END)->>'red')::float8, 0)
             + CASE WHEN s = 0 AND wall > 0 THEN 8 ELSE 0 END;
      lowest := 9; b3 := 0; b4 := 0;
      FOR j IN en + 1..en + 6 LOOP
        IF alive[j] > 0 AND rw[j] < lowest THEN lowest := rw[j]; END IF;
        IF rw[j] = 3 THEN b3 := b3 + alive[j]; ELSIF rw[j] = 4 THEN b4 := b4 + alive[j]; END IF;
      END LOOP;
      flank[s + 1] := rnd <= 3 AND alive[me + 2] > 0 AND lowest < 9;   -- the cavalry charge

      FOR i IN me + 1..me + 6 LOOP
        CONTINUE WHEN alive[i] <= 0;
        tr := '{}'; tw := '{}';
        IF keys[i - me] = 'siege' AND s = 0 THEN
          -- siege on the wall and the traps
          IF wall > rwall THEN
            rwall := rwall + LEAST(wall - rwall, GREATEST(1, floor(cf_sim_dmg(alive[i], ea[i], 18, 3, dealt, red) * brk)));
          END IF;
          FOR t IN 1..nt LOOP
            CONTINUE WHEN ta[t] - tpend[t] <= 0;
            share := ta[t] / GREATEST(cf_fsum(ta), 1);
            kk := LEAST(ta[t] - tpend[t], floor(cf_sim_dmg(GREATEST(1, round(alive[i] * share)), ea[i], ted[t], 3, dealt, red) * brk / teh[t]));
            tpend[t] := tpend[t] + kk; tbroken := tbroken + kk; kills[i] := kills[i] + kk;
          END LOOP;
        END IF;
        IF keys[i - me] = 'cavalry' AND flank[s + 1] AND lowest < 3 AND b3 + b4 > 0 THEN
          tr := ARRAY[lowest, 3, 4]; tw := ARRAY[0.6, 0.4 * b3 / (b3 + b4), 0.4 * b4 / (b3 + b4)];
        ELSIF lowest < 9 THEN
          tr := ARRAY[lowest]; tw := ARRAY[1.0];
        END IF;
        IF s = 0 AND keys[i - me] <> 'siege' AND wall > rwall THEN
          rwall := rwall + LEAST(wall - rwall, floor(power(alive[i], 0.65) * 0.45));   -- everyone chips at the wall a little
        END IF;
        pierce := coalesce((sbuf->>'pierce')::float8, 0) + coalesce((sbuf->>('pierce_' || keys[i - me]))::float8, 0);

        FOR x IN 1..coalesce(array_length(tr, 1), 0) LOOP
          CONTINUE WHEN tw[x] <= 0;
          rowalive := 0;
          FOR j IN en + 1..en + 6 LOOP IF rw[j] = tr[x] AND alive[j] > 0 THEN rowalive := rowalive + alive[j]; END IF; END LOOP;
          CONTINUE WHEN rowalive <= 0;
          FOR j IN en + 1..en + 6 LOOP
            CONTINUE WHEN rw[j] <> tr[x] OR alive[j] <= 0;
            n := GREATEST(1, round(alive[i] * tw[x] * alive[j] / rowalive));
            dmg := cf_sim_dmg(n, ea[i], ed[j] * GREATEST(0, 1 - pierce / 100), cf_sim_counter(keys[i - me], keys[j - en]),
                   dealt + coalesce((sbuf->>('dealt_' || keys[i - me]))::float8, 0)
                     + CASE WHEN rnd % 4 = 0 THEN coalesce((sbuf->>('skill_' || keys[i - me]))::float8, 0) ELSE 0 END   -- hero active skill (part 58)
                     + CASE WHEN keys[i - me] = 'cavalry' AND flank[s + 1]
                     THEN 10 + coalesce((sbuf->>'charge')::float8, 0) ELSE 0 END, red);
            rdmg[s + 1] := rdmg[s + 1] + dmg;
            kk := LEAST(GREATEST(alive[j] - pend[j], 0), floor(dmg / eh[j]));
            pend[j] := pend[j] + kk; kills[i] := kills[i] + kk; rk[s + 1] := rk[s + 1] + kk;
            IF keys[i - me] = 'cavalry' AND flank[s + 1] THEN fdmg[s + 1] := fdmg[s + 1] + dmg; fk[s + 1] := fk[s + 1] + kk; END IF;
            IF keys[i - me] = 'mages' THEN mdmg[s + 1] := mdmg[s + 1] + dmg; mk[s + 1] := mk[s + 1] + kk; END IF;
          END LOOP;
        END LOOP;
      END LOOP;

      -- the defenders' trap volley, rounds 1-5
      IF s = 1 AND rnd <= 5 AND cf_fsum(ta) > 0 THEN
        lowest := 9;
        FOR j IN 1..6 LOOP IF alive[j] > 0 AND rw[j] < lowest THEN lowest := rw[j]; END IF; END LOOP;
        red := coalesce((p_att_buff->>'red')::float8, 0);
        FOR t IN 1..nt LOOP
          CONTINUE WHEN ta[t] <= 0 OR lowest = 9;
          anyfav := false; rowalive := 0;
          FOR j IN 1..6 LOOP IF alive[j] > 0 AND cf_trap_favors(tk[t], keys[j]) THEN anyfav := true; rowalive := rowalive + alive[j]; END IF; END LOOP;
          IF NOT anyfav THEN
            FOR j IN 1..6 LOOP IF alive[j] > 0 AND rw[j] = lowest THEN rowalive := rowalive + alive[j]; END IF; END LOOP;
          END IF;
          vol := vol + ta[t];
          FOR j IN 1..6 LOOP
            CONTINUE WHEN alive[j] <= 0 OR (anyfav AND NOT cf_trap_favors(tk[t], keys[j])) OR (NOT anyfav AND rw[j] <> lowest);
            dmg := ta[t] * tea[t] * CASE WHEN anyfav THEN 1.30 ELSE 1.0 END * 0.20 * alive[j] / rowalive
                   * GREATEST(0, 1 - red / 100);
            vdmg := vdmg + dmg; rdmg[2] := rdmg[2] + dmg;
            kk := LEAST(GREATEST(alive[j] - pend[j], 0), floor(dmg / eh[j]));
            pend[j] := pend[j] + kk; tkills := tkills + kk; vk := vk + kk; rk[2] := rk[2] + kk;
          END LOOP;
        END LOOP;
      END IF;
    END LOOP;

    -- everything lands at once
    FOR i IN 1..12 LOOP alive[i] := alive[i] - LEAST(alive[i], pend[i]); END LOOP;
    FOR t IN 1..nt LOOP ta[t] := ta[t] - LEAST(ta[t], tpend[t]); END LOOP;
    wall := wall - LEAST(wall, rwall);
    tot_fired := tot_fired + vol; tot_broken := tot_broken + tbroken;
    -- replay events
    FOR s IN 0..1 LOOP
      IF flank[s + 1] AND fdmg[s + 1] > 0 THEN
        ev := ev || jsonb_build_object('k', 'flank', 's', CASE WHEN s = 0 THEN 'att' ELSE 'def' END, 'dmg', round(fdmg[s + 1]), 'kills', fk[s + 1]);
      END IF;
      IF mdmg[s + 1] > 0 THEN
        ev := ev || jsonb_build_object('k', 'mage', 's', CASE WHEN s = 0 THEN 'att' ELSE 'def' END, 'dmg', round(mdmg[s + 1]), 'kills', mk[s + 1]);
      END IF;
    END LOOP;
    IF rnd % 4 = 0 THEN   -- heroes' active skills fire every 4th round
      IF jsonb_array_length(coalesce(p_att_buff->'skill_names', '[]'::jsonb)) > 0 THEN ev := ev || jsonb_build_object('k', 'hero', 's', 'att', 'names', p_att_buff->'skill_names'); END IF;
      IF jsonb_array_length(coalesce(p_def_buff->'skill_names', '[]'::jsonb)) > 0 THEN ev := ev || jsonb_build_object('k', 'hero', 's', 'def', 'names', p_def_buff->'skill_names'); END IF;
    END IF;
    IF vol > 0 THEN ev := ev || jsonb_build_object('k', 'traps', 's', 'def', 'n', vol, 'dmg', round(vdmg), 'kills', vk); END IF;
    IF rwall > 0 OR tbroken > 0 THEN
      ev := ev || jsonb_build_object('k', 'breach', 's', 'att', 'wall', rwall, 'wall_left', round(wall), 'traps', tbroken);
    END IF;
    rounds := rounds || jsonb_build_object('r', rnd, 'ad', round(rdmg[1]), 'dd', round(rdmg[2]), 'ak', rk[1], 'dk', rk[2],
      'fa', flank[1], 'fd', flank[2], 'wd', rwall, 'w', round(wall), 'tf', vol, 'tb', tbroken,
      'aa', alive[1] + alive[2] + alive[3] + alive[4] + alive[5] + alive[6],
      'da', alive[7] + alive[8] + alive[9] + alive[10] + alive[11] + alive[12], 'ev', ev);
  END LOOP;

  a_alive := alive[1] + alive[2] + alive[3] + alive[4] + alive[5] + alive[6];
  d_alive := alive[7] + alive[8] + alive[9] + alive[10] + alive[11] + alive[12];
  win := a_alive > 0 AND (d_alive = 0 OR a_alive / GREATEST(a0, 1) >= d_alive / GREATEST(d0, 1));

  RETURN jsonb_build_object('victory', win, 'rounds', rounds, 'seed', p_seed,
    'att_left', (SELECT jsonb_object_agg(keys[g], alive[g]::bigint) FROM generate_series(1, 6) g),
    'def_left', (SELECT jsonb_object_agg(keys[g - 6], alive[g]::bigint) FROM generate_series(7, 12) g),
    'att_kills', (SELECT jsonb_object_agg(keys[g], kills[g]::bigint) FROM generate_series(1, 6) g),
    'def_kills', (SELECT jsonb_object_agg(keys[g - 6], kills[g]::bigint) FROM generate_series(7, 12) g),
    'trap_kills', tkills::bigint, 'traps_fired', tot_fired::bigint, 'traps_broken', tot_broken::bigint,
    'trap_casualties', (cf_fsum(t0) - cf_fsum(ta))::bigint,
    'traps_left', (SELECT jsonb_object_agg(tk[g], ta[g]::bigint) FROM generate_series(1, nt) g),
    'wall_before', round(wall0), 'wall_after', round(wall),
    'att_str', round(att_str), 'def_str', round(def_str));
END $$;

-- ===== 58d: hero rewards: monsters, bosses, chests, daily chest, PvP =====
CREATE OR REPLACE FUNCTION cf_resolve_monster_march(p_march uuid) RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE m marches; att players; s world_spawns; mr record; c record; v_atk numeric; weak text; share numeric;
        v_left jsonb; v_aw bigint := 0; mats jsonb := '{}'; spd jsonb := '{}'; f bigint := 0; t bigint := 0; lid uuid; hd jsonb := '{}';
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
  mr := cf_monster_row(s.level); weak := cf_monster_weak(s.level);
  share := cf_troop_power(jsonb_build_object(weak, cf_tq(m.troops_json, weak)))::numeric / GREATEST(cf_troop_power(m.troops_json), 1);
  v_atk := m.troop_power * (1 + 0.25 * share) * (1 + cf_tech_level(att.alliance_id, 'ATTACK') * 0.06);
  c := cf_combat(v_atk, s.power);
  v_left := cf_scale_troops(m.troops_json, 1 - c.att_loss);
  PERFORM cf_march_home(m, v_left);
  v_aw := cf_hospitalize(att.id, m.troops_json, v_left, 1.0);   -- PvE: every fallen troop is carried home wounded
  IF c.victory THEN
    f := mr.crate / 2; t := mr.crate - f;
    mats := cf_monster_materials(s.level); spd := jsonb_build_object(mr.sp_min::text, mr.sp_count);
    UPDATE players SET food = LEAST(food + f, 999999999), timber = LEAST(timber + t, 999999999),
           honor = honor + mr.xp, monster_level = GREATEST(monster_level, s.level)
     WHERE id = att.id;
    PERFORM cf_give_speedups(att.id, spd);
    PERFORM cf_give_materials(att.id, mats);
    hd := cf_monster_hero_drop(att.id, s.level);   -- tomes, medals, maybe a shard
    PERFORM cf_give_hero_xp(att.id, mr.xp);         -- leading heroes earn the same XP
    DELETE FROM world_spawns WHERE id = s.id;
  END IF;
  INSERT INTO battle_logs (realm_id, battle_type, attacker_id, attacker_name, attacker_alliance_id,
    defender_name, defender_kind, victory, attacker_power, defender_power, attacker_losses, loot_food, loot_timber, march_id)
  VALUES (m.realm_id, 'RAID', att.id, att.username, att.alliance_id, cf_monster_family(s.level) || ' Lv ' || s.level, 'MONSTER',
    c.victory, round(v_atk), s.power, cf_unit_count(m.troops_json) - cf_unit_count(v_left), f, t, m.id)
  RETURNING id INTO lid;
  UPDATE battle_logs SET details = details || jsonb_build_object('monster', jsonb_build_object('level', s.level, 'weak', weak,
      'weak_share', round(share, 3), 'xp', CASE WHEN c.victory THEN mr.xp ELSE 0 END, 'speedups', spd, 'materials', mats, 'wounded', v_aw, 'hero', hd))
   WHERE id = lid;
END $$;

CREATE OR REPLACE FUNCTION cf_resolve_boss_rally(p_rally uuid) RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE r rallies; p rally_participants; s world_spawns; br record; c record; v_atk numeric; v_total numeric;
        v_left jsonb; v_lost bigint := 0; mats jsonb; lid uuid; n int;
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
  SELECT coalesce(sum(power), 0) INTO v_total FROM rally_participants WHERE rally_id = r.id;
  v_atk := v_total * (1 + cf_tech_level(r.alliance_id, 'ATTACK') * 0.06);
  c := cf_combat(v_atk, s.power);
  FOR p IN SELECT * FROM rally_participants WHERE rally_id = r.id LOOP
    v_left := cf_scale_troops(p.troops_json, 1 - c.att_loss);
    v_lost := v_lost + cf_unit_count(p.troops_json) - cf_unit_count(v_left);
    PERFORM cf_return_troops(p.player_id, v_left);
    PERFORM cf_hospitalize(p.player_id, p.troops_json, v_left, 1.0);
    IF c.victory THEN
      UPDATE players SET food = LEAST(food + br.res / 2, 999999999), timber = LEAST(timber + (br.res - br.res / 2), 999999999),
             honor = honor + br.xp
       WHERE id = p.player_id;
      PERFORM cf_give_speedups(p.player_id, jsonb_build_object(br.sp_min::text, br.sp_count));
      mats := br.mats || CASE WHEN br.chance_grade IS NOT NULL AND random() < br.chance THEN jsonb_build_object(br.chance_grade::text, 1) ELSE '{}' END;
      PERFORM cf_give_materials(p.player_id, mats);
      PERFORM cf_boss_hero_drop(p.player_id, s.level);
      PERFORM cf_give_hero_xp(p.player_id, br.xp);
    END IF;
  END LOOP;
  IF c.victory THEN
    DELETE FROM world_spawns WHERE id = s.id;
    INSERT INTO alliance_chests (player_id, tier, boss_name) SELECT id, br.chest, br.name FROM players WHERE alliance_id = r.alliance_id;
    GET DIAGNOSTICS n = ROW_COUNT;
  END IF;
  INSERT INTO battle_logs (realm_id, battle_type, attacker_id, attacker_name, attacker_alliance_id,
    defender_name, defender_kind, victory, attacker_power, defender_power, attacker_losses, rally_id)
  VALUES (r.realm_id, 'RALLY', r.leader_id, (SELECT username FROM players WHERE id = r.leader_id), r.alliance_id,
    br.name, 'BOSS', c.victory, round(v_atk), s.power, v_lost, r.id)
  RETURNING id INTO lid;
  UPDATE battle_logs SET details = details || jsonb_build_object('boss', jsonb_build_object('tier', s.level, 'name', br.name,
      'xp', CASE WHEN c.victory THEN br.xp ELSE 0 END, 'res', CASE WHEN c.victory THEN br.res ELSE 0 END,
      'speedups', CASE WHEN c.victory THEN jsonb_build_object(br.sp_min::text, br.sp_count) ELSE '{}' END,
      'materials', CASE WHEN c.victory THEN br.mats ELSE '{}' END, 'chest', CASE WHEN c.victory THEN br.chest END))
   WHERE id = lid;
  PERFORM cf_system_message(r.alliance_id, left(CASE WHEN c.victory
    THEN format('%s has fallen! Every member gets a %s Alliance Chest.', br.name, initcap(lower(br.chest)))
    ELSE format('The rally could not bring down %s.', br.name) END, 300), 'RALLY');
END $$;

CREATE OR REPLACE FUNCTION open_alliance_chests() RETURNS jsonb
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE me players := cf_me_for_update(); c alliance_chests; r record; tot jsonb := '{"chests": 0, "food": 0, "timber": 0, "stone": 0, "gold": 0}';
BEGIN
  FOR c IN SELECT * FROM alliance_chests WHERE player_id = me.id AND opened_at IS NULL ORDER BY created_at LIMIT 50 LOOP
    r := cf_chest_row(c.tier);
    UPDATE players SET food = LEAST(food + r.food, 999999999), timber = LEAST(timber + r.timber, 999999999),
                       stone = LEAST(stone + r.stone, 999999999), gold = LEAST(gold + r.gold, 999999999) WHERE id = me.id;
    PERFORM cf_give_speedups(me.id, r.speed);
    PERFORM cf_give_materials(me.id, r.mats);
    PERFORM cf_give_hero_items(me.id, '{}'::jsonb,   -- skill medals and XP tomes by chest tier
      CASE c.tier WHEN 'BRONZE' THEN 50 WHEN 'IRON' THEN 100 WHEN 'SILVER' THEN 200 WHEN 'GOLD' THEN 400 ELSE 800 END,
      CASE c.tier WHEN 'BRONZE' THEN 2 WHEN 'IRON' THEN 5 WHEN 'SILVER' THEN 10 WHEN 'GOLD' THEN 20 ELSE 40 END);
    UPDATE alliance_chests SET opened_at = now() WHERE id = c.id;
    tot := tot || jsonb_build_object('chests', (tot->>'chests')::int + 1, 'food', (tot->>'food')::bigint + r.food,
      'timber', (tot->>'timber')::bigint + r.timber, 'stone', (tot->>'stone')::bigint + r.stone, 'gold', (tot->>'gold')::bigint + r.gold);
  END LOOP;
  RETURN tot;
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
    honor = honor + 2 * cf_quest_xp(cf_lord_level(p.honor)),
    daily_claimed = daily_claimed || '"CHEST"'::jsonb
  WHERE id = p.id RETURNING * INTO p;
  RETURN p;
END $$;

CREATE OR REPLACE FUNCTION cf_lord_xp_on_battle() RETURNS trigger
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE d jsonb := NEW.details; lost jsonb; nl int; grade int; qty int; rp record;
BEGIN
  IF NEW.defender_kind = 'PLAYER' AND d IS NOT NULL AND NEW.battle_type IN ('RAID', 'RALLY') THEN
    -- attacker: the defenders they took down; defender: the attackers they took down
    SELECT jsonb_object_agg(k, GREATEST(cf_tq(d->'def_before', k) - cf_tq(d->'def_left', k), 0)) INTO lost FROM unnest(cf_troop_keys()) k;
    UPDATE players SET honor = honor + cf_pvp_xp(lost, d->'def_tiers') WHERE id = NEW.attacker_id;
    PERFORM cf_give_hero_xp(NEW.attacker_id, cf_pvp_xp(lost, d->'def_tiers'));
    SELECT jsonb_object_agg(k, GREATEST(cf_tq(d->'att_sent', k) - cf_tq(d->'att_left', k), 0)) INTO lost FROM unnest(cf_troop_keys()) k;
    IF NEW.defender_id IS NOT NULL THEN
      UPDATE players SET honor = honor + cf_pvp_xp(lost, d->'att_tiers') WHERE id = NEW.defender_id;
      PERFORM cf_give_hero_xp(NEW.defender_id, cf_pvp_xp(lost, d->'att_tiers'));
    END IF;
  ELSIF NEW.defender_kind = 'BASTION' THEN
    SELECT n.level INTO nl FROM world_nodes n
     WHERE n.id = coalesce((SELECT target_id FROM marches WHERE id = NEW.march_id), (SELECT target_id FROM rallies WHERE id = NEW.rally_id));
    nl := coalesce(nl, 1);
    grade := CASE WHEN nl <= 5 THEN 1 WHEN nl <= 12 THEN 2 WHEN nl <= 20 THEN 3 ELSE 4 END;
    qty := CASE WHEN NEW.victory THEN 1 + nl / 2 ELSE 0 END;
    IF NEW.rally_id IS NOT NULL THEN
      FOR rp IN SELECT player_id FROM rally_participants WHERE rally_id = NEW.rally_id LOOP
        UPDATE players SET honor = honor + cf_monster_xp(nl),
               materials = materials || jsonb_build_object(grade::text, coalesce((materials->>grade::text)::int, 0) + qty)
         WHERE id = rp.player_id;
      END LOOP;
    ELSE
      UPDATE players SET honor = honor + cf_monster_xp(nl),
             materials = materials || jsonb_build_object(grade::text, coalesce((materials->>grade::text)::int, 0) + qty)
       WHERE id = NEW.attacker_id;
    END IF;
  END IF;
  RETURN NEW;
END $$;

-- Power: heroes count, and each Lord level is worth 2,000.
CREATE OR REPLACE FUNCTION cf_power_trigger() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
  NEW.power := cf_bld_power('KEEP', NEW.keep_level) + cf_bld_power('WALL', NEW.wall_level) + cf_bld_power('ACADEMY', NEW.academy_level)
    + cf_bld_power('STOREHOUSE', NEW.storehouse_level) + cf_bld_power('WATCHTOWER', NEW.watchtower_level)
    + cf_bld_power('BARRACKS', NEW.barracks_level) + cf_bld_power('STABLES', NEW.stables_level) + cf_bld_power('ARCHERY', NEW.archery_level)
    + cf_bld_power('SIEGE', NEW.siege_level) + cf_bld_power('MAGE_SPIRE', NEW.mage_spire_level) + cf_bld_power('HOSPITAL', NEW.hospital_level)
    + cf_bld_power('DRILL', NEW.drill_level) + cf_bld_power('ALLIANCE_HALL', NEW.alliance_hall_level) + cf_bld_power('EMBASSY', NEW.embassy_level)
    + cf_bld_power('FORGE', NEW.forge_level)
    + cf_bld_power('FARM', NEW.farm_level) + cf_bld_power('LUMBER', NEW.lumber_level) + cf_bld_power('QUARRY', NEW.quarry_level)
    + cf_bld_power('MINT', NEW.mint_level)
    + cf_tiered_power(cf_player_troops(NEW), NEW.troop_tiers)
    + cf_traps_power(NEW.traps)
    + round(cf_gear_kind(NEW.gear_stats, 'power'))
    + cf_heroes_power(NEW.id)
    + cf_lord_level(NEW.honor) * 2000   -- Lord level (XP itself is far too big to count 1:1)
    + cf_research_power(NEW.research);
  RETURN NEW;
END $$;

-- Starter heroes for everyone: 10 shards of Bramble (Rare) and Mara (Epic) to summon them, 500 medals, 20 tomes.
CREATE OR REPLACE FUNCTION cf_hero_starter() RETURNS trigger
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
BEGIN
  PERFORM cf_give_hero_items(NEW.id, '{"BRAMBLE": 10, "MARA": 10}'::jsonb, 500, 20);
  RETURN NEW;
END $$;
DROP TRIGGER IF EXISTS trg_hero_starter ON players;
CREATE TRIGGER trg_hero_starter AFTER INSERT ON players FOR EACH ROW EXECUTE FUNCTION cf_hero_starter();
DO $$
BEGIN
  IF NOT EXISTS (SELECT 1 FROM pg_proc WHERE proname = 'cf_heroes_migrated_58') THEN
    PERFORM cf_give_hero_items(id, '{"BRAMBLE": 10, "MARA": 10}'::jsonb, 500, 20) FROM players;
    EXECUTE 'CREATE FUNCTION cf_heroes_migrated_58() RETURNS boolean LANGUAGE sql IMMUTABLE AS $f$ SELECT true $f$';
  END IF;
END $$;
UPDATE players SET power = power;   -- recount power (Lord level x 2,000, heroes)
