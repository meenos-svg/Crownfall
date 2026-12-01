package com.example

import com.example.data.Embassy
import com.example.data.EmbassyState
import com.example.data.PlayerEmpire
import com.example.data.TradeStatus
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Test

/** Mirrors part 51: cf_embassy_cap, cf_trade_tax, cf_trade_daily_cap and my_embassy(). */
class EmbassyTest {
    @Test fun capsAndTax() {
        val e = PlayerEmpire(allianceHallLevel = 3, embassyLevel = 3)
        assertEquals(16_000L, Embassy.cap(e))                                          // the Embassy's row (part 56)
        assertEquals(36_000L, Embassy.cap(e.copy(research = mapOf("ALLIED_GARRISONING" to 2L))))
        assertEquals(30L, Embassy.maxHelps(e.copy(embassyLevel = 25)))
        assertEquals(60L, Embassy.helpCutSecs(1000)); assertEquals(200L, Embassy.helpCutSecs(20_000)); assertEquals(30L, Embassy.helpCutSecs(30))
        assertEquals(20.0, Embassy.tradeTax(e), 1e-9)
        assertEquals(8.0, Embassy.tradeTax(e.copy(research = mapOf("GUILD_SUPPLY_LINES" to 3L))), 1e-9)
        assertEquals(300_000L, Embassy.tradeDailyCap(e))
    }

    @Test fun tradeArrivesAfterTax() {
        val t = TradeStatus(taxPct = 20.0, dailyCap = 100_000, sentToday = 30_000)
        assertEquals(800L, t.arrives(1000))
        assertEquals(70_000L, t.left)
    }

    @Test fun parsesEmbassy() {
        val o = Json.parseToJsonElement("""{"cap": 2000, "used": 910, "guests": [],
            "stationed": [{"host_id": "h1", "name": "Aldric", "count": 910, "troops": {"infantry": 910, "cavalry": 0}}]}""").jsonObject
        val s = EmbassyState.parse(o)
        assertEquals(2000L, s.cap); assertEquals(910L, s.used)
        assertEquals("h1", s.stationed.single().playerId)
        assertEquals(mapOf("infantry" to 910L), s.stationed.single().troops)
    }
}
