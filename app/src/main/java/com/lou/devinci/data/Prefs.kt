package com.lou.devinci.data

import android.content.Context
import com.lou.devinci.core.Assessment
import com.lou.devinci.core.DocumentCategory
import org.json.JSONArray
import org.json.JSONObject
import java.time.ZonedDateTime
import com.lou.devinci.core.Text

/**
 * Réglages et jetons, stockés dans l'espace privé de l'appli (illisible par les autres applis).
 * Aucun mot de passe n'est enregistré : seulement le lien iCal et le jeton Moodle.
 */
class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("devinci", Context.MODE_PRIVATE)

    var icsUrl: String
        get() = sp.getString("ics_url", "") ?: ""
        set(v) = sp.edit().putString("ics_url", v.trim()).apply()

    var moodleSite: String
        get() = sp.getString("moodle_site", DEFAULT_MOODLE_SITE) ?: DEFAULT_MOODLE_SITE
        set(v) = sp.edit().putString("moodle_site", v.trim()).apply()

    var moodleToken: String?
        get() = sp.getString("moodle_token", null)
        set(v) = sp.edit().putString("moodle_token", v).apply()

    var moodlePrivateToken: String?
        get() = sp.getString("moodle_private_token", null)
        set(v) = sp.edit().putString("moodle_private_token", v).apply()

    var moodleUserId: Long
        get() = sp.getLong("moodle_user_id", 0)
        set(v) = sp.edit().putLong("moodle_user_id", v).apply()

    var firstName: String
        get() = sp.getString("first_name", "") ?: ""
        set(v) = sp.edit().putString("first_name", v).apply()

    fun logoutMoodle() = sp.edit()
        .remove("moodle_token").remove("moodle_private_token").remove("moodle_user_id").apply()

    /** Cours Moodle choisi à la main pour un titre de l'EDT (prioritaire sur le rapprochement automatique). */
    fun courseOverride(eventTitle: String): Long? =
        sp.getLong("match_" + Text.normalize(eventTitle), -1).takeIf { it > 0 }

    fun setCourseOverride(eventTitle: String, courseId: Long) =
        sp.edit().putLong("match_" + Text.normalize(eventTitle), courseId).apply()

    /** Catégorie choisie à la main pour un document Moodle (appui long). */
    fun categoryOverride(moduleId: Long): DocumentCategory? =
        sp.getString("cat_$moduleId", null)?.let { runCatching { DocumentCategory.valueOf(it) }.getOrNull() }

    fun setCategoryOverride(moduleId: Long, category: DocumentCategory) =
        sp.edit().putString("cat_$moduleId", category.name).apply()

    /** Notification 15 min avant chaque cours. */
    var remindersEnabled: Boolean
        get() = sp.getBoolean("reminders", true)
        set(v) = sp.edit().putBoolean("reminders", v).apply()

    /** Dernier état de l'appel lu sur la page de l'école pour un cours (UID de l'EDT). */
    fun attendanceState(uid: String): String? = sp.getString("appel_$uid", null)
    fun setAttendanceState(uid: String, state: String) = sp.edit().putString("appel_$uid", state).apply()

    /** Épreuves ajoutées depuis une annonce Moodle. */
    var manualAssessments: List<Assessment>
        get() = runCatching {
            val a = JSONArray(sp.getString("manual_assessments", "[]"))
            (0 until a.length()).map { a.getJSONObject(it) }.map {
                Assessment(
                    ZonedDateTime.parse(it.getString("date")), it.getString("title"),
                    it.optString("code").ifEmpty { null }, Assessment.Kind.valueOf(it.getString("kind")),
                )
            }
        }.getOrDefault(emptyList())
        set(v) {
            val a = JSONArray()
            v.forEach { a.put(JSONObject().put("date", it.date.toString()).put("title", it.title).put("code", it.code ?: "").put("kind", it.kind.name)) }
            sp.edit().putString("manual_assessments", a.toString()).apply()
        }

    /** Créneaux de travail que tu as déplacés ou rallongés (clé : [com.lou.devinci.core.StudyEdits.key]). */
    val studyEdits: Map<String, com.lou.devinci.core.SlotEdit>
        get() = runCatching {
            val o = JSONObject(sp.getString("study_edits", "{}"))
            o.keys().asSequence().associateWith { k ->
                val v = o.getJSONObject(k)
                com.lou.devinci.core.SlotEdit(ZonedDateTime.parse(v.getString("start")), v.getInt("minutes"))
            }
        }.getOrDefault(emptyMap())

    /** [edit] null : le créneau revient à la place proposée par l'appli. */
    fun setStudyEdit(key: String, edit: com.lou.devinci.core.SlotEdit?) {
        val o = runCatching { JSONObject(sp.getString("study_edits", "{}")) }.getOrDefault(JSONObject())
        if (edit == null) o.remove(key) else o.put(key, JSONObject().put("start", edit.start.toString()).put("minutes", edit.minutes))
        sp.edit().putString("study_edits", o.toString()).apply()
    }

    /** Tes propres séances de révision (bouton « + » de l'emploi du temps). */
    var ownSessions: List<com.lou.devinci.core.OwnSession>
        get() = runCatching {
            val a = JSONArray(sp.getString("own_sessions", "[]"))
            (0 until a.length()).map { a.getJSONObject(it) }.map {
                com.lou.devinci.core.OwnSession(
                    it.getString("id"), ZonedDateTime.parse(it.getString("start")), it.getInt("minutes"),
                    if (it.optString("examDate").isEmpty()) null else Assessment(
                        ZonedDateTime.parse(it.getString("examDate")), it.getString("title"),
                        it.optString("code").ifEmpty { null }, Assessment.Kind.valueOf(it.getString("kind")),
                    ),
                    it.optString("label").ifEmpty { null },
                )
            }
        }.getOrDefault(emptyList())
        set(v) {
            val a = JSONArray()
            v.forEach {
                val o = JSONObject().put("id", it.id).put("start", it.start.toString()).put("minutes", it.minutes)
                    .put("label", it.label ?: "")
                it.assessment?.let { x ->
                    o.put("examDate", x.date.toString()).put("title", x.title).put("code", x.code ?: "").put("kind", x.kind.name)
                }
                a.put(o)
            }
            sp.edit().putString("own_sessions", a.toString()).apply()
        }

    /** Créneaux proposés par l'appli que tu as supprimés (clés [com.lou.devinci.core.StudyEdits.key]). */
    var removedSlots: Set<String>
        get() = sp.getStringSet("removed_slots", emptySet())?.toSet() ?: emptySet()
        set(v) = sp.edit().putStringSet("removed_slots", v).apply()

    /** Annonces traitées (ajoutées ou ignorées) : on ne les propose plus. */
    fun isAnnouncementHandled(id: Long) = sp.getBoolean("ann_$id", false)
    fun setAnnouncementHandled(id: Long) = sp.edit().putBoolean("ann_$id", true).apply()

    companion object {
        /** Adresse supposée de Devinci Learning : modifiable dans les réglages si elle est différente. */
        const val DEFAULT_MOODLE_SITE = "https://learning.devinci.fr"
        /** Liste des présences de my.devinci.fr (le cours du moment y a son bouton de validation). */
        const val ATTENDANCE_URL = "https://my.devinci.fr/student/presences"
    }
}
