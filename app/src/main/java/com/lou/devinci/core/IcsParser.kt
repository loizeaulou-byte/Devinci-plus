package com.lou.devinci.core

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

/**
 * Lecteur iCalendar (RFC 5545) minimal : seulement les VEVENT et les champs utiles.
 * Le format exact de l'export Devinci n'est pas documenté : le lecteur reste tolérant
 * (titre "(TD) Matière" ou "Matière", prof cherché dans la description, lien Zoom n'importe où).
 */
object IcsParser {

    private val dateTime = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss")
    private val dateOnly = DateTimeFormatter.ofPattern("yyyyMMdd")
    private val typePrefix = Regex("^\\s*[\\[(]\\s*([A-Za-zÀ-ÿ]{1,8})\\s*[\\])]\\s*[-:]?\\s*")
    private val codePrefix = Regex("^\\s*\\[([A-Za-z0-9_]{4,})]")
    private val typeSuffix = Regex("\\s*[-–]\\s*(CMo|CM|TD|TP|LV|SP|DS|Projet)\\s*$", RegexOption.IGNORE_CASE)
    private val zoomRegex = Regex("https?://[\\w.-]*zoom\\.us/[^\\s\"'<>\\\\]+", RegexOption.IGNORE_CASE)
    private val teacherRegex = Regex(
        "(?im)^\\s*(?:intervenant\\(?s?\\)?|enseignant\\(?s?\\)?|professeur\\(?s?\\)?|prof|teacher)s?\\s*[:：]\\s*(.+)$"
    )

    fun parse(ics: String, defaultZone: ZoneId = ZoneId.of("Europe/Paris")): List<CourseEvent> {
        val lines = unfold(ics)
        val events = mutableListOf<CourseEvent>()
        var current: MutableMap<String, Pair<Map<String, String>, String>>? = null
        for (line in lines) {
            when {
                line.equals("BEGIN:VEVENT", true) -> current = mutableMapOf()
                line.equals("END:VEVENT", true) -> {
                    current?.let { toEvent(it, defaultZone)?.let(events::add) }
                    current = null
                }
                current != null -> {
                    val colon = indexOfValueColon(line)
                    if (colon <= 0) continue
                    val head = line.substring(0, colon).split(';')
                    val name = head[0].uppercase()
                    val params = head.drop(1).mapNotNull {
                        val eq = it.indexOf('=')
                        if (eq < 0) null else it.substring(0, eq).uppercase() to it.substring(eq + 1).trim('"')
                    }.toMap()
                    if (name !in current) current[name] = params to line.substring(colon + 1)
                }
            }
        }
        return events.sortedBy { it.start }
    }

    /** Les lignes longues sont coupées et continuent par un espace ou une tabulation. */
    private fun unfold(ics: String): List<String> {
        val out = mutableListOf<String>()
        for (raw in ics.replace("\r\n", "\n").replace('\r', '\n').split('\n')) {
            if ((raw.startsWith(" ") || raw.startsWith("\t")) && out.isNotEmpty()) {
                out[out.lastIndex] = out.last() + raw.substring(1)
            } else if (raw.isNotEmpty()) out += raw
        }
        return out
    }

    /** Le ':' qui sépare nom et valeur, en ignorant ceux entre guillemets dans les paramètres. */
    private fun indexOfValueColon(line: String): Int {
        var quoted = false
        for (i in line.indices) {
            when (line[i]) {
                '"' -> quoted = !quoted
                ':' -> if (!quoted) return i
            }
        }
        return -1
    }

    private fun unescape(v: String) = v
        .replace("\\n", "\n").replace("\\N", "\n")
        .replace("\\,", ",").replace("\\;", ";").replace("\\\\", "\\")

    private fun toEvent(p: Map<String, Pair<Map<String, String>, String>>, zone: ZoneId): CourseEvent? {
        val start = p["DTSTART"]?.let { parseDate(it.first, it.second, zone) } ?: return null
        val end = p["DTEND"]?.let { parseDate(it.first, it.second, zone) } ?: start.plusHours(1)
        val rawTitle = unescape(p["SUMMARY"]?.second ?: "").trim()
        val description = unescape(p["DESCRIPTION"]?.second ?: "").trim()
        val location = unescape(p["LOCATION"]?.second ?: "").trim()
        val url = p["URL"]?.second?.trim()

        // Export Devinci (PRODID "ALV SIM") : champs propres TITLE, TYPECOURS, PROF, et SUMMARY = "[CODE]Titre [TYPE]PROF".
        val code = codePrefix.find(rawTitle)?.groupValues?.get(1)
        val devinciTitle = p["TITLE"]?.second?.let(::unescape)?.trim()?.ifEmpty { null }
        val devinciType = p["TYPECOURS"]?.second?.trim()?.ifEmpty { null }
        val devinciProf = p["PROF"]?.second?.let(::unescape)?.trim()?.ifEmpty { null }

        var title = devinciTitle ?: rawTitle
        var type: String? = devinciType
        if (devinciTitle == null && type == null) typePrefix.find(title)?.let { type = it.groupValues[1]; title = title.removeRange(it.range) }
        if (devinciTitle == null && type == null) typeSuffix.find(title)?.let { type = it.groupValues[1]; title = title.removeRange(it.range) }

        val zoom = listOfNotNull(url, location, description, rawTitle)
            .firstNotNullOfOrNull { zoomRegex.find(it)?.value?.trimEnd('.', ',', ')') }
        val teacher = devinciProf ?: teacherRegex.find(description)?.groupValues?.get(1)?.trim()

        return CourseEvent(
            uid = p["UID"]?.second ?: "$rawTitle@$start",
            title = title.trim().ifEmpty { rawTitle },
            type = type,
            start = start,
            end = end,
            location = location,
            teacher = teacher,
            zoomUrl = zoom,
            description = description,
            code = code,
        )
    }

    private fun parseDate(params: Map<String, String>, value: String, zone: ZoneId): ZonedDateTime? = try {
        val v = value.trim()
        when {
            params["VALUE"].equals("DATE", true) || v.length == 8 ->
                LocalDate.parse(v, dateOnly).atStartOfDay(zone)
            v.endsWith("Z") ->
                LocalDateTime.parse(v.dropLast(1), dateTime).atZone(ZoneOffset.UTC).withZoneSameInstant(zone)
            else -> {
                val tz = params["TZID"]?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: zone
                LocalDateTime.parse(v, dateTime).atZone(tz).withZoneSameInstant(zone)
            }
        }
    } catch (e: Exception) {
        null
    }
}
