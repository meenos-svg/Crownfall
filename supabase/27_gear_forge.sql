-- ===== 27a: lord gear and the Forge (from Iron Crown) =====
-- Six gear slots. The Forge raises each piece through the rarities:
--   0 Unforged, 1 Common x1, 2 Rare x1.75, 3 Epic x2.8, 4 Legendary x4.2, 5 Sovereign x6.2
-- Attack gear strengthens every army you send; defence gear strengthens your castle's defenders.

ALTER TABLE players ADD COLUMN IF NOT EXISTS forge_level int NOT NULL DEFAULT 1 CHECK (forge_level BETWEEN 1 AND 25);
ALTER TABLE players ADD COLUMN IF NOT EXISTS gear jsonb NOT NULL DEFAULT '{}'::jsonb;

CREATE OR REPLACE FUNCTION cf_rarity_mult(r int) RETURNS numeric
LANGUAGE sql IMMUTABLE AS $$
  SELECT CASE LEAST(GREATEST(coalesce(r, 0), 0), 5) WHEN 0 THEN 0 WHEN 1 THEN 1 WHEN 2 THEN 1.75 WHEN 3 THEN 2.8 WHEN 4 THEN 4.2 ELSE 6.2 END
$$;

-- Per slot: Forge level to forge it, attack %, defence %, extra attack % vs strongholds/landmarks/camps,
-- power, and the cost of the first (Common) forging. Bonuses and power are at Common; rarity multiplies them.
CREATE OR REPLACE FUNCTION cf_gear_def(p_slot text,
  OUT forge_req int, OUT atk numeric, OUT def numeric, OUT siege numeric, OUT power int,
  OUT food int, OUT timber int, OUT stone int, OUT gold int)
LANGUAGE plpgsql IMMUTABLE AS $$
BEGIN
  CASE p_slot
    WHEN 'WEAPON'   THEN forge_req:=1; atk:=3;   def:=0;   siege:=0; power:=260; food:=0;    timber:=1800; stone:=2200; gold:=750;
    WHEN 'HELM'     THEN forge_req:=2; atk:=0;   def:=2.5; siege:=0; power:=220; food:=0;    timber:=0;    stone:=1600; gold:=650;
    WHEN 'ARMOR'    THEN forge_req:=3; atk:=0;   def:=3;   siege:=0; power:=290; food:=0;    timber:=0;    stone:=2400; gold:=900;
    WHEN 'BOOTS'    THEN forge_req:=4; atk:=2;   def:=1;   siege:=0; power:=230; food:=2200; timber:=1600; stone:=0;    gold:=700;
    WHEN 'RING'     THEN forge_req:=5; atk:=1;   def:=0;   siege:=4; power:=270; food:=0;    timber:=0;    stone:=2000; gold:=1200;
    WHEN 'TALISMAN' THEN forge_req:=6; atk:=1.5; def:=1.5; siege:=0; power:=310; food:=0;    timber:=2600; stone:=2200; gold:=1400;
    ELSE RAISE EXCEPTION 'Unknown gear slot %', p_slot;
  END CASE;
END $$;

CREATE OR REPLACE FUNCTION cf_gear_slots() RETURNS text[]
LANGUAGE sql IMMUTABLE AS $$ SELECT ARRAY['WEAPON','HELM','ARMOR','BOOTS','RING','TALISMAN'] $$;

CREATE OR REPLACE FUNCTION cf_gear_rarity(g jsonb, s text) RETURNS int
LANGUAGE sql IMMUTABLE AS $$ SELECT LEAST(GREATEST(coalesce((g ->> s)::int, 0), 0), 5) $$;

-- Total bonus of a gear set: kind = 'atk', 'def', 'siege' or 'power'.
CREATE OR REPLACE FUNCTION cf_gear_total(g jsonb, kind text) RETURNS numeric
LANGUAGE sql IMMUTABLE AS $$
  SELECT coalesce(sum(cf_rarity_mult(cf_gear_rarity(g, s)) * CASE kind
           WHEN 'atk' THEN (cf_gear_def(s)).atk WHEN 'def' THEN (cf_gear_def(s)).def
           WHEN 'siege' THEN (cf_gear_def(s)).siege ELSE (cf_gear_def(s)).power END), 0)
    FROM unnest(cf_gear_slots()) s
$$;

-- Forge needed for a rarity: the slot's level for Common, +4 per rarity after that.
CREATE OR REPLACE FUNCTION cf_gear_forge_needed(p_slot text, p_rarity int) RETURNS int
LANGUAGE sql IMMUTABLE AS $$ SELECT (cf_gear_def(p_slot)).forge_req + (GREATEST(p_rarity, 1) - 1) * 4 $$;

CREATE OR REPLACE FUNCTION forge_gear(p_slot text) RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE p players := cf_me_for_update(); d record; cur int; nxt int; m numeric; cf bigint; ct bigint; cs bigint; cg bigint;
BEGIN
  d := cf_gear_def(p_slot);
  cur := cf_gear_rarity(p.gear, p_slot);
  IF cur >= 5 THEN RAISE EXCEPTION 'Already Sovereign, the highest rarity.'; END IF;
  nxt := cur + 1;
  IF p.forge_level < cf_gear_forge_needed(p_slot, nxt) THEN
    RAISE EXCEPTION 'Needs Forge Lv %.', cf_gear_forge_needed(p_slot, nxt);
  END IF;
  m := power(1.65, nxt - 1);
  cf := round(d.food * m); ct := round(d.timber * m); cs := round(d.stone * m); cg := round(d.gold * m);
  IF p.food < cf OR p.timber < ct OR p.stone < cs OR p.gold < cg THEN
    RAISE EXCEPTION 'Forging needs % Food, % Timber, % Stone and % Gold.', cf, ct, cs, cg;
  END IF;
  UPDATE players SET food = food - cf, timber = timber - ct, stone = stone - cs, gold = gold - cg,
    gear = gear || jsonb_build_object(p_slot, nxt), honor = honor + 10 * nxt
  WHERE id = p.id RETURNING * INTO p;
  RETURN p;
END $$;
REVOKE ALL ON FUNCTION forge_gear(text) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION forge_gear(text) TO authenticated;

-- ===== 27b: gear in battle, the Forge building, and power =====

-- Attack bonus for armies you send: research + attack gear (+ ring vs strongholds, landmarks and camps).
CREATE OR REPLACE FUNCTION cf_attack_bonus(p_player uuid, p_target_type text) RETURNS numeric
LANGUAGE sql STABLE SECURITY DEFINER SET search_path = public AS $$
  SELECT 1 + (cf_research_bonus(p_player, 'WEAPON_FORGING')
            + CASE WHEN p_target_type IN ('STRONGHOLD','LANDMARK','CAMP') THEN cf_research_bonus(p_player, 'SIEGECRAFT') ELSE 0 END
            + CASE WHEN p_target_type = 'DRAGON' THEN cf_research_bonus(p_player, 'DRAGONLORE') ELSE 0 END
            + (SELECT cf_gear_total(gear, 'atk')
                    + CASE WHEN p_target_type IN ('STRONGHOLD','LANDMARK','CAMP') THEN cf_gear_total(gear, 'siege') ELSE 0 END
                 FROM players WHERE id = p_player)) / 100
$$;

-- Castle defence on top of the troops: the wall, its traps, and now the lord's defence gear.
CREATE OR REPLACE FUNCTION cf_wall_defense(d players, army jsonb) RETURNS numeric
LANGUAGE plpgsql STABLE AS $$
DECLARE n numeric := GREATEST(cf_unit_count(army), 1);
BEGIN
  RETURN d.wall_level * 120
    + cf_trap_count(d.traps, 'SPIKES')    * 14 * (1 + 0.5 * cf_tq(army, 'cavalry') / n)
    + cf_trap_count(d.traps, 'OIL')       * 20 * (1 + 0.5 * (cf_tq(army, 'infantry') + cf_tq(army, 'pikemen')) / n)
    + cf_trap_count(d.traps, 'CROSSBOWS') * 30 * (1 + 0.5 * (cf_tq(army, 'archers') + cf_tq(army, 'siege') + cf_tq(army, 'mages')) / n)
    + cf_tiered_power(cf_player_troops(d), d.troop_tiers) * cf_gear_total(d.gear, 'def') / 100;
END $$;

CREATE OR REPLACE FUNCTION cf_building_base(p_key text,
  OUT food int, OUT timber int, OUT stone int, OUT gold int, OUT dur int)
LANGUAGE plpgsql IMMUTABLE AS $$
BEGIN
  CASE p_key
    WHEN 'KEEP'          THEN food:=320; timber:=320; stone:=280; gold:=150; dur:=20;
    WHEN 'BARRACKS'      THEN food:=240; timber:=220; stone:=180; gold:=90;  dur:=15;
    WHEN 'STABLES'       THEN food:=260; timber:=240; stone:=160; gold:=110; dur:=16;
    WHEN 'ARCHERY'       THEN food:=220; timber:=260; stone:=160; gold:=100; dur:=15;
    WHEN 'SIEGE'         THEN food:=240; timber:=300; stone:=260; gold:=160; dur:=22;
    WHEN 'ALLIANCE_HALL' THEN food:=200; timber:=240; stone:=220; gold:=140; dur:=18;
    WHEN 'DRILL'         THEN food:=260; timber:=240; stone:=200; gold:=120; dur:=16;
    WHEN 'ACADEMY'       THEN food:=240; timber:=260; stone:=240; gold:=180; dur:=18;
    WHEN 'WATCHTOWER'    THEN food:=200; timber:=260; stone:=280; gold:=120; dur:=16;
    WHEN 'HOSPITAL'      THEN food:=260; timber:=240; stone:=200; gold:=100; dur:=15;
    WHEN 'WALL'          THEN food:=200; timber:=300; stone:=340; gold:=120; dur:=20;
    WHEN 'FORGE'         THEN food:=180; timber:=280; stone:=300; gold:=160; dur:=18;
    WHEN 'FARM'          THEN food:=120; timber:=180; stone:=120; gold:=40;  dur:=12;
    WHEN 'LUMBER'        THEN food:=160; timber:=120; stone:=140; gold:=40;  dur:=12;
    WHEN 'QUARRY'        THEN food:=180; timber:=180; stone:=120; gold:=60;  dur:=14;
    WHEN 'MINT'          THEN food:=200; timber:=200; stone:=180; gold:=80;  dur:=16;
    ELSE RAISE EXCEPTION 'Unknown building %', p_key;
  END CASE;
END $$;

CREATE OR REPLACE FUNCTION cf_power_trigger() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
  NEW.power := NEW.keep_level * 450
    + (NEW.barracks_level + NEW.stables_level + NEW.archery_level + NEW.siege_level + NEW.alliance_hall_level
       + NEW.drill_level + NEW.academy_level + NEW.watchtower_level + NEW.hospital_level + NEW.wall_level + NEW.forge_level) * 160
    + (NEW.farm_level + NEW.lumber_level + NEW.quarry_level + NEW.mint_level) * 110
    + cf_tiered_power(cf_player_troops(NEW), NEW.troop_tiers)
    + cf_trap_count(NEW.traps, 'SPIKES') * 3 + cf_trap_count(NEW.traps, 'OIL') * 4 + cf_trap_count(NEW.traps, 'CROSSBOWS') * 6
    + round(cf_gear_total(NEW.gear, 'power'))
    + NEW.honor;
  RETURN NEW;
END $$;

-- bots: forge follows the keep, with Common gear
UPDATE players SET forge_level = LEAST(keep_level, 25),
  gear = '{"WEAPON":1,"HELM":1,"ARMOR":1}'::jsonb WHERE is_bot;
