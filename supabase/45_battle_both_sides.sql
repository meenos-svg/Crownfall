-- ===== 45: battle reports show both sides in full =====
-- Adds each side's other bonuses (the attacker's defence, the defender's attack), troop tiers,
-- lord levels and power lost to the details written with every battle (part 41).

CREATE OR REPLACE FUNCTION cf_battle_details() RETURNS trigger
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE
  att players; def players; m marches; sent jsonb; left_ jsonb; d_after jsonb; d_before jsonb;
  n bigint; frac numeric; tgt text := 'KINGDOM'; ax int; ay int; dx int; dy int;
BEGIN
  BEGIN
    IF NEW.battle_type = 'GATHER' THEN RETURN NEW; END IF;
    SELECT * INTO att FROM players WHERE id = NEW.attacker_id;
    IF NEW.defender_id IS NOT NULL THEN SELECT * INTO def FROM players WHERE id = NEW.defender_id; END IF;

    -- attacking army: from the march, or every rally member
    IF NEW.march_id IS NOT NULL THEN
      SELECT * INTO m FROM marches WHERE id = NEW.march_id;
      sent := m.troops_json; tgt := coalesce(m.target_type, tgt);
      ax := m.start_x; ay := m.start_y; dx := m.target_x; dy := m.target_y;
    ELSIF NEW.rally_id IS NOT NULL THEN
      SELECT coalesce(jsonb_object_agg(k, s), '{}'::jsonb) INTO sent FROM (
        SELECT k, sum(cf_tq(rp.troops_json, k)) s FROM rally_participants rp, unnest(cf_troop_keys()) k
         WHERE rp.rally_id = NEW.rally_id GROUP BY k) q;
      SELECT target_type, target_x, target_y INTO tgt, dx, dy FROM rallies WHERE id = NEW.rally_id;
    END IF;
    IF sent IS NOT NULL THEN
      n := GREATEST(cf_unit_count(sent), 1);
      left_ := cf_scale_troops(sent, GREATEST(1 - NEW.attacker_losses::numeric / n, 0));
    END IF;

    -- defending army (player castles): what is left now, and what stood before the fight
    IF def.id IS NOT NULL AND NEW.defender_kind = 'PLAYER' THEN
      d_after := cf_player_troops(def);
      frac := NEW.defender_losses::numeric / GREATEST(cf_unit_count(d_after) + NEW.defender_losses, 1);
      d_before := CASE WHEN frac >= 1 THEN d_after ELSE cf_scale_troops(d_after, 1 / (1 - frac)) END;
    END IF;

    NEW.details := jsonb_strip_nulls(jsonb_build_object(
      'target', tgt,
      'att_xy', CASE WHEN ax IS NOT NULL THEN jsonb_build_array(ax / 14, ay / 14) END,
      'def_xy', CASE WHEN dx IS NOT NULL THEN jsonb_build_array(dx / 14, dy / 14) END,
      'att_sent', sent, 'att_left', left_,
      'att_tier', CASE WHEN sent IS NOT NULL AND cf_troop_power(sent) > 0 AND att.id IS NOT NULL
                       THEN round(cf_tiered_power(sent, att.troop_tiers)::numeric / cf_troop_power(sent), 2) END,
      'att_bonus', CASE WHEN att.id IS NOT NULL THEN cf_atk_parts(att, tgt) END,
      'def_before', d_before, 'def_left', d_after,
      'def_tier', CASE WHEN d_before IS NOT NULL AND cf_troop_power(d_before) > 0
                       THEN round(cf_tiered_power(d_before, def.troop_tiers)::numeric / cf_troop_power(d_before), 2) END,
      'def_bonus', CASE WHEN def.id IS NOT NULL AND NEW.defender_kind = 'PLAYER' THEN cf_def_parts(def) END,
      'att_avatar', att.avatar, 'def_avatar', def.avatar,
      -- part 45: both sides in full
      'att_def', CASE WHEN att.id IS NOT NULL THEN cf_def_parts(att) - 'traps' - 'wall_level' - 'wall_power' - 'keep_power' END,
      'def_atk', CASE WHEN def.id IS NOT NULL AND NEW.defender_kind = 'PLAYER' THEN cf_atk_parts(def, 'KINGDOM') END,
      'att_tiers', CASE WHEN att.id IS NOT NULL THEN att.troop_tiers END,
      'def_tiers', CASE WHEN def.id IS NOT NULL AND NEW.defender_kind = 'PLAYER' THEN def.troop_tiers END,
      'att_lord', CASE WHEN att.id IS NOT NULL THEN cf_lord_level(att.honor) END,
      'def_lord', CASE WHEN def.id IS NOT NULL AND NEW.defender_kind = 'PLAYER' THEN cf_lord_level(def.honor) END,
      'att_power_lost', CASE WHEN sent IS NOT NULL THEN cf_tiered_power(cf_add_troops(sent, cf_scale_troops(left_, -1)), coalesce(att.troop_tiers, '{}'::jsonb)) END,
      'def_power_lost', CASE WHEN d_before IS NOT NULL THEN cf_tiered_power(cf_add_troops(d_before, cf_scale_troops(d_after, -1)), coalesce(def.troop_tiers, '{}'::jsonb)) END));
  EXCEPTION WHEN OTHERS THEN
    NEW.details := '{}'::jsonb;   -- never let the report details stop a battle
  END;
  RETURN NEW;
END $$;
