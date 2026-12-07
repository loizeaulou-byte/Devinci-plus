package com.lou.devinci.data

import android.content.Context
import com.lou.devinci.core.CourseEvent
import com.lou.devinci.core.IcsParser
import java.io.File

/** Télécharge l'EDT (lien iCal) et garde une copie pour l'afficher même hors connexion. */
class CalendarRepository(private val context: Context, private val prefs: Prefs) {
    private val cache get() = File(context.filesDir, "edt.ics")

    fun cached(): List<CourseEvent> =
        if (cache.exists()) parse(cache.readText()) else emptyList()

    /** Lance une exception si le téléchargement échoue (le cache reste alors intact). */
    fun refresh(): List<CourseEvent> {
        val url = prefs.icsUrl
        if (url.isBlank()) return emptyList()
        val text = Http.get(url)
        if (!text.contains("BEGIN:VCALENDAR")) throw IllegalStateException("Le lien ne renvoie pas un calendrier iCal")
        cache.writeText(text)
        return parse(text)
    }

    private fun parse(text: String) = IcsParser.parse(text).filterNot { it.isReservation }
}
