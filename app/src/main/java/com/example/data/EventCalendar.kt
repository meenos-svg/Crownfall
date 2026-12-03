package com.example.data

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Every scheduled event the Event Center lists (part 118). [opens] = has its own screen. */
enum class CalendarEvent(val key: String, val title: String, val icon: String, val blurb: String, val color: Long, val opens: Boolean = true) {
    RISE("RISE", "Rise of the Citadel", "🏰", "Your first 7 days: daily tasks with rewards for each day.", 0xFF8E5BD0),
    DUEL("DUEL", "Kingdom Duel", "⚔", "Monday to Saturday: a new theme each day, 3 chests a day, alliance against alliance.", 0xFFB23A3A),
    WYRM("WYRM", "Ancient Wyrm", "🐉", "Friday 20:00 New York for 24 hours: the whole realm hunts the Wyrm for Scales and titles.", 0xFF2F7D5B),
    THRONE("THRONE", "Throne War", "👑", "Every other Saturday 18:00 UTC for 6 hours: alliances fight for the Sovereign Citadel. " +
        "The winning leader is crowned High Sovereign for 14 days.", 0xFFC69C53, opens = false),
    ARENA("ARENA", "Hero Arena", "🛡", "Weekly ladder: climb with your 5-hero lineup; the weekly prize pays out at Monday 00:00 UTC.", 0xFF3A6CC4),
    DRAGON("DRAGON", "Red Dragon", "🔥", "Always roaming the realm: strike it or rally on it, the hoard is shared by damage. " +
        "It returns 2 hours after it falls or flies off.", 0xFFD0602E, opens = false),
    CAMPAIGN("CAMPAIGN", "Campaign", "🗺", "Single-player stages, open any time.", 0xFF6B7A4A);

    companion object { fun of(key: String) = entries.firstOrNull { it.key == key } }
}

data class EventWindow(val startsMs: Long, val endsMs: Long) {
    fun live(nowMs: Long) = nowMs in startsMs until endsMs
}

data class CalendarRow(val event: CalendarEvent, val windows: List<EventWindow>, val always: Boolean) {
    /** The window running now, else the next one. */
    fun current(nowMs: Long): EventWindow? = windows.firstOrNull { it.live(nowMs) } ?: windows.filter { it.startsMs > nowMs }.minByOrNull { it.startsMs }
    fun live(nowMs: Long) = always || windows.any { it.live(nowMs) }

    /** "Event ends in: 2d 04:12:00" / "Starts in: 18:00:00" / "Always open". */
    fun status(nowMs: Long): String {
        if (always) return "Always open"
        val w = current(nowMs) ?: return "Nothing scheduled"
        return if (w.live(nowMs)) "Event ends in: ${EventCalendar.span(w.endsMs - nowMs)}" else "Starts in: ${EventCalendar.span(w.startsMs - nowMs)}"
    }
}

data class EventCalendar(val rows: List<CalendarRow>) {
    companion object {
        /** "11d 23:42:04" or "23:42:04". */
        fun span(ms: Long): String {
            val s = (ms / 1000).coerceAtLeast(0)
            val d = s / 86_400
            val hms = "%02d:%02d:%02d".format(s % 86_400 / 3600, s % 3600 / 60, s % 60)
            return if (d > 0) "${d}d $hms" else hms
        }

        fun parse(o: JsonObject): EventCalendar = EventCalendar((o["events"] as? JsonArray).orEmpty().mapNotNull { el ->
            val j = el as? JsonObject ?: return@mapNotNull null
            val ev = CalendarEvent.of((j["key"] as? JsonPrimitive)?.content ?: "") ?: return@mapNotNull null
            val ws = (j["windows"] as? JsonArray).orEmpty().mapNotNull { w ->
                val wo = w as? JsonObject ?: return@mapNotNull null
                val s = (wo["starts"] as? JsonPrimitive)?.content.toEpochMs()
                val e = (wo["ends"] as? JsonPrimitive)?.content.toEpochMs()
                if (s > 0 && e > s) EventWindow(s, e) else null
            }
            CalendarRow(ev, ws, (j["always"] as? JsonPrimitive)?.content == "true")
        })
    }
}
