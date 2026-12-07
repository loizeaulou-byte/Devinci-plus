package com.lou.devinci.core

import java.time.LocalTime

/** Une réservation de salle lue sur my.devinci.fr/student/salles ("MESIMA110226 08:15-09:45"). */
data class RoomBooking(val label: String, val start: LocalTime, val end: LocalTime) {
    /** Réservation logistique (salle bloquée toute la journée), pas un cours. */
    val isReservation: Boolean get() = label.startsWith("RESA", ignoreCase = true)
}

data class Room(val name: String, val capacity: Int?, val bookings: List<RoomBooking>) {
    fun isFree(at: LocalTime): Boolean = bookings.none { !at.isBefore(it.start) && at.isBefore(it.end) }

    /** Heure jusqu'à laquelle la salle reste libre à partir de [at] (null = jusqu'au soir). */
    fun freeUntil(at: LocalTime): LocalTime? = bookings.filter { it.start.isAfter(at) }.minOfOrNull { it.start }
}

/**
 * Transforme les lignes du tableau "Occupation des salles" (texte brut de chaque cellule) en salles.
 * Garde seulement les salles du campus de Montpellier (MTPL-…).
 * Exemple : ("MTPL-111 (39) [39] MTPL - Salles de cours", ["MESIMA110226 08:15-09:45", "MESIMA110226 10:00-11:30"])
 *        -> Room("MTPL-111", 39, [08:15-09:45, 10:00-11:30]).
 */
object RoomParser {
    private val roomRe = Regex("\\b(MTPL-[A-Z0-9]+)\\s*(?:\\((\\d+)\\))?")
    private val bookingRe = Regex("([A-Za-z0-9_][A-Za-z0-9_ .'-]*?)\\s*(\\d{1,2})[:h](\\d{2})\\s*-\\s*(\\d{1,2})[:h](\\d{2})")

    fun parse(rows: List<Pair<String, List<String>>>): List<Room> = rows.mapNotNull { (head, cells) ->
        val m = roomRe.find(head) ?: return@mapNotNull null
        val bookings = cells.flatMap { cell ->
            bookingRe.findAll(cell.replace('\n', ' ')).map {
                RoomBooking(
                    it.groupValues[1].trim(),
                    LocalTime.of(it.groupValues[2].toInt(), it.groupValues[3].toInt()),
                    LocalTime.of(it.groupValues[4].toInt().coerceAtMost(23), it.groupValues[5].toInt()),
                )
            }.toList()
        }.distinctBy { it.start to it.end }.sortedBy { it.start }
        Room(m.groupValues[1], m.groupValues[2].toIntOrNull(), bookings)
    }.distinctBy { it.name }.sortedWith(compareBy({ it.name.length }, { it.name }))

    /** Salles libres à [at], de la plus longtemps libre à la moins. */
    fun freeNow(rooms: List<Room>, at: LocalTime): List<Pair<Room, LocalTime?>> =
        rooms.filter { it.isFree(at) }
            .map { it to it.freeUntil(at) }
            .sortedWith(compareByDescending<Pair<Room, LocalTime?>> { it.second ?: LocalTime.MAX }.thenBy { it.first.name })
}
