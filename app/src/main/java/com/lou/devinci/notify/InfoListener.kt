package com.lou.devinci.notify

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.os.Parcelable
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.lou.devinci.core.InfoFeed
import com.lou.devinci.core.InfoItem
import com.lou.devinci.data.InfoStore

/**
 * Lit les notifications de Teams, Outlook et Viva Engage (et seulement elles) pour remplir
 * « Infos importantes » sur l'accueil. Android demande ton accord une fois (Accès aux notifications).
 * Rien n'est envoyé hors du téléphone ; les notifications d'origine restent affichées comme avant.
 */
class InfoListener : NotificationListenerService() {

    override fun onListenerConnected() {
        // Rattrape les notifications déjà affichées au moment où l'accès est donné.
        runCatching { activeNotifications?.forEach { handle(it) } }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        runCatching { handle(sbn) }
    }

    private fun handle(sbn: StatusBarNotification) {
        if (sbn.packageName !in InfoFeed.PACKAGES) return
        val n = sbn.notification ?: return
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return // résumé d'un groupe : les vraies notifications arrivent à part
        if (n.flags and Notification.FLAG_ONGOING_EVENT != 0) return // appel en cours, synchro…
        val (title, text) = read(n.extras)
        if (InfoFeed.isNoise(title, text)) return
        val source = InfoFeed.classify(sbn.packageName, title, text) ?: return
        val item = InfoItem("${sbn.key}|${sbn.postTime}", source, title, text, sbn.postTime, sbn.packageName)
        InfoStore.add(applicationContext, item, n.contentIntent)
    }

    /** Titre et texte d'une notification, y compris le dernier message d'une conversation (Teams). */
    private fun read(extras: Bundle): Pair<String, String> {
        val title = (extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)
            ?: extras.getCharSequence(Notification.EXTRA_TITLE_BIG)
            ?: extras.getCharSequence(Notification.EXTRA_TITLE))?.toString()?.trim().orEmpty()
        val messages = messages(extras)
        val last = messages.lastOrNull()
        val text = when {
            last != null -> {
                val sender = last.getCharSequence("sender")?.toString()
                val body = last.getCharSequence("text")?.toString().orEmpty()
                if (sender != null && sender != title) "$sender : $body" else body
            }
            else -> (extras.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: extras.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty()
        }
        return title to text.trim()
    }

    @Suppress("DEPRECATION")
    private fun messages(extras: Bundle): List<Bundle> {
        val arr: Array<out Parcelable>? = if (Build.VERSION.SDK_INT >= 33)
            extras.getParcelableArray(Notification.EXTRA_MESSAGES, Parcelable::class.java)
        else extras.getParcelableArray(Notification.EXTRA_MESSAGES)
        return arr?.filterIsInstance<Bundle>().orEmpty()
    }

    companion object {
        fun isEnabled(context: Context): Boolean {
            val flat = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners") ?: return false
            val me = ComponentName(context, InfoListener::class.java)
            return flat.split(':').any { ComponentName.unflattenFromString(it) == me }
        }
    }
}
