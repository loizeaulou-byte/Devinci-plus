package com.lou.devinci.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class AnnouncementScannerTest {
    private val posted = LocalDate.of(2026, 12, 1)

    @Test fun ccAvecDateNumerique() {
        val h = AnnouncementScanner.scan("Info CC", "<p>Le <b>CC2</b> aura lieu le 15/12 en amphi.</p>", posted)!!
        assertEquals(Assessment.Kind.CC, h.kind)
        assertEquals(LocalDate.of(2026, 12, 15), h.date)
    }

    @Test fun partielDateEcriteAnneeSuivante() {
        val h = AnnouncementScanner.scan("Rappel", "Partiel de mécanique : mardi 12 janvier, chapitres 1 à 4.", posted)!!
        assertEquals(Assessment.Kind.EXAM, h.kind)
        assertEquals(LocalDate.of(2027, 1, 12), h.date)
    }

    @Test fun interroSansDate() {
        val h = AnnouncementScanner.scan("Interro surprise", "Révisez bien le chapitre 3.", posted)!!
        assertEquals(Assessment.Kind.CC, h.kind)
        assertNull(h.date)
    }

    @Test fun annonceSansEpreuve() {
        assertNull(AnnouncementScanner.scan("Nouveau support", "Les slides du chapitre 5 sont en ligne.", posted))
    }
}
