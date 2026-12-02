# Crownfall backlog

What's still to build, and what to keep an eye on. Update this with every part.

## Not built yet

| Item | Where it came from | Notes |
| :--- | :--- | :--- |
| Isometric map: what's ours and what's next | Part 100 | Built from the isometric 4X spec with procedural block art everywhere (the painted sprites are off the map for now). Ours: tile sizes in dp (a tile ~45 dp at zoom 1), territory sizes (strongholds 13x13, held landmarks 7x7, banners their squares), idle monsters and tiles making way for castles. Still to do: **fog of war** (15x15 chunks, saved per player) and **A\* marches** around mountains with server-timed paths; new RoK-style realm paintings if wanted. |
| Black Soil size | Part 103 | The 29x29 marsh (squares 137-165) is ours. |
| Tier-separated armies & meat shields | Parts 107-109 | 107 stores troops per tier (done). 108: the row-queue battle engine (done; ours: units^0.95 is scaled by 10000^0.05 so a 10k stack hits as before; three 1-troop rainbow layers still cut round 1 damage ~39% under the spec's 85% spill, raise it to 100% to remove that) (rows front to back, T1 before T4, flank charge, mage pierce + cleave, siege over the front, 250 / 1% spillover rule, 20 rounds, per-stack reports). 109 (done): train any unlocked tier, upgrade some troops (ours: instant, pays the unit cost difference), send by tier (per-tier sliders, 'With meat shields' = ~15% lowest tiers in front, 'Highest first'), hospital per tier (ours: highest tiers heal first). Still at your current tier: troops revived from the Royal Sanctuary, and expedition stage fights (simulated at your best tier). 110 (done): the 4-tab tactical battle report (Tactics, Layers, Replay, Buffs). Ours: per-stack wounded split from each side's hospital total by share of the fallen; flank / siege kills credited by damage share like all kills; 'trampled' = a wiped stack that started below the 1% / 250 line. |
| Sanctuary revive rules | Part 59 | Ours: once a day after 3 daily quests, a quarter of the pool, 30 Food + 30 Wood a troop, pool kept 7 days. |
| Bigger realm rules that are ours | Part 96 | 3x size (300 × 300 squares), march speed doubled per tile so trips are 1.5x, 3x monsters / tiles and 2x bosses. Realm 1 has a new 4,500 px painted map (part 97, made from `tools/realm/layout.py` and painted by Gemini in 9 pieces, stitched with `tools/realm/stitch.py`); realms 2 and 3 still use their old paintings stretched 3x, and need their own layouts and paintings (misty lakes, volcanic). A realm minimap (Gemini's overview painting) is not built yet. |
| Mages at higher tiers | Part 52 | More troop tiers were promised; the roster stops at T4. |
| Gem sources | Part 61 / 68 | 1,000 starting Gems, Daily Activity chests (500 a day), 10–150 per alliance chest. (The old daily quest chest's 300 Gems and keys went with it.) Gems buy VIP points (100 for 100, 1,000 for 900; ours, part 76). |
| Banner burning rules that are ours | Part 72 | 50,000 militia guard (+ Turf Supremacy), any member can burn, attackers' wounded go 60% to hospital; the spec gives only the 15,000 Duel points. |
| Economy rules that are ours | Part 73 | Fusion times (5 min Rare, 20 min Epic, 1 h Legendary, 4 h Sovereign each); trap building uses Training speed-ups; upkeep cuts: Royal Stewards 0.5% a point (15%), VIP 6–12 2% → 10%, Ration Seal 10% for 24 h (300 Gems / 15,000 Honor), 7% on your own turf. Typed speed-ups come from the Gem Shop only. |
| VIP perk rules that are ours | Part 74 | Instant return pays the share of the trip already done and works on resource tiles and the Alliance Mine; multi-hit is 1–5 monsters, the next one is the nearest free monster of the same level within 100 map units; Heal + Speed Up stays open to everyone, VIP 5 adds a one-tap heal-all-you-can-afford. |
| City map art | Part 85 | One Gemini-painted map (`painted/city.jpg`, 2048 px shown at 3072) laid out from our pad plan: the obsidian citadel with 12 pads inside, and six districts outside with 4 pads each (Gold Mines, Quarries, Sawmills, Field Camp, Farmlands, Drill Yard). The Castle is the old sandstone keep recoloured to obsidian. Every building has Gemini-painted pictures in the map's style (4 levels each, the Watchtower one picture for all levels), cut with `tools/art/sheet.py`. Unlock Castle levels for plots (10 / 15 / 20) are ours. |
| Small rules that are ours | Part 76 | Zone pass for precise teleports: zone 2 from Castle 10, zone 3 from 16, zone 4 from 22. Extinguisher 100 Gems (Gem shop only). The research-cost title row was dropped: no Royal title in the spec changes research cost (High Scholar is +15% research speed, which is wired). |
| Counter wheel and field stats are ours | Part 81 | The wheel (three groups, +25% / -15%, Pikemen / Infantry +35% on their speciality) and the ATK / HP factors were tuned by equal-power test battles (every class wins 2, loses 2, near coin-flip in its even match-up at Tier 1 and Tier 4). Monster family weaknesses are unchanged. |
| Max-level balance is ours | Part 82 | Research totals per type (+50% ATK / +25% DEF / +25% HP), DEF % as a damage divider, hero skill factor 0.06 and +120% cap, Torvin / Delver / Aurelia changes. Tested with maxed lords: every type wins 2 and loses 2, with or without each type's best heroes. Big maxed armies often reach the 20-round limit (the attacker keeps the field). |
| Battle pace is ours | Part 83 | Damage x(1 + tier). Simulated over 16 army types at Tier 1–4 and maxed: 7–10 rounds (maxed ~12, 14% still reach 20). Troop specials (Shield Wall, Brace, Trample, Volley, Arcane Burst, Bombard, Screen, Skirmish) were simulated but not built yet. |
| Heroes per march: what's ours | Part 78 | March size and speed at dispatch still use the leading heroes; rallies use the leader's leading heroes; gather marches skip the picker and take the free leading heroes. |
| Alliance chest contents | Part 57 | The spec names the tiers only; contents are ours (Bronze 15K Food & Wood + 5m … Sovereign 600K each + 2×60m + Legendary material). |
| Throne War rewards that are ours | Part 77 | War points (5 a troop knocked out at the Citadel / Turrets, +100 a minute held), chest contents for places 1–3 and the rest, top-10 lord Gems. The crown still goes to the longest holder, not the top scorer. |
| Citadel garrison troops on the map | Part 60 | The Citadel's 1,000,000 cap counts troops; no per-player share limit inside it. |
| Turret art & Citadel painting | Part 60 | Drawn shapes for now (gold-roof keep, coloured-crystal towers). |
| Tavern details that are ours | Part 63 | Silver crates give 10K Food / 10K Wood / 5K Stone / a 5m speed-up until bag crates exist; Gold bundles are 2×15m, 100 medals, a Rare material or 60m; Ember rates (55 / 30 / 13 / 2%) and its 10-pull price (5,000) aren't in the spec. Keys: daily quest chest gives 2 Silver + 1 Gold until the activity chests come. |
| Hero sources by chapter | Part 63 | Garrick (Chapter 1) is a starter hero until chapters exist; Vaelen / Seraphina / Kaelor drop from the Tavern and monsters like everyone else. |
| Crate sources | Part 64 / 79 | Crates come from the starter bag, Silver Tavern crates, Daily Activity / Chapter / Duel chests, and (part 79) monsters, rally bosses, alliance chests, campaign stages and the expedition idle chest. Gathering, plunder and production stay loose. |
| Old alliance techs retired | Part 66 | Warhorn Logistics, Imperial Harvest, Crimson Vanguard and Citadel Defense levels no longer count; the new tree starts from 0 for every alliance. |
| Alliance tech numbers that are ours | Part 66 | Levels per node (3 / 5 / 10), XP per level (3,000 × 1.5^level, double for 3-level nodes), donation price and rewards, coins per help (30) and rally (500). |
| Territory rules that are ours | Part 67 | Banner price (25,000 Stone), banners can stand anywhere (no need to touch your other land), strongholds count as banners, the mine never runs dry and moves when rebuilt. Turf Supremacy only applies when defending your castle on your land, not to fights out on it. |
| Daily Activity gaps | Part 68 | Silver / Gold keys now come only from the 100-point chest (Gold) and free daily pulls. |
| Chapter & 7-day details that are ours | Part 69 | The spec gave groups of 3 chapters; each chapter's 4 tasks, its title and the 100-Gem + crate rewards between grand rewards are ours. The 7-day bar counts points (3 a task, 35 tasks) for its 25 / 50 / 75 / 100 milestones; the 3★ commander is 64 Lyra shards, the 25-point reward is ours. Arena tasks wait for the Arena. |
| Duel details that are ours | Part 70 | Kill points use the victim's best troop tier (battle logs keep totals only) and go to the rally leader, not every member. No weekly prize for the winning alliance (the spec has only the tally). The old weekly event (part 30) still exists on the server but its screen is gone. |
| Arena & Expedition details that are ours | Part 71 | Retinue tier by stars (1-4★ → T1-T4, 5★ T4); ladder rivals fill the list when fewer than 3 lords are near your rating; Elo K = 32; Sovereign top-50 split 1-10 / 11-25 / 26-50; expedition enemies are two rotating classes (60 / 40) at the band's tier, and you fight with your own troops (nothing is lost). No fight replay screen yet. |

## Things to watch (balance)

| Item | Notes |
| :--- | :--- |
| Instant finish is cheap | One hourglass or 100 Gold still finishes any build, even a 72-hour Castle level (`complete_building_upgrade`). Research and training have the same rule. |
| Much lower production | Part 56 plots make far less than part 47: a Lv 10 Farm went from 56,000 to 6,500 Food an hour. Check that quests, chests and raids still keep players going. |
| 10-hour plot storage rarely matters | Resources bank themselves every hour (parts 36 / 47), so the 10-hour cap almost never hits. Bring back manual collecting if the cap should bite. |
| Curve formulas vs. milestone rows | The spec's formulas give about 10.7M Food and 43 h at Castle 25 instead of 16M and 72 h. The tables keep the formulas' Lv 2 values and go exactly through every milestone row. |
| Castle prerequisites only at milestones | Between milestones the Castle needs only the City Wall one level below. |
| Drill Grounds batch bonus | Picked by us: a quarter of the Drill level's batch size added to every hall. |
| Trap capacity | The old +100 trap room per Workshop level was dropped so the max matches 92,250 with all trap research. |
| Existing players above the new caps | Buildings already above their Castle level stay there but can't go higher until the Castle catches up. |
| Mage attack total | Part 54: mage ATK from research doesn't add up to the spectrum table's total (reported then, not changed). |
| Research passive | Part 54/56: the Academy gives +1% research a level; construction keeps +1% a level up to 5%. |
| March slots | Part 51: slots start at 1, +1 per Signal Runners research. |
| Alliance trade limit | Still 100,000 a day per Alliance Hall (Hall of War) level; the Embassy might suit it better. |
| Monster power vs troop power | Part 57 | The spec's monster power (2,500 at Lv 1) is far below troop power (3,000 T1 infantry ≈ 51,000 power), so early monsters are very easy. Rescale one side if hunts should be harder. |
| Marches 6x longer | Part 57 | Counting distance in the 600-tile grid made every march about 6x longer (bots, rallies, gathering too). |
| Instant finish gone | Part 57 | Speed-ups only cut timers now; gold no longer finishes anything. Watch whether players can keep up with 72 h builds. |
| Wall fires vs. wall level | Part 59 | 3,000 burn per fire is small against a Lv 25 wall (500,000 HP); zeroing mostly comes from siege damage in battle. |
| Throne War pace | Part 60 | 3 % a minute from each rival Turret is harsh: 4 rival Turrets strip ~70 % of a garrison in 30 min. Watch whether holding the Citadel for 3 hours is possible. |
| Decrees are server-wide | Part 60 | One realm's Sovereign buffs every realm; two kings can stack different decree kinds. |
| Stat ceiling audit (Castle 25 maxed) | Spec, 1 Dec · enforced in part 65 | Targets: single-class ATK ~+415–425%, DEF ~+361%, HP ~+350.5%, lethality +58% (+73% mage), PvP mitigation capped at 40%, build/research ~+296–301%, training ~+267.5%, march 256,000, rally 1,000,000, 6 march queues. Not yet checked against the snapshot; lethality and PvP mitigation don't exist yet, and VIP/alliance/turf are still missing. |
| VIP is now always on | Part 61 | The old VIP time (and its gold / hourglass activation) is gone; existing players keep their points but the 12-level table needs 200 points for VIP 1. |
| Event scoring on building power | Part 62 | The spec's +50 points per building power gained (delta on completion) waits for the 6-day Duel. |
| Stat totals vs the audit | Part 65 | The ceilings are enforced, but our maxed totals still fall short of the audit's in places until alliance tech, turf and the remaining hero passives exist. Old stronghold and dragon battles keep their own casualty rules. |
| SQL piece size | p56e is 12.6 KB because `cf_resolve_march` is one statement and can't be split. |
