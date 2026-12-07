package com.lou.devinci.core

import java.time.ZonedDateTime

/** Ce que l'accueil affiche : le cours en cours (s'il y en a un) et les suivants. */
/** [upcoming] : les cours d'un seul jour ([upcomingDay]), jamais un mélange d'aujourd'hui et de demain. */
data class Agenda(val current: CourseEvent?, val upcoming: List<CourseEvent>, val upcomingDay: java.time.LocalDate? = null)

object Schedule {
    /**
     * Les cours restants d'aujourd'hui ; s'il n'y en a plus, ceux du prochain jour de cours
     * (comme myDevinci le soir ou le week-end). Les deux jours ne sont jamais mélangés.
     */
    fun agenda(events: List<CourseEvent>, now: ZonedDateTime): Agenda {
        val sorted = events.sortedBy { it.start }
        val current = sorted.firstOrNull { !now.isBefore(it.start) && now.isBefore(it.end) }
        val future = sorted.filter { it.start.isAfter(now) }
        val day = future.firstOrNull()?.start?.withZoneSameInstant(now.zone)?.toLocalDate()
        val upcoming = future.filter { it.start.withZoneSameInstant(now.zone).toLocalDate() == day }
        return Agenda(current, upcoming, day)
    }
}
