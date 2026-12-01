-- Part 73: economy gaps from the backlog: typed speed-ups, Forge fusion timers, upkeep cuts, alliance help on the 2nd
-- builder queue. (Auto-unpack for research and training and the research help button are app-side; unpack_for already
-- takes any cost.)
-- Run after part 72.

-- ===== 73a: typed speed-ups =====
-- Build / research / train / heal speed-ups at 25% off the Gem price (5m 15, 15m 41, 60m 150, 8h 1,050).
-- Kept as {"BUILD:5": n, "RESEARCH:480": n, ...}; a timer uses its own kind first, then universal ones.
-- Trap building uses training speed-ups.
ALTER TABLE players ADD COLUMN IF NOT EXISTS typed_speedups jsonb NOT NULL DEFAULT '{}'::jsonb;

CREATE OR REPLACE FUNCTION cf_give_typed(p_id uuid, p_kind text, p_mins int, p_n int) RETURNS void
LANGUAGE sql SECURITY DEFINER SET search_path = public AS $$
  UPDATE players SET typed_speedups = typed_speedups || jsonb_build_object(upper(p_kind) || ':' || p_mins,
         coalesce((typed_speedups ->> (upper(p_kind) || ':' || p_mins))::int, 0) + p_n)
   WHERE id = p_id
$$;

-- Minutes of typed speed-ups spent between two states (for Daily Activity and Duel tracking).
CREATE OR REPLACE FUNCTION cf_typed_mins(p_old jsonb, p_new jsonb) RETURNS numeric
LANGUAGE sql IMMUTABLE AS $$
  SELECT coalesce(sum(GREATEST((o.value)::int - coalesce((p_new ->> o.key)::int, 0), 0) * split_part(o.key, ':', 2)::int), 0)
    FROM jsonb_each_text(coalesce(p_old, '{}'::jsonb)) o
$$;

-- Spend speed-ups on a timer with p_left seconds to go: that kind's own first (largest that fits, then the
-- smallest that covers the rest), then universal ones. Returns the seconds cut.
CREATE OR REPLACE FUNCTION cf_use_speedups(p_id uuid, p_left numeric, p_kind text) RETURNS int
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE p players; l numeric := GREATEST(p_left, 0); cut int := 0; ts jsonb; m int; pick int; k text;
BEGIN
  SELECT * INTO p FROM players WHERE id = p_id FOR UPDATE;
  ts := p.typed_speedups;
  IF p_kind IS NOT NULL THEN
    WHILE l > 0 LOOP
      pick := NULL;
      FOREACH m IN ARRAY ARRAY[480, 60, 15, 5] LOOP
        IF m * 60 <= l AND coalesce((ts ->> (p_kind || ':' || m))::int, 0) > 0 THEN pick := m; EXIT; END IF;
      END LOOP;
      IF pick IS NULL THEN
        FOREACH m IN ARRAY ARRAY[5, 15, 60, 480] LOOP
          IF coalesce((ts ->> (p_kind || ':' || m))::int, 0) > 0 THEN pick := m; EXIT; END IF;
        END LOOP;
      END IF;
      EXIT WHEN pick IS NULL;
      k := p_kind || ':' || pick;
      ts := ts || jsonb_build_object(k, (ts ->> k)::int - 1);
      l := l - pick * 60; cut := cut + pick * 60;
    END LOOP;
    IF ts IS DISTINCT FROM p.typed_speedups THEN UPDATE players SET typed_speedups = ts WHERE id = p_id; END IF;
  END IF;
  IF l > 0 THEN cut := cut + cf_use_speedups(p_id, l); END IF;
  RETURN cut;
END $$;
REVOKE ALL ON FUNCTION cf_give_typed(uuid, text, int, int), cf_use_speedups(uuid, numeric, text) FROM PUBLIC, anon, authenticated;

-- ===== 73b: Forge fusion timers =====
-- Fusing now takes time: 5 min per grade-2 material, 20 min per grade-3, 1 h per grade-4, 4 h per grade-5,
-- with the Forge cutting 2% a level (50% at Lv 25). One fusion at a time; collect it when it's done or speed it up.
ALTER TABLE players ADD COLUMN IF NOT EXISTS fuse_grade int, ADD COLUMN IF NOT EXISTS fuse_qty int NOT NULL DEFAULT 0,
  ADD COLUMN IF NOT EXISTS fuse_ends_at timestamptz;

CREATE OR REPLACE FUNCTION cf_fuse_secs(p players, p_out_grade int, p_n int) RETURNS int
LANGUAGE sql STABLE AS $$
  SELECT GREATEST(ceil(p_n * CASE p_out_grade WHEN 2 THEN 300 WHEN 3 THEN 1200 WHEN 4 THEN 3600 ELSE 14400 END
                       * (1 - LEAST(GREATEST(p.forge_level, 1) * 2, 50) / 100.0)), 1)::int
$$;

-- Hand over a finished fusion (no-op when none is done).
CREATE OR REPLACE FUNCTION cf_collect_fusion(p_id uuid) RETURNS boolean
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE p players;
BEGIN
  SELECT * INTO p FROM players WHERE id = p_id FOR UPDATE;
  IF p.fuse_grade IS NULL OR p.fuse_ends_at > now() THEN RETURN false; END IF;
  UPDATE players SET materials = materials || jsonb_build_object(p.fuse_grade::text, coalesce((materials ->> p.fuse_grade::text)::int, 0) + p.fuse_qty),
         fuse_grade = NULL, fuse_qty = 0, fuse_ends_at = NULL
   WHERE id = p.id;
  RETURN true;
END $$;
REVOKE ALL ON FUNCTION cf_collect_fusion(uuid) FROM PUBLIC, anon, authenticated;

CREATE OR REPLACE FUNCTION fuse_materials(p_grade int, p_times int DEFAULT 1) RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE p players := cf_me_for_update(); g int := coalesce(p_grade, 0); n int := GREATEST(coalesce(p_times, 1), 1); have int;
BEGIN
  IF g NOT BETWEEN 1 AND 4 THEN RAISE EXCEPTION 'Fuse grades 1 to 4 into the next one up.'; END IF;
  PERFORM cf_collect_fusion(p.id);
  SELECT * INTO p FROM players WHERE id = p.id;
  IF p.fuse_grade IS NOT NULL THEN RAISE EXCEPTION 'The Forge is already fusing (% left).', to_char(p.fuse_ends_at - now(), 'HH24:MI:SS'); END IF;
  have := coalesce((p.materials->>g::text)::int, 0);
  IF have < 4 * n THEN RAISE EXCEPTION 'You need % grade-% materials (you have %).', 4 * n, g, have; END IF;
  UPDATE players SET materials = materials || jsonb_build_object(g::text, have - 4 * n),
         fuse_grade = g + 1, fuse_qty = n, fuse_ends_at = now() + make_interval(secs => cf_fuse_secs(p, g + 1, n))
   WHERE id = p.id;
  PERFORM cf_emit(p.id, 'FORGE', n);
  PERFORM cf_duel_add(p.id, 'FUSE_' || (g + 1), n);
  SELECT * INTO p FROM players WHERE id = p.id;
  RETURN p;
END $$;

CREATE OR REPLACE FUNCTION complete_fusion(p_use_speedup boolean DEFAULT false) RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE p players := cf_me_for_update(); cut int;
BEGIN
  IF p.fuse_grade IS NULL THEN RAISE EXCEPTION 'The Forge isn''t fusing anything.'; END IF;
  IF p.fuse_ends_at > now() THEN
    IF NOT p_use_speedup THEN RAISE EXCEPTION 'Still fusing.'; END IF;
    cut := cf_use_speedups(p.id, extract(epoch FROM p.fuse_ends_at - now()));
    IF cut = 0 THEN RAISE EXCEPTION 'No speed-ups left. Hunt monsters and join rally bosses to earn more.'; END IF;
    UPDATE players SET fuse_ends_at = fuse_ends_at - make_interval(secs => cut) WHERE id = p.id;
  END IF;
  PERFORM cf_collect_fusion(p.id);
  SELECT * INTO p FROM players WHERE id = p.id;
  RETURN p;
END $$;
REVOKE ALL ON FUNCTION complete_fusion(boolean) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION complete_fusion(boolean) TO authenticated;

-- ===== 73c: upkeep cuts =====
-- Up to 50% off army upkeep: Lv 25 Farm 2%, Royal Stewards talent 0.5% a point (15% at 30), VIP 6-12 2% -> 10%,
-- a Ration Seal (Gem / Honor shop, 24 h) 10%, and 7% while your castle stands on your alliance's land.
ALTER TABLE players ADD COLUMN IF NOT EXISTS ration_until timestamptz;

CREATE OR REPLACE FUNCTION cf_upkeep_cut(p players) RETURNS numeric
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT LEAST(50, CASE WHEN p.farm_level >= 25 THEN 2 ELSE 0 END
    + LEAST(GREATEST(coalesce((p.talents ->> 'STEWARDS')::int, 0), 0), 30) * 0.5
    + (ARRAY[0, 0, 0, 0, 0, 2, 3, 4, 5, 6, 8, 10])[LEAST(GREATEST(cf_vip_level(p.vip_points), 1), 12)] * (cf_vip_level(p.vip_points) >= 1)::int
    + CASE WHEN p.ration_until > now() THEN 10 ELSE 0 END
    + CASE WHEN cf_in_own_turf(p) THEN 7 ELSE 0 END)::numeric
$$;

-- ===== 73d: alliance help on the 2nd builder queue =====
ALTER TABLE alliance_helps DROP CONSTRAINT IF EXISTS alliance_helps_kind_check;
ALTER TABLE alliance_helps ADD CONSTRAINT alliance_helps_kind_check CHECK (kind IN ('BUILD', 'BUILD2', 'RESEARCH'));

CREATE OR REPLACE FUNCTION request_alliance_help(p_kind text) RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE p players := cf_me_for_update(); k text := upper(coalesce(p_kind, '')); tgt text;
BEGIN
  IF p.alliance_id IS NULL THEN RAISE EXCEPTION 'Join an alliance to ask for help.'; END IF;
  IF k = 'BUILD' THEN
    IF p.build_key IS NULL OR p.build_ends_at <= now() THEN RAISE EXCEPTION 'Nothing is being built.'; END IF;
    tgt := p.build_key;
  ELSIF k = 'BUILD2' THEN
    IF p.build2_key IS NULL OR p.build2_ends_at <= now() THEN RAISE EXCEPTION 'Nothing is being built in the 2nd queue.'; END IF;
    tgt := p.build2_key;
  ELSIF k = 'RESEARCH' THEN
    IF p.research_key IS NULL OR p.research_ends_at <= now() THEN RAISE EXCEPTION 'No research under way.'; END IF;
    tgt := p.research_key;
  ELSE RAISE EXCEPTION 'Ask for help with BUILD, BUILD2 or RESEARCH.'; END IF;
  IF EXISTS (SELECT 1 FROM alliance_helps WHERE player_id = p.id AND kind = k AND target = tgt) THEN
    RAISE EXCEPTION 'You already asked for help with this.';
  END IF;
  DELETE FROM alliance_helps WHERE player_id = p.id AND kind = k;
  INSERT INTO alliance_helps (player_id, alliance_id, kind, target, max_helps)
  VALUES (p.id, p.alliance_id, k, tgt, cf_max_helps(p.embassy_level));
END $$;

CREATE OR REPLACE FUNCTION cf_apply_help(p_help uuid, p_helper uuid) RETURNS int
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE h alliance_helps; t players; left_s numeric; cut int;
BEGIN
  SELECT * INTO h FROM alliance_helps WHERE id = p_help FOR UPDATE;
  IF NOT FOUND OR h.player_id = p_helper OR p_helper = ANY (h.helpers) OR cardinality(h.helpers) >= h.max_helps THEN RETURN 0; END IF;
  SELECT * INTO t FROM players WHERE id = h.player_id FOR UPDATE;
  IF h.kind = 'BUILD' THEN
    IF t.build_key IS DISTINCT FROM h.target OR t.build_ends_at <= now() THEN RETURN 0; END IF;
    left_s := extract(epoch FROM t.build_ends_at - now());
  ELSIF h.kind = 'BUILD2' THEN   -- the 2nd builder queue (part 73)
    IF t.build2_key IS DISTINCT FROM h.target OR t.build2_ends_at <= now() THEN RETURN 0; END IF;
    left_s := extract(epoch FROM t.build2_ends_at - now());
  ELSE
    IF t.research_key IS DISTINCT FROM h.target OR t.research_ends_at <= now() THEN RETURN 0; END IF;
    left_s := extract(epoch FROM t.research_ends_at - now());
  END IF;
  cut := ceil(LEAST(GREATEST(60, left_s * 0.01) + cf_atech(t.id, 'BROTHERHOOD_HELPS'), left_s))::int;   -- + Brotherhood Helps (part 66)
  IF h.kind = 'BUILD' THEN UPDATE players SET build_ends_at = build_ends_at - make_interval(secs => cut) WHERE id = t.id;
  ELSIF h.kind = 'BUILD2' THEN UPDATE players SET build2_ends_at = build2_ends_at - make_interval(secs => cut) WHERE id = t.id;
  ELSE UPDATE players SET research_ends_at = research_ends_at - make_interval(secs => cut) WHERE id = t.id; END IF;
  UPDATE alliance_helps SET helpers = helpers || p_helper WHERE id = h.id;
  PERFORM cf_give_honor_coins(p_helper, 30);   -- 30 Honor Coins per help
  PERFORM cf_emit(p_helper, 'HELP', 1);
  RETURN cut;
END $$;

CREATE OR REPLACE FUNCTION alliance_help_list() RETURNS TABLE (
  id uuid, player_id uuid, player_name text, kind text, target text, helps int, max_helps int, helped_by_me boolean, ends_at timestamptz)
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT h.id, h.player_id, p.username, h.kind, h.target, cardinality(h.helpers), h.max_helps, auth.uid() = ANY (h.helpers),
         CASE h.kind WHEN 'BUILD' THEN p.build_ends_at WHEN 'BUILD2' THEN p.build2_ends_at ELSE p.research_ends_at END
    FROM alliance_helps h JOIN players p ON p.id = h.player_id
   WHERE h.alliance_id = (SELECT alliance_id FROM players WHERE id = auth.uid())
     AND CASE h.kind WHEN 'BUILD' THEN p.build_key = h.target AND p.build_ends_at > now()
                     WHEN 'BUILD2' THEN p.build2_key = h.target AND p.build2_ends_at > now()
                     ELSE p.research_key = h.target AND p.research_ends_at > now() END
   ORDER BY h.created_at
$$;

-- ===== 73e: timers spend their own typed speed-ups first =====
CREATE OR REPLACE FUNCTION complete_building_upgrade(p_use_speedup boolean DEFAULT false) RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE
  p players := cf_me_for_update();
  col text; cut int;
BEGIN
  IF p.build_key IS NULL THEN RAISE EXCEPTION 'No active construction.'; END IF;
  IF p.build_ends_at <= now() + make_interval(secs => cf_free_finish_secs(p)) THEN
    NULL;   -- done, or inside the free window
  ELSIF p_use_speedup THEN
    cut := cf_use_speedups(p.id, extract(epoch FROM p.build_ends_at - now()) - cf_free_finish_secs(p), 'BUILD');
    IF cut = 0 THEN RAISE EXCEPTION 'No speed-ups left. Hunt monsters and join rally bosses to earn more.'; END IF;
    UPDATE players SET build_ends_at = build_ends_at - make_interval(secs => cut) WHERE id = p.id RETURNING * INTO p;
    IF p.build_ends_at > now() + make_interval(secs => cf_free_finish_secs(p)) THEN RETURN p; END IF;
  ELSE
    RAISE EXCEPTION 'Construction is not finished yet.';
  END IF;
  col := lower(p.build_key) || '_level';
  EXECUTE format(
    'UPDATE players SET %1$I = LEAST(%1$I + 1, 25), build_key = NULL, build_ends_at = NULL WHERE id = $1 RETURNING *',
    col) INTO p USING p.id;
  DELETE FROM alliance_helps WHERE player_id = p.id AND kind = 'BUILD';
  RETURN p;
END $$;

CREATE OR REPLACE FUNCTION complete_build2(p_use_speedup boolean DEFAULT false) RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE p players := cf_me_for_update(); col text; cut int; k text; lv int;
BEGIN
  IF p.build2_key IS NULL THEN RAISE EXCEPTION 'The second queue is empty.'; END IF;
  IF p.build2_ends_at <= now() + make_interval(secs => cf_free_finish_secs(p)) THEN
    NULL;
  ELSIF p_use_speedup THEN
    cut := cf_use_speedups(p.id, extract(epoch FROM p.build2_ends_at - now()) - cf_free_finish_secs(p), 'BUILD');
    IF cut = 0 THEN RAISE EXCEPTION 'No speed-ups left. Hunt monsters and join rally bosses to earn more.'; END IF;
    UPDATE players SET build2_ends_at = build2_ends_at - make_interval(secs => cut) WHERE id = p.id RETURNING * INTO p;
    IF p.build2_ends_at > now() + make_interval(secs => cf_free_finish_secs(p)) THEN RETURN p; END IF;
  ELSE
    RAISE EXCEPTION 'Construction is not finished yet.';
  END IF;
  k := p.build2_key; col := lower(k) || '_level';
  EXECUTE format('UPDATE players SET %1$I = LEAST(%1$I + 1, 25), build2_key = NULL, build2_ends_at = NULL WHERE id = $1 RETURNING *', col)
    INTO p USING p.id;
  lv := (to_jsonb(p) ->> col)::int;
  UPDATE players SET honor = honor + floor((cf_bld_row(k, lv)).secs / 10) WHERE id = p.id RETURNING * INTO p;   -- same Lord XP as queue 1
  RETURN p;
END $$;

CREATE OR REPLACE FUNCTION complete_research(p_use_speedup boolean DEFAULT false) RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE p players := cf_me_for_update(); k text; cut int;
BEGIN
  IF p.research_key IS NULL THEN RAISE EXCEPTION 'No research under way.'; END IF;
  IF p.research_ends_at <= now() + interval '2 seconds' THEN
    NULL;
  ELSIF p_use_speedup THEN
    cut := cf_use_speedups(p.id, extract(epoch FROM p.research_ends_at - now()), 'RESEARCH');
    IF cut = 0 THEN RAISE EXCEPTION 'No speed-ups left. Hunt monsters and join rally bosses to earn more.'; END IF;
    UPDATE players SET research_ends_at = research_ends_at - make_interval(secs => cut) WHERE id = p.id RETURNING * INTO p;
    IF p.research_ends_at > now() + interval '2 seconds' THEN RETURN p; END IF;
  ELSIF p.research_ends_at > now() + interval '2 seconds' THEN
    RAISE EXCEPTION 'Research is not finished yet.';
  END IF;
  k := p.research_key;
  UPDATE players SET research = research || jsonb_build_object(k, coalesce((research->>k)::int, 0) + 1),
         research_key = NULL, research_ends_at = NULL, honor = honor + 10
   WHERE id = p.id RETURNING * INTO p;
  RETURN p;
END $$;

CREATE OR REPLACE FUNCTION complete_troop_training(p_use_speedup boolean DEFAULT false) RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE
  p players := cf_me_for_update(); cut int;
BEGIN
  IF p.train_key IS NULL THEN RAISE EXCEPTION 'No active training queue.'; END IF;
  IF p.train_ends_at <= now() + interval '2 seconds' THEN
    NULL;
  ELSIF p_use_speedup THEN
    cut := cf_use_speedups(p.id, extract(epoch FROM p.train_ends_at - now()), 'TRAIN');
    IF cut = 0 THEN RAISE EXCEPTION 'No speed-ups left. Hunt monsters and join rally bosses to earn more.'; END IF;
    UPDATE players SET train_ends_at = train_ends_at - make_interval(secs => cut) WHERE id = p.id RETURNING * INTO p;
    IF p.train_ends_at > now() + interval '2 seconds' THEN RETURN p; END IF;
  ELSIF p.train_ends_at > now() + interval '2 seconds' THEN
    RAISE EXCEPTION 'Training is not finished yet.';
  END IF;

  EXECUTE format(
    'UPDATE players SET %1$I = LEAST(%1$I + $2, 9999999), train_key = NULL, train_qty = NULL, train_ends_at = NULL WHERE id = $1 RETURNING *',
    lower(p.train_key)) INTO p USING p.id, p.train_qty;
  RETURN p;
END $$;

CREATE OR REPLACE FUNCTION complete_heal(p_use_speedup boolean DEFAULT false) RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE p players := cf_me_for_update(); cost int;
BEGIN
  IF p.heal_ends_at IS NULL THEN RAISE EXCEPTION 'Nobody is being healed.'; END IF;
  IF p.heal_ends_at > now() THEN
    IF NOT p_use_speedup THEN RAISE EXCEPTION 'Your troops are still healing.'; END IF;
    cost := cf_use_speedups(p.id, extract(epoch FROM p.heal_ends_at - now()), 'HEAL');
    IF cost = 0 THEN RAISE EXCEPTION 'No speed-ups left. Hunt monsters and join rally bosses to earn more.'; END IF;
    UPDATE players SET heal_ends_at = heal_ends_at - make_interval(secs => cost) WHERE id = p.id RETURNING * INTO p;
    IF p.heal_ends_at > now() THEN RETURN p; END IF;
  END IF;
  RETURN cf_heal_release(p);
END $$;

CREATE OR REPLACE FUNCTION complete_traps(p_use_speedup boolean DEFAULT false) RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE p players := cf_me_for_update(); cost int;
BEGIN
  IF p.trap_key IS NULL THEN RAISE EXCEPTION 'No traps are being built.'; END IF;
  IF p.trap_ends_at > now() THEN
    IF NOT p_use_speedup THEN RAISE EXCEPTION 'The traps are still being built.'; END IF;
    cost := cf_use_speedups(p.id, extract(epoch FROM p.trap_ends_at - now()), 'TRAIN');
    IF cost = 0 THEN RAISE EXCEPTION 'No speed-ups left. Hunt monsters and join rally bosses to earn more.'; END IF;
    UPDATE players SET trap_ends_at = trap_ends_at - make_interval(secs => cost) WHERE id = p.id RETURNING * INTO p;
    IF p.trap_ends_at > now() THEN RETURN p; END IF;
  END IF;
  RETURN cf_trap_release(p);
END $$;

CREATE OR REPLACE FUNCTION cf_act_track() RETURNS trigger
LANGUAGE plpgsql AS $$
DECLARE mins numeric; traps bigint := 0; k text;
BEGIN
  IF NEW.is_bot THEN RETURN NEW; END IF;
  IF (OLD.build_key IS NULL AND NEW.build_key IS NOT NULL) OR (OLD.build2_key IS NULL AND NEW.build2_key IS NOT NULL) THEN
    NEW.activity := cf_act_apply(NEW.activity, 'BUILD', 1, NEW.keep_level); NEW.lifetime := cf_life_add(NEW.lifetime, 'BUILD', 1);
  END IF;
  IF OLD.research_key IS NULL AND NEW.research_key IS NOT NULL THEN
    NEW.activity := cf_act_apply(NEW.activity, 'RESEARCH', 1, NEW.keep_level); NEW.lifetime := cf_life_add(NEW.lifetime, 'RESEARCH', 1);
  END IF;
  IF OLD.train_key IS NULL AND NEW.train_key IS NOT NULL THEN
    NEW.activity := cf_act_apply(NEW.activity, 'TRAIN', coalesce(NEW.train_qty, 0), NEW.keep_level);
    NEW.lifetime := cf_life_add(NEW.lifetime, 'TRAIN', coalesce(NEW.train_qty, 0));
  END IF;
  FOREACH k IN ARRAY cf_trap_keys() LOOP traps := traps + cf_trap_count(NEW.traps, k) - cf_trap_count(OLD.traps, k); END LOOP;
  IF traps > 0 THEN
    NEW.activity := cf_act_apply(NEW.activity, 'TRAPS', traps, NEW.keep_level); NEW.lifetime := cf_life_add(NEW.lifetime, 'TRAPS', traps);
  END IF;
  mins := GREATEST(OLD.speedup_5 - NEW.speedup_5, 0) * 5 + GREATEST(OLD.speedup_15 - NEW.speedup_15, 0) * 15 + GREATEST(OLD.speedups - NEW.speedups, 0) * 60
          + cf_typed_mins(OLD.typed_speedups, NEW.typed_speedups);   -- typed speed-ups (part 73)
  IF mins > 0 THEN
    IF NEW.build_ends_at < OLD.build_ends_at OR NEW.build2_ends_at < OLD.build2_ends_at THEN
      NEW.activity := cf_act_apply(NEW.activity, 'BUILD', 1, NEW.keep_level);
    ELSIF NEW.research_ends_at < OLD.research_ends_at THEN
      NEW.activity := cf_act_apply(NEW.activity, 'RESEARCH', 1, NEW.keep_level);
    END IF;
  END IF;
  RETURN NEW;
END $$;

CREATE OR REPLACE FUNCTION cf_duel_track() RETURNS trigger
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE mins numeric; k text; n bigint; healed jsonb;
BEGIN
  IF NEW.is_bot OR cf_duel_day() > 6 THEN RETURN NEW; END IF;
  -- building power gained (a construction finished)
  IF (OLD.build_key IS NOT NULL AND NEW.build_key IS NULL) OR (OLD.build2_key IS NOT NULL AND NEW.build2_key IS NULL) THEN
    PERFORM cf_duel_add(NEW.id, 'BLD_POWER', cf_bld_power_total(NEW) - cf_bld_power_total(OLD));
  END IF;
  IF NEW.research IS DISTINCT FROM OLD.research THEN
    PERFORM cf_duel_add(NEW.id, 'RES_POWER', cf_research_power(NEW.research) - cf_research_power(OLD.research));
  END IF;
  IF OLD.train_key IS NULL AND NEW.train_key IS NOT NULL THEN
    PERFORM cf_duel_add(NEW.id, 'TRAIN_' || LEAST(cf_troop_tier(coalesce(NEW.troop_tiers, '{}'), lower(NEW.train_key)), 4), coalesce(NEW.train_qty, 0));
  END IF;
  FOREACH k IN ARRAY cf_trap_keys() LOOP
    n := cf_trap_count(NEW.traps, k) - cf_trap_count(OLD.traps, k);
    IF n > 0 THEN PERFORM cf_duel_add(NEW.id, 'TRAP_' || (cf_trap_stats(k)).tier, n); END IF;
  END LOOP;
  mins := GREATEST(OLD.speedup_5 - NEW.speedup_5, 0) * 5 + GREATEST(OLD.speedup_15 - NEW.speedup_15, 0) * 15 + GREATEST(OLD.speedups - NEW.speedups, 0) * 60
          + cf_typed_mins(OLD.typed_speedups, NEW.typed_speedups);   -- typed speed-ups (part 73)
  IF mins > 0 THEN
    IF NEW.build_ends_at < OLD.build_ends_at OR NEW.build2_ends_at < OLD.build2_ends_at OR (OLD.build_key IS NOT NULL AND NEW.build_key IS NULL) THEN
      PERFORM cf_duel_add(NEW.id, 'SPEED_BUILD', mins);
    ELSIF NEW.research_ends_at < OLD.research_ends_at OR (OLD.research_key IS NOT NULL AND NEW.research_key IS NULL) THEN
      PERFORM cf_duel_add(NEW.id, 'SPEED_RESEARCH', mins);
    ELSIF NEW.train_ends_at < OLD.train_ends_at OR (OLD.train_key IS NOT NULL AND NEW.train_key IS NULL) THEN
      PERFORM cf_duel_add(NEW.id, 'SPEED_TRAIN', mins);
    END IF;
  END IF;
  -- healing finished: the troops that left the healing queue
  IF cf_unit_count(OLD.heal_troops) > 0 AND cf_unit_count(NEW.heal_troops) = 0 AND NEW.heal_ends_at IS NULL THEN
    healed := OLD.heal_troops;
    PERFORM cf_duel_by_tier(NEW.id, 'HEAL_', healed, NEW.troop_tiers);
  END IF;
  RETURN NEW;
END $$;

-- ===== 73f: shop: typed speed-ups and the Ration Seal =====
CREATE OR REPLACE FUNCTION cf_gem_price(p_item text) RETURNS int
LANGUAGE sql IMMUTABLE AS $$
  SELECT CASE upper(p_item)
    WHEN 'SHIELD_8H' THEN 500 WHEN 'SHIELD_24H' THEN 1200 WHEN 'SHIELD_3D' THEN 3000
    WHEN 'TELEPORT_RANDOM' THEN 400 WHEN 'TELEPORT_TERRITORY' THEN 800 WHEN 'TELEPORT_PRECISE' THEN 1500
    WHEN 'CLOAK_24H' THEN 600
    WHEN 'WAR_HORN_4H' THEN 300 WHEN 'WAR_HORN_12H' THEN 750 WHEN 'IRON_WARD_4H' THEN 300 WHEN 'IRON_WARD_12H' THEN 750
    WHEN 'MARCH_RECALL' THEN 150 WHEN 'RALLY_RECALL' THEN 1000
    WHEN 'SPEEDUP_5' THEN 20 WHEN 'SPEEDUP_15' THEN 55 WHEN 'SPEEDUP_60' THEN 200 WHEN 'SPEEDUP_8H' THEN 1400
    WHEN 'RATION_SEAL' THEN 300
    WHEN 'BUILDER_HAMMER' THEN 250 WHEN 'TALENT_RESET' THEN 1000
    ELSE CASE WHEN upper(p_item) ~ '^(BUILD|RESEARCH|TRAIN|HEAL)_SPEEDUP_(5|15|60|8H)$'   -- typed: 25% off
              THEN CASE split_part(upper(p_item), '_', 3) WHEN '5' THEN 15 WHEN '15' THEN 41 WHEN '60' THEN 150 ELSE 1050 END END END
$$;

CREATE OR REPLACE FUNCTION cf_honor_price(p_item text) RETURNS int
LANGUAGE sql IMMUTABLE AS $$
  SELECT CASE upper(p_item)
    WHEN 'SHIELD_8H' THEN 25000 WHEN 'SHIELD_24H' THEN 60000
    WHEN 'TELEPORT_RANDOM' THEN 20000 WHEN 'TELEPORT_TERRITORY' THEN 35000 WHEN 'TELEPORT_PRECISE' THEN 75000
    WHEN 'CLOAK_24H' THEN 30000 WHEN 'WAR_HORN_4H' THEN 15000 WHEN 'IRON_WARD_4H' THEN 15000
    WHEN 'MARCH_RECALL' THEN 8000 WHEN 'RALLY_RECALL' THEN 50000
    WHEN 'SPEEDUP_5' THEN 1500 WHEN 'SPEEDUP_15' THEN 4000 WHEN 'SPEEDUP_60' THEN 15000
    WHEN 'BUILDER_HAMMER' THEN 12000 WHEN 'RATION_SEAL' THEN 15000 WHEN 'TALENT_RESET' THEN 40000 END
$$;

CREATE OR REPLACE FUNCTION gem_shop_buy(p_item text, p_arg jsonb DEFAULT '{}'::jsonb, p_pay text DEFAULT 'GEMS') RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE me players := cf_me_for_update(); it text := upper(coalesce(p_item, '')); honor boolean := upper(coalesce(p_pay, 'GEMS')) = 'HONOR'; item boolean := upper(coalesce(p_pay, 'GEMS')) = 'ITEM';
        price int := CASE WHEN upper(coalesce(p_pay, 'GEMS')) = 'HONOR' THEN cf_honor_price(it) ELSE cf_gem_price(it) END; m marches; r rallies; rp rally_participants; hrs int;
BEGIN
  IF item THEN   -- using an item from rewards (part 69)
    IF coalesce((me.items->>it)::int, 0) < 1 THEN RAISE EXCEPTION 'You have no % item.', initcap(replace(it, '_', ' ')); END IF;
    price := 0;
  END IF;
  IF price IS NULL THEN RAISE EXCEPTION 'The % shop doesn''t sell %.', CASE WHEN honor THEN 'Alliance' ELSE 'Gem' END, p_item; END IF;
  IF honor AND me.honor_coins < price THEN RAISE EXCEPTION 'Not enough Honor Coins: this costs %.', to_char(price, 'FM999,999'); END IF;
  IF NOT honor AND me.gems < price THEN RAISE EXCEPTION 'Not enough Gems: this costs %.', to_char(price, 'FM999,999'); END IF;
  CASE
    WHEN it LIKE 'SHIELD_%' THEN
      PERFORM cf_apply_shield(me.id, CASE it WHEN 'SHIELD_8H' THEN 8 WHEN 'SHIELD_24H' THEN 24 ELSE 72 END);
    WHEN it LIKE 'TELEPORT_%' THEN
      PERFORM cf_teleport(me, substr(it, 10), (p_arg->>'x')::int, (p_arg->>'y')::int);
    WHEN it = 'CLOAK_24H' THEN
      UPDATE players SET cloak_until = GREATEST(coalesce(cloak_until, now()), now()) + interval '24 hours' WHERE id = me.id;
    WHEN it LIKE 'WAR_HORN_%' OR it LIKE 'IRON_WARD_%' THEN
      hrs := CASE WHEN it LIKE '%_4H' THEN 4 ELSE 12 END;
      IF it LIKE 'WAR_HORN_%' THEN
        IF me.horn_until > now() THEN RAISE EXCEPTION 'A War Horn is already sounding.'; END IF;
        UPDATE players SET horn_until = now() + make_interval(hours => hrs) WHERE id = me.id;
      ELSE
        IF me.ward_until > now() THEN RAISE EXCEPTION 'An Iron Ward is already up.'; END IF;
        UPDATE players SET ward_until = now() + make_interval(hours => hrs) WHERE id = me.id;
      END IF;
    WHEN it = 'MARCH_RECALL' THEN   -- cut 25% off the time left, out or back
      SELECT * INTO m FROM marches WHERE id = (p_arg->>'march_id')::uuid AND player_id = me.id AND rally_id IS NULL
         AND status IN ('MARCHING', 'RETURNING') FOR UPDATE;
      IF NOT FOUND THEN RAISE EXCEPTION 'Pick one of your own marches on the move (not a rally).'; END IF;
      IF m.status = 'MARCHING' THEN UPDATE marches SET arrives_at = arrives_at - (arrives_at - now()) * 0.25 WHERE id = m.id AND arrives_at > now();
      ELSE UPDATE marches SET returns_at = returns_at - (returns_at - now()) * 0.25 WHERE id = m.id AND returns_at > now(); END IF;
    WHEN it = 'RALLY_RECALL' THEN   -- call an outbound rally home before it strikes
      SELECT * INTO r FROM rallies WHERE id = (p_arg->>'rally_id')::uuid AND status = 'MARCHING' FOR UPDATE;
      IF NOT FOUND THEN RAISE EXCEPTION 'That rally is not on its way.'; END IF;
      IF r.leader_id <> me.id THEN RAISE EXCEPTION 'Only the rally leader can recall it.'; END IF;
      UPDATE rallies SET status = 'CANCELLED' WHERE id = r.id;
      UPDATE marches SET status = 'RECALLED', returns_at = now() WHERE rally_id = r.id AND status = 'MARCHING';
      FOR rp IN SELECT * FROM rally_participants WHERE rally_id = r.id LOOP PERFORM cf_return_troops(rp.player_id, rp.troops_json); END LOOP;
      PERFORM cf_system_message(r.alliance_id, format('%s called the rally home.', me.username));
    WHEN it ~ '^(BUILD|RESEARCH|TRAIN|HEAL)_SPEEDUP_' THEN   -- typed speed-ups (part 73)
      PERFORM cf_give_typed(me.id, split_part(it, '_', 1), CASE split_part(it, '_', 3) WHEN '8H' THEN 480 ELSE split_part(it, '_', 3)::int END, 1);
    WHEN it = 'RATION_SEAL' THEN   -- -10% upkeep for 24 h (part 73)
      UPDATE players SET ration_until = GREATEST(coalesce(ration_until, now()), now()) + interval '24 hours' WHERE id = me.id;
    WHEN it LIKE 'SPEEDUP_%' THEN
      PERFORM cf_give_speedups(me.id, CASE it WHEN 'SPEEDUP_5' THEN '{"5": 1}' WHEN 'SPEEDUP_15' THEN '{"15": 1}'
                                              WHEN 'SPEEDUP_60' THEN '{"60": 1}' ELSE '{"60": 8}' END::jsonb);
    WHEN it = 'BUILDER_HAMMER' THEN
      IF cf_vip_table(cf_vip_level(me.vip_points), 'builders') >= 1 THEN RAISE EXCEPTION 'VIP 6 already gives you a permanent second builder.'; END IF;
      UPDATE players SET hammer_until = GREATEST(coalesce(hammer_until, now()), now()) + interval '48 hours' WHERE id = me.id;
    WHEN it = 'TALENT_RESET' THEN
      IF cf_talents_spent(me.talents) = 0 THEN RAISE EXCEPTION 'No talents to reset.'; END IF;
      UPDATE players SET talents = '{}'::jsonb WHERE id = me.id;
  END CASE;
  IF item THEN UPDATE players SET items = items || jsonb_build_object(it, (items->>it)::int - 1) WHERE id = me.id;
  ELSIF honor THEN PERFORM cf_spend_honor(me.id, price); ELSE PERFORM cf_spend_gems(me.id, price); END IF;
  SELECT * INTO me FROM players WHERE id = me.id;
  RETURN me;
END $$;

CREATE OR REPLACE FUNCTION cf_stat_snapshot(p players, p_target text DEFAULT 'KINGDOM', p_rally boolean DEFAULT false, p_home boolean DEFAULT false)
RETURNS jsonb LANGUAGE plpgsql STABLE SECURITY DEFINER SET search_path = public AS $$
DECLARE
  r jsonb := coalesce(p.research, '{}'::jsonb); g jsonb := coalesce(p.gear_stats, '{}'::jsonb); t jsonb := coalesce(p.talents, '{}'::jsonb);
  b jsonb; res jsonb; c text; cap jsonb; tot jsonb := '{}'::jsonb; k text; atk0 numeric; turf numeric := 0; def0 numeric; hp0 numeric; heroes numeric := 0; hb jsonb;
BEGIN
  hb := cf_hero_bonus(p, p_home);   -- the leading heroes (part 58)
  turf := CASE WHEN p_home AND cf_in_own_turf(p) THEN cf_atech(p.id, 'TURF_SUPREMACY') ELSE 0 END;   -- part 67
  -- Lv 25 resource plots: Sawmill +1.5% ranged & siege DEF, Quarry +1.5% infantry & trap HP, Gold Mine +1.5% cavalry & mage ATK
  cap := jsonb_build_object(
    'def_archers', CASE WHEN p.lumber_level >= 25 THEN 1.5 ELSE 0 END, 'def_siege', CASE WHEN p.lumber_level >= 25 THEN 1.5 ELSE 0 END,
    'hp_infantry', CASE WHEN p.quarry_level >= 25 THEN 1.5 ELSE 0 END, 'trap_hp', CASE WHEN p.quarry_level >= 25 THEN 1.5 ELSE 0 END,
    'atk_cavalry', CASE WHEN p.mint_level >= 25 THEN 1.5 ELSE 0 END, 'atk_mages', CASE WHEN p.mint_level >= 25 THEN 1.5 ELSE 0 END);
  atk0 := cf_parts_sum(cf_atk_parts(p, p_target)) + cf_rstat(r, 'atk_global')
          + CASE WHEN p.frenzy_until > now() THEN 5 ELSE 0 END
          + CASE WHEN p.horn_until > now() THEN 10 ELSE 0 END + turf;   -- War Horn (part 61), Turf Supremacy (part 67)   -- War Frenzy (part 59)                      -- research, talents, gear, title, VIP, alliance
  def0 := cf_parts_sum(cf_def_parts(p)) + cf_rstat(r, 'def_global') + CASE WHEN p.ward_until > now() THEN 10 ELSE 0 END + turf;   -- Iron Ward, Turf Supremacy
  hp0  := cf_lord_level(p.honor) + CASE WHEN p_home THEN p.keep_level ELSE 0 END                    -- building passive: the Keep guards its own
          + cf_rstat(r, 'hp_global') + cf_gear_stat(g, 'hp_all') + cf_talent_pct(t, 'VITALITY') + heroes
          + cf_title_pct(p.id, 'hp') + turf + CASE WHEN p.starter_skin THEN 2 ELSE 0 END;   -- + starter castle skin (part 69)   -- royal titles (part 60), Turf Supremacy (part 67)
  b := jsonb_build_object('atk', atk0 + heroes, 'def', def0 + heroes, 'hp', hp0,
    'dealt', CASE WHEN p_rally THEN 18 ELSE 0 END + cf_rstat(r, 'dealt'),
    'red', cf_rstat(r, 'red') + coalesce((hb->>'red')::numeric, 0),   -- + Kaelor / Garrick (part 72)
    'flank', coalesce((hb->>'flank')::numeric, 0), 'vs_infantry', coalesce((hb->>'vs_infantry')::numeric, 0),
    'pierce', cf_rstat(r, 'pierce') + cf_gear_stat(g, 'lethality') + coalesce((hb->>'lethality')::numeric, 0),   -- + hero lethality (part 63)
    'charge', cf_rstat(r, 'charge'), 'breach', cf_rstat(r, 'breach'),
    'trap_hp', cf_rstat(r, 'trap_hp') + (cap->>'trap_hp')::numeric + coalesce((hb->>'trap_hp')::numeric, 0), 'hp_infantry', (cap->>'hp_infantry')::numeric, 'wall_buff', p.wall_level * 3,
    'hp_mages', cf_rstat(r, 'hp_mages'), 'pierce_mages', cf_rstat(r, 'pierce_mages') + coalesce((hb->>'pierce_mages')::numeric, 0), 'dealt_mages', cf_rstat(r, 'spell'), 'skill_names', coalesce(hb->'names', '[]'::jsonb));
  FOREACH k IN ARRAY cf_troop_keys() LOOP
    b := b || jsonb_build_object('atk_' || k, cf_rstat(r, 'atk_' || k) + cf_gear_stat(g, 'atk_' || k) + coalesce((cap->>('atk_' || k))::numeric, 0)
                                                + coalesce((hb->>('atk_' || k))::numeric, 0),
                                 'def_' || k, cf_rstat(r, 'def_' || k) + cf_gear_stat(g, 'def_' || k) + coalesce((cap->>('def_' || k))::numeric, 0)
                                                + coalesce((hb->>('def_' || k))::numeric, 0),
                                 'hp_' || k, coalesce((b->>('hp_' || k))::numeric, 0) + coalesce((hb->>('hp_' || k))::numeric, 0),
                                 'dealt_' || k, coalesce((b->>('dealt_' || k))::numeric, 0) + coalesce((hb->>('dealt_' || k))::numeric, 0),
                                 'skill_' || k, coalesce((hb->>('skill_' || k))::numeric, 0));
    tot := tot || jsonb_build_object('atk_' || k, atk0 + (b->>('atk_' || k))::numeric, 'def_' || k, def0 + (b->>('def_' || k))::numeric,
                                     'hp_' || k, hp0 + coalesce((b->>('hp_' || k))::numeric, 0));
  END LOOP;
  res := tot || jsonb_build_object(
    'battle', b,
    'build_speed', cf_research_bonus(p.id, 'MASONRY'),                                                -- research + Masons + gear + Academy passive + title
    'research_speed', cf_rstat(r, 'research_speed') + GREATEST(p.academy_level, 1)   -- Academy: +1% per level
                      + cf_talent_pct(t, 'SCHOLARS') + cf_gear_stat(g, 'research_speed') + cf_title_pct(p.id, 'research') + cf_atech(p.id, 'SHARED_BLUEPRINTS'),
    'train_speed', cf_research_bonus(p.id, 'DRILL_DOCTRINE'),                                         -- research + Drillmasters + gear + VIP
    'march_speed', cf_research_bonus(p.id, 'CARTOGRAPHY'),   -- includes hero march speed (part 72)                                            -- research + gear + VIP
    'march_cap', round((cf_march_base(p.keep_level) + cf_rstat(r, 'march_cap') + cf_talent_pct(t, 'MARSHAL') + coalesce((hb->>'march_cap')::numeric, 0) + cf_title_pct(p.id, 'march_cap'))
                 * (1 + cf_vip_pct(p.id, 'march_cap') / 100.0)),   -- VIP 11: +10%
    'rally_cap', round((cf_rally_base(p.alliance_hall_level) + cf_rstat(r, 'rally_cap')) * (1 + (cf_title_pct(p.id, 'rally_cap') + cf_atech(p.id, 'COALITION_PHALANX')) / 100.0)),
    'reinforce_cap', cf_embassy_cap(p), 'helps', cf_max_helps(p.embassy_level), 'hero_slots', cf_hero_slots(p.keep_level),
    'watch', p.watchtower_level, 'upkeep', -cf_upkeep_cut(p),   -- every upkeep cut (part 73)
    'free_finish', cf_free_finish_secs(p),
    'trap_cap', cf_player_trap_cap(p), 'wall_hp', cf_wall_hp(p),
    'gather_food', cf_rstat(r, 'gather_food') + cf_talent_pct(t, 'STEWARDS') + cf_gear_stat(g, 'gather_speed') + coalesce((hb->>'gather_food')::numeric, 0) + cf_title_pct(p.id, 'gather'),
    'gather_timber', cf_rstat(r, 'gather_timber') + cf_talent_pct(t, 'STEWARDS') + cf_gear_stat(g, 'gather_speed') + coalesce((hb->>'gather_timber')::numeric, 0) + cf_title_pct(p.id, 'gather'),
    'gather_stone', cf_rstat(r, 'gather_stone') + cf_talent_pct(t, 'STEWARDS') + cf_gear_stat(g, 'gather_speed') + coalesce((hb->>'gather_stone')::numeric, 0) + cf_title_pct(p.id, 'gather'),
    'gather_gold', cf_rstat(r, 'gather_gold') + cf_talent_pct(t, 'STEWARDS') + cf_gear_stat(g, 'gather_speed') + coalesce((hb->>'gather_gold')::numeric, 0) + cf_title_pct(p.id, 'gather'),
    'production', cf_rstat(r, 'food_yield') + cf_talent_pct(t, 'STEWARDS'),
    'trap_atk', cf_gear_stat(g, 'trap_atk') + coalesce((hb->>'trap_atk')::numeric, 0),
    'lethality', cf_rstat(r, 'pierce') + cf_gear_stat(g, 'lethality') + coalesce((hb->>'lethality')::numeric, 0),
    'beds', cf_player_beds(p), 'lord_level', cf_lord_level(p.honor), 'heroes', cf_heroes_power(p.id), 'frenzy', p.frenzy_until > now(), 'title', cf_title_of(p.id), 'in_turf', cf_in_own_turf(p), 'rally_speed', cf_atech(p.id, 'WARHORN_ASSEMBLY'), 'vip', cf_vip_level(p.vip_points), 'march_slots', cf_march_slots_of(p), 'builder2', cf_has_builder2(p), 'hero_bonus', hb, 'gear_power', cf_gear_stat(g, 'power'));
  -- master stat ceilings (part 65)
  FOREACH k IN ARRAY cf_troop_keys() LOOP
    FOREACH c IN ARRAY ARRAY['atk', 'def', 'hp'] LOOP
      res := res || jsonb_build_object(c || '_' || k, LEAST((res->>(c || '_' || k))::numeric, cf_cap(c)));
    END LOOP;
  END LOOP;
  b := res->'battle';
  b := b || jsonb_build_object('red', LEAST((b->>'red')::numeric, cf_cap('red')),
                               'pierce', LEAST((b->>'pierce')::numeric, cf_cap('pierce')),
                               'pierce_mages', LEAST((b->>'pierce_mages')::numeric, cf_cap('pierce_mages') - LEAST((b->>'pierce')::numeric, cf_cap('pierce'))));
  RETURN res || jsonb_build_object('battle', b,
    'research_speed', LEAST((res->>'research_speed')::numeric, cf_cap('research_speed')),
    'march_cap', LEAST((res->>'march_cap')::numeric, cf_cap('march_cap')),
    'rally_cap', LEAST((res->>'rally_cap')::numeric, cf_cap('rally_cap')),
    'lethality', LEAST((res->>'lethality')::numeric, cf_cap('pierce')),
    'caps', jsonb_build_object('atk', cf_cap('atk'), 'def', cf_cap('def'), 'hp', cf_cap('hp'), 'red', cf_cap('red'),
      'march_cap', cf_cap('march_cap'), 'rally_cap', cf_cap('rally_cap'), 'march_slots', cf_cap('march_slots')));
END $$;
