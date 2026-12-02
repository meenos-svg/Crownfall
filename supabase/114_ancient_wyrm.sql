-- ===== 114: the Ancient Wyrm (weekend world boss), part 1 of 3: the fight =====
-- Every Friday at 20:00 New York time an Ancient Wyrm rises from the Black Soil beside the Sovereign Citadel, one in
-- each realm. It stays 24 hours. Anyone can march on it and alliances can rally it.
--   * Three phases by its health: SCALES (over 2/3: ranged bounce off, x0.5; siege cracks scales, x1.2),
--     WINGS (1/3 to 2/3: no cavalry flank charge; its breath scorches your front line every round; ranged x1.2 at
--     the wings), FURY (under 1/3: it hits 60% harder but mages tear through it, x1.5).
--   * A strike lasts up to 10 rounds. The Wyrm always hits your front stack, so meat shields work as in castle fights.
--     Its blows grow with the size of the strike, so a small march and a huge rally lose about the same share.
--   * Nobody dies: everyone it strikes down goes to the hospital, and what doesn't fit goes to the Royal Sanctuary.
--   * Damage earns Wyrm Scales at once (spent in the Wyrm shop, part 115) and counts for the realm's leaderboard.
--   * Slain: the next one is a level higher; escaped: a level lower.
-- Part 115 adds the rewards (rank chests, everyone chest, Wyrmslayer title and frame, the Scales shop); part 116 the app.
-- Safe to run again.

CREATE TABLE IF NOT EXISTS wyrms (
  id                uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  realm_id          text NOT NULL REFERENCES realms(id),
  name              text NOT NULL,
  level             int  NOT NULL DEFAULT 1 CHECK (level BETWEEN 1 AND 20),
  max_hp            bigint NOT NULL CHECK (max_hp > 0),
  hp                bigint NOT NULL CHECK (hp >= 0),
  phase             int  NOT NULL DEFAULT 1 CHECK (phase BETWEEN 1 AND 3),
  map_x             int  NOT NULL,                 -- map squares (14 march units each)
  map_y             int  NOT NULL,
  status            text NOT NULL DEFAULT 'ALIVE' CHECK (status IN ('ALIVE', 'SLAIN', 'ESCAPED')),
  rises_at          timestamptz NOT NULL DEFAULT now(),
  leaves_at         timestamptz NOT NULL DEFAULT now() + interval '24 hours',
  ended_at          timestamptz,
  slain_by          uuid REFERENCES players(id) ON DELETE SET NULL,
  slain_by_name     text,
  slain_by_alliance uuid REFERENCES alliances(id) ON DELETE SET NULL,
  rewarded          boolean NOT NULL DEFAULT false
);
CREATE UNIQUE INDEX IF NOT EXISTS idx_one_live_wyrm ON wyrms (realm_id) WHERE status = 'ALIVE';
CREATE UNIQUE INDEX IF NOT EXISTS idx_wyrm_window ON wyrms (realm_id, rises_at);

CREATE TABLE IF NOT EXISTS wyrm_damage (
  wyrm_id     uuid NOT NULL REFERENCES wyrms(id) ON DELETE CASCADE,
  player_id   uuid NOT NULL REFERENCES players(id) ON DELETE CASCADE,
  alliance_id uuid REFERENCES alliances(id) ON DELETE SET NULL,
  damage      bigint NOT NULL DEFAULT 0,
  hits        int    NOT NULL DEFAULT 0,
  scales      bigint NOT NULL DEFAULT 0,
  last_hit_at timestamptz NOT NULL DEFAULT now(),
  PRIMARY KEY (wyrm_id, player_id)
);
CREATE INDEX IF NOT EXISTS idx_wyrm_damage_rank ON wyrm_damage (wyrm_id, damage DESC);

ALTER TABLE players ADD COLUMN IF NOT EXISTS wyrm_scales bigint NOT NULL DEFAULT 0;

ALTER TABLE wyrms ENABLE ROW LEVEL SECURITY;
ALTER TABLE wyrm_damage ENABLE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS "read wyrms" ON wyrms;
DROP POLICY IF EXISTS "read wyrm damage" ON wyrm_damage;
CREATE POLICY "read wyrms" ON wyrms FOR SELECT TO authenticated USING (true);
CREATE POLICY "read wyrm damage" ON wyrm_damage FOR SELECT TO authenticated USING (true);
GRANT SELECT ON wyrms, wyrm_damage TO authenticated;

-- marches and rallies can target the Wyrm
ALTER TABLE marches DROP CONSTRAINT IF EXISTS marches_target_type_check;
ALTER TABLE marches ADD CONSTRAINT marches_target_type_check CHECK (target_type = ANY (ARRAY['KINGDOM', 'BASTION', 'RESOURCE',
  'STRONGHOLD', 'TILE', 'CAMP', 'LANDMARK', 'DRAGON', 'MONSTER', 'BOSS', 'RTILE', 'BANNER', 'WYRM']));
ALTER TABLE rallies DROP CONSTRAINT IF EXISTS rallies_target_type_check;
ALTER TABLE rallies ADD CONSTRAINT rallies_target_type_check CHECK (target_type = ANY (ARRAY['KINGDOM', 'BASTION', 'STRONGHOLD',
  'DRAGON', 'BOSS', 'LANDMARK', 'WYRM']));

-- ---------- numbers (all tunable here)

-- The weekly window: Friday 20:00 New York time, for 24 hours (the current one if it's on, else the next).
CREATE OR REPLACE FUNCTION cf_wyrm_window(p_at timestamptz, OUT starts timestamptz, OUT ends timestamptz)
LANGUAGE plpgsql STABLE AS $$
DECLARE loc timestamp := p_at AT TIME ZONE 'America/New_York'; fri timestamp;
BEGIN
  fri := date_trunc('week', loc) + interval '4 days 20 hours';      -- weeks start Monday
  IF loc >= fri + interval '24 hours' THEN fri := fri + interval '7 days'; END IF;
  starts := fri AT TIME ZONE 'America/New_York';
  ends := (fri + interval '24 hours') AT TIME ZONE 'America/New_York';
END $$;

CREATE OR REPLACE FUNCTION cf_wyrm_max_hp(p_level int) RETURNS bigint
LANGUAGE sql IMMUTABLE AS $$ SELECT round(300000000 * power(1.5, LEAST(GREATEST(p_level, 1), 20) - 1))::bigint $$;

-- Raw damage of one Wyrm blow (before your troops' defence) against a 200,000-troop strike, per round; it scales with
-- the size of the strike.
CREATE OR REPLACE FUNCTION cf_wyrm_atk(p_level int) RETURNS float8
LANGUAGE sql IMMUTABLE AS $$ SELECT 1500000 * power(1.25, LEAST(GREATEST(p_level, 1), 20) - 1) $$;

-- The Wyrm's armour (like a troop's DEF).
CREATE OR REPLACE FUNCTION cf_wyrm_def() RETURNS float8 LANGUAGE sql IMMUTABLE AS $$ SELECT 150::float8 $$;

-- Scales earned by one strike's damage.
CREATE OR REPLACE FUNCTION cf_wyrm_scales(p_dmg bigint) RETURNS bigint
LANGUAGE sql IMMUTABLE AS $$ SELECT CASE WHEN coalesce(p_dmg, 0) <= 0 THEN 0 ELSE 10 + p_dmg / 20000 END $$;

-- Phase by health: 1 SCALES, 2 WINGS, 3 FURY.
CREATE OR REPLACE FUNCTION cf_wyrm_phase(p_hp bigint, p_max bigint) RETURNS int
LANGUAGE sql IMMUTABLE AS $$ SELECT CASE WHEN p_hp * 3 > p_max * 2 THEN 1 WHEN p_hp * 3 > p_max THEN 2 ELSE 3 END $$;

-- How hard a troop type hits the Wyrm in a phase.
CREATE OR REPLACE FUNCTION cf_wyrm_mod(k text, p_phase int) RETURNS float8
LANGUAGE sql IMMUTABLE AS $$
  SELECT CASE p_phase
    WHEN 1 THEN CASE k WHEN 'archers' THEN 0.5 WHEN 'siege' THEN 1.2 ELSE 1.0 END
    WHEN 2 THEN CASE k WHEN 'archers' THEN 1.2 WHEN 'cavalry' THEN 0.85 ELSE 1.0 END
    ELSE CASE k WHEN 'mages' THEN 1.5 ELSE 1.0 END END
$$;

-- ---------- the fight

-- One strike: up to 10 rounds of an army (with "_t" tiers) against the Wyrm. Returns damage, survivors and the story.
CREATE OR REPLACE FUNCTION cf_wyrm_fight(p_army jsonb, p_buff jsonb, p_hp bigint, p_max bigint, p_level int)
RETURNS jsonb LANGUAGE plpgsql IMMUTABLE AS $$
DECLARE
  ord text[] := cf_bq_order(); stk jsonb := cf_t_of(p_army, '{}'::jsonb);
  kk_ text[] := array_fill(''::text, ARRAY[24]); tier int[] := array_fill(1, ARRAY[24]);
  cnt float8[] := array_fill(0::float8, ARRAY[24]); alive float8[]; carry float8[] := array_fill(0::float8, ARRAY[24]);
  ea float8[] := array_fill(1::float8, ARRAY[24]); ed float8[] := array_fill(0::float8, ARRAY[24]);
  dm float8[] := array_fill(1::float8, ARRAY[24]); eh float8[] := array_fill(1::float8, ARRAY[24]);
  pc float8[] := array_fill(1::float8, ARRAY[24]); dealt_by float8[] := array_fill(0::float8, ARRAY[24]);
  soaked float8[] := array_fill(0::float8, ARRAY[24]); pd float8[];
  i int; ti int; t int; k text; ts record; h record; rnd int; ph int; ph0 int; front int; fought int := 0;
  thresh float8; tot float8 := 0; hp float8 := p_hp; eff float8; cad float8; dx float8; pierce float8; base float8; dmg float8;
  rdmg float8; w float8; red float8; lost float8; d2 float8; rounds jsonb := '[]'::jsonb; ev jsonb; arch float8; mage float8;
  total_dealt float8 := 0; breath float8 := 0; absorbed float8;
BEGIN
  red := coalesce((p_buff->>'red')::float8, 0);
  FOR ti IN 1..6 LOOP
    k := ord[ti];
    FOR t IN 1..4 LOOP
      i := (ti - 1) * 4 + t;
      kk_[i] := k; tier[i] := t; cnt[i] := cf_stack_get(stk, k, t);
      CONTINUE WHEN cnt[i] <= 0;
      ts := cf_troop_stat_at(k, t::numeric);
      pc[i] := 1 + t;
      ea[i] := GREATEST(1, ts.a * (1 + (coalesce((p_buff->>'atk')::float8, 0) + coalesce((p_buff->>('atk_' || k))::float8, 0)) / 100));
      ed[i] := GREATEST(0, ts.d);
      dm[i] := GREATEST(0.1, 1 + (coalesce((p_buff->>'def')::float8, 0) + coalesce((p_buff->>('def_' || k))::float8, 0)) / 100);
      eh[i] := GREATEST(1, ts.h * (1 + (coalesce((p_buff->>'hp')::float8, 0) + coalesce((p_buff->>('hp_' || k))::float8, 0)) / 100));
      tot := tot + cnt[i];
    END LOOP;
  END LOOP;
  alive := cnt;
  thresh := GREATEST(250, ceil(tot * 0.01));
  ph0 := cf_wyrm_phase(p_hp, p_max);

  FOR rnd IN 1..10 LOOP
    EXIT WHEN hp <= 0 OR cf_fsum(alive) <= 0;
    fought := rnd;
    ph := cf_wyrm_phase(hp::bigint, p_max);
    ev := '[]'::jsonb; rdmg := 0; arch := 0; mage := 0;
    -- your army strikes
    FOR i IN 1..24 LOOP
      CONTINUE WHEN alive[i] <= 0;
      k := kk_[i];
      cad := CASE WHEN k = 'siege' THEN CASE WHEN rnd % 2 = 1 THEN 2.0 ELSE 0.0 END ELSE 1.0 END;
      CONTINUE WHEN cad = 0;
      eff := power(alive[i], 0.95) * 1.5849;
      pierce := coalesce((p_buff->>'pierce')::float8, 0) + coalesce((p_buff->>('pierce_' || k))::float8, 0);
      dx := coalesce((p_buff->>'dealt')::float8, 0) + coalesce((p_buff->>('dealt_' || k))::float8, 0)
            + CASE WHEN rnd % 4 = 0 THEN coalesce((p_buff->>('skill_' || k))::float8, 0) ELSE 0 END
            + CASE WHEN k = 'cavalry' AND rnd <= 3 AND ph <> 2 THEN 10 + coalesce((p_buff->>'charge')::float8, 0) ELSE 0 END;
      base := eff * ea[i] * cad * 0.12 * GREATEST(0, 1 + dx / 100) * pc[i] * cf_wyrm_mod(k, ph);
      dmg := base * 100 / (100 + cf_wyrm_def() * CASE WHEN k = 'mages' THEN 0.60 ELSE 1.0 END * GREATEST(0, 1 - pierce / 100));
      dealt_by[i] := dealt_by[i] + dmg; rdmg := rdmg + dmg;
      IF k = 'archers' THEN arch := arch + dmg; END IF;
      IF k = 'mages' THEN mage := mage + dmg; END IF;
    END LOOP;
    rdmg := LEAST(rdmg, hp);
    hp := hp - rdmg; total_dealt := total_dealt + rdmg;
    IF ph = 1 AND arch > 0 THEN ev := ev || jsonb_build_object('k', 'scales', 'dmg', round(arch)); END IF;
    IF ph = 3 AND mage > 0 THEN ev := ev || jsonb_build_object('k', 'melt', 'dmg', round(mage)); END IF;

    -- the Wyrm strikes back (if it still stands): a blow at your front stack, plus its breath in the WINGS phase
    absorbed := 0;
    IF hp > 0 THEN
      pd := array_fill(0::float8, ARRAY[24]);
      front := cf_bq_front(alive, 1, 24, thresh);
      IF front > 0 THEN
        -- its blows grow with the army in front of it: every strike costs about the same share of the troops sent
        w := cf_wyrm_atk(p_level) * (tot / 200000.0) * CASE WHEN ph = 3 THEN 1.6 ELSE 1.0 END * GREATEST(0, 1 - red / 100);
        h := cf_bq_hit(pd, alive, eh, carry, cnt, thresh, front, 24, w * cf_bq_mit(ed, dm, front, 1, 0), ed, dm, 1, 0);
        pd := h.pd_out; absorbed := absorbed + h.absorbed; soaked[front] := soaked[front] + h.absorbed;
        IF ph = 2 THEN
          front := cf_bq_front(alive, 1, 24, thresh);
          h := cf_bq_hit(pd, alive, eh, carry, cnt, thresh, front, 24, w * 0.5 * cf_bq_mit(ed, dm, front, 1, 0), ed, dm, 1, 0);
          pd := h.pd_out; absorbed := absorbed + h.absorbed; soaked[front] := soaked[front] + h.absorbed;
          breath := breath + w * 0.5;
          ev := ev || jsonb_build_object('k', 'breath', 'dmg', round(w * 0.5));
        END IF;
        IF ph = 3 THEN ev := ev || jsonb_build_object('k', 'fury', 'dmg', round(w)); END IF;
        IF absorbed > 0 THEN ev := ev || jsonb_build_object('k', 'shield', 's', 'att', 'soaked', round(absorbed)); END IF;
        FOR i IN 1..24 LOOP
          CONTINUE WHEN alive[i] <= 0;
          d2 := pd[i] + carry[i];
          lost := LEAST(alive[i], floor(d2 / eh[i]));
          carry[i] := d2 - lost * eh[i];
          alive[i] := alive[i] - lost;
          IF alive[i] <= 0 THEN alive[i] := 0; carry[i] := 0; END IF;
        END LOOP;
      END IF;
    END IF;
    IF cf_wyrm_phase(hp::bigint, p_max) <> ph AND hp > 0 THEN
      ev := ev || jsonb_build_object('k', 'phase', 'to', cf_wyrm_phase(hp::bigint, p_max));
    END IF;
    IF hp <= 0 THEN ev := ev || jsonb_build_object('k', 'slain'); END IF;
    rounds := rounds || jsonb_build_object('r', rnd, 'dmg', round(rdmg), 'hp', round(hp), 'phase', ph,
      'aa', cf_fsum(alive), 'al', (SELECT coalesce(jsonb_agg(alive[g]::bigint ORDER BY g), '[]'::jsonb) FROM generate_series(1, 24) g WHERE cnt[g] > 0),
      'ev', ev);
  END LOOP;

  RETURN jsonb_build_object(
    'damage', round(total_dealt)::bigint, 'hp_before', p_hp, 'hp_after', round(hp)::bigint, 'max_hp', p_max,
    'phase_start', ph0, 'phase_end', cf_wyrm_phase(round(hp)::bigint, p_max), 'rounds_fought', fought, 'rounds', rounds,
    'slain', hp <= 0, 'thresh', thresh, 'breath', round(breath),
    'att_left', (SELECT jsonb_object_agg(o.ok, (SELECT sum(alive[g])::bigint FROM generate_series((o.on_ - 1) * 4 + 1, o.on_ * 4) g))
                   FROM unnest(ord) WITH ORDINALITY o(ok, on_))
                || cf_bq_left_t(alive || array_fill(0::float8, ARRAY[24]), cnt || array_fill(0::float8, ARRAY[24]), tier || array_fill(1, ARRAY[24]),
                                kk_ || array_fill(''::text, ARRAY[24]), 0, true),
    'stacks', (SELECT coalesce(jsonb_agg(jsonb_build_object('s', 'att', 'k', kk_[g], 't', tier[g], 'start', cnt[g]::bigint,
                 'dead', (cnt[g] - alive[g])::bigint, 'left', alive[g]::bigint, 'kills', 0, 'soaked', round(soaked[g])::bigint,
                 'dealt', round(dealt_by[g])::bigint, 'taken', 0) ORDER BY g), '[]'::jsonb)
                 FROM generate_series(1, 24) g WHERE cnt[g] > 0));
END $$;

-- Everyone the Wyrm struck down goes to the hospital; what doesn't fit goes to the Royal Sanctuary. Nobody dies.
CREATE OR REPLACE FUNCTION cf_wyrm_wound(p_player uuid, p_before jsonb, p_after jsonb) RETURNS bigint
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE total bigint; adm bigint; rest jsonb; tiers jsonb;
BEGIN
  total := cf_unit_count(p_before) - cf_unit_count(p_after);
  IF total <= 0 THEN RETURN 0; END IF;
  adm := cf_hospitalize(p_player, p_before, p_after, 1.0);
  IF total > adm THEN
    SELECT troop_tiers INTO tiers FROM players WHERE id = p_player;
    rest := cf_scale_troops(cf_sub_troops(p_before, p_after), (total - adm)::numeric / total);
    PERFORM cf_sanctuary_add(p_player, cf_with_t(rest, cf_wound_split(rest, p_before, p_after, tiers)));
  END IF;
  RETURN total;
END $$;

-- Where the Wyrm lies.
CREATE OR REPLACE FUNCTION cf_wyrm_target(p_src players, p_id text, OUT x int, OUT y int, OUT tname text, OUT hp bigint)
LANGUAGE plpgsql STABLE SECURITY DEFINER SET search_path = public AS $$
DECLARE w wyrms;
BEGIN
  SELECT * INTO w FROM wyrms WHERE id::text = p_id;
  IF NOT FOUND OR w.status <> 'ALIVE' THEN RAISE EXCEPTION 'The Ancient Wyrm has gone back beneath the Black Soil.'; END IF;
  IF w.realm_id <> p_src.home_realm_id THEN RAISE EXCEPTION '% is in another realm. Set up a camp there first.', w.name; END IF;
  x := w.map_x * 14 + 7; y := w.map_y * 14 + 7; tname := w.name; hp := w.hp;
END $$;

-- After the Wyrm falls or leaves (part 115 pays the rewards here).
CREATE OR REPLACE FUNCTION cf_wyrm_finish(p_wyrm uuid) RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
BEGIN
  UPDATE wyrms SET rewarded = true WHERE id = p_wyrm;
END $$;

-- One strike (a march, or a whole rally). p_parts: [{player_id, troops, power}]. Returns the damage dealt.
CREATE OR REPLACE FUNCTION cf_strike_wyrm(p_wyrm uuid, p_leader uuid, p_alliance uuid, p_realm text, p_parts jsonb,
  p_is_rally boolean, p_march uuid, p_rally uuid, p_label text) RETURNS bigint
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE
  w wyrms; part jsonb; army jsonb := '{}'::jsonb; v_power numeric := 0; lead players; buf jsonb; f jsonb; v_dmg bigint;
  v_left jsonb; pleft jsonb; v_pid uuid; v_pdmg bigint; v_sc bigint; v_ally uuid; v_units bigint := 0; v_lost bigint := 0;
  v_slain boolean := false; v_hp bigint;
BEGIN
  SELECT * INTO w FROM wyrms WHERE id = p_wyrm FOR UPDATE;
  IF w.id IS NULL OR w.status <> 'ALIVE' THEN
    FOR part IN SELECT * FROM jsonb_array_elements(p_parts) LOOP
      IF p_march IS NOT NULL THEN PERFORM cf_march_home(m, part->'troops') FROM marches m WHERE m.id = p_march;
      ELSE PERFORM cf_return_troops((part->>'player_id')::uuid, part->'troops'); END IF;
    END LOOP;
    IF p_alliance IS NOT NULL AND p_is_rally THEN
      PERFORM cf_system_message(p_alliance, 'The rally reached the Black Soil, but the Ancient Wyrm had already gone.');
    END IF;
    RETURN 0;
  END IF;

  FOR part IN SELECT * FROM jsonb_array_elements(p_parts) LOOP
    army := cf_add_troops(army, part->'troops');
    v_power := v_power + (part->>'power')::numeric;
  END LOOP;
  SELECT * INTO lead FROM players WHERE id = p_leader;
  buf := cf_sim_buffs(lead, 'KINGDOM', p_is_rally, false);
  f := cf_wyrm_fight(army, buf, w.hp, w.max_hp, w.level);
  v_dmg := (f->>'damage')::bigint;
  v_left := f->'att_left';
  v_hp := GREATEST(w.hp - v_dmg, 0);

  FOR part IN SELECT * FROM jsonb_array_elements(p_parts) LOOP
    v_pid := (part->>'player_id')::uuid;
    pleft := cf_share_left(cf_with_t(part->'troops', cf_t_of(part->'troops', (SELECT troop_tiers FROM players WHERE id = v_pid))), army, v_left);
    v_units := v_units + cf_unit_count(part->'troops');
    v_lost := v_lost + cf_wyrm_wound(v_pid, part->'troops', pleft);
    IF p_march IS NOT NULL THEN PERFORM cf_march_home(m, pleft) FROM marches m WHERE m.id = p_march;
    ELSE PERFORM cf_return_troops(v_pid, pleft); END IF;
    v_pdmg := floor(v_dmg * (part->>'power')::numeric / GREATEST(v_power, 1));
    v_sc := cf_wyrm_scales(v_pdmg);
    SELECT alliance_id INTO v_ally FROM players WHERE id = v_pid;
    INSERT INTO wyrm_damage (wyrm_id, player_id, alliance_id, damage, hits, scales)
    VALUES (w.id, v_pid, v_ally, v_pdmg, 1, v_sc)
    ON CONFLICT (wyrm_id, player_id) DO UPDATE
      SET damage = wyrm_damage.damage + EXCLUDED.damage, hits = wyrm_damage.hits + 1, scales = wyrm_damage.scales + EXCLUDED.scales,
          alliance_id = EXCLUDED.alliance_id, last_hit_at = now();
    UPDATE players SET wyrm_scales = wyrm_scales + v_sc, honor = honor + 20 + LEAST(v_pdmg / 500, 300) WHERE id = v_pid;
  END LOOP;

  UPDATE wyrms SET hp = v_hp, phase = cf_wyrm_phase(v_hp, max_hp) WHERE id = w.id;
  IF v_hp <= 0 THEN
    v_slain := true;
    UPDATE wyrms SET status = 'SLAIN', ended_at = now(), slain_by = p_leader, slain_by_name = left(p_label, 48),
                     slain_by_alliance = p_alliance WHERE id = w.id;
    PERFORM cf_system_message(a, format('%s has been SLAIN by %s! The Black Soil falls quiet.', w.name, p_label), 'RALLY')
      FROM (SELECT DISTINCT alliance_id AS a FROM wyrm_damage WHERE wyrm_id = w.id AND alliance_id IS NOT NULL) x;
    PERFORM cf_wyrm_finish(w.id);
  ELSIF cf_wyrm_phase(v_hp, w.max_hp) <> w.phase AND p_alliance IS NOT NULL THEN
    PERFORM cf_system_message(p_alliance, format('%s enters its %s phase!', w.name,
      CASE cf_wyrm_phase(v_hp, w.max_hp) WHEN 2 THEN 'WINGS (no flank charges, fire breath on your front line)'
                                         ELSE 'FURY (hits 60% harder, but mages tear through it)' END));
  END IF;

  -- the report: the battle_logs trigger (part 41/46) picks the story up from cf.battle_sim
  PERFORM set_config('cf.battle_sim', (f || jsonb_build_object('att_buff', buf, 'victory', v_slain, 'att_hosp', v_lost, 'att_slight', 0,
    'wyrm', jsonb_build_object('id', w.id, 'name', w.name, 'level', w.level, 'hp_before', w.hp, 'hp_after', v_hp, 'max_hp', w.max_hp),
    'back_att', v_left - '_t'))::text, true);
  INSERT INTO battle_logs (realm_id, battle_type, attacker_id, attacker_name, attacker_alliance_id,
    defender_name, defender_kind, victory, attacker_power, defender_power, attacker_losses, defender_losses,
    attacker_wounded, march_id, rally_id)
  VALUES (p_realm, CASE WHEN p_is_rally THEN 'RALLY' ELSE 'RAID' END, p_leader, left(p_label, 28), p_alliance,
    w.name, 'WYRM', v_slain, round(v_power), w.hp, v_lost, v_dmg, v_lost, p_march, p_rally);
  RETURN v_dmg;
END $$;

CREATE OR REPLACE FUNCTION cf_resolve_wyrm_march(p_march uuid) RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE m marches; att players;
BEGIN
  SELECT * INTO m FROM marches WHERE id = p_march AND status = 'MARCHING' FOR UPDATE SKIP LOCKED;
  IF NOT FOUND THEN RETURN; END IF;
  UPDATE marches SET status = 'COMPLETED', returns_at = now() WHERE id = m.id;
  SELECT * INTO att FROM players WHERE id = m.player_id FOR UPDATE;
  PERFORM cf_strike_wyrm(m.target_id::uuid, att.id, att.alliance_id, m.realm_id,
    jsonb_build_array(jsonb_build_object('player_id', att.id, 'troops', m.troops_json, 'power', m.troop_power)),
    false, m.id, NULL, att.username);
END $$;

CREATE OR REPLACE FUNCTION cf_resolve_wyrm_rally(p_rally uuid) RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE r rallies; v_parts jsonb; v_tag text; v_dmg bigint;
BEGIN
  SELECT * INTO r FROM rallies WHERE id = p_rally AND status = 'MARCHING' FOR UPDATE SKIP LOCKED;
  IF NOT FOUND THEN RETURN; END IF;
  UPDATE rallies SET status = 'RESOLVED' WHERE id = r.id;
  UPDATE marches SET status = 'COMPLETED', returns_at = now() WHERE rally_id = r.id AND status = 'MARCHING';
  PERFORM 1 FROM players WHERE id IN (SELECT player_id FROM rally_participants WHERE rally_id = r.id) ORDER BY id FOR UPDATE;
  SELECT tag INTO v_tag FROM alliances WHERE id = r.alliance_id;
  SELECT coalesce(jsonb_agg(jsonb_build_object('player_id', player_id, 'troops', troops_json, 'power', power)), '[]'::jsonb)
    INTO v_parts FROM rally_participants WHERE rally_id = r.id;
  v_dmg := cf_strike_wyrm(r.target_id::uuid, r.leader_id, r.alliance_id, r.realm_id, v_parts, true, NULL, r.id,
    format('[%s] War Rally', v_tag));
  IF v_dmg > 0 THEN
    PERFORM cf_system_message(r.alliance_id, format('The rally struck %s for %s damage!', r.target_name, v_dmg));
  END IF;
END $$;

-- ---------- rising and leaving

CREATE OR REPLACE FUNCTION cf_spawn_wyrm(p_realm text, p_level int, p_rises timestamptz, p_leaves timestamptz) RETURNS uuid
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE v_id uuid; v_name text; v_lvl int := LEAST(GREATEST(p_level, 1), 20); cx int; cy int; a uuid;
BEGIN
  -- in the Black Soil, just north of the Citadel
  SELECT map_x, map_y - 10 INTO cx, cy FROM landmarks WHERE realm_id = p_realm AND kind = 'CITADEL' LIMIT 1;
  cx := coalesce(cx, 151); cy := coalesce(cy, 141);
  v_name := (ARRAY['Vorthalax the Ancient', 'Nyx''zareth, Eater of Kings', 'Umbracoil the Old Wyrm', 'Kaelzhar Deepscale'])
            [1 + floor(random() * 4)::int];
  INSERT INTO wyrms (realm_id, name, level, max_hp, hp, map_x, map_y, rises_at, leaves_at)
  VALUES (p_realm, v_name, v_lvl, cf_wyrm_max_hp(v_lvl), cf_wyrm_max_hp(v_lvl), cx, cy, p_rises, p_leaves)
  ON CONFLICT DO NOTHING
  RETURNING id INTO v_id;
  IF v_id IS NULL THEN RETURN NULL; END IF;
  FOR a IN SELECT DISTINCT alliance_id FROM players
            WHERE home_realm_id = p_realm AND alliance_id IS NOT NULL AND NOT is_bot LOOP
    PERFORM cf_system_message(a, format('THE ANCIENT WYRM RISES! %s (level %s) has broken out of the Black Soil beside the Citadel. 24 hours to bring it down!',
      v_name, v_lvl), 'RALLY');
  END LOOP;
  RETURN v_id;
END $$;

CREATE OR REPLACE FUNCTION cf_wyrm_tick() RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE w wyrms; rl realms; last wyrms; win record; a uuid;
BEGIN
  FOR w IN SELECT * FROM wyrms WHERE status = 'ALIVE' AND leaves_at <= now() FOR UPDATE SKIP LOCKED LOOP
    UPDATE wyrms SET status = 'ESCAPED', ended_at = now() WHERE id = w.id;
    FOR a IN SELECT DISTINCT alliance_id FROM wyrm_damage WHERE wyrm_id = w.id AND alliance_id IS NOT NULL LOOP
      PERFORM cf_system_message(a, format('%s sank back beneath the Black Soil with %s%% of its health left.', w.name,
        round(w.hp * 100.0 / w.max_hp)));
    END LOOP;
    PERFORM cf_wyrm_finish(w.id);
  END LOOP;

  win := cf_wyrm_window(now());
  IF now() < win.starts THEN RETURN; END IF;   -- not Friday night yet
  FOR rl IN SELECT * FROM realms LOOP
    CONTINUE WHEN EXISTS (SELECT 1 FROM wyrms WHERE realm_id = rl.id AND rises_at = win.starts);
    SELECT * INTO last FROM wyrms WHERE realm_id = rl.id ORDER BY rises_at DESC LIMIT 1;
    PERFORM cf_spawn_wyrm(rl.id, CASE WHEN last.id IS NULL THEN 1
                                      ELSE last.level + CASE WHEN last.status = 'SLAIN' THEN 1 ELSE -1 END END,
                          now(), win.ends);
  END LOOP;
END $$;

-- ---------- what the app reads

-- The Wyrm of my realm now (or the last one and when the next rises), with the leaderboards and my standing.
CREATE OR REPLACE FUNCTION my_wyrm() RETURNS jsonb
LANGUAGE plpgsql STABLE SECURITY DEFINER SET search_path = public AS $$
DECLARE me players; w wyrms; win record; mine wyrm_damage; my_rank int;
BEGIN
  SELECT * INTO me FROM players WHERE id = auth.uid();
  IF NOT FOUND THEN RAISE EXCEPTION 'Not signed in'; END IF;
  win := cf_wyrm_window(now());
  SELECT * INTO w FROM wyrms WHERE realm_id = me.home_realm_id ORDER BY rises_at DESC LIMIT 1;
  IF w.id IS NOT NULL THEN
    SELECT * INTO mine FROM wyrm_damage WHERE wyrm_id = w.id AND player_id = me.id;
    IF mine.player_id IS NOT NULL THEN
      SELECT count(*) + 1 INTO my_rank FROM wyrm_damage WHERE wyrm_id = w.id AND damage > mine.damage;
    END IF;
  END IF;
  RETURN jsonb_build_object(
    'next_rise', CASE WHEN w.status = 'ALIVE' THEN NULL ELSE CASE WHEN now() < win.starts THEN win.starts ELSE win.starts + interval '7 days' END END,
    'scales', me.wyrm_scales,
    'wyrm', CASE WHEN w.id IS NULL THEN NULL ELSE jsonb_build_object('id', w.id, 'name', w.name, 'level', w.level, 'hp', w.hp,
      'max_hp', w.max_hp, 'phase', w.phase, 'status', w.status, 'rises_at', w.rises_at, 'leaves_at', w.leaves_at,
      'ended_at', w.ended_at, 'x', w.map_x * 14 + 7, 'y', w.map_y * 14 + 7, 'slain_by', w.slain_by_name) END,
    'mine', CASE WHEN mine.player_id IS NULL THEN NULL ELSE jsonb_build_object('damage', mine.damage, 'hits', mine.hits,
      'scales', mine.scales, 'rank', my_rank) END,
    'top_players', (SELECT coalesce(jsonb_agg(x ORDER BY (x->>'damage')::bigint DESC), '[]'::jsonb) FROM (
        SELECT jsonb_build_object('name', p.username, 'tag', al.tag, 'damage', d.damage, 'hits', d.hits) x
          FROM wyrm_damage d JOIN players p ON p.id = d.player_id LEFT JOIN alliances al ON al.id = d.alliance_id
         WHERE d.wyrm_id = w.id ORDER BY d.damage DESC LIMIT 20) q),
    'top_alliances', (SELECT coalesce(jsonb_agg(x ORDER BY (x->>'damage')::bigint DESC), '[]'::jsonb) FROM (
        SELECT jsonb_build_object('tag', al.tag, 'name', al.name, 'damage', sum(d.damage), 'members', count(*)) x
          FROM wyrm_damage d JOIN alliances al ON al.id = d.alliance_id
         WHERE d.wyrm_id = w.id GROUP BY al.id, al.tag, al.name ORDER BY sum(d.damage) DESC LIMIT 10) q));
END $$;
GRANT EXECUTE ON FUNCTION my_wyrm() TO authenticated;

-- ---------- marches, rallies and the world tick learn about the Wyrm

DO $patch$
DECLARE d text; n text; o oid; i int; f text;
  reps text[][] := ARRAY[
    ['dispatch_march', 'IF p_type = ''RAID'' AND p_target_type NOT IN (''KINGDOM'',''BASTION'',''STRONGHOLD'',''CAMP'',''LANDMARK'',''DRAGON'',''MONSTER'',''BANNER'') THEN',
                       'IF p_type = ''RAID'' AND p_target_type NOT IN (''KINGDOM'',''BASTION'',''STRONGHOLD'',''CAMP'',''LANDMARK'',''DRAGON'',''MONSTER'',''BANNER'',''WYRM'') THEN'],
    ['dispatch_march', 'ELSIF p_target_type = ''DRAGON'' THEN
    t := cf_dragon_target(src, p_target_id);',
                       'ELSIF p_target_type = ''DRAGON'' THEN
    t := cf_dragon_target(src, p_target_id);
  ELSIF p_target_type = ''WYRM'' THEN   -- part 114
    t := cf_wyrm_target(src, p_target_id);'],
    ['launch_rally', 'IF p_target_type NOT IN (''KINGDOM'',''BASTION'',''DRAGON'',''BOSS'',''LANDMARK'') THEN',
                     'IF p_target_type NOT IN (''KINGDOM'',''BASTION'',''DRAGON'',''BOSS'',''LANDMARK'',''WYRM'') THEN'],
    ['launch_rally', 'ELSIF p_target_type = ''DRAGON'' THEN
    t := cf_dragon_target(me, p_target_id);
    v_def := t.hp;',
                     'ELSIF p_target_type = ''DRAGON'' THEN
    t := cf_dragon_target(me, p_target_id);
    v_def := t.hp;
  ELSIF p_target_type = ''WYRM'' THEN   -- part 114
    t := cf_wyrm_target(me, p_target_id);
    v_def := t.hp;'],
    ['resolve_due_battles', 'ELSIF (SELECT target_type FROM rallies WHERE id = v_id) = ''DRAGON'' THEN
      PERFORM cf_resolve_dragon_rally(v_id);',
                            'ELSIF (SELECT target_type FROM rallies WHERE id = v_id) = ''DRAGON'' THEN
      PERFORM cf_resolve_dragon_rally(v_id);
    ELSIF (SELECT target_type FROM rallies WHERE id = v_id) = ''WYRM'' THEN   -- part 114
      PERFORM cf_resolve_wyrm_rally(v_id);'],
    ['resolve_due_battles', 'ELSIF v_tt = ''DRAGON'' THEN
      PERFORM cf_resolve_dragon_march(v_id);',
                            'ELSIF v_tt = ''DRAGON'' THEN
      PERFORM cf_resolve_dragon_march(v_id);
    ELSIF v_tt = ''WYRM'' THEN   -- part 114
      PERFORM cf_resolve_wyrm_march(v_id);'],
    ['resolve_due_battles', 'PERFORM cf_dragon_tick();',
                            'PERFORM cf_dragon_tick();
  PERFORM cf_wyrm_tick();   -- the Ancient Wyrm (part 114)']
  ];
BEGIN
  FOR i IN 1..array_length(reps, 1) LOOP
    f := reps[i][1];
    SELECT p.oid INTO STRICT o FROM pg_proc p WHERE p.proname = f AND p.pronamespace = 'public'::regnamespace
       AND (f <> 'dispatch_march' OR p.pronargs = 8) AND (f <> 'launch_rally' OR p.pronargs = 7);
    d := pg_get_functiondef(o);
    CONTINUE WHEN position(reps[i][3] IN d) > 0;
    n := replace(d, reps[i][2], reps[i][3]);
    IF n = d THEN RAISE EXCEPTION 'part 114: no match in % for: %', f, left(reps[i][2], 80); END IF;
    EXECUTE n;
  END LOOP;
END $patch$;
