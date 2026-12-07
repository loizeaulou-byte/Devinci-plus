package com.lou.devinci.core

import com.lou.devinci.core.AttendanceText.State
import org.junit.Assert.assertEquals
import org.junit.Test

class AttendanceTextTest {
    @Test fun lectureDesEtats() {
        assertEquals(State.VALIDATED, AttendanceText.classify("Algèbre 08:15 - Votre présence a été validée !"))
        assertEquals(State.VALIDATED, AttendanceText.classify("Vous êtes marqué présent"))
        assertEquals(State.NOT_OPEN, AttendanceText.classify("L'appel n'est pas encore ouvert"))
        assertEquals(State.CLOSED, AttendanceText.classify("Algèbre — CLÔTURÉ"))
        assertEquals(State.UNKNOWN, AttendanceText.classify("Algèbre MTPL-111"))
    }
}
