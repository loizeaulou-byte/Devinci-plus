package com.lou.devinci.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

/** Extrait (anonymisé, liens Zoom factices) de l'export .ics de my.devinci.fr. */
class DevinciFormatTest {
    private val ics = listOf(
        "BEGIN:VCALENDAR", "PRODID:-//ALV SIM V2//French Time//EN", "X-WR-TIMEZONE:Europe/Paris",
        "BEGIN:VEVENT",
        "SUMMARY:[MESIMA110226]Algèbre [CM]COMBE Noemie",
        "UID:MESIMA110226-2026-12-07-08:15:00",
        "DTSTART:20261207T081500", "DTEND:20261207T094500",
        "LOCATION:MTPL-113 (39),MTPL-111 (39)",
        "SITE:Montpellier - Castelmed",
        "PROF:COMBE Noemie", "TITLE:Algèbre", "TYPECOURS:CM", "FLAGPRESENTIEL:",
        "NOTES:Salle mobile",
        "DESCRIPTION:Salle mobile;https://devinci-online.zoom.us/j/111?pwd=abc.1",
        "END:VEVENT",
        "BEGIN:VEVENT",
        "SUMMARY:[MESISI110526]Architecture [CMo]MHANNA Zeinab",
        "UID:x2", "DTSTART:20261209T151500", "DTEND:20261209T164500",
        "LOCATION:ZOOM", "PROF:MHANNA Zeinab", "TITLE:Architecture", "TYPECOURS:CMo",
        "FLAGPRESENTIEL:distanciel", "NOTES:", "DESCRIPTION:",
        "END:VEVENT",
        "END:VCALENDAR",
    ).joinToString("\r\n")

    private val events = IcsParser.parse(ics, ZoneId.of("Europe/Paris"))

    @Test fun champsDevinci() {
        val e = events[0]
        assertEquals("Algèbre", e.title)
        assertEquals("CM", e.type)
        assertEquals("COMBE Noemie", e.teacher)
        assertEquals("MESIMA110226", e.code)
        assertEquals(8, e.start.hour) // heure locale "flottante" = heure de Paris
        assertEquals("https://devinci-online.zoom.us/j/111?pwd=abc.1", e.zoomUrl)
        assertEquals(false, e.isRemote)
    }

    @Test fun cmoADistanceSansLienDansLEdt() {
        val e = events[1]
        assertEquals("Architecture", e.title)
        assertEquals("CMo", e.type)
        assertTrue(e.isRemote)
        assertNull(e.zoomUrl)
    }

    @Test fun codeModulePrioritaireDansLeRapprochement() {
        val courses = listOf(
            MoodleCourse(1, "Architecture logicielle avancée", "ARCHI-A3"),
            MoodleCourse(2, "Architecture des ordinateurs", "MESISI110526"),
        )
        assertEquals(2L, CourseMatcher.match("Architecture", courses, "MESISI110526")?.id)
    }
}
