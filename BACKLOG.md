# Crownfall backlog

What's still to build, and what to keep an eye on. Update this with every part.

## Not built yet

| Item | Where it came from | Notes |
| :--- | :--- | :--- |
| Heroes | Part 55 (hero caps), part 56 (March Hero slots) | The stat snapshot has `heroes = 0`. The Castle already opens 1 / 2 / 3 hero slots at Lv 1 / 10 / 20 (`cf_hero_slots`), but nothing uses them yet. |
| Several plots of one building | Part 56 | Up to 4 Field Hospitals, 4 Drill Grounds and several resource plots of each type. Right now there's one of each, so hospital beds stop at 45,000 (the spec says 4 × 45,000 = 180,000). |
| Army upkeep | Part 56 | There's no upkeep system. The Lv 25 Farm bonus (−2% upkeep) and the Drill Grounds' upkeep efficiency do nothing yet; the snapshot reports `upkeep` for later. |
| Material fusion time | Part 56 | Fusing is instant, so the Forge's fusion-time cut (−2% a level, −50% at Lv 25) doesn't apply. |
| Watchtower early warning | Part 56 | No incoming-march warning exists. The Watchtower's +1% a level (lead time, anti-scout) is only shown in the snapshot (`watch`); scouting is unchanged. |
| Painted art for the Embassy and Mage Spire | Part 56 | Placeholder: recoloured Hall (teal) and Academy (violet). |
| Embassy / Mage Spire in scout reports | Part 56 | Watchtower Lv 16+ reports still list only the older buildings. |
| Alliance help on research from the Research screen | Part 56 | The server takes research help (`request_alliance_help('RESEARCH')`); the app only has the button on builds. |
| Mages at higher tiers | Part 52 | More troop tiers were promised; the roster stops at T4. |
| VIP 1–12, 2nd builder queue, 6th march queue | Part 57 request | Next PR (VIP spectrum folded into the stat snapshot). |
| Alliance tech tree, donations, Honor Coins & shop, territory flags and turf buffs, Alliance Resource Mine | Part 57 request | PR after VIP. Homeland Harvest / territory gathering buffs wait for this. |
| Monster multi-hit slider (VIP 3), +10% stamina recovery (VIP 4) | Part 57 | Comes with VIP 1–12. |
| Alliance chest contents | Part 57 | The spec names the tiers only; contents are ours (Bronze 15K Food & Wood + 5m … Sovereign 600K each + 2×60m + Legendary material). |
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
| SQL piece size | p56e is 12.6 KB because `cf_resolve_march` is one statement and can't be split. |
