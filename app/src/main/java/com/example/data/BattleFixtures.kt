package com.example.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull

/**
 * Sample battles for checking the tactical report (part 110). The fixture is a real engine run (SQL 108-110):
 * a 200,000-troop layered mage march (T3+T4 infantry shields, a cavalry screen and a 50-troop T1 infantry micro-layer
 * that gets trampled) against a castle with traps. Debug builds ship it as assets/fixtures/layered_mage_march.json.
 * Recorded before part 111: today that 50-troop layer would fight from the back of its row instead of being trampled.
 */
object BattleFixtures {
    fun sampleLog(json: String): BattleLog {
        val root = Json.parseToJsonElement(json) as JsonObject
        val l = root["log"] as JsonObject
        fun s(k: String) = (l[k] as? JsonPrimitive)?.contentOrNull.orEmpty()
        fun n(k: String) = (l[k] as? JsonPrimitive)?.doubleOrNull?.toLong() ?: 0L
        val won = (l["attackerWon"] as? JsonPrimitive)?.booleanOrNull ?: true
        return BattleLog(
            id = "sample-layered-mage-march", attackerName = s("attackerName"), attackerTag = s("attackerTag"),
            defenderName = s("defenderName"), defenderTag = s("defenderTag"), battleType = s("battleType").ifBlank { "RAID" },
            victory = won, attackerWon = won, attackerPower = n("attackerPower"), defenderPower = n("defenderPower"),
            attackerLosses = n("attackerLosses"), defenderLosses = n("defenderLosses"),
            attackerWounded = n("attackerWounded"), defenderWounded = n("defenderWounded"), trapsLost = n("trapsLost"),
            troopsLost = n("attackerLosses"), details = root["details"] as JsonObject
        )
    }
}
