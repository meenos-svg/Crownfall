package com.example.data

import io.ktor.http.ContentType

import io.github.jan.supabase.storage.storage

import android.util.Log
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * Empire data now lives in Supabase. Every action runs as a server function
 * (see part 4 SQL), so the server checks costs and timers — the app can't cheat.
 */
class EmpireRepository(
    @Suppress("unused") private val db: Any? = null,
    @Suppress("unused") private val auth: Any? = null
) {
    private val client get() = SupabaseProvider.client
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val empireFlow = MutableStateFlow<PlayerEmpire?>(null)
    private val kingdomsFlow = MutableStateFlow<List<RealmKingdom>>(emptyList())
    private var homeRealmId: String? = null
    private var viewedRealmId: String? = null

    /** Which realm the map shows; null means home. */
    fun setViewedRealm(realmId: String?) {
        if (realmId == viewedRealmId) return
        viewedRealmId = realmId
        kingdomsFlow.value = if (realmId == null || realmId == homeRealmId) {
            listOfNotNull(lastOwnRow?.toKingdom())
        } else emptyList()
        scope.launch { runCatching { refreshKingdoms() } }
    }
    private var pollJob: Job? = null

    fun observeEmpire(userId: String): Flow<PlayerEmpire?> = empireFlow

    fun observeRealmKingdoms(): Flow<List<RealmKingdom>> = kingdomsFlow

    // ---------------------------------------------------------------- setup

    suspend fun ensureEmpireInitialized(displayName: String?): Result<Unit> = supabaseResult {
        val name = displayName?.trim()?.takeIf { it.length >= 2 }?.take(28) ?: "Lord"
        val row = callPlayerFunction("create_player", buildJsonObject { put("p_username", name) })
        publish(row)
        startPolling()
        runCatching { refreshKingdoms() }
            .onFailure { Log.w(TAG, "Initial kingdom load failed", it) }
        Unit
    }

    private fun startPolling() {
        if (pollJob?.isActive == true) return
        pollJob = scope.launch {
            while (isActive) {
                withTimeoutOrNull(15_000L) { GameSignals.refresh.first() }
                runCatching { refreshOwnEmpire() }.onFailure { Log.w(TAG, "Empire refresh failed", it) }
                runCatching { refreshKingdoms() }.onFailure { Log.w(TAG, "Kingdom refresh failed", it) }
            }
        }
    }

    private suspend fun refreshOwnEmpire() {
        val uid = client.auth.currentUserOrNull()?.id ?: return
        // Your full row comes from my_player(); other lords' rows only expose public columns (part 33).
        val row = client.postgrest.rpc("my_player").decodeAs<PlayerRow?>()?.takeIf { it.id == uid } ?: return
        publish(row)
    }

    private suspend fun refreshKingdoms() {
        val realm = viewedRealmId ?: homeRealmId ?: return
        val atHome = realm == homeRealmId
        val rows = client.from("players")
            .select(Columns.list(*PUBLIC_PLAYER_COLUMNS.toTypedArray())) {
                filter { eq("home_realm_id", realm) }
                order("power", Order.DESCENDING)
                limit(200)
            }
            .decodeList<PlayerRow>()
        val me = empireFlow.value?.userId
        val others = rows.filter { it.id != me }.map { it.toKingdom() }
        if (realm != (viewedRealmId ?: homeRealmId)) return   // the player switched realms meanwhile
        val mine = if (atHome) lastOwnRow?.toKingdom() else null
        kingdomsFlow.value = (listOfNotNull(mine) + others).sortedByDescending { it.power }
    }

    private var lastOwnRow: PlayerRow? = null

    private fun publish(row: PlayerRow) {
        homeRealmId = row.homeRealmId
        lastOwnRow = row
        empireFlow.value = row.toEmpire()
        // Always keep our own castle on the map, even before the realm list loads.
        if (viewedRealmId != null && viewedRealmId != row.homeRealmId) return
        val others = kingdomsFlow.value.filter { it.ownerUid != row.id }
        kingdomsFlow.value = (others + row.toKingdom()).sortedByDescending { it.power }
    }

    private suspend fun callPlayerFunction(name: String, params: JsonObject = JsonObject(emptyMap())): PlayerRow =
        client.postgrest.rpc(name, params).decodeAs<PlayerRow>()

    /** Runs a server action, stores the new empire state and refreshes the map in the background. */
    private suspend fun act(name: String, params: JsonObject = JsonObject(emptyMap())): PlayerEmpire {
        val row = callPlayerFunction(name, params)
        publish(row)
        scope.launch { runCatching { refreshKingdoms() } }
        return row.toEmpire()
    }

    // ---------------------------------------------------------------- resources

    suspend fun collectResources(
        empire: PlayerEmpire,
        alliance: Alliance?,
        perResourceLastHarvestMs: Map<ResourceType, Long> = emptyMap()
    ): Result<ResourceCost> = supabaseResult {
        val before = empireFlow.value ?: empire
        val after = act("collect_resources")
        ResourceCost(
            food = (after.food - before.food).coerceAtLeast(0L),
            timber = (after.timber - before.timber).coerceAtLeast(0L),
            stone = (after.stone - before.stone).coerceAtLeast(0L),
            gold = (after.gold - before.gold).coerceAtLeast(0L)
        )
    }

    suspend fun collectSingleResource(
        empire: PlayerEmpire,
        alliance: Alliance?,
        resourceType: ResourceType,
        perResourceLastHarvestMs: Map<ResourceType, Long> = emptyMap()
    ): Result<Long> = supabaseResult {
        val before = empireFlow.value ?: empire
        val after = act("collect_resources", buildJsonObject { put("p_resource", resourceType.name) })
        val gained = when (resourceType) {
            ResourceType.FOOD -> after.food - before.food
            ResourceType.TIMBER -> after.timber - before.timber
            ResourceType.STONE -> after.stone - before.stone
            ResourceType.GOLD -> after.gold - before.gold
        }
        gained.coerceAtLeast(0L)
    }

    // ---------------------------------------------------------------- buildings

    /** Build or upgrade an extra plot such as "FARM2" (part 75). */
    suspend fun startPlotUpgrade(key: String): Result<Unit> = supabaseResult {
        act("start_building_upgrade", buildJsonObject { put("p_building", key) }); Unit
    }

    suspend fun startBuildingUpgrade(empire: PlayerEmpire, type: BuildingType): Result<Unit> = supabaseResult {
        act("start_building_upgrade", buildJsonObject { put("p_building", type.name) })
        Unit
    }

    suspend fun completeBuildingUpgrade(empire: PlayerEmpire, useSpeedup: Boolean): Result<String> = supabaseResult {
        val key = (empireFlow.value ?: empire).activeBuildKey
        val (type, n) = Plots.parse(key) ?: throw IllegalStateException("No active construction.")
        val after = act("complete_building_upgrade", buildJsonObject { put("p_use_speedup", useSpeedup) })
        if (after.activeBuildKey == key) "Speed-ups used: ${formatCountdown(after.activeBuildEndsAtMs - System.currentTimeMillis())} left."
        else "${Plots.name(key)} reached Level ${Plots.level(after, type, n)}!"
    }

    /** The 2nd construction queue (VIP 6 or a 2nd Builder Hammer, part 61). */
    suspend fun completeBuild2(empire: PlayerEmpire, useSpeedup: Boolean): Result<String> = supabaseResult {
        val key = (empireFlow.value ?: empire).build2Key
        val (type, n) = Plots.parse(key) ?: throw IllegalStateException("The second queue is empty.")
        val after = act("complete_build2", buildJsonObject { put("p_use_speedup", useSpeedup) })
        if (after.build2Key == key) "Speed-ups used: ${formatCountdown(after.build2EndsAtMs - System.currentTimeMillis())} left."
        else "${Plots.name(key)} reached Level ${Plots.level(after, type, n)}!"
    }

    // ---------------------------------------------------------------- Alliance tech (part 117)

    suspend fun allianceTech(): Result<AllianceTechState> = supabaseResult {
        AllianceTechState.parse(client.postgrest.rpc("my_alliance_tech").decodeAs<JsonObject>())
    }

    /** Donate with card 1 (basic / free), 2 (bundle) or 3 (Gems). */
    suspend fun donateAllianceTech(node: String, card: Int): Result<DonationResult> = supabaseResult {
        val o = client.postgrest.rpc("donate_alliance_tech_card", buildJsonObject { put("p_node", node); put("p_card", card) }).decodeAs<JsonObject>()
        runCatching { refreshOwnEmpire() }
        DonationResult.parse(node, o)
    }

    suspend fun startAllianceTechResearch(node: String): Result<AllianceTechState> = supabaseResult {
        AllianceTechState.parse(client.postgrest.rpc("start_alliance_tech_research", buildJsonObject { put("p_node", node) }).decodeAs<JsonObject>())
    }

    suspend fun setAllianceTechRecommended(node: String?): Result<Unit> = supabaseResult {
        client.postgrest.rpc("set_alliance_tech_recommended", buildJsonObject { put("p_node", node) }); Unit
    }

    suspend fun clearDonationCooldown(): Result<Long> = supabaseResult {
        val o = client.postgrest.rpc("clear_donation_cooldown").decodeAs<JsonObject>()
        runCatching { refreshOwnEmpire() }
        (o["gems"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.toLongOrNull() ?: 0L
    }

    suspend fun allianceTechRankings(period: RankPeriod): Result<List<DonorRank>> = supabaseResult {
        DonorRank.parseList(client.postgrest.rpc("alliance_tech_rankings", buildJsonObject { put("p_period", period.api) })
            .decodeAs<kotlinx.serialization.json.JsonArray>())
    }

    suspend fun allianceStore(): Result<AllianceStoreState> = supabaseResult {
        AllianceStoreState.parse(client.postgrest.rpc("my_alliance_store").decodeAs<JsonObject>())
    }

    suspend fun stockAllianceStore(item: String, qty: Int): Result<AllianceStoreState> = supabaseResult {
        AllianceStoreState.parse(client.postgrest.rpc("stock_alliance_store", buildJsonObject { put("p_item", item); put("p_qty", qty) }).decodeAs<JsonObject>())
    }

    // ---------------------------------------------------------------- Bag & upkeep (part 64)

    suspend fun openCrates(res: String, size: Long, count: Int?): Result<Unit> = supabaseResult {
        act("open_crates", buildJsonObject { put("p_res", res); put("p_size", size); put("p_count", count) }); Unit
    }

    /** Open just enough crates to cover [c]. */
    suspend fun unpackFor(c: ResourceCost): Result<Unit> = supabaseResult {
        act("unpack_for", buildJsonObject { put("p_food", c.food); put("p_timber", c.timber); put("p_stone", c.stone); put("p_gold", c.gold) }); Unit
    }

    suspend fun myUpkeep(): Result<Double> = supabaseResult {
        val o = client.postgrest.rpc("my_upkeep").decodeAs<JsonObject>()
        (o["per_hour"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.toDoubleOrNull() ?: 0.0
    }

    // ---------------------------------------------------------------- Loot (part 138)

    /** What [source] (MONSTER, BOSS, GATHER) at [level] can drop. */
    suspend fun lootPreview(source: String, level: Int): Result<List<LootChance>> = supabaseResult {
        Loot.parsePreview(client.postgrest.rpc("loot_preview", buildJsonObject { put("p_source", source); put("p_level", level) })
            .decodeAs<kotlinx.serialization.json.JsonArray>())
    }

    /** My last 50 drops, newest first. */
    suspend fun myLootLog(): Result<List<LootLogEntry>> = supabaseResult {
        Loot.parseLog(client.postgrest.rpc("my_loot_log").decodeAs<kotlinx.serialization.json.JsonArray>())
    }

    // ---------------------------------------------------------------- Gems (part 61)

    /** Accept (free teleport) or decline an alliance teleport invite (part 126). */
    suspend fun answerTeleportInvite(inviteId: String, accept: Boolean): Result<PlayerEmpire> = supabaseResult {
        act("answer_teleport_invite", buildJsonObject { put("p_invite", inviteId); put("p_accept", accept) })
    }

    /** Realm Passage (part 125): move the castle to another realm. */
    suspend fun migrateRealm(realmId: String, useItem: Boolean = false): Result<PlayerEmpire> = supabaseResult {
        act("migrate_realm", buildJsonObject { put("p_realm", realmId); put("p_pay", if (useItem) "ITEM" else "GEMS") })
    }

    /** Buy and use a Gem Shop item. [arg]: {"march_id": ...}, {"rally_id": ...} or {"x": .., "y": ..}. */
    suspend fun gemShopBuy(item: GemItem, arg: JsonObject = JsonObject(emptyMap()), honor: Boolean = false, useItem: Boolean = false): Result<Unit> = supabaseResult {
        act("gem_shop_buy", buildJsonObject { put("p_item", item.name); put("p_arg", arg); put("p_pay", if (useItem) "ITEM" else if (honor) "HONOR" else "GEMS") })
        Unit
    }

    /** Buy Gem Shop items into the bag to use later (part 128). */
    suspend fun gemShopStock(item: GemItem, count: Int): Result<Unit> = supabaseResult {
        act("gem_shop_stock", buildJsonObject { put("p_item", item.name); put("p_count", count) }); Unit
    }

    /** The daily VIP chest (VIP 7+). Returns what was inside. */
    suspend fun claimVipChest(): Result<JsonObject> = supabaseResult {
        val r = client.postgrest.rpc("claim_vip_chest").decodeAs<JsonObject>()
        runCatching { refreshOwnEmpire() }
        r
    }

    // ---------------------------------------------------------------- VIP

    /** Daily login: streak + VIP points + a day of VIP time. Returns the points gained (0 if already claimed today). */
    suspend fun vipDaily(): Result<Long> = supabaseResult {
        val r = client.postgrest.rpc("vip_daily").decodeAs<JsonObject>()
        runCatching { refreshOwnEmpire() }
        val claimed = (r["claimed"] as? kotlinx.serialization.json.JsonPrimitive)?.content == "true"
        if (claimed) (r["points"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.toLongOrNull() ?: 0L else 0L
    }

    suspend fun activateVip(days: Int, payWithGold: Boolean): Result<Unit> = supabaseResult {
        client.postgrest.rpc("activate_vip", buildJsonObject {
            put("p_days", days); put("p_pay", if (payWithGold) "GOLD" else "HOURGLASS")
        })
        runCatching { refreshOwnEmpire() }
        Unit
    }

    /** Today's VIP Store purchases, e.g. {"HOURGLASS": 2} (part 49). */
    suspend fun myVipStore(): Result<Map<String, Int>> = supabaseResult {
        val o = client.postgrest.rpc("my_vip_store").decodeAs<JsonObject>()
        o.mapValues { (it.value as? kotlinx.serialization.json.JsonPrimitive)?.content?.toIntOrNull() ?: 0 }
    }

    // ---------------------------------------------------------------- heroes (part 58)
    suspend fun tavernStatus(): Result<TavernStatus> = supabaseResult { TavernStatus.parse(client.postgrest.rpc("tavern_status").decodeAs<JsonObject>()) }

    /** Summon on a Tavern banner; returns the new status and what came out. */
    suspend fun tavernSummon(banner: Banner, count: Int): Result<Pair<TavernStatus, List<PullResult>>> = supabaseResult {
        val o = client.postgrest.rpc("tavern_summon", buildJsonObject { put("p_banner", banner.name); put("p_count", count) }).decodeAs<JsonObject>()
        runCatching { refreshOwnEmpire() }
        TavernStatus.parse(o["status"] as JsonObject) to PullResult.parseAll(o)
    }

    suspend fun myHeroes(): Result<HeroState> = supabaseResult { HeroState.parse(client.postgrest.rpc("my_heroes").decodeAs<JsonObject>()) }

    private suspend fun heroCall(name: String, params: JsonObject): HeroState {
        val o = client.postgrest.rpc(name, params).decodeAs<JsonObject>()
        runCatching { refreshOwnEmpire() }
        return HeroState.parse(o)
    }

    suspend fun ascendHero(key: String): Result<HeroState> = supabaseResult { heroCall("ascend_hero", buildJsonObject { put("p_hero", key) }) }
    suspend fun useHeroTomes(key: String, count: Int): Result<HeroState> =
        supabaseResult { heroCall("use_hero_tomes", buildJsonObject { put("p_hero", key); put("p_count", count) }) }
    suspend fun upgradeHeroSkill(key: String, skill: Int): Result<HeroState> =
        supabaseResult { heroCall("upgrade_hero_skill", buildJsonObject { put("p_hero", key); put("p_skill", skill) }) }
    suspend fun setMarchHeroes(keys: List<String>): Result<HeroState> = supabaseResult {
        heroCall("set_march_heroes", buildJsonObject { put("p_heroes", kotlinx.serialization.json.JsonArray(keys.map { kotlinx.serialization.json.JsonPrimitive(it) })) })
    }

    // ---------------------------------------------------------------- alliance help (part 56)
    suspend fun allianceHelpList(): Result<List<HelpRequest>> = supabaseResult {
        HelpRequest.parseList(client.postgrest.rpc("alliance_help_list").decodeAs<JsonArray>())
    }

    suspend fun requestAllianceHelp(kind: String): Result<Unit> = supabaseResult {
        client.postgrest.rpc("request_alliance_help", buildJsonObject { put("p_kind", kind) }); Unit
    }

    /** Helps every open request once; returns how many were helped. */
    suspend fun helpAllAllies(): Result<Int> = supabaseResult {
        val n = client.postgrest.rpc("help_all_allies").decodeAs<Int>()
        n
    }

    // ---------------------------------------------------------------- embassy & trade (part 51)
    suspend fun myEmbassy(): Result<EmbassyState> = supabaseResult {
        EmbassyState.parse(client.postgrest.rpc("my_embassy").decodeAs<JsonObject>())
    }

    suspend fun recallReinforcement(hostId: String): Result<Unit> = supabaseResult {
        act("recall_reinforcement", buildJsonObject { put("p_host", hostId) }); Unit
    }

    suspend fun dismissReinforcement(playerId: String): Result<Unit> = supabaseResult {
        act("dismiss_reinforcement", buildJsonObject { put("p_player", playerId) }); Unit
    }

    suspend fun tradeStatus(): Result<TradeStatus> = supabaseResult {
        TradeStatus.parse(client.postgrest.rpc("my_trade_status").decodeAs<JsonObject>())
    }

    suspend fun sendResources(toId: String, food: Long, timber: Long, stone: Long, gold: Long): Result<Unit> = supabaseResult {
        act("send_resources", buildJsonObject {
            put("p_to", toId); put("p_food", food); put("p_timber", timber); put("p_stone", stone); put("p_gold", gold)
        }); Unit
    }

    suspend fun buyVipItem(key: String): Result<Unit> = supabaseResult {
        act("buy_vip_item", buildJsonObject { put("p_item", key) })
        Unit
    }

    suspend fun vipFinishBuild(empire: PlayerEmpire): Result<String> = supabaseResult {
        val key = (empireFlow.value ?: empire).activeBuildKey
        val (type, n) = Plots.parse(key) ?: throw IllegalStateException("No active construction.")
        val after = act("vip_finish_build")
        "VIP finished it: ${Plots.name(key)} reached Level ${Plots.level(after, type, n)}!"
    }

    // ---------------------------------------------------------------- troops

    suspend fun startTroopTraining(empire: PlayerEmpire, type: TroopType, qty: Long, tier: Int? = null): Result<Unit> = supabaseResult {
        act(
            "start_troop_training",
            buildJsonObject {
                put("p_troop", type.name)
                put("p_qty", qty.coerceIn(1L, GameCatalog.trainBatchCap(empire, type)).toInt())
                if (tier != null) put("p_tier", tier)   // part 109: any unlocked tier
            }
        )
        Unit
    }

    /** Finish (or speed up) one building's training (part 130); null = the queue that ends first. */
    suspend fun completeTroopTraining(empire: PlayerEmpire, useSpeedup: Boolean, troop: TroopType? = null): Result<String> = supabaseResult {
        val current = empireFlow.value ?: empire
        val q = (troop?.let { current.trainQueue(it) } ?: current.trainQueues.firstOrNull())
            ?: throw IllegalStateException("No active training queue.")
        val after = act("complete_troop_training", buildJsonObject { put("p_use_speedup", useSpeedup); put("p_troop", q.troop.name) })
        val left = after.trainQueue(q.troop)
        if (left != null) "Speed-ups used: ${formatCountdown(left.endsAtMs - System.currentTimeMillis())} left."
        else "+${q.qty} ${q.troop.displayName} joined your garrison!"
    }

    /** Train and finish at once with an hourglass (or gold). */
    suspend fun quickTrain(empire: PlayerEmpire, type: TroopType, qty: Long, tier: Int? = null): Result<String> = supabaseResult {
        act("start_troop_training", buildJsonObject {
            put("p_troop", type.name)
            put("p_qty", qty.coerceIn(1L, GameCatalog.trainBatchCap(empire, type)).toInt())
            if (tier != null) put("p_tier", tier)
        })
        val after = act("complete_troop_training", buildJsonObject { put("p_use_speedup", true); put("p_troop", type.name) })
        val left = after.trainQueue(type)
        if (left != null) "Training started; speed-ups used, ${formatCountdown(left.endsAtMs - System.currentTimeMillis())} left."
        else "+$qty ${type.displayName} joined your garrison!"
    }

    // ---------------------------------------------------------------- research

    suspend fun startResearch(type: ResearchType): Result<Unit> = supabaseResult {
        act("start_research", buildJsonObject { put("p_key", type.name) })
        Unit
    }

    suspend fun completeResearch(empire: PlayerEmpire, useSpeedup: Boolean): Result<String> = supabaseResult {
        val type = ResearchType.fromRaw((empireFlow.value ?: empire).activeResearchKey)
            ?: throw IllegalStateException("No research under way.")
        val after = act("complete_research", buildJsonObject { put("p_use_speedup", useSpeedup) })
        if (after.activeResearchKey.isNotBlank()) "Speed-ups used: ${formatCountdown(after.activeResearchEndsAtMs - System.currentTimeMillis())} left."
        else "Research complete: ${type.title} Lv ${Research.level(after, type)}!"
    }

    // ---------------------------------------------------------------- daily quests & login

    suspend fun claimDailyQuest(key: String): Result<Unit> = supabaseResult {
        act("claim_daily_quest", buildJsonObject { put("p_key", key) }); Unit
    }

    suspend fun claimDailyChest(): Result<Unit> = supabaseResult { act("claim_daily_chest"); Unit }

    suspend fun myChapter(): Result<ChapterState> = supabaseResult { ChapterState.parse(client.postgrest.rpc("my_chapter").decodeAs<JsonObject>()) }
    suspend fun claimChapter(): Result<ChapterState> = supabaseResult {
        val s = ChapterState.parse(client.postgrest.rpc("claim_chapter").decodeAs<JsonObject>()); runCatching { refreshOwnEmpire() }; s
    }
    suspend fun claimChapterTask(key: String): Result<ChapterState> = supabaseResult {
        val s = ChapterState.parse(client.postgrest.rpc("claim_chapter_task", buildJsonObject { put("p_key", key) }).decodeAs<JsonObject>())
        runCatching { refreshOwnEmpire() }; s
    }
    suspend fun myGrowth(): Result<List<GrowthQuest>> = supabaseResult {
        GrowthQuest.parseList(client.postgrest.rpc("my_growth").decodeAs<kotlinx.serialization.json.JsonArray>())
    }
    suspend fun claimGrowth(track: String): Result<List<GrowthQuest>> = supabaseResult {
        val s = GrowthQuest.parseList(client.postgrest.rpc("claim_growth", buildJsonObject { put("p_track", track) }).decodeAs<kotlinx.serialization.json.JsonArray>())
        runCatching { refreshOwnEmpire() }; s
    }
    suspend fun myRise(): Result<RiseState> = supabaseResult { RiseState.parse(client.postgrest.rpc("my_rise").decodeAs<JsonObject>()) }
    suspend fun claimRise(day: Int, key: String): Result<RiseState> = supabaseResult {
        val s = RiseState.parse(client.postgrest.rpc("claim_rise", buildJsonObject { put("p_day", day); put("p_key", key) }).decodeAs<JsonObject>())
        runCatching { refreshOwnEmpire() }; s
    }

    /** Save march formation [slot] 1-5 (part 120); a null or empty [army] clears it. */
    suspend fun saveMarchFormation(slot: Int, name: String, army: Army?): Result<Unit> = supabaseResult {
        client.postgrest.rpc("save_march_formation", buildJsonObject {
            put("p_slot", slot); put("p_name", name); put("p_army", army?.toJson() ?: kotlinx.serialization.json.JsonNull)
        })
        runCatching { refreshOwnEmpire() }; Unit
    }

    /** The Event Center calendar (part 118). */
    suspend fun eventCalendar(days: Int = 14): Result<EventCalendar> = supabaseResult {
        EventCalendar.parse(client.postgrest.rpc("event_calendar", buildJsonObject { put("p_days", days) }).decodeAs<JsonObject>())
    }

    suspend fun myDuel(): Result<DuelState> = supabaseResult { DuelState.parse(client.postgrest.rpc("my_duel").decodeAs<JsonObject>()) }
    suspend fun claimDuelChest(day: Int, chest: Int): Result<DuelState> = supabaseResult {
        val s = DuelState.parse(client.postgrest.rpc("claim_duel_chest", buildJsonObject { put("p_day", day); put("p_chest", chest) }).decodeAs<JsonObject>())
        runCatching { refreshOwnEmpire() }; s
    }

    // ---------------------------------------------------------------- Arena & Expedition (part 71)
    private suspend fun arenaCall(fn: String, params: JsonObject = JsonObject(emptyMap())): ArenaState {
        val o = client.postgrest.rpc(fn, params).decodeAs<JsonObject>()
        runCatching { refreshOwnEmpire() }
        return ArenaState.parse((o["arena"] as? JsonObject) ?: o)
    }
    suspend fun myArena(): Result<ArenaState> = supabaseResult { arenaCall("my_arena") }
    suspend fun setArenaTeam(heroes: List<String>): Result<ArenaState> = supabaseResult {
        arenaCall("set_arena_team", buildJsonObject { put("p_heroes", kotlinx.serialization.json.JsonArray(heroes.map { kotlinx.serialization.json.JsonPrimitive(it) })) })
    }
    suspend fun arenaFight(rival: String): Result<Pair<String, ArenaState>> = supabaseResult {
        val o = client.postgrest.rpc("arena_fight", buildJsonObject { put("p_rival", rival) }).decodeAs<JsonObject>()
        runCatching { refreshOwnEmpire() }
        val win = (o["victory"] as? kotlinx.serialization.json.JsonPrimitive)?.content == "true"
        val d = (o["delta"] as? kotlinx.serialization.json.JsonPrimitive)?.content ?: "0"
        val who = (o["rival"] as? kotlinx.serialization.json.JsonPrimitive)?.content ?: "the rival"
        (if (win) "Victory over $who! Rating +$d." else "Defeated by $who. Rating $d.") to ArenaState.parse(o["arena"] as JsonObject)
    }
    suspend fun arenaBuyTicket(): Result<ArenaState> = supabaseResult { arenaCall("arena_buy_ticket") }
    suspend fun claimArenaReward(kind: String): Result<ArenaState> = supabaseResult { arenaCall("claim_arena_reward", buildJsonObject { put("p_kind", kind) }) }
    suspend fun arenaShop(item: String): Result<ArenaState> = supabaseResult { arenaCall("arena_shop_buy", buildJsonObject { put("p_item", item) }) }

    suspend fun myExpedition(): Result<ExpeditionState> = supabaseResult { ExpeditionState.parse(client.postgrest.rpc("my_expedition").decodeAs<JsonObject>()) }
    suspend fun expeditionFight(army: Army): Result<Pair<String, ExpeditionState>> = supabaseResult {
        val o = client.postgrest.rpc("expedition_fight", buildJsonObject { put("p_troops", army.toJson()) }).decodeAs<JsonObject>()
        val win = (o["victory"] as? kotlinx.serialization.json.JsonPrimitive)?.content == "true"
        val stage = (o["stage"] as? kotlinx.serialization.json.JsonPrimitive)?.content
        val prize = (o["prize"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.takeIf { it != "null" }
        runCatching { refreshOwnEmpire() }
        (if (win) "Stage $stage cleared!" + (prize?.let { " First clear: $it." } ?: "") else "Stage $stage held. Try a different mix.") to
            ExpeditionState.parse(o["expedition"] as JsonObject)
    }
    suspend fun claimExpeditionIdle(): Result<Pair<String, ExpeditionState>> = supabaseResult {
        val o = client.postgrest.rpc("claim_expedition_idle").decodeAs<JsonObject>()
        runCatching { refreshOwnEmpire() }
        fun v(k: String) = (o[k] as? kotlinx.serialization.json.JsonPrimitive)?.content ?: "0"
        "Idle chest: ${v("xp")} hero XP, ${v("medals")} medals, ${v("gold")} Gold." to ExpeditionState.parse(o["expedition"] as JsonObject)
    }

    suspend fun myActivity(): Result<ActivityState> = supabaseResult { ActivityState.parse(client.postgrest.rpc("my_activity").decodeAs<JsonObject>()) }

    suspend fun claimActivityChest(pts: Int): Result<ActivityState> = supabaseResult {
        val o = client.postgrest.rpc("claim_activity_chest", buildJsonObject { put("p_tier", pts) }).decodeAs<JsonObject>()
        runCatching { refreshOwnEmpire() }
        ActivityState.parse(o)
    }

    /** Bronze / Silver / Gold at 100 / 200 / 300 points, for active VIP 1+ (part 123). */
    suspend fun claimActivityExquisite(pts: Int): Result<ActivityState> = supabaseResult {
        val o = client.postgrest.rpc("claim_activity_exquisite", buildJsonObject { put("p_tier", pts) }).decodeAs<JsonObject>()
        runCatching { refreshOwnEmpire() }
        ActivityState.parse(o)
    }

    /** The weekly chest, levels 1-3 (part 123). */
    suspend fun claimActivityWeekly(level: Int): Result<ActivityState> = supabaseResult {
        val o = client.postgrest.rpc("claim_activity_weekly", buildJsonObject { put("p_level", level) }).decodeAs<JsonObject>()
        runCatching { refreshOwnEmpire() }
        ActivityState.parse(o)
    }

    suspend fun claimLoginReward(): Result<Unit> = supabaseResult { act("claim_login_reward"); Unit }

    // ---------------------------------------------------------------- hospital & wall

    suspend fun healWounded(): Result<Unit> = supabaseResult { act("heal_wounded"); Unit }

    private fun troopJson(pick: Map<String, Long>) = buildJsonObject { pick.filterValues { it > 0 }.forEach { (k, v) -> put(k, v) } }

    /** Heal the chosen wounded over time (start_heal). */
    suspend fun startHeal(pick: Map<String, Long>): Result<Unit> = supabaseResult {
        act("start_heal", buildJsonObject { put("p_troops", troopJson(pick)) }); Unit
    }

    /** Heal the chosen wounded at once for hourglasses (heal_now). */
    /** True when everyone was healed at once; false when speed-ups ran out and the rest is still healing. */
    suspend fun healNow(pick: Map<String, Long>): Result<Boolean> = supabaseResult {
        val after = act("heal_now", buildJsonObject { put("p_troops", troopJson(pick)) })
        after.healEndsAtMs <= System.currentTimeMillis()
    }

    /** Collect a finished heal, or finish it now with hourglasses. */
    suspend fun completeHeal(useSpeedup: Boolean): Result<Long> = supabaseResult {
        val n = (empireFlow.value?.healTroops ?: emptyMap()).values.sum()
        val after = act("complete_heal", buildJsonObject { put("p_use_speedup", useSpeedup) })
        if (after.healEndsAtMs > System.currentTimeMillis()) -1L else n   // -1: speed-ups used, still healing
    }

    suspend fun buildTraps(type: TrapType, qty: Long): Result<Unit> = supabaseResult {
        act("build_traps", buildJsonObject { put("p_type", type.name); put("p_qty", qty) }); Unit
    }

    /** Collect finished traps, or finish now with hourglasses (part 52). */
    /** True when the traps are done; false when speed-ups were used and they are still being built. */
    suspend fun completeTraps(useSpeedup: Boolean): Result<Boolean> = supabaseResult {
        val after = act("complete_traps", buildJsonObject { put("p_use_speedup", useSpeedup) })
        after.trapKey.isBlank()
    }

    /** Repair every broken trap in one Workshop job (part 53). */
    suspend fun repairTraps(): Result<Unit> = supabaseResult {
        act("repair_traps"); Unit
    }

    suspend fun promoteTroops(type: TroopType): Result<Unit> = supabaseResult {
        act("promote_troops", buildJsonObject { put("p_troop", type.name) }); Unit
    }

    /** Part 116: the map search's last kind and that kind's level. */
    suspend fun saveMapSearch(kind: String, level: Int): Result<Unit> = supabaseResult {
        client.postgrest.rpc("save_map_search", buildJsonObject { put("p_kind", kind); put("p_level", level) }); Unit
    }

    /** Part 109: lift [qty] troops from tier [from] to [to] for the cost difference. */
    suspend fun upgradeTroops(type: TroopType, from: Int, to: Int, qty: Long): Result<Unit> = supabaseResult {
        act("upgrade_troops", buildJsonObject {
            put("p_troop", type.name); put("p_from", from); put("p_to", to); put("p_qty", qty)
        }); Unit
    }

    suspend fun forgeGear(slot: GearSlot, grade: Int, focus: String): Result<Unit> = supabaseResult {
        act("forge_gear", buildJsonObject { put("p_slot", slot.name); put("p_grade", grade); put("p_focus", focus) }); Unit
    }

    suspend fun myGear(): Result<GearState> = supabaseResult {
        GearState.parse(client.postgrest.rpc("my_gear").decodeAs<JsonObject>())
    }

    suspend fun equipGear(id: String): Result<Unit> = supabaseResult { act("equip_gear", buildJsonObject { put("p_item", id) }); Unit }
    suspend fun unequipGear(slot: GearSlot): Result<Unit> = supabaseResult { act("unequip_gear", buildJsonObject { put("p_slot", slot.name) }); Unit }
    suspend fun dismantleGear(id: String): Result<Unit> = supabaseResult { act("dismantle_gear", buildJsonObject { put("p_item", id) }); Unit }
    suspend fun fuseMaterials(grade: Int, times: Int): Result<Unit> = supabaseResult {
        act("fuse_materials", buildJsonObject { put("p_grade", grade); put("p_times", times) }); Unit
    }

    /** VIP 5: heal [pick] and finish it with speed-ups in one go (part 74). */
    suspend fun vipQuickHeal(pick: Map<String, Long>): Result<Unit> = supabaseResult {
        act("vip_quick_heal", buildJsonObject { put("p_troops", buildJsonObject { pick.forEach { (k, v) -> put(k, v) } }) }); Unit
    }

    /** Collect a finished fusion or speed it up (part 73). */
    suspend fun completeFusion(useSpeedup: Boolean): Result<Unit> = supabaseResult {
        act("complete_fusion", buildJsonObject { put("p_use_speedup", useSpeedup) }); Unit
    }
    suspend fun savePreset(name: String): Result<Unit> = supabaseResult { act("save_preset", buildJsonObject { put("p_name", name) }); Unit }
    suspend fun applyPreset(name: String): Result<Unit> = supabaseResult { act("apply_preset", buildJsonObject { put("p_name", name) }); Unit }

    /** Spend [count] points on a talent node (part 133); the server caps it at free points and the node's max. */
    suspend fun learnTalentNode(id: String, count: Int): Result<Unit> = supabaseResult {
        act("learn_talent_node", buildJsonObject { put("p_node", id); put("p_count", count) }); Unit
    }

    suspend fun resetTalents(): Result<Unit> = supabaseResult { act("reset_talents"); Unit }

    /** Cast a Lord active skill (part 134); returns what it did (e.g. food/timber for Bumper Harvest, marches recalled). */
    suspend fun castLordSkill(id: String): Result<JsonObject> = supabaseResult {
        val o = client.postgrest.rpc("cast_lord_skill", buildJsonObject { put("p_skill", id) }).decodeAs<JsonObject>()
        runCatching { refreshOwnEmpire() }
        o
    }

    /** Fights the next Campaign stage. Returns true on a win. */
    suspend fun campaignAttack(): Result<Boolean> = supabaseResult {
        val before = empireFlow.value?.campaignStage ?: 0L
        val after = act("campaign_attack")
        after.campaignStage > before
    }

    // ---------------------------------------------------------------- weekly events

    suspend fun eventStatus(): Result<EventStatus> = supabaseResult {
        client.postgrest.rpc("event_status").decodeAs<EventStatus>()
    }

    suspend fun claimEventChest(): Result<Unit> = supabaseResult { act("claim_event_chest"); Unit }

    // ---------------------------------------------------------------- throne & royal titles

    suspend fun royalCourt(): Result<RoyalCourt> = supabaseResult {
        client.postgrest.rpc("royal_court").decodeAs<RoyalCourt>()
    }

    suspend fun grantTitle(title: RoyalTitle, name: String): Result<Unit> = supabaseResult {
        client.postgrest.rpc("grant_title", buildJsonObject { put("p_title", title.name); put("p_name", name) }); Unit
    }

    suspend fun issueDecree(kind: ServerDecree): Result<Unit> = supabaseResult {
        client.postgrest.rpc("issue_decree", buildJsonObject { put("p_kind", kind.name) }); Unit
    }

    suspend fun revokeTitle(title: RoyalTitle): Result<Unit> = supabaseResult {
        client.postgrest.rpc("revoke_title", buildJsonObject { put("p_title", title.name) }); Unit
    }

    suspend fun completeTutorial(skip: Boolean): Result<Unit> = supabaseResult {
        act("complete_tutorial", buildJsonObject { put("p_skip", skip) }); Unit
    }

    // ---------------------------------------------------------------- scouting

    /** Sends scouts (part 59: they travel at speed 450; the report arrives with them). Returns ms until they arrive. */
    suspend fun scoutCastle(targetId: String): Result<Long> = supabaseResult {
        val id = client.postgrest.rpc("scout_castle", buildJsonObject { put("p_target", targetId) }).decodeAs<String>()
        runCatching { refreshOwnEmpire() }
        val row = client.from("scout_missions").select { filter { eq("id", id) } }.decodeSingle<JsonObject>()
        ((row["arrives_at"] as? kotlinx.serialization.json.JsonPrimitive)?.content.toEpochMs() - System.currentTimeMillis()).coerceAtLeast(0L)
    }

    /** Marches, rallies and scouts heading for my castle (part 59). */
    suspend fun myIncoming(): Result<List<IncomingMarch>> = supabaseResult {
        IncomingMarch.parseList(client.postgrest.rpc("my_incoming").decodeAs<JsonArray>())
    }

    suspend fun repairWall(): Result<Unit> = supabaseResult { act("repair_wall", buildJsonObject { }); Unit }
    suspend fun reviveSanctuary(): Result<Long> = supabaseResult {
        val before = empireFlow.value?.sanctuary?.values?.sum() ?: 0L
        val after = act("revive_sanctuary", buildJsonObject { })
        before - after.sanctuary.values.sum()
    }

    /** Your newest scout reports, plus reports from lords who scouted you. */
    suspend fun scoutReports(): Result<List<ScoutReport>> = supabaseResult {
        client.from("scout_reports").select {
            order("created_at", Order.DESCENDING)
            limit(40)
        }.decodeList<ScoutReport>()
    }

    // ---------------------------------------------------------------- mail

    /** Your inbox and sent letters, newest first. */
    suspend fun mail(): Result<List<MailItem>> = supabaseResult {
        client.from("mail").select {
            order("created_at", Order.DESCENDING)
            limit(100)
        }.decodeList<MailItem>()
    }

    suspend fun sendMail(to: String, subject: String, body: String): Result<Unit> = supabaseResult {
        client.postgrest.rpc("send_mail", buildJsonObject {
            put("p_to", to.trim()); put("p_subject", subject.trim()); put("p_body", body.trim())
        }); Unit
    }

    suspend fun markMailRead(id: String): Result<Unit> = supabaseResult {
        client.postgrest.rpc("mark_mail_read", buildJsonObject { put("p_id", id) }); Unit
    }

    suspend fun deleteMail(id: String): Result<Unit> = supabaseResult {
        client.postgrest.rpc("delete_mail", buildJsonObject { put("p_id", id) }); Unit
    }

    // ---------------------------------------------------------------- lord & keep

    suspend fun renameLord(newName: String): Result<Unit> = supabaseResult {
        act("rename_lord", buildJsonObject { put("p_name", newName.trim()) })
        Unit
    }

    suspend fun setMotto(motto: String): Result<Unit> = supabaseResult {
        act("set_motto", buildJsonObject { put("p_motto", motto) })
        Unit
    }

    /**
     * Uploads a picture (already cropped and shrunk) into the lord's own folder in the "avatars"
     * bucket, makes it their avatar, then tidies away their older uploads.
     */
    suspend fun uploadAvatar(jpegBytes: ByteArray): Result<Unit> = supabaseResult {
        val uid = client.auth.currentUserOrNull()?.id ?: error("Not signed in")
        val bucket = client.storage.from("avatars")
        val name = "avatar-${System.currentTimeMillis()}.jpg"
        val path = "$uid/$name"
        bucket.upload(path, jpegBytes) {
            upsert = true
            contentType = ContentType.Image.JPEG
        }
        act("set_avatar", buildJsonObject {
            put("p_avatar", "custom")
            put("p_url", bucket.publicUrl(path))
        })
        runCatching {
            val old = bucket.list(uid).map { it.name }.filter { it != name }
            if (old.isNotEmpty()) bucket.delete(old.map { "$uid/$it" })
        }
        Unit
    }

    suspend fun setAvatar(avatar: String): Result<Unit> = supabaseResult {
        act("set_avatar", buildJsonObject { put("p_avatar", avatar) })
        Unit
    }

    suspend fun activatePeaceShield(empire: PlayerEmpire): Result<Unit> = activateShield(8)

    /** Buy a Peace Shield of 8, 24 or 72 hours; it stacks on top of the current one (part 48). */
    suspend fun activateShield(hours: Int): Result<Unit> = supabaseResult {
        act("activate_shield", buildJsonObject { put("p_hours", hours) })
        Unit
    }

    suspend fun relocateKingdom(empire: PlayerEmpire, newX: Long, newY: Long): Result<Unit> = supabaseResult {
        act(
            "relocate_kingdom",
            buildJsonObject {
                put("p_x", (newX.coerceIn(0L, 99L) * SERVER_MAP_SCALE).toInt())
                put("p_y", (newY.coerceIn(0L, 99L) * SERVER_MAP_SCALE).toInt())
            }
        )
        Unit
    }

    private companion object {
        const val TAG = "EmpireRepository"
    }
}

/** Columns of other players anyone may read (supabase/33_lock_player_data.sql). Troops and resources stay private. */
val PUBLIC_PLAYER_COLUMNS = listOf(
    "id", "username", "home_realm_id", "pos_x", "pos_y", "keep_level", "power", "honor", "shield_until",
    "alliance_id", "alliance_role", "alliance_rank", "alliance_joined_at", "active_visit_realm_id", "visit_expires_at",
    "created_at", "is_bot", "avatar", "avatar_url", "motto", "last_seen_at", "campaign_stage"
)
