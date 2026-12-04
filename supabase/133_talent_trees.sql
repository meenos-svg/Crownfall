-- Part 133: Lord talent trees, Stage 1 (Warfare, Economy, Balance).
--
-- 39 nodes in three trees (29 passives + 10 active skills), from tools/talents/tree.py (the app's
-- TalentTreeData.kt is generated from the same file). Ranks live in players.talents as {node id: rank}.
--   * talent_nodes: the node table (read-only to players).
--   * learn_talent_node(node, count): spend points (checks prerequisites, the Rescue / Arcane Cataclysm
--     choice and free points); learn_talent(key) now spends 1.
--   * Bonuses: cf_tstat(talents, stat) sums a stat over the nodes. The old talent hooks keep working:
--     cf_talent_pct('WARLORD') is now all-troop ATK from the trees, 'MASONS' construction speed, etc.
--     Troop-class stats (e.g. Cavalry ATK, Mage penetration, flank) join the battle sheet with the
--     heroes' bonuses in cf_stat_snapshot. Wall trap ATK joins cf_trap_buff, beds cf_player_beds,
--     plot output per resource cf_research_bonus_raw.
--   * Active skills can be learned now; casting them arrives with the skill drawer (part 134).
--   * Every lord's talents are refunded for free (the old 8 talents are gone), presets too.
--
-- Run after part 132.

CREATE TABLE IF NOT EXISTS talent_nodes (
  id text PRIMARY KEY, tree text NOT NULL, kind text NOT NULL, row int NOT NULL, col real NOT NULL,
  name text NOT NULL, max_rank int NOT NULL, parents jsonb NOT NULL DEFAULT '[]', any_parent boolean NOT NULL DEFAULT false,
  exclusive_id text, stats jsonb NOT NULL DEFAULT '{}', cooldown_secs int, duration_secs int, codex text NOT NULL DEFAULT ''
);
ALTER TABLE talent_nodes ENABLE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS talent_nodes_read ON talent_nodes;
CREATE POLICY talent_nodes_read ON talent_nodes FOR SELECT USING (true);

DELETE FROM talent_nodes;
INSERT INTO talent_nodes (id, tree, kind, row, col, name, max_rank, parents, any_parent, exclusive_id, stats, cooldown_secs, duration_secs, codex) VALUES
  ('PAS_W01', 'WARFARE', 'PASSIVE', 0, 2.0, 'March Capacity I', 5, '[]'::jsonb, false, NULL, '{"march_cap": 500}'::jsonb, NULL, NULL, '+500 troops per march per rank.'),
  ('ACT_W01', 'WARFARE', 'OFFENSIVE_ACTIVE', 1, 2.0, 'Immediate Return', 1, '[{"id": "PAS_W01", "rank": 3}]'::jsonb, false, NULL, '{}'::jsonb, 28800, NULL, 'Recalls every march on the Realm map (not rallies) in 3 seconds.'),
  ('PAS_W02', 'WARFARE', 'PASSIVE', 2, 1.0, 'Vanguard Might', 5, '[{"id": "ACT_W01", "rank": 1}]'::jsonb, false, NULL, '{"atk_infantry": 1.6, "atk_pikemen": 1.6, "atk_cavalry": 1.6}'::jsonb, NULL, NULL, '+1.6% Infantry and Cavalry ATK per rank.'),
  ('PAS_W03', 'WARFARE', 'PASSIVE', 2, 3.0, 'Backline Fury', 5, '[{"id": "ACT_W01", "rank": 1}]'::jsonb, false, NULL, '{"atk_archers": 1.6, "atk_mages": 1.6, "atk_siege": 1.6}'::jsonb, NULL, NULL, '+1.6% Ranged, Mage and Siege ATK per rank.'),
  ('PAS_W04', 'WARFARE', 'PASSIVE', 3, 0.0, 'Infantry Bastion', 10, '[{"id": "PAS_W02", "rank": 3}]'::jsonb, false, NULL, '{"def_infantry": 1.5, "def_pikemen": 1.5, "hp_infantry": 1.5, "hp_pikemen": 1.5}'::jsonb, NULL, NULL, '+1.5% Infantry DEF and HP per rank.'),
  ('PAS_W05', 'WARFARE', 'PASSIVE', 3, 1.0, 'Cavalry Charge', 10, '[{"id": "PAS_W02", "rank": 3}]'::jsonb, false, NULL, '{"atk_cavalry": 1.5, "flank": 0.5}'::jsonb, NULL, NULL, '+1.5% Cavalry ATK and +0.5% flank damage (rounds 1-3) per rank.'),
  ('PAS_W06', 'WARFARE', 'PASSIVE', 3, 2.0, 'Arcane Conduit', 10, '[{"id": "PAS_W03", "rank": 3}]'::jsonb, false, NULL, '{"atk_mages": 1.5, "pierce_mages": 0.8}'::jsonb, NULL, NULL, '+1.5% Mage ATK and +0.8% Mage defense penetration per rank.'),
  ('PAS_W07', 'WARFARE', 'PASSIVE', 3, 3.0, 'Marksman Focus', 10, '[{"id": "PAS_W03", "rank": 3}]'::jsonb, false, NULL, '{"atk_archers": 1.5, "dealt_archers": 0.5}'::jsonb, NULL, NULL, '+1.5% Ranged ATK and +0.5% Ranged damage dealt per rank.'),
  ('PAS_W08', 'WARFARE', 'PASSIVE', 3, 4.0, 'Siege Demolition', 10, '[{"id": "PAS_W03", "rank": 3}]'::jsonb, false, NULL, '{"siege_vs_walls": 2.0}'::jsonb, NULL, NULL, '+2% Siege ATK against walls and wall traps per rank.'),
  ('ACT_W02', 'WARFARE', 'OFFENSIVE_ACTIVE', 4, 2.0, 'Total Mobilization', 1, '[{"id": "PAS_W04", "rank": 5}, {"id": "PAS_W05", "rank": 5}, {"id": "PAS_W06", "rank": 5}, {"id": "PAS_W07", "rank": 5}, {"id": "PAS_W08", "rank": 5}]'::jsonb, true, NULL, '{}'::jsonb, 43200, 3600, '+10% march capacity for 1 hour.'),
  ('PAS_W09', 'WARFARE', 'PASSIVE', 5, 1.0, 'Shieldwall Mastery', 15, '[{"id": "ACT_W02", "rank": 1}]'::jsonb, false, NULL, '{"hp_infantry": 1.2, "hp_pikemen": 1.2, "hp_cavalry": 1.2}'::jsonb, NULL, NULL, '+1.2% Infantry and Cavalry HP per rank.'),
  ('PAS_W10', 'WARFARE', 'PASSIVE', 5, 3.0, 'Eldritch Ward', 15, '[{"id": "ACT_W02", "rank": 1}]'::jsonb, false, NULL, '{"def_mages": 1.2, "def_archers": 1.2, "hp_mages": 1.2, "hp_archers": 1.2}'::jsonb, NULL, NULL, '+1.2% Mage and Ranged DEF and HP per rank.'),
  ('PAS_W11', 'WARFARE', 'PASSIVE', 6, 1.0, 'Thunderous Hooves', 15, '[{"id": "PAS_W09", "rank": 10}]'::jsonb, false, NULL, '{"atk_cavalry": 1.466667, "march_speed": 0.666667}'::jsonb, NULL, NULL, 'Up to +22% Cavalry ATK and +10% march speed.'),
  ('PAS_W12', 'WARFARE', 'PASSIVE', 6, 2.0, 'Spellweaver''s Ruin', 15, '[{"id": "PAS_W10", "rank": 10}]'::jsonb, false, NULL, '{"atk_mages": 1.466667, "dealt_mages": 0.333333}'::jsonb, NULL, NULL, 'Up to +22% Mage ATK and +5% Mage cleave damage.'),
  ('PAS_W13', 'WARFARE', 'PASSIVE', 6, 3.0, 'Lethal Volley', 15, '[{"id": "PAS_W10", "rank": 10}]'::jsonb, false, NULL, '{"atk_archers": 1.466667, "atk_siege": 0.666667}'::jsonb, NULL, NULL, 'Up to +22% Ranged ATK and +10% Siege ATK.'),
  ('PAS_W14', 'WARFARE', 'PASSIVE', 7, 2.0, 'All-Troop Lethality', 20, '[{"id": "PAS_W11", "rank": 10}, {"id": "PAS_W12", "rank": 10}, {"id": "PAS_W13", "rank": 10}]'::jsonb, true, NULL, '{"atk_all": 0.6, "hp_all": 0.4}'::jsonb, NULL, NULL, '+0.6% ATK and +0.4% HP for all troops per rank.'),
  ('ACT_W03A', 'WARFARE', 'OFFENSIVE_ACTIVE', 8, 1.0, 'Rescue', 1, '[{"id": "PAS_W14", "rank": 15}]'::jsonb, false, 'ACT_W03B', '{}'::jsonb, 86400, NULL, 'Your next solo attack on a lord sends all your dead troops to the hospital instead (up to its room).'),
  ('ACT_W03B', 'WARFARE', 'OFFENSIVE_ACTIVE', 8, 3.0, 'Arcane Cataclysm', 1, '[{"id": "PAS_W14", "rank": 15}]'::jsonb, false, 'ACT_W03A', '{}'::jsonb, 86400, NULL, 'Your next attack deals +15% damage with all troops and +15% Mage defense penetration.'),
  ('PAS_E01', 'ECONOMY', 'PASSIVE', 0, 2.0, 'Construction Speed I', 5, '[]'::jsonb, false, NULL, '{"build_speed": 2.0}'::jsonb, NULL, NULL, '+2% construction speed per rank.'),
  ('ACT_E01', 'ECONOMY', 'ECONOMIC_ACTIVE', 1, 2.0, 'Bumper Harvest', 1, '[{"id": "PAS_E01", "rank": 3}]'::jsonb, false, NULL, '{}'::jsonb, 43200, NULL, 'Instantly collect 5 hours of your city''s Food, Wood, Stone and Gold output.'),
  ('PAS_E02', 'ECONOMY', 'PASSIVE', 2, 2.0, 'Academy Scholar I', 10, '[{"id": "ACT_E01", "rank": 1}]'::jsonb, false, NULL, '{"research_speed": 1.2}'::jsonb, NULL, NULL, '+1.2% research speed per rank.'),
  ('PAS_E03', 'ECONOMY', 'PASSIVE', 3, 1.0, 'Timber & Harvest', 10, '[{"id": "PAS_E02", "rank": 5}]'::jsonb, false, NULL, '{"yield_food": 2.5, "yield_timber": 2.5}'::jsonb, NULL, NULL, '+2.5% Food and Wood output from your plots per rank.'),
  ('PAS_E04', 'ECONOMY', 'PASSIVE', 3, 3.0, 'Masonry & Minting', 10, '[{"id": "PAS_E02", "rank": 5}]'::jsonb, false, NULL, '{"yield_stone": 2.5, "yield_gold": 2.5}'::jsonb, NULL, NULL, '+2.5% Stone and Gold output from your plots per rank.'),
  ('ACT_E02', 'ECONOMY', 'ECONOMIC_ACTIVE', 4, 2.0, 'Crazy Gathering', 1, '[{"id": "PAS_E03", "rank": 5}, {"id": "PAS_E04", "rank": 5}]'::jsonb, true, NULL, '{}'::jsonb, 86400, 7200, '+100% gathering speed on the Realm map for 2 hours.'),
  ('PAS_E05', 'ECONOMY', 'PASSIVE', 5, 2.0, 'Caravan Load Capacity', 15, '[{"id": "ACT_E02", "rank": 1}]'::jsonb, false, NULL, '{"load": 2.0}'::jsonb, NULL, NULL, '+2% troop load per rank.'),
  ('PAS_E06', 'ECONOMY', 'PASSIVE', 6, 1.0, 'Construction Speed II', 15, '[{"id": "PAS_E05", "rank": 10}]'::jsonb, false, NULL, '{"build_speed": 1.2}'::jsonb, NULL, NULL, '+1.2% construction speed per rank.'),
  ('PAS_E07', 'ECONOMY', 'PASSIVE', 6, 3.0, 'Academy Scholar II', 15, '[{"id": "PAS_E05", "rank": 10}]'::jsonb, false, NULL, '{"research_speed": 1.2}'::jsonb, NULL, NULL, '+1.2% research speed per rank.'),
  ('PAS_E08', 'ECONOMY', 'PASSIVE', 7, 2.0, 'Master Gatherer', 20, '[{"id": "PAS_E06", "rank": 10}, {"id": "PAS_E07", "rank": 10}]'::jsonb, true, NULL, '{"gather_speed": 1.75}'::jsonb, NULL, NULL, '+1.75% gathering speed for every resource per rank.'),
  ('ACT_E03', 'ECONOMY', 'ECONOMIC_ACTIVE', 8, 2.0, 'Instant Gather', 1, '[{"id": "PAS_E08", "rank": 15}]'::jsonb, false, NULL, '{}'::jsonb, 86400, NULL, 'Your gathering marches finish at once, filled up to their load, and head home.'),
  ('PAS_B01', 'BALANCE', 'PASSIVE', 0, 2.0, 'Stamina Recovery I', 5, '[]'::jsonb, false, NULL, '{"stamina_regen": 3.0}'::jsonb, NULL, NULL, '+3% stamina recovery per rank.'),
  ('ACT_B01', 'BALANCE', 'SUPPORT_ACTIVE', 1, 2.0, 'Energetic Surge', 1, '[{"id": "PAS_B01", "rank": 3}]'::jsonb, false, NULL, '{}'::jsonb, 43200, NULL, '+50 stamina at once (can go over the cap, up to 200).'),
  ('PAS_B02', 'BALANCE', 'PASSIVE', 2, 2.0, 'Monster Slayer March', 10, '[{"id": "ACT_B01", "rank": 1}]'::jsonb, false, NULL, '{"monster_march_speed": 2.5, "pve_dmg": 1.0}'::jsonb, NULL, NULL, '+2.5% march speed to monsters and bosses and +1% damage to them per rank.'),
  ('PAS_B03', 'BALANCE', 'PASSIVE', 3, 2.0, 'Sanctum & Conscription', 10, '[{"id": "PAS_B02", "rank": 5}]'::jsonb, false, NULL, '{"train_speed": 1.5}'::jsonb, NULL, NULL, '+1.5% training speed per rank.'),
  ('ACT_B02', 'BALANCE', 'SUPPORT_ACTIVE', 4, 2.0, 'Trap & Mana Surge', 1, '[{"id": "PAS_B03", "rank": 5}]'::jsonb, false, NULL, '{}'::jsonb, 64800, 3600, '500 free wall traps of your best kind, and +20% training speed for 1 hour.'),
  ('PAS_B04', 'BALANCE', 'PASSIVE', 5, 2.0, 'Expanded Infirmary', 15, '[{"id": "ACT_B02", "rank": 1}]'::jsonb, false, NULL, '{"beds_flat": 1333.333333, "heal_cost": -1.0}'::jsonb, NULL, NULL, 'Up to +20,000 hospital beds and -15% healing cost.'),
  ('PAS_B05', 'BALANCE', 'PASSIVE', 6, 1.0, 'Bastion Engineer', 15, '[{"id": "PAS_B04", "rank": 10}]'::jsonb, false, NULL, '{"trap_atk": 1.666667, "trap_build_speed": 1.666667}'::jsonb, NULL, NULL, 'Up to +25% wall trap ATK and +25% trap building speed.'),
  ('PAS_B06', 'BALANCE', 'PASSIVE', 6, 3.0, 'Garrison Arcane Watch', 15, '[{"id": "PAS_B04", "rank": 10}]'::jsonb, false, NULL, '{"garrison_def": 1.2}'::jsonb, NULL, NULL, '+1.2% DEF for all troops defending your castle per rank.'),
  ('PAS_B07', 'BALANCE', 'PASSIVE', 7, 2.0, 'Field Medic', 20, '[{"id": "PAS_B05", "rank": 10}, {"id": "PAS_B06", "rank": 10}]'::jsonb, true, NULL, '{"heal_speed": 1.75}'::jsonb, NULL, NULL, '+1.75% healing speed per rank.'),
  ('ACT_B03', 'BALANCE', 'SUPPORT_ACTIVE', 8, 2.0, 'Sovereign''s Sanctuary', 1, '[{"id": "PAS_B07", "rank": 15}]'::jsonb, false, NULL, '{}'::jsonb, 86400, 7200, '+100% storehouse protection and +20% Mage and wall trap damage when defending, for 2 hours.');

-- ---------------------------------------------------------------- ranks and stats
CREATE OR REPLACE FUNCTION cf_talent_max(p_key text) RETURNS integer LANGUAGE sql STABLE AS $$
  SELECT max_rank FROM talent_nodes WHERE id = p_key
$$;

CREATE OR REPLACE FUNCTION cf_talent_rank(t jsonb, p_key text) RETURNS integer LANGUAGE sql STABLE AS $$
  SELECT LEAST(GREATEST(coalesce((t ->> p_key)::int, 0), 0), coalesce(cf_talent_max(p_key), 0))
$$;

CREATE OR REPLACE FUNCTION cf_talents_spent(t jsonb) RETURNS integer LANGUAGE sql STABLE AS $$
  SELECT coalesce(sum(LEAST(GREATEST((t ->> n.id)::int, 0), n.max_rank)), 0)::int
    FROM talent_nodes n WHERE coalesce(t, '{}'::jsonb) ? n.id
$$;

-- The sum of one stat over every node, at its rank.
CREATE OR REPLACE FUNCTION cf_tstat(t jsonb, p_stat text) RETURNS numeric LANGUAGE sql STABLE AS $$
  SELECT round(coalesce(sum(LEAST(GREATEST((t ->> n.id)::int, 0), n.max_rank) * (n.stats ->> p_stat)::numeric), 0), 3)
    FROM talent_nodes n WHERE coalesce(t, '{}'::jsonb) ? n.id AND n.stats ? p_stat
$$;

-- The old talent hooks, now fed by the trees.
CREATE OR REPLACE FUNCTION cf_talent_pct(t jsonb, p_key text) RETURNS numeric LANGUAGE sql STABLE AS $$
  SELECT CASE p_key
    WHEN 'WARLORD'      THEN cf_tstat(t, 'atk_all')
    WHEN 'SHIELDWALL'   THEN cf_tstat(t, 'def_all')
    WHEN 'VITALITY'     THEN cf_tstat(t, 'hp_all')
    WHEN 'MARSHAL'      THEN cf_tstat(t, 'march_cap')
    WHEN 'MASONS'       THEN cf_tstat(t, 'build_speed')
    WHEN 'SCHOLARS'     THEN cf_tstat(t, 'research_speed')
    WHEN 'DRILLMASTERS' THEN cf_tstat(t, 'train_speed')
    WHEN 'STEWARDS'     THEN cf_tstat(t, 'gather_speed')
    WHEN 'LOGISTICS'    THEN cf_tstat(t, 'march_speed')
    WHEN 'YIELD_FOOD'   THEN cf_tstat(t, 'yield_food')
    WHEN 'YIELD_TIMBER' THEN cf_tstat(t, 'yield_timber')
    WHEN 'YIELD_STONE'  THEN cf_tstat(t, 'yield_stone')
    WHEN 'YIELD_GOLD'   THEN cf_tstat(t, 'yield_gold')
    ELSE 0 END
$$;

-- Troop-class and battle stats from the trees, keyed like the heroes' bonus.
CREATE OR REPLACE FUNCTION cf_talent_battle(t jsonb) RETURNS jsonb LANGUAGE sql STABLE AS $$
  SELECT coalesce(jsonb_object_agg(k, v), '{}'::jsonb) FROM (
    SELECT s.key AS k, sum(LEAST(GREATEST((t ->> n.id)::int, 0), n.max_rank) * s.value::numeric) AS v
      FROM talent_nodes n, jsonb_each_text(n.stats) s
     WHERE coalesce(t, '{}'::jsonb) ? n.id
       AND (s.key ~ '^(atk|def|hp)_(infantry|cavalry|archers|siege|pikemen|mages)$'
            OR s.key IN ('flank', 'pierce_mages', 'dealt_mages', 'dealt_archers', 'trap_atk'))
     GROUP BY s.key) x
$$;

-- Adds the numbers of b onto a (other keys of a are kept).
CREATE OR REPLACE FUNCTION cf_stats_add(a jsonb, b jsonb) RETURNS jsonb LANGUAGE sql IMMUTABLE AS $$
  SELECT coalesce(a, '{}'::jsonb) || coalesce((SELECT jsonb_object_agg(e.k, coalesce((a ->> e.k)::numeric, 0) + e.v::numeric)
                                                 FROM jsonb_each_text(coalesce(b, '{}'::jsonb)) e(k, v)), '{}'::jsonb)
$$;

DO $$ DECLARE f text; REVOKE_LIST text[] := ARRAY['cf_talent_rank(jsonb,text)', 'cf_tstat(jsonb,text)', 'cf_talent_battle(jsonb)', 'cf_stats_add(jsonb,jsonb)'];
BEGIN
  FOREACH f IN ARRAY REVOKE_LIST LOOP EXECUTE 'REVOKE EXECUTE ON FUNCTION ' || f || ' FROM PUBLIC, anon'; END LOOP;
END $$;

-- ---------------------------------------------------------------- hooks into existing functions
-- Each edit must find its spot, or the whole part stops (nothing half-applied).
DO $$
DECLARE d text; d2 text;
BEGIN
  -- the battle sheet: talents' class stats ride with the heroes' bonus; the hero list itself stays heroes only
  d := pg_get_functiondef('cf_stat_snapshot(players,text,boolean,boolean)'::regprocedure);
  IF position('cf_talent_battle' IN d) = 0 THEN
    d2 := regexp_replace(d, 'hb\s*:=\s*cf_hero_bonus\(p,\s*p_home\)\s*;', 'hb := cf_stats_add(cf_hero_bonus(p, p_home), cf_talent_battle(t));');
    IF d2 = d THEN RAISE EXCEPTION 'part 133: hero bonus line not found in cf_stat_snapshot'; END IF;
    d := d2;
    d2 := regexp_replace(d, '''hero_bonus'',\s*hb\s*,', '''hero_bonus'', cf_hero_bonus(p, p_home),');
    IF d2 = d THEN RAISE EXCEPTION 'part 133: hero_bonus entry not found in cf_stat_snapshot'; END IF;
    d := d2;
    d2 := regexp_replace(d, '(''production'',\s*cf_rstat\(r,\s*''food_yield''\)\s*\+\s*cf_talent_pct\(t,\s*)''STEWARDS''', '\1''YIELD_FOOD''');
    IF d2 = d THEN RAISE EXCEPTION 'part 133: production entry not found in cf_stat_snapshot'; END IF;
    EXECUTE d2;
  END IF;

  -- plot output: each resource has its own talent now (was Royal Stewards for all four)
  d := pg_get_functiondef('cf_research_bonus_raw(uuid,text)'::regprocedure);
  IF position('YIELD_FOOD' IN d) = 0 THEN
    d2 := d;
    d2 := regexp_replace(d2, '(WHEN\s+''FOOD_YIELD''\s+THEN\s+cf_talent_pct\(talents,\s*)''STEWARDS''', '\1''YIELD_FOOD''');
    d2 := regexp_replace(d2, '(WHEN\s+''TIMBER_YIELD''\s+THEN\s+cf_talent_pct\(talents,\s*)''STEWARDS''', '\1''YIELD_TIMBER''');
    d2 := regexp_replace(d2, '(WHEN\s+''STONE_YIELD''\s+THEN\s+cf_talent_pct\(talents,\s*)''STEWARDS''', '\1''YIELD_STONE''');
    d2 := regexp_replace(d2, '(WHEN\s+''GOLD_YIELD''\s+THEN\s+cf_talent_pct\(talents,\s*)''STEWARDS''', '\1''YIELD_GOLD''');
    IF (length(d2) - length(replace(d2, 'YIELD_', ''))) / 6 < (length(d) - length(replace(d, 'YIELD_', ''))) / 6 + 4 THEN
      RAISE EXCEPTION 'part 133: plot output entries not found in cf_research_bonus_raw';
    END IF;
    EXECUTE d2;
  END IF;

  -- hospital beds: Expanded Infirmary adds flat beds
  d := pg_get_functiondef('cf_player_beds(players)'::regprocedure);
  IF position('beds_flat' IN d) = 0 THEN
    d2 := regexp_replace(d, '\+\s*cf_rstat\(pl\.research,\s*''beds''\)', '+ cf_rstat(pl.research, ''beds'') + cf_tstat(pl.talents, ''beds_flat'')');
    IF d2 = d THEN RAISE EXCEPTION 'part 133: beds entry not found in cf_player_beds'; END IF;
    EXECUTE d2;
  END IF;
END $$;

-- Wall traps: Bastion Engineer adds trap ATK.
CREATE OR REPLACE FUNCTION cf_trap_buff(p players) RETURNS double precision LANGUAGE sql STABLE AS $$
  SELECT p.wall_level * 3 + coalesce((p.research->>'TRAPCRAFT')::int, 0) * 5.0
       + cf_rstat(p.research, 'trap_atk')::float8 + cf_gear_stat(p.gear_stats, 'trap_atk')::float8
       + coalesce((cf_hero_bonus(p, true)->>'trap_atk')::float8, 0)   -- heroes (part 67)
       + CASE WHEN cf_in_own_turf(p) THEN 10 ELSE 0 END + cf_atech(p.id, 'trap_atk_pct')::float8   -- alliance turf (part 67)
       + cf_tstat(p.talents, 'trap_atk')::float8   -- Bastion Engineer (part 133)
$$;

-- ---------------------------------------------------------------- spending points
CREATE OR REPLACE FUNCTION learn_talent_node(p_node text, p_count int DEFAULT 1) RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE p players := cf_me_for_update(); n talent_nodes; cur int; met int; need int; free int; add int; par jsonb; ex talent_nodes;
BEGIN
  SELECT * INTO n FROM talent_nodes WHERE id = p_node;
  IF NOT FOUND THEN RAISE EXCEPTION 'Unknown talent %', p_node; END IF;
  cur := cf_talent_rank(p.talents, n.id);
  IF cur >= n.max_rank THEN RAISE EXCEPTION '% is at its highest rank.', n.name; END IF;
  IF jsonb_array_length(n.parents) > 0 THEN
    met := 0;
    FOR par IN SELECT * FROM jsonb_array_elements(n.parents) LOOP
      IF cf_talent_rank(p.talents, par->>'id') >= (par->>'rank')::int THEN met := met + 1; END IF;
    END LOOP;
    need := CASE WHEN n.any_parent THEN 1 ELSE jsonb_array_length(n.parents) END;
    IF met < need THEN
      RAISE EXCEPTION 'Requires %', (SELECT string_agg(x.name || ' Lv ' || (par2->>'rank'), CASE WHEN n.any_parent THEN ' or ' ELSE ' and ' END)
                                        FROM jsonb_array_elements(n.parents) par2 JOIN talent_nodes x ON x.id = par2->>'id');
    END IF;
  END IF;
  IF n.exclusive_id IS NOT NULL AND cf_talent_rank(p.talents, n.exclusive_id) > 0 THEN
    SELECT * INTO ex FROM talent_nodes WHERE id = n.exclusive_id;
    RAISE EXCEPTION 'You chose % instead. Reset your talents to switch.', ex.name;
  END IF;
  free := cf_talent_points(cf_lord_level(p.honor)) - cf_talents_spent(p.talents);
  IF free <= 0 THEN RAISE EXCEPTION 'No talent points left. Earn Lord XP to raise your lord''s level.'; END IF;
  add := LEAST(GREATEST(coalesce(p_count, 1), 1), n.max_rank - cur, free);
  UPDATE players SET talents = coalesce(talents, '{}'::jsonb) || jsonb_build_object(n.id, cur + add)
   WHERE id = p.id RETURNING * INTO p;
  RETURN p;
END $$;
REVOKE EXECUTE ON FUNCTION learn_talent_node(text, int) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION learn_talent_node(text, int) TO authenticated;

CREATE OR REPLACE FUNCTION learn_talent(p_key text) RETURNS players
LANGUAGE sql SECURITY DEFINER SET search_path = public AS $$ SELECT learn_talent_node(p_key, 1) $$;

-- ---------------------------------------------------------------- free refund (one time)
DO $$
BEGIN
  -- Only lords still holding old talent keys are touched, so running this again changes nothing.
  IF true THEN
    INSERT INTO mail (recipient_id, sender_name, kind, subject, body)
      SELECT id, 'The Royal Court', 'SYSTEM', 'New talent trees',
             'The Lord talents are now three trees: Warfare, Economy and Balance, with active Lord skills. '
          || 'Your talent points have been refunded for free. Open your profile → Talents to spend them.'
        FROM players
       WHERE NOT is_bot AND talents IS NOT NULL AND talents <> '{}'::jsonb
         AND EXISTS (SELECT 1 FROM jsonb_object_keys(talents) k WHERE k IN ('WARLORD','SHIELDWALL','VITALITY','MARSHAL','MASONS','SCHOLARS','DRILLMASTERS','STEWARDS'));
    UPDATE players SET talents = '{}'::jsonb
     WHERE talents IS NOT NULL AND EXISTS (SELECT 1 FROM jsonb_object_keys(talents) k
                                           WHERE k IN ('WARLORD','SHIELDWALL','VITALITY','MARSHAL','MASONS','SCHOLARS','DRILLMASTERS','STEWARDS'));
    UPDATE players SET presets = (SELECT jsonb_object_agg(k, CASE WHEN jsonb_typeof(v) = 'object' THEN v || '{"talents": {}}'::jsonb ELSE v END)
                                    FROM jsonb_each(presets) e(k, v))
     WHERE presets IS NOT NULL AND EXISTS (SELECT 1 FROM jsonb_each(presets) e(k, v), jsonb_object_keys(coalesce(v->'talents', '{}'::jsonb)) tk
                                          WHERE jsonb_typeof(v) = 'object' AND tk IN ('WARLORD','SHIELDWALL','VITALITY','MARSHAL','MASONS','SCHOLARS','DRILLMASTERS','STEWARDS'));
  END IF;
END $$;
