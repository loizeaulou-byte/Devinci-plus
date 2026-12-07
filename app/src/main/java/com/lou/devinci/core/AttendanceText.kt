package com.lou.devinci.core

/**
 * Lit le texte de la page de présence my.devinci.fr pour dire où en est l'appel.
 * Le HTML exact de l'école n'est pas documenté : on se fie à des mots-clés, et dans le doute on affiche la page.
 */
object AttendanceText {
    enum class State(val message: String) {
        VALIDATED("✓ Présence validée"),
        NOT_OPEN("L'appel n'est pas encore ouvert pour ce cours"),
        CLOSED("L'appel est clôturé pour ce cours"),
        UNKNOWN("Je n'ai pas pu lire la réponse de l'école : regarde la page ci-dessous"),
    }

    private val validated = listOf(
        Regex("presence (a |est |ete |bien )*(validee|enregistree|confirmee|prise en compte)"),
        Regex("vous etes (bien )?(marque |note )?present"),
        Regex("deja (valide|signe|enregistre)"),
        Regex("\\bpresent\\b.{0,20}\\bvalide"),
    )
    private val notOpen = listOf(Regex("pas (encore )?ouvert"), Regex("non ouvert"), Regex("appel (n a|n est) pas (encore )?(commence|debute|lance)"))
    private val closed = listOf(Regex("\\bcloture"), Regex("\\bferme\\b"), Regex("\\btermine\\b"), Regex("\\bexpire"))

    fun classify(pageText: String): State {
        val t = Text.normalize(pageText)
        return when {
            validated.any { it.containsMatchIn(t) } -> State.VALIDATED
            notOpen.any { it.containsMatchIn(t) } -> State.NOT_OPEN
            closed.any { it.containsMatchIn(t) } -> State.CLOSED
            else -> State.UNKNOWN
        }
    }
}
