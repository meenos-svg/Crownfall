-- ===== 52: the troop and trap rosters =====
-- Five troop classes (Infantry, Cavalry, Ranged, Mage, Siege), each with its own stats at T1-T4:
-- attack, defence, health, march speed, load, train time and cost. Promoting a class still raises
-- every unit you own to the new tier. Tiers stop at IV. Pikemen have joined the Infantry; mages
-- train from the Academy (the Mage Spire for now); the Siege Workshop is the Workshop.
--   Troop power = round(ATK x 0.35 + DEF x 0.35 + HP x 0.30 + Load x 0.15)
--   An army marches at its slowest unit: speed 120 (T1 Militia) is the old pace.
--   What an army carries home is the sum of its units' load.
-- Eight traps (T1-T4) replace Spikes, Oil and Crossbows (which become Spike Stakes, Pitch Pots and
-- Caltrop Fields). Traps now take time to build in the Wall/Workshop queue; capacity is 150 per Wall
-- level + 100 per Workshop level (+ trap research).
--   Trap power = round(ATK x 0.45 + HP x 0.55). In battle traps hit at x4 their listed numbers (the
--   strength set in part 46), defence = 60% of attack.

CREATE OR REPLACE FUNCTION cf_troop_stats(p_key text, p_tier int,
  OUT name text, OUT atk int, OUT def int, OUT hp int, OUT speed int, OUT load int, OUT secs int,
  OUT food int, OUT timber int, OUT stone int, OUT gold int, OUT power int)
LANGUAGE sql IMMUTABLE AS $$
  SELECT v.n, v.a, v.d, v.h, v.sp, v.l, v.s, v.f, v.t, v.st, v.g, round(v.a * 0.35 + v.d * 0.35 + v.h * 0.30 + v.l * 0.15)::int
    FROM (VALUES
    ('infantry', 1, 'Militia', 12, 16, 18, 120, 14, 4, 45, 35, 0, 0),
    ('cavalry', 1, 'Outrider', 16, 10, 15, 220, 12, 5, 55, 40, 0, 0),
    ('archers', 1, 'Archer', 15, 8, 12, 130, 10, 5, 40, 50, 0, 0),
    ('mages', 1, 'Apprentice', 18, 6, 11, 125, 9, 6, 45, 45, 10, 0),
    ('siege', 1, 'Catapult', 11, 12, 20, 80, 28, 7, 50, 60, 20, 0),
    ('infantry', 2, 'Heavy Infantry', 24, 34, 38, 125, 18, 8, 110, 90, 25, 0),
    ('cavalry', 2, 'Hussar', 33, 20, 31, 235, 16, 9, 130, 100, 25, 0),
    ('archers', 2, 'Longbowman', 31, 16, 25, 135, 13, 9, 100, 125, 25, 0),
    ('mages', 2, 'Hexweaver', 38, 12, 23, 130, 12, 10, 110, 115, 25, 0),
    ('siege', 2, 'Trebuchet', 22, 25, 42, 85, 38, 12, 120, 145, 55, 0),
    ('infantry', 3, 'Heavy Infantry', 52, 76, 85, 130, 24, 15, 280, 230, 85, 25),
    ('cavalry', 3, 'Lancers', 74, 44, 68, 250, 22, 17, 330, 260, 90, 30),
    ('archers', 3, 'Crossbowmen', 69, 35, 55, 140, 17, 17, 250, 320, 90, 28),
    ('mages', 3, 'Arcanist', 84, 26, 50, 135, 15, 18, 275, 290, 95, 32),
    ('siege', 3, 'Bombardiers', 48, 55, 94, 90, 52, 22, 300, 360, 160, 35),
    ('infantry', 4, 'Royal Guard', 115, 172, 192, 135, 32, 28, 720, 600, 240, 85),
    ('cavalry', 4, 'Dread Lancers', 168, 98, 152, 265, 30, 32, 850, 680, 250, 100),
    ('archers', 4, 'Marksmen', 156, 78, 122, 145, 23, 32, 650, 820, 250, 95),
    ('mages', 4, 'Archmage', 190, 58, 110, 140, 20, 34, 700, 740, 260, 110),
    ('siege', 4, 'Leviathan Siege', 108, 124, 215, 95, 72, 40, 780, 940, 440, 115)) v(k, tier, n, a, d, h, sp, l, s, f, t, st, g)
   WHERE v.k = CASE WHEN lower(p_key) = 'pikemen' THEN 'infantry' ELSE lower(p_key) END
     AND v.tier = LEAST(GREATEST(coalesce(p_tier, 1), 1), 4)
$$;

-- Battle stats at a (possibly mixed, e.g. 2.4 in a rally) tier: in between the two tiers.
CREATE OR REPLACE FUNCTION cf_troop_stat_at(p_key text, p_tier numeric, OUT a float8, OUT d float8, OUT h float8)
LANGUAGE plpgsql IMMUTABLE AS $$
DECLARE t numeric := LEAST(GREATEST(coalesce(p_tier, 1), 1), 4); lo record; hi record; f float8;
BEGIN
  lo := cf_troop_stats(p_key, floor(t)::int); hi := cf_troop_stats(p_key, ceil(t)::int); f := t - floor(t);
  a := lo.atk + (hi.atk - lo.atk) * f; d := lo.def + (hi.def - lo.def) * f; h := lo.hp + (hi.hp - lo.hp) * f;
END $$;

CREATE OR REPLACE FUNCTION cf_trap_keys() RETURNS text[]
LANGUAGE sql IMMUTABLE AS $$
  SELECT ARRAY['SPIKE_STAKES', 'PITCH_POTS', 'CALTROP_FIELDS', 'BOILING_OIL_VATS', 'IRON_BEAR_TRAPS', 'RUNED_WARD_STONES', 'HELLFIRE_BRAZIER', 'ARCANE_SNARE_OBELISK']
$$;

CREATE OR REPLACE FUNCTION cf_trap_stats(p_key text,
  OUT tier int, OUT name text, OUT atk int, OUT hp int, OUT favors text[], OUT wall_req int, OUT workshop_req int, OUT secs int,
  OUT food int, OUT timber int, OUT stone int, OUT gold int, OUT power int)
LANGUAGE sql IMMUTABLE AS $$
  SELECT v.tier, v.n, v.a, v.h, v.fav, v.wl, v.ws, v.s, v.f, v.t, v.st, v.g, round(v.a * 0.45 + v.h * 0.55)::int
    FROM (VALUES
    ('SPIKE_STAKES', 1, 'Spike Stakes', 14, 22, ARRAY['cavalry'], 1, 1, 3, 30, 45, 10, 0),
    ('PITCH_POTS', 1, 'Pitch Pots', 17, 20, ARRAY['infantry', 'pikemen'], 3, 3, 4, 25, 50, 15, 0),
    ('CALTROP_FIELDS', 2, 'Caltrop Fields', 32, 46, ARRAY['cavalry', 'archers'], 6, 6, 7, 75, 110, 35, 0),
    ('BOILING_OIL_VATS', 2, 'Boiling Oil Vats', 38, 42, ARRAY['infantry', 'pikemen', 'siege'], 8, 8, 8, 70, 120, 45, 0),
    ('IRON_BEAR_TRAPS', 3, 'Iron Bear-Traps', 72, 98, ARRAY['cavalry'], 13, 13, 14, 210, 310, 120, 20),
    ('RUNED_WARD_STONES', 3, 'Runed Ward-Stones', 82, 90, ARRAY['mages', 'siege'], 15, 15, 16, 220, 320, 150, 25),
    ('HELLFIRE_BRAZIER', 4, 'Hellfire Brazier', 165, 210, ARRAY['infantry', 'pikemen', 'siege'], 21, 21, 26, 560, 820, 360, 75),
    ('ARCANE_SNARE_OBELISK', 4, 'Arcane Snare Obelisk', 185, 195, ARRAY['cavalry', 'mages'], 23, 23, 30, 600, 850, 420, 85)) v(k, tier, n, a, h, fav, wl, ws, s, f, t, st, g)
   WHERE v.k = p_key
$$;

-- ===== 52a: troops =====

CREATE OR REPLACE FUNCTION cf_fsum(a float8[]) RETURNS float8
LANGUAGE sql IMMUTABLE AS $$ SELECT coalesce(sum(x), 0) FROM unnest(a) x $$;

-- Tiers run I-IV.
CREATE OR REPLACE FUNCTION cf_troop_tier(t jsonb, k text) RETURNS int
LANGUAGE sql IMMUTABLE AS $$ SELECT LEAST(GREATEST(coalesce((t ->> CASE WHEN k = 'pikemen' THEN 'infantry' ELSE k END)::int, 1), 1), 4) $$;

-- The battle engine now reads stats per tier, so a "tier multiplier" is just the tier itself
-- (a rally averages its members' tiers, e.g. 2.4, and the engine blends the two tiers' stats).
CREATE OR REPLACE FUNCTION cf_tier_mult(p_tier int) RETURNS numeric
LANGUAGE sql IMMUTABLE AS $$ SELECT LEAST(GREATEST(coalesce(p_tier, 1), 1), 4)::numeric $$;

-- T1 power of each troop (the base of march power).
CREATE OR REPLACE FUNCTION cf_unit_power(k text) RETURNS int
LANGUAGE sql IMMUTABLE AS $$ SELECT coalesce((cf_troop_stats(k, 1)).power, 0) $$;

-- Troop power with each class at its tier.
CREATE OR REPLACE FUNCTION cf_tiered_power(t jsonb, tiers jsonb) RETURNS bigint
LANGUAGE sql IMMUTABLE AS $$
  SELECT coalesce(sum(cf_tq(t, k) * (cf_troop_stats(k, cf_troop_tier(coalesce(tiers, '{}'::jsonb), k))).power), 0)::bigint
    FROM unnest(cf_troop_keys()) k
$$;

-- T1 cost and time, and where each class trains (mages: the Academy, standing in for the Mage Spire).
CREATE OR REPLACE FUNCTION cf_troop_base(p_key text,
  OUT food int, OUT timber int, OUT stone int, OUT gold int, OUT sec_per_unit int, OUT building text)
LANGUAGE plpgsql IMMUTABLE AS $$
DECLARE s record;
BEGIN
  IF upper(p_key) NOT IN ('INFANTRY','CAVALRY','ARCHERS','SIEGE','PIKEMEN','MAGES') THEN RAISE EXCEPTION 'Unknown troop type %', p_key; END IF;
  s := cf_troop_stats(p_key, 1);
  food := s.food; timber := s.timber; stone := s.stone; gold := s.gold; sec_per_unit := s.secs;
  building := CASE upper(p_key) WHEN 'CAVALRY' THEN 'STABLES' WHEN 'ARCHERS' THEN 'ARCHERY' WHEN 'SIEGE' THEN 'SIEGE'
                                WHEN 'MAGES' THEN 'ACADEMY' ELSE 'BARRACKS' END;
END $$;

-- What a class needs before it can be trained at all: Catapults need the Workshop at level 2.
CREATE OR REPLACE FUNCTION cf_troop_unlock(p_key text, OUT building text, OUT min_level int)
LANGUAGE sql IMMUTABLE AS $$
  SELECT (cf_troop_base(p_key)).building, CASE upper(p_key) WHEN 'SIEGE' THEN 2 ELSE 1 END
$$;

-- Building level each tier needs (with its drills from the Academy).
CREATE OR REPLACE FUNCTION cf_tier_unlock_level(p_tier int, k text) RETURNS int
LANGUAGE sql IMMUTABLE AS $$
  SELECT CASE WHEN p_tier <= 1 THEN CASE WHEN k = 'siege' THEN 2 ELSE 1 END
              WHEN p_tier = 2 THEN CASE WHEN k IN ('archers', 'siege') THEN 7 ELSE 6 END
              WHEN p_tier = 3 THEN CASE WHEN k IN ('infantry', 'pikemen', 'cavalry') THEN 13 ELSE 14 END
              ELSE CASE WHEN k IN ('infantry', 'pikemen', 'cavalry') THEN 21 ELSE 22 END END
$$;

-- An army's march speed: its slowest unit.
CREATE OR REPLACE FUNCTION cf_army_speed(t jsonb, tiers jsonb) RETURNS numeric
LANGUAGE sql IMMUTABLE AS $$
  SELECT coalesce(min((cf_troop_stats(k, cf_troop_tier(coalesce(tiers, '{}'::jsonb), k))).speed), 120)::numeric
    FROM unnest(cf_troop_keys()) k WHERE cf_tq(t, k) > 0
$$;

-- What an army can carry: the sum of its units' load.
CREATE OR REPLACE FUNCTION cf_army_load(t jsonb, tiers jsonb) RETURNS bigint
LANGUAGE sql IMMUTABLE AS $$
  SELECT coalesce(sum(cf_tq(t, k) * (cf_troop_stats(k, cf_troop_tier(coalesce(tiers, '{}'::jsonb), k))).load), 0)::bigint
    FROM unnest(cf_troop_keys()) k
$$;

CREATE OR REPLACE FUNCTION start_troop_training(p_troop text, p_qty int) RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE
  p players := cf_me_for_update(); k text := lower(coalesce(p_troop, '')); b record; u record; s record;
  q int; blvl int; ulvl int; speed numeric; secs int;
BEGIN
  IF k = 'pikemen' THEN RAISE EXCEPTION 'Pikemen have joined the Infantry.'; END IF;
  IF NOT (k = ANY (cf_troop_keys())) THEN RAISE EXCEPTION 'Unknown troop type %', p_troop; END IF;
  q := LEAST(GREATEST(coalesce(p_qty, 1), 1), cf_train_batch_cap(p.drill_level));
  b := cf_troop_base(k);
  s := cf_troop_stats(k, cf_troop_tier(p.troop_tiers, k));
  u := cf_troop_unlock(k);
  EXECUTE format('SELECT %I FROM players WHERE id = $1', lower(u.building) || '_level') INTO ulvl USING p.id;
  IF ulvl < u.min_level THEN
    RAISE EXCEPTION '% need the % at level %.', s.name, initcap(replace(lower(u.building), '_', ' ')), u.min_level;
  END IF;
  IF p.train_key IS NOT NULL THEN RAISE EXCEPTION 'Troops are already training.'; END IF;
  IF p.food < s.food * q OR p.timber < s.timber * q OR p.stone < s.stone * q OR p.gold < s.gold * q THEN
    RAISE EXCEPTION 'Insufficient resources to train % troops.', q;
  END IF;
  EXECUTE format('SELECT %I FROM players WHERE id = $1', lower(b.building) || '_level') INTO blvl USING p.id;
  speed := GREATEST(1 - (blvl - 1) * 0.04, 0.45) * (1 - LEAST(cf_research_bonus(p.id, 'DRILL_DOCTRINE'), 90) / 100);
  secs := GREATEST(ceil(q * s.secs * speed)::int, 1);
  UPDATE players SET
    food = food - s.food * q, timber = timber - s.timber * q, stone = stone - s.stone * q, gold = gold - s.gold * q,
    train_key = upper(k), train_qty = q, train_ends_at = now() + make_interval(secs => secs)
  WHERE id = p.id RETURNING * INTO p;
  RETURN p;
END $$;
REVOKE ALL ON FUNCTION start_troop_training(text, int) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION start_troop_training(text, int) TO authenticated;

-- Pikemen join the Infantry: anything that brings pikemen home (marches, healing, old training)
-- lands as infantry.
CREATE OR REPLACE FUNCTION cf_pikemen_to_infantry() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
  IF coalesce(NEW.pikemen, 0) > 0 THEN NEW.infantry := NEW.infantry + NEW.pikemen; NEW.pikemen := 0; END IF;
  RETURN NEW;
END $$;
DROP TRIGGER IF EXISTS trg_a_pikemen ON players;
CREATE TRIGGER trg_a_pikemen BEFORE INSERT OR UPDATE ON players FOR EACH ROW EXECUTE FUNCTION cf_pikemen_to_infantry();
UPDATE players SET pikemen = pikemen WHERE pikemen > 0;
UPDATE players SET train_key = 'INFANTRY' WHERE train_key = 'PIKEMEN';
UPDATE players SET troop_tiers = (SELECT jsonb_object_agg(key, LEAST(value::int, 4)) FROM jsonb_each_text(troop_tiers))
 WHERE EXISTS (SELECT 1 FROM jsonb_each_text(troop_tiers) WHERE value ~ '^[0-9]+$' AND value::int > 4);

-- ===== 52b: traps =====

-- Old callers still get defence (= attack), the Wall level needed, power and cost.
CREATE OR REPLACE FUNCTION cf_trap_def(p_key text,
  OUT defense int, OUT unlock_wall int, OUT power int, OUT food int, OUT timber int, OUT stone int, OUT gold int)
LANGUAGE plpgsql IMMUTABLE AS $$
DECLARE s record;
BEGIN
  s := cf_trap_stats(p_key);
  IF s.tier IS NULL THEN RAISE EXCEPTION 'Unknown trap %', p_key; END IF;
  defense := s.atk; unlock_wall := s.wall_req; power := s.power; food := s.food; timber := s.timber; stone := s.stone; gold := s.gold;
END $$;

-- Which troops a trap hits extra hard.
CREATE OR REPLACE FUNCTION cf_trap_favors(p_trap text, k text) RETURNS boolean
LANGUAGE sql IMMUTABLE AS $$ SELECT k = ANY ((cf_trap_stats(p_trap)).favors) $$;

CREATE OR REPLACE FUNCTION cf_traps_total(t jsonb) RETURNS bigint
LANGUAGE sql IMMUTABLE AS $$ SELECT coalesce(sum(cf_trap_count(t, k)), 0)::bigint FROM unnest(cf_trap_keys()) k $$;

CREATE OR REPLACE FUNCTION cf_traps_power(t jsonb) RETURNS bigint
LANGUAGE sql IMMUTABLE AS $$ SELECT coalesce(sum(cf_trap_count(t, k) * (cf_trap_stats(k)).power), 0)::bigint FROM unnest(cf_trap_keys()) k $$;

-- Trap room: 150 per Wall level + 100 per Workshop level, with the trap-capacity researches.
CREATE OR REPLACE FUNCTION cf_player_trap_cap(p players) RETURNS bigint
LANGUAGE sql STABLE AS $$
  SELECT round((150 * GREATEST(p.wall_level, 1) + 100 * GREATEST(p.siege_level, 1)) * (1 + cf_rstat(p.research, 'trap_cap') / 100))::bigint
$$;

CREATE OR REPLACE FUNCTION cf_traps_recovered(d players, p_left jsonb) RETURNS jsonb
LANGUAGE sql STABLE AS $$
  SELECT jsonb_object_agg(t, cf_trap_count(p_left, t)
           + round(GREATEST(cf_trap_count(d.traps, t) - cf_trap_count(p_left, t), 0) * LEAST(cf_rstat(d.research, 'trap_recover'), 90) / 100)::bigint)
    FROM unnest(cf_trap_keys()) t
$$;

-- Old trap names become the new ones.
UPDATE players SET traps = (SELECT coalesce(jsonb_object_agg(CASE key WHEN 'SPIKES' THEN 'SPIKE_STAKES' WHEN 'OIL' THEN 'PITCH_POTS'
                                                                     WHEN 'CROSSBOWS' THEN 'CALTROP_FIELDS' ELSE key END, value), '{}'::jsonb)
                              FROM jsonb_each(traps))
 WHERE traps ?| ARRAY['SPIKES', 'OIL', 'CROSSBOWS'];

-- The trap queue (one batch at a time, like training).
ALTER TABLE players ADD COLUMN IF NOT EXISTS trap_key text;
ALTER TABLE players ADD COLUMN IF NOT EXISTS trap_qty int;
ALTER TABLE players ADD COLUMN IF NOT EXISTS trap_ends_at timestamptz;

-- Puts finished traps on the wall. Returns the updated row.
CREATE OR REPLACE FUNCTION cf_trap_release(p players) RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
BEGIN
  IF p.trap_ends_at IS NULL OR p.trap_ends_at > now() THEN RETURN p; END IF;
  UPDATE players SET traps = traps || jsonb_build_object(trap_key, cf_trap_count(traps, trap_key) + trap_qty),
                     trap_key = NULL, trap_qty = NULL, trap_ends_at = NULL
   WHERE id = p.id RETURNING * INTO p;
  RETURN p;
END $$;
REVOKE ALL ON FUNCTION cf_trap_release(players) FROM PUBLIC, anon, authenticated;

-- Build traps: they take time (Workshop levels speed it up, -2% a level, up to -50%).
CREATE OR REPLACE FUNCTION build_traps(p_type text, p_qty int) RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE p players := cf_me_for_update(); s record; q bigint := coalesce(p_qty, 0); m numeric; have bigint; secs int;
BEGIN
  p := cf_trap_release(p);
  s := cf_trap_stats(p_type);
  IF s.tier IS NULL THEN RAISE EXCEPTION 'Unknown trap %', p_type; END IF;
  IF q < 1 THEN RAISE EXCEPTION 'Choose how many traps to build.'; END IF;
  IF p.trap_key IS NOT NULL THEN RAISE EXCEPTION 'The Workshop is already building traps.'; END IF;
  IF p.wall_level < s.wall_req THEN RAISE EXCEPTION '% need the Castle Wall at level %.', s.name, s.wall_req; END IF;
  IF p.siege_level < s.workshop_req THEN RAISE EXCEPTION '% need the Workshop at level %.', s.name, s.workshop_req; END IF;
  have := cf_traps_total(p.traps);
  IF have + q > cf_player_trap_cap(p) THEN
    RAISE EXCEPTION 'Your wall holds % traps (% room left).', cf_player_trap_cap(p), GREATEST(cf_player_trap_cap(p) - have, 0);
  END IF;
  m := 1 - LEAST(cf_rstat(p.research, 'trap_cost'), 75) / 100;
  IF p.food < ceil(s.food * q * m) OR p.timber < ceil(s.timber * q * m) OR p.stone < ceil(s.stone * q * m) OR p.gold < ceil(s.gold * q * m) THEN
    RAISE EXCEPTION 'Not enough resources for % traps.', q;
  END IF;
  secs := GREATEST(ceil(q * s.secs * GREATEST(1 - (p.siege_level - 1) * 0.02, 0.5))::int, 1);
  UPDATE players SET
    food = food - ceil(s.food * q * m), timber = timber - ceil(s.timber * q * m), stone = stone - ceil(s.stone * q * m), gold = gold - ceil(s.gold * q * m),
    trap_key = p_type, trap_qty = q, trap_ends_at = now() + make_interval(secs => secs)
  WHERE id = p.id RETURNING * INTO p;
  RETURN p;
END $$;
REVOKE ALL ON FUNCTION build_traps(text, int) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION build_traps(text, int) TO authenticated;

-- Collect finished traps, or finish now for hourglasses (1 per 30 minutes left).
CREATE OR REPLACE FUNCTION complete_traps(p_use_speedup boolean DEFAULT false) RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE p players := cf_me_for_update(); cost int;
BEGIN
  IF p.trap_key IS NULL THEN RAISE EXCEPTION 'No traps are being built.'; END IF;
  IF p.trap_ends_at > now() THEN
    IF NOT p_use_speedup THEN RAISE EXCEPTION 'The traps are still being built.'; END IF;
    cost := GREATEST(ceil(extract(epoch FROM p.trap_ends_at - now()) / 1800.0), 1)::int;
    IF p.speedups < cost THEN RAISE EXCEPTION 'You need % hourglass(es).', cost; END IF;
    UPDATE players SET speedups = speedups - cost, trap_ends_at = now() WHERE id = p.id RETURNING * INTO p;
  END IF;
  RETURN cf_trap_release(p);
END $$;
REVOKE ALL ON FUNCTION complete_traps(boolean) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION complete_traps(boolean) TO authenticated;

-- ===== 52d: the battle engine uses each class's stats at its tier and all eight traps (same as part 50 otherwise) =====

CREATE OR REPLACE FUNCTION cf_battle_sim(p_att jsonb, p_att_mult jsonb, p_att_buff jsonb,
  p_def jsonb, p_def_mult jsonb, p_def_buff jsonb, p_wall float8, p_traps jsonb, p_trap_buff float8, p_seed bigint)
RETURNS jsonb LANGUAGE plpgsql IMMUTABLE AS $$
DECLARE
  keys text[] := cf_troop_keys();
  rw int[] := array_fill(9, ARRAY[12]); cnt float8[] := array_fill(0::float8, ARRAY[12]);
  alive float8[]; ea float8[] := array_fill(1::float8, ARRAY[12]); ed float8[] := array_fill(1::float8, ARRAY[12]);
  eh float8[] := array_fill(1::float8, ARRAY[12]); pend float8[]; kills float8[] := array_fill(0::float8, ARRAY[12]);
  tk text[] := cf_trap_keys(); nt int := array_length(cf_trap_keys(), 1); ts record; tr2 record;
  t0 float8[] := (SELECT array_agg(cf_trap_count(p_traps, u.k)::float8 ORDER BY u.o) FROM unnest(cf_trap_keys()) WITH ORDINALITY u(k, o));
  ta float8[]; tpend float8[]; tkills float8 := 0; tea float8[] := array_fill(1::float8, ARRAY[8]); ted float8[] := array_fill(1::float8, ARRAY[8]); teh float8[] := array_fill(1::float8, ARRAY[8]);
  i int; j int; s int; me int; en int; rnd int; x int; t int; b record; buf jsonb; mult float8;
  st bigint := (abs(coalesce(p_seed, 1)) % 2147483646) + 1;
  wall float8 := GREATEST(coalesce(p_wall, 0), 0); wall0 float8; rwall float8;
  rounds jsonb := '[]'::jsonb; flank boolean[]; dealt float8; red float8; lowest int;
  tr int[]; tw float8[]; rowalive float8; share float8; n float8; dmg float8; kk float8;
  rdmg float8[]; rk float8[]; fired float8; tfired float8; tbroken float8; tot_fired float8 := 0; tot_broken float8 := 0;
  a_alive float8; d_alive float8; a0 float8 := 0; d0 float8 := 0; win boolean; anyfav boolean;
  att_str float8 := 0; def_str float8 := 0;
  brk float8 := 1 + coalesce((p_att_buff->>'breach')::float8, 0) / 100;   -- Siege Wall-Breakers
BEGIN
  -- build both armies: 1..6 attacker, 7..12 defender
  FOR i IN 1..12 LOOP
    s := CASE WHEN i <= 6 THEN 0 ELSE 1 END;
    b := cf_sim_base(keys[i - s * 6]);
    buf := CASE WHEN s = 0 THEN p_att_buff ELSE p_def_buff END;
    mult := coalesce(((CASE WHEN s = 0 THEN p_att_mult ELSE p_def_mult END) ->> keys[i - s * 6])::float8, 1);   -- the (average) tier
    ts := cf_troop_stat_at(keys[i - s * 6], mult::numeric);
    rw[i] := b.b_row;
    cnt[i] := cf_tq(CASE WHEN s = 0 THEN p_att ELSE p_def END, keys[i - s * 6]);
    ea[i] := GREATEST(1, ts.a * (1 + (coalesce((buf->>'atk')::float8, 0) + coalesce((buf->>('atk_' || keys[i - s * 6]))::float8, 0)) / 100));
    ed[i] := GREATEST(ts.a * 0.2, ts.d * (1 + (coalesce((buf->>'def')::float8, 0) + coalesce((buf->>('def_' || keys[i - s * 6]))::float8, 0)) / 100));
    eh[i] := GREATEST(1, ts.h * (1 + (coalesce((buf->>'hp')::float8, 0) + coalesce((buf->>('hp_' || keys[i - s * 6]))::float8, 0)) / 100));
    IF s = 0 THEN a0 := a0 + cnt[i]; att_str := att_str + cnt[i] * ea[i] * eh[i] / 10;
    ELSE d0 := d0 + cnt[i]; def_str := def_str + cnt[i] * ea[i] * eh[i] / 10; END IF;
  END LOOP;
  alive := cnt; ta := t0; wall0 := wall;
  FOR t IN 1..nt LOOP
    tr2 := cf_trap_stats(tk[t]);
    tea[t] := tr2.atk * 4 * (1 + coalesce(p_trap_buff, 0) / 100); ted[t] := tr2.atk * 4 * 0.6;
    teh[t] := tr2.hp * 4 * (1 + coalesce((p_def_buff->>'trap_hp')::float8, 0) / 100);
  END LOOP;   -- strength counts troops only; the wall and traps are reported on their own

  FOR rnd IN 1..20 LOOP
    a_alive := alive[1] + alive[2] + alive[3] + alive[4] + alive[5] + alive[6];
    d_alive := alive[7] + alive[8] + alive[9] + alive[10] + alive[11] + alive[12];
    EXIT WHEN a_alive <= 0 OR (d_alive <= 0 AND (wall <= 0 OR cf_fsum(ta) <= 0));
    pend := array_fill(0::float8, ARRAY[12]); tpend := array_fill(0::float8, ARRAY[8]);
    rdmg := '{0,0}'; rk := '{0,0}'; flank := '{f,f}'; rwall := 0; tfired := 0; tbroken := 0;

    FOR s IN 0..1 LOOP
      me := s * 6; en := (1 - s) * 6;
      dealt := coalesce(((CASE WHEN s = 0 THEN p_att_buff ELSE p_def_buff END)->>'dealt')::float8, 0);
      red := coalesce(((CASE WHEN s = 0 THEN p_def_buff ELSE p_att_buff END)->>'red')::float8, 0)
             + CASE WHEN s = 0 AND wall > 0 THEN 8 ELSE 0 END;
      -- cavalry flank roll
      IF alive[me + 2] > 0 AND alive[en + 3] + alive[en + 4] + alive[en + 6] > 0 THEN
        st := (st * 1103515245 + 12345) % 2147483648;
        flank[s + 1] := st / 2147483648.0 < CASE WHEN rnd = 1 THEN 0.6 ELSE 0.35 END;
      END IF;
      lowest := 9;
      FOR j IN en + 1..en + 6 LOOP IF alive[j] > 0 AND rw[j] < lowest THEN lowest := rw[j]; END IF; END LOOP;

      FOR i IN me + 1..me + 6 LOOP
        CONTINUE WHEN alive[i] <= 0;
        tr := '{}'; tw := '{}';
        IF keys[i - me] = 'siege' THEN
          IF s = 0 AND wall > 0 THEN
            rwall := rwall + LEAST(wall - rwall, GREATEST(1, floor(cf_sim_dmg(alive[i], ea[i], 18, 3, dealt, red) * brk)));
            FOR t IN 1..nt LOOP
              CONTINUE WHEN ta[t] - tpend[t] <= 0;
              share := ta[t] / GREATEST(cf_fsum(ta), 1);
              kk := LEAST(ta[t] - tpend[t], floor(cf_sim_dmg(GREATEST(1, round(alive[i] * share)), ea[i], ted[t], 3, dealt, red) * brk / teh[t]));
              tpend[t] := tpend[t] + kk; tbroken := tbroken + kk; kills[i] := kills[i] + kk;
            END LOOP;
          END IF;
          IF rnd % 2 = 1 AND lowest < 9 THEN tr := ARRAY[lowest]; tw := ARRAY[1.0]; END IF;
        ELSIF keys[i - me] = 'cavalry' AND flank[s + 1] THEN
          IF alive[en + 3] + alive[en + 6] > 0 AND alive[en + 4] > 0 THEN tr := ARRAY[3, 4]; tw := ARRAY[0.7, 0.3];
          ELSIF alive[en + 3] + alive[en + 6] > 0 THEN tr := ARRAY[3]; tw := ARRAY[1.0];
          ELSE tr := ARRAY[4]; tw := ARRAY[1.0]; END IF;
        ELSE
          IF lowest < 9 THEN tr := ARRAY[lowest]; tw := ARRAY[1.0]; END IF;
          IF s = 0 AND wall > rwall THEN rwall := rwall + LEAST(wall - rwall, floor(power(alive[i], 0.65) * 0.45)); END IF;
        END IF;

        FOR x IN 1..coalesce(array_length(tr, 1), 0) LOOP
          rowalive := 0;
          FOR j IN en + 1..en + 6 LOOP IF rw[j] = tr[x] AND alive[j] > 0 THEN rowalive := rowalive + alive[j]; END IF; END LOOP;
          CONTINUE WHEN rowalive <= 0;
          FOR j IN en + 1..en + 6 LOOP
            CONTINUE WHEN rw[j] <> tr[x] OR alive[j] <= 0;
            n := GREATEST(1, round(alive[i] * tw[x] * alive[j] / rowalive));
            dmg := cf_sim_dmg(n, ea[i],
                   ed[j] * GREATEST(0, 1 - (coalesce(((CASE WHEN s = 0 THEN p_att_buff ELSE p_def_buff END)->>'pierce')::float8, 0)
                     + coalesce(((CASE WHEN s = 0 THEN p_att_buff ELSE p_def_buff END)->>('pierce_' || keys[i - me]))::float8, 0)) / 100),
                   cf_sim_counter(keys[i - me], keys[j - en]),
                   dealt + CASE WHEN keys[i - me] = 'cavalry' AND flank[s + 1]
                     THEN 10 + coalesce(((CASE WHEN s = 0 THEN p_att_buff ELSE p_def_buff END)->>'charge')::float8, 0) ELSE 0 END, red);
            rdmg[s + 1] := rdmg[s + 1] + dmg;
            kk := LEAST(GREATEST(alive[j] - pend[j], 0), floor(dmg / eh[j]));
            pend[j] := pend[j] + kk; kills[i] := kills[i] + kk; rk[s + 1] := rk[s + 1] + kk;
          END LOOP;
        END LOOP;
      END LOOP;

      -- the defenders' traps fire while the wall stands
      IF s = 1 AND wall > 0 THEN
        lowest := 9;
        FOR j IN 1..6 LOOP IF alive[j] > 0 AND rw[j] < lowest THEN lowest := rw[j]; END IF; END LOOP;
        FOR t IN 1..nt LOOP
          CONTINUE WHEN ta[t] - tpend[t] <= 0 OR lowest = 9;
          fired := LEAST(ta[t] - tpend[t], GREATEST(1, ceil(ta[t] * 0.05)));
          anyfav := false; rowalive := 0;
          FOR j IN 1..6 LOOP IF alive[j] > 0 AND cf_trap_favors(tk[t], keys[j]) THEN anyfav := true; rowalive := rowalive + alive[j]; END IF; END LOOP;
          IF NOT anyfav THEN
            FOR j IN 1..6 LOOP IF alive[j] > 0 AND rw[j] = lowest THEN rowalive := rowalive + alive[j]; END IF; END LOOP;
          END IF;
          FOR j IN 1..6 LOOP
            CONTINUE WHEN alive[j] <= 0 OR (anyfav AND NOT cf_trap_favors(tk[t], keys[j])) OR (NOT anyfav AND rw[j] <> lowest);
            dmg := cf_sim_dmg(GREATEST(1, round(fired * alive[j] / rowalive)), tea[t], ed[j], CASE WHEN NOT anyfav THEN 0.8 WHEN t > 6 THEN 2.0 ELSE 1.75 END,
                              0, coalesce((p_att_buff->>'red')::float8, 0));
            rdmg[2] := rdmg[2] + dmg;
            kk := LEAST(GREATEST(alive[j] - pend[j], 0), floor(dmg / eh[j]));
            pend[j] := pend[j] + kk; tkills := tkills + kk; rk[2] := rk[2] + kk;
          END LOOP;
          tpend[t] := tpend[t] + fired; tfired := tfired + fired;
        END LOOP;
      END IF;
    END LOOP;

    -- everything lands at once
    FOR i IN 1..12 LOOP alive[i] := alive[i] - LEAST(alive[i], pend[i]); END LOOP;
    FOR t IN 1..nt LOOP ta[t] := ta[t] - LEAST(ta[t], tpend[t]); END LOOP;
    wall := wall - LEAST(wall, rwall);
    tot_fired := tot_fired + tfired; tot_broken := tot_broken + tbroken;
    rounds := rounds || jsonb_build_object('r', rnd, 'ad', round(rdmg[1]), 'dd', round(rdmg[2]), 'ak', rk[1], 'dk', rk[2],
      'fa', flank[1], 'fd', flank[2], 'wd', rwall, 'w', round(wall), 'tf', tfired, 'tb', tbroken,
      'aa', alive[1] + alive[2] + alive[3] + alive[4] + alive[5] + alive[6],
      'da', alive[7] + alive[8] + alive[9] + alive[10] + alive[11] + alive[12]);
  END LOOP;

  a_alive := alive[1] + alive[2] + alive[3] + alive[4] + alive[5] + alive[6];
  d_alive := alive[7] + alive[8] + alive[9] + alive[10] + alive[11] + alive[12];
  win := a_alive > 0 AND (d_alive = 0 OR a_alive / GREATEST(a0, 1) >= d_alive / GREATEST(d0, 1));

  RETURN jsonb_build_object('victory', win, 'rounds', rounds, 'seed', p_seed,
    'att_left', (SELECT jsonb_object_agg(keys[g], alive[g]::bigint) FROM generate_series(1, 6) g),
    'def_left', (SELECT jsonb_object_agg(keys[g - 6], alive[g]::bigint) FROM generate_series(7, 12) g),
    'att_kills', (SELECT jsonb_object_agg(keys[g], kills[g]::bigint) FROM generate_series(1, 6) g),
    'def_kills', (SELECT jsonb_object_agg(keys[g - 6], kills[g]::bigint) FROM generate_series(7, 12) g),
    'trap_kills', tkills::bigint, 'traps_fired', tot_fired::bigint, 'traps_broken', tot_broken::bigint,
    'traps_left', (SELECT jsonb_object_agg(tk[g], ta[g]::bigint) FROM generate_series(1, nt) g),
    'wall_before', round(wall0), 'wall_after', round(wall),
    'att_str', round(att_str), 'def_str', round(def_str));
END $$;

-- ===== 52e: plunder by load, eight traps (cf_resolve_march / cf_resolve_rally from part 51) =====

CREATE OR REPLACE FUNCTION cf_resolve_march(p_march uuid)
 RETURNS void
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO 'public'
AS $function$
DECLARE
  v_own jsonb; v_own_left jsonb;
  m marches; att players; def players; node world_nodes; c record; sh strongholds; sb record; v_sh_alliance uuid; v_camp camps;
  v_atk numeric; v_def numeric; v_left jsonb; v_def_left jsonb; v_carry bigint;
  lf bigint := 0; lt bigint := 0; ls bigint := 0; lg bigint := 0;
  v_def_losses bigint := 0; v_edge numeric := 1;
  v_aw bigint := 0; v_dw bigint := 0; v_tl bigint := 0; v_tp numeric := 0; v_safe bigint := 0;
  v_sim jsonb; v_ab jsonb; v_db jsonb; v_before jsonb;
BEGIN
  SELECT * INTO m FROM marches WHERE id = p_march AND status = 'MARCHING' FOR UPDATE SKIP LOCKED;
  IF NOT FOUND THEN RETURN; END IF;

  IF m.target_type = 'KINGDOM' THEN
    -- lock both castles in a fixed order so two crossing attacks can't deadlock
    PERFORM 1 FROM players WHERE id IN (m.player_id, m.target_id::uuid) ORDER BY id FOR UPDATE;
  ELSIF m.target_type = 'CAMP' THEN
    PERFORM 1 FROM players WHERE id = m.player_id OR id = (SELECT player_id FROM camps WHERE id::text = m.target_id)
      ORDER BY id FOR UPDATE;
  END IF;
  SELECT * INTO att FROM players WHERE id = m.player_id FOR UPDATE;
  IF NOT FOUND THEN UPDATE marches SET status = 'COMPLETED' WHERE id = m.id; RETURN; END IF;
  UPDATE marches SET status = 'COMPLETED', returns_at = now() WHERE id = m.id;

  -- Reinforcement of an ally's castle: station in their Embassy (part 51)
  IF m.march_type = 'REINFORCE' AND m.target_type = 'KINGDOM' THEN
    PERFORM cf_embassy_arrive(m, att);
    RETURN;
  END IF;

  -- Reinforcement: join the stronghold garrison
  IF m.march_type = 'REINFORCE' THEN
    SELECT * INTO sh FROM strongholds WHERE id::text = m.target_id FOR UPDATE;
    IF NOT FOUND OR NOT cf_can_reinforce(att, sh) THEN
      PERFORM cf_march_home(m, m.troops_json);
      RETURN;
    END IF;
    INSERT INTO stronghold_garrisons (stronghold_id, player_id, alliance_id, march_id, troops_json, troop_power, is_allied_relief)
    VALUES (sh.id, att.id, att.alliance_id, m.id, m.troops_json, m.troop_power, att.alliance_id IS DISTINCT FROM sh.alliance_id)
    ON CONFLICT (stronghold_id, player_id) DO UPDATE
      SET troops_json = cf_add_troops(stronghold_garrisons.troops_json, EXCLUDED.troops_json),
          troop_power = stronghold_garrisons.troop_power + EXCLUDED.troop_power,
          march_id = EXCLUDED.march_id, alliance_id = EXCLUDED.alliance_id;
    PERFORM cf_system_message(sh.alliance_id, left(format('%s %s the stronghold with %s power.', att.username,
      CASE WHEN att.alliance_id IS DISTINCT FROM sh.alliance_id THEN 'brought relief to' ELSE 'reinforced' END,
      m.troop_power), 300));
    RETURN;
  END IF;

  -- Gathering: no fight, collect the site's reward
  IF m.march_type = 'GATHER' THEN
    SELECT * INTO node FROM world_nodes WHERE id = m.target_id;
    PERFORM cf_march_home(m, m.troops_json);
    -- Pack Mules: troops carry more home from a site
    node.reward_food := round(coalesce(node.reward_food, 0) * (1 + cf_rstat(att.research, 'load') / 100));
    node.reward_timber := round(coalesce(node.reward_timber, 0) * (1 + cf_rstat(att.research, 'load') / 100));
    node.reward_stone := round(coalesce(node.reward_stone, 0) * (1 + cf_rstat(att.research, 'load') / 100));
    node.reward_gold := round(coalesce(node.reward_gold, 0) * (1 + cf_rstat(att.research, 'load') / 100));
    UPDATE players SET food = food + coalesce(node.reward_food, 0), timber = timber + coalesce(node.reward_timber, 0),
                       stone = stone + coalesce(node.reward_stone, 0), gold = gold + coalesce(node.reward_gold, 0),
                       honor = honor + 10
     WHERE id = att.id;
    INSERT INTO battle_logs (realm_id, battle_type, attacker_id, attacker_name, attacker_alliance_id,
      defender_name, defender_kind, victory, attacker_power, march_id,
      loot_food, loot_timber, loot_stone, loot_gold)
    VALUES (m.realm_id, 'GATHER', att.id, att.username, att.alliance_id,
      coalesce(node.name, 'Resource site'), 'RESOURCE', true, m.troop_power, m.id,
      coalesce(node.reward_food,0), coalesce(node.reward_timber,0), coalesce(node.reward_stone,0), coalesce(node.reward_gold,0));
    RETURN;
  END IF;

  v_atk := (m.troop_power + CASE WHEN m.target_type IN ('KINGDOM','BASTION','STRONGHOLD','CAMP') THEN cf_tq(m.troops_json,'siege') * 12 ELSE 0 END)
           * (1 + cf_tech_level(att.alliance_id, 'ATTACK') * 0.06);

  IF m.target_type = 'BASTION' THEN
    SELECT * INTO node FROM world_nodes WHERE id = m.target_id;
    v_def := coalesce(node.garrison_power, 1200);
    c := cf_combat(v_atk, v_def);
    v_left := cf_scale_troops(m.troops_json, 1 - c.att_loss);
    IF c.victory THEN
      lf := node.reward_food; lt := node.reward_timber; ls := node.reward_stone; lg := node.reward_gold;
    END IF;
    PERFORM cf_march_home(m, v_left);
    v_aw := cf_hospitalize(att.id, m.troops_json, v_left, 0.5);   -- some of the fallen are carried home wounded
    UPDATE players SET food = food + lf, timber = timber + lt, stone = stone + ls, gold = gold + lg,
                       honor = honor + CASE WHEN c.victory THEN 80 + coalesce(node.level, 1) * 40 ELSE 15 END
     WHERE id = att.id;
    INSERT INTO battle_logs (realm_id, battle_type, attacker_id, attacker_name, attacker_alliance_id,
      defender_name, defender_kind, victory, attacker_power, defender_power, attacker_losses,
      loot_food, loot_timber, loot_stone, loot_gold, march_id)
    VALUES (m.realm_id, 'RAID', att.id, att.username, att.alliance_id,
      coalesce(node.name, 'Shadow Bastion'), 'BASTION', c.victory, round(v_atk), round(v_def),
      cf_unit_count(m.troops_json) - cf_unit_count(v_left), lf, lt, ls, lg, m.id);
    RETURN;
  END IF;

  IF m.target_type = 'STRONGHOLD' THEN
    SELECT alliance_id INTO v_sh_alliance FROM strongholds WHERE id::text = m.target_id;
    IF v_sh_alliance IS NULL OR v_sh_alliance = att.alliance_id OR cf_at_peace(att.alliance_id, v_sh_alliance) THEN
      PERFORM cf_march_home(m, m.troops_json);   -- fallen, or now a friend: army turns back
      RETURN;
    END IF;
    v_edge := cf_counter_edge(m.troops_json, cf_garrison_troops(m.target_id::uuid));
    v_atk := v_atk * v_edge;
    sb := cf_stronghold_battle(m.target_id::uuid, v_atk, att.username);
    v_left := cf_scale_troops(m.troops_json, 1 - sb.att_loss);
    PERFORM cf_march_home(m, v_left);
    v_aw := cf_hospitalize(att.id, m.troops_json, v_left, 0.5);   -- some of the fallen are carried home wounded
    UPDATE players SET honor = honor + CASE WHEN sb.destroyed THEN 400 WHEN sb.victory THEN 120 ELSE 15 END,
                       gold = gold + CASE WHEN sb.destroyed THEN 1500 ELSE 0 END
     WHERE id = att.id;
    INSERT INTO battle_logs (realm_id, battle_type, attacker_id, attacker_name, attacker_alliance_id,
      defender_name, defender_alliance_id, defender_kind, stronghold_id, victory,
      attacker_power, defender_power, attacker_losses, defender_losses, loot_gold, march_id)
    VALUES (m.realm_id, 'SIEGE', att.id, att.username, att.alliance_id,
      sb.sh_name, sb.owner_alliance, 'STRONGHOLD', CASE WHEN sb.destroyed THEN NULL ELSE m.target_id::uuid END, sb.victory,
      round(v_atk), round(sb.d), cf_unit_count(m.troops_json) - cf_unit_count(v_left), sb.def_losses,
      CASE WHEN sb.destroyed THEN 1500 ELSE 0 END, m.id);
    UPDATE battle_logs SET counter_pct = round((v_edge - 1) * 100) WHERE march_id = m.id;
    RETURN;
  END IF;

  IF m.target_type = 'CAMP' THEN PERFORM cf_raid_camp(m, att); RETURN; END IF;

  -- Kingdom raid
  SELECT * INTO def FROM players WHERE id::text = m.target_id;
  IF NOT FOUND OR (def.shield_until IS NOT NULL AND def.shield_until > now())
     OR (att.alliance_id IS NOT NULL AND def.alliance_id = att.alliance_id)
     OR cf_at_peace(att.alliance_id, def.alliance_id) THEN
    PERFORM cf_march_home(m, m.troops_json);   -- target gone, shielded or now an ally: army turns back
    RETURN;
  END IF;

  -- part 46: fought out round by round against the troops, the wall and its traps
  def := cf_trap_release(def);   -- traps finished in the queue stand on the wall
  v_own := cf_player_troops(def);
  v_before := cf_add_troops(v_own, cf_embassy_troops(def.id));   -- allies stationed here fight too
  v_ab := cf_sim_buffs(att, 'KINGDOM', false, false); v_db := cf_sim_buffs(def, 'KINGDOM', false, true);
  v_sim := cf_battle_sim(m.troops_json, cf_tier_mults(att.troop_tiers), v_ab, v_before, cf_tier_mults(def.troop_tiers), v_db,
                         cf_wall_hp(def), def.traps, cf_trap_buff(def), hashtext(m.id::text));
  v_edge := cf_counter_edge(m.troops_json, v_before);   -- shown as army mix
  v_atk := (v_sim->>'att_str')::numeric; v_def := (v_sim->>'def_str')::numeric; v_tp := (v_sim->>'trap_kills')::numeric;
  v_left := cf_sim_back(m.troops_json, v_sim->'att_left', 0.30);
  v_def_left := cf_sim_back(v_before, v_sim->'def_left', 0.35);
  SELECT (v_sim->>'victory')::boolean AS victory, 1 - cf_unit_count(v_left)::numeric / GREATEST(cf_unit_count(m.troops_json), 1) AS att_loss,
         0::numeric AS def_loss INTO c;
  v_def_losses := cf_unit_count(v_before) - cf_unit_count(v_def_left);
  v_own_left := cf_embassy_split(def.id, v_own, v_before, v_def_left);
  v_dw := cf_hospitalize(def.id, v_own, v_own_left, 0.9);   -- defenders mostly survive, wounded
  v_tl := cf_traps_total(def.traps) - cf_traps_total(v_sim->'traps_left');
  UPDATE players SET traps = v_sim->'traps_left' WHERE id = def.id;

  IF c.victory THEN
    v_carry := round(GREATEST(cf_army_load(v_left, att.troop_tiers), 200) / 4 * (1 + cf_rstat(att.research, 'load') / 100));   -- each resource up to a quarter of carry
    v_safe := cf_vault_safe(def);         -- the Storehouse hides this much of each
    lf := LEAST(floor(GREATEST(def.food - v_safe, 0) * 0.15)::bigint, v_carry);
    lt := LEAST(floor(GREATEST(def.timber - v_safe, 0) * 0.15)::bigint, v_carry);
    ls := LEAST(floor(GREATEST(def.stone - v_safe, 0) * 0.15)::bigint, v_carry);
    lg := LEAST(floor(GREATEST(def.gold - v_safe, 0) * 0.15)::bigint, v_carry);
  END IF;

  UPDATE players SET infantry = cf_tq(v_own_left,'infantry'), cavalry = cf_tq(v_own_left,'cavalry'),
                     archers = cf_tq(v_own_left,'archers'), siege = cf_tq(v_own_left,'siege'),
                     pikemen = cf_tq(v_own_left,'pikemen'), mages = cf_tq(v_own_left,'mages'),
                     food = food - lf, timber = timber - lt, stone = stone - ls, gold = gold - lg,
                     honor = honor + CASE WHEN c.victory THEN 0 ELSE 60 END
   WHERE id = def.id;
  PERFORM cf_march_home(m, v_left);
  v_aw := cf_hospitalize(att.id, m.troops_json, v_left, 0.7);   -- most of the badly wounded are carried home
  UPDATE players SET food = food + lf, timber = timber + lt, stone = stone + ls, gold = gold + lg,
                     honor = honor + CASE WHEN c.victory THEN 120 ELSE 15 END
   WHERE id = att.id;
  PERFORM cf_sim_note(v_sim, v_ab, v_db, v_left, v_def_left, v_aw, v_dw);

  INSERT INTO battle_logs (realm_id, battle_type, attacker_id, attacker_name, attacker_alliance_id,
    defender_id, defender_name, defender_alliance_id, defender_kind, victory,
    attacker_power, defender_power, attacker_losses, defender_losses,
    loot_food, loot_timber, loot_stone, loot_gold, march_id)
  VALUES (m.realm_id, 'RAID', att.id, att.username, att.alliance_id,
    def.id, def.username, def.alliance_id, 'PLAYER', c.victory,
    round(v_atk), round(v_def), cf_unit_count(m.troops_json) - cf_unit_count(v_left), v_def_losses,
    lf, lt, ls, lg, m.id);
  UPDATE battle_logs SET counter_pct = round((v_edge - 1) * 100) WHERE march_id = m.id;
  UPDATE battle_logs SET attacker_wounded = v_aw, defender_wounded = v_dw, traps_lost = v_tl, trap_power = round(v_tp)
   WHERE march_id = m.id;

  IF def.alliance_id IS NOT NULL THEN
    PERFORM cf_system_message(def.alliance_id,
      left(format('%s was raided by %s and %s!', def.username, att.username,
                  CASE WHEN c.victory THEN 'fell' ELSE 'held the walls' END), 300));
  END IF;
END $function$
;

CREATE OR REPLACE FUNCTION cf_resolve_rally(p_rally uuid)
 RETURNS void
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO 'public'
AS $function$
DECLARE
  v_own jsonb; v_own_left jsonb;
  r rallies; p rally_participants; def players; node world_nodes; c record; v_tag text;
  v_siege bigint := 0; v_units bigint := 0; v_left_units bigint := 0;
  v_atk numeric; v_def numeric; v_def_left jsonb; v_def_losses bigint := 0; v_left jsonb;
  lf bigint := 0; lt bigint := 0; ls bigint := 0; lg bigint := 0; v_share numeric; v_carry bigint;
  sb record; v_sh_alliance uuid; v_def_alliance uuid; v_sh_id uuid; v_kind text;
  v_army jsonb := '{}'::jsonb; v_edge numeric := 1;
  v_aw bigint := 0; v_dw bigint := 0; v_tl bigint := 0; v_tp numeric := 0; v_safe bigint := 0;
  v_sim jsonb; v_ab jsonb; v_db jsonb; v_before jsonb; v_back jsonb; lead players; k text;
BEGIN
  SELECT * INTO r FROM rallies WHERE id = p_rally AND status = 'MARCHING' FOR UPDATE SKIP LOCKED;
  IF NOT FOUND THEN RETURN; END IF;
  UPDATE rallies SET status = 'RESOLVED' WHERE id = r.id;
  UPDATE marches SET status = 'COMPLETED', returns_at = now() WHERE rally_id = r.id AND status = 'MARCHING';
  SELECT tag INTO v_tag FROM alliances WHERE id = r.alliance_id;

  -- lock every castle involved in id order
  PERFORM 1 FROM players
   WHERE id IN (SELECT player_id FROM rally_participants WHERE rally_id = r.id)
      OR (r.target_type = 'KINGDOM' AND id::text = r.target_id)
   ORDER BY id FOR UPDATE;

  SELECT coalesce(sum(cf_tq(troops_json,'siege')), 0), coalesce(sum(cf_unit_count(troops_json)), 0)
    INTO v_siege, v_units FROM rally_participants WHERE rally_id = r.id;
  r.total_power := (SELECT coalesce(sum(power), 0) FROM rally_participants WHERE rally_id = r.id);
  FOR p IN SELECT * FROM rally_participants WHERE rally_id = r.id LOOP
    v_army := cf_add_troops(v_army, p.troops_json);
  END LOOP;
  v_atk := (r.total_power + v_siege * 12) * (1 + cf_tech_level(r.alliance_id, 'ATTACK') * 0.06);

  IF r.target_type = 'BASTION' THEN
    SELECT * INTO node FROM world_nodes WHERE id = r.target_id;
    v_def := coalesce(node.garrison_power, 1200);
    v_kind := 'BASTION';
  ELSIF r.target_type = 'STRONGHOLD' THEN
    SELECT alliance_id INTO v_sh_alliance FROM strongholds WHERE id::text = r.target_id;
    IF v_sh_alliance IS NULL OR v_sh_alliance = r.alliance_id OR cf_at_peace(r.alliance_id, v_sh_alliance) THEN
      FOR p IN SELECT * FROM rally_participants WHERE rally_id = r.id LOOP
        PERFORM cf_return_troops(p.player_id, p.troops_json);
      END LOOP;
      PERFORM cf_system_message(r.alliance_id,
        left(format('The rally on %s turned back: the stronghold has fallen or is now an ally.', r.target_name), 300));
      RETURN;
    END IF;
    v_edge := cf_counter_edge(v_army, cf_garrison_troops(r.target_id::uuid));
    v_atk := v_atk * v_edge;
    sb := cf_stronghold_battle(r.target_id::uuid, v_atk, left(format('[%s] War Rally', v_tag), 28));
    v_def := sb.d; v_def_alliance := sb.owner_alliance; v_kind := 'STRONGHOLD';
    v_sh_id := CASE WHEN sb.destroyed THEN NULL ELSE r.target_id::uuid END;
  ELSE
    SELECT * INTO def FROM players WHERE id::text = r.target_id;
    IF NOT FOUND OR (def.shield_until IS NOT NULL AND def.shield_until > now()) OR def.alliance_id = r.alliance_id
       OR cf_at_peace(r.alliance_id, def.alliance_id) THEN
      FOR p IN SELECT * FROM rally_participants WHERE rally_id = r.id LOOP
        PERFORM cf_return_troops(p.player_id, p.troops_json);
      END LOOP;
      PERFORM cf_system_message(r.alliance_id,
        left(format('The rally on %s turned back: the target was shielded or gone.', r.target_name), 300));
      RETURN;
    END IF;
    -- part 46: fought out round by round; the leader's bonuses lead the rally (+18% damage)
    SELECT * INTO lead FROM players WHERE id = r.leader_id;
    def := cf_trap_release(def);
    v_own := cf_player_troops(def);
    v_before := cf_add_troops(v_own, cf_embassy_troops(def.id));
    v_ab := cf_sim_buffs(lead, 'KINGDOM', true, false); v_db := cf_sim_buffs(def, 'KINGDOM', false, true);
    v_sim := cf_battle_sim(v_army,
      (SELECT jsonb_object_agg(kk, mm) FROM (
         SELECT kk, coalesce(sum(cf_tq(rp.troops_json, kk) * cf_tier_mult(cf_troop_tier(pl.troop_tiers, kk)))
                / NULLIF(sum(cf_tq(rp.troops_json, kk)), 0), 1) mm
           FROM rally_participants rp JOIN players pl ON pl.id = rp.player_id, unnest(cf_troop_keys()) kk
          WHERE rp.rally_id = r.id GROUP BY kk) q),
      v_ab, v_before, cf_tier_mults(def.troop_tiers), v_db, cf_wall_hp(def), def.traps, cf_trap_buff(def), hashtext(r.id::text));
    v_back := cf_sim_back(v_army, v_sim->'att_left', 0.30);
    v_atk := (v_sim->>'att_str')::numeric; v_def := (v_sim->>'def_str')::numeric; v_tp := (v_sim->>'trap_kills')::numeric;
    v_def_alliance := def.alliance_id; v_kind := 'PLAYER';
    v_edge := cf_counter_edge(v_army, v_before);   -- shown as army mix
  END IF;

  IF r.target_type = 'STRONGHOLD' THEN
    SELECT sb.victory AS victory, sb.att_loss AS att_loss, 0::numeric AS def_loss INTO c;
    v_def_losses := sb.def_losses;
    IF sb.destroyed THEN lg := 3000; END IF;   -- spoils of a fallen stronghold, shared out
  ELSIF v_sim IS NOT NULL THEN
    SELECT (v_sim->>'victory')::boolean AS victory, 1 - cf_unit_count(v_back)::numeric / GREATEST(v_units, 1) AS att_loss,
           0::numeric AS def_loss INTO c;
  ELSE
    c := cf_combat(v_atk, v_def);
  END IF;

  IF c.victory AND r.target_type <> 'STRONGHOLD' THEN
    IF r.target_type = 'BASTION' THEN
      -- rallies on bastions pay out 1.5x, shared between everyone who joined
      lf := round(node.reward_food * 1.5); lt := round(node.reward_timber * 1.5);
      ls := round(node.reward_stone * 1.5); lg := round(node.reward_gold * 1.5);
    ELSE
      v_carry := round(GREATEST(cf_army_load(coalesce(v_back, cf_scale_troops(v_army, 1 - c.att_loss)),
                                     (SELECT troop_tiers FROM players WHERE id = r.leader_id)), 200)::bigint / 4
                 * (1 + cf_rstat((SELECT research FROM players WHERE id = r.leader_id), 'load') / 100));
      v_safe := cf_vault_safe(def);
      lf := LEAST(floor(GREATEST(def.food - v_safe, 0) * 0.25)::bigint, v_carry);
      lt := LEAST(floor(GREATEST(def.timber - v_safe, 0) * 0.25)::bigint, v_carry);
      ls := LEAST(floor(GREATEST(def.stone - v_safe, 0) * 0.25)::bigint, v_carry);
      lg := LEAST(floor(GREATEST(def.gold - v_safe, 0) * 0.25)::bigint, v_carry);
    END IF;
  END IF;

  IF r.target_type = 'KINGDOM' THEN
    v_def_left := cf_sim_back(v_before, v_sim->'def_left', 0.35);
    v_def_losses := cf_unit_count(v_before) - cf_unit_count(v_def_left);
    v_own_left := cf_embassy_split(def.id, v_own, v_before, v_def_left);
    v_dw := cf_hospitalize(def.id, v_own, v_own_left, 0.9);
    v_tl := cf_traps_total(def.traps) - cf_traps_total(v_sim->'traps_left');
    UPDATE players SET traps = cf_traps_recovered(def, v_sim->'traps_left') WHERE id = def.id;
    UPDATE players SET infantry = cf_tq(v_own_left,'infantry'), cavalry = cf_tq(v_own_left,'cavalry'),
                       archers = cf_tq(v_own_left,'archers'), siege = cf_tq(v_own_left,'siege'),
                       pikemen = cf_tq(v_own_left,'pikemen'), mages = cf_tq(v_own_left,'mages'),
                       food = food - lf, timber = timber - lt, stone = stone - ls, gold = gold - lg,
                       honor = honor + CASE WHEN c.victory THEN 0 ELSE 100 END
     WHERE id = def.id;
  END IF;

  FOR p IN SELECT * FROM rally_participants WHERE rally_id = r.id LOOP
    IF v_sim IS NOT NULL THEN   -- each joiner keeps the same share of each troop type as the whole rally
      SELECT jsonb_object_agg(kk, floor(cf_tq(p.troops_json, kk) * cf_tq(v_back, kk)::numeric / GREATEST(cf_tq(v_army, kk), 1))::bigint)
        INTO v_left FROM unnest(cf_troop_keys()) kk;
    ELSE
      v_left := cf_scale_troops(p.troops_json, 1 - c.att_loss);
    END IF;
    v_left_units := v_left_units + cf_unit_count(v_left);
    v_share := p.power::numeric / GREATEST(r.total_power, 1);
    PERFORM cf_return_troops(p.player_id, v_left);
    v_aw := v_aw + cf_hospitalize(p.player_id, p.troops_json, v_left, CASE WHEN v_sim IS NOT NULL THEN 0.7 ELSE 0.5 END);
    UPDATE players SET food = food + floor(lf * v_share), timber = timber + floor(lt * v_share),
                       stone = stone + floor(ls * v_share), gold = gold + floor(lg * v_share),
                       honor = honor + CASE WHEN c.victory THEN 60 ELSE 10 END
     WHERE id = p.player_id;
  END LOOP;

  IF v_sim IS NOT NULL THEN PERFORM cf_sim_note(v_sim, v_ab, v_db, v_back, v_def_left, v_aw, v_dw); END IF;
  INSERT INTO battle_logs (realm_id, battle_type, attacker_id, attacker_name, attacker_alliance_id,
    defender_id, defender_name, defender_alliance_id, defender_kind, victory,
    attacker_power, defender_power, attacker_losses, defender_losses,
    loot_food, loot_timber, loot_stone, loot_gold, rally_id)
  VALUES (r.realm_id, 'RALLY', r.leader_id, left(format('[%s] War Rally', v_tag), 28), r.alliance_id,
    def.id, r.target_name, v_def_alliance, v_kind,
    c.victory, round(v_atk), round(v_def), v_units - v_left_units, v_def_losses, lf, lt, ls, lg, r.id);
  UPDATE battle_logs SET stronghold_id = v_sh_id WHERE rally_id = r.id AND v_sh_id IS NOT NULL;
  UPDATE battle_logs SET counter_pct = round((v_edge - 1) * 100) WHERE rally_id = r.id;
  UPDATE battle_logs SET attacker_wounded = v_aw, defender_wounded = v_dw, traps_lost = v_tl, trap_power = round(v_tp)
   WHERE rally_id = r.id;

  PERFORM cf_system_message(r.alliance_id, left(format('Rally %s against %s! Plunder: %s food, %s timber, %s stone, %s gold.',
    CASE WHEN c.victory THEN 'VICTORY' ELSE 'DEFEAT' END, r.target_name, lf, lt, ls, lg), 300));
  IF def.alliance_id IS NOT NULL THEN
    PERFORM cf_system_message(def.alliance_id, left(format('%s was hit by a [%s] rally and %s!',
      def.username, v_tag, CASE WHEN c.victory THEN 'fell' ELSE 'held the walls' END), 300));
  END IF;
END $function$
;

-- ===== 52f: armies march at their slowest unit (dispatch_march from part 51) =====

CREATE OR REPLACE FUNCTION dispatch_march(p_type text, p_target_type text, p_target_id text,
  p_troops jsonb, p_from_camp boolean DEFAULT false) RETURNS uuid
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE v_id uuid; me players; node world_nodes; res text; pct numeric;
BEGIN
  SELECT * INTO me FROM players WHERE id = auth.uid();
  IF FOUND AND cf_unit_count(p_troops) > cf_march_cap(me) THEN
    RAISE EXCEPTION 'A march holds at most % troops. Banner Command research raises it.', cf_march_cap(me);
  END IF;
  IF upper(p_type) = 'REINFORCE' AND p_target_type = 'KINGDOM' THEN
    DECLARE h players; BEGIN
      SELECT * INTO h FROM players WHERE id::text = p_target_id;
      IF FOUND AND cf_embassy_used(h.id) + cf_unit_count(p_troops) > cf_embassy_cap(h) THEN
        RAISE EXCEPTION 'Their castle has room for % more allied troops.', GREATEST(cf_embassy_cap(h) - cf_embassy_used(h.id), 0);
      END IF;
    END;
  END IF;
  PERFORM cf_set_extra_troops(p_troops);
  v_id := dispatch_march(p_type, p_target_type, p_target_id, cf_tq(p_troops,'infantry'), cf_tq(p_troops,'cavalry'),
                         cf_tq(p_troops,'archers'), cf_tq(p_troops,'siege'), p_from_camp);
  UPDATE marches SET troop_power = round(troop_power * cf_tier_factor(player_id, troops_json)
         * CASE WHEN p_type IN ('RAID','ATTACK') THEN cf_attack_bonus(player_id, target_type) ELSE 1 END) WHERE id = v_id;
  -- the slowest unit sets the pace (speed 120 = the old pace)
  UPDATE marches SET arrives_at = departed_at + (arrives_at - departed_at) * (120.0 / cf_army_speed(troops_json, me.troop_tiers))
   WHERE id = v_id;
  -- gathering research: the army reaches the site sooner
  IF upper(p_type) = 'GATHER' THEN
    SELECT * INTO node FROM world_nodes WHERE id = p_target_id;
    IF FOUND THEN
      res := CASE GREATEST(coalesce(node.reward_food, 0), coalesce(node.reward_timber, 0), coalesce(node.reward_stone, 0), coalesce(node.reward_gold, 0))
               WHEN coalesce(node.reward_gold, 0) THEN 'gold' WHEN coalesce(node.reward_stone, 0) THEN 'stone'
               WHEN coalesce(node.reward_timber, 0) THEN 'timber' ELSE 'food' END;
      pct := LEAST(cf_rstat(me.research, 'gather_' || res), 75);
      IF pct > 0 THEN
        UPDATE marches SET arrives_at = departed_at + (arrives_at - departed_at) * (1 - pct / 100) WHERE id = v_id;
      END IF;
    END IF;
  END IF;
  RETURN v_id;
END $$;

-- ===== 52g: promotion stops at Tier IV (promote_troops from part 50) =====

CREATE OR REPLACE FUNCTION promote_troops(p_troop text) RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE
  p players := cf_me_for_update();
  k text := lower(p_troop); b record; cur int; nxt int; blvl int; m int;
BEGIN
  IF NOT (k = ANY (cf_troop_keys())) THEN RAISE EXCEPTION 'Unknown troop type %', p_troop; END IF;
  b := cf_troop_base(upper(k));
  cur := cf_troop_tier(p.troop_tiers, k);
  IF k = 'pikemen' THEN RAISE EXCEPTION 'Pikemen have joined the Infantry.'; END IF;
  IF cur >= 4 THEN RAISE EXCEPTION 'Already at the highest tier.'; END IF;
  nxt := cur + 1;
  EXECUTE format('SELECT %I FROM players WHERE id = $1', lower(b.building) || '_level') INTO blvl USING p.id;
  IF blvl < cf_tier_unlock_level(nxt, k) THEN
    RAISE EXCEPTION 'Tier % needs your % at level %.', nxt, initcap(replace(lower(b.building), '_', ' ')), cf_tier_unlock_level(nxt, k);
  END IF;
  IF nxt BETWEEN 2 AND 4 AND NOT cf_tier_researched(p.research, k, nxt) THEN
    RAISE EXCEPTION 'Tier % % needs its drills researched in the Academy first.', nxt, initcap(k);
  END IF;
  m := 300 * nxt * nxt;
  IF p.food < b.food * m OR p.timber < b.timber * m OR p.stone < b.stone * m OR p.gold < b.gold * m THEN
    RAISE EXCEPTION 'Promoting to tier % needs % Food, % Timber, % Stone and % Gold.', nxt, b.food * m, b.timber * m, b.stone * m, b.gold * m;
  END IF;
  UPDATE players SET
    food = food - b.food * m, timber = timber - b.timber * m, stone = stone - b.stone * m, gold = gold - b.gold * m,
    troop_tiers = troop_tiers || jsonb_build_object(k, nxt),
    honor = honor + 25 * nxt
  WHERE id = p.id RETURNING * INTO p;
  RETURN p;
END $$;

-- ===== 52h: power from the new troop and trap stats (cf_power_trigger from part 50) =====

CREATE OR REPLACE FUNCTION cf_power_trigger() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
  NEW.power := NEW.keep_level * 450
    + (NEW.barracks_level + NEW.stables_level + NEW.archery_level + NEW.siege_level + NEW.alliance_hall_level
       + NEW.drill_level + NEW.academy_level + NEW.watchtower_level + NEW.hospital_level + NEW.wall_level + NEW.forge_level
       + NEW.storehouse_level) * 160
    + (NEW.farm_level + NEW.lumber_level + NEW.quarry_level + NEW.mint_level) * 110
    + cf_tiered_power(cf_player_troops(NEW), NEW.troop_tiers)
    + cf_traps_power(NEW.traps)
    + round(cf_gear_total(NEW.gear, 'power'))
    + NEW.honor
    + cf_research_power(NEW.research);
  RETURN NEW;
END $$;

-- ===== 52i: recount everyone's power with the new stats =====
UPDATE players SET power = power;
