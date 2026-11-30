package com.example

import com.example.data.Mail
import com.example.data.MailFolder
import com.example.data.MailItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MailTest {
    private val me = "me"

    @Test fun fiveFoldersInOrder() {
        assertEquals(listOf("Messages", "War", "Scout", "Alliance", "System"), MailFolder.entries.map { it.label })
    }

    @Test fun replySubjectDoesNotStack() {
        assertEquals("Re: Truce?", Mail.replySubject("Truce?"))
        assertEquals("Re: Truce?", Mail.replySubject("Re: Truce?"))
        assertEquals("RE: x", Mail.replySubject("RE: x"))
        assertTrue(Mail.replySubject("a".repeat(200)).length <= Mail.SUBJECT_MAX)
    }

    @Test fun unreadOnlyForTheRecipient() {
        val inbox = MailItem(id = "1", recipientId = me, senderId = "them")
        val sent = MailItem(id = "2", recipientId = "them", senderId = me)
        assertTrue(inbox.isUnreadFor(me))
        assertFalse(sent.isUnreadFor(me))
        assertFalse(inbox.copy(readAt = "2026-11-29T10:00:00Z").isUnreadFor(me))
        assertTrue(sent.sentBy(me))
    }

    @Test fun splitsPlayerAndSystemMail() {
        val all = listOf(MailItem(id = "a", kind = "PLAYER"), MailItem(id = "b", kind = "SYSTEM"), MailItem(id = "c"))
        assertEquals(listOf("a", "c"), Mail.playerMail(all).map { it.id })
        assertEquals(listOf("b"), Mail.systemMail(all).map { it.id })
    }

    @Test fun allianceNoticesSkipChat() {
        assertTrue(Mail.isAllianceNotice("RALLY"))
        assertTrue(Mail.isAllianceNotice("AID"))
        assertTrue(Mail.isAllianceNotice("SYSTEM"))
        assertFalse(Mail.isAllianceNotice("CHAT"))
    }

    @Test fun unseenCountsNewerOnly() {
        assertEquals(2, Mail.unseen(listOf(100L, 200L, 300L), 150L))
        assertEquals(0, Mail.unseen(emptyList(), 0L))
    }

    @Test fun createdAtParses() {
        assertEquals(1_764_410_400_000L, MailItem(createdAt = "2025-11-29T10:00:00Z").createdAtMs)
        assertEquals(0L, MailItem().createdAtMs)
    }
}
