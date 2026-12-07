package com.lou.devinci.core

/** Les 4 onglets demandés pour ranger Moodle. */
enum class DocumentCategory(val label: String) {
    COURS("Cours / CMO"),
    TD("TD / Exercices"),
    EXAMENS("Examens & corrigés"),
    COMPLEMENTS("Compléments"),
}

/**
 * Range un élément Moodle d'après son nom, puis le nom de sa section si le nom seul ne suffit pas.
 * Ordre des règles : examens d'abord (un "Corrigé du TD 3" va dans Examens & corrigés, comme demandé),
 * puis TD/exercices, puis cours. Tout le reste va dans Compléments.
 */
object DocumentClassifier {

    private val examRules = listOf(
        Regex("\\bpartiels?\\b"), Regex("\\bexam(en)?s?\\b"), Regex("\\bds\\d*\\b"),
        Regex("\\bdevoirs? surveilles?\\b"), Regex("\\bcontroles?\\b"), Regex("\\bcorrig"),
        Regex("\\bcorrections?\\b"), Regex("\\bsolutions?\\b"), Regex("\\bannales?\\b"),
        Regex("\\brattrapages?\\b"), Regex("\\bevaluations?\\b"), Regex("\\binterros?\\b"),
        Regex("\\bmidterms?\\b"), Regex("\\bcc\\d*\\b"),
    )
    private val tdRules = listOf(
        Regex("\\btds?\\d*\\b"), Regex("\\btps?\\d*\\b"), Regex("\\bexercices?\\b"), Regex("\\bexos?\\d*\\b"),
        Regex("\\btravaux (diriges|pratiques)\\b"), Regex("\\bfeuilles?\\b"), Regex("\\bentrainements?\\b"),
        Regex("\\bquiz+\\b"), Regex("\\bproblemes?\\b"),
        Regex("\\blabs?\\b"), Regex("\\bworksheets?\\b"), Regex("\\bexercises?\\b"),
    )
    private val coursRules = listOf(
        Regex("\\bcmo?s?\\d*\\b"), Regex("\\bcours\\b"), Regex("\\bchap(itre)?s?\\d*\\b"), Regex("\\bslides?\\b"),
        Regex("\\bdiapos?(itives?)?\\b"), Regex("\\bpoly(copie)?s?\\b"), Regex("\\bsupports?\\b"),
        Regex("\\btransparents?\\b"), Regex("\\bamphis?\\b"), Regex("\\blessons?\\b"),
        Regex("\\bnotes de cours\\b"), Regex("\\benregistrements?\\b"),
    )

    /** Types de modules Moodle qui sont presque toujours des exercices ou des évaluations. */
    private val tdModules = setOf("quiz", "assign", "workshop", "lesson", "h5pactivity")

    fun classify(name: String, sectionName: String = "", moduleType: String = ""): DocumentCategory {
        byName(Text.normalize(name))?.let { return it }
        if (moduleType in tdModules) return DocumentCategory.TD
        byName(Text.normalize(sectionName))?.let { return it }
        return DocumentCategory.COMPLEMENTS
    }

    private fun byName(n: String): DocumentCategory? = when {
        n.isEmpty() -> null
        examRules.any { it.containsMatchIn(n) } -> DocumentCategory.EXAMENS
        tdRules.any { it.containsMatchIn(n) } -> DocumentCategory.TD
        coursRules.any { it.containsMatchIn(n) } -> DocumentCategory.COURS
        else -> null
    }
}
