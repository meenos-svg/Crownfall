# Crownfall test queue

Things built but not yet tested on a real phone. Tick them off as you go.
Most need a second Google account (a friend or a second phone).

## Alliances (SQL part 5)
- [x] Create an alliance (Herald posts "founded")
- [x] Alliance chat sends and shows up
- [x] Request aid appears in the aid list
- [ ] Second account joins an open alliance
- [ ] Invite a lord to an invite-only alliance; they accept / decline
- [ ] Donate to someone else's aid request (resources move, donor gets honor)
- [ ] Contribute to alliance tech (costs 150 gold, XP goes up, levels at the bar)
- [ ] Promote / demote an officer
- [ ] Transfer leadership, then leave
- [ ] Kick a member
- [ ] Leader alone leaves → alliance disbands

## War (SQL part 6)
- [ ] Gather from a resource site: troops leave, come back with the reward
- [ ] Raid a Shadow Bastion: report shows in the War Room with losses and plunder
- [ ] Recall a march before it lands: troops come home
- [ ] A 4th march is refused (3 slots)
- [ ] Raid a shielded player is refused
- [ ] Raid an unshielded second account: both lose troops, loot moves, both see a report (theirs says DEFENSE)
- [ ] Attacking drops your own Peace Shield
- [ ] Defender's alliance chat gets a Herald message about the raid
- [ ] Launch a rally: alliance chat shows the WAR RALLY call
- [ ] Second account joins the rally (sends all troops at home)
- [ ] Leader taps Launch Strike: rally shows as LAUNCHED with a countdown
- [ ] Rally lands: report for both, loot split by power sent
- [ ] Your march lands while your app is closed: report is there next time you open it

## Painted realm maps
- [ ] Each realm shows its painted map (Crownlands green, Aether Reach misty, Emberfall volcanic)
- [ ] Bastions, nodes and landmarks sit on land, not in lakes or lava
- [ ] Zooming in still looks sharp enough
- [ ] No castles in lakes, lava or mountains (existing ones were moved)
- [ ] Relocating / camping / raising a stronghold in water or lava is refused with a clear message

## Painted map sprites
- [ ] Castles show as painted castles (small keep → stone castle at Keep 6 → grand citadel at Keep 13)
- [ ] Coloured pennant on each castle: gold you, blue alliance, red others; green dome when shielded
- [ ] Shadow Bastions are the purple ruin; the Obsidian Citadel is the volcano fortress
- [ ] Strongholds use the painted fortress with siege ring, aid beacon and wall bar still showing
- [ ] Landmarks (mine, quarry, lumberyard, granary, shrine), resource sites and visitor camps are painted too

## Avatars (SQL part 14)
- [x] Tap the circle at top-left → picker opens
- [x] Pick a crest: it shows in the top bar with the Keep level badge
- [ ] Pick Google: your Google photo shows
- [x] The 10 painted portraits appear in the picker and look right in the top bar
- [x] Your photo (SQL part 17): pick a photo from the phone → it becomes your avatar; others see it on your castle
- [ ] Tap another castle on the map: their avatar shows in the sheet

## Lord profiles (SQL part 16)
- [ ] Tap your avatar → your profile: title, alliance, realm, motto, honor bar, war record
- [ ] Edit motto, rename and change avatar from your profile
- [ ] Tap another castle → View profile → their card (AI lords show their motto)
- [ ] Alliance roster rows show avatars and open profiles
- [ ] As leader/officer, Invite to alliance from an unaffiliated lord's profile

## Citadel
- [ ] Chimney smoke and building colours look right on your phone

## Strongholds & pacts (SQL part 7)
- [x] Leader long-presses the map → raise stronghold (3,000 Stone, 2,000 Gold); it appears for everyone
- [ ] Too close to a bastion/castle/other stronghold is refused
- [x] Member reinforces the stronghold; their name shows under Defenders
- [ ] Withdraw my troops brings them home instantly
- [x] Call for aid works (still to check with a 2nd account: outsider can't reinforce; after Call for aid they can (shows "relief"), gold beacon on the map)
- [ ] Enemy Siege: walls drop, red ring pulses, Herald tells the alliance (and pact allies)
- [ ] Enemy rally on a stronghold
- [ ] Walls hit 0 → stronghold falls, garrison comes home, attacker gets 1,500 gold (rally: 3,000 shared)
- [ ] 30 minutes with no attacks → walls repaired, siege and call for aid end
- [ ] Offer a pact from the Pacts tab; other leader accepts → both chats get "SEALED"
- [ ] Pact allies can't raid each other's castles or strongholds; can reinforce each other
- [ ] End a pact

## Realms & expeditions (SQL part 8)
- [ ] Realm chips at the top of the map switch between Crownlands, Aether Reach and Emberfall Wastes
- [ ] Each realm has its own landscape, kingdoms and strongholds
- [ ] In another realm, long-press → Expedition dialog → camp appears faded, then solid after ~90s
- [ ] From the camp: raid a bastion / gather; survivors return to the camp, loot goes home
- [ ] Raid a local kingdom from the camp
- [ ] Raiding a kingdom in another realm from home is refused ("Set up a camp there first")
- [ ] A local raids your camp: if they win, the camp is routed and survivors come home
- [ ] Recall: banner counts down, troops arrive home
- [ ] Alliance leader camped abroad can raise the stronghold in that realm
- [ ] Rally button is hidden abroad
- [ ] New accounts land in the emptiest realm

## Landmarks & territory (SQL part 9)
- [ ] Six landmarks per realm on the map (mine, quarry, lumberyard, granary, cold mine, shrine)
- [ ] Territory zones tint around castles, strongholds and held landmarks (gold you, blue alliance, red rivals)
- [ ] Defeat a landmark's guardians → it flies your alliance banner, your survivors become its garrison
- [ ] Alliance member reinforces a held landmark
- [ ] After a while the garrison gets paid (check gold/stone/etc. go up); the Shrine raises alliance tech XP
- [ ] Withdraw my troops pays your share and brings them home
- [ ] A rival alliance attacks it: if they win it changes hands and the old garrison goes home
- [ ] Capture a landmark in another realm from your camp

## AI lords (SQL part 12)
- [ ] Six AI lords per realm appear on the map with "(AI)" after their name
- [ ] Their marches move around the map (gathering, bastions, landmarks)
- [ ] Each realm's bot alliance ([IRON], [MIST], [ASH]) holds a couple of landmarks; you can take them
- [ ] Raid a weak AI lord (Keep 2-3): loot and a battle report
- [ ] After you raid a bot, it may strike back within a day
- [ ] AI lords never attack you while your Peace Shield is up

## Red Dragon world boss (SQL part 18)
- [ ] A red dragon with a health bar shows on the map in your realm (it's also first in the target strip)
- [ ] Tap it: the sheet shows level, HP, "flies off in", the hoard and a damage estimate
- [ ] Strike it: the army marches, the HP drops, some troops come home burned, and the report says STRUCK
- [ ] Sound a War Rally on it: alliance members can join; the rally hits harder
- [ ] The leaderboard lists lords and alliances by damage; tapping a lord opens their profile
- [ ] Kill it: everyone who hit it gets resources by share, the killer gets bonus gold, and the alliance chat announces it
- [ ] After a kill, the map says when the next dragon lands (2 hours later, one level higher)

## New troops & army mix (SQL part 19)
- [ ] Barracks shows two tabs, Oathsworn Infantry and Ironwall Pikemen; Pikemen are locked (🔒) until Barracks Lv 3
- [ ] Keep shows Emberveil Mages, locked until Keep Lv 5; once unlocked you can train them
- [ ] The Keep's garrison chips show Pikemen and Mages
- [ ] Every march sheet has one slider per troop type plus All / Half / None
- [ ] Send only Pikemen or only Mages on a raid: it marches (no "select at least 1 troop" error)
- [ ] Battle reports show "Army mix +X%" or "-X%" (e.g. Pikemen into a cavalry-heavy lord = big plus)
- [ ] Recalled marches, rallies and expeditions bring Pikemen and Mages home

## Drill Grounds (SQL part 20)
- [ ] A new teal building, "Drill Grounds", stands in the citadel left of the Ashbow Range (placeholder art)
- [ ] Tap it: it shows the current batch size (250 at Lv 1) and the next level's
- [ ] Upgrade it: the training slider in the Barracks, Stables etc. now goes higher (+50 per level)
- [ ] Training a big batch works and the server doesn't cut it back to 250

## Notifications (phone-side)
- [ ] Your own Lord profile has a SETTINGS section with a Notifications switch and 4 alert types
- [ ] Turning Notifications on asks for permission (Android 13+); "Allow notifications" shows if you refused
- [ ] Start training, close the app: "Troops ready" arrives when the timer ends
- [ ] Start an upgrade, close the app: "Upgrade complete" arrives on time
- [ ] Send a raid, close the app: about 40 s after arrival you get "Victory at …" / "Defeat at …"
- [ ] Have someone (or an AI lord) attack you while the app is closed: "Your kingdom is under attack!" within ~15 min
- [ ] An alliance mate calls a War Rally while you're away: you get a rally alert
- [ ] A dragon landing in your realm sends an alert
- [ ] Turning a type off stops that alert; no alerts pop while the game is open on screen

## Alliance hub (SQL part 21)
- [ ] Alliance screen opens on a new Home tab: stats, territory, recent battles; tabs scroll sideways
- [ ] R4/R5 can pin an announcement; it shows on Home and at the top of Chat; R1–R3 can't
- [ ] Chat shows avatars, your messages on the right, joins/research as small gold lines, rallies/aid as banners
- [ ] Leader: Home → Settings changes name, motto, crest colour and open/ask-to-join
- [ ] With "ask to join" on, a lord outside sees "Ask to join"; the request appears in Members for R4/R5 with Accept/Decline
- [ ] Members tab: rank badges R1–R5, online dot, "seen 2h ago", sort by Rank/Power/Active/Given
- [ ] Tap a member: aid given, research, rallies, dragon damage; R4/R5 can set R1–R3
- [ ] Rankings tab lists top alliances (all realms / my realm), yours highlighted

## Building action bubbles
- [ ] Tap a building: bubbles pop above it (Info, Upgrade, Speed Up, plus Recruit on Barracks/Stables/Range/Foundry/Keep)
- [ ] Tap the same building or empty ground: the bubbles close
- [ ] Upgrade starts the upgrade straight away (green when you can afford it); if you can't, it opens the panel to show why
- [ ] Speed Up is dim unless that building is upgrading or training; when lit it speeds that timer
- [ ] Info and Recruit open the building's panel

## Construction effects
- [ ] While a building upgrades, timber scaffolding stands in front of it, dust puffs roll off its base and little hammer sparks flash
- [ ] When the upgrade finishes (or is sped up) the scaffolding and dust disappear
- [ ] The scaffolding is animated (dust swirls round it) while upgrading
- [ ] When the upgrade finishes, the scaffold shakes apart in a dust burst that fades to reveal the upgraded building

## Building info
- [ ] Tap a building → Info: a full screen opens with its picture, Lv x/25, what it does and its BONUSES at your level (green = what the next level adds)
- [ ] MORE INFO opens a parchment chart of all 25 levels with your current level highlighted
- [ ] Back / ✕ closes it

## Research Academy (SQL part 22)
- [ ] The painted Research Academy stands on the grassy plot by the north wall (4 looks: Lv 1, 5, 10, 15)
- [ ] Tap it: bubbles include Research; it opens the Research screen with Basic / Advanced / Superior tiers
- [ ] Advanced shows "Unlocks at Academy Lv 5", Superior "Lv 10"; you can't research past the Academy's level
- [ ] Tap a research: effect now and next (green), cost, time; Research starts it and a blue timer pill appears
- [ ] Speed Up finishes it (hourglass or 100 gold); finishing on its own works too
- [ ] Crop Rotation etc. raise the harvest numbers; Masonry/Drill Doctrine shorten timers; Cartography shortens march ETAs
- [ ] Weapon Forging raises attack power on raids and rallies; Dragonlore raises dragon damage

## Watchtower and scouting (SQL part 23)
- [ ] The tall tower on the east wall now has a "Watchtower Lv.1" label; tapping it shows Info, Upgrade, Speed Up and Reports
- [ ] Upgrading it shows scaffolding over the tower
- [ ] Info lists what scouts can see and the level that unlocks each part
- [ ] On the Realm map, an enemy castle shows "Scout • N Gold"; allies, your own castle and shielded castles don't
- [ ] Scouting takes the gold and opens a report; Watchtower Lv 1 shows only keep/power/alliance, the rest is locked
- [ ] Higher levels add rough then exact resources, army size, troops by type, buildings, research, activity
- [ ] The scouted lord sees "X scouted you" in their own Reports list

## Daily quests and login rewards (SQL part 24)
- [ ] Opening the app shows Daily Quests with the login calendar; Collect Day 1 gives the reward, then it says "Come back tomorrow"
- [ ] A 📜 button sits top-right on the Citadel with a red number when something can be claimed
- [ ] Collecting, starting upgrades, training, research, sending marches, scouting and alliance chat all move their quest bars
- [ ] Claim gives the reward (bigger with a higher Keep); after 5 claims the Daily Chest opens (3 hourglasses + gold)
- [ ] Quests reset at midnight UTC (7 PM Eastern); missing a login day restarts the calendar at Day 1

## Iron Crown wave 1: Field Hospital, Castle Wall and traps (SQL part 25)
- [ ] A painted Field Hospital (tents → infirmary → stone hospital → green-flamed sanctum) stands on the plot left of the Gold Mint; the front gate tower is the Castle Wall
- [ ] Hospital drawer shows beds used / total and a Heal all button with its cost
- [ ] Wall drawer shows defence, trap room and three traps; Oil unlocks at Wall 4, Crossbows at Wall 7; +10 / +50 / Max build them
- [ ] After a raid on your castle, most of your lost troops appear as wounded (while beds are free) and some traps are gone
- [ ] Attacking: about half your losses come home wounded; war room lines say "N wounded to hospital" and "N traps lost"

## Iron Crown wave 2: troop tiers T1–T5 (SQL part 26)
- [ ] Each troop card shows its tier (e.g. "Oathsworn Infantry • T1") and power per unit at that tier
- [ ] The tier box says what the next tier gives and costs; Promote is blocked until the building reaches Lv 5 / 10 / 15 / 20
- [ ] Promoting raises your power right away; training that troop then costs 40% more per tier
- [ ] Armies you send hit harder with higher tiers (attack power in battle reports goes up)

## Iron Crown wave 3: gear and the Forge (SQL part 27)
- [ ] A painted Forge (open smithy → timber smithy → forge hall → lava war-forge) stands on the plot between the Hospital and the Farmstead
- [ ] Its drawer lists 6 gear slots with rarity colours; Forge Common weapon at Forge Lv 1, helm at 2 … talisman at 6
- [ ] Refining to Rare/Epic/Legendary/Sovereign needs Forge +4 levels per step and costs ×1.65 each time
- [ ] Gear bonus line shows attack / defence / vs-strongholds %; power goes up after forging
- [ ] Attacks hit harder with attack gear; castle defence is stronger with helm/armor

## Iron Crown wave 4: lord level and talents (SQL part 28)
- [ ] Your own profile has a "Lord Talents" button; the screen shows lord level, honor to next level and free points (2 per level)
- [ ] +1 on a talent spends a point; ranks stop at 10; with no points left the buttons grey out
- [ ] Masons / Drillmasters / Logistics shorten build, training and march times; Stewards raise harvests
- [ ] Warlord and Siege Master raise attack; Shieldwall raises castle defence; Surgeons add hospital beds
- [ ] Reset all talents costs 1,000 Gold and gives every point back

## Iron Crown wave 5: the Campaign (SQL part 29)
- [ ] A 🗺 button under the 📜 Quests button opens the Campaign: next stage card plus all 30 stages in 6 chapters
- [ ] The card shows your army vs the enemy, odds, what the enemy fields and what beats it, and the reward
- [ ] Attack: a win moves you to the next stage and pays the reward (bosses every 5th: double + hourglasses)
- [ ] Some troops are lost either way and about half return wounded; the battle shows in the War Room as CAMPAIGN

## Iron Crown wave 6: weekly events (SQL part 30)
- [ ] A 🏆 button under 🗺 opens this week's event: name, how to score, your points and rank, time left
- [ ] Doing the event's action (train / build+research / battles / collecting) adds points
- [ ] Three chests open in order at the milestones (2/4/8 hourglasses + gold; chest 3 adds 200 honor)
- [ ] Leaderboard lists the top 20 with you highlighted; the event switches every Sunday 7 PM Eastern (Monday 00:00 UTC)

## Iron Crown wave 7: the Storehouse (SQL part 31)
- [ ] A painted Storehouse (shed → warehouse → vault → black treasury) stands on the west plot inside the front gate
- [ ] Its drawer shows the safe amount per resource and how much of each is at risk
- [ ] Raids and rallies on your castle only take from what's above the safe amount

## Iron Crown wave 8: Throne War (SQL part 32)
- [ ] The Ancient Shrine landmark is now the Ancient Throne; its sheet has a Royal Court button
- [ ] Royal Court shows the King (leader of the holding alliance) or "The throne stands empty"
- [ ] As King: Grant / Change / Revoke the six titles by typing a lord's name from your realm
- [ ] Title effects: Marshal +15% attack, Warden +15% defence, Architect +20% build & production, and the three debuffs
- [ ] When another alliance takes the Throne, all titles fall

## Player data lockdown (SQL part 33)
- [ ] After running part 33 and updating the app, your own castle, resources, troops and timers still load normally
- [ ] Enemy castles on the Realm map show "DEF ? • scout" instead of their troop strength; power and keep level still show
- [ ] Scouting still reveals what your Watchtower level allows
- [ ] Alliance members, rankings, chat, rallies and notifications still work

## Event leaderboard prizes (SQL part 34)
- [ ] The event screen lists prizes for 1st, 2nd, 3rd and 4th–10th
- [ ] After the week turns over (Sunday 7 PM Eastern) the top 10 receive hourglasses, gold and honor within ~10 minutes
- [ ] The event screen then shows a LAST WEEK podium and, if you placed, "You finished #N and won …"

## First-time tutorial (SQL part 35)
- [ ] A brand-new lord sees a "Getting started" card: Welcome → Build → Train → Quests → Realm → Claim
- [ ] Each step moves on by itself when you do it (collect, start an upgrade, start training, open 📜, open the Realm tab)
- [ ] Claim reward gives 5 hourglasses and 5,000 of each resource and the card disappears for good (also on other phones)
- [ ] "Skip tour" hides it with no reward; lords with Keep 3+ never see it

## Painted Drill Grounds
- [ ] Drill Grounds shows the new painted yard: fenced dirt yard (Lv 1), stone yard (5), walled court (10), obsidian war court (15)

## New citadel map (open ground)
- [ ] The citadel background no longer has painted plots; every building sits on open ground on its own platform
- [ ] Inner court: Alliance Hall, Academy, Drill Grounds, Archery, Siege Foundry, Storehouse, Forge; west ring: Field Hospital; east ring: Barracks, Mint, Quarry, Stables, Timber Mill, Farmstead
- [ ] The Keep castle still sits on its stepped foundation; Watchtower and Castle Wall taps still work
- [ ] Buildings at high levels don't cover each other badly

## Automatic resources (SQL part 36)
- [ ] No Collect All button and no gold bubbles on the Farmstead, Timber Mill, Quarry or Gold Mint
- [ ] The resource numbers at the top keep rising, and after closing and reopening the app they're still there (banked by the server)
- [ ] Resource buildings' drawers say "Collected automatically"
- [ ] Daily quests show "Fortify the walls: build 20 wall traps" instead of "Collect resources 3 times"
- [ ] The tutorial no longer has a "Gather the harvest" step

## Mail (SQL part 37)
- [ ] The bottom bar has a 5th tab, **Mail**, with a red count when something is new
- [ ] Mail opens with five folders across the top: Messages, War, Scout, Alliance, System
- [ ] System has "Your Mail has arrived" (and "Welcome to Crownfall" for a brand-new lord)
- [ ] ✎ → write to another lord by name → they see it under Messages, bold until opened; Reply fills in "Re: ..."
- [ ] A wrong name says "No lord named ..."; Delete removes a letter from your inbox
- [ ] War shows your battle reports; Scout shows reports (tap opens the full report); Alliance shows rallies, aid and notices (no chat)
- [ ] Opening War, Scout or Alliance clears its red count
- [ ] Event prize winners and newly titled lords get a System letter

## New Lord Profile
- [ ] Tap your avatar: a full-screen profile opens with the great hall behind, a banner and the lord (placeholder silhouette until the painted lord arrives)
- [ ] Your 6 Forge pieces sit down both sides in their rarity colour; locked ones show 🔒 and "Forge N"; a blue ▲ means you can forge it now
- [ ] Tap a piece: its bonus now and next, the cost, and a Forge button
- [ ] Power ribbon under the lord; rank plaque (Squire, Knight…) on the red banner
- [ ] Blue bar = lord level progress; gold bar = honor to the next title; motto along the bottom (tap to edit)
- [ ] Bottom row: War Record, Talents (shows free points), Avatar, Settings
- [ ] Another lord's profile: their avatar, win rate and stats instead of gear; Mail opens the Mail tab with a letter to them

## Choose your lord (SQL part 38)
- [ ] On your profile, tap the lord (or "⇄ Change lord"): the Choose Your Lord screen opens
- [ ] Pick a lord → "Become …" → your profile shows them; reopen the app and they're still chosen
- [ ] Another player opening your profile sees the lord you chose

## Floating top and bottom bars
- [ ] On the Citadel, the estate fills the whole screen; the top bar (portrait, resources, power) and bottom bar float over it with no solid box
- [ ] Portrait shows keep level and a small blue lord XP bar; tapping it opens your profile
- [ ] Quests, Campaign and Events bubbles on the right have labels under them
- [ ] Bottom bar: the map tile on the left goes Citadel → Realm (shows "Realm") and back (shows "Citadel"); then Lord, Alliance, War Room, Mail (red count)
- [ ] In an alliance, the newest chat line shows above the bar; tapping it opens the Alliance tab
- [ ] Other tabs (Realm, Alliance, War Room, Mail) still fit between the bars
- [ ] Realm map also fills the whole screen under the floating bars, with Quests/Campaign/Events bubbles on the right
- [ ] Realm bottom: X/Y of the middle of the screen updates as you drag; tap it → Go to coordinates → the map jumps there; Return brings you home
- [ ] Realm left tools: Targets (nearest first, with the colour legend; tap one to fly to it and open it), Realms (if more than one), Court

## Training Hall
- [ ] Tap a troop building's Recruit bubble (or "Open Training Hall" in its panel): a full-screen hall opens
- [ ] The troop stands on a stone dais (big emblem until painted troops arrive); Owned count and Battle matchups on the left; banner with power, tier strength and train time on the right
- [ ] ◀ ▶ step through all six troops; locked ones are greyed with how to unlock
- [ ] Tier strip I–V: reached tiers bright, current ringed in gold, locked ones grey; ⇧ opens Promote (cost, what it gives)
- [ ] Cost grid turns red when short; ⊘ − slider + ⇈ set the batch (⇈ = most you can afford)
- [ ] Train starts the timer; Quick Train trains and finishes at once with an hourglass (or gold)

## VIP (SQL part 39)
- [ ] First open of the day: "Daily login: +100 VIP points and a day of VIP!"; next day in a row gives 120, then 140…
- [ ] Top bar shows a ♛ VIP badge next to power (gold when active); tap → VIP screen
- [ ] VIP screen: red banner (level, active time left, points, streak, tomorrow's points), 1–10 track, progress bar to the next level
- [ ] Activate / Extend VIP: 1 day (5 ⌛ / 400 gold) or 7 days (30 ⌛ / 2,800 gold)
- [ ] "VIP n »»» VIP n+1" comparison pages with ‹ › and dots; new bonuses show +0 on the left and ⬆ green on the right
- [ ] With VIP active and a build almost done, the build speed-up says "Free (VIP)" and finishes it for free

## Chat (SQL part 40)
- [ ] Tap the chat line above the bottom bar: Chat opens with World / Kingdom / Alliance / Rooms tabs on a parchment page
- [ ] World is everyone; Kingdom is lords of your realm; Alliance is your alliance chat; messages show avatar, VIP badge, (TAG)Name, time; yours sit on the right
- [ ] Date pills between days; system notes (room joins/leaves) as grey pills
- [ ] Rooms: empty page says "Tap to create a new chat"; create with a name, tick friends and/or type names (commas); up to 30 lords
- [ ] Inside a room: member names on top, ＋ Add more lords, Leave; unread counts on the Rooms tab and each room
- [ ] ≡ menu: My Friends (profile / remove), Add Friend, Requests (accept / no, red count), Block Users (blocked lords' messages disappear), Create Chatroom
- [ ] Tap an avatar to open that lord's profile

## Quick Find overview
- [ ] On the Citadel, a » tab sits on the left edge with a red count of things waiting for you
- [ ] Tap it: the Overview panel slides out with Military / Daily / To-do tabs (tap outside or « to close)
- [ ] Daily: construction queue (busy with time left, or idle + what you can upgrade), each training building, research, wall traps, forge, daily quests, campaign, event, VIP
- [ ] Military: heal wounded, man the walls, 3 march slots (busy with time left or free), troop promotions ready, lord talent points
- [ ] To-do: UTC clock and only what's idle or ready; "No tasks pending" when you're all caught up
- [ ] Every Go jumps straight there (building panel, Training Hall, research, quests, realm map, talents, VIP)

## Mail and reports on parchment
- [ ] Mail tab is a parchment page listing Message, Alliance, Battle Report, Scout Report, Events, System, then a Reports section (Dragon Report, Harvest Report), each with an icon tile, unread count and ›
- [ ] Tap a folder to open it; the back arrow (or phone back) returns to the list; ✎ writes a letter
- [ ] Battle Report opens a full report: Victory/Defeat, date, banner, attacker vs defender with power, losses, wounded, traps, army mix, plunder
- [ ] Scout Report opens the new parchment report: Target (name, X/Y, keep, power), Resources Available for Plunder, City Defense, Garrison, Buildings, Research, Under Way; locked sections say which intel level opens them
- [ ] 🗑 removes a report from your list (this phone); ☆/★ stars it and starred reports stay at the top

## Detailed battle reports (SQL part 41)
- [ ] After a new battle, its report shows: "My troops attacked (TAG)Name's Castle!", Battle Position X/Y, date
- [ ] Resources plundered (or lost / "your walls held")
- [ ] Red Attacker VS blue Defender with avatars, X/Y, kills and a ★WIN badge
- [ ] "Why You Won / Why You Lost": attack vs defence power bar and plain reasons (strength, army mix, bonuses, tiers, wall, traps)
- [ ] Each team: kills, losses, wounded, survivors (and trap losses for the defender)
- [ ] Armies: every troop type sent → came back for both sides
- [ ] Attack Bonuses (research, talents, gear, title, VIP, alliance tech, tiers, army mix) and Castle Defences (wall, keep, traps, defence bonuses, tiers)
- [ ] Older reports still open and say full details are recorded from now on

## Scouting and attacking on the realm map (SQL part 42)
- [ ] Tap an enemy castle: a ring opens around it with User Info, Scout, Attack and Declare War (rally), name and X/Y below; tap elsewhere to close
- [ ] Scout: a scout rider walks a green dotted line to the castle with a "Scouting …" timer pill; when they arrive the scout report opens
- [ ] Attack opens the army picker; after marching, a green dotted line runs to the target with a rider walking along it
- [ ] Top-left pill: "To X:… Y:…", time left, orange progress bar and Speed up
- [ ] Speed up: Faster Pace (2 ⌛, −50%), Fast Pace (1 ⌛, −25%), or Recall army
- [ ] On arrival: fire and smoke over the castle for a few seconds, "My troops attacked …!" notice on the left, and the battle report arrives in Mail
- [ ] Resource sites show Gather; your own castle shows My Castle
- [ ] Scout on the ring opens a parchment Scout window: avatar, name, coordinates, scout cost (gold) and scout time; Scout sends the rider
- [ ] Attack / Gather opens the Dispatch screen: your lord's blue banner and the target's red banner, Front Line (infantry, pikemen) and Damage Dealing troops with tier numeral, slider, −/+ and a number box
- [ ] Bottom: troops sent / at home (✕ clears), carry capacity, Fast Pick (everyone) and Dispatch with march time

## Academy research book (SQL part 43)
- [ ] Academy opens as a book: Resources, Development, Defense and Military circles around what your scholars are studying, each with % done
- [ ] Each opens a tree: circles with x/10, lines to the research they open; maxed names green, locked red with a padlock
- [ ] A branch opens once the research above it reaches Lv 3 (e.g. Saw Blades after Crop Rotation 3)
- [ ] New: Herbology (cheaper healing), Field Medicine (more hospital beds), Fortification (stronger wall), Trapcraft (stronger traps), Iron Discipline (defence of troops at home)
- [ ] The bar at the bottom shows the research under way with Speed Up, or "Research Queue available"

## Field Hospital heal screen (SQL part 44)
- [ ] Run SQL 44 first
- [ ] Get some wounded (lose an attack), then tap the hospital: a "N wounded · Tap to heal" bubble floats over it
- [ ] Ring menu has a red Heal button; it opens the Field Hospital screen
- [ ] Each wounded troop has a row: portrait, tier numeral, number box "/max", slider with − / +
- [ ] Type a number in the box; it can't go over the max
- [ ] Select all / Most I can afford / Clear work; the Food, Gold and ⏱ time at the bottom update
- [ ] Heal (⏱): bubble over the hospital shows "Healing… N" with a countdown
- [ ] When the countdown ends, troops go back to your army and a message pops up
- [ ] While healing, the Heal buttons are greyed out and Speed Up ⌛ finishes it at once
- [ ] Heal Now! (⌛ N): troops are back right away, hourglasses go down
- [ ] Losing a battle while healing: healing troops still take beds
- [ ] Quick Find "Heal" row shows Healing N with the time left

## Building info: what each level unlocks (no SQL)
- [ ] Tap a building → Info: a new UNLOCKS list shows each level, what it opens (troops, tiers, traps, gear, scout intel, research) with ✓ or 🔒
- [ ] Bonuses list has a "Next unlock" row
- [ ] MORE INFO: table titled "<Building> Lv. N", with an Unlocks column, scrolled to your level (highlighted)
- [ ] Farm / Storehouse etc. (nothing to unlock) show no Unlocks column

## Training Hall: arrows step through tiers (no SQL)
- [ ] Open a troop building's Training Hall: ◀ ▶ now step Tier I → V of the same troop (greyed at the ends)
- [ ] Tapping a tier medal jumps to it; your tier says "Yours"
- [ ] Banner shows power for the tier you're looking at; art is grey for tiers above yours
- [ ] Higher tier: message says which building level unlocks it; the next tier has a Promote button
- [ ] Lower tier: message says new troops train at your tier; "◀ Tier N" button takes you back
- [ ] Barracks shows Infantry / Pikemen tabs at the top to switch troop

## Battle reports: both sides in full (SQL part 45)
- [ ] Run SQL 45 first
- [ ] New battle report has a "Battle Stats" panel: attacker (red) left, defender (blue) right — lord level, troops, power, kills, losses, wounded, survivors, power lost, tiers, army mix, attack and defence bonus
- [ ] Attack Bonuses and Defence Bonuses each show both lords side by side, source by source
- [ ] Attacker's Army and Defender's Army list each troop with its tier, fought / lost / left
- [ ] Castle attacks also show wall & keep, traps and traps lost
- [ ] Old reports still open (missing numbers show "—" and a note)

## Round-by-round battles (SQL part 46, four files p46a → p46d)
- [ ] Run p46a, p46b, p46c, p46d in order
- [ ] Attack a castle: report shows Casualties (survived / slightly wounded / hospitalized / dead) for both sides
- [ ] Buff Comparison bars: attack, defence, health, damage dealt, damage reduction, tier strength
- [ ] Troop Survival bars per troop with tier, alive / fought and kills
- [ ] Wall & Traps: wall HP before → after, round it broke, traps fired, trap kills, traps smashed by siege
- [ ] "Round by Round" opens and lists every round (kills, flanks, wall, traps)
- [ ] Bring siege: the wall goes down and traps stop; attack without siege: traps keep firing
- [ ] Bring cavalry against archers/mages: flanks show up in the rounds
- [ ] Defender's traps go down after a battle (fired + smashed), wounded land in both hospitals
- [ ] Raid a camp and run a rally on a castle: same round-by-round report
- [ ] Bastions, strongholds and gathering still work as before
- [ ] Castle Wall info shows Wall HP per level; Keep shows Defender Health

## More estate production (SQL part 47)
- [ ] Run p47.sql first
- [ ] Farm info: Lv 10 shows +56,000 per hour (was 2,560 shown / 25,600 real)
- [ ] Resource drawer "+N / hr" matches how fast the top bar actually climbs
- [ ] Leave for a long time (over 8 hours), come back: all of it was added, no cap
- [ ] Scout an inactive lord: their resources keep growing hour by hour

## Stackable Peace Shields (SQL part 48)
- [ ] Run p48.sql first
- [ ] Top bar has a shield chip: "+" when off, time left when on; tap it to open Peace Shield
- [ ] Buy 8 hours (10K Gold), then 24 hours (25K Gold): time adds up (32h), shown as "1d 8h"
- [ ] 3 days costs 3 hourglasses
- [ ] Each option shows "Total after: …"; past 30 days it says "Shields stack up to 30 days"
- [ ] War Room shield card has the same options
- [ ] Attacking someone drops the whole shield
## VIP Store (SQL part 49)
- [ ] Run p49.sql first
- [ ] VIP screen has a third button: "♛ Store" (or "🔒 Store" when VIP is off)
- [ ] With VIP off the store shows a Closed sign with Activate VIP
- [ ] With VIP on: buy an Hourglass, gold goes down, "Today: x / y left" counts down
- [ ] Items above your VIP level show 🔒 VIP n and can't be bought
- [ ] Sold-out items grey out; limits reset after midnight UTC
- [ ] Field Surgeon heals up to 1,000 wounded; Royal Ward adds 8h shield

## Gear art and the Armory (no SQL)
- [ ] Forge drawer: "Open the Armory" opens a full screen with the forge banner and armoury backdrop
- [ ] Six pieces in rarity frames, all with painted art
- [ ] Unforged pieces show greyed art; locked ones a 🔒 with the Forge level needed
- [ ] Tap a piece: now → next rarity pictures, bonus, cost, Forge/Refine button works
- [ ] Lord Profile gear tiles and gear dialog show the same art

## Alliance window (no SQL)
- [ ] Alliance screen has its own bottom bar: Alliance | Members | Manage
- [ ] Alliance tab: crest banner in your colour with the tag, (TAG)Name, 👑 Lord, power, members/30, realm, open/ask + rank chips
- [ ] Alliance Level bar (one level per alliance tech level, out of 40)
- [ ] Herald notice on parchment; R4/R5 tap it to edit
- [ ] Picture tiles: Alliance Chat, Technology, Alliance Help (badge = open requests), Rallies & War (badge = rallies)
- [ ] Icon tiles: Territory, Activity (count), Pacts, Rankings — each opens a page with a back arrow (phone back works too)
- [ ] Members tab: red leader banner with crown, then Officers / Rank 3 / 2 / 1 groups that open and close; tap a member for their profile
- [ ] Join requests show as a red bar for R4/R5 and open Permissions
- [ ] Manage tab: big crest banner over the castle, round buttons: View Alliance, Other Alliances, Alliance Messages, Alliance Log, Permissions, Settings (leader), Quit/Disband (asks first)

## Bottom bar without Lord (no SQL)
- [ ] Bottom bar shows Realm/Citadel tile, Alliance, War Room, Mail (no Lord)
- [ ] Tapping your avatar at the top still opens your Lord profile

## Smooth marches (no SQL)
- [ ] Send an attack: the rider glides to the tile every frame instead of hopping once a second
- [ ] The rider faces the way it's heading (mirrored when marching left), gallops with a small rock and a shadow
- [ ] Line behind the army is solid (road covered), ahead is dashed; scouts the same
- [ ] Enemy army dots move smoothly too

## Galloping knight (no SQL)
- [ ] Your marching armies show the armoured knight galloping (8 frames, smooth loop) along the road
- [ ] Marching left, the knight faces left; scouts still show the archer

## Academy tiers (SQL 50)
- [ ] Run SQL part 50 (p50a, p50b… in order). The Academy home shows six books: Development, Economy, Combat, Arcane, Traps, Mastery, with research speed and research power
- [ ] Each book has Tier I–IV tabs; tiers you can't open yet show the Academy level they need
- [ ] Nodes show Lv x/max, lines from what they need; locked ones are grey with a 🔒
- [ ] Tap a node: ✓/✗ list of Academy level, Tier II gate and each research it needs, effect now → next, power, cost and time
- [ ] Academy 1: Masonry Tools Lv1 takes about 1 min and costs 1.5K Food / 1.5K Timber; Lv3 costs about 3.2K each
- [ ] Field Triage says it needs Academy 2 and Masonry Tools Lv1
- [ ] Old researches (Crop Rotation, Masonry, Cartography…) are gone from the books; earlier levels still count
- [ ] Tier II nodes and Mastery say they need Banner Command I, Signal Runners and Academy 6 until you have them
- [ ] After Signal Runners: Quick Find shows 4 march rows and a 4th army can march; a 5th says all 4 slots are busy
- [ ] Army picker shows "March capacity x / cap"; All and Half stop at the cap; the server refuses bigger marches
- [ ] Ward Expansion adds 500 beds a level (Hospital and its drawer agree)
- [ ] Field Triage makes heals shorter; Hidden Cellars raises "Safe from raids" in the Storehouse
- [ ] Trap research raises the wall's trap room and shows "−x% from research" on trap prices
- [ ] Promoting troops to Tier II needs the Tier 2 drills (Combat book; Arcane for mages); Tier IV needs the building at 21 (22 for archers, siege, mages)
- [ ] Power goes up after each research (e.g. +180 for a Development level, +1,000 for Signal Runners)

## Embassy, trade, march slots from 1 (SQL 51)
- [ ] Run SQL part 51 (p51a, p51b… in order) after part 50
- [ ] With no Signal Runners you have 1 march slot (Quick Find shows 1 march row); each Signal Runners adds one, up to 5
- [ ] Tap an ally's castle on the map: army picker, Reinforce and Send Resources
- [ ] Reinforce: the army marches there and is stationed; their Alliance Hall → Embassy lists your troops
- [ ] Embassy shows room (2,000 per Alliance Hall level + Allied Garrisoning); a march bigger than the room left is refused
- [ ] When the ally's castle is raided, your stationed troops fight too and take losses (some go to your hospital)
- [ ] Recall from your Embassy brings them home; the host can Send home too; leaving the alliance sends everyone home
- [ ] Send Resources: sliders stop at what you have and today's limit (100,000 per Alliance Hall level); shows 20% tax and what arrives
- [ ] Guild Supply Lines lowers the tax; the alliance chat gets a "sent resources" line

## Troop and trap roster (SQL 52)
- [ ] Run SQL part 52 (p52a, p52b… in order) after part 51
- [ ] Pikemen are gone: any you had are now Infantry; the Barracks only trains Infantry
- [ ] Mages train from the Academy drawer (training + Open Research); Siege needs the Workshop at Lv 2
- [ ] Training Hall banner shows ATK / DEF / HP / Speed / Load and the tier's name (Militia, Heavy Infantry, Royal Guard…)
- [ ] 10 Militia cost 450 Food / 350 Wood; time is 4 s each, faster with Barracks levels and Drill research
- [ ] Promote dialog shows old → new stats and the new unit cost; T2 needs Barracks 6 (Range/Workshop 7) plus the drills
- [ ] Tiers stop at IV
- [ ] Map sheet shows March ETA with the army's speed and load: siege armies are slower, cavalry faster
- [ ] Raids carry home up to the army's total load
- [ ] Wall drawer lists 8 traps with ATK/HP/power and the Wall + Workshop level they need; room = 150/Wall level + 100/Workshop level
- [ ] Building traps starts a queue with a timer; Finish ⏳ uses hourglasses; when it's done the traps appear on the wall
- [ ] Old Spikes/Oil/Crossbows show as Spike Stakes/Pitch Pots/Caltrop Fields; old battle reports still list their traps
- [ ] Power changed for everyone (new troop and trap power formulas)

## Counters, lanes, trap volleys and repairs (SQL 53)
- [ ] Run SQL part 53 (p53a, p53b… in order) after part 52
- [ ] Troop descriptions show their lane and who they beat (e.g. Cavalry: strong vs Ranged & Mages, weak to Infantry)
- [ ] Raid a castle with cavalry: rounds 1–3 show "🐎 Attacking cavalry charged the flank"; from round 4 no more charges
- [ ] Mages in a battle show "🔮 … mages' spells hit for …" lines each round
- [ ] Defender's traps fire only in rounds 1–5 ("🪤 N traps fired"), and aren't used up by firing
- [ ] Siege shows "🧱 Wall -X … siege smashed N traps"; traps are lost only to siege
- [ ] Report's Wall & Traps panel shows Trap casualties, Auto-repaired (Rampart %), Broken to repair, Repair cost and Repair time
- [ ] Defender's Wall drawer shows the broken traps and a Repair all button (cost about 55% of building, half the time); it uses the trap queue
- [ ] Citadel Rampart Mastery puts 5% a level of lost traps straight back; Rapid Trap Reset makes repairs cheaper and faster; Pit & Palisade / Bastion Trap Cap speed up building

## Master progression & engine formulas (SQL 54)
- [ ] Run SQL part 54 (p54a…) after part 53
- [ ] Army picker cap: Keep 1 = 5,000, Keep 5 = 10,500 (+ Banner Command), Keep 25 maxed = 135,000
- [ ] Rally: Keep 1 = 25,000 … Keep 25 with all War Standards = 650,000
- [ ] Academy home shows research speed with the passive (5% max, +1%/lv from 21); building times drop by up to 5% from the Academy too
- [ ] Battles: no lightly wounded walking back; castle defenders send 85% of losses to hospital, attackers 60%, Campaign/bastions 100%; Battlefield Triage saves more of the dead while beds remain
- [ ] March ETA scales with distance (about 1 s per 1.2 tiles at speed 120, faster with march speed research)
- [ ] Gathering: the march takes extra time at the site (amount / 5 per second, faster with gathering research) and brings home at most the army's load

## Lord level, talents, equipment, presets (SQL 55)
- [ ] Run SQL part 55 (p55a…) after part 54. Your lord keeps their level (old XP is moved onto the new curve)
- [ ] XP bar: Lv 2 at 500 XP, Lv 10 at 22,500, Lv 50 at 6,250,000; finishing a research/building gives XP (1 per 10 s of its base time)
- [ ] Winning PvP fights gives XP for enemy troops taken down; hitting a bastion gives monster XP and Common materials when won
- [ ] Daily quests give 500 XP (Lv 1–10) up to 12,000 (Lv 41+)
- [ ] Talents: War (ATK, DEF, HP, march capacity) and Economy (construction, research, training, production) with ranks up to 25–32; points: 27 at Lv 10, 215 at Lv 50
- [ ] Forge drawer → Open the Armory: tabs Worn / Pieces / Forge / Materials / Presets
- [ ] Forge a Common piece (6 Common materials + 5,000 Gold, less with Forge levels): it rolls 2 primary + 1 secondary stat and goes on if the slot is empty
- [ ] Rare needs Lord Lv 10, Epic 20, Legendary 32, Sovereign 42 (forge and wear)
- [ ] Pieces: Wear / Dismantle (2 materials back); Materials: Fuse 4→1
- [ ] Presets: save War and Economy, then Use swaps gear and talents together
- [ ] Presets tab shows the stat sheet (per-class ATK/DEF/HP, speeds, march capacity, gathering, lethality)
- [ ] Profile shows the six new slots with their grades; tap one → Open the Armory
- [ ] Power: gear pieces count 1,200 → 85,000 each; Lord level counts 1,000 per level

## Citadel building spectrum (SQL 56)
- [ ] Run SQL part 56 (p56a…) after part 55. Existing castles get an Embassy at their Alliance Hall level and a Mage Spire at their Academy level
- [ ] Upgrade costs/timers: Castle 4 → 5 costs 18K Food & Wood, 12 min; Castle 24 → 25 costs 16M / 16M / 7.5M / 1.8M, 72 h (less with construction speed)
- [ ] No building can go above the Castle's level; the drawer says "Upgrade your Castle first"
- [ ] Castle needs the City Wall one level below; Castle 5 also Barracks 4, 10 Academy & Stables 9, 15 Academy, Range & Embassy 14, 20 Academy, Spire & Hospital 19, 25 Academy, Hall of War & Workshop 24
- [ ] Quarry produces from Castle 5, Gold Mine from Castle 12 (and can't be upgraded before)
- [ ] With 5 minutes or less left the build button says Free and finishes without an hourglass (VIP adds its minutes)
- [ ] In an alliance: Ask Alliance for Help on a running build; an ally opens the Embassy → Help all; your timer drops by 1% (at least 1 minute) per help, up to 10–30 helps by Embassy level
- [ ] Mages train at the new Mage Spire (violet, by the Siege Workshop); the Embassy (teal) stands right of the Castle
- [ ] Training halls: +1% speed per level, batch 50 → 2,000 per hall, Drill Grounds add a quarter of their own row
- [ ] Hall of War: rally 25,000 → 400,000; Embassy: reinforcements 10,000 → 200,000
- [ ] Wall: HP 2,000 → 500,000, traps 500 → 45,000; Hospital: 1,500 → 45,000 beds
- [ ] Storehouse: each resource has its own safe amount (food & wood 50K → 2.5M, stone 40%, gold 10%)
- [ ] Farm/Sawmill 600 → 65,000 an hour, Quarry 0.45x, Gold Mine 0.12x; production stops after 10 hours unbanked
- [ ] Lv 25 Sawmill / Quarry / Gold Mine add +1.5% Ranged & Siege DEF / Infantry & trap HP / Cavalry & Mage ATK (stat sheet)
- [ ] Forging gold: -1% per Forge level (-25% at 25)
- [ ] Academy: +1% research speed per level (25% at 25)
- [ ] Power counts each building's level row (Castle 25 = 225,000)

## Monsters, rally bosses, resource tiles & speed-ups (SQL 57)
- [ ] Run SQL part 57 (p57a…) after part 56. The map fills with monsters, bosses and tiles (it tops up every minute)
- [ ] Marches take about 6x longer (distance is counted in the 600-tile grid)
- [ ] Monster circles show icon + level; grey = locked. Tap one: power, weakness, XP, crate, speed-ups, materials, stamina
- [ ] Hunt a Lv 1 monster (10 stamina): win gives XP, Food & Wood, a 5m speed-up, Common materials; Lv 2 unlocks. Lv 3 is refused until Lv 2 is beaten
- [ ] Every fallen hunter goes to the hospital
- [ ] Stamina: 100 max, +1 every 5 minutes; Monster Tracking 5 makes hunts cost 8
- [ ] Rally boss (☠ name on the map): Rally 5 min / 10 min; leader pays 20 stamina, joiners 10. With only 1 member the rally is called off and stamina comes back
- [ ] Beating a boss pays every participant and drops an Alliance Chest to every member: Embassy → Open alliance chests
- [ ] Gather a resource tile: time at the tile = amount / rate; emptying it gives +10% and maybe a material and the tile disappears; a half-gathered tile vanishes 30 min after you leave
- [ ] HUD shows speed-ups as total time (old hourglasses count as 60m). Speed Up spends 60m, then 15m, then 5m pieces and cuts the timer; it no longer finishes instantly or costs gold
- [ ] Builds still finish free inside the last 5 minutes

## Heroes (SQL 58)
- [ ] Run SQL part 58 (p58a…) after part 57. Everyone gets 10 Bramble and 10 Mara shards, 500 medals and 20 XP tomes
- [ ] Profile → Heroes (or Castle drawer → Heroes): 15 heroes, rarity colours, shards / stars / level
- [ ] Summon Mara (10 shards) → 1★, Skill 1 at Lv 1; ascend costs 15 / 39 / 93 / 193 more shards (Epic)
- [ ] XP tomes (+1 / +10 / Max) raise the level, never past your Lord level
- [ ] Skill upgrades cost medals (Epic Lv 2 = 38) and stop at the star cap (3 / 5 / 7 / 9 / 10)
- [ ] Lead marches: up to 1 hero (2 at Castle 10, 3 at Castle 20); the stat sheet's ATK/DEF/HP and march capacity rise
- [ ] Battle reports show "⚡ heroes' skills fire" every 4th round when a leading hero has Skill 1
- [ ] Monster wins give XP tomes, medals and sometimes a shard; leading heroes gain XP from hunts and PvP
- [ ] Power: Lord level counts 2,000 per level; summoned heroes add their power

## Scouting, early warning & city siege (SQL 59)
- [ ] Run SQL part 59 (p59a…) after part 58
- [ ] Scout an enemy castle: costs 1,000 Gold per target Castle level; scouts ride for a while, the report lands in the Watchtower
- [ ] Right after scouting or attacking a castle, a Peace Shield is refused (War Frenzy 15 min); any shield you had is gone
- [ ] A much taller enemy Watchtower catches your scouts: "Scouts Lost" report, their alliance chat is told
- [ ] Report sections open by intel tier: plunderable resources (1), rough army & traps (4), wall/trap types/heroes (8), troops by class (12), exact tiers & reinforcements (16), wounded & buffs (20), full ledger (24)
- [ ] The target sees a red "⚠ incoming" strip under the HUD; tap it: arrival time always, lord name at Watchtower 4, kind at 8, size at 12, heroes at 16, troops at 20, gear & stats at 24
- [ ] Win a castle attack: loot is up to 30% of what is above their Storehouse (limited by load), you receive 85%
- [ ] The beaten city burns 30 min (Wall drawer shows -100 HP/min); at 0 wall HP the castle jumps to the Outer Borderlands with half its wall
- [ ] Out of combat: Wall drawer → Repair 2,500 wall HP (free, every 30 min)
- [ ] A defender whose hospital overflows gets half of the overflow in the Royal Sanctuary (Hospital drawer); after 3 daily quests, Revive brings back a quarter of the pool for 30 Food + 30 Wood each

## Sovereign Throne War (SQL 60)
- [ ] Run SQL part 60 (p60a…) after part 59
- [ ] The map centre shows the Sovereign Citadel (gold roof) and 4 Turrets (fire, frost, storm, obsidian); the Ancient Shrine is a normal tech-XP landmark again
- [ ] Royal Court (map 👑): before a war it shows when the next one opens (a Saturday, 18:00 UTC)
- [ ] Attacking the Citadel or a Turret outside a war is refused with the opening time
- [ ] During a war: take the Citadel (solo march or the new "Launch a rally on the Citadel" button); the Court shows each alliance's held time against 3:00:00
- [ ] A rival holding a Turret knocks 3% off the Citadel garrison each minute (wounded go to hospital)
- [ ] Reinforcing past 1,000,000 Citadel troops is refused
- [ ] A Peace Shield is refused when your castle sits on the Black Soil; marches into the centre take a bit longer
- [ ] After 3 hours held, the alliance leader becomes High Sovereign for 14 days: grants titles (Queen/Marshal to own alliance, Jester/Traitor to rivals; 1 h before a title can move)
- [ ] The Sovereign issues one Server Decree a week (24 h, whole server); the Court shows it with time left

## Gems, VIP 1–12 & Gem Shop (SQL 61)
- [ ] Run SQL part 61 (p61a…) after part 60
- [ ] The top bar shows 💎 Gems (1,000 to start); tap it for the Gem Shop
- [ ] VIP screen: levels 1–12, "always on", each page shows the unlock; below 200 points you are VIP 0
- [ ] Peace Shields cost Gems (500 / 1,200 / 3,000) and are refused during War Frenzy and on the Black Soil
- [ ] Buy a 2nd Builder Hammer: start a second building while the first is still building; both pills show in the city
- [ ] At VIP 6 the second queue is free and the hammer is refused; at VIP 8 there's one more march slot
- [ ] VIP 7+: the VIP screen shows 🎁 Chest once a day (Rare material; + Legendary shard at VIP 10; + Ember Chest at VIP 12)
- [ ] War Horn / Iron Ward add +10% ATK / DEF (Profile stats) and can't be bought again while running
- [ ] Random teleport moves the castle to zones 1–2; precise teleport to the square you type; both refused with marches out
- [ ] Talent reset costs 1,000 Gems; the daily quest chest gives 300 Gems
- [ ] A brand-new account starts with a 72 h shield; it drops when the Castle reaches 9

## Power spec lock (SQL 62)
- [ ] Run SQL part 62 after part 61; everyone's power is recounted
- [ ] Castle 10 shows 11,000 building power in its drawer; a Lv 25 Barracks 94,500
- [ ] A T4 trap adds 16 power (T1 2, T2 4, T3 8)
- [ ] Profile power roughly matches the Castle 25 audit as you level up

## Launch heroes & Tavern (SQL 63)
- [ ] Run SQL part 63 after part 62; your old heroes (stars, levels, shards) now show as the new 15
- [ ] Each hero card shows its rarity, title and where it comes from; the passive line lists its own bonuses
- [ ] Heroes → 🍺 Tavern: Silver ×1 is free 5 times a day (5 min apart), then 1 key or 100 Gems
- [ ] Gold ×1 is free once a day; ×10 costs 2,700 Gems; every 30th Gold pull gives 10 Legendary shards (⭐ in the results)
- [ ] Sovereign Ember stays locked until realm day 21 and Castle 20
- [ ] The daily quest chest gives 2 Silver keys and 1 Gold key

## Upkeep & bag crates (SQL 64)
- [ ] Run SQL part 64 after part 63; everyone gets a starter bag (5 × 10K Food and Wood, 5 × 5K Stone, 5 × 2K Gold)
- [ ] Top bar 🎒 opens the bag: shows how much Food the army eats an hour; Open 1 / All adds the crate to loose resources
- [ ] With a big army, loose Food drops each hour and stops at 0; troops never vanish
- [ ] A building you can't afford but the bag covers shows "🎒 Open crates (…) & upgrade": it opens only what's missing and starts the build
- [ ] Silver Tavern crates land in the bag, not as loose resources

## Stat ceilings (SQL 65)
- [ ] Run SQL part 65 after part 64
- [ ] Nothing changes for normal accounts (the ceilings sit at maxed Castle 25 levels)
- [ ] A big VIP + research account shows at most 6 march slots
- [ ] Losing troops attacking a held landmark puts about 60% of them in hospital

## Alliance Tech & Honor Coins (SQL 66)
- [ ] Run SQL part 66 after part 65
- [ ] Alliance → Tech tab → Open Alliance Tech: 9 techs in Growth / Territory / War
- [ ] Donate (5K Food, 5K Wood, 1K Stone) adds 100 XP and 600 Honor Coins; 💎 20 adds 300 XP and 1,800 coins; 20 donations max, +1 every 30 min
- [ ] A full tech shows Research for officers and the leader only; after research the bonus shows (e.g. Shared Blueprints +1% build)
- [ ] Helping an ally gives 30 coins; joining a rally gives 500
- [ ] 🏅 Shop sells shields, teleports, cloak, horn / ward, recalls, speed-ups, hammer and talent reset for Honor Coins
- [ ] An alliance takes up to 50 members (Grand Charter raises it)

## Alliance territory (SQL 67)
- [ ] Run SQL part 67 after part 66
- [ ] As an officer or leader, long-press the realm map: Plant a banner (25,000 Stone); a gold square shows your alliance's land (rivals' in red)
- [ ] Banners can't go on another alliance's land or the Black Soil; 10 per alliance (Banner Expansion adds more)
- [ ] Long-press inside your land: build the Alliance Mine (pick a resource); it shows on the map as "Alliance … Mine"
- [ ] Gather at the mine: one march each, it never runs out; gathering on your own land is 20% faster
- [ ] Castle inside your land: production goes up 15% (Farm drawer rates)

## Daily Activity (SQL 68)
- [ ] Run SQL part 68 after part 67
- [ ] Quests button opens DAILY ACTIVITY: the login calendar, a 0–100 point bar, 5 chests and 12 tasks
- [ ] Opening the app gives Log in (+10); tapping 5 resource bubbles gives Collect (+10); starting a build gives +10
- [ ] Train 200 troops or build 100 traps (+15); gather 100K on the map (+15); beat 3 monsters (+15); join a rally boss (+15)
- [ ] Donate 5 times (+10), help 10 times (+10), fuse a forge material (+10)
- [ ] Open the 20-point chest: Gems, VIP points, speed-ups, a material, and Food / Wood crates in the 🎒 bag (bigger at higher Castle levels)
- [ ] The Quests red dot counts chests ready to open

## Chapters & Rise of the Citadel (SQL 69)
- [ ] Run SQL part 69 after part 68
- [ ] Quests screen shows the current chapter with its 4 tasks and reward; "Complete chapter" works only when all are ticked
- [ ] Chapter 3 gives 10 Vaelen shards + 300 Gems; chapter 6 puts an 8h shield and a Territory Teleport in your items (Gem Shop shows "You own 1: tap to use one free")
- [ ] New accounts (first 10 days) see "Rise of the Citadel": days open one per day; each done task claims +3 points; milestones at 25 / 50 / 75 / 100
- [ ] The 75-point castle skin adds +2% HP to every troop

## Weekly Duel (SQL 70)
- [ ] Run SQL part 70 after part 69
- [ ] Events button opens the Kingdom Duel: today's theme, how to score, your points per day and 3 chests
- [ ] Today's actions score (e.g. Tuesday: research speed-ups, research power, fusing materials); other days' actions don't
- [ ] In an alliance: your rival alliance (paired by power) and each day's alliance totals; days won tally
- [ ] Chest 1 / 2 / 3 open at the day's point goals; crates go to the bag

## Arena & Expedition (SQL 71)
- [ ] Run SQL part 71 after part 70
- [ ] Heroes → 🏟 Arena: rating, tier, tickets, 3 rivals; Fight uses a ticket and moves your rating (Daily Activity "3 arena matches" counts)
- [ ] Change team: tap up to 5 heroes (first 2 front row) and save
- [ ] After 5 fights: buy a ticket for 50 Gems (5 a day); Daily coins once a day; Weekly prize once a week; Arena Shop at 500 coins
- [ ] Heroes → 🗺 Expedition: pick troops, fight the next stage (no losses); every 5th stage pays its first-clear prize
- [ ] After clearing stage 1 the idle chest fills (up to 24 h); Claim gives hero XP, medals and Gold (Daily Activity "Forge / Expedition" counts)

## Combat gaps (SQL 72)
- [ ] Run SQL part 72 after part 71
- [ ] Long-press a rival alliance's land as any member: 🔥 Burn this banner opens Dispatch; send at least ~50,000 power
- [ ] On arrival the banner is gone, the battle report says "[TAG] banner", both alliance chats get a message; on Duel Day 6 it scores 15,000
- [ ] Lead with Vaelen and hit a monster: more damage than without; a hero with march speed shortens travel time
- [ ] Master of Arms title holder: a heal takes 10% less time
- [ ] VIP 11: the march-size slider allows 10% more troops

## Economy gaps (SQL 73)
- [ ] Run SQL part 73 after part 72
- [ ] Gem Shop → Typed speed-ups: buy a 60m Research speed-up (150 Gems); Speed Up on research spends it before universal ones
- [ ] Armory → Materials: Fuse 4→1 starts a timer (one at a time); Speed Up or Collect when done adds the material
- [ ] Gem Shop → Ration Seal: the status strip shows 🍞 -10% upkeep for 24 h
- [ ] With crates in the bag but not enough loose resources: Research shows "🎒 Open crates & research"; the Training Hall's Train buttons work and open just what's missing
- [ ] Build in the 2nd queue, Ask Alliance for Help on it; an ally helps and the 2nd queue's timer drops
- [ ] Research under way: the green Help button on the research screen asks the alliance

## VIP perks (SQL 74)
- [ ] Run SQL part 74 after part 73
- [ ] VIP 2+: tap your gatherer on a resource tile → ⚡ Return now; it comes home with that % of its load; a second try the same day is refused
- [ ] VIP 3+: Dispatch on a monster shows Multi-hit −/+; with 3 hits and monsters of that level nearby the march fights up to 3 in a row (3 reports, stamina each)
- [ ] VIP 5+: Hospital → ⚡ Quick-heal all I can afford heals and spends speed-ups at once
- [ ] VIP 9+: Armory → Presets shows a third ⭐ Custom preset; below VIP 9 it's locked

## Building plots (SQL 75)
- [ ] Run SQL part 75 after part 74
- [ ] Castle 10+: open the Farm → "More Farm plots": Build Farm 2 (same cost as a Farm Lv 1); the queue pill says "Farm 2"
- [ ] Plot 3 says "Opens at Castle Lv 15" until then
- [ ] A 2nd Field Hospital raises the hospital's beds; a 2nd Drill Grounds raises the Training Hall's batch; a 2nd Farm raises Food per hour
- [ ] Power goes up when an extra plot finishes

## Small gaps (SQL 76)
- [ ] Run SQL part 76 after part 75
- [ ] Precise Teleport into a square near the centre with a low Castle: "Zone 3 needs Castle level 16"
- [ ] While your city burns, Gem Shop → Protection → Extinguisher (100 Gems) puts it out; otherwise it says "Your city isn't burning"
- [ ] Gem Shop → Other → 100 / 1,000 VIP Points raise your VIP points

## Throne War rewards (SQL 77)
- [ ] Run SQL part 77 after part 76
- [ ] During a Throne War, attack the Citadel or a Turret: Royal Court → 🏆 War ranking shows your alliance's points and you among the top lords
- [ ] Holding the Citadel adds 100 points a minute to the holder
- [ ] When the war closes: alliance chat says the place; members' Gems / speed-ups / materials go up; the board says "Last war's ranking"

## Heroes per march (SQL 78)
- [ ] Run SQL part 78 after part 77
- [ ] Dispatch (attack): a 🦸 row shows your summoned heroes with your leading ones ticked; pick others up to your hero slots
- [ ] Send a second march: heroes already out show "(out)" and can't be picked
- [ ] The battle report for each march reflects only its own heroes; when they're all out, the castle defends without them

## Reward crates (SQL 79)
- [ ] Run SQL part 79 after part 78
- [ ] Beat a monster: its Food / Wood go into the bag as crates (Bag screen), not your loose stock
- [ ] Open alliance chests, clear a campaign stage, claim the expedition idle chest: the resources arrive as crates
- [ ] Gathering a tile still brings loose resources

## Polish (SQL 80)
- [ ] Run SQL part 80 after part 79
- [ ] A new battle report shows grid coordinates (0–599) like the map's tiles
- [ ] A monster report's loot section says "Crates Won (in your bag)"
- [ ] Scout a castle at intel Lv 24+: the report lists building levels and research (levels, power, top 6)

## Counters & Siege (SQL 81)
- [ ] Run SQL part 81 after part 80
- [ ] Troop info shows the new strong / weak lines (e.g. Siege: strong vs Ranged & Mages, weak to Infantry & Pikemen)
- [ ] A Siege army now beats an equal-power Ranged or Mage army in the field
- [ ] Mages lose to Cavalry and Siege; Cavalry loses to Infantry and Pikemen
- [ ] Expedition stages now also field Pikemen

## Max-level balance (SQL 82)
- [ ] Run SQL part 82 after part 81
- [ ] Research: Shield Wall / Flank Discipline / Padded Gambesons say "defence & health"; Arcane Mastery IV says all-troop attack, defence & health
- [ ] Pikemen show the same hero bonuses as Infantry
- [ ] Torvin: +24% Siege ATK / DEF / HP; Delver adds Siege ATK / HP

## Faster battles (SQL 83)
- [ ] Run SQL part 83 after part 82
- [ ] Battle reports show fewer rounds (most fights end well before round 20)
- [ ] Counters unchanged: e.g. Cavalry still beats Ranged at equal power

## Lean downloads (SQL 84)
- [ ] Run SQL part 84 after part 83
- [ ] Map: monsters and tiles still appear; a monster you kill disappears within ~20 s; a newly taken tile updates
- [ ] Marches: a march you send shows up, moves and disappears when it lands, as before
- [ ] Reports: a new battle report appears within ~10 s; old ones stay in the list
- [ ] Alliance chat: new lines appear within ~5 s
- [ ] Supabase → Reports → Egress drops sharply compared with before

## City map (part 85, app only)
- [ ] The city opens on the Castle; pinch out to see the whole map with the six district banners
- [ ] Every building stands on its own paved pad; the Watchtower pad by the east wall opens the Watchtower
- [ ] All 4 Farms / Sawmills / Quarries / Gold Mines / Field Hospitals / Drill Grounds are in their district (plot 1 included)
- [ ] Below Castle 10 every extra plot shows a lock and "Castle 10 / 15 / 20"; tapping one says when it opens
- [ ] At Castle 10+ plot 2 of each kind shows a glowing hammer "Build Farm 2"; tapping starts construction (or opens the panel if you can't afford it)
- [ ] A plot under construction shows scaffolding and a countdown; Speed Up from its bubbles works
- [ ] Torches flicker, lava glows, volcanoes smoke, the river sparkles

## City map edges (part 86, app only)
- [ ] You can scroll the city a little past every edge, so the bottom row (Farm 4, Drill Grounds 4, Field Hospital 4) comes up above the chat bar and buttons
- [ ] Tapping a building near any edge slides it into view so its Info / Upgrade / Speed Up bubbles can be tapped
- [ ] The map's edges fade softly into the dark background

## Painted troops, heroes and monsters (part 88, app only)
- [ ] City: the Castle shows its new painted levels; the Watchtower grows through 4 levels
- [ ] Training Hall: each troop shows its squad; tapping tiers I–IV on the strip swaps the picture (locked tiers grey)
- [ ] Heroes: every hero card shows a portrait (grey until summoned); opening a hero shows it large
- [ ] Realm: tapping a Beast Pack / Bandit / Harpy / Iron Golem or a rally boss shows its picture above the name

## Painted monster markers (part 89, app only)
- [ ] Realm map: monsters show as their painted picture (wolves, bandit camp, harpies, golem, outpost) with "Lv N" under them; ones above your hunting level are faded
- [ ] Rally bosses show their own picture (Dreadfang … Sovereign Behemoth) with the ☠ name
- [ ] Tapping a Fortified Outpost or the Sovereign Behemoth shows its picture in the panel

## Realm art, traps and resource icons (part 90, app only)
- [ ] Realm map: castles, strongholds, bastions, obsidian spires, camps, landmarks and resource tiles show the new inked art at the same size as before
- [ ] The Red Dragon shows as a painted dragon instead of the drawn icon
- [ ] Wall panel: each trap type shows its picture (faded while locked)
- [ ] Top bar, Training Hall and upgrade costs show painted wheat / logs / stone / coins

## Painted item icons (part 91, app only)
- [ ] Gem Shop: shields, cloak, horn, ward, teleports, recall, every speed-up, extinguisher, VIP points, ration seal, builder hammer and talent tome show painted icons
- [ ] VIP Store: hourglasses, shield, VIP points and field surgeon show painted icons (others keep their emoji)
- [ ] VIP Store: Granary / Timber / Stone crates, Field Surgeon, Levy of Footmen and Elite Riders show painted icons; Gem Shop: Rally Recall too
- [ ] Academy: the six research branch badges show painted icons
- [ ] Royal Court: every title and the three decrees show painted icons
- [ ] Daily Quests: each quest shows a painted icon; Events: the event title shows its painted icon

## Painted VIP perk icons (part 92, app only)
- [ ] VIP screen: all 16 perk cards show painted icons (faded when that perk is 0 at the level shown)
- [ ] Alliance Tech: every node shows a painted icon; Tavern: Silver Key / Gold Key / Sovereign Ember headers show painted keys
- [ ] Daily Activity: each task shows a painted icon
- [ ] Bottom bar: Alliance, War Room and Mail are painted icons

## Title screen and event banners (part 93, app only)
- [ ] Login screen, profile, Training Hall and Alliance Chat tile show the new obsidian throne hall
- [ ] Events: the weekly event page opens with its painted banner (Call to Arms / Master Builders / Blood and Glory / Harvest Festival)
- [ ] Alliance: the overview, rankings and crest picker show painted crests (dragon, lion, flame, tree, eagle) instead of coloured dots

## Old-style art redrawn (part 94, app only)
- [ ] Profile / lord picker: all 8 lords show the new inked art (Iron Lord and Lady Sovereign fade out at the waist)
- [ ] Armory: weapons show the new swords for every rarity
- [ ] Battle, gathering and scout reports, the forge and the Alliance Help tile show the new inked banners
- [ ] Alliance Hall / scout banner (citadel on the cliff), War Room (burning siege plain) and Alliance screen (war-council chamber) show the new backdrops
- [ ] Armory shows the new dark forge hall; the city/realm button in the bottom-left shows the new framed tiles

## Gear redrawn (part 95, app only)
- [ ] Armory: helmets, chest armor, boots, rings and talismans show the new inked art for every rarity (Common → Sovereign)

## Bigger realm (SQL 96)
- [ ] Run SQL part 96 after part 84 (it only rescales once; running it again changes nothing)
- [ ] Realm map: things are spread out with room between them; pinch out far enough to see the whole realm
- [ ] Your castle, alliance strongholds, monsters, tiles, sites and landmarks kept their place relative to the painting
- [ ] Coordinates go up to 300 (X:Y readout, Go To, Precise Teleport takes 3 digits)
- [ ] A march to a nearby monster still takes a reasonable time (same share of the map: 1.5x as long as before)
- [ ] The Sovereign Citadel and its four turrets sit in the middle; the Black Soil keeps castles off the centre
- [ ] New players and teleports land on open ground (not water, lava or mountains)

## Realm 1's new map (SQL 97)
- [ ] Run SQL part 97 after part 96
- [ ] Realm 1 shows the new painted map: sharp when zoomed in, no visible seams between the 9 pieces
- [ ] No castle, monster, tile or landmark sits in the sea, a river, a lake, lava or on a mountain
- [ ] Precise Teleport / founding a stronghold onto water or mountains is refused; open grass works
- [ ] Realms 2 and 3 still show their old maps (visit through the Waygate)

## Realm overview (part 98, app only)
- [ ] Realm map: the 🗺 World button opens the whole realm full screen (your realm's painting)
- [ ] It shows you (gold), alliance members (blue), every alliance's territory in its own colour, strongholds, rally bosses (☠), the dragon and landmarks with their holder; no monsters or resource tiles
- [ ] Toggles: Alliance Territory, Show Resource Zones (the four zone rings with tile levels), Alliance Mark
- [ ] The white box shows what the main map was looking at; pinch to zoom, drag to pan
- [ ] Tap an empty spot: the main map jumps straight there. Tap a castle, boss or landmark: its details with Go

## Heroes and Bag on the bottom bar (part 99, app only)
- [ ] The bottom bar reads: Citadel/Realm tile, Heroes, Bag, Alliance, War Room, Mail
- [ ] Heroes opens the hero roster
- [ ] Bag opens Items: My Items grid (rarity colours, counts) with All / Resources / Speed up / War / Others tabs
- [ ] Tap a crate: Open 1 / Open all; tap a shield or horn: Use; tap a speed-up: says to use it from a timer
- [ ] Store opens the Gem Shop on top; closing it comes back to Items

## Isometric realm map (part 100: app + SQL 100)
- [ ] Run SQL part 100 after part 97; the notice says how many spawns moved or were cleared
- [ ] The realm map is a tilted diamond grid: pinch to zoom stays under your fingers; you can't pan off the realm's edge
- [ ] Close up: castles, strongholds, monsters, resource tiles, bosses and landmarks are shaded blocks; mountains and forests stand up; boss and stronghold bars show; your marches show a timer
- [ ] Middle zoom: Lv pills on monsters and name plates on castles; resource labels hide
- [ ] Far out: monsters and tiles disappear; castles, strongholds, bosses and landmarks become pins; alliance land is filled stronger
- [ ] Alliance land: coloured fill with an outline only around its edge (no lines inside)
- [ ] Tap any part of a castle (2x2) or a boss (3x3) and it's selected; far out, tap a pin
- [ ] Nothing overlaps: no monster or tile on a castle or right next to its walls, no two monsters on one square
- [ ] Teleport onto an idle monster: allowed, and the monster is gone; onto a tile someone is gathering: refused
- [ ] Return, World overview, Targets and Go-to still move the map to the right place
- [ ] Debug build: the toolbar on the right (0.25x / 0.6x / 1.2x, Demo realm, March)


## Rankings in your profile (part 102, app only)
- [ ] Tap your avatar: the profile's bottom row has 🏆 Rankings (where Heroes was; Heroes is on the bottom bar)
- [ ] Rankings opens full screen with Top Lords / Top Alliances; tap a lord to open their profile; ✕ closes
- [ ] The War tab opens on Battle Logs and no longer has a Rankings button
- [ ] Top bar: no speed-up chip; with a shield up, the shield chip counts down live in hours (e.g. 30:15:22) on one line; with none it shows "+" (tap to add one)

## The great Citadel and the Black Soil (part 103: app + SQL 103)
- [ ] Run SQL part 103 after part 100; the notice says how many castles moved and spawns were cleared
- [ ] The Citadel at the realm's heart is huge (9x9 squares), far bigger than castles; tap anywhere on it to select it
- [ ] Round it, the Black Soil: a dark dead marsh (squares 137-165) with only the odd rock or log, the four turrets inside it on four sides
- [ ] No monsters or resource tiles on the marsh; can't teleport a castle onto it or onto the Citadel; no shields on it
- [ ] Far out, the Citadel shows as a big crown pin; an alliance holding it gets a large territory round it


## No more War tab (part 105, app only)
- [ ] The bottom bar has no War tab (Realm/Citadel, Heroes, Bag, Alliance, Mail); on a tablet the side rail has none either
- [ ] Mail → War has "My battles" and "Alliance"; only your own battles count toward the Mail badge
- [ ] Profile → ⚙ Settings has Sign out; rename is the ✎ on your profile; the shield is the top bar's shield chip

## Battle reports like other 4X games (part 106, app only)
- [ ] A battle report shows: title, position, time, actions; resources; Attacker VS Defender with WIN; both teams (Kills, Losses, Wounded, Survivors, Trap Losses for castles); Troop Attributes (all bonuses, both sides, one list); Castle Defences for castle fights
- [ ] "Battle Details" opens each army troop by troop, why you won or lost, and the round-by-round fight

## Troops stored per tier (part 107: app + SQL 107)
- [ ] Run SQL part 107 after 103; training, healing, marching, losses and Academy promotions all work exactly as before
- [ ] Training Hall shows your troop counts as before (a per-tier line appears once you own more than one tier, from part 109)

## Meat shields: the row-queue battle engine (part 108: app + SQL 108)
- [ ] Run SQL part 108 after 107; attacks, rallies, defences, the Citadel, camps and arena fights all still resolve
- [ ] A battle report's Battle Details shows "Troops by Tier" (each side's stacks front to back, 🛡 on layers that soaked overkill)
- [ ] Round by round shows mage cleave / armour pierce, siege shelling the back rows, front layers soaking damage, and when an infantry line falls
- [ ] A fight still standing after 20 rounds goes to the defender

## Train, upgrade and send by tier (part 109: app + SQL 109)
- [ ] Run SQL part 109 after 108; marches, rallies, camps, healing and training all still work
- [ ] Academy "Unlock" a tier: the troops you own keep their tier; the Training Hall can train any unlocked tier (step the arrows to a lower tier, the cost and time drop)
- [ ] In the Hall on a lower tier you own: "⇧ Upgrade your T1 troops" lifts some of them for the cost difference
- [ ] Dispatch with two tiers of a type: one slider per tier; "Highest first" fills with your best, "With meat shields" puts ~15% of low tiers in front
- [ ] After a battle the T1 layer takes most of the losses; survivors come home at their own tier (Training Hall per-tier line)
- [ ] Defending at home: you lose the tiers that actually fell, not your best first
- [ ] Hospital rows show wounded per tier ("highest tiers heal first"); healed troops return at their tier
- [ ] Rally joiners and Citadel garrison members each get back their own tiers

## The 4-tab tactical battle report (part 110: app + SQL 110)
- [ ] Run SQL part 110 after 109; battles still resolve
- [ ] Debug build: Mail → War → "🧪 Sample battle report (debug)" → Battle Details opens the dark 4-tab report
- [ ] Header: VICTORY / DEFEAT, "Fought 5 / 20 Rounds", Castle Siege, both sides' power lost and green / amber / red casualty bars
- [ ] Tactics: row timelines for Traps / Infantry / Cavalry, "Infantry held" vs "Frontline collapsed in round 2" pills, damage nullified, the amber "Micro-layer trampled!" warning, flank / mage / siege numbers, 1-2 insights
- [ ] Layers: Row 0 traps to Row 5 siege, T1 → T4, tags "Trampled", "Collapsed R2 (Ate … Overkill)", "Untouched"; Side-by-Side / Attacker / Defender toggle
- [ ] Replay: step, slide, Play 1x / 2x; bars drain, rows turn to 💀, arcs for flank (crimson), cleave (violet), siege (amber), gold shield ring; 3-6 feed lines
- [ ] Buffs: ATK / DEF / HP per class, march size, trap ATK for both sides
- [ ] "Classic details" still opens the old page; battles from before part 110 open the old page directly

## No rainbow micro-layers (part 111: app + SQL 111)
- [ ] Run SQL part 111 after 110; battles still resolve
- [ ] Dispatch: pick 1 T1 + 1 T2 infantry with your T4s: an amber note says they're under the layer size and fight from the back
- [ ] "With meat shields" always makes a layer of at least the layer size (250, or 1% of the march)
- [ ] A report where a big stack was ground down to a few troops before it fell tags it "Trampled"

## Shield tier matters (part 112: app + SQL 112)
- [ ] Run SQL part 112 after 111; battles still resolve
- [ ] "With meat shields" builds the shield from your highest tier below your best (T3 if you have T3 and T4)
- [ ] In a big fight a 20k T3 shield saves clearly more T4 than a 20k T1 shield (Layers tab: compare what each soaked)

## Sanctuary tiers and one counter wheel (part 113: app + SQL 113)
- [ ] Run SQL part 113 after 112
- [ ] Lose a big defence with a full hospital: revive from the Royal Sanctuary; the Training Hall per-tier line shows them back at their own tiers
- [ ] A battle's "army mix" % follows the Training Hall's counters (e.g. Mages into Infantry shows a bonus)
- [ ] Campaign, stronghold and landmark fights still resolve

## The Ancient Wyrm, part 1: the fight (SQL 114, server only)
- [ ] Run SQL part 114 after 113. Nothing shows in the app until part 116.
- [ ] Friday 20:00 New York time: every realm gets a Wyrm north of the Citadel and alliance chat announces it
- [ ] (SQL editor) `select * from wyrms;` shows it; a march or rally on it (part 116 adds the buttons) leaves troops wounded, never dead
- [ ] If it isn't slain, it leaves after 24 hours; the next week's is a level lower (a level higher if slain)

## The Ancient Wyrm, part 2: rewards (SQL 115, server only)
- [ ] Run SQL part 115 after 114
- [ ] When the Wyrm falls or leaves, everyone who struck it gets a mail with the everyone chest, their rank reward and (top 3 alliances) the alliance reward
- [ ] Slain: rewards are 50% bigger; the killing blow and the top 3 get the Wyrmslayer title and Wyrmscale frame
- [ ] Scales shop limits reset when the next Wyrm rises

## The Ancient Wyrm, part 3: the app (part 116, app only)
- [ ] Realm map: a "🐲 Ancient Wyrm rises in …" pill at the top; on Friday night it reads "… is awake • … left" and the Wyrm stands north of the Citadel
- [ ] Tap the pill or the Wyrm: the event screen shows its health with the phase marks, the three phases (current one lit), your damage / hits / rank / Scales, Lords and Alliances boards and the rewards
- [ ] Strike: pick troops (tiers, meat shields) and march; Rally sends an alliance rally
- [ ] The strike's report (Mail → Dragon & Wyrm) shows damage, its health before → after, phases crossed, your layers and a round-by-round feed; "nobody died"
- [ ] Scales Shop: buy items until the weekly limit; Titles & Frames: once earned, pick Wyrmslayer and the Wyrmscale frame; the HUD portrait ring turns emerald-violet and your profile shows "🐲 Wyrmslayer"


## Map search remembers (part 116: app + SQL 116)
- [ ] Run SQL part 116
- [ ] Search Monster level 7, close the panel, reopen it: it opens on Monster at 7; Farm keeps its own level
- [ ] Sign in on another device: the search opens where you left it

## Alliance Tech v2 (SQL 117, server only; the new screens come in part 118)
- [ ] Run SQL part 117 (it resets every alliance's tech to 0 and gives each alliance 3 of every store item)
- [ ] Test DB: run `supabase/tests/alliance_tech.sql` after 107-117; every line prints, nothing errors
- [ ] Until part 118 ships, the old Alliance Tech screen shows no nodes: that's expected

## Event Center (part 118: app + SQL 118)
- [ ] Run SQL part 118
- [ ] Tap Events (city or realm map): the Event Center opens with today's date in orange and two weeks across; weekends in red
- [ ] Duel shows Monday-Saturday bars, Wyrm a Friday-evening bar, Throne War its Saturday (when one falls in the 2 weeks)
- [ ] Live events count down "Event ends in", upcoming ones "Starts in"
- [ ] Tap Duel / Wyrm / Arena / Campaign / Rise: each opens its screen; Throne War and Red Dragon show their rules
- [ ] The Campaign button is gone from the right-hand HUD (it's a row in the Event Center now)

## March pace fix (part 119: app + SQL 119)
- [ ] Run SQL part 119
- [ ] Send a march, tap Speed up: with no 60m speed-ups the buttons read 💎 150 / 💎 300 and work
- [ ] With a 25% March Recall in the bag, Fast Pace reads "Owned: n" and uses it first

## Troop Details and march formations (part 120: app + SQL 120)
- [ ] Run SQL part 120
- [ ] The Drill Yard has a red war banner between the Drill Grounds; tap it (or the Drill Grounds' Troops bubble): Troop Details opens
- [ ] Totals: troops, food upkeep / h, dispatches, wounded / beds; Inside shows each class by tier with art; Outside lists armies on the march
- [ ] Lower tiers show a gold arrow: tap one, pick the tier and how many, Upgrade
- [ ] Formation I-V at the bottom: set a name and troops, Save; Clear empties it
- [ ] Dispatch: the Formation row fills the march from a saved one (capped by what's home and the march size); 💾 then a slot saves the current pick

## Red screen edge when attacked (part 121, app only)
- [ ] Have someone send an attack (or scout-attack) at your castle: a soft red glow breathes round the screen edges while it marches
- [ ] It breathes slowly (about one pulse every 2.4 s), then settles to a steady glow after ~12 s; reinforcements don't trigger it
- [ ] Profile → Settings: "Red screen edge when attacked" turns it off and on at once
- [ ] With the phone's "Remove animations" on, the glow holds still

## Loading screen (part 122, app only)
- [ ] Cold-start the app: the citadel art slowly pushes in under the gold CROWNFALL crest; the bar fills through "Opening the gates…", "Raising your Obsidian Citadel…", "Entering the realm…"
- [ ] It stays at least ~2 s, fades out into the city, and never longer than 20 s even on a bad connection
- [ ] Tips change every 4 s; the version shows bottom-right

## The Final Oath (part 121: app + SQL 121)
- [ ] Run SQL part 121
- [ ] The app's name under its icon reads "The Final Oath"; the sign-in screen title too
- [ ] System mail and room notices come from "The Final Oath"; new lords get "Welcome to The Final Oath"

## Updates from the loading screen (part 123, app + CI)
- [ ] After this merges, the next build publishes `version.json` next to the APK on the "latest" release
- [ ] Install that build, then merge anything else: on the next launch the loading screen shows "A new version is ready" with the versions and size
- [ ] Download update: the gold bar shows MB and %; then Android's installer opens (first time: allow installs from The Final Oath, come back, tap Install)
- [ ] Later skips it for this launch; with no network the game starts as normal


## Alliance settings: tag, open/closed, power to join (part 122: app + SQL 122)
- [ ] Run SQL part 122
- [ ] As the leader, Alliance → Manage → Settings: the Tag field is editable (2–5 letters/numbers, typed in capitals); saving changes it everywhere and posts "changed the tag from [OLD] to [NEW]" in alliance chat
- [ ] A tag another alliance in the realm already uses is refused with a clear message
- [ ] "Open to all" / "Ask to join" are two buttons; switching posts the gates open/closed message and the header chip follows
- [ ] Set "Power required to join" above a test lord's power: in the alliance list they see "Needs X power to join" in red and a greyed "Too weak" button; joining or asking is refused by the server too
- [ ] An invite still works for that lord (invites skip the requirement); set it back to 0 and anyone can join again

## Daily Quests v2 (part 123: app + SQL 123)
- [ ] Run SQL part 123
- [ ] Quests opens on the weekly chest (countdown to Monday, Lv and x/600 bar), then Daily Tasks: current points, time left, six chests at 20/60/120/170/220/300
- [ ] Task cards come two per row with art, "Points +N" and a % bar; tap a card for what to do; finished ones drop to the end in teal
- [ ] Train infantry/pikemen, archers/mages, cavalry and siege: each fills its own card; healing, gem spending, speed-ups and a Wyrm hit fill theirs
- [ ] Tap a chest: the Rewards list shows; Claim works once you have the points, then it greys with a tick
- [ ] Exquisite Bronze/Silver/Gold: locked without active VIP 1+; with VIP they open at 100/200/300
- [ ] Daily points also fill the weekly bar; Lv 1 opens at 600, Lv 2 at 1200 (after Lv 1), Lv 3 at 1800

## Realms 2 and 3 land (part 124: app + SQL 124)
- [ ] Run SQL part 124 (it moves things and refills monsters/tiles, so give it a few seconds)
- [ ] Aether Reach and Emberfall Wastes: no monsters, resource tiles, bosses or castles on water, lava or rock
- [ ] Aether Reach: the Sovereign Citadel and its turrets stand on the dark marsh, not in water
- [ ] Emberfall: the Ancient Shrine and the bastions stand on open ground
- [ ] Realm 1 looks the same as before

## Teleports and Realm Passage (part 125: app + SQL 125)
- [ ] Run SQL part 125
- [ ] Gem Shop → Territory Teleport: lands a few squares from one of your alliance's strongholds; with no stronghold, near your leader or another member
- [ ] Random Teleport: lands on open ground in the outer zones every time (no "No open ground found")
- [ ] Precise Teleport still lands on the square you type
- [ ] Map → Realms: "Move to <realm>" buttons for the other realms; the confirm shows the cost (free at Castle ≤ 6, once) and that you leave your alliance
- [ ] Moving: castle appears in the new realm with an 8-hour shield and a welcome mail; you're out of your old alliance (a leader's alliance passes to an officer, or disbands if alone)
- [ ] Moving again within 7 days is refused with the time left; moving with troops out is refused

## Tap open ground on the map (part 127: app + SQL 126)
- [ ] Run SQL part 126
- [ ] Tap an empty square on the map: a ring opens with "Open ground" and X/Y, plus Teleport (everyone), Build and Teleport Invite (leaders/officers)
- [ ] Tap empty ground again (or the ring's ✕): it closes; tapping a castle still opens the castle ring
- [ ] Teleport: shows "Uses 1 Precise Teleport" if you have one, else 💎1,500; confirming moves your castle to that square
- [ ] Build: Alliance Territory card with Stronghold (leader, none yet), Banner and Mine; each opens the usual dialog
- [ ] Teleport Invite: member list (no bots, not you) with Invite; the member gets a mail
- [ ] As the member: a banner on the map "📨 X invites you…"; View centres there; Teleport moves you free; Decline removes it
- [ ] A plain member can't invite (no Build/Invite buttons); water/blocked squares are refused

## Guided tutorial (part 126, app only)
- [ ] New lord (or clear the app's data): the card says "follow the golden finger"; Let's begin
- [ ] The city glides to the Farm with a pulsing ring and a bobbing 👇; tapping it opens the bubbles and the finger moves to Upgrade
- [ ] In the upgrade screen the Upgrade button glows with a finger; tapping it moves the tour on even if the build finishes at once
- [ ] Same for the Barracks → Recruit → Train
- [ ] Then 👉 on Quests (top right), then 👇 on the Realm picture (bottom left); then Claim reward
- [ ] Skip tour still works; nothing glows once the tour is done

## Discord bot lookups (SQL 127, bot only)
- [ ] Run SQL part 127; add `SUPABASE_URL` and `SUPABASE_ANON_KEY` (anon key only) in Render
- [ ] `!player <your name>` shows power, castle, realm rank and alliance; `!alliance <tag>` shows power, members, leader
- [ ] `!top` lists the strongest lords (no bots) and alliances

## Tester fixes: dispatch cap, gathering, Gem Shop to bag (part 128: app + SQL 128)
- [ ] Run SQL part 128
- [ ] Dispatch: the count shows picked / march cap; the first pick and Fast Pick never go over the cap; typing a bigger number stops at the cap
- [ ] Gather on a resource tile: the 🛒 shows load / what's left; Fast Pick sends just enough troops to carry it all (fewer if the tile is small)
- [ ] Gem Shop: tapping a shield (or teleport, horn…) offers "Buy & use now", "Buy 1 for my bag" and "Buy 5 for my bag"; bag buys show up in Items → War
- [ ] With a shield already up, the shield row still lets you buy it for the bag; "Buy & use" stays greyed
- [ ] Items: using a bagged shield applies it; Precise Teleport says to use it from the map
- [ ] The shield item picture no longer has the stray white streak

## Teleport placement on the map (part 129, app only)
- [ ] Tap open ground → Teleport: the map centres there and a see-through copy of your castle appears with 4 squares under it
- [ ] Squares are green on open ground, red on water/mountains/lava, next to castles, sites or the realm edge, and all red in the Black Soil or a zone your Castle level can't enter
- [ ] Drag the castle to move it (grab it or just above it); dragging elsewhere still pans; tapping the map moves the castle there
- [ ] The panel shows X/Y, why it's red, Cancel and Teleport (📍 count, or 💎 1,500); Teleport is greyed while anything is red
- [ ] Teleport lands the castle on the shown squares
## Locked internal functions (SQL 129)
- [ ] Run SQL part 129; it ends with anon_still_open = 0
- [ ] Play normally for a few minutes: marches resolve, the Wyrm and chat rooms still work, rallies show their cap

## Train every troop type at once (SQL 130, app + SQL)
- [ ] Start training in the Barracks, then the Stables and the Archery Range: all three run together; a 2nd batch in the same building is refused
- [ ] A timer pill per building top-left; each building shows its own Training… bubble and countdown
- [ ] Speed Up on one building only shortens that one; finished batches join the garrison by themselves
- [ ] A phone alert for each building when it finishes; daily quests / Duel still count training

## Daily tasks, help bubbles (SQL 131, app + SQL)

1. Donate to alliance tech 10 times. **Quests → Daily**: "Alliance Donation" goes up by 1 each time and completes at 10 (#184).
2. "Collect Resources" is no longer in the daily task list (#187).
3. In an alliance, start a building upgrade. A **"Ask for help"** bubble shows over the building (estate plots too, and the Academy while researching). Tap it: "Your alliance has been asked for help." and the bubble goes away (#186).
4. With the 2nd builder busy, its building gets its own bubble.

## Teleport anywhere the map shows green (SQL 132, app + SQL)

1. Realm 1: tap open ground → **Teleport**. Wherever the castle shows green, **Teleport** works (no "You can't land there").
2. Drag it next to the Black Soil: squares 137–165 around the Citadel now show red in the app, as the server says.

## Lord talent trees (SQL 133, app + SQL)

1. Profile → **Talents**: three tabs, Warfare (18 nodes), Economy (11), Balance (10), with points per tree. Header shows `★ TP: free / earned`.
2. Lords who had old talents got a "New talent trees" mail and all their points back.
3. Tap **March Capacity I** → inspector: Now / Next (green) / Max. **+1 Point** spends 1; **Max (+N)** fills it.
4. Tap a locked node (e.g. Vanguard Might): red "Requires Immediate Return Lv 1/1", no buttons.
5. Lines turn the tree colour when a prerequisite is met, gold when both ends are maxed.
6. Warfare bottom: Rescue **OR** Arcane Cataclysm. Learn one; the other shows a red lock and can't be learned.
7. Row 4 of Warfare fits five medallions side by side on a 360dp phone.
8. Active skills (SKILL banner) can be learned; casting arrives in the next stage.
9. Stats: Cavalry Charge 10/10 → Cavalry ATK +15% on the stat sheet; Expanded Infirmary adds beds; Timber & Harvest raises Food and Wood output only.
10. Page 1/2/3: tap → save current / activate. Page 3 shows 🔒 under VIP 9. **Reset** asks first (Tome or 1,000 gems).

## Lord active skills (SQL 134, app + SQL)

1. City or realm screen: a 👑 button above the zoom buttons. Gold badge = skills ready to cast; green pulsing ring while a buff runs.
2. Tap it: "Lord Active Skills" drawer slides up. Filters All / Combat / Economy / Support. Unlearned skills sit under "Locked in Talent Tree"; tapping one opens the tree on that node. **Talents** opens the tree.
3. **Bumper Harvest**: CAST → message with Food/Wood/Stone/Gold gained; card shows a dark sweep and a live countdown (12h).
4. **Total Mobilization**: green border, "ACTIVE: 59m 59s" ticking; march capacity +10% in Dispatch.
5. **Immediate Return** (asks first): every march out (not rallies) is home at once; gatherers bring what they had.
6. **Instant Gather** (asks first): gatherers finish with a full load.
7. **Rescue** / **Arcane Cataclysm**: card says "READY FOR YOUR NEXT BATTLE"; after the battle it goes to cooldown. Rescue: the dead of that battle show up as wounded (beds allowing).
8. **Energetic Surge**: +50 stamina (can pass 100, up to 200). **Trap & Mana Surge**: +500 traps (room allowing), training +20% for 1h.
9. **Sovereign's Sanctuary**: storehouse protection doubles for 2h.
10. Casting a skill on cooldown or not learned shows the reason.

## Command Sanctum (SQL 135, app + SQL)

1. City: the round plaza in the middle of the castle shows an empty pad. Under Castle 6 it says "Castle 6"; tapping it says it opens at Castle 6.
2. Castle 6+: the pad says "Build Command Sanctum"; tap → the upgrade screen; build it. The Command Sanctum stands on the plaza (its own art from PR #194: 4 stages, 1-5, 6-12, 13-20, 21-25).
3. Tap it: Info / Upgrade / **Skills** bubbles. **Skills** opens the Command Sanctum: level, "Skill cooldowns: -0.4%", next level, Upgrade, "Open Lord Talent Trees", Page 1/2/3.
4. **Skills** tab = the same cast grid as the 👑 drawer. Cooldowns there show the cut (Lv 25: Bumper Harvest 10h 48m instead of 12h).
5. **Skill Book** tab: filters All [39], Offensive & Active [10], Passive [29], Mage Skills; "Your passive bonuses" adds up what you have; each entry shows Now / Max and **Jump ›** opens the tree on that node.
6. The 👑 drawer header says "Command Sanctum Lv N: -x% Skill CD".
7. Power goes up when the Sanctum levels.

## Stamina bar and the last talent passives (SQL 136, app + SQL)

1. City HUD: under the Lv / XP bar by your portrait, a green ⚡ bar and "N/100" (issue #189).
2. Your Lord profile: a ⚡ row under the honor bars: "Stamina N / 100 • full in …", plus "+x% recovery" with VIP 3+ or Stamina Recovery I. Other lords' profiles don't show it.
3. Learn Stamina Recovery I (5 ranks = +15%): a point comes every ~4m 21s instead of 5m; the hunt panel's "+1 in" and the profile's "full in" agree.
4. Talent tree: no node says "arrives in a later update" any more.
5. Caravan Load Capacity: the gather picker's load and the amount brought home grow by 2% per rank.
6. Monster Slayer March: marches to monsters and dragons are faster; hunts and boss rallies hit harder (the report's attacker power).
7. Expanded Infirmary: healing food/gold drop 1% per rank. Field Medic: heals finish 1.75% faster per rank.
8. Bastion Engineer: trap building time drops.
9. Garrison Arcane Watch: defending your own castle, every troop class gets +1.2% DEF per rank (not when you attack).
10. Siege Demolition: your siege breaks more wall and wall traps when you attack a castle.
11. Sovereign's Sanctuary: while it runs, Mages hit 20% harder when your castle is attacked.

## Main & Growth Quests (SQL 137, app + SQL)

1. Quests (top-right) now has three tabs: MAIN, GROWTH, DAILY, each with a red badge for rewards ready.
2. MAIN: the chapter title, the Core Quest (Castle level) highlighted, side quests below; each shows progress, rewards (gems / food / wood / speed-ups) and Go or Claim.
3. Claim a finished quest: rewards arrive (crates in the bag, speed-ups, gems); it turns to "✓ Claimed".
4. Chapter Rewards: once every quest is done, "Claim & open Chapter N+1" pays the chapter reward plus any quest rewards you didn't claim.
5. GROWTH: tracks by category (Troops & Combat, Economy, Power & Heroes, Alliance), ready ones first; claiming moves the track to its next tier.
6. Go buttons: buildings open on the city, troops open their hall, research opens the Academy, monsters/gathering go to the realm, alliance/heroes/arena/tavern open their screens.
7. City: a quest bar at the bottom-left shows the next Main Quest (or one to claim); Go / Claim work from it, tapping its text opens Quests.

## Loot Engine (SQL 138, app + SQL)

1. Tap a monster on the realm map: the sheet lists **Possible drops** with amounts, chances and rarity colours; a level you've never beaten shows a gold "First kill" block on top.
2. Beat it: the battle report shows every drop (and the first-kill bonus). Beat the same level again: no first-kill block.
3. Family materials: Lv 1/6/11.. drop Beast Hide, Lv 2/7/.. Stolen Silver, Lv 3/8/.. Harpy Feather, Lv 4/9/.. Golem Ore, Lv 5/10/.. Outpost Rune.
4. Armory → Forge: grade 2+ shows the slot's family material cost (2/4/6/8); without enough, forging says which monster to hunt. Grade 1 needs none.
5. Grade 5 asks for a Sovereign Sigil (tier-5 boss only).
6. Boss sheet lists each member's drops plus the MVP extras; after a win, alliance chat names the MVP.
7. Items → Loot Log shows your last 50 drops, newest first, coloured by best rarity.
8. A lucky Legendary/Sovereign drop (e.g. grade-4 material from a Lv 21+ monster) posts a Herald line in realm chat and alliance chat.
9. Empty a resource tile: sometimes a material and/or a random family material (shown in the Loot Log).

## Production & Training Boosts (SQL 139, app + SQL)

1. Gem Shop: a new Boosts section at the top lists Production Boost (1 day 400, 7 days 2,000) and Training Boost (1 day 600, 7 days 3,000).
2. Buy a Production Boost: the buff strip shows "+25% production" with a countdown, and the estate's hourly rates go up by 25 points.
3. Buy a Training Boost: "+30% training" appears; a new training batch takes noticeably less time (also for a lord already at the training-speed cap).
4. Use a second one while the first runs: the countdown grows by 1 or 7 days.
5. Stock one into the bag, then use it from Items → Others.
6. Alliance Store (Honor Coins) sells the 1-day boosts for 20,000 / 30,000.

## Turf, banners and the Alliance Mine (SQL 140, app + SQL)

1. As leader or officer, long-press inside your stronghold's drawn land (up to 6 squares out): the dialog now offers the four Alliance Mine buttons; build one and it appears there.
2. Send a gather march to the mine: troops bring resources home and the mine never runs dry.
3. Plant a banner just outside the stronghold's land (up to 9 squares from it): it costs 25,000 Stone and its 5 x 5 squares turn your colour on the map.
4. Try a spot far from your land: the dialog says it's too far and the button is off; the server refuses it too.
5. Try planting on top of one of your banners: refused with "plant further out".
6. A banner next to another alliance's land is refused.
7. Your castle on your turf gets the +15% output; tiles on your turf gather +20%.

## Upgrade requirements: Go buttons (app)

1. Open the Castle's upgrade page while a required building is too low (e.g. Castle 4 → 5 with Barracks Lv 3): each building in the way has its own line with a gold Go button.
2. Tap Go: the page switches to that building's upgrade page.
3. On a building capped by the Castle (building level = Castle level), Go opens the Castle's upgrade page.
4. With nothing in the way, the line reads "All buildings required are ready" with no button.
