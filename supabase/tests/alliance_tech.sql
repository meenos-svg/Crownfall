-- Part 117 check on a TEST database (never the live one), after SQL 107-117. Rolled back at the end.
\set ON_ERROR_STOP 1
BEGIN;
\pset format unaligned
\pset tuples_only on
SELECT 'nodes', count(*), count(*) FILTER (WHERE tab = 1), count(*) FILTER (WHERE tab = 2), count(*) FILTER (WHERE tab = 3), count(*) FILTER (WHERE tab = 4) FROM alliance_tech_nodes;
SELECT 'need L1/L2/L10', cf_atech_need('all_great_alliance', 1), cf_atech_need('all_great_alliance', 2), cf_atech_need('all_great_alliance', 10);
SELECT 'secs L1/L10', cf_atech_secs('all_great_alliance', 1), cf_atech_secs('all_great_alliance', 10);
-- every prereq names a real node
SELECT 'bad prereqs', count(*) FROM alliance_tech_nodes n, jsonb_array_elements(n.prereqs) q WHERE NOT EXISTS (SELECT 1 FROM alliance_tech_nodes m WHERE m.node = q->>0);

-- a member (Baron Tamsin Vale) of Mistborn Pact, whose leader is Warden Caelum
UPDATE players SET keep_level = 10, food = 1000000, timber = 1000000, stone = 1000000, gold = 1000000, gems = 5000, honor_coins = 0,
                   donate_cd_until = NULL, donate_locked = false, donate_res1 = 'FOOD', donate_res2 = 'STONE', donate_free_day = NULL
 WHERE username IN ('Baron Tamsin Vale', 'Warden Caelum');
SET ROLE authenticated;
SELECT set_config('request.jwt.claim.sub', (SELECT id::text FROM players WHERE username = 'Baron Tamsin Vale'), false);
SELECT 'cards', my_alliance_tech()->'cards';
DO $$ BEGIN PERFORM donate_alliance_tech_card('all_helping_hands', 1); RAISE EXCEPTION 'should be locked'; EXCEPTION WHEN raise_exception THEN
  IF SQLERRM NOT LIKE '%locked%' THEN RAISE; END IF; RAISE NOTICE 'locked ok: %', SQLERRM; END $$;
-- free tap, then paid taps with a forced x1 roll
SELECT set_config('cf.atech_roll', '1', false);
SELECT 'free tap', donate_alliance_tech_card('all_great_alliance', 1);
SELECT 'paid tap', donate_alliance_tech_card('all_great_alliance', 1);
SELECT 'card 2', donate_alliance_tech_card('all_great_alliance', 2);
-- x10 crit on the gem card: points cap at the bar, honor and funds don't
SELECT set_config('cf.atech_roll', '10', false);
SELECT 'gem crit', donate_alliance_tech_card('all_great_alliance', 3);
SELECT 'gem cost now', my_alliance_tech()->'cards'->2->>'gems';
DO $$ BEGIN PERFORM donate_alliance_tech_card('all_great_alliance', 1); RAISE EXCEPTION 'should be full'; EXCEPTION WHEN raise_exception THEN
  IF SQLERRM NOT LIKE '%full%' THEN RAISE; END IF; RAISE NOTICE 'full ok: %', SQLERRM; END $$;
-- a member can't research
DO $$ BEGIN PERFORM start_alliance_tech_research('all_great_alliance'); RAISE EXCEPTION 'member researched'; EXCEPTION WHEN raise_exception THEN
  IF SQLERRM NOT LIKE '%R4 and R5%' THEN RAISE; END IF; RAISE NOTICE 'member ok'; END $$;
RESET ROLE;
SELECT 'player after', food, timber, stone, gems, honor_coins, cf_donate_left(p), donate_locked FROM players p WHERE username = 'Baron Tamsin Vale';
SELECT 'funds', funds FROM alliances WHERE name = 'Mistborn Pact';

-- overheat: 3 more resource taps (3 + 9 = 12 x 20 min = 4 h)
UPDATE players SET donate_cd_until = now() + interval '3 hours 20 minutes', donate_locked = false WHERE username = 'Baron Tamsin Vale';
SET ROLE authenticated;
SELECT set_config('cf.atech_roll', '1', false);
SELECT 'tap 11', (donate_alliance_tech_card('all_bountiful_harvest', 1))->>'locked';
SELECT 'tap 12', (donate_alliance_tech_card('all_bountiful_harvest', 1))->>'locked';
DO $$ BEGIN PERFORM donate_alliance_tech_card('all_bountiful_harvest', 2); RAISE EXCEPTION 'not overheated'; EXCEPTION WHEN raise_exception THEN
  IF SQLERRM NOT LIKE 'Overheated%' THEN RAISE; END IF; RAISE NOTICE 'overheat ok: %', SQLERRM; END $$;
SELECT 'gems still work', (donate_alliance_tech_card('all_bountiful_harvest', 3))->>'mult';
SELECT 'clear', clear_donation_cooldown();
SELECT 'after clear', (donate_alliance_tech_card('all_bountiful_harvest', 1))->>'locked';

-- the leader recommends and researches
SELECT set_config('request.jwt.claim.sub', (SELECT id::text FROM players WHERE username = 'Warden Caelum'), false);
SELECT 'recommend', set_alliance_tech_recommended('all_great_alliance');
SELECT 'research', (start_alliance_tech_research('all_great_alliance'))->'nodes'->0;
RESET ROLE;
SELECT 'cap before timer', cf_member_cap(alliance_id) FROM players WHERE username = 'Warden Caelum';
UPDATE alliance_tech_research SET ends_at = now() - interval '1 second';
SELECT 'cap after timer', cf_member_cap(alliance_id) FROM players WHERE username = 'Warden Caelum';
SELECT cf_atech_settle(alliance_id) FROM players WHERE username = 'Warden Caelum';
SELECT 'settled', node, level, xp FROM alliance_tech WHERE node = 'all_great_alliance' AND alliance_id = (SELECT alliance_id FROM players WHERE username = 'Warden Caelum');

-- buffs: give Mistborn Pact some levels and read the snapshot
SELECT 'snap before', s->>'atk_cavalry', s->>'hp_infantry', s->>'march_cap', s->>'gather_food', s->>'research_speed', s->'battle'->>'atk_cavalry'
  FROM players p, LATERAL (SELECT cf_stat_snapshot(p) s) x WHERE username = 'Warden Caelum';
INSERT INTO alliance_tech (alliance_id, node, level)
SELECT alliance_id, n, l FROM players, (VALUES ('all_cavalry_lances', 10), ('all_vanguard_vitality', 5), ('all_war_drums', 3), ('all_bountiful_harvest', 4),
                                               ('all_shared_archives', 2), ('all_total_war', 2), ('all_deadly_ramparts', 4), ('all_sanctuary_tents', 5),
                                               ('all_helping_hands', 3), ('all_treasury_vault', 5)) v(n, l)
 WHERE username = 'Warden Caelum'
ON CONFLICT (alliance_id, node) DO UPDATE SET level = EXCLUDED.level;
SELECT 'snap after', s->>'atk_cavalry', s->>'hp_infantry', s->>'march_cap', s->>'gather_food', s->>'research_speed', s->'battle'->>'atk_cavalry', s->>'helps'
  FROM players p, LATERAL (SELECT cf_stat_snapshot(p) s) x WHERE username = 'Warden Caelum';
SELECT 'sheet', cf_atech_sheet(id) FROM players WHERE username = 'Warden Caelum';
SELECT 'parts', cf_atk_parts(p, 'KINGDOM')->>'alliance', cf_def_parts(p)->>'alliance' FROM players p WHERE username = 'Warden Caelum';
SELECT 'wall/trap/beds/trade', round(cf_wall_hp(p)), cf_trap_buff(p), cf_player_beds(p), cf_trade_daily_cap(p) FROM players p WHERE username = 'Warden Caelum';
SELECT 'no alliance', cf_atech(id, 'cavalry_atk_pct'), cf_atech_sheet(id) FROM players WHERE username = 'Duke Ravok Slag';

-- rankings and store
SET ROLE authenticated;
SELECT set_config('request.jwt.claim.sub', (SELECT id::text FROM players WHERE username = 'Baron Tamsin Vale'), false);
SELECT 'rank daily', alliance_tech_rankings('DAILY');
SELECT 'rank all', alliance_tech_rankings('ALL');
SELECT 'store item', (SELECT i FROM jsonb_array_elements(my_alliance_store()->'items') i WHERE i->>'item' = 'SPEEDUP_5');
SELECT 'buy', (gem_shop_buy('SPEEDUP_5', '{}', 'HONOR')).honor_coins;
DO $$ BEGIN PERFORM stock_alliance_store('SPEEDUP_5', 1); RAISE EXCEPTION 'member stocked'; EXCEPTION WHEN raise_exception THEN
  IF SQLERRM NOT LIKE '%R4 and R5%' THEN RAISE; END IF; RAISE NOTICE 'stock guard ok'; END $$;
SELECT set_config('request.jwt.claim.sub', (SELECT id::text FROM players WHERE username = 'Warden Caelum'), false);
SELECT 'stock', (SELECT i->>'stock' FROM jsonb_array_elements((stock_alliance_store('SPEEDUP_5', 2))->'items') i WHERE i->>'item' = 'SPEEDUP_5'),
       (my_alliance_store())->>'funds';
RESET ROLE;
ROLLBACK;
