package com.example.data

/** One Lord skill's timers (part 134): cooldown end, timed buff end, and whether it waits for your next battle. */
data class LordSkillState(val cdMs: Long = 0L, val untilMs: Long = 0L, val armed: Boolean = false)

enum class SkillDrawerCategory(val title: String) { COMBAT("Combat"), ECONOMY("Economy"), SUPPORT("Support") }

enum class SkillCardState { LOCKED, READY, ACTIVE, ARMED, COOLDOWN }

/** What the skill drawer shows for one active skill. */
data class ActiveSkillSlot(
    val node: TalentNodeDef,
    val category: SkillDrawerCategory,
    val isUnlocked: Boolean,
    val activeBuffRemainingSec: Long,
    val armed: Boolean,
    val cooldownRemainingSec: Long,
    val baseCooldownSec: Long,
    val effectiveCooldownSec: Long,
    val requiresConfirmation: Boolean
) {
    val state: SkillCardState get() = when {
        !isUnlocked -> SkillCardState.LOCKED
        activeBuffRemainingSec > 0 -> SkillCardState.ACTIVE
        armed -> SkillCardState.ARMED
        cooldownRemainingSec > 0 -> SkillCardState.COOLDOWN
        else -> SkillCardState.READY
    }
}

object LordSkills {
    /** High-impact skills ask before casting. */
    val CONFIRM = setOf("ACT_W01", "ACT_W03A", "ACT_W03B", "ACT_E03", "ACT_B03")

    fun category(n: TalentNodeDef): SkillDrawerCategory = when (n.kind) {
        LordSkillType.ECONOMIC_ACTIVE -> SkillDrawerCategory.ECONOMY
        LordSkillType.SUPPORT_ACTIVE -> SkillDrawerCategory.SUPPORT
        else -> SkillDrawerCategory.COMBAT
    }

    /** Cooldown cut in percent: -0.4% per Command Sanctum level, 10% at 25 (part 135). Same as cf_skill_cdr. */
    fun cdrPct(e: PlayerEmpire?): Double = (e?.sanctumLevel ?: 0L).coerceIn(0L, 25L) * 0.4

    fun state(e: PlayerEmpire?, id: String): LordSkillState = e?.skillState?.get(id) ?: LordSkillState()

    fun live(e: PlayerEmpire?, id: String, nowMs: Long): Boolean = state(e, id).untilMs > nowMs

    fun slots(e: PlayerEmpire?, nowMs: Long): List<ActiveSkillSlot> = TalentTree.nodes.filter { it.isActiveSkill }.map { n ->
        val s = state(e, n.id)
        val base = n.cooldownSeconds ?: 0L
        ActiveSkillSlot(
            node = n, category = category(n), isUnlocked = TalentTree.rank(e, n.id) >= 1,
            activeBuffRemainingSec = ((s.untilMs - nowMs) / 1000).coerceAtLeast(0L),
            armed = s.armed,
            cooldownRemainingSec = ((s.cdMs - nowMs) / 1000).coerceAtLeast(0L),
            baseCooldownSec = base,
            effectiveCooldownSec = Math.round(base * (1 - cdrPct(e).coerceAtMost(50.0) / 100.0)),
            requiresConfirmation = n.id in CONFIRM
        )
    }

    /** Unlocked skills off cooldown (the HUD badge). */
    fun readyCount(e: PlayerEmpire?, nowMs: Long): Int = slots(e, nowMs).count { it.state == SkillCardState.READY }

    /** Any timed buff or armed skill running (the HUD's green ring). */
    fun anyActive(e: PlayerEmpire?, nowMs: Long): Boolean = slots(e, nowMs).any { it.state == SkillCardState.ACTIVE || it.state == SkillCardState.ARMED }

    /** "7h 12m", "54m 18s", "12s". */
    fun duration(sec: Long): String = when {
        sec >= 3600 -> "${sec / 3600}h ${sec % 3600 / 60}m"
        sec >= 60 -> "${sec / 60}m ${sec % 60}s"
        else -> "${sec}s"
    }
}
