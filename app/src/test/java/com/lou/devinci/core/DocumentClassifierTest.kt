package com.lou.devinci.core

import com.lou.devinci.core.DocumentCategory.COMPLEMENTS
import com.lou.devinci.core.DocumentCategory.COURS
import com.lou.devinci.core.DocumentCategory.EXAMENS
import com.lou.devinci.core.DocumentCategory.TD
import org.junit.Assert.assertEquals
import org.junit.Test

class DocumentClassifierTest {
    private fun c(name: String, section: String = "", mod: String = "resource") =
        DocumentClassifier.classify(name, section, mod)

    @Test fun cours() {
        assertEquals(COURS, c("CM3 - Espaces vectoriels"))
        assertEquals(COURS, c("Chapitre 2 : Applications linéaires"))
        assertEquals(COURS, c("Slides CMO semaine 4"))
        assertEquals(COURS, c("Polycopié complet"))
    }

    @Test fun tdEtExercices() {
        assertEquals(TD, c("TD1 - Circuits RC"))
        assertEquals(TD, c("Feuille d'exercices n°3"))
        assertEquals(TD, c("TP2 Python"))
        assertEquals(TD, c("Rendu projet", mod = "assign"))
    }

    @Test fun examensEtCorriges() {
        assertEquals(EXAMENS, c("Partiel 2025"))
        assertEquals(EXAMENS, c("Corrigé du TD 3"))
        assertEquals(EXAMENS, c("Annales DS"))
        assertEquals(EXAMENS, c("Examen final - sujet"))
        assertEquals(EXAMENS, c("QCM", section = "Évaluations", mod = "resource"))
    }

    @Test fun complementsEtSection() {
        assertEquals(COMPLEMENTS, c("Bibliographie"))
        assertEquals(COMPLEMENTS, c("Forum des annonces", mod = "forum"))
        assertEquals(TD, c("Semaine 2.pdf", section = "Travaux dirigés"))
    }
}
