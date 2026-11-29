\set ON_ERROR_STOP 1
-- Run after smoke.sql: Smoky raids Target, then the battle is settled straight away.
SET ROLE authenticated;
SELECT set_config('request.jwt.claim.sub', 'aaaaaaaa-1111-1111-1111-111111111111', false);
SELECT 'march', dispatch_march('ATTACK', 'KINGDOM', (SELECT id::text FROM players WHERE username='Target'), '{"infantry":200}'::jsonb) IS NOT NULL;
RESET ROLE;
SELECT 'resolved', cf_resolve_march(id) FROM marches WHERE status = 'MARCHING';
SELECT battle_type, victory, attacker_power, defender_power, defender_wounded, attacker_wounded, trap_power
  FROM battle_logs WHERE battle_type <> 'CAMPAIGN';
