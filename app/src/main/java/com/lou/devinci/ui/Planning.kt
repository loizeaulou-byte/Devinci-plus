package com.lou.devinci.ui

import com.lou.devinci.core.Assessment
import com.lou.devinci.core.CourseEvent
import com.lou.devinci.core.StudyEdits
import com.lou.devinci.core.StudyPlanner
import com.lou.devinci.core.StudySlot
import com.lou.devinci.data.Prefs
import java.time.LocalDate

/** Créneaux de travail affichés : ceux proposés par l'appli + tes séances, avec tes déplacements appliqués. */
object Planning {
    fun slots(events: List<CourseEvent>, assessments: List<Assessment>, prefs: Prefs, today: LocalDate, days: Int): List<StudySlot> {
        val removed = prefs.removedSlots
        val planned = runCatching { StudyPlanner().plan(events, today, days = days, assessments = assessments) }.getOrDefault(emptyList())
            .filterNot { StudyEdits.key(it) in removed }
        val own = prefs.ownSessions.map { it.toSlot() }
        return StudyEdits.apply(planned + own, prefs.studyEdits)
    }
}
