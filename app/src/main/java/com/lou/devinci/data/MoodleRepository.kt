package com.lou.devinci.data

import android.content.Context
import com.lou.devinci.core.CourseEvent
import com.lou.devinci.core.CourseMatcher
import com.lou.devinci.core.MoodleCourse
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Liste des cours Moodle (avec copie locale) et lien entre un créneau de l'EDT et son cours. */
class MoodleRepository(private val context: Context, private val prefs: Prefs) {
    private val cache get() = File(context.filesDir, "moodle_courses.json")

    val isConnected: Boolean get() = prefs.moodleToken != null

    fun client(): MoodleClient? = prefs.moodleToken?.let { MoodleClient(prefs.moodleSite, it) }

    fun cachedCourses(): List<MoodleCourse> = runCatching {
        val a = JSONArray(cache.readText())
        (0 until a.length()).map { a.getJSONObject(it) }
            .map { MoodleCourse(it.getLong("id"), it.getString("full"), it.getString("short"), it.optString("idnumber")) }
    }.getOrDefault(emptyList())

    fun refreshCourses(): List<MoodleCourse> {
        val c = client() ?: return emptyList()
        if (prefs.moodleUserId == 0L) {
            val info = c.siteInfo()
            prefs.moodleUserId = info.userId
            prefs.firstName = info.firstName
        }
        val courses = c.courses(prefs.moodleUserId)
        val a = JSONArray()
        courses.forEach { a.put(JSONObject().put("id", it.id).put("full", it.fullName).put("short", it.shortName).put("idnumber", it.idNumber)) }
        cache.writeText(a.toString())
        return courses
    }

    fun courseFor(event: CourseEvent, courses: List<MoodleCourse>): MoodleCourse? = courseFor(event.title, event.code, courses)

    fun courseFor(title: String, code: String?, courses: List<MoodleCourse>): MoodleCourse? {
        prefs.courseOverride(title)?.let { id -> courses.firstOrNull { it.id == id }?.let { return it } }
        return CourseMatcher.match(title, courses, code)
    }

    /**
     * Lien Zoom d'un cours à distance (CMo) : absent de l'EDT, on le cherche dans le module Moodle
     * (activité Zoom ou lien vers zoom.us).
     */
    fun findZoomLink(courseId: Long): String? {
        val items = client()?.contents(courseId) ?: return null
        val zoom = items.firstOrNull { it.modName == "zoom" }
            ?: items.firstOrNull { (it.fileUrl ?: it.viewUrl ?: "").contains("zoom", ignoreCase = true) }
            ?: items.firstOrNull { it.name.contains("zoom", ignoreCase = true) }
        return zoom?.let { if (it.modName == "url") it.fileUrl ?: it.viewUrl else it.viewUrl }
    }

    private val annCache get() = File(context.filesDir, "announcements.json")

    fun cachedAnnouncements(): List<MoodleAnnouncement> = runCatching {
        val a = JSONArray(annCache.readText())
        (0 until a.length()).map { a.getJSONObject(it) }.map {
            MoodleAnnouncement(it.getLong("id"), it.getLong("course"), it.getString("subject"), it.getString("message"), it.getLong("posted"))
        }
    }.getOrDefault(emptyList())

    fun refreshAnnouncements(courses: List<MoodleCourse>): List<MoodleAnnouncement> {
        val c = client() ?: return emptyList()
        val list = c.announcements(courses.map { it.id })
        val a = JSONArray()
        list.forEach {
            a.put(JSONObject().put("id", it.id).put("course", it.courseId).put("subject", it.subject).put("message", it.message).put("posted", it.posted))
        }
        annCache.writeText(a.toString())
        return list
    }

    /** Ouvre le cours sur Moodle, si possible déjà connecté dans le navigateur. */
    fun openOnMoodle(courseId: Long, onUrl: (String) -> Unit) {
        val c = client() ?: return
        val target = c.courseUrl(courseId)
        val priv = prefs.moodlePrivateToken
        val url = if (priv != null && prefs.moodleUserId > 0) c.autologinUrl(priv, prefs.moodleUserId, target) else null
        onUrl(url ?: target)
    }
}
