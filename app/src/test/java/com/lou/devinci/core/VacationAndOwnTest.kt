package com.lou.devinci.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class VacationAndOwnTest {
    private val z = ZoneId.of("Europe/Paris")
    private fun at(y: Int, mo: Int, d: Int, h: Int, m: Int = 0) = ZonedDateTime.of(y, mo, d, h, m, 0, 0, z)
    private fun ev(t: String, y: Int, mo: Int, d: Int, h: Int, type: String? = "CM") =
        CourseEvent("$t-$mo-$d", t, type, at(y, mo, d, h), at(y, mo, d, h).plusMinutes(90), "", null, null, "", t.uppercase())

    // Cours jusqu'au vendredi 18/12, vacances du 21/12 au 1/1, cours le 4/1, examen d'Algèbre le lundi 11/1.
    private val events = listOf(
        ev("Algèbre", 2026, 12, 18, 8), ev("Algèbre", 2027, 1, 4, 8), ev("Algèbre", 2027, 1, 8, 8),
        ev("Algèbre", 2027, 1, 11, 8, type = "Examen"),
    )

    @Test fun plusDeRevisionsPendantLesVacances() {
        val slots = StudyPlanner().plan(events, LocalDate.of(2026, 12, 14), days = 30)
        val revisions = slots.filter { it.isRevision }
        val inVacation = revisions.filter { it.start.toLocalDate().isAfter(LocalDate.of(2026, 12, 19)) && it.start.toLocalDate().isBefore(LocalDate.of(2027, 1, 4)) }
        assertEquals(3, inVacation.size)
        // En vacances, en journée et en semaine (pas le soir).
        assertTrue(inVacation.all { it.start.dayOfWeek != DayOfWeek.SATURDAY && it.start.dayOfWeek != DayOfWeek.SUNDAY && it.start.hour in 9..17 })
        assertEquals(6, revisions.size) // 3 la dernière semaine + 3 pendant les vacances
        assertEquals((1..6).toList(), revisions.sortedBy { it.start }.map { it.session })
    }

    @Test fun maSeanceEstGardeeEtModifiable() {
        val exam = Assessment.fromEvents(events).single()
        val own = OwnSession("a1", at(2026, 12, 15, 15), 90, exam).toSlot()
        assertEquals("own:a1", StudyEdits.key(own))
        assertEquals("Réviser Algèbre (ma séance)", own.title)
        val moved = StudyEdits.apply(listOf(own), mapOf("own:a1" to SlotEdit(at(2026, 12, 16, 10), 60))).single()
        assertEquals(at(2026, 12, 16, 11), moved.end)
        assertEquals(listOf("Algèbre"), OwnSession.subjects(listOf(exam, exam.copy(date = exam.date.plusDays(1))), at(2026, 12, 7, 9)).map { it.title })
    }

    @Test fun seanceAuNomLibre() {
        val own = OwnSession("b2", at(2026, 12, 15, 15), 60, null, label = "Colles").toSlot()
        assertTrue(own.isRevision)
        assertEquals("Colles", own.subject)
        assertEquals("own:b2", StudyEdits.key(own))
    }
}
