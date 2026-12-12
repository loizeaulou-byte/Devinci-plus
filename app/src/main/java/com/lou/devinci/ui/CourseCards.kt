package com.lou.devinci.ui

import android.content.Intent
import android.view.LayoutInflater
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.google.android.material.button.MaterialButton
import com.lou.devinci.R
import com.lou.devinci.core.Assessment
import com.lou.devinci.core.AttendanceText
import com.lou.devinci.core.CourseEvent
import com.lou.devinci.core.MoodleCourse
import com.lou.devinci.core.StudySlot
import com.lou.devinci.data.AppLinks
import com.lou.devinci.data.MoodleRepository
import com.lou.devinci.data.Prefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Cartes "cours" et "créneau de travail", partagées par l'accueil et l'emploi du temps. */
class CourseCards(
    private val activity: AppCompatActivity,
    private val prefs: Prefs,
    private val moodle: MoodleRepository,
    private val courses: () -> List<MoodleCourse>,
    private val onChanged: () -> Unit,
    /** EDT et tous les créneaux de travail, pour proposer des créneaux libres quand on en déplace un. */
    private val planning: () -> Pair<List<CourseEvent>, List<StudySlot>> = { emptyList<CourseEvent>() to emptyList() },
) {
    private val hour = DateTimeFormatter.ofPattern("HH:mm")
    private val day = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.FRENCH)

    fun courseCard(e: CourseEvent, current: Boolean, showDate: Boolean = true): View {
        val v = inflateCard(current)
        v.findViewById<TextView>(R.id.title).text = listOfNotNull(e.type?.let { "($it)" }, e.title).joinToString(" ")
        v.findViewById<TextView>(R.id.timeRange).text = timeText(e.start, e.end, showDate)
        v.findViewById<TextView>(R.id.where).text = e.location.ifBlank { "Salle non précisée" }
        v.findViewById<TextView>(R.id.teacher).apply {
            text = e.teacher ?: ""
            visibility = if (e.teacher == null) View.GONE else View.VISIBLE
        }

        val course = moodle.courseFor(e, courses())
        v.findViewById<MaterialButton>(R.id.zoomButton).apply {
            visibility = if (e.zoomUrl != null || (e.isRemote && course != null)) View.VISIBLE else View.GONE
            setOnClickListener { openZoom(e, course) }
        }
        bindModuleButton(v.findViewById(R.id.moduleButton), e, course)
        v.findViewById<MaterialButton>(R.id.attendanceButton).visibility = View.GONE
        if (current) bindAttendance(v.findViewById(R.id.attendanceBig), e)
        return v
    }

    /**
     * Créneau de travail : préparer un TD (bouton Module) ou réviser une épreuve
     * (boutons Module et "Quoi réviser", qui ouvre les cours et TD ajoutés depuis la dernière épreuve de la matière).
     */
    fun studyCard(s: StudySlot, showDate: Boolean = true, allAssessments: List<Assessment> = emptyList(), editable: Boolean = true): View {
        val v = inflateCard(false)
        // Appui sur le créneau : changer sa durée ou le déplacer sur un créneau libre.
        if (editable) v.setOnClickListener { editStudy(s, allAssessments) }
        v.setBackgroundResource(R.drawable.card_study_bg)
        v.findViewById<TextView>(R.id.title).apply {
            text = (if (s.isRevision) "★ " else "✎ ") + s.title
            setTextColor(activity.getColor(R.color.study))
        }
        v.findViewById<TextView>(R.id.timeRange).text = timeText(s.start, s.end, showDate)
        v.findViewById<TextView>(R.id.where).text = s.forEvent?.let { "Pour le TD du " + it.start.format(day) + " à " + it.start.format(hour) }
            ?: s.forAssessment?.let { "${it.kind.label} le " + it.date.format(day) }
        v.findViewById<TextView>(R.id.teacher).visibility = View.GONE
        v.findViewById<View>(R.id.attendanceButton).visibility = View.GONE

        val course = moodle.courseFor(s.subject, s.code, courses())
        val module = v.findViewById<MaterialButton>(R.id.moduleButton)
        val pseudo = s.forEvent ?: CourseEvent("", s.subject, null, s.start, s.end, "", null, null, "", s.code)
        bindModuleButton(module, pseudo, course)

        // Le bouton "Zoom" de la carte devient "Quoi réviser" pour une révision.
        v.findViewById<MaterialButton>(R.id.zoomButton).apply {
            val a = s.forAssessment
            visibility = if (a != null && course != null) View.VISIBLE else View.GONE
            text = "Quoi réviser"
            setOnClickListener {
                val previous = allAssessments
                    .filter { it.subjectKey == a!!.subjectKey && it.date.isBefore(a.date) && it.kind != Assessment.Kind.COLLE }
                    .maxOfOrNull { it.date }
                activity.startActivity(
                    Intent(activity, CourseActivity::class.java)
                        .putExtra(CourseActivity.EXTRA_ID, course!!.id)
                        .putExtra(CourseActivity.EXTRA_NAME, course.fullName)
                        .putExtra(CourseActivity.EXTRA_REVISION_SINCE, previous?.toEpochSecond() ?: 0L),
                )
            }
        }
        return v
    }

    fun editStudy(s: StudySlot, allAssessments: List<Assessment> = emptyList()) {
        val (events, slots) = planning()
        val assessments = allAssessments.ifEmpty { Assessment.fromEvents(events) + prefs.manualAssessments }
        StudySlotEditor.show(activity, prefs, s, studyCard(s, allAssessments = allAssessments, editable = false), events, slots, assessments, onChanged)
    }

    /** Gros bouton d'état de l'appel, comme dans myDevinci. Un appui lance la validation sur la page de l'école. */
    private fun bindAttendance(b: MaterialButton, e: CourseEvent) {
        val state = prefs.attendanceState(e.uid)?.let { runCatching { AttendanceText.State.valueOf(it) }.getOrNull() }
        val (label, bg, fg) = when (state) {
            AttendanceText.State.VALIDATED -> Triple("VALIDÉ ✓", R.color.attendance_ok, R.color.bg)
            AttendanceText.State.CLOSED -> Triple("CLÔTURÉ", R.color.attendance_closed, R.color.bg)
            AttendanceText.State.NOT_OPEN -> Triple("PAS ENCORE OUVERT · RÉESSAYER", R.color.attendance_wait, R.color.text_primary)
            else -> Triple("VALIDER L'APPEL", R.color.accent, R.color.bg)
        }
        b.visibility = View.VISIBLE
        b.text = label
        b.backgroundTintList = android.content.res.ColorStateList.valueOf(activity.getColor(bg))
        b.setTextColor(activity.getColor(fg))
        b.isEnabled = true
        b.setOnClickListener {
            // Tout se passe en arrière-plan : le bouton passe à VALIDÉ / CLÔTURÉ sans ouvrir de site.
            b.isEnabled = false
            b.text = "VALIDATION…"
            b.backgroundTintList = android.content.res.ColorStateList.valueOf(activity.getColor(R.color.attendance_wait))
            b.setTextColor(activity.getColor(R.color.text_primary))
            AttendanceRunner(activity, e) { outcome ->
                if (activity.isFinishing || activity.isDestroyed) return@AttendanceRunner
                when (outcome) {
                    is AttendanceRunner.Outcome.Result -> { bindAttendance(b, e); Anim.pop(b) }
                    is AttendanceRunner.Outcome.NeedsYou -> {
                        bindAttendance(b, e)
                        com.google.android.material.dialog.MaterialAlertDialogBuilder(activity)
                            .setTitle("Appel : action demandée par l'école")
                            .setMessage(outcome.reason)
                            .setPositiveButton("Ouvrir la page") { _, _ ->
                                activity.startActivity(
                                    if (outcome.clicked) Intent(activity, AttendanceActivity::class.java) // consultation seule, pas de 2e appui
                                    else AttendanceActivity.intentFor(activity, e),
                                )
                            }
                            .setNegativeButton("Annuler", null)
                            .show()
                    }
                }
            }.start()
        }
    }

    private fun inflateCard(current: Boolean): View {
        val v = LayoutInflater.from(activity).inflate(R.layout.item_course, null)
        Anim.pressable(v)
        if (current) v.setBackgroundResource(R.drawable.card_current_bg)
        v.layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            .apply { topMargin = activity.dp(12) }
        return v
    }

    private fun timeText(start: ZonedDateTime, end: ZonedDateTime, showDate: Boolean): String {
        val today = start.toLocalDate() == ZonedDateTime.now(start.zone).toLocalDate()
        val prefix = if (!showDate || today) "" else start.format(day).replaceFirstChar { it.uppercase() } + " · "
        return "$prefix${start.format(hour)} — ${end.format(hour)}"
    }

    fun bindModuleButton(b: MaterialButton, e: CourseEvent, course: MoodleCourse?) {
        b.text = if (course != null) "Module" else "Choisir le module"
        b.visibility = if (courses().isEmpty()) View.GONE else View.VISIBLE
        b.setOnClickListener { if (course != null) openCourse(course) else pickCourse(e) }
        b.setOnLongClickListener { pickCourse(e); true }
    }

    /** Lien Zoom de l'EDT, sinon celui trouvé dans le module Moodle (cas des CMo). */
    private fun openZoom(e: CourseEvent, course: MoodleCourse?) {
        e.zoomUrl?.let { AppLinks.openUrl(activity, it); return }
        if (course == null) return
        activity.lifecycleScope.launch {
            val link = withContext(Dispatchers.IO) { runCatching { moodle.findZoomLink(course.id) }.getOrNull() }
            if (link != null) AppLinks.openUrl(activity, link)
            else {
                Toast.makeText(activity, "Lien Zoom introuvable sur Moodle : j'ouvre myDevinci", Toast.LENGTH_LONG).show()
                AppLinks.open(activity, AppLinks.MY_DEVINCI)
            }
        }
    }

    /** Choix manuel du module quand le rapprochement automatique se trompe (appui long sur "Module"). */
    fun pickCourse(e: CourseEvent) {
        val list = courses()
        com.google.android.material.dialog.MaterialAlertDialogBuilder(activity)
            .setTitle("Module Moodle pour « ${e.title} »")
            .setItems(list.map { it.fullName }.toTypedArray()) { _, i ->
                prefs.setCourseOverride(e.title, list[i].id)
                onChanged()
            }
            .setNegativeButton("Annuler", null)
            .show()
    }

    fun openCourse(c: MoodleCourse) {
        activity.startActivity(
            Intent(activity, CourseActivity::class.java)
                .putExtra(CourseActivity.EXTRA_ID, c.id)
                .putExtra(CourseActivity.EXTRA_NAME, c.fullName),
        )
    }
}
