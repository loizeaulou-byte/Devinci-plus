package com.lou.devinci.data

import android.app.PendingIntent
import android.content.Context
import com.lou.devinci.core.InfoFeed
import com.lou.devinci.core.InfoItem
import com.lou.devinci.core.InfoSource
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Fil « Infos importantes », gardé dans un fichier privé de l'appli (rien n'est envoyé ailleurs).
 * Les actions des notifications (ouvrir la conversation Teams, le mail…) restent en mémoire tant que l'appli tourne.
 */
object InfoStore {
    private val lock = Any()
    private val actions = mutableMapOf<String, PendingIntent>()
    var onChange: (() -> Unit)? = null

    private fun file(context: Context) = File(context.filesDir, "infos.json")

    fun load(context: Context): List<InfoItem> = synchronized(lock) {
        val f = file(context)
        if (!f.exists()) return emptyList()
        val arr = runCatching { JSONArray(f.readText()) }.getOrNull() ?: return emptyList()
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val src = runCatching { InfoSource.valueOf(o.optString("source")) }.getOrNull() ?: return@mapNotNull null
            InfoItem(o.optString("id"), src, o.optString("title"), o.optString("text"), o.optLong("postedAt"), o.optString("pkg"))
        }
    }

    private fun save(context: Context, items: List<InfoItem>) {
        val arr = JSONArray()
        items.forEach {
            arr.put(JSONObject().put("id", it.id).put("source", it.source.name).put("title", it.title)
                .put("text", it.text).put("postedAt", it.postedAt).put("pkg", it.packageName))
        }
        file(context).writeText(arr.toString())
    }

    fun add(context: Context, item: InfoItem, action: PendingIntent?) {
        synchronized(lock) {
            val feed = InfoFeed.add(load(context), item, System.currentTimeMillis())
            save(context, feed)
            if (action != null) actions[item.id] = action
        }
        onChange?.invoke()
    }

    fun remove(context: Context, id: String) = synchronized(lock) {
        save(context, load(context).filterNot { it.id == id }); actions.remove(id)
    }

    fun clear(context: Context) = synchronized(lock) { save(context, emptyList()); actions.clear() }

    fun action(id: String): PendingIntent? = synchronized(lock) { actions[id] }
}
