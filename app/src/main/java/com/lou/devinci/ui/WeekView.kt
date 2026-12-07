package com.lou.devinci.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import android.view.MotionEvent
import android.view.View
import com.lou.devinci.R
import com.lou.devinci.core.CourseEvent
import com.lou.devinci.core.StudySlot
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/**
 * Grille semaine façon myDevinci : en-tête des jours (aujourd'hui entouré), une ligne par heure,
 * un bloc arrondi par cours avec une barre de couleur selon le type, et la ligne de l'heure actuelle.
 */
class WeekView(context: Context) : View(context) {

    /** Un bloc affiché : un cours ou un créneau de travail. */
    sealed class Block(val start: ZonedDateTime, val end: ZonedDateTime) {
        class Course(val event: CourseEvent) : Block(event.start, event.end)
        class Study(val slot: StudySlot) : Block(slot.start, slot.end)
    }

    var onBlockClick: ((Block) -> Unit)? = null
    /** Heure vide choisie d'un appui (surlignée) : le « + » y crée ta séance. Null = rien de choisi. */
    var selected: ZonedDateTime? = null
        private set
    var onSelect: ((ZonedDateTime?) -> Unit)? = null
    /** Créneau de travail glissé (appui long) ou étiré par le bas : nouveau début et durée en minutes. */
    var onStudyMoved: ((StudySlot, ZonedDateTime, Int) -> Unit)? = null

    /**
     * Séance de travail sélectionnée d'un appui (clé [com.lou.devinci.core.StudyEdits.key]) : contour violet et
     * poignées en haut et en bas, à tirer directement pour changer l'heure de début ou de fin (comme Google Agenda).
     */
    var selectedKey: String? = null

    /** Séance sélectionnée (ou null) après un appui : l'écran affiche alors une bulle avec son contenu. */
    var onStudySelected: ((StudySlot?) -> Unit)? = null

    private enum class Drag { MOVE, RESIZE, RESIZE_TOP }
    private var dragEndMin = 0
    private var drag: Drag? = null
    /** Un créneau est en train d'être glissé : le swipe de semaine est alors ignoré. */
    val isDragging: Boolean get() = drag != null
    private var dragSlot: Block.Study? = null
    private var dragStart: ZonedDateTime? = null
    private var dragMinutes = 60
    private var grabOffsetMin = 0
    private val gestures = android.view.GestureDetector(context, object : android.view.GestureDetector.SimpleOnGestureListener() {
        override fun onDown(e: MotionEvent) = true
        override fun onSingleTapUp(e: MotionEvent): Boolean {
            val block = hit.lastOrNull { it.first.contains(e.x, e.y) }
            if (block != null) {
                val b = block.second
                if (b is Block.Study && keyOf(b) != selectedKey) {
                    // 1er appui : sélection avec poignées ; 2e appui : menu (durée, créneaux libres…).
                    selectedKey = keyOf(b); selected = null
                    performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
                    invalidate()
                    onStudySelected?.invoke(b.slot)
                } else { onBlockClick?.invoke(b); performClick() }
                return true
            }
            if (selectedKey != null) { // appui à côté : désélection
                selectedKey = null; invalidate(); onStudySelected?.invoke(null); return true
            }
            // Case vide : on choisit l'heure (tranche d'1 h) ; un 2e appui au même endroit la désélectionne.
            if (e.y > headerH && e.x > timeColW) {
                val colW = (width - timeColW) / days
                val col = ((e.x - timeColW) / colW).toInt().coerceIn(0, days - 1)
                val hour = (firstHour + ((e.y - headerH) / hourH).toInt()).coerceIn(firstHour, lastHour - 1)
                val t = monday.plusDays(col.toLong()).atTime(hour, 0).atZone(ZoneId.of("Europe/Paris"))
                selected = if (t == selected) null else t
                invalidate() // le contour s'affiche même si la suite échoue
                performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
                try { onSelect?.invoke(selected) } catch (x: Exception) { android.util.Log.w("WeekView", "onSelect", x) }
            }
            return true
        }
        override fun onLongPress(e: MotionEvent) {
            val (r, b) = hit.lastOrNull { it.first.contains(e.x, e.y) && it.second is Block.Study } ?: return
            val study = b as Block.Study
            // Appui long : on déplace (la durée se change avec les poignées de la séance sélectionnée).
            drag = Drag.MOVE
            selectedKey = keyOf(study)
            onStudySelected?.invoke(study.slot)
            dragSlot = study
            dragStart = study.start
            dragMinutes = java.time.Duration.between(study.start, study.end).toMinutes().toInt()
            grabOffsetMin = (minutesAt(e.y) - (study.start.hour * 60 + study.start.minute)).coerceAtLeast(0)
            parent?.requestDisallowInterceptTouchEvent(true)
            performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
            invalidate()
        }
    })

    /** Minutes depuis minuit à la hauteur [y], arrondies au quart d'heure. */
    private fun minutesAt(y: Float): Int {
        val raw = firstHour * 60 + ((y - headerH) / hourH * 60).toInt()
        return (Math.round(raw / 15f) * 15).coerceIn(firstHour * 60, lastHour * 60)
    }

    private var monday: LocalDate = LocalDate.now()
    private var days = 6
    private var firstHour = 8
    private var lastHour = 21
    private var blocks: List<Block> = emptyList()
    private val hit = mutableListOf<Pair<RectF, Block>>()

    private val d = resources.displayMetrics.density
    private val headerH = 60 * d
    private val timeColW = 46 * d
    /** Hauteur d'une heure : 64 dp par défaut, réduite pour que la semaine tienne à l'écran ([fitToHeight]). */
    private var hourH = 64 * d
    /** Toute la semaine (8h → fin) tient dans la hauteur donnée par le parent, sans défiler. */
    var fitToHeight = false
    private val hhmm = DateTimeFormatter.ofPattern("HH:mm")

    private val gridPaint = Paint().apply { color = context.getColor(R.color.grid_line); strokeWidth = d }
    private val hourText = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = context.getColor(R.color.text_secondary); textSize = 11 * d; textAlign = Paint.Align.RIGHT
    }
    private val dayName = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = context.getColor(R.color.text_secondary); textSize = 12 * d; textAlign = Paint.Align.CENTER; letterSpacing = 0.05f
    }
    private val dayNum = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = context.getColor(R.color.text_primary); textSize = 18 * d; textAlign = Paint.Align.CENTER
    }
    private val todayCircle = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val typeText = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 10 * d; typeface = Typeface.DEFAULT_BOLD }
    private val titleText = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = context.getColor(R.color.text_primary); textSize = 11.5f * d; typeface = Typeface.DEFAULT_BOLD
    }
    private val smallText = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = context.getColor(R.color.text_secondary); textSize = 10 * d }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val nowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = context.getColor(R.color.accent); strokeWidth = 2 * d }

    fun setWeek(monday: LocalDate, events: List<CourseEvent>, study: List<StudySlot>) {
        this.monday = monday
        val sunday = monday.plusDays(6)
        val inWeek = { z: ZonedDateTime -> !z.toLocalDate().isBefore(monday) && !z.toLocalDate().isAfter(sunday) }
        blocks = events.filter { inWeek(it.start) }.map { Block.Course(it) } +
            study.filter { inWeek(it.start) }.map { Block.Study(it) }
        days = if (blocks.any { it.start.toLocalDate() == sunday }) 7 else 6
        firstHour = minOf(8, blocks.minOfOrNull { it.start.hour } ?: 8)
        lastHour = maxOf(21, blocks.maxOfOrNull { it.end.hour + if (it.end.minute > 0) 1 else 0 } ?: 21).coerceAtMost(24)
        requestLayout()
        invalidate()
    }

    /** Position verticale (px) d'une heure, pour faire défiler la grille jusqu'à maintenant. */
    fun yForHour(hour: Int): Int = (headerH + (hour - firstHour).coerceAtLeast(0) * hourH).toInt()

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val hours = (lastHour - firstHour).coerceAtLeast(1)
        if (fitToHeight) {
            if (MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.EXACTLY) {
                val h = MeasureSpec.getSize(heightMeasureSpec)
                hourH = ((h - headerH - 6 * d) / hours).coerceAtLeast(22 * d)
                setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), h)
            } else {
                // Petite hauteur de départ : le parent (fillViewport / poids) nous redonne ensuite toute la place.
                hourH = 22 * d
                setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), (headerH + hours * hourH + 6 * d).toInt())
            }
            return
        }
        hourH = 64 * d
        val h = (headerH + hours * hourH + 12 * d).toInt()
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), h)
    }

    private fun y(z: ZonedDateTime) = headerH + ((z.hour - firstHour) + z.minute / 60f) * hourH

    override fun onDraw(canvas: Canvas) {
        val colW = (width - timeColW) / days
        val today = LocalDate.now(ZoneId.of("Europe/Paris"))

        // En-tête : "LUN." puis le numéro, aujourd'hui dans un rond blanc.
        for (i in 0 until days) {
            val date = monday.plusDays(i.toLong())
            val cx = timeColW + i * colW + colW / 2
            dayName.color = context.getColor(if (date == today) R.color.text_primary else R.color.text_secondary)
            canvas.drawText(date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.FRENCH).uppercase(), cx, 18 * d, dayName)
            if (date == today) {
                canvas.drawCircle(cx, 40 * d, 15 * d, todayCircle)
                dayNum.color = context.getColor(R.color.bg)
            } else dayNum.color = context.getColor(R.color.text_primary)
            canvas.drawText(date.dayOfMonth.toString(), cx, 46 * d, dayNum)
        }
        canvas.drawLine(0f, headerH - 2 * d, width.toFloat(), headerH - 2 * d, gridPaint)

        // Lignes des heures et séparations des jours.
        for (h in firstHour..lastHour) {
            val yy = headerH + (h - firstHour) * hourH
            canvas.drawLine(timeColW, yy, width.toFloat(), yy, gridPaint)
            canvas.drawText("%02d:00".format(h), timeColW - 6 * d, yy + 4 * d, hourText)
        }
        for (i in 0..days) {
            val x = timeColW + i * colW
            canvas.drawLine(x, headerH, x, height.toFloat(), gridPaint)
        }

        hit.clear()
        for (b in blocks) try {
            if (b === dragSlot) continue
            val col = (b.start.toLocalDate().toEpochDay() - monday.toEpochDay()).toInt()
            if (col !in 0 until days) continue
            val r = RectF(timeColW + col * colW + 2 * d, y(b.start) + 1.5f * d, timeColW + (col + 1) * colW - 2 * d, y(b.end) - 1.5f * d)
            val accent = context.getColor(colorOf(b))
            fill.color = blend(accent, context.getColor(R.color.bg), 0.22f)
            // Bloc bien arrondi ; la barre de couleur suit l'arrondi (découpe sur la forme du bloc).
            val radius = 10 * d
            canvas.drawRoundRect(r, radius, radius, fill)
            canvas.save()
            canvas.clipPath(android.graphics.Path().apply { addRoundRect(r, radius, radius, android.graphics.Path.Direction.CW) })
            fill.color = accent
            canvas.drawRect(r.left, r.top, r.left + 4 * d, r.bottom, fill)
            canvas.restore()
            drawLabel(canvas, b, r, accent)
            hit += r to b
        } catch (t: Exception) {
            android.util.Log.w("WeekView", "bloc ignoré", t) // un bloc illisible ne doit pas fermer l'écran
        }

        // Séance sélectionnée : contour violet + poignées rondes en haut et en bas.
        if (dragSlot == null) selectedKey?.let { key ->
            hit.firstOrNull { (it.second as? Block.Study)?.let(::keyOf) == key }?.let { (r, _) ->
                fill.color = context.getColor(R.color.accent)
                fill.style = Paint.Style.STROKE; fill.strokeWidth = 2 * d
                canvas.drawRoundRect(r, 10 * d, 10 * d, fill)
                fill.style = Paint.Style.FILL
                for (hy in listOf(r.top, r.bottom)) {
                    fill.color = context.getColor(R.color.bg)
                    canvas.drawCircle(r.centerX(), hy, 7 * d, fill)
                    fill.color = context.getColor(R.color.accent)
                    canvas.drawCircle(r.centerX(), hy, 5 * d, fill)
                }
            }
        }

        // Heure choisie pour une nouvelle séance : case violette avec un « + ».
        selected?.let { sel ->
            val col = (sel.toLocalDate().toEpochDay() - monday.toEpochDay()).toInt()
            if (col in 0 until days) {
                val r = RectF(timeColW + col * colW + 2 * d, y(sel) + 1.5f * d, timeColW + (col + 1) * colW - 2 * d, y(sel.plusHours(1)) - 1.5f * d)
                fill.color = context.getColor(R.color.accent)
                fill.alpha = 90
                canvas.drawRoundRect(r, 10 * d, 10 * d, fill)
                fill.alpha = 255
                fill.style = Paint.Style.STROKE; fill.strokeWidth = 2.5f * d
                canvas.drawRoundRect(r, 10 * d, 10 * d, fill)
                fill.style = Paint.Style.FILL
                dayNum.color = context.getColor(R.color.accent)
                canvas.drawText("+", r.centerX(), r.centerY() + 6 * d, dayNum)
            }
        }

        // Créneau en cours de déplacement / d'étirement : dessiné à sa nouvelle place, avec l'heure.
        val ds = dragSlot; val st = dragStart
        if (ds != null && st != null) {
            val col = (st.toLocalDate().toEpochDay() - monday.toEpochDay()).toInt()
            val en = st.plusMinutes(dragMinutes.toLong())
            val r = RectF(timeColW + col * colW + 2 * d, y(st), timeColW + (col + 1) * colW - 2 * d, y(en))
            fill.color = context.getColor(EventColors.STUDY)
            fill.alpha = 110
            canvas.drawRoundRect(r, 10 * d, 10 * d, fill)
            fill.alpha = 255
            canvas.drawText("${st.format(hhmm)}–${en.format(hhmm)}", r.left + 6 * d, r.top + 14 * d, titleText)
        }

        // Ligne de l'heure actuelle.
        val now = ZonedDateTime.now(ZoneId.of("Europe/Paris"))
        val nowCol = (now.toLocalDate().toEpochDay() - monday.toEpochDay()).toInt()
        if (nowCol in 0 until days && now.hour in firstHour until lastHour) {
            val x = timeColW + nowCol * colW
            canvas.drawLine(x, y(now), x + colW, y(now), nowPaint)
            canvas.drawCircle(x, y(now), 5 * d, nowPaint)
        }
    }

    private fun colorOf(b: Block): Int = when (b) {
        is Block.Study -> EventColors.STUDY
        is Block.Course -> EventColors.of(b.event)
    }

    private fun drawLabel(canvas: Canvas, b: Block, r: RectF, accent: Int) {
        val left = r.left + 8 * d
        val w = (r.width() - 11 * d).toInt().coerceAtLeast(1)
        var top = r.top + 4 * d
        val bottom = r.bottom - 3 * d

        val (type, title, extra) = when (b) {
            is Block.Study -> Triple(if (b.slot.isRevision) "RÉVISION" else "TRAVAIL TD", b.slot.subject, b.start.format(hhmm))
            is Block.Course -> Triple(
                (b.event.type ?: "").uppercase(), b.event.title,
                b.event.location.substringBefore(" (").substringBefore(",").ifBlank { b.start.format(hhmm) },
            )
        }
        typeText.color = accent
        if (type.isNotEmpty() && top + 11 * d <= bottom) {
            canvas.drawText(TextUtils.ellipsize(type, typeText, w.toFloat(), TextUtils.TruncateAt.END).toString(), left, top + 10 * d, typeText)
            top += 13 * d
        }
        // Titre sur plusieurs lignes si la place le permet.
        val maxLines = ((bottom - top - 12 * d) / (14 * d)).toInt().coerceIn(1, 3)
        val layout = StaticLayout.Builder.obtain(title, 0, title.length, titleText, w)
            .setMaxLines(maxLines).setEllipsize(TextUtils.TruncateAt.END).setAlignment(Layout.Alignment.ALIGN_NORMAL).build()
        if (top + layout.height <= bottom + 2 * d) {
            canvas.save(); canvas.translate(left, top); layout.draw(canvas); canvas.restore()
            top += layout.height + 2 * d
        }
        if (top + 10 * d <= bottom) {
            canvas.drawText(TextUtils.ellipsize(extra, smallText, w.toFloat(), TextUtils.TruncateAt.END).toString(), left, top + 9 * d, smallText)
        }
    }

    private fun blend(fg: Int, bg: Int, ratio: Float): Int {
        fun ch(shift: Int) = (((fg shr shift) and 0xFF) * ratio + ((bg shr shift) and 0xFF) * (1 - ratio)).toInt()
        return Color.rgb(ch(16), ch(8), ch(0))
    }

    private fun keyOf(b: Block.Study) = com.lou.devinci.core.StudyEdits.key(b.slot)

    /** Poignée de la séance sélectionnée sous le doigt : true = haut, false = bas, null = aucune. */
    private fun handleAt(x: Float, y: Float): Pair<Block.Study, Boolean>? {
        val key = selectedKey ?: return null
        val (r, b) = hit.firstOrNull { (it.second as? Block.Study)?.let(::keyOf) == key } ?: return null
        if (x < r.left - 10 * d || x > r.right + 10 * d) return null
        val grab = 20 * d // zone large pour le doigt, même si le bloc est petit
        return when {
            Math.abs(y - r.bottom) <= grab && y >= r.centerY() -> b as Block.Study to false
            Math.abs(y - r.top) <= grab && y < r.centerY() -> b as Block.Study to true
            else -> null
        }
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (drag == null && e.actionMasked == MotionEvent.ACTION_DOWN) {
            handleAt(e.x, e.y)?.let { (study, top) ->
                drag = if (top) Drag.RESIZE_TOP else Drag.RESIZE
                dragSlot = study
                dragStart = study.start
                dragMinutes = java.time.Duration.between(study.start, study.end).toMinutes().toInt()
                dragEndMin = study.end.hour * 60 + study.end.minute
                parent?.requestDisallowInterceptTouchEvent(true)
                performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
                invalidate()
                return true
            }
        }
        val mode = drag
        if (mode == null) return gestures.onTouchEvent(e)
        val slot = dragSlot ?: return true
        when (e.actionMasked) {
            MotionEvent.ACTION_MOVE -> {
                if (mode == Drag.MOVE) {
                    val colW = (width - timeColW) / days
                    val col = ((e.x - timeColW) / colW).toInt().coerceIn(0, days - 1)
                    val startMin = (minutesAt(e.y) - Math.round(grabOffsetMin / 15f) * 15).coerceIn(firstHour * 60, lastHour * 60 - dragMinutes)
                    dragStart = monday.plusDays(col.toLong()).atStartOfDay(slot.start.zone).plusMinutes(startMin.toLong())
                } else if (mode == Drag.RESIZE_TOP) {
                    // Poignée du haut : la fin reste fixe, le début bouge.
                    val startMin = minutesAt(e.y).coerceIn(maxOf(firstHour * 60, dragEndMin - 240), dragEndMin - 15)
                    dragStart = slot.start.toLocalDate().atStartOfDay(slot.start.zone).plusMinutes(startMin.toLong())
                    dragMinutes = dragEndMin - startMin
                } else {
                    val s0 = dragStart ?: slot.start
                    dragMinutes = (minutesAt(e.y) - (s0.hour * 60 + s0.minute)).coerceIn(15, 240)
                }
                invalidate()
            }
            MotionEvent.ACTION_UP -> {
                val start = dragStart
                drag = null; dragSlot = null
                parent?.requestDisallowInterceptTouchEvent(false)
                val unchanged = start == slot.start && dragMinutes.toLong() == java.time.Duration.between(slot.start, slot.end).toMinutes()
                if (start != null && !unchanged) onStudyMoved?.invoke(slot.slot, start, dragMinutes)
                invalidate()
            }
            MotionEvent.ACTION_CANCEL -> { drag = null; dragSlot = null; invalidate() }
        }
        return true
    }

    override fun performClick(): Boolean = super.performClick()
}
