package com.example.ui

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.View
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Construction
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.SportsMartialArts
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.R
import com.example.data.trainQueue
import com.example.data.trainingIn
import com.example.data.liveTrainQueues
import com.example.data.Alliance
import com.example.data.BuildingType
import com.example.data.GameCatalog
import com.example.data.PlayerEmpire
import com.example.data.ResourceCost
import com.example.data.ResourceType
import com.example.data.TroopType
import com.example.data.ResearchType
import com.example.data.formatCompact
import com.example.data.formatCountdown
import com.example.ui.theme.BasaltSlate
import com.example.ui.theme.CrownGold
import com.example.ui.theme.DarkInkOnGold
import com.example.ui.theme.EmberCrimson
import com.example.ui.theme.EtchedSteel
import com.example.ui.theme.ForgedIron
import com.example.ui.theme.GildedHighlight
import com.example.ui.theme.IvoryOnCrimson
import com.example.ui.theme.MonoStatStyle
import com.example.ui.theme.ParchmentIvory
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.ByteArrayInputStream

private const val DIORAMA_HOST = "citadel.crownfall.local"
// Painted citadel. The older 3D scene (index.html) is still bundled as a fallback.
private const val DIORAMA_ENTRY_URL = "https://$DIORAMA_HOST/assets/painted.html"
private const val BRIDGE_NAME = "CrownfallBridge"

/** Files under assets/citadel/ may be served by type; anything else is refused. */
private val LOCAL_ASSET_TYPES = mapOf(
    "html" to "text/html",
    "js" to "application/javascript",
    "css" to "text/css",
    "png" to "image/png",
    "jpg" to "image/jpeg",
    "jpeg" to "image/jpeg",
    "webp" to "image/webp",
    "json" to "application/json"
)

private fun localAssetMime(fileName: String): String? {
    if (fileName.isBlank() || fileName.contains("..") || fileName.startsWith("/")) return null
    if (!fileName.matches(Regex("[A-Za-z0-9_./-]+"))) return null
    return LOCAL_ASSET_TYPES[fileName.substringAfterLast('.', "").lowercase()]
}

private val ALLOWED_CDN_HOSTS = setOf(
    "cdn.jsdelivr.net",
    "unpkg.com"
)

private class CitadelDioramaBridge(
    private val onBuildingTappedCallback: (BuildingType) -> Unit,
    private val onBuildingActionCallback: (BuildingType, String) -> Unit,
    private val onHarvestTappedCallback: (ResourceType) -> Unit,
    private val onDioramaReadyCallback: () -> Unit,
    private val onPlotActionCallback: (BuildingType, Int, String) -> Unit = { _, _, _ -> }
) {
    private val mainHandler = Handler(Looper.getMainLooper())

    @JavascriptInterface
    fun onBuildingTapped(rawKey: String?) {
        val building = rawKey?.let { BuildingType.fromRaw(it) } ?: return
        mainHandler.post { onBuildingTappedCallback(building) }
    }

    /** A bubble above a building was tapped: INFO, UPGRADE, SPEEDUP or RECRUIT. */
    @JavascriptInterface
    fun onBuildingAction(rawKey: String?, action: String?) {
        val (building, n) = rawKey?.let { com.example.data.Plots.parse(it) } ?: return
        val act = action?.takeIf { it in setOf("INFO", "UPGRADE", "SPEEDUP", "RECRUIT", "RESEARCH", "REPORTS", "HEAL", "FORGE", "HEROES", "EMBASSY", "HELP", "CHESTS", "TRAPS", "TROOPS", "ASKHELP_BUILD", "ASKHELP_BUILD2", "ASKHELP_RESEARCH", "SANCTUM") } ?: return
        // Extra plots on the estate ring (part 85): "FARM3" etc.
        if (n > 1) { mainHandler.post { onPlotActionCallback(building, n, act) }; return }
        mainHandler.post { onBuildingActionCallback(building, act) }
    }

    @JavascriptInterface
    fun onHarvestTapped(rawResource: String?) {
        val resource = ResourceType.entries.firstOrNull { it.name == rawResource } ?: return
        mainHandler.post { onHarvestTappedCallback(resource) }
    }

    @JavascriptInterface
    fun onDioramaReady() {
        mainHandler.post { onDioramaReadyCallback() }
    }
}

private class SandboxedDioramaWebViewClient(
    private val appContext: Context
) : WebViewClient() {

    override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
        // Block all navigation away from the local 3D diorama entry page
        return true
    }

    override fun shouldInterceptRequest(
        view: WebView?,
        request: WebResourceRequest?
    ): WebResourceResponse? {
        val uri = request?.url ?: return forbiddenResponse()
        if (!uri.scheme.equals("https", ignoreCase = true)) {
            return forbiddenResponse()
        }
        val host = uri.host?.lowercase() ?: return forbiddenResponse()

        if (host == DIORAMA_HOST) {
            val path = uri.path ?: return forbiddenResponse()
            val prefix = "/assets/"
            if (!path.startsWith(prefix)) return forbiddenResponse()
            val fileName = path.removePrefix(prefix)
            val mime = localAssetMime(fileName) ?: return forbiddenResponse()
            return try {
                val stream = appContext.assets.open("citadel/$fileName")
                WebResourceResponse(mime, "UTF-8", stream)
            } catch (_: Exception) {
                forbiddenResponse()
            }
        }

        // Allow only Three.js UMD script fetches from approved HTTPS CDNs
        if (host in ALLOWED_CDN_HOSTS) {
            return null
        }

        return forbiddenResponse()
    }

    private fun forbiddenResponse(): WebResourceResponse = WebResourceResponse(
        "text/plain",
        "UTF-8",
        403,
        "Forbidden",
        emptyMap(),
        ByteArrayInputStream(ByteArray(0))
    )
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun CitadelScreen(
    empire: PlayerEmpire,
    alliance: Alliance?,
    nowEpochMs: Long,
    perResourceLastHarvestMs: Map<ResourceType, Long>,
    onCollectTribute: ((ResourceCost) -> Unit) -> Unit,
    onCollectSingleResource: (ResourceType, (Long) -> Unit) -> Unit,
    onUpgradeBuilding: (BuildingType) -> Unit,
    onSpeedupBuilding: () -> Unit,
    onSpeedupBuild2: () -> Unit = {},
    onUnpackUpgrade: (BuildingType) -> Unit = {},
    onUpgradePlot: (BuildingType, Int) -> Unit = { _, _ -> },
    onTrainTroops: (TroopType, Long) -> Unit,
    onSpeedupTraining: (TroopType?) -> Unit,
    onStartResearch: (ResearchType) -> Unit = {},
    onSpeedupResearch: () -> Unit = {},
    onOpenScoutReports: () -> Unit = {},
    onOpenQuests: () -> Unit = {},
    onOpenCampaign: () -> Unit = {},
    onOpenEvents: () -> Unit = {},
    onHealWounded: () -> Unit = {},
    onStartHeal: (Map<String, Long>) -> Unit = {},
    onQuickHealAll: (Map<String, Long>) -> Unit = {},
    embassy: com.example.data.EmbassyState = com.example.data.EmbassyState(),
    onLoadEmbassy: () -> Unit = {},
    onOpenAllianceTech: () -> Unit = {},
    onFinishTraps: () -> Unit = {},
    onRepairTraps: () -> Unit = {},
    onRecallReinforcement: (hostId: String, hostName: String) -> Unit = { _, _ -> },
    onDismissReinforcement: (playerId: String, name: String) -> Unit = { _, _ -> },
    onHealNow: (Map<String, Long>) -> Unit = {},
    onSpeedupHeal: () -> Unit = {},
    onPromoteTroops: (TroopType) -> Unit = {},
    onUpgradeTroops: (TroopType, Int, Int, Long) -> Unit = { _, _, _, _ -> },
    /** Part 120: Troop Details (the Drill Yard flag) and march formations. */
    onSaveFormation: (Int, String, com.example.data.Army?) -> Unit = { _, _, _ -> },
    upkeepPerHour: Double? = null,
    onLoadUpkeep: () -> Unit = {},
    armory: ArmoryActions = ArmoryActions(),
    help: com.example.data.AllianceHelpActions = com.example.data.AllianceHelpActions(),
    onBuildTraps: (com.example.data.TrapType, Long) -> Unit = { _, _ -> },
    hudPadding: androidx.compose.foundation.layout.PaddingValues = androidx.compose.foundation.layout.PaddingValues(0.dp),
    onQuickTrain: (TroopType, Long) -> Unit = { _, _ -> },
    onTrainTier: (TroopType, Long, Int) -> Unit = { t, n, _ -> onTrainTroops(t, n) },
    onQuickTrainTier: (TroopType, Long, Int) -> Unit = { t, n, _ -> onQuickTrain(t, n) },
    myMarches: List<com.example.data.WorldMarch> = emptyList(),
    onOpenRealm: () -> Unit = {},
    onOpenTalents: () -> Unit = {},
    onOpenHeroes: () -> Unit = {},
    onRepairWall: () -> Unit = {},
    onReviveSanctuary: () -> Unit = {},
    onOpenVip: () -> Unit = {},
    onOpenTavern: () -> Unit = {},
    onOpenSanctum: () -> Unit = {}
) {
    val scope = rememberCoroutineScope()
    var selectedBuilding by remember { mutableStateOf<BuildingType?>(null) }
    var infoBuilding by remember { mutableStateOf<BuildingType?>(null) }
    var troopsOpen by remember { mutableStateOf(false) }   // part 120: Troop Details
    var upgradeOf by remember { mutableStateOf<Pair<BuildingType, Int>?>(null) }   // the Upgrade bubble's page
    var researchOpen by remember { mutableStateOf(false) }
    var healOpen by remember { mutableStateOf(false) }
    var forgeOpen by remember { mutableStateOf(false) }
    var embassyOpen by remember { mutableStateOf(false) }
    var allianceHelpOpen by remember { mutableStateOf(false) }
    var hallTroop by remember { mutableStateOf<TroopType?>(null) }
    var quickOpen by remember { mutableStateOf(false) }
    var pillsOpen by rememberSaveable { mutableStateOf(false) }
    var dioramaReady by remember { mutableStateOf(false) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    // First-time tutorial (part 126): the finger in the city, and marking steps done when the player acts
    val tutorialCtx = androidx.compose.ui.platform.LocalContext.current
    fun tutorialDid(step: com.example.data.TutorialStep) = com.example.data.Tutorial.mark(tutorialCtx, step)
    val tutorialFocus = com.example.data.Tutorial.focus.value
    LaunchedEffect(tutorialFocus, dioramaReady, webViewRef) {
        val wv = webViewRef ?: return@LaunchedEffect
        if (!dioramaReady) return@LaunchedEffect
        val t = com.example.data.Tutorial.cityTarget(tutorialFocus)
        val js = if (t == null) "null, null" else "${JSONObject.quote(t.first)}, ${JSONObject.quote(t.second)}"
        wv.evaluateJavascript("window.CrownfallDiorama && window.CrownfallDiorama.tutorialPoint && window.CrownfallDiorama.tutorialPoint($js);", null)
    }

    val latestCollectSingle by rememberUpdatedState(onCollectSingleResource)

    // What each bubble does. Kept fresh so it always sees the latest empire state.
    val latestBuildingAction by rememberUpdatedState { bType: BuildingType, action: String ->
        val now = System.currentTimeMillis()
        val upgradingThis = empire.activeBuildKey == bType.name && empire.activeBuildEndsAtMs > now
        val trainingHere = empire.trainingIn(bType, now)
        when (action) {
            "UPGRADE" -> { upgradeOf = bType to 1 }
            "SPEEDUP" -> {
                if (upgradingThis) onSpeedupBuilding()
                else if (empire.build2Key == bType.name && empire.build2EndsAtMs > now) onSpeedupBuild2()
                else if (trainingHere != null) onSpeedupTraining(trainingHere.troop)
                else if (bType == BuildingType.ACADEMY && empire.activeResearchKey.isNotBlank()) onSpeedupResearch()
                else if (bType == BuildingType.HOSPITAL && com.example.data.Fortifications.isHealing(empire, now)) healOpen = true
                else { selectedBuilding = bType }
            }
            "INFO" -> { infoBuilding = bType }
            "RESEARCH" -> { researchOpen = true }
            "HEAL" -> { healOpen = true }
            "FORGE" -> { forgeOpen = true }   // the Blacksmith Forge's own bubble opens the Armory
            "HEROES" -> onOpenHeroes()
            "EMBASSY" -> { onLoadEmbassy(); help.onLoad(); embassyOpen = true }
            "HELP" -> { help.onLoad(); allianceHelpOpen = true }
            "ASKHELP_BUILD", "ASKHELP_BUILD2", "ASKHELP_RESEARCH" -> help.onRequest(action.removePrefix("ASKHELP_"))   // issue #186
            "CHESTS" -> help.onOpenChests()
            "SANCTUM" -> onOpenSanctum()   // part 135
            "TRAPS" -> { selectedBuilding = BuildingType.WALL }   // the Wall's panel builds and repairs traps
            "TROOPS" -> { troopsOpen = true }   // the Drill Yard flag / Troops bubble (part 120)
            "REPORTS" -> onOpenScoutReports()
            "RECRUIT" -> {
                val troops = GameCatalog.troopTypesFor(bType)
                if (troops.isNotEmpty()) hallTroop = troops.firstOrNull { empire.trainQueue(it) != null } ?: troops.first()
                else selectedBuilding = bType
            }
            else -> { selectedBuilding = bType }
        }
        Unit
    }

    // Taps on the extra plots around the town (part 85).
    val latestPlotAction by rememberUpdatedState { bType: BuildingType, n: Int, action: String ->
        val now = System.currentTimeMillis()
        val key = com.example.data.Plots.key(bType, n)
        when (action) {
            "UPGRADE" -> { upgradeOf = bType to n }
            "TROOPS" -> { troopsOpen = true }
            "ASKHELP_BUILD", "ASKHELP_BUILD2" -> help.onRequest(action.removePrefix("ASKHELP_"))   // issue #186
            "SPEEDUP" -> when {
                empire.activeBuildKey == key && empire.activeBuildEndsAtMs > now -> onSpeedupBuilding()
                empire.build2Key == key && empire.build2EndsAtMs > now -> onSpeedupBuild2()
                else -> selectedBuilding = bType
            }
            else -> selectedBuilding = bType    // the drawer lists every plot of this building
        }
        Unit
    }

    fun pushHarvestPopup(resourceType: ResourceType, amount: Long) {
        if (amount <= 0L) return
        val wv = webViewRef ?: return
        val resJson = JSONObject.quote(resourceType.name)
        val txtJson = JSONObject.quote("+${formatCompact(amount)}")
        wv.evaluateJavascript(
            "window.CrownfallDiorama && window.CrownfallDiorama.showHarvestPopup($resJson, $txtJson);",
            null
        )
    }

    val bridge = remember {
        CitadelDioramaBridge(
            onBuildingTappedCallback = { bType ->
                selectedBuilding = bType
            },
            onBuildingActionCallback = { bType, action ->
                latestBuildingAction(bType, action)
            },
            onHarvestTappedCallback = { resType ->
                latestCollectSingle(resType) { harvested ->
                    pushHarvestPopup(resType, harvested)
                }
            },
            onDioramaReadyCallback = {
                dioramaReady = true
            },
            onPlotActionCallback = { bType, n, action ->
                latestPlotAction(bType, n, action)
            }
        )
    }

    val pendingAll = GameCatalog.accruedPendingResources(
        empire = empire,
        alliance = alliance,
        nowEpochMs = nowEpochMs,
        perResourceLastHarvestMs = perResourceLastHarvestMs
    )
    val totalPending = pendingAll.food + pendingAll.timber + pendingAll.stone + pendingAll.gold
    val courtyardDesc = stringResource(R.string.cd_courtyard_canvas)

    // Synchronize live empire building levels, timers, upgrade indicators & pending harvest amounts to 3D diorama
    LaunchedEffect(
        dioramaReady,
        empire,
        alliance,
        nowEpochMs,
        perResourceLastHarvestMs,
        selectedBuilding,
        help.requests
    ) {
        val wv = webViewRef
        if (!dioramaReady || wv == null) return@LaunchedEffect
        val stateJson = buildDioramaStateJson(
            empire = empire,
            pendingAll = pendingAll,
            nowEpochMs = nowEpochMs,
            selectedBuilding = selectedBuilding,
            helps = help.canHelp.size,
            chests = help.chests,
            help = help
        )
        wv.evaluateJavascript(
            "window.CrownfallDiorama && window.CrownfallDiorama.updateState($stateJson);",
            null
        )
    }

    // Issue #186: know whether you've already asked for help, so the Help bubble hides once you have.
    LaunchedEffect(empire.allianceId, empire.activeBuildKey, empire.build2Key, empire.activeResearchKey) {
        if (empire.allianceId.isNotBlank()) help.onLoad()
    }

    DisposableEffect(Unit) {
        onDispose {
            val wv = webViewRef
            webViewRef = null
            if (wv != null) {
                wv.removeJavascriptInterface(BRIDGE_NAME)
                wv.stopLoading()
                wv.loadUrl("about:blank")
                wv.destroy()
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF9FC2DE))
    ) {
        // 1. Hardware-Accelerated Three.js 3D WebGL Alpine Castle Diorama
        AndroidView(
            modifier = Modifier
                .fillMaxSize()
                .semantics { contentDescription = courtyardDesc }
                .testTag("citadel_courtyard_canvas"),
            factory = { ctx ->
                WebView(ctx).apply {
                    setLayerType(View.LAYER_TYPE_HARDWARE, null)
                    setBackgroundColor(android.graphics.Color.parseColor("#9FC2DE"))
                    isVerticalScrollBarEnabled = false
                    isHorizontalScrollBarEnabled = false
                    overScrollMode = View.OVER_SCROLL_NEVER

                    settings.apply {
                        javaScriptEnabled = true
                        domStorageEnabled = false
                        allowFileAccess = false
                        allowContentAccess = false
                        @Suppress("DEPRECATION")
                        allowFileAccessFromFileURLs = false
                        @Suppress("DEPRECATION")
                        allowUniversalAccessFromFileURLs = false
                        mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                        setSupportZoom(false)
                        builtInZoomControls = false
                        displayZoomControls = false
                        mediaPlaybackRequiresUserGesture = true
                    }

                    webViewClient = SandboxedDioramaWebViewClient(ctx.applicationContext)
                    addJavascriptInterface(bridge, BRIDGE_NAME)
                    loadUrl(DIORAMA_ENTRY_URL)
                    webViewRef = this
                }
            }
        )

        // 2. Top-Left Floating Queue Timer Pills (Construction, Training, Research).
        // Issue #178: folded by default into one small chip (count + soonest timer), so they don't cover the city.
        val pills = buildList {
            if (empire.activeBuildKey.isNotBlank() && empire.activeBuildEndsAtMs > nowEpochMs) {
                val bType = BuildingType.fromRaw(empire.activeBuildKey)
                add(QueuePill("build", Icons.Filled.Construction, com.example.data.Plots.name(empire.activeBuildKey), empire.activeBuildEndsAtMs, CrownGold,
                    { (bType ?: com.example.data.Plots.parse(empire.activeBuildKey)?.first)?.let { selectedBuilding = it } }, onSpeedupBuilding,
                    "courtyard_queue_build_speedup"))
            }
            if (empire.build2Key.isNotBlank() && empire.build2EndsAtMs > nowEpochMs) {   // the 2nd builder (part 61)
                val b2 = BuildingType.fromRaw(empire.build2Key)
                add(QueuePill("build2", Icons.Filled.Construction, "2nd: " + com.example.data.Plots.name(empire.build2Key), empire.build2EndsAtMs, CrownGold,
                    { (b2 ?: com.example.data.Plots.parse(empire.build2Key)?.first)?.let { selectedBuilding = it } }, onSpeedupBuild2,
                    "courtyard_queue_build2_speedup"))
            }
            empire.liveTrainQueues(nowEpochMs).forEach { q ->   // part 130: a pill per training building
                add(QueuePill("train_${q.troop.name}", Icons.Filled.SportsMartialArts, "${q.qty} ${q.troop.displayName.substringBefore(" ")}", q.endsAtMs, EmberCrimson,
                    { selectedBuilding = q.troop.building }, { onSpeedupTraining(q.troop) }, "courtyard_queue_train_speedup_${q.troop.name}"))
            }
            if (empire.activeResearchKey.isNotBlank() && empire.activeResearchEndsAtMs > nowEpochMs) {
                add(QueuePill("research", Icons.Filled.School, ResearchType.fromRaw(empire.activeResearchKey)?.title ?: "Research", empire.activeResearchEndsAtMs,
                    Color(0xFF3FA0E8), { researchOpen = true }, onSpeedupResearch, "courtyard_queue_research_speedup"))
            }
        }.sortedBy { it.endsAtMs }
        if (pills.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(top = hudPadding.calculateTopPadding())
                    .padding(start = 12.dp, top = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (pillsOpen) pills.forEach { q ->
                    FloatingQueuePill(
                        icon = q.icon,
                        title = q.title,
                        countdown = formatCountdown(q.endsAtMs - nowEpochMs),
                        accentColor = q.color,
                        onBodyClick = q.onBody,
                        onSpeedupClick = q.onSpeedup,
                        speedupTag = q.tag
                    )
                }
                // Folded: one small chip with how many timers run and the soonest one; tap to unfold.
                Surface(
                    color = BasaltSlate.copy(alpha = 0.92f),
                    border = BorderStroke(1.dp, pills.first().color.copy(alpha = 0.7f)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.clickable { pillsOpen = !pillsOpen }.testTag("courtyard_queue_toggle")
                ) {
                    Text(
                        if (pillsOpen) "▴ Hide timers"
                        else "⏳ ${pills.size} · ${formatCountdown(pills.first().endsAtMs - nowEpochMs)} ▾",
                        color = CrownGold, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }
        }

        // Resources now bank themselves (part 36): no Collect All button.

        // Daily quests button (top-right), with a red dot for anything ready to collect
        TutorialSpot(
            active = com.example.data.Tutorial.focus.value == com.example.data.TutorialStep.QUESTS, from = FingerFrom.LEFT,
            modifier = Modifier.align(Alignment.TopEnd).padding(top = hudPadding.calculateTopPadding()).padding(top = 12.dp, end = 12.dp)
        ) {
            QuestsButton(
                badge = com.example.data.Daily.badge(empire, nowEpochMs),
                onClick = onOpenQuests,
                label = "Quests"
            )
        }
        // The Event Center (part 118): every scheduled event on one calendar; Campaign lives there too
        QuestsButton(
            badge = 0,
            onClick = onOpenEvents,
            icon = "🏆",
            label = "Events",
            modifier = Modifier.align(Alignment.TopEnd).padding(top = hudPadding.calculateTopPadding()).padding(top = 98.dp, end = 12.dp)
        )

        // Quick Find: the overview tab on the left edge
        val todoCount = remember(empire, nowEpochMs / 5000, myMarches) {
            com.example.data.QuickFind.todo(empire, nowEpochMs, myMarches).count { it.state == com.example.data.QuickState.READY || it.state == com.example.data.QuickState.IDLE }
        }
        if (!quickOpen) QuickFindHandle(todoCount, open = false, onClick = { quickOpen = true },
            modifier = Modifier.align(Alignment.CenterStart).padding(top = 120.dp))

        // 4. Bottom-Right Camera Controls (Zoom +, Zoom -, Recenter)
        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(bottom = hudPadding.calculateBottomPadding())
                .padding(end = 14.dp, bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CourtyardCameraButton(
                icon = Icons.Filled.Add,
                contentDesc = stringResource(R.string.zoom_in),
                tag = "courtyard_zoom_in",
                onClick = {
                    webViewRef?.evaluateJavascript(
                        "window.CrownfallDiorama && window.CrownfallDiorama.zoomIn();",
                        null
                    )
                }
            )
            CourtyardCameraButton(
                icon = Icons.Filled.Remove,
                contentDesc = stringResource(R.string.zoom_out),
                tag = "courtyard_zoom_out",
                onClick = {
                    webViewRef?.evaluateJavascript(
                        "window.CrownfallDiorama && window.CrownfallDiorama.zoomOut();",
                        null
                    )
                }
            )
            CourtyardCameraButton(
                icon = Icons.Filled.CenterFocusStrong,
                contentDesc = stringResource(R.string.recenter_keep),
                tag = "courtyard_recenter",
                accentGold = true,
                onClick = {
                    webViewRef?.evaluateJavascript(
                        "window.CrownfallDiorama && window.CrownfallDiorama.recenter();",
                        null
                    )
                }
            )
        }

        // Quick Find panel, over everything in the citadel
        QuickFindPanel(
            visible = quickOpen,
            empire = empire,
            nowMs = nowEpochMs,
            myMarches = myMarches,
            topPad = hudPadding.calculateTopPadding(),
            bottomPad = hudPadding.calculateBottomPadding(),
            onClose = { quickOpen = false },
            onGo = { a ->
                quickOpen = false
                when (a) {
                    is com.example.data.QuickAction.Building -> selectedBuilding = a.type
                    is com.example.data.QuickAction.Hall -> hallTroop = a.troop
                    com.example.data.QuickAction.Research -> researchOpen = true
                    com.example.data.QuickAction.Quests -> onOpenQuests()
                    com.example.data.QuickAction.Campaign -> onOpenCampaign()
                    com.example.data.QuickAction.Events -> onOpenEvents()
                    com.example.data.QuickAction.Realm -> onOpenRealm()
                    com.example.data.QuickAction.Talents -> onOpenTalents()
                    com.example.data.QuickAction.Vip -> onOpenVip()
                    com.example.data.QuickAction.Tavern -> onOpenTavern()
                }
            }
        )
    }

    infoBuilding?.let { b -> BuildingInfoScreen(building = b, empire = empire, onDismiss = { infoBuilding = null }) }
    if (troopsOpen) TroopDetailsScreen(empire = empire, marches = myMarches, upkeepPerHour = upkeepPerHour, onLoadUpkeep = onLoadUpkeep,
        onUpgrade = onUpgradeTroops, onSaveFormation = onSaveFormation, onDismiss = { troopsOpen = false })
    upgradeOf?.let { (b, n) ->
        val key = com.example.data.Plots.key(b, n)
        BuildingUpgradeScreen(
            building = b, empire = empire, nowEpochMs = nowEpochMs, plot = n,
            onUpgrade = { tutorialDid(com.example.data.TutorialStep.BUILD); if (n > 1) onUpgradePlot(b, n) else onUpgradeBuilding(b) },
            onUnpackUpgrade = { tutorialDid(com.example.data.TutorialStep.BUILD); if (n > 1) onUpgradePlot(b, n) else onUnpackUpgrade(b) },
            onSpeedup = { if (empire.build2Key == key && empire.build2EndsAtMs > System.currentTimeMillis()) onSpeedupBuild2() else onSpeedupBuilding() },
            onDismiss = { upgradeOf = null }
        )
    }
    if (researchOpen) {
        ResearchScreen(
            empire = empire,
            nowEpochMs = nowEpochMs,
            onStart = onStartResearch,
            onSpeedup = onSpeedupResearch,
            onDismiss = { researchOpen = false },
            help = help
        )
    }

    // 5. Contextual Native Material 3 Slide-Up Building Drawer
    val openBuilding = selectedBuilding
    if (openBuilding != null) {
        CitadelBuildingDrawer(
            building = openBuilding,
            empire = empire,
            alliance = alliance,
            nowEpochMs = nowEpochMs,
            perResourceLastHarvestMs = perResourceLastHarvestMs,
            onDismiss = { selectedBuilding = null },
            onUpgradeBuilding = onUpgradeBuilding,
            onSpeedupBuilding = onSpeedupBuilding,
            onSpeedupBuild2 = onSpeedupBuild2,
            onUnpackUpgrade = onUnpackUpgrade,
            onUpgradePlot = onUpgradePlot,
            onTrainTroops = onTrainTroops,
            onSpeedupTraining = onSpeedupTraining,
            onOpenResearch = { selectedBuilding = null; researchOpen = true },
            onOpenScoutReports = { selectedBuilding = null; onOpenScoutReports() },
            onHealWounded = onHealWounded,
            onOpenHospital = { selectedBuilding = null; healOpen = true },
            onOpenEmbassy = { selectedBuilding = null; onLoadEmbassy(); help.onLoad(); embassyOpen = true },
            onOpenAllianceTech = { selectedBuilding = null; onOpenAllianceTech() },
            help = help,
            onOpenHeroes = { selectedBuilding = null; onOpenHeroes() },
            onRepairWall = onRepairWall,
            onReviveSanctuary = onReviveSanctuary,
            onFinishTraps = onFinishTraps,
            onRepairTraps = onRepairTraps,
            onPromoteTroops = onPromoteTroops,
            onOpenTrainingHall = { t -> selectedBuilding = null; hallTroop = t },
            armory = armory,
            onBuildTraps = onBuildTraps,
            onCollectSingleResource = { resType ->
                onCollectSingleResource(resType) { harvested ->
                    pushHarvestPopup(resType, harvested)
                }
            }
        )
    }
    if (embassyOpen) {
        EmbassyScreen(
            state = embassy,
            help = help,
            onRecall = onRecallReinforcement,
            onSendHome = onDismissReinforcement,
            onDismiss = { embassyOpen = false }
        )
    }
    if (allianceHelpOpen) AllianceHelpScreen(help, nowEpochMs, onDismiss = { allianceHelpOpen = false })
    if (forgeOpen) ArmoryScreen(empire, armory, onDismiss = { forgeOpen = false })
    if (healOpen) {
        HospitalHealScreen(
            empire = empire, nowEpochMs = nowEpochMs,
            onHeal = { healOpen = false; onStartHeal(it) },
            onHealNow = { healOpen = false; onHealNow(it) },
            onSpeedup = onSpeedupHeal,
            onDismiss = { healOpen = false },
            onQuickHealAll = { healOpen = false; onQuickHealAll(it) }
        )
    }
    hallTroop?.let { t ->
        TrainingHallScreen(
            empire = empire, nowEpochMs = nowEpochMs, start = t,
            onTrain = { tr, q, tier -> tutorialDid(com.example.data.TutorialStep.TRAIN); onTrainTier(tr, q, tier) },
            onQuickTrain = { tr, q, tier -> tutorialDid(com.example.data.TutorialStep.TRAIN); onQuickTrainTier(tr, q, tier) },
            onSpeedup = { tr -> onSpeedupTraining(tr) },
            onPromote = onPromoteTroops, onDismiss = { hallTroop = null }, onUpgrade = onUpgradeTroops
        )
    }
}

/** What a floating task bubble over a building says: "Healing… 337" and its countdown. */
internal data class DioramaTask(val text: String, val icon: String, val countdown: String, val action: String)

internal fun dioramaTask(empire: PlayerEmpire, b: BuildingType, nowMs: Long): DioramaTask? {
    val F = com.example.data.Fortifications
    return when {
        b == BuildingType.HOSPITAL && F.isHealing(empire, nowMs) ->
            DioramaTask("Healing… ${formatCompact(F.healingTotal(empire))}", "HEAL", formatCountdown(empire.healEndsAtMs - nowMs), "HEAL")
        b == BuildingType.HOSPITAL && F.woundedTotal(empire) > 0 ->
            DioramaTask("${formatCompact(F.woundedTotal(empire))} wounded", "HEAL", "Tap to heal", "HEAL")
        b == BuildingType.ACADEMY && empire.activeResearchKey.isNotBlank() && empire.activeResearchEndsAtMs > nowMs ->
            DioramaTask("Researching…", "RESEARCH", formatCountdown(empire.activeResearchEndsAtMs - nowMs), "RESEARCH")
        empire.trainingIn(b, nowMs) != null -> empire.trainingIn(b, nowMs)!!.let { q ->
            DioramaTask("Training… ${formatCompact(q.qty)}", "RECRUIT", formatCountdown(q.endsAtMs - nowMs), "RECRUIT") }
        else -> null
    }
}

/**
 * Issue #186: while a building upgrades (either builder) or the Academy researches, a "Help" bubble over it asks the
 * alliance for help, until you've asked. Only in an alliance.
 */
internal fun askHelpTask(empire: PlayerEmpire, key: String, help: com.example.data.AllianceHelpActions, nowMs: Long): DioramaTask? {
    if (empire.allianceId.isBlank()) return null
    fun asked(kind: String) = help.requests.any { it.playerId == help.myId && it.kind == kind }
    return when {
        empire.activeBuildKey == key && empire.activeBuildEndsAtMs > nowMs && !asked("BUILD") ->
            DioramaTask("Ask for help", "HELP", formatCountdown(empire.activeBuildEndsAtMs - nowMs), "ASKHELP_BUILD")
        empire.build2Key == key && empire.build2EndsAtMs > nowMs && !asked("BUILD2") ->
            DioramaTask("Ask for help", "HELP", formatCountdown(empire.build2EndsAtMs - nowMs), "ASKHELP_BUILD2")
        key == BuildingType.ACADEMY.name && empire.activeResearchKey.isNotBlank() && empire.activeResearchEndsAtMs > nowMs && !asked("RESEARCH") ->
            DioramaTask("Ask for help", "HELP", formatCountdown(empire.activeResearchEndsAtMs - nowMs), "ASKHELP_RESEARCH")
        else -> null
    }
}

private fun buildDioramaStateJson(
    empire: PlayerEmpire,
    pendingAll: ResourceCost,
    nowEpochMs: Long,
    selectedBuilding: BuildingType?,
    helps: Int = 0,
    chests: Long = 0L,
    help: com.example.data.AllianceHelpActions = com.example.data.AllianceHelpActions()
): String {
    val activeBuild = BuildingType.fromRaw(empire.activeBuildKey)
    val buildingsObj = JSONObject()

    for (bType in BuildingType.entries) {
        val level = empire.buildingLevel(bType)
        val isUpgrading = activeBuild == bType && empire.activeBuildEndsAtMs > nowEpochMs
        val remainingMs = (empire.activeBuildEndsAtMs - nowEpochMs).coerceAtLeast(0L)
        val canUpgrade = GameCatalog.canUpgradeBuilding(empire, bType)
        val resType = GameCatalog.resourceTypeFor(bType)
        val pending = when (resType) {
            ResourceType.FOOD -> pendingAll.food
            ResourceType.TIMBER -> pendingAll.timber
            ResourceType.STONE -> pendingAll.stone
            ResourceType.GOLD -> pendingAll.gold
            null -> 0L
        }

        val item = JSONObject().apply {
            put("level", level)
            put("isUpgrading", isUpgrading)
            put("countdown", if (isUpgrading) formatCountdown(remainingMs) else "")
            put("canUpgrade", canUpgrade)
            put("trains", GameCatalog.troopTypesFor(bType).isNotEmpty())
            put("researches", bType == BuildingType.ACADEMY)
            put("scouts", bType == BuildingType.WATCHTOWER)
            put("isResearching", bType == BuildingType.ACADEMY && empire.activeResearchKey.isNotBlank() && empire.activeResearchEndsAtMs > nowEpochMs)
            put(
                "isTraining",
                empire.trainingIn(bType, nowEpochMs) != null
            )
            put("pendingAmount", pending)
            put("pendingFormatted", formatCompact(pending))
            put("heals", bType == BuildingType.HOSPITAL)
            put("forges", bType == BuildingType.FORGE)
            put("heroes", bType == BuildingType.KEEP)
            put("embassy", bType == BuildingType.EMBASSY)
            if (bType == BuildingType.EMBASSY && empire.allianceId.isNotBlank()) {
                put("embassyHelp", true)
                put("helps", helps)
            }
            if (bType == BuildingType.ALLIANCE_HALL && empire.allianceId.isNotBlank()) {
                put("allianceHall", true)
                put("helps", helps)
                put("chests", chests)
            }
            put("traps", bType == BuildingType.WALL)
            if (bType == BuildingType.SANCTUM) {   // part 135: built like a plot, an empty pad until level 1
                put("sanctum", level >= 1)
                put("locked", empire.keepLevel < com.example.data.BuildingCurves.unlockCastle(bType))
                put("unlockAt", com.example.data.BuildingCurves.unlockCastle(bType))
                put("blocker", GameCatalog.upgradeBlocker(empire, bType) ?: "")
            }
            put("isHealing", bType == BuildingType.HOSPITAL && com.example.data.Fortifications.isHealing(empire, nowEpochMs))
            val task = askHelpTask(empire, bType.name, help, nowEpochMs) ?: dioramaTask(empire, bType, nowEpochMs)
            put("task", task?.text ?: "")
            put("taskIcon", task?.icon ?: "")
            put("taskCountdown", task?.countdown ?: "")
            put("taskAction", task?.action ?: "")
        }
        buildingsObj.put(bType.name, item)
    }

    // Extra plots 2-4 for the estate ring (part 85).
    for (kind in com.example.data.Plots.KINDS) {
        for (n in 2..com.example.data.Plots.MAX) {
            val key = com.example.data.Plots.key(kind, n)
            val inQ1 = empire.activeBuildKey == key && empire.activeBuildEndsAtMs > nowEpochMs
            val inQ2 = empire.build2Key == key && empire.build2EndsAtMs > nowEpochMs
            val ends = if (inQ1) empire.activeBuildEndsAtMs else empire.build2EndsAtMs
            val blocker = com.example.data.Plots.blocker(empire, kind, n, nowEpochMs)
            val unlockAt = com.example.data.Plots.unlockCastle(kind, n)
            buildingsObj.put(key, JSONObject().apply {
                put("level", com.example.data.Plots.level(empire, kind, n))
                put("isUpgrading", inQ1 || inQ2)
                put("countdown", if (inQ1 || inQ2) formatCountdown((ends - nowEpochMs).coerceAtLeast(0L)) else "")
                put("canUpgrade", blocker == null)
                put("blocker", blocker ?: "")
                put("locked", empire.keepLevel < unlockAt)
                put("unlockAt", unlockAt)
                val task = askHelpTask(empire, key, help, nowEpochMs)   // issue #186: estate plots ask too
                put("task", task?.text ?: "")
                put("taskIcon", task?.icon ?: "")
                put("taskCountdown", task?.countdown ?: "")
                put("taskAction", task?.action ?: "")
            })
        }
    }

    return JSONObject().apply {
        put("selectedBuilding", selectedBuilding?.name ?: "")
        put("buildings", buildingsObj)
        put("burning", com.example.data.City.burning(empire, nowEpochMs))   // flames and smoke over the Keep
    }.toString()
}

/** One running timer shown at the top-left of the citadel. */
private class QueuePill(
    val key: String, val icon: androidx.compose.ui.graphics.vector.ImageVector, val title: String, val endsAtMs: Long,
    val color: Color, val onBody: () -> Unit, val onSpeedup: () -> Unit, val tag: String
)

@Composable
private fun FloatingQueuePill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    countdown: String,
    accentColor: Color,
    onBodyClick: () -> Unit,
    onSpeedupClick: () -> Unit,
    speedupTag: String
) {
    Surface(
        color = BasaltSlate.copy(alpha = 0.92f),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.78f)),
        shape = RoundedCornerShape(14.dp),
        shadowElevation = 5.dp
    ) {
        Row(
            modifier = Modifier
                .clickable(onClick = onBodyClick)
                .padding(start = 10.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(16.dp)
            )
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelSmall,
                    color = ParchmentIvory,
                    maxLines = 1
                )
                Text(
                    text = countdown,
                    style = MonoStatStyle.copy(fontSize = 11.sp),
                    color = accentColor
                )
            }
            Surface(
                onClick = onSpeedupClick,
                color = accentColor,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .height(36.dp)
                    .testTag(speedupTag)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.Bolt,
                        contentDescription = stringResource(R.string.speedup_action),
                        tint = if (accentColor == CrownGold) DarkInkOnGold else IvoryOnCrimson,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(Modifier.width(2.dp))
                    Text(
                        text = stringResource(R.string.speedup_action),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (accentColor == CrownGold) DarkInkOnGold else IvoryOnCrimson,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun CourtyardCameraButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDesc: String,
    tag: String,
    accentGold: Boolean = false,
    onClick: () -> Unit
) {
    Surface(
        color = ForgedIron.copy(alpha = 0.92f),
        border = BorderStroke(1.dp, if (accentGold) CrownGold else EtchedSteel),
        shape = CircleShape,
        shadowElevation = 4.dp,
        modifier = Modifier.size(48.dp)
    ) {
        IconButton(
            onClick = onClick,
            modifier = Modifier
                .fillMaxSize()
                .testTag(tag)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDesc,
                tint = if (accentGold) GildedHighlight else ParchmentIvory,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}
