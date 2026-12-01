-- Part 61: Gems, VIP 1-12 and the Gem Shop.
-- Run after part 60.

-- ===== 61a: new columns =====
ALTER TABLE players ADD COLUMN IF NOT EXISTS gems bigint NOT NULL DEFAULT 1000;   -- everyone starts with 1,000 Gems
ALTER TABLE players ADD COLUMN IF NOT EXISTS build2_key text;
ALTER TABLE players ADD COLUMN IF NOT EXISTS build2_ends_at timestamptz;
ALTER TABLE players ADD COLUMN IF NOT EXISTS hammer_until timestamptz;          -- 2nd Builder Hammer (48 h)
ALTER TABLE players ADD COLUMN IF NOT EXISTS horn_until timestamptz;            -- War Horn: +10% ATK
ALTER TABLE players ADD COLUMN IF NOT EXISTS ward_until timestamptz;            -- Iron Ward: +10% DEF
ALTER TABLE players ADD COLUMN IF NOT EXISTS starter_shield_until timestamptz;  -- new-player 72 h shield
ALTER TABLE players ADD COLUMN IF NOT EXISTS vip_chest_day date;                -- daily VIP chest (VIP 7 / 10 / 12)
ALTER TABLE players DROP CONSTRAINT IF EXISTS players_gems_check;
ALTER TABLE players ADD CONSTRAINT players_gems_check CHECK (gems >= 0);

-- ===== 61b: VIP 1-12 =====
CREATE OR REPLACE FUNCTION cf_vip_level(p_points bigint) RETURNS int
LANGUAGE sql IMMUTABLE AS $$
  SELECT count(*)::int FROM unnest(ARRAY[200,600,1500,3500,7500,15000,30000,60000,110000,180000,280000,420000]::bigint[]) t
   WHERE coalesce(p_points, 0) >= t
$$;

-- Login points: 100 on day 1, rising to 300 a day from a 7-day streak.
CREATE OR REPLACE FUNCTION cf_vip_login_points(p_streak int) RETURNS bigint
LANGUAGE sql IMMUTABLE AS $$ SELECT LEAST(100 + round(200 * (GREATEST(p_streak, 1) - 1) / 6.0), 300)::bigint $$;

-- The VIP table (cumulative at each level). Kinds:
--  build (free-finish minutes), yield (city output %), gather, build_speed, research, train, march (speed),
--  hp, atk, def, beds (hospital cap %), heal (triage: heal cost -%), stamina (recovery %), march_cap (%),
--  builders (extra build queue), marches (extra march queue).
CREATE OR REPLACE FUNCTION cf_vip_table(p_level int, p_kind text) RETURNS int
LANGUAGE sql IMMUTABLE AS $$
  SELECT CASE WHEN coalesce(p_level, 0) < 1 THEN 0 ELSE (CASE p_kind
    WHEN 'build'       THEN ARRAY[5,7,9,12,15,20,25,30,40,50,60,75]
    WHEN 'yield'       THEN ARRAY[5,8,10,10,10,10,10,10,10,10,10,10]
    WHEN 'gather'      THEN ARRAY[0,5,5,5,5,10,10,15,15,15,15,25]
    WHEN 'build_speed' THEN ARRAY[0,0,5,5,8,10,12,15,15,18,20,25]
    WHEN 'research'    THEN ARRAY[0,0,0,5,8,10,12,15,15,18,20,25]
    WHEN 'train'       THEN ARRAY[0,0,0,0,5,5,8,8,12,12,20,25]
    WHEN 'march'       THEN ARRAY[0,0,0,0,0,5,5,5,5,5,5,5]
    WHEN 'hp'          THEN ARRAY[0,0,0,0,0,0,5,5,8,10,12,15]
    WHEN 'atk'         THEN ARRAY[0,0,0,0,0,0,0,5,8,10,12,15]
    WHEN 'def'         THEN ARRAY[0,0,0,0,0,0,0,0,8,10,12,15]
    WHEN 'beds'        THEN ARRAY[0,0,0,0,0,0,0,0,0,15,15,15]
    WHEN 'heal'        THEN ARRAY[0,0,0,0,0,0,0,0,0,0,0,5]
    WHEN 'stamina'     THEN ARRAY[0,0,0,10,10,10,10,10,10,10,10,10]
    WHEN 'march_cap'   THEN ARRAY[0,0,0,0,0,0,0,0,0,0,10,10]
    WHEN 'builders'    THEN ARRAY[0,0,0,0,0,1,1,1,1,1,1,1]
    WHEN 'marches'     THEN ARRAY[0,0,0,0,0,0,0,1,1,1,1,1]
    ELSE ARRAY[0,0,0,0,0,0,0,0,0,0,0,0] END)[LEAST(p_level, 12)] END
$$;

-- VIP is always on: the bonus follows your VIP points.
CREATE OR REPLACE FUNCTION cf_vip_pct(p_player uuid, p_kind text) RETURNS int
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT coalesce((SELECT cf_vip_table(cf_vip_level(vip_points), p_kind) FROM players WHERE id = p_player), 0)
$$;
REVOKE ALL ON FUNCTION cf_vip_pct(uuid, text) FROM PUBLIC, anon, authenticated;

CREATE OR REPLACE FUNCTION activate_vip(p_days int, p_pay text) RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
BEGIN RAISE EXCEPTION 'VIP is always on now: it grows with your VIP points.'; END $$;

-- March queues: 1 + Signal Runners research + 1 at VIP 8.
CREATE OR REPLACE FUNCTION cf_march_slots_of(p players) RETURNS int
LANGUAGE sql STABLE AS $$ SELECT cf_march_slots(p.research) + cf_vip_table(cf_vip_level(p.vip_points), 'marches') $$;

-- A 2nd construction queue: VIP 6, or a 2nd Builder Hammer running.
CREATE OR REPLACE FUNCTION cf_has_builder2(p players) RETURNS boolean
LANGUAGE sql STABLE AS $$ SELECT cf_vip_table(cf_vip_level(p.vip_points), 'builders') >= 1 OR coalesce(p.hammer_until > now(), false) $$;

-- Stamina refills 10% faster from VIP 4.
CREATE OR REPLACE FUNCTION cf_stamina_secs(p players) RETURNS numeric
LANGUAGE sql STABLE AS $$ SELECT 300 / (1 + cf_vip_table(cf_vip_level(p.vip_points), 'stamina') / 100.0) $$;

-- Titles, decrees and VIP (part 60's hook) now also carry VIP hp, research, gather and build speed.
CREATE OR REPLACE FUNCTION cf_title_pct(p_player uuid, p_kind text) RETURNS int
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT coalesce(CASE cf_title_of(p_player)
    WHEN 'SOVEREIGN'      THEN CASE p_kind WHEN 'atk' THEN 15 WHEN 'def' THEN 15 WHEN 'hp' THEN 15 WHEN 'march_cap' THEN 25000 END
    WHEN 'QUEEN'          THEN CASE p_kind WHEN 'def' THEN 10 WHEN 'hp' THEN 10 WHEN 'prod' THEN 15 END
    WHEN 'MARSHAL'        THEN CASE p_kind WHEN 'atk' THEN 12 WHEN 'rally_cap' THEN 10 END
    WHEN 'ARCHITECT'      THEN CASE p_kind WHEN 'eco' THEN 15 WHEN 'prod' THEN 10 END
    WHEN 'SCHOLAR'        THEN CASE p_kind WHEN 'research' THEN 15 END
    WHEN 'MASTER_OF_ARMS' THEN CASE p_kind WHEN 'train' THEN 15 WHEN 'heal' THEN 10 END
    WHEN 'JESTER'         THEN CASE p_kind WHEN 'train' THEN -8 WHEN 'march' THEN -5 END
    WHEN 'TRAITOR'        THEN CASE p_kind WHEN 'atk' THEN -8 WHEN 'gather' THEN -10 END END, 0)
  + CASE WHEN p_kind IN ('atk', 'def', 'hp', 'research', 'gather') THEN cf_vip_pct(p_player, p_kind)
         WHEN p_kind = 'eco' THEN cf_vip_pct(p_player, 'build_speed') ELSE 0 END
  + CASE WHEN p_kind IN ('eco', 'research', 'gather', 'train') THEN cf_decree_pct(p_kind) ELSE 0 END
$$;

-- Daily VIP chest: VIP 7 a Rare forge material, VIP 10 a Legendary hero shard, VIP 12 the Sovereign Ember Chest
-- (a Sovereign hero shard, a Legendary forge material and a 60-minute speed-up).
CREATE OR REPLACE FUNCTION claim_vip_chest() RETURNS jsonb
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE me players := cf_me_for_update(); lv int := cf_vip_level(me.vip_points); got jsonb := '{}'::jsonb; h text;
BEGIN
  IF lv < 7 THEN RAISE EXCEPTION 'The daily VIP chest opens at VIP 7.'; END IF;
  IF me.vip_chest_day IS NOT DISTINCT FROM cf_today() THEN RAISE EXCEPTION 'You already opened today''s VIP chest.'; END IF;
  PERFORM cf_give_materials(me.id, '{"2": 1}');
  got := jsonb_build_object('rare_material', 1);
  IF lv >= 10 THEN
    h := cf_random_hero(3);
    PERFORM cf_give_hero_items(me.id, jsonb_build_object(h, 1), 0, 0);
    got := got || jsonb_build_object('legendary_shard', h);
  END IF;
  IF lv >= 12 THEN
    h := cf_random_hero(4);
    PERFORM cf_give_hero_items(me.id, jsonb_build_object(h, 1), 0, 0);
    PERFORM cf_give_materials(me.id, '{"4": 1}');
    PERFORM cf_give_speedups(me.id, '{"60": 1}');
    got := got || jsonb_build_object('sovereign_shard', h, 'legendary_material', 1, 'speedup_60', 1);
  END IF;
  UPDATE players SET vip_chest_day = cf_today() WHERE id = me.id;
  RETURN got;
END $$;
REVOKE ALL ON FUNCTION claim_vip_chest() FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION claim_vip_chest() TO authenticated;

-- ===== 61c: the 2nd construction queue =====
CREATE OR REPLACE FUNCTION complete_build2(p_use_speedup boolean DEFAULT false) RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE p players := cf_me_for_update(); col text; cut int; k text; lv int;
BEGIN
  IF p.build2_key IS NULL THEN RAISE EXCEPTION 'The second queue is empty.'; END IF;
  IF p.build2_ends_at <= now() + make_interval(secs => cf_free_finish_secs(p)) THEN
    NULL;
  ELSIF p_use_speedup THEN
    cut := cf_use_speedups(p.id, extract(epoch FROM p.build2_ends_at - now()) - cf_free_finish_secs(p));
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
REVOKE ALL ON FUNCTION complete_build2(boolean) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION complete_build2(boolean) TO authenticated;

-- ===== 61d: new-player shield: 72 hours from the first day; drops at Castle 9 (War Frenzy already breaks it) =====
CREATE OR REPLACE FUNCTION cf_starter_shield() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
  IF TG_OP = 'INSERT' THEN
    NEW.starter_shield_until := now() + interval '72 hours';
    NEW.shield_until := GREATEST(coalesce(NEW.shield_until, now()), NEW.starter_shield_until);
  ELSIF NEW.keep_level >= 9 AND OLD.keep_level < 9 AND NEW.starter_shield_until > now() THEN
    IF NEW.shield_until <= NEW.starter_shield_until THEN NEW.shield_until := NULL; END IF;
    NEW.starter_shield_until := NULL;
  END IF;
  RETURN NEW;
END $$;
DROP TRIGGER IF EXISTS trg_starter_shield ON players;
CREATE TRIGGER trg_starter_shield BEFORE INSERT OR UPDATE OF keep_level ON players FOR EACH ROW EXECUTE FUNCTION cf_starter_shield();

-- ===== 61e: Gems and the Gem Shop =====
CREATE OR REPLACE FUNCTION cf_spend_gems(p_id uuid, p_gems int) RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
BEGIN
  UPDATE players SET gems = gems - p_gems WHERE id = p_id AND gems >= p_gems;
  IF NOT FOUND THEN RAISE EXCEPTION 'Not enough Gems: this costs %.', to_char(p_gems, 'FM999,999'); END IF;
END $$;
CREATE OR REPLACE FUNCTION cf_give_gems(p_id uuid, p_gems int) RETURNS void
LANGUAGE sql SECURITY DEFINER SET search_path = public AS $$ UPDATE players SET gems = LEAST(gems + p_gems, 999999999) WHERE id = p_id $$;
REVOKE ALL ON FUNCTION cf_spend_gems(uuid, int), cf_give_gems(uuid, int) FROM PUBLIC, anon, authenticated;

-- Shop prices in Gems.
CREATE OR REPLACE FUNCTION cf_gem_price(p_item text) RETURNS int
LANGUAGE sql IMMUTABLE AS $$
  SELECT CASE upper(p_item)
    WHEN 'SHIELD_8H' THEN 500 WHEN 'SHIELD_24H' THEN 1200 WHEN 'SHIELD_3D' THEN 3000
    WHEN 'TELEPORT_RANDOM' THEN 400 WHEN 'TELEPORT_TERRITORY' THEN 800 WHEN 'TELEPORT_PRECISE' THEN 1500
    WHEN 'CLOAK_24H' THEN 600
    WHEN 'WAR_HORN_4H' THEN 300 WHEN 'WAR_HORN_12H' THEN 750 WHEN 'IRON_WARD_4H' THEN 300 WHEN 'IRON_WARD_12H' THEN 750
    WHEN 'MARCH_RECALL' THEN 150 WHEN 'RALLY_RECALL' THEN 1000
    WHEN 'SPEEDUP_5' THEN 20 WHEN 'SPEEDUP_15' THEN 55 WHEN 'SPEEDUP_60' THEN 200 WHEN 'SPEEDUP_8H' THEN 1400
    WHEN 'BUILDER_HAMMER' THEN 250 WHEN 'TALENT_RESET' THEN 1000 END
$$;

-- Nothing of yours is out on the map: marches, rallies, garrisons, reinforcements.
CREATE OR REPLACE FUNCTION cf_all_home(p_id uuid) RETURNS boolean
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT NOT EXISTS (SELECT 1 FROM marches WHERE player_id = p_id AND status IN ('MARCHING', 'ARRIVED', 'RETURNING'))
     AND NOT EXISTS (SELECT 1 FROM rally_participants rp JOIN rallies r ON r.id = rp.rally_id
                      WHERE rp.player_id = p_id AND r.status IN ('GATHERING', 'MARCHING'))
     AND NOT EXISTS (SELECT 1 FROM landmark_garrisons WHERE player_id = p_id)
     AND NOT EXISTS (SELECT 1 FROM castle_reinforcements WHERE player_id = p_id)
$$;

-- Can a castle stand at (x, y) in map units?
CREATE OR REPLACE FUNCTION cf_castle_spot_ok(p_realm text, p_me uuid, p_x int, p_y int) RETURNS boolean
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT p_x BETWEEN 0 AND r.map_width - 1 AND p_y BETWEEN 0 AND r.map_height - 1
     AND cf_spot_ok(r.id, p_x / 14, p_y / 14) AND NOT cf_in_black_soil(p_x, p_y)
     AND NOT EXISTS (SELECT 1 FROM players WHERE home_realm_id = r.id AND id <> p_me
                      AND abs(pos_x / 14 - p_x / 14) < 2 AND abs(pos_y / 14 - p_y / 14) < 2)
    FROM realms r WHERE r.id = p_realm
$$;

-- Teleport: RANDOM (zone 1-2), TERRITORY (beside one of your alliance's strongholds), PRECISE (x, y).
CREATE OR REPLACE FUNCTION cf_teleport(me players, p_kind text, p_x int, p_y int) RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE s record; x int; y int; i int; sh strongholds;
BEGIN
  IF NOT cf_all_home(me.id) THEN RAISE EXCEPTION 'Bring every march, garrison and reinforcement home before you teleport.'; END IF;
  IF p_kind = 'PRECISE' THEN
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
REVOKE ALL ON FUNCTION cf_teleport(players, text, int, int), cf_all_home(uuid), cf_castle_spot_ok(text, uuid, int, int) FROM PUBLIC, anon, authenticated;

-- Buy and use a Gem Shop item at once. p_arg: {"x":..,"y":..} for a precise teleport, {"march_id":..} / {"rally_id":..} for recalls.
CREATE OR REPLACE FUNCTION gem_shop_buy(p_item text, p_arg jsonb DEFAULT '{}'::jsonb) RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE me players := cf_me_for_update(); it text := upper(coalesce(p_item, '')); price int := cf_gem_price(it); m marches; r rallies; rp rally_participants; hrs int;
BEGIN
  IF price IS NULL THEN RAISE EXCEPTION 'Unknown item %', p_item; END IF;
  IF me.gems < price THEN RAISE EXCEPTION 'Not enough Gems: this costs %.', to_char(price, 'FM999,999'); END IF;
  CASE
    WHEN it LIKE 'SHIELD_%' THEN
      RETURN activate_shield(CASE it WHEN 'SHIELD_8H' THEN 8 WHEN 'SHIELD_24H' THEN 24 ELSE 72 END);   -- charges the Gems itself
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
  PERFORM cf_spend_gems(me.id, price);
  SELECT * INTO me FROM players WHERE id = me.id;
  RETURN me;
END $$;
REVOKE ALL ON FUNCTION gem_shop_buy(text, jsonb) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION gem_shop_buy(text, jsonb) TO authenticated;

-- Shields are bought with Gems now: 8 h 500, 24 h 1,200, 3 days 3,000.
CREATE OR REPLACE FUNCTION activate_shield(p_hours int) RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE p players := cf_me_for_update(); v_gems int; v_from timestamptz; v_end timestamptz;
BEGIN
  IF cf_in_black_soil(p.pos_x, p.pos_y) THEN RAISE EXCEPTION 'No Peace Shields on the Black Soil.'; END IF;
  IF p.frenzy_until > now() THEN
    RAISE EXCEPTION 'War Frenzy: no Peace Shield until % min after your last scout or attack.', ceil(extract(epoch FROM p.frenzy_until - now()) / 60);
  END IF;
  v_gems := CASE p_hours WHEN 8 THEN 500 WHEN 24 THEN 1200 WHEN 72 THEN 3000 END;
  IF v_gems IS NULL THEN RAISE EXCEPTION 'Choose an 8-hour, 24-hour or 3-day shield.'; END IF;
  v_from := GREATEST(coalesce(p.shield_until, now()), now());
  v_end := v_from + make_interval(hours => p_hours);
  IF v_end > now() + interval '30 days' THEN
    RAISE EXCEPTION 'Shields stack up to 30 days. You have % left.', to_char(v_from - now(), 'DD"d" HH24"h"');
  END IF;
  PERFORM cf_spend_gems(p.id, v_gems);
  UPDATE players SET shield_until = v_end WHERE id = p.id RETURNING * INTO p;
  RETURN p;
END $$;

-- Precise teleport replaces the old 150-Gold relocation.
CREATE OR REPLACE FUNCTION relocate_kingdom(p_x int, p_y int) RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
BEGIN RETURN gem_shop_buy('TELEPORT_PRECISE', jsonb_build_object('x', p_x, 'y', p_y)); END $$;

-- Talent reset costs a Talent Reset Tome (1,000 Gems).
CREATE OR REPLACE FUNCTION reset_talents() RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
BEGIN RETURN gem_shop_buy('TALENT_RESET'); END $$;

-- ===== 61f: existing functions: VIP store, builders, marches, snapshot, Gem drips =====
CREATE OR REPLACE FUNCTION buy_vip_item(p_item text) RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE
  p players := cf_me_for_update(); lvl int := cf_vip_level(p.vip_points); it record;
  today date := (now() AT TIME ZONE 'utc')::date; bought int; w bigint; frac numeric;
BEGIN
  IF cf_vip_level(p.vip_points) < 1 THEN RAISE EXCEPTION 'The VIP Store opens at VIP 1 (200 VIP points).'; END IF;
  SELECT * INTO it FROM cf_vip_item(p_item, lvl);
  IF it.gold IS NULL THEN RAISE EXCEPTION 'Unknown item.'; END IF;
  IF lvl < it.min_level THEN RAISE EXCEPTION 'Unlocks at VIP %.', it.min_level; END IF;
  SELECT coalesce(n, 0) INTO bought FROM vip_store_buys WHERE player_id = p.id AND day = today AND item = p_item;
  IF coalesce(bought, 0) >= it.daily THEN RAISE EXCEPTION 'Sold out for today. Come back tomorrow.'; END IF;
  IF p.gold < it.gold THEN RAISE EXCEPTION 'Need % Gold.', it.gold; END IF;

  CASE p_item
    WHEN 'HOURGLASS'   THEN UPDATE players SET speedups = speedups + 1 WHERE id = p.id;
    WHEN 'HOURGLASS_5' THEN UPDATE players SET speedups = speedups + 5 WHERE id = p.id;
    WHEN 'FOOD_100K'   THEN UPDATE players SET food   = LEAST(food   + 100000, 999999999) WHERE id = p.id;
    WHEN 'TIMBER_100K' THEN UPDATE players SET timber = LEAST(timber + 100000, 999999999) WHERE id = p.id;
    WHEN 'STONE_100K'  THEN UPDATE players SET stone  = LEAST(stone  + 100000, 999999999) WHERE id = p.id;
    WHEN 'VIP_POINTS'  THEN UPDATE players SET vip_points = vip_points + 200 WHERE id = p.id;
    WHEN 'RECRUITS'    THEN UPDATE players SET infantry = infantry + 500 WHERE id = p.id;
    WHEN 'ELITE_RIDERS' THEN UPDATE players SET cavalry = cavalry + 300 WHERE id = p.id;
    WHEN 'SHIELD_8H' THEN
      IF GREATEST(coalesce(p.shield_until, now()), now()) + interval '8 hours' > now() + interval '30 days' THEN
        RAISE EXCEPTION 'Shields stack up to 30 days.';
      END IF;
      UPDATE players SET shield_until = GREATEST(coalesce(shield_until, now()), now()) + interval '8 hours' WHERE id = p.id;
    WHEN 'FIELD_SURGEON' THEN   -- heals up to 1,000 wounded at once, evenly across troop types
      w := cf_unit_count(p.wounded);
      IF w = 0 THEN RAISE EXCEPTION 'You have no wounded to heal.'; END IF;
      frac := LEAST(1, 1000.0 / w);
      UPDATE players SET
        infantry = infantry + floor(cf_tq(p.wounded, 'infantry') * frac), cavalry = cavalry + floor(cf_tq(p.wounded, 'cavalry') * frac),
        archers  = archers  + floor(cf_tq(p.wounded, 'archers')  * frac), siege   = siege   + floor(cf_tq(p.wounded, 'siege')   * frac),
        pikemen  = pikemen  + floor(cf_tq(p.wounded, 'pikemen')  * frac), mages   = mages   + floor(cf_tq(p.wounded, 'mages')   * frac),
        wounded = cf_add_troops(wounded, cf_scale_troops(cf_scale_troops(p.wounded, frac), -1))
      WHERE id = p.id;
  END CASE;

  UPDATE players SET gold = gold - it.gold WHERE id = p.id RETURNING * INTO p;
  INSERT INTO vip_store_buys (player_id, day, item, n) VALUES (p.id, today, p_item, 1)
  ON CONFLICT (player_id, day, item) DO UPDATE SET n = vip_store_buys.n + 1;
  DELETE FROM vip_store_buys WHERE player_id = p.id AND day < today - 7;   -- keep it small
  RETURN p;
END $$;

CREATE OR REPLACE FUNCTION start_building_upgrade(p_building text) RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE
  p players := cf_me_for_update(); k text := upper(coalesce(p_building, '')); lvl int; c record; miss text; secs int; q2 boolean := false;
BEGIN
  IF cf_bld_family(k) IS NULL THEN RAISE EXCEPTION 'Unknown building %', p_building; END IF;
  IF p.build_key IS NOT NULL OR p.build2_key IS NOT NULL THEN
    IF k IN (p.build_key, p.build2_key) THEN RAISE EXCEPTION 'The % is already being upgraded.', cf_bld_name(k); END IF;
  END IF;
  IF p.build_key IS NOT NULL THEN   -- the 2nd queue: VIP 6 or a 2nd Builder Hammer (part 61)
    IF NOT cf_has_builder2(p) THEN RAISE EXCEPTION 'A construction queue is already active. VIP 6 or a 2nd Builder Hammer adds a second.'; END IF;
    IF p.build2_key IS NOT NULL THEN RAISE EXCEPTION 'Both construction queues are busy.'; END IF;
    q2 := true;
  END IF;
  lvl := (to_jsonb(p) ->> (lower(k) || '_level'))::int;
  IF lvl >= 25 THEN RAISE EXCEPTION 'Already at max level 25.'; END IF;
  IF p.keep_level < cf_bld_unlock_castle(k) THEN
    RAISE EXCEPTION 'The % opens at Castle level %.', cf_bld_name(k), cf_bld_unlock_castle(k);
  END IF;
  IF k <> 'KEEP' AND lvl + 1 > p.keep_level THEN
    RAISE EXCEPTION 'Upgrade your Castle first: no building can pass the Castle (level %).', p.keep_level;
  END IF;
  IF k = 'KEEP' THEN
    miss := cf_castle_missing(p, lvl + 1);
    IF miss IS NOT NULL THEN RAISE EXCEPTION 'Castle level % needs %.', lvl + 1, miss; END IF;
  END IF;
  c := cf_bld_row(k, lvl + 1);
  IF p.food < c.food OR p.timber < c.timber OR p.stone < c.stone OR p.gold < c.gold THEN
    RAISE EXCEPTION 'Insufficient resources for upgrade.';
  END IF;
  secs := GREATEST(ceil(c.secs / (1 + GREATEST(cf_research_bonus(p.id, 'MASONRY'), 0) / 100.0))::int, 1);
  UPDATE players SET
    food = food - c.food, timber = timber - c.timber, stone = stone - c.stone, gold = gold - c.gold,
    build_key = CASE WHEN q2 THEN build_key ELSE k END,
    build_ends_at = CASE WHEN q2 THEN build_ends_at ELSE now() + make_interval(secs => secs) END,
    build2_key = CASE WHEN q2 THEN k ELSE build2_key END,
    build2_ends_at = CASE WHEN q2 THEN now() + make_interval(secs => secs) ELSE build2_ends_at END
  WHERE id = p.id RETURNING * INTO p;
  IF NOT q2 THEN DELETE FROM alliance_helps WHERE player_id = p.id AND kind = 'BUILD'; END IF;
  RETURN p;
END $$;

CREATE OR REPLACE FUNCTION dispatch_march(p_type text, p_target_type text, p_target_id text,
  p_infantry bigint, p_cavalry bigint, p_archers bigint, p_siege bigint,
  p_from_camp boolean DEFAULT false) RETURNS uuid
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE
  me players := cf_me_for_update();
  t record; v_troops jsonb; v_secs int; v_id uuid; sh strongholds;
  v_camp camps; src players;
BEGIN
  src := me;
  IF p_from_camp THEN
    SELECT * INTO v_camp FROM camps WHERE player_id = me.id AND status = 'CAMPED' FOR UPDATE;
    IF NOT FOUND THEN RAISE EXCEPTION 'You have no camp set up in another realm.'; END IF;
    src.home_realm_id := v_camp.realm_id; src.pos_x := v_camp.pos_x; src.pos_y := v_camp.pos_y;
  END IF;

  IF p_type = 'ATTACK' THEN p_type := 'RAID'; END IF;
  IF p_type = 'GATHER' AND p_target_type NOT IN ('RESOURCE', 'RTILE') THEN
    RAISE EXCEPTION 'Gathering only works on resource sites and tiles.';
  END IF;
  IF p_type = 'RAID' AND p_target_type NOT IN ('KINGDOM','BASTION','STRONGHOLD','CAMP','LANDMARK','DRAGON','MONSTER') THEN
    RAISE EXCEPTION 'Raids target kingdoms, bastions, strongholds, camps, landmarks, monsters or the dragon.';
  END IF;
  IF p_type = 'REINFORCE' AND p_target_type NOT IN ('STRONGHOLD','LANDMARK','KINGDOM') THEN
    RAISE EXCEPTION 'Only strongholds, landmarks and allied castles can be reinforced.';
  END IF;
  IF p_type NOT IN ('RAID','GATHER','REINFORCE') THEN RAISE EXCEPTION 'Unknown march type %', p_type; END IF;
  IF (SELECT count(*) FROM marches WHERE player_id = me.id AND status = 'MARCHING') >= cf_march_slots_of(me) THEN
    RAISE EXCEPTION 'All % march slots are busy. Wait for an army to return.', cf_march_slots_of(me);
  END IF;

  IF p_target_type IN ('MONSTER', 'RTILE') THEN
    t := cf_spawn_target(src, p_type, p_target_id);
  ELSIF p_target_type = 'DRAGON' THEN
    t := cf_dragon_target(src, p_target_id);
  ELSIF p_target_type = 'LANDMARK' THEN
    t := cf_landmark_target(src, p_type, p_target_id);
  ELSIF p_type = 'REINFORCE' AND p_target_type = 'KINGDOM' THEN
    t := cf_embassy_target(src, p_target_id);
  ELSIF p_type = 'REINFORCE' THEN
    SELECT * INTO sh FROM strongholds WHERE id::text = p_target_id;
    IF NOT FOUND THEN RAISE EXCEPTION 'That stronghold has already fallen.'; END IF;
    IF sh.home_realm_id <> src.home_realm_id THEN
      RAISE EXCEPTION 'That stronghold is in another realm. Set up a camp there first.';
    END IF;
    IF NOT cf_can_reinforce(me, sh) THEN
      RAISE EXCEPTION 'Only their alliance and pact allies can reinforce, unless they call for aid.';
    END IF;
    SELECT sh.pos_x AS x, sh.pos_y AS y INTO t;
  ELSE
    t := cf_war_target(src, p_target_type, p_target_id);
  END IF;
  IF p_from_camp THEN
    v_troops := cf_take_camp_troops(v_camp, p_infantry, p_cavalry, p_archers, p_siege);
  ELSE
    v_troops := cf_take_troops(me, p_infantry, p_cavalry, p_archers, p_siege);
  END IF;
  IF p_target_type IN ('KINGDOM','STRONGHOLD','CAMP') AND p_type = 'RAID' THEN
    UPDATE players SET shield_until = NULL WHERE id = me.id;  -- attacking drops your own shield
  END IF;
  v_secs := cf_travel_seconds(src.pos_x, src.pos_y, t.x, t.y, me.alliance_id);

  INSERT INTO marches (player_id, realm_id, march_type, target_type, target_id,
                       start_x, start_y, target_x, target_y, departed_at, arrives_at,
                       troops_json, troop_power, status, camp_id)
  VALUES (me.id, src.home_realm_id, p_type, p_target_type, p_target_id,
          src.pos_x, src.pos_y, t.x, t.y, now(), now() + make_interval(secs => v_secs),
          v_troops, cf_troop_power(v_troops), 'MARCHING', v_camp.id)
  RETURNING id INTO v_id;
  RETURN v_id;
END $$;

CREATE OR REPLACE FUNCTION my_research_caps() RETURNS jsonb
LANGUAGE plpgsql STABLE SECURITY DEFINER SET search_path = public AS $$
DECLARE p players;
BEGIN
  SELECT * INTO p FROM players WHERE id = auth.uid();
  IF NOT FOUND THEN RETURN '{}'::jsonb; END IF;
  RETURN jsonb_build_object('march_slots', cf_march_slots_of(p), 'march_cap', cf_march_cap(p),
    'rally_cap', cf_rally_cap(p), 'beds', cf_player_beds(p), 'vault', cf_vault_safe(p),
    'research_speed', cf_research_speed(p), 'research_power', cf_research_power(p.research));
END $$;

CREATE OR REPLACE FUNCTION cf_stat_snapshot(p players, p_target text DEFAULT 'KINGDOM', p_rally boolean DEFAULT false, p_home boolean DEFAULT false)
RETURNS jsonb LANGUAGE plpgsql STABLE SECURITY DEFINER SET search_path = public AS $$
DECLARE
  r jsonb := coalesce(p.research, '{}'::jsonb); g jsonb := coalesce(p.gear_stats, '{}'::jsonb); t jsonb := coalesce(p.talents, '{}'::jsonb);
  b jsonb; cap jsonb; tot jsonb := '{}'::jsonb; k text; atk0 numeric; def0 numeric; hp0 numeric; heroes numeric := 0; hb jsonb;
BEGIN
  hb := cf_hero_bonus(p, p_home);   -- the leading heroes (part 58)
  -- Lv 25 resource plots: Sawmill +1.5% ranged & siege DEF, Quarry +1.5% infantry & trap HP, Gold Mine +1.5% cavalry & mage ATK
  cap := jsonb_build_object(
    'def_archers', CASE WHEN p.lumber_level >= 25 THEN 1.5 ELSE 0 END, 'def_siege', CASE WHEN p.lumber_level >= 25 THEN 1.5 ELSE 0 END,
    'hp_infantry', CASE WHEN p.quarry_level >= 25 THEN 1.5 ELSE 0 END, 'trap_hp', CASE WHEN p.quarry_level >= 25 THEN 1.5 ELSE 0 END,
    'atk_cavalry', CASE WHEN p.mint_level >= 25 THEN 1.5 ELSE 0 END, 'atk_mages', CASE WHEN p.mint_level >= 25 THEN 1.5 ELSE 0 END);
  atk0 := cf_parts_sum(cf_atk_parts(p, p_target)) + cf_rstat(r, 'atk_global')
          + CASE WHEN p.frenzy_until > now() THEN 5 ELSE 0 END
          + CASE WHEN p.horn_until > now() THEN 10 ELSE 0 END;   -- War Horn (part 61)   -- War Frenzy (part 59)                      -- research, talents, gear, title, VIP, alliance
  def0 := cf_parts_sum(cf_def_parts(p)) + cf_rstat(r, 'def_global') + CASE WHEN p.ward_until > now() THEN 10 ELSE 0 END;   -- Iron Ward
  hp0  := cf_lord_level(p.honor) + CASE WHEN p_home THEN p.keep_level ELSE 0 END                    -- building passive: the Keep guards its own
          + cf_rstat(r, 'hp_global') + cf_gear_stat(g, 'hp_all') + cf_talent_pct(t, 'VITALITY') + heroes
          + cf_title_pct(p.id, 'hp');   -- royal titles (part 60)
  b := jsonb_build_object('atk', atk0 + heroes, 'def', def0 + heroes, 'hp', hp0,
    'dealt', CASE WHEN p_rally THEN 18 ELSE 0 END + cf_rstat(r, 'dealt'),
    'red', cf_rstat(r, 'red'),
    'pierce', cf_rstat(r, 'pierce') + cf_gear_stat(g, 'lethality'),
    'charge', cf_rstat(r, 'charge'), 'breach', cf_rstat(r, 'breach'),
    'trap_hp', cf_rstat(r, 'trap_hp') + (cap->>'trap_hp')::numeric, 'hp_infantry', (cap->>'hp_infantry')::numeric, 'wall_buff', p.wall_level * 3,
    'hp_mages', cf_rstat(r, 'hp_mages'), 'pierce_mages', cf_rstat(r, 'pierce_mages'), 'dealt_mages', cf_rstat(r, 'spell'), 'skill_names', coalesce(hb->'names', '[]'::jsonb));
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
  RETURN tot || jsonb_build_object(
    'battle', b,
    'build_speed', cf_research_bonus(p.id, 'MASONRY'),                                                -- research + Masons + gear + Academy passive + title
    'research_speed', cf_rstat(r, 'research_speed') + GREATEST(p.academy_level, 1)   -- Academy: +1% per level
                      + cf_talent_pct(t, 'SCHOLARS') + cf_gear_stat(g, 'research_speed') + cf_title_pct(p.id, 'research'),
    'train_speed', cf_research_bonus(p.id, 'DRILL_DOCTRINE'),                                         -- research + Drillmasters + gear + VIP
    'march_speed', cf_research_bonus(p.id, 'CARTOGRAPHY'),                                            -- research + gear + VIP
    'march_cap', round((cf_march_base(p.keep_level) + cf_rstat(r, 'march_cap') + cf_talent_pct(t, 'MARSHAL') + coalesce((hb->>'march_cap')::numeric, 0) + cf_title_pct(p.id, 'march_cap'))
                 * (1 + cf_vip_pct(p.id, 'march_cap') / 100.0)),   -- VIP 11: +10%
    'rally_cap', round((cf_rally_base(p.alliance_hall_level) + cf_rstat(r, 'rally_cap')) * (1 + cf_title_pct(p.id, 'rally_cap') / 100.0)),
    'reinforce_cap', cf_embassy_cap(p), 'helps', cf_max_helps(p.embassy_level), 'hero_slots', cf_hero_slots(p.keep_level),
    'watch', p.watchtower_level, 'upkeep', CASE WHEN p.farm_level >= 25 THEN -2 ELSE 0 END, 'free_finish', cf_free_finish_secs(p),
    'trap_cap', cf_player_trap_cap(p), 'wall_hp', cf_wall_hp(p),
    'gather_food', cf_rstat(r, 'gather_food') + cf_talent_pct(t, 'STEWARDS') + cf_gear_stat(g, 'gather_speed') + coalesce((hb->>'gather')::numeric, 0) + cf_title_pct(p.id, 'gather'),
    'gather_timber', cf_rstat(r, 'gather_timber') + cf_talent_pct(t, 'STEWARDS') + cf_gear_stat(g, 'gather_speed') + coalesce((hb->>'gather')::numeric, 0) + cf_title_pct(p.id, 'gather'),
    'gather_stone', cf_rstat(r, 'gather_stone') + cf_talent_pct(t, 'STEWARDS') + cf_gear_stat(g, 'gather_speed') + coalesce((hb->>'gather')::numeric, 0) + cf_title_pct(p.id, 'gather'),
    'gather_gold', cf_rstat(r, 'gather_gold') + cf_talent_pct(t, 'STEWARDS') + cf_gear_stat(g, 'gather_speed') + coalesce((hb->>'gather')::numeric, 0) + cf_title_pct(p.id, 'gather'),
    'production', cf_rstat(r, 'food_yield') + cf_talent_pct(t, 'STEWARDS'),
    'trap_atk', cf_gear_stat(g, 'trap_atk'), 'lethality', cf_rstat(r, 'pierce') + cf_gear_stat(g, 'lethality'),
    'beds', cf_player_beds(p), 'lord_level', cf_lord_level(p.honor), 'heroes', cf_heroes_power(p.id), 'frenzy', p.frenzy_until > now(), 'title', cf_title_of(p.id), 'vip', cf_vip_level(p.vip_points), 'march_slots', cf_march_slots_of(p), 'builder2', cf_has_builder2(p), 'hero_bonus', hb, 'gear_power', cf_gear_stat(g, 'power'));
END $$;

CREATE OR REPLACE FUNCTION claim_daily_chest() RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE p players := cf_me_for_update(); m numeric;
BEGIN
  IF p.daily_day IS DISTINCT FROM cf_today() OR jsonb_array_length(p.daily_claimed) - (CASE WHEN p.daily_claimed ? 'CHEST' THEN 1 ELSE 0 END) < 5 THEN
    RAISE EXCEPTION 'Claim 5 daily quests to open the chest.';
  END IF;
  IF p.daily_claimed ? 'CHEST' THEN RAISE EXCEPTION 'You already opened today''s chest.'; END IF;
  m := 1 + p.keep_level / 10.0;
  PERFORM cf_give_hero_items(p.id, jsonb_build_object(cf_random_hero(2), 1), 100, 5);   -- heroes: an Epic shard, 100 medals, 5 tomes
  UPDATE players SET
    gold = LEAST(gold + round(2000 * m)::bigint, 999999999),
    speedups = speedups + 3,
    gems = LEAST(gems + 300, 999999999),   -- part 61: 300 Gems
    honor = honor + 2 * cf_quest_xp(cf_lord_level(p.honor)),
    daily_claimed = daily_claimed || '"CHEST"'::jsonb
  WHERE id = p.id RETURNING * INTO p;
  RETURN p;
END $$;

CREATE OR REPLACE FUNCTION open_alliance_chests() RETURNS jsonb
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE me players := cf_me_for_update(); c alliance_chests; r record; tot jsonb := '{"chests": 0, "food": 0, "timber": 0, "stone": 0, "gold": 0}';
BEGIN
  FOR c IN SELECT * FROM alliance_chests WHERE player_id = me.id AND opened_at IS NULL ORDER BY created_at LIMIT 50 LOOP
    r := cf_chest_row(c.tier);
    UPDATE players SET food = LEAST(food + r.food, 999999999), timber = LEAST(timber + r.timber, 999999999),
                       stone = LEAST(stone + r.stone, 999999999), gold = LEAST(gold + r.gold, 999999999) WHERE id = me.id;
    PERFORM cf_give_speedups(me.id, r.speed);
    PERFORM cf_give_materials(me.id, r.mats);
    PERFORM cf_give_hero_items(me.id, '{}'::jsonb,   -- skill medals and XP tomes by chest tier
      CASE c.tier WHEN 'BRONZE' THEN 50 WHEN 'IRON' THEN 100 WHEN 'SILVER' THEN 200 WHEN 'GOLD' THEN 400 ELSE 800 END,
      CASE c.tier WHEN 'BRONZE' THEN 2 WHEN 'IRON' THEN 5 WHEN 'SILVER' THEN 10 WHEN 'GOLD' THEN 20 ELSE 40 END);
    PERFORM cf_give_gems(me.id, CASE c.tier WHEN 'BRONZE' THEN 10 WHEN 'IRON' THEN 20 WHEN 'SILVER' THEN 40 WHEN 'GOLD' THEN 80 ELSE 150 END);
    UPDATE alliance_chests SET opened_at = now() WHERE id = c.id;
    tot := tot || jsonb_build_object('chests', (tot->>'chests')::int + 1, 'food', (tot->>'food')::bigint + r.food,
      'timber', (tot->>'timber')::bigint + r.timber, 'stone', (tot->>'stone')::bigint + r.stone, 'gold', (tot->>'gold')::bigint + r.gold);
  END LOOP;
  RETURN tot;
END $$;

