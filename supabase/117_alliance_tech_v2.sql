-- Part 117: Alliance Tech v2. Run after part 116.
-- * The 36-node tree in 4 tabs (Growth, Economy, Warfare, Territory) with prerequisites.
-- * Members donate (3 cards, crits x2/x5/x10, a 20-min-per-donation cooldown that overheats at 4 h),
--   then R4/R5 research a full node on a timer (1 slot; Grand Council adds a 2nd).
-- * Alliance Funds (the alliance's treasury) stock the Alliance Store; Honor Coins stay the player's own.
-- * Daily / weekly / all-time donation rankings.
-- * Every node's stat is wired into the stat snapshot, battles, marches, gathering, timers and hospital.
-- The old 9-node tree is retired and every alliance starts the new tree at 0.

-- ===== 117a: tables =====
CREATE TABLE IF NOT EXISTS alliance_tech_nodes (
  node text PRIMARY KEY,
  tab int NOT NULL,             -- 1 Growth, 2 Economy, 3 Warfare, 4 Territory
  ord int NOT NULL,
  title text NOT NULL,
  max_level int NOT NULL,
  base_points int NOT NULL,     -- points for level 1; x1.35 per level
  base_sec int NOT NULL,        -- research seconds for level 1; x1.30 per level
  prereqs jsonb NOT NULL DEFAULT '[]',   -- [["node", level], ...]
  stats jsonb NOT NULL          -- {"statKey": value per level}
);
ALTER TABLE alliance_tech_nodes ENABLE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS "read alliance tech nodes" ON alliance_tech_nodes;
CREATE POLICY "read alliance tech nodes" ON alliance_tech_nodes FOR SELECT TO authenticated USING (true);
GRANT SELECT ON alliance_tech_nodes TO authenticated;

DELETE FROM alliance_tech_nodes;
INSERT INTO alliance_tech_nodes (node, tab, ord, title, max_level, base_points, base_sec, prereqs, stats) VALUES
  -- Tab 1: Alliance Growth
  ('all_great_alliance',      1, 1, 'Great Alliance I',  10,  2000,  1800, '[]', '{"alliance_member_cap_flat": 5}'),
  ('all_helping_hands',       1, 2, 'Helping Hands',     10,  2500,  2400, '[["all_great_alliance", 2]]', '{"alliance_help_count_flat": 1}'),
  ('all_swift_aid',           1, 3, 'Swift Aid',         10,  3000,  2400, '[["all_helping_hands", 2]]', '{"alliance_help_sec_flat": 30}'),
  ('all_banner_dominion',     1, 4, 'Banner Dominion',   10,  4000,  3600, '[["all_great_alliance", 3]]', '{"alliance_tower_limit_flat": 2}'),
  ('all_treasury_vault',      1, 5, 'Alliance Vault',    10,  3500,  3600, '[["all_banner_dominion", 2]]', '{"alliance_depot_cap_pct": 10}'),
  ('all_generous_tribute',    1, 6, 'Generous Tribute',  10,  5000,  5400, '[["all_swift_aid", 3]]', '{"alliance_donation_reward_pct": 2}'),
  ('all_secondary_council',   1, 7, 'Grand Council',      1, 50000, 43200, '[["all_generous_tribute", 5], ["all_banner_dominion", 5]]', '{"alliance_research_slots_flat": 1}'),
  ('all_great_alliance_2',    1, 8, 'Imperial Alliance',  5, 25000, 28800, '[["all_great_alliance", 10], ["all_secondary_council", 1]]', '{"alliance_member_cap_flat": 4}'),
  -- Tab 2: Economy & Development
  ('all_bountiful_harvest',   2, 1, 'Bountiful Harvest', 15,  2000,  1800, '[]', '{"gather_food_speed_pct": 1.5}'),
  ('all_master_foresters',    2, 2, 'Master Foresters',  15,  2000,  1800, '[]', '{"gather_wood_speed_pct": 1.5}'),
  ('all_deep_quarrying',      2, 3, 'Deep Quarrying',    15,  3000,  2700, '[["all_bountiful_harvest", 3]]', '{"gather_stone_speed_pct": 1.5}'),
  ('all_gold_prospecting',    2, 4, 'Gold Prospecting',  15,  3500,  3600, '[["all_master_foresters", 3]]', '{"gather_gold_speed_pct": 1.5}'),
  ('all_heavy_wagons',        2, 5, 'Heavy Wagons',      10,  4000,  3600, '[["all_deep_quarrying", 3], ["all_gold_prospecting", 3]]', '{"troop_load_pct": 2}'),
  ('all_guild_masons',        2, 6, 'Guild Masons',      10,  5000,  5400, '[["all_heavy_wagons", 2]]', '{"construction_speed_pct": 1}'),
  ('all_shared_archives',     2, 7, 'Shared Archives',   10,  5000,  5400, '[["all_heavy_wagons", 2]]', '{"research_speed_pct": 1}'),
  ('all_field_rations',       2, 8, 'Field Rations',     10,  6000,  7200, '[["all_guild_masons", 5], ["all_shared_archives", 5]]', '{"upkeep_reduction_pct": 1.5}'),
  -- Tab 3: Warfare
  ('all_infantry_drills',     3, 1, 'Phalanx Drills',    15,  3000,  3600, '[]', '{"infantry_atk_pct": 1, "infantry_def_pct": 1}'),
  ('all_cavalry_lances',      3, 2, 'Warhorse Lances',   15,  3000,  3600, '[]', '{"cavalry_atk_pct": 1, "cavalry_def_pct": 1}'),
  ('all_ranged_fletching',    3, 3, 'Bodkin Fletching',  15,  3000,  3600, '[["all_infantry_drills", 2]]', '{"ranged_atk_pct": 1, "ranged_def_pct": 1}'),
  ('all_mage_conclave',       3, 4, 'Arcane Conclave',   15,  3000,  3600, '[["all_cavalry_lances", 2]]', '{"mage_atk_pct": 1, "mage_def_pct": 1}'),
  ('all_siege_torsion',       3, 5, 'Torsion Engines',   15,  3000,  3600, '[["all_ranged_fletching", 2], ["all_mage_conclave", 2]]', '{"siege_atk_pct": 1, "siege_def_pct": 1}'),
  ('all_vanguard_vitality',   3, 6, 'Frontline Vitality',15,  5000,  5400, '[["all_infantry_drills", 5], ["all_cavalry_lances", 5]]', '{"infantry_hp_pct": 1, "cavalry_hp_pct": 1}'),
  ('all_backline_vitality',   3, 7, 'Backline Ward',     15,  5000,  5400, '[["all_ranged_fletching", 5], ["all_mage_conclave", 5], ["all_siege_torsion", 5]]', '{"ranged_hp_pct": 1, "mage_hp_pct": 1, "siege_hp_pct": 1}'),
  ('all_forced_march',        3, 8, 'Forced March',      10,  4500,  4800, '[["all_vanguard_vitality", 3]]', '{"march_speed_pct": 1.5}'),
  ('all_monster_slayers',     3, 9, 'Beast Slayers',     10,  4000,  3600, '[["all_forced_march", 2]]', '{"monster_march_speed_pct": 2.5, "pve_monster_dmg_pct": 1.5}'),
  ('all_war_drums',           3,10, 'War Drums',         10,  8000, 10800, '[["all_vanguard_vitality", 5], ["all_backline_vitality", 5]]', '{"march_cap_flat": 1000}'),
  ('all_grand_coalition',     3,11, 'Grand Coalition',   10, 10000, 14400, '[["all_war_drums", 3]]', '{"rally_cap_pct": 2}'),
  ('all_total_war',           3,12, 'Crownfall Supremacy',10,15000, 21600, '[["all_war_drums", 5], ["all_grand_coalition", 5]]', '{"all_troop_atk_pct": 1, "all_troop_def_pct": 1, "all_troop_hp_pct": 1}'),
  -- Tab 4: Territory, Garrison & Traps
  ('all_stone_bastions',      4, 1, 'Stone Bastions',    10,  3500,  3600, '[]', '{"alliance_building_durability_pct": 5}'),
  ('all_rapid_fortification', 4, 2, 'Rapid Fortification',10, 3500,  3600, '[["all_stone_bastions", 2]]', '{"alliance_build_speed_pct": 3}'),
  ('all_deadly_ramparts',     4, 3, 'Deadly Ramparts',   15,  4500,  5400, '[["all_stone_bastions", 3]]', '{"trap_atk_pct": 1.5, "wall_hp_pct": 1}'),
  ('all_reinforcement_roads', 4, 4, 'King''s Highways',  10,  4500,  5400, '[["all_rapid_fortification", 3]]', '{"reinforce_march_speed_pct": 3}'),
  ('all_homeland_zeal',       4, 5, 'Homeland Zeal',     10,  7500,  9000, '[["all_deadly_ramparts", 5], ["all_reinforcement_roads", 3]]', '{"territory_combat_atk_pct": 1, "territory_combat_def_pct": 1}'),
  ('all_citadel_garrison',    4, 6, 'Iron Garrison',     10,  8000, 10800, '[["all_homeland_zeal", 3]]', '{"garrison_atk_pct": 1.5, "garrison_hp_pct": 1.5}'),
  ('all_sanctuary_tents',     4, 7, 'Sanctuary Medic Tents',10,7000, 9000, '[["all_citadel_garrison", 3]]', '{"hospital_cap_pct": 2, "healing_speed_pct": 2}'),
  ('all_unbreakable_realm',   4, 8, 'Unbreakable Realm',  5, 20000, 28800, '[["all_citadel_garrison", 8], ["all_sanctuary_tents", 5]]', '{"territory_death_to_wounded_pct": 2}');

-- The old tree's levels and points are wiped: every alliance starts the new tree at 0.
DELETE FROM alliance_tech WHERE node NOT IN (SELECT node FROM alliance_tech_nodes);

CREATE TABLE IF NOT EXISTS alliance_tech_research (
  alliance_id uuid NOT NULL REFERENCES alliances(id) ON DELETE CASCADE,
  node text NOT NULL,
  started_by uuid,
  ends_at timestamptz NOT NULL,
  PRIMARY KEY (alliance_id, node)
);
ALTER TABLE alliance_tech_research ENABLE ROW LEVEL SECURITY;

CREATE TABLE IF NOT EXISTS alliance_tech_donors (
  alliance_id uuid NOT NULL REFERENCES alliances(id) ON DELETE CASCADE,
  player_id uuid NOT NULL REFERENCES players(id) ON DELETE CASCADE,
  day date NOT NULL DEFAULT (now() AT TIME ZONE 'UTC')::date,
  week date NOT NULL DEFAULT date_trunc('week', now() AT TIME ZONE 'UTC')::date,
  daily bigint NOT NULL DEFAULT 0,
  weekly bigint NOT NULL DEFAULT 0,
  total bigint NOT NULL DEFAULT 0,
  PRIMARY KEY (alliance_id, player_id)
);
ALTER TABLE alliance_tech_donors ENABLE ROW LEVEL SECURITY;

CREATE TABLE IF NOT EXISTS alliance_store (
  alliance_id uuid NOT NULL REFERENCES alliances(id) ON DELETE CASCADE,
  item text NOT NULL,
  stock int NOT NULL DEFAULT 0 CHECK (stock >= 0),
  PRIMARY KEY (alliance_id, item)
);
ALTER TABLE alliance_store ENABLE ROW LEVEL SECURITY;

ALTER TABLE alliances ADD COLUMN IF NOT EXISTS funds bigint NOT NULL DEFAULT 0;
ALTER TABLE alliances ADD COLUMN IF NOT EXISTS atech_recommended text;
ALTER TABLE players ADD COLUMN IF NOT EXISTS donate_cd_until timestamptz;
ALTER TABLE players ADD COLUMN IF NOT EXISTS donate_locked boolean NOT NULL DEFAULT false;
ALTER TABLE players ADD COLUMN IF NOT EXISTS donate_res1 text NOT NULL DEFAULT 'FOOD';
ALTER TABLE players ADD COLUMN IF NOT EXISTS donate_res2 text NOT NULL DEFAULT 'WOOD';
ALTER TABLE players ADD COLUMN IF NOT EXISTS donate_free_day date;
ALTER TABLE players ADD COLUMN IF NOT EXISTS donate_gem_day date;
ALTER TABLE players ADD COLUMN IF NOT EXISTS donate_gem_n int NOT NULL DEFAULT 0;

-- ===== 117b: levels and stats =====
CREATE OR REPLACE FUNCTION cf_atech_need(p_node text, p_level int) RETURNS bigint
LANGUAGE sql STABLE AS $$
  SELECT (round(base_points * power(1.35, GREATEST(p_level, 1) - 1) / 100) * 100)::bigint FROM alliance_tech_nodes WHERE node = p_node
$$;
CREATE OR REPLACE FUNCTION cf_atech_secs(p_node text, p_level int) RETURNS int
LANGUAGE sql STABLE AS $$
  SELECT round(base_sec * power(1.30, GREATEST(p_level, 1) - 1))::int FROM alliance_tech_nodes WHERE node = p_node
$$;
CREATE OR REPLACE FUNCTION cf_atech_max(p_node text) RETURNS int
LANGUAGE sql STABLE AS $$ SELECT max_level FROM alliance_tech_nodes WHERE node = p_node $$;
CREATE OR REPLACE FUNCTION cf_atech_nodes() RETURNS text[]
LANGUAGE sql STABLE AS $$ SELECT array_agg(node ORDER BY tab, ord) FROM alliance_tech_nodes $$;

-- Each node's level as it stands now: a research whose timer has run out counts already,
-- so every member gets the buff the moment the timer ends.
CREATE OR REPLACE FUNCTION cf_atech_levels(p_alliance uuid) RETURNS TABLE (node text, level int)
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT n.node, coalesce(t.level, 0) + CASE WHEN r.ends_at <= now() THEN 1 ELSE 0 END
    FROM alliance_tech_nodes n
    LEFT JOIN alliance_tech t ON t.alliance_id = p_alliance AND t.node = n.node
    LEFT JOIN alliance_tech_research r ON r.alliance_id = p_alliance AND r.node = n.node
$$;
CREATE OR REPLACE FUNCTION cf_atech_level(p_alliance uuid, p_node text) RETURNS int
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT coalesce((SELECT level FROM cf_atech_levels(p_alliance) WHERE node = p_node), 0)
$$;

-- Every live alliance-tech stat for an alliance: {"statKey": total}. Empty without an alliance.
CREATE OR REPLACE FUNCTION cf_atech_sheet_a(p_alliance uuid) RETURNS jsonb
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT coalesce(jsonb_object_agg(k, v), '{}'::jsonb) FROM (
    SELECT s.key AS k, sum(s.value::numeric * l.level) AS v
      FROM cf_atech_levels(p_alliance) l JOIN alliance_tech_nodes n ON n.node = l.node, jsonb_each_text(n.stats) s
     WHERE p_alliance IS NOT NULL AND l.level > 0 GROUP BY s.key) x
$$;
CREATE OR REPLACE FUNCTION cf_atech_sheet(p_player uuid) RETURNS jsonb
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT coalesce((SELECT cf_atech_sheet_a(alliance_id) FROM players WHERE id = p_player AND alliance_id IS NOT NULL), '{}'::jsonb)
$$;
CREATE OR REPLACE FUNCTION cf_ats(p_sheet jsonb, p_key text) RETURNS numeric
LANGUAGE sql IMMUTABLE AS $$ SELECT coalesce((p_sheet->>p_key)::numeric, 0) $$;

-- One stat for an alliance / for a lord (0 without an alliance). Old node names give 0.
CREATE OR REPLACE FUNCTION cf_atech_a(p_alliance uuid, p_key text) RETURNS numeric
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT coalesce(sum((n.stats->>p_key)::numeric * l.level), 0)
    FROM cf_atech_levels(p_alliance) l JOIN alliance_tech_nodes n ON n.node = l.node
   WHERE p_alliance IS NOT NULL AND n.stats ? p_key
$$;
CREATE OR REPLACE FUNCTION cf_atech(p_player uuid, p_node text) RETURNS numeric   -- p_node is a stat key now
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT coalesce((SELECT cf_atech_a(alliance_id, p_node) FROM players WHERE id = p_player AND alliance_id IS NOT NULL), 0)
$$;
-- A troop's class in the tree: pikemen count as infantry, archers as ranged.
CREATE OR REPLACE FUNCTION cf_atech_class(k text) RETURNS text
LANGUAGE sql IMMUTABLE AS $$
  SELECT CASE k WHEN 'pikemen' THEN 'infantry' WHEN 'archers' THEN 'ranged' WHEN 'mages' THEN 'mage' ELSE k END
$$;
REVOKE ALL ON FUNCTION cf_atech_levels(uuid), cf_atech_sheet_a(uuid), cf_atech_sheet(uuid), cf_atech_a(uuid, text), cf_atech(uuid, text), cf_atech_level(uuid, text)
  FROM PUBLIC, anon, authenticated;

CREATE OR REPLACE FUNCTION cf_atech_unlocked(p_alliance uuid, p_node text) RETURNS boolean
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT NOT EXISTS (
    SELECT 1 FROM alliance_tech_nodes n, jsonb_array_elements(n.prereqs) q
     WHERE n.node = p_node AND cf_atech_level(p_alliance, q->>0) < (q->>1)::int)
$$;
CREATE OR REPLACE FUNCTION cf_atech_slots(p_alliance uuid) RETURNS int
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$ SELECT 1 + cf_atech_a(p_alliance, 'alliance_research_slots_flat')::int $$;

-- Finish every research whose timer ran out: level + 1, points back to 0.
CREATE OR REPLACE FUNCTION cf_atech_settle(p_alliance uuid) RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE r alliance_tech_research; lv int;
BEGIN
  FOR r IN DELETE FROM alliance_tech_research WHERE alliance_id = p_alliance AND ends_at <= now() RETURNING * LOOP
    UPDATE alliance_tech SET level = level + 1, xp = 0 WHERE alliance_id = p_alliance AND node = r.node RETURNING level INTO lv;
    PERFORM cf_system_message(p_alliance, format('Alliance tech %s reached level %s!', (SELECT title FROM alliance_tech_nodes WHERE node = r.node), lv));
  END LOOP;
END $$;
REVOKE ALL ON FUNCTION cf_atech_unlocked(uuid, text), cf_atech_slots(uuid), cf_atech_settle(uuid) FROM PUBLIC, anon, authenticated;

-- Members: 50 + Great Alliance I (5 a level) + Imperial Alliance (4 a level) = up to 120.
CREATE OR REPLACE FUNCTION cf_member_cap(p_alliance uuid) RETURNS int
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$ SELECT 50 + cf_atech_a(p_alliance, 'alliance_member_cap_flat')::int $$;
-- Banners: 10 + Banner Dominion (2 a level).
CREATE OR REPLACE FUNCTION cf_banner_cap(p_alliance uuid) RETURNS int
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$ SELECT 10 + cf_atech_a(p_alliance, 'alliance_tower_limit_flat')::int $$;
-- Daily trade cap: 100,000 per Alliance Hall level, + Alliance Vault.
CREATE OR REPLACE FUNCTION cf_trade_daily_cap(p players) RETURNS bigint
LANGUAGE sql STABLE AS $$ SELECT round(100000 * GREATEST(p.alliance_hall_level, 1) * (1 + cf_atech(p.id, 'alliance_depot_cap_pct') / 100.0))::bigint $$;

-- ===== 117c: donations =====
-- The resource cards: card 1 costs 1,000 x Keep level of one resource (Stone x0.45, Gold x0.12), card 2 four times that.
CREATE OR REPLACE FUNCTION cf_donate_amount(p players, p_res text, p_card int) RETURNS bigint
LANGUAGE sql STABLE AS $$
  SELECT (ceil(1000 * GREATEST(p.keep_level, 1) * CASE p_res WHEN 'STONE' THEN 0.45 WHEN 'GOLD' THEN 0.12 ELSE 1 END
               * CASE WHEN p_card = 2 THEN 4 ELSE 1 END / 100) * 100)::bigint
$$;
CREATE OR REPLACE FUNCTION cf_donate_gem_cost(p players) RETURNS int
LANGUAGE sql STABLE AS $$
  SELECT 50 + 20 * CASE WHEN p.donate_gem_day = (now() AT TIME ZONE 'UTC')::date THEN p.donate_gem_n ELSE 0 END
$$;
CREATE OR REPLACE FUNCTION cf_donate_free(p players) RETURNS boolean
LANGUAGE sql STABLE AS $$ SELECT p.donate_free_day IS DISTINCT FROM (now() AT TIME ZONE 'UTC')::date $$;
-- Seconds left on the cooldown, and whether it has overheated (>= 4 h, locked until it hits 0).
CREATE OR REPLACE FUNCTION cf_donate_left(p players) RETURNS int
LANGUAGE sql STABLE AS $$ SELECT GREATEST(ceil(extract(epoch FROM coalesce(p.donate_cd_until, now()) - now())), 0)::int $$;
CREATE OR REPLACE FUNCTION cf_donate_locked(p players) RETURNS boolean
LANGUAGE sql STABLE AS $$ SELECT p.donate_locked AND cf_donate_left(p) > 0 $$;
-- A crit roll: x1 75%, x2 18%, x5 5%, x10 2%. Tests can force it with the setting cf.atech_roll.
CREATE OR REPLACE FUNCTION cf_donate_roll() RETURNS int
LANGUAGE plpgsql VOLATILE AS $$
DECLARE f text := current_setting('cf.atech_roll', true); r float8 := random();
BEGIN
  IF coalesce(f, '') <> '' THEN RETURN f::int; END IF;
  RETURN CASE WHEN r < 0.02 THEN 10 WHEN r < 0.07 THEN 5 WHEN r < 0.25 THEN 2 ELSE 1 END;
END $$;
CREATE OR REPLACE FUNCTION cf_donate_next_res(p_now text) RETURNS text
LANGUAGE sql VOLATILE AS $$
  SELECT x FROM unnest(ARRAY['FOOD', 'WOOD', 'STONE', 'GOLD']) x WHERE x <> p_now ORDER BY random() LIMIT 1
$$;

-- Donate: p_card 1 (basic resource, or the free daily tap), 2 (big resource bundle), 3 (Gems, 50 + 20 per gem donation today).
-- Cards 1 and 2 add 20 minutes of cooldown; at 4 hours they lock until it runs down (or Clear Cooldown). Gems skip the cooldown.
CREATE OR REPLACE FUNCTION donate_alliance_tech_card(p_node text, p_card int) RETURNS jsonb
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE me players := cf_me_for_update(); n alliance_tech_nodes; t alliance_tech; need bigint; mult int; base int; pts bigint; got bigint;
        reward bigint; res text; amt bigint; gems int := 0; free boolean := false; left_s int; today date := (now() AT TIME ZONE 'UTC')::date;
        wk date := date_trunc('week', now() AT TIME ZONE 'UTC')::date;
BEGIN
  IF me.alliance_id IS NULL THEN RAISE EXCEPTION 'Join an alliance first.'; END IF;
  SELECT * INTO n FROM alliance_tech_nodes WHERE node = p_node;
  IF NOT FOUND THEN RAISE EXCEPTION 'Unknown alliance tech.'; END IF;
  IF p_card NOT IN (1, 2, 3) THEN RAISE EXCEPTION 'Pick a donation card.'; END IF;
  PERFORM cf_atech_settle(me.alliance_id);
  IF NOT cf_atech_unlocked(me.alliance_id, n.node) THEN RAISE EXCEPTION '% is still locked.', n.title; END IF;
  INSERT INTO alliance_tech (alliance_id, node) VALUES (me.alliance_id, n.node) ON CONFLICT DO NOTHING;
  SELECT * INTO t FROM alliance_tech WHERE alliance_id = me.alliance_id AND node = n.node FOR UPDATE;
  IF t.level >= n.max_level THEN RAISE EXCEPTION '% is maxed.', n.title; END IF;
  need := cf_atech_need(n.node, t.level + 1);
  IF t.xp >= need THEN RAISE EXCEPTION '% is full: waiting for R4/R5 to research it.', n.title; END IF;

  IF p_card IN (1, 2) THEN
    IF cf_donate_locked(me) THEN
      RAISE EXCEPTION 'Overheated: resource donations unlock in %.', to_char(make_interval(secs => cf_donate_left(me)), 'HH24:MI:SS');
    END IF;
    res := CASE WHEN p_card = 1 THEN me.donate_res1 ELSE me.donate_res2 END;
    free := p_card = 1 AND cf_donate_free(me);
    IF NOT free THEN
      amt := cf_donate_amount(me, res, p_card);
      IF (CASE res WHEN 'FOOD' THEN me.food WHEN 'WOOD' THEN me.timber WHEN 'STONE' THEN me.stone ELSE me.gold END) < amt THEN
        RAISE EXCEPTION 'Not enough %: this donation costs %.', initcap(res), to_char(amt, 'FM999,999,999');
      END IF;
      UPDATE players SET food = food - CASE WHEN res = 'FOOD' THEN amt ELSE 0 END, timber = timber - CASE WHEN res = 'WOOD' THEN amt ELSE 0 END,
                         stone = stone - CASE WHEN res = 'STONE' THEN amt ELSE 0 END, gold = gold - CASE WHEN res = 'GOLD' THEN amt ELSE 0 END
       WHERE id = me.id;
    END IF;
    left_s := cf_donate_left(me) + 1200;
    UPDATE players SET donate_cd_until = now() + make_interval(secs => left_s), donate_locked = left_s >= 14400,
                       donate_free_day = CASE WHEN free THEN today ELSE donate_free_day END
     WHERE id = me.id;
    base := CASE WHEN p_card = 1 THEN 100 ELSE 400 END;
  ELSE
    gems := cf_donate_gem_cost(me);
    PERFORM cf_spend_gems(me.id, gems);
    UPDATE players SET donate_gem_n = CASE WHEN donate_gem_day = today THEN donate_gem_n + 1 ELSE 1 END, donate_gem_day = today WHERE id = me.id;
    base := 1000;
  END IF;

  mult := cf_donate_roll();
  pts := base::bigint * mult;
  got := LEAST(pts, need - t.xp);                                                        -- the tech caps at its bar...
  reward := round(pts * (1 + cf_atech_a(me.alliance_id, 'alliance_donation_reward_pct') / 100.0));   -- ...the rewards don't
  UPDATE alliance_tech SET xp = xp + got WHERE alliance_id = me.alliance_id AND node = n.node RETURNING * INTO t;
  PERFORM cf_give_honor_coins(me.id, LEAST(reward, 2000000000)::int);
  UPDATE alliances SET funds = funds + reward WHERE id = me.alliance_id;
  UPDATE players SET tech_given = tech_given + 1, donate_res1 = CASE WHEN p_card = 1 THEN cf_donate_next_res(donate_res1) ELSE donate_res1 END,
                     donate_res2 = CASE WHEN p_card = 2 THEN cf_donate_next_res(donate_res2) ELSE donate_res2 END
   WHERE id = me.id;
  INSERT INTO alliance_tech_donors AS d (alliance_id, player_id, day, week, daily, weekly, total)
  VALUES (me.alliance_id, me.id, today, wk, pts, pts, pts)
  ON CONFLICT (alliance_id, player_id) DO UPDATE SET
    daily = CASE WHEN d.day = today THEN d.daily ELSE 0 END + pts,
    weekly = CASE WHEN d.week = wk THEN d.weekly ELSE 0 END + pts,
    total = d.total + pts, day = today, week = wk;
  SELECT * INTO me FROM players WHERE id = me.id;
  RETURN jsonb_build_object('mult', mult, 'points', got, 'honor', reward, 'funds', reward, 'xp', t.xp, 'need', need,
    'paid', CASE WHEN p_card = 3 THEN jsonb_build_object('gems', gems) WHEN free THEN jsonb_build_object('free', true) ELSE jsonb_build_object(lower(res), amt) END,
    'cooldown_left', cf_donate_left(me), 'locked', cf_donate_locked(me));
END $$;

-- The old two-button donate maps onto the cards (RES -> card 1, GEMS -> card 3).
CREATE OR REPLACE FUNCTION donate_alliance_tech(p_node text, p_pay text DEFAULT 'RES') RETURNS jsonb
LANGUAGE sql SECURITY DEFINER SET search_path = public AS $$
  SELECT donate_alliance_tech_card(p_node, CASE WHEN upper(coalesce(p_pay, 'RES')) = 'GEMS' THEN 3 ELSE 1 END)
$$;

-- Clear the cooldown for 1 Gem per minute left.
CREATE OR REPLACE FUNCTION clear_donation_cooldown() RETURNS jsonb
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE me players := cf_me_for_update(); cost int := ceil(cf_donate_left(me) / 60.0)::int;
BEGIN
  IF cost < 1 THEN RAISE EXCEPTION 'There is no cooldown to clear.'; END IF;
  PERFORM cf_spend_gems(me.id, cost);
  UPDATE players SET donate_cd_until = NULL, donate_locked = false WHERE id = me.id;
  RETURN jsonb_build_object('gems', cost);
END $$;

-- ===== 117d: officers: recommend and research =====
CREATE OR REPLACE FUNCTION set_alliance_tech_recommended(p_node text) RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE me players := cf_me_for_update();
BEGIN
  IF me.alliance_id IS NULL OR cf_rank_of(me) < 4 THEN RAISE EXCEPTION 'Only R4 and R5 can recommend a tech.'; END IF;
  IF p_node IS NOT NULL AND NOT EXISTS (SELECT 1 FROM alliance_tech_nodes WHERE node = p_node) THEN RAISE EXCEPTION 'Unknown alliance tech.'; END IF;
  UPDATE alliances SET atech_recommended = p_node WHERE id = me.alliance_id;
END $$;

CREATE OR REPLACE FUNCTION start_alliance_tech_research(p_node text) RETURNS jsonb
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE me players := cf_me_for_update(); n alliance_tech_nodes; t alliance_tech; busy int; secs int;
BEGIN
  IF me.alliance_id IS NULL OR cf_rank_of(me) < 4 THEN RAISE EXCEPTION 'Only R4 and R5 can research alliance tech.'; END IF;
  SELECT * INTO n FROM alliance_tech_nodes WHERE node = p_node;
  IF NOT FOUND THEN RAISE EXCEPTION 'Unknown alliance tech.'; END IF;
  PERFORM pg_advisory_xact_lock(hashtext('atech:' || me.alliance_id::text));
  PERFORM cf_atech_settle(me.alliance_id);
  SELECT * INTO t FROM alliance_tech WHERE alliance_id = me.alliance_id AND node = n.node FOR UPDATE;
  IF NOT FOUND OR t.xp < cf_atech_need(n.node, t.level + 1) THEN RAISE EXCEPTION '% needs more donations first.', n.title; END IF;
  IF t.level >= n.max_level THEN RAISE EXCEPTION '% is maxed.', n.title; END IF;
  IF EXISTS (SELECT 1 FROM alliance_tech_research WHERE alliance_id = me.alliance_id AND node = n.node) THEN RAISE EXCEPTION '% is already researching.', n.title; END IF;
  SELECT count(*) INTO busy FROM alliance_tech_research WHERE alliance_id = me.alliance_id;
  IF busy >= cf_atech_slots(me.alliance_id) THEN
    RAISE EXCEPTION 'The research slot is busy%.', CASE WHEN cf_atech_slots(me.alliance_id) < 2 THEN ' (Grand Council adds a second)' ELSE '' END;
  END IF;
  secs := cf_atech_secs(n.node, t.level + 1);
  INSERT INTO alliance_tech_research (alliance_id, node, started_by, ends_at) VALUES (me.alliance_id, n.node, me.id, now() + make_interval(secs => secs));
  PERFORM cf_system_message(me.alliance_id, format('%s started researching %s level %s.', me.username, n.title, t.level + 1));
  RETURN my_alliance_tech();
END $$;
-- The old instant research now starts the timer.
CREATE OR REPLACE FUNCTION research_alliance_tech(p_node text) RETURNS jsonb
LANGUAGE sql SECURITY DEFINER SET search_path = public AS $$ SELECT start_alliance_tech_research(p_node) $$;

-- ===== 117e: what the screen reads =====
CREATE OR REPLACE FUNCTION my_alliance_tech() RETURNS jsonb
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE p players; a alliances;
BEGIN
  SELECT * INTO p FROM players WHERE id = auth.uid();
  IF p.alliance_id IS NOT NULL THEN PERFORM cf_atech_settle(p.alliance_id); SELECT * INTO a FROM alliances WHERE id = p.alliance_id; END IF;
  RETURN jsonb_build_object(
    'honor_coins', p.honor_coins, 'funds', coalesce(a.funds, 0), 'rank', cf_rank_of(p), 'can_research', p.alliance_id IS NOT NULL AND cf_rank_of(p) >= 4,
    'member_cap', CASE WHEN p.alliance_id IS NOT NULL THEN cf_member_cap(p.alliance_id) ELSE 50 END,
    'recommended', a.atech_recommended, 'slots', CASE WHEN p.alliance_id IS NOT NULL THEN cf_atech_slots(p.alliance_id) ELSE 1 END,
    'cooldown', jsonb_build_object('left', cf_donate_left(p), 'locked', cf_donate_locked(p), 'cap', 14400, 'step', 1200,
                                   'clear_gems', ceil(cf_donate_left(p) / 60.0)::int),
    'cards', jsonb_build_array(
      jsonb_build_object('card', 1, 'res', p.donate_res1, 'amount', cf_donate_amount(p, p.donate_res1, 1), 'free', cf_donate_free(p), 'points', 100),
      jsonb_build_object('card', 2, 'res', p.donate_res2, 'amount', cf_donate_amount(p, p.donate_res2, 2), 'points', 400),
      jsonb_build_object('card', 3, 'gems', cf_donate_gem_cost(p), 'points', 1000)),
    'reward_pct', cf_atech_a(p.alliance_id, 'alliance_donation_reward_pct'),
    'sheet', cf_atech_sheet_a(p.alliance_id),
    'nodes', (SELECT jsonb_agg(jsonb_build_object('node', n.node, 'level', coalesce(t.level, 0), 'max', n.max_level, 'xp', coalesce(t.xp, 0),
        'need', CASE WHEN coalesce(t.level, 0) < n.max_level THEN cf_atech_need(n.node, coalesce(t.level, 0) + 1) END,
        'secs', CASE WHEN coalesce(t.level, 0) < n.max_level THEN cf_atech_secs(n.node, coalesce(t.level, 0) + 1) END,
        'unlocked', p.alliance_id IS NOT NULL AND cf_atech_unlocked(p.alliance_id, n.node),
        'research_ends', r.ends_at) ORDER BY n.tab, n.ord)
      FROM alliance_tech_nodes n
      LEFT JOIN alliance_tech t ON t.alliance_id = p.alliance_id AND t.node = n.node
      LEFT JOIN alliance_tech_research r ON r.alliance_id = p.alliance_id AND r.node = n.node));
END $$;

-- Donation rankings for my alliance: DAILY, WEEKLY or ALL. Daily resets at 00:00 UTC, weekly on Monday.
CREATE OR REPLACE FUNCTION alliance_tech_rankings(p_period text DEFAULT 'DAILY') RETURNS jsonb
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT coalesce(jsonb_agg(jsonb_build_object('player_id', x.id, 'name', x.username, 'points', x.pts) ORDER BY x.pts DESC, x.username), '[]'::jsonb)
    FROM (SELECT pl.id, pl.username,
                 CASE upper(coalesce(p_period, 'DAILY'))
                   WHEN 'ALL' THEN d.total
                   WHEN 'WEEKLY' THEN CASE WHEN d.week = date_trunc('week', now() AT TIME ZONE 'UTC')::date THEN d.weekly ELSE 0 END
                   ELSE CASE WHEN d.day = (now() AT TIME ZONE 'UTC')::date THEN d.daily ELSE 0 END END AS pts
            FROM players me JOIN alliance_tech_donors d ON d.alliance_id = me.alliance_id
            JOIN players pl ON pl.id = d.player_id AND pl.alliance_id = me.alliance_id
           WHERE me.id = auth.uid()) x
   WHERE x.pts > 0
$$;

-- ===== 117f: the Alliance Store: R4/R5 stock it with Funds, members buy with Honor Coins =====
CREATE OR REPLACE FUNCTION cf_store_items() RETURNS text[]
LANGUAGE sql IMMUTABLE AS $$
  SELECT ARRAY['SHIELD_8H', 'SHIELD_24H', 'TELEPORT_RANDOM', 'TELEPORT_TERRITORY', 'TELEPORT_PRECISE', 'CLOAK_24H', 'WAR_HORN_4H', 'IRON_WARD_4H',
               'MARCH_RECALL', 'RALLY_RECALL', 'SPEEDUP_5', 'SPEEDUP_15', 'SPEEDUP_60', 'BUILDER_HAMMER', 'RATION_SEAL', 'TALENT_RESET']
$$;
-- Funds to stock one: the same as its Honor Coin price.
CREATE OR REPLACE FUNCTION cf_store_fund_price(p_item text) RETURNS int
LANGUAGE sql STABLE AS $$ SELECT cf_honor_price(p_item) $$;

CREATE OR REPLACE FUNCTION my_alliance_store() RETURNS jsonb
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT jsonb_build_object('funds', coalesce(a.funds, 0), 'honor_coins', p.honor_coins, 'can_stock', p.alliance_id IS NOT NULL AND cf_rank_of(p) >= 4,
    'items', (SELECT jsonb_agg(jsonb_build_object('item', i, 'honor', cf_honor_price(i), 'funds', cf_store_fund_price(i), 'stock', coalesce(s.stock, 0)) ORDER BY o)
                FROM unnest(cf_store_items()) WITH ORDINALITY u(i, o)
                LEFT JOIN alliance_store s ON s.alliance_id = p.alliance_id AND s.item = u.i WHERE cf_honor_price(i) IS NOT NULL))
    FROM players p LEFT JOIN alliances a ON a.id = p.alliance_id WHERE p.id = auth.uid()
$$;

CREATE OR REPLACE FUNCTION stock_alliance_store(p_item text, p_qty int) RETURNS jsonb
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE me players := cf_me_for_update(); it text := upper(coalesce(p_item, '')); cost bigint; a alliances;
BEGIN
  IF me.alliance_id IS NULL OR cf_rank_of(me) < 4 THEN RAISE EXCEPTION 'Only R4 and R5 can stock the Alliance Store.'; END IF;
  IF NOT it = ANY (cf_store_items()) OR cf_honor_price(it) IS NULL THEN RAISE EXCEPTION 'The Alliance Store doesn''t carry that.'; END IF;
  IF coalesce(p_qty, 0) NOT BETWEEN 1 AND 100 THEN RAISE EXCEPTION 'Stock 1 to 100 at a time.'; END IF;
  cost := cf_store_fund_price(it)::bigint * p_qty;
  SELECT * INTO a FROM alliances WHERE id = me.alliance_id FOR UPDATE;
  IF a.funds < cost THEN RAISE EXCEPTION 'Not enough Alliance Funds: this costs %.', to_char(cost, 'FM999,999,999'); END IF;
  UPDATE alliances SET funds = funds - cost WHERE id = a.id;
  INSERT INTO alliance_store AS s (alliance_id, item, stock) VALUES (a.id, it, p_qty)
  ON CONFLICT (alliance_id, item) DO UPDATE SET stock = LEAST(s.stock + p_qty, 999);
  PERFORM cf_system_message(a.id, format('%s stocked the Alliance Store: %s x%s.', me.username, initcap(replace(it, '_', ' ')), p_qty));
  RETURN my_alliance_store();
END $$;

-- Buying with Honor Coins takes one from the alliance's stock.
CREATE OR REPLACE FUNCTION cf_take_store_stock(p_alliance uuid, p_item text) RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
BEGIN
  IF p_alliance IS NULL THEN RAISE EXCEPTION 'Join an alliance to use the Alliance Store.'; END IF;
  UPDATE alliance_store SET stock = stock - 1 WHERE alliance_id = p_alliance AND item = p_item AND stock > 0;
  IF NOT FOUND THEN RAISE EXCEPTION 'Sold out: ask an R4 or R5 to stock it.'; END IF;
END $$;
REVOKE ALL ON FUNCTION cf_take_store_stock(uuid, text) FROM PUBLIC, anon, authenticated;

-- Every alliance that exists today starts with 3 of each item, so the store isn't empty on day one.
INSERT INTO alliance_store (alliance_id, item, stock)
SELECT a.id, i, 3 FROM alliances a, unnest(cf_store_items()) i WHERE cf_honor_price(i) IS NOT NULL
ON CONFLICT DO NOTHING;

REVOKE ALL ON FUNCTION donate_alliance_tech_card(text, int), donate_alliance_tech(text, text), clear_donation_cooldown(), set_alliance_tech_recommended(text),
  start_alliance_tech_research(text), research_alliance_tech(text), my_alliance_tech(), alliance_tech_rankings(text), my_alliance_store(), stock_alliance_store(text, int)
  FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION donate_alliance_tech_card(text, int), donate_alliance_tech(text, text), clear_donation_cooldown(), set_alliance_tech_recommended(text),
  start_alliance_tech_research(text), research_alliance_tech(text), my_alliance_tech(), alliance_tech_rankings(text), my_alliance_store(), stock_alliance_store(text, int)
  TO authenticated;

-- ===== 117g: the buffs at work =====
-- Small helpers for the patched functions.
CREATE OR REPLACE FUNCTION cf_atech_travel(p_secs int, p_player uuid, p_type text, p_target text) RETURNS int
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT GREATEST(ceil(p_secs / (1 + CASE WHEN upper(p_type) = 'REINFORCE' THEN cf_atech(p_player, 'reinforce_march_speed_pct')
                                          WHEN p_target IN ('MONSTER', 'DRAGON') THEN cf_atech(p_player, 'monster_march_speed_pct')
                                          ELSE 0 END / 100.0))::int, 3)
$$;
REVOKE ALL ON FUNCTION cf_atech_travel(int, uuid, text, text) FROM PUBLIC, anon, authenticated;

-- Patch the live functions in place. Each line: function, already-done marker, regex, replacement.
DO $patch$
DECLARE d text; n text; o regprocedure; i int; f text;
  reps text[][] := ARRAY[
    -- the stat snapshot (what every screen and battle reads)
    ['cf_stat_snapshot(players,text,boolean,boolean)', 'ats jsonb',
     '(\mhb jsonb;)', '\1 ats jsonb := cf_atech_sheet(p.id);   -- alliance tech (part 117)'],
    ['cf_stat_snapshot(players,text,boolean,boolean)', 'territory_combat_atk_pct',
     'cf_atech\(p\.id,\s*''TURF_SUPREMACY''\)', 'cf_ats(ats, ''territory_combat_atk_pct'')'],
    ['cf_stat_snapshot(players,text,boolean,boolean)', 'garrison_atk_pct',
     '(THEN 10 ELSE 0 END \+ turf)(;)', '\1 + CASE WHEN p_home THEN cf_ats(ats, ''garrison_atk_pct'') ELSE 0 END\2'],
    ['cf_stat_snapshot(players,text,boolean,boolean)', 'garrison_hp_pct',
     '(cf_title_pct\(p\.id,\s*''hp''\)\s*\+\s*)turf(\s*\+)', '\1cf_ats(ats, ''all_troop_hp_pct'') + CASE WHEN p_home THEN cf_ats(ats, ''garrison_hp_pct'') ELSE 0 END\2'],
    ['cf_stat_snapshot(players,text,boolean,boolean)', 'cf_atech_class(k) || ''_atk_pct''',
     '(''atk_''\s*\|\|\s*k,\s*)(cf_rstat\(r,\s*''atk_''\s*\|\|\s*k\))', '\1cf_ats(ats, cf_atech_class(k) || ''_atk_pct'') + \2'],
    ['cf_stat_snapshot(players,text,boolean,boolean)', 'cf_atech_class(k) || ''_def_pct''',
     '(''def_''\s*\|\|\s*k,\s*)(cf_rstat\(r,\s*''def_''\s*\|\|\s*k\))', '\1cf_ats(ats, cf_atech_class(k) || ''_def_pct'') + \2'],
    ['cf_stat_snapshot(players,text,boolean,boolean)', 'cf_atech_class(k) || ''_hp_pct''',
     '(''hp_''\s*\|\|\s*k,\s*)(coalesce\(\(b->>\(''hp_''\s*\|\|\s*k\)\)::numeric,\s*0\))', '\1cf_ats(ats, cf_atech_class(k) || ''_hp_pct'') + \2'],
    ['cf_stat_snapshot(players,text,boolean,boolean)', '''research_speed_pct''',
     'cf_atech\(p\.id,\s*''SHARED_BLUEPRINTS''\)', 'cf_ats(ats, ''research_speed_pct'')'],
    ['cf_stat_snapshot(players,text,boolean,boolean)', '''rally_cap_pct''',
     'cf_atech\(p\.id,\s*''COALITION_PHALANX''\)', 'cf_ats(ats, ''rally_cap_pct'')'],
    ['cf_stat_snapshot(players,text,boolean,boolean)', '''reinforce_march_speed_pct''',
     'cf_atech\(p\.id,\s*''WARHORN_ASSEMBLY''\)', 'cf_ats(ats, ''reinforce_march_speed_pct'')'],
    ['cf_stat_snapshot(players,text,boolean,boolean)', '''march_speed_pct''',
     '(''march_speed'',\s*cf_research_bonus\(p\.id,\s*''CARTOGRAPHY''\))', '\1 + cf_ats(ats, ''march_speed_pct'')'],
    ['cf_stat_snapshot(players,text,boolean,boolean)', '''march_cap_flat''',
     '(''march_cap'',\s*round\(\(cf_march_base\(p\.keep_level\)\s*\+)', '\1 cf_ats(ats, ''march_cap_flat'') +'],
    ['cf_stat_snapshot(players,text,boolean,boolean)', '''alliance_help_count_flat''',
     '(cf_max_helps\(p\.embassy_level\))', '(\1 + cf_ats(ats, ''alliance_help_count_flat'')::int)'],
    ['cf_stat_snapshot(players,text,boolean,boolean)', '''gather_food_speed_pct''',
     '(''gather_food'',\s*)', '\1cf_ats(ats, ''gather_food_speed_pct'') + '],
    ['cf_stat_snapshot(players,text,boolean,boolean)', '''gather_wood_speed_pct''',
     '(''gather_timber'',\s*)', '\1cf_ats(ats, ''gather_wood_speed_pct'') + '],
    ['cf_stat_snapshot(players,text,boolean,boolean)', '''gather_stone_speed_pct''',
     '(''gather_stone'',\s*)', '\1cf_ats(ats, ''gather_stone_speed_pct'') + '],
    ['cf_stat_snapshot(players,text,boolean,boolean)', '''gather_gold_speed_pct''',
     '(''gather_gold'',\s*)', '\1cf_ats(ats, ''gather_gold_speed_pct'') + '],
    ['cf_stat_snapshot(players,text,boolean,boolean)', '''alliance_tech'', ats',
     '(''hero_bonus'',\s*hb,)', '\1 ''alliance_tech'', ats,'],
    -- report rows: the all-troop capstone is the "Alliance tech" line
    ['cf_atk_parts(players,text)', 'all_troop_atk_pct',
     'cf_tech_level\(p\.alliance_id,\s*''ATTACK''\)\s*\*\s*6', 'cf_atech(p.id, ''all_troop_atk_pct'')'],
    ['cf_def_parts(players)', 'all_troop_def_pct',
     'cf_tech_level\(p\.alliance_id,\s*''DEFENSE''\)\s*\*\s*6', 'cf_atech(p.id, ''all_troop_def_pct'')'],
    ['cf_battle_details()', 'att_atech',
     '(''att_bonus'',\s*CASE WHEN att\.id IS NOT NULL THEN cf_atk_parts\(att,\s*tgt\) END,)',
     '\1
      ''att_atech'', CASE WHEN att.id IS NOT NULL THEN cf_atech_sheet(att.id) END,   -- part 117
      ''def_atech'', CASE WHEN def.id IS NOT NULL AND NEW.defender_kind = ''PLAYER'' THEN cf_atech_sheet(def.id) END,'],
    -- speeds and timers
    ['cf_travel_seconds(integer,integer,integer,integer,uuid)', 'part 117',
     'cf_tech_level\(p_alliance,\s*''MARCH''\)\s*\*\s*5', '0   /* alliance march speed is in the snapshot (part 117) */'],
    ['dispatch_march(text,text,text,bigint,bigint,bigint,bigint,boolean)', 'cf_atech_travel',
     '(v_secs\s*:=\s*cf_travel_seconds\([^;]*\);)', '\1
  v_secs := cf_atech_travel(v_secs, me.id, p_type, p_target_type);   -- Beast Slayers / King''s Highways (part 117)'],
    ['launch_rally(text,text,bigint,bigint,bigint,bigint,integer)', 'reinforce_march_speed_pct',
     'cf_atech\(me\.id,\s*''WARHORN_ASSEMBLY''\)', 'cf_atech(me.id, ''reinforce_march_speed_pct'')'],
    ['cf_research_bonus(uuid,text)', 'construction_speed_pct',
     'cf_atech\(p_player,\s*''SHARED_BLUEPRINTS''\)', 'cf_atech(p_player, ''construction_speed_pct'')'],
    ['cf_research_bonus_raw(uuid,text)', 'pve_monster_dmg_pct',
     '(WHEN ''DRAGONLORE''\s+THEN cf_rstat\(research,\s*''monster''\))', '\1 + cf_atech(id, ''pve_monster_dmg_pct'')'],
    ['cf_resolve_monster_march(uuid)', 'pve_monster_dmg_pct',
     '(v_atk\s*:=\s*m\.troop_power[^;]*)(;)', '\1 * (1 + cf_atech(att.id, ''pve_monster_dmg_pct'') / 100.0)\2'],
    ['cf_rally_cap(players)', 'rally_cap_pct',
     'cf_atech\(p\.id,\s*''COALITION_PHALANX''\)', 'cf_atech(p.id, ''rally_cap_pct'')'],
    -- load
    ['dispatch_march(text,text,text,jsonb,boolean)', 'troop_load_pct',
     'cf_rstat\(me\.research,\s*''load''\)', '(cf_rstat(me.research, ''load'') + cf_atech(me.id, ''troop_load_pct''))'],
    ['cf_resolve_march(uuid)', 'troop_load_pct',
     'cf_rstat\(att\.research,\s*''load''\)', '(cf_rstat(att.research, ''load'') + cf_atech(att.id, ''troop_load_pct''))'],
    ['cf_resolve_tile_march(uuid)', 'troop_load_pct',
     'cf_rstat\(att\.research,\s*''load''\)', '(cf_rstat(att.research, ''load'') + cf_atech(att.id, ''troop_load_pct''))'],
    ['cf_resolve_rally(uuid)', 'troop_load_pct',
     '(cf_rstat\(\(SELECT research FROM players WHERE id = r\.leader_id\),\s*''load''\))', '(\1 + cf_atech(r.leader_id, ''troop_load_pct''))'],
    -- helps
    ['cf_apply_help(uuid,uuid)', 'alliance_help_sec_flat',
     'cf_atech\(t\.id,\s*''BROTHERHOOD_HELPS''\)', 'cf_atech(t.id, ''alliance_help_sec_flat'')'],
    ['request_alliance_help(text)', 'alliance_help_count_flat',
     '(cf_max_helps\(p\.embassy_level\))', '(\1 + cf_atech(p.id, ''alliance_help_count_flat'')::int)'],
    -- economy
    ['cf_upkeep_cut(players)', 'upkeep_reduction_pct',
     '(THEN 7 ELSE 0 END)\)', '\1 + cf_atech(p.id, ''upkeep_reduction_pct''))'],
    -- hospital
    ['cf_player_beds(players)', 'hospital_cap_pct',
     '(cf_research_bonus\(pl\.id,\s*''FIELD_MEDICINE''\))', '\1 + cf_atech(pl.id, ''hospital_cap_pct'')'],
    ['start_heal(jsonb)', 'healing_speed_pct',
     '(cf_title_pct\(p\.id,\s*''heal''\))', '\1 + cf_atech(p.id, ''healing_speed_pct'')'],
    ['cf_hospitalize(uuid,jsonb,jsonb,numeric)', 'territory_death_to_wounded_pct',
     '(tri\s*:=\s*LEAST\(cf_rstat\(pl\.research,\s*''triage''\),\s*cf_cap\(''triage''\)\))(;)',
     '\1 + CASE WHEN cf_in_own_turf(pl) THEN cf_atech(pl.id, ''territory_death_to_wounded_pct'') ELSE 0 END\2   -- Unbreakable Realm (part 117)'],
    -- walls, traps, banners
    ['cf_wall_hp(players)', 'wall_hp_pct',
     '(\* 0\.10\)) END', '\1 * (1 + cf_atech(p.id, ''wall_hp_pct'') / 100.0) END'],
    ['cf_trap_buff(players)', 'trap_atk_pct',
     '(THEN 10 ELSE 0 END)', '\1 + cf_atech(p.id, ''trap_atk_pct'')::float8'],
    ['cf_banner_target(players,text)', 'alliance_building_durability_pct',
     'cf_atech_value\(''TURF_SUPREMACY'',\s*cf_atech_level\((\w+\.alliance_id),\s*''TURF_SUPREMACY''\)\)', 'cf_atech_a(\1, ''alliance_building_durability_pct'')'],
    ['cf_resolve_banner_march(uuid)', 'alliance_building_durability_pct',
     'cf_atech_value\(''TURF_SUPREMACY'',\s*cf_atech_level\((\w+\.alliance_id),\s*''TURF_SUPREMACY''\)\)', 'cf_atech_a(\1, ''alliance_building_durability_pct'')'],
    -- the Alliance Store sells from stock
    ['gem_shop_buy(text,jsonb,text)', 'cf_take_store_stock',
     '(IF honor AND me\.honor_coins < price THEN RAISE EXCEPTION [^;]*; END IF;)', '\1
  IF honor THEN PERFORM cf_take_store_stock(me.alliance_id, it); END IF;   -- part 117']
  ];
BEGIN
  i := 1;
  WHILE i <= array_length(reps, 1) LOOP
    f := reps[i][1];
    o := f::regprocedure;
    d := pg_get_functiondef(o);
    n := d;
    -- every patch for this function goes into one new version of it
    WHILE i <= array_length(reps, 1) AND reps[i][1] = f LOOP
      IF position(reps[i][2] IN n) = 0 THEN
        d := n;
        n := regexp_replace(d, reps[i][3], reps[i][4], 'g');
        IF n = d THEN RAISE EXCEPTION 'part 117: no match in % for: %', f, left(reps[i][3], 80); END IF;
      END IF;
      i := i + 1;
    END LOOP;
    IF n <> pg_get_functiondef(o) THEN EXECUTE n; END IF;
  END LOOP;
END $patch$;
