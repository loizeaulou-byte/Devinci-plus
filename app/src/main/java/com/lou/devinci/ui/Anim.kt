package com.lou.devinci.ui

import android.animation.LayoutTransition
import android.annotation.SuppressLint
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator

/**
 * Petites animations communes, toutes dans le même esprit : courtes (≤ 300 ms), douces, sans rebond exagéré.
 */
object Anim {
    private val ease = DecelerateInterpolator(1.6f)

    /** Apparition en fondu. */
    fun fadeIn(v: View, duration: Long = 180) {
        v.alpha = 0f
        v.animate().alpha(1f).setDuration(duration).setInterpolator(ease).start()
    }

    /** Les cartes d'une liste arrivent l'une après l'autre : fondu + légère montée. */
    fun cascade(container: ViewGroup, startDelay: Long = 0) {
        for (i in 0 until container.childCount) {
            val c = container.getChildAt(i)
            c.alpha = 0f
            c.translationY = 24f * c.resources.displayMetrics.density
            c.animate().alpha(1f).translationY(0f)
                .setStartDelay(startDelay + i * 45L).setDuration(260).setInterpolator(ease).start()
        }
    }

    /** Ouverture / fermeture animée des sections (menu Moodle, listes qui changent). */
    fun smoothLayout(container: ViewGroup) {
        container.layoutTransition = LayoutTransition().apply {
            enableTransitionType(LayoutTransition.CHANGING)
            setDuration(200)
        }
    }

    /** Effet d'appui : la carte s'enfonce un peu puis revient (sans bloquer le clic). */
    @SuppressLint("ClickableViewAccessibility")
    fun pressable(v: View) {
        v.setOnTouchListener { view, e ->
            // Seulement sur les cartes cliquables : sinon on ne recevrait pas le « relâcher ».
            if (!view.isClickable) return@setOnTouchListener false
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> view.animate().scaleX(0.97f).scaleY(0.97f).setDuration(90).setInterpolator(ease).start()
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                    view.animate().scaleX(1f).scaleY(1f).setDuration(200).setInterpolator(OvershootInterpolator(1.5f)).start()
            }
            false
        }
    }

    /** Petit « pop » quand un état change (bouton d'appel validé, onglet choisi…). */
    fun pop(v: View) {
        v.scaleX = 0.9f; v.scaleY = 0.9f
        v.animate().scaleX(1f).scaleY(1f).setDuration(260).setInterpolator(OvershootInterpolator(2f)).start()
    }
}
