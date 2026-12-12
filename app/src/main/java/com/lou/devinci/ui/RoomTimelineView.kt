package com.lou.devinci.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import android.view.MotionEvent
import android.view.View
import com.lou.devinci.R
import com.lou.devinci.core.Room
import com.lou.devinci.core.RoomBooking
import java.time.LocalTime

/**
 * Occupation des salles en frise : une ligne par salle (nom + places à gauche),
 * l'axe 8h → 20h30 en haut, des blocs arrondis pour les cours (tes cours en violet), les réservations en gris,
 * et la ligne de l'heure actuelle si c'est aujourd'hui.
 */
class RoomTimelineView(context: Context) : View(context) {
    var onBookingClick: ((Room, RoomBooking) -> Unit)? = null

    private var rooms: List<Room> = emptyList()
    private var titles: Map<String, String> = emptyMap()
    private var mine: Set<String> = emptySet()
    private var now: LocalTime? = null
    private val hit = mutableListOf<Triple<RectF, Room, RoomBooking>>()

    private val d = resources.displayMetrics.density
    private val nameW = 78 * d
    private val headerH = 24 * d
    private val rowH = 44 * d
    private val startMin = 8 * 60
    private val endMin = 20 * 60 + 30

    private val grid = Paint().apply { color = context.getColor(R.color.grid_line); strokeWidth = d }
    private val hourText = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = context.getColor(R.color.text_secondary); textSize = 10 * d; textAlign = Paint.Align.CENTER }
    private val nameText = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = context.getColor(R.color.text_primary); textSize = 13 * d; typeface = Typeface.DEFAULT_BOLD }
    private val capText = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = context.getColor(R.color.text_secondary); textSize = 10 * d }
    private val blockText = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = context.getColor(R.color.text_primary); textSize = 10 * d }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val nowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = context.getColor(R.color.accent); strokeWidth = 2 * d }

    /** [titles] : code module -> nom lisible (tiré de ton EDT) ; [mine] : "MTPL-111|code@HH:mm" de tes propres cours. */
    fun setData(rooms: List<Room>, titles: Map<String, String>, mine: Set<String>, now: LocalTime?) {
        this.rooms = rooms; this.titles = titles; this.mine = mine; this.now = now
        requestLayout(); invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), (headerH + rooms.size * rowH + 8 * d).toInt())
    }

    private fun x(t: LocalTime): Float {
        val m = (t.hour * 60 + t.minute).coerceIn(startMin, endMin)
        return nameW + (m - startMin).toFloat() / (endMin - startMin) * (width - nameW - 4 * d)
    }

    override fun onDraw(canvas: Canvas) {
        for (h in 8..20 step 2) {
            val xx = x(LocalTime.of(h, 0))
            canvas.drawText("${h}h", xx, 14 * d, hourText)
            canvas.drawLine(xx, headerH, xx, height.toFloat(), grid)
        }
        hit.clear()
        rooms.forEachIndexed { i, room ->
            val top = headerH + i * rowH
            canvas.drawLine(0f, top, width.toFloat(), top, grid)
            canvas.drawText(room.name.removePrefix("MTPL-"), 4 * d, top + 19 * d, nameText)
            room.capacity?.let { canvas.drawText("$it places", 4 * d, top + 33 * d, capText) }
            for (b in room.bookings) {
                val r = RectF(x(b.start) + d, top + 5 * d, x(b.end) - d, top + rowH - 5 * d)
                if (r.width() <= 0) continue
                val isMine = "${room.name.uppercase()}|${b.label}@${b.start}" in mine
                val accent = context.getColor(
                    when { b.isReservation -> R.color.text_secondary; isMine -> R.color.accent; else -> R.color.course_green_edge },
                )
                fill.color = blend(accent, context.getColor(R.color.bg), if (b.isReservation) 0.18f else 0.3f)
                canvas.drawRoundRect(r, 8 * d, 8 * d, fill)
                canvas.save()
                canvas.clipPath(android.graphics.Path().apply { addRoundRect(r, 8 * d, 8 * d, android.graphics.Path.Direction.CW) })
                fill.color = accent
                canvas.drawRect(r.left, r.top, r.left + 3 * d, r.bottom, fill)
                canvas.restore()
                val label = if (b.isReservation) "Réservée" else titles[b.label] ?: b.label
                val w = r.width() - 6 * d
                if (w > 8 * d) {
                    canvas.drawText(TextUtils.ellipsize(label, blockText, w, TextUtils.TruncateAt.END).toString(), r.left + 5 * d, r.top + 13 * d, blockText)
                    canvas.drawText(TextUtils.ellipsize("${b.start}–${b.end}", capText, w, TextUtils.TruncateAt.END).toString(), r.left + 5 * d, r.top + 26 * d, capText)
                }
                hit += Triple(r, room, b)
            }
        }
        now?.let {
            if (it.hour * 60 + it.minute in startMin..endMin) {
                val xx = x(it)
                canvas.drawLine(xx, headerH - 4 * d, xx, height.toFloat(), nowPaint)
                canvas.drawCircle(xx, headerH - 4 * d, 4 * d, nowPaint)
            }
        }
    }

    private fun blend(fg: Int, bg: Int, ratio: Float): Int {
        fun ch(shift: Int) = (((fg shr shift) and 0xFF) * ratio + ((bg shr shift) and 0xFF) * (1 - ratio)).toInt()
        return Color.rgb(ch(16), ch(8), ch(0))
    }

    private var downX = 0f
    private var downY = 0f

    /** Appui = le bloc sous le doigt au moment où il se pose (pas de bloc voisin si le doigt a glissé). */
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { downX = e.x; downY = e.y }
            MotionEvent.ACTION_UP -> {
                val slop = android.view.ViewConfiguration.get(context).scaledTouchSlop
                if (Math.abs(e.x - downX) <= slop && Math.abs(e.y - downY) <= slop) {
                    hit.firstOrNull { it.first.contains(downX, downY) }?.let { onBookingClick?.invoke(it.second, it.third); performClick() }
                }
            }
        }
        return true
    }

    override fun performClick(): Boolean = super.performClick()
}
