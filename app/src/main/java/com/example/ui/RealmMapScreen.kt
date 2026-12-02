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
        override val coordX: Long = Math.round(spawn.posX / com.example.data.SERVER_MAP_SCALE.toDouble())
        override val coordY: Long = Math.round(spawn.posY / com.example.data.SERVER_MAP_SCALE.toDouble())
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
    onRallyBoss: (com.example.data.WorldSpawn, Boolean) -> Unit = { _, _ -> }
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

    var panOffset by remember { mutableStateOf(Offset.Zero) }
    var zoomScale by remember { mutableFloatStateOf(1.15f) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var selectedTarget by remember { mutableStateOf<MapTarget?>(null) }
    val textMeasurer = rememberTextMeasurer()
    var targetsOpen by remember { mutableStateOf(false) }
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
    var overviewOpen by remember { mutableStateOf(false) }   // part 98
    var gotoOpen by remember { mutableStateOf(false) }

    var foundSpot by remember { mutableStateOf<Pair<Long, Long>?>(null) }
    var bannerSpot by remember { mutableStateOf<Pair<Long, Long>?>(null) }
    var burnBanner by remember { mutableStateOf<TurfBanner?>(null) }
    val canBanner = empire.allianceId.isNotBlank() && empire.allianceRole in setOf("LEADER", "OFFICER")
    val ownStronghold = strongholds.firstOrNull { it.allianceId == empire.allianceId && empire.allianceId.isNotBlank() }
    val canFound = empire.allianceRole == "LEADER" && ownStronghold == null &&
        (!visiting || campHere?.status == "CAMPED")

    val spawnsHere = spawns.filter { it.realmId == shownRealmId }
    val allTargets = remember(kingdoms, strongholdsHere, campsHere, landmarksHere, dragonHere?.id, spawnsHere) {
        listOfNotNull(dragonHere?.let { MapTarget.DragonSite(it) }) +
        spawnsHere.map { MapTarget.SpawnSite(it) } +
        strongholdsHere.map { MapTarget.StrongholdSite(it) } +
            landmarksHere.map { MapTarget.LandmarkSite(it) } +
            campsHere.map { MapTarget.CampSite(it) } +
            kingdoms.map { MapTarget.PlayerCastle(it) } +
            GameCatalog.worldNpcNodes.map { MapTarget.NpcSite(it) }
    }

    fun worldToScreenF(wx: Float, wy: Float, size: IntSize): Offset {
        val base = minOf(size.width, size.height).toFloat().coerceAtLeast(1f) * zoomScale
        val cx = size.width / 2f + panOffset.x
        val cy = size.height / 2f + panOffset.y
        val nx = (wx - empire.coordX) / 60f
        val ny = (wy - empire.coordY) / 60f
        return Offset(cx + nx * base, cy + ny * base)
    }

    fun worldToScreen(wx: Long, wy: Long, size: IntSize): Offset =
        worldToScreenF(wx.toFloat(), wy.toFloat(), size)

    fun screenToWorld(p: Offset, size: IntSize): Pair<Long, Long> {
        val base = minOf(size.width, size.height).toFloat().coerceAtLeast(1f) * zoomScale
        val cx = size.width / 2f + panOffset.x
        val cy = size.height / 2f + panOffset.y
        val wx = empire.coordX + (p.x - cx) / base * 60f
        val wy = empire.coordY + (p.y - cy) / base * 60f
        return wx.roundToLong() to wy.roundToLong()
    }

    /** Pan so the world spot (x, y) sits in the middle of the screen. */
    fun centerOn(wx: Long, wy: Long) {
        val base = minOf(canvasSize.width, canvasSize.height).toFloat().coerceAtLeast(1f) * zoomScale
        val limit = base * REALM_SQUARES / 60f * 1.08f   // part 96: room to reach any corner
        panOffset = Offset(
            (-(wx - empire.coordX) / 60f * base).coerceIn(-limit, limit),
            (-(wy - empire.coordY) / 60f * base).coerceIn(-limit, limit)
        )
    }

    // The realm's hand-painted map (assets/realms/<realm>.jpg); generated landscape if there isn't one.
    val realmId = shownRealmId.ifBlank { "realm-1" }
    val appContext = LocalContext.current.applicationContext
    val terrain by produceState<RealmTerrain?>(initialValue = null, realmId) {
        value = withContext(Dispatchers.IO) {
            // part 97: a detailed realm comes as 9 tiles (assets/realms/<realm>/0..8.jpg), loaded at half the memory
            val tiles = runCatching {
                val opts = BitmapFactory.Options().apply { inPreferredConfig = android.graphics.Bitmap.Config.RGB_565 }
                (0 until 9).map { i ->
                    appContext.assets.open("realms/$realmId/$i.jpg").use { BitmapFactory.decodeStream(it, null, opts)!!.asImageBitmap() }
                }
            }.getOrNull()
            if (tiles != null) return@withContext RealmTerrain(tiles[0], emptyList(), emptyList(), painted = true, tiles = tiles)
            runCatching {
                appContext.assets.open("realms/$realmId.jpg").use { stream ->
                    BitmapFactory.decodeStream(stream)?.asImageBitmap()
                }
            }.getOrNull()?.let { RealmTerrain(it, emptyList(), emptyList(), painted = true) }
                ?: RealmTerrainGenerator.generate(realmId)
        }
    }

    // Painted map sprites (assets/mapsprites); the drawn icons stay as a fallback.
    val sprites by produceState<Map<String, ImageBitmap>>(initialValue = emptyMap()) {
        value = withContext(Dispatchers.IO) {
            listOf(
                "castle1", "castle2", "castle3", "stronghold", "bastion", "obsidian", "camp",
                "lm_mine", "lm_quarry", "lm_lumber", "lm_farm", "lm_shrine",
                "res_food", "res_timber", "res_stone", "res_gold",
                "mon1", "mon2", "mon3", "mon4", "mon5", "boss1", "boss2", "boss3", "boss4", "boss5",   // part 89
                "dragon"   // part 90
            ).mapNotNull { name ->
                runCatching {
                    appContext.assets.open("mapsprites/$name.webp").use { BitmapFactory.decodeStream(it)?.asImageBitmap() }
                }.getOrNull()?.let { name to it }
            }.toMap()
        }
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
        // Interactive 2D Live Tactical Kingdom Map Canvas
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .onSizeChanged { canvasSize = it }
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        zoomScale = (zoomScale * zoom).coerceIn(0.15f, 3.2f)   // part 96: pinch out to see the whole realm
                        // Allow panning across the whole realm from wherever your keep is.
                        val limit = minOf(canvasSize.width, canvasSize.height) * zoomScale * REALM_SQUARES / 60f * 1.08f
                        panOffset = Offset(
                            (panOffset.x + pan.x).coerceIn(-limit, limit),
                            (panOffset.y + pan.y).coerceIn(-limit, limit)
                        )
                    }
                }
                .pointerInput(allTargets, panOffset, zoomScale, canvasSize, canFound, canBanner, visiting, myCamp?.id, banners) {
                    detectTapGestures(
                        onLongPress = { press ->
                            val spot = screenToWorld(press, canvasSize)
                            if (visiting && myCamp == null) expeditionSpot = spot
                            else if (canFound) foundSpot = spot
                            else if (!visiting && (canBanner || Territory.rivalsAt(banners, empire.allianceId, spot.first, spot.second).isNotEmpty())) bannerSpot = spot
                        }
                    ) { tap ->
                        // Painted sprites stand up from their base point, so aim taps at the middle of the art.
                        fun tapDistance(target: MapTarget): Double {
                            val pos = worldToScreen(target.coordX, target.coordY, canvasSize)
                            val lift = when (target) {
                                is MapTarget.PlayerCastle -> 26f * density
                                is MapTarget.StrongholdSite -> 22f * density
                                is MapTarget.DragonSite -> 18f * density
                                else -> 10f * density
                            }
                            return hypot((pos.x - tap.x).toDouble(), (pos.y - lift - tap.y).toDouble())
                        }
                        val hit = allTargets.minByOrNull { tapDistance(it) }
                        if (hit != null && tapDistance(hit) <= 46.0 * density) {
                            if (hit is MapTarget.PlayerCastle || hit is MapTarget.CampSite || hit is MapTarget.NpcSite) ringTarget = hit
                            else selectedTarget = hit
                        } else ringTarget = null
                    }
                }
                .testTag("realm_map_canvas")
        ) {
            // Atmospheric obsidian radial backdrop
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFF1A1622), ObsidianVoid),
                    center = Offset(size.width / 2f, size.height / 2f),
                    radius = maxOf(size.width, size.height) * 0.75f
                )
            )

            // Realm landscape
            terrain?.let { t ->
                val topLeft = worldToScreenF(0f, 0f, canvasSize)
                // part 96: the painting (and its trees and peaks, made for 100 squares) is stretched over the 300-square realm
                val stretch = REALM_SQUARES / RealmTerrainGenerator.WORLD_SIZE
                val bottomRight = worldToScreenF(REALM_SQUARES.toFloat(), REALM_SQUARES.toFloat(), canvasSize)
                val tiles = t.tiles
                if (tiles != null) {
                    // part 97: each tile covers a third of the realm; skip the ones off screen
                    val tw = (bottomRight.x - topLeft.x) / 3f; val th = (bottomRight.y - topLeft.y) / 3f
                    tiles.forEachIndexed { i, img ->
                        val l = topLeft.x + (i % 3) * tw; val tp = topLeft.y + (i / 3) * th
                        if (l + tw < 0 || tp + th < 0 || l > size.width || tp > size.height) return@forEachIndexed
                        drawImage(
                            image = img, srcOffset = IntOffset.Zero, srcSize = IntSize(img.width, img.height),
                            dstOffset = IntOffset(l.roundToInt(), tp.roundToInt()),
                            dstSize = IntSize((l + tw).roundToInt() - l.roundToInt() + 1, (tp + th).roundToInt() - tp.roundToInt() + 1),
                            filterQuality = FilterQuality.Medium
                        )
                    }
                } else drawImage(
                    image = t.image,
                    srcOffset = IntOffset.Zero,
                    srcSize = IntSize(t.image.width, t.image.height),
                    dstOffset = IntOffset(topLeft.x.roundToInt(), topLeft.y.roundToInt()),
                    dstSize = IntSize(
                        (bottomRight.x - topLeft.x).roundToInt().coerceAtLeast(1),
                        (bottomRight.y - topLeft.y).roundToInt().coerceAtLeast(1)
                    ),
                    filterQuality = if (t.painted) FilterQuality.Medium else FilterQuality.Low
                )

                // Trees and mountain peaks appear once you zoom in far enough to see them.
                val unitPx = minOf(canvasSize.width, canvasSize.height) * zoomScale / 60f
                if (unitPx >= 9f) {
                    val margin = unitPx * 2
                    fun visible(p: Offset) =
                        p.x > -margin && p.y > -margin && p.x < size.width + margin && p.y < size.height + margin

                    val treePath = Path()
                    val treeH = unitPx * 0.9f
                    val treeW = unitPx * 0.42f
                    t.trees.forEach { w ->
                        val p = worldToScreenF(w.x * stretch, w.y * stretch, canvasSize)
                        if (visible(p)) {
                            treePath.moveTo(p.x, p.y - treeH * 0.6f)
                            treePath.lineTo(p.x + treeW, p.y + treeH * 0.4f)
                            treePath.lineTo(p.x - treeW, p.y + treeH * 0.4f)
                            treePath.close()
                        }
                    }
                    drawPath(treePath, Color(0xFF13281A))

                    val peakPath = Path()
                    val snowPath = Path()
                    val peakH = unitPx * 1.3f
                    val peakW = unitPx * 0.9f
                    t.peaks.forEach { w ->
                        val p = worldToScreenF(w.x * stretch, w.y * stretch, canvasSize)
                        if (visible(p)) {
                            peakPath.moveTo(p.x, p.y - peakH * 0.6f)
                            peakPath.lineTo(p.x + peakW, p.y + peakH * 0.4f)
                            peakPath.lineTo(p.x - peakW, p.y + peakH * 0.4f)
                            peakPath.close()
                            snowPath.moveTo(p.x, p.y - peakH * 0.6f)
                            snowPath.lineTo(p.x + peakW * 0.32f, p.y - peakH * 0.28f)
                            snowPath.lineTo(p.x - peakW * 0.32f, p.y - peakH * 0.28f)
                            snowPath.close()
                        }
                    }
                    drawPath(peakPath, Color(0xFF3E3B37))
                    drawPath(snowPath, Color(0xFFD9D6CF))
                }
            }

            // Alliance turf (part 67): each banner claims 9 x 9 tiles
            val bannerPx = (worldToScreenF(com.example.data.Territory.SIDE_SQUARES, 0f, canvasSize).x - worldToScreenF(0f, 0f, canvasSize).x)
            banners.forEach { b ->
                val c = worldToScreenF(b.squareX, b.squareY, canvasSize)
                val own = b.allianceId == empire.allianceId
                val col = if (own) CrownGold else EmberCrimson
                val tl = Offset(c.x - bannerPx / 2, c.y - bannerPx / 2)
                drawRect(col.copy(alpha = 0.16f), tl, androidx.compose.ui.geometry.Size(bannerPx, bannerPx))
                drawRect(col.copy(alpha = 0.55f), tl, androidx.compose.ui.geometry.Size(bannerPx, bannerPx), style = Stroke(width = 1.5f * density))
                drawLine(col, Offset(c.x, c.y), Offset(c.x, c.y - 10f * density), strokeWidth = 1.5f * density)
                drawRect(col, Offset(c.x, c.y - 10f * density), androidx.compose.ui.geometry.Size(6f * density, 4f * density))
            }

            // Old roads from the realm's heart to each Shadow Bastion (painted maps have their own roads)
            val roadEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
            val heart = worldToScreen(REALM_CENTER, REALM_CENTER, canvasSize)
            if (terrain?.painted != true) GameCatalog.worldNpcNodes.filter { it.targetType == "BASTION" }.forEach { node ->
                drawLine(
                    color = Color(0xFF8A7650).copy(alpha = 0.55f),
                    start = heart,
                    end = worldToScreen(node.coordX, node.coordY, canvasSize),
                    strokeWidth = 2.5f,
                    pathEffect = roadEffect
                )
            }

            // Tactical grid lines
            val step = 30L
            for (g in 0L..REALM_SQUARES step step) {
                val pStartV = worldToScreen(g, 0L, canvasSize)
                val pEndV = worldToScreen(g, REALM_SQUARES, canvasSize)
                drawLine(EtchedSteel.copy(alpha = 0.10f), pStartV, pEndV, strokeWidth = 1f)

                val pStartH = worldToScreen(0L, g, canvasSize)
                val pEndH = worldToScreen(REALM_SQUARES, g, canvasSize)
                drawLine(EtchedSteel.copy(alpha = 0.10f), pStartH, pEndH, strokeWidth = 1f)
            }

            // Realm Center Citadel Territory Ring around the centre square
            val centerCrown = worldToScreen(REALM_CENTER, REALM_CENTER, canvasSize)
            drawCircle(
                color = WarCrimson.copy(alpha = 0.14f),
                radius = 360f * zoomScale,
                center = centerCrown
            )
            drawCircle(
                color = CrownGold.copy(alpha = 0.35f),
                radius = 360f * zoomScale,
                center = centerCrown,
                style = Stroke(width = 2f)
            )

            // Territory zones: each castle, stronghold and held landmark claims the land around it
            val tilePx = minOf(canvasSize.width, canvasSize.height) * zoomScale / 60f
            fun zoneColor(allianceId: String, ownerUid: String? = null): Color = when {
                ownerUid != null && ownerUid == empire.userId -> CrownGold
                allianceId.isNotBlank() && allianceId == empire.allianceId -> RoyalAzure
                allianceId.isNotBlank() && allianceId in pactAllianceIds -> Color(0xFF6FB7E0)
                allianceId.isNotBlank() -> EmberCrimson
                else -> WeatheredAsh
            }
            fun zone(center: Offset, tiles: Float, color: Color) {
                val r = tiles * tilePx
                drawCircle(color.copy(alpha = 0.10f), radius = r, center = center)
                drawCircle(color.copy(alpha = 0.32f), radius = r, center = center, style = Stroke(width = 2f))
            }
            kingdoms.forEach { k ->
                zone(worldToScreen(k.coordX, k.coordY, canvasSize), 3f + k.keepLevel / 3f, zoneColor(k.allianceId, k.ownerUid))
            }
            strongholdsHere.forEach { sh ->
                zone(worldToScreen(sh.coordX, sh.coordY, canvasSize), 7f, zoneColor(sh.allianceId))
            }
            landmarksHere.filter { it.isHeld }.forEach { lm ->
                zone(worldToScreen(lm.coordX, lm.coordY, canvasSize), 4f, zoneColor(lm.holderAllianceId))
            }

            // Animated Real-Time Marching Vectors
            val dashEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f), 0f)
            activeMarches.forEach { march ->
                val start = worldToScreen(march.fromX, march.fromY, canvasSize)
                val end = worldToScreen(march.toX, march.toY, canvasSize)
                val totalMs = (march.arrivesAtEpochMs - march.departedAtEpochMs).coerceAtLeast(1000L)
                val progress = ((smoothNow - march.departedAtEpochMs).toFloat() / totalMs.toFloat())
                    .coerceIn(0f, 1f)
                val currentPos = Offset(
                    start.x + (end.x - start.x) * progress,
                    start.y + (end.y - start.y) * progress
                )
                val lineColor = when {
                    march.ownerUid == empire.userId -> Color(0xFF3FE04A)
                    march.marchType == "GATHER" -> ArcaneEmerald
                    else -> EmberCrimson
                }
                // road still ahead: dashed; road already covered: solid trail behind the army
                drawLine(color = lineColor.copy(alpha = 0.7f), start = currentPos, end = end, strokeWidth = 3.5f, pathEffect = dashEffect)
                drawLine(color = lineColor.copy(alpha = 0.35f), start = start, end = currentPos, strokeWidth = 5f)
                if (march.ownerUid != empire.userId) {
                    drawCircle(color = lineColor.copy(alpha = 0.35f), radius = 15f, center = currentPos)
                    drawCircle(color = lineColor, radius = 7f, center = currentPos)
                }
            }
            // scout riders' paths
            scoutRuns.forEach { r ->
                val a0 = worldToScreen(r.fromX, r.fromY, canvasSize); val b0 = worldToScreen(r.toX, r.toY, canvasSize)
                val sp = ((smoothNow - r.startMs).toFloat() / (r.endMs - r.startMs).coerceAtLeast(1)).coerceIn(0f, 1f)
                val at = Offset(a0.x + (b0.x - a0.x) * sp, a0.y + (b0.y - a0.y) * sp)
                drawLine(Color(0xFF3FE04A).copy(alpha = 0.7f), at, b0, strokeWidth = 3.5f, pathEffect = dashEffect)
                drawLine(Color(0xFF3FE04A).copy(alpha = 0.35f), a0, at, strokeWidth = 5f)
            }

            // Map markers scale with zoom but stay readable
            val unitPxMarkers = minOf(canvasSize.width, canvasSize.height) * zoomScale / 60f
            val markerS = (unitPxMarkers * 0.95f).coerceIn(9f, 30f)
            val showLabels = unitPxMarkers >= 11f

            // NPC resource sites & Shadow Bastions
            GameCatalog.worldNpcNodes.forEach { node ->
                val pos = worldToScreen(node.coordX, node.coordY, canvasSize)
                if (node.targetType == "BASTION") {
                    val sprite = if (node.id == "bastion_5") sprites["obsidian"] ?: sprites["bastion"] else sprites["bastion"]
                    if (sprite != null) drawMapSprite(sprite, pos, markerS * (if (node.id == "bastion_5") 5.0f else 4.0f))
                    else drawBastion(pos, markerS * 0.9f)
                    if (showLabels) {
                        drawMapLabel(textMeasurer, node.name, Offset(pos.x, pos.y + markerS * (if (sprites.isEmpty()) 0.75f else 1.35f)), EmberCrimson)
                    }
                } else {
                    val resColor = when (node.resourceType) {
                        ResourceType.FOOD -> FoodAmber
                        ResourceType.TIMBER -> TimberMoss
                        ResourceType.STONE -> StoneSilver
                        ResourceType.GOLD -> GoldCoin
                        null -> ArcaneEmerald
                    }
                    val resSprite = sprites[when (node.resourceType) {
                        ResourceType.FOOD -> "res_food"
                        ResourceType.TIMBER -> "res_timber"
                        ResourceType.STONE -> "res_stone"
                        else -> "res_gold"
                    }]
                    if (resSprite != null) drawMapSprite(resSprite, pos, markerS * 3.2f, anchorY = 0.62f)
                    else drawResourceSite(pos, markerS * 0.62f, node.resourceType, resColor)
                }
            }

            // Monsters, rally bosses and resource tiles (part 57)
            spawnsHere.forEach { sp ->
                val pos = worldToScreenF(sp.posX / com.example.data.SERVER_MAP_SCALE.toFloat(), sp.posY / com.example.data.SERVER_MAP_SCALE.toFloat(), canvasSize)
                if (pos.x < -80f || pos.y < -80f || pos.x > size.width + 80f || pos.y > size.height + 80f) return@forEach
                when (sp.kind) {
                    "TILE" -> {
                        val rt = sp.resourceType
                        val resSprite = sprites[when (rt) {
                            ResourceType.FOOD -> "res_food"; ResourceType.TIMBER -> "res_timber"; ResourceType.STONE -> "res_stone"; else -> "res_gold"
                        }]
                        if (resSprite != null) drawMapSprite(resSprite, pos, markerS * 2.4f, anchorY = 0.62f)
                        else drawResourceSite(pos, markerS * 0.5f, rt, when (rt) {
                            ResourceType.FOOD -> FoodAmber; ResourceType.TIMBER -> TimberMoss; ResourceType.STONE -> StoneSilver; else -> GoldCoin
                        })
                        if (showLabels) drawMapLabel(textMeasurer, "Lv ${sp.level}", Offset(pos.x, pos.y + markerS * 0.9f), ParchmentIvory)
                    }
                    "BOSS" -> {
                        val boss = com.example.data.Bosses.of(sp.level)
                        val sprite = sprites["boss${boss.tier}"] ?: sprites["bastion"]
                        if (sprite != null) drawMapSprite(sprite, pos, markerS * 3.6f, anchorY = 0.7f) else drawBastion(pos, markerS * 0.8f)
                        drawMapLabel(textMeasurer, "☠ ${boss.name}", Offset(pos.x, pos.y + markerS * 1.2f), EmberCrimson)
                    }
                    else -> {
                        val locked = !com.example.data.Monsters.unlocked(empire, sp.level)
                        val monSprite = sprites["mon${(sp.level.coerceAtLeast(1) - 1) % 5 + 1}"]
                        if (monSprite != null) {
                            // part 89: the painted monster, faded while it's above your hunting level
                            drawMapSprite(monSprite, pos, markerS * 2.6f, anchorY = 0.7f, alpha = if (locked) 0.55f else 1f)
                            drawMapLabel(textMeasurer, "Lv ${sp.level}", Offset(pos.x, pos.y + markerS * 0.95f), if (locked) WeatheredAsh else ParchmentIvory)
                            return@forEach
                        }
                        drawCircle(Color(0xAA1A1622), radius = markerS * 0.62f, center = pos)
                        drawCircle(if (locked) Color(0xFF6B6B6B) else EmberCrimson, radius = markerS * 0.62f, center = pos,
                            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2f))
                        drawMapLabel(textMeasurer, com.example.data.Monsters.icon(sp.level) + sp.level, Offset(pos.x, pos.y - markerS * 0.25f),
                            if (locked) WeatheredAsh else ParchmentIvory)
                    }
                }
            }

            // Landmarks
            landmarksHere.forEach { lm ->
                val pos = worldToScreen(lm.coordX, lm.coordY, canvasSize)
                val holder = if (lm.isHeld) zoneColor(lm.holderAllianceId) else null
                val lmSprite = sprites[when (lm.kind) {
                    "MINE" -> "lm_mine"
                    "QUARRY" -> "lm_quarry"
                    "LUMBER" -> "lm_lumber"
                    "FARM" -> "lm_farm"
                    else -> "lm_shrine"
                }]
                if (lmSprite != null) {
                    val box = drawMapSprite(lmSprite, pos, markerS * 3.6f, anchorY = 0.62f)
                    if (holder != null) drawPennant(Offset(box.right - box.width * 0.18f, box.top + box.height * 0.35f), markerS * 0.65f, holder)
                } else {
                    drawLandmark(pos, markerS * (if (lm.kind == "CITADEL") 1.4f else 0.95f), lm.kind, holder, lm.id)
                }
                if (showLabels) {
                    val label = if (lm.isHeld) "${lm.name} [${lm.holderTag}]" else lm.name
                    drawMapLabel(textMeasurer, label, Offset(pos.x, pos.y + markerS * (if (sprites.isEmpty()) 0.9f else 1.25f)), holder ?: ParchmentIvory)
                }
            }

            // The Red Dragon
            dragonHere?.let { d ->
                val pos = worldToScreen(d.coordX, d.coordY, canvasSize)
                val dS = (markerS * 2.1f).coerceAtLeast(34f)
                val flap = (nowEpochMs % 1400L) / 1400f
                val dragonSprite = sprites["dragon"]
                if (dragonSprite != null) drawMapSprite(dragonSprite, pos, dS * 2.6f, anchorY = 0.7f)
                else drawDragon(Offset(pos.x, pos.y - dS * 0.35f), dS, flap)
                drawBossHealthBar(Offset(pos.x, pos.y + dS * 0.85f), dS * 1.6f, d.hpFraction)
                if (showLabels) {
                    drawMapLabel(textMeasurer, "${d.name} • LV ${d.level}", Offset(pos.x, pos.y + dS * 1.15f), Color(0xFFFF8A80))
                }
            }

            // Alliance strongholds
            val pulse = (nowEpochMs % 1600L) / 1600f
            strongholdsHere.forEach { sh ->
                val pos = worldToScreen(sh.coordX, sh.coordY, canvasSize)
                val isOurs = sh.allianceId == empire.allianceId && empire.allianceId.isNotBlank()
                val isPact = sh.allianceId in pactAllianceIds
                val wall = when {
                    isOurs -> CrownGold
                    isPact -> RoyalAzure
                    else -> EmberCrimson
                }
                val shS = markerS * 1.35f
                val shSprite = sprites["stronghold"]
                if (shSprite != null) {
                    val box = drawMapSprite(shSprite, pos, shS * 3.8f, anchorY = 0.70f)
                    drawPennant(Offset(box.center.x, box.top + box.height * 0.12f), shS * 0.75f, wall)
                }
                drawStronghold(
                    body = shSprite == null,
                    c = pos,
                    s = shS,
                    wallColor = wall,
                    bannerColor = if (isOurs || isPact) ParchmentIvory else ObsidianVoid,
                    walls = sh.durability.toFloat() / sh.maxDurability.toFloat(),
                    underSiege = sh.underSiege,
                    callForAid = sh.callForAid,
                    pulse = pulse
                )
                drawMapLabel(
                    textMeasurer,
                    sh.displayName,
                    Offset(pos.x, pos.y + shS * (if (sprites.isEmpty()) 1.25f else 1.5f)),
                    if (isOurs) GildedHighlight else if (sh.callForAid) CrownGold else ParchmentIvory
                )
            }

            // Visitor camps
            campsHere.forEach { camp ->
                val pos = worldToScreen(camp.coordX, camp.coordY, canvasSize)
                val isMineCamp = camp.ownerUid == empire.userId
                val isAllyCamp = empire.allianceId.isNotBlank() && camp.ownerAllianceId == empire.allianceId
                val flag = when {
                    isMineCamp -> CrownGold
                    isAllyCamp -> RoyalAzure
                    else -> EmberCrimson
                }
                val campSprite = sprites["camp"]
                if (campSprite != null) {
                    val arriving = camp.status != "CAMPED"
                    if (arriving) {
                        drawCircle(Color(0xFF9B7BFF).copy(alpha = 0.35f * (1f - pulse)), radius = markerS * (1.4f + pulse),
                            center = pos, style = Stroke(markerS * 0.1f))
                    }
                    val box = drawMapSprite(campSprite, pos, markerS * 2.9f, anchorY = 0.62f, alpha = if (arriving) 0.5f else 1f)
                    drawPennant(Offset(box.center.x + box.width * 0.12f, box.top + box.height * 0.3f), markerS * 0.6f, flag)
                } else {
                    drawCamp(pos, markerS * 0.9f, Color(0xFFD8C9A8), flag, camp.status != "CAMPED", pulse)
                }
                if (showLabels || isMineCamp) {
                    drawMapLabel(textMeasurer, "${camp.ownerName}'s camp", Offset(pos.x, pos.y + markerS * 0.85f),
                        if (isMineCamp) GildedHighlight else ParchmentIvory)
                }
            }

            // Player castles (yours on top)
            kingdoms.sortedWith(compareBy({ it.ownerUid == empire.userId }, { it.coordY })).forEach { k ->
                val pos = worldToScreen(k.coordX, k.coordY, canvasSize)
                val isMine = k.ownerUid == empire.userId
                val isAlly = !empire.allianceId.isBlank() && k.allianceId == empire.allianceId
                val wall = when {
                    isMine -> CrownGold
                    isAlly -> RoyalAzure
                    else -> EmberCrimson
                }
                val banner = when {
                    isMine -> ParchmentIvory
                    isAlly -> ParchmentIvory
                    else -> ObsidianVoid
                }
                val castleS = if (isMine) markerS * 1.2f else markerS
                val tier = when {
                    k.keepLevel >= 13 -> "castle3"
                    k.keepLevel >= 6 -> "castle2"
                    else -> "castle1"
                }
                val castleSprite = sprites[tier]
                val shielded = k.shieldUntilEpochMs > nowEpochMs
                var plateY = pos.y + castleS * 0.8f
                if (castleSprite != null) {
                    // Castles are the most important thing on the map: big, with a minimum on-screen size.
                    val tierScale = when (tier) { "castle3" -> 1.25f; "castle2" -> 1.12f; else -> 1.0f }
                    val w = (castleS * 6.2f).coerceAtLeast((if (isMine) 72f else 60f) * density) * tierScale
                    val h = w * castleSprite.height / castleSprite.width
                    val center = Offset(pos.x, pos.y - h * 0.18f)
                    if (isMine) {
                        drawCircle(CrownGold.copy(alpha = 0.22f), radius = w * 0.62f, center = center)
                        drawCircle(CrownGold.copy(alpha = 0.85f), radius = w * 0.62f, center = center, style = Stroke(width = 2.5f * density))
                    } else if (isAlly) {
                        drawCircle(RoyalAzure.copy(alpha = 0.6f), radius = w * 0.58f, center = center, style = Stroke(width = 1.5f * density))
                    }
                    val box = drawMapSprite(castleSprite, pos, w)
                    drawPennant(Offset(box.center.x + w * 0.06f, box.top + box.height * 0.18f), (w * 0.17f).coerceAtLeast(10f * density), wall)
                    if (shielded) drawShieldDome(center, w * 0.6f)
                    plateY = box.bottom - box.height * 0.04f
                } else {
                    drawCastle(
                        c = pos,
                        s = castleS,
                        wallColor = wall,
                        bannerColor = banner,
                        shielded = shielded
                    )
                }
                if (showLabels || isMine || isAlly) {
                    drawCastlePlate(
                        textMeasurer,
                        k.lordName.ifBlank { "Lord" } + if (k.isBot) " (AI)" else "",
                        k.keepLevel,
                        wall,
                        Offset(pos.x, plateY),
                        emphasize = isMine
                    )
                }
            }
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
            QuestsButton(badge = 0, onClick = onOpenCampaign, icon = "🗺", label = "Campaign")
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
                MapToolButton("🎯", "Targets", "map_targets") { targetsOpen = true }
                if (realms.size > 1) MapToolButton("🌍", "Realms", "map_realms") { realmsOpen = true }
                MapToolButton("👑", "Court", "map_court", onClick = onOpenRoyalCourt)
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
                        .clickable { panOffset = Offset.Zero; zoomScale = 1.15f }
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
        fun along(fx: Long, fy: Long, tx: Long, ty: Long, p: Float): Offset {
            val a = worldToScreen(fx, fy, canvasSize); val b = worldToScreen(tx, ty, canvasSize)
            return Offset(a.x + (b.x - a.x) * p, a.y + (b.y - a.y) * p)
        }
        if (canvasSize.width > 0) {
            myMarches.forEach { m ->
                val total = (m.arrivesAtEpochMs - m.departedAtEpochMs).coerceAtLeast(1000L)
                val p = ((smoothNow - m.departedAtEpochMs).toFloat() / total).coerceIn(0f, 1f)
                MarchRider(along(m.fromX, m.fromY, m.toX, m.toY, p), scout = false, faceLeft = m.toX < m.fromX)
            }
            scoutRuns.forEach { r ->
                val p = ((smoothNow - r.startMs).toFloat() / (r.endMs - r.startMs).coerceAtLeast(1)).coerceIn(0f, 1f)
                MarchRider(along(r.fromX, r.fromY, r.toX, r.toY, p), scout = true, faceLeft = r.toX < r.fromX)
            }
            flashes.filter { it.untilMs > nowEpochMs }.forEach { f -> BattleFire(worldToScreen(f.x, f.y, canvasSize)) }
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
            val c = worldToScreen(t.coordX, t.coordY, canvasSize)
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
            gather = gather, travelMs = travel,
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
            MarchSpeedupDialog(left, 1f - left.toFloat() / total, empire.speedups,
                onPace = { faster -> onSpeedupMarch(live, faster); speedMarch = null },
                onRecall = { onRecallMarch(live); speedMarch = null },
                onDismiss = { speedMarch = null },
                onInstantReturn = if (live.marchType == "GATHER" && live.targetType == "RTILE" && com.example.data.Vip.level(empire.vipPoints) >= 2)
                    ({ onInstantReturn(live); speedMarch = null }) else null)
        }
    }

    if (targetsOpen) {
        TargetsDialog(
            targets = allTargets.filter { it.id != empire.userId && (it !is MapTarget.SpawnSite || it.spawn.isBoss) },   // monsters & tiles are too many to list
            homeX = empire.coordX, homeY = empire.coordY,
            onPick = { t -> targetsOpen = false; centerOn(t.coordX, t.coordY)
                if (t is MapTarget.PlayerCastle || t is MapTarget.CampSite || t is MapTarget.NpcSite) ringTarget = t else selectedTarget = t },
            onDismiss = { targetsOpen = false }
        )
    }
    if (realmsOpen) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { realmsOpen = false },
            containerColor = ForgedIron,
            title = { Text("Realms", color = CrownGold) },
            text = {
                RealmSwitcher(
                    realms = realms, shownRealmId = shownRealmId, homeRealmId = homeRealmId,
                    campRealmId = myCamp?.realmId, onSelectRealm = { onSelectRealm(it); realmsOpen = false }
                )
            },
            confirmButton = { androidx.compose.material3.TextButton(onClick = { realmsOpen = false }) { Text("Close", color = CrownGold) } }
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
            val a = screenToWorld(Offset(0f, 0f), canvasSize); val b = screenToWorld(Offset(canvasSize.width.toFloat(), canvasSize.height.toFloat()), canvasSize)
            Offset(a.first.toFloat(), a.second.toFloat()) to Offset(b.first.toFloat(), b.second.toFloat())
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
            onDismiss = { selectedTarget = null }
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
    selectedTarget?.takeIf { it !is MapTarget.StrongholdSite && it !is MapTarget.LandmarkSite && it !is MapTarget.DragonSite && it !is MapTarget.SpawnSite }?.let { target ->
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

/** Everything worth tapping on this realm, nearest first, with the map legend on top. */
@Composable
private fun TargetsDialog(targets: List<MapTarget>, homeX: Long, homeY: Long, onPick: (MapTarget) -> Unit, onDismiss: () -> Unit) {
    val sorted = remember(targets) {
        targets.sortedBy { (it.coordX - homeX) * (it.coordX - homeX) + (it.coordY - homeY) * (it.coordY - homeY) }
    }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ForgedIron,
        title = { Text("Targets nearby", color = CrownGold, fontWeight = FontWeight.Bold) },
        text = {
            Column {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    MapLegendDot(CrownGold, "You")
                    MapLegendDot(RoyalAzure, "Ally")
                    MapLegendDot(WarCrimson, "Rival")
                    MapLegendDot(TimberMoss, "Nodes")
                }
                Spacer(Modifier.height(10.dp))
                androidx.compose.foundation.lazy.LazyColumn(
                    modifier = Modifier.height(360.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(sorted, key = { it.id }) { t ->
                        val c = when (t) {
                            is MapTarget.LandmarkSite -> if (t.landmark.isHeld) CrownGold else WeatheredAsh
                            is MapTarget.DragonSite -> EmberCrimson
                            is MapTarget.CampSite -> EmberCrimson
                            is MapTarget.StrongholdSite -> if (t.stronghold.callForAid) CrownGold else RoyalAzure
                            is MapTarget.PlayerCastle -> EmberCrimson
                            is MapTarget.NpcSite -> if (t.node.targetType == "BASTION") WarCrimson else ArcaneEmerald
                            is MapTarget.SpawnSite -> EmberCrimson
                        }
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(BasaltSlate)
                                .clickable { onPick(t) }.padding(horizontal = 10.dp, vertical = 8.dp)
                                .testTag("map_target_chip_${t.id}"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(Modifier.size(9.dp).background(c, CircleShape))
                            Spacer(Modifier.width(8.dp))
                            Text(t.name, color = ParchmentIvory, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            Text("(${t.coordX}, ${t.coordY})", color = WeatheredAsh, fontSize = 12.sp)
                        }
                    }
                }
            }
        },
        confirmButton = { androidx.compose.material3.TextButton(onClick = onDismiss) { Text("Close", color = CrownGold) } }
    )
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
