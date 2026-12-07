package com.lou.devinci.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import com.google.android.material.button.MaterialButton
import com.lou.devinci.R
import com.lou.devinci.core.AnnouncementScanner
import com.lou.devinci.core.Assessment
import com.lou.devinci.core.CourseEvent
import com.lou.devinci.core.MoodleCourse
import com.lou.devinci.core.Schedule
import com.lou.devinci.core.StudyEdits
import com.lou.devinci.core.StudyPlanner
import com.lou.devinci.data.AppLinks
import com.lou.devinci.data.CalendarRepository
import com.lou.devinci.data.MoodleAnnouncement
import com.lou.devinci.data.MoodleRepository
import com.lou.devinci.data.Prefs
import com.lou.devinci.notify.CourseReminders
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Accueil : cours en cours + suivants (Zoom, module Moodle, appel), travail prévu, raccourcis, modules. */
class MainActivity : AppCompatActivity() {
    private lateinit var prefs: Prefs
    private lateinit var calendar: CalendarRepository
    private lateinit var moodle: MoodleRepository
    private lateinit var cards: CourseCards

    private var events: List<CourseEvent> = emptyList()
    private var courses: List<MoodleCourse> = emptyList()
    private var announcements: List<MoodleAnnouncement> = emptyList()
    private val messages = mutableListOf<String>()
    private var coursesOpen = false
    private var firstRender = true
    private var allSlots: List<com.lou.devinci.core.StudySlot> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        prefs = Prefs(this)
        calendar = CalendarRepository(this, prefs)
        moodle = MoodleRepository(this, prefs)
        cards = CourseCards(this, prefs, moodle, { courses }, { render() }, { events to allSlots })
        applySystemBarPadding(findViewById(R.id.root))
        BottomNav.setup(this, R.id.nav_home)

        findViewById<View>(R.id.settingsButton).setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }
        findViewById<View>(R.id.openMail).setOnClickListener { AppLinks.open(this, AppLinks.OUTLOOK) }
        findViewById<View>(R.id.openTeams).setOnClickListener { AppLinks.open(this, AppLinks.TEAMS) }
        findViewById<View>(R.id.openEngage).setOnClickListener { AppLinks.open(this, AppLinks.VIVA_ENGAGE) }
        findViewById<View>(R.id.openMyDevinci).setOnClickListener { AppLinks.open(this, AppLinks.MY_DEVINCI) }
        findViewById<SwipeRefreshLayout>(R.id.swipe).setOnRefreshListener { refresh() }
        Anim.smoothLayout(findViewById(R.id.content)) // ouverture du menu Moodle, sections qui changent

        // Android 13+ : autorisation d'afficher les rappels de cours.
        if (Build.VERSION.SDK_INT >= 33 && prefs.remindersEnabled &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        showLastCrash()
    }

    /** Après un plantage : montre le détail une fois, avec un bouton pour le copier et me l'envoyer. */
    private fun showLastCrash() {
        val file = com.lou.devinci.DevinciApp.crashFile(this)
        if (!file.exists()) return
        val text = runCatching { file.readText() }.getOrDefault("")
        file.delete()
        if (text.isBlank()) return
        com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
            .setTitle("L'appli a planté la dernière fois")
            .setMessage(text.lines().take(12).joinToString("\n"))
            .setPositiveButton("Copier le détail") { _, _ ->
                val clip = getSystemService(android.content.ClipboardManager::class.java)
                clip.setPrimaryClip(android.content.ClipData.newPlainText("Plantage Devinci+", text))
                android.widget.Toast.makeText(this, "Copié : colle-le dans la conversation", android.widget.Toast.LENGTH_LONG).show()
            }
            .setNegativeButton("Fermer", null)
            .show()
    }

    private val askNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onResume() {
        super.onResume()
        // Affichage immédiat depuis la copie locale, puis mise à jour en ligne (EDT + Moodle) à chaque ouverture.
        lifecycleScope.launch {
            withContext(Dispatchers.IO) {
                events = calendar.cached(); courses = moodle.cachedCourses(); announcements = moodle.cachedAnnouncements()
            }
            render()
            refresh()
        }
    }

    private fun refresh() {
        val swipe = findViewById<SwipeRefreshLayout>(R.id.swipe)
        swipe.isRefreshing = true
        messages.clear()
        lifecycleScope.launch {
            withContext(Dispatchers.IO) {
                if (prefs.icsUrl.isBlank()) messages += "Ajoute le lien de ton EDT (ical.devinci.me) dans les réglages."
                else runCatching { events = calendar.refresh() }
                    .onFailure { messages += "EDT non mis à jour (${it.message}). Affichage de la dernière copie." }

                if (!moodle.isConnected) messages += "Connecte-toi à Moodle dans les réglages pour voir tes modules."
                else runCatching {
                    courses = moodle.refreshCourses()
                    announcements = moodle.refreshAnnouncements(courses)
                }.onFailure { messages += "Moodle non mis à jour (${it.message})." }
            }
            swipe.isRefreshing = false
            withContext(Dispatchers.IO) { CourseReminders.schedule(this@MainActivity) }
            render()
        }
    }

    private fun render() {
        val name = prefs.firstName
        findViewById<TextView>(R.id.greeting).text = if (name.isBlank()) "Bonjour" else "Bonjour $name"

        val status = findViewById<TextView>(R.id.status)
        status.text = messages.joinToString("\n")
        status.visibility = if (messages.isEmpty()) View.GONE else View.VISIBLE

        val now = ZonedDateTime.now(ZoneId.of("Europe/Paris"))
        val agenda = Schedule.agenda(events, now)
        val currentBox = findViewById<LinearLayout>(R.id.currentContainer)
        currentBox.removeAllViews()
        if (agenda.current != null) currentBox.addView(cards.courseCard(agenda.current, current = true))
        else currentBox.addView(note("Pas de cours en ce moment."))

        val upcomingBox = findViewById<LinearLayout>(R.id.upcomingContainer)
        upcomingBox.removeAllViews()
        findViewById<TextView>(R.id.upcomingTitle).text = when (agenda.upcomingDay) {
            null -> "Prochains cours"
            now.toLocalDate() -> "Prochains cours · aujourd'hui"
            now.toLocalDate().plusDays(1) -> "Demain"
            else -> agenda.upcomingDay.format(java.time.format.DateTimeFormatter.ofPattern("EEEE d MMMM", java.util.Locale.FRENCH))
        }
        if (agenda.upcoming.isEmpty()) upcomingBox.addView(note("Aucun cours à venir dans l'EDT."))
        agenda.upcoming.forEach { upcomingBox.addView(cards.courseCard(it, current = false)) }

        // Créneaux de travail des 2 prochains soirs pour préparer les TD.
        val studyBox = findViewById<LinearLayout>(R.id.studyContainer)
        studyBox.removeAllViews()
        val assessments = Assessment.fromEvents(events) + prefs.manualAssessments
        allSlots = Planning.slots(events, assessments, prefs, now.toLocalDate(), days = 14)
        val limit = now.toLocalDate().plusDays(2).atStartOfDay(now.zone)
        val slots = allSlots.filter { it.end.isAfter(now) && it.start.isBefore(limit) }
        if (slots.isEmpty()) studyBox.addView(note("Rien de prévu pour les 2 prochains soirs."))
        slots.forEach { studyBox.addView(cards.studyCard(it, allAssessments = assessments)) }

        renderAnnouncements(now)

        // Menu déroulant, replié au lancement : un appui sur le titre l'ouvre ou le ferme.
        // Au premier affichage, les cartes arrivent l'une après l'autre.
        if (firstRender && events.isNotEmpty()) {
            firstRender = false
            Anim.cascade(findViewById(R.id.currentContainer))
            Anim.cascade(findViewById(R.id.upcomingContainer), 80)
            Anim.cascade(findViewById(R.id.studyContainer), 160)
        }

        val coursesBox = findViewById<LinearLayout>(R.id.coursesContainer)
        coursesBox.removeAllViews()
        coursesBox.visibility = if (coursesOpen) View.VISIBLE else View.GONE
        findViewById<TextView>(R.id.coursesTitle).apply {
            text = "Mes modules Moodle (${courses.size})  " + if (coursesOpen) "▾" else "▸"
            setOnClickListener { coursesOpen = !coursesOpen; render() }
        }
        if (courses.isEmpty()) coursesBox.addView(note("Aucun module pour l'instant."))
        courses.forEach { c ->
            val row = MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle)
            row.text = c.fullName
            row.isAllCaps = false
            row.textAlignment = View.TEXT_ALIGNMENT_VIEW_START
            row.setOnClickListener { cards.openCourse(c) }
            coursesBox.addView(row, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }
    }

    /** Annonces Moodle des 45 derniers jours qui parlent d'une épreuve, à ajouter (ou ignorer). */
    private fun renderAnnouncements(now: ZonedDateTime) {
        val box = findViewById<LinearLayout>(R.id.announcementsContainer)
        box.removeAllViews()
        val since = now.minusDays(45).toEpochSecond()
        val found = announcements
            .filter { it.posted >= since && !prefs.isAnnouncementHandled(it.id) }
            .mapNotNull { a ->
                val posted = Instant.ofEpochSecond(a.posted).atZone(now.zone).toLocalDate()
                AnnouncementScanner.scan(a.subject, a.message, posted)?.let { a to it }
            }
            .filter { (_, h) -> h.date == null || !h.date.isBefore(now.toLocalDate()) }
            .sortedByDescending { it.first.posted }
        findViewById<View>(R.id.announcementsTitle).visibility = if (found.isEmpty()) View.GONE else View.VISIBLE
        val dayFmt = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.FRENCH)
        for ((a, hint) in found) {
            val course = courses.firstOrNull { it.id == a.courseId }
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundResource(R.drawable.card_bg)
                setPadding(dp(16), dp(12), dp(16), dp(12))
            }
            card.addView(TextView(this).apply {
                text = "${hint.kind.label} ? · ${course?.fullName ?: "Moodle"}"
                setTextColor(getColor(R.color.warning)); textSize = 14f
            })
            card.addView(TextView(this).apply {
                text = a.subject; setTextColor(getColor(R.color.text_primary)); textSize = 16f
            })
            card.addView(TextView(this).apply {
                text = "« …${hint.excerpt}… »\n" + (hint.date?.let { "Date trouvée : " + it.format(dayFmt) } ?: "Pas de date trouvée dans l'annonce")
                setTextColor(getColor(R.color.text_secondary)); textSize = 13f
            })
            val buttons = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            if (hint.date != null) buttons.addView(MaterialButton(this).apply {
                text = "Ajouter comme épreuve"
                setOnClickListener {
                    // Titre et code de la matière tels qu'ils apparaissent dans l'EDT, pour relier révisions et module.
                    val event = events.firstOrNull { e -> course != null && moodle.courseFor(e, courses)?.id == course.id }
                    prefs.manualAssessments = prefs.manualAssessments + Assessment(
                        hint.date.atTime(8, 0).atZone(now.zone),
                        event?.title ?: course?.fullName ?: a.subject, event?.code, hint.kind,
                    )
                    prefs.setAnnouncementHandled(a.id)
                    render()
                }
            })
            buttons.addView(MaterialButton(this, null, android.R.attr.borderlessButtonStyle).apply {
                text = "Ignorer"
                setOnClickListener { prefs.setAnnouncementHandled(a.id); render() }
            })
            card.addView(buttons)
            box.addView(card, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(12) })
        }
    }

    private fun note(text: String) = TextView(this).apply {
        this.text = text
        setTextColor(getColor(R.color.text_secondary))
        setPadding(0, dp(8), 0, 0)
    }
}
