package com.lou.devinci.ui

import android.content.res.ColorStateList
import android.view.View
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton
import com.lou.devinci.R
import com.lou.devinci.core.CourseEvent
import com.lou.devinci.core.SlotEdit
import com.lou.devinci.core.StudyEdits
import com.lou.devinci.core.StudySlot
import com.lou.devinci.data.Prefs
import java.time.Duration
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Fenêtre d'un créneau de travail : choisir la durée, puis un des créneaux libres proposés
 * (ou garder l'heure avec la nouvelle durée). Ton choix est gardé même quand le planning est recalculé.
 */
object StudySlotEditor {
    private val durations = listOf(30, 45, 60, 90, 120, 180)
    private val dayFmt = DateTimeFormatter.ofPattern("EEEE d", Locale.FRENCH)
    private val hm = DateTimeFormatter.ofPattern("HH:mm")

    fun show(
        activity: AppCompatActivity,
        prefs: Prefs,
        slot: StudySlot,
        header: View?,
        events: List<CourseEvent>,
        allSlots: List<StudySlot>,
        assessments: List<com.lou.devinci.core.Assessment>,
        onChanged: () -> Unit,
    ) {
        val key = StudyEdits.key(slot)
        var minutes = Duration.between(slot.start, slot.end).toMinutes().toInt()
        val box = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL; setPadding(activity.dp(12), 0, activity.dp(12), activity.dp(8)) }
        header?.let { box.addView(it) }

        lateinit var dialog: AlertDialog
        val durationRow = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
        val suggestionsBox = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }

        fun save(start: ZonedDateTime) {
            prefs.setStudyEdit(key, SlotEdit(start, minutes))
            dialog.dismiss()
            onChanged()
        }

        fun renderSuggestions() {
            suggestionsBox.removeAllViews()
            val now = ZonedDateTime.now(ZoneId.of("Europe/Paris"))
            val list = StudyEdits.suggestions(slot, minutes, events, allSlots, now)
            if (list.isEmpty()) suggestionsBox.addView(label(activity, "Pas de créneau libre de cette durée avant l'échéance.", R.color.text_secondary))
            list.forEach { t ->
                suggestionsBox.addView(MaterialButton(activity, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
                    isAllCaps = false
                    text = "${t.format(dayFmt).replaceFirstChar { it.uppercase() }} · ${t.format(hm)} – ${t.plusMinutes(minutes.toLong()).format(hm)}"
                    setOnClickListener { save(t) }
                })
            }
        }

        fun renderDurations() {
            durationRow.removeAllViews()
            durations.forEach { m ->
                val selected = m == minutes
                durationRow.addView(MaterialButton(activity).apply {
                    isAllCaps = false
                    text = if (m < 60) "$m min" else if (m % 60 == 0) "${m / 60} h" else "${m / 60} h ${m % 60}"
                    backgroundTintList = ColorStateList.valueOf(activity.getColor(if (selected) R.color.study else R.color.card))
                    setTextColor(activity.getColor(if (selected) R.color.bg else R.color.text_primary))
                    layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginEnd = activity.dp(6) }
                    setOnClickListener { minutes = m; renderDurations(); renderSuggestions() }
                })
            }
        }

        box.addView(section(activity, "Durée"))
        box.addView(HorizontalScrollView(activity).apply { isHorizontalScrollBarEnabled = false; addView(durationRow) })
        box.addView(MaterialButton(activity, null, android.R.attr.borderlessButtonStyle).apply {
            isAllCaps = false
            text = "Garder ${slot.start.format(hm)} avec cette durée"
            setTextColor(activity.getColor(R.color.study))
            setOnClickListener { save(slot.start) }
        })
        box.addView(section(activity, "Déplacer sur un créneau libre"))
        box.addView(suggestionsBox)
        // Remplacer : même heure et même durée, autre matière ou nom libre (ex. « Colles » au lieu d'Électricité).
        box.addView(MaterialButton(activity, null, android.R.attr.borderlessButtonStyle).apply {
            isAllCaps = false
            text = "Remplacer par une autre matière…"
            setTextColor(activity.getColor(R.color.accent))
            setOnClickListener {
                dialog.dismiss()
                OwnSessionDialog.show(activity, prefs, slot.start, assessments, minutes, replacing = slot, onAdded = onChanged)
            }
        })
        box.addView(MaterialButton(activity, null, android.R.attr.borderlessButtonStyle).apply {
            isAllCaps = false
            text = "Supprimer cette séance"
            setTextColor(activity.getColor(R.color.attendance_closed))
            setOnClickListener {
                OwnSessionDialog.remove(prefs, slot)
                dialog.dismiss(); onChanged()
            }
        })
        if (key in prefs.studyEdits && !slot.isOwn) box.addView(MaterialButton(activity, null, android.R.attr.borderlessButtonStyle).apply {
            isAllCaps = false
            text = "Remettre l'horaire proposé par l'appli"
            setTextColor(activity.getColor(R.color.text_secondary))
            setOnClickListener { prefs.setStudyEdit(key, null); dialog.dismiss(); onChanged() }
        })
        box.addView(label(activity, "Astuce : dans la vue Semaine, touche une séance pour la sélectionner puis tire ses ronds violets (haut ou bas) pour changer la durée ; appui long pour la déplacer.", R.color.text_secondary))
        renderDurations()
        renderSuggestions()

        dialog = com.google.android.material.dialog.MaterialAlertDialogBuilder(activity)
            .setTitle(slot.title)
            .setView(ScrollView(activity).apply { addView(box) })
            .setPositiveButton("Fermer", null)
            .show()
    }

    private fun section(a: AppCompatActivity, text: String) = TextView(a).apply {
        this.text = text
        isAllCaps = true
        textSize = 12f
        letterSpacing = 0.08f
        setTextColor(a.getColor(R.color.text_secondary))
        setPadding(0, a.dp(14), 0, a.dp(6))
    }

    private fun label(a: AppCompatActivity, text: String, color: Int) = TextView(a).apply {
        this.text = text
        textSize = 12f
        setTextColor(a.getColor(color))
        setPadding(0, a.dp(10), 0, 0)
    }
}
