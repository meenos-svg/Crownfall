package com.example.data

/** The three Lord talent trees (part 133), each with its colour (ARGB). */
enum class TalentTreeTab(val title: String, val icon: String, val accent: Long, val line: Long) {
    WARFARE("Warfare", "⚔", 0xFFC62828, 0xFFE53935),
    ECONOMY("Economy", "⚒", 0xFF1565C0, 0xFF1E88E5),
    BALANCE("Balance", "⚖", 0xFF2E7D32, 0xFF43A047)
}

enum class LordSkillType(val label: String) {
    PASSIVE("Passive"), OFFENSIVE_ACTIVE("Offensive skill"), ECONOMIC_ACTIVE("Economic skill"), SUPPORT_ACTIVE("Support skill");
    val active: Boolean get() = this != PASSIVE
}

/** How a node looks right now. */
enum class NodeVisualState { LOCKED, AVAILABLE, PARTIAL, MAXED, MUTUALLY_EXCLUDED }

/** One talent node; generated from tools/talents/tree.py into TalentTreeData.kt (same as the server's talent_nodes). */
data class TalentNodeDef(
    val id: String, val tree: TalentTreeTab, val kind: LordSkillType, val row: Int, val columnSlot: Float,
    val name: String, val maxRank: Int, val parents: List<Pair<String, Int>>, val anyParent: Boolean,
    val exclusiveSiblingId: String?, val stats: Map<String, Double>, val cooldownSeconds: Long?, val durationSeconds: Long?,
    val codex: String
) {
    val isActiveSkill: Boolean get() = kind.active
    /** Troop class this node mostly serves, for its emblem. */
    val troopClassTag: String? get() {
        val keys = stats.keys
        fun has(c: String) = keys.any { it.endsWith("_$c") }
        return when {
            keys.any { it.startsWith("trap") } -> "TRAP"
            keys.any { it == "atk_all" || it == "hp_all" } -> "ALL"
            has("mages") && !has("archers") -> "MAGE"
            has("mages") -> "RANGED"
            has("archers") -> "RANGED"
            has("siege") || keys.contains("siege_vs_walls") -> "SIEGE"
            has("cavalry") && !has("infantry") -> "CAVALRY"
            has("infantry") -> "INFANTRY"
            else -> null
        }
    }
    /** Stats that do nothing yet: a later update wires them. */
    val pendingStats: List<String> get() = stats.keys.filter { it in TALENT_UNWIRED }
}

object TalentTree {
    val nodes: List<TalentNodeDef> get() = TALENT_NODES
    val byId: Map<String, TalentNodeDef> by lazy { TALENT_NODES.associateBy { it.id } }
    fun of(tree: TalentTreeTab): List<TalentNodeDef> = TALENT_NODES.filter { it.tree == tree }

    fun rank(e: PlayerEmpire?, id: String): Int {
        val n = byId[id] ?: return 0
        return ((e?.talents?.get(id) ?: 0L).toInt()).coerceIn(0, n.maxRank)
    }

    fun spent(e: PlayerEmpire?): Long = TALENT_NODES.sumOf { rank(e, it.id).toLong() }
    fun spentIn(e: PlayerEmpire?, tree: TalentTreeTab): Long = of(tree).sumOf { rank(e, it.id).toLong() }

    /** A stat summed over every node at its rank. Same as cf_tstat. */
    fun stat(e: PlayerEmpire?, key: String): Double =
        Math.round(TALENT_NODES.sumOf { n -> (n.stats[key] ?: 0.0) * rank(e, n.id) } * 1000.0) / 1000.0

    /** The old talent hooks, fed by the trees. Same as cf_talent_pct. */
    fun legacy(e: PlayerEmpire?, key: String): Double = when (key) {
        "WARLORD" -> stat(e, "atk_all"); "SHIELDWALL" -> stat(e, "def_all"); "VITALITY" -> stat(e, "hp_all")
        "MARSHAL" -> stat(e, "march_cap"); "MASONS" -> stat(e, "build_speed"); "SCHOLARS" -> stat(e, "research_speed")
        "DRILLMASTERS" -> stat(e, "train_speed"); "STEWARDS" -> stat(e, "gather_speed"); "LOGISTICS" -> stat(e, "march_speed")
        else -> 0.0
    }

    fun parentsMet(e: PlayerEmpire?, n: TalentNodeDef): Boolean {
        if (n.parents.isEmpty()) return true
        val met = n.parents.count { (p, r) -> rank(e, p) >= r }
        return if (n.anyParent) met >= 1 else met == n.parents.size
    }

    fun excluded(e: PlayerEmpire?, n: TalentNodeDef): Boolean = n.exclusiveSiblingId?.let { rank(e, it) > 0 } ?: false

    fun state(e: PlayerEmpire?, n: TalentNodeDef): NodeVisualState {
        val r = rank(e, n.id)
        return when {
            r >= n.maxRank -> NodeVisualState.MAXED
            excluded(e, n) && r == 0 -> NodeVisualState.MUTUALLY_EXCLUDED
            r > 0 -> NodeVisualState.PARTIAL
            parentsMet(e, n) -> NodeVisualState.AVAILABLE
            else -> NodeVisualState.LOCKED
        }
    }

    /** "Requires Backline Fury Lv 3/5", or null when the prerequisites are met. */
    fun requirement(e: PlayerEmpire?, n: TalentNodeDef): String? {
        if (parentsMet(e, n)) return null
        val parts = n.parents.mapNotNull { (p, r) -> byId[p]?.let { "${it.name} Lv $r/${it.maxRank}" } }
        return "Requires " + parts.joinToString(if (n.anyParent) " or " else " and ")
    }

    /** Points that one tap of "Max" would spend. */
    fun maxAdd(e: PlayerEmpire, n: TalentNodeDef): Int =
        minOf(Lord.pointsFree(e).toInt(), n.maxRank - rank(e, n.id)).coerceAtLeast(0)

    /** Why a node can't take a point, or null when it can. */
    fun blocker(e: PlayerEmpire, n: TalentNodeDef): String? = when {
        rank(e, n.id) >= n.maxRank -> "Maxed"
        excluded(e, n) -> "You chose ${byId[n.exclusiveSiblingId]?.name} instead. Reset your talents to switch."
        !parentsMet(e, n) -> requirement(e, n)
        Lord.pointsFree(e) <= 0 -> "No talent points left. Earn Lord XP to level up."
        else -> null
    }

    /** "+7.5% Cavalry ATK • +2.5% flank damage" for [ranks] ranks. */
    fun effectText(n: TalentNodeDef, ranks: Int): String =
        if (n.stats.isEmpty()) n.codex
        else shownStats(n).entries.joinToString(" • ") { (k, v) -> statText(k, v * ranks) }

    private val NAMES = mapOf(
        "atk_all" to "ATK (all troops)", "def_all" to "DEF (all troops)", "hp_all" to "HP (all troops)",
        "march_cap" to "troops per march", "build_speed" to "construction speed", "research_speed" to "research speed",
        "train_speed" to "training speed", "gather_speed" to "gathering speed", "march_speed" to "march speed",
        "yield_food" to "Food output", "yield_timber" to "Wood output", "yield_stone" to "Stone output", "yield_gold" to "Gold output",
        "flank" to "flank damage (rounds 1-3)", "pierce_mages" to "Mage defense penetration", "dealt_mages" to "Mage cleave damage",
        "dealt_archers" to "Ranged damage dealt", "trap_atk" to "wall trap ATK", "siege_vs_walls" to "Siege ATK vs walls & traps",
        "load" to "troop load", "stamina_regen" to "stamina recovery", "monster_march_speed" to "march speed to monsters",
        "pve_dmg" to "damage to monsters", "beds_flat" to "hospital beds", "heal_cost" to "healing cost",
        "trap_build_speed" to "trap building speed", "garrison_def" to "castle defenders' DEF", "heal_speed" to "healing speed"
    )
    private val CLASS = mapOf("infantry" to "Infantry", "pikemen" to "Pikemen", "cavalry" to "Cavalry", "archers" to "Ranged",
        "siege" to "Siege", "mages" to "Mage")

    fun statName(k: String): String {
        NAMES[k]?.let { return it }
        val parts = k.split("_", limit = 2)
        val cls = CLASS[parts.getOrNull(1)] ?: return k
        return "$cls " + parts[0].uppercase()
    }

    fun statText(k: String, v: Double): String {
        val flat = k == "march_cap" || k == "beds_flat"
        val num = if (flat) "%,d".format(Math.round(v)) else ("%.1f".format(v)).removeSuffix(".0")
        val sign = if (v < 0) "" else "+"
        return "$sign$num${if (flat) "" else "%"} ${statName(k)}"
    }

    /** Pikemen rows mirror infantry in the text, so list a class once. */
    fun shownStats(n: TalentNodeDef): Map<String, Double> = n.stats.filterKeys { !it.endsWith("_pikemen") }
}
