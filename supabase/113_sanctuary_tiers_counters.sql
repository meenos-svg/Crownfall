-- ===== 113: the Royal Sanctuary keeps tiers, and one counter wheel everywhere =====
--   * The Royal Sanctuary (part 59) now remembers each fallen troop's tier, so revived troops come back at their own
--     tier (they used to return at your current tier). Today's pool counts as your current tier.
--   * cf_counter_bonus, used for the "army mix" % in reports and for the power-based fights (campaign, strongholds,
--     landmarks), now uses the battle engine's counters (part 108), the same numbers the Training Hall shows.
-- Safe to run again.

ALTER TABLE players ADD COLUMN IF NOT EXISTS sanctuary_stacks jsonb NOT NULL DEFAULT '{}'::jsonb;

CREATE OR REPLACE FUNCTION cf_tg_troop_stacks() RETURNS trigger
LANGUAGE plpgsql AS $$
DECLARE k text; cnt bigint; tot bigint; j jsonb; fix jsonb := '{}'::jsonb; stacks_changed boolean; ws jsonb;
BEGIN
  NEW.troop_stacks := coalesce(NEW.troop_stacks, '{}'::jsonb);
  -- the hospital and sanctuary hold plain per-type counts
  NEW.wounded := coalesce(NEW.wounded, '{}'::jsonb) - '_t';
  NEW.heal_troops := coalesce(NEW.heal_troops, '{}'::jsonb) - '_t';
  NEW.sanctuary := coalesce(NEW.sanctuary, '{}'::jsonb) - '_t';
  stacks_changed := TG_OP = 'UPDATE' AND NEW.troop_stacks IS DISTINCT FROM OLD.troop_stacks;
  j := to_jsonb(NEW);
  FOREACH k IN ARRAY cf_stack_keys() LOOP
    cnt := GREATEST(coalesce((j ->> k)::bigint, 0), 0);
    tot := cf_stack_total(NEW.troop_stacks, k);
    IF stacks_changed THEN
      IF cnt <> tot THEN fix := fix || jsonb_build_object(k, tot); END IF;
    ELSIF cnt > tot THEN
      NEW.troop_stacks := cf_stack_add(NEW.troop_stacks, k, cf_troop_tier(NEW.troop_tiers, k), cnt - tot);
    ELSIF cnt < tot THEN
      NEW.troop_stacks := cf_stack_take(NEW.troop_stacks, k, tot - cnt, true);
    END IF;
  END LOOP;
  -- wounded: start_heal moves the highest tiers from the wards to the healing group
  ws := cf_stacks_fit(NEW.wounded_stacks, NEW.wounded, NEW.troop_tiers);
  IF TG_OP = 'UPDATE' AND NEW.heal_stacks IS NOT DISTINCT FROM OLD.heal_stacks
     AND cf_unit_count(NEW.heal_troops) > cf_unit_count(OLD.heal_troops) THEN
    NEW.heal_stacks := cf_stack_merge(NEW.heal_stacks, cf_stack_minus(NEW.wounded_stacks, ws));
  END IF;
  NEW.wounded_stacks := ws;
  NEW.heal_stacks := cf_stacks_fit(NEW.heal_stacks, NEW.heal_troops, NEW.troop_tiers);
  NEW.sanctuary_stacks := cf_stacks_fit(NEW.sanctuary_stacks, NEW.sanctuary, NEW.troop_tiers);   -- part 113
  IF fix <> '{}'::jsonb THEN NEW := jsonb_populate_record(NEW, fix); END IF;
  RETURN NEW;
END $$;

UPDATE players SET sanctuary_stacks = cf_stacks_fit('{}'::jsonb, sanctuary, troop_tiers)
 WHERE sanctuary <> '{}'::jsonb AND sanctuary_stacks = '{}'::jsonb;

-- Into the Sanctuary, with tiers when the caller gives them ("_t"); a pool past its 7 days starts afresh.
CREATE OR REPLACE FUNCTION cf_sanctuary_add(p_id uuid, p_troops jsonb) RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE pl players; fresh boolean; base jsonb; bstk jsonb; add jsonb;
BEGIN
  IF cf_unit_count(p_troops) <= 0 THEN RETURN; END IF;
  SELECT * INTO pl FROM players WHERE id = p_id;
  IF NOT FOUND THEN RETURN; END IF;
  fresh := pl.sanctuary_until IS NULL OR pl.sanctuary_until < now();
  base := CASE WHEN fresh THEN '{}'::jsonb ELSE pl.sanctuary END;
  bstk := CASE WHEN fresh THEN '{}'::jsonb ELSE cf_stacks_fit(pl.sanctuary_stacks, pl.sanctuary, pl.troop_tiers) END;
  add := p_troops - '_t';
  UPDATE players SET sanctuary = cf_add_troops(base, add) - '_t',
         sanctuary_size = cf_unit_count(cf_add_troops(base, add)),
         sanctuary_stacks = cf_stack_merge(bstk, cf_t_of(p_troops, pl.troop_tiers)),
         sanctuary_until = now() + interval '7 days'
   WHERE id = p_id;
END $$;

DO $patch$
DECLARE d text; n text; o oid; i int; f text;
  reps text[][] := ARRAY[
    -- Citadel garrison losses
    ['cf_citadel_casualties',
     'PERFORM cf_sanctuary_add(p_id, cf_scale_troops(lost, 0.15));',
     'PERFORM cf_sanctuary_add(p_id, cf_with_t(cf_scale_troops(lost, 0.15), cf_wound_split(cf_scale_troops(lost, 0.15), p_before, p_after,
                                (SELECT troop_tiers FROM players WHERE id = p_id))));   -- part 113'],
    -- reviving: the same share of each tier, back to its own tier
    ['revive_sanctuary',
     'take := cf_scale_troops(me.sanctuary, n::numeric / pool);',
     'take := cf_scale_troops(me.sanctuary, n::numeric / pool);
  take := cf_with_t(take, cf_stacks_fit(cf_stack_scale(cf_stacks_fit(me.sanctuary_stacks, me.sanctuary, me.troop_tiers), n::numeric / pool), take, me.troop_tiers));   -- part 113'],
    ['revive_sanctuary',
     'UPDATE players SET sanctuary = cf_sub_troops(sanctuary, take),',
     'UPDATE players SET sanctuary = cf_sub_troops(sanctuary, take),
         sanctuary_stacks = cf_stack_minus(cf_stacks_fit(sanctuary_stacks, sanctuary, troop_tiers), take -> ''_t''),']
  ];
BEGIN
  FOR i IN 1..array_length(reps, 1) LOOP
    f := reps[i][1];
    SELECT p.oid INTO STRICT o FROM pg_proc p WHERE p.proname = f AND p.pronamespace = 'public'::regnamespace;
    d := pg_get_functiondef(o);
    CONTINUE WHEN position('part 113' IN d) > 0 AND f <> 'revive_sanctuary';
    CONTINUE WHEN f = 'revive_sanctuary' AND position(reps[i][3] IN d) > 0;
    n := replace(d, reps[i][2], reps[i][3]);
    IF n = d THEN RAISE EXCEPTION 'part 113: no match in % for: %', f, left(reps[i][2], 80); END IF;
    EXECUTE n;
  END LOOP;
END $patch$;

-- Overflow from a castle fight goes in with the tiers that fell.
DO $patch$
DECLARE d text; n text;
BEGIN
  d := pg_get_functiondef('cf_sanctuary_overflow'::regproc);
  IF position('part 113' IN d) > 0 THEN RETURN; END IF;
  n := regexp_replace(d, 'UPDATE players SET sanctuary = cf_add_troops\(CASE.*?WHERE id = p_player;',
         'PERFORM cf_sanctuary_add(p_player, cf_with_t(add, cf_wound_split(add, p_before, p_after, pl.troop_tiers)));   -- part 113');
  IF n = d THEN RAISE EXCEPTION 'part 113: sanctuary overflow did not match'; END IF;
  EXECUTE n;
END $patch$;

-- One counter wheel: the battle engine's (cf_bq_counter, part 108), with Ranged's extra 15% focus on Cavalry and Mages.
CREATE OR REPLACE FUNCTION cf_counter_bonus(x text, y text) RETURNS numeric
LANGUAGE sql IMMUTABLE AS $$
  SELECT round((cf_bq_counter(x, y) * CASE WHEN x = 'archers' AND y IN ('cavalry', 'mages') THEN 1.15 ELSE 1.0 END)::numeric, 4)
$$;
