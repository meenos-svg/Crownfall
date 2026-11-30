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

    @Test fun foldersInOrder() {
        assertEquals(listOf("Message", "Alliance", "Battle Report", "Scout Report", "Events", "System"),
            MailFolder.entries.filter { it.section == 0 }.map { it.label })
        assertEquals(listOf("Dragon Report", "Harvest Report"), MailFolder.entries.filter { it.section == 1 }.map { it.label })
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

    @Test fun battlesGoToTheRightFolder() {
        assertEquals(MailFolder.HARVEST, Mail.folderOf(com.example.data.BattleLog(battleType = "GATHER")))
        assertEquals(MailFolder.DRAGON, Mail.folderOf(com.example.data.BattleLog(defenderTag = "DRAGON")))
        assertEquals(MailFolder.WAR, Mail.folderOf(com.example.data.BattleLog(battleType = "RAID")))
    }

    @Test fun victoryFromMySide() {
        // BattleLog.victory is already from your side (the repository flips it when you defended)
        assertFalse(Mail.iWon(com.example.data.BattleLog(attackerUid = "a", defenderUid = "me", battleType = "DEFENSE", victory = false), "me"))
        assertTrue(Mail.iWon(com.example.data.BattleLog(attackerUid = "me", defenderUid = "b", victory = true), "me"))
    }

    @Test fun eventLettersAreSeparated() {
        val all = listOf(MailItem(id = "1", kind = "SYSTEM", subject = "Weekly event: you finished #3"), MailItem(id = "2", kind = "SYSTEM", subject = "Welcome"))
        assertEquals(listOf("1"), Mail.eventMail(all).map { it.id }); assertEquals(listOf("2"), Mail.systemMail(all).map { it.id })
    }
}
