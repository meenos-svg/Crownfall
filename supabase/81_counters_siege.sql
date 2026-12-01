-- Part 81: new counters and Siege brought up to speed.
-- Battle tests at equal power showed Mages beating 4 of 5 classes and Siege losing every field fight.
-- 1) A new counter wheel: three groups, each beats the next (strong = +25% damage, weak = -15%):
--      Foot (Infantry, Pikemen)  beat  Cavalry & Siege
--      Cavalry & Siege           beat  Ranged & Mages
--      Ranged & Mages            beat  Foot
--    Pikemen hit Cavalry +35% and Siege +15%; Infantry hit Siege +35% and Cavalry +15%.
--    Infantry-Pikemen, Cavalry-Siege and Ranged-Mages are even.
-- 2) Field stats evened out (ATK and HP, every tier; DEF, power, costs unchanged):
--      Infantry / Pikemen x1.145, Cavalry x0.965, Ranged x1.0, Mages x0.965, Siege x1.23.
--    Siege keeps its wall and trap damage (x1.25 against structures).
-- 3) Expedition enemies rotate through all six classes (Pikemen join), so no single class sweeps it.
-- Run after part 80.

-- ===== 81a: the counter wheel =====
-- New counter wheel (part 81): three groups, each beats the next.
--   Foot (Infantry, Pikemen)  beat  Cavalry & Siege
--   Cavalry & Siege           beat  Ranged & Mages
--   Ranged & Mages            beat  Foot
-- Strong = +25% damage dealt (Pikemen +35% vs Cavalry, Infantry +35% vs Siege; the other foot +15% there),
-- weak = -15%. Same-group and Ranged-Mages / Cavalry-Siege / Infantry-Pikemen are even.
CREATE OR REPLACE FUNCTION cf_counter_bonus(x text, y text) RETURNS numeric
LANGUAGE sql IMMUTABLE AS $$
  SELECT CASE x
    WHEN 'infantry' THEN CASE y WHEN 'siege' THEN 1.35 WHEN 'cavalry' THEN 1.15 WHEN 'archers' THEN 0.85 WHEN 'mages' THEN 0.85 ELSE 1.00 END
    WHEN 'pikemen'  THEN CASE y WHEN 'cavalry' THEN 1.35 WHEN 'siege' THEN 1.15 WHEN 'archers' THEN 0.85 WHEN 'mages' THEN 0.85 ELSE 1.00 END
    WHEN 'cavalry'  THEN CASE y WHEN 'archers' THEN 1.25 WHEN 'mages' THEN 1.25 WHEN 'infantry' THEN 0.85 WHEN 'pikemen' THEN 0.85 ELSE 1.00 END
    WHEN 'siege'    THEN CASE y WHEN 'archers' THEN 1.25 WHEN 'mages' THEN 1.25 WHEN 'infantry' THEN 0.85 WHEN 'pikemen' THEN 0.85 ELSE 1.00 END
    WHEN 'archers'  THEN CASE y WHEN 'infantry' THEN 1.25 WHEN 'pikemen' THEN 1.25 WHEN 'cavalry' THEN 0.85 WHEN 'siege' THEN 0.85 ELSE 1.00 END
    WHEN 'mages'    THEN CASE y WHEN 'infantry' THEN 1.25 WHEN 'pikemen' THEN 1.25 WHEN 'cavalry' THEN 0.85 WHEN 'siege' THEN 0.85 ELSE 1.00 END
    ELSE 1.00 END
$$;

-- ===== 81b: field stats =====
CREATE OR REPLACE FUNCTION cf_troop_stats(p_key text, p_tier int,
  OUT name text, OUT atk int, OUT def int, OUT hp int, OUT speed int, OUT load int, OUT secs int,
  OUT food int, OUT timber int, OUT stone int, OUT gold int, OUT power int)
LANGUAGE sql IMMUTABLE AS $$
  SELECT v.n, v.a, v.d, v.h, v.sp, v.l, v.s, v.f, v.t, v.st, v.g, round(v.a * 0.35 + v.d * 0.35 + v.h * 0.30 + v.l * 0.15)::int
    FROM (VALUES
    ('infantry', 1, 'Militia', 14, 16, 21, 120, 14, 4, 45, 35, 0, 0),
    ('cavalry', 1, 'Outrider', 16, 10, 14, 220, 12, 5, 55, 40, 0, 0),
    ('archers', 1, 'Archer', 15, 8, 12, 130, 10, 5, 40, 50, 0, 0),
    ('mages', 1, 'Apprentice', 17, 6, 11, 125, 9, 6, 45, 45, 10, 0),
    ('siege', 1, 'Catapult', 14, 12, 25, 80, 28, 7, 50, 60, 20, 0),
    ('infantry', 2, 'Heavy Infantry', 27, 34, 44, 125, 18, 8, 110, 90, 25, 0),
    ('cavalry', 2, 'Hussar', 32, 20, 30, 235, 16, 9, 130, 100, 25, 0),
    ('archers', 2, 'Longbowman', 31, 16, 25, 135, 13, 9, 100, 125, 25, 0),
    ('mages', 2, 'Hexweaver', 37, 12, 22, 130, 12, 10, 110, 115, 25, 0),
    ('siege', 2, 'Trebuchet', 27, 25, 52, 85, 38, 12, 120, 145, 55, 0),
    ('infantry', 3, 'Heavy Infantry', 60, 76, 97, 130, 24, 15, 280, 230, 85, 25),
    ('cavalry', 3, 'Lancers', 71, 44, 66, 250, 22, 17, 330, 260, 90, 30),
    ('archers', 3, 'Crossbowmen', 69, 35, 55, 140, 17, 17, 250, 320, 90, 28),
    ('mages', 3, 'Arcanist', 81, 26, 48, 135, 15, 18, 275, 290, 95, 32),
    ('siege', 3, 'Bombardiers', 59, 55, 116, 90, 52, 22, 300, 360, 160, 35),
    ('infantry', 4, 'Royal Guard', 132, 172, 220, 135, 32, 28, 720, 600, 240, 85),
    ('cavalry', 4, 'Dread Lancers', 162, 98, 147, 265, 30, 32, 850, 680, 250, 100),
    ('archers', 4, 'Marksmen', 156, 78, 122, 145, 23, 32, 650, 820, 250, 95),
    ('mages', 4, 'Archmage', 183, 58, 106, 140, 20, 34, 700, 740, 260, 110),
    ('siege', 4, 'Leviathan Siege', 133, 124, 264, 95, 72, 40, 780, 940, 440, 115)) v(k, tier, n, a, d, h, sp, l, s, f, t, st, g)
   WHERE v.k = CASE WHEN lower(p_key) = 'pikemen' THEN 'infantry' ELSE lower(p_key) END
     AND v.tier = LEAST(GREATEST(coalesce(p_tier, 1), 1), 4)
$$;

-- ===== 81c: Expedition enemies use all six classes =====
CREATE OR REPLACE FUNCTION cf_exp_enemy(p_stage int) RETURNS jsonb
LANGUAGE plpgsql IMMUTABLE AS $$
DECLARE s int := LEAST(GREATEST(p_stage, 1), 60); b int := (s - 1) / 15; i int := (s - 1) % 15;
        lo numeric := (ARRAY[3000, 35000, 220000, 1500000])[b + 1]; hi numeric := (ARRAY[25000, 160000, 1100000, 5500000])[b + 1];
        pw numeric; c1 text; c2 text; ks text[] := ARRAY['infantry', 'archers', 'cavalry', 'pikemen', 'mages', 'siege'];
BEGIN
  pw := lo * power(hi / lo, i / 14.0);
  c1 := ks[1 + (s - 1) % 6]; c2 := ks[1 + s % 6];
  RETURN jsonb_build_object('power', round(pw), 'tier', b + 1, 'boss', s % 5 = 0,
    'army', jsonb_build_object(c1, round(pw * 0.6 / cf_spec_troop_power(c1, b + 1)), c2, round(pw * 0.4 / cf_spec_troop_power(c2, b + 1))),
    'mults', cf_tier_mults(jsonb_build_object(c1, b + 1, c2, b + 1)));
END $$;
