package com.example

import com.example.data.ChatLine
import com.example.data.ChatMessageRow
import com.example.data.ChatRules
import com.example.data.toLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatRulesTest {
    @Test fun namesAreSplitTrimmedAndDeduped() {
        assertEquals(listOf("Ann", "Bo", "Cy"), ChatRules.parseNames(" Ann, Bo,,  Cy , ann\n"))
        assertTrue(ChatRules.parseNames("  ").isEmpty())
    }

    @Test fun blockedLordsAreHidden() {
        fun line(id: String, sender: String?) = ChatLine(id, sender, "n", null, "crest:1", 0, "hi", sender == null, 0)
        val all = listOf(line("1", "a"), line("2", "b"), line("3", null))
        assertEquals(listOf("1", "3"), ChatRules.visible(all, setOf("b")).map { it.id })
        assertEquals(3, ChatRules.visible(all, emptySet()).size)
    }

    @Test fun rowsBecomeLines() {
        val l = ChatMessageRow(id = "x", senderName = "Smoky", senderVip = 7, kind = "SYSTEM", body = "hello").toLine()
        assertTrue(l.system); assertEquals(7, l.vip); assertEquals("crest:1", l.avatar)
    }
}
