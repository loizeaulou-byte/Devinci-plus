package com.lou.devinci.core

/** D'où vient une info : appli Teams, appli Outlook, ou Viva Engage (appli ou mail de notification). */
enum class InfoSource(val label: String) { TEAMS("Teams"), MAIL("Mail"), ENGAGE("Viva Engage") }

/** Une info importante lue dans une notification (Teams, Outlook, Viva Engage). */
data class InfoItem(
    val id: String,
    val source: InfoSource,
    val title: String,
    val text: String,
    val postedAt: Long,
    val packageName: String,
)

/**
 * Logique pure du fil « Infos importantes » : tri des notifications, doublons, ménage.
 * Exemple : notification Outlook « Viva Engage » / « Nouveau post dans ESILV A1 » -> InfoSource.ENGAGE.
 */
object InfoFeed {
    const val TEAMS_PKG = "com.microsoft.teams"
    const val OUTLOOK_PKG = "com.microsoft.office.outlook"
    const val ENGAGE_PKG = "com.yammer.v1"
    val PACKAGES = setOf(TEAMS_PKG, OUTLOOK_PKG, ENGAGE_PKG)

    const val MAX_ITEMS = 80
    const val MAX_AGE_MS = 14L * 24 * 3600 * 1000

    private val engageMail = Regex("viva engage|yammer|engage\\.cloud\\.microsoft", RegexOption.IGNORE_CASE)

    /** Textes de service à ne pas garder (synchro, résumés « 3 nouveaux messages », appels en cours…). */
    private val noise = Regex(
        "^(\\d+ (nouveaux|new) (messages?|e-?mails?|notifications?)|synchronisation|checking for new|recherche de nouveaux|appel en cours|ongoing call)",
        RegexOption.IGNORE_CASE,
    )

    /** Source d'une notification, ou null si elle ne nous intéresse pas. */
    fun classify(packageName: String, title: String, text: String): InfoSource? = when (packageName) {
        TEAMS_PKG -> InfoSource.TEAMS
        ENGAGE_PKG -> InfoSource.ENGAGE
        OUTLOOK_PKG -> if (engageMail.containsMatchIn(title) || engageMail.containsMatchIn(text)) InfoSource.ENGAGE else InfoSource.MAIL
        else -> null
    }

    fun isNoise(title: String, text: String): Boolean =
        (title.isBlank() && text.isBlank()) || noise.containsMatchIn(text.trim()) || noise.containsMatchIn(title.trim())

    /**
     * Ajoute [item] au fil : même titre + même texte = même info (une notification mise à jour n'est pas une nouvelle info).
     * Garde les [MAX_ITEMS] plus récentes de moins de 14 jours, la plus récente en premier.
     */
    fun add(feed: List<InfoItem>, item: InfoItem, now: Long): List<InfoItem> {
        val sameKey = { o: InfoItem -> o.source == item.source && o.title == item.title && o.text == item.text }
        val existing = feed.firstOrNull(sameKey)
        val merged = if (existing != null) feed else feed + item
        return prune(merged, now)
    }

    fun prune(feed: List<InfoItem>, now: Long): List<InfoItem> =
        feed.filter { now - it.postedAt <= MAX_AGE_MS }.sortedByDescending { it.postedAt }.take(MAX_ITEMS)

    /** Texte court d'une info : « Il y a 5 min », « Hier », « lun. 14:05 »… (pour l'accueil). */
    fun ago(postedAt: Long, now: Long): String {
        val min = (now - postedAt) / 60000
        return when {
            min < 1 -> "À l'instant"
            min < 60 -> "Il y a $min min"
            min < 24 * 60 -> "Il y a ${min / 60} h"
            min < 48 * 60 -> "Hier"
            else -> "Il y a ${min / (24 * 60)} j"
        }
    }
}
