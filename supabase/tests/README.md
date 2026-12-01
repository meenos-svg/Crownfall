# Local checks for the SQL parts

These are for a local Postgres test database, **not** for Supabase. They check that parts `01` → latest
apply cleanly in order on an empty database and that the main game actions work for a signed-in player.

1. Create an empty database with Supabase stand-ins: `auth.users`, `auth.uid()`, the `authenticated`/`anon`
   roles, a `storage` schema (`objects`, `buckets`, `foldername()`), and `cron.schedule/unschedule` stubs.
   Remove the `CREATE EXTENSION pg_cron` line from part 13 for the local copy.
2. Run every `../NN_*.sql` file in order with `psql -v ON_ERROR_STOP=1`.
3. Run `smoke.sql`: it creates two lords and, as the `authenticated` role, collects, builds, trains,
   researches, scouts, fights a Campaign stage, builds traps, forges gear, learns a talent, claims a quest and
   the login reward, reads the event and royal court, finishes the tutorial and checks the player-data lockdown.
4. Run `smoke_battle.sql` to send a raid between them and settle it.

Last full run: parts 01 → 50 applied cleanly and the battle smoke check passed (1 Dec 2026).
