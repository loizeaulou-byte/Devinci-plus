package com.lou.devinci.core

import java.time.ZonedDateTime

/**
 * Un créneau de l'emploi du temps, lu depuis le lien iCal de my.devinci.fr.
 * [type] = "CM", "TD", "CMo", "TP"… quand on le trouve dans le titre (ex. "(TD) Electricité").
 */
data class CourseEvent(
    val uid: String,
    val title: String,
    val type: String?,
    val start: ZonedDateTime,
    val end: ZonedDateTime,
    val location: String,
    val teacher: String?,
    val zoomUrl: String?,
    val description: String,
    /** Code du module dans l'EDT Devinci, ex. "MESIMA110226" (tiré de "[MESIMA110226]Algèbre [CM]…"). */
    val code: String? = null,
) {
    /** Cours à distance : salle "ZOOM" ou type en "o" (CMo, CAo). */
    val isRemote: Boolean
        get() = location.contains("zoom", ignoreCase = true) || type?.endsWith("o") == true

    /** Réservations de salle de l'EDT ("[RESA_RENTREE]Réservation - Rentrée") : pas des cours. */
    val isReservation: Boolean
        get() = code?.startsWith("RESA", ignoreCase = true) == true

    val isExam: Boolean
        get() = type.equals("Examen", true) || type.equals("Rattrapage", true)
}
