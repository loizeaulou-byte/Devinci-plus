package com.lou.devinci.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.ZoneId

class IcsParserTest {
    private val paris = ZoneId.of("Europe/Paris")

    private val sample = """
        BEGIN:VCALENDAR
        VERSION:2.0
        BEGIN:VEVENT
        UID:evt-1
        DTSTART;TZID=Europe/Paris:20261207T081500
        DTEND;TZID=Europe/Paris:20261207T094500
        SUMMARY:(CM) Algèbre
        LOCATION:MTPL-111 (39)\, MTPL-113 (39)
        DESCRIPTION:Intervenant(s) : Noemie COMBE\nGroupe : ING1
        END:VEVENT
        BEGIN:VEVENT
        UID:evt-2
        DTSTART:20261209T140000Z
        DTEND:20261209T153000Z
        SUMMARY:(CMo) Architecture des ordinateurs
        LOCATION:ZOOM
        DESCRIPTION:Lien : https://devinci.zoom.us/j/123456789?pwd=abcDEF
         123
        END:VEVENT
        END:VCALENDAR
    """.trimIndent()

    @Test fun litTitreTypeSalleProf() {
        val e = IcsParser.parse(sample, paris)
        assertEquals(2, e.size)
        assertEquals("Algèbre", e[0].title)
        assertEquals("CM", e[0].type)
        assertEquals("MTPL-111 (39), MTPL-113 (39)", e[0].location)
        assertEquals("Noemie COMBE", e[0].teacher)
        assertEquals(8, e[0].start.hour)
        assertEquals(15, e[0].start.minute)
        assertNull(e[0].zoomUrl)
    }

    @Test fun convertitUtcEnHeureDeParisEtRecolleLesLignesCoupees() {
        val e = IcsParser.parse(sample, paris)[1]
        assertEquals("CMo", e.type)
        assertEquals("Architecture des ordinateurs", e.title)
        assertEquals(15, e.start.hour) // 14h UTC = 15h à Paris en décembre
        assertEquals("https://devinci.zoom.us/j/123456789?pwd=abcDEF123", e.zoomUrl)
        assertEquals(true, e.isRemote) // salle "ZOOM" ou type CMo
    }

    @Test fun titreSansTypeEtFinDeLigneWindows() {
        val ics = "BEGIN:VEVENT\r\nDTSTART:20261210T080000\r\nSUMMARY:Outils numériques - TD\r\nEND:VEVENT\r\n"
        val e = IcsParser.parse(ics, paris).single()
        assertEquals("Outils numériques", e.title)
        assertEquals("TD", e.type)
        assertEquals(9, e.end.hour) // pas de DTEND -> 1 h par défaut
    }
}
