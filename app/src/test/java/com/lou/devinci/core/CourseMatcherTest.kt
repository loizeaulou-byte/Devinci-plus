package com.lou.devinci.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CourseMatcherTest {
    private val courses = listOf(
        MoodleCourse(1, "2627_ING1_Algèbre linéaire", "ALG"),
        MoodleCourse(2, "2627_ING1_Électricité générale", "ELEC"),
        MoodleCourse(3, "2627_ING1_Architecture des ordinateurs", "ARCHI"),
        MoodleCourse(4, "2627_ING1_Mécanique du point", "MECA"),
        MoodleCourse(5, "2627_ING1_Programmation C", "PROG"),
    )

    @Test fun trouveSansAccentsNiCasse() {
        assertEquals(1L, CourseMatcher.match("Algèbre", courses)?.id)
        assertEquals(2L, CourseMatcher.match("ELECTRICITE", courses)?.id)
        assertEquals(3L, CourseMatcher.match("Architecture des ordinateurs", courses)?.id)
        assertEquals(5L, CourseMatcher.match("Programmation", courses)?.id)
    }

    @Test fun rienSiAucunCoursNeCorrespond() {
        assertNull(CourseMatcher.match("Sport", courses))
        assertNull(CourseMatcher.match("", courses))
    }
}
