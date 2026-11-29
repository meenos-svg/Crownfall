package com.example.data

import android.content.Context

/** First-time tutorial steps. Most finish on their own when the player does the thing. */
enum class TutorialStep(val title: String, val text: String) {
    WELCOME("Welcome, my Lord!", "Your citadel awaits. A few quick steps and you'll know how to rule it."),
    COLLECT("Gather the harvest", "Tap Collect All at the bottom left to gather what your farms and mines have produced."),
    BUILD("Raise a building", "Tap any building, then Upgrade. The Farmstead is a good start: more food every hour."),
    TRAIN("Train an army", "Tap the War Barracks and Recruit a batch of infantry."),
    QUESTS("Daily quests", "Tap the 📜 button at the top right for daily quests and your login reward."),
    REALM("The wider realm", "Open the Realm tab below to see the world map, other lords and places to raid."),
    DONE("You're ready to rule", "Claim your reward: 5 hourglasses and 5,000 of each resource.");
}

object Tutorial {
    private const val PREFS = "crownfall_tutorial"

    private fun prefs(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    fun mark(c: Context, step: TutorialStep) = prefs(c).edit().putBoolean(step.name, true).apply()
    private fun seen(c: Context, step: TutorialStep) = prefs(c).getBoolean(step.name, false)

    /** The first step not yet done, given what the player has already done today and on this phone. */
    fun current(c: Context, e: PlayerEmpire, nowMs: Long): TutorialStep {
        val collected = Daily.progress(e, DailyQuest.COLLECT, nowMs) > 0 || seen(c, TutorialStep.COLLECT)
        val built = e.activeBuildKey.isNotBlank() || Daily.progress(e, DailyQuest.BUILD, nowMs) > 0 || seen(c, TutorialStep.BUILD)
        val trained = e.activeTrainKey.isNotBlank() || (e.dailyProgress["TRAIN"] ?: 0L) > 0 && e.dailyDay == Daily.today(nowMs).toString() ||
            seen(c, TutorialStep.TRAIN)
        return when {
            !seen(c, TutorialStep.WELCOME) -> TutorialStep.WELCOME
            !collected -> TutorialStep.COLLECT
            !built -> TutorialStep.BUILD
            !trained -> TutorialStep.TRAIN
            !seen(c, TutorialStep.QUESTS) -> TutorialStep.QUESTS
            !seen(c, TutorialStep.REALM) -> TutorialStep.REALM
            else -> TutorialStep.DONE
        }.also { s ->
            // remember finished steps so a new day's reset doesn't send the player back
            if (s.ordinal > TutorialStep.COLLECT.ordinal) mark(c, TutorialStep.COLLECT)
            if (s.ordinal > TutorialStep.BUILD.ordinal) mark(c, TutorialStep.BUILD)
            if (s.ordinal > TutorialStep.TRAIN.ordinal) mark(c, TutorialStep.TRAIN)
        }
    }
}
