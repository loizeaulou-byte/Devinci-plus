package com.lou.devinci.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InfoFeedTest {
    private val now = 1_800_000_000_000L
    private fun item(id: String, title: String, text: String, ageMin: Long, src: InfoSource = InfoSource.MAIL) =
        InfoItem(id, src, title, text, now - ageMin * 60000, InfoFeed.OUTLOOK_PKG)

    @Test fun mailDeVivaEngageVaDansEngage() {
        assertEquals(InfoSource.ENGAGE, InfoFeed.classify(InfoFeed.OUTLOOK_PKG, "Viva Engage", "Nouveau post dans ESILV A1"))
        assertEquals(InfoSource.MAIL, InfoFeed.classify(InfoFeed.OUTLOOK_PKG, "Scolarité", "Planning des partiels"))
        assertEquals(InfoSource.TEAMS, InfoFeed.classify(InfoFeed.TEAMS_PKG, "Groupe projet", "On se voit à 14h ?"))
        assertNull(InfoFeed.classify("com.whatsapp", "Maman", "Coucou"))
    }

    @Test fun lesResumesSontIgnores() {
        assertTrue(InfoFeed.isNoise("Outlook", "3 nouveaux messages"))
        assertTrue(InfoFeed.isNoise("", ""))
        assertEquals(false, InfoFeed.isNoise("Scolarité", "Planning des partiels"))
    }

    @Test fun pasDeDoublonEtMenage() {
        var feed = listOf(item("a", "Scolarité", "Partiels", 10), item("old", "Vieux", "mail", 15L * 24 * 60))
        feed = InfoFeed.add(feed, item("b", "Scolarité", "Partiels", 1), now)
        assertEquals(listOf("a"), feed.map { it.id })
        feed = InfoFeed.add(feed, item("c", "BDE", "Soirée", 0), now)
        assertEquals(listOf("c", "a"), feed.map { it.id })
        assertEquals("Il y a 10 min", InfoFeed.ago(now - 10 * 60000, now))
    }
}
