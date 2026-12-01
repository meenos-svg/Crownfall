-- Part 66: Alliance Tech (3 branches), donations, Honor Coins and the Alliance Shop. Run after part 65.
-- The old four alliance techs (Warhorn Logistics, Imperial Harvest, Crimson Vanguard, Citadel Defense) are retired.

-- ===== 66a: tables =====
CREATE TABLE IF NOT EXISTS alliance_tech (
  alliance_id uuid NOT NULL REFERENCES alliances(id) ON DELETE CASCADE,
  node text NOT NULL,
  level int NOT NULL DEFAULT 0,
  xp bigint NOT NULL DEFAULT 0,
  PRIMARY KEY (alliance_id, node)
);
ALTER TABLE alliance_tech ENABLE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS "read alliance tech" ON alliance_tech;
CREATE POLICY "read alliance tech" ON alliance_tech FOR SELECT TO authenticated USING (true);
GRANT SELECT ON alliance_tech TO authenticated;

ALTER TABLE players ADD COLUMN IF NOT EXISTS honor_coins bigint NOT NULL DEFAULT 0;
ALTER TABLE players ADD COLUMN IF NOT EXISTS donate_charges int NOT NULL DEFAULT 20;
ALTER TABLE players ADD COLUMN IF NOT EXISTS donate_at timestamptz NOT NULL DEFAULT now();
ALTER TABLE players DROP CONSTRAINT IF EXISTS players_honor_coins_check;
ALTER TABLE players ADD CONSTRAINT players_honor_coins_check CHECK (honor_coins >= 0);

-- ===== 66b: the tree =====
-- Branch, max level and the value at each level.
CREATE OR REPLACE FUNCTION cf_atech_value(p_node text, p_level int) RETURNS numeric
LANGUAGE sql IMMUTABLE AS $$
  SELECT CASE WHEN coalesce(p_level, 0) < 1 THEN 0 ELSE (CASE p_node
    WHEN 'GRAND_CHARTER'     THEN ARRAY[15, 30, 50]               -- extra members (50 -> 100)
    WHEN 'BROTHERHOOD_HELPS' THEN ARRAY[20, 30, 40, 50, 60]       -- extra seconds per help
    WHEN 'SHARED_BLUEPRINTS' THEN ARRAY[1, 2, 3, 4, 5, 6, 7, 8, 9, 10]   -- construction & research speed %
    WHEN 'BANNER_EXPANSION'  THEN ARRAY[10, 20, 30]               -- extra banners (10 -> 40)
    WHEN 'HOMELAND_HARVEST'  THEN ARRAY[5, 10, 15, 20, 25]        -- gathering in alliance territory %
    WHEN 'TAX_HAVEN'         THEN ARRAY[2, 4, 6, 8, 10]           -- trade tax cut %
    WHEN 'WARHORN_ASSEMBLY'  THEN ARRAY[5, 10, 15, 20, 25]        -- rally march speed %
    WHEN 'COALITION_PHALANX' THEN ARRAY[5, 10, 15]                -- rally capacity %
    WHEN 'TURF_SUPREMACY'    THEN ARRAY[2, 4, 6, 8, 10]           -- ATK / DEF / HP inside alliance territory %
    END)[p_level] END
$$;
CREATE OR REPLACE FUNCTION cf_atech_max(p_node text) RETURNS int
LANGUAGE sql IMMUTABLE AS $$
  SELECT CASE WHEN p_node IN ('GRAND_CHARTER', 'BANNER_EXPANSION', 'COALITION_PHALANX') THEN 3
              WHEN p_node = 'SHARED_BLUEPRINTS' THEN 10
              WHEN p_node IN ('BROTHERHOOD_HELPS', 'HOMELAND_HARVEST', 'TAX_HAVEN', 'WARHORN_ASSEMBLY', 'TURF_SUPREMACY') THEN 5 END
$$;
CREATE OR REPLACE FUNCTION cf_atech_nodes() RETURNS text[]
LANGUAGE sql IMMUTABLE AS $$ SELECT ARRAY['GRAND_CHARTER', 'BROTHERHOOD_HELPS', 'SHARED_BLUEPRINTS', 'BANNER_EXPANSION', 'HOMELAND_HARVEST',
  'TAX_HAVEN', 'WARHORN_ASSEMBLY', 'COALITION_PHALANX', 'TURF_SUPREMACY'] $$;
-- Node XP to reach a level: 3,000 x 1.5^(level-1); the 3-level nodes cost double.
CREATE OR REPLACE FUNCTION cf_atech_need(p_node text, p_level int) RETURNS bigint
LANGUAGE sql IMMUTABLE AS $$
  SELECT round(3000 * power(1.5, GREATEST(p_level, 1) - 1) * CASE WHEN cf_atech_max(p_node) = 3 THEN 2 ELSE 1 END)::bigint
$$;

CREATE OR REPLACE FUNCTION cf_atech_level(p_alliance uuid, p_node text) RETURNS int
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT coalesce((SELECT level FROM alliance_tech WHERE alliance_id = p_alliance AND node = p_node), 0)
$$;
-- A lord's value from his alliance's tech (0 without an alliance).
CREATE OR REPLACE FUNCTION cf_atech(p_player uuid, p_node text) RETURNS numeric
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT coalesce((SELECT cf_atech_value(p_node, cf_atech_level(alliance_id, p_node)) FROM players WHERE id = p_player AND alliance_id IS NOT NULL), 0)
$$;
REVOKE ALL ON FUNCTION cf_atech(uuid, text), cf_atech_level(uuid, text) FROM PUBLIC, anon, authenticated;

CREATE OR REPLACE FUNCTION cf_member_cap(p_alliance uuid) RETURNS int
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT 50 + cf_atech_value('GRAND_CHARTER', cf_atech_level(p_alliance, 'GRAND_CHARTER'))::int
$$;

-- The old alliance techs no longer give anything.
CREATE OR REPLACE FUNCTION cf_tech_level(p_alliance uuid, p_kind text) RETURNS int LANGUAGE sql STABLE AS $$ SELECT 0 $$;
CREATE OR REPLACE FUNCTION contribute_alliance_tech(p_tech text) RETURNS text
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
BEGIN RAISE EXCEPTION 'Alliance tech has a new tree: donate from the Alliance Tech screen.'; END $$;

-- ===== 66c: Honor Coins, donations and research =====
CREATE OR REPLACE FUNCTION cf_give_honor_coins(p_id uuid, p_n int) RETURNS void
LANGUAGE sql SECURITY DEFINER SET search_path = public AS $$
  UPDATE players SET honor_coins = LEAST(honor_coins + p_n, 999999999) WHERE id = p_id
$$;
CREATE OR REPLACE FUNCTION cf_spend_honor(p_id uuid, p_n int) RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
BEGIN
  UPDATE players SET honor_coins = honor_coins - p_n WHERE id = p_id AND honor_coins >= p_n;
  IF NOT FOUND THEN RAISE EXCEPTION 'Not enough Honor Coins: this costs %.', to_char(p_n, 'FM999,999'); END IF;
END $$;
REVOKE ALL ON FUNCTION cf_give_honor_coins(uuid, int), cf_spend_honor(uuid, int) FROM PUBLIC, anon, authenticated;

-- Donation charges: 1 every 30 minutes, up to 20.
CREATE OR REPLACE FUNCTION cf_donate_charges(p players) RETURNS int
LANGUAGE sql STABLE AS $$
  SELECT LEAST(20, p.donate_charges + floor(GREATEST(extract(epoch FROM now() - p.donate_at), 0) / 1800)::int)
$$;

-- Donate to a node: RES = 5,000 Food, 5,000 Wood, 1,000 Stone for 100 XP and 600 Honor Coins;
-- GEMS = 20 Gems for 300 XP and 1,800 Honor Coins. Each uses one charge.
CREATE OR REPLACE FUNCTION donate_alliance_tech(p_node text, p_pay text DEFAULT 'RES') RETURNS jsonb
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE me players := cf_me_for_update(); n text := upper(coalesce(p_node, '')); ch int; t alliance_tech; v_xp int; coins int; need bigint;
BEGIN
  IF me.alliance_id IS NULL THEN RAISE EXCEPTION 'Join an alliance first.'; END IF;
  IF NOT n = ANY (cf_atech_nodes()) THEN RAISE EXCEPTION 'Unknown alliance tech.'; END IF;
  ch := cf_donate_charges(me);
  IF ch < 1 THEN RAISE EXCEPTION 'No donations left: one comes back every 30 minutes.'; END IF;
  INSERT INTO alliance_tech (alliance_id, node) VALUES (me.alliance_id, n) ON CONFLICT DO NOTHING;
  SELECT * INTO t FROM alliance_tech WHERE alliance_id = me.alliance_id AND node = n FOR UPDATE;
  IF t.level >= cf_atech_max(n) THEN RAISE EXCEPTION 'That tech is maxed.'; END IF;
  need := cf_atech_need(n, t.level + 1);
  IF t.xp >= need THEN RAISE EXCEPTION 'That tech is full: an officer or the leader can research it now.'; END IF;
  IF upper(coalesce(p_pay, 'RES')) = 'GEMS' THEN
    PERFORM cf_spend_gems(me.id, 20); v_xp := 300; coins := 1800;
  ELSE
    IF me.food < 5000 OR me.timber < 5000 OR me.stone < 1000 THEN RAISE EXCEPTION 'A donation costs 5,000 Food, 5,000 Wood and 1,000 Stone.'; END IF;
    UPDATE players SET food = food - 5000, timber = timber - 5000, stone = stone - 1000 WHERE id = me.id;
    v_xp := 100; coins := 600;
  END IF;
  UPDATE players SET donate_charges = ch - 1, donate_at = CASE WHEN ch >= 20 THEN now() ELSE donate_at + make_interval(secs => 1800 * (ch - donate_charges)) END,
                     tech_given = tech_given + 1
   WHERE id = me.id;
  PERFORM cf_give_honor_coins(me.id, coins);
  UPDATE alliance_tech SET xp = LEAST(xp + v_xp, need) WHERE alliance_id = me.alliance_id AND node = n RETURNING * INTO t;
  RETURN jsonb_build_object('xp', t.xp, 'need', need, 'coins', coins, 'charges', ch - 1);
END $$;

-- R4 / R5 (officers and the leader) research a full node.
CREATE OR REPLACE FUNCTION research_alliance_tech(p_node text) RETURNS jsonb
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE me players := cf_me_for_update(); n text := upper(coalesce(p_node, '')); t alliance_tech; need bigint;
BEGIN
  IF me.alliance_role NOT IN ('LEADER', 'OFFICER') THEN RAISE EXCEPTION 'Only officers and the leader research alliance tech.'; END IF;
  SELECT * INTO t FROM alliance_tech WHERE alliance_id = me.alliance_id AND node = n FOR UPDATE;
  IF NOT FOUND THEN RAISE EXCEPTION 'Nobody has donated to that tech yet.'; END IF;
  IF t.level >= cf_atech_max(n) THEN RAISE EXCEPTION 'That tech is maxed.'; END IF;
  need := cf_atech_need(n, t.level + 1);
  IF t.xp < need THEN RAISE EXCEPTION 'Needs % more donation XP.', need - t.xp; END IF;
  UPDATE alliance_tech SET level = level + 1, xp = 0 WHERE alliance_id = me.alliance_id AND node = n RETURNING * INTO t;
  PERFORM cf_system_message(me.alliance_id, format('%s researched %s to level %s.', me.username, initcap(replace(n, '_', ' ')), t.level));
  RETURN my_alliance_tech();
END $$;

CREATE OR REPLACE FUNCTION my_alliance_tech() RETURNS jsonb
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT jsonb_build_object('charges', cf_donate_charges(p),
    'next_charge', CASE WHEN cf_donate_charges(p) < 20 THEN p.donate_at + make_interval(secs => 1800 * (cf_donate_charges(p) - p.donate_charges + 1)) END,
    'honor_coins', p.honor_coins, 'can_research', p.alliance_role IN ('LEADER', 'OFFICER'), 'member_cap', cf_member_cap(p.alliance_id),
    'nodes', (SELECT jsonb_agg(jsonb_build_object('node', k, 'level', coalesce(t.level, 0), 'max', cf_atech_max(k), 'xp', coalesce(t.xp, 0),
        'need', CASE WHEN coalesce(t.level, 0) < cf_atech_max(k) THEN cf_atech_need(k, coalesce(t.level, 0) + 1) END,
        'value', cf_atech_value(k, coalesce(t.level, 0)), 'next', cf_atech_value(k, coalesce(t.level, 0) + 1)) ORDER BY o)
      FROM unnest(cf_atech_nodes()) WITH ORDINALITY u(k, o) LEFT JOIN alliance_tech t ON t.alliance_id = p.alliance_id AND t.node = u.k))
    FROM players p WHERE p.id = auth.uid()
$$;
REVOKE ALL ON FUNCTION donate_alliance_tech(text, text), research_alliance_tech(text), my_alliance_tech() FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION donate_alliance_tech(text, text), research_alliance_tech(text), my_alliance_tech() TO authenticated;

-- Honor Coins for joining rallies (500 each).
CREATE OR REPLACE FUNCTION cf_honor_on_rally() RETURNS trigger
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
BEGIN PERFORM cf_give_honor_coins(NEW.player_id, 500); RETURN NEW; END $$;
DROP TRIGGER IF EXISTS trg_honor_rally ON rally_participants;
CREATE TRIGGER trg_honor_rally AFTER INSERT ON rally_participants FOR EACH ROW EXECUTE FUNCTION cf_honor_on_rally();

-- ===== 66d: the Alliance Shop (Honor Coins) =====
CREATE OR REPLACE FUNCTION cf_honor_price(p_item text) RETURNS int
LANGUAGE sql IMMUTABLE AS $$
  SELECT CASE upper(p_item)
    WHEN 'SHIELD_8H' THEN 25000 WHEN 'SHIELD_24H' THEN 60000
    WHEN 'TELEPORT_RANDOM' THEN 20000 WHEN 'TELEPORT_TERRITORY' THEN 35000 WHEN 'TELEPORT_PRECISE' THEN 75000
    WHEN 'CLOAK_24H' THEN 30000 WHEN 'WAR_HORN_4H' THEN 15000 WHEN 'IRON_WARD_4H' THEN 15000
    WHEN 'MARCH_RECALL' THEN 8000 WHEN 'RALLY_RECALL' THEN 50000
    WHEN 'SPEEDUP_5' THEN 1500 WHEN 'SPEEDUP_15' THEN 4000 WHEN 'SPEEDUP_60' THEN 15000
    WHEN 'BUILDER_HAMMER' THEN 12000 WHEN 'TALENT_RESET' THEN 40000 END
$$;

-- Shields: the checks and the extension, without paying.
CREATE OR REPLACE FUNCTION cf_apply_shield(p_id uuid, p_hours int) RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE p players; v_from timestamptz; v_end timestamptz;
BEGIN
  SELECT * INTO p FROM players WHERE id = p_id FOR UPDATE;
  IF cf_in_black_soil(p.pos_x, p.pos_y) THEN RAISE EXCEPTION 'No Peace Shields on the Black Soil.'; END IF;
  IF p.frenzy_until > now() THEN
    RAISE EXCEPTION 'War Frenzy: no Peace Shield until % min after your last scout or attack.', ceil(extract(epoch FROM p.frenzy_until - now()) / 60);
  END IF;
  IF p_hours NOT IN (8, 24, 72) THEN RAISE EXCEPTION 'Choose an 8-hour, 24-hour or 3-day shield.'; END IF;
  v_from := GREATEST(coalesce(p.shield_until, now()), now());
  v_end := v_from + make_interval(hours => p_hours);
  IF v_end > now() + interval '30 days' THEN
    RAISE EXCEPTION 'Shields stack up to 30 days. You have % left.', to_char(v_from - now(), 'DD"d" HH24"h"');
  END IF;
  UPDATE players SET shield_until = v_end WHERE id = p_id;
END $$;
REVOKE ALL ON FUNCTION cf_apply_shield(uuid, int) FROM PUBLIC, anon, authenticated;

CREATE OR REPLACE FUNCTION activate_shield(p_hours int) RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE p players := cf_me_for_update();
BEGIN
  IF p.gems < (CASE p_hours WHEN 8 THEN 500 WHEN 24 THEN 1200 ELSE 3000 END) THEN
    RAISE EXCEPTION 'Not enough Gems: this costs %.', to_char(CASE p_hours WHEN 8 THEN 500 WHEN 24 THEN 1200 ELSE 3000 END, 'FM999,999');
  END IF;
  PERFORM cf_apply_shield(p.id, p_hours);
  PERFORM cf_spend_gems(p.id, CASE p_hours WHEN 8 THEN 500 WHEN 24 THEN 1200 ELSE 3000 END);
  SELECT * INTO p FROM players WHERE id = p.id;
  RETURN p;
END $$;

DROP FUNCTION IF EXISTS gem_shop_buy(text, jsonb);
CREATE OR REPLACE FUNCTION gem_shop_buy(p_item text, p_arg jsonb DEFAULT '{}'::jsonb, p_pay text DEFAULT 'GEMS') RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE me players := cf_me_for_update(); it text := upper(coalesce(p_item, '')); honor boolean := upper(coalesce(p_pay, 'GEMS')) = 'HONOR';
        price int := CASE WHEN upper(coalesce(p_pay, 'GEMS')) = 'HONOR' THEN cf_honor_price(it) ELSE cf_gem_price(it) END; m marches; r rallies; rp rally_participants; hrs int;
BEGIN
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
  IF honor THEN PERFORM cf_spend_honor(me.id, price); ELSE PERFORM cf_spend_gems(me.id, price); END IF;
  SELECT * INTO me FROM players WHERE id = me.id;
  RETURN me;
END $$;
REVOKE ALL ON FUNCTION gem_shop_buy(text, jsonb, text) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION gem_shop_buy(text, jsonb, text) TO authenticated;

-- ===== 66e: the tech at work =====
CREATE OR REPLACE FUNCTION join_alliance(p_alliance uuid, p_invite uuid DEFAULT NULL)
RETURNS void LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE
  p players := cf_me_for_update();
  a alliances;
  v_invited boolean;
BEGIN
  IF p.alliance_id IS NOT NULL THEN RAISE EXCEPTION 'You are already in an alliance.'; END IF;
  SELECT * INTO a FROM alliances WHERE id = p_alliance FOR UPDATE;
  IF NOT FOUND THEN RAISE EXCEPTION 'That alliance no longer exists.'; END IF;
  IF a.realm_id <> p.home_realm_id THEN RAISE EXCEPTION 'That alliance is in another realm.'; END IF;
  IF (SELECT count(*) FROM players WHERE alliance_id = a.id) >= cf_member_cap(a.id) THEN
    RAISE EXCEPTION 'This alliance is full (% members; Grand Charter raises it).', cf_member_cap(a.id);
  END IF;
  v_invited := EXISTS (SELECT 1 FROM alliance_invites WHERE alliance_id = a.id AND target_id = p.id AND status = 'PENDING');
  IF NOT a.open_join AND NOT v_invited THEN RAISE EXCEPTION 'This alliance is invite-only.'; END IF;
  UPDATE players SET alliance_id = a.id, alliance_role = 'MEMBER' WHERE id = p.id;
  UPDATE alliance_invites SET status = 'ACCEPTED' WHERE alliance_id = a.id AND target_id = p.id AND status = 'PENDING';
  UPDATE alliance_invites SET status = 'EXPIRED' WHERE target_id = p.id AND status = 'PENDING';
  PERFORM cf_system_message(a.id, p.username || ' swore fealty to [' || a.tag || ']!');
END $$;

CREATE OR REPLACE FUNCTION respond_application(p_application uuid, p_accept boolean)
RETURNS void LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE p players := cf_me_for_update(); ap alliance_applications; t players; a alliances;
BEGIN
  IF cf_rank_of(p) < 4 THEN RAISE EXCEPTION 'Only R4 and R5 can answer join requests.'; END IF;
  SELECT * INTO ap FROM alliance_applications WHERE id = p_application AND status = 'PENDING' FOR UPDATE;
  IF NOT FOUND OR ap.alliance_id <> p.alliance_id THEN RAISE EXCEPTION 'That request has already been answered.'; END IF;
  IF NOT p_accept THEN
    UPDATE alliance_applications SET status = 'DECLINED', decided_by = p.username WHERE id = ap.id;
    RETURN;
  END IF;
  SELECT * INTO a FROM alliances WHERE id = ap.alliance_id FOR UPDATE;
  SELECT * INTO t FROM players WHERE id = ap.player_id FOR UPDATE;
  IF t.alliance_id IS NOT NULL THEN
    UPDATE alliance_applications SET status = 'CANCELLED' WHERE id = ap.id;
    RAISE EXCEPTION '% has already joined another alliance.', t.username;
  END IF;
  IF (SELECT count(*) FROM players WHERE alliance_id = a.id) >= cf_member_cap(a.id) THEN
    RAISE EXCEPTION 'The alliance is full (% members).', cf_member_cap(a.id);
  END IF;
  UPDATE players SET alliance_id = a.id, alliance_role = 'MEMBER' WHERE id = t.id;
  UPDATE alliance_applications SET status = 'ACCEPTED', decided_by = p.username WHERE id = ap.id;
  UPDATE alliance_applications SET status = 'CANCELLED' WHERE player_id = t.id AND status = 'PENDING';
  UPDATE alliance_invites SET status = 'EXPIRED' WHERE target_id = t.id AND status = 'PENDING';
  PERFORM cf_system_message(a.id, format('%s welcomed %s into [%s]!', p.username, t.username, a.tag));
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
  ELSE
    IF t.research_key IS DISTINCT FROM h.target OR t.research_ends_at <= now() THEN RETURN 0; END IF;
    left_s := extract(epoch FROM t.research_ends_at - now());
  END IF;
  cut := ceil(LEAST(GREATEST(60, left_s * 0.01) + cf_atech(t.id, 'BROTHERHOOD_HELPS'), left_s))::int;   -- + Brotherhood Helps (part 66)
  IF h.kind = 'BUILD' THEN UPDATE players SET build_ends_at = build_ends_at - make_interval(secs => cut) WHERE id = t.id;
  ELSE UPDATE players SET research_ends_at = research_ends_at - make_interval(secs => cut) WHERE id = t.id; END IF;
  UPDATE alliance_helps SET helpers = helpers || p_helper WHERE id = h.id;
  PERFORM cf_give_honor_coins(p_helper, 30);   -- 30 Honor Coins per help
  RETURN cut;
END $$;

CREATE OR REPLACE FUNCTION cf_trade_tax(p players) RETURNS numeric
LANGUAGE sql STABLE AS $$ SELECT GREATEST(20 - cf_rstat(p.research, 'trade_tax') - cf_atech(p.id, 'TAX_HAVEN'), 0) $$;

-- How much you can send a day (before tax): 100,000 per Alliance Hall level.
CREATE OR REPLACE FUNCTION cf_trade_daily_cap(p players) RETURNS bigint
LANGUAGE sql STABLE AS $$ SELECT 100000::bigint * GREATEST(p.alliance_hall_level, 1) $$;

CREATE OR REPLACE FUNCTION cf_trade_sent_today(p_player uuid) RETURNS bigint
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT coalesce(sum(food + timber + stone + gold), 0)::bigint FROM trade_log
   WHERE sender_id = p_player AND created_at >= date_trunc('day', now() AT TIME ZONE 'UTC') AT TIME ZONE 'UTC'
$$;

CREATE OR REPLACE FUNCTION cf_rally_cap(p players) RETURNS bigint
LANGUAGE sql STABLE AS $$
  SELECT LEAST(round((cf_rally_base(p.alliance_hall_level) + cf_rstat(p.research, 'rally_cap')) * (1 + (cf_title_pct(p.id, 'rally_cap') + cf_atech(p.id, 'COALITION_PHALANX')) / 100.0)),
               cf_cap('rally_cap'))::bigint
$$;

CREATE OR REPLACE FUNCTION cf_research_bonus(p_player uuid, p_key text) RETURNS numeric
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT CASE p_key WHEN 'MASONRY' THEN LEAST(b + cf_atech(p_player, 'SHARED_BLUEPRINTS'), cf_cap('build_speed')) WHEN 'DRILL_DOCTRINE' THEN LEAST(b, cf_cap('train_speed')) ELSE b END
    FROM (SELECT cf_research_bonus_raw(p_player, p_key) AS b) x
$$;

CREATE OR REPLACE FUNCTION cf_stat_snapshot(p players, p_target text DEFAULT 'KINGDOM', p_rally boolean DEFAULT false, p_home boolean DEFAULT false)
RETURNS jsonb LANGUAGE plpgsql STABLE SECURITY DEFINER SET search_path = public AS $$
DECLARE
  r jsonb := coalesce(p.research, '{}'::jsonb); g jsonb := coalesce(p.gear_stats, '{}'::jsonb); t jsonb := coalesce(p.talents, '{}'::jsonb);
  b jsonb; res jsonb; c text; cap jsonb; tot jsonb := '{}'::jsonb; k text; atk0 numeric; def0 numeric; hp0 numeric; heroes numeric := 0; hb jsonb;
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
    'march_speed', cf_research_bonus(p.id, 'CARTOGRAPHY') + coalesce((hb->>'march_speed')::numeric, 0),                                            -- research + gear + VIP
    'march_cap', round((cf_march_base(p.keep_level) + cf_rstat(r, 'march_cap') + cf_talent_pct(t, 'MARSHAL') + coalesce((hb->>'march_cap')::numeric, 0) + cf_title_pct(p.id, 'march_cap'))
                 * (1 + cf_vip_pct(p.id, 'march_cap') / 100.0)),   -- VIP 11: +10%
    'rally_cap', round((cf_rally_base(p.alliance_hall_level) + cf_rstat(r, 'rally_cap')) * (1 + (cf_title_pct(p.id, 'rally_cap') + cf_atech(p.id, 'COALITION_PHALANX')) / 100.0)),
    'reinforce_cap', cf_embassy_cap(p), 'helps', cf_max_helps(p.embassy_level), 'hero_slots', cf_hero_slots(p.keep_level),
    'watch', p.watchtower_level, 'upkeep', CASE WHEN p.farm_level >= 25 THEN -2 ELSE 0 END, 'free_finish', cf_free_finish_secs(p),
    'trap_cap', cf_player_trap_cap(p), 'wall_hp', cf_wall_hp(p),
    'gather_food', cf_rstat(r, 'gather_food') + cf_talent_pct(t, 'STEWARDS') + cf_gear_stat(g, 'gather_speed') + coalesce((hb->>'gather_food')::numeric, 0) + cf_title_pct(p.id, 'gather'),
    'gather_timber', cf_rstat(r, 'gather_timber') + cf_talent_pct(t, 'STEWARDS') + cf_gear_stat(g, 'gather_speed') + coalesce((hb->>'gather_timber')::numeric, 0) + cf_title_pct(p.id, 'gather'),
    'gather_stone', cf_rstat(r, 'gather_stone') + cf_talent_pct(t, 'STEWARDS') + cf_gear_stat(g, 'gather_speed') + coalesce((hb->>'gather_stone')::numeric, 0) + cf_title_pct(p.id, 'gather'),
    'gather_gold', cf_rstat(r, 'gather_gold') + cf_talent_pct(t, 'STEWARDS') + cf_gear_stat(g, 'gather_speed') + coalesce((hb->>'gather_gold')::numeric, 0) + cf_title_pct(p.id, 'gather'),
    'production', cf_rstat(r, 'food_yield') + cf_talent_pct(t, 'STEWARDS'),
    'trap_atk', cf_gear_stat(g, 'trap_atk') + coalesce((hb->>'trap_atk')::numeric, 0),
    'lethality', cf_rstat(r, 'pierce') + cf_gear_stat(g, 'lethality') + coalesce((hb->>'lethality')::numeric, 0),
    'beds', cf_player_beds(p), 'lord_level', cf_lord_level(p.honor), 'heroes', cf_heroes_power(p.id), 'frenzy', p.frenzy_until > now(), 'title', cf_title_of(p.id), 'rally_speed', cf_atech(p.id, 'WARHORN_ASSEMBLY'), 'vip', cf_vip_level(p.vip_points), 'march_slots', cf_march_slots_of(p), 'builder2', cf_has_builder2(p), 'hero_bonus', hb, 'gear_power', cf_gear_stat(g, 'power'));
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

CREATE OR REPLACE FUNCTION launch_rally(p_target_type text, p_target_id text,
  p_infantry bigint, p_cavalry bigint, p_archers bigint, p_siege bigint,
  p_wait_seconds int DEFAULT 60) RETURNS uuid
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE
  me players := cf_me_for_update();
  t record; v_troops jsonb; v_secs int; v_wait int; v_id uuid; v_power bigint; v_def bigint;
BEGIN
  IF me.alliance_id IS NULL THEN RAISE EXCEPTION 'Join an alliance to sound a War Rally.'; END IF;
  IF p_target_type NOT IN ('KINGDOM','BASTION','DRAGON','BOSS','LANDMARK') THEN
    RAISE EXCEPTION 'Rallies target kingdoms, bastions, rally bosses, the Sovereign Citadel or the dragon.';
  END IF;
  IF (SELECT count(*) FROM rallies WHERE alliance_id = me.alliance_id
        AND status IN ('GATHERING','MARCHING')) >= 3 THEN
    RAISE EXCEPTION 'Your alliance already has 3 rallies under way.';
  END IF;
  IF EXISTS (SELECT 1 FROM rallies WHERE leader_id = me.id AND status IN ('GATHERING','MARCHING')) THEN
    RAISE EXCEPTION 'You are already leading a rally.';
  END IF;

  IF p_target_type = 'LANDMARK' THEN
    IF (SELECT kind FROM landmarks WHERE id = p_target_id) IS DISTINCT FROM 'CITADEL' THEN
      RAISE EXCEPTION 'Only the Sovereign Citadel can be rallied.';
    END IF;
    t := cf_landmark_target(me, 'RAID', p_target_id);
    v_def := cf_landmark_defense(p_target_id);
  ELSIF p_target_type = 'BOSS' THEN
    t := cf_spawn_target(me, 'RALLY', p_target_id);
    v_def := t.defense;
  ELSIF p_target_type = 'DRAGON' THEN
    t := cf_dragon_target(me, p_target_id);
    v_def := t.hp;
  ELSE
    t := cf_war_target(me, p_target_type, p_target_id);
    v_def := t.defense;
  END IF;
  v_troops := cf_take_troops(me, p_infantry, p_cavalry, p_archers, p_siege);
  IF p_target_type = 'KINGDOM' THEN
    UPDATE players SET shield_until = NULL WHERE id = me.id;
  END IF;
  v_wait := CASE WHEN p_target_type = 'BOSS' THEN CASE WHEN coalesce(p_wait_seconds, 300) > 450 THEN 600 ELSE 300 END   -- boss: 5 or 10 minutes
                ELSE LEAST(GREATEST(coalesce(p_wait_seconds, 60), 30), 300) END;
  v_secs := cf_travel_seconds(me.pos_x, me.pos_y, t.x, t.y, me.alliance_id);
  v_secs := GREATEST(ceil(v_secs / (1 + cf_atech(me.id, 'WARHORN_ASSEMBLY') / 100.0))::int, 3);   -- Warhorn Assembly (part 66)
  v_power := cf_troop_power(v_troops);

  INSERT INTO rallies (alliance_id, leader_id, realm_id, target_type, target_id, target_name,
                       target_x, target_y, total_power, target_power, launch_at, arrives_at, travel_seconds)
  VALUES (me.alliance_id, me.id, me.home_realm_id, p_target_type, p_target_id, left(t.tname, 48),
          t.x, t.y, v_power, v_def, now() + make_interval(secs => v_wait),
          now() + make_interval(secs => v_wait + v_secs), v_secs)
  RETURNING id INTO v_id;
  INSERT INTO rally_participants (rally_id, player_id, troops_json, power) VALUES (v_id, me.id, v_troops, v_power);

  PERFORM cf_system_message(me.alliance_id,
    left(format('WAR RALLY! %s calls the alliance against %s. Join within %s seconds!', me.username, t.tname, v_wait), 300),
    'RALLY');
  RETURN v_id;
END $$;

CREATE OR REPLACE FUNCTION cf_accrue_player(p_id uuid) RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE
  p players; y numeric := 1;
  f bigint := 0; t bigint := 0; s bigint := 0; g bigint := 0; eat bigint := 0;
BEGIN
  SELECT * INTO p FROM players WHERE id = p_id FOR UPDATE;
  IF NOT FOUND OR p.is_bot THEN RETURN; END IF;
  -- at most every 30 seconds, so rounding never eats production
  IF LEAST(p.harvest_food_at, p.harvest_timber_at, p.harvest_stone_at, p.harvest_gold_at) > now() - interval '30 seconds' THEN RETURN; END IF;
  f := cf_made_since(round(cf_yield_base('FOOD',   p.farm_level)   * (y + cf_research_bonus(p.id, 'FOOD_YIELD')   / 100))::bigint, p.harvest_food_at);
  t := cf_made_since(round(cf_yield_base('TIMBER', p.lumber_level) * (y + cf_research_bonus(p.id, 'TIMBER_YIELD') / 100))::bigint, p.harvest_timber_at);
  s := cf_made_since(round(cf_yield_base('STONE',  p.quarry_level) * (p.keep_level >= 5)::int * (y + cf_research_bonus(p.id, 'STONE_YIELD')  / 100))::bigint, p.harvest_stone_at);
  g := cf_made_since(round(cf_yield_base('GOLD',   p.mint_level) * (p.keep_level >= 12)::int   * (y + cf_research_bonus(p.id, 'GOLD_YIELD')   / 100))::bigint, p.harvest_gold_at);
  -- army upkeep over the same stretch (at most 10 hours, like production); loose Food stops at 0 (part 64)
  eat := round(cf_upkeep_hour(p) * LEAST(GREATEST(extract(epoch FROM now() - p.harvest_food_at), 0), 36000) / 3600.0)::bigint;
  UPDATE players SET
    food   = GREATEST(LEAST(food + GREATEST(f, 0), 999999999) - eat, 0),
    timber = LEAST(timber + GREATEST(t, 0), 999999999),
    stone  = LEAST(stone  + GREATEST(s, 0), 999999999),
    gold   = LEAST(gold   + GREATEST(g, 0), 999999999),
    harvest_food_at = now(), harvest_timber_at = now(), harvest_stone_at = now(), harvest_gold_at = now(),
    last_harvest_at = now()
  WHERE id = p.id;
END $$;
