package com.example.data

import android.content.Context
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf

/**
 * First-time tutorial (part 126): one action per step, with a finger pointing at exactly what to tap.
 * Each step finishes when the player does the thing (or, for building and training, when a timer is running).
 */
enum class TutorialStep(val title: String, val text: String) {
    WELCOME("Welcome, my Lord!", "Your citadel awaits. Just follow the golden finger: 4 quick steps and a reward at the end."),
    BUILD("Upgrade your Farm", "👇 Tap the glowing Farm, then the Upgrade bubble, then Upgrade."),
    TRAIN("Train some soldiers", "👇 Tap the glowing Barracks, then Recruit, then Train."),
    QUESTS("Daily quests", "👉 Tap Quests at the top right. Tasks there fill chests every day."),
    REALM("See the world", "👇 Tap the Realm picture at the bottom left to see the world map."),
    DONE("You're ready to rule", "Claim your reward: 5 hourglasses and 5,000 of each resource.");
}

object Tutorial {
    private const val PREFS = "crownfall_tutorial"

    /** Bumped on every mark, so screens reading the step recompose. */
    val version = mutableIntStateOf(0)

    /** The step the tour is on while it shows (null when it doesn't), for the glowing targets around the app. */
    val focus = mutableStateOf<TutorialStep?>(null)

    private fun prefs(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    fun mark(c: Context, step: TutorialStep) {
        if (!prefs(c).getBoolean(step.name, false)) {
            prefs(c).edit().putBoolean(step.name, true).apply()
            version.intValue++
        }
    }
    private fun seen(c: Context, step: TutorialStep) = prefs(c).getBoolean(step.name, false)

    /** The first step not yet done. */
    fun current(c: Context, e: PlayerEmpire): TutorialStep {
        val built = e.activeBuildKey.isNotBlank() || seen(c, TutorialStep.BUILD)
        val trained = e.activeTrainKey.isNotBlank() || seen(c, TutorialStep.TRAIN)
        return when {
            !seen(c, TutorialStep.WELCOME) -> TutorialStep.WELCOME
            !built -> TutorialStep.BUILD
            !trained -> TutorialStep.TRAIN
            !seen(c, TutorialStep.QUESTS) -> TutorialStep.QUESTS
            !seen(c, TutorialStep.REALM) -> TutorialStep.REALM
            else -> TutorialStep.DONE
        }.also { s ->
            // remember finished steps, so a timer that has ended doesn't send the player back
            if (s.ordinal > TutorialStep.BUILD.ordinal) mark(c, TutorialStep.BUILD)
            if (s.ordinal > TutorialStep.TRAIN.ordinal) mark(c, TutorialStep.TRAIN)
        }
    }

    /** What the city points at for a step: building key and the bubble to press. */
    fun cityTarget(step: TutorialStep?): Pair<String, String>? = when (step) {
        TutorialStep.BUILD -> "FARM" to "UPGRADE"
        TutorialStep.TRAIN -> "BARRACKS" to "RECRUIT"
        else -> null
    }
}
