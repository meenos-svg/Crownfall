-- Part 82: even out every troop type at max level.
-- Maxed test lords showed Mages ending with +76% ATK and +47.5% DEF / HP from research (others ~+41% ATK,
-- +10-16% DEF, no HP), Pikemen getting nothing from Infantry heroes, legendary hero skills adding up to +350%
-- damage every 4th round, and Siege heroes barely helping.
-- 1) Research: every type now tops out at +50% ATK, +25% DEF and +25% HP from its own research.
--      Tempered Blades II / Light Barding II 4.8 a level, Bodkin Tips I / Torsion Springs I 5, Arcane Focus III 5.
--      Shield Wall I / Flank Discipline I / Padded Gambesons I 5 a level, and they now add the same HP.
--      Arcane Mastery IV becomes ATK / DEF / HP for all troops; Leyline Conduit and Cataclysmic Surge become
--      damage for all troops. Signatures stay: Mage armor pierce 15%, Cavalry flank charge, Siege wall breach.
-- 2) Battle maths: DEF % now divides the damage taken (armor pierce cuts it) instead of raising flat DEF, so
--    equal buffs on both sides cancel out and the counter wheel holds at max level (high-DEF Infantry no longer
--    pulls ahead as buffs grow).
-- 3) Heroes: Pikemen get every Infantry hero bonus; hero active skills are 0.06 of the spec % (was 0.2:
--      a maxed legendary skill now adds +105% on every 4th round, not +350%); Torvin 24 ATK / DEF / HP to Siege,
--      Delver +16 ATK / HP to Siege; Aurelia's skill also fires for Siege; a type's hero skill tops out at +120%.
-- Run after part 81.

UPDATE research_nodes SET per_level = 4.8 WHERE key IN ('TEMPERED_BLADES_II', 'LIGHT_BARDING_II');
UPDATE research_nodes SET per_level = 5 WHERE key IN ('BODKIN_TIPS_I', 'TORSION_SPRINGS_I', 'ARCANE_FOCUS_III', 'SHIELD_WALL_I', 'FLANK_DISCIPLINE_I', 'PADDED_GAMBESONS_I');
UPDATE research_nodes SET stat = 'dominion' WHERE key = 'ARCANE_MASTERY_IV';
UPDATE research_nodes SET stat = 'warcry' WHERE key IN ('LEYLINE_CONDUIT', 'CATACLYSMIC_SURGE');

UPDATE hero_defs SET passive = '{"trap_atk": 15, "atk_siege": 24, "def_siege": 24, "hp_siege": 24}'::jsonb WHERE key = 'TORVIN';
UPDATE hero_defs SET passive = passive || '{"atk_siege": 16, "hp_siege": 16}'::jsonb WHERE key = 'DELVER';
-- Aurelia's skill now also fires for Siege (she was the only legendary with no Siege role).
UPDATE hero_defs SET skill_classes = ARRAY['mages', 'archers', 'siege'] WHERE key = 'AURELIA';

CREATE OR REPLACE FUNCTION cf_stat_weight(p_want text, p_have text) RETURNS numeric
LANGUAGE sql IMMUTABLE AS $$
  SELECT CASE
    WHEN p_want = p_have THEN 1
    WHEN p_want = 'build_speed'    AND p_have = 'build_research' THEN 1
    WHEN p_want = 'research_speed' AND p_have = 'build_research' THEN 1
    WHEN p_want = 'heal_speed'     AND p_have = 'apothecary' THEN 1.25      -- Master Apothecaries: -4% cost, +5% speed
    WHEN p_want = 'heal_cost'      AND p_have = 'apothecary' THEN 1
    WHEN p_want IN ('food_yield', 'timber_yield') AND p_have IN ('ft_yield', 'all_yield') THEN 1
    WHEN p_want = 'stone_yield' AND p_have IN ('sg_yield', 'all_yield') THEN 1
    WHEN p_want = 'gold_yield'  AND p_have IN ('sg_yield', 'all_yield', 'treasury') THEN 1
    WHEN p_want IN ('gather_food', 'gather_timber') AND p_have IN ('gather_fw', 'gather_all', 'caravan') THEN 1
    WHEN p_want = 'gather_stone' AND p_have IN ('gather_so', 'gather_all', 'caravan') THEN 1
    WHEN p_want = 'gather_gold'  AND p_have IN ('gather_so', 'gather_all', 'caravan', 'treasury') THEN 1
    WHEN p_want = 'load' AND p_have = 'caravan' THEN 1
    WHEN p_want IN ('atk_infantry', 'atk_pikemen') AND p_have IN ('atk_inf', 'atk_ic') THEN 1
    WHEN p_want = 'atk_cavalry' AND p_have IN ('atk_cav', 'atk_ic') THEN 1
    WHEN p_want = 'atk_archers' AND p_have IN ('atk_rng', 'atk_rs') THEN 1
    WHEN p_want = 'atk_mages' AND p_have = 'atk_mage' THEN 1
    WHEN p_want = 'spell' AND p_have IN ('mage_dmg', 'surge') THEN 1               -- mage spell / AoE damage
    WHEN p_want = 'def_mages' AND p_have = 'mward' THEN 1
    WHEN p_want = 'hp_mages'  AND p_have = 'mward' THEN 1
    WHEN p_want = 'pierce_mages' AND p_have = 'mage_pierce' THEN 1
    WHEN p_want = 'atk_siege' AND p_have IN ('atk_sie', 'atk_rs') THEN 1
    WHEN p_want IN ('def_infantry', 'def_pikemen', 'hp_infantry', 'hp_pikemen') AND p_have = 'def_inf' THEN 1   -- + HP (part 82)
    WHEN p_want IN ('def_cavalry', 'hp_cavalry') AND p_have = 'def_cav' THEN 1
    WHEN p_want IN ('def_archers', 'def_siege', 'hp_archers', 'hp_siege') AND p_have = 'def_rs' THEN 1
    WHEN p_want = 'atk_global' AND p_have IN ('atk_all', 'dominion') THEN 1
    WHEN p_want = 'def_global' AND p_have IN ('def_all', 'aegis', 'bulwark', 'dominion') THEN 1
    WHEN p_want = 'hp_global'  AND p_have IN ('hp_all', 'aegis', 'bulwark', 'dominion') THEN 1
    WHEN p_want = 'trap_atk' AND p_have IN ('trap_ah', 'rampart') THEN 1
    WHEN p_want = 'trap_hp'  AND p_have IN ('trap_ah', 'rampart') THEN 1
    WHEN p_want = 'trap_cap' AND p_have IN ('pit_palisade', 'bastion_cap', 'rampart') THEN 1
    WHEN p_want = 'trap_build_speed' AND p_have IN ('pit_palisade', 'bastion_cap') THEN 1
    WHEN p_want = 'trap_repair_speed' AND p_have = 'trap_reset' THEN 1               -- Rapid Trap Reset: +5% speed per level
    WHEN p_want = 'trap_repair_cost' AND p_have = 'trap_reset' THEN 0.6              -- and -3% repair cost per level
    WHEN p_want = 'trap_recover' AND p_have = 'rampart' THEN 1                       -- Citadel Rampart: auto-repair 5% per level
    WHEN p_want = 'dealt'  AND p_have = 'warcry' THEN 1
    WHEN p_want = 'red'    AND p_have = 'mitigation' THEN 1
    WHEN p_want = 'pierce' AND p_have = 'lethality' THEN 1
    ELSE 0 END
$$;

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
    skill := ((ARRAY[250, 400, 600, 800])[r] + ((ARRAY[500, 850, 1300, 1750])[r] - (ARRAY[250, 400, 600, 800])[r]) * (s1 - 1) / 9.0) * 0.06;   -- part 82: was 0.2
  END IF;
  maxsk := CASE WHEN r = 1 THEN 30 ELSE 40 END;
  RETURN jsonb_build_object('class', d.class, 'passive', pas, 'skill_classes', to_jsonb(d.skill_classes),
    'stat', round((ARRAY[10, 16, 24, 32])[r] * scale, 2),
    'march', round((ARRAY[3000, 6000, 10000, 15000])[r] * coalesce(s3, 0) / 10.0),
    'skill', round(skill, 1), 'awaken', CASE WHEN r > 1 THEN 0.5 * coalesce(s4, 0) ELSE 0 END,
    'power', round((ARRAY[18000, 42000, 85000, 140000])[r]
                   * (0.4 * lf + 0.3 * h.stars / 5.0 + 0.3 * (coalesce(s1, 0) + coalesce(s2, 0) + coalesce(s3, 0) + CASE WHEN r > 1 THEN coalesce(s4, 0) ELSE 0 END)::numeric / maxsk)));
END $$;

CREATE OR REPLACE FUNCTION cf_hero_bonus(p players, p_home boolean DEFAULT false) RETURNS jsonb
LANGUAGE plpgsql STABLE SECURITY DEFINER SET search_path = public AS $$
DECLARE lead text[]; sc text := coalesce(current_setting('cf.march_heroes', true), ''); out jsonb := '{}'::jsonb; hh player_heroes; dd hero_defs; s jsonb; k text; v text; c text; names jsonb := '[]'::jsonb; allv numeric;
BEGIN
  -- part 78: a march being settled uses its own heroes; at home, heroes out on marches don't count
  IF sc LIKE p.id::text || ':%' THEN
    lead := CASE WHEN split_part(sc, ':', 2) = '-' THEN '{}'::text[] ELSE string_to_array(split_part(sc, ':', 2), ',') END;
  ELSE
    lead := p.march_heroes[1:cf_hero_slots(p.keep_level)];
    IF p_home THEN lead := ARRAY(SELECT x FROM unnest(lead) x WHERE x <> ALL (cf_busy_heroes(p.id))); END IF;
  END IF;
  FOR hh IN SELECT * FROM player_heroes h
              WHERE h.player_id = p.id AND h.stars >= 1 AND h.hero_key = ANY (lead) LOOP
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
  -- part 82: Pikemen fight beside Infantry, so every Infantry hero bonus counts for them too
  FOREACH c IN ARRAY ARRAY['atk', 'def', 'hp', 'skill', 'dealt'] LOOP
    IF out ? (c || '_infantry') THEN
      out := out || jsonb_build_object(c || '_pikemen', coalesce((out->>(c || '_pikemen'))::numeric, 0) + (out->>(c || '_infantry'))::numeric);
    END IF;
  END LOOP;
  -- part 82: a type's hero skill damage tops out at +120% (on every 4th round)
  FOREACH c IN ARRAY ARRAY['infantry', 'pikemen', 'cavalry', 'archers', 'siege', 'mages'] LOOP
    IF out ? ('skill_' || c) THEN out := out || jsonb_build_object('skill_' || c, LEAST((out->>('skill_' || c))::numeric, 120)); END IF;
  END LOOP;
  RETURN out || jsonb_build_object('names', names);
END $$;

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
                                 'hp_' || k, coalesce((b->>('hp_' || k))::numeric, 0) + coalesce((hb->>('hp_' || k))::numeric, 0)
                                                + CASE WHEN k <> 'mages' THEN cf_rstat(r, 'hp_' || k) ELSE 0 END,   -- class HP research (part 82)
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

CREATE OR REPLACE FUNCTION cf_battle_sim(p_att jsonb, p_att_mult jsonb, p_att_buff jsonb,
  p_def jsonb, p_def_mult jsonb, p_def_buff jsonb, p_wall float8, p_traps jsonb, p_trap_buff float8, p_seed bigint)
RETURNS jsonb LANGUAGE plpgsql IMMUTABLE AS $$
DECLARE
  keys text[] := cf_troop_keys();
  rw int[] := array_fill(9, ARRAY[12]); cnt float8[] := array_fill(0::float8, ARRAY[12]);
  alive float8[]; ea float8[] := array_fill(1::float8, ARRAY[12]); ed float8[] := array_fill(1::float8, ARRAY[12]); dm float8[] := array_fill(1::float8, ARRAY[12]);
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
    -- part 82: DEF % now divides the damage taken instead of raising the flat DEF, so equal buffs on both sides cancel out
    ed[i] := GREATEST(0, ts.d);
    dm[i] := GREATEST(0.1, 1 + (coalesce((buf->>'def')::float8, 0) + coalesce((buf->>('def_' || keys[i - s * 6]))::float8, 0)) / 100);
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
                     THEN 10 + coalesce((sbuf->>'charge')::float8, 0) + coalesce((sbuf->>'flank')::float8, 0) ELSE 0 END   -- + hero flank damage (part 72)
                     + CASE WHEN keys[j - en] = 'infantry' THEN coalesce((sbuf->>'vs_infantry')::float8, 0) ELSE 0 END, red)
                   / (1 + (dm[j] - 1) * GREATEST(0, 1 - pierce / 100));   -- DEF % (armor pierce cuts it too)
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
