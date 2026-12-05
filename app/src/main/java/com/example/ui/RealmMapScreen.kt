package com.example.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.sp

import androidx.compose.ui.graphics.ImageBitmap

import androidx.compose.ui.platform.LocalContext

import androidx.compose.ui.graphics.asImageBitmap

import android.graphics.BitmapFactory

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.data.REALM_CENTER
import com.example.data.REALM_SQUARES
import com.example.data.Research
import com.example.data.ResearchType
import com.example.data.Alliance
import com.example.data.Army
import com.example.data.GameCatalog
import com.example.data.PlayerEmpire
import com.example.data.RealmKingdom
import com.example.data.ResourceType
import com.example.data.TroopType
import com.example.data.WorldMarch
import com.example.data.Stronghold
import com.example.data.Realm
import com.example.data.Landmark
import com.example.data.Dragon
import com.example.data.DragonBoard
import com.example.data.VisitorCamp
import com.example.data.WorldNpcNode
import com.example.data.formatCompact
import com.example.data.Territory
import com.example.data.TurfBanner
import com.example.data.formatCountdown
import com.example.ui.theme.ArcaneEmerald
import com.example.ui.theme.BasaltSlate
import com.example.ui.theme.BurnishedCharcoal
import com.example.ui.theme.CrownGold
import com.example.ui.theme.DarkInkOnGold
import com.example.ui.theme.EmberCrimson
import com.example.ui.theme.EtchedSteel
import com.example.ui.theme.FoodAmber
import com.example.ui.theme.ForgedIron
import com.example.ui.theme.GildedHighlight
import com.example.ui.theme.GoldCoin
import com.example.ui.theme.MonoStatStyle
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.ParchmentIvory
import com.example.ui.theme.RoyalAzure
import com.example.ui.theme.StoneSilver
import com.example.ui.theme.TimberMoss
import com.example.ui.theme.WarCrimson
import com.example.ui.theme.WeatheredAsh
import com.example.data.EntityKind
import com.example.data.ISO_MAP_CONFIG
import com.example.data.IsoCamera
import com.example.data.IsoMath
import com.example.data.LodTier
import com.example.data.RealmTiles
import com.example.data.RealmScene
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToLong

sealed interface MapTarget {
    val id: String
    val name: String
    val coordX: Long
    val coordY: Long
    val power: Long

    data class PlayerCastle(val kingdom: RealmKingdom) : MapTarget {
        override val id: String = kingdom.ownerUid
        override val name: String = kingdom.lordName
        override val coordX: Long = kingdom.coordX
        override val coordY: Long = kingdom.coordY
        override val power: Long = kingdom.garrisonPower
    }

    data class StrongholdSite(val stronghold: Stronghold) : MapTarget {
        override val id: String = stronghold.id
        override val name: String = stronghold.displayName
        override val coordX: Long = stronghold.coordX
        override val coordY: Long = stronghold.coordY
        override val power: Long = stronghold.defensePower(0L)
    }

    data class LandmarkSite(val landmark: Landmark) : MapTarget {
        override val id: String = landmark.id
        override val name: String = landmark.name
        override val coordX: Long = landmark.coordX
        override val coordY: Long = landmark.coordY
        override val power: Long = landmark.defenseEstimate
    }

    data class DragonSite(val dragon: Dragon) : MapTarget {
        override val id: String = dragon.id
        override val name: String = dragon.name
        override val coordX: Long = dragon.coordX
        override val coordY: Long = dragon.coordY
        override val power: Long = dragon.hp
    }

    /** The Ancient Wyrm (part 116). */
    data class WyrmSite(val wyrm: com.example.data.WyrmInfo) : MapTarget {
        override val id: String = wyrm.id
        override val name: String = wyrm.name
        override val coordX: Long = wyrm.coordX
        override val coordY: Long = wyrm.coordY
        override val power: Long = wyrm.hp
    }

    data class CampSite(val camp: VisitorCamp) : MapTarget {
        override val id: String = camp.id
        override val name: String = "${camp.ownerName}'s camp"
        override val coordX: Long = camp.coordX
        override val coordY: Long = camp.coordY
        override val power: Long = camp.troopPower
    }

    /** A monster, rally boss or resource tile (part 57); positions come in server units. */
    data class SpawnSite(val spawn: com.example.data.WorldSpawn) : MapTarget {
        override val id: String = spawn.id
        override val name: String = spawn.name
        // part 100: the square it stands on (floor), the same one its footprint is anchored to
        override val coordX: Long = spawn.posX / com.example.data.SERVER_MAP_SCALE
        override val coordY: Long = spawn.posY / com.example.data.SERVER_MAP_SCALE
        override val power: Long = spawn.power
    }

    data class NpcSite(val node: WorldNpcNode) : MapTarget {
        override val id: String = node.id
        override val name: String = node.name
        override val coordX: Long = node.coordX
        override val coordY: Long = node.coordY
        override val power: Long = node.garrisonPower
    }
}

/** The scene (footprints, depth order) and each entity's look; rebuilt only when the data changes (part 100). */
private class MapArt(val tex: GroundTextures?, val decals: Array<ImageBitmap?>, val decalBitmaps: Map<Int, android.graphics.Bitmap>,
                     val sprites: Map<String, ImageBitmap>)

private class SceneData(val scene: RealmScene, val visuals: Array<EntityVisual>, val targets: List<MapTarget?>)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RealmMapScreen(
    empire: PlayerEmpire,
    alliance: Alliance?,
    kingdoms: List<RealmKingdom>,
    activeMarches: List<WorldMarch>,
    nowEpochMs: Long,
    onDispatchMarch: (
        marchType: String,
        targetType: String,
        targetId: String,
        targetName: String,
        toX: Long,
        toY: Long,
        army: Army
    ) -> Unit,
    onRecallMarch: (WorldMarch) -> Unit,
    onResolveMarch: (WorldMarch) -> Unit,
    onLaunchRally: (
        targetType: String,
        targetId: String,
        targetName: String,
        targetX: Long,
        targetY: Long,
        targetPower: Long
    ) -> Unit,
    strongholds: List<Stronghold> = emptyList(),
    pactAllianceIds: Set<String> = emptySet(),
    onFoundStronghold: (x: Long, y: Long) -> Unit = { _, _ -> },
    onReinforceStronghold: (Stronghold, Army) -> Unit = { _, _ -> },
    tradeStatus: com.example.data.TradeStatus = com.example.data.TradeStatus(),
    onOpenTrade: () -> Unit = {},
    onSendResources: (toId: String, toName: String, food: Long, timber: Long, stone: Long, gold: Long) -> Unit = { _, _, _, _, _, _ -> },
    onWithdrawGarrison: (Stronghold) -> Unit = {},
    onCallForAid: (String) -> Unit = {},
    onEndCallForAid: () -> Unit = {},
    realms: List<Realm> = emptyList(),
    viewedRealmId: String = "",
    homeEmpire: PlayerEmpire = empire,
    camps: List<VisitorCamp> = emptyList(),
    onSelectRealm: (String) -> Unit = {},
    onMigrateRealm: (realmId: String, realmName: String) -> Unit = { _, _ -> },
    allianceMembers: List<com.example.data.AllianceMemberInfo> = emptyList(),
    teleportInvites: List<com.example.data.TeleportInvite> = emptyList(),
    onLoadTeleportInvites: () -> Unit = {},
    onSendTeleportInvite: (com.example.data.AllianceMemberInfo, Long, Long) -> Unit = { _, _, _ -> },
    onAnswerTeleportInvite: (com.example.data.TeleportInvite, Boolean) -> Unit = { _, _ -> },
    onTeleportHere: (Long, Long) -> Unit = { _, _ -> },
    onSendExpedition: (Long, Long, Army) -> Unit = { _, _, _ -> },
    onRecallCamp: () -> Unit = {},
    landmarks: List<Landmark> = emptyList(),
    onAttackLandmark: (Landmark, Army) -> Unit = { _, _ -> },
    onReinforceLandmark: (Landmark, Army) -> Unit = { _, _ -> },
    onWithdrawLandmark: (Landmark) -> Unit = {},
    onOpenRoyalCourt: () -> Unit = {},
    onViewProfile: (String) -> Unit = {},
    dragons: List<Dragon> = emptyList(),
    onStrikeDragon: (Dragon, Army) -> Unit = { _, _ -> },
    onRallyDragon: (Dragon) -> Unit = {},
    onLoadDragonBoard: suspend (String) -> DragonBoard? = { null },
    onScoutCastle: (targetId: String, targetName: String) -> Unit = { _, _ -> },
    hudPadding: PaddingValues = PaddingValues(0.dp),
    questsBadge: Int = 0,
    onOpenQuests: () -> Unit = {},
    onOpenCampaign: () -> Unit = {},
    onOpenEvents: () -> Unit = {},
    onSpeedupMarch: (WorldMarch, Boolean) -> Unit = { _, _ -> },
    onInstantReturn: (WorldMarch) -> Unit = {},
    onMonsterHits: (Int) -> Unit = {},
    heroState: com.example.data.HeroState? = null,
    onMarchHeroes: (List<String>) -> Unit = {},
    spawns: List<com.example.data.WorldSpawn> = emptyList(),
    banners: List<com.example.data.TurfBanner> = emptyList(),
    onPlantBanner: (Long, Long) -> Unit = { _, _ -> },
    onBuildMine: (Long, Long, String) -> Unit = { _, _, _ -> },
    onRallyBoss: (com.example.data.WorldSpawn, Boolean) -> Unit = { _, _ -> },
    // part 116: the Ancient Wyrm
    onRememberSearch: (String, Int) -> Unit = { _, _ -> },
    onSaveFormation: (Int, String, com.example.data.Army) -> Unit = { _, _, _ -> },   // part 120
    wyrm: com.example.data.WyrmState? = null,
    wyrmShop: com.example.data.WyrmShop? = null,
    onStrikeWyrm: (com.example.data.WyrmInfo, Army) -> Unit = { _, _ -> },
    onRallyWyrm: (com.example.data.WyrmInfo) -> Unit = {},
    onLoadWyrmShop: () -> Unit = {},
    onBuyWyrm: (String) -> Unit = {},
    onSetCosmetics: (String?, String?) -> Unit = { _, _ -> },
    lootPreview: Map<String, List<com.example.data.LootChance>> = emptyMap(),
    onLoadLoot: (String, Int) -> Unit = { _, _ -> }
) {
    val homeRealmId = homeEmpire.homeRealmId
    val shownRealmId = viewedRealmId.ifBlank { homeRealmId }
    val visiting = shownRealmId.isNotBlank() && shownRealmId != homeRealmId
    val myCamp = camps.firstOrNull { it.ownerUid == empire.userId }
    val campHere = myCamp?.takeIf { it.realmId == shownRealmId }
    val campsHere = camps.filter { it.realmId == shownRealmId }
    val landmarksHere = landmarks.filter { it.realmId == shownRealmId }
    val dragonRealm = dragons.firstOrNull { it.realmId == shownRealmId }
    val dragonHere = dragonRealm?.takeIf { it.isAlive }
    val strongholdsHere = strongholds.filter { it.realmId.isBlank() || it.realmId == shownRealmId }
    var expeditionSpot by remember { mutableStateOf<Pair<Long, Long>?>(null) }

    // ---- part 100: the realm is a 2:1 isometric map. The camera looks at a world point at a zoom (0.20–1.75).
    val localDensity = androidx.compose.ui.platform.LocalDensity.current.density
    var camera by remember(shownRealmId) {
        mutableStateOf(IsoCamera.lookingAt(empire.coordX + 1f, empire.coordY + 1f).clamped())
    }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var selectedTarget by remember { mutableStateOf<MapTarget?>(null) }
    val textMeasurer = rememberTextMeasurer()
    var ringTarget by remember { mutableStateOf<MapTarget?>(null) }
    val scoutRuns = remember { mutableStateListOf<ScoutRun>() }
    // Smooth movement: the game clock ticks once a second, so armies would hop. While anything is on the
    // move, redraw every frame and add the time since the last tick (same server-synced clock, just finer).
    val moving = activeMarches.isNotEmpty() || scoutRuns.isNotEmpty()
    val tickWall = remember(nowEpochMs) { System.currentTimeMillis() }
    var frameWall by remember { androidx.compose.runtime.mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(moving) {
        while (moving) androidx.compose.runtime.withFrameMillis { frameWall = System.currentTimeMillis() }
    }
    val smoothNow = if (moving) nowEpochMs + (frameWall - tickWall).coerceIn(0L, 1500L) else nowEpochMs
    val flashes = remember { mutableStateListOf<BattleFlash>() }
    val settled = remember { mutableStateListOf<String>() }
    var notice by remember { mutableStateOf<Pair<String, Long>?>(null) }
    var speedMarch by remember { mutableStateOf<WorldMarch?>(null) }
    var dispatchTarget by remember { mutableStateOf<MapTarget?>(null) }
    var scoutConfirm by remember { mutableStateOf<MapTarget.PlayerCastle?>(null) }
    var realmsOpen by remember { mutableStateOf(false) }
    var migrateTarget by remember { mutableStateOf<Realm?>(null) }   // Realm Passage (part 125)
    var overviewOpen by remember { mutableStateOf(false) }   // part 98
    var searchOpen by remember { mutableStateOf(false) }     // part 101
    var gotoOpen by remember { mutableStateOf(false) }

    var foundSpot by remember { mutableStateOf<Pair<Long, Long>?>(null) }
    var bannerSpot by remember { mutableStateOf<Pair<Long, Long>?>(null) }
    // Tapping open ground (part 126): ring menu, then build / teleport / invite
    var spotRing by remember { mutableStateOf<Pair<Long, Long>?>(null) }
    var buildSpot by remember { mutableStateOf<Pair<Long, Long>?>(null) }
    // Teleport placement (part 129): a see-through castle you drag around; squares go green where it can land
    var placing by remember { mutableStateOf<Pair<Long, Long>?>(null) }
    var inviteSpot by remember { mutableStateOf<Pair<Long, Long>?>(null) }
    LaunchedEffect(empire.allianceId) {
        while (empire.allianceId.isNotBlank()) { onLoadTeleportInvites(); kotlinx.coroutines.delay(60_000L) }
    }
    var burnBanner by remember { mutableStateOf<TurfBanner?>(null) }
    val canBanner = empire.allianceId.isNotBlank() && empire.allianceRole in setOf("LEADER", "OFFICER")
    val ownStronghold = strongholds.firstOrNull { it.allianceId == empire.allianceId && empire.allianceId.isNotBlank() }
    val canFound = empire.allianceRole == "LEADER" && ownStronghold == null &&
        (!visiting || campHere?.status == "CAMPED")

    val spawnsHere = spawns.filter { it.realmId == shownRealmId }
    val wyrmHere = wyrm?.alive?.takeIf { !visiting }
    var wyrmOpen by remember { mutableStateOf(false) }
    val allTargets = remember(kingdoms, strongholdsHere, campsHere, landmarksHere, dragonHere?.id, spawnsHere, wyrmHere?.id) {
        listOfNotNull(dragonHere?.let { MapTarget.DragonSite(it) }, wyrmHere?.let { MapTarget.WyrmSite(it) }) +
        spawnsHere.map { MapTarget.SpawnSite(it) } +
        strongholdsHere.map { MapTarget.StrongholdSite(it) } +
            landmarksHere.map { MapTarget.LandmarkSite(it) } +
            campsHere.map { MapTarget.CampSite(it) } +
            kingdoms.map { MapTarget.PlayerCastle(it) } +
            GameCatalog.worldNpcNodes.map { MapTarget.NpcSite(it) }
    }

    /** Grid point (map squares, fractions allowed) → screen px. */
    fun worldToScreenF(gx: Float, gy: Float, size: IntSize): Offset = Offset(
        camera.screenX(IsoMath.worldX(gx, gy), size.width.toFloat(), localDensity),
        camera.screenY(IsoMath.worldY(gx, gy), size.height.toFloat(), localDensity)
    )

    /** The middle of square (x, y) on screen (marches, flashes). */
    fun worldToScreen(wx: Long, wy: Long, size: IntSize): Offset = worldToScreenF(wx + 0.5f, wy + 0.5f, size)

    /** Screen px → the square under it, picked by its diamond. */
    fun screenToWorld(p: Offset, size: IntSize): Pair<Long, Long> {
        val w = camera.screenToWorld(p.x, p.y, size.width.toFloat(), size.height.toFloat(), localDensity)
        val (gx, gy) = IsoMath.worldToGrid(w.x, w.y)
        return gx.toLong() to gy.toLong()
    }

    /** Pan so square (x, y) sits in the middle of the screen, keeping the zoom. */
    fun centerOn(wx: Long, wy: Long) {
        camera = IsoCamera.lookingAt(wx + 0.5f, wy + 0.5f, camera.zoom).clamped()
    }

    // part 100: the realm's ground, one terrain code per square (assets/realms/<realm>/terrain.bin), plus a baked
    // bitmap of it for far zoom. Everything on it is drawn procedurally (shaded isometric prisms).
    val realmId = shownRealmId.ifBlank { "realm-1" }
    val appContext = LocalContext.current.applicationContext
    var demoMode by remember { mutableStateOf(false) }   // debug builds: the seeded demo realm
    val realGrid by produceState<RealmTiles?>(initialValue = null, realmId) {
        value = withContext(Dispatchers.IO) {
            RealmTiles.withBlackSoil(   // part 103: the marsh round the Citadel
                RealmTiles.fromTerrain(runCatching { appContext.assets.open("realms/$realmId/terrain.bin").use { it.readBytes() } }.getOrNull()))
        }
    }
    val demo = remember(demoMode, realGrid) {
        if (demoMode) realGrid?.let { com.example.data.RealmDemoSeeder.seed(RealmTiles(it.terrain.copyOf())) } else null
    }
    val grid = demo?.grid ?: realGrid
    // part 101: painted ground textures, scenery (mountains, trees, plants) and the painted sprites
    val mapArt by produceState<MapArt?>(initialValue = null) {
        value = withContext(Dispatchers.IO) {
            val decalBitmaps = HashMap<Int, android.graphics.Bitmap>()
            com.example.data.RealmDecals.SPRITES.forEachIndexed { i, name ->
                runCatching { appContext.assets.open("mapdecals/$name.webp").use { BitmapFactory.decodeStream(it) } }.getOrNull()?.let { decalBitmaps[i] = it }
            }
            val sprites = listOf("castle1", "castle2", "castle3", "stronghold", "bastion", "obsidian", "camp",
                "lm_mine", "lm_quarry", "lm_lumber", "lm_farm", "lm_shrine", "res_food", "res_timber", "res_stone", "res_gold",
                "mon1", "mon2", "mon3", "mon4", "mon5", "boss1", "boss2", "boss3", "boss4", "boss5", "dragon", "citadel", "turret").mapNotNull { name ->
                runCatching { appContext.assets.open("mapsprites/$name.webp").use { BitmapFactory.decodeStream(it)?.asImageBitmap() } }.getOrNull()?.let { name to it }
            }.toMap()
            MapArt(GroundTextures.load(appContext.assets),
                Array(com.example.data.RealmDecals.SPRITES.size) { decalBitmaps[it]?.asImageBitmap() }, decalBitmaps, sprites)
        }
    }
    val ground by produceState<ImageBitmap?>(initialValue = null, grid, mapArt) {
        val g = grid ?: return@produceState
        val art = mapArt ?: return@produceState
        value = withContext(Dispatchers.Default) {
            val tex = art.tex
            // never crash the map over its ground: fall back to the plain baked ground
            if (tex == null) bakeGroundBitmap(g)
            else runCatching { GroundBaker.bakeFar(g, tex.scaled(64), com.example.data.RealmDecals.place(RealmTiles(g.terrain)), art.decalBitmaps) }
                .getOrElse { bakeGroundBitmap(g) }
        }
    }
    val groundScope = androidx.compose.runtime.rememberCoroutineScope()
    val chunkCache = remember(grid, mapArt?.tex) {
        val g = grid; val tex = mapArt?.tex
        if (g != null && tex != null) GroundChunkCache(RealmTiles(g.terrain), tex, groundScope) else null
    }
    val painter = remember { IsoPainter() }
    var debugPicked by remember { mutableStateOf(-1) }

    val ownColor = RoyalAzure; val pactColor = Color(0xFF6FB7E0)
    fun allianceColor(allianceId: String): Color = when {
        allianceId.isBlank() -> WeatheredAsh
        allianceId == empire.allianceId -> ownColor
        allianceId in pactAllianceIds -> pactColor
        else -> Color(ISO_MAP_CONFIG.RIVAL_COLORS[Math.floorMod(allianceId.hashCode(), ISO_MAP_CONFIG.RIVAL_COLORS.size)])
    }
    fun cityColor(ownerUid: String, allianceId: String): Color =
        if (ownerUid == empire.userId) CrownGold else if (allianceId.isNotBlank()) allianceColor(allianceId) else EmberCrimson

    /** Kind and standing square of each target (spawns floor their server position to a square). */
    fun kindOf(t: MapTarget): EntityKind = when (t) {
        is MapTarget.PlayerCastle -> EntityKind.CITY
        is MapTarget.StrongholdSite -> EntityKind.FORTRESS
        is MapTarget.CampSite -> EntityKind.CAMP
        is MapTarget.LandmarkSite -> if (t.landmark.kind == "CITADEL") EntityKind.CITADEL else EntityKind.LANDMARK
        is MapTarget.DragonSite -> EntityKind.DRAGON
        is MapTarget.WyrmSite -> EntityKind.DRAGON
        is MapTarget.NpcSite -> if (t.node.targetType == "BASTION") EntityKind.BASTION else EntityKind.RESOURCE
        is MapTarget.SpawnSite -> when (t.spawn.kind) { "BOSS" -> EntityKind.BOSS; "TILE" -> EntityKind.RESOURCE; else -> EntityKind.MONSTER }
    }
    fun resColor(rt: ResourceType?): Color = when (rt) {
        ResourceType.FOOD -> FoodAmber; ResourceType.TIMBER -> TimberMoss; ResourceType.STONE -> StoneSilver; ResourceType.GOLD -> GoldCoin; null -> ArcaneEmerald
    }
    fun resSprite(rt: ResourceType?): String = when (rt) {
        ResourceType.FOOD -> "res_food"; ResourceType.TIMBER -> "res_timber"; ResourceType.STONE -> "res_stone"; else -> "res_gold"
    }
    /** Resource fields by their building, like the reference: Farm, Lumber Mill, Quarry, Gold Mine. */
    fun fieldName(rt: ResourceType?): String = when (rt) {
        ResourceType.FOOD -> "Farm"; ResourceType.TIMBER -> "Lumber Mill"; ResourceType.STONE -> "Quarry"; else -> "Gold Mine"
    }
    fun visualOf(t: MapTarget): EntityVisual = when (t) {
        is MapTarget.PlayerCastle -> {
            val k = t.kingdom; val mine = k.ownerUid == empire.userId
            val ally = empire.allianceId.isNotBlank() && k.allianceId == empire.allianceId
            val c = cityColor(k.ownerUid, k.allianceId)
            val tag = if (k.allianceTag.isNotBlank()) "[${k.allianceTag}] " else ""
            val tier = when { k.keepLevel >= 13 -> 3; k.keepLevel >= 6 -> 2; else -> 1 }
            EntityVisual(c, if (mine) CrownGold else c.shade(0.85f), tag + k.lordName.ifBlank { "Lord" } + if (k.isBot) " (AI)" else "",
                level = k.keepLevel.toInt(), pin = PinGlyph.CITY, n1 = tier,
                flags = (if (mine) EntityVisual.MINE else 0) or (if (ally) EntityVisual.ALLY else 0) or
                    (if (k.shieldUntilEpochMs > nowEpochMs) EntityVisual.SHIELD else 0),
                sprite = "castle$tier", spriteW = 300f * (1f + 0.12f * (tier - 1)), anchorY = 0.72f)
        }
        is MapTarget.StrongholdSite -> {
            val sh = t.stronghold; val ours = sh.allianceId == empire.allianceId && empire.allianceId.isNotBlank()
            EntityVisual(allianceColor(sh.allianceId), label = sh.displayName, level = sh.level,
                hp = sh.durability.toFloat() / sh.maxDurability.coerceAtLeast(1L), pin = PinGlyph.FORTRESS,
                flags = EntityVisual.MAJOR or (if (ours) EntityVisual.ALLY else 0) or (if (sh.underSiege) EntityVisual.BESIEGED else 0),
                sprite = "stronghold", spriteW = 310f, anchorY = 0.70f)
        }
        is MapTarget.CampSite -> {
            val c = t.camp; val mine = c.ownerUid == empire.userId
            EntityVisual(cityColor(c.ownerUid, c.ownerAllianceId), label = "${c.ownerName}'s camp", pin = PinGlyph.FORTRESS,
                flags = (if (mine) EntityVisual.MINE else 0) or (if (c.status != "CAMPED") EntityVisual.ARRIVING else 0),
                sprite = "camp", spriteW = 260f, anchorY = 0.62f)
        }
        is MapTarget.LandmarkSite -> {
            val lm = t.landmark
            val accent = when (lm.kind) {
                "MINE" -> GoldCoin; "QUARRY" -> StoneSilver; "LUMBER" -> TimberMoss; "FARM" -> FoodAmber
                "CITADEL" -> CrownGold; else -> Color(0xFFB48CFF)
            }
            EntityVisual(Color(0xFF8C8270), if (lm.isHeld) allianceColor(lm.holderAllianceId) else accent,
                label = if (lm.isHeld) "${lm.name} [${lm.holderTag}]" else lm.name,
                pin = if (lm.kind == "CITADEL") PinGlyph.THRONE else PinGlyph.LANDMARK,
                n1 = if (lm.kind == "CITADEL") 90 else 46,
                flags = EntityVisual.MAJOR or (if (lm.isHeld) EntityVisual.ALLY else 0),
                // part 103: the Citadel is 9x9; its own art when there is some, the ruined temple until then
                sprite = when (lm.kind) { "MINE" -> "lm_mine"; "QUARRY" -> "lm_quarry"; "LUMBER" -> "lm_lumber"; "FARM" -> "lm_farm"
                    "CITADEL" -> if (mapArt?.sprites?.containsKey("citadel") == true) "citadel" else "lm_shrine"
                    "TURRET" -> if (mapArt?.sprites?.containsKey("turret") == true) "turret" else "bastion"; else -> "lm_shrine" },
                // the base diamond of the citadel art spans its 9x9 footprint; the turret stands on its round base
                spriteW = when (lm.kind) { "CITADEL" -> 1200f; "TURRET" -> 400f; else -> 400f },
                anchorY = when (lm.kind) { "CITADEL" -> 0.64f; "TURRET" -> if (mapArt?.sprites?.containsKey("turret") == true) 0.83f else 0.70f; else -> 0.62f })
        }
        is MapTarget.DragonSite -> EntityVisual(Color(0xFF7A1E1E), Color(0xFFFF8A3D), "${t.dragon.name} • Lv ${t.dragon.level}",
            level = t.dragon.level, hp = t.dragon.hpFraction, pin = PinGlyph.DRAGON, flags = EntityVisual.MAJOR,
            sprite = "dragon", spriteW = 470f, anchorY = 0.70f)
        is MapTarget.WyrmSite -> EntityVisual(Color(0xFF1E5A3C), Color(0xFF9B6BFF), "🐲 ${t.wyrm.name} • Lv ${t.wyrm.level}",
            level = t.wyrm.level, hp = t.wyrm.hpFraction, pin = PinGlyph.DRAGON, flags = EntityVisual.MAJOR)
        is MapTarget.NpcSite -> if (t.node.targetType == "BASTION")
            EntityVisual(Color(0xFF2B2630), if (t.node.id == "bastion_5") Color(0xFF8A3DFF) else EmberCrimson, t.node.name,
                level = t.node.level, pin = PinGlyph.LANDMARK, n1 = if (t.node.id == "bastion_5") 110 else 70, flags = EntityVisual.MAJOR,
                sprite = if (t.node.id == "bastion_5") "obsidian" else "bastion", spriteW = if (t.node.id == "bastion_5") 480f else 420f, anchorY = 0.72f)
            else EntityVisual(resColor(t.node.resourceType), level = t.node.level,
                sprite = resSprite(t.node.resourceType), spriteW = 175f, anchorY = 0.62f, tag = fieldName(t.node.resourceType))
        is MapTarget.SpawnSite -> {
            val sp = t.spawn
            when (sp.kind) {
                "BOSS" -> { val b = com.example.data.Bosses.of(sp.level)
                    EntityVisual(Color(0xFF231D2E), CrownGold, level = sp.level, pin = PinGlyph.BOSS, flags = EntityVisual.MAJOR,
                        sprite = "boss${b.tier}", spriteW = 420f, anchorY = 0.70f, tag = b.name, tagColor = Color(0xFFFF6B5A)) }
                "TILE" -> EntityVisual(resColor(sp.resourceType), level = sp.level,
                    flags = if (sp.reserve > 0 && sp.remaining <= 0) EntityVisual.DEPLETED else 0,
                    sprite = resSprite(sp.resourceType), spriteW = 175f, anchorY = 0.62f,
                    tag = if (sp.allianceId != null) "Alliance Mine" else fieldName(sp.resourceType), tagColor = Color(0xFFE8D9A8))
                else -> { val locked = !com.example.data.Monsters.unlocked(empire, sp.level)
                    EntityVisual(if (locked) Color(0xFF6B6B6B) else if (sp.level >= 15) Color(0xFF7B3FC4) else Color(0xFFB0302A),
                        level = sp.level, flags = if (locked) EntityVisual.LOCKED else 0,
                        sprite = "mon${(sp.level.coerceAtLeast(1) - 1) % 5 + 1}", spriteW = 170f, anchorY = 0.84f,
                        tag = com.example.data.Monsters.family(sp.level)) }
            }
        }
    }

    val sceneData = remember(allTargets, demo, empire.userId, empire.allianceId, pactAllianceIds, nowEpochMs / 30_000L, mapArt) {
        if (demo != null) {
            val tagColors = arrayOf(ownColor, pactColor, Color(ISO_MAP_CONFIG.RIVAL_COLORS[0]))
            val items = demo.entities.map { Triple(it.kind, it.x, it.y) }
            SceneData(RealmScene.of(items), Array(demo.entities.size) { i ->
                val e = demo.entities[i]; val c = if (e.owner >= 0) tagColors[e.owner] else WeatheredAsh
                when (e.kind) {
                    EntityKind.CITY -> EntityVisual(c, c.shade(0.85f), e.name, level = e.level, pin = PinGlyph.CITY, n1 = 1 + e.level / 7,
                        flags = if (e.owner == 0) EntityVisual.ALLY else 0, sprite = "castle${(1 + e.level / 7).coerceAtMost(3)}", spriteW = 300f)
                    EntityKind.FORTRESS -> EntityVisual(c, label = e.name, hp = 0.8f, pin = PinGlyph.FORTRESS, flags = EntityVisual.MAJOR, sprite = "stronghold", spriteW = 310f, anchorY = 0.70f)
                    EntityKind.BOSS -> EntityVisual(Color(0xFF231D2E), CrownGold, level = e.level, pin = PinGlyph.BOSS, hp = 0.6f, flags = EntityVisual.MAJOR,
                        sprite = "boss${(e.level / 10).coerceIn(1, 5)}", spriteW = 420f, anchorY = 0.70f, tag = com.example.data.Bosses.of(e.level).name, tagColor = Color(0xFFFF6B5A))
                    EntityKind.DRAGON -> EntityVisual(Color(0xFF7A1E1E), Color(0xFFFF8A3D), e.name, hp = 0.9f, pin = PinGlyph.DRAGON, flags = EntityVisual.MAJOR, sprite = "dragon", spriteW = 470f, anchorY = 0.70f)
                    EntityKind.LANDMARK -> EntityVisual(Color(0xFF8C8270), CrownGold, e.name, pin = PinGlyph.LANDMARK, n1 = 80, flags = EntityVisual.MAJOR, sprite = "lm_shrine", spriteW = 420f, anchorY = 0.62f)
                    EntityKind.CITADEL -> EntityVisual(Color(0xFF8C8270), CrownGold, e.name, pin = PinGlyph.THRONE, n1 = 160, flags = EntityVisual.MAJOR,
                        sprite = if (mapArt?.sprites?.containsKey("citadel") == true) "citadel" else "lm_shrine", spriteW = 1200f, anchorY = 0.64f)
                    EntityKind.BASTION -> EntityVisual(Color(0xFF2B2630), EmberCrimson, e.name, pin = PinGlyph.LANDMARK, n1 = 70, flags = EntityVisual.MAJOR, sprite = "bastion", spriteW = 420f)
                    EntityKind.RESOURCE -> { val rt = listOf(ResourceType.FOOD, ResourceType.TIMBER, ResourceType.STONE, ResourceType.GOLD)[e.level % 4]
                        EntityVisual(resColor(rt), level = e.level, sprite = resSprite(rt), spriteW = 175f, anchorY = 0.62f, tag = fieldName(rt), tagColor = Color(0xFFE8D9A8)) }
                    EntityKind.MONSTER -> EntityVisual(if (e.level >= 15) Color(0xFF7B3FC4) else Color(0xFFB0302A), level = e.level,
                        sprite = "mon${(e.level - 1) % 5 + 1}", spriteW = 170f, anchorY = 0.84f, tag = com.example.data.Monsters.family(e.level))
                    EntityKind.CAMP -> EntityVisual(c, label = e.name, pin = PinGlyph.FORTRESS, sprite = "camp", spriteW = 260f, anchorY = 0.62f)
                }
            }, List(demo.entities.size) { null })
        } else SceneData(
            RealmScene.of(allTargets.map { t ->
                val sq = if (t is MapTarget.SpawnSite) (t.spawn.posX / com.example.data.SERVER_MAP_SCALE).toInt() to (t.spawn.posY / com.example.data.SERVER_MAP_SCALE).toInt()
                    else t.coordX.toInt() to t.coordY.toInt()
                Triple(kindOf(t), sq.first, sq.second)
            }),
            Array(allTargets.size) { visualOf(allTargets[it]) },
            allTargets
        )
    }
    // occupancy: every footprint tile points at its entity
    // decals keep clear of everything standing on the map, so they're placed after the footprints are registered
    val decals = remember(sceneData, grid) {
        grid?.let { sceneData.scene.register(it); com.example.data.RealmDecals.place(it) }
    }

    /** Alliance territory: fortresses claim 13 x 13, held landmarks 7 x 7, banners their own squares. */
    val territoryData = remember(grid, demo, strongholdsHere, landmarksHere, banners, empire.allianceId, pactAllianceIds) {
        val g = grid ?: return@remember null
        if (demo != null) {
            // the seeder already claimed its alliances' land
            return@remember buildTerritoryPaths(g, demo.allianceTags.size) to arrayOf(ownColor, pactColor, Color(ISO_MAP_CONFIG.RIVAL_COLORS[0]))
        }
        g.clearTerritory()
        val slots = LinkedHashMap<String, Int>()
        fun slot(a: String) = slots.getOrPut(a) { slots.size }
        strongholdsHere.filter { it.allianceId.isNotBlank() }.forEach {
            g.claim(slot(it.allianceId), it.coordX.toInt(), it.coordY.toInt(), ISO_MAP_CONFIG.FORTRESS_TERRITORY_RADIUS)
        }
        landmarksHere.filter { it.isHeld }.forEach {
            g.claim(slot(it.holderAllianceId), it.coordX.toInt(), it.coordY.toInt(),
                if (it.kind == "CITADEL") ISO_MAP_CONFIG.CITADEL_TERRITORY_RADIUS else ISO_MAP_CONFIG.LANDMARK_TERRITORY_RADIUS)
        }
        banners.filter { (it.realmId.isBlank() || it.realmId == shownRealmId) && it.allianceId.isNotBlank() }.forEach { b ->
            val sx0 = Math.floorDiv(b.gx - 4 - 3 + 5, 6); val sx1 = Math.floorDiv(b.gx + 4 - 3, 6)
            val sy0 = Math.floorDiv(b.gy - 4 - 3 + 5, 6); val sy1 = Math.floorDiv(b.gy + 4 - 3, 6)
            for (y in sy0..sy1) for (x in sx0..sx1) g.claim(slot(b.allianceId), x, y, 0)
        }
        buildTerritoryPaths(g, slots.size) to Array(slots.size) { i -> allianceColor(slots.keys.elementAt(i)) }
    }

    /** Marches and scouts as map lines and avatars, ends at their targets' footprint centres. */
    fun centreOf(x: Long, y: Long): Pair<Float, Float> {
        val g = grid ?: return (x + 0.5f) to (y + 0.5f)
        val e = g.entityAt(x.toInt(), y.toInt())
        if (e < 0 || e >= sceneData.scene.count) return (x + 0.5f) to (y + 0.5f)
        val n = sceneData.scene.size[e]
        return (sceneData.scene.gx[e] + n / 2f) to (sceneData.scene.gy[e] + n / 2f)
    }

    // ---- teleport placement (part 129): same rules as cf_castle_spot_ok + the zone pass
    val myCastleIdx = sceneData.targets.indexOfFirst { it is MapTarget.PlayerCastle && it.kingdom.ownerUid == empire.userId }
    fun blocksCastle(e: Int): Boolean {
        if (e < 0 || e == myCastleIdx) return false
        val t = sceneData.targets.getOrNull(e) ?: return true
        return if (t is MapTarget.SpawnSite) t.spawn.gatherer != null   // idle monsters and tiles make way
        else true
    }
    /** Per-square ok flags for a castle at (sx, sy), and why it can't land, if it can't. */
    fun checkSpot(sx: Long, sy: Long): Pair<BooleanArray, String?> {
        val g = grid
        val n = 2
        val ok = BooleanArray(n * n) { true }
        var reason: String? = null
        for (dy in 0 until n) for (dx in 0 until n) {
            val x = (sx + dx).toInt(); val y = (sy + dy).toInt()
            if (x < 6 || y < 6 || x > 293 || y > 293) { ok[dy * n + dx] = false; reason = reason ?: "Too close to the edge of the realm."; continue }
            if (g != null && g.isBlocked(x, y)) { ok[dy * n + dx] = false; reason = reason ?: "Can't land on water, lava or mountains."; continue }
            if (g != null) {
                var hit = false
                for (yy in y - 1..y + 1) for (xx in x - 1..x + 1) if (blocksCastle(g.entityAt(xx, yy))) hit = true
                if (hit) { ok[dy * n + dx] = false; reason = reason ?: "Too close to another castle or site." }
            }
        }
        val ux = sx * com.example.data.SERVER_MAP_SCALE + com.example.data.SERVER_MAP_SCALE / 2
        val uy = sy * com.example.data.SERVER_MAP_SCALE + com.example.data.SERVER_MAP_SCALE / 2
        // Same square range as the server (cf_in_black_soil: 1918..2323 units = squares 137..165); it used to be too small.
        if (com.example.data.BlackSoil.contains(ux.toDouble(), uy.toDouble())) { ok.fill(false); reason = "The Black Soil can't be settled." }
        val zone = com.example.data.RealmGrid.zone(com.example.data.RealmGrid.tileOf(ux), com.example.data.RealmGrid.tileOf(uy))
        val pass = when (zone) { 2 -> 10; 3 -> 16; 4 -> 22; else -> 1 }
        if (homeEmpire.keepLevel < pass && reason == null) { ok.fill(false); reason = "${com.example.data.RealmGrid.zoneName(zone)} needs Castle level $pass." }
        return ok to reason
    }
    val placeCheck = placing?.let { (px, py) -> checkSpot(px, py) }
    val ghost = placing?.let { (px, py) ->
        val tier = when { homeEmpire.keepLevel >= 13 -> 3; homeEmpire.keepLevel >= 6 -> 2; else -> 1 }
        TeleportGhost(px.toInt(), py.toInt(), 2, placeCheck!!.first, "castle$tier", 300f * (1f + 0.12f * (tier - 1)), 0.72f)
    }
    /** The castle spot whose footprint centre sits under screen point [p]. */
    fun ghostSpotAt(p: Offset): Pair<Long, Long> {
        val w = camera.screenToWorld(p.x, p.y, canvasSize.width.toFloat(), canvasSize.height.toFloat(), localDensity)
        val gx = Math.round(IsoMath.gridXOf(w.x, w.y) - 1f).toLong().coerceIn(0L, REALM_SQUARES - 2)
        val gy = Math.round(IsoMath.gridYOf(w.x, w.y) - 1f).toLong().coerceIn(0L, REALM_SQUARES - 2)
        return gx to gy
    }

    val myMarches = remember(activeMarches, empire.userId) {
        activeMarches.filter { it.ownerUid == empire.userId }
    }

    // Scouts reach their target: the server scouts it and the report opens.
    LaunchedEffect(nowEpochMs) {
        scoutRuns.filter { it.endMs <= nowEpochMs }.forEach { r -> scoutRuns.remove(r); onScoutCastle(r.targetId, r.name) }
    }
    // Armies arrive: fire over the target, a notice, and your battle is settled.
    LaunchedEffect(nowEpochMs, activeMarches) {
        activeMarches.filter { it.arrivesAtEpochMs <= nowEpochMs && it.id !in settled }.forEach { m ->
            settled.add(m.id)
            if (m.marchType != "GATHER" && m.marchType != "REINFORCE") flashes.add(BattleFlash(m.toX, m.toY, nowEpochMs + 6_000L))
            if (m.ownerUid == empire.userId) {
                notice = (when (m.marchType) {
                    "GATHER" -> "My troops reached ${m.targetName}."
                    "REINFORCE" -> "My troops reinforced ${m.targetName}."
                    else -> "My troops attacked ${m.targetName}!"
                }) to nowEpochMs + 5_000L
                onResolveMarch(m)
            } else if (m.targetId == empire.userId) {
                notice = "${m.ownerName} attacked my Castle!" to nowEpochMs + 5_000L
            }
        }
        flashes.removeAll { it.untilMs <= nowEpochMs }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianVoid)
    ) {
        // part 100: the isometric realm (pinch-zoom centred on your fingers, pan clamped to the realm's diamond)
        val marchVisuals = remember(activeMarches, scoutRuns.toList(), sceneData, demo, nowEpochMs / 5_000L) {
            if (demo != null) {
                val cols = arrayOf(Color(0xFF3FE04A), RoyalAzure, EmberCrimson)
                demo.marches.mapIndexed { i, m ->
                    val start = nowEpochMs - (m.progress * 120_000L).toLong()
                    MarchVisual(m.fromX + 1f, m.fromY + 1f, m.toX + 0.5f, m.toY + 0.5f, cols[m.owner.coerceIn(0, 2)], start, start + 120_000L, timed = i % 2 == 0)
                }
            } else activeMarches.map { m ->
                val (fx, fy) = centreOf(m.fromX, m.fromY); val (tx, ty) = centreOf(m.toX, m.toY)
                val col = when {
                    m.ownerUid == empire.userId -> if (m.marchType == "GATHER") Color(0xFFF2B33D) else Color(0xFF3FE04A)
                    empire.allianceId.isNotBlank() && m.allianceId == empire.allianceId -> RoyalAzure
                    else -> EmberCrimson
                }
                MarchVisual(fx, fy, tx, ty, col, m.departedAtEpochMs, m.arrivesAtEpochMs, timed = m.ownerUid == empire.userId)
            } + scoutRuns.map { r ->
                val (fx, fy) = centreOf(r.fromX, r.fromY); val (tx, ty) = centreOf(r.toX, r.toY)
                MarchVisual(fx, fy, tx, ty, Color(0xFFF2B33D), r.startMs, r.endMs, timed = true)
            }
        }
        val pickedIndex = if (demo != null) debugPicked else (ringTarget ?: selectedTarget)?.let { t -> sceneData.targets.indexOf(t) } ?: -1
        val frame = grid?.let {
            RealmFrame(it, ground, chunkCache, decals, mapArt?.decals ?: emptyArray(), mapArt?.sprites ?: emptyMap(), sceneData.scene, sceneData.visuals, territoryData?.first, territoryData?.second ?: emptyArray(),
                marchVisuals, pickedIndex, ghost)
        }
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .onSizeChanged { canvasSize = it }
                .pointerInput(Unit) {
                    detectTransformGestures { centroid, pan, zoom, _ ->
                        camera = camera
                            .zoomAround(zoom, centroid.x, centroid.y, size.width.toFloat(), size.height.toFloat(), localDensity)
                            .panBy(pan.x, pan.y, localDensity)
                            .clamped()
                    }
                }
                .pointerInput(sceneData, grid, canFound, canBanner, visiting, myCamp?.id, banners) {
                    detectTapGestures(
                        onLongPress = { press ->
                            val spot = screenToWorld(press, canvasSize)
                            if (visiting && myCamp == null) expeditionSpot = spot
                            else if (canFound) foundSpot = spot
                            else if (!visiting && (canBanner || Territory.rivalsAt(banners, empire.allianceId, spot.first, spot.second).isNotEmpty())) bannerSpot = spot
                        }
                    ) { tap ->
                        if (placing != null) { placing = ghostSpotAt(tap); return@detectTapGestures }
                        val f = frame ?: return@detectTapGestures
                        val i = pickEntity(f, camera, size.width.toFloat(), size.height.toFloat(), localDensity, tap.x, tap.y)
                        val hit = sceneData.targets.getOrNull(i)
                        if (hit != null) {
                            if (hit is MapTarget.PlayerCastle || hit is MapTarget.CampSite || hit is MapTarget.NpcSite) ringTarget = hit
                            else selectedTarget = hit
                        } else {
                            if (ringTarget == null && spotRing == null && !visiting && placing == null) {
                                val spot = screenToWorld(tap, canvasSize)
                                if (spot.first in 0 until REALM_SQUARES && spot.second in 0 until REALM_SQUARES) spotRing = spot
                            } else spotRing = null
                            ringTarget = null
                            debugPicked = i
                        }
                    }
                }
                .pointerInput(placing != null) {
                    if (placing == null) return@pointerInput
                    // part 129: drag the see-through castle (grab it on or just above its footprint); elsewhere the map pans
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val spot = placing ?: return@awaitEachGesture
                        val c = worldToScreenF(spot.first + 1f, spot.second + 1f, canvasSize)
                        val reach = 64.dp.toPx()
                        val near = (down.position - c).getDistance() < reach ||
                            (down.position - (c - Offset(0f, reach))).getDistance() < reach
                        if (!near) return@awaitEachGesture
                        down.consume()
                        val grab = c - down.position
                        while (true) {
                            val ev = awaitPointerEvent()
                            val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                            ch.consume()
                            if (!ch.pressed) break
                            placing = ghostSpotAt(ch.position + grab)
                        }
                    }
                }
                .testTag("realm_map_canvas")
        ) {
            chunkCache?.version?.intValue   // redraw as ground chunks arrive
            frame?.let { drawRealmIso(painter, it, camera, localDensity, smoothNow, textMeasurer) }
        }

        // Status banners under the top bar (expedition, dragon away, stronghold hint)
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = hudPadding.calculateTopPadding())
                .fillMaxWidth()
                .padding(start = 12.dp, end = 84.dp, top = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (visiting || myCamp != null) {
                ExpeditionBanner(
                    realms = realms,
                    shownRealmId = shownRealmId,
                    visiting = visiting,
                    myCamp = myCamp,
                    nowEpochMs = nowEpochMs,
                    onRecallCamp = onRecallCamp
                )
            }
            if (dragonRealm != null && !dragonRealm.isAlive && dragonRealm.respawnAtMs > 0L) {
                DragonAwayBanner(dragonRealm, nowEpochMs)
            }
            if (!visiting) WyrmBanner(wyrm, nowEpochMs, onOpen = { wyrmOpen = true })
            teleportInvites.firstOrNull()?.let { inv ->
                Surface(
                    color = BasaltSlate.copy(alpha = 0.94f),
                    border = BorderStroke(1.dp, CrownGold.copy(alpha = 0.7f)),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.testTag("teleport_invite_banner")
                ) {
                    Column(Modifier.padding(10.dp)) {
                        Text("📨 ${inv.inviter} invites you to X:${inv.x} Y:${inv.y}", color = ParchmentIvory, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Text("Free alliance teleport. All armies must be home.", color = WeatheredAsh, fontSize = 11.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            androidx.compose.material3.TextButton(onClick = { centerOn(inv.x.toLong(), inv.y.toLong()) }) { Text("View", color = WeatheredAsh) }
                            androidx.compose.material3.TextButton(onClick = { onAnswerTeleportInvite(inv, false) }) { Text("Decline", color = EmberCrimson) }
                            androidx.compose.material3.TextButton(onClick = { onAnswerTeleportInvite(inv, true) },
                                modifier = Modifier.testTag("teleport_invite_accept")) { Text("Teleport", color = CrownGold) }
                        }
                    }
                }
            }
            if (canFound && empire.allianceId.isNotBlank()) {
                Surface(
                    color = BasaltSlate.copy(alpha = 0.9f),
                    border = BorderStroke(1.dp, CrownGold.copy(alpha = 0.6f)),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(
                        text = "Leader: long-press an open spot to raise your alliance stronghold",
                        style = MaterialTheme.typography.labelMedium,
                        color = CrownGold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
        }

        // Right: the same bubbles as the citadel
        Column(
            modifier = Modifier.align(Alignment.TopEnd).padding(top = hudPadding.calculateTopPadding()).padding(top = 12.dp, end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            QuestsButton(badge = questsBadge, onClick = onOpenQuests, label = "Quests")
            QuestsButton(badge = 0, onClick = onOpenEvents, icon = "🏆", label = "Events")
        }

        // Bottom Controls: map tools, coordinates + Return, active marches
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = hudPadding.calculateBottomPadding())
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Left: map tools
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                MapToolButton("🗺", "World", "map_overview") { overviewOpen = true }
                MapToolButton("🔎", "Search", "map_search") { searchOpen = true }
                if (realms.size > 1) MapToolButton("🌍", "Realms", "map_realms") { realmsOpen = true }
            }
            // Coordinates of the middle of the screen, a go-to search, and Return home
            val (cxw, cyw) = if (canvasSize.width > 0) screenToWorld(Offset(canvasSize.width / 2f, canvasSize.height / 2f), canvasSize)
                else empire.coordX to empire.coordY
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(24.dp))
                        .background(Color(0xD915100C))
                        .border(BorderStroke(1.dp, CrownGold.copy(alpha = 0.5f)), RoundedCornerShape(24.dp))
                        .clickable { gotoOpen = true }
                        .padding(start = 6.dp, end = 16.dp, top = 4.dp, bottom = 4.dp)
                        .testTag("map_coords"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        Modifier.size(34.dp).background(Color(0xFF2A211A), CircleShape).border(BorderStroke(1.5.dp, CrownGold), CircleShape),
                        contentAlignment = Alignment.Center
                    ) { Text("🔍", fontSize = 15.sp) }
                    Spacer(Modifier.width(10.dp))
                    Text("X:${cxw.coerceIn(0L, REALM_SQUARES)}   Y:${cyw.coerceIn(0L, REALM_SQUARES)}", color = ParchmentIvory, fontSize = 17.sp,
                        fontWeight = FontWeight.Bold, fontFamily = androidx.compose.ui.text.font.FontFamily.Serif)
                }
                Spacer(Modifier.width(8.dp))
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(24.dp))
                        .background(Brush.verticalGradient(listOf(Color(0xFF6B4A22), Color(0xFF3A2614))))
                        .border(BorderStroke(1.dp, CrownGold), RoundedCornerShape(24.dp))
                        .clickable { camera = IsoCamera.lookingAt(empire.coordX + 1f, empire.coordY + 1f).clamped() }
                        .padding(horizontal = 14.dp, vertical = 9.dp)
                        .testTag("map_recenter_button"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("🏰", fontSize = 15.sp)
                    Spacer(Modifier.width(6.dp))
                    Text("Return", color = GildedHighlight, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                }
            }

        }
        // ---- armies and scouts on the move, battles, the ring menu
        val density = androidx.compose.ui.platform.LocalDensity.current.density
        fun centreOnScreen(x: Long, y: Long): Offset { val (gx, gy) = centreOf(x, y); return worldToScreenF(gx, gy, canvasSize) }
        if (canvasSize.width > 0) {
            flashes.filter { it.untilMs > nowEpochMs }.forEach { f -> BattleFire(centreOnScreen(f.x, f.y)) }
        }

        // timer pills, top left
        Column(
            Modifier.align(Alignment.TopStart).padding(top = hudPadding.calculateTopPadding() + 4.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            myMarches.forEach { m ->
                val total = (m.arrivesAtEpochMs - m.departedAtEpochMs).coerceAtLeast(1000L)
                val left = m.arrivesAtEpochMs - nowEpochMs
                MarchPill(
                    title = if (m.marchType == "GATHER") "Gather ${m.targetName}" else "To X:${m.toX} Y:${m.toY}",
                    leftMs = left, progress = 1f - left.toFloat() / total, scout = false,
                    onSpeedup = if (left > 0) ({ speedMarch = m }) else null, tag = "march_pill_${m.id}"
                )
            }
            scoutRuns.forEach { r ->
                MarchPill("Scouting ${r.name}", r.endMs - nowEpochMs,
                    (nowEpochMs - r.startMs).toFloat() / (r.endMs - r.startMs).coerceAtLeast(1), scout = true, onSpeedup = null, tag = "scout_pill")
            }
        }
        notice?.takeIf { it.second > nowEpochMs }?.let { BattleNotice(it.first, Modifier.align(Alignment.CenterStart).padding(bottom = 120.dp)) }

        // part 101: search for the nearest field or monster of a level, like the reference's search bar
        if (searchOpen) {
            MapSearchPanel(
                sprites = mapArt?.sprites ?: emptyMap(),
                unlockedMonster = empire.monsterLevel.toInt() + 1,
                remembered = empire.mapSearch,
                onSearch = { kind, level ->
                    onRememberSearch(kind.name, level)   // part 116: the server keeps it for next time
                    val (cx, cy) = if (canvasSize.width > 0) screenToWorld(Offset(canvasSize.width / 2f, canvasSize.height / 2f), canvasSize)
                        else empire.coordX to empire.coordY
                    val best = spawnsHere.filter { sp ->
                        sp.level == level && if (kind == MapSearchKind.MONSTER) sp.kind == "MONSTER"
                        else sp.kind == "TILE" && sp.resourceType == kind.resource && sp.gatherer == null && sp.allianceId == null
                    }.minByOrNull { sp ->
                        val dx = sp.posX / com.example.data.SERVER_MAP_SCALE - cx; val dy = sp.posY / com.example.data.SERVER_MAP_SCALE - cy
                        dx * dx + dy * dy
                    }
                    if (best == null) {
                        notice = "No free Lv $level ${kind.label} in this realm right now." to nowEpochMs + 3_500L
                    } else {
                        searchOpen = false
                        val sx = best.posX / com.example.data.SERVER_MAP_SCALE; val sy = best.posY / com.example.data.SERVER_MAP_SCALE
                        camera = IsoCamera.lookingAt(sx + 0.5f, sy + 0.5f, maxOf(camera.zoom, 0.9f)).clamped()
                        selectedTarget = MapTarget.SpawnSite(best)
                    }
                },
                onDismiss = { searchOpen = false },
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = hudPadding.calculateBottomPadding())
            )
        }

        spotRing?.let { spot ->
            val (sx, sy) = spot
            val actions = buildList {
                if (canBanner || canFound) add(RingAction("🏗", "Build", "ring_build") { spotRing = null; buildSpot = spot })
                if (canBanner) add(RingAction("📨", "Teleport Invite", "ring_invite") { spotRing = null; inviteSpot = spot })
                add(RingAction("🌀", "Teleport", "ring_teleport") { spotRing = null; placing = spot; centerOn(sx + 1, sy + 1) })
            }
            CastleRing(
                center = centreOnScreen(sx, sy),
                title = "Open ground",
                coords = "X: $sx, Y: $sy",
                actions = actions,
                onDismiss = { spotRing = null }
            )
        }

        placing?.let { (px, py) ->
            val have = homeEmpire.items[com.example.data.GemItem.TELEPORT_PRECISE.name] ?: 0L
            val price = com.example.data.GemItem.TELEPORT_PRECISE.gems
            val reason = placeCheck?.second
            Surface(
                color = BasaltSlate.copy(alpha = 0.95f),
                border = BorderStroke(1.dp, CrownGold.copy(alpha = 0.7f)),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                    .padding(start = 12.dp, end = 12.dp, bottom = hudPadding.calculateBottomPadding() + 10.dp)
                    .testTag("teleport_place_panel")
            ) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("🌀 Teleport to X: $px, Y: $py", color = CrownGold, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Text(reason?.let { "✖ $it" } ?: "✔ Open ground: your castle can land here.",
                        color = if (reason == null) Color(0xFF7CE36A) else Color(0xFFFF8A7A), fontSize = 13.sp)
                    Text("Drag the castle, or tap the map to move it.", color = WeatheredAsh, fontSize = 12.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        androidx.compose.material3.OutlinedButton(onClick = { placing = null }, modifier = Modifier.weight(1f).testTag("teleport_cancel"),
                            border = BorderStroke(1.dp, WeatheredAsh)) { Text("Cancel", color = ParchmentIvory) }
                        androidx.compose.material3.Button(
                            onClick = { onTeleportHere(px, py); placing = null },
                            enabled = reason == null && (have > 0 || homeEmpire.gems >= price),
                            colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = CrownGold, contentColor = Color(0xFF1A140C)),
                            modifier = Modifier.weight(1f).testTag("teleport_confirm")
                        ) { Text(if (have > 0) "Teleport (📍 $have)" else "Teleport (💎 ${formatCompact(price)})", fontWeight = FontWeight.Bold) }
                    }
                }
            }
        }

        ringTarget?.let { t ->
            val isOwn = t.id == empire.userId || (t is MapTarget.CampSite && t.camp.ownerUid == empire.userId)
            val isAlly = empire.allianceId.isNotBlank() && ((t is MapTarget.PlayerCastle && t.kingdom.allianceId == empire.allianceId) ||
                (t is MapTarget.CampSite && t.camp.ownerAllianceId == empire.allianceId))
            val shielded = t is MapTarget.PlayerCastle && t.kingdom.shieldUntilEpochMs > nowEpochMs
            val resource = t is MapTarget.NpcSite && t.node.targetType == "RESOURCE"
            val hostile = !isOwn && !isAlly && !shielded
            val tType = when (t) { is MapTarget.PlayerCastle -> "KINGDOM"; is MapTarget.CampSite -> "CAMP"; else -> "BASTION" }
            val actions = buildList {
                if (t is MapTarget.PlayerCastle) add(RingAction("🪪", "User Info", "ring_info") { ringTarget = null; onViewProfile(t.kingdom.ownerUid) })
                if (t is MapTarget.PlayerCastle && hostile) add(RingAction("🔭", "Scout", "ring_scout") { ringTarget = null; scoutConfirm = t })
                if (resource) add(RingAction("⛏", "Gather", "ring_gather") { ringTarget = null; dispatchTarget = t })
                else if (hostile) add(RingAction("⚔", "Attack", "ring_attack") { ringTarget = null; dispatchTarget = t })
                if (hostile && !resource && t !is MapTarget.CampSite && !visiting && alliance != null)
                    add(RingAction("📯", "Declare War", "ring_rally") {
                        ringTarget = null
                        onLaunchRally(tType, t.id, t.name, t.coordX, t.coordY, t.power)
                    })
                if (isOwn) add(RingAction("🏰", "My Castle", "ring_home") { ringTarget = null })
            }
            val c = centreOnScreen(t.coordX, t.coordY)
            CastleRing(
                center = Offset(c.x, c.y - (if (t is MapTarget.PlayerCastle) 22f else 10f) * density),
                title = t.name + if (shielded) "  🛡 shielded" else if (isAlly) "  (ally)" else "",
                coords = "X: ${t.coordX}, Y: ${t.coordY}",
                actions = actions,
                onDismiss = { ringTarget = null }
            )
        }
    }

    scoutConfirm?.let { t ->
        val cost = com.example.data.Scouting.cost(t.kingdom.keepLevel)
        val travel = (GameCatalog.marchDurationMs(empire.coordX, empire.coordY, t.coordX, t.coordY, alliance,
            Research.bonusPct(empire, ResearchType.CARTOGRAPHY)) / 4).coerceIn(4_000L, 20_000L)
        ScoutConfirmDialog(t.name, t.kingdom.avatar, t.coordX, t.coordY, cost, empire.gold, travel,
            onScout = {
                scoutConfirm = null
                scoutRuns.add(ScoutRun(t.kingdom.ownerUid, t.name, empire.coordX, empire.coordY, t.coordX, t.coordY, nowEpochMs, nowEpochMs + travel))
            },
            onDismiss = { scoutConfirm = null })
    }
    dispatchTarget?.let { t ->
        val gather = (t is MapTarget.NpcSite && t.node.targetType == "RESOURCE") || (t is MapTarget.SpawnSite && t.spawn.isTile)
        val travel = GameCatalog.marchDurationMs(empire.coordX, empire.coordY, t.coordX, t.coordY, alliance, Research.bonusPct(empire, ResearchType.CARTOGRAPHY))
        DispatchScreen(
            empire = empire, targetName = t.name,
            targetLine = when (t) {
                is MapTarget.PlayerCastle -> "Keep Lv ${t.kingdom.keepLevel} • X:${t.coordX} Y:${t.coordY}"
                is MapTarget.NpcSite -> "Lv ${t.node.level} • X:${t.coordX} Y:${t.coordY}"
                is MapTarget.SpawnSite -> "Tile X:${t.spawn.gridX} Y:${t.spawn.gridY}" +
                    if (t.spawn.isMonster) " • weak to ${com.example.data.Monsters.weakness(t.spawn.level).displayName}" else ""
                else -> "X:${t.coordX} Y:${t.coordY}"
            },
            targetAvatar = (t as? MapTarget.PlayerCastle)?.kingdom?.avatar,
            gather = gather, travelMs = travel, onSaveFormation = onSaveFormation,
            gatherNeed = (t as? MapTarget.SpawnSite)?.spawn?.takeIf { it.isTile && it.allianceId == null }?.remaining,
            maxHits = if (t is MapTarget.SpawnSite && t.spawn.isMonster && com.example.data.Vip.level(empire.vipPoints) >= 3) 5 else 1,
            onHits = onMonsterHits,
            heroes = heroState.takeIf { !gather }, onHeroes = onMarchHeroes,
            onDispatch = { army ->
                dispatchTarget = null
                val tType = when (t) { is MapTarget.PlayerCastle -> "KINGDOM"; is MapTarget.CampSite -> "CAMP"; is MapTarget.SpawnSite -> t.spawn.targetType
                    else -> if (gather) "RESOURCE" else "BASTION" }
                onDispatchMarch(if (gather) "GATHER" else "RAID", tType, t.id, t.name, t.coordX, t.coordY, army)
            },
            onDismiss = { dispatchTarget = null }
        )
    }
    speedMarch?.let { m ->
        val live = activeMarches.firstOrNull { it.id == m.id }
        if (live == null) speedMarch = null else {
            val total = (live.arrivesAtEpochMs - live.departedAtEpochMs).coerceAtLeast(1000L)
            val left = live.arrivesAtEpochMs - nowEpochMs
            MarchSpeedupDialog(left, 1f - left.toFloat() / total, empire,
                onPace = { faster -> onSpeedupMarch(live, faster); speedMarch = null },
                onRecall = { onRecallMarch(live); speedMarch = null },
                onDismiss = { speedMarch = null },
                onInstantReturn = if (live.marchType == "GATHER" && live.targetType == "RTILE" && com.example.data.Vip.level(empire.vipPoints) >= 2)
                    ({ onInstantReturn(live); speedMarch = null }) else null)
        }
    }

    if (realmsOpen) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { realmsOpen = false },
            containerColor = ForgedIron,
            title = { Text("Realms", color = CrownGold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    RealmSwitcher(
                        realms = realms, shownRealmId = shownRealmId, homeRealmId = homeRealmId,
                        campRealmId = myCamp?.realmId, onSelectRealm = { onSelectRealm(it); realmsOpen = false }
                    )
                    val others = realms.filter { it.id != homeRealmId }
                    if (others.isNotEmpty()) {
                        Text("MOVE YOUR CASTLE", style = MaterialTheme.typography.labelMedium, color = CrownGold)
                        others.forEach { r ->
                            androidx.compose.material3.OutlinedButton(
                                onClick = { migrateTarget = r },
                                border = BorderStroke(1.dp, CrownGold.copy(alpha = 0.7f)),
                                modifier = Modifier.fillMaxWidth().testTag("migrate_${r.id}")
                            ) { Text("Move to ${r.name}", color = ParchmentIvory) }
                        }
                    }
                }
            },
            confirmButton = { androidx.compose.material3.TextButton(onClick = { realmsOpen = false }) { Text("Close", color = CrownGold) } }
        )
    }
    migrateTarget?.let { r ->
        val free = homeEmpire.keepLevel <= 6
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { migrateTarget = null },
            containerColor = ForgedIron,
            title = { Text("Move to ${r.name}?", color = CrownGold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Your castle moves to open ground in the outer lands of ${r.name}, with an 8-hour shield.", color = ParchmentIvory)
                    Text("• Cost: " + if (free) "free (once, while your Castle is level 6 or lower)" else "💎 2,000 Gems", color = ParchmentIvory)
                    Text("• Every march, garrison, camp and reinforcement must be home first.", color = WeatheredAsh)
                    if (homeEmpire.allianceId.isNotBlank()) Text(
                        "• You leave your alliance" + if (homeEmpire.allianceRole == "LEADER") ": the next officer becomes leader (or it disbands if you're alone)." else ".",
                        color = EmberCrimson)
                    Text("• You can move realms once every 7 days.", color = WeatheredAsh)
                }
            },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    onMigrateRealm(r.id, r.name); migrateTarget = null; realmsOpen = false
                }, modifier = Modifier.testTag("migrate_confirm")) { Text("Move", color = CrownGold) }
            },
            dismissButton = { androidx.compose.material3.TextButton(onClick = { migrateTarget = null }) { Text("Cancel", color = WeatheredAsh) } }
        )
    }
    if (gotoOpen) {
        GoToDialog(
            onGo = { x, y -> gotoOpen = false; centerOn(x, y) },
            onDismiss = { gotoOpen = false }
        )
    }

    (selectedTarget as? MapTarget.StrongholdSite)?.let { site ->
        val live = strongholds.firstOrNull { it.id == site.stronghold.id } ?: site.stronghold
        StrongholdSheet(
            stronghold = live,
            empire = empire,
            alliance = alliance,
            isPactAlly = live.allianceId in pactAllianceIds,
            onDismiss = { selectedTarget = null },
            onReinforce = { army -> onReinforceStronghold(live, army); selectedTarget = null },
            onWithdraw = { onWithdrawGarrison(live); selectedTarget = null },
            onCallForAid = { msg -> onCallForAid(msg); selectedTarget = null },
            onEndCallForAid = { onEndCallForAid(); selectedTarget = null },
            onSiege = { army ->
                onDispatchMarch("RAID", "STRONGHOLD", live.id, live.displayName, live.coordX, live.coordY, army)
                selectedTarget = null
            },
            onRally = {
                onLaunchRally("STRONGHOLD", live.id, live.displayName, live.coordX, live.coordY, live.defensePower(0L))
                selectedTarget = null
            }
        )
    }

    if (overviewOpen) {
        val view = if (canvasSize.width > 0) {
            // the screen is a rotated window on the grid: its 4 corners' extent in squares
            val cs = listOf(Offset(0f, 0f), Offset(canvasSize.width.toFloat(), 0f), Offset(0f, canvasSize.height.toFloat()),
                Offset(canvasSize.width.toFloat(), canvasSize.height.toFloat())).map { screenToWorld(it, canvasSize) }
            Offset(cs.minOf { it.first }.toFloat(), cs.minOf { it.second }.toFloat()) to Offset(cs.maxOf { it.first }.toFloat(), cs.maxOf { it.second }.toFloat())
        } else null
        RealmOverview(
            realmId = realmId, realmName = realms.firstOrNull { it.id == realmId }?.name ?: "",
            myUid = empire.userId, myAllianceId = empire.allianceId, pactAllianceIds = pactAllianceIds,
            kingdoms = kingdoms, strongholds = strongholdsHere, landmarks = landmarksHere,
            banners = banners.filter { it.realmId.isBlank() || it.realmId == shownRealmId }, spawns = spawnsHere, dragon = dragonHere,
            view = view, onGo = { x, y -> centerOn(x, y) }, onDismiss = { overviewOpen = false }
        )
    }

    (selectedTarget as? MapTarget.SpawnSite)?.let { site ->
        val live = spawnsHere.firstOrNull { it.id == site.spawn.id }
        if (live == null) selectedTarget = null else SpawnSheet(
            spawn = live, empire = empire, alliance = alliance, nowEpochMs = nowEpochMs, visiting = visiting,
            onHunt = { selectedTarget = null; dispatchTarget = MapTarget.SpawnSite(live) },
            onGather = { selectedTarget = null; dispatchTarget = MapTarget.SpawnSite(live) },
            onRally = { ten -> selectedTarget = null; onRallyBoss(live, ten) },
            onDismiss = { selectedTarget = null },
            lootPreview = lootPreview, onLoadLoot = onLoadLoot
        )
    }

    (selectedTarget as? MapTarget.DragonSite)?.let { site ->
        val live = dragons.firstOrNull { it.id == site.dragon.id }
        if (live != null && live.isAlive) {
            DragonSheet(
                dragon = live,
                empire = empire,
                alliance = alliance,
                visiting = visiting,
                nowEpochMs = nowEpochMs,
                onDismiss = { selectedTarget = null },
                onStrike = { army -> onStrikeDragon(live, army); selectedTarget = null },
                onRally = { onRallyDragon(live); selectedTarget = null },
                onLoadBoard = onLoadDragonBoard,
                onViewProfile = { uid -> selectedTarget = null; onViewProfile(uid) }
            )
        }
    }

    (selectedTarget as? MapTarget.LandmarkSite)?.let { site ->
        val live = landmarks.firstOrNull { it.id == site.landmark.id } ?: site.landmark
        val friendly = live.isHeld && empire.allianceId.isNotBlank() &&
            (live.holderAllianceId == empire.allianceId || live.holderAllianceId in pactAllianceIds)
        LandmarkSheet(
            landmark = live,
            empire = empire,
            alliance = alliance,
            isFriendly = friendly,
            onDismiss = { selectedTarget = null },
            onAttack = { army -> onAttackLandmark(live, army); selectedTarget = null },
            onReinforce = { army -> onReinforceLandmark(live, army); selectedTarget = null },
            onWithdraw = { onWithdrawLandmark(live); selectedTarget = null },
            onOpenCourt = { selectedTarget = null; onOpenRoyalCourt() },
            onRally = {
                onLaunchRally("LANDMARK", live.id, live.name, live.coordX, live.coordY, live.defenseEstimate)
                selectedTarget = null
            }
        )
    }

    expeditionSpot?.let { (ex, ey) ->
        ExpeditionDialog(
            x = ex,
            y = ey,
            realmName = realms.firstOrNull { it.id == shownRealmId }?.name ?: "this realm",
            homeEmpire = homeEmpire,
            onConfirm = { army -> onSendExpedition(ex, ey, army); expeditionSpot = null },
            onDismiss = { expeditionSpot = null }
        )
    }

    bannerSpot?.let { (bx, by) ->
        BannerDialog(x = bx, y = by, empire = empire, banners = banners,
            onPlant = { onPlantBanner(bx, by); bannerSpot = null },
            onMine = { res -> onBuildMine(bx, by, res); bannerSpot = null },
            onDismiss = { bannerSpot = null },
            canPlant = canBanner,
            onBurn = { b -> burnBanner = b; bannerSpot = null })
    }
    burnBanner?.let { b ->
        val bx = (b.gx / 6).toLong(); val by = (b.gy / 6).toLong()
        DispatchScreen(
            empire = empire, targetName = "Rival banner", targetLine = "X:$bx Y:$by • ${formatCompact(Territory.BANNER_GUARD)}+ militia",
            targetAvatar = null, gather = false,
            travelMs = GameCatalog.marchDurationMs(empire.coordX, empire.coordY, bx, by, alliance, Research.bonusPct(empire, ResearchType.CARTOGRAPHY)),
            onDispatch = { army -> burnBanner = null; onDispatchMarch("RAID", "BANNER", b.id, "Rival banner", bx, by, army) },
            onDismiss = { burnBanner = null })
    }

    buildSpot?.let { (bx, by) ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { buildSpot = null },
            containerColor = ForgedIron,
            title = { Text("Alliance Territory", color = CrownGold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Build at X:$bx Y:$by", color = WeatheredAsh, fontSize = 13.sp)
                    if (canFound) BuildChoice("🏰", "Alliance Stronghold", "Your alliance's centre. Claims the land around it.", "build_stronghold") {
                        buildSpot = null; foundSpot = bx to by
                    }
                    if (canBanner) BuildChoice("🚩", "Banner", "Extends alliance territory. Must touch your land.", "build_banner") {
                        buildSpot = null; bannerSpot = bx to by
                    }
                    if (canBanner) BuildChoice("⛏", "Alliance Mine", "A resource mine inside your territory.", "build_mine") {
                        buildSpot = null; bannerSpot = bx to by
                    }
                }
            },
            confirmButton = {},
            dismissButton = { androidx.compose.material3.TextButton(onClick = { buildSpot = null }) { Text("Close", color = WeatheredAsh) } }
        )
    }
    inviteSpot?.let { (ix, iy) ->
        val picks = allianceMembers.filter { it.id != empire.userId && !it.isBot }
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { inviteSpot = null },
            containerColor = ForgedIron,
            title = { Text("Teleport Invite", color = CrownGold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Invite a member to X:$ix Y:$iy. They teleport free if they accept (24h).", color = WeatheredAsh, fontSize = 12.sp)
                    if (picks.isEmpty()) Text("No other members yet.", color = ParchmentIvory)
                    androidx.compose.foundation.lazy.LazyColumn(Modifier.heightIn(max = 360.dp)) {
                        items(picks.size) { i ->
                            val m = picks[i]
                            Row(
                                Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(m.name, color = ParchmentIvory, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                    Text(m.role.lowercase().replaceFirstChar { it.uppercase() } + " • Castle ${m.keepLevel} • ⚔ ${formatCompact(m.power)}", color = WeatheredAsh, fontSize = 11.sp)
                                }
                                androidx.compose.material3.TextButton(onClick = { onSendTeleportInvite(m, ix, iy) },
                                    modifier = Modifier.testTag("invite_${m.id}")) { Text("Invite", color = CrownGold) }
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { androidx.compose.material3.TextButton(onClick = { inviteSpot = null }) { Text("Done", color = WeatheredAsh) } }
        )
    }

    foundSpot?.let { (fx, fy) ->
        FoundStrongholdDialog(
            x = fx,
            y = fy,
            empire = empire,
            onConfirm = { onFoundStronghold(fx, fy); foundSpot = null },
            onDismiss = { foundSpot = null }
        )
    }

    // Tactical Target Command Bottom Sheet
    // part 116: tapping the Wyrm opens its event screen
    LaunchedEffect(selectedTarget) { if (selectedTarget is MapTarget.WyrmSite) { selectedTarget = null; wyrmOpen = true } }
    if (wyrmOpen) WyrmEventScreen(
        state = wyrm, shop = wyrmShop, empire = empire, alliance = alliance, nowEpochMs = nowEpochMs,
        onStrike = onStrikeWyrm, onRally = onRallyWyrm, onLoadShop = onLoadWyrmShop, onBuy = onBuyWyrm,
        onSetCosmetics = onSetCosmetics, onDismiss = { wyrmOpen = false }
    )

    selectedTarget?.takeIf { it !is MapTarget.StrongholdSite && it !is MapTarget.LandmarkSite && it !is MapTarget.DragonSite && it !is MapTarget.SpawnSite && it !is MapTarget.WyrmSite }?.let { target ->
        val isOwnCastle = target.id == empire.userId ||
            (target is MapTarget.CampSite && target.camp.ownerUid == empire.userId)
        val isResource = target is MapTarget.NpcSite && target.node.targetType == "RESOURCE"
        val isShielded = target is MapTarget.PlayerCastle && target.kingdom.shieldUntilEpochMs > nowEpochMs
        val isAllyCastle = (target is MapTarget.CampSite && empire.allianceId.isNotBlank() &&
            target.camp.ownerAllianceId == empire.allianceId) || target is MapTarget.PlayerCastle &&
            empire.allianceId.isNotBlank() &&
            target.kingdom.allianceId == empire.allianceId
        val travelMs = GameCatalog.marchDurationMs(
            empire.coordX, empire.coordY, target.coordX, target.coordY, alliance, Research.bonusPct(empire, ResearchType.CARTOGRAPHY)
        )

        var army by remember(target) { mutableStateOf(Army.of(empire).scaled(0.65f)) }
        val sendSiege = army.siege
        val sentPower = army.power

        ModalBottomSheet(
            onDismissRequest = { selectedTarget = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = ForgedIron
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (target is MapTarget.PlayerCastle) {
                        LordAvatar(
                            avatar = target.kingdom.avatar,
                            avatarUrl = target.kingdom.avatarUrl,
                            size = 52.dp,
                            ringColor = when {
                                isOwnCastle -> CrownGold
                                isAllyCastle -> RoyalAzure
                                else -> EmberCrimson
                            },
                            modifier = Modifier.clickable { onViewProfile(target.kingdom.ownerUid) }
                        )
                        Spacer(Modifier.width(12.dp))
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = target.name,
                            style = MaterialTheme.typography.headlineSmall,
                            color = ParchmentIvory
                        )
                        if (target is MapTarget.PlayerCastle) {
                            Text(
                                text = "View profile ›",
                                style = MaterialTheme.typography.labelLarge,
                                color = CrownGold,
                                modifier = Modifier.clickable { onViewProfile(target.kingdom.ownerUid) }
                            )
                        }
                        Text(
                            text = "Coordinates (${target.coordX}, ${target.coordY}) • March ETA ${formatCountdown(com.example.data.TroopRoster.travelMs(travelMs, empire, army))}" +
                                " • speed ${com.example.data.TroopRoster.armySpeed(empire, army)} • load ${formatCompact(com.example.data.TroopRoster.armyLoad(empire, army))}",
                            style = MonoStatStyle,
                            color = CrownGold
                        )
                    }
                    Surface(
                        color = BurnishedCharcoal,
                        border = BorderStroke(1.dp, EtchedSteel),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = when {
                                isResource -> "RESOURCE"
                                target is MapTarget.PlayerCastle && target.power == 0L && !isOwnCastle -> "DEF ? • scout"
                                else -> "DEF ${formatCompact(target.power)}"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isResource) ArcaneEmerald else EmberCrimson,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }

                if (target is MapTarget.NpcSite && target.node.targetType == "RESOURCE") {
                    Text(
                        text = "Lv.${target.node.level} Resource Deposit — Dispatch troops to harvest ${target.node.resourceType?.displayName ?: "Resources"} safely.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = WeatheredAsh
                    )
                } else if (target is MapTarget.NpcSite) {
                    Text(
                        text = "Lv.${target.node.level} Shadow Bastion — Victory grants plunder (${formatCompact(target.node.rewardFood)}F, ${formatCompact(target.node.rewardGold)}G) + 1 Speedup Hourglass.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = WeatheredAsh
                    )
                } else if (target is MapTarget.CampSite) {
                    Text(
                        text = "Visitor camp from another realm • ${formatCompact(target.camp.troopPower)} troop power. " +
                            "Rout it and the survivors flee home through the Waygate.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = WeatheredAsh
                    )
                } else if (target is MapTarget.PlayerCastle) {
                    val tagText = if (target.kingdom.allianceTag.isNotBlank()) "[${target.kingdom.allianceTag}] " else ""
                    val aiText = if (target.kingdom.isBot) "AI Lord • " else ""
                    Text(
                        text = "${aiText}${tagText}Keep Lv.${target.kingdom.keepLevel} • Total Power ${formatCompact(target.kingdom.power)}" +
                            if (isShielded) " • Protected by Peace Shield" else "",
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (isShielded) ArcaneEmerald else WeatheredAsh
                    )
                }

                if (target is MapTarget.PlayerCastle && !isOwnCastle && !isAllyCastle && !isShielded) {
                    val scoutCost = com.example.data.Scouting.cost(target.kingdom.keepLevel)
                    OutlinedButton(
                        onClick = {
                            onScoutCastle(target.kingdom.ownerUid, target.name)
                            selectedTarget = null
                        },
                        enabled = empire.gold >= scoutCost,
                        border = BorderStroke(1.dp, CrownGold),
                        modifier = Modifier.fillMaxWidth().testTag("scout_castle_button")
                    ) {
                        Icon(Icons.Filled.Visibility, contentDescription = null, tint = CrownGold)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "Scout • ${formatCompact(scoutCost)} Gold • Watchtower Lv ${empire.watchtowerLevel}",
                            color = CrownGold
                        )
                    }
                }

                if (!isOwnCastle && !isAllyCastle && !isShielded) {
                    ArmyPicker(
                        home = Army.of(empire), army = army, onChange = { army = it },
                        accent = if (isResource) ArcaneEmerald else WarCrimson,
                        cap = com.example.data.Research.marchCap(empire)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (isResource) {
                            GildedButton(
                                text = "March & Gather",
                                icon = Icons.Filled.Flag,
                                enabled = sentPower > 0L,
                                onClick = {
                                    onDispatchMarch(
                                        "GATHER", "RESOURCE", target.id, target.name,
                                        target.coordX, target.coordY,
                                        army
                                    )
                                    selectedTarget = null
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("dispatch_gather_button")
                            )
                        } else {
                            CrimsonButton(
                                text = "March & Raid",
                                icon = Icons.Filled.Whatshot,
                                enabled = sentPower > 0L,
                                onClick = {
                                    val tType = when (target) {
                                        is MapTarget.PlayerCastle -> "KINGDOM"
                                        is MapTarget.CampSite -> "CAMP"
                                        else -> "BASTION"
                                    }
                                    onDispatchMarch(
                                        "RAID", tType, target.id, target.name,
                                        target.coordX, target.coordY,
                                        army
                                    )
                                    selectedTarget = null
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("dispatch_raid_button")
                            )
                            if (target !is MapTarget.CampSite && !visiting) GildedButton(
                                text = "Rally",
                                icon = Icons.Filled.Groups,
                                enabled = alliance != null,
                                onClick = {
                                    val tType = when (target) {
                                        is MapTarget.PlayerCastle -> "KINGDOM"
                                        is MapTarget.CampSite -> "CAMP"
                                        else -> "BASTION"
                                    }
                                    onLaunchRally(
                                        tType, target.id, target.name,
                                        target.coordX, target.coordY, target.power
                                    )
                                    selectedTarget = null
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("launch_rally_button")
                            )
                        }
                    }
                    if (!isResource && alliance == null) {
                        Text(
                            text = "Join or found an Alliance to coordinate War Rallies.",
                            style = MaterialTheme.typography.bodySmall,
                            color = WeatheredAsh
                        )
                    }
                } else {
                    Surface(
                        color = BurnishedCharcoal,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (isShielded) Icons.Filled.Shield else Icons.Filled.MyLocation,
                                contentDescription = null,
                                tint = CrownGold
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = when {
                                    isOwnCastle && target is MapTarget.CampSite -> "Your camp. Its troops raid targets in this realm."
                                    isOwnCastle -> "This is your Obsidian Citadel."
                                    isAllyCastle && target is MapTarget.CampSite -> "An allied camp."
                                    isAllyCastle -> "Allied Citadel — friendly territory."
                                    else -> "Protected by an active Obsidian Peace Shield."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = ParchmentIvory
                            )
                        }
                    }
                    // part 51: station troops in an ally's castle, or send them resources
                    if (isAllyCastle && target is MapTarget.PlayerCastle && !visiting) {
                        var tradeOpen by remember(target) { mutableStateOf(false) }
                        ArmyPicker(
                            home = Army.of(empire), army = army, onChange = { army = it },
                            accent = RoyalAzure, cap = Research.marchCap(empire)
                        )
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            GildedButton(
                                text = "Reinforce",
                                icon = Icons.Filled.Shield,
                                enabled = army.units > 0,
                                onClick = {
                                    onDispatchMarch("REINFORCE", "KINGDOM", target.id, target.name, target.coordX, target.coordY, army)
                                    selectedTarget = null
                                },
                                modifier = Modifier.weight(1f).testTag("reinforce_castle_button")
                            )
                            GildedButton(
                                text = "Send Resources",
                                onClick = { onOpenTrade(); tradeOpen = true },
                                modifier = Modifier.weight(1f).testTag("send_resources_button")
                            )
                        }
                        Text(
                            "Reinforcements stay in their castle and fight when it's attacked. Recall them from your Embassy.",
                            style = MaterialTheme.typography.bodySmall, color = WeatheredAsh
                        )
                        if (tradeOpen) {
                            TradeDialog(
                                empire = empire, targetName = target.name, status = tradeStatus,
                                onSend = { f, t, st, g -> onSendResources(target.id, target.name, f, t, st, g); tradeOpen = false; selectedTarget = null },
                                onDismiss = { tradeOpen = false }
                            )
                        }
                    }
                }
                Spacer(Modifier.height(18.dp))
            }
        }
    }
}

@Composable
private fun MapLegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(9.dp)
                .background(color, CircleShape)
        )
        Spacer(Modifier.width(5.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = ParchmentIvory,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun MapToolButton(icon: String, label: String, tag: String, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(64.dp)) {
        Box(
            Modifier.size(52.dp).clip(CircleShape)
                .background(Brush.radialGradient(listOf(Color(0xFF3A2C1E), Color(0xE6120D09))))
                .border(BorderStroke(2.dp, Brush.linearGradient(listOf(Color(0xFFFFE6A0), CrownGold, Color(0xFF7A5A20)))), CircleShape)
                .clickable(onClick = onClick)
                .testTag(tag),
            contentAlignment = Alignment.Center
        ) { Text(icon, fontSize = 24.sp) }
        Text(label, color = Color(0xFFF7EBD0), fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1,
            modifier = Modifier.padding(top = 2.dp).background(Color(0x99000000), RoundedCornerShape(6.dp)).padding(horizontal = 5.dp))
    }
}



/** Jump the map to any spot by its coordinates. */
@Composable
private fun GoToDialog(onGo: (Long, Long) -> Unit, onDismiss: () -> Unit) {
    var x by remember { mutableStateOf("") }
    var y by remember { mutableStateOf("") }
    val xv = x.toLongOrNull()?.takeIf { it in 0L..REALM_SQUARES }
    val yv = y.toLongOrNull()?.takeIf { it in 0L..REALM_SQUARES }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ForgedIron,
        title = { Text("Go to coordinates", color = CrownGold, fontWeight = FontWeight.Bold) },
        text = {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                androidx.compose.material3.OutlinedTextField(x, { x = it.filter(Char::isDigit).take(3) }, label = { Text("X (0-$REALM_SQUARES)") },
                    singleLine = true, modifier = Modifier.weight(1f),
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number))
                androidx.compose.material3.OutlinedTextField(y, { y = it.filter(Char::isDigit).take(3) }, label = { Text("Y (0-$REALM_SQUARES)") },
                    singleLine = true, modifier = Modifier.weight(1f),
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number))
            }
        },
        confirmButton = {
            androidx.compose.material3.TextButton(onClick = { if (xv != null && yv != null) onGo(xv, yv) }, enabled = xv != null && yv != null) {
                Text("Go", color = if (xv != null && yv != null) CrownGold else WeatheredAsh, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = { androidx.compose.material3.TextButton(onClick = onDismiss) { Text("Cancel", color = WeatheredAsh) } }
    )
}

@Composable
private fun BuildChoice(icon: String, title: String, blurb: String, tag: String, onClick: () -> Unit) {
    Surface(
        color = BasaltSlate,
        border = BorderStroke(1.dp, CrownGold.copy(alpha = 0.5f)),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth().testTag(tag).clickable(onClick = onClick)
    ) {
        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(icon, fontSize = 26.sp)
            Spacer(Modifier.width(10.dp))
            Column {
                Text(title, color = CrownGold, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Text(blurb, color = WeatheredAsh, fontSize = 12.sp)
            }
        }
    }
}
