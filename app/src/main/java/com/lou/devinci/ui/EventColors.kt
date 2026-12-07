package com.lou.devinci.ui

import com.lou.devinci.R
import com.lou.devinci.core.CourseEvent

/** Couleur d'accent d'un cours, commune à la grille semaine, au mois et à la légende. */
object EventColors {
    fun of(e: CourseEvent): Int = when {
        e.isExam -> R.color.course_exam_edge
        e.isRemote -> R.color.zoom
        e.type.equals("SP", true) -> R.color.course_sport_edge
        e.type.equals("TP", true) -> R.color.course_tp_edge
        else -> R.color.course_green_edge
    }

    // Pas de `const` : les identifiants R ne sont pas des constantes (AGP 8), ce qui faisait planter la grille.
    val STUDY: Int get() = R.color.study

    /** (libellé, couleur) pour la légende de l'emploi du temps. */
    val legend = listOf(
        "Cours / TD" to R.color.course_green_edge, "TP" to R.color.course_tp_edge, "Zoom" to R.color.zoom,
        "Examen" to R.color.course_exam_edge, "Sport" to R.color.course_sport_edge, "Travail" to R.color.study,
    )
}
