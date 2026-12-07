package com.lou.devinci.ui

import android.content.Context
import android.view.View
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

fun Context.dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

/** Évite que le contenu passe sous la barre d'état et la barre de navigation (Android 15+ plein écran). */
fun applySystemBarPadding(view: View) {
    val l = view.paddingLeft; val t = view.paddingTop; val r = view.paddingRight; val b = view.paddingBottom
    ViewCompat.setOnApplyWindowInsetsListener(view) { v, insets ->
        val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
        v.setPadding(l + bars.left, t + bars.top, r + bars.right, b + bars.bottom)
        insets
    }
}
