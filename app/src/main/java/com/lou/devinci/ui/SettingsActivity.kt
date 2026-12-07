package com.lou.devinci.ui

import android.content.Intent
import android.os.Bundle
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.textfield.TextInputEditText
import com.lou.devinci.R
import com.lou.devinci.data.Prefs
import com.lou.devinci.notify.CourseReminders

class SettingsActivity : AppCompatActivity() {
    private lateinit var prefs: Prefs

    private val login = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (it.resultCode == RESULT_OK) Toast.makeText(this, "Connecté à Moodle", Toast.LENGTH_SHORT).show()
        renderMoodle()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)
        prefs = Prefs(this)
        applySystemBarPadding(findViewById(R.id.content))

        val ics = findViewById<TextInputEditText>(R.id.icsUrl)
        val site = findViewById<TextInputEditText>(R.id.moodleSite)
        ics.setText(prefs.icsUrl)
        site.setText(prefs.moodleSite)

        findViewById<MaterialSwitch>(R.id.reminders).apply {
            isChecked = prefs.remindersEnabled
            setOnCheckedChangeListener { _, on ->
                prefs.remindersEnabled = on
                Thread { CourseReminders.schedule(applicationContext) }.start()
            }
        }

        // Essai immédiat de la notification de cours (pop-up en haut de l'écran).
        findViewById<MaterialButton>(R.id.testNotification).setOnClickListener {
            val now = java.time.ZonedDateTime.now(java.time.ZoneId.of("Europe/Paris")).plusMinutes(15).withSecond(0).withNano(0)
            CourseReminders.notifyCourse(
                this,
                com.lou.devinci.core.CourseEvent("test-notification", "Exemple de cours", "TD", now, now.plusMinutes(90), "MTPL-111", null, null, ""),
            )
        }
        // Réglages Android du canal : sur Samsung, « Afficher en fenêtre contextuelle » doit être activé.
        findViewById<MaterialButton>(R.id.notificationSettings).setOnClickListener {
            CourseReminders.ensureChannel(this)
            startActivity(
                Intent(android.provider.Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                    .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, packageName)
                    .putExtra(android.provider.Settings.EXTRA_CHANNEL_ID, CourseReminders.CHANNEL),
            )
        }

        findViewById<MaterialButton>(R.id.moodleLogin).setOnClickListener {
            if (prefs.moodleToken != null) {
                prefs.logoutMoodle()
                renderMoodle()
            } else {
                prefs.moodleSite = site.text.toString().ifBlank { Prefs.DEFAULT_MOODLE_SITE }
                login.launch(Intent(this, LoginActivity::class.java))
            }
        }
        findViewById<MaterialButton>(R.id.save).setOnClickListener {
            prefs.icsUrl = ics.text.toString()
            prefs.moodleSite = site.text.toString().ifBlank { Prefs.DEFAULT_MOODLE_SITE }
            finish()
        }
        renderMoodle()
    }

    private fun renderMoodle() {
        val connected = prefs.moodleToken != null
        findViewById<TextView>(R.id.moodleState).text = if (connected) "✓ Connecté" else "Non connecté"
        findViewById<MaterialButton>(R.id.moodleLogin).text = if (connected) "Se déconnecter" else "Se connecter à Moodle"
    }
}
