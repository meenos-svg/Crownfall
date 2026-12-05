package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.NetErrors
import com.example.data.Alliance
import com.example.data.MailItem
import com.example.data.ResearchType
import com.example.data.AllianceInvite
import com.example.data.AllianceMessage
import com.example.data.AllianceRally
import com.example.data.AllianceRepository
import com.example.data.BattleLog
import com.example.data.BuildingType
import com.example.data.EmpireRepository
import com.example.data.PlayerEmpire
import com.example.data.RealmKingdom
import com.example.data.ResourceAidRequest
import com.example.data.ResourceCost
import com.example.data.ResourceType
import com.example.data.TroopType
import com.example.data.UiState
import com.example.data.WorldMarch
import com.example.data.Stronghold
import com.example.data.StrongholdRepository
import com.example.data.AlliancePact
import com.example.data.ExpeditionRepository
import com.example.data.LordProfile
import com.example.data.ProfileRepository
import com.example.data.Landmark
import com.example.data.LandmarkRepository
import com.example.data.Army
import com.example.data.AllianceApplication
import com.example.data.AllianceHubRepository
import com.example.data.AllianceMemberInfo
import com.example.data.AllianceOverview
import com.example.data.LeaderboardAlliance
import com.example.data.Dragon
import com.example.data.DragonBoard
import com.example.data.DragonRepository
import com.example.data.ScoutReport
import com.example.data.Realm
import com.example.data.VisitorCamp
import com.example.data.MarchStillMarching
import com.example.data.WorldWarRepository
import com.example.data.formatCompact
import com.example.data.unwrapFirestoreError
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class CrownfallViewModel(
    private val empireRepository: EmpireRepository,
    private val worldWarRepository: WorldWarRepository,
    private val allianceRepository: AllianceRepository,
    val currentUserId: String,
    initialDisplayName: String?,
    private val strongholdRepository: StrongholdRepository = StrongholdRepository(),
    private val expeditionRepository: ExpeditionRepository = ExpeditionRepository(),
    private val landmarkRepository: LandmarkRepository = LandmarkRepository(),
    private val dragonRepository: DragonRepository = DragonRepository(),
    private val wyrmRepository: com.example.data.WyrmRepository = com.example.data.WyrmRepository(),
    private val spawnRepository: com.example.data.SpawnRepository = com.example.data.SpawnRepository(),
    private val profileRepository: ProfileRepository = ProfileRepository(),
    private val allianceHub: AllianceHubRepository = AllianceHubRepository()
) : ViewModel() {

    private val _nowEpochMs = MutableStateFlow(System.currentTimeMillis())
    val nowEpochMs: StateFlow<Long> = _nowEpochMs.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _perResourceLastHarvestMs = MutableStateFlow<Map<ResourceType, Long>>(emptyMap())
    val perResourceLastHarvestMs: StateFlow<Map<ResourceType, Long>> = _perResourceLastHarvestMs.asStateFlow()

    private var completingBuild = false
    private var completingBuild2 = false
    private var completingTrain = false
    private var completingTraps = false
    private var completingHeal = false
    private var completingResearch = false
    private val resolvingMarchIds = mutableSetOf<String>()

    val empireState: StateFlow<UiState<PlayerEmpire>> = empireRepository.observeEmpire(currentUserId)
        .map { empire ->
            if (empire == null) UiState.Loading else UiState.Success(empire)
        }
        .catch { error ->
            val root = unwrapFirestoreError(error)
            Log.w(TAG, "Error observing empire", root)
            emit(UiState.Error(root.message ?: "Failed to load Citadel state"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    val realmKingdoms: StateFlow<List<RealmKingdom>> = empireRepository.observeRealmKingdoms()
        .catch { error ->
            val root = unwrapFirestoreError(error)
            Log.w(TAG, "Error observing kingdoms", root)
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    val activeMarches: StateFlow<List<WorldMarch>> = worldWarRepository.observeActiveMarches()
        .catch { error ->
            val root = unwrapFirestoreError(error)
            Log.w(TAG, "Error observing marches", root)
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    val battleLogs: StateFlow<List<BattleLog>> = worldWarRepository.observeBattleLogs()
        .catch { error ->
            val root = unwrapFirestoreError(error)
            Log.w(TAG, "Error observing battleLogs", root)
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    val alliances: StateFlow<List<Alliance>> = allianceRepository.observeAlliances()
        .catch { error ->
            val root = unwrapFirestoreError(error)
            Log.w(TAG, "Error observing alliances", root)
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    val myInvites: StateFlow<List<AllianceInvite>> = allianceRepository.observeMyInvites(currentUserId)
        .catch { error ->
            val root = unwrapFirestoreError(error)
            Log.w(TAG, "Error observing invites", root)
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    val currentAlliance: StateFlow<Alliance?> = combine(empireState, alliances) { empState, all ->
        val emp = (empState as? UiState.Success)?.data ?: return@combine null
        if (emp.allianceId.isBlank()) return@combine null
        all.firstOrNull { it.id == emp.allianceId && currentUserId in it.memberUids }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

    private val verifiedAllianceId = currentAlliance
        .map { it?.id.orEmpty() }
        .distinctUntilChanged()

    val allianceOverview: StateFlow<AllianceOverview?> = verifiedAllianceId
        .flatMapLatest { aid ->
            if (aid.isBlank()) flowOf(null)
            else allianceHub.observeOverview(aid).catch { Log.w(TAG, "overview failed", it); emit(null) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

    val allianceMembers: StateFlow<List<AllianceMemberInfo>> = verifiedAllianceId
        .flatMapLatest { aid ->
            if (aid.isBlank()) flowOf(emptyList())
            else allianceHub.observeMembers(aid).catch { Log.w(TAG, "members failed", it); emit(emptyList()) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    /** Join requests waiting on your alliance. */
    val allianceApplications: StateFlow<List<AllianceApplication>> = verifiedAllianceId
        .flatMapLatest { aid ->
            if (aid.isBlank()) flowOf(emptyList())
            else allianceHub.observeApplications(aid).catch { Log.w(TAG, "applications failed", it); emit(emptyList()) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    /** Your own waiting requests (when you're not in an alliance). */
    val myApplications: StateFlow<List<AllianceApplication>> = verifiedAllianceId
        .flatMapLatest { aid ->
            if (aid.isNotBlank()) flowOf(emptyList())
            else allianceHub.observeMyApplications(currentUserId).catch { Log.w(TAG, "my applications failed", it); emit(emptyList()) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    suspend fun loadLeaderboard(realmId: String?): List<LeaderboardAlliance> =
        allianceHub.leaderboard(realmId).onFailure { postMessage(it.localizedMessage ?: "Couldn't load rankings.") }
            .getOrDefault(emptyList())

    fun updateAllianceSettings(name: String, tag: String, motto: String, crest: String, openJoin: Boolean, minPower: Long) = runAction {
        allianceHub.updateAlliance(name, tag, motto, crest, openJoin, minPower)
            .onSuccess { postMessage("Alliance settings saved.") }
            .onFailure { postMessage(it.localizedMessage ?: "Couldn't save settings.") }
    }

    fun setAllianceAnnouncement(text: String) = runAction {
        allianceHub.setAnnouncement(text)
            .onSuccess { postMessage(if (text.isBlank()) "Announcement removed." else "Announcement pinned.") }
            .onFailure { postMessage(it.localizedMessage ?: "Couldn't pin the announcement.") }
    }

    fun setMemberRank(playerId: String, rank: Int) = runAction {
        allianceHub.setMemberRank(playerId, rank)
            .onSuccess { postMessage("Rank set to R$rank.") }
            .onFailure { postMessage(it.localizedMessage ?: "Couldn't change rank.") }
    }

    fun applyToAlliance(alliance: Alliance, message: String) = runAction {
        allianceHub.apply(alliance.id, message)
            .onSuccess { postMessage("Request sent to [${alliance.tag}]. Their officers will answer.") }
            .onFailure { postMessage(it.localizedMessage ?: "Couldn't send the request.") }
    }

    fun cancelApplication(application: AllianceApplication) = runAction {
        allianceHub.cancelApplication(application.id)
            .onSuccess { postMessage("Request withdrawn.") }
            .onFailure { postMessage(it.localizedMessage ?: "Couldn't withdraw.") }
    }

    fun respondApplication(application: AllianceApplication, accept: Boolean) = runAction {
        allianceHub.respond(application.id, accept)
            .onSuccess {
                val who = application.players?.username ?: "The lord"
                postMessage(if (accept) "$who has joined the alliance!" else "Request declined.")
            }
            .onFailure { postMessage(it.localizedMessage ?: "Couldn't answer the request.") }
    }

    val allianceMessages: StateFlow<List<AllianceMessage>> = verifiedAllianceId
        .flatMapLatest { aid ->
            if (aid.isBlank()) flowOf(emptyList())
            else allianceRepository.observeMessages(aid, currentUserId)
                .catch { error ->
                    val root = unwrapFirestoreError(error)
                    Log.w(TAG, "Error observing alliance messages", root)
                    emit(emptyList())
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    val allianceRallies: StateFlow<List<AllianceRally>> = verifiedAllianceId
        .flatMapLatest { aid ->
            if (aid.isBlank()) flowOf(emptyList())
            else allianceRepository.observeRallies(aid, currentUserId)
                .catch { error ->
                    val root = unwrapFirestoreError(error)
                    Log.w(TAG, "Error observing rallies", root)
                    emit(emptyList())
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    // ------------------------------------------------------------------ realms & expeditions

    val realms: StateFlow<List<Realm>> = expeditionRepository.observeRealms()
        .catch { error ->
            Log.w(TAG, "Error observing realms", error)
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    val camps: StateFlow<List<VisitorCamp>> = expeditionRepository.observeCamps()
        .catch { error ->
            Log.w(TAG, "Error observing camps", error)
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    val myCamp: StateFlow<VisitorCamp?> = camps
        .map { list -> list.firstOrNull { it.ownerUid == currentUserId } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

    /** The realm the map is showing; null means your home realm. */
    private val _viewedRealmId = MutableStateFlow<String?>(null)
    val viewedRealmId: StateFlow<String?> = _viewedRealmId.asStateFlow()

    fun selectRealm(realmId: String) {
        val home = (empireState.value as? UiState.Success)?.data?.homeRealmId
        val target = realmId.takeIf { it != home }
        _viewedRealmId.value = target
        empireRepository.setViewedRealm(target)
    }

    private fun isVisiting(): Boolean {
        val home = (empireState.value as? UiState.Success)?.data?.homeRealmId ?: return false
        val viewed = _viewedRealmId.value ?: return false
        return viewed != home
    }

    /**
     * What the map works with: at home, your empire; abroad, your camp's troops and position
     * (no troops if you have no camp there yet).
     */
    val mapEmpire: StateFlow<PlayerEmpire?> = combine(empireState, _viewedRealmId, myCamp) { state, viewed, camp ->
        val emp = (state as? UiState.Success)?.data ?: return@combine null
        if (viewed == null || viewed == emp.homeRealmId) return@combine emp
        val here = camp?.takeIf { it.realmId == viewed }
        val ready = here?.status == "CAMPED"
        emp.copy(
            infantry = if (ready) here!!.infantry else 0L,
            cavalry = if (ready) here!!.cavalry else 0L,
            archers = if (ready) here!!.archers else 0L,
            siege = if (ready) here!!.siege else 0L,
            pikemen = if (ready) here!!.pikemen else 0L,
            mages = if (ready) here!!.mages else 0L,
            coordX = here?.coordX ?: 150L,
            coordY = here?.coordY ?: 150L
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

    fun sendExpedition(x: Long, y: Long, army: Army) {
        val realm = _viewedRealmId.value ?: return
        runAction {
            expeditionRepository.sendExpedition(realm, x, y, army)
                .onSuccess { postMessage("Expedition marching through the Waygate!") }
                .onFailure { postMessage(it.localizedMessage ?: "Could not send the expedition.") }
        }
    }

    fun recallCamp() {
        runAction {
            expeditionRepository.recallCamp()
                .onSuccess { postMessage("Camp packed up. Your troops are heading home.") }
                .onFailure { postMessage(it.localizedMessage ?: "Could not recall the camp.") }
        }
    }

    val landmarks: StateFlow<List<Landmark>> = landmarkRepository.observeLandmarks()
        .catch { error ->
            Log.w(TAG, "Error observing landmarks", error)
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    fun attackLandmark(landmark: Landmark, army: Army) {
        if (currentAlliance.value == null) {
            postMessage("Join an alliance to capture and hold landmarks.")
            return
        }
        dispatchMarch("RAID", "LANDMARK", landmark.id, landmark.name, landmark.coordX, landmark.coordY, army)
    }

    fun reinforceLandmark(landmark: Landmark, army: Army) {
        dispatchMarch("REINFORCE", "LANDMARK", landmark.id, landmark.name, landmark.coordX, landmark.coordY, army)
    }

    /** Monsters, rally bosses and resource tiles of the realm on screen (part 57). */
    val spawns: StateFlow<List<com.example.data.WorldSpawn>> =
        combine(_viewedRealmId, empireState) { viewed, state -> viewed ?: (state as? UiState.Success)?.data?.homeRealmId }
            .distinctUntilChanged()
            .flatMapLatest { realm -> if (realm.isNullOrBlank()) flowOf(emptyList()) else spawnRepository.observeSpawns(realm) }
            .catch { error -> Log.w(TAG, "Error observing spawns", error); emit(emptyList()) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    /** Alliance banners of the realm on screen (part 67). */
    val banners: StateFlow<List<com.example.data.TurfBanner>> =
        combine(_viewedRealmId, empireState) { viewed, state -> viewed ?: (state as? UiState.Success)?.data?.homeRealmId }
            .distinctUntilChanged()
            .flatMapLatest { realm -> if (realm.isNullOrBlank()) flowOf(emptyList()) else spawnRepository.observeBanners(realm) }
            .catch { error -> Log.w(TAG, "Error observing banners", error); emit(emptyList()) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    fun plantBanner(x: Long, y: Long) {
        runAction {
            spawnRepository.plantBanner(x, y)
                .onSuccess { postMessage("Banner planted at ($x, $y): the land around it is your alliance's.") }
                .onFailure { postMessage(it.localizedMessage ?: "Couldn't plant the banner.") }
        }
    }

    fun buildAllianceMine(x: Long, y: Long, resource: String) {
        runAction {
            spawnRepository.buildMine(x, y, resource)
                .onSuccess { postMessage("The Alliance Mine stands at ($x, $y).") }
                .onFailure { postMessage(it.localizedMessage ?: "Couldn't build the mine.") }
        }
    }

    val hunting: StateFlow<com.example.data.HuntingState> = spawnRepository.observeHunting()
        .catch { emit(com.example.data.HuntingState()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), com.example.data.HuntingState())

    fun openAllianceChests() {
        runAction {
            spawnRepository.openChests()
                .onSuccess { n -> postMessage(if (n > 0) "Opened $n alliance chest${if (n == 1L) "" else "s"}!" else "No chests waiting.") }
                .onFailure { postMessage(it.localizedMessage ?: "Could not open the chests.") }
        }
    }

    /** Rally on a rally boss with a 5- or 10-minute muster. */
    fun rallyBoss(spawn: com.example.data.WorldSpawn, tenMinutes: Boolean) {
        launchAllianceRally("BOSS", spawn.id, spawn.name, spawn.posX / com.example.data.SERVER_MAP_SCALE, spawn.posY / com.example.data.SERVER_MAP_SCALE,
            spawn.power, waitSeconds = if (tenMinutes) 600 else 300)
    }

    val dragons: StateFlow<List<Dragon>> = dragonRepository.observeDragons()
        .catch { error ->
            Log.w(TAG, "Error observing dragons", error)
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    fun strikeDragon(dragon: Dragon, army: Army) {
        dispatchMarch("RAID", "DRAGON", dragon.id, dragon.name, dragon.coordX, dragon.coordY, army)
    }

    fun rallyDragon(dragon: Dragon) {
        launchAllianceRally("DRAGON", dragon.id, dragon.name, dragon.coordX, dragon.coordY, dragon.hp)
    }

    // ---------------------------------------------------------------- the Ancient Wyrm (parts 114-116)
    val wyrm: StateFlow<com.example.data.WyrmState?> = wyrmRepository.observe()
        .catch { error -> Log.w(TAG, "Error observing the Wyrm", error); emit(null) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

    private val _wyrmShop = MutableStateFlow<com.example.data.WyrmShop?>(null)
    val wyrmShop: StateFlow<com.example.data.WyrmShop?> = _wyrmShop

    fun strikeWyrm(w: com.example.data.WyrmInfo, army: Army) {
        dispatchMarch("RAID", "WYRM", w.id, w.name, w.coordX, w.coordY, army)
    }

    fun rallyWyrm(w: com.example.data.WyrmInfo) {
        launchAllianceRally("WYRM", w.id, w.name, w.coordX, w.coordY, w.hp)
    }

    /** Part 116: remember the map search's kind and level on the server (quietly). */
    fun rememberMapSearch(kind: String, level: Int) {
        viewModelScope.launch { empireRepository.saveMapSearch(kind, level).onFailure { Log.w(TAG, "Saving the map search failed", it) } }
    }

    fun loadWyrmShop() {
        viewModelScope.launch {
            wyrmRepository.shop().onSuccess { _wyrmShop.value = it }.onFailure { Log.w(TAG, "Wyrm shop failed", it) }
        }
    }

    fun buyWyrmItem(key: String, qty: Int = 1) {
        runAction {
            wyrmRepository.buy(key, qty)
                .onSuccess { _wyrmShop.value = it; postMessage("Bought from the Wyrm shop!") }
                .onFailure { postMessage(it.localizedMessage ?: "Could not buy that.") }
        }
    }

    fun setCosmetics(title: String?, frame: String?) {
        runAction {
            wyrmRepository.setCosmetics(title, frame)
                .onSuccess { loadWyrmShop(); postMessage("Looking sharp!") }
                .onFailure { postMessage(it.localizedMessage ?: "Could not change that.") }
        }
    }

    suspend fun loadDragonBoard(dragonId: String): DragonBoard? =
        dragonRepository.board(dragonId).onFailure { Log.w(TAG, "Dragon board failed", it) }.getOrNull()

    fun withdrawLandmarkGarrison(landmark: Landmark) {
        runAction {
            landmarkRepository.withdraw(landmark)
                .onSuccess { postMessage("Your garrison left ${landmark.name} with its share of the riches.") }
                .onFailure { postMessage(it.localizedMessage ?: "Could not withdraw troops.") }
        }
    }

    val strongholds: StateFlow<List<Stronghold>> = strongholdRepository.observeStrongholds()
        .catch { error ->
            Log.w(TAG, "Error observing strongholds", error)
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    val alliancePacts: StateFlow<List<AlliancePact>> = verifiedAllianceId
        .flatMapLatest { aid ->
            if (aid.isBlank()) flowOf(emptyList())
            else strongholdRepository.observePacts(aid)
                .catch { error ->
                    Log.w(TAG, "Error observing pacts", error)
                    emit(emptyList())
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    val allianceAidRequests: StateFlow<List<ResourceAidRequest>> = verifiedAllianceId
        .flatMapLatest { aid ->
            if (aid.isBlank()) flowOf(emptyList())
            else allianceRepository.observeAidRequests(aid, currentUserId)
                .catch { error ->
                    val root = unwrapFirestoreError(error)
                    Log.w(TAG, "Error observing aidRequests", root)
                    emit(emptyList())
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    init {
        viewModelScope.launch {
            val initResult = empireRepository.ensureEmpireInitialized(initialDisplayName)
            initResult.onFailure {
                postMessage(it.localizedMessage ?: "Failed to initialize empire.")
            }
            // Daily VIP login (streak points + a day of VIP time)
            if (initResult.isSuccess) {
                empireRepository.vipDaily()
                    .onSuccess { pts -> if (pts > 0) postMessage("Daily login: +$pts VIP points and a day of VIP!") }
                    .onFailure { Log.w(TAG, "VIP daily failed", it) }
            }
        }
        startGameLoopTicker()
        startMailPoll()
    }

    /** Checks for new letters and reports every 2 minutes so the Mail badge stays fresh. */
    private fun startMailPoll() {
        viewModelScope.launch {
            delay(3_000)
            while (isActive) {
                loadMail(); loadScoutReports()
                delay(120_000)
            }
        }
    }

    private fun startGameLoopTicker() {
        viewModelScope.launch {
            while (isActive) {
                val now = System.currentTimeMillis()
                _nowEpochMs.value = now
                checkExpiredTimers(now)
                delay(1000L)
            }
        }
    }

    private fun checkExpiredTimers(now: Long) {
        val emp = (empireState.value as? UiState.Success)?.data ?: return

        if (emp.activeBuildKey.isNotBlank() && emp.activeBuildEndsAtMs in 1..now && !completingBuild) {
            completingBuild = true
            viewModelScope.launch {
                try {
                    empireRepository.completeBuildingUpgrade(emp, useSpeedup = false)
                        .onSuccess { postMessage(it) }
                } finally {
                    completingBuild = false
                }
            }
        }

        if (emp.build2Key.isNotBlank() && emp.build2EndsAtMs in 1..now && !completingBuild2) {
            completingBuild2 = true
            viewModelScope.launch {
                try {
                    empireRepository.completeBuild2(emp, useSpeedup = false).onSuccess { postMessage(it) }
                } finally {
                    completingBuild2 = false
                }
            }
        }

        if (emp.activeResearchKey.isNotBlank() && emp.activeResearchEndsAtMs in 1..now && !completingResearch) {
            completingResearch = true
            viewModelScope.launch {
                try {
                    empireRepository.completeResearch(emp, useSpeedup = false).onSuccess { postMessage(it) }
                } finally {
                    completingResearch = false
                }
            }
        }

        val doneTrain = emp.trainQueues.firstOrNull { it.endsAtMs in 1..now }   // part 130: each building on its own
        if (doneTrain != null && !completingTrain) {
            completingTrain = true
            viewModelScope.launch {
                try {
                    empireRepository.completeTroopTraining(emp, useSpeedup = false, troop = doneTrain.troop)
                        .onSuccess { postMessage(it) }
                } finally {
                    completingTrain = false
                }
            }
        }

        if (emp.trapKey.isNotBlank() && emp.trapEndsAtMs in 1..now && !completingTraps) {
            completingTraps = true
            viewModelScope.launch {
                try {
                    empireRepository.completeTraps(useSpeedup = false)
                        .onSuccess { postMessage(if (emp.trapKey == "REPAIR") "${emp.trapQty} repaired traps are back on the wall!" else "${emp.trapQty} ${com.example.data.TrapType.fromRaw(emp.trapKey)?.title ?: "traps"} are on the wall!") }
                } finally {
                    completingTraps = false
                }
            }
        }

        if (emp.healEndsAtMs in 1..now && emp.healTroops.values.any { it > 0 } && !completingHeal) {
            completingHeal = true
            viewModelScope.launch {
                try {
                    empireRepository.completeHeal(useSpeedup = false)
                        .onSuccess { postMessage("${formatCompact(it)} troops are healed and back in your army!") }
                } finally {
                    completingHeal = false
                }
            }
        }

        val arrivedMarches = activeMarches.value.filter {
            it.ownerUid == currentUserId && it.status == "MARCHING" &&
                it.marchType != "RALLY" && it.arrivesAtEpochMs <= now
        }
        arrivedMarches.forEach { march ->
            if (resolvingMarchIds.add(march.id)) {
                viewModelScope.launch {
                    val targetKingdom = realmKingdoms.value.firstOrNull { it.ownerUid == march.targetId }
                    worldWarRepository.resolveMarch(emp, currentAlliance.value, march, targetKingdom)
                        .onSuccess { log ->
                            val tag = if (log.battleType == "GATHER") "Expedition complete"
                            else if (log.victory) "VICTORY at ${log.defenderName}"
                            else "DEFEAT at ${log.defenderName}"
                            postMessage("$tag! +${formatCompact(log.lootFood)}F +${formatCompact(log.lootGold)}G")
                        }
                        .onFailure { err ->
                            if (err.cause is MarchStillMarching) {
                                delay(2_000L)
                                resolvingMarchIds.remove(march.id)
                            } else if (NetErrors.isConnectionProblem(err.localizedMessage ?: err.cause?.localizedMessage)) {
                                // a dropped request: try this march again shortly, quietly (part 104)
                                delay(5_000L)
                                resolvingMarchIds.remove(march.id)
                            } else {
                                postMessage(err.localizedMessage ?: "March report unavailable.")
                            }
                        }
                }
            }
        }
    }

    fun clearSnackbar() {
        _snackbarMessage.value = null
    }

    private var lastNetNoticeMs = 0L

    /**
     * Shows a message. Connection failures (no internet, DNS, timeouts) never show their raw HTTP text: players get one
     * plain line, at most once every 30 seconds, since the game retries on its own (part 104).
     */
    private fun postMessage(msg: String) {
        if (NetErrors.isConnectionProblem(msg)) {
            val now = System.currentTimeMillis()
            if (now - lastNetNoticeMs < 30_000L) return
            lastNetNoticeMs = now
            _snackbarMessage.value = NetErrors.FRIENDLY
            return
        }
        _snackbarMessage.value = NetErrors.clean(msg)
    }

    private fun currentEmpireOrWarn(): PlayerEmpire? {
        val emp = (empireState.value as? UiState.Success)?.data
        if (emp == null) postMessage("Still syncing Citadel records…")
        return emp
    }

    fun collectTribute(onHarvested: (ResourceCost) -> Unit = {}) {
        val emp = currentEmpireOrWarn() ?: return
        runAction {
            val now = System.currentTimeMillis()
            empireRepository.collectResources(emp, currentAlliance.value, _perResourceLastHarvestMs.value)
                .onSuccess { gain ->
                    _perResourceLastHarvestMs.value = ResourceType.entries.associateWith { now }
                    onHarvested(gain)
                    postMessage(
                        "Tribute collected: +${formatCompact(gain.food)} Food, +${formatCompact(gain.timber)} Timber, +${formatCompact(gain.stone)} Stone, +${formatCompact(gain.gold)} Gold"
                    )
                }
                .onFailure { postMessage(it.localizedMessage ?: "Unable to collect tribute.") }
        }
    }

    fun collectSingleResource(resourceType: ResourceType, onHarvested: (Long) -> Unit = {}) {
        val emp = currentEmpireOrWarn() ?: return
        runAction {
            val now = System.currentTimeMillis()
            empireRepository.collectSingleResource(emp, currentAlliance.value, resourceType, _perResourceLastHarvestMs.value)
                .onSuccess { amount ->
                    _perResourceLastHarvestMs.value = _perResourceLastHarvestMs.value + (resourceType to now)
                    onHarvested(amount)
                }
                .onFailure { postMessage(it.localizedMessage ?: "Unable to collect ${resourceType.displayName}.") }
        }
    }

    /** Build or upgrade plot [n] (2-4) of [type], opening bag crates for what's missing (part 75). */
    fun upgradePlot(type: BuildingType, n: Int) {
        val emp = currentEmpireOrWarn() ?: return
        val key = com.example.data.Plots.key(type, n)
        val lv = com.example.data.Plots.level(emp, type, n)
        val cost = com.example.data.GameCatalog.upgradeCost(type, lv)
        runAction {
            if (com.example.data.Bag.canUnpackFor(emp, cost)) {
                val opened = empireRepository.unpackFor(cost)
                if (opened.isFailure) { postMessage(opened.exceptionOrNull()?.localizedMessage ?: "Couldn't open the crates."); return@runAction }
            }
            empireRepository.startPlotUpgrade(key)
                .onSuccess { postMessage(if (lv == 0L) "Construction begun on ${com.example.data.Plots.name(key)}!" else "Upgrading ${com.example.data.Plots.name(key)} to Lv ${lv + 1}!") }
                .onFailure { postMessage(it.localizedMessage ?: "Upgrade failed.") }
        }
    }

    fun upgradeBuilding(type: BuildingType) {
        val emp = currentEmpireOrWarn() ?: return
        runAction {
            empireRepository.startBuildingUpgrade(emp, type)
                .onSuccess { postMessage("Construction begun on ${type.displayName}!") }
                .onFailure { postMessage(it.localizedMessage ?: "Upgrade failed.") }
        }
    }

    fun speedupBuilding() {
        val emp = currentEmpireOrWarn() ?: return
        if (com.example.data.Vip.canFreeFinish(emp, System.currentTimeMillis())) {
            // 5 minutes (+VIP) or less left: the server finishes it free (part 56)
            runAction {
                empireRepository.completeBuildingUpgrade(emp, useSpeedup = false)
                    .onSuccess { postMessage(it) }
                    .onFailure { postMessage(it.localizedMessage ?: "Free finish failed.") }
            }
            return
        }
        runAction {
            empireRepository.completeBuildingUpgrade(emp, useSpeedup = true)
                .onSuccess { postMessage(it) }
                .onFailure { postMessage(it.localizedMessage ?: "Speedup failed.") }
        }
    }

    /** The 2nd construction queue: free finish inside the window, otherwise speed-ups. */
    fun speedupBuild2() {
        val emp = currentEmpireOrWarn() ?: return
        val now = System.currentTimeMillis()
        val free = emp.build2EndsAtMs - now <= com.example.data.Vip.freeFinishMs(emp, now)
        runAction {
            empireRepository.completeBuild2(emp, useSpeedup = !free)
                .onSuccess { postMessage(it) }
                .onFailure { postMessage(it.localizedMessage ?: "Speedup failed.") }
        }
    }

    private val _upkeep = MutableStateFlow<Double?>(null)
    val upkeep: StateFlow<Double?> = _upkeep
    fun loadUpkeep() { viewModelScope.launch { empireRepository.myUpkeep().onSuccess { _upkeep.value = it } } }

    // Loot (part 138): "Possible drops" by "SOURCE:level", and the Loot Log.
    private val _lootPreview = MutableStateFlow<Map<String, List<com.example.data.LootChance>>>(emptyMap())
    val lootPreview: StateFlow<Map<String, List<com.example.data.LootChance>>> = _lootPreview
    fun loadLootPreview(source: String, level: Int) {
        viewModelScope.launch {
            empireRepository.lootPreview(source, level).onSuccess { list -> _lootPreview.value = _lootPreview.value + ("$source:$level" to list) }
        }
    }
    private val _lootLog = MutableStateFlow<List<com.example.data.LootLogEntry>?>(null)
    val lootLog: StateFlow<List<com.example.data.LootLogEntry>?> = _lootLog
    fun loadLootLog() { viewModelScope.launch { empireRepository.myLootLog().onSuccess { _lootLog.value = it } } }

    fun openCrates(res: String, size: Long, count: Int?) {
        runAction {
            empireRepository.openCrates(res, size, count)
                .onSuccess { postMessage("Crate${if (count == 1) "" else "s"} opened.") }
                .onFailure { postMessage(it.localizedMessage ?: "Couldn't open that.") }
        }
    }

    /** Auto-unpack: open the missing crates, then start the upgrade. */
    fun unpackAndUpgrade(type: BuildingType) {
        val emp = currentEmpireOrWarn() ?: return
        val cost = com.example.data.GameCatalog.upgradeCost(type, emp.buildingLevel(type))
        runAction {
            empireRepository.unpackFor(cost)
                .onSuccess {
                    empireRepository.startBuildingUpgrade(emp, type)
                        .onSuccess { postMessage("Crates opened. Construction begun on ${type.displayName}!") }
                        .onFailure { postMessage(it.localizedMessage ?: "Upgrade failed.") }
                }
                .onFailure { postMessage(it.localizedMessage ?: "Couldn't open the crates.") }
        }
    }

    // ---------------------------------------------------------------- Alliance tech (part 117)
    private val _allianceTech = MutableStateFlow<com.example.data.AllianceTechState?>(null)
    val allianceTech: StateFlow<com.example.data.AllianceTechState?> = _allianceTech
    fun loadAllianceTech() { viewModelScope.launch { empireRepository.allianceTech().onSuccess { _allianceTech.value = it } } }

    /** The last donation's result, for the crit pop-up. */
    private val _lastDonation = MutableStateFlow<com.example.data.DonationResult?>(null)
    val lastDonation: StateFlow<com.example.data.DonationResult?> = _lastDonation
    private var donating = false

    /** Donate without the busy overlay so taps can follow each other quickly. */
    fun donateAllianceTech(node: String, card: Int) {
        if (donating) return
        donating = true
        viewModelScope.launch {
            empireRepository.donateAllianceTech(node, card)
                .onSuccess { _lastDonation.value = it }
                .onFailure { postMessage(it.localizedMessage ?: "Couldn't donate.") }
            empireRepository.allianceTech().onSuccess { _allianceTech.value = it }
            donating = false
        }
    }

    fun startAllianceTechResearch(node: String) {
        runAction {
            empireRepository.startAllianceTechResearch(node)
                .onSuccess { _allianceTech.value = it; postMessage("${com.example.data.AllianceTechConfig.byId[node]?.title ?: "Tech"}: research started.") }
                .onFailure { postMessage(it.localizedMessage ?: "Couldn't start the research.") }
        }
    }

    fun setAllianceTechRecommended(node: String?) {
        runAction {
            empireRepository.setAllianceTechRecommended(node)
                .onSuccess { loadAllianceTech(); postMessage(if (node == null) "Recommendation cleared." else "Recommended for donations.") }
                .onFailure { postMessage(it.localizedMessage ?: "Couldn't recommend that.") }
        }
    }

    fun clearDonationCooldown() {
        runAction {
            empireRepository.clearDonationCooldown()
                .onSuccess { postMessage("Cooldown cleared for 💎$it."); loadAllianceTech() }
                .onFailure { postMessage(it.localizedMessage ?: "Couldn't clear the cooldown.") }
        }
    }

    private val _techRankings = MutableStateFlow<List<com.example.data.DonorRank>>(emptyList())
    val techRankings: StateFlow<List<com.example.data.DonorRank>> = _techRankings
    fun loadTechRankings(period: com.example.data.RankPeriod) {
        viewModelScope.launch { empireRepository.allianceTechRankings(period).onSuccess { _techRankings.value = it } }
    }

    private val _allianceStore = MutableStateFlow<com.example.data.AllianceStoreState?>(null)
    val allianceStore: StateFlow<com.example.data.AllianceStoreState?> = _allianceStore
    fun loadAllianceStore() { viewModelScope.launch { empireRepository.allianceStore().onSuccess { _allianceStore.value = it } } }
    fun stockAllianceStore(item: com.example.data.GemItem, qty: Int) {
        runAction {
            empireRepository.stockAllianceStore(item.name, qty)
                .onSuccess { _allianceStore.value = it; postMessage("Stocked ${item.title} x$qty.") }
                .onFailure { postMessage(it.localizedMessage ?: "Couldn't stock that.") }
        }
    }

    // ---- alliance teleport invites (part 126)
    private val _teleportInvites = MutableStateFlow<List<com.example.data.TeleportInvite>>(emptyList())
    val teleportInvites: StateFlow<List<com.example.data.TeleportInvite>> = _teleportInvites

    fun loadTeleportInvites() {
        viewModelScope.launch { allianceHub.myTeleportInvites().onSuccess { _teleportInvites.value = it } }
    }

    fun sendTeleportInvite(member: com.example.data.AllianceMemberInfo, x: Long, y: Long) {
        runAction {
            allianceHub.sendTeleportInvite(member.id, x, y)
                .onSuccess { postMessage("Teleport invite sent to ${member.name} for X:$x Y:$y.") }
                .onFailure { postMessage(it.localizedMessage ?: "Couldn't send the invite.") }
        }
    }

    fun answerTeleportInvite(invite: com.example.data.TeleportInvite, accept: Boolean) {
        runAction {
            empireRepository.answerTeleportInvite(invite.id, accept)
                .onSuccess { postMessage(if (accept) "Teleported to X:${invite.x} Y:${invite.y}." else "Invite declined.") }
                .onFailure { postMessage(it.localizedMessage ?: "Couldn't answer the invite.") }
            loadTeleportInvites()
        }
    }

    fun migrateRealm(realmId: String, realmName: String) {
        runAction {
            empireRepository.migrateRealm(realmId)
                .onSuccess {
                    _viewedRealmId.value = null; empireRepository.setViewedRealm(null)
                    postMessage("Your castle now stands in $realmName. An 8-hour shield guards your arrival.")
                }
                .onFailure { postMessage(it.localizedMessage ?: "Couldn't move realms.") }
        }
    }

    fun buyGemItemToBag(item: com.example.data.GemItem, count: Int) {
        runAction {
            empireRepository.gemShopStock(item, count)
                .onSuccess { postMessage("${if (count > 1) "$count × " else ""}${item.title} added to your bag.") }
                .onFailure { postMessage(it.localizedMessage ?: "Couldn't buy that.") }
        }
    }

    fun buyGemItem(item: com.example.data.GemItem, arg: kotlinx.serialization.json.JsonObject = kotlinx.serialization.json.JsonObject(emptyMap()), honor: Boolean = false, useItem: Boolean = false) {
        runAction {
            empireRepository.gemShopBuy(item, arg, honor, useItem)
                .onSuccess { postMessage("${item.title}: done."); if (honor) loadAllianceStore() }
                .onFailure { postMessage(it.localizedMessage ?: "Couldn't buy that.") }
        }
    }

    fun claimVipChest() {
        runAction {
            empireRepository.claimVipChest()
                .onSuccess { r ->
                    val parts = buildList {
                        if (r.containsKey("rare_material")) add("a Rare forge material")
                        if (r.containsKey("legendary_shard")) add("a Legendary hero shard")
                        if (r.containsKey("sovereign_shard")) add("a Sovereign hero shard, a Legendary material and a 60m speed-up")
                    }
                    postMessage("VIP chest: " + parts.joinToString(", ") + ".")
                }
                .onFailure { postMessage(it.localizedMessage ?: "Couldn't open the VIP chest.") }
        }
    }

    fun startResearch(type: ResearchType) {
        val emp = currentEmpireOrWarn() ?: return
        val cost = com.example.data.Research.cost(type, com.example.data.Research.level(emp, type) + 1)
        runAction {
            if (com.example.data.Bag.canUnpackFor(emp, cost)) {   // auto-unpack the missing crates first (part 73)
                val opened = empireRepository.unpackFor(cost)
                if (opened.isFailure) { postMessage(opened.exceptionOrNull()?.localizedMessage ?: "Couldn't open the crates."); return@runAction }
            }
            empireRepository.startResearch(type)
                .onSuccess { postMessage("Your scholars begin researching ${type.title}.") }
                .onFailure { postMessage(it.localizedMessage ?: "Research failed.") }
        }
    }

    fun speedupResearch() {
        val emp = currentEmpireOrWarn() ?: return
        runAction {
            empireRepository.completeResearch(emp, useSpeedup = true)
                .onSuccess { postMessage(it) }
                .onFailure { postMessage(it.localizedMessage ?: "Speedup failed.") }
        }
    }

    // ---------------------------------------------------------------- daily quests & login

    fun promoteTroops(type: TroopType) {
        val emp = currentEmpireOrWarn() ?: return
        val next = com.example.data.TroopTiers.tier(emp, type) + 1
        runAction {
            empireRepository.promoteTroops(type)
                .onSuccess { postMessage("Tier ${com.example.data.TroopTiers.roman(next)} ${type.displayName} unlocked: train them, or upgrade the ones you own.") }
                .onFailure { postMessage(it.localizedMessage ?: "Unlock failed.") }
        }
    }

    /** Part 109: pay the difference to lift [qty] troops from tier [from] to [to]. */
    fun upgradeTroops(type: TroopType, from: Int, to: Int, qty: Long) {
        currentEmpireOrWarn() ?: return
        runAction {
            empireRepository.upgradeTroops(type, from, to, qty)
                .onSuccess { postMessage("${"%,d".format(qty)} ${type.displayName} upgraded to Tier ${com.example.data.TroopTiers.roman(to)}!") }
                .onFailure { postMessage(it.localizedMessage ?: "Upgrade failed.") }
        }
    }

    // ---------------------------------------------------------------- equipment (part 55)
    private val _gearState = MutableStateFlow(com.example.data.GearState())
    val gearState: StateFlow<com.example.data.GearState> = _gearState

    fun loadGear() {
        viewModelScope.launch { empireRepository.myGear().onSuccess { _gearState.value = it } }
    }

    private fun gearAction(ok: String, call: suspend () -> Result<Unit>) {
        runAction {
            call().onSuccess { if (ok.isNotEmpty()) postMessage(ok); loadGear() }
                .onFailure { postMessage(it.localizedMessage ?: "That didn't work.") }
        }
    }

    fun forgeGear(slot: com.example.data.GearSlot, grade: Int, focus: String) =
        gearAction("${com.example.data.GearRarity.of(grade).title} ${slot.title} forged!") { empireRepository.forgeGear(slot, grade, focus) }
    fun equipGear(item: com.example.data.GearItem) = gearAction("") { empireRepository.equipGear(item.id) }
    fun unequipGear(slot: com.example.data.GearSlot) = gearAction("") { empireRepository.unequipGear(slot) }
    fun dismantleGear(item: com.example.data.GearItem) = gearAction("Dismantled for 2 grade-${item.grade} materials.") { empireRepository.dismantleGear(item.id) }
    fun fuseMaterials(grade: Int, times: Int) = gearAction("The Forge is fusing $times grade-${grade + 1} material${if (times == 1) "" else "s"}.") { empireRepository.fuseMaterials(grade, times) }
    fun finishFusion(useSpeedup: Boolean) = gearAction(if (useSpeedup) "Speed-ups used on the fusion." else "Fused materials collected.") { empireRepository.completeFusion(useSpeedup) }
    fun savePreset(name: String) = gearAction("${name.lowercase().replaceFirstChar { it.uppercase() }} preset saved.") { empireRepository.savePreset(name) }
    fun applyPreset(name: String) = gearAction("${name.lowercase().replaceFirstChar { it.uppercase() }} preset on.") { empireRepository.applyPreset(name) }

    fun learnTalentNode(id: String, count: Int) {
        runAction {
            empireRepository.learnTalentNode(id, count).onFailure { postMessage(it.localizedMessage ?: "Couldn't learn that talent.") }
        }
    }

    /** Cast a Lord skill (part 134) and say what happened. */
    fun castLordSkill(id: String) {
        val name = com.example.data.TalentTree.byId[id]?.name ?: "Skill"
        runAction {
            empireRepository.castLordSkill(id)
                .onSuccess { o ->
                    fun n(k: String) = (o[k] as? kotlinx.serialization.json.JsonPrimitive)?.content?.toDoubleOrNull()?.toLong() ?: 0L
                    postMessage(when (id) {
                        "ACT_W01" -> "$name: ${n("marches")} march(es) called home."
                        "ACT_E03" -> "$name: ${n("marches")} gatherer(s) finished."
                        "ACT_E01" -> "$name: +${com.example.data.formatCompact(n("food"))} Food, +${com.example.data.formatCompact(n("timber"))} Wood, " +
                            "+${com.example.data.formatCompact(n("stone"))} Stone, +${com.example.data.formatCompact(n("gold"))} Gold."
                        "ACT_B01" -> "$name: stamina ${n("stamina")}."
                        "ACT_B02" -> "$name: +${n("traps")} traps, training +20% for 1h."
                        "ACT_W03A", "ACT_W03B" -> "$name is ready for your next battle."
                        else -> "$name is active."
                    })
                }
                .onFailure { postMessage(it.localizedMessage ?: "Couldn't cast $name.") }
        }
    }

    fun resetTalents() {
        runAction {
            empireRepository.resetTalents()
                .onSuccess { postMessage("Talent points returned. Spend them again as you like.") }
                .onFailure { postMessage(it.localizedMessage ?: "Couldn't reset talents.") }
        }
    }

    fun campaignAttack() {
        val emp = currentEmpireOrWarn() ?: return
        val stage = (emp.campaignStage + 1).toInt()
        runAction {
            empireRepository.campaignAttack()
                .onSuccess { won ->
                    postMessage(if (won) "Victory! ${com.example.data.Campaign.name(stage)} has fallen."
                                else "Defeat at ${com.example.data.Campaign.name(stage)}. Strengthen your army and try again.")
                }
                .onFailure { postMessage(it.localizedMessage ?: "The attack failed.") }
        }
    }

    private val _eventStatus = MutableStateFlow<com.example.data.EventStatus?>(null)
    val eventStatus: StateFlow<com.example.data.EventStatus?> = _eventStatus.asStateFlow()

    fun loadEventStatus() {
        viewModelScope.launch {
            empireRepository.eventStatus()
                .onSuccess { _eventStatus.value = it }
                .onFailure { Log.w(TAG, "Event status failed", it) }
        }
    }

    fun claimEventChest() {
        runAction {
            empireRepository.claimEventChest()
                .onSuccess { postMessage("Event chest opened!"); loadEventStatus() }
                .onFailure { postMessage(it.localizedMessage ?: "Couldn't open the chest.") }
        }
    }

    private val _royalCourt = MutableStateFlow<com.example.data.RoyalCourt?>(null)
    val royalCourt: StateFlow<com.example.data.RoyalCourt?> = _royalCourt.asStateFlow()

    fun loadRoyalCourt() {
        viewModelScope.launch {
            empireRepository.royalCourt().onSuccess { _royalCourt.value = it }.onFailure { Log.w(TAG, "Royal court failed", it) }
        }
    }

    fun grantTitle(title: com.example.data.RoyalTitle, name: String) {
        runAction {
            empireRepository.grantTitle(title, name)
                .onSuccess { postMessage("${name.trim()} is now the realm's ${title.title}."); loadRoyalCourt() }
                .onFailure { postMessage(it.localizedMessage ?: "Couldn't grant that title.") }
        }
    }

    fun issueDecree(kind: com.example.data.ServerDecree) {
        runAction {
            empireRepository.issueDecree(kind)
                .onSuccess { postMessage("${kind.title} proclaimed: ${kind.effect} for 24 hours, the whole server."); loadRoyalCourt() }
                .onFailure { postMessage(it.localizedMessage ?: "Couldn't issue that decree.") }
        }
    }

    fun revokeTitle(title: com.example.data.RoyalTitle) {
        runAction {
            empireRepository.revokeTitle(title)
                .onSuccess { postMessage("${title.title} revoked."); loadRoyalCourt() }
                .onFailure { postMessage(it.localizedMessage ?: "Couldn't revoke that title.") }
        }
    }

    fun completeTutorial(skip: Boolean) {
        runAction {
            empireRepository.completeTutorial(skip)
                .onSuccess { if (!skip) postMessage("Tutorial complete! 5 hourglasses and 5,000 of each resource are yours.") }
                .onFailure { postMessage(it.localizedMessage ?: "Couldn't finish the tutorial.") }
        }
    }

    /** Heal the chosen wounded over time. */
    fun startHeal(pick: Map<String, Long>) {
        val n = pick.values.sum()
        runAction {
            empireRepository.startHeal(pick)
                .onSuccess { postMessage("Healing ${formatCompact(n)} troops…") }
                .onFailure { postMessage(it.localizedMessage ?: "Healing failed.") }
        }
    }

    /** Heal the chosen wounded right now for hourglasses. */
    fun healNow(pick: Map<String, Long>) {
        val n = pick.values.sum()
        runAction {
            empireRepository.healNow(pick)
                .onSuccess { done -> postMessage(if (done) "${formatCompact(n)} troops healed at once!" else "Healing ${formatCompact(n)} troops; speed-ups used.") }
                .onFailure { postMessage(it.localizedMessage ?: "Healing failed.") }
        }
    }

    /** Finish the healing under way with hourglasses. */
    fun speedUpHeal() {
        runAction {
            empireRepository.completeHeal(useSpeedup = true)
                .onSuccess { postMessage(if (it < 0) "Speed-ups used; still healing." else "${formatCompact(it)} troops are healed and back in your army!") }
                .onFailure { postMessage(it.localizedMessage ?: "Speedup failed.") }
        }
    }

    fun healWounded() {
        runAction {
            empireRepository.healWounded()
                .onSuccess { postMessage("Your wounded are back on their feet!") }
                .onFailure { postMessage(it.localizedMessage ?: "Healing failed.") }
        }
    }

    fun buildTraps(type: com.example.data.TrapType, qty: Long) {
        runAction {
            empireRepository.buildTraps(type, qty)
                .onSuccess { postMessage("Building $qty ${type.title} in the Workshop.") }
                .onFailure { postMessage(it.localizedMessage ?: "Couldn't build traps.") }
        }
    }

    fun repairTraps() {
        runAction {
            empireRepository.repairTraps()
                .onSuccess { postMessage("The Workshop is repairing your broken traps.") }
                .onFailure { postMessage(it.localizedMessage ?: "Couldn't repair the traps.") }
        }
    }

    fun finishTraps() {
        runAction {
            empireRepository.completeTraps(useSpeedup = true)
                .onSuccess { done -> postMessage(if (done) "Traps finished and set on the wall." else "Speed-ups used; the traps are still being built.") }
                .onFailure { postMessage(it.localizedMessage ?: "Couldn't finish the traps.") }
        }
    }

    fun claimDailyQuest(q: com.example.data.DailyQuest) {
        runAction {
            empireRepository.claimDailyQuest(q.name)
                .onSuccess { postMessage("Quest complete: ${q.title}!") }
                .onFailure { postMessage(it.localizedMessage ?: "Couldn't claim that quest.") }
        }
    }

    private val _activity = MutableStateFlow<com.example.data.ActivityState?>(null)
    val activity: StateFlow<com.example.data.ActivityState?> = _activity
    fun loadActivity() { viewModelScope.launch { empireRepository.myActivity().onSuccess { _activity.value = it } } }
    fun claimActivityChest(pts: Int) {
        runAction {
            empireRepository.claimActivityChest(pts)
                .onSuccess { _activity.value = it; postMessage("$pts-point chest opened: rewards added (crates are in your 🎒 bag).") }
                .onFailure { postMessage(it.localizedMessage ?: "Couldn't open the chest.") }
        }
    }

    fun claimActivityExquisite(pts: Int) {
        runAction {
            empireRepository.claimActivityExquisite(pts)
                .onSuccess { _activity.value = it; postMessage("Exquisite chest opened: rewards added.") }
                .onFailure { postMessage(it.localizedMessage ?: "Couldn't open the chest.") }
        }
    }

    fun claimActivityWeekly(level: Int) {
        runAction {
            empireRepository.claimActivityWeekly(level)
                .onSuccess { _activity.value = it; postMessage("Weekly chest Lv. $level opened: rewards added.") }
                .onFailure { postMessage(it.localizedMessage ?: "Couldn't open the chest.") }
        }
    }

    private val _chapter = MutableStateFlow<com.example.data.ChapterState?>(null)
    val chapter: StateFlow<com.example.data.ChapterState?> = _chapter
    private val _rise = MutableStateFlow<com.example.data.RiseState?>(null)
    val rise: StateFlow<com.example.data.RiseState?> = _rise
    fun loadChapter() { viewModelScope.launch { empireRepository.myChapter().onSuccess { _chapter.value = it } } }
    fun claimChapter() {
        val done = _chapter.value
        runAction {
            empireRepository.claimChapter()
                .onSuccess { _chapter.value = it; postMessage("Chapter ${done?.chapter ?: ""} complete: ${done?.reward ?: "rewards added"}.") }
                .onFailure { postMessage(it.localizedMessage ?: "Not yet.") }
        }
    }
    // part 137: per-task chapter rewards and Growth Quests
    private val _growth = MutableStateFlow<List<com.example.data.GrowthQuest>>(emptyList())
    val growth: StateFlow<List<com.example.data.GrowthQuest>> = _growth
    fun loadGrowth() { viewModelScope.launch { empireRepository.myGrowth().onSuccess { _growth.value = it } } }
    fun claimChapterTask(key: String) {
        runAction {
            empireRepository.claimChapterTask(key).onSuccess { _chapter.value = it; postMessage("Quest reward claimed!") }
                .onFailure { postMessage(it.localizedMessage ?: "Not yet.") }
        }
    }
    fun claimGrowth(track: String) {
        runAction {
            empireRepository.claimGrowth(track).onSuccess { _growth.value = it; postMessage("Growth reward claimed!") }
                .onFailure { postMessage(it.localizedMessage ?: "Not yet.") }
        }
    }
    fun loadRise() { viewModelScope.launch { empireRepository.myRise().onSuccess { _rise.value = it } } }
    fun claimRise(day: Int, key: String) {
        runAction {
            empireRepository.claimRise(day, key).onSuccess { _rise.value = it; postMessage(if (day == 0) "Milestone claimed!" else "+3 points.") }
                .onFailure { postMessage(it.localizedMessage ?: "Not yet.") }
        }
    }

    private val _duel = MutableStateFlow<com.example.data.DuelState?>(null)
    val duel: StateFlow<com.example.data.DuelState?> = _duel
    /** Part 120: save (or with null, clear) march formation I-V. */
    fun saveMarchFormation(slot: Int, name: String, army: com.example.data.Army?) {
        runAction {
            empireRepository.saveMarchFormation(slot, name, army)
                .onSuccess { postMessage(if (army == null) "Formation ${com.example.data.MarchFormation.label(slot)} cleared." else "Formation ${com.example.data.MarchFormation.label(slot)} saved.") }
                .onFailure { postMessage(it.localizedMessage ?: "Couldn't save the formation.") }
        }
    }

    private val _eventCalendar = MutableStateFlow<com.example.data.EventCalendar?>(null)
    val eventCalendar: StateFlow<com.example.data.EventCalendar?> = _eventCalendar
    fun loadEventCalendar() { viewModelScope.launch { empireRepository.eventCalendar().onSuccess { _eventCalendar.value = it } } }

    fun loadDuel() { viewModelScope.launch { empireRepository.myDuel().onSuccess { _duel.value = it } } }
    fun claimDuelChest(day: Int, chest: Int) {
        runAction {
            empireRepository.claimDuelChest(day, chest).onSuccess { _duel.value = it; postMessage("Duel chest $chest opened!") }
                .onFailure { postMessage(it.localizedMessage ?: "Not yet.") }
        }
    }

    private val _arena = MutableStateFlow<com.example.data.ArenaState?>(null)
    val arena: StateFlow<com.example.data.ArenaState?> = _arena
    private val _expedition = MutableStateFlow<com.example.data.ExpeditionState?>(null)
    val expedition: StateFlow<com.example.data.ExpeditionState?> = _expedition
    private fun arenaDo(call: suspend () -> Result<com.example.data.ArenaState>, ok: String? = null) {
        runAction { call().onSuccess { _arena.value = it; ok?.let(::postMessage) }.onFailure { postMessage(it.localizedMessage ?: "Arena error.") } }
    }
    fun loadArena() { viewModelScope.launch { empireRepository.myArena().onSuccess { _arena.value = it } } }
    fun setArenaTeam(heroes: List<String>) = arenaDo({ empireRepository.setArenaTeam(heroes) }, "Arena team saved.")
    fun arenaBuyTicket() = arenaDo({ empireRepository.arenaBuyTicket() }, "Ticket bought.")
    fun claimArenaReward(kind: String) = arenaDo({ empireRepository.claimArenaReward(kind) }, "Arena reward claimed.")
    fun arenaShop(item: String) = arenaDo({ empireRepository.arenaShop(item) }, "Bought from the Arena Shop.")
    fun arenaFight(rival: String) {
        runAction { empireRepository.arenaFight(rival).onSuccess { (msg, st) -> _arena.value = st; postMessage(msg) }.onFailure { postMessage(it.localizedMessage ?: "Arena error.") } }
    }
    fun loadExpedition() { viewModelScope.launch { empireRepository.myExpedition().onSuccess { _expedition.value = it } } }
    fun expeditionFight(army: com.example.data.Army) {
        runAction { empireRepository.expeditionFight(army).onSuccess { (msg, st) -> _expedition.value = st; postMessage(msg) }.onFailure { postMessage(it.localizedMessage ?: "Expedition error.") } }
    }
    fun claimExpeditionIdle() {
        runAction { empireRepository.claimExpeditionIdle().onSuccess { (msg, st) -> _expedition.value = st; postMessage(msg) }.onFailure { postMessage(it.localizedMessage ?: "Not yet.") } }
    }

    fun claimDailyChest() {
        runAction {
            empireRepository.claimDailyChest()
                .onSuccess { postMessage("Daily chest opened!") }
                .onFailure { postMessage(it.localizedMessage ?: "Couldn't open the chest.") }
        }
    }

    fun claimLoginReward() {
        runAction {
            empireRepository.claimLoginReward()
                .onSuccess { postMessage("Login reward collected. See you tomorrow!") }
                .onFailure { postMessage(it.localizedMessage ?: "Couldn't collect the login reward.") }
        }
    }

    // ---------------------------------------------------------------- scouting

    private val _scoutReports = MutableStateFlow<List<ScoutReport>>(emptyList())
    val scoutReports: StateFlow<List<ScoutReport>> = _scoutReports.asStateFlow()

    /** The report on screen (a fresh one opens by itself after scouting). */
    private val _openScoutReport = MutableStateFlow<ScoutReport?>(null)
    val openScoutReport: StateFlow<ScoutReport?> = _openScoutReport.asStateFlow()

    fun showScoutReport(report: ScoutReport?) { _openScoutReport.value = report }

    fun loadScoutReports() {
        viewModelScope.launch {
            empireRepository.scoutReports()
                .onSuccess { _scoutReports.value = it }
                .onFailure { Log.w(TAG, "Scout reports failed", it) }
        }
    }

    // ---------------------------------------------------------------- chat (world, kingdom, rooms, friends)

    private val chatRepository = com.example.data.ChatRepository()
    private val _chatRooms = MutableStateFlow<List<com.example.data.ChatRoom>>(emptyList())
    val chatRooms: StateFlow<List<com.example.data.ChatRoom>> = _chatRooms.asStateFlow()
    private val _chatSocial = MutableStateFlow(com.example.data.ChatSocial())
    val chatSocial: StateFlow<com.example.data.ChatSocial> = _chatSocial.asStateFlow()

    suspend fun chatMessages(tab: com.example.data.ChatTab, roomId: String?): List<com.example.data.ChatLine> {
        val realm = (empireState.value as? UiState.Success)?.data?.homeRealmId.orEmpty()
        return chatRepository.messages(tab, realm, roomId).getOrElse { Log.w(TAG, "chat load failed", it); emptyList() }
    }

    /** Sends a line; returns an error message, or null when it went through. */
    suspend fun sendChat(tab: com.example.data.ChatTab, body: String, roomId: String?): String? =
        chatRepository.send(tab, body, roomId).exceptionOrNull()?.let { it.localizedMessage ?: "Message not sent." }

    fun refreshChatRooms() {
        viewModelScope.launch { chatRepository.rooms().onSuccess { _chatRooms.value = it }.onFailure { Log.w(TAG, "rooms failed", it) } }
    }

    fun refreshChatSocial() {
        viewModelScope.launch { chatRepository.social().onSuccess { _chatSocial.value = it }.onFailure { Log.w(TAG, "social failed", it) } }
    }

    fun readChatRoom(roomId: String) {
        viewModelScope.launch { chatRepository.readRoom(roomId); refreshChatRooms() }
    }

    fun createChatRoom(name: String, members: List<String>, onCreated: (String) -> Unit) {
        runAction {
            chatRepository.createRoom(name, members)
                .onSuccess { id -> refreshChatRooms(); onCreated(id) }
                .onFailure { postMessage(it.localizedMessage ?: "Couldn't open the room.") }
        }
    }

    fun addChatMembers(roomId: String, members: List<String>) {
        runAction {
            chatRepository.addMembers(roomId, members)
                .onSuccess { n -> postMessage("Added $n to the room."); refreshChatRooms() }
                .onFailure { postMessage(it.localizedMessage ?: "Couldn't add them.") }
        }
    }

    fun leaveChatRoom(roomId: String) {
        runAction { chatRepository.leaveRoom(roomId).onSuccess { refreshChatRooms() }.onFailure { postMessage(it.localizedMessage ?: "Couldn't leave.") } }
    }

    fun friendRequest(name: String) {
        runAction {
            chatRepository.friendRequest(name).onSuccess { postMessage(it); refreshChatSocial() }
                .onFailure { postMessage(it.localizedMessage ?: "Request not sent.") }
        }
    }

    fun respondFriend(fromId: String, accept: Boolean) {
        runAction { chatRepository.respondFriend(fromId, accept).onSuccess { refreshChatSocial() } }
    }

    fun removeFriend(otherId: String) {
        runAction { chatRepository.removeFriend(otherId).onSuccess { refreshChatSocial() } }
    }

    fun blockUser(name: String) {
        runAction {
            chatRepository.block(name).onSuccess { postMessage(it); refreshChatSocial() }
                .onFailure { postMessage(it.localizedMessage ?: "Couldn't block.") }
        }
    }

    fun unblockUser(otherId: String) {
        runAction { chatRepository.unblock(otherId).onSuccess { refreshChatSocial() } }
    }

    // ---------------------------------------------------------------- mail

    private val _mail = MutableStateFlow<List<MailItem>>(emptyList())
    val mail: StateFlow<List<MailItem>> = _mail.asStateFlow()

    fun loadMail() {
        viewModelScope.launch {
            empireRepository.mail()
                .onSuccess { _mail.value = it }
                .onFailure { Log.w(TAG, "Mail failed", it) }
        }
    }

    /** Sends a letter; [onSent] runs only if it went through (so the compose box can close). */
    fun sendMail(to: String, subject: String, body: String, onSent: () -> Unit) {
        runAction {
            empireRepository.sendMail(to, subject, body)
                .onSuccess { postMessage("Your messenger rides for ${to.trim()}."); onSent(); loadMail() }
                .onFailure { postMessage(it.localizedMessage ?: "The letter couldn't be sent.") }
        }
    }

    fun markMailRead(item: MailItem) {
        if (!item.isUnreadFor(currentUserId)) return
        _mail.value = _mail.value.map { if (it.id == item.id) it.copy(readAt = "now") else it }
        viewModelScope.launch { empireRepository.markMailRead(item.id).onFailure { Log.w(TAG, "mark read failed", it) } }
    }

    fun deleteMail(item: MailItem) {
        _mail.value = _mail.value.filter { it.id != item.id }
        viewModelScope.launch {
            empireRepository.deleteMail(item.id).onFailure { postMessage("Couldn't delete that letter."); loadMail() }
        }
    }

    fun scoutCastle(targetId: String, targetName: String) {
        runAction {
            empireRepository.scoutCastle(targetId)
                .onSuccess { ms -> postMessage("Scouts are riding to $targetName (${com.example.data.formatCountdown(ms)}). War Frenzy: no shield for 15 min.") }
                .onFailure { postMessage(it.localizedMessage ?: "Your scouts couldn't reach $targetName.") }
        }
    }

    /** Early warning (part 59): what is heading for my castle. */
    val incoming: StateFlow<List<com.example.data.IncomingMarch>> = com.example.data.pollingFlow(TAG, 15_000L) {
        empireRepository.myIncoming().getOrThrow()
    }.catch { emit(emptyList()) }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    fun repairWall() {
        runAction {
            empireRepository.repairWall().onSuccess { postMessage("Masons patched 2,500 wall HP.") }
                .onFailure { postMessage(it.localizedMessage ?: "Could not repair the wall.") }
        }
    }

    fun reviveSanctuary() {
        runAction {
            empireRepository.reviveSanctuary().onSuccess { n -> postMessage("${formatCompact(n)} troops return from the Royal Sanctuary.") }
                .onFailure { postMessage(it.localizedMessage ?: "Could not revive troops.") }
        }
    }

    /** Opens just the missing crates for a troop batch (part 73); false (with a message) if that failed. */
    private suspend fun unpackForTraining(emp: com.example.data.PlayerEmpire, type: TroopType, qty: Long, tier: Int? = null): Boolean {
        val cost = com.example.data.GameCatalog.trainingCost(type, qty, tier ?: com.example.data.TroopTiers.tier(emp, type))
        if (!com.example.data.Bag.canUnpackFor(emp, cost)) return true
        val opened = empireRepository.unpackFor(cost)
        opened.onFailure { postMessage(it.localizedMessage ?: "Couldn't open the crates.") }
        return opened.isSuccess
    }

    fun trainTroops(type: TroopType, qty: Long, tier: Int? = null) {
        val emp = currentEmpireOrWarn() ?: return
        runAction {
            if (!unpackForTraining(emp, type, qty, tier)) return@runAction
            empireRepository.startTroopTraining(emp, type, qty, tier)
                .onSuccess { postMessage("Training $qty ${if (tier != null) "T$tier " else ""}${type.displayName}…") }
                .onFailure { postMessage(it.localizedMessage ?: "Training failed.") }
        }
    }

    private val _vipStoreBuys = MutableStateFlow<Map<String, Int>>(emptyMap())
    /** Today's VIP Store purchases by item key. */
    val vipStoreBuys: StateFlow<Map<String, Int>> = _vipStoreBuys

    // ---------------------------------------------------------------- heroes (part 58)
    private val _heroState = MutableStateFlow(com.example.data.HeroState())
    val heroState: StateFlow<com.example.data.HeroState> = _heroState

    private val _tavern = MutableStateFlow<com.example.data.TavernStatus?>(null)
    val tavern: StateFlow<com.example.data.TavernStatus?> = _tavern
    private val _pulls = MutableStateFlow<List<com.example.data.PullResult>?>(null)
    val pulls: StateFlow<List<com.example.data.PullResult>?> = _pulls

    fun loadTavern() {
        viewModelScope.launch { empireRepository.tavernStatus().onSuccess { _tavern.value = it } }
    }

    fun summon(banner: com.example.data.Banner, count: Int) {
        runAction {
            empireRepository.tavernSummon(banner, count)
                .onSuccess { (st, res) -> _tavern.value = st; _pulls.value = res; loadHeroes() }
                .onFailure { postMessage(it.localizedMessage ?: "The summon failed.") }
        }
    }

    fun clearPulls() { _pulls.value = null }

    fun loadHeroes() {
        viewModelScope.launch { empireRepository.myHeroes().onSuccess { _heroState.value = it } }
    }

    private fun heroAction(msg: String, call: suspend () -> Result<com.example.data.HeroState>) {
        runAction {
            call().onSuccess { _heroState.value = it; postMessage(msg) }
                .onFailure { postMessage(it.localizedMessage ?: "That didn't work.") }
        }
    }

    fun ascendHero(key: String) {
        val d = com.example.data.Heroes.def(key) ?: return
        val summon = !_heroState.value.of(key).summoned
        heroAction(if (summon) "${d.name} joins your court!" else "${d.name} gains a star!") { empireRepository.ascendHero(key) }
    }
    fun useHeroTomes(key: String, count: Int) = heroAction("XP Tomes used.") { empireRepository.useHeroTomes(key, count) }
    fun upgradeHeroSkill(key: String, skill: Int) = heroAction("Skill upgraded.") { empireRepository.upgradeHeroSkill(key, skill) }
    fun setMarchHeroes(keys: List<String>) = heroAction("Commanders set.") { empireRepository.setMarchHeroes(keys) }

    // ---------------------------------------------------------------- alliance help (part 56)
    private val _helpRequests = MutableStateFlow<List<com.example.data.HelpRequest>>(emptyList())
    val helpRequests: StateFlow<List<com.example.data.HelpRequest>> = _helpRequests

    fun loadHelps() {
        viewModelScope.launch { empireRepository.allianceHelpList().onSuccess { _helpRequests.value = it } }
    }

    fun requestHelp(kind: String) {
        runAction {
            empireRepository.requestAllianceHelp(kind)
                .onSuccess { postMessage("Your alliance has been asked for help."); loadHelps() }
                .onFailure { postMessage(it.localizedMessage ?: "Could not ask for help.") }
        }
    }

    fun helpAllAllies() {
        runAction {
            empireRepository.helpAllAllies()
                .onSuccess { n -> postMessage(if (n > 0) "You helped $n alli${if (n == 1) "y" else "es"}." else "Nobody needs help right now."); loadHelps() }
                .onFailure { postMessage(it.localizedMessage ?: "Could not help.") }
        }
    }

    // ---------------------------------------------------------------- embassy & trade (part 51)
    private val _embassy = MutableStateFlow(com.example.data.EmbassyState())
    val embassy: StateFlow<com.example.data.EmbassyState> = _embassy
    private val _tradeStatus = MutableStateFlow(com.example.data.TradeStatus())
    val tradeStatus: StateFlow<com.example.data.TradeStatus> = _tradeStatus

    fun loadEmbassy() {
        viewModelScope.launch { empireRepository.myEmbassy().onSuccess { _embassy.value = it } }
    }

    fun recallReinforcement(hostId: String, hostName: String) {
        runAction {
            empireRepository.recallReinforcement(hostId)
                .onSuccess { postMessage("Your troops left $hostName's castle and are home."); loadEmbassy() }
                .onFailure { postMessage(it.localizedMessage ?: "Could not recall the troops.") }
        }
    }

    fun dismissReinforcement(playerId: String, name: String) {
        runAction {
            empireRepository.dismissReinforcement(playerId)
                .onSuccess { postMessage("$name's troops were sent home."); loadEmbassy() }
                .onFailure { postMessage(it.localizedMessage ?: "Could not send them home.") }
        }
    }

    fun loadTradeStatus() {
        viewModelScope.launch { empireRepository.tradeStatus().onSuccess { _tradeStatus.value = it } }
    }

    fun sendResources(toId: String, toName: String, food: Long, timber: Long, stone: Long, gold: Long) {
        runAction {
            empireRepository.sendResources(toId, food, timber, stone, gold)
                .onSuccess { postMessage("Resources on their way to $toName."); loadTradeStatus() }
                .onFailure { postMessage(it.localizedMessage ?: "Could not send resources.") }
        }
    }

    fun loadVipStore() {
        viewModelScope.launch { empireRepository.myVipStore().onSuccess { _vipStoreBuys.value = it } }
    }

    fun buyVipItem(item: com.example.data.VipItem) {
        runAction {
            empireRepository.buyVipItem(item.key)
                .onSuccess {
                    _vipStoreBuys.value = _vipStoreBuys.value + (item.key to ((_vipStoreBuys.value[item.key] ?: 0) + 1))
                    postMessage("Bought ${item.title}!")
                }
                .onFailure { postMessage(it.localizedMessage ?: "Couldn't buy that.") }
            loadVipStore()
        }
    }

    fun activateVip(days: Int, payWithGold: Boolean) {
        runAction {
            empireRepository.activateVip(days, payWithGold)
                .onSuccess { postMessage("VIP active for ${if (days == 1) "another day" else "$days more days"}!") }
                .onFailure { postMessage(it.localizedMessage ?: "Couldn't activate VIP.") }
        }
    }

    fun quickTrain(type: TroopType, qty: Long, tier: Int? = null) {
        val emp = currentEmpireOrWarn() ?: return
        runAction {
            if (!unpackForTraining(emp, type, qty, tier)) return@runAction
            empireRepository.quickTrain(emp, type, qty, tier)
                .onSuccess { postMessage(it) }
                .onFailure { postMessage(it.localizedMessage ?: "Quick training failed.") }
        }
    }

    fun speedupTraining(troop: TroopType? = null) {
        val emp = currentEmpireOrWarn() ?: return
        runAction {
            empireRepository.completeTroopTraining(emp, useSpeedup = true, troop = troop)
                .onSuccess { postMessage(it) }
                .onFailure { postMessage(it.localizedMessage ?: "Speedup failed.") }
        }
    }

    fun dispatchMarch(
        marchType: String,
        targetType: String,
        targetId: String,
        targetName: String,
        toX: Long,
        toY: Long,
        army: Army
    ) {
        val emp = currentEmpireOrWarn() ?: return
        runAction {
            worldWarRepository.dispatchMarch(
                empire = emp,
                alliance = currentAlliance.value,
                marchType = marchType,
                targetType = targetType,
                targetId = targetId,
                targetName = targetName,
                toX = toX,
                toY = toY,
                army = army,
                fromCamp = isVisiting(),
                hits = if (targetType == "MONSTER") nextHits.also { nextHits = 1 } else 1,
                heroes = nextHeroes.also { nextHeroes = null }
            ).onSuccess {
                loadHeroes()
                postMessage("Army marching on $targetName ($toX, $toY)!")
            }.onFailure {
                postMessage(it.localizedMessage ?: "Failed to dispatch march.")
            }
        }
    }

    /** Monster multi-hit picked on the Dispatch screen (VIP 3, part 74), used by the next dispatch. */
    private var nextHits = 1
    fun setNextHits(n: Int) { nextHits = n.coerceIn(1, 5) }
    /** Heroes picked on the Dispatch screen (part 78), used by the next dispatch. */
    private var nextHeroes: List<String>? = null
    fun setNextHeroes(keys: List<String>) { nextHeroes = keys }

    fun instantReturn(march: WorldMarch) {
        runAction {
            worldWarRepository.instantReturn(march)
                .onSuccess { postMessage("Your gatherers are home with $it% of their load.") }
                .onFailure { postMessage(it.localizedMessage ?: "Couldn't bring them home.") }
        }
    }

    fun vipQuickHeal(pick: Map<String, Long>) {
        val n = pick.values.sum()
        runAction {
            empireRepository.vipQuickHeal(pick)
                .onSuccess { postMessage("Quick-heal: ${formatCompact(n)} troops on the mend; speed-ups used.") }
                .onFailure { postMessage(it.localizedMessage ?: "Quick-heal failed.") }
        }
    }

    fun recallMarch(march: WorldMarch) {
        val emp = currentEmpireOrWarn() ?: return
        runAction {
            worldWarRepository.recallMarch(emp, march)
                .onSuccess { postMessage("March recalled. Troops returned to garrison.") }
                .onFailure { postMessage(it.localizedMessage ?: "Unable to recall march.") }
        }
    }

    fun speedupMarch(march: WorldMarch, faster: Boolean) {
        runAction {
            worldWarRepository.speedupMarch(march, if (faster) "FASTER" else "FAST")
                .onSuccess { postMessage(if (faster) "Faster pace! March time cut in half." else "Fast pace! March time cut by a quarter.") }
                .onFailure { postMessage(it.localizedMessage ?: "Couldn't speed up the march.") }
        }
    }

    fun resolveMarchNow(march: WorldMarch) {
        val emp = currentEmpireOrWarn() ?: return
        runAction {
            val targetKingdom = realmKingdoms.value.firstOrNull { it.ownerUid == march.targetId }
            worldWarRepository.resolveMarch(emp, currentAlliance.value, march, targetKingdom)
                .onSuccess { log ->
                    val status = if (log.battleType == "GATHER") "Gathered resources"
                    else if (log.victory) "Victory against ${log.defenderName}"
                    else "Defeated at ${log.defenderName}"
                    postMessage("$status!")
                }
                .onFailure { postMessage(it.localizedMessage ?: "Unable to resolve march.") }
        }
    }

    fun createAlliance(name: String, tag: String, motto: String, crestColor: String, openJoin: Boolean) {
        val emp = currentEmpireOrWarn() ?: return
        runAction {
            allianceRepository.createAlliance(emp, name, tag, motto, crestColor, openJoin)
                .onSuccess { postMessage("Alliance [${tag.uppercase()}] $name founded!") }
                .onFailure { postMessage(it.localizedMessage ?: "Could not found alliance.") }
        }
    }

    fun joinAlliance(alliance: Alliance, invite: AllianceInvite? = null) {
        val emp = currentEmpireOrWarn() ?: return
        runAction {
            allianceRepository.joinAlliance(emp, alliance, invite)
                .onSuccess { postMessage("Joined [${alliance.tag}] ${alliance.name}!") }
                .onFailure { postMessage(it.localizedMessage ?: "Unable to join alliance.") }
        }
    }

    fun declineInvite(invite: AllianceInvite) {
        runAction {
            allianceRepository.declineInvite(invite)
                .onSuccess { postMessage("Invitation declined.") }
                .onFailure { postMessage(it.localizedMessage ?: "Failed to decline invite.") }
        }
    }

    fun leaveOrDisbandAlliance() {
        val emp = currentEmpireOrWarn() ?: return
        val alliance = currentAlliance.value ?: return
        runAction {
            allianceRepository.leaveOrDisbandAlliance(emp, alliance)
                .onSuccess { postMessage("You have left [${alliance.tag}].") }
                .onFailure { postMessage(it.localizedMessage ?: "Unable to leave alliance.") }
        }
    }

    fun sendAllianceMessage(body: String) {
        val emp = currentEmpireOrWarn() ?: return
        val alliance = currentAlliance.value ?: return
        runAction {
            allianceRepository.sendMessage(emp, alliance, body)
                .onFailure { postMessage(it.localizedMessage ?: "Failed to send message.") }
        }
    }

    fun launchAllianceRally(
        targetType: String,
        targetId: String,
        targetName: String,
        targetX: Long,
        targetY: Long,
        targetPower: Long,
        waitSeconds: Int = 60
    ) {
        val emp = currentEmpireOrWarn() ?: return
        val alliance = currentAlliance.value
        if (alliance == null) {
            postMessage("Join or found an Alliance to launch War Rallies!")
            return
        }
        if (isVisiting()) {
            postMessage("War Rallies are sounded from your home realm. Raid from your camp instead.")
            return
        }
        runAction {
            allianceRepository.launchRally(
                empire = emp,
                alliance = alliance,
                targetType = targetType,
                targetId = targetId,
                targetName = targetName,
                targetX = targetX,
                targetY = targetY,
                targetPower = targetPower,
                committedPower = emp.garrisonPower().coerceAtLeast(300L),
                waitSeconds = waitSeconds
            ).onSuccess {
                postMessage("War Rally sounded against $targetName!")
            }.onFailure {
                postMessage(it.localizedMessage ?: "Failed to launch rally.")
            }
        }
    }

    fun joinAllianceRally(rally: AllianceRally) {
        val emp = currentEmpireOrWarn() ?: return
        val alliance = currentAlliance.value ?: return
        runAction {
            allianceRepository.joinRally(
                empire = emp,
                alliance = alliance,
                rally = rally,
                committedPower = emp.garrisonPower().coerceAtLeast(300L)
            ).onSuccess { postMessage("Committed army to rally against ${rally.targetName}!") }
                .onFailure { postMessage(it.localizedMessage ?: "Could not join rally.") }
        }
    }

    fun resolveAllianceRally(rally: AllianceRally) {
        val emp = currentEmpireOrWarn() ?: return
        val alliance = currentAlliance.value ?: return
        runAction {
            allianceRepository.resolveRally(emp, alliance, rally)
                .onSuccess { postMessage(it) }
                .onFailure { postMessage(it.localizedMessage ?: "Could not resolve rally.") }
        }
    }

    fun requestAllianceAid(resourceType: ResourceType, amount: Long) {
        val emp = currentEmpireOrWarn() ?: return
        val alliance = currentAlliance.value ?: return
        runAction {
            allianceRepository.requestAid(emp, alliance, resourceType, amount)
                .onSuccess { postMessage("Aid request posted for ${formatCompact(amount)} ${resourceType.displayName}.") }
                .onFailure { postMessage(it.localizedMessage ?: "Could not request aid.") }
        }
    }

    fun donateAllianceAid(request: ResourceAidRequest) {
        val emp = currentEmpireOrWarn() ?: return
        val alliance = currentAlliance.value ?: return
        runAction {
            allianceRepository.donateAid(emp, alliance, request)
                .onSuccess { postMessage("Aid dispatched! +45 Honor & +75 Alliance Tech XP") }
                .onFailure { postMessage(it.localizedMessage ?: "Unable to donate aid.") }
        }
    }

    fun inviteLord(target: RealmKingdom) {
        val emp = currentEmpireOrWarn() ?: return
        val alliance = currentAlliance.value ?: return
        runAction {
            allianceRepository.inviteLord(emp, alliance, target)
                .onSuccess { postMessage("Invitation sent to ${target.lordName}!") }
                .onFailure { postMessage(it.localizedMessage ?: "Unable to send invite.") }
        }
    }

    fun toggleOfficer(targetUid: String) {
        val alliance = currentAlliance.value ?: return
        runAction {
            allianceRepository.toggleOfficer(alliance, targetUid)
                .onSuccess { postMessage(it) }
                .onFailure { postMessage(it.localizedMessage ?: "Role change failed.") }
        }
    }

    fun transferLeadership(newLeaderUid: String) {
        val alliance = currentAlliance.value ?: return
        runAction {
            allianceRepository.transferLeadership(alliance, newLeaderUid)
                .onSuccess { postMessage("Alliance crown transferred.") }
                .onFailure { postMessage(it.localizedMessage ?: "Transfer failed.") }
        }
    }

    fun kickMember(targetUid: String, targetPower: Long) {
        val alliance = currentAlliance.value ?: return
        runAction {
            allianceRepository.kickMember(alliance, targetUid, targetPower)
                .onSuccess { postMessage("Member removed from alliance.") }
                .onFailure { postMessage(it.localizedMessage ?: "Removal failed.") }
        }
    }

    fun renameLord(newName: String) {
        runAction {
            empireRepository.renameLord(newName)
                .onSuccess { postMessage("Royal decree proclaimed: $newName") }
                .onFailure { postMessage(it.localizedMessage ?: "Rename failed.") }
        }
    }

    suspend fun loadProfile(playerId: String): Result<LordProfile> = profileRepository.fetch(playerId)

    fun setLordSkin(skin: com.example.data.LordSkin) {
        runAction {
            profileRepository.setLordSkin(skin.name).onFailure { postMessage(it.localizedMessage ?: "Couldn't change your lord.") }
        }
    }

    fun setMotto(motto: String) {
        runAction {
            empireRepository.setMotto(motto)
                .onSuccess { postMessage("Your motto is carved above the gate.") }
                .onFailure { postMessage(it.localizedMessage ?: "Could not change your motto.") }
        }
    }

    fun uploadAvatar(context: android.content.Context, uri: android.net.Uri) {
        val appContext = context.applicationContext
        runAction {
            postMessage("Painting your likeness…")
            val bytes = runCatching {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                    com.example.data.AvatarImage.prepare(appContext, uri)
                }
            }.getOrElse {
                postMessage(it.localizedMessage ?: "Couldn't read that picture.")
                return@runAction
            }
            empireRepository.uploadAvatar(bytes)
                .onSuccess { postMessage("Your portrait hangs in the great hall.") }
                .onFailure { postMessage(it.localizedMessage ?: "Upload failed.") }
        }
    }

    fun setAvatar(avatar: String) {
        runAction {
            empireRepository.setAvatar(avatar)
                .onSuccess { postMessage("Your new likeness hangs in the great hall.") }
                .onFailure { postMessage(it.localizedMessage ?: "Could not change your avatar.") }
        }
    }

    fun activatePeaceShield() = activateShield(8)

    /** Add an 8h, 24h or 3-day Peace Shield on top of the current one. */
    fun activateShield(hours: Int) {
        currentEmpireOrWarn() ?: return
        runAction {
            empireRepository.activateShield(hours)
                .onSuccess { postMessage(if (hours >= 72) "Peace Shield extended by 3 days!" else "Peace Shield extended by $hours hours!") }
                .onFailure { postMessage(it.localizedMessage ?: "Cannot activate Peace Shield.") }
        }
    }

    // ------------------------------------------------------------------ strongholds & pacts

    fun foundStronghold(x: Long, y: Long) {
        runAction {
            strongholdRepository.foundStronghold(x, y, _viewedRealmId.value.takeIf { isVisiting() })
                .onSuccess { postMessage("Stronghold raised at ($x, $y)! Send troops to garrison it.") }
                .onFailure { postMessage(it.localizedMessage ?: "Could not found the stronghold.") }
        }
    }

    fun reinforceStronghold(stronghold: Stronghold, army: Army) {
        dispatchMarch(
            "REINFORCE", "STRONGHOLD", stronghold.id, stronghold.displayName,
            stronghold.coordX, stronghold.coordY, army
        )
    }

    fun withdrawGarrison(stronghold: Stronghold) {
        runAction {
            strongholdRepository.withdrawGarrison(stronghold)
                .onSuccess { postMessage("Your garrison has marched home.") }
                .onFailure { postMessage(it.localizedMessage ?: "Could not withdraw troops.") }
        }
    }

    fun callForAid(message: String) {
        runAction {
            strongholdRepository.callForAid(message)
                .onSuccess { postMessage("Call for aid sounded! Any kingdom can now send relief.") }
                .onFailure { postMessage(it.localizedMessage ?: "Could not call for aid.") }
        }
    }

    fun endCallForAid() {
        runAction {
            strongholdRepository.endCallForAid()
                .onSuccess { postMessage("Call for aid lowered.") }
                .onFailure { postMessage(it.localizedMessage ?: "Could not lower the call.") }
        }
    }

    fun proposePact(alliance: Alliance) {
        runAction {
            strongholdRepository.proposePact(alliance.id)
                .onSuccess { postMessage("Pact offered to [${alliance.tag}].") }
                .onFailure { postMessage(it.localizedMessage ?: "Could not propose the pact.") }
        }
    }

    fun respondPact(pact: AlliancePact, accept: Boolean) {
        runAction {
            strongholdRepository.respondPact(pact, accept)
                .onSuccess { postMessage(if (accept) "Pact sealed with [${pact.otherTag}]!" else "Pact declined.") }
                .onFailure { postMessage(it.localizedMessage ?: "Could not answer the pact.") }
        }
    }

    fun endPact(pact: AlliancePact) {
        runAction {
            strongholdRepository.endPact(pact)
                .onSuccess { postMessage("Pact with [${pact.otherTag}] ended.") }
                .onFailure { postMessage(it.localizedMessage ?: "Could not end the pact.") }
        }
    }

    private fun runAction(block: suspend () -> Unit) {
        viewModelScope.launch {
            _isBusy.value = true
            try {
                block()
            } finally {
                _isBusy.value = false
            }
        }
    }

    private companion object {
        const val TAG = "CrownfallVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
