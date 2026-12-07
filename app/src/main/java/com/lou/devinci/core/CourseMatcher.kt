package com.lou.devinci.core

/** Un cours Moodle tel que renvoyé par core_enrol_get_users_courses. */
/** [idNumber] = "numéro d'identification" du cours, souvent le code du module (ex. MESISI110326). */
data class MoodleCourse(val id: Long, val fullName: String, val shortName: String, val idNumber: String = "")

/**
 * Retrouve le cours Moodle qui correspond à un créneau de l'EDT ("Algèbre" -> "2627_ING1_Algèbre linéaire").
 * Score = part des mots du titre EDT retrouvés (début de mot) dans le nom Moodle. En dessous de 0,5 : pas de lien,
 * et tu pourras choisir le cours à la main.
 */
object CourseMatcher {
    private val stopWords = setOf("de", "des", "du", "la", "le", "les", "et", "en", "a", "l", "d", "pour", "aux", "au")

    fun match(eventTitle: String, courses: List<MoodleCourse>, code: String? = null): MoodleCourse? {
        // 1) Le code du module EDT ("MESIMA110226") s'il apparaît dans le nom ou le nom court Moodle.
        if (code != null) {
            courses.firstOrNull {
                it.idNumber.contains(code, true) || it.shortName.contains(code, true) || it.fullName.contains(code, true)
            }?.let { return it }
        }
        // 2) Sinon, les mots du titre.
        val wanted = Text.tokens(eventTitle).filter { it !in stopWords && it.length >= 2 }
        if (wanted.isEmpty()) return null
        return courses
            .map { it to score(wanted, Text.tokens(it.fullName + " " + it.shortName)) }
            .filter { it.second >= 0.5 }
            .maxWithOrNull(compareBy<Pair<MoodleCourse, Double>> { it.second }.thenBy { -it.first.fullName.length })
            ?.first
    }

    private fun score(wanted: List<String>, have: List<String>): Double {
        val hits = wanted.count { w -> have.any { h -> h.startsWith(w) || (w.length >= 5 && w.startsWith(h) && h.length >= 4) } }
        return hits.toDouble() / wanted.size
    }
}
