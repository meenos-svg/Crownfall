-- Part 109 check on a TEST database (never the live one): run after SQL 107-109 are applied, e.g.
--   psql -d test -f tier_armies.sql
-- Everything runs in one transaction and is rolled back. Uses two existing players by name; change them to suit.
\set ON_ERROR_STOP 1
BEGIN;
\pset format unaligned
UPDATE players SET troop_stacks = '{"infantry":{"1":2000,"3":1000},"cavalry":{"3":500}}', food=1e9, timber=1e9, stone=1e9, gold=1e9 WHERE username='Warden Caelum';
UPDATE players SET alliance_id = NULL, alliance_role = 'NONE', home_realm_id = (SELECT home_realm_id FROM players WHERE username='Warden Caelum'), troop_stacks = '{"infantry":{"1":300,"2":800},"archers":{"2":200}}', shield_until = NULL WHERE username='Baron Aldric Crowe';
SELECT 'A', infantry, cavalry, troop_stacks FROM players WHERE username='Warden Caelum';
SELECT 'D', infantry, archers, troop_stacks FROM players WHERE username='Baron Aldric Crowe';
DELETE FROM marches WHERE player_id=(SELECT id FROM players WHERE username='Warden Caelum');
-- promotion is an unlock now
UPDATE players SET troop_tiers = troop_tiers || '{"infantry":4}' WHERE username='Warden Caelum';
SELECT 'after promote', troop_stacks FROM players WHERE username='Warden Caelum';
UPDATE players SET troop_tiers = troop_tiers || '{"infantry":3}' WHERE username='Warden Caelum';
SET ROLE authenticated;
SELECT set_config('request.jwt.claim.sub', (SELECT id::text FROM players WHERE username='Warden Caelum'), false);
SELECT 'march', dispatch_march('ATTACK', 'KINGDOM', (SELECT id::text FROM players WHERE username='Baron Aldric Crowe'),
   '{"infantry":2500,"cavalry":500,"_t":{"infantry":{"1":2000,"3":500}}}'::jsonb) IS NOT NULL;
RESET ROLE;
SELECT 'A home', infantry, cavalry, troop_stacks FROM players WHERE username='Warden Caelum';
SELECT 'march json', troops_json FROM marches WHERE status='MARCHING' AND player_id=(SELECT id FROM players WHERE username='Warden Caelum');
SELECT 'resolved', cf_resolve_march(id) FROM marches WHERE status = 'MARCHING' AND player_id=(SELECT id FROM players WHERE username='Warden Caelum');
SELECT 'march after', status, troops_json FROM marches WHERE player_id=(SELECT id FROM players WHERE username='Warden Caelum') LIMIT 1;
SELECT 'D after', infantry, archers, troop_stacks, wounded, wounded_stacks FROM players WHERE username='Baron Aldric Crowe';
SELECT 'A wounded', wounded, wounded_stacks FROM players WHERE username='Warden Caelum';
SELECT 'A after', infantry, cavalry, troop_stacks FROM players WHERE username='Warden Caelum';
SELECT 'marches', status, troops_json FROM marches WHERE player_id=(SELECT id FROM players WHERE username='Warden Caelum');
UPDATE players SET train_key = NULL, heal_ends_at = NULL, heal_troops = '{}' WHERE username='Warden Caelum';
SET ROLE authenticated;
SELECT 'train', train_key, train_qty, train_tier FROM start_troop_training('infantry', 50, 1);
RESET ROLE; UPDATE players SET train_ends_at = now() - interval '1 minute' WHERE username='Warden Caelum'; SET ROLE authenticated;
SELECT 'trained', infantry, troop_stacks FROM complete_troop_training(false);
SELECT 'train T4?' ; 
DO $$ BEGIN PERFORM start_troop_training('infantry', 5, 4); RAISE NOTICE 'NOT BLOCKED'; EXCEPTION WHEN others THEN RAISE NOTICE 'blocked: %', SQLERRM; END $$;
SELECT 'upgrade', infantry, food, troop_stacks FROM upgrade_troops('infantry', 1, 3, 100);
SELECT 'heal', heal_troops, heal_stacks, wounded_stacks FROM start_heal('{"infantry": 100}');
RESET ROLE; UPDATE players SET heal_ends_at = now() - interval '1 minute' WHERE username='Warden Caelum';
SELECT 'released', infantry, troop_stacks, heal_stacks FROM cf_heal_release((SELECT p FROM players p WHERE username='Warden Caelum')); SET ROLE authenticated;
SELECT 'heal all', infantry, troop_stacks, wounded, wounded_stacks FROM heal_wounded();
RESET ROLE;
SELECT 'share', cf_share_left('{"infantry":100,"_t":{"infantry":{"1":60,"4":40}}}', '{"infantry":1000,"_t":{"infantry":{"1":600,"4":400}}}', '{"infantry":500,"_t":{"infantry":{"1":100,"4":400}}}');
SELECT 'share legacy', cf_share_left('{"infantry":100}', '{"infantry":1000}', '{"infantry":500}');
SELECT 'add', cf_add_troops('{"infantry":10,"_t":{"infantry":{"2":10}}}', '{"cavalry":5}');
SELECT 'scale', cf_scale_troops('{"infantry":10,"_t":{"infantry":{"2":7,"4":3}}}', 0.5);
SELECT 'simback', cf_sim_back('{"infantry":10,"_t":{"infantry":{"2":7,"4":3}}}', '{"infantry":4,"_t":{"infantry":{"4":3,"2":1}}}', 0.5);
SELECT 'pick', cf_stack_pick('{"infantry":{"1":50,"3":20}}', '{"infantry":40}', '{"infantry":{"1":30}}');
SELECT 'sim legacy', (cf_battle_sim('{"infantry":100}', '{}', '{}', '{"infantry":100}', '{}', '{}', 0, '{}', 0, 1))->'att_left';
SELECT 'sim _t', (cf_battle_sim('{"infantry":100,"_t":{"infantry":{"1":50,"4":50}}}', '{}', '{}', '{"infantry":100}', '{}', '{}', 0, '{}', 0, 1))->'att_left';
ROLLBACK;
