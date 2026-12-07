package com.lou.devinci.core

import java.text.Normalizer

/** Outils texte communs : comparaisons sans accents ni majuscules. */
object Text {
    private val diacritics = Regex("\\p{M}+")
    private val nonAlnum = Regex("[^a-z0-9]+")

    /** "Algèbre Linéaire" -> "algebre lineaire" */
    fun normalize(s: String): String =
        Normalizer.normalize(s, Normalizer.Form.NFD)
            .replace(diacritics, "")
            .lowercase()
            .replace(nonAlnum, " ")
            .trim()

    fun tokens(s: String): List<String> = normalize(s).split(' ').filter { it.isNotEmpty() }
}
