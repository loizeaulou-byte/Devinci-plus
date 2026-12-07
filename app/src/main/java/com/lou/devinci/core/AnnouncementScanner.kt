package com.lou.devinci.core

import java.time.DateTimeException
import java.time.LocalDate

/** Une annonce Moodle qui semble parler d'une épreuve. */
data class AssessmentHint(
    val kind: Assessment.Kind,
    /** Date trouvée dans le texte (null si aucune) : à confirmer par toi avant d'ajouter des révisions. */
    val date: LocalDate?,
    /** Extrait du texte autour du mot-clé. */
    val excerpt: String,
)

/**
 * Repère dans une annonce les mots "CC", "contrôle", "partiel", "interro", "colle", "DS", "examen"…
 * et la première date écrite après le mot-clé ("15/12", "15/12/2026", "mardi 15 décembre", "15 déc.").
 * Les dates sans année prennent la prochaine occurrence après la date de l'annonce.
 */
object AnnouncementScanner {

    private val keywords = listOf(
        Regex("\\bcc\\s?\\d*\\b") to Assessment.Kind.CC,
        Regex("\\bcontroles? continus?\\b") to Assessment.Kind.CC,
        Regex("\\bcontroles?\\b") to Assessment.Kind.CC,
        Regex("\\binterros?(gations?)?\\b") to Assessment.Kind.CC,
        Regex("\\bds\\s?\\d*\\b") to Assessment.Kind.CC,
        Regex("\\bquiz(z)? notes?\\b") to Assessment.Kind.CC,
        Regex("\\bcolles?\\b") to Assessment.Kind.COLLE,
        Regex("\\bpartiels?\\b") to Assessment.Kind.EXAM,
        Regex("\\bexamens?\\b") to Assessment.Kind.EXAM,
    )

    private val months = mapOf(
        "janv" to 1, "janvier" to 1, "fevr" to 2, "fev" to 2, "fevrier" to 2, "mars" to 3, "avr" to 4, "avril" to 4,
        "mai" to 5, "juin" to 6, "juil" to 7, "juillet" to 7, "aout" to 8, "sept" to 9, "sep" to 9, "septembre" to 9,
        "oct" to 10, "octobre" to 10, "nov" to 11, "novembre" to 11, "dec" to 12, "decembre" to 12,
    )
    private val numeric = Regex("\\b(\\d{1,2})\\s?/\\s?(\\d{1,2})(?:\\s?/\\s?(\\d{2,4}))?\\b")
    private val written = Regex("\\b(\\d{1,2})(?:er)?\\s+(" + months.keys.sortedByDescending { it.length }.joinToString("|") + ")\\b(?:\\s+(\\d{4}))?")
    private val tags = Regex("<[^>]+>")

    fun scan(subject: String, htmlMessage: String, posted: LocalDate): AssessmentHint? {
        val raw = (subject + " . " + htmlMessage.replace(tags, " ")).replace("&nbsp;", " ")
        val text = Text.normalize(raw) // minuscules sans accents, ponctuation -> espaces (les "/" disparaissent)
        val plain = raw.lowercase()
        val hit = keywords.mapNotNull { (re, kind) -> re.find(text)?.let { it to kind } }.minByOrNull { it.first.range.first }
            ?: return null
        val kind = hit.second
        val date = findDate(plain, posted) ?: findDate(text, posted)
        val words = text.split(' ')
        val idx = text.substring(0, hit.first.range.first).count { it == ' ' }
        val excerpt = words.subList((idx - 6).coerceAtLeast(0), (idx + 14).coerceAtMost(words.size)).joinToString(" ")
        return AssessmentHint(kind, date, excerpt)
    }

    private fun findDate(s: String, posted: LocalDate): LocalDate? {
        val n = numeric.find(s)
        val w = written.find(Text.normalize(s))
        val candidate = listOfNotNull(
            n?.let { Triple(it.range.first, it.groupValues[1].toInt(), it.groupValues[2].toInt()) to it.groupValues[3] },
            w?.let { Triple(it.range.first, it.groupValues[1].toInt(), months.getValue(it.groupValues[2])) to it.groupValues[3] },
        ).minByOrNull { it.first.first } ?: return null
        val (_, day, month) = candidate.first
        val yearText = candidate.second
        return try {
            if (yearText.isNotEmpty()) {
                val y = yearText.toInt().let { if (it < 100) 2000 + it else it }
                LocalDate.of(y, month, day)
            } else {
                val thisYear = LocalDate.of(posted.year, month, day)
                if (thisYear.isBefore(posted)) thisYear.plusYears(1) else thisYear
            }
        } catch (e: DateTimeException) {
            null
        }
    }
}
