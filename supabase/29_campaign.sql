-- ===== 29a: the Campaign, single-player stages (from Iron Crown's expeditions) =====
-- 30 stages in 3 chapters. Your whole home army fights the next stage at once (tiers, gear, research and
-- talents count; army mix matters against each stage's enemy). Every 5th stage is a boss.
-- Win to move on and collect the reward; losses work like any battle (half come home wounded).

ALTER TABLE players ADD COLUMN IF NOT EXISTS campaign_stage int NOT NULL DEFAULT 0;
ALTER TABLE battle_logs DROP CONSTRAINT IF EXISTS battle_logs_battle_type_check;
ALTER TABLE battle_logs ADD CONSTRAINT battle_logs_battle_type_check
  CHECK (battle_type IN ('RAID','ATTACK','RALLY','SIEGE','DEFENSE','GATHER','CAMPAIGN'));

CREATE OR REPLACE FUNCTION cf_campaign_power(p_stage int) RETURNS bigint
LANGUAGE sql IMMUTABLE AS $$
  SELECT round(1500 * power(1.22, p_stage - 1) * CASE WHEN p_stage % 5 = 0 THEN 1.3 ELSE 1 END)::bigint
$$;

-- The enemy's army mix: stages rotate infantry-, cavalry- and archer-heavy hosts; bosses bring everything.
CREATE OR REPLACE FUNCTION cf_campaign_army(p_stage int) RETURNS jsonb
LANGUAGE sql IMMUTABLE AS $$
  SELECT CASE WHEN p_stage % 5 = 0 THEN '{"infantry":30,"cavalry":25,"archers":25,"siege":5,"pikemen":10,"mages":5}'::jsonb
    ELSE CASE p_stage % 3
      WHEN 1 THEN '{"infantry":60,"pikemen":20,"archers":20}'::jsonb
      WHEN 2 THEN '{"cavalry":60,"infantry":20,"mages":20}'::jsonb
      ELSE        '{"archers":55,"siege":15,"infantry":30}'::jsonb END END
$$;

CREATE OR REPLACE FUNCTION cf_campaign_name(p_stage int) RETURNS text
LANGUAGE sql IMMUTABLE AS $$
  SELECT (ARRAY['Ashen Outpost','Cinder Ford','Smoke Ridge','Charred Mill','Warlord of the Ash',
                'Ember Road','Blackglass Pass','Scorch Gate','Molten Bridge','The Ember Tyrant',
                'Duskwatch Ruins','Howling Barrow','Iron Maw','Bleak Citadel','Lich of the Barrow',
                'Sunken Bastion','Tidegrave Docks','Brine Keep','Drowned Spire','The Abyssal Admiral',
                'Thornwall','Briar Fort','Witchwood','Gallows Hill','The Thorn Queen',
                'Obsidian Steps','Shadow Gate','Throne Approach','Hall of Ash','The Obsidian King'])[p_stage]
$$;

-- Reward for clearing a stage. Bosses pay double and give hourglasses.
CREATE OR REPLACE FUNCTION cf_campaign_reward(p_stage int,
  OUT food bigint, OUT timber bigint, OUT stone bigint, OUT gold bigint, OUT hourglasses int, OUT honor int)
LANGUAGE plpgsql IMMUTABLE AS $$
DECLARE b int := CASE WHEN p_stage % 5 = 0 THEN 2 ELSE 1 END;
BEGIN
  food := 600 * p_stage * b; timber := 600 * p_stage * b; stone := 400 * p_stage * b; gold := 300 * p_stage * b;
  hourglasses := CASE WHEN p_stage % 5 = 0 THEN 2 + p_stage / 10 ELSE 0 END;
  honor := 20 + 5 * p_stage;
END $$;

-- ===== 29b: fighting a Campaign stage =====

CREATE OR REPLACE FUNCTION campaign_attack() RETURNS players
LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
DECLARE
  p players := cf_me_for_update();
  st int; army jsonb; left_army jsonb; enemy jsonb; v_atk numeric; v_def bigint; v_edge numeric; c record; r record; aw bigint;
BEGIN
  st := p.campaign_stage + 1;
  IF st > 30 THEN RAISE EXCEPTION 'You have conquered the whole Campaign!'; END IF;
  army := cf_player_troops(p);
  IF cf_unit_count(army) = 0 THEN RAISE EXCEPTION 'You have no troops at home to fight with.'; END IF;
  enemy := cf_campaign_army(st);
  v_def := cf_campaign_power(st);
  v_edge := cf_counter_edge(army, enemy);
  v_atk := cf_tiered_power(army, p.troop_tiers) * cf_attack_bonus(p.id, 'CAMPAIGN') * v_edge;
  c := cf_combat(v_atk, v_def);
  left_army := cf_scale_troops(army, 1 - c.att_loss);

  UPDATE players SET infantry = cf_tq(left_army,'infantry'), cavalry = cf_tq(left_army,'cavalry'),
                     archers = cf_tq(left_army,'archers'), siege = cf_tq(left_army,'siege'),
                     pikemen = cf_tq(left_army,'pikemen'), mages = cf_tq(left_army,'mages')
   WHERE id = p.id;
  aw := cf_hospitalize(p.id, army, left_army, 0.5);

  r := cf_campaign_reward(st);
  IF c.victory THEN
    UPDATE players SET campaign_stage = st,
      food = LEAST(food + r.food, 999999999), timber = LEAST(timber + r.timber, 999999999),
      stone = LEAST(stone + r.stone, 999999999), gold = LEAST(gold + r.gold, 999999999),
      speedups = speedups + r.hourglasses, honor = honor + r.honor
     WHERE id = p.id;
  ELSE
    UPDATE players SET honor = honor + 5 WHERE id = p.id;
  END IF;

  INSERT INTO battle_logs (realm_id, battle_type, attacker_id, attacker_name, attacker_alliance_id,
    defender_name, defender_kind, victory, attacker_power, defender_power, attacker_losses,
    loot_food, loot_timber, loot_stone, loot_gold, counter_pct, attacker_wounded)
  VALUES (p.home_realm_id, 'CAMPAIGN', p.id, p.username, p.alliance_id,
    left(format('Stage %s: %s', st, cf_campaign_name(st)), 48), 'CAMPAIGN', c.victory, round(v_atk), v_def,
    cf_unit_count(army) - cf_unit_count(left_army),
    CASE WHEN c.victory THEN r.food ELSE 0 END, CASE WHEN c.victory THEN r.timber ELSE 0 END,
    CASE WHEN c.victory THEN r.stone ELSE 0 END, CASE WHEN c.victory THEN r.gold ELSE 0 END,
    round((v_edge - 1) * 100), aw);

  SELECT * INTO p FROM players WHERE id = p.id;
  RETURN p;
END $$;
REVOKE ALL ON FUNCTION campaign_attack() FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION campaign_attack() TO authenticated;
