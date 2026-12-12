package com.lou.devinci.core

import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/** Un créneau de travail déplacé ou rallongé par toi : nouvelle heure de début et durée. */
data class SlotEdit(val start: ZonedDateTime, val minutes: Int)

object StudyEdits {
    /**
     * Clé stable d'un créneau, qui ne change pas quand le planning est recalculé :
     * "td:<uid du TD>" ou "rev:<matière>@<date de l'épreuve>#<n° de séance>".
     */
    fun key(s: StudySlot): String = s.ownId?.let { "own:$it" } ?: s.forEvent?.let { "td:${it.uid}" }
        ?: s.forAssessment?.let { "rev:${it.subjectKey}@${it.date.toLocalDate()}#${s.session}" } ?: "slot:${s.start}"

    /** Remplace l'heure et la durée des créneaux que tu as modifiés. */
    fun apply(slots: List<StudySlot>, edits: Map<String, SlotEdit>): List<StudySlot> = slots.map { s ->
        val e = edits[key(s)] ?: return@map s
        s.copy(start = e.start, end = e.start.plusMinutes(e.minutes.toLong()))
    }.sortedBy { it.start }

    /**
     * Créneaux libres pour déplacer [slot] (durée [minutes]) : pas sur un cours (avec 15 min de marge),
     * pas sur un autre créneau de travail, entre maintenant et l'échéance (début du TD ou jour de l'épreuve).
     * En semaine de [dayStart] à 22h, le week-end de 9h à 13h puis de 14h à 19h.
     * Pas de 30 min ; au plus [limit] propositions, au plus 2 par jour pour varier les jours.
     */
    fun suggestions(
        slot: StudySlot,
        minutes: Int,
        events: List<CourseEvent>,
        others: List<StudySlot>,
        now: ZonedDateTime,
        zone: ZoneId = ZoneId.of("Europe/Paris"),
        limit: Int = 8,
        dayStart: LocalTime = LocalTime.of(8, 0),
    ): List<ZonedDateTime> {
        // Séance à nom libre : pas d'échéance, on propose les deux semaines qui viennent.
        val deadline = slot.forEvent?.start ?: slot.forAssessment?.date?.toLocalDate()?.atStartOfDay(zone)
            ?: now.withZoneSameInstant(zone).toLocalDate().plusDays(14).atStartOfDay(zone)
        val margin = Duration.ofMinutes(15)
        val busy = events.map { it.start.minus(margin) to it.end.plus(margin) } +
            others.filter { StudyEdits.key(it) != key(slot) }.map { it.start to it.end }
        val out = mutableListOf<ZonedDateTime>()
        var day = now.withZoneSameInstant(zone).toLocalDate()
        val lastDay = deadline.withZoneSameInstant(zone).toLocalDate()
        while (!day.isAfter(lastDay) && out.size < limit) {
            val weekend = day.dayOfWeek == DayOfWeek.SATURDAY || day.dayOfWeek == DayOfWeek.SUNDAY
            val windows = if (weekend) listOf(LocalTime.of(9, 0) to LocalTime.of(13, 0), LocalTime.of(14, 0) to LocalTime.of(19, 0))
            else listOf(dayStart to LocalTime.of(22, 0))
            var perDay = 0
            for ((from, to) in windows) {
                var t = day.atTime(from).atZone(zone)
                val limitEnd = day.atTime(to).atZone(zone)
                while (perDay < 2 && !t.plusMinutes(minutes.toLong()).isAfter(limitEnd)) {
                    val end = t.plusMinutes(minutes.toLong())
                    val free = t.isAfter(now) && !end.isAfter(deadline) && busy.none { (s, e) -> t.isBefore(e) && end.isAfter(s) }
                    if (free) {
                        out += t; perDay++
                        t = end.plusMinutes(60) // propositions espacées dans la journée
                    } else t = t.plusMinutes(30)
                }
            }
            day = day.plusDays(1)
        }
        return out.take(limit)
    }
}

/**
 * Séance de révision ajoutée par toi (« + » ou « Remplacer ») : matière = une épreuve à venir ([assessment]),
 * ou un nom libre ([label], ex. « Colles ») sans épreuve.
 */
data class OwnSession(val id: String, val start: ZonedDateTime, val minutes: Int, val assessment: Assessment?, val label: String? = null) {
    fun toSlot(): StudySlot = StudySlot(start, start.plusMinutes(minutes.toLong()), forAssessment = assessment, ownId = id, label = label)

    companion object {
        /** Matières proposées dans le « + » : une par matière, l'épreuve à venir la plus proche d'abord. */
        fun subjects(assessments: List<Assessment>, now: ZonedDateTime): List<Assessment> =
            assessments.filter { it.date.isAfter(now) }.sortedBy { it.date }.distinctBy { it.subjectKey }
    }
}
