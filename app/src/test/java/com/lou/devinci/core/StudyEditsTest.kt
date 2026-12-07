package com.lou.devinci.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class StudyEditsTest {
    private val z = ZoneId.of("Europe/Paris")
    private fun at(d: Int, h: Int, m: Int = 0) = ZonedDateTime.of(2026, 12, d, h, m, 0, 0, z)
    private fun ev(t: String, d: Int, h: Int, m: Int, dur: Long = 90, type: String? = null) =
        CourseEvent("$t-$d", t, type, at(d, h, m), at(d, h, m).plusMinutes(dur), "", null, null, "", "FSN")

    // Jeudi 10 : TD FSN à 8h15. Mercredi 9 : cours jusqu'à 17h.
    private val td = ev("FSN", 10, 8, 15, type = "TD")
    private val events = listOf(ev("Algèbre", 9, 8, 15), ev("Elec", 9, 15, 30), td)
    private val slot = StudySlot(at(9, 17, 30), at(9, 18, 30), forEvent = td)

    @Test fun deplacementEtDureeGardes() {
        val edits = mapOf(StudyEdits.key(slot) to SlotEdit(at(8, 19, 0), 90))
        val moved = StudyEdits.apply(listOf(slot), edits).single()
        assertEquals(at(8, 19, 0), moved.start)
        assertEquals(at(8, 20, 30), moved.end)
        assertEquals("td:FSN-10", StudyEdits.key(moved)) // la clé ne dépend pas de l'heure
    }

    @Test fun propositionsLibresAvantLeTd() {
        val now = at(8, 16, 10) // mardi 16h10
        val s = StudyEdits.suggestions(slot, 60, events, listOf(slot), now)
        assertTrue(s.isNotEmpty())
        assertTrue(s.all { it.isAfter(now) && !it.plusMinutes(60).isAfter(td.start) })
        // Jamais sur un cours (avec 15 min de marge) : mercredi 8h15-9h45 et 15h30-17h sont exclus.
        events.forEach { e -> assertTrue(s.none { it.isBefore(e.end.plusMinutes(15)) && it.plusMinutes(60).isAfter(e.start.minusMinutes(15)) }) }
        // Au plus 2 propositions par jour.
        assertTrue(s.groupBy { it.toLocalDate() }.values.all { it.size <= 2 })
        assertEquals(at(8, 16, 30), s.first())
    }
}
