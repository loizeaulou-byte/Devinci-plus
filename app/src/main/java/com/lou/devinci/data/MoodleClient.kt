package com.lou.devinci.data

import com.lou.devinci.core.MoodleCourse
import com.lou.devinci.core.MoodleLogin
import org.json.JSONArray
import org.json.JSONObject

/** Un élément d'une page de cours Moodle (fichier, dossier, lien, devoir, quiz…). */
data class MoodleItem(
    val id: Long,
    val name: String,
    val section: String,
    val modName: String,
    val viewUrl: String?,
    val fileUrl: String?,
    val fileCount: Int,
    /** Date d'ajout du premier fichier (secondes Unix), 0 si inconnue. */
    val added: Long = 0,
)

/** Message du forum "Annonces" d'un cours. */
data class MoodleAnnouncement(
    val id: Long,
    val courseId: Long,
    val subject: String,
    val message: String,
    /** Secondes Unix. */
    val posted: Long,
)

class MoodleException(message: String) : Exception(message)

/**
 * Appels à l'API "web services" de Moodle, celle de l'appli mobile officielle.
 * Doc : https://docs.moodle.org/dev/Web_service_API_functions
 */
class MoodleClient(site: String, private val token: String) {
    private val base = MoodleLogin.cleanSite(site)

    private fun call(function: String, params: Map<String, String> = emptyMap()): Any {
        val body = Http.postForm(
            "$base/webservice/rest/server.php",
            params + mapOf("wstoken" to token, "wsfunction" to function, "moodlewsrestformat" to "json"),
        )
        val trimmed = body.trim()
        if (trimmed.startsWith("{")) {
            val o = JSONObject(trimmed)
            if (o.has("exception") || o.has("errorcode")) {
                throw MoodleException(o.optString("message", o.optString("errorcode", "Erreur Moodle")))
            }
            return o
        }
        return JSONArray(trimmed)
    }

    data class SiteInfo(val userId: Long, val firstName: String)

    fun siteInfo(): SiteInfo {
        val o = call("core_webservice_get_site_info") as JSONObject
        return SiteInfo(o.getLong("userid"), o.optString("firstname"))
    }

    fun courses(userId: Long): List<MoodleCourse> {
        val a = call("core_enrol_get_users_courses", mapOf("userid" to userId.toString())) as JSONArray
        return (0 until a.length()).map { a.getJSONObject(it) }.map {
            MoodleCourse(it.getLong("id"), it.optString("fullname"), it.optString("shortname"), it.optString("idnumber"))
        }.sortedBy { it.fullName.lowercase() }
    }

    fun contents(courseId: Long): List<MoodleItem> {
        val sections = call("core_course_get_contents", mapOf("courseid" to courseId.toString())) as JSONArray
        val items = mutableListOf<MoodleItem>()
        for (i in 0 until sections.length()) {
            val s = sections.getJSONObject(i)
            val sectionName = s.optString("name")
            val modules = s.optJSONArray("modules") ?: continue
            for (j in 0 until modules.length()) {
                val m = modules.getJSONObject(j)
                val mod = m.optString("modname")
                if (mod == "label" || m.optInt("uservisible", 1) == 0) continue
                val files = m.optJSONArray("contents")
                val firstFile = files?.takeIf { it.length() > 0 }?.getJSONObject(0)
                items += MoodleItem(
                    id = m.getLong("id"),
                    name = m.optString("name"),
                    section = sectionName,
                    modName = mod,
                    viewUrl = m.optString("url").ifBlank { null },
                    fileUrl = firstFile?.optString("fileurl")?.ifBlank { null }?.let(::withToken),
                    fileCount = files?.length() ?: 0,
                    added = firstFile?.let { maxOf(it.optLong("timecreated"), it.optLong("timemodified")) } ?: 0,
                )
            }
        }
        return items
    }

    /** Derniers messages des forums "Annonces" des cours donnés (2 appels + 1 par cours). */
    fun announcements(courseIds: List<Long>, perForum: Int = 10): List<MoodleAnnouncement> {
        if (courseIds.isEmpty()) return emptyList()
        val params = courseIds.mapIndexed { i, id -> "courseids[$i]" to id.toString() }.toMap()
        val forums = call("mod_forum_get_forums_by_courses", params) as JSONArray
        val out = mutableListOf<MoodleAnnouncement>()
        for (i in 0 until forums.length()) {
            val f = forums.getJSONObject(i)
            if (f.optString("type") != "news") continue
            val r = runCatching {
                call("mod_forum_get_forum_discussions", mapOf("forumid" to f.getLong("id").toString(), "page" to "0", "perpage" to perForum.toString()))
            }.getOrNull() as? JSONObject ?: continue
            val d = r.optJSONArray("discussions") ?: continue
            for (j in 0 until d.length()) {
                val m = d.getJSONObject(j)
                out += MoodleAnnouncement(
                    id = m.optLong("discussion", m.optLong("id")),
                    courseId = f.getLong("course"),
                    subject = m.optString("name", m.optString("subject")),
                    message = m.optString("message"),
                    posted = m.optLong("created", m.optLong("timemodified")),
                )
            }
        }
        return out
    }

    /** Les fichiers Moodle (pluginfile) exigent le jeton dans l'adresse pour être téléchargés. */
    private fun withToken(fileUrl: String): String =
        if (!fileUrl.contains("pluginfile.php")) fileUrl // lien externe (activité "URL") : tel quel
        else fileUrl + (if (fileUrl.contains('?')) "&" else "?") + "token=" + Http.enc(token)

    /**
     * Adresse qui ouvre [target] dans le navigateur déjà connecté (sans te redemander tes identifiants).
     * Moodle limite cette fonction (environ une fois toutes les 6 minutes) : null si refusé.
     */
    fun autologinUrl(privateToken: String, userId: Long, target: String): String? = try {
        val o = call("tool_mobile_get_autologin_key", mapOf("privatetoken" to privateToken)) as JSONObject
        val key = o.getString("key")
        o.getString("autologinurl") + "?userid=$userId&key=${Http.enc(key)}&urltogo=${Http.enc(target)}"
    } catch (e: Exception) {
        null
    }

    fun courseUrl(courseId: Long) = "$base/course/view.php?id=$courseId"
}
