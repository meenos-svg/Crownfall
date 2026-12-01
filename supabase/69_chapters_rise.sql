-- Part 69: Chapters 1-15, the 7-day "Rise of the Citadel" event and an item bag for shop items. Run after part 68.

-- ===== 69a: lifetime counters, items =====
ALTER TABLE players ADD COLUMN IF NOT EXISTS lifetime jsonb NOT NULL DEFAULT '{}'::jsonb;   -- {"TRAIN": n, "MONSTER": n, ...}
ALTER TABLE players ADD COLUMN IF NOT EXISTS chapter int NOT NULL DEFAULT 1;                 -- the chapter being worked on (16 = all done)
ALTER TABLE players ADD COLUMN IF NOT EXISTS rise_claimed jsonb NOT NULL DEFAULT '[]'::jsonb; -- claimed 7-day tasks and milestones
ALTER TABLE players ADD COLUMN IF NOT EXISTS items jsonb NOT NULL DEFAULT '{}'::jsonb;        -- shop items to use later {"SHIELD_8H": 1}
ALTER TABLE players ADD COLUMN IF NOT EXISTS starter_skin boolean NOT NULL DEFAULT false;    -- Rise of the Citadel castle skin (+2% HP)

CREATE OR REPLACE FUNCTION cf_life_add(l jsonb, p_kind text, p_amt numeric) RETURNS jsonb
LANGUAGE sql IMMUTABLE AS $$
  SELECT CASE WHEN coalesce(p_amt, 0) <= 0 OR p_kind = 'NONE' THEN l
              ELSE l || jsonb_build_object(p_kind, coalesce((l->>p_kind)::numeric, 0) + p_amt) END
$$;

-- cf_emit now also keeps lifetime counts (chapters and the 7-day event read them).
CREATE OR REPLACE FUNCTION cf_emit(p_player uuid, p_kind text, p_amt numeric DEFAULT 1) RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
BEGIN
  IF p_player IS NULL THEN RETURN; END IF;
  UPDATE players SET activity = cf_act_apply(activity, p_kind, p_amt, keep_level), lifetime = cf_life_add(lifetime, p_kind, p_amt)
   WHERE id = p_player AND NOT is_bot;
END $$;
REVOKE ALL ON FUNCTION cf_emit(uuid, text, numeric) FROM PUBLIC, anon, authenticated;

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
  mins := GREATEST(OLD.speedup_5 - NEW.speedup_5, 0) * 5 + GREATEST(OLD.speedup_15 - NEW.speedup_15, 0) * 15 + GREATEST(OLD.speedups - NEW.speedups, 0) * 60;
  IF mins > 0 THEN
    IF NEW.build_ends_at < OLD.build_ends_at OR NEW.build2_ends_at < OLD.build2_ends_at THEN
      NEW.activity := cf_act_apply(NEW.activity, 'BUILD', 1, NEW.keep_level);
    ELSIF NEW.research_ends_at < OLD.research_ends_at THEN
      NEW.activity := cf_act_apply(NEW.activity, 'RESEARCH', 1, NEW.keep_level);
    END IF;
  END IF;
  RETURN NEW;
END $$;

-- Scouting a castle and Tavern pulls count too.
CREATE OR REPLACE FUNCTION cf_life_on_scout() RETURNS trigger
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$ BEGIN PERFORM cf_emit(NEW.scout_id, 'SCOUT', 1); RETURN NEW; END $$;
DROP TRIGGER IF EXISTS trg_life_scout ON scout_reports;
CREATE TRIGGER trg_life_scout AFTER INSERT ON scout_reports FOR EACH ROW EXECUTE FUNCTION cf_life_on_scout();

-- ===== 69b: task checks =====
-- A task key, what you have, what you need, and its label. Keys:
--   KEEP:n  BLD:<building>:n  TIER:<class>:n  RES:<research>:n  ALLIANCE  LIFE:<event>:n  CLASSES:n  MONLV:n
--   GEAR:<grade>:n  POWER:n  SLOTS:n  HEROES:n  STARS:n  HEROLV:n  TRAPT:<tier>:n
CREATE OR REPLACE FUNCTION cf_task_check(p players, p_key text, OUT have numeric, OUT need numeric, OUT label text)
LANGUAGE plpgsql STABLE SECURITY DEFINER SET search_path = public AS $$
DECLARE a text[] := string_to_array(p_key, ':'); k text; n numeric; cls text;
BEGIN
  need := CASE WHEN array_length(a, 1) > 1 THEN a[array_length(a, 1)]::numeric ELSE 1 END;
  CASE a[1]
    WHEN 'KEEP' THEN have := p.keep_level; label := 'Castle Lv ' || need;
    WHEN 'BLD' THEN have := (to_jsonb(p) ->> (lower(a[2]) || '_level'))::numeric; label := cf_bld_name(a[2]) || ' Lv ' || need;
    WHEN 'TIER' THEN have := cf_troop_tier(coalesce(p.troop_tiers, '{}'), a[2]);
      label := 'Unlock T' || need || ' ' || CASE a[2] WHEN 'archers' THEN 'Ranged' WHEN 'mages' THEN 'Mages' ELSE initcap(a[2]) END;
    WHEN 'RES' THEN have := coalesce((p.research->>a[2])::numeric, 0); label := initcap(replace(a[2], '_', ' ')) || ' Lv ' || need;
    WHEN 'ALLIANCE' THEN have := CASE WHEN p.alliance_id IS NOT NULL THEN 1 ELSE 0 END; need := 1; label := 'Join an alliance';
    WHEN 'LIFE' THEN have := coalesce((p.lifetime->>a[2])::numeric, 0);
      label := CASE a[2] WHEN 'TRAIN' THEN 'Train ' WHEN 'TRAPS' THEN 'Build traps: ' WHEN 'BUILD' THEN 'Start upgrades: ' WHEN 'RESEARCH' THEN 'Start research: '
                  WHEN 'MONSTER' THEN 'Defeat monsters: ' WHEN 'BOSS_WIN' THEN 'Win rally bosses: ' WHEN 'RALLY_BOSS' THEN 'Join rally bosses: '
                  WHEN 'HELP' THEN 'Alliance helps: ' WHEN 'DONATE' THEN 'Alliance donations: ' WHEN 'SCOUT' THEN 'Scout castles: '
                  WHEN 'COLLECT' THEN 'Collect plots: ' WHEN 'FORGE' THEN 'Fuse materials: ' WHEN 'SUMMON' THEN 'Tavern pulls: '
                  WHEN 'ARENA' THEN 'Arena matches: ' WHEN 'GATHER' THEN 'Gather resources: ' ELSE a[2] || ': ' END
               || to_char(need, 'FM999,999,999') || CASE a[2] WHEN 'TRAIN' THEN ' troops' ELSE '' END;
    WHEN 'CLASSES' THEN
      have := LEAST(p.infantry, p.cavalry, p.archers, p.siege, p.mages); label := to_char(need, 'FM999,999') || ' troops of every class';
    WHEN 'MONLV' THEN have := p.monster_level; label := 'Defeat a Lv ' || need || ' monster';
    WHEN 'GEAR' THEN have := (SELECT count(*) FROM gear_items WHERE player_id = p.id AND grade >= a[2]::int);
      label := 'Forge ' || need || ' ' || CASE a[2] WHEN '1' THEN 'gear pieces' WHEN '2' THEN 'Rare+ gear pieces' WHEN '3' THEN 'Epic gear piece(s)' ELSE 'gear' END;
    WHEN 'POWER' THEN have := p.power; label := 'Reach ' || to_char(need, 'FM999,999,999') || ' power';
    WHEN 'SLOTS' THEN have := cf_march_slots_of(p); label := need || ' march queues';
    WHEN 'HEROES' THEN have := (SELECT count(*) FROM player_heroes WHERE player_id = p.id AND stars >= 1); label := 'Summon ' || need || ' heroes';
    WHEN 'STARS' THEN have := (SELECT coalesce(max(stars), 0) FROM player_heroes WHERE player_id = p.id); label := 'Raise a hero to ' || need || '★';
    WHEN 'HEROLV' THEN have := (SELECT coalesce(max(level), 0) FROM player_heroes WHERE player_id = p.id AND stars >= 1); label := 'Raise a hero to Lv ' || need;
    WHEN 'TRAPT' THEN have := 0;
      FOREACH k IN ARRAY cf_trap_keys() LOOP IF (cf_trap_stats(k)).tier >= a[2]::int THEN have := have + cf_trap_count(p.traps, k); END IF; END LOOP;
      label := 'Build ' || need || ' T' || a[2] || '+ traps';
    ELSE have := 0; label := p_key;
  END CASE;
  have := coalesce(have, 0);
END $$;
REVOKE ALL ON FUNCTION cf_task_check(players, text) FROM PUBLIC, anon, authenticated;

-- ===== 69c: Chapters 1-15 =====
CREATE OR REPLACE FUNCTION cf_chapter_tasks(p_ch int) RETURNS text[]
LANGUAGE sql IMMUTABLE AS $$
  SELECT CASE p_ch
    WHEN 1  THEN ARRAY['KEEP:2', 'BLD:BARRACKS:2', 'BLD:STABLES:2', 'BLD:WALL:2']
    WHEN 2  THEN ARRAY['KEEP:3', 'BLD:ARCHERY:2', 'BLD:SIEGE:2', 'BLD:MAGE_SPIRE:2', 'BLD:ACADEMY:2']
    WHEN 3  THEN ARRAY['KEEP:4', 'LIFE:TRAIN:500', 'CLASSES:20', 'BLD:WALL:4']
    WHEN 4  THEN ARRAY['KEEP:5', 'RES:SIGNAL_RUNNERS:1', 'SLOTS:2', 'ALLIANCE']
    WHEN 5  THEN ARRAY['KEEP:6', 'TIER:infantry:2', 'BLD:HOSPITAL:5', 'LIFE:HELP:5']
    WHEN 6  THEN ARRAY['KEEP:7', 'TIER:cavalry:2', 'BLD:WALL:7', 'LIFE:DONATE:5']
    WHEN 7  THEN ARRAY['KEEP:8', 'TIER:archers:2', 'TIER:siege:2', 'LIFE:MONSTER:10']
    WHEN 8  THEN ARRAY['KEEP:9', 'TIER:mages:2', 'TRAPT:2:50', 'MONLV:4']
    WHEN 9  THEN ARRAY['KEEP:10', 'MONLV:6', 'GEAR:1:2', 'LIFE:TRAIN:5000']
    WHEN 10 THEN ARRAY['KEEP:11', 'BLD:WATCHTOWER:10', 'LIFE:SCOUT:3', 'HEROES:3']
    WHEN 11 THEN ARRAY['KEEP:13', 'TIER:infantry:3', 'TIER:cavalry:3', 'LIFE:RALLY_BOSS:3']
    WHEN 12 THEN ARRAY['KEEP:14', 'LIFE:BOSS_WIN:1', 'BLD:WATCHTOWER:12', 'STARS:3']
    WHEN 13 THEN ARRAY['KEEP:16', 'TIER:archers:3', 'TIER:siege:3', 'SLOTS:3']
    WHEN 14 THEN ARRAY['KEEP:17', 'TIER:mages:3', 'SLOTS:4', 'GEAR:3:1']
    WHEN 15 THEN ARRAY['KEEP:18', 'POWER:500000', 'HEROLV:30', 'LIFE:BOSS_WIN:5'] END
$$;
CREATE OR REPLACE FUNCTION cf_chapter_title(p_ch int) RETURNS text
LANGUAGE sql IMMUTABLE AS $$
  SELECT (ARRAY['The Muster', 'Halls of War', 'First Blood', 'Messengers', 'Iron Ranks', 'Riders of the March', 'Bow and Engine',
    'Arcane Walls', 'The Hunt', 'Eyes on the Horizon', 'Heavy Steel', 'The Dreadfang', 'Siege Masters', 'Spellforged', 'Rise of a Sovereign'])[p_ch]
$$;
-- Grand rewards every 3rd chapter (the spec's groups); 100 Gems and crates for the others.
CREATE OR REPLACE FUNCTION cf_chapter_reward(p_ch int) RETURNS text
LANGUAGE sql IMMUTABLE AS $$
  SELECT CASE p_ch
    WHEN 3 THEN '10 Vaelen Thorne shards (Epic cavalry) + 300 Gems'
    WHEN 6 THEN '8h Peace Shield + Territory Teleport + 500 Gems'
    WHEN 9 THEN '10 Seraphina Hex shards (Epic mage) + 1,000 Gems'
    WHEN 12 THEN '10 Thane Kaelor shards (Legendary infantry) + 1,500 Gems'
    WHEN 15 THEN '15 Legendary shards + 24h Peace Shield + 2,500 Gems'
    ELSE '100 Gems + ' || to_char(p_ch * 10000, 'FM999,999') || ' Food & Wood in crates' END
$$;

CREATE OR REPLACE FUNCTION cf_give_item(p_id uuid, p_item text, p_n int) RETURNS void
LANGUAGE sql SECURITY DEFINER SET search_path = public AS $$
  UPDATE players SET items = items || jsonb_build_object(p_item, coalesce((items->>p_item)::int, 0) + p_n) WHERE id = p_id
$$;
REVOKE ALL ON FUNCTION cf_give_item(uuid, text, int) FROM PUBLIC, anon, authenticated;

CREATE OR REPLACE FUNCTION my_chapter() RETURNS jsonb
LANGUAGE plpgsql STABLE SECURITY DEFINER SET search_path = public AS $$
DECLARE p players; k text; c record; tasks jsonb := '[]'::jsonb; all_done boolean := true;
BEGIN
  SELECT * INTO p FROM players WHERE id = auth.uid();
  IF p.chapter > 15 THEN RETURN jsonb_build_object('chapter', 16, 'done', true); END IF;
  FOREACH k IN ARRAY cf_chapter_tasks(p.chapter) LOOP
    c := cf_task_check(p, k);
    tasks := tasks || jsonb_build_object('key', k, 'label', c.label, 'have', LEAST(c.have, c.need), 'need', c.need, 'done', c.have >= c.need);
    all_done := all_done AND c.have >= c.need;
  END LOOP;
  RETURN jsonb_build_object('chapter', p.chapter, 'title', cf_chapter_title(p.chapter), 'reward', cf_chapter_reward(p.chapter),
                            'tasks', tasks, 'ready', all_done);
END $$;

CREATE OR REPLACE FUNCTION claim_chapter() RETURNS jsonb
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE me players := cf_me_for_update(); ch int := me.chapter; k text; c record; i int;
BEGIN
  IF ch > 15 THEN RAISE EXCEPTION 'Every chapter is done.'; END IF;
  FOREACH k IN ARRAY cf_chapter_tasks(ch) LOOP
    c := cf_task_check(me, k);
    IF c.have < c.need THEN RAISE EXCEPTION 'Not yet: %.', c.label; END IF;
  END LOOP;
  CASE ch
    WHEN 3 THEN PERFORM cf_give_hero_items(me.id, '{"VAELEN": 10}', 0, 0); PERFORM cf_give_gems(me.id, 300);
    WHEN 6 THEN PERFORM cf_give_item(me.id, 'SHIELD_8H', 1); PERFORM cf_give_item(me.id, 'TELEPORT_TERRITORY', 1); PERFORM cf_give_gems(me.id, 500);
    WHEN 9 THEN PERFORM cf_give_hero_items(me.id, '{"SERAPHINA": 10}', 0, 0); PERFORM cf_give_gems(me.id, 1000);
    WHEN 12 THEN PERFORM cf_give_hero_items(me.id, '{"KAELOR": 10}', 0, 0); PERFORM cf_give_gems(me.id, 1500);
    WHEN 15 THEN
      FOR i IN 1..15 LOOP PERFORM cf_give_hero_items(me.id, jsonb_build_object(cf_random_hero(3), 1), 0, 0); END LOOP;
      PERFORM cf_give_item(me.id, 'SHIELD_24H', 1); PERFORM cf_give_gems(me.id, 2500);
    ELSE
      PERFORM cf_give_gems(me.id, 100);
      PERFORM cf_give_crate_amount(me.id, 'food', ch * 10000); PERFORM cf_give_crate_amount(me.id, 'timber', ch * 10000);
  END CASE;
  UPDATE players SET chapter = ch + 1 WHERE id = me.id;
  UPDATE players SET power = power WHERE id = me.id;
  RETURN my_chapter();
END $$;
REVOKE ALL ON FUNCTION my_chapter(), claim_chapter() FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION my_chapter(), claim_chapter() TO authenticated;

-- ===== 69d: Rise of the Citadel (7 days from the lord's first day, open until day 10) =====
CREATE OR REPLACE FUNCTION cf_rise_tasks(p_day int) RETURNS text[]
LANGUAGE sql IMMUTABLE AS $$
  SELECT CASE p_day
    WHEN 1 THEN ARRAY['KEEP:3', 'KEEP:5', 'BLD:FARM:5', 'BLD:LUMBER:5', 'LIFE:BUILD:5']
    WHEN 2 THEN ARRAY['BLD:ACADEMY:5', 'LIFE:RESEARCH:3', 'BLD:WATCHTOWER:5', 'LIFE:SCOUT:1', 'RES:SIGNAL_RUNNERS:1']
    WHEN 3 THEN ARRAY['ALLIANCE', 'LIFE:HELP:10', 'LIFE:DONATE:5', 'LIFE:RALLY_BOSS:1', 'LIFE:BOSS_WIN:1']
    WHEN 4 THEN ARRAY['LIFE:TRAIN:1000', 'LIFE:TRAPS:200', 'TIER:infantry:2', 'BLD:BARRACKS:6', 'BLD:WALL:6']
    WHEN 5 THEN ARRAY['LIFE:MONSTER:10', 'MONLV:5', 'GEAR:1:1', 'LIFE:FORGE:1', 'LIFE:GATHER:200000']
    WHEN 6 THEN ARRAY['HEROES:2', 'STARS:2', 'HEROLV:10', 'LIFE:SUMMON:5', 'LIFE:ARENA:3']
    WHEN 7 THEN ARRAY['POWER:150000', 'POWER:300000', 'POWER:500000', 'KEEP:8', 'KEEP:10'] END
$$;
-- 35 tasks, 3 points each (105); the bar's milestones at 25 / 50 / 75 / 100.
CREATE OR REPLACE FUNCTION cf_rise_day(p players) RETURNS int
LANGUAGE sql STABLE AS $$ SELECT floor(extract(epoch FROM now() - p.created_at) / 86400)::int + 1 $$;

CREATE OR REPLACE FUNCTION my_rise() RETURNS jsonb
LANGUAGE plpgsql STABLE SECURITY DEFINER SET search_path = public AS $$
DECLARE p players; d int; k text; c record; days jsonb := '[]'::jsonb; tasks jsonb; pts int;
BEGIN
  SELECT * INTO p FROM players WHERE id = auth.uid();
  pts := 3 * (SELECT count(*) FROM jsonb_array_elements_text(p.rise_claimed) e WHERE e LIKE 'T%');
  FOR d IN 1..7 LOOP
    tasks := '[]'::jsonb;
    FOREACH k IN ARRAY cf_rise_tasks(d) LOOP
      c := cf_task_check(p, k);
      tasks := tasks || jsonb_build_object('key', k, 'label', c.label, 'have', LEAST(c.have, c.need), 'need', c.need, 'done', c.have >= c.need,
                                           'claimed', p.rise_claimed ? ('T' || d || ':' || k));
    END LOOP;
    days := days || jsonb_build_object('day', d, 'open', d <= cf_rise_day(p), 'tasks', tasks);
  END LOOP;
  RETURN jsonb_build_object('day', cf_rise_day(p), 'closes_at', p.created_at + interval '10 days', 'open', cf_rise_day(p) <= 10,
    'points', pts, 'milestones', (SELECT jsonb_agg(jsonb_build_object('at', m, 'claimed', p.rise_claimed ? ('M' || m))) FROM unnest(ARRAY[25, 50, 75, 100]) m),
    'days', days);
END $$;

-- Claim one task (3 points) or a milestone (25: 500 Gems + 3 x 15m; 50: a 3-star Epic commander (64 Lyra shards);
-- 75: the starter castle skin, +2% HP for every troop, forever; 100: 3,000 Gems).
CREATE OR REPLACE FUNCTION claim_rise(p_day int, p_key text) RETURNS jsonb
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE me players := cf_me_for_update(); c record; pts int; m int;
BEGIN
  IF cf_rise_day(me) > 10 THEN RAISE EXCEPTION 'Rise of the Citadel has ended.'; END IF;
  IF p_day = 0 THEN   -- milestone
    m := p_key::int;
    IF m NOT IN (25, 50, 75, 100) THEN RAISE EXCEPTION 'Unknown milestone.'; END IF;
    pts := 3 * (SELECT count(*) FROM jsonb_array_elements_text(me.rise_claimed) e WHERE e LIKE 'T%');
    IF pts < m THEN RAISE EXCEPTION 'Reach % points first.', m; END IF;
    IF me.rise_claimed ? ('M' || m) THEN RAISE EXCEPTION 'Already claimed.'; END IF;
    CASE m
      WHEN 25 THEN PERFORM cf_give_gems(me.id, 500); PERFORM cf_give_speedups(me.id, '{"15": 3}');
      WHEN 50 THEN PERFORM cf_give_hero_items(me.id, '{"LYRA": 64}', 0, 0);
      WHEN 75 THEN UPDATE players SET starter_skin = true WHERE id = me.id;
      ELSE PERFORM cf_give_gems(me.id, 3000);
    END CASE;
    UPDATE players SET rise_claimed = rise_claimed || to_jsonb('M' || m) WHERE id = me.id;
  ELSE
    IF p_day NOT BETWEEN 1 AND 7 OR p_day > cf_rise_day(me) THEN RAISE EXCEPTION 'Day % isn''t open yet.', p_day; END IF;
    IF NOT p_key = ANY (cf_rise_tasks(p_day)) THEN RAISE EXCEPTION 'Unknown task.'; END IF;
    IF me.rise_claimed ? ('T' || p_day || ':' || p_key) THEN RAISE EXCEPTION 'Already claimed.'; END IF;
    c := cf_task_check(me, p_key);
    IF c.have < c.need THEN RAISE EXCEPTION 'Not yet: %.', c.label; END IF;
    UPDATE players SET rise_claimed = rise_claimed || to_jsonb('T' || p_day || ':' || p_key) WHERE id = me.id;
    PERFORM cf_give_crate_amount(me.id, 'food', 5000 * p_day); PERFORM cf_give_speedups(me.id, '{"5": 1}');
  END IF;
  RETURN my_rise();
END $$;
REVOKE ALL ON FUNCTION my_rise(), claim_rise(int, text) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION my_rise(), claim_rise(int, text) TO authenticated;

-- ===== 69e: items from rewards, boss wins, Tavern pulls, the castle skin =====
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

CREATE OR REPLACE FUNCTION cf_resolve_boss_rally(p_rally uuid) RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE r rallies; p rally_participants; s world_spawns; br record; c record; v_atk numeric; v_total numeric;
        v_left jsonb; v_lost bigint := 0; mats jsonb; lid uuid; n int;
BEGIN
  SELECT * INTO r FROM rallies WHERE id = p_rally AND status = 'MARCHING' FOR UPDATE SKIP LOCKED;
  IF NOT FOUND THEN RETURN; END IF;
  SELECT * INTO s FROM world_spawns WHERE id::text = r.target_id AND kind = 'BOSS' FOR UPDATE;
  IF NOT FOUND THEN
    UPDATE rallies SET status = 'MARCHING' WHERE id = r.id;
    PERFORM cf_cancel_boss_rally(r.id, 'the boss was already gone');
    RETURN;
  END IF;
  UPDATE rallies SET status = 'RESOLVED' WHERE id = r.id;
  UPDATE marches SET status = 'COMPLETED', returns_at = now() WHERE rally_id = r.id AND status = 'MARCHING';
  PERFORM 1 FROM players WHERE id IN (SELECT player_id FROM rally_participants WHERE rally_id = r.id) ORDER BY id FOR UPDATE;
  br := cf_boss_row(s.level);
  SELECT coalesce(sum(power), 0) INTO v_total FROM rally_participants WHERE rally_id = r.id;
  v_atk := v_total * (1 + cf_tech_level(r.alliance_id, 'ATTACK') * 0.06);
  c := cf_combat(v_atk, s.power);
  FOR p IN SELECT * FROM rally_participants WHERE rally_id = r.id LOOP
    v_left := cf_scale_troops(p.troops_json, 1 - c.att_loss);
    v_lost := v_lost + cf_unit_count(p.troops_json) - cf_unit_count(v_left);
    PERFORM cf_return_troops(p.player_id, v_left);
    PERFORM cf_hospitalize(p.player_id, p.troops_json, v_left, 1.0);
    IF c.victory THEN
      PERFORM cf_emit(p.player_id, 'BOSS_WIN', 1);   -- part 69
      UPDATE players SET food = LEAST(food + br.res / 2, 999999999), timber = LEAST(timber + (br.res - br.res / 2), 999999999),
             honor = honor + br.xp
       WHERE id = p.player_id;
      PERFORM cf_give_speedups(p.player_id, jsonb_build_object(br.sp_min::text, br.sp_count));
      mats := br.mats || CASE WHEN br.chance_grade IS NOT NULL AND random() < br.chance THEN jsonb_build_object(br.chance_grade::text, 1) ELSE '{}' END;
      PERFORM cf_give_materials(p.player_id, mats);
      PERFORM cf_boss_hero_drop(p.player_id, s.level);
      PERFORM cf_give_hero_xp(p.player_id, br.xp);
    END IF;
  END LOOP;
  IF c.victory THEN
    DELETE FROM world_spawns WHERE id = s.id;
    INSERT INTO alliance_chests (player_id, tier, boss_name) SELECT id, br.chest, br.name FROM players WHERE alliance_id = r.alliance_id;
    GET DIAGNOSTICS n = ROW_COUNT;
  END IF;
  INSERT INTO battle_logs (realm_id, battle_type, attacker_id, attacker_name, attacker_alliance_id,
    defender_name, defender_kind, victory, attacker_power, defender_power, attacker_losses, rally_id)
  VALUES (r.realm_id, 'RALLY', r.leader_id, (SELECT username FROM players WHERE id = r.leader_id), r.alliance_id,
    br.name, 'BOSS', c.victory, round(v_atk), s.power, v_lost, r.id)
  RETURNING id INTO lid;
  UPDATE battle_logs SET details = details || jsonb_build_object('boss', jsonb_build_object('tier', s.level, 'name', br.name,
      'xp', CASE WHEN c.victory THEN br.xp ELSE 0 END, 'res', CASE WHEN c.victory THEN br.res ELSE 0 END,
      'speedups', CASE WHEN c.victory THEN jsonb_build_object(br.sp_min::text, br.sp_count) ELSE '{}' END,
      'materials', CASE WHEN c.victory THEN br.mats ELSE '{}' END, 'chest', CASE WHEN c.victory THEN br.chest END))
   WHERE id = lid;
  PERFORM cf_system_message(r.alliance_id, left(CASE WHEN c.victory
    THEN format('%s has fallen! Every member gets a %s Alliance Chest.', br.name, initcap(lower(br.chest)))
    ELSE format('The rally could not bring down %s.', br.name) END, 300), 'RALLY');
END $$;

CREATE OR REPLACE FUNCTION tavern_summon(p_banner text, p_count int DEFAULT 1) RETURNS jsonb
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE me players := cf_me_for_update(); bn text := upper(coalesce(p_banner, '')); n int := CASE WHEN p_count >= 10 THEN 10 ELSE 1 END;
        paid text; keys int; res jsonb := '[]'::jsonb; i int; pity boolean; today date := cf_today(); used int;
BEGIN
  IF bn NOT IN ('SILVER', 'GOLD', 'EMBER') THEN RAISE EXCEPTION 'Pick the Silver, Gold or Sovereign Ember banner.'; END IF;
  IF bn = 'EMBER' AND NOT cf_ember_open(me) THEN RAISE EXCEPTION 'The Sovereign Ember banner opens on realm day 21 for Castle 20 lords.'; END IF;
  keys := CASE bn WHEN 'SILVER' THEN me.silver_keys WHEN 'GOLD' THEN me.gold_keys ELSE me.ember_keys END;
  used := CASE WHEN me.silver_free_day IS NOT DISTINCT FROM today THEN me.silver_free_used ELSE 0 END;
  IF n = 1 AND bn = 'SILVER' AND used < 5 AND (me.silver_free_day IS DISTINCT FROM today OR me.silver_free_at <= now() - interval '5 minutes') THEN
    paid := 'free';
    UPDATE players SET silver_free_day = today, silver_free_used = used + 1, silver_free_at = now() WHERE id = me.id;
  ELSIF n = 1 AND bn = 'GOLD' AND me.gold_free_day IS DISTINCT FROM today THEN
    paid := 'free';
    UPDATE players SET gold_free_day = today WHERE id = me.id;
  ELSIF keys >= n THEN
    paid := 'keys';
    IF bn = 'SILVER' THEN UPDATE players SET silver_keys = silver_keys - n WHERE id = me.id;
    ELSIF bn = 'GOLD' THEN UPDATE players SET gold_keys = gold_keys - n WHERE id = me.id;
    ELSE UPDATE players SET ember_keys = ember_keys - n WHERE id = me.id; END IF;
  ELSE
    paid := 'gems';
    PERFORM cf_spend_gems(me.id, CASE bn WHEN 'SILVER' THEN 100 * n WHEN 'GOLD' THEN CASE WHEN n = 10 THEN 2700 ELSE 300 END
                                         ELSE 500 * n END);
  END IF;
  FOR i IN 1..n LOOP
    pity := false;
    IF bn = 'GOLD' THEN
      UPDATE players SET gold_pity = gold_pity + 1 WHERE id = me.id RETURNING gold_pity >= 30 INTO pity;
      IF pity THEN UPDATE players SET gold_pity = 0 WHERE id = me.id; END IF;
    ELSIF bn = 'EMBER' THEN
      UPDATE players SET ember_pity = ember_pity + 1 WHERE id = me.id RETURNING ember_pity >= 40 INTO pity;
      IF pity THEN UPDATE players SET ember_pity = 0 WHERE id = me.id; END IF;
    END IF;
    res := res || jsonb_build_array(cf_tavern_pull(me.id, bn, pity));
  END LOOP;
  UPDATE players SET power = power WHERE id = me.id;
  PERFORM cf_emit(me.id, 'SUMMON', n);
  RETURN jsonb_build_object('paid', paid, 'results', res, 'status', tavern_status());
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
