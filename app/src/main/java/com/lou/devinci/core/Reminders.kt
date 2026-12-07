package com.lou.devinci.core

import java.time.Duration
import java.time.ZonedDateTime

/** Prochaine notification "cours dans 15 min" : l'heure de l'alarme et les cours concernés. */
data class ReminderBatch(val at: ZonedDateTime, val events: List<CourseEvent>)

object Reminders {
    /**
     * Les cours qui commencent au prochain horaire dont le rappel (début - [lead]) est encore à venir.
     * Exemple : il est 9h50, cours à 10h00 et 11h45 → rappel du cours de 11h45 à 11h30
     * (celui de 10h00 aurait dû sonner à 9h45, c'est passé).
     */
    fun next(events: List<CourseEvent>, now: ZonedDateTime, lead: Duration = Duration.ofMinutes(15)): ReminderBatch? {
        val first = events
            .filter { !it.isReservation && it.start.minus(lead).isAfter(now) }
            .minByOrNull { it.start } ?: return null
        val same = events.filter { !it.isReservation && it.start.isEqual(first.start) }.distinctBy { it.uid }
        return ReminderBatch(first.start.minus(lead), same)
    }
}
