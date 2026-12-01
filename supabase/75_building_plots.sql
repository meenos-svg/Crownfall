-- Part 75: several plots of one building. Up to 4 Field Hospitals, 4 Drill Grounds and 4 of each resource plot
-- (Farm, Sawmill, Quarry, Gold Mine: 16 outer plots), as in the power spec.
-- Extra plots are their own buildings: keys HOSPITAL2..4, DRILL2..4, FARM2..4, LUMBER2..4, QUARRY2..4, MINT2..4,
-- level 0 until built, same costs, times and power as the first one. Plot 2 opens at Castle 10, plot 3 at 15,
-- plot 4 at 20 (ours; never before the first plot's own unlock).
-- Run after part 74.

ALTER TABLE players
  ADD COLUMN IF NOT EXISTS hospital2_level int NOT NULL DEFAULT 0, ADD COLUMN IF NOT EXISTS hospital3_level int NOT NULL DEFAULT 0,
  ADD COLUMN IF NOT EXISTS hospital4_level int NOT NULL DEFAULT 0,
  ADD COLUMN IF NOT EXISTS drill2_level int NOT NULL DEFAULT 0, ADD COLUMN IF NOT EXISTS drill3_level int NOT NULL DEFAULT 0,
  ADD COLUMN IF NOT EXISTS drill4_level int NOT NULL DEFAULT 0,
  ADD COLUMN IF NOT EXISTS farm2_level int NOT NULL DEFAULT 0, ADD COLUMN IF NOT EXISTS farm3_level int NOT NULL DEFAULT 0,
  ADD COLUMN IF NOT EXISTS farm4_level int NOT NULL DEFAULT 0,
  ADD COLUMN IF NOT EXISTS lumber2_level int NOT NULL DEFAULT 0, ADD COLUMN IF NOT EXISTS lumber3_level int NOT NULL DEFAULT 0,
  ADD COLUMN IF NOT EXISTS lumber4_level int NOT NULL DEFAULT 0,
  ADD COLUMN IF NOT EXISTS quarry2_level int NOT NULL DEFAULT 0, ADD COLUMN IF NOT EXISTS quarry3_level int NOT NULL DEFAULT 0,
  ADD COLUMN IF NOT EXISTS quarry4_level int NOT NULL DEFAULT 0,
  ADD COLUMN IF NOT EXISTS mint2_level int NOT NULL DEFAULT 0, ADD COLUMN IF NOT EXISTS mint3_level int NOT NULL DEFAULT 0,
  ADD COLUMN IF NOT EXISTS mint4_level int NOT NULL DEFAULT 0;

-- ===== 75a: plot keys =====
CREATE OR REPLACE FUNCTION cf_bld_base(p_key text) RETURNS text
LANGUAGE sql IMMUTABLE AS $$ SELECT regexp_replace(upper(coalesce(p_key, '')), '^(HOSPITAL|DRILL|FARM|LUMBER|QUARRY|MINT)[234]$', '\1') $$;

CREATE OR REPLACE FUNCTION cf_plot_no(p_key text) RETURNS int
LANGUAGE sql IMMUTABLE AS $$
  SELECT CASE WHEN upper(coalesce(p_key, '')) ~ '^(HOSPITAL|DRILL|FARM|LUMBER|QUARRY|MINT)[234]$' THEN right(p_key, 1)::int ELSE 1 END
$$;

-- Levels of every plot of a kind (plot 1 first). Plots not built yet are 0.
CREATE OR REPLACE FUNCTION cf_plot_levels(p players, p_base text) RETURNS int[]
LANGUAGE sql STABLE AS $$
  SELECT ARRAY[(to_jsonb(p) ->> (lower(p_base) || '_level'))::int,
               coalesce((to_jsonb(p) ->> (lower(p_base) || '2_level'))::int, 0),
               coalesce((to_jsonb(p) ->> (lower(p_base) || '3_level'))::int, 0),
               coalesce((to_jsonb(p) ->> (lower(p_base) || '4_level'))::int, 0)]
$$;

-- How many plots of a kind are at least [p_min].
CREATE OR REPLACE FUNCTION cf_plots_at(p players, p_base text, p_min int) RETURNS int
LANGUAGE sql STABLE AS $$ SELECT count(*)::int FROM unnest(cf_plot_levels(p, p_base)) l WHERE l >= p_min $$;

-- Power of the extra plots (plots 2-4).
CREATE OR REPLACE FUNCTION cf_extra_plot_power(p players) RETURNS bigint
LANGUAGE sql STABLE AS $$
  SELECT coalesce(sum(cf_bld_power(b, l)), 0)::bigint
    FROM unnest(ARRAY['HOSPITAL', 'DRILL', 'FARM', 'LUMBER', 'QUARRY', 'MINT']) b, unnest((cf_plot_levels(p, b))[2:4]) l
$$;

-- Output an hour of every plot of one resource.
CREATE OR REPLACE FUNCTION cf_plot_yield(p players, p_res text) RETURNS bigint
LANGUAGE sql STABLE AS $$
  SELECT cf_yield_base(p_res, (cf_plot_levels(p, b))[1])
         + coalesce((SELECT sum(cf_yield_base(p_res, l)) FROM unnest((cf_plot_levels(p, b))[2:4]) l WHERE l >= 1), 0)::bigint
    FROM (SELECT CASE upper(p_res) WHEN 'FOOD' THEN 'FARM' WHEN 'TIMBER' THEN 'LUMBER' WHEN 'STONE' THEN 'QUARRY' ELSE 'MINT' END AS b) x
$$;

CREATE OR REPLACE FUNCTION cf_bld_unlock_castle(p_key text) RETURNS int
LANGUAGE sql IMMUTABLE AS $$
  SELECT GREATEST(CASE cf_bld_base(p_key) WHEN 'QUARRY' THEN 5 WHEN 'MINT' THEN 12 ELSE 1 END,
                  CASE cf_plot_no(p_key) WHEN 2 THEN 10 WHEN 3 THEN 15 WHEN 4 THEN 20 ELSE 1 END)
$$;

-- ===== 75b: what the extra plots do =====
-- Every Field Hospital adds its beds.
CREATE OR REPLACE FUNCTION cf_player_beds(pl players) RETURNS bigint
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT (floor((cf_hospital_beds(pl.hospital_level)
                 + coalesce((SELECT sum(cf_hospital_beds(l)) FROM unnest((cf_plot_levels(pl, 'HOSPITAL'))[2:4]) l WHERE l >= 1), 0))
          * (1 + (cf_talent_pct(pl.talents, 'SURGEONS') + cf_vip_pct(pl.id, 'beds')
          + cf_research_bonus(pl.id, 'FIELD_MEDICINE')) / 100.0)) + cf_rstat(pl.research, 'beds'))::bigint
$$;
REVOKE ALL ON FUNCTION cf_player_beds(players) FROM PUBLIC, anon, authenticated;

-- Every Drill Grounds adds a quarter of its row to each batch.
CREATE OR REPLACE FUNCTION cf_batch_cap(p players, p_troop text) RETURNS int
LANGUAGE sql STABLE AS $$
  SELECT (cf_lvl_value('batch_cap', coalesce((to_jsonb(p) ->> (lower((cf_troop_base(p_troop)).building) || '_level'))::int, 1))
          + round(cf_lvl_value('batch_cap', p.drill_level) * 0.25)
          + coalesce((SELECT sum(round(cf_lvl_value('batch_cap', l) * 0.25)) FROM unnest((cf_plot_levels(p, 'DRILL'))[2:4]) l WHERE l >= 1), 0))::int
$$;

-- ===== 75c: names, families and power follow the first plot =====
CREATE OR REPLACE FUNCTION cf_bld_family(p_key text) RETURNS text
LANGUAGE sql IMMUTABLE AS $$
  SELECT CASE cf_bld_base(p_key)
    WHEN 'KEEP' THEN 'CASTLE' WHEN 'WALL' THEN 'WALL' WHEN 'ACADEMY' THEN 'ACADEMY'
    WHEN 'STOREHOUSE' THEN 'STOREHOUSE' WHEN 'WATCHTOWER' THEN 'WATCHTOWER'
    WHEN 'BARRACKS' THEN 'MILITARY' WHEN 'STABLES' THEN 'MILITARY' WHEN 'ARCHERY' THEN 'MILITARY' WHEN 'SIEGE' THEN 'MILITARY'
    WHEN 'MAGE_SPIRE' THEN 'MILITARY' WHEN 'HOSPITAL' THEN 'MILITARY' WHEN 'DRILL' THEN 'MILITARY'
    WHEN 'ALLIANCE_HALL' THEN 'MILITARY' WHEN 'EMBASSY' THEN 'MILITARY' WHEN 'FORGE' THEN 'MILITARY'
    WHEN 'FARM' THEN 'PLOT' WHEN 'LUMBER' THEN 'PLOT' WHEN 'QUARRY' THEN 'PLOT' WHEN 'MINT' THEN 'PLOT' END
$$;

CREATE OR REPLACE FUNCTION cf_bld_weight(p_key text) RETURNS numeric
LANGUAGE sql IMMUTABLE AS $$
  SELECT CASE cf_bld_base(p_key)
    WHEN 'KEEP' THEN 1.00
    WHEN 'WALL' THEN 0.65 WHEN 'ACADEMY' THEN 0.65
    WHEN 'ALLIANCE_HALL' THEN 0.45 WHEN 'EMBASSY' THEN 0.45
    WHEN 'BARRACKS' THEN 0.42 WHEN 'STABLES' THEN 0.42 WHEN 'ARCHERY' THEN 0.42 WHEN 'SIEGE' THEN 0.42 WHEN 'MAGE_SPIRE' THEN 0.42
    WHEN 'WATCHTOWER' THEN 0.35 WHEN 'STOREHOUSE' THEN 0.35 WHEN 'FORGE' THEN 0.35
    WHEN 'HOSPITAL' THEN 0.22 WHEN 'DRILL' THEN 0.22
    WHEN 'FARM' THEN 0.14 WHEN 'LUMBER' THEN 0.14 WHEN 'QUARRY' THEN 0.14 WHEN 'MINT' THEN 0.14
    ELSE 0 END
$$;

CREATE OR REPLACE FUNCTION cf_bld_name(p_key text) RETURNS text
LANGUAGE sql IMMUTABLE AS $$
  SELECT CASE cf_bld_base(p_key) WHEN 'KEEP' THEN 'Castle' WHEN 'WALL' THEN 'City Wall' WHEN 'BARRACKS' THEN 'Barracks'
    WHEN 'STABLES' THEN 'Stables' WHEN 'ARCHERY' THEN 'Archery Range' WHEN 'SIEGE' THEN 'Siege Workshop'
    WHEN 'MAGE_SPIRE' THEN 'Mage Spire' WHEN 'ALLIANCE_HALL' THEN 'Hall of War' WHEN 'EMBASSY' THEN 'Embassy'
    WHEN 'HOSPITAL' THEN 'Field Hospital' WHEN 'DRILL' THEN 'Drill Grounds' WHEN 'ACADEMY' THEN 'Academy'
    WHEN 'WATCHTOWER' THEN 'Watchtower' WHEN 'STOREHOUSE' THEN 'Storehouse' WHEN 'FORGE' THEN 'Blacksmith Forge'
    WHEN 'FARM' THEN 'Farm' WHEN 'LUMBER' THEN 'Sawmill' WHEN 'QUARRY' THEN 'Quarry' WHEN 'MINT' THEN 'Gold Mine'
    ELSE initcap(lower(p_key)) END
    || CASE WHEN cf_plot_no(p_key) > 1 THEN ' ' || cf_plot_no(p_key) ELSE '' END
$$;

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
    + cf_extra_plot_power(NEW)   -- plots 2-4 (part 75)
    + cf_tiered_power(cf_player_troops(NEW), NEW.troop_tiers)
    + cf_traps_power(NEW.traps)
    + round(cf_gear_kind(NEW.gear_stats, 'power'))
    + cf_heroes_power(NEW.id)
    + cf_lord_level(NEW.honor) * 2000   -- Lord level (XP itself is far too big to count 1:1)
    + cf_research_power(NEW.research);
  RETURN NEW;
END $$;

CREATE OR REPLACE FUNCTION cf_bld_power_total(p players) RETURNS bigint
LANGUAGE sql STABLE AS $$
  SELECT cf_bld_power('KEEP', p.keep_level) + cf_bld_power('WALL', p.wall_level) + cf_bld_power('ACADEMY', p.academy_level)
    + cf_bld_power('STOREHOUSE', p.storehouse_level) + cf_bld_power('WATCHTOWER', p.watchtower_level)
    + cf_bld_power('BARRACKS', p.barracks_level) + cf_bld_power('STABLES', p.stables_level) + cf_bld_power('ARCHERY', p.archery_level)
    + cf_bld_power('SIEGE', p.siege_level) + cf_bld_power('MAGE_SPIRE', p.mage_spire_level) + cf_bld_power('HOSPITAL', p.hospital_level)
    + cf_bld_power('DRILL', p.drill_level) + cf_bld_power('ALLIANCE_HALL', p.alliance_hall_level) + cf_bld_power('EMBASSY', p.embassy_level)
    + cf_bld_power('FORGE', p.forge_level) + cf_bld_power('FARM', p.farm_level) + cf_bld_power('LUMBER', p.lumber_level)
    + cf_bld_power('QUARRY', p.quarry_level) + cf_bld_power('MINT', p.mint_level) + cf_extra_plot_power(p)
$$;

-- ===== 75d: output, upkeep and Lv 25 plot bonuses count every plot =====
CREATE OR REPLACE FUNCTION cf_accrue_player(p_id uuid) RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE
  p players; y numeric := 1;
  f bigint := 0; t bigint := 0; s bigint := 0; g bigint := 0; eat bigint := 0;
BEGIN
  SELECT * INTO p FROM players WHERE id = p_id FOR UPDATE;
  IF NOT FOUND OR p.is_bot THEN RETURN; END IF;
  -- at most every 30 seconds, so rounding never eats production
  IF LEAST(p.harvest_food_at, p.harvest_timber_at, p.harvest_stone_at, p.harvest_gold_at) > now() - interval '30 seconds' THEN RETURN; END IF;
  IF cf_in_own_turf(p) THEN y := 1.15; END IF;   -- castle inside alliance turf: +15% city output (part 67)
  f := cf_made_since(round(cf_plot_yield(p, 'FOOD')   * (y + cf_research_bonus(p.id, 'FOOD_YIELD')   / 100))::bigint, p.harvest_food_at);
  t := cf_made_since(round(cf_plot_yield(p, 'TIMBER') * (y + cf_research_bonus(p.id, 'TIMBER_YIELD') / 100))::bigint, p.harvest_timber_at);
  s := cf_made_since(round(cf_plot_yield(p, 'STONE') * (p.keep_level >= 5)::int * (y + cf_research_bonus(p.id, 'STONE_YIELD')  / 100))::bigint, p.harvest_stone_at);
  g := cf_made_since(round(cf_plot_yield(p, 'GOLD') * (p.keep_level >= 12)::int   * (y + cf_research_bonus(p.id, 'GOLD_YIELD')   / 100))::bigint, p.harvest_gold_at);
  -- army upkeep over the same stretch (at most 10 hours, like production); loose Food stops at 0 (part 64)
  eat := round(cf_upkeep_hour(p) * LEAST(GREATEST(extract(epoch FROM now() - p.harvest_food_at), 0), 36000) / 3600.0)::bigint;
  UPDATE players SET
    food   = GREATEST(LEAST(food + GREATEST(f, 0), 999999999) - eat, 0),
    timber = LEAST(timber + GREATEST(t, 0), 999999999),
    stone  = LEAST(stone  + GREATEST(s, 0), 999999999),
    gold   = LEAST(gold   + GREATEST(g, 0), 999999999),
    harvest_food_at = now(), harvest_timber_at = now(), harvest_stone_at = now(), harvest_gold_at = now(),
    last_harvest_at = now()
  WHERE id = p.id;
END $$;

CREATE OR REPLACE FUNCTION cf_upkeep_cut(p players) RETURNS numeric
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT LEAST(50, 2 * cf_plots_at(p, 'FARM', 25)   -- 2% per Lv 25 Farm (part 75)
   
    + LEAST(GREATEST(coalesce((p.talents ->> 'STEWARDS')::int, 0), 0), 30) * 0.5
    + (ARRAY[0, 0, 0, 0, 0, 2, 3, 4, 5, 6, 8, 10])[LEAST(GREATEST(cf_vip_level(p.vip_points), 1), 12)] * (cf_vip_level(p.vip_points) >= 1)::int
    + CASE WHEN p.ration_until > now() THEN 10 ELSE 0 END
    + CASE WHEN cf_in_own_turf(p) THEN 7 ELSE 0 END)::numeric
$$;

CREATE OR REPLACE FUNCTION cf_stat_snapshot(p players, p_target text DEFAULT 'KINGDOM', p_rally boolean DEFAULT false, p_home boolean DEFAULT false)
RETURNS jsonb LANGUAGE plpgsql STABLE SECURITY DEFINER SET search_path = public AS $$
DECLARE
  r jsonb := coalesce(p.research, '{}'::jsonb); g jsonb := coalesce(p.gear_stats, '{}'::jsonb); t jsonb := coalesce(p.talents, '{}'::jsonb);
  b jsonb; res jsonb; c text; cap jsonb; tot jsonb := '{}'::jsonb; k text; atk0 numeric; turf numeric := 0; def0 numeric; hp0 numeric; heroes numeric := 0; hb jsonb;
BEGIN
  hb := cf_hero_bonus(p, p_home);   -- the leading heroes (part 58)
  turf := CASE WHEN p_home AND cf_in_own_turf(p) THEN cf_atech(p.id, 'TURF_SUPREMACY') ELSE 0 END;   -- part 67
  -- Lv 25 resource plots: Sawmill +1.5% ranged & siege DEF, Quarry +1.5% infantry & trap HP, Gold Mine +1.5% cavalry & mage ATK
  cap := jsonb_build_object(
    'def_archers', 1.5 * cf_plots_at(p, 'LUMBER', 25), 'def_siege', 1.5 * cf_plots_at(p, 'LUMBER', 25),
    'hp_infantry', 1.5 * cf_plots_at(p, 'QUARRY', 25), 'trap_hp', 1.5 * cf_plots_at(p, 'QUARRY', 25),
    'atk_cavalry', 1.5 * cf_plots_at(p, 'MINT', 25), 'atk_mages', 1.5 * cf_plots_at(p, 'MINT', 25));
  atk0 := cf_parts_sum(cf_atk_parts(p, p_target)) + cf_rstat(r, 'atk_global')
          + CASE WHEN p.frenzy_until > now() THEN 5 ELSE 0 END
          + CASE WHEN p.horn_until > now() THEN 10 ELSE 0 END + turf;   -- War Horn (part 61), Turf Supremacy (part 67)   -- War Frenzy (part 59)                      -- research, talents, gear, title, VIP, alliance
  def0 := cf_parts_sum(cf_def_parts(p)) + cf_rstat(r, 'def_global') + CASE WHEN p.ward_until > now() THEN 10 ELSE 0 END + turf;   -- Iron Ward, Turf Supremacy
  hp0  := cf_lord_level(p.honor) + CASE WHEN p_home THEN p.keep_level ELSE 0 END                    -- building passive: the Keep guards its own
          + cf_rstat(r, 'hp_global') + cf_gear_stat(g, 'hp_all') + cf_talent_pct(t, 'VITALITY') + heroes
          + cf_title_pct(p.id, 'hp') + turf + CASE WHEN p.starter_skin THEN 2 ELSE 0 END;   -- + starter castle skin (part 69)   -- royal titles (part 60), Turf Supremacy (part 67)
  b := jsonb_build_object('atk', atk0 + heroes, 'def', def0 + heroes, 'hp', hp0,
    'dealt', CASE WHEN p_rally THEN 18 ELSE 0 END + cf_rstat(r, 'dealt'),
    'red', cf_rstat(r, 'red') + coalesce((hb->>'red')::numeric, 0),   -- + Kaelor / Garrick (part 72)
    'flank', coalesce((hb->>'flank')::numeric, 0), 'vs_infantry', coalesce((hb->>'vs_infantry')::numeric, 0),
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
  res := tot || jsonb_build_object(
    'battle', b,
    'build_speed', cf_research_bonus(p.id, 'MASONRY'),                                                -- research + Masons + gear + Academy passive + title
    'research_speed', cf_rstat(r, 'research_speed') + GREATEST(p.academy_level, 1)   -- Academy: +1% per level
                      + cf_talent_pct(t, 'SCHOLARS') + cf_gear_stat(g, 'research_speed') + cf_title_pct(p.id, 'research') + cf_atech(p.id, 'SHARED_BLUEPRINTS'),
    'train_speed', cf_research_bonus(p.id, 'DRILL_DOCTRINE'),                                         -- research + Drillmasters + gear + VIP
    'march_speed', cf_research_bonus(p.id, 'CARTOGRAPHY'),   -- includes hero march speed (part 72)                                            -- research + gear + VIP
    'march_cap', round((cf_march_base(p.keep_level) + cf_rstat(r, 'march_cap') + cf_talent_pct(t, 'MARSHAL') + coalesce((hb->>'march_cap')::numeric, 0) + cf_title_pct(p.id, 'march_cap'))
                 * (1 + cf_vip_pct(p.id, 'march_cap') / 100.0)),   -- VIP 11: +10%
    'rally_cap', round((cf_rally_base(p.alliance_hall_level) + cf_rstat(r, 'rally_cap')) * (1 + (cf_title_pct(p.id, 'rally_cap') + cf_atech(p.id, 'COALITION_PHALANX')) / 100.0)),
    'reinforce_cap', cf_embassy_cap(p), 'helps', cf_max_helps(p.embassy_level), 'hero_slots', cf_hero_slots(p.keep_level),
    'watch', p.watchtower_level, 'upkeep', -cf_upkeep_cut(p),   -- every upkeep cut (part 73)
    'free_finish', cf_free_finish_secs(p),
    'trap_cap', cf_player_trap_cap(p), 'wall_hp', cf_wall_hp(p),
    'gather_food', cf_rstat(r, 'gather_food') + cf_talent_pct(t, 'STEWARDS') + cf_gear_stat(g, 'gather_speed') + coalesce((hb->>'gather_food')::numeric, 0) + cf_title_pct(p.id, 'gather'),
    'gather_timber', cf_rstat(r, 'gather_timber') + cf_talent_pct(t, 'STEWARDS') + cf_gear_stat(g, 'gather_speed') + coalesce((hb->>'gather_timber')::numeric, 0) + cf_title_pct(p.id, 'gather'),
    'gather_stone', cf_rstat(r, 'gather_stone') + cf_talent_pct(t, 'STEWARDS') + cf_gear_stat(g, 'gather_speed') + coalesce((hb->>'gather_stone')::numeric, 0) + cf_title_pct(p.id, 'gather'),
    'gather_gold', cf_rstat(r, 'gather_gold') + cf_talent_pct(t, 'STEWARDS') + cf_gear_stat(g, 'gather_speed') + coalesce((hb->>'gather_gold')::numeric, 0) + cf_title_pct(p.id, 'gather'),
    'production', cf_rstat(r, 'food_yield') + cf_talent_pct(t, 'STEWARDS'),
    'trap_atk', cf_gear_stat(g, 'trap_atk') + coalesce((hb->>'trap_atk')::numeric, 0),
    'lethality', cf_rstat(r, 'pierce') + cf_gear_stat(g, 'lethality') + coalesce((hb->>'lethality')::numeric, 0),
    'beds', cf_player_beds(p), 'lord_level', cf_lord_level(p.honor), 'heroes', cf_heroes_power(p.id), 'frenzy', p.frenzy_until > now(), 'title', cf_title_of(p.id), 'in_turf', cf_in_own_turf(p), 'rally_speed', cf_atech(p.id, 'WARHORN_ASSEMBLY'), 'vip', cf_vip_level(p.vip_points), 'march_slots', cf_march_slots_of(p), 'builder2', cf_has_builder2(p), 'hero_bonus', hb, 'gear_power', cf_gear_stat(g, 'power'));
  -- master stat ceilings (part 65)
  FOREACH k IN ARRAY cf_troop_keys() LOOP
    FOREACH c IN ARRAY ARRAY['atk', 'def', 'hp'] LOOP
      res := res || jsonb_build_object(c || '_' || k, LEAST((res->>(c || '_' || k))::numeric, cf_cap(c)));
    END LOOP;
  END LOOP;
  b := res->'battle';
  b := b || jsonb_build_object('red', LEAST((b->>'red')::numeric, cf_cap('red')),
                               'pierce', LEAST((b->>'pierce')::numeric, cf_cap('pierce')),
                               'pierce_mages', LEAST((b->>'pierce_mages')::numeric, cf_cap('pierce_mages') - LEAST((b->>'pierce')::numeric, cf_cap('pierce'))));
  RETURN res || jsonb_build_object('battle', b,
    'research_speed', LEAST((res->>'research_speed')::numeric, cf_cap('research_speed')),
    'march_cap', LEAST((res->>'march_cap')::numeric, cf_cap('march_cap')),
    'rally_cap', LEAST((res->>'rally_cap')::numeric, cf_cap('rally_cap')),
    'lethality', LEAST((res->>'lethality')::numeric, cf_cap('pierce')),
    'caps', jsonb_build_object('atk', cf_cap('atk'), 'def', cf_cap('def'), 'hp', cf_cap('hp'), 'red', cf_cap('red'),
      'march_cap', cf_cap('march_cap'), 'rally_cap', cf_cap('rally_cap'), 'march_slots', cf_cap('march_slots')));
END $$;
