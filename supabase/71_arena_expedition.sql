-- Part 71: Hero Vanguard Arena (async 5-hero PvP) and the Solo Expedition (stages 1-60 + idle chest). Run after part 70.

-- ===== 71a: lineups =====
-- A lineup is a list of heroes [{key, stars, level, skills}]. Each brings 1,000 troops of its class at a tier set by
-- its stars (1-4: T1-T4, 5: T4). Nobody is hurt: arena and expedition troops are not your army.
CREATE OR REPLACE FUNCTION cf_lineup_of(p_player uuid, p_heroes text[]) RETURNS jsonb
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT coalesce(jsonb_agg(jsonb_build_object('key', h.hero_key, 'stars', h.stars, 'level', h.level, 'skills', to_jsonb(h.skills))
                            ORDER BY array_position(p_heroes, h.hero_key)), '[]'::jsonb)
    FROM player_heroes h WHERE h.player_id = p_player AND h.stars >= 1 AND h.hero_key = ANY (p_heroes)
$$;

-- The battle side of a lineup: {army, mults, buffs}.
CREATE OR REPLACE FUNCTION cf_lineup_side(p_lineup jsonb) RETURNS jsonb
LANGUAGE plpgsql STABLE SECURITY DEFINER SET search_path = public AS $$
DECLARE e jsonb; hh player_heroes; dd hero_defs; s jsonb; k text; v text; c text; army jsonb := '{}'; tiers jsonb := '{}'; b jsonb := '{}';
        names jsonb := '[]'; t int; allv numeric;
BEGIN
  FOR e IN SELECT * FROM jsonb_array_elements(coalesce(p_lineup, '[]')) LOOP
    SELECT * INTO dd FROM hero_defs WHERE key = e->>'key';
    CONTINUE WHEN NOT FOUND;
    hh := ROW(NULL::uuid, dd.key, (e->>'stars')::int, 0, (e->>'level')::int, 0,
              ARRAY(SELECT jsonb_array_elements_text(e->'skills')::int))::player_heroes;
    s := cf_hero_stats(hh, dd);
    names := names || to_jsonb(dd.name);
    c := dd.skill_classes[1];
    t := LEAST(GREATEST(hh.stars, 1), 4);
    army := cf_add_troops(army, jsonb_build_object(c, 1000));
    tiers := tiers || jsonb_build_object(c, GREATEST(coalesce((tiers->>c)::int, 1), t));
    FOR k, v IN SELECT * FROM jsonb_each_text(s->'passive') LOOP
      CONTINUE WHEN k = 'all';
      b := b || jsonb_build_object(k, coalesce((b->>k)::numeric, 0) + v::numeric);
    END LOOP;
    allv := coalesce((s->'passive'->>'all')::numeric, 0);
    FOREACH c IN ARRAY cf_troop_keys() LOOP
      IF allv > 0 THEN b := b || jsonb_build_object('atk_' || c, coalesce((b->>('atk_' || c))::numeric, 0) + allv,
        'def_' || c, coalesce((b->>('def_' || c))::numeric, 0) + allv, 'hp_' || c, coalesce((b->>('hp_' || c))::numeric, 0) + allv); END IF;
      IF c = ANY (dd.skill_classes) THEN
        b := b || jsonb_build_object('skill_' || c, coalesce((b->>('skill_' || c))::numeric, 0) + (s->>'skill')::numeric,
          'dealt_' || c, coalesce((b->>('dealt_' || c))::numeric, 0) + (s->>'awaken')::numeric);
      END IF;
    END LOOP;
  END LOOP;
  b := b || jsonb_build_object('pierce', coalesce((b->>'lethality')::numeric, 0), 'skill_names', names);
  RETURN jsonb_build_object('army', army, 'mults', cf_tier_mults(tiers), 'buffs', b, 'power',
    (SELECT coalesce(sum((cf_hero_stats(ROW(NULL::uuid, d.key, (x->>'stars')::int, 0, (x->>'level')::int, 0,
       ARRAY(SELECT jsonb_array_elements_text(x->'skills')::int))::player_heroes, d)->>'power')::bigint), 0)
       FROM jsonb_array_elements(coalesce(p_lineup, '[]')) x JOIN hero_defs d ON d.key = x->>'key'));
END $$;
REVOKE ALL ON FUNCTION cf_lineup_of(uuid, text[]), cf_lineup_side(jsonb) FROM PUBLIC, anon, authenticated;

-- ===== 71b: the Arena =====
CREATE TABLE IF NOT EXISTS arena_teams (
  player_id uuid PRIMARY KEY REFERENCES players(id) ON DELETE CASCADE,
  realm_id text,
  heroes text[] NOT NULL DEFAULT '{}',   -- 1-2 front row, 3-5 back row
  rating int NOT NULL DEFAULT 1000,
  wins int NOT NULL DEFAULT 0,
  losses int NOT NULL DEFAULT 0,
  updated_at timestamptz NOT NULL DEFAULT now()
);
ALTER TABLE arena_teams ENABLE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS "read arena" ON arena_teams;
CREATE POLICY "read arena" ON arena_teams FOR SELECT TO authenticated USING (true);
GRANT SELECT ON arena_teams TO authenticated;

CREATE TABLE IF NOT EXISTS arena_fights (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  attacker_id uuid REFERENCES players(id) ON DELETE CASCADE,
  defender_id uuid REFERENCES players(id) ON DELETE SET NULL,
  defender_name text NOT NULL,
  victory boolean NOT NULL,
  delta int NOT NULL,
  rounds int,
  created_at timestamptz NOT NULL DEFAULT now()
);
ALTER TABLE arena_fights ENABLE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS "own arena fights" ON arena_fights;
CREATE POLICY "own arena fights" ON arena_fights FOR SELECT TO authenticated USING (attacker_id = auth.uid() OR defender_id = auth.uid());
GRANT SELECT ON arena_fights TO authenticated;

ALTER TABLE players ADD COLUMN IF NOT EXISTS arena_coins bigint NOT NULL DEFAULT 0;
ALTER TABLE players ADD COLUMN IF NOT EXISTS arena_day date;
ALTER TABLE players ADD COLUMN IF NOT EXISTS arena_used int NOT NULL DEFAULT 0;      -- fights today
ALTER TABLE players ADD COLUMN IF NOT EXISTS arena_bought int NOT NULL DEFAULT 0;    -- extra tickets bought today
ALTER TABLE players ADD COLUMN IF NOT EXISTS arena_daily_on date;                    -- daily coins claimed
ALTER TABLE players ADD COLUMN IF NOT EXISTS arena_weekly_on date;                   -- weekly prize claimed (the Monday)

-- Tier by rating: BRONZE < 1,100 <= SILVER < 1,400 <= GOLD < 1,700 <= DIAMOND < 2,000 <= SOVEREIGN (top 50).
CREATE OR REPLACE FUNCTION cf_arena_tier(p_rating int) RETURNS text
LANGUAGE sql IMMUTABLE AS $$
  SELECT CASE WHEN p_rating >= 2000 THEN 'SOVEREIGN' WHEN p_rating >= 1700 THEN 'DIAMOND' WHEN p_rating >= 1400 THEN 'GOLD'
              WHEN p_rating >= 1100 THEN 'SILVER' ELSE 'BRONZE' END
$$;

-- Lords without five heroes yet fight with what they have; an empty defence uses the best five.
CREATE OR REPLACE FUNCTION cf_arena_team(p_player uuid) RETURNS text[]
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT coalesce(NULLIF((SELECT heroes FROM arena_teams WHERE player_id = p_player), '{}'),
    (SELECT array_agg(k) FROM (SELECT h.hero_key k FROM player_heroes h JOIN hero_defs d ON d.key = h.hero_key
       WHERE h.player_id = p_player AND h.stars >= 1 ORDER BY d.rarity DESC, h.stars DESC, h.level DESC LIMIT 5) x), '{}')
$$;

-- A rival made up for the ladder when there aren't enough lords: heroes and stars grow with rating.
CREATE OR REPLACE FUNCTION cf_arena_npc(p_rating int, p_seed int) RETURNS jsonb
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT jsonb_agg(jsonb_build_object('key', d.key, 'stars', LEAST(5, GREATEST(1, (p_rating - 700) / 250)),
           'level', LEAST(50, GREATEST(1, (p_rating - 800) / 25)), 'skills', jsonb_build_array(LEAST(10, GREATEST(1, (p_rating - 800) / 120)), 3, 3, 0)))
    FROM (SELECT key FROM hero_defs WHERE rarity <= LEAST(4, GREATEST(1, (p_rating - 600) / 400))
           ORDER BY md5(key || p_seed::text) LIMIT 5) d
$$;
REVOKE ALL ON FUNCTION cf_arena_team(uuid), cf_arena_npc(int, int) FROM PUBLIC, anon, authenticated;

CREATE OR REPLACE FUNCTION set_arena_team(p_heroes text[]) RETURNS jsonb
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE me players := cf_me_for_update(); k text; picked text[] := '{}';
BEGIN
  FOREACH k IN ARRAY coalesce(p_heroes, '{}') LOOP
    CONTINUE WHEN k = ANY (picked);
    IF NOT EXISTS (SELECT 1 FROM player_heroes WHERE player_id = me.id AND hero_key = k AND stars >= 1) THEN RAISE EXCEPTION 'You have not summoned that hero.'; END IF;
    picked := picked || k;
  END LOOP;
  IF cardinality(picked) < 1 OR cardinality(picked) > 5 THEN RAISE EXCEPTION 'Pick 1 to 5 heroes.'; END IF;
  INSERT INTO arena_teams (player_id, realm_id, heroes) VALUES (me.id, me.home_realm_id, picked)
  ON CONFLICT (player_id) DO UPDATE SET heroes = EXCLUDED.heroes, updated_at = now();
  RETURN my_arena();
END $$;

-- The screen: my team and rating, tickets, three rivals near my rating (real lords first, then ladder rivals).
CREATE OR REPLACE FUNCTION my_arena() RETURNS jsonb
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE me players; t arena_teams; used int; rivals jsonb := '[]'; r record; n int := 0; seed int; rank int;
BEGIN
  SELECT * INTO me FROM players WHERE id = auth.uid();
  INSERT INTO arena_teams (player_id, realm_id) VALUES (me.id, me.home_realm_id) ON CONFLICT DO NOTHING;
  SELECT * INTO t FROM arena_teams WHERE player_id = me.id;
  used := CASE WHEN me.arena_day = cf_today() THEN me.arena_used ELSE 0 END;
  FOR r IN SELECT a.player_id, a.rating, p.username FROM arena_teams a JOIN players p ON p.id = a.player_id
            WHERE a.player_id <> me.id AND NOT p.is_bot AND abs(a.rating - t.rating) <= 300
              AND EXISTS (SELECT 1 FROM player_heroes h WHERE h.player_id = a.player_id AND h.stars >= 1)
            ORDER BY random() LIMIT 3 LOOP
    rivals := rivals || jsonb_build_object('id', r.player_id, 'name', r.username, 'rating', r.rating,
      'power', (cf_lineup_side(cf_lineup_of(r.player_id, cf_arena_team(r.player_id))))->'power');
    n := n + 1;
  END LOOP;
  WHILE n < 3 LOOP
    seed := (extract(doy FROM now())::int * 7 + n * 131 + abs(hashtext(me.id::text)) % 997);
    rivals := rivals || jsonb_build_object('id', 'npc:' || (t.rating + (n - 1) * 60) || ':' || seed,
      'name', (ARRAY['Iron Warden', 'Ashen Duelist', 'Gravecaller', 'Storm Herald', 'Bone Marshal'])[1 + seed % 5],
      'rating', t.rating + (n - 1) * 60, 'power', (cf_lineup_side(cf_arena_npc(t.rating + (n - 1) * 60, seed)))->'power', 'npc', true);
    n := n + 1;
  END LOOP;
  SELECT count(*) + 1 INTO rank FROM arena_teams WHERE rating > t.rating;
  RETURN jsonb_build_object('rating', t.rating, 'tier', cf_arena_tier(t.rating), 'rank', rank, 'wins', t.wins, 'losses', t.losses,
    'team', to_jsonb(cf_arena_team(me.id)), 'saved', t.heroes <> '{}', 'power', (cf_lineup_side(cf_lineup_of(me.id, cf_arena_team(me.id))))->'power',
    'tickets', GREATEST(5 + CASE WHEN me.arena_day = cf_today() THEN me.arena_bought ELSE 0 END - used, 0),
    'bought', CASE WHEN me.arena_day = cf_today() THEN me.arena_bought ELSE 0 END,
    'coins', me.arena_coins, 'daily_ready', me.arena_daily_on IS DISTINCT FROM cf_today(),
    'weekly_ready', me.arena_weekly_on IS DISTINCT FROM cf_duel_week() AND t.wins + t.losses > 0,
    'rivals', rivals,
    'log', (SELECT coalesce(jsonb_agg(jsonb_build_object('name', defender_name, 'victory', victory, 'delta', delta, 'at', created_at) ORDER BY created_at DESC), '[]')
              FROM (SELECT * FROM arena_fights WHERE attacker_id = me.id ORDER BY created_at DESC LIMIT 8) f));
END $$;

CREATE OR REPLACE FUNCTION arena_buy_ticket() RETURNS jsonb
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE me players := cf_me_for_update(); b int := CASE WHEN me.arena_day = cf_today() THEN me.arena_bought ELSE 0 END;
BEGIN
  IF b >= 5 THEN RAISE EXCEPTION 'You can buy 5 extra tickets a day.'; END IF;
  PERFORM cf_spend_gems(me.id, 50);
  UPDATE players SET arena_used = CASE WHEN arena_day = cf_today() THEN arena_used ELSE 0 END, arena_bought = b + 1, arena_day = cf_today() WHERE id = me.id;
  RETURN my_arena();
END $$;

-- Fight a rival (a lord's id or a ladder rival 'npc:<rating>:<seed>'). Elo with K = 32; the defending lord moves too.
CREATE OR REPLACE FUNCTION arena_fight(p_rival text) RETURNS jsonb
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE me players := cf_me_for_update(); mine arena_teams; them arena_teams; used int; bought int; a jsonb; d jsonb; sim jsonb; win boolean;
        rr int; nm text; delta int; npc boolean := p_rival LIKE 'npc:%'; parts text[]; rid uuid;
BEGIN
  INSERT INTO arena_teams (player_id, realm_id) VALUES (me.id, me.home_realm_id) ON CONFLICT DO NOTHING;
  SELECT * INTO mine FROM arena_teams WHERE player_id = me.id FOR UPDATE;
  used := CASE WHEN me.arena_day = cf_today() THEN me.arena_used ELSE 0 END;
  bought := CASE WHEN me.arena_day = cf_today() THEN me.arena_bought ELSE 0 END;
  IF used >= 5 + bought THEN RAISE EXCEPTION 'No arena tickets left today (5 free, up to 5 more for 50 Gems each).'; END IF;
  a := cf_lineup_side(cf_lineup_of(me.id, cf_arena_team(me.id)));
  IF cf_unit_count(a->'army') = 0 THEN RAISE EXCEPTION 'Summon a hero first.'; END IF;
  IF npc THEN
    parts := string_to_array(p_rival, ':'); rr := parts[2]::int;
    nm := (ARRAY['Iron Warden', 'Ashen Duelist', 'Gravecaller', 'Storm Herald', 'Bone Marshal'])[1 + parts[3]::int % 5];
    d := cf_lineup_side(cf_arena_npc(rr, parts[3]::int));
  ELSE
    rid := p_rival::uuid;
    SELECT * INTO them FROM arena_teams WHERE player_id = rid FOR UPDATE;
    IF NOT FOUND OR rid = me.id THEN RAISE EXCEPTION 'That rival is gone.'; END IF;
    rr := them.rating; nm := (SELECT username FROM players WHERE id = rid);
    d := cf_lineup_side(cf_lineup_of(rid, cf_arena_team(rid)));
  END IF;
  sim := cf_battle_sim(a->'army', a->'mults', a->'buffs', d->'army', d->'mults', d->'buffs', 0, '{}'::jsonb, 0, abs(hashtext(me.id::text || now()::text)));
  win := (sim->>'victory')::boolean;
  delta := round(32 * ((CASE WHEN win THEN 1 ELSE 0 END) - 1 / (1 + power(10, (rr - mine.rating) / 400.0))));
  UPDATE arena_teams SET rating = GREATEST(rating + delta, 0), wins = wins + win::int, losses = losses + (NOT win)::int, updated_at = now() WHERE player_id = me.id;
  IF NOT npc THEN UPDATE arena_teams SET rating = GREATEST(rating - delta, 0) WHERE player_id = rid; END IF;
  UPDATE players SET arena_day = cf_today(), arena_used = used + 1, arena_bought = bought WHERE id = me.id;
  INSERT INTO arena_fights (attacker_id, defender_id, defender_name, victory, delta, rounds) VALUES (me.id, rid, nm, win, delta, jsonb_array_length(coalesce(sim->'rounds', '[]')));
  PERFORM cf_emit(me.id, 'ARENA', 1);
  RETURN jsonb_build_object('victory', win, 'delta', delta, 'rival', nm, 'rounds', jsonb_array_length(coalesce(sim->'rounds', '[]')), 'arena', my_arena());
END $$;

-- Daily Arena Coins and the weekly prize, by tier (Sovereign = 2,000+ and in the top 50: 1st-10th / 11th-25th / 26th-50th).
CREATE OR REPLACE FUNCTION claim_arena_reward(p_kind text) RETURNS jsonb
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE me players := cf_me_for_update(); t arena_teams; tier text; rank int; i int; band int;
BEGIN
  SELECT * INTO t FROM arena_teams WHERE player_id = me.id;
  IF NOT FOUND THEN RAISE EXCEPTION 'Fight in the arena first.'; END IF;
  SELECT count(*) + 1 INTO rank FROM arena_teams WHERE rating > t.rating;
  tier := cf_arena_tier(t.rating);
  IF tier = 'SOVEREIGN' AND rank > 50 THEN tier := 'DIAMOND'; END IF;
  band := CASE WHEN rank <= 10 THEN 1 WHEN rank <= 25 THEN 2 ELSE 3 END;
  IF upper(p_kind) = 'DAILY' THEN
    IF me.arena_daily_on = cf_today() THEN RAISE EXCEPTION 'Already claimed today.'; END IF;
    UPDATE players SET arena_coins = arena_coins + CASE tier WHEN 'BRONZE' THEN 100 WHEN 'SILVER' THEN 200 WHEN 'GOLD' THEN 350 WHEN 'DIAMOND' THEN 550
                        ELSE (ARRAY[1200, 1000, 800])[band] END, arena_daily_on = cf_today() WHERE id = me.id;
  ELSE
    IF me.arena_weekly_on = cf_duel_week() THEN RAISE EXCEPTION 'Already claimed this week.'; END IF;
    IF t.wins + t.losses = 0 THEN RAISE EXCEPTION 'Fight in the arena first.'; END IF;
    PERFORM cf_give_gems(me.id, CASE tier WHEN 'BRONZE' THEN 50 WHEN 'SILVER' THEN 150 WHEN 'GOLD' THEN 350 WHEN 'DIAMOND' THEN 750 ELSE (ARRAY[3000, 2000, 1500])[band] END);
    IF tier = 'GOLD' THEN FOR i IN 1..2 LOOP PERFORM cf_give_hero_items(me.id, jsonb_build_object(cf_random_hero(2), 1), 0, 0); END LOOP;
    ELSIF tier = 'DIAMOND' THEN FOR i IN 1..3 LOOP PERFORM cf_give_hero_items(me.id, jsonb_build_object(cf_random_hero(3), 1), 0, 0); END LOOP;
    ELSIF tier = 'SOVEREIGN' THEN FOR i IN 1..(ARRAY[10, 7, 5])[band] LOOP PERFORM cf_give_hero_items(me.id, jsonb_build_object(cf_random_hero(4), 1), 0, 0); END LOOP;
    END IF;
    UPDATE players SET arena_weekly_on = cf_duel_week() WHERE id = me.id;
  END IF;
  RETURN my_arena();
END $$;

-- Arena Shop: 500 coins for a Legendary hero shard or an Epic forge material.
CREATE OR REPLACE FUNCTION arena_shop_buy(p_item text) RETURNS jsonb
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE me players := cf_me_for_update();
BEGIN
  IF me.arena_coins < 500 THEN RAISE EXCEPTION 'Needs 500 Arena Coins.'; END IF;
  IF upper(p_item) = 'LEG_SHARD' THEN PERFORM cf_give_hero_items(me.id, jsonb_build_object(cf_random_hero(3), 1), 0, 0);
  ELSIF upper(p_item) = 'EPIC_MAT' THEN PERFORM cf_give_materials(me.id, '{"3": 1}');
  ELSE RAISE EXCEPTION 'Pick LEG_SHARD or EPIC_MAT.'; END IF;
  UPDATE players SET arena_coins = arena_coins - 500 WHERE id = me.id;
  RETURN my_arena();
END $$;
REVOKE ALL ON FUNCTION set_arena_team(text[]), my_arena(), arena_buy_ticket(), arena_fight(text), claim_arena_reward(text), arena_shop_buy(text) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION set_arena_team(text[]), my_arena(), arena_buy_ticket(), arena_fight(text), claim_arena_reward(text), arena_shop_buy(text) TO authenticated;

-- ===== 71c: the Solo Expedition (stages 1-60) =====
ALTER TABLE players ADD COLUMN IF NOT EXISTS exp_stage int NOT NULL DEFAULT 0;              -- highest stage cleared
ALTER TABLE players ADD COLUMN IF NOT EXISTS exp_idle_at timestamptz NOT NULL DEFAULT now();  -- idle chest last emptied

-- Stage s: enemy power (bands 1-15 3K->25K, 16-30 35K->160K, 31-45 220K->1.1M, 46-60 1.5M->5.5M), tier = band,
-- and its two classes (60 / 40), rotating so every class gets countered.
CREATE OR REPLACE FUNCTION cf_exp_enemy(p_stage int) RETURNS jsonb
LANGUAGE plpgsql IMMUTABLE AS $$
DECLARE s int := LEAST(GREATEST(p_stage, 1), 60); b int := (s - 1) / 15; i int := (s - 1) % 15;
        lo numeric := (ARRAY[3000, 35000, 220000, 1500000])[b + 1]; hi numeric := (ARRAY[25000, 160000, 1100000, 5500000])[b + 1];
        pw numeric; c1 text; c2 text; ks text[] := ARRAY['infantry', 'cavalry', 'archers', 'mages', 'siege'];
BEGIN
  pw := lo * power(hi / lo, i / 14.0);
  c1 := ks[1 + (s - 1) % 5]; c2 := ks[1 + s % 5];
  RETURN jsonb_build_object('power', round(pw), 'tier', b + 1, 'boss', s % 5 = 0,
    'army', jsonb_build_object(c1, round(pw * 0.6 / cf_spec_troop_power(c1, b + 1)), c2, round(pw * 0.4 / cf_spec_troop_power(c2, b + 1))),
    'mults', cf_tier_mults(jsonb_build_object(c1, b + 1, c2, b + 1)));
END $$;

-- Idle chest per hour by the highest band cleared: hero XP (to leading heroes), skill medals, Gold. Holds 24 hours.
CREATE OR REPLACE FUNCTION cf_exp_idle_rate(p_stage int, OUT xp int, OUT medals int, OUT gold int)
LANGUAGE plpgsql IMMUTABLE AS $$
BEGIN
  IF p_stage < 1 THEN xp := 0; medals := 0; gold := 0; RETURN; END IF;
  CASE (LEAST(p_stage, 60) - 1) / 15
    WHEN 0 THEN xp := 500; medals := 2; gold := 1000;
    WHEN 1 THEN xp := 1500; medals := 5; gold := 3500;
    WHEN 2 THEN xp := 4000; medals := 12; gold := 9000;
    ELSE xp := 9000; medals := 25; gold := 22000;
  END CASE;
END $$;

CREATE OR REPLACE FUNCTION my_expedition() RETURNS jsonb
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT jsonb_build_object('stage', p.exp_stage, 'next', CASE WHEN p.exp_stage < 60 THEN cf_exp_enemy(p.exp_stage + 1) - 'mults' END,
    'idle_hours', round(LEAST(extract(epoch FROM now() - p.exp_idle_at) / 3600, 24)::numeric, 2),
    'rate', jsonb_build_object('xp', (cf_exp_idle_rate(p.exp_stage)).xp, 'medals', (cf_exp_idle_rate(p.exp_stage)).medals, 'gold', (cf_exp_idle_rate(p.exp_stage)).gold),
    'march_cap', cf_march_cap(p))
    FROM players p WHERE p.id = auth.uid()
$$;

-- Fight the next stage with troops you pick (nothing is lost). Boss stages (every 5th) pay a first-clear prize.
CREATE OR REPLACE FUNCTION expedition_fight(p_troops jsonb) RETURNS jsonb
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE me players := cf_me_for_update(); s int := me.exp_stage + 1; e jsonb; k text; sim jsonb; win boolean; prize text := NULL; b int; i int;
BEGIN
  IF s > 60 THEN RAISE EXCEPTION 'Every stage is cleared.'; END IF;
  FOREACH k IN ARRAY cf_troop_keys() LOOP
    IF cf_tq(p_troops, k) > cf_tq(cf_player_troops(me), k) THEN RAISE EXCEPTION 'You don''t have that many %.', k; END IF;
  END LOOP;
  IF cf_unit_count(p_troops) < 1 THEN RAISE EXCEPTION 'Send some troops.'; END IF;
  IF cf_unit_count(p_troops) > cf_march_cap(me) THEN RAISE EXCEPTION 'At most % troops (your march size).', cf_march_cap(me); END IF;
  e := cf_exp_enemy(s);
  sim := cf_battle_sim(p_troops, cf_tier_mults(me.troop_tiers), cf_sim_buffs(me, 'KINGDOM', false, false),
                       e->'army', e->'mults', '{}'::jsonb, 0, '{}'::jsonb, 0, s * 7919 + abs(hashtext(me.id::text)) % 1000);
  win := (sim->>'victory')::boolean;
  IF win THEN
    UPDATE players SET exp_stage = s, exp_idle_at = CASE WHEN me.exp_stage = 0 THEN now() ELSE exp_idle_at END WHERE id = me.id;
    IF s % 5 = 0 THEN
      b := (s - 1) / 15;
      CASE b
        WHEN 0 THEN PERFORM cf_give_gems(me.id, 200); FOR i IN 1..5 LOOP PERFORM cf_give_hero_items(me.id, jsonb_build_object(cf_random_hero(2), 1), 0, 0); END LOOP;
                    PERFORM cf_give_hero_items(me.id, '{}'::jsonb, 50, 0); prize := '200 Gems, 5 Epic shards, 50 medals';
        WHEN 1 THEN PERFORM cf_give_gems(me.id, 350); FOR i IN 1..5 LOOP PERFORM cf_give_hero_items(me.id, jsonb_build_object(cf_random_hero(3), 1), 0, 0); END LOOP;
                    PERFORM cf_give_hero_items(me.id, '{}'::jsonb, 120, 0); prize := '350 Gems, 5 Legendary shards, 120 medals';
        WHEN 2 THEN PERFORM cf_give_gems(me.id, 500); FOR i IN 1..8 LOOP PERFORM cf_give_hero_items(me.id, jsonb_build_object(cf_random_hero(3), 1), 0, 0); END LOOP;
                    PERFORM cf_give_materials(me.id, '{"3": 1}'); prize := '500 Gems, 8 Legendary shards, 1 Epic material';
        ELSE PERFORM cf_give_gems(me.id, 1000); FOR i IN 1..5 LOOP PERFORM cf_give_hero_items(me.id, jsonb_build_object(cf_random_hero(4), 1), 0, 0); END LOOP;
             PERFORM cf_give_materials(me.id, '{"4": 1}'); prize := '1,000 Gems, 5 Sovereign shards, 1 Legendary material';
      END CASE;
    END IF;
  END IF;
  RETURN jsonb_build_object('victory', win, 'stage', s, 'prize', prize, 'rounds', jsonb_array_length(coalesce(sim->'rounds', '[]')),
    'lost', cf_unit_count(p_troops) - cf_unit_count(cf_sim_back(p_troops, sim->'att_left', 0)), 'expedition', my_expedition());
END $$;

CREATE OR REPLACE FUNCTION claim_expedition_idle() RETURNS jsonb
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE me players := cf_me_for_update(); h numeric := LEAST(extract(epoch FROM now() - me.exp_idle_at) / 3600, 24); r record;
BEGIN
  IF me.exp_stage < 1 THEN RAISE EXCEPTION 'Clear stage 1 to start the idle chest.'; END IF;
  IF h < 1.0 / 6 THEN RAISE EXCEPTION 'The chest is nearly empty: come back in a few minutes.'; END IF;
  r := cf_exp_idle_rate(me.exp_stage);
  PERFORM cf_give_hero_xp(me.id, round(r.xp * h)::bigint);
  PERFORM cf_give_hero_items(me.id, '{}'::jsonb, round(r.medals * h)::int, 0);
  UPDATE players SET gold = LEAST(gold + round(r.gold * h)::bigint, 999999999), exp_idle_at = now() WHERE id = me.id;
  PERFORM cf_emit(me.id, 'EXPEDITION', 1);
  RETURN jsonb_build_object('hours', round(h, 2), 'xp', round(r.xp * h), 'medals', round(r.medals * h), 'gold', round(r.gold * h), 'expedition', my_expedition());
END $$;
REVOKE ALL ON FUNCTION my_expedition(), expedition_fight(jsonb), claim_expedition_idle() FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION my_expedition(), expedition_fight(jsonb), claim_expedition_idle() TO authenticated;
