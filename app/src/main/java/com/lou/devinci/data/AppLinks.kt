package com.lou.devinci.data

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast

/** Ouvre les applis officielles, ou leur site si l'appli n'est pas installée. */
object AppLinks {

    data class App(val label: String, val packages: List<String>, val labelHint: String?, val fallbackUrl: String)

    val OUTLOOK = App("Mail", listOf("com.microsoft.office.outlook"), null, "https://outlook.office.com/mail/")
    val TEAMS = App("Teams", listOf("com.microsoft.teams"), "teams", "https://teams.microsoft.com/")
    val ZOOM = App("Zoom", listOf("us.zoom.videomeetings"), null, "https://zoom.us/")
    val VIVA_ENGAGE = App("Viva Engage", listOf("com.yammer.v1"), "engage", "https://engage.cloud.microsoft/")

    /** Nom de paquet de myDevinci inconnu : on cherche une appli installée dont le nom contient "devinci". */
    val MY_DEVINCI = App("myDevinci", emptyList(), "devinci", "https://my.devinci.fr/")

    fun open(context: Context, app: App) {
        val pm = context.packageManager
        val launch = app.packages.firstNotNullOfOrNull { pm.getLaunchIntentForPackage(it) }
            ?: app.labelHint?.let { findByLabel(context, it) }
        if (launch != null) {
            context.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } else {
            openUrl(context, app.fallbackUrl)
        }
    }

    private fun findByLabel(context: Context, hint: String): Intent? {
        val pm = context.packageManager
        val main = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val found = pm.queryIntentActivities(main, PackageManager.MATCH_ALL)
            .filter { it.activityInfo.packageName != context.packageName }
            .firstOrNull { it.loadLabel(pm).toString().contains(hint, ignoreCase = true) }
            ?: return null
        return pm.getLaunchIntentForPackage(found.activityInfo.packageName)
    }

    fun openUrl(context: Context, url: String) {
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(context, "Aucune appli pour ouvrir ce lien", Toast.LENGTH_SHORT).show()
        }
    }
}
