package com.lou.devinci.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalTime

/** Lignes recopiées de la page "Occupation des salles" du 7 décembre 2026. */
class RoomsTest {
    private val rows = listOf(
        "MTPL-111 (39) [39]\nMTPL - Salles de cours" to listOf("", "MESIMA110226\n08:15-09:45", "MESIMA110226\n08:15-09:45", "MESIMA110226\n10:00-11:30"),
        "MTPL-213 (39) [39]\nMTPL - Salles de cours" to listOf("MESISI110526\n17:00-18:30"),
        "MTPL-302 (33) [33]\nMTPL - Salles de cours" to listOf("RESA_LOGISTIQUE\n08:00-20:15"),
        "PARIS-L101 (40)" to listOf("XYZ 08:00-09:00"),
    )
    private val rooms = RoomParser.parse(rows)

    @Test fun lectureDesSallesDeMontpellier() {
        assertEquals(listOf("MTPL-111", "MTPL-213", "MTPL-302"), rooms.map { it.name })
        assertEquals(39, rooms[0].capacity)
        assertEquals(2, rooms[0].bookings.size) // doublon fusionné
        assertEquals(LocalTime.of(10, 0), rooms[0].bookings[1].start)
        assertTrue(rooms[2].bookings.single().isReservation)
    }

    @Test fun sallesLibresMaintenant() {
        val free = RoomParser.freeNow(rooms, LocalTime.of(9, 50))
        assertEquals(listOf("MTPL-213", "MTPL-111"), free.map { it.first.name })
        assertEquals(LocalTime.of(17, 0), free[0].second)
        assertEquals(LocalTime.of(10, 0), free[1].second)
        assertNull(RoomParser.freeNow(rooms, LocalTime.of(19, 0)).first { it.first.name == "MTPL-111" }.second)
    }

    @Test fun infobulleEnDoubleIgnoree() {
        val r = RoomParser.parse(listOf("MTPL-111 (39)" to listOf("MESIMA110226\n08:15-09:45", "Cours MESIMA110226 08:15-09:45")))
        assertEquals(1, r.single().bookings.size)
        assertEquals("MESIMA110226", r.single().bookings.single().label)
    }
}
