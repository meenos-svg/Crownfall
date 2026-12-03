-- Part 129: lock internal helpers so they can't be called straight from the API.
-- Supabase lets anon (anyone with the app's public key) and signed-in players run every
-- function in public by default. These cf_ helpers are only meant to be called by other
-- server functions, triggers and the scheduler (which run as the owner, so they keep working).
-- Without this, someone could call e.g. /rest/v1/rpc/cf_spawn_wyrm or cf_strike_wyrm directly.
-- cf_in_room and cf_title_pct stay open to signed-in players (chat policies / rally caps use them).

DO $$
DECLARE f regprocedure; keep text[] := ARRAY['cf_in_room', 'cf_title_pct']; n int := 0;
BEGIN
  FOR f IN
    SELECT p.oid::regprocedure FROM pg_proc p
     WHERE p.pronamespace = 'public'::regnamespace AND p.prosecdef AND p.proname LIKE 'cf\_%'
       AND has_function_privilege('anon', p.oid, 'EXECUTE')
  LOOP
    EXECUTE format('REVOKE EXECUTE ON FUNCTION %s FROM PUBLIC, anon', f);
    IF NOT (split_part(f::text, '(', 1) = ANY (keep)) THEN
      EXECUTE format('REVOKE EXECUTE ON FUNCTION %s FROM authenticated', f);
    END IF;
    n := n + 1;
  END LOOP;
  RAISE NOTICE 'locked % functions', n;
END $$;

SELECT count(*) FILTER (WHERE has_function_privilege('anon', p.oid, 'EXECUTE')) AS anon_still_open
  FROM pg_proc p
 WHERE p.pronamespace = 'public'::regnamespace AND p.prosecdef AND p.proname LIKE 'cf\_%';
