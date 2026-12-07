package com.lou.devinci.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class RemindersTest {
    private val z = ZoneId.of("Europe/Paris")
    private fun at(h: Int, m: Int = 0) = ZonedDateTime.of(2026, 12, 7, h, m, 0, 0, z)
    private fun ev(t: String, h: Int, m: Int, code: String? = null) =
        CourseEvent(t + h, t, "TD", at(h, m), at(h, m).plusMinutes(90), "MTPL-214 (40)", null, null, "", code)

    private val day = listOf(ev("Electricité", 10, 0), ev("Electricité", 11, 45), ev("Réunion", 12, 0, "RESA_X"))

    @Test fun rappelQuinzeMinutesAvant() {
        val b = Reminders.next(day, at(9, 0))!!
        assertEquals(at(9, 45), b.at)
        assertEquals(listOf("Electricité"), b.events.map { it.title })
    }

    @Test fun rappelDejaPasseOnPrendLeSuivant() {
        assertEquals(at(11, 30), Reminders.next(day, at(9, 50))!!.at)
    }

    @Test fun riendApresLeDernierCoursNiPourLesReservations() {
        assertNull(Reminders.next(day, at(11, 40)))
    }
}
