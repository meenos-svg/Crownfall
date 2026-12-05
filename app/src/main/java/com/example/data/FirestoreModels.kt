package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

const val REALM_ID = "realm_1"

@Keep
@IgnoreExtraProperties
data class PlayerEmpire(
    @DocumentId val id: String = "",
    val userId: String = "",
    val lordName: String = "Lord Ashborn",
    val food: Long = 1500L,
    val timber: Long = 1500L,
    val stone: Long = 1200L,
    val gold: Long = 800L,
    /** 60-minute speed-ups (the old hourglasses, part 57). */
    val speedups: Long = 4L,
    val speedup5: Long = 0L,
    val speedup15: Long = 0L,
    val stamina: Long = 100L,
    val staminaAtMs: Long = 0L,
    /** Highest monster level beaten (the next one up is unlocked). */
    val monsterLevel: Int = 0,
    /** War Frenzy (part 59): +5% ATK and no Peace Shield until then. */
    val frenzyUntilMs: Long = 0L,
    val cloakUntilMs: Long = 0L,
    // part 61: Gems, the 2nd builder queue and Gem Shop buffs
    val gems: Long = 0L,
    val honorCoins: Long = 0L,
    val build2Key: String = "",
    val build2EndsAtMs: Long = 0L,
    val hammerUntilMs: Long = 0L,
    val hornUntilMs: Long = 0L,
    val wardUntilMs: Long = 0L,
    val vipChestDay: String = "",
    /** Wall HP when last written (null = full), and since when; the city burns until [fireUntilMs]. */
    val wallHpCur: Long? = null,
    val wallAtMs: Long = 0L,
    val fireUntilMs: Long = 0L,
    val wallRepairAtMs: Long = 0L,
    /** Royal Sanctuary (part 59). */
    val sanctuary: Map<String, Long> = emptyMap(),
    val sanctuarySize: Long = 0L,
    val sanctuaryUntilMs: Long = 0L,
    val sanctuaryDay: String = "",
    val lastHarvestEpochMs: Long = 0L,
    val coordX: Long = 150L,
    val coordY: Long = 150L,
    val power: Long = 1500L,
    val keepLevel: Long = 1L,
    val barracksLevel: Long = 1L,
    val stablesLevel: Long = 1L,
    val archeryLevel: Long = 1L,
    val siegeLevel: Long = 1L,
    val allianceHallLevel: Long = 1L,
    val drillLevel: Long = 1L,
    val academyLevel: Long = 1L,
    val watchtowerLevel: Long = 1L,
    val hospitalLevel: Long = 1L,
    val wallLevel: Long = 1L,
    val forgeLevel: Long = 1L,
    val storehouseLevel: Long = 1L,
    val embassyLevel: Long = 1L,
    val mageSpireLevel: Long = 1L,
    /** Part 135: the Command Sanctum (0 = not built). */
    val sanctumLevel: Long = 0L,
    /** Lord gear rarity per slot (WEAPON -> 2 means Rare). Missing = Unforged. */
    val gear: Map<String, Long> = emptyMap(),
    /** Lord talent ranks by node id (part 133: TalentTree). */
    val talents: Map<String, Long> = emptyMap(),
    /** Campaign stages cleared (0..30). */
    val campaignStage: Long = 0L,
    /** True once the first-time tutorial is finished or skipped (start with true so old saves never show it). */
    val tutorialDone: Boolean = true,
    /** VIP points (from daily logins), when VIP time runs out, the login streak and the last login day (yyyy-mm-dd, UTC). */
    val vipPoints: Long = 0L,
    val vipUntilMs: Long = 0L,
    val vipStreak: Long = 0L,
    val vipLastLogin: String = "",
    /** Wounded troops waiting in the Field Hospital, by troop key (infantry, cavalry, ...). */
    val wounded: Map<String, Long> = emptyMap(),
    /** Troops the hospital is healing right now (start_heal), and when they are done. */
    val healTroops: Map<String, Long> = emptyMap(),
    val healEndsAtMs: Long = 0L,
    /** Trap queue (part 52). */
    val trapKey: String = "",
    val trapQty: Long = 0L,
    val trapEndsAtMs: Long = 0L,
    /** Traps lost in battle, waiting for repair (part 53). */
    val brokenTraps: Map<String, Long> = emptyMap(),
    /** Worn gear stats summed, set bonus and "power" included (part 55). */
    val gearStats: Map<String, Double> = emptyMap(),
    /** Forging materials by grade "1".."5". */
    val materials: Map<String, Long> = emptyMap(),
    /** Bag resource crates {"food:10000": 3} (part 64): safe from upkeep and plunder until opened. */
    val bag: Map<String, Long> = emptyMap(),
    /** Typed speed-ups {"BUILD:60": 2} (part 73): BUILD / RESEARCH / TRAIN / HEAL by minutes (5, 15, 60, 480). */
    val typedSpeedups: Map<String, Long> = emptyMap(),
    /** The Forge's fusion under way (part 73): output grade (0 = none), how many, when it's done. */
    val fuseGrade: Int = 0,
    val fuseQty: Long = 0L,
    val fuseEndsAtMs: Long = 0L,
    /** Extra building plots {"FARM2": 5} (part 75): plots 2-4 of Hospitals, Drill Grounds and resource plots. */
    val plots: Map<String, Long> = emptyMap(),
    /** Ration Seal: -10% upkeep until then (part 73). */
    val rationUntilMs: Long = 0L,
    /** Production Boost +25% / Training Boost +30% until then (part 139). */
    val prodBoostUntilMs: Long = 0L,
    val trainBoostUntilMs: Long = 0L,
    /** Daily Activity (part 68). */
    val activityDay: String = "",
    val activityPts: Int = 0,
    val activityClaimed: List<Int> = emptyList(),
    /** Rewards to use later (part 69) and the account's first day. */
    val items: Map<String, Long> = emptyMap(),
    val createdAtMs: Long = 0L,
    /** WAR / ECONOMY, the preset last applied or saved. */
    val activePreset: String = "",
    /** Traps on the Castle Wall, by TrapType name. */
    val traps: Map<String, Long> = emptyMap(),
    /** Troop tier per type (infantry -> 2 means T2). Missing = T1. */
    val troopTiers: Map<String, Long> = emptyMap(),
    /** Troops per type per tier, {"infantry": {"1": 300, "4": 1200}} (part 107). */
    val troopStacks: Map<String, Map<String, Long>> = emptyMap(),
    /** Wounded per type per tier (part 109); healing takes the highest tiers first. */
    val woundedStacks: Map<String, Map<String, Long>> = emptyMap(),
    /** The Ancient Wyrm (parts 114-115): Scales to spend, and the title / avatar frame shown. */
    val wyrmScales: Long = 0L,
    /** Part 116: the map search's last kind and each kind's level. */
    val mapSearch: MapSearchPrefs = MapSearchPrefs(),
    /** March formations I-V (part 120), by slot. */
    val marchFormations: Map<Int, MarchFormation> = emptyMap(),
    val cosmeticTitle: String = "",
    val frame: String = "",
    /** Research levels by key, e.g. FOOD_YIELD -> 3. */
    val research: Map<String, Long> = emptyMap(),
    val activeResearchKey: String = "",
    val activeResearchEndsAtMs: Long = 0L,
    /** Daily quests: the UTC day (yyyy-MM-dd) the progress belongs to, progress by quest key, keys claimed today. */
    val dailyDay: String = "",
    val dailyProgress: Map<String, Long> = emptyMap(),
    val dailyClaimed: List<String> = emptyList(),
    /** Login calendar: the last day claimed (1..7) and the UTC date it was claimed. */
    val loginStreak: Long = 0L,
    val loginClaimedOn: String = "",
    val farmLevel: Long = 1L,
    val lumberLevel: Long = 1L,
    val quarryLevel: Long = 1L,
    val mintLevel: Long = 1L,
    val infantry: Long = 80L,
    val cavalry: Long = 30L,
    val archers: Long = 50L,
    val siege: Long = 8L,
    val pikemen: Long = 0L,
    val mages: Long = 0L,
    val activeBuildKey: String = "",
    val activeBuildEndsAtMs: Long = 0L,
    val activeTrainKey: String = "",
    val activeTrainQty: Long = 0L,
    val activeTrainEndsAtMs: Long = 0L,
    /** Part 130: one queue per troop building, soonest first (activeTrain* = the first of them). */
    val trainQueues: List<TrainQueue> = emptyList(),
    /** Part 134: Lord skill cooldowns, timed buffs and armed skills, by skill id. */
    val skillState: Map<String, LordSkillState> = emptyMap(),
    val allianceId: String = "",
    val allianceTag: String = "",
    val allianceRole: String = "NONE",
    val honor: Long = 0L,
    val shieldUntilEpochMs: Long = 0L,
    val homeRealmId: String = "",
    val avatar: String = "crest:1",
    val avatarUrl: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun buildingLevel(type: BuildingType): Long = when (type) {
        BuildingType.KEEP -> keepLevel
        BuildingType.BARRACKS -> barracksLevel
        BuildingType.STABLES -> stablesLevel
        BuildingType.ARCHERY -> archeryLevel
        BuildingType.SIEGE -> siegeLevel
        BuildingType.ALLIANCE_HALL -> allianceHallLevel
        BuildingType.DRILL -> drillLevel
        BuildingType.ACADEMY -> academyLevel
        BuildingType.WATCHTOWER -> watchtowerLevel
        BuildingType.HOSPITAL -> hospitalLevel
        BuildingType.WALL -> wallLevel
        BuildingType.FORGE -> forgeLevel
        BuildingType.STOREHOUSE -> storehouseLevel
        BuildingType.EMBASSY -> embassyLevel
        BuildingType.MAGE_SPIRE -> mageSpireLevel
        BuildingType.SANCTUM -> sanctumLevel
        BuildingType.FARM -> farmLevel
        BuildingType.LUMBER -> lumberLevel
        BuildingType.QUARRY -> quarryLevel
        BuildingType.MINT -> mintLevel
    }

    fun troopCount(type: TroopType): Long = when (type) {
        TroopType.INFANTRY -> infantry
        TroopType.CAVALRY -> cavalry
        TroopType.ARCHERS -> archers
        TroopType.SIEGE -> siege
        TroopType.PIKEMEN -> pikemen
        TroopType.MAGES -> mages
    }

    fun totalTroops(): Long = TroopType.entries.sumOf { troopCount(it) }

    fun garrisonPower(): Long = Math.round(TroopType.entries.sumOf { troopCount(it) * TroopTiers.unitPower(this, it) })

    fun computeTotalPower(): Long {
        // part 56: each building counts its level's power row; part 55: Lord level x 1,000
        val buildingScore = BuildingType.entries.sumOf { BuildingCurves.power(it, buildingLevel(it)) }
        return buildingScore + garrisonPower() + Fortifications.trapPower(this) + Gear.power(this) + Lord.level(honor) * 2000L + Research.power(this)   // part 58: 2,000 a Lord level; heroes count on the server
    }

    fun toCreateMap(): Map<String, Any> = mapOf(
        "userId" to userId,
        "lordName" to lordName,
        "food" to food,
        "timber" to timber,
        "stone" to stone,
        "gold" to gold,
        "speedups" to speedups,
        "lastHarvestEpochMs" to lastHarvestEpochMs,
        "coordX" to coordX,
        "coordY" to coordY,
        "power" to power,
        "keepLevel" to keepLevel,
        "barracksLevel" to barracksLevel,
        "stablesLevel" to stablesLevel,
        "archeryLevel" to archeryLevel,
        "siegeLevel" to siegeLevel,
        "allianceHallLevel" to allianceHallLevel,
        "farmLevel" to farmLevel,
        "lumberLevel" to lumberLevel,
        "quarryLevel" to quarryLevel,
        "mintLevel" to mintLevel,
        "infantry" to infantry,
        "cavalry" to cavalry,
        "archers" to archers,
        "siege" to siege,
        "activeBuildKey" to activeBuildKey,
        "activeBuildEndsAtMs" to activeBuildEndsAtMs,
        "activeTrainKey" to activeTrainKey,
        "activeTrainQty" to activeTrainQty,
        "activeTrainEndsAtMs" to activeTrainEndsAtMs,
        "allianceId" to allianceId,
        "allianceTag" to allianceTag,
        "allianceRole" to allianceRole,
        "honor" to honor,
        "shieldUntilEpochMs" to shieldUntilEpochMs,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class RealmKingdom(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val realmId: String = REALM_ID,
    val publicVisible: Boolean = true,
    val lordName: String = "",
    val keepLevel: Long = 1L,
    val power: Long = 0L,
    val garrisonPower: Long = 0L,
    val coordX: Long = 150L,
    val coordY: Long = 150L,
    val allianceId: String = "",
    val allianceTag: String = "",
    val shieldUntilEpochMs: Long = 0L,
    val isBot: Boolean = false,
    val avatar: String = "crest:1",
    val avatarUrl: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(): Map<String, Any> = mapOf(
        "ownerUid" to ownerUid,
        "realmId" to realmId,
        "publicVisible" to publicVisible,
        "lordName" to lordName,
        "keepLevel" to keepLevel,
        "power" to power,
        "garrisonPower" to garrisonPower,
        "coordX" to coordX,
        "coordY" to coordY,
        "allianceId" to allianceId,
        "allianceTag" to allianceTag,
        "shieldUntilEpochMs" to shieldUntilEpochMs,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class WorldMarch(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val realmId: String = REALM_ID,
    val ownerName: String = "",
    val allianceId: String = "",
    val allianceTag: String = "",
    val marchType: String = "RAID",
    val targetType: String = "BASTION",
    val targetId: String = "",
    val targetName: String = "",
    val fromX: Long = 0L,
    val fromY: Long = 0L,
    val toX: Long = 0L,
    val toY: Long = 0L,
    val troopPower: Long = 1L,
    val infantrySent: Long = 0L,
    val cavalrySent: Long = 0L,
    val archersSent: Long = 0L,
    val siegeSent: Long = 0L,
    val departedAtEpochMs: Long = 0L,
    val arrivesAtEpochMs: Long = 0L,
    val status: String = "MARCHING",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(): Map<String, Any> = mapOf(
        "ownerUid" to ownerUid,
        "realmId" to realmId,
        "ownerName" to ownerName,
        "allianceId" to allianceId,
        "allianceTag" to allianceTag,
        "marchType" to marchType,
        "targetType" to targetType,
        "targetId" to targetId,
        "targetName" to targetName,
        "fromX" to fromX,
        "fromY" to fromY,
        "toX" to toX,
        "toY" to toY,
        "troopPower" to troopPower,
        "infantrySent" to infantrySent,
        "cavalrySent" to cavalrySent,
        "archersSent" to archersSent,
        "siegeSent" to siegeSent,
        "departedAtEpochMs" to departedAtEpochMs,
        "arrivesAtEpochMs" to arrivesAtEpochMs,
        "status" to status,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class Alliance(
    @DocumentId val id: String = "",
    val realmId: String = REALM_ID,
    val name: String = "",
    val tag: String = "",
    val motto: String = "",
    val crestColor: String = "CRIMSON",
    val leaderUid: String = "",
    val officerUids: List<String> = emptyList(),
    val memberUids: List<String> = emptyList(),
    val memberCount: Long = 1L,
    val totalPower: Long = 0L,
    val openJoin: Boolean = true,
    val minPower: Long = 0L,   // power needed to join or ask (part 122); invites skip it
    val techMarchLevel: Long = 0L,
    val techYieldLevel: Long = 0L,
    val techAttackLevel: Long = 0L,
    val techDefenseLevel: Long = 0L,
    val techXp: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun roleOf(uid: String): String = when {
        leaderUid == uid -> "LEADER"
        uid in officerUids -> "OFFICER"
        uid in memberUids -> "MEMBER"
        else -> "NONE"
    }


    fun toCreateMap(): Map<String, Any> = mapOf(
        "realmId" to realmId,
        "name" to name,
        "tag" to tag,
        "motto" to motto,
        "crestColor" to crestColor,
        "leaderUid" to leaderUid,
        "officerUids" to officerUids,
        "memberUids" to memberUids,
        "memberCount" to memberCount,
        "totalPower" to totalPower,
        "openJoin" to openJoin,
        "techMarchLevel" to techMarchLevel,
        "techYieldLevel" to techYieldLevel,
        "techAttackLevel" to techAttackLevel,
        "techDefenseLevel" to techDefenseLevel,
        "techXp" to techXp,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class AllianceMessage(
    @DocumentId val id: String = "",
    val allianceId: String = "",
    val senderUid: String = "",
    val senderName: String = "",
    val senderRole: String = "MEMBER",
    val body: String = "",
    val messageType: String = "CHAT",
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun toCreateMap(): Map<String, Any> = mapOf(
        "allianceId" to allianceId,
        "senderUid" to senderUid,
        "senderName" to senderName,
        "senderRole" to senderRole,
        "body" to body,
        "messageType" to messageType,
        "memberUids" to memberUids,
        "createdAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class AllianceRally(
    @DocumentId val id: String = "",
    val allianceId: String = "",
    val leaderUid: String = "",
    val leaderName: String = "",
    val targetType: String = "BASTION",
    val targetId: String = "",
    val targetName: String = "",
    val targetX: Long = 50L,
    val targetY: Long = 50L,
    val targetPower: Long = 1000L,
    val totalPower: Long = 1000L,
    val participantUids: List<String> = emptyList(),
    val participantSummary: String = "",
    val launchAtEpochMs: Long = 0L,
    val status: String = "GATHERING",
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(): Map<String, Any> = mapOf(
        "allianceId" to allianceId,
        "leaderUid" to leaderUid,
        "leaderName" to leaderName,
        "targetType" to targetType,
        "targetId" to targetId,
        "targetName" to targetName,
        "targetX" to targetX,
        "targetY" to targetY,
        "targetPower" to targetPower,
        "totalPower" to totalPower,
        "participantUids" to participantUids,
        "participantSummary" to participantSummary,
        "launchAtEpochMs" to launchAtEpochMs,
        "status" to status,
        "memberUids" to memberUids,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class ResourceAidRequest(
    @DocumentId val id: String = "",
    val allianceId: String = "",
    val requesterUid: String = "",
    val requesterName: String = "",
    val resourceType: String = "FOOD",
    val requestedAmount: Long = 500L,
    val fulfilledAmount: Long = 0L,
    val status: String = "OPEN",
    val donorUids: List<String> = emptyList(),
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(): Map<String, Any> = mapOf(
        "allianceId" to allianceId,
        "requesterUid" to requesterUid,
        "requesterName" to requesterName,
        "resourceType" to resourceType,
        "requestedAmount" to requestedAmount,
        "fulfilledAmount" to fulfilledAmount,
        "status" to status,
        "donorUids" to donorUids,
        "memberUids" to memberUids,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class AllianceInvite(
    @DocumentId val id: String = "",
    val allianceId: String = "",
    val allianceName: String = "",
    val allianceTag: String = "",
    val inviterUid: String = "",
    val inviterName: String = "",
    val targetUid: String = "",
    val targetName: String = "",
    val status: String = "PENDING",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(): Map<String, Any> = mapOf(
        "allianceId" to allianceId,
        "allianceName" to allianceName,
        "allianceTag" to allianceTag,
        "inviterUid" to inviterUid,
        "inviterName" to inviterName,
        "targetUid" to targetUid,
        "targetName" to targetName,
        "status" to status,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class BattleLog(
    @DocumentId val id: String = "",
    val realmId: String = REALM_ID,
    val attackerUid: String = "",
    val attackerName: String = "",
    val attackerTag: String = "",
    val defenderUid: String = "",
    val defenderName: String = "",
    val defenderTag: String = "",
    val battleType: String = "RAID",
    val victory: Boolean = true,
    val attackerPower: Long = 0L,
    val defenderPower: Long = 0L,
    val troopsLost: Long = 0L,
    val lootFood: Long = 0L,
    val lootTimber: Long = 0L,
    val lootStone: Long = 0L,
    val lootGold: Long = 0L,
    /** How much your army mix helped (+) or hurt (-) you in this battle, in percent. */
    val counterPct: Int = 0,
    /** Of the troops lost, how many reached your hospital wounded. */
    val troopsWounded: Long = 0L,
    /** Traps destroyed at the defender's wall. */
    val trapsLost: Long = 0L,
    val allianceId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    /** Both sides as fought (victory/troopsLost above are from your side). */
    val attackerWon: Boolean = victory,
    val attackerLosses: Long = 0L,
    val defenderLosses: Long = 0L,
    val attackerWounded: Long = 0L,
    val defenderWounded: Long = 0L,
    /** Armies, bonuses and defences behind the result (supabase part 41); empty for older reports. */
    val details: kotlinx.serialization.json.JsonObject = kotlinx.serialization.json.JsonObject(emptyMap())
) {
    fun toCreateMap(): Map<String, Any> = mapOf(
        "realmId" to realmId,
        "attackerUid" to attackerUid,
        "attackerName" to attackerName,
        "attackerTag" to attackerTag,
        "defenderUid" to defenderUid,
        "defenderName" to defenderName,
        "defenderTag" to defenderTag,
        "battleType" to battleType,
        "victory" to victory,
        "attackerPower" to attackerPower,
        "defenderPower" to defenderPower,
        "troopsLost" to troopsLost,
        "lootFood" to lootFood,
        "lootTimber" to lootTimber,
        "lootStone" to lootStone,
        "lootGold" to lootGold,
        "allianceId" to allianceId,
        "createdAt" to FieldValue.serverTimestamp()
    )
}

/** The realm map search's memory (part 116): the kind searched last and each kind's level, e.g. MONSTER -> 7. */
@kotlinx.serialization.Serializable
data class MapSearchPrefs(val kind: String? = null, val levels: Map<String, Int> = emptyMap())
