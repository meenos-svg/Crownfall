# Crownfall database (Supabase)

Every SQL change the game's server needs, in the order to run it.

**Rebuilding from scratch** (for example a new Supabase project): open SQL Editor and run the files
`01` → `140` in order, one per query. A few are long, so run each one on its own and wait for "Success".

**After running:**
- `13_scheduler.sql` turns on the **pg_cron** extension itself. If it complains, enable pg_cron under Database → Extensions and run it again.
- `17_custom_avatars.sql` creates the `avatars` storage bucket and its rules.
- Google sign-in, the Android OAuth client and the app's Supabase URL/key are set up in the
  Supabase dashboard, not here. No secrets live in these files.

**Warning:** `01_schema_tables.sql` starts by dropping the game's tables. Only run it on an empty or
throwaway project, never on the live game.

| File | What it adds |
|---|---|
| 01–03 | Tables, security rules, realms |
| 04 | Empire actions (build, train, harvest) |
| 05 | Alliances, chat, aid |
| 06 | Marches, rallies, battles |
| 07 | Strongholds, garrisons, calls for aid, pacts |
| 08 | Multiple realms, expeditions and camps |
| 09 | Landmarks and territory |
| 10 | Map positions |
| 11 | Land masks: castles only on land |
| 12 | AI lords |
| 13 | Server tick every 30 s (pg_cron) |
| 14–15 | Avatars and AI lord portraits |
| 16 | Lord profiles and mottos |
| 17 | Uploaded avatar photos |
| 18 | Red Dragon world boss |
| 19 | Pikemen and Mages, battle counters (army mix) |
| 20 | Drill Grounds: bigger training batches |
| 21 | Alliance hub: ranks, join requests, settings, announcement, overview, members, rankings |
| 22 | Research Academy: estate research (production, build/train/march speed, attack, siege, dragon) |
| 23 | Watchtower: scouting other castles, scout reports |
| 24 | Daily quests, daily chest, 7-day login calendar |
| 25 | From Iron Crown: Field Hospital (wounded troops), Castle Wall and traps |
| 26 | From Iron Crown: troop tiers T1–T5 (promotion, tiered power and training cost) |
| 27 | From Iron Crown: lord gear (6 slots, Common to Sovereign) and the Forge |
| 28 | From Iron Crown: lord level (from honor) and War / Economy talents |
| 29 | From Iron Crown: the Campaign, 30 single-player stages |
| 30 | From Iron Crown: weekly events, milestone chests and leaderboard |
| 31 | From Iron Crown: the Storehouse (resources safe from raids) |
| 32 | From Iron Crown: Throne War: the Ancient Throne, King and royal titles |
| 33 | Security: other players only see public columns; your own row via my_player() |
| 34 | Weekly event leaderboard prizes for the top 10 (paid by the server each week) |
| 35 | First-time tutorial reward (5 hourglasses + 5,000 of each resource) |
| 36 | Resources collect themselves (no Collect All); daily quest "collect" becomes "build 20 traps" |
| 37 | Mail: letters between lords, plus game letters (welcome, event prizes, royal titles) |
| 38 | Lord portraits: pick which painted lord you appear as |
| 39 | VIP: login-streak points, VIP time, bonuses (yield, free build finish, training, march, hospital, attack, defence) |
| 40 | Chat: World and Kingdom channels, private group rooms, friends and blocking |
| 41 | Battle report details: armies, bonuses, walls and traps recorded with every battle |
| 42 | Speed up a marching army with hourglasses (Fast / Faster pace) |
| 43 | Research trees: 5 new researches (Herbology, Field Medicine, Fortification, Trapcraft, Iron Discipline) and branch prerequisites |
| 44 | Field Hospital heal queue: pick how many of each troop to heal, timed healing or Heal Now with hourglasses |
| 45 | Battle reports show both sides in full: each lord's attack and defence bonuses, troop tiers, lord levels, power lost |
| 46 | Round-by-round battles (from Iron Crown): castle attacks, camp raids and castle rallies fight up to 20 rounds with rows, flanks, wall HP and traps; reports save every round |
| 47 | Farms and mines produce about 2.2x more, shown as real per-hour figures |
| 48 | Stackable Peace Shields: 8h / 24h (Gold) or 3 days (hourglasses), stacking up to 30 days |
| 49 | VIP Store: Gold shop open only while VIP is active, daily limits, items unlock by VIP level |
| 50 | Academy in four tiers: 121 researches in Development, Economy, Combat, Arcane and Traps books (Academy 1–25), Tier II gate, research power, march slots/capacity, rally capacity, gathering speed, load, vaults, troop-tier drills, scout intel, trap research and new battle hooks |
| 51 | March slots start at 1 (+1 per Signal Runners), Embassy reinforcements in allies' castles (fight with the host, recall/send home), alliance resource trade with tax and daily limit |
| 52 | Troop roster: 5 classes × T1–T4 with their own ATK/DEF/HP, march speed, load, train time and cost; pikemen merge into infantry; mages train at the Academy; 8 traps T1–T4 with a build queue; new troop and trap power |
| 53 | 5-class counter matrix (1.25 / 1.00 / 0.85), battle lanes and cavalry flank charges (rounds 1–3), trap volleys in rounds 1–5, trap casualties, auto-repair and a repair queue, replay events in reports |
| 54 | Master progression: march/rally size by Keep tier, Academy passive (construction & research), reference damage formula, casualty split (85% / 60% / 100% PvE + triage), march time by tiles and speed, timed gathering capped by load |
| 55 | Lord level 1–50 (6.25M XP, XP from building/research/PvP/monsters/quests), 215-point War & Economy talent trees, 6-slot equipment with rolled stats, materials & 4:1 fusion, Sovereign set bonus, War/Economy presets, and the stat snapshot used by battles, training, research and marches |
| 56 | Citadel building spectrum: Lv 1–25 cost/timer/power tables for every building (Castle 72 h at Lv 25), the Castle gate and its prerequisites, Embassy & Mage Spire buildings, alliance help, 5-minute free finish, Hall of War rally, ward/trap/wall/storehouse/batch/production tables, 10 h plot storage, Lv 25 plot passives |
| 57 | Realm map as a 600×600 grid with 4 zones; spawner for solo monsters Lv 1–25, rally bosses (tiers 1–5) and resource tiles Lv 1–7; stamina; sequential monster unlocks, class weaknesses, PvE casualties to hospital, monster/boss loot (XP, crates, speed-ups, materials), alliance chests; tile gathering with clean-sweep bonus; timed 5/15/60-minute speed-ups replace instant finish |
| 58 | Heroes: 15-hero starter roster in 4 rarities, shards & 1–5★ ascension, XP to 1.85M (capped by Lord level), 4 skills with star caps and medal costs, leading heroes in the Castle's march hero slots feed the stat snapshot and fire active skills every 4th battle round; hero drops from monsters, bosses, chests and the daily chest; Lord power 2,000 a level |
| 59 | Watchtower: travelling scouts (1K–25K Gold, speed 450), scout vs anti-scout scores, intel tiers 1–25, early warning of incoming marches/rallies/scouts; War Frenzy (15 min, breaks and blocks shields, +5% ATK); city siege: current wall HP, 30% plunder bite above the Storehouse with 15% war tax, 30 min city fires (100 HP/min), 0 HP forced teleport to the Outer Borderlands, free 2,500 HP repairs; Royal Sanctuary for half of hospital overflow |
| 60 | Sovereign Throne War: Citadel at the map centre (700, 700) with 4 Elemental Turrets; wars every 2 weeks (first Saturday 18:00 UTC 20+ days after the realm opens, 6 h window, 3 cumulative hours wins); Black Soil 40 × 40 (no shields, half march speed); Turret bolts 3% a minute on a rival Citadel garrison; 1,000,000 garrison cap led by the first lord's stats; casualties 75% hospital / 15% Sanctuary / 10% dead; High Sovereign (14-day reign) + 7 titles (Queen, Marshal, Architect, Scholar, Master of Arms, Jester, Traitor); weekly 24 h Server Decree (Builder / Harvest / Mobilization) |
| 61 | Gems (everyone starts with 1,000; +300 from the daily chest, 10–150 from alliance chests); VIP 1–12 always on (200 → 420,000 points, login 100 → 300 a day) with output, gather, build, research, train, march, HP/ATK/DEF, hospital, stamina, march-capacity and triage bonuses; 2nd builder queue (VIP 6 or 48 h Builder Hammer), +1 march queue at VIP 8, daily VIP chest (VIP 7 / 10 / 12); Gem Shop: shields 500 / 1,200 / 3,000, random / territory / precise teleports, anti-scout cloak, War Horn / Iron Ward, 25% march recall, rally recall, speed-ups, Builder Hammer, Talent Reset; new-player 72 h shield (drops at Castle 9 or on attacking) |
| 62 | Power spec lock: troops by class and tier (Infantry 17/36/74/163, Cavalry 15/30/65/143, Ranged 13/26/56/122, Mage 13/26/56/123, Siege 18/35/72/159), traps 2/4/8/16 by tier, buildings = Castle curve (200 → 225,000) × category weight (1.00 / 0.65 / 0.45 / 0.42 / 0.35 / 0.22 / 0.14); everyone's power is recounted |
| 63 | The 15 launch heroes (Bram, Rowan, Mira, Aldric Delver · Garrick, Vaelen, Lyra, Seraphina, Torvin · Kaelor, Draven, Sylva, Malakor · Vulkan, Aurelia) with their own passives; old heroes move to the new roster; Tavern: Silver (5 free a day, 100 Gems), Gold (1 free a day, 300 / 2,700 Gems, 10 Legendary shards every 30), Sovereign Ember (realm day 21 + Castle 20, 500 Gems, 10 Sovereign shards every 40); daily quest chest adds 2 Silver keys + 1 Gold key |
| 64 | Army food upkeep (T1 0.2 / T2 0.5 / T3 1.2 / T4 2.8 Food a troop an hour, home + marching + garrisons, loose Food stops at 0, nobody starves); bag resource crates (Food/Wood 1K–2M, Stone 500–1M, Gold 200–500K) safe from upkeep and plunder; open crates and auto-unpack just what a build is missing; Silver Tavern crates go to the bag; everyone gets a starter bag |
| 65 | Master stat ceilings: ATK +425% / DEF +361% / HP +350.5% per class, damage mitigation 40%, lethality 58% (73% mages), build / research speed +301%, training +267.5%, march 256,000, rally 1,000,000, 6 march queues, Battlefield Triage 15%; landmark battles send 60% of the fallen to hospital (100% against guardians) |
| 66 | Alliance Tech: Growth (Grand Charter 50 → 100 members, Brotherhood Helps +20–60 s, Shared Blueprints +1–10% build & research), Territory (Banner Expansion, Homeland Harvest, Tax Haven -2–10%), War (Warhorn Assembly +5–25% rally speed, Coalition Phalanx +5–15% rally size, Turf Supremacy); donations (1 charge / 30 min, 20 max; resources or 20 Gems) earn Honor Coins; officers / leader research; Honor Coins also from helps (30) and rallies (500); Alliance Shop at the spec's coin prices; the old four alliance techs are retired |
| 67 | Alliance territory: banners (9 × 9 tiles, 10 + Banner Expansion up to 40, 25,000 Stone, officers / leader) and strongholds claim land; castle on own turf: +15% city output, +10% trap ATK, Turf Supremacy when defending; tiles on own turf gather +20% + Homeland Harvest; Alliance Resource Mine (one per alliance, on its turf, endless, one march per member); hero load and trap ATK now count |
| 68 | Central event hook (cf_emit) and Daily Activity: 12 tasks worth 145 points (login, collect, build, research, train / traps, gather, monsters, rally boss, donate, help, arena, forge / expedition), 5 chests at 20 / 40 / 60 / 80 / 100 with Gems, VIP points, speed-ups, shards, Gold Key and crates (×1 / ×3 / ×8 / ×18 by Castle bracket); replaces the old daily quests and chest |
| 69 | Chapters 1–15 (4 tasks each, grand rewards at 3 / 6 / 9 / 12 / 15: Vaelen, shield + teleport, Seraphina, Kaelor, Legendary shards); Rise of the Citadel 7-day event (5 tasks a day, 3 points each, milestones 25 / 50 / 75 / 100: Gems, 3★ Lyra, +2% HP castle skin, 3,000 Gems; closes day 10); lifetime counters; reward items you can use later from the Gem Shop |
| 70 | Weekly 6-day Duel (Mon–Sat, 00:00 UTC): day themes Base & Gather, Academy & Forge, Monster & Boss, Hero Ascension, Total Mobilization, Kill Event with the spec's point values; 3 personal chests a day; alliances paired by power (1 v 2, 3 v 4…) with days-won tally; replaces the old weekly event screen |
| 71 | Hero Vanguard Arena: 5-hero teams (front 2 / back 3), 1,000-troop retinues by class and stars, no losses; 5 free tickets a day + 5 more at 50 Gems; Elo (K 32) with ladder rivals when few lords; tier daily coins and weekly Gems / shards; Arena Shop (500 coins: Legendary shard or Epic material). Solo Expedition: stages 1–60 (T1–T4 bands, the spec's power ranges, rotating class pairs), first-clear prizes every 5th stage, 24 h idle chest (hero XP, medals, Gold by band) |
| 72 | Combat gaps: hero passives in battle (monster damage, damage vs Infantry, cavalry flank damage, hero march speed in travel time, Kaelor / Garrick -10% damage taken); burn rival banners (RAID on BANNER, 50,000+ militia, scores 15,000 on Duel Day 6, both alliances told); Master of Arms heals 10% faster |
| 73 | Economy gaps: typed speed-ups (build / research / train / heal; 5m, 15m, 60m, 8h at 25% off; a timer spends its own kind first); Forge fusion timers (5 min Rare → 4 h Sovereign each, Forge -2% a level to -50%; collect or speed up); upkeep cuts to 50% (Lv 25 Farm, Royal Stewards, VIP 6+, Ration Seal, own turf); alliance help on the 2nd builder queue |
| 74 | VIP perks: VIP 2 instant-return gatherers once a day (home now with the share of the trip done), VIP 3 monster multi-hit (2–5 monsters in a row, nearest free one of the same level, stamina each), VIP 5 batch quick-heal (heal what you can afford + speed-ups in one tap), VIP 9 third gear preset (Custom) |
| 75 | Several plots of one building: up to 4 Field Hospitals, 4 Drill Grounds and 4 each of Farm / Sawmill / Quarry / Gold Mine (keys HOSPITAL2..4 etc., level 0 until built, same costs, times and power). Plot 2 opens at Castle 10, 3 at 15, 4 at 20. Every plot adds its beds, batch quarter, output, Lv 25 bonus and power |
| 76 | Small gaps: zone pass on precise teleports (zone 2 / 3 / 4 need Castle 10 / 16 / 22), Extinguisher (100 Gems) puts out a burning city, VIP points for Gems (100 for 100, 1,000 for 900) |
| 77 | Throne War rewards: war points (5 a troop knocked out at the Citadel or a Turret during the war; rallies split by troops sent; garrison kills go to the holding alliance; +100 a minute holding the Citadel), live ranking in the Royal Court, war chests for the top 3 alliances (1,500 / 1,000 / 600 Gems + speed-ups + materials; 200 Gems for the rest) and 1,000 / 600 / 300 Gems for the 10 best lords |
| 78 | Heroes per march: every march carries its own heroes (default: your free leading heroes; the Dispatch screen can pick others, up to your hero slots). A hero out on a march boosts only that march and doesn't defend the castle until it's home. Rallies keep the leader's leading heroes |
| 79 | Rewards as bag crates: monster hunts, rally bosses, alliance chests, campaign stages and the expedition idle chest pay sealed crates (safe from upkeep and raids); amounts under the smallest crate go in loose. Gathering, plunder and production stay loose |
| 80 | Polish: battle reports give 600-tile grid coordinates (`att_tile` / `def_tile`), Lv 24 scout reports list buildings and research again, the Daily Activity research task counts as done once every research is maxed |
| 81 | New counters and Siege: a counter wheel (Foot beat Cavalry & Siege, Cavalry & Siege beat Ranged & Mages, Ranged & Mages beat Foot; +25% / -15%, Pikemen +35% vs Cavalry, Infantry +35% vs Siege); field ATK / HP evened out (Infantry & Pikemen x1.145, Cavalry & Mages x0.965, Siege x1.23); Expedition enemies rotate through all six classes |
| 82 | Max-level balance: every type's research tops out at +50% ATK / +25% DEF / +25% HP (class DEF research now adds HP too; Mage extras moved to all-troop bonuses), DEF % divides damage taken so equal buffs cancel, Pikemen get Infantry hero bonuses, hero skills 0.06 of the spec % (cap +120% per type), stronger Siege heroes |
| 83 | Faster battles: troop-on-troop damage x2 at Tier 1 rising to x5 at Tier 4, so mixed-army battles end in about 7–10 rounds (maxed about 12) instead of running to the 20-round limit; walls and traps unchanged |
| 84 | Lean downloads: the app fetches only what changed (map_spawns_since, marches_since, newer battle reports and chat lines) instead of whole lists every few seconds — about 90% less data; daily clean-up of reports and chat over 30 days and finished marches over 7 days |
| 96 | Bigger realm: every realm is 3x wider (4,200 units, 300 × 300 map squares, 1,800 × 1,800 tiles); every stored position is scaled once (castles, strongholds, camps, marches, rallies, spawns, banners, sites, landmarks, dragon), zones scale with it, marches cover 2.4 tiles a second (was 1.2, so the same share of the map takes 1.5x as long), 3x monsters and resource tiles and 2x rally bosses; the land mask is read at a third of the scale (parts 85–95 were app-only art) |
| 97 | Realm 1's new painted map: a full-detail land map (one bit per square, `land_mask_hi`) traced from the new painting's water, lava and mountains; castles, strongholds, camps, landmarks and the dragon on blocked ground move to the nearest open spot; monsters and tiles never spawn on water, lava or mountains (all realms); Bastion 3 moves out of a lava rift |
| 100 | Isometric map footprints: castles and strongholds 2x2 with a 1-square ring, camps 2x2, landmarks / bastions / the dragon / rally bosses 3x3, monsters and tiles 1x1; footprints never overlap or sit on blocked land; spawns stand in the middle of their square and bosses get a 3x3 spot; idle monsters and tiles under a castle, stronghold, camp or the dragon make way (busy ones block the spot); existing overlaps are cleared once |
| 103 | The Sovereign Citadel is the realm's centrepiece: 9x9 squares (was 3x3); the Black Soil no-man's-land marsh round it grows to squares 137-165 (29x29, turrets inside), no monsters or tiles spawn on it; castles and strongholds on it and camps on the Citadel move to the nearest open spot, idle spawns on it are cleared |
| 107 | Troops stored per tier (`players.troop_stacks`, first step to meat shields): a trigger keeps the stacks and the per-type columns in step (added troops join your current tier, removed ones come off the top, a promotion still moves the whole type), so nothing plays differently yet |
| 108 | The row-queue battle engine (meat shields): armies split into (type, tier) stacks queued front to back (Infantry, Cavalry, Mages, Ranged, Siege; T1 before T4); cavalry flank charge rounds 1-3, mages ignore 40% DEF and cleave 20% onto the next stack, ranged focus cavalry / mages, siege fires on odd rounds at the traps then the back row; a wiped stack of 250+ (or 1% of its army) soaks overkill, a smaller one passes 85% on; up to 20 rounds, defender wins a stalemate; per-stack results and round events in reports |
| 109 | Training, upgrading and sending by tier: Academy promotion now unlocks a tier (troops you own stay put); start_troop_training takes a tier (any unlocked one); upgrade_troops pays the cost difference to lift some troops; marches carry their tiers ("_t" in the troop list; senders may pick tiers, otherwise highest first); battles fight and lose by tier, survivors and rally / garrison / embassy shares come home at their own tier; the hospital keeps wounded per tier (highest heal first) |
| 110 | Battle telemetry for the 4-tab report: each round records every stack still standing and the traps left; each stack its damage dealt and taken; the battle its micro-layer thresholds, overkill that bled through trampled layers, cavalry flank kills, siege backline kills, trap attack bonus and starting traps. Nothing plays differently |
| 111 | No "rainbow" micro-layers: a layer's size is judged by the troops standing as the round it falls begins (a 1-troop leftover no longer soaks a round), a too-small layer passes 100% of the leftover damage on (was 85%), and too-small layers fight behind the full-size stacks of their row (siege shells the last full-size stack). Real meat shields are unchanged |
| 112 | Shield tier matters: a falling full-size layer soaks at most 3x its own HP (was everything); the rest goes on to the next stack. Higher tiers have far more HP, so a T3 shield now protects much better than a T1 one of the same size |
| 113 | The Royal Sanctuary keeps tiers (revived troops return at their own tier); one counter wheel everywhere: cf_counter_bonus (army mix %, campaign, strongholds, landmarks) now uses the battle engine's counters |
| 114 | The Ancient Wyrm, part 1 (the fight): every Friday 20:00 New York time a Wyrm rises in each realm's Black Soil for 24 hours; marches and rallies strike it for up to 10 rounds; three phases (Scales: ranged x0.5, siege x1.2; Wings: no flank charge, fire breath on your front line; Fury: hits 60% harder, mages x1.5); meat shields work; nobody dies (hospital, then Sanctuary); damage earns Wyrm Scales and fills the realm leaderboard (`my_wyrm()`); slain: next one a level up, escaped: a level down |
| 115 | The Ancient Wyrm, part 2 (rewards): by mail when it falls or leaves: everyone chest, player ranks (1, 2-3, 4-10, 11-50), the top 3 alliances' members; slain: everything +50%, and the Wyrmslayer title + Wyrmscale frame (kept for good) for the killing blow and the top 3; titles and frames (`set_cosmetics`, shown on lord profiles); the Scales shop (`wyrm_shop`, `buy_wyrm_item`) with weekly limits |
| 116 | The realm map search remembers your last kind and each kind's level, on any device (`players.map_search`, `save_map_search`) |
| 117 | Alliance Tech v2: the 36-node tree in 4 tabs, 3-card donations with crits and a 4-hour overheat cooldown, R4/R5 research timers (Grand Council adds a 2nd slot), Alliance Funds stocking the Alliance Store, donation rankings, and every node's buff wired in. **Resets every alliance's tech to 0.** |
| 118 | The Event Center calendar: `event_calendar()` lists every scheduled event's windows for the next 2 weeks (Rise, Duel, Wyrm, Throne War, Arena week, plus always-on Dragon and Campaign) |
| 119 | Fast / Faster Pace pay with a Pace item (or a 25% March Recall), then 60m speed-ups, then Gems (150 / 300), so they work without speed-ups |
| 120 | March formations I-V: `players.march_formations` and `save_march_formation` (Troop Details edits them, Dispatch fills a march from one) |
| 121 | The game is now **The Final Oath**: the system mail / chat sender and welcome mail, plus two names from the old title (Oathsworn Aureate Pit, Oathsworn Supremacy) |
| 122 | Alliance settings: the leader can change the **tag**, choose **Open to all / Ask to join**, and set a **power required to join** (joining and asking both check it; invites skip it) |
| 123 | Daily Quests v2: 22 tasks (10–30 points each), daily chests at 20/60/120/170/220/300, Exquisite Bronze/Silver/Gold chests at 100/200/300 for active VIP 1+, and a weekly bar (600/1200/1800) |
| 124 | Realms 2 and 3 get full-detail land maps (the Citadel and every site on land), and anything on water, lava or rock in any realm moves or respawns on land |
| 125 | Teleports fixed (Territory lands 2–8 squares from a stronghold or your leader; Random searches the whole outer ring) and **Realm Passage**: move your castle to another realm (free once at Castle ≤ 6, then 2,000 Gems; leaves your alliance; 7-day cooldown; 8-hour shield) |
| 126 | **Alliance teleport invites**: leaders/officers tap open ground on the map → Teleport Invite → pick a member; the member gets a mail and a map banner and teleports there free if they accept (24 h) |
| 127 | **Discord bot lookups**: read-only `bot_player`, `bot_alliance`, `bot_leaderboard` (public info only: name, power, castle, realm, alliance) for `!player`, `!alliance`, `!top` |
| 128 | **Gem Shop → bag**: `gem_shop_stock` buys shields, teleports, horns and other items into your bag to use later (speed-ups already went there) |
| 129 | **Security**: internal `cf_` helpers can no longer be called straight from the API (anyone with the app's public key could call e.g. `cf_spawn_wyrm`) |
| 130 | **Training queues**: every troop building (Barracks, Stables, Archery, Siege Workshop, Mage Spire) trains at the same time (`players.train_queues`) |
| 131 | **Daily task fixes**: alliance tech donations count for "Alliance Donation" (#184); "Collect Resources" dropped from the pool, since city resources bank themselves (#187) |
| 132 | **Realm 1 land map**: the server's realm-1 land mask was cut short, so it judged water by the old map and refused teleports the app showed green |
| 133 | **Lord talent trees** (stage 1): Warfare, Economy and Balance, 39 nodes in `talent_nodes` (from `tools/talents/tree.py`), `learn_talent_node`; old talents refunded for free |
| 134 | **Lord active skills** (stage 2): `cast_lord_skill`, `players.skill_state`; Immediate Return, Total Mobilization, Rescue, Arcane Cataclysm, Bumper Harvest, Crazy Gathering, Instant Gather, Energetic Surge, Trap & Mana Surge, Sovereign's Sanctuary |
| 135 | **Command Sanctum** (stage 3): new building on the central plaza, Castle 6, levels 1-25; -0.4% Lord skill cooldown per level (`cf_skill_cdr`) |
| 136 | **Talent passives wired**: stamina recovery, troop load, monster march speed and damage, heal cost and speed, trap building speed, castle defenders' DEF, siege vs walls; Sanctuary's +20% Mage damage |
| 137 | **Main & Growth Quests**: every chapter task claims its own reward (Core quest = the Castle task); chapter reward pays any unclaimed ones; 17 Growth tracks (troops & combat, economy, power & heroes, alliance) with tiered rewards: my_growth / claim_growth / claim_chapter_task |
| 138 | **Loot Engine**: every monster, boss and emptied tile rolls from one `loot_tables` table (tunable live) via `cf_roll_loot`; family materials (Beast Hide, Stolen Silver, Harpy Feather, Golem Ore, Outpost Rune) needed to forge grade 2+; Sovereign Sigil (tier-5 boss only) needed for grade 5; rare finished gear drops; bad-luck protection; first-kill bonus per monster level; boss loot by rally share + MVP roll; VIP luck; `loot_events` multipliers; `loot_log` (last 50) via `my_loot_log`; `loot_preview` for the app; lucky Legendary+ drops announced in realm and alliance chat |
| 139 | **Production & Training Boosts**: PROD_BOOST_1D / 7D (+25% estate food, timber, stone, gold; 400 / 2,000 gems, 1-day also 20,000 Honor) and TRAIN_BOOST_1D / 7D (+30% training speed; 600 / 3,000 gems, 1-day also 30,000 Honor); stack by adding time, sit on top of the stat ceilings, can be bought into the bag |
| 140 | **Turf fix** for the 300 x 300 realm: strongholds claim 13 x 13 squares (what the map draws), banners 5 x 5 and must touch your land, rival land can't overlap, banners plantable across the whole realm (the old tile-595 edge check is gone), new strongholds 13+ squares apart; the Alliance Mine can be built anywhere on your turf |
