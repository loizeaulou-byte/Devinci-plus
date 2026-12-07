package com.lou.devinci.ui

import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.google.android.material.button.MaterialButtonToggleGroup
import com.lou.devinci.R
import com.lou.devinci.core.Assessment
import com.lou.devinci.core.CourseEvent
import com.lou.devinci.core.MoodleCourse
import com.lou.devinci.core.StudyEdits
import com.lou.devinci.core.StudyPlanner
import com.lou.devinci.core.StudySlot
import com.lou.devinci.data.CalendarRepository
import com.lou.devinci.data.MoodleRepository
import com.lou.devinci.data.Prefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale

/** Emploi du temps complet : vues jour, semaine (grille) et mois, avec les créneaux de travail TD. */
class CalendarActivity : AppCompatActivity() {
    private enum class Mode { DAY, WEEK, MONTH }

    private lateinit var prefs: Prefs
    private lateinit var moodle: MoodleRepository
    private lateinit var cards: CourseCards

    private var events: List<CourseEvent> = emptyList()
    private var courses: List<MoodleCourse> = emptyList()
    private var study: List<StudySlot> = emptyList()
    private var assessments: List<Assessment> = emptyList()

    private val zone = ZoneId.of("Europe/Paris")
    private var mode = Mode.WEEK
    private var date: LocalDate = LocalDate.now(zone)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_calendar)
        prefs = Prefs(this)
        moodle = MoodleRepository(this, prefs)
        cards = CourseCards(this, prefs, moodle, { courses }, { replan(); render() }, { events to study })
        applySystemBarPadding(findViewById(R.id.root))
        BottomNav.setup(this, R.id.nav_calendar)

        val group = findViewById<MaterialButtonToggleGroup>(R.id.modeGroup)
        group.check(R.id.modeWeek)
        group.addOnButtonCheckedListener { _, id, checked ->
            if (!checked) return@addOnButtonCheckedListener
            mode = when (id) { R.id.modeDay -> Mode.DAY; R.id.modeMonth -> Mode.MONTH; else -> Mode.WEEK }
            weekView = null
            render()
        }
        // « + » : ta séance sur l'heure choisie dans la grille, sinon sur la prochaine heure pleine.
        findViewById<View>(R.id.addSession).setOnClickListener {
            val now = java.time.ZonedDateTime.now(zone)
            val start = weekView?.selected
                ?: if (date == now.toLocalDate()) now.plusHours(1).withMinute(0).withSecond(0).withNano(0)
                else date.atTime(14, 0).atZone(zone)
            OwnSessionDialog.show(this, prefs, start, assessments) { replan(); render(animated = false) }
        }
        findViewById<View>(R.id.prev).setOnClickListener { move(-1) }
        findViewById<View>(R.id.next).setOnClickListener { move(1) }
        findViewById<View>(R.id.today).setOnClickListener { date = LocalDate.now(zone); render() }

        lifecycleScope.launch {
            withContext(Dispatchers.IO) {
                events = runCatching { CalendarRepository(this@CalendarActivity, prefs).cached() }.getOrDefault(emptyList())
                courses = runCatching { moodle.cachedCourses() }.getOrDefault(emptyList())
                // Créneaux à partir d'aujourd'hui (on ne replanifie pas le passé).
                runCatching {
                    assessments = Assessment.fromEvents(events) + prefs.manualAssessments
                    study = Planning.slots(events, assessments, prefs, LocalDate.now(zone), days = 30)
                }.onFailure { error = it }
            }
            render()
        }
    }

    /** Réapplique tes déplacements de créneaux (après une modification). */
    private fun replan() {
        runCatching {
            study = Planning.slots(events, assessments, prefs, LocalDate.now(zone), days = 30)
        }
    }

    private var weekView: WeekView? = null

    /** Bulle en haut de la grille : ce que contient la séance touchée, et « Modifier » pour ouvrir son menu. */
    private fun showStudyBubble(slot: StudySlot?) {
        val bubble = findViewById<View>(R.id.studyBubble)
        if (slot == null) {
            if (bubble.visibility == View.VISIBLE) {
                bubble.animate().alpha(0f).translationY(-12 * resources.displayMetrics.density).setDuration(150)
                    .withEndAction { bubble.visibility = View.GONE }.start()
            }
            return
        }
        val hours = java.time.format.DateTimeFormatter.ofPattern("HH'h'mm")
        val day = java.time.format.DateTimeFormatter.ofPattern("EEEE d MMMM", java.util.Locale.FRENCH)
        val minutes = java.time.Duration.between(slot.start, slot.end).toMinutes()
        findViewById<TextView>(R.id.studyBubbleTitle).text = (if (slot.isRevision) "★ " else "✎ ") + slot.title
        findViewById<TextView>(R.id.studyBubbleTime).text = buildString {
            append(slot.start.format(day).replaceFirstChar { it.uppercase() })
            append(" · ").append(slot.start.format(hours)).append("–").append(slot.end.format(hours))
            append(" (").append(if (minutes >= 60) "${minutes / 60} h${if (minutes % 60 > 0) " " + (minutes % 60) else ""}" else "$minutes min").append(")")
            slot.forEvent?.let { append("\nPour le TD du ").append(it.start.format(day)) }
            slot.forAssessment?.let { append("\n").append(it.kind.label).append(" le ").append(it.date.format(day)) }
        }
        findViewById<View>(R.id.studyBubbleEdit).setOnClickListener { cards.editStudy(slot) }
        if (bubble.visibility != View.VISIBLE) {
            bubble.alpha = 0f
            bubble.translationY = -12 * resources.displayMetrics.density
            bubble.visibility = View.VISIBLE
            bubble.animate().alpha(1f).translationY(0f).setDuration(180).start()
        }
    }
    private var keptSelection: String? = null

    private fun shifted(d: LocalDate, step: Long): LocalDate = when (mode) {
        Mode.DAY -> d.plusDays(step)
        Mode.WEEK -> d.plusWeeks(step)
        Mode.MONTH -> d.plusMonths(step)
    }

    // ---------- Swipe qui suit le doigt ----------
    // La période affichée glisse avec le doigt et la voisine apparaît à côté ; au relâchement, on bascule
    // si on a glissé plus d'un tiers de l'écran (ou d'un geste rapide), sinon tout revient en place.

    private val touchSlop by lazy { android.view.ViewConfiguration.get(this).scaledTouchSlop }
    private var downX = 0f
    private var downY = 0f
    private var paging = false
    private var pagingAllowed = false
    private var peekStep = 0L
    private var velocity: android.view.VelocityTracker? = null
    private var animatingPage = false

    override fun dispatchTouchEvent(ev: android.view.MotionEvent): Boolean {
        val pager = findViewById<View>(R.id.pager)
        val scroll = findViewById<View>(R.id.scroll)
        val peek = findViewById<FrameLayout>(R.id.peek)
        when (ev.actionMasked) {
            android.view.MotionEvent.ACTION_DOWN -> {
                downX = ev.rawX; downY = ev.rawY; paging = false
                val r = android.graphics.Rect()
                pagingAllowed = !animatingPage && pager.getGlobalVisibleRect(r) && r.contains(ev.rawX.toInt(), ev.rawY.toInt())
                velocity?.recycle(); velocity = android.view.VelocityTracker.obtain()
            }
        }
        velocity?.addMovement(ev)
        if (!pagingAllowed) return super.dispatchTouchEvent(ev)
        val dx = ev.rawX - downX
        val dy = ev.rawY - downY
        when (ev.actionMasked) {
            android.view.MotionEvent.ACTION_MOVE -> {
                if (!paging && weekView?.isDragging != true && Math.abs(dx) > touchSlop * 2 && Math.abs(dx) > Math.abs(dy) * 1.3f) {
                    paging = true
                    // Les enfants (grille, défilement) arrêtent leur geste : c'est un swipe de page.
                    val cancel = android.view.MotionEvent.obtain(ev).apply { action = android.view.MotionEvent.ACTION_CANCEL }
                    super.dispatchTouchEvent(cancel); cancel.recycle()
                }
                if (paging) {
                    val step = if (dx < 0) 1L else -1L
                    if (step != peekStep) {
                        peekStep = step
                        peek.removeAllViews()
                        runCatching { peek.addView(periodView(shifted(date, step), interactive = false)) }
                        peek.visibility = View.VISIBLE
                    }
                    val w = pager.width.toFloat()
                    scroll.translationX = dx
                    peek.translationX = dx + (if (step > 0) w else -w)
                    return true
                }
            }
            android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> if (paging) {
                paging = false
                val vt = velocity
                vt?.computeCurrentVelocity(1000)
                val vx = vt?.xVelocity ?: 0f
                val w = pager.width.toFloat()
                val commit = ev.actionMasked == android.view.MotionEvent.ACTION_UP &&
                    (Math.abs(dx) > w / 3 || (Math.abs(vx) > 1200 && (vx < 0) == (dx < 0)))
                settlePage(if (commit) peekStep else 0L, dx)
                return true
            }
        }
        return super.dispatchTouchEvent(ev)
    }

    /** Fin du swipe : glisse jusqu'à la période voisine ([step] ≠ 0) ou revient en place. */
    private fun settlePage(step: Long, fromDx: Float) {
        val pager = findViewById<View>(R.id.pager)
        val scroll = findViewById<View>(R.id.scroll)
        val peek = findViewById<FrameLayout>(R.id.peek)
        val w = pager.width.toFloat()
        val target = when { step > 0 -> -w; step < 0 -> w; else -> 0f }
        val dir = if (peekStep > 0) 1f else -1f
        animatingPage = true
        val duration = (160 + 140 * (Math.abs(target - fromDx) / w.coerceAtLeast(1f))).toLong()
        val interp = android.view.animation.DecelerateInterpolator(1.6f)
        peek.animate().translationX(target + dir * w).setDuration(duration).setInterpolator(interp).start()
        scroll.animate().translationX(target).setDuration(duration).setInterpolator(interp).withEndAction {
            if (step != 0L) {
                date = shifted(date, step)
                render(animated = false)
            }
            scroll.translationX = 0f
            peek.visibility = View.GONE
            peek.removeAllViews()
            peekStep = 0L
            animatingPage = false
        }.start()
    }

    /** Boutons ‹ › : même glissement que le swipe. */
    private fun move(step: Long) {
        if (animatingPage) return
        val peek = findViewById<FrameLayout>(R.id.peek)
        val w = findViewById<View>(R.id.pager).width.toFloat()
        if (w <= 0f) { date = shifted(date, step); render(); return }
        peekStep = step
        peek.removeAllViews()
        runCatching { peek.addView(periodView(shifted(date, step), interactive = false)) }
        peek.visibility = View.VISIBLE
        peek.translationX = if (step > 0) w else -w
        settlePage(step, 0f)
    }

    /** Une erreur ne doit plus fermer l'écran : elle s'affiche à la place de la vue, pour me l'envoyer. */
    private var error: Throwable? = null

    private var renderedPeriod: Pair<Mode, LocalDate>? = null

    private fun render(animated: Boolean = true) {
        // Autre semaine / autre vue : la séance sélectionnée n'est plus à l'écran, on range la bulle.
        val period = mode to date
        if (renderedPeriod != null && renderedPeriod != period) { keptSelection = null; showStudyBubble(null) }
        renderedPeriod = period
        // Après une modification (menu, déplacement) : la bulle montre la séance à jour, ou disparaît si supprimée.
        keptSelection?.let { key -> showStudyBubble(study.firstOrNull { StudyEdits.key(it) == key }.also { if (it == null) keptSelection = null }) }
        val body = findViewById<FrameLayout>(R.id.body)
        body.removeAllViews()
        findViewById<TextView>(R.id.periodTitle).text = periodTitle(date)
        try {
            body.addView(periodView(date, interactive = true))
        } catch (t: Throwable) {
            error = t
        }
        error?.let { t ->
            body.addView(TextView(this).apply {
                text = "Un problème est survenu dans l'emploi du temps (envoie-moi une capture) :\n\n" +
                    t.toString() + "\n" + t.stackTrace.take(6).joinToString("\n") { "  at $it" }
                textSize = 12f
                setTextIsSelectable(true)
                setTextColor(getColor(R.color.warning))
                setPadding(dp(16), dp(16), dp(16), dp(16))
            })
            error = null
        }
        if (animated) Anim.fadeIn(body)
        findViewById<ScrollView>(R.id.scroll).scrollTo(0, 0)
    }

    private fun periodTitle(d: LocalDate): String = when (mode) {
        Mode.DAY -> d.format(DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.FRENCH)).replaceFirstChar { it.uppercase() }
        Mode.WEEK -> "Semaine du " + d.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).format(DateTimeFormatter.ofPattern("d MMM", Locale.FRENCH))
        Mode.MONTH -> d.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.FRENCH)).replaceFirstChar { it.uppercase() }
    }

    /** Vue d'une période ; [interactive] = false pour l'aperçu de la période voisine pendant un swipe. */
    private fun periodView(d: LocalDate, interactive: Boolean): View = when (mode) {
        Mode.DAY -> dayView(d)
        Mode.MONTH -> monthView(d)
        Mode.WEEK -> {
            val monday = d.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            val week = WeekView(this).apply {
                fitToHeight = true // toute la semaine à l'écran, sans défiler
                setWeek(monday, events, study)
                if (interactive) {
                    weekView = this
                    onBlockClick = ::showBlock
                    onSelect = { sel -> if (sel != null) Anim.pop(this@CalendarActivity.findViewById(R.id.addSession)) }
                    selectedKey = keptSelection
                    onStudySelected = { slot ->
                        keptSelection = slot?.let { StudyEdits.key(it) }
                        showStudyBubble(slot)
                    }
                    onStudyMoved = { slot, start, minutes ->
                        keptSelection = StudyEdits.key(slot) // la séance reste sélectionnée après l'avoir étirée
                        prefs.setStudyEdit(StudyEdits.key(slot), com.lou.devinci.core.SlotEdit(start, minutes))
                        replan(); render(animated = false)
                        showStudyBubble(this@CalendarActivity.study.firstOrNull { StudyEdits.key(it) == keptSelection })
                    }
                }
            }
            LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
                addView(legend())
                addView(week, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
            }
        }
    }

    private fun dayView(day: LocalDate): View {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), 0, dp(16), 0)
        }
        val now = java.time.ZonedDateTime.now(zone)
        val items = events.filter { it.start.toLocalDate() == day }.map { it.start to cards.courseCard(it, current = !now.isBefore(it.start) && now.isBefore(it.end), showDate = false) } +
            study.filter { it.start.toLocalDate() == day }.map { it.start to cards.studyCard(it, showDate = false, allAssessments = assessments) }
        if (items.isEmpty()) box.addView(TextView(this).apply {
            text = "Pas de cours ce jour-là."
            setTextColor(getColor(R.color.text_secondary))
            setPadding(0, dp(24), 0, 0)
        })
        items.sortedBy { it.first }.forEach { box.addView(it.second) }
        return box
    }

    private fun monthView(date: LocalDate): View {
        val grid = GridLayout(this).apply {
            columnCount = 7
            setPadding(dp(8), dp(8), dp(8), 0)
        }
        val cellW = (resources.displayMetrics.widthPixels - dp(16)) / 7
        listOf("LUN", "MAR", "MER", "JEU", "VEN", "SAM", "DIM").forEach { grid.addView(cell(it, null, cellW, header = true)) }
        val first = date.withDayOfMonth(1)
        val start = first.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val byDay = events.groupBy { it.start.toLocalDate() }
        val studyDays = study.map { it.start.toLocalDate() }.toSet()
        for (i in 0 until 42) {
            val d = start.plusDays(i.toLong())
            if (i >= 35 && d.month != first.month) break
            grid.addView(cell(d.dayOfMonth.toString(), d, cellW, inMonth = d.month == first.month, dayEvents = byDay[d].orEmpty(), hasStudy = d in studyDays))
        }
        return grid
    }

    private fun cell(
        label: String, day: LocalDate?, width: Int, header: Boolean = false, inMonth: Boolean = true,
        dayEvents: List<CourseEvent> = emptyList(), hasStudy: Boolean = false,
    ): View {
        val v = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(0, dp(6), 0, dp(6))
            minimumHeight = if (header) dp(28) else dp(70)
            layoutParams = GridLayout.LayoutParams().apply { this.width = width - dp(4); setMargins(dp(2), dp(2), dp(2), dp(2)) }
            if (!header && inMonth) setBackgroundResource(R.drawable.month_cell_bg)
        }
        val today = day == LocalDate.now(zone)
        v.addView(TextView(this).apply {
            text = label
            gravity = Gravity.CENTER
            textSize = if (header) 12f else 15f
            setTextColor(getColor(when { today -> R.color.bg; !inMonth || header -> R.color.text_secondary; else -> R.color.text_primary }))
            if (today) setBackgroundResource(R.drawable.today_circle)
            layoutParams = LinearLayout.LayoutParams(dp(30), dp(30))
        })
        if (!header) {
            // Une pastille par type de cours de la journée (couleurs de la légende), + une bleue s'il y a du travail prévu.
            val colors = dayEvents.sortedBy { it.start }.map { EventColors.of(it) }.distinct().take(4) +
                (if (hasStudy) listOf(EventColors.STUDY) else emptyList())
            val dots = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
            colors.forEach { c ->
                dots.addView(View(this).apply {
                    setBackgroundResource(R.drawable.dot)
                    backgroundTintList = android.content.res.ColorStateList.valueOf(getColor(c))
                    layoutParams = LinearLayout.LayoutParams(dp(6), dp(6)).apply { setMargins(dp(1), dp(4), dp(1), 0) }
                })
            }
            v.addView(dots)
            if (dayEvents.isNotEmpty()) v.addView(tag("${dayEvents.size} cours", R.color.text_secondary))
            if (dayEvents.any { it.isExam }) v.addView(tag("Examen", R.color.course_exam_edge))
        }
        if (day != null) v.setOnClickListener {
            date = day
            findViewById<MaterialButtonToggleGroup>(R.id.modeGroup).check(R.id.modeDay)
        }
        return v
    }

    /** Légende des couleurs (même code couleur que la grille et le mois). */
    private fun legend(): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(12), dp(4), dp(12), dp(8))
        }
        EventColors.legend.forEach { (label, c) ->
            row.addView(View(this).apply {
                setBackgroundResource(R.drawable.dot)
                backgroundTintList = android.content.res.ColorStateList.valueOf(getColor(c))
                layoutParams = LinearLayout.LayoutParams(dp(8), dp(8)).apply { setMargins(dp(6), dp(5), dp(4), 0) }
            })
            row.addView(TextView(this).apply { text = label; textSize = 11f; setTextColor(getColor(R.color.text_secondary)) })
        }
        return android.widget.HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(row) }
    }

    private fun tag(text: String, color: Int) = TextView(this).apply {
        this.text = text
        textSize = 10f
        gravity = Gravity.CENTER
        setTextColor(getColor(color))
    }

    /** Appui sur un bloc de la grille : la carte complète (Zoom, module, appel) dans une fenêtre. */
    private fun showBlock(b: WeekView.Block) {
        val now = java.time.ZonedDateTime.now(zone)
        val card = when (b) {
            is WeekView.Block.Course -> cards.courseCard(b.event, current = !now.isBefore(b.start) && now.isBefore(b.end))
            is WeekView.Block.Study -> { cards.editStudy(b.slot, assessments); return }
        }
        val wrap = FrameLayout(this).apply { setPadding(dp(12), 0, dp(12), dp(12)); addView(card) }
        com.google.android.material.dialog.MaterialAlertDialogBuilder(this).setView(wrap).setPositiveButton("Fermer", null).show()
    }
}
