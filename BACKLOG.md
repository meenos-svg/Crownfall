# Crownfall backlog

What's still to build, and what to keep an eye on. Update this with every part.

## Not built yet

| Item | Where it came from | Notes |
| :--- | :--- | :--- |
| Several plots of one building | Part 56 | Up to 4 Field Hospitals, 4 Drill Grounds and several resource plots of each type. Right now there's one of each, so hospital beds stop at 45,000 (the spec says 4 × 45,000 = 180,000). |
| Material fusion time | Part 56 | Fusing is instant, so the Forge's fusion-time cut (−2% a level, −50% at Lv 25) doesn't apply. |
| Painted art for the Embassy and Mage Spire | Part 56 | Placeholder: recoloured Hall (teal) and Academy (violet). |
| Scout reports no longer list buildings / research | Part 59 | The new intel tiers replace them; add them back if wanted. |
| Anti-Scout Cloak, Gem extinguish (100 Gems) | Part 59 | `cloak_until` is checked but nothing sets it yet (needs the Gem / Honor shop). |
| Sanctuary revive rules | Part 59 | Ours: once a day after 3 daily quests, a quarter of the pool, 30 Food + 30 Wood a troop, pool kept 7 days. |
| Alliance help on research from the Research screen | Part 56 | The server takes research help (`request_alliance_help('RESEARCH')`); the app only has the button on builds. |
| Mages at higher tiers | Part 52 | More troop tiers were promised; the roster stops at T4. |
| Typed speed-ups | Part 61 | The Gem Shop sells universal speed-ups only; typed (build / research / train / heal) at -25% need their own inventory. |
| VIP perks not built | Part 61 | VIP 1 auto-collect is already everyone's; not yet: instant-return gatherers (VIP 2), monster multi-hit (VIP 3), batch quick-heal (VIP 5), gear preset swap (VIP 9). |
| Gem sources | Part 61 / 68 | 1,000 starting Gems, Daily Activity chests (500 a day), 10–150 per alliance chest. (The old daily quest chest's 300 Gems and keys went with it.) No Gem → VIP point purchases. |
| Precise teleport zone pass | Part 61 | No zone pass check yet; precise teleports only refuse blocked ground, other castles and the Black Soil. |
| 2nd queue and alliance help | Part 61 | Alliance help only speeds the first construction queue. |
| VIP 11 march capacity in the app | Part 61 | The server adds +10%; the app's march-size slider doesn't yet. |
| Heroes lead all marches | Part 58 | Leading heroes boost every march and the castle's defence; picking heroes per march comes later. |
| Alliance chest contents | Part 57 | The spec names the tiers only; contents are ours (Bronze 15K Food & Wood + 5m … Sovereign 600K each + 2×60m + Legendary material). |
| Heal-speed and research-cost titles | Part 60 | Master of Arms' +10% healing is defined but healing speed isn't wired into the hospital yet. |
| Throne War rewards and events | Part 60 | No war chests, kill points or alliance rankings for the war yet; the winner gets the crown only. |
| Citadel garrison troops on the map | Part 60 | The Citadel's 1,000,000 cap counts troops; no per-player share limit inside it. |
| Turret art & Citadel painting | Part 60 | Drawn shapes for now (gold-roof keep, coloured-crystal towers). |
| Hero passives not used in battle yet | Part 63 | Troop load, monster damage, damage vs Infantry, flank damage and hero march speed are on each hero but nothing reads them yet; Kaelor's -10% damage taken and Garrick's +10% shield aren't in the active skill. Trap HP / ATK, lethality, spell pen, gathering and class stats are live. |
| Tavern details that are ours | Part 63 | Silver crates give 10K Food / 10K Wood / 5K Stone / a 5m speed-up until bag crates exist; Gold bundles are 2×15m, 100 medals, a Rare material or 60m; Ember rates (55 / 30 / 13 / 2%) and its 10-pull price (5,000) aren't in the spec. Keys: daily quest chest gives 2 Silver + 1 Gold until the activity chests come. |
| Hero sources by chapter | Part 63 | Garrick (Chapter 1) is a starter hero until chapters exist; Vaelen / Seraphina / Kaelor drop from the Tavern and monsters like everyone else. |
| Upkeep reductions | Part 64 | Only the Lv 25 Farm (-2%) cuts upkeep. The Economy talent (-15%), VIP / alliance / item cuts (-27%) and the Drill Grounds' upkeep efficiency aren't wired; cap is 50%. Upkeep counts at most 10 hours offline, like production. |
| Auto-unpack for research and training | Part 64 | Only buildings have the "open crates & upgrade" button; research and troop batches still need loose resources. |
| Crate sources | Part 64 | Starter bag, Silver Tavern crates. Chests, events and quests still pay loose resources. |
| Old alliance techs retired | Part 66 | Warhorn Logistics, Imperial Harvest, Crimson Vanguard and Citadel Defense levels no longer count; the new tree starts from 0 for every alliance. |
| Alliance tech numbers that are ours | Part 66 | Levels per node (3 / 5 / 10), XP per level (3,000 × 1.5^level, double for 3-level nodes), donation price and rewards, coins per help (30) and rally (500). |
| Territory rules that are ours | Part 67 | Banner price (25,000 Stone), banners can stand anywhere (no need to touch your other land), strongholds count as banners, the mine never runs dry and moves when rebuilt. Turf Supremacy only applies when defending your castle on your land, not to fights out on it. |
| Daily Activity gaps | Part 68 | The Arena task can't be done until the Hero Arena exists (100 is still reachable: 130 points without it). Research doesn't auto-complete when all research is maxed. Silver / Gold keys now come only from the 100-point chest (Gold) and free daily pulls. |
| Chapter & 7-day details that are ours | Part 69 | The spec gave groups of 3 chapters; each chapter's 4 tasks, its title and the 100-Gem + crate rewards between grand rewards are ours. The 7-day bar counts points (3 a task, 35 tasks) for its 25 / 50 / 75 / 100 milestones; the 3★ commander is 64 Lyra shards, the 25-point reward is ours. Arena tasks wait for the Arena. |
| Duel details that are ours | Part 70 | Kill points use the victim's best troop tier (battle logs keep totals only) and go to the rally leader, not every member. Banners can't be burned yet, so that 15,000 is unused. No weekly prize for the winning alliance (the spec has only the tally). The old weekly event (part 30) still exists on the server but its screen is gone. |
| Arena & Expedition details that are ours | Part 71 | Retinue tier by stars (1-4★ → T1-T4, 5★ T4); ladder rivals fill the list when fewer than 3 lords are near your rating; Elo K = 32; Sovereign top-50 split 1-10 / 11-25 / 26-50; expedition enemies are two rotating classes (60 / 40) at the band's tier, and you fight with your own troops (nothing is lost). No fight replay screen yet. |
| Battle-report coordinates | Part 57 | Reports still show 100-square coordinates, not the 600-tile grid. |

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
| Building power total | Part 62 | The spec's 2,328,750 counts 16 resource plots and 4 Hospitals / Drill Grounds; this game has one of each, so a maxed city is 1,653,750. |
| Wall fires vs. wall level | Part 59 | 3,000 burn per fire is small against a Lv 25 wall (500,000 HP); zeroing mostly comes from siege damage in battle. |
| Throne War pace | Part 60 | 3 % a minute from each rival Turret is harsh: 4 rival Turrets strip ~70 % of a garrison in 30 min. Watch whether holding the Citadel for 3 hours is possible. |
| Decrees are server-wide | Part 60 | One realm's Sovereign buffs every realm; two kings can stack different decree kinds. |
| Stat ceiling audit (Castle 25 maxed) | Spec, 1 Dec · enforced in part 65 | Targets: single-class ATK ~+415–425%, DEF ~+361%, HP ~+350.5%, lethality +58% (+73% mage), PvP mitigation capped at 40%, build/research ~+296–301%, training ~+267.5%, march 256,000, rally 1,000,000, 6 march queues. Not yet checked against the snapshot; lethality and PvP mitigation don't exist yet, and VIP/alliance/turf are still missing. |
| VIP is now always on | Part 61 | The old VIP time (and its gold / hourglass activation) is gone; existing players keep their points but the 12-level table needs 200 points for VIP 1. |
| Event scoring on building power | Part 62 | The spec's +50 points per building power gained (delta on completion) waits for the 6-day Duel. |
| Stat totals vs the audit | Part 65 | The ceilings are enforced, but our maxed totals still fall short of the audit's in places until alliance tech, turf and the remaining hero passives exist. Old stronghold and dragon battles keep their own casualty rules. |
| SQL piece size | p56e is 12.6 KB because `cf_resolve_march` is one statement and can't be split. |
