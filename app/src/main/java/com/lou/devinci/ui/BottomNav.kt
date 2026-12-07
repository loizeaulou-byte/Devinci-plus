package com.lou.devinci.ui

import android.app.Activity
import android.content.Intent
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.lou.devinci.R

/** Menu du bas commun aux 3 écrans principaux : Accueil · Emploi du temps · Salles. */
object BottomNav {
    private val screens = mapOf(
        R.id.nav_home to MainActivity::class.java,
        R.id.nav_calendar to CalendarActivity::class.java,
        R.id.nav_rooms to RoomsActivity::class.java,
    )

    fun setup(activity: Activity, selected: Int) {
        val nav = activity.findViewById<BottomNavigationView>(R.id.bottomNav)
        nav.selectedItemId = selected
        nav.setOnItemSelectedListener { item ->
            if (item.itemId != selected) {
                val target = screens[item.itemId] ?: return@setOnItemSelectedListener false
                activity.startActivity(Intent(activity, target).addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT))
                @Suppress("DEPRECATION")
                activity.overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out) // fondu entre les onglets
            }
            // false : l'onglet de CET écran reste allumé (sinon, en revenant, il montrait le mauvais onglet).
            item.itemId == selected
        }
    }
}
