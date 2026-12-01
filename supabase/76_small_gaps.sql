-- Part 76: small gaps from the backlog: the zone pass on precise teleports, a 100-Gem fire extinguisher, and
-- VIP points for Gems.
-- Run after part 75.

-- ===== 76a: zone pass =====
-- A precise teleport into the inner zones needs a strong enough castle: zone 2 from Castle 10, zone 3 from
-- Castle 16, zone 4 (round the Citadel) from Castle 22. Ours: the spec says "zone pass check" only.
CREATE OR REPLACE FUNCTION cf_zone_pass(p_zone int) RETURNS int
LANGUAGE sql IMMUTABLE AS $$ SELECT CASE p_zone WHEN 2 THEN 10 WHEN 3 THEN 16 WHEN 4 THEN 22 ELSE 1 END $$;

CREATE OR REPLACE FUNCTION cf_teleport(me players, p_kind text, p_x int, p_y int) RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE s record; x int; y int; i int; sh strongholds;
BEGIN
  IF NOT cf_all_home(me.id) THEN RAISE EXCEPTION 'Bring every march, garrison and reinforcement home before you teleport.'; END IF;
  IF p_kind = 'PRECISE' THEN
    IF me.keep_level < cf_zone_pass(cf_zone(cf_tile_of(p_x), cf_tile_of(p_y))) THEN   -- zone pass (part 76)
      RAISE EXCEPTION 'Zone % needs Castle level % to teleport into.', cf_zone(cf_tile_of(p_x), cf_tile_of(p_y)),
        cf_zone_pass(cf_zone(cf_tile_of(p_x), cf_tile_of(p_y)));
    END IF;
    IF NOT cf_castle_spot_ok(me.home_realm_id, me.id, p_x, p_y) THEN
      RAISE EXCEPTION 'You can''t land there: pick open ground away from water, lava, mountains, other castles and the Black Soil.';
    END IF;
    x := p_x; y := p_y;
  ELSE
    FOR i IN 1..60 LOOP
      IF p_kind = 'RANDOM' THEN
        s := cf_spawn_spot(me.home_realm_id, 1 + (random() < 0.5)::int);
        CONTINUE WHEN s.gx IS NULL;
        x := cf_units_of(s.gx); y := cf_units_of(s.gy);
      ELSE
        SELECT * INTO sh FROM strongholds WHERE alliance_id = me.alliance_id AND home_realm_id = me.home_realm_id ORDER BY random() LIMIT 1;
        IF NOT FOUND THEN RAISE EXCEPTION 'Your alliance has no stronghold to teleport to.'; END IF;
        x := sh.pos_x + floor(random() * 43)::int - 21; y := sh.pos_y + floor(random() * 43)::int - 21;   -- the 9 x 9 tiles round it
      END IF;
      EXIT WHEN cf_castle_spot_ok(me.home_realm_id, me.id, x, y);
      x := NULL;
    END LOOP;
    IF x IS NULL THEN RAISE EXCEPTION 'No open ground found. Try again.'; END IF;
  END IF;
  UPDATE players SET pos_x = x, pos_y = y WHERE id = me.id;
END $$;

-- ===== 76b: shop items =====
-- Extinguisher (100 Gems): puts out a burning city at once. VIP points: 100 for 100 Gems, 1,000 for 900 Gems.
CREATE OR REPLACE FUNCTION cf_gem_price(p_item text) RETURNS int
LANGUAGE sql IMMUTABLE AS $$
  SELECT CASE upper(p_item)
    WHEN 'SHIELD_8H' THEN 500 WHEN 'SHIELD_24H' THEN 1200 WHEN 'SHIELD_3D' THEN 3000
    WHEN 'TELEPORT_RANDOM' THEN 400 WHEN 'TELEPORT_TERRITORY' THEN 800 WHEN 'TELEPORT_PRECISE' THEN 1500
    WHEN 'CLOAK_24H' THEN 600
    WHEN 'WAR_HORN_4H' THEN 300 WHEN 'WAR_HORN_12H' THEN 750 WHEN 'IRON_WARD_4H' THEN 300 WHEN 'IRON_WARD_12H' THEN 750
    WHEN 'MARCH_RECALL' THEN 150 WHEN 'RALLY_RECALL' THEN 1000
    WHEN 'SPEEDUP_5' THEN 20 WHEN 'SPEEDUP_15' THEN 55 WHEN 'SPEEDUP_60' THEN 200 WHEN 'SPEEDUP_8H' THEN 1400
    WHEN 'RATION_SEAL' THEN 300 WHEN 'EXTINGUISH' THEN 100 WHEN 'VIP_100' THEN 100 WHEN 'VIP_1000' THEN 900
    WHEN 'BUILDER_HAMMER' THEN 250 WHEN 'TALENT_RESET' THEN 1000
    ELSE CASE WHEN upper(p_item) ~ '^(BUILD|RESEARCH|TRAIN|HEAL)_SPEEDUP_(5|15|60|8H)$'   -- typed: 25% off
              THEN CASE split_part(upper(p_item), '_', 3) WHEN '5' THEN 15 WHEN '15' THEN 41 WHEN '60' THEN 150 ELSE 1050 END END END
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
    WHEN it = 'EXTINGUISH' THEN   -- part 76
      IF me.fire_until IS NULL OR me.fire_until <= now() THEN RAISE EXCEPTION 'Your city isn''t burning.'; END IF;
      PERFORM cf_wall_settle(me.id);
      UPDATE players SET fire_until = NULL WHERE id = me.id;
    WHEN it IN ('VIP_100', 'VIP_1000') THEN
      UPDATE players SET vip_points = vip_points + CASE it WHEN 'VIP_100' THEN 100 ELSE 1000 END WHERE id = me.id;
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
