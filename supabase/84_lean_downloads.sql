-- Part 84: lean downloads. The app re-downloaded whole lists every few seconds (the latest 50 battle reports every
-- 10 s, the whole realm's map every 20 s, every march in the game every 5 s, the last 80 chat lines every 5 s),
-- which is what fills the hosting plan's download allowance. Now the app asks only for what changed:
--   * map_spawns_since(realm, since): monsters / bosses / tiles changed since the last check, plus the ones gone
--   * marches_since(since): marches that started or changed, plus the ones that ended
--   * battle reports and chat: only rows newer than the newest one the app already has (plain table filters)
-- A full list is sent the first time, and again if the app's last check is over an hour old.
-- Old data is cleared daily: battle reports and chat over 30 days, finished marches over 7 days.
-- Run after part 83.

-- ===== 84a: change stamps and "gone" records =====
ALTER TABLE world_spawns ADD COLUMN IF NOT EXISTS changed_at timestamptz NOT NULL DEFAULT now();
ALTER TABLE marches ADD COLUMN IF NOT EXISTS changed_at timestamptz NOT NULL DEFAULT now();
CREATE INDEX IF NOT EXISTS world_spawns_changed_idx ON world_spawns (realm_id, changed_at);
CREATE INDEX IF NOT EXISTS marches_changed_idx ON marches (changed_at);
CREATE INDEX IF NOT EXISTS battle_logs_created_idx ON battle_logs (created_at);

CREATE TABLE IF NOT EXISTS map_gone (
  kind text NOT NULL,              -- SPAWN or MARCH
  id text NOT NULL,
  realm_id text,
  gone_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS map_gone_idx ON map_gone (kind, gone_at);
ALTER TABLE map_gone ENABLE ROW LEVEL SECURITY;

CREATE OR REPLACE FUNCTION cf_stamp_changed() RETURNS trigger
LANGUAGE plpgsql AS $$ BEGIN NEW.changed_at := now(); RETURN NEW; END $$;

CREATE OR REPLACE FUNCTION cf_note_gone() RETURNS trigger
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
BEGIN
  INSERT INTO map_gone (kind, id, realm_id) VALUES (TG_ARGV[0], OLD.id::text, OLD.realm_id);
  RETURN OLD;
END $$;

DROP TRIGGER IF EXISTS trg_spawn_changed ON world_spawns;
CREATE TRIGGER trg_spawn_changed BEFORE UPDATE ON world_spawns FOR EACH ROW EXECUTE FUNCTION cf_stamp_changed();
DROP TRIGGER IF EXISTS trg_spawn_gone ON world_spawns;
CREATE TRIGGER trg_spawn_gone AFTER DELETE ON world_spawns FOR EACH ROW EXECUTE FUNCTION cf_note_gone('SPAWN');
DROP TRIGGER IF EXISTS trg_march_changed ON marches;
CREATE TRIGGER trg_march_changed BEFORE UPDATE ON marches FOR EACH ROW EXECUTE FUNCTION cf_stamp_changed();
DROP TRIGGER IF EXISTS trg_march_gone ON marches;
CREATE TRIGGER trg_march_gone AFTER DELETE ON marches FOR EACH ROW EXECUTE FUNCTION cf_note_gone('MARCH');

-- ===== 84b: what changed =====
-- A slightly early "now" so a change committed during this call is caught next time (duplicates are harmless).
CREATE OR REPLACE FUNCTION map_spawns_since(p_realm text, p_since timestamptz DEFAULT NULL) RETURNS jsonb
LANGUAGE plpgsql STABLE SECURITY DEFINER SET search_path = public AS $$
DECLARE t timestamptz := clock_timestamp() - interval '2 seconds'; full_ boolean := p_since IS NULL OR p_since < now() - interval '1 hour';
BEGIN
  RETURN jsonb_build_object('now', t, 'full', full_,
    'rows', coalesce((SELECT jsonb_agg(to_jsonb(w) - 'changed_at') FROM world_spawns w
                       WHERE w.realm_id = p_realm AND (full_ OR w.changed_at > p_since)), '[]'::jsonb),
    'gone', CASE WHEN full_ THEN '[]'::jsonb ELSE coalesce((SELECT jsonb_agg(g.id) FROM map_gone g
                       WHERE g.kind = 'SPAWN' AND g.realm_id = p_realm AND g.gone_at > p_since), '[]'::jsonb) END);
END $$;

CREATE OR REPLACE FUNCTION marches_since(p_since timestamptz DEFAULT NULL) RETURNS jsonb
LANGUAGE plpgsql STABLE SECURITY DEFINER SET search_path = public AS $$
DECLARE t timestamptz := clock_timestamp() - interval '2 seconds'; full_ boolean := p_since IS NULL OR p_since < now() - interval '1 hour';
BEGIN
  RETURN jsonb_build_object('now', t, 'full', full_,
    'rows', coalesce((SELECT jsonb_agg((to_jsonb(m) - 'changed_at') || jsonb_build_object('players',
                        jsonb_build_object('username', p.username, 'alliance_id', p.alliance_id)) ORDER BY m.arrives_at)
                       FROM marches m LEFT JOIN players p ON p.id = m.player_id
                       WHERE m.status = 'MARCHING' AND (full_ OR m.changed_at > p_since)), '[]'::jsonb),
    'ended', CASE WHEN full_ THEN '[]'::jsonb ELSE coalesce((
                       SELECT jsonb_agg(x) FROM (
                         SELECT m.id::text x FROM marches m WHERE m.status <> 'MARCHING' AND m.changed_at > p_since
                         UNION SELECT g.id FROM map_gone g WHERE g.kind = 'MARCH' AND g.gone_at > p_since) e), '[]'::jsonb) END);
END $$;
REVOKE ALL ON FUNCTION map_spawns_since(text, timestamptz), marches_since(timestamptz) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION map_spawns_since(text, timestamptz), marches_since(timestamptz) TO authenticated;

-- ===== 84c: daily clean-up =====
CREATE OR REPLACE FUNCTION cf_prune_old() RETURNS jsonb
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE a int; b int; c int; d int;
BEGIN
  DELETE FROM battle_logs WHERE created_at < now() - interval '30 days'; GET DIAGNOSTICS a = ROW_COUNT;
  DELETE FROM alliance_messages WHERE created_at < now() - interval '30 days'; GET DIAGNOSTICS b = ROW_COUNT;
  DELETE FROM marches m WHERE m.status <> 'MARCHING' AND m.changed_at < now() - interval '7 days'
     AND NOT EXISTS (SELECT 1 FROM stronghold_garrisons g WHERE g.march_id = m.id); GET DIAGNOSTICS c = ROW_COUNT;
  DELETE FROM map_gone WHERE gone_at < now() - interval '2 hours'; GET DIAGNOSTICS d = ROW_COUNT;
  RETURN jsonb_build_object('battle_logs', a, 'messages', b, 'marches', c, 'gone', d);
END $$;
REVOKE ALL ON FUNCTION cf_prune_old() FROM PUBLIC, anon, authenticated;

DO $$
BEGIN
  BEGIN PERFORM cron.unschedule('crownfall-prune'); EXCEPTION WHEN OTHERS THEN NULL; END;
  PERFORM cron.schedule('crownfall-prune', '17 4 * * *', 'SELECT cf_prune_old()');
EXCEPTION WHEN OTHERS THEN RAISE NOTICE 'pg_cron not available: run SELECT cf_prune_old() now and then';
END $$;
