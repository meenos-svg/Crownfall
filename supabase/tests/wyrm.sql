-- Part 114 check on a TEST database (never the live one), after SQL 107-114. Rolled back at the end.
\set ON_ERROR_STOP 1
BEGIN;
\pset format unaligned
\pset tuples_only on
SELECT 'window', w.starts, w.ends FROM cf_wyrm_window('2026-12-02 12:00+00') w;
SELECT 'window fri night', w.starts FROM cf_wyrm_window('2026-12-05 03:00+00') w;
SELECT 'hp L1', cf_wyrm_max_hp(1);
-- a 200k mixed march, buffs 30/30/30, against a full L1 wyrm
WITH a AS (SELECT '{"infantry":50000,"cavalry":40000,"mages":40000,"archers":40000,"siege":30000,"pikemen":0,"_t":{"infantry":{"3":20000,"4":30000},"cavalry":{"4":40000},"mages":{"4":40000},"archers":{"4":40000},"siege":{"4":30000}}}'::jsonb j)
SELECT 'fight200k', f->>'damage', f->>'rounds_fought', f->>'phase_end', cf_unit_count(f->'att_left'), (SELECT string_agg((r->>'dmg') || '/' || (r->>'aa'), ' ') FROM jsonb_array_elements(f->'rounds') r)
  FROM a, LATERAL (SELECT cf_wyrm_fight(a.j, '{"atk":30,"def":30,"hp":30}', 300000000, 300000000, 1) f) x;
WITH a AS (SELECT '{"infantry":5000,"cavalry":5000,"mages":5000,"archers":5000,"siege":0,"pikemen":0,"_t":{"infantry":{"3":5000},"cavalry":{"3":5000},"mages":{"3":5000},"archers":{"3":5000}}}'::jsonb j)
SELECT 'fight20k', f->>'damage', f->>'rounds_fought', cf_unit_count(f->'att_left')
  FROM a, LATERAL (SELECT cf_wyrm_fight(a.j, '{"atk":10,"def":10,"hp":10}', 300000000, 300000000, 1) f) x;
-- phase 3 vs phase 1 for a mage march
WITH a AS (SELECT '{"infantry":20000,"mages":80000,"pikemen":0,"_t":{"infantry":{"4":20000},"mages":{"4":80000}}}'::jsonb j)
SELECT 'mages P1 vs P3', (cf_wyrm_fight(a.j, '{}', 300000000, 300000000, 1))->>'damage', (cf_wyrm_fight(a.j, '{}', 90000000, 300000000, 1))->>'damage' FROM a;
-- spawn + march as a user
SELECT 'spawn', cf_spawn_wyrm('realm-1', 1, now(), now() + interval '24 hours') IS NOT NULL;
UPDATE players SET troop_stacks = '{"infantry":{"1":3000,"4":9000},"mages":{"4":8000}}', home_realm_id = 'realm-1', wounded = '{}', heal_troops = '{}' WHERE username = 'Warden Caelum';
DELETE FROM marches WHERE player_id = (SELECT id FROM players WHERE username = 'Warden Caelum');
SET ROLE authenticated;
SELECT set_config('request.jwt.claim.sub', (SELECT id::text FROM players WHERE username='Warden Caelum'), false);
SELECT 'march', dispatch_march('RAID', 'WYRM', (SELECT id::text FROM wyrms WHERE realm_id = 'realm-1' AND status = 'ALIVE'),
   '{"infantry":12000,"mages":8000,"_t":{"infantry":{"1":3000,"4":9000},"mages":{"4":8000}}}'::jsonb) IS NOT NULL;
RESET ROLE;
SELECT 'resolve', cf_resolve_wyrm_march(id) FROM marches WHERE target_type = 'WYRM';
SELECT 'after', infantry, mages, troop_stacks, wounded, wounded_stacks, wyrm_scales, sanctuary FROM players WHERE username = 'Warden Caelum';
SELECT 'wyrm', hp, max_hp, phase, status FROM wyrms WHERE realm_id = 'realm-1';
SELECT 'log', defender_kind, details->'sim'->'wyrm', details->'sim'->>'rounds_fought', details->'att_left' FROM battle_logs WHERE defender_kind = 'WYRM';
SET ROLE authenticated;
SELECT 'my_wyrm', my_wyrm();
RESET ROLE;
-- tick: escape
UPDATE wyrms SET leaves_at = now() - interval '1 minute' WHERE realm_id = 'realm-1';
SELECT 'tick', cf_wyrm_tick();
SELECT 'after tick', status, rewarded FROM wyrms WHERE realm_id = 'realm-1';
ROLLBACK;
