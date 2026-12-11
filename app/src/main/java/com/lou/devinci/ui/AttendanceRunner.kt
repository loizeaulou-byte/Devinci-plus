package com.lou.devinci.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.GeolocationPermissions
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.lou.devinci.core.AttendanceText
import com.lou.devinci.core.CourseEvent
import com.lou.devinci.data.Prefs
import java.time.format.DateTimeFormatter

/**
 * Validation de l'appel sans rien afficher : la vraie page de l'école tourne dans une WebView cachée
 * (derrière l'écran, avec ta session), l'appli appuie UNE fois sur le bouton officiel puis lit la réponse.
 *
 * [onDone] reçoit l'état lu (VALIDATED, CLOSED, NOT_OPEN), ou [Outcome.NeedsYou] quand l'école demande
 * quelque chose que toi seul peux faire (connexion, position refusée, code…) : la page doit alors s'afficher.
 */
class AttendanceRunner(
    private val activity: AppCompatActivity,
    private val event: CourseEvent,
    private val onDone: (Outcome) -> Unit,
) {
    sealed class Outcome {
        data class Result(val state: AttendanceText.State) : Outcome()
        /** [clicked] : le bouton de l'école a déjà été appuyé (la page s'ouvre alors en simple consultation). */
        data class NeedsYou(val reason: String, val clicked: Boolean = false) : Outcome()
    }

    private enum class Step { FIND_COURSE, CLICK_BUTTON, READ_RESULT, DONE }

    private val handler = Handler(Looper.getMainLooper())
    private var web: WebView? = null
    private var step = Step.FIND_COURSE
    private var attempts = 0
    private var inFlight = false
    private var clicked = false
    /** Dernier message d'alerte de la page (souvent la réponse de l'école après l'appui). */
    private var lastAlert: String? = null
    private val start = event.start.format(DateTimeFormatter.ofPattern("HH:mm"))

    @SuppressLint("SetJavaScriptEnabled")
    fun start() {
        // Taille réelle (la page se met en page normalement) mais placée DERRIÈRE l'écran de l'appli : invisible.
        val host = activity.findViewById<ViewGroup>(android.R.id.content)
        val w = WebView(activity)
        web = w
        host.addView(w, 0, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(w, true)
        w.settings.javaScriptEnabled = true
        w.settings.domStorageEnabled = true
        w.settings.setGeolocationEnabled(true)
        w.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val url = request.url.toString()
                return !(url.startsWith("https://") || url.startsWith("http://"))
            }
            override fun onPageFinished(view: WebView, url: String) {
                CookieManager.getInstance().flush()
                attempts = 0
                schedule(800)
            }
        }
        w.webChromeClient = object : WebChromeClient() {
            // « Êtes-vous sûr ? » natif de la page : oui (c'est toi qui as demandé la validation), sans fenêtre.
            override fun onJsConfirm(view: WebView, url: String, message: String, result: android.webkit.JsResult): Boolean {
                result.confirm(); return true
            }
            override fun onJsAlert(view: WebView, url: String, message: String, result: android.webkit.JsResult): Boolean {
                lastAlert = message; result.confirm(); return true
            }
            override fun onGeolocationPermissionsShowPrompt(origin: String, callback: GeolocationPermissions.Callback) {
                val has = ContextCompat.checkSelfPermission(activity, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                    ContextCompat.checkSelfPermission(activity, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
                if (has) callback.invoke(origin, true, false)
                else {
                    callback.invoke(origin, false, false)
                    finish(Outcome.NeedsYou("L'école demande ta position pour l'appel : autorise-la sur la page qui va s'ouvrir."))
                }
            }
        }
        handler.postDelayed({ finish(Outcome.NeedsYou("La page de l'école ne répond pas.")) }, TIMEOUT_MS)
        w.loadUrl(Prefs.ATTENDANCE_URL)
    }

    fun cancel() {
        step = Step.DONE
        cleanup()
    }

    private fun schedule(delay: Long) {
        if (step == Step.DONE) return
        handler.postDelayed({ runStep() }, delay)
    }

    private fun retryOr(outcome: Outcome) {
        if (++attempts <= 6) schedule(1000) else finish(outcome)
    }

    private fun finish(result: Outcome) {
        if (step == Step.DONE) return
        val outcome = if (result is Outcome.NeedsYou) result.copy(clicked = clicked) else result
        step = Step.DONE
        if (outcome is Outcome.Result) Prefs(activity).setAttendanceState(event.uid, outcome.state.name)
        cleanup()
        onDone(outcome)
    }

    private fun cleanup() {
        handler.removeCallbacksAndMessages(null)
        web?.let { (it.parent as? ViewGroup)?.removeView(it); it.destroy() }
        web = null
    }

    private fun runStep() {
        val w = web ?: return
        val url = w.url ?: return
        if (inFlight) return
        if (!url.contains("my.devinci.fr")) {
            finish(Outcome.NeedsYou("L'école te demande de te connecter (une seule fois) : connecte-toi sur la page qui va s'ouvrir, ensuite l'appel se validera directement."))
            return
        }
        when (step) {
            Step.FIND_COURSE -> {
                if (Regex("/student/presences/\\d+").containsMatchIn(url)) { step = Step.CLICK_BUTTON; runStep(); return }
                inFlight = true
                w.evaluateJavascript(AttendanceScripts.findCourseJs(start, event.title)) { raw ->
                    inFlight = false
                    val href = AttendanceScripts.decode(raw)
                    if (href.isNullOrBlank()) retryOr(Outcome.NeedsYou("Je ne trouve pas « ${event.title} » dans la liste des présences de l'école."))
                    else { step = Step.CLICK_BUTTON; w.loadUrl(href) }
                }
            }
            Step.CLICK_BUTTON -> {
                if (clicked) return // un seul appui sur le bouton de l'école, jamais deux
                inFlight = true
                w.evaluateJavascript(AttendanceScripts.CLICK_JS) { raw ->
                inFlight = false
                val res = AttendanceScripts.decode(raw) ?: ""
                if (res == "clicked") clicked = true
                when {
                    res == "clicked" -> { step = Step.READ_RESULT; attempts = 0; schedule(2500) }
                    res == "done" -> finish(Outcome.Result(AttendanceText.State.VALIDATED))
                    res == "code" -> finish(Outcome.NeedsYou("L'école demande un code pour cet appel : tape-le sur la page qui va s'ouvrir."))
                    res.startsWith("text:") -> {
                        val state = AttendanceText.classify(res.removePrefix("text:"))
                        if (state == AttendanceText.State.UNKNOWN) retryOr(Outcome.NeedsYou("La page de l'appel ne ressemble pas à ce que j'attends (code demandé ?)."))
                        else finish(Outcome.Result(state))
                    }
                    else -> retryOr(Outcome.NeedsYou("Pas de bouton de validation sur la page de l'appel."))
                }
                }
            }
            Step.READ_RESULT -> w.evaluateJavascript(AttendanceScripts.RESULT_JS) { raw ->
                val res = AttendanceScripts.decode(raw) ?: ""
                when {
                    res == "modal" -> schedule(1500) // fenêtre « Confirmer ? » de la page acceptée : on relit ensuite
                    res.startsWith("ok:") -> finish(Outcome.Result(AttendanceText.State.VALIDATED))
                    res.startsWith("err:") -> {
                        val msg = res.removePrefix("err:")
                        val state = AttendanceText.classify(msg)
                        if (state != AttendanceText.State.UNKNOWN) finish(Outcome.Result(state))
                        else finish(Outcome.NeedsYou("L'école répond : « $msg »"))
                    }
                    else -> {
                        val state = AttendanceText.classify(res.removePrefix("text:") + " " + (lastAlert ?: ""))
                        if (state == AttendanceText.State.UNKNOWN && lastAlert != null && attempts >= 2) finish(Outcome.NeedsYou("L'école répond : « $lastAlert »"))
                        else if (state == AttendanceText.State.UNKNOWN) retryOr(Outcome.NeedsYou("J'ai appuyé sur le bouton de l'école mais je ne lis pas la réponse : vérifie sur la page."))
                        else finish(Outcome.Result(state))
                    }
                }
            }
            Step.DONE -> Unit
        }
    }

    companion object {
        private const val TIMEOUT_MS = 30_000L
    }
}
