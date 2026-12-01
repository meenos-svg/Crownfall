\set ON_ERROR_STOP 1
-- Smoke test for a LOCAL test database after running parts 01 to latest (see README.md here).
INSERT INTO auth.users (id) VALUES ('aaaaaaaa-1111-1111-1111-111111111111'), ('bbbbbbbb-2222-2222-2222-222222222222') ON CONFLICT DO NOTHING;
SET ROLE authenticated;
SELECT set_config('request.jwt.claim.sub', 'aaaaaaaa-1111-1111-1111-111111111111', false);
SELECT (create_player('Smoky')).username;
SELECT set_config('request.jwt.claim.sub', 'bbbbbbbb-2222-2222-2222-222222222222', false);
SELECT (create_player('Target')).username;
RESET ROLE;
UPDATE players SET food=900000, timber=900000, stone=900000, gold=900000, infantry=500, honor=2000, shield_until=NULL, tutorial_done=false;
UPDATE players SET home_realm_id = (SELECT home_realm_id FROM players WHERE username='Smoky') WHERE username='Target';
SET ROLE authenticated;
SELECT set_config('request.jwt.claim.sub', 'aaaaaaaa-1111-1111-1111-111111111111', false);
SELECT 'collect', (collect_resources()).food > 0;
SELECT 'build', (start_building_upgrade('FARM')).build_key;
SELECT 'train', (start_troop_training('INFANTRY', 50)).train_key;
SELECT 'research', (start_research('CROP_ROTATION_I')).research_key;
SELECT 'scout', scout_castle((SELECT id FROM players WHERE username='Target')) IS NOT NULL;
SELECT 'campaign', (campaign_attack()).campaign_stage;
SELECT 'traps', (build_traps('SPIKE_STAKES', 10)).trap_qty;
SELECT 'forge', (forge_gear('WEAPON')).gear;
SELECT 'talent', (learn_talent('WARLORD')).talents;
SELECT 'quest', (claim_daily_quest('SCOUT')).daily_claimed;
SELECT 'login', (claim_login_reward()).login_streak;
SELECT 'event', event_status()->>'kind';
SELECT 'court', royal_court()->>'realm_id' IS NOT NULL;
SELECT 'tutorial', (complete_tutorial()).tutorial_done;
SELECT 'me', (my_player()).power > 0;
SELECT 'public', count(*) FROM players;
