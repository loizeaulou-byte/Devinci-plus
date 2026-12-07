package com.lou.devinci.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class ScheduleTest {
    private val z = ZoneId.of("Europe/Paris")
    private fun at(d: Int, h: Int, m: Int = 0) = ZonedDateTime.of(2026, 12, d, h, m, 0, 0, z)
    private fun ev(t: String, d: Int, h: Int, m: Int, dur: Long = 90) =
        CourseEvent(t, t, null, at(d, h, m), at(d, h, m).plusMinutes(dur), "", null, null, "")

    private val week = listOf(
        ev("Algèbre", 7, 8, 15), ev("Electricité", 7, 10, 0), ev("Electricité 2", 7, 11, 45),
        ev("Mécanique", 8, 14, 0),
    )

    @Test fun coursEnCoursEtSuivants() {
        val a = Schedule.agenda(week, at(7, 9, 15))
        assertEquals("Algèbre", a.current?.title)
        // Pas de cours de demain mélangés avec ceux d'aujourd'hui.
        assertEquals(listOf("Electricité", "Electricité 2"), a.upcoming.map { it.title })
        assertEquals(at(7, 0).toLocalDate(), a.upcomingDay)
    }

    @Test fun leSoirOnVoitLeLendemain() {
        val a = Schedule.agenda(week, at(7, 21))
        assertNull(a.current)
        assertEquals(listOf("Mécanique"), a.upcoming.map { it.title })
    }

    @Test fun finDuCoursExclue() {
        assertNull(Schedule.agenda(week, at(7, 9, 45)).current)
    }
}
