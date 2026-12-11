package com.lou.devinci.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.webkit.CookieManager
import android.webkit.GeolocationPermissions
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.android.material.button.MaterialButton
import com.lou.devinci.R
import com.lou.devinci.core.AttendanceText
import com.lou.devinci.core.CourseEvent
import com.lou.devinci.data.Prefs
import java.time.format.DateTimeFormatter

/**
 * Validation de TA présence au cours en cours, en un appui, sur la vraie page de l'école.
 *
 * L'appli ouvre my.devinci.fr/student/presences avec ta session (connexion officielle de l'école),
 * trouve la ligne du cours en cours (heure de début ou titre), ouvre sa page et appuie UNE fois sur le bouton
 * de validation de l'école, comme tu le ferais. Les contrôles de l'école restent actifs : si la page demande ta
 * position, un code ou une connexion, elle s'affiche et c'est à toi de répondre. Rien ne se fait sans ton appui,
 * et rien hors du créneau du cours (le bouton n'apparaît que sur la carte « Cours actuel »).
 */
class AttendanceActivity : AppCompatActivity() {
    private lateinit var web: WebView
    private lateinit var status: TextView
    private val handler = Handler(Looper.getMainLooper())

    private var courseUid: String? = null
    private var courseTitle: String? = null
    private var startTime: String? = null
    private var step = Step.FIND_COURSE
    private var attempts = 0

    private enum class Step { FIND_COURSE, CLICK_BUTTON, READ_RESULT, DONE }

    private var pendingGeo: Pair<String, GeolocationPermissions.Callback>? = null
    private val askLocation = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        val granted = result.values.any { it }
        pendingGeo?.let { (origin, cb) -> cb.invoke(origin, granted, false) }
        pendingGeo = null
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        courseUid = intent.getStringExtra(EXTRA_UID)
        courseTitle = intent.getStringExtra(EXTRA_TITLE)
        startTime = intent.getStringExtra(EXTRA_START)
        if (courseTitle == null) step = Step.DONE // ouverture simple de la page, sans validation

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(getColor(R.color.bg))
        }
        status = TextView(this).apply {
            setPadding(dp(16), dp(12), dp(16), dp(12))
            textSize = 16f
            setTextColor(getColor(R.color.text_primary))
            setBackgroundResource(R.drawable.card_current_bg)
            text = if (courseTitle != null) "Validation de l'appel : $courseTitle…" else "Page des présences"
        }
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(8), dp(4), dp(8), dp(4))
        }
        val progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply { isIndeterminate = true }
        web = WebView(this)
        bar.addView(MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            text = "Recharger"
            setOnClickListener { web.reload() }
        })
        root.addView(status, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            setMargins(dp(8), dp(8), dp(8), 0)
        })
        root.addView(bar)
        root.addView(progress, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(4)))
        root.addView(web, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(root)
        applySystemBarPadding(root)

        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(web, true)
        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        web.settings.setGeolocationEnabled(true)
        web.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val url = request.url.toString()
                return !(url.startsWith("https://") || url.startsWith("http://")) // msauth://, intent://… ignorés
            }
            override fun onPageFinished(view: WebView, url: String) {
                progress.visibility = View.GONE
                CookieManager.getInstance().flush()
                attempts = 0
                scheduleStep(800)
            }
        }
        web.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView, newProgress: Int) {
                progress.visibility = if (newProgress < 100) View.VISIBLE else View.GONE
            }
            override fun onGeolocationPermissionsShowPrompt(origin: String, callback: GeolocationPermissions.Callback) {
                val has = ContextCompat.checkSelfPermission(this@AttendanceActivity, Manifest.permission.ACCESS_FINE_LOCATION) ==
                    PackageManager.PERMISSION_GRANTED
                if (has) callback.invoke(origin, true, false)
                else {
                    pendingGeo = origin to callback
                    askLocation.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                }
            }
        }
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (web.canGoBack()) web.goBack() else finish()
            }
        })
        web.loadUrl(Prefs.ATTENDANCE_URL)
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    private fun scheduleStep(delay: Long) {
        if (step == Step.DONE) return
        handler.removeCallbacksAndMessages(null)
        handler.postDelayed({ runStep() }, delay)
    }

    /** Réessaie quelques fois (pages qui se chargent en JavaScript), puis rend la main en affichant la page. */
    private fun retryOrGiveUp(message: String) {
        if (++attempts <= 6) scheduleStep(1000) else finish(message)
    }

    private fun finish(message: String) {
        step = Step.DONE
        status.text = message
    }

    /** Résultat lu sur la page : mémorisé pour le gros bouton de la carte ; si validé, retour à l'accueil. */
    private fun finish(state: AttendanceText.State) {
        finish(state.message)
        courseUid?.let { Prefs(this).setAttendanceState(it, state.name) }
        if (state == AttendanceText.State.VALIDATED) handler.postDelayed({ finish() }, 1500)
    }

    private fun runStep() {
        val url = web.url ?: return
        if (!url.contains("my.devinci.fr")) {
            // Page de connexion de l'école (Microsoft…) : c'est à toi de te connecter, la suite reprendra seule.
            status.text = "Connecte-toi avec ton compte école, la validation continuera ensuite."
            return
        }
        when (step) {
            Step.FIND_COURSE -> {
                if (Regex("/student/presences/\\d+").containsMatchIn(url)) { step = Step.CLICK_BUTTON; runStep(); return }
                web.evaluateJavascript(AttendanceScripts.findCourseJs(startTime ?: "", courseTitle ?: "")) { raw ->
                    val href = AttendanceScripts.decode(raw)
                    if (href.isNullOrBlank()) retryOrGiveUp("Cours « $courseTitle » introuvable dans la liste des présences : choisis-le ci-dessous.")
                    else {
                        step = Step.CLICK_BUTTON
                        status.text = "Cours trouvé, ouverture de l'appel…"
                        web.loadUrl(href)
                    }
                }
            }
            Step.CLICK_BUTTON -> web.evaluateJavascript(AttendanceScripts.CLICK_JS) { raw ->
                val res = AttendanceScripts.decode(raw) ?: ""
                when {
                    res == "clicked" -> {
                        step = Step.READ_RESULT
                        status.text = "Validation envoyée, vérification…"
                        attempts = 0
                        scheduleStep(2500)
                    }
                    res == "done" -> finish(AttendanceText.State.VALIDATED)
                    res == "code" -> { step = Step.DONE; status.text = "L'école demande un code : tape-le ci-dessous puis valide." }
                    res.startsWith("text:") -> {
                        val state = AttendanceText.classify(res.removePrefix("text:"))
                        if (state == AttendanceText.State.UNKNOWN) retryOrGiveUp("Pas de bouton de validation trouvé : regarde la page ci-dessous.")
                        else finish(state)
                    }
                    else -> retryOrGiveUp("Pas de bouton de validation trouvé : regarde la page ci-dessous.")
                }
            }
            Step.READ_RESULT -> web.evaluateJavascript(AttendanceScripts.RESULT_JS) { raw ->
                val res = AttendanceScripts.decode(raw) ?: ""
                if (res == "modal") { scheduleStep(1500); return@evaluateJavascript }
                if (res.startsWith("ok:")) { finish(AttendanceText.State.VALIDATED); return@evaluateJavascript }
                if (res.startsWith("err:")) { status.text = "L'école répond : « ${res.removePrefix("err:")} »"; step = Step.DONE; return@evaluateJavascript }
                val state = AttendanceText.classify(res.removePrefix("text:"))
                if (state == AttendanceText.State.UNKNOWN) retryOrGiveUp(
                    "Bouton de l'école appuyé. Vérifie ci-dessous que l'appel est bien validé (l'école demande peut-être ta position ou un code).",
                ) else finish(state)
            }
            Step.DONE -> Unit
        }
    }

    companion object {
        const val EXTRA_UID = "uid"
        const val EXTRA_TITLE = "title"
        const val EXTRA_START = "start"

        fun intentFor(context: Context, e: CourseEvent): Intent =
            Intent(context, AttendanceActivity::class.java)
                .putExtra(EXTRA_UID, e.uid)
                .putExtra(EXTRA_TITLE, e.title)
                .putExtra(EXTRA_START, e.start.format(DateTimeFormatter.ofPattern("HH:mm")))
    }
}
