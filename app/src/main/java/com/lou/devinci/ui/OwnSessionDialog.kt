package com.lou.devinci.ui

import android.content.res.ColorStateList
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.lou.devinci.R
import com.lou.devinci.core.Assessment
import com.lou.devinci.core.OwnSession
import com.lou.devinci.data.Prefs
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID

/**
 * « + » de l'emploi du temps : ta séance de révision sur l'heure choisie.
 * Matières proposées : seulement celles qui ont une épreuve à venir (examen, CC, colle), la plus proche d'abord.
 */
object OwnSessionDialog {
    private val durations = listOf(30, 45, 60, 90, 120, 180)
    private val dayFmt = DateTimeFormatter.ofPattern("EEEE d MMMM · HH:mm", Locale.FRENCH)
    private val dateFmt = DateTimeFormatter.ofPattern("d MMM", Locale.FRENCH)

    fun show(activity: AppCompatActivity, prefs: Prefs, start: ZonedDateTime, assessments: List<Assessment>, onAdded: () -> Unit) {
        val subjects = OwnSession.subjects(assessments, ZonedDateTime.now(ZoneId.of("Europe/Paris")))
        if (subjects.isEmpty()) {
            MaterialAlertDialogBuilder(activity)
                .setTitle("Nouvelle séance de révision")
                .setMessage("Je ne trouve aucun examen, CC ou colle à venir dans ton emploi du temps.")
                .setPositiveButton("Fermer", null)
                .show()
            return
        }
        var subject: Assessment = subjects.first()
        var minutes = 60
        val box = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL; setPadding(activity.dp(24), activity.dp(4), activity.dp(24), 0) }
        box.addView(TextView(activity).apply {
            text = start.format(dayFmt).replaceFirstChar { it.uppercase() }
            textSize = 16f
            setTextColor(activity.getColor(R.color.text_primary))
        })

        val subjectBox = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        val durationRow = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }

        fun pill(text: String, selected: Boolean, onClick: () -> Unit) = MaterialButton(activity).apply {
            this.text = text
            isAllCaps = false
            cornerRadius = activity.dp(20)
            backgroundTintList = ColorStateList.valueOf(activity.getColor(if (selected) R.color.accent else R.color.accent_soft))
            setTextColor(activity.getColor(if (selected) R.color.bg else R.color.text_primary))
            setOnClickListener { onClick() }
        }

        fun renderSubjects() {
            subjectBox.removeAllViews()
            subjects.forEach { a ->
                subjectBox.addView(pill("${a.title} · ${a.kind.label} le ${a.date.format(dateFmt)}", a == subject) {
                    subject = a; renderSubjects()
                }.apply { textAlignment = android.view.View.TEXT_ALIGNMENT_VIEW_START })
            }
        }

        fun renderDurations() {
            durationRow.removeAllViews()
            durations.forEach { m ->
                durationRow.addView(pill(if (m < 60) "$m min" else if (m % 60 == 0) "${m / 60} h" else "${m / 60} h ${m % 60}", m == minutes) {
                    minutes = m; renderDurations()
                }.apply {
                    layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginEnd = activity.dp(6) }
                })
            }
        }

        box.addView(section(activity, "Matière (épreuves à venir)"))
        box.addView(subjectBox)
        box.addView(section(activity, "Durée"))
        box.addView(HorizontalScrollView(activity).apply { isHorizontalScrollBarEnabled = false; addView(durationRow) })
        renderSubjects()
        renderDurations()

        MaterialAlertDialogBuilder(activity)
            .setTitle("Nouvelle séance de révision")
            .setView(ScrollView(activity).apply { addView(box) })
            .setPositiveButton("Ajouter") { _, _ ->
                prefs.ownSessions = prefs.ownSessions + OwnSession(UUID.randomUUID().toString().take(8), start, minutes, subject)
                onAdded()
            }
            .setNegativeButton("Annuler", null)
            .show()
    }

    private fun section(a: AppCompatActivity, text: String) = TextView(a).apply {
        this.text = text
        isAllCaps = true
        textSize = 12f
        letterSpacing = 0.08f
        setTextColor(a.getColor(R.color.text_secondary))
        setPadding(0, a.dp(16), 0, a.dp(6))
    }
}
