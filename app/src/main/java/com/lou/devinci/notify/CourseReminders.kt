package com.lou.devinci.notify

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.lou.devinci.R
import com.lou.devinci.core.Reminders
import com.lou.devinci.data.CalendarRepository
import com.lou.devinci.data.Prefs
import com.lou.devinci.ui.MainActivity
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

/**
 * Notification 15 min avant chaque cours (matière, type, salle, bouton Zoom si lien).
 * Une seule alarme programmée à la fois : quand elle sonne, on affiche la notification et on programme la suivante.
 * Reprogrammé à chaque actualisation de l'EDT et au redémarrage du téléphone.
 */
object CourseReminders {
    /** Canal "urgent" (pop-up en haut de l'écran, son, vibration). L'ancien canal "cours" est supprimé. */
    const val CHANNEL = "cours_urgent"
    private const val OLD_CHANNEL = "cours"
    private const val REQUEST = 1515

    fun schedule(context: Context) {
        val alarms = context.getSystemService(AlarmManager::class.java)
        val pi = PendingIntent.getBroadcast(
            context, REQUEST, Intent(context, ReminderReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        alarms.cancel(pi)
        val prefs = Prefs(context)
        if (!prefs.remindersEnabled) return
        val events = CalendarRepository(context, prefs).cached()
        val batch = Reminders.next(events, ZonedDateTime.now(ZoneId.of("Europe/Paris"))) ?: return
        val time = batch.at.toInstant().toEpochMilli()
        if (Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms()) {
            alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, pi)
        } else {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, pi) // à quelques minutes près
        }
    }

    /** Affiche les cours qui commencent dans ~15 min, puis programme le rappel suivant. */
    fun fire(context: Context) {
        val prefs = Prefs(context)
        val now = ZonedDateTime.now(ZoneId.of("Europe/Paris"))
        val events = CalendarRepository(context, prefs).cached()
        val soon = events.filter { !it.isReservation && it.start.isAfter(now.minusMinutes(1)) && !it.start.isAfter(now.plusMinutes(20)) }
        for (e in soon) notifyCourse(context, e)
        schedule(context)
    }

    /** Notification d'un cours, en pop-up tout en haut de l'écran (aussi utilisée par « Tester » dans les réglages). */
    fun notifyCourse(context: Context, e: com.lou.devinci.core.CourseEvent) {
        ensureChannel(context)
        val hour = DateTimeFormatter.ofPattern("HH:mm")
        run {
            val open = PendingIntent.getActivity(
                context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            val room = e.location.ifBlank { "salle non précisée" }
            val n = NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle("${e.type?.let { "($it) " } ?: ""}${e.title} à ${e.start.format(hour)}")
                .setContentText(if (e.isRemote) "À distance · $room" else "Salle $room")
                .setStyle(NotificationCompat.BigTextStyle().bigText(
                    listOfNotNull(if (e.isRemote) "À distance · $room" else "Salle $room", e.teacher, "${e.start.format(hour)} — ${e.end.format(hour)}").joinToString("\n"),
                ))
                .setContentIntent(open)
                .setAutoCancel(true)
                .setCategory(NotificationCompat.CATEGORY_EVENT)
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setDefaults(NotificationCompat.DEFAULT_ALL)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setWhen(e.start.toInstant().toEpochMilli())
                .setShowWhen(true)
            e.zoomUrl?.let { url ->
                val zoom = PendingIntent.getActivity(context, e.uid.hashCode(), Intent(Intent.ACTION_VIEW, Uri.parse(url)), PendingIntent.FLAG_IMMUTABLE)
                n.addAction(0, "Rejoindre Zoom", zoom)
            }
            try {
                NotificationManagerCompat.from(context).notify(e.uid.hashCode(), n.build())
            } catch (se: SecurityException) {
                // Notifications refusées dans les réglages Android : rien à afficher.
            }
        }
    }

    fun ensureChannel(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        // L'importance d'un canal ne peut plus changer une fois créé : on en crée un nouveau, en priorité haute.
        if (nm.getNotificationChannel(OLD_CHANNEL) != null) nm.deleteNotificationChannel(OLD_CHANNEL)
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, "Cours dans 15 min (urgent)", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "Pop-up en haut de l'écran avant chaque cours, avec la salle"
                    enableVibration(true)
                    vibrationPattern = longArrayOf(0, 300, 200, 300)
                    enableLights(true)
                    lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
                },
            )
        }
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        Thread {
            try { CourseReminders.fire(context) } finally { pending.finish() }
        }.start()
    }
}

/** Au redémarrage du téléphone (ou après une mise à jour de l'appli), les alarmes sont perdues : on reprogramme. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        Thread {
            try { CourseReminders.schedule(context) } finally { pending.finish() }
        }.start()
    }
}
