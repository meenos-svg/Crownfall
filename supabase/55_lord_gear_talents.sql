-- ===== 55: Lord level 1-50, the 215-point talent trees, 6-slot equipment and the stat snapshot =====

-- ===== 55a: Lord XP (honor) and level =====
-- XP to reach each level (total 6,250,000 at Lv 50). Per level: Lv 1-10 500 -> 4,500, 11-20 6,000 -> 24,000,
-- 21-30 30,000 -> 95,000, 31-40 115,000 -> 280,000, 41-50 310,000 -> 425,000.
CREATE OR REPLACE FUNCTION cf_lord_level_honor(p_level int) RETURNS bigint
LANGUAGE sql IMMUTABLE AS $$ SELECT (ARRAY[0, 500, 1500, 3000, 5000, 7500, 10500, 14000, 18000, 22500, 28500, 36500, 46500, 58500, 72500, 88500, 106500, 126500, 148500, 172500, 202500, 239722, 284166, 335833, 394722, 460833, 534166, 614722, 702500, 797500, 912500, 1043180, 1191126, 1356991, 1541213, 1744126, 1965998, 2207057, 2467500, 2747500, 3057500, 3368862, 3684383, 4006899, 4339271, 4684374, 5045097, 5424337, 5825000, 6250000])[LEAST(GREATEST(coalesce(p_level, 1), 1), 50)]::bigint $$;

CREATE OR REPLACE FUNCTION cf_lord_level(p_honor bigint) RETURNS int
LANGUAGE sql IMMUTABLE AS $$
  SELECT coalesce(max(l), 1) FROM generate_series(1, 50) l WHERE coalesce(p_honor, 0) >= cf_lord_level_honor(l)
$$;

-- Talent points earned by a level: +3 a level to 10, +4 to 30, +5 to 50 (+8 more at 50): 215 in all.
CREATE OR REPLACE FUNCTION cf_talent_points(p_level int) RETURNS int
LANGUAGE sql IMMUTABLE AS $$ SELECT (ARRAY[0, 3, 6, 9, 12, 15, 18, 21, 24, 27, 31, 35, 39, 43, 47, 51, 55, 59, 63, 67, 71, 75, 79, 83, 87, 91, 95, 99, 103, 107, 112, 117, 122, 127, 132, 137, 142, 147, 152, 157, 162, 167, 172, 177, 182, 187, 192, 197, 202, 215])[LEAST(GREATEST(coalesce(p_level, 1), 1), 50)] $$;

-- Gear grade each Lord level allows: Common 1, Rare 10, Epic 20, Legendary 32, Sovereign 42.
CREATE OR REPLACE FUNCTION cf_grade_lord_level(p_grade int) RETURNS int
LANGUAGE sql IMMUTABLE AS $$ SELECT (ARRAY[1, 10, 20, 32, 42])[LEAST(GREATEST(p_grade, 1), 5)] $$;

-- Daily quest XP by level bracket: 500 / 1,500 / 4,000 / 8,000 / 12,000.
CREATE OR REPLACE FUNCTION cf_quest_xp(p_level int) RETURNS int
LANGUAGE sql IMMUTABLE AS $$
  SELECT CASE WHEN p_level <= 10 THEN 500 WHEN p_level <= 20 THEN 1500 WHEN p_level <= 30 THEN 4000 WHEN p_level <= 40 THEN 8000 ELSE 12000 END
$$;

-- Monster hunt XP by monster level: 1-5 350 -> 1,400, 6-12 1,800 -> 5,200, 13-20 6,500 -> 16,000, 21-25 19,000 -> 32,000.
CREATE OR REPLACE FUNCTION cf_monster_xp(p_level int) RETURNS int
LANGUAGE sql IMMUTABLE AS $$
  SELECT round(CASE WHEN l <= 5 THEN 350 + (1400 - 350) * (l - 1) / 4.0
                    WHEN l <= 12 THEN 1800 + (5200 - 1800) * (l - 6) / 6.0
                    WHEN l <= 20 THEN 6500 + (16000 - 6500) * (l - 13) / 7.0
                    ELSE 19000 + (32000 - 19000) * (l - 21) / 4.0 END)::int
    FROM (SELECT LEAST(GREATEST(coalesce(p_level, 1), 1), 25) AS l) x
$$;

-- PvP XP per enemy troop killed or wounded, by its tier: 0.04 / 0.08 / 0.18 / 0.38.
CREATE OR REPLACE FUNCTION cf_pvp_xp(p_lost jsonb, p_tiers jsonb) RETURNS bigint
LANGUAGE sql IMMUTABLE AS $$
  SELECT coalesce(round(sum(GREATEST(cf_tq(p_lost, k), 0) * (ARRAY[0.04, 0.08, 0.18, 0.38])[cf_troop_tier(coalesce(p_tiers, '{}'::jsonb), k)])), 0)::bigint
    FROM unnest(cf_troop_keys()) k
$$;

-- Old honor is moved onto the new curve so nobody loses levels (old: 400 x (1.25^(lv-1) - 1), max 40).
DO $$
DECLARE r record; ol int; o0 numeric; o1 numeric; frac numeric;
BEGIN
  IF EXISTS (SELECT 1 FROM pg_proc WHERE proname = 'cf_lord_xp_migrated') THEN RETURN; END IF;
  FOR r IN SELECT id, honor FROM players WHERE honor > 0 LOOP
    SELECT coalesce(max(l), 1) INTO ol FROM generate_series(1, 40) l WHERE r.honor >= round(400 * (power(1.25::numeric, l - 1) - 1));
    o0 := round(400 * (power(1.25::numeric, ol - 1) - 1)); o1 := round(400 * (power(1.25::numeric, ol) - 1));
    frac := LEAST(GREATEST((r.honor - o0) / GREATEST(o1 - o0, 1), 0), 0.999);
    UPDATE players SET honor = cf_lord_level_honor(ol) + floor((cf_lord_level_honor(LEAST(ol + 1, 50)) - cf_lord_level_honor(ol)) * frac)
     WHERE id = r.id;
  END LOOP;
END $$;
CREATE OR REPLACE FUNCTION cf_lord_xp_migrated() RETURNS boolean LANGUAGE sql IMMUTABLE AS $$ SELECT true $$;

-- ===== 55b: the talent trees (215 points at Lv 50) =====
-- War (122 points):     WARLORD All troop ATK 1.5% x 30 = +45%   SHIELDWALL All troop DEF 1.5% x 30 = +45%
--                       VITALITY All troop HP 1.25% x 32 = +40%  MARSHAL March capacity +500 x 30 = +15,000
-- Economy (105 points): MASONS Construction 2.2% x 25 = +55%      SCHOLARS Research 2.2% x 25 = +55%
--                       DRILLMASTERS Training 2% x 25 = +50%      STEWARDS Production & gathering 2% x 30 = +60%
-- 122 + 105 > 215, so lords pick a lean, and swap presets (55e). Siege Master, Field Surgeons and Caravan
-- Logistics are retired and their points handed back.
DROP FUNCTION IF EXISTS cf_talent_per_rank(text);
CREATE FUNCTION cf_talent_per_rank(p_key text) RETURNS numeric
LANGUAGE sql IMMUTABLE AS $$
  SELECT CASE p_key WHEN 'WARLORD' THEN 1.5 WHEN 'SHIELDWALL' THEN 1.5 WHEN 'VITALITY' THEN 1.25 WHEN 'MARSHAL' THEN 500
                    WHEN 'MASONS' THEN 2.2 WHEN 'SCHOLARS' THEN 2.2 WHEN 'DRILLMASTERS' THEN 2 WHEN 'STEWARDS' THEN 2 END
$$;

CREATE OR REPLACE FUNCTION cf_talent_max(p_key text) RETURNS int
LANGUAGE sql IMMUTABLE AS $$
  SELECT CASE p_key WHEN 'WARLORD' THEN 30 WHEN 'SHIELDWALL' THEN 30 WHEN 'VITALITY' THEN 32 WHEN 'MARSHAL' THEN 30
                    WHEN 'MASONS' THEN 25 WHEN 'SCHOLARS' THEN 25 WHEN 'DRILLMASTERS' THEN 25 WHEN 'STEWARDS' THEN 30 END
$$;

DROP FUNCTION IF EXISTS cf_talent_pct(jsonb, text);
CREATE FUNCTION cf_talent_pct(t jsonb, p_key text) RETURNS numeric
LANGUAGE sql IMMUTABLE AS $$
  SELECT coalesce(LEAST(GREATEST(coalesce((t ->> p_key)::int, 0), 0), coalesce(cf_talent_max(p_key), 0)) * cf_talent_per_rank(p_key), 0)
$$;

CREATE OR REPLACE FUNCTION cf_talents_spent(t jsonb) RETURNS int
LANGUAGE sql IMMUTABLE AS $$
  SELECT coalesce(sum(LEAST(GREATEST(value::int, 0), cf_talent_max(key))), 0)::int
    FROM jsonb_each_text(coalesce(t, '{}'::jsonb)) WHERE cf_talent_max(key) IS NOT NULL
$$;

-- Retired talents go back into the pool.
UPDATE players SET talents = talents - 'SIEGE_MASTER' - 'SURGEONS' - 'LOGISTICS'
 WHERE talents ?| ARRAY['SIEGE_MASTER', 'SURGEONS', 'LOGISTICS'];

CREATE OR REPLACE FUNCTION learn_talent(p_key text) RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE p players := cf_me_for_update(); cur int;
BEGIN
  IF cf_talent_max(p_key) IS NULL THEN RAISE EXCEPTION 'Unknown talent %', p_key; END IF;
  cur := coalesce((p.talents ->> p_key)::int, 0);
  IF cur >= cf_talent_max(p_key) THEN RAISE EXCEPTION 'That talent is at its highest rank.'; END IF;
  IF cf_talents_spent(p.talents) >= cf_talent_points(cf_lord_level(p.honor)) THEN
    RAISE EXCEPTION 'No talent points left. Earn Lord XP to raise your lord''s level.';
  END IF;
  UPDATE players SET talents = talents || jsonb_build_object(p_key, cur + 1) WHERE id = p.id RETURNING * INTO p;
  RETURN p;
END $$;
REVOKE ALL ON FUNCTION learn_talent(text) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION learn_talent(text) TO authenticated;

-- Talents that used to feed old bonuses: Field Surgeons and Caravan Logistics are gone, so beds and march
-- speed stop reading them (cf_talent_pct returns 0 for them now).

ALTER TABLE players ADD COLUMN IF NOT EXISTS gear_stats jsonb NOT NULL DEFAULT '{}'::jsonb;
CREATE OR REPLACE FUNCTION cf_gear_stat(p_stats jsonb, p_key text) RETURNS numeric
LANGUAGE sql IMMUTABLE AS $$ SELECT coalesce((p_stats->>p_key)::numeric, 0) $$;
CREATE OR REPLACE FUNCTION cf_gear_kind(p_stats jsonb, p_kind text) RETURNS numeric
LANGUAGE sql IMMUTABLE AS $$
  SELECT CASE p_kind WHEN 'atk' THEN cf_gear_stat(p_stats, 'atk_all') WHEN 'def' THEN cf_gear_stat(p_stats, 'def_all')
                     WHEN 'hp' THEN cf_gear_stat(p_stats, 'hp_all') WHEN 'power' THEN cf_gear_stat(p_stats, 'power') ELSE 0 END
$$;

-- ===== 55f: older formulas read the new gear and talents =====

CREATE OR REPLACE FUNCTION cf_atk_parts(p players, p_target text) RETURNS jsonb
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT jsonb_build_object(
    'research', coalesce((p.research->>'WEAPON_FORGING')::int, 0) * (cf_research_def('WEAPON_FORGING')).per_level
              + CASE WHEN p_target IN ('STRONGHOLD','LANDMARK','CAMP') THEN coalesce((p.research->>'SIEGECRAFT')::int, 0) * (cf_research_def('SIEGECRAFT')).per_level ELSE 0 END,
    'talents',  cf_talent_pct(p.talents, 'WARLORD'),
    'gear',     cf_gear_kind(p.gear_stats, 'atk'),
    'title',    cf_title_pct(p.id, 'atk') - cf_vip_pct(p.id, 'atk'),
    'vip',      cf_vip_pct(p.id, 'atk'),
    'alliance', cf_tech_level(p.alliance_id, 'ATTACK') * 6)
$$;

CREATE OR REPLACE FUNCTION cf_def_parts(p players) RETURNS jsonb
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT jsonb_build_object(
    'gear',     cf_gear_kind(p.gear_stats, 'def'),
    'talents',  cf_talent_pct(p.talents, 'SHIELDWALL'),
    'research', coalesce((p.research->>'IRON_DISCIPLINE')::int, 0) * 3,
    'title',    cf_title_pct(p.id, 'def') - cf_vip_pct(p.id, 'def'),
    'vip',      cf_vip_pct(p.id, 'def'),
    'alliance', cf_tech_level(p.alliance_id, 'DEFENSE') * 6,
    'wall_level', p.wall_level,
    'wall_power', round(p.wall_level * 120 * (1 + coalesce((p.research->>'FORTIFICATION')::int, 0) * 0.10)),
    'keep_power', p.keep_level * 60,
    'traps', p.traps)
$$;

CREATE OR REPLACE FUNCTION cf_attack_bonus(p_player uuid, p_target_type text) RETURNS numeric
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT GREATEST(0.1, 1 + (cf_research_bonus(p_player, 'WEAPON_FORGING')
            + CASE WHEN p_target_type IN ('STRONGHOLD','LANDMARK','CAMP') THEN cf_research_bonus(p_player, 'SIEGECRAFT') ELSE 0 END
            + CASE WHEN p_target_type = 'DRAGON' THEN cf_research_bonus(p_player, 'DRAGONLORE') ELSE 0 END
            + (SELECT cf_gear_kind(gear_stats, 'atk') FROM players WHERE id = p_player)
            + cf_title_pct(p_player, 'atk')) / 100)
$$;

CREATE OR REPLACE FUNCTION cf_wall_defense(d players, army jsonb) RETURNS numeric
LANGUAGE plpgsql STABLE AS $$
DECLARE n numeric := GREATEST(cf_unit_count(army), 1);
BEGIN
  RETURN d.wall_level * 120 * (1 + coalesce((d.research->>'FORTIFICATION')::int, 0) * 0.10)
    + (1 + coalesce((d.research->>'TRAPCRAFT')::int, 0) * 0.05) * (cf_trap_count(d.traps, 'SPIKES')    * 14 * (1 + 0.5 * cf_tq(army, 'cavalry') / n)
    + cf_trap_count(d.traps, 'OIL')       * 20 * (1 + 0.5 * (cf_tq(army, 'infantry') + cf_tq(army, 'pikemen')) / n)
    + cf_trap_count(d.traps, 'CROSSBOWS') * 30 * (1 + 0.5 * (cf_tq(army, 'archers') + cf_tq(army, 'siege') + cf_tq(army, 'mages')) / n))
    + cf_tiered_power(cf_player_troops(d), d.troop_tiers)
      * (cf_gear_kind(d.gear_stats, 'def') + cf_talent_pct(d.talents, 'SHIELDWALL') + cf_title_pct(d.id, 'def') + coalesce((d.research->>'IRON_DISCIPLINE')::int, 0) * 3) / 100;
END $$;

CREATE OR REPLACE FUNCTION cf_power_trigger() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
  NEW.power := NEW.keep_level * 450
    + (NEW.barracks_level + NEW.stables_level + NEW.archery_level + NEW.siege_level + NEW.alliance_hall_level
       + NEW.drill_level + NEW.academy_level + NEW.watchtower_level + NEW.hospital_level + NEW.wall_level + NEW.forge_level
       + NEW.storehouse_level) * 160
    + (NEW.farm_level + NEW.lumber_level + NEW.quarry_level + NEW.mint_level) * 110
    + cf_tiered_power(cf_player_troops(NEW), NEW.troop_tiers)
    + cf_traps_power(NEW.traps)
    + round(cf_gear_kind(NEW.gear_stats, 'power'))
    + cf_lord_level(NEW.honor) * 1000   -- Lord level (XP itself is far too big to count 1:1)
    + cf_research_power(NEW.research);
  RETURN NEW;
END $$;

CREATE OR REPLACE FUNCTION cf_research_bonus(p_player uuid, p_key text) RETURNS numeric
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT coalesce((research->>p_key)::int, 0)
         * coalesce((SELECT per_level FROM research_nodes WHERE key = p_key), (cf_research_def(p_key)).per_level)
       + CASE p_key
           WHEN 'MASONRY'        THEN cf_talent_pct(talents, 'MASONS') + cf_title_pct(id, 'eco') + cf_rstat(research, 'build_speed') + cf_gear_stat(gear_stats, 'build_speed')
                                  + LEAST(GREATEST(academy_level, 1), 5)   -- Academy passive
           WHEN 'DRILL_DOCTRINE' THEN cf_talent_pct(talents, 'DRILLMASTERS') + cf_vip_pct(id, 'train') + cf_rstat(research, 'train_speed') + cf_gear_stat(gear_stats, 'train_speed')
           WHEN 'CARTOGRAPHY'    THEN cf_talent_pct(talents, 'LOGISTICS') + cf_vip_pct(id, 'march') + cf_rstat(research, 'march_speed') + cf_gear_stat(gear_stats, 'march_speed')
           WHEN 'WEAPON_FORGING' THEN cf_talent_pct(talents, 'WARLORD')
           WHEN 'SIEGECRAFT'     THEN cf_talent_pct(talents, 'SIEGE_MASTER')
           WHEN 'DRAGONLORE'     THEN cf_rstat(research, 'monster')
           WHEN 'HERBOLOGY'      THEN cf_rstat(research, 'heal_cost')
           WHEN 'FOOD_YIELD'     THEN cf_talent_pct(talents, 'STEWARDS') + cf_title_pct(id, 'eco') + cf_vip_pct(id, 'yield') + cf_rstat(research, 'food_yield')
           WHEN 'TIMBER_YIELD'   THEN cf_talent_pct(talents, 'STEWARDS') + cf_title_pct(id, 'eco') + cf_vip_pct(id, 'yield') + cf_rstat(research, 'timber_yield')
           WHEN 'STONE_YIELD'    THEN cf_talent_pct(talents, 'STEWARDS') + cf_title_pct(id, 'eco') + cf_vip_pct(id, 'yield') + cf_rstat(research, 'stone_yield')
           WHEN 'GOLD_YIELD'     THEN cf_talent_pct(talents, 'STEWARDS') + cf_title_pct(id, 'eco') + cf_vip_pct(id, 'yield') + cf_rstat(research, 'gold_yield')
           ELSE 0 END
    FROM players WHERE id = p_player
$$;

-- ===== 55c: six-slot equipment =====
-- Slots: MAIN_HAND, OFF_HAND, HELMET, CHEST, BOOTS, ACCESSORY. Grades 1 Common .. 5 Sovereign (Lord Lv 1/10/20/32/42).
-- Each piece rolls 2 primary stats + 1 secondary stat, by slot and focus (WAR or ECONOMY):
--   MAIN_HAND  class ATK + class ATK          | secondary: class ATK or Lethality
--   OFF_HAND   class ATK + class DEF          | secondary: March Speed or Trap ATK
--   HELMET     All HP + class DEF             | secondary: class DEF (war) or Research / Construction Speed (economy)
--   CHEST      class DEF + All HP             | secondary: class DEF
--   BOOTS      March Speed + Gathering Speed  | secondary: class ATK (war) or Construction Speed (economy)
--   ACCESSORY  war: All ATK + All HP, secondary All DEF; economy: Construction + Research, secondary Training Speed
-- Ranges (percent): primary C 2-4, R 5-8.5, E 10-15, L 17-24, S 26-35; secondary C 1-2, R 2.5-4.5, E 5-8,
-- L 8.5-13, S 13-18; speed/economy stats C 3-6, R 7-12, E 13-20, L 22-32, S 34-45.
-- Power per piece: 1,200 / 3,800 / 11,500 / 32,000 / 85,000. 4+ Sovereign pieces equipped: +15% ATK, DEF and HP.
-- Forging takes 6 materials of the grade + Gold; materials drop from monster hunts (bastions) and fuse 4:1 upward.

CREATE TABLE IF NOT EXISTS gear_items (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  player_id uuid NOT NULL REFERENCES players(id) ON DELETE CASCADE,
  slot text NOT NULL,
  grade int NOT NULL CHECK (grade BETWEEN 1 AND 5),
  focus text NOT NULL DEFAULT 'WAR',
  stats jsonb NOT NULL DEFAULT '{}'::jsonb,
  created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS gear_items_player ON gear_items (player_id);
ALTER TABLE gear_items ENABLE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS gear_items_read ON gear_items;
CREATE POLICY gear_items_read ON gear_items FOR SELECT USING (player_id = auth.uid());
GRANT SELECT ON gear_items TO authenticated;

ALTER TABLE players ADD COLUMN IF NOT EXISTS gear_stats jsonb NOT NULL DEFAULT '{}'::jsonb;
ALTER TABLE players ADD COLUMN IF NOT EXISTS equipped jsonb NOT NULL DEFAULT '{}'::jsonb;
ALTER TABLE players ADD COLUMN IF NOT EXISTS materials jsonb NOT NULL DEFAULT '{}'::jsonb;
ALTER TABLE players ADD COLUMN IF NOT EXISTS presets jsonb NOT NULL DEFAULT '{}'::jsonb;
ALTER TABLE players ADD COLUMN IF NOT EXISTS active_preset text;

CREATE OR REPLACE FUNCTION cf_gear_slots() RETURNS text[]
LANGUAGE sql IMMUTABLE AS $$ SELECT ARRAY['MAIN_HAND','OFF_HAND','HELMET','CHEST','BOOTS','ACCESSORY'] $$;

CREATE OR REPLACE FUNCTION cf_gear_piece_power(p_grade int) RETURNS int
LANGUAGE sql IMMUTABLE AS $$ SELECT (ARRAY[1200, 3800, 11500, 32000, 85000])[LEAST(GREATEST(p_grade, 1), 5)] $$;

CREATE OR REPLACE FUNCTION cf_gear_forge_gold(p_grade int) RETURNS int
LANGUAGE sql IMMUTABLE AS $$ SELECT (ARRAY[5000, 20000, 75000, 250000, 800000])[LEAST(GREATEST(p_grade, 1), 5)] $$;

-- A random value in the grade's range for a kind of stat: P primary, S secondary, U speed/economy.
CREATE OR REPLACE FUNCTION cf_gear_range(p_grade int, p_kind text) RETURNS numeric
LANGUAGE sql VOLATILE AS $$
  SELECT round((lo + random() * (hi - lo))::numeric, 1) FROM (SELECT
    (CASE p_kind WHEN 'P' THEN ARRAY[2, 5, 10, 17, 26] WHEN 'S' THEN ARRAY[1, 2.5, 5, 8.5, 13] ELSE ARRAY[3, 7, 13, 22, 34] END)[LEAST(GREATEST(p_grade, 1), 5)] AS lo,
    (CASE p_kind WHEN 'P' THEN ARRAY[4, 8.5, 15, 24, 35] WHEN 'S' THEN ARRAY[2, 4.5, 8, 13, 18] ELSE ARRAY[6, 12, 20, 32, 45] END)[LEAST(GREATEST(p_grade, 1), 5)] AS hi) x
$$;

-- Picks a stat from a pool; 'atk_*' / 'def_*' pick a random troop class.
CREATE OR REPLACE FUNCTION cf_gear_pick(p_pool text[], p_avoid text) RETURNS text
LANGUAGE plpgsql VOLATILE AS $$
DECLARE s text; c text[] := ARRAY['infantry','cavalry','archers','mages','siege']; i int := 0;
BEGIN
  LOOP
    s := p_pool[1 + floor(random() * array_length(p_pool, 1))::int];
    IF s LIKE '%\_*' THEN s := replace(s, '*', c[1 + floor(random() * 5)::int]); END IF;
    i := i + 1;
    EXIT WHEN s IS DISTINCT FROM p_avoid OR i > 8;
  END LOOP;
  RETURN s;
END $$;

CREATE OR REPLACE FUNCTION cf_gear_kind_of(p_stat text) RETURNS text
LANGUAGE sql IMMUTABLE AS $$
  SELECT CASE WHEN p_stat IN ('march_speed','gather_speed','build_speed','research_speed','train_speed','trap_atk') THEN 'U' ELSE 'P' END
$$;

-- Rolls a piece: 2 primary + 1 secondary stat.
CREATE OR REPLACE FUNCTION cf_gear_roll(p_slot text, p_grade int, p_focus text) RETURNS jsonb
LANGUAGE plpgsql VOLATILE AS $$
DECLARE p1 text[]; p2 text[]; s1 text[]; a text; b text; c text; eco boolean := upper(coalesce(p_focus, 'WAR')) = 'ECONOMY'; r jsonb := '{}'::jsonb;
BEGIN
  CASE p_slot
    WHEN 'MAIN_HAND' THEN p1 := ARRAY['atk_*']; p2 := ARRAY['atk_*']; s1 := ARRAY['atk_*', 'lethality'];
    WHEN 'OFF_HAND'  THEN p1 := ARRAY['atk_*']; p2 := ARRAY['def_*']; s1 := ARRAY['march_speed', 'trap_atk'];
    WHEN 'HELMET'    THEN p1 := ARRAY['hp_all']; p2 := ARRAY['def_*'];
                          s1 := CASE WHEN eco THEN ARRAY['research_speed', 'build_speed'] ELSE ARRAY['def_*'] END;
    WHEN 'CHEST'     THEN p1 := ARRAY['def_*']; p2 := ARRAY['hp_all']; s1 := ARRAY['def_*'];
    WHEN 'BOOTS'     THEN p1 := ARRAY['march_speed']; p2 := ARRAY['gather_speed'];
                          s1 := CASE WHEN eco THEN ARRAY['build_speed'] ELSE ARRAY['atk_*'] END;
    WHEN 'ACCESSORY' THEN
      IF eco THEN p1 := ARRAY['build_speed']; p2 := ARRAY['research_speed']; s1 := ARRAY['train_speed'];
      ELSE p1 := ARRAY['atk_all']; p2 := ARRAY['hp_all']; s1 := ARRAY['def_all']; END IF;
    ELSE RAISE EXCEPTION 'Unknown gear slot %', p_slot;
  END CASE;
  a := cf_gear_pick(p1, NULL); b := cf_gear_pick(p2, a); c := cf_gear_pick(s1, NULL);
  r := jsonb_build_object(a, cf_gear_range(p_grade, cf_gear_kind_of(a)));
  r := r || jsonb_build_object(b, coalesce((r->>b)::numeric, 0) + cf_gear_range(p_grade, cf_gear_kind_of(b)));
  r := r || jsonb_build_object(c, coalesce((r->>c)::numeric, 0) + cf_gear_range(p_grade, CASE cf_gear_kind_of(c) WHEN 'U' THEN 'U' ELSE 'S' END));
  RETURN r;
END $$;

-- Recomputes a lord's equipped gear: players.gear = slot -> grade, players.gear_stats = summed stats + power.
CREATE OR REPLACE FUNCTION cf_gear_refresh(p_player uuid) RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE st jsonb := '{}'::jsonb; g jsonb := '{}'::jsonb; it gear_items; k text; v text; pw bigint := 0; sov int := 0;
BEGIN
  FOR it IN SELECT gi.* FROM gear_items gi, players p, jsonb_each_text(p.equipped) e
             WHERE p.id = p_player AND gi.player_id = p_player AND gi.id::text = e.value AND gi.slot = e.key LOOP
    g := g || jsonb_build_object(it.slot, it.grade);
    pw := pw + cf_gear_piece_power(it.grade);
    IF it.grade = 5 THEN sov := sov + 1; END IF;
    FOR k, v IN SELECT key, value FROM jsonb_each_text(it.stats) LOOP
      st := st || jsonb_build_object(k, coalesce((st->>k)::numeric, 0) + v::numeric);
    END LOOP;
  END LOOP;
  IF sov >= 4 THEN   -- Sovereign set bonus
    st := st || jsonb_build_object('atk_all', coalesce((st->>'atk_all')::numeric, 0) + 15, 'def_all', coalesce((st->>'def_all')::numeric, 0) + 15,
                                   'hp_all', coalesce((st->>'hp_all')::numeric, 0) + 15, 'set_bonus', 15);
  END IF;
  UPDATE players SET gear = g, gear_stats = st || jsonb_build_object('power', pw),
         equipped = (SELECT coalesce(jsonb_object_agg(e.key, e.value), '{}'::jsonb) FROM jsonb_each(equipped) e
                      WHERE EXISTS (SELECT 1 FROM gear_items gi WHERE gi.id::text = e.value #>> '{}' AND gi.player_id = p_player))
   WHERE id = p_player;
END $$;

-- One stat from equipped gear ('atk_all', 'def_cavalry', 'march_speed', 'power'...).
CREATE OR REPLACE FUNCTION cf_gear_stat(p_stats jsonb, p_key text) RETURNS numeric
LANGUAGE sql IMMUTABLE AS $$ SELECT coalesce((p_stats->>p_key)::numeric, 0) $$;

-- The old gear kinds, for older formulas: 'atk' / 'def' / 'hp' = the all-troop stats, 'siege' = 0.
CREATE OR REPLACE FUNCTION cf_gear_kind(p_stats jsonb, p_kind text) RETURNS numeric
LANGUAGE sql IMMUTABLE AS $$
  SELECT CASE p_kind WHEN 'atk' THEN cf_gear_stat(p_stats, 'atk_all') WHEN 'def' THEN cf_gear_stat(p_stats, 'def_all')
                     WHEN 'hp' THEN cf_gear_stat(p_stats, 'hp_all') WHEN 'power' THEN cf_gear_stat(p_stats, 'power') ELSE 0 END
$$;

-- Forge a new piece. Keeps up to 60 pieces.
DROP FUNCTION IF EXISTS forge_gear(text);
CREATE OR REPLACE FUNCTION forge_gear(p_slot text, p_grade int, p_focus text DEFAULT 'WAR') RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE p players := cf_me_for_update(); g int := LEAST(GREATEST(coalesce(p_grade, 1), 1), 5); mat int; cost int; lvl int; new_id uuid;
BEGIN
  IF NOT (p_slot = ANY (cf_gear_slots())) THEN RAISE EXCEPTION 'Unknown gear slot %', p_slot; END IF;
  lvl := cf_lord_level(p.honor);
  IF lvl < cf_grade_lord_level(g) THEN RAISE EXCEPTION 'That grade needs Lord level %.', cf_grade_lord_level(g); END IF;
  mat := coalesce((p.materials->>g::text)::int, 0); cost := cf_gear_forge_gold(g);
  IF mat < 6 THEN RAISE EXCEPTION 'Forging needs 6 grade-% materials (you have %). Hunt monsters or fuse lower ones.', g, mat; END IF;
  IF p.gold < cost THEN RAISE EXCEPTION 'Forging needs % Gold.', cost; END IF;
  IF (SELECT count(*) FROM gear_items WHERE player_id = p.id) >= 60 THEN RAISE EXCEPTION 'Your armory is full (60). Dismantle some pieces.'; END IF;
  INSERT INTO gear_items (player_id, slot, grade, focus, stats) VALUES (p.id, p_slot, g, upper(coalesce(p_focus, 'WAR')), cf_gear_roll(p_slot, g, p_focus))
  RETURNING id INTO new_id;
  UPDATE players SET gold = gold - cost, materials = materials || jsonb_build_object(g::text, mat - 6) WHERE id = p.id;
  -- an empty slot takes the new piece at once
  IF NOT (p.equipped ? p_slot) THEN
    UPDATE players SET equipped = equipped || jsonb_build_object(p_slot, new_id::text) WHERE id = p.id;
    PERFORM cf_gear_refresh(p.id);
  END IF;
  SELECT * INTO p FROM players WHERE id = p.id;
  RETURN p;
END $$;

CREATE OR REPLACE FUNCTION equip_gear(p_item uuid) RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE p players := cf_me_for_update(); it gear_items;
BEGIN
  SELECT * INTO it FROM gear_items WHERE id = p_item AND player_id = p.id;
  IF NOT FOUND THEN RAISE EXCEPTION 'That piece is not yours.'; END IF;
  IF cf_lord_level(p.honor) < cf_grade_lord_level(it.grade) THEN RAISE EXCEPTION 'That grade needs Lord level %.', cf_grade_lord_level(it.grade); END IF;
  UPDATE players SET equipped = equipped || jsonb_build_object(it.slot, it.id::text), active_preset = NULL WHERE id = p.id;
  PERFORM cf_gear_refresh(p.id);
  SELECT * INTO p FROM players WHERE id = p.id;
  RETURN p;
END $$;

CREATE OR REPLACE FUNCTION unequip_gear(p_slot text) RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE p players := cf_me_for_update();
BEGIN
  UPDATE players SET equipped = equipped - p_slot, active_preset = NULL WHERE id = p.id;
  PERFORM cf_gear_refresh(p.id);
  SELECT * INTO p FROM players WHERE id = p.id;
  RETURN p;
END $$;

-- Break a piece down for 2 materials of its grade (equipped pieces come off first).
CREATE OR REPLACE FUNCTION dismantle_gear(p_item uuid) RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE p players := cf_me_for_update(); it gear_items;
BEGIN
  DELETE FROM gear_items WHERE id = p_item AND player_id = p.id RETURNING * INTO it;
  IF it.id IS NULL THEN RAISE EXCEPTION 'That piece is not yours.'; END IF;
  UPDATE players SET materials = materials || jsonb_build_object(it.grade::text, coalesce((materials->>it.grade::text)::int, 0) + 2) WHERE id = p.id;
  PERFORM cf_gear_refresh(p.id);
  SELECT * INTO p FROM players WHERE id = p.id;
  RETURN p;
END $$;

-- Fuse 4 materials of a grade into 1 of the next, p_times over.
CREATE OR REPLACE FUNCTION fuse_materials(p_grade int, p_times int DEFAULT 1) RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE p players := cf_me_for_update(); g int := coalesce(p_grade, 0); n int := GREATEST(coalesce(p_times, 1), 1); have int;
BEGIN
  IF g NOT BETWEEN 1 AND 4 THEN RAISE EXCEPTION 'Fuse grades 1 to 4 into the next one up.'; END IF;
  have := coalesce((p.materials->>g::text)::int, 0);
  IF have < 4 * n THEN RAISE EXCEPTION 'You need % grade-% materials (you have %).', 4 * n, g, have; END IF;
  UPDATE players SET materials = materials || jsonb_build_object(g::text, have - 4 * n, (g + 1)::text, coalesce((materials->>(g + 1)::text)::int, 0) + n)
   WHERE id = p.id RETURNING * INTO p;
  RETURN p;
END $$;

-- Presets: save what you wear and your talents as WAR or ECONOMY, and swap between them for free.
CREATE OR REPLACE FUNCTION save_preset(p_name text) RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE p players := cf_me_for_update(); n text := upper(coalesce(p_name, ''));
BEGIN
  IF n NOT IN ('WAR', 'ECONOMY') THEN RAISE EXCEPTION 'Presets are WAR and ECONOMY.'; END IF;
  UPDATE players SET presets = presets || jsonb_build_object(n, jsonb_build_object('gear', equipped, 'talents', talents)), active_preset = n
   WHERE id = p.id RETURNING * INTO p;
  RETURN p;
END $$;

CREATE OR REPLACE FUNCTION apply_preset(p_name text) RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE p players := cf_me_for_update(); n text := upper(coalesce(p_name, '')); pr jsonb; t jsonb;
BEGIN
  pr := p.presets -> n;
  IF pr IS NULL THEN RAISE EXCEPTION 'Save the % preset first.', initcap(n); END IF;
  t := coalesce(pr->'talents', '{}'::jsonb);
  IF cf_talents_spent(t) > cf_talent_points(cf_lord_level(p.honor)) THEN t := p.talents; END IF;
  UPDATE players SET equipped = (SELECT coalesce(jsonb_object_agg(e.key, e.value), '{}'::jsonb) FROM jsonb_each(coalesce(pr->'gear', '{}'::jsonb)) e
                                  WHERE EXISTS (SELECT 1 FROM gear_items gi WHERE gi.id::text = e.value #>> '{}' AND gi.player_id = p.id
                                                  AND cf_grade_lord_level(gi.grade) <= cf_lord_level(p.honor))),
                     talents = t - 'SIEGE_MASTER' - 'SURGEONS' - 'LOGISTICS', active_preset = n
   WHERE id = p.id;
  PERFORM cf_gear_refresh(p.id);
  SELECT * INTO p FROM players WHERE id = p.id;
  RETURN p;
END $$;

-- What the Armory shows: every piece, materials and presets.
CREATE OR REPLACE FUNCTION my_gear() RETURNS jsonb
LANGUAGE plpgsql STABLE SECURITY DEFINER SET search_path = public AS $$
DECLARE p players;
BEGIN
  SELECT * INTO p FROM players WHERE id = auth.uid();
  IF NOT FOUND THEN RETURN '{}'::jsonb; END IF;
  RETURN jsonb_build_object(
    'items', coalesce((SELECT jsonb_agg(jsonb_build_object('id', id, 'slot', slot, 'grade', grade, 'focus', focus, 'stats', stats,
                         'power', cf_gear_piece_power(grade), 'equipped', p.equipped->>slot = id::text) ORDER BY grade DESC, created_at DESC)
                       FROM gear_items WHERE player_id = p.id), '[]'::jsonb),
    'materials', p.materials, 'presets', p.presets, 'active_preset', p.active_preset, 'stats', p.gear_stats,
    'lord_level', cf_lord_level(p.honor));
END $$;

REVOKE ALL ON FUNCTION forge_gear(text, int, text), equip_gear(uuid), unequip_gear(text), dismantle_gear(uuid), fuse_materials(int, int),
  save_preset(text), apply_preset(text), my_gear() FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION forge_gear(text, int, text), equip_gear(uuid), unequip_gear(text), dismantle_gear(uuid), fuse_materials(int, int),
  save_preset(text), apply_preset(text), my_gear() TO authenticated;
REVOKE ALL ON FUNCTION cf_gear_refresh(uuid) FROM PUBLIC, anon, authenticated;

-- Old gear (slot -> rarity) becomes real pieces in the new slots, equipped.
DO $$
DECLARE r record; k text; v text; ns text; nid uuid;
BEGIN
  FOR r IN SELECT id, gear FROM players WHERE gear ?| ARRAY['WEAPON','HELM','ARMOR','BOOTS','RING','TALISMAN'] LOOP
    FOR k, v IN SELECT key, value FROM jsonb_each_text(r.gear) LOOP
      CONTINUE WHEN v !~ '^[0-9]+$' OR v::int < 1;
      ns := CASE k WHEN 'WEAPON' THEN 'MAIN_HAND' WHEN 'TALISMAN' THEN 'OFF_HAND' WHEN 'HELM' THEN 'HELMET'
                   WHEN 'ARMOR' THEN 'CHEST' WHEN 'BOOTS' THEN 'BOOTS' WHEN 'RING' THEN 'ACCESSORY' END;
      CONTINUE WHEN ns IS NULL;
      INSERT INTO gear_items (player_id, slot, grade, focus, stats) VALUES (r.id, ns, LEAST(v::int, 5), 'WAR', cf_gear_roll(ns, LEAST(v::int, 5), 'WAR'))
      RETURNING id INTO nid;
      UPDATE players SET equipped = equipped || jsonb_build_object(ns, nid::text) WHERE id = r.id;
    END LOOP;
    UPDATE players SET gear = '{}'::jsonb WHERE id = r.id;
    PERFORM cf_gear_refresh(r.id);
  END LOOP;
END $$;
-- Everyone starts with a few Common materials to try the forge.
UPDATE players SET materials = jsonb_build_object('1', 12) WHERE materials = '{}'::jsonb;

-- ===== 55d: the stat snapshot =====
-- One place that adds up Base + Academy research + Lord equipment + Lord talents + march heroes (none yet)
-- + building passives. The battle loop reads its "battle" part (cf_sim_buffs); training, research, march time,
-- march capacity and gathering read their lines from it too.
CREATE OR REPLACE FUNCTION cf_stat_snapshot(p players, p_target text DEFAULT 'KINGDOM', p_rally boolean DEFAULT false, p_home boolean DEFAULT false)
RETURNS jsonb LANGUAGE plpgsql STABLE SECURITY DEFINER SET search_path = public AS $$
DECLARE
  r jsonb := coalesce(p.research, '{}'::jsonb); g jsonb := coalesce(p.gear_stats, '{}'::jsonb); t jsonb := coalesce(p.talents, '{}'::jsonb);
  b jsonb; tot jsonb := '{}'::jsonb; k text; atk0 numeric; def0 numeric; hp0 numeric; heroes numeric := 0;
BEGIN
  atk0 := cf_parts_sum(cf_atk_parts(p, p_target)) + cf_rstat(r, 'atk_global');                      -- research, talents, gear, title, VIP, alliance
  def0 := cf_parts_sum(cf_def_parts(p)) + cf_rstat(r, 'def_global');
  hp0  := cf_lord_level(p.honor) + CASE WHEN p_home THEN p.keep_level ELSE 0 END                    -- building passive: the Keep guards its own
          + cf_rstat(r, 'hp_global') + cf_gear_stat(g, 'hp_all') + cf_talent_pct(t, 'VITALITY') + heroes;
  b := jsonb_build_object('atk', atk0 + heroes, 'def', def0 + heroes, 'hp', hp0,
    'dealt', CASE WHEN p_rally THEN 18 ELSE 0 END + cf_rstat(r, 'dealt'),
    'red', cf_rstat(r, 'red'),
    'pierce', cf_rstat(r, 'pierce') + cf_gear_stat(g, 'lethality'),
    'charge', cf_rstat(r, 'charge'), 'breach', cf_rstat(r, 'breach'),
    'trap_hp', cf_rstat(r, 'trap_hp'), 'wall_buff', p.wall_level * 3,
    'hp_mages', cf_rstat(r, 'hp_mages'), 'pierce_mages', cf_rstat(r, 'pierce_mages'), 'dealt_mages', cf_rstat(r, 'spell'));
  FOREACH k IN ARRAY cf_troop_keys() LOOP
    b := b || jsonb_build_object('atk_' || k, cf_rstat(r, 'atk_' || k) + cf_gear_stat(g, 'atk_' || k),
                                 'def_' || k, cf_rstat(r, 'def_' || k) + cf_gear_stat(g, 'def_' || k));
    tot := tot || jsonb_build_object('atk_' || k, atk0 + (b->>('atk_' || k))::numeric, 'def_' || k, def0 + (b->>('def_' || k))::numeric,
                                     'hp_' || k, hp0 + coalesce((b->>('hp_' || k))::numeric, 0));
  END LOOP;
  RETURN tot || jsonb_build_object(
    'battle', b,
    'build_speed', cf_research_bonus(p.id, 'MASONRY'),                                                -- research + Masons + gear + Academy passive + title
    'research_speed', cf_rstat(r, 'research_speed') + LEAST(GREATEST(p.academy_level, 1), 5) + GREATEST(p.academy_level - 20, 0)
                      + cf_talent_pct(t, 'SCHOLARS') + cf_gear_stat(g, 'research_speed'),
    'train_speed', cf_research_bonus(p.id, 'DRILL_DOCTRINE'),                                         -- research + Drillmasters + gear + VIP
    'march_speed', cf_research_bonus(p.id, 'CARTOGRAPHY'),                                            -- research + gear + VIP
    'march_cap', cf_march_base(p.keep_level) + cf_rstat(r, 'march_cap') + cf_talent_pct(t, 'MARSHAL') + heroes,
    'rally_cap', cf_rally_base(p.keep_level) + cf_rstat(r, 'rally_cap'),
    'gather_food', cf_rstat(r, 'gather_food') + cf_talent_pct(t, 'STEWARDS') + cf_gear_stat(g, 'gather_speed'),
    'gather_timber', cf_rstat(r, 'gather_timber') + cf_talent_pct(t, 'STEWARDS') + cf_gear_stat(g, 'gather_speed'),
    'gather_stone', cf_rstat(r, 'gather_stone') + cf_talent_pct(t, 'STEWARDS') + cf_gear_stat(g, 'gather_speed'),
    'gather_gold', cf_rstat(r, 'gather_gold') + cf_talent_pct(t, 'STEWARDS') + cf_gear_stat(g, 'gather_speed'),
    'production', cf_rstat(r, 'food_yield') + cf_talent_pct(t, 'STEWARDS'),
    'trap_atk', cf_gear_stat(g, 'trap_atk'), 'lethality', cf_rstat(r, 'pierce') + cf_gear_stat(g, 'lethality'),
    'beds', cf_player_beds(p), 'lord_level', cf_lord_level(p.honor), 'heroes', heroes, 'gear_power', cf_gear_stat(g, 'power'));
END $$;

CREATE OR REPLACE FUNCTION cf_sim_buffs(p players, p_target text, p_rally boolean, p_home boolean) RETURNS jsonb
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$ SELECT cf_stat_snapshot(p, p_target, p_rally, p_home)->'battle' $$;
REVOKE ALL ON FUNCTION cf_sim_buffs(players, text, boolean, boolean) FROM PUBLIC, anon, authenticated;

CREATE OR REPLACE FUNCTION cf_research_speed(p players) RETURNS numeric
LANGUAGE sql STABLE AS $$ SELECT (cf_stat_snapshot(p)->>'research_speed')::numeric $$;

CREATE OR REPLACE FUNCTION cf_march_cap(p players) RETURNS bigint
LANGUAGE sql STABLE AS $$ SELECT round((cf_stat_snapshot(p)->>'march_cap')::numeric)::bigint $$;

-- Trap attack: wall level, Trapcraft, trap research, and trap gear.
CREATE OR REPLACE FUNCTION cf_trap_buff(p players) RETURNS float8
LANGUAGE sql STABLE AS $$
  SELECT p.wall_level * 3 + coalesce((p.research->>'TRAPCRAFT')::int, 0) * 5.0 + cf_rstat(p.research, 'trap_atk')::float8
         + cf_gear_stat(p.gear_stats, 'trap_atk')::float8
$$;

-- March time reads the snapshot's march speed.
CREATE OR REPLACE FUNCTION cf_travel_seconds(x1 int, y1 int, x2 int, y2 int, p_alliance uuid) RETURNS int
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT GREATEST(ceil(sqrt(power(x2 - x1, 2) + power(y2 - y1, 2)) / 14.0
    / (120 * (1 + (cf_tech_level(p_alliance, 'MARCH') * 5
                   + coalesce((SELECT (cf_stat_snapshot(pl)->>'march_speed')::numeric FROM players pl WHERE pl.id = auth.uid()), 0)) / 100) * 0.01))::int, 3)
$$;

-- What the app shows on the lord's stat sheet.
CREATE OR REPLACE FUNCTION my_stats() RETURNS jsonb
LANGUAGE plpgsql STABLE SECURITY DEFINER SET search_path = public AS $$
DECLARE p players;
BEGIN
  SELECT * INTO p FROM players WHERE id = auth.uid();
  IF NOT FOUND THEN RETURN '{}'::jsonb; END IF;
  RETURN cf_stat_snapshot(p);
END $$;
REVOKE ALL ON FUNCTION my_stats() FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION my_stats() TO authenticated;
REVOKE ALL ON FUNCTION cf_stat_snapshot(players, text, boolean, boolean) FROM PUBLIC, anon, authenticated;

-- ===== 55e: Lord XP sources =====
-- Building and research: +1 XP per 10 s of the level's base timer, when it completes.
CREATE OR REPLACE FUNCTION cf_lord_xp_on_complete() RETURNS trigger
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE lv int; ov int; b record; secs numeric := 0;
BEGIN
  IF OLD.research_key IS NOT NULL AND NEW.research_key IS NULL THEN
    lv := coalesce((NEW.research->>OLD.research_key)::int, 0);
    IF lv > coalesce((OLD.research->>OLD.research_key)::int, 0) THEN
      IF EXISTS (SELECT 1 FROM research_nodes WHERE key = OLD.research_key) THEN secs := (cf_node_cost(OLD.research_key, lv)).secs;
      ELSE secs := (cf_research_cost(OLD.research_key, lv)).secs; END IF;
      NEW.honor := NEW.honor + floor(secs / 10);
    END IF;
  END IF;
  IF OLD.build_key IS NOT NULL AND NEW.build_key IS NULL THEN
    lv := (to_jsonb(NEW) ->> (lower(OLD.build_key) || '_level'))::int; ov := (to_jsonb(OLD) ->> (lower(OLD.build_key) || '_level'))::int;
    IF lv > ov THEN
      b := cf_building_base(OLD.build_key);
      NEW.honor := NEW.honor + floor(LEAST(GREATEST(round(b.dur * (1 + (ov - 1) * 0.45)), 10), 180) / 10);
    END IF;
  END IF;
  RETURN NEW;
END $$;
DROP TRIGGER IF EXISTS trg_b_lord_xp ON players;
CREATE TRIGGER trg_b_lord_xp BEFORE UPDATE ON players FOR EACH ROW EXECUTE FUNCTION cf_lord_xp_on_complete();

-- Battles: PvP XP for enemy troops killed or wounded; monster hunts (bastions) give XP by level and
-- forging materials when won (grade by level: 1-5 Common, 6-12 Rare, 13-20 Epic, 21+ Legendary).
CREATE OR REPLACE FUNCTION cf_lord_xp_on_battle() RETURNS trigger
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE d jsonb := NEW.details; lost jsonb; nl int; grade int; qty int; rp record;
BEGIN
  IF NEW.defender_kind = 'PLAYER' AND d IS NOT NULL AND NEW.battle_type IN ('RAID', 'RALLY') THEN
    -- attacker: the defenders they took down; defender: the attackers they took down
    SELECT jsonb_object_agg(k, GREATEST(cf_tq(d->'def_before', k) - cf_tq(d->'def_left', k), 0)) INTO lost FROM unnest(cf_troop_keys()) k;
    UPDATE players SET honor = honor + cf_pvp_xp(lost, d->'def_tiers') WHERE id = NEW.attacker_id;
    SELECT jsonb_object_agg(k, GREATEST(cf_tq(d->'att_sent', k) - cf_tq(d->'att_left', k), 0)) INTO lost FROM unnest(cf_troop_keys()) k;
    IF NEW.defender_id IS NOT NULL THEN
      UPDATE players SET honor = honor + cf_pvp_xp(lost, d->'att_tiers') WHERE id = NEW.defender_id;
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
DROP TRIGGER IF EXISTS trg_lord_xp_battle ON battle_logs;
CREATE TRIGGER trg_lord_xp_battle AFTER INSERT ON battle_logs FOR EACH ROW EXECUTE FUNCTION cf_lord_xp_on_battle();

-- gathering reads the snapshot (dispatch_march from part 54)
CREATE OR REPLACE FUNCTION dispatch_march(p_type text, p_target_type text, p_target_id text,
  p_troops jsonb, p_from_camp boolean DEFAULT false) RETURNS uuid
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE v_id uuid; me players; node world_nodes; res text; pct numeric;
BEGIN
  SELECT * INTO me FROM players WHERE id = auth.uid();
  IF FOUND AND cf_unit_count(p_troops) > cf_march_cap(me) THEN   -- the snapshot's march capacity
    RAISE EXCEPTION 'A march holds at most % troops. Banner Command research raises it.', cf_march_cap(me);
  END IF;
  IF upper(p_type) = 'REINFORCE' AND p_target_type = 'KINGDOM' THEN
    DECLARE h players; BEGIN
      SELECT * INTO h FROM players WHERE id::text = p_target_id;
      IF FOUND AND cf_embassy_used(h.id) + cf_unit_count(p_troops) > cf_embassy_cap(h) THEN
        RAISE EXCEPTION 'Their castle has room for % more allied troops.', GREATEST(cf_embassy_cap(h) - cf_embassy_used(h.id), 0);
      END IF;
    END;
  END IF;
  PERFORM cf_set_extra_troops(p_troops);
  v_id := dispatch_march(p_type, p_target_type, p_target_id, cf_tq(p_troops,'infantry'), cf_tq(p_troops,'cavalry'),
                         cf_tq(p_troops,'archers'), cf_tq(p_troops,'siege'), p_from_camp);
  UPDATE marches SET troop_power = round(troop_power * cf_tier_factor(player_id, troops_json)
         * CASE WHEN p_type IN ('RAID','ATTACK') THEN cf_attack_bonus(player_id, target_type) ELSE 1 END) WHERE id = v_id;
  -- the slowest unit sets the pace (speed 120 = the old pace)
  UPDATE marches SET arrives_at = departed_at + (arrives_at - departed_at) * (120.0 / cf_army_speed(troops_json, me.troop_tiers))
   WHERE id = v_id;
  -- gathering takes time at the site: amount / (5 a second x (1 + gathering speed research))
  IF upper(p_type) = 'GATHER' THEN
    SELECT * INTO node FROM world_nodes WHERE id = p_target_id;
    IF FOUND THEN
      res := CASE GREATEST(coalesce(node.reward_food, 0), coalesce(node.reward_timber, 0), coalesce(node.reward_stone, 0), coalesce(node.reward_gold, 0))
               WHEN coalesce(node.reward_gold, 0) THEN 'gold' WHEN coalesce(node.reward_stone, 0) THEN 'stone'
               WHEN coalesce(node.reward_timber, 0) THEN 'timber' ELSE 'food' END;
      pct := (cf_stat_snapshot(me)->>('gather_' || res))::numeric;   -- research + Stewards + gear
      UPDATE marches SET arrives_at = arrives_at + make_interval(secs => ceil(cf_gather_seconds(node, pct)))
       WHERE id = v_id;
    END IF;
  END IF;
  RETURN v_id;
END $$;

-- daily quests pay Lord XP by level bracket (claim_daily_quest from part 24)
CREATE OR REPLACE FUNCTION claim_daily_quest(p_key text) RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE
  p players := cf_me_for_update();
  q record; m numeric;
BEGIN
  IF NOT (p_key = ANY (cf_daily_keys())) THEN RAISE EXCEPTION 'Unknown quest %', p_key; END IF;
  IF p.daily_day IS DISTINCT FROM cf_today() THEN RAISE EXCEPTION 'That quest is not finished yet.'; END IF;
  IF p.daily_claimed ? p_key THEN RAISE EXCEPTION 'Already claimed today.'; END IF;
  q := cf_daily_quest(p_key);
  IF coalesce((p.daily_progress ->> p_key)::int, 0) < q.target THEN RAISE EXCEPTION 'That quest is not finished yet.'; END IF;
  m := 1 + p.keep_level / 10.0;
  UPDATE players SET
    food   = LEAST(food   + round(q.food   * m)::bigint, 999999999),
    timber = LEAST(timber + round(q.timber * m)::bigint, 999999999),
    stone  = LEAST(stone  + round(q.stone  * m)::bigint, 999999999),
    gold   = LEAST(gold   + round(q.gold   * m)::bigint, 999999999),
    speedups = speedups + q.hourglasses,
    honor  = honor + cf_quest_xp(cf_lord_level(p.honor)),   -- 500 to 12,000 XP by level bracket
    daily_claimed = daily_claimed || to_jsonb(p_key)
  WHERE id = p.id RETURNING * INTO p;
  RETURN p;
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
  UPDATE players SET
    gold = LEAST(gold + round(2000 * m)::bigint, 999999999),
    speedups = speedups + 3,
    honor = honor + 2 * cf_quest_xp(cf_lord_level(p.honor)),
    daily_claimed = daily_claimed || '"CHEST"'::jsonb
  WHERE id = p.id RETURNING * INTO p;
  RETURN p;
END $$;

UPDATE players SET power = power;   -- recount power (Lord level x 1,000, new gear power)
