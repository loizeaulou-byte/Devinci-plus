package com.lou.devinci.core

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class StudyPlannerTest {
    private val z = ZoneId.of("Europe/Paris")
    private fun at(d: Int, h: Int, m: Int = 0) = ZonedDateTime.of(2026, 12, d, h, m, 0, 0, z)
    private fun ev(title: String, type: String, d: Int, h: Int, m: Int = 0, dur: Long = 90) =
        CourseEvent("$title$d$h", title, type, at(d, h, m), at(d, h, m).plusMinutes(dur), "", null, null, "", code = title.uppercase())

    private val planner = StudyPlanner()
    private val monday = LocalDate.of(2026, 12, 7)
    private fun fmt(s: StudySlot) = "${s.start.dayOfMonth} ${s.start.toLocalTime()}-${s.end.toLocalTime()} ${s.subject}"

    @Test fun preparerLaVeilleApresLesCours() {
        val events = listOf(
            ev("Algèbre", "CM", 7, 15, 30), // lundi : fin 17h
            ev("Mécanique", "TD", 8, 10), ev("Mécanique", "TD", 8, 11, 45), // deux TD même matière
            ev("Algèbre", "TD", 8, 15, 30),
        )
        assertEquals(
            listOf("7 17:30-18:30 Mécanique", "7 18:40-19:40 Algèbre"),
            planner.plan(events, monday, days = 1).map(::fmt),
        )
    }

    @Test fun soirTropTardOnPrendLAvantVeille() {
        val events = listOf(
            ev("Outils", "CMo", 9, 18, 45), // mercredi : fin 20h15 -> pas de créneau mercredi
            ev("Outils", "TD", 10, 8, 15),
        )
        // Lundi 7 = jour J : le TD de jeudi 10 se prépare mercredi (impossible) puis mardi soir.
        assertEquals(listOf("8 17:00-18:00 Outils"), planner.plan(events, monday).map(::fmt))
    }

    @Test fun ignoreLesCoursQuiNeSontPasDesTd() {
        val events = listOf(ev("Algèbre", "CM", 8, 8), ev("Sport", "SP", 8, 15))
        assertEquals(emptyList<String>(), planner.plan(events, monday).map(::fmt))
    }

    @Test fun troisRevisionsEspaceesAvantUnExamen() {
        val events = listOf(ev("Electricité", "Examen", 16, 8)) // mercredi 16
        val slots = planner.plan(events, monday, days = 14).filter { it.isRevision }
        // J-1 (mar 15) et J-5 (ven 11) le soir à 17h, J-3 (dim 13) le matin à 9h
        assertEquals(listOf("11 17:00-18:00 Electricité", "13 09:00-10:00 Electricité", "15 17:00-18:00 Electricité"), slots.map(::fmt))
        assertEquals("Réviser Electricité (Examen 1/3)", slots[0].title)
    }

    @Test fun colleUneSeanceEtTdPrioritaire() {
        val events = listOf(
            ev("Colles Mathématiques", "Acc", 9, 17),
            ev("Algèbre", "TD", 9, 8),
        )
        val slots = planner.plan(events, monday, days = 3)
        assertEquals(listOf("8 17:00-18:00 Algèbre", "8 18:10-19:10 Colles Mathématiques"), slots.map(::fmt))
    }

    @Test fun epreuveAjouteeDepuisUneAnnonce() {
        val cc = Assessment(at(10, 10), "Mécanique 1", "MECA", Assessment.Kind.CC)
        val slots = planner.plan(emptyList(), monday, days = 7, assessments = listOf(cc))
        assertEquals(listOf("7 17:00-18:00 Mécanique 1", "9 17:00-18:00 Mécanique 1"), slots.map(::fmt))
    }

    @Test fun tdDuLundiRepartisSurSamediEtDimancheMatin() {
        val events = listOf(
            ev("Algèbre", "TD", 14, 8), ev("Electricité", "TD", 14, 10), ev("Mécanique", "TD", 14, 13),
            ev("Projet", "Projet", 11, 17, 0, 180), // vendredi soir : fin 20h, pas de créneau
        )
        val slots = planner.plan(events, LocalDate.of(2026, 12, 11), days = 3)
        assertEquals(
            listOf("12 09:00-10:00 Algèbre", "12 10:10-11:10 Mécanique", "13 09:00-10:00 Electricité"),
            slots.map(::fmt),
        )
    }
}
