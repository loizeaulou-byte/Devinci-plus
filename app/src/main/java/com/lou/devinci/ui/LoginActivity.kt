package com.lou.devinci.ui

import android.annotation.SuppressLint
import android.os.Bundle
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.lou.devinci.core.MoodleLogin
import com.lou.devinci.data.Prefs
import java.security.SecureRandom

/**
 * Connexion Moodle dans une page web intégrée : tu tapes tes identifiants sur la vraie page de l'école
 * (Microsoft), l'appli ne les voit pas. Elle récupère seulement le jeton renvoyé à la fin.
 */
class LoginActivity : AppCompatActivity() {
    private lateinit var prefs: Prefs
    private val passport = (SecureRandom().nextInt(900_000) + 100_000).toString()

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        val web = WebView(this)
        setContentView(web)
        applySystemBarPadding(web)
        CookieManager.getInstance().setAcceptCookie(true)
        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        web.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
                intercept(request.url.toString())
        }
        web.loadUrl(MoodleLogin.launchUrl(prefs.moodleSite, passport))
    }

    /** true = on bloque la navigation (adresse spéciale), false = on laisse la page se charger. */
    private fun intercept(url: String): Boolean {
        if (url.startsWith("http://") || url.startsWith("https://")) return false
        if (url.startsWith(MoodleLogin.SCHEME + "://")) {
            val tokens = MoodleLogin.parseCallback(url, prefs.moodleSite, passport)
            if (tokens == null) {
                Toast.makeText(this, "Réponse de Moodle invalide : vérifie l'adresse du site dans les réglages", Toast.LENGTH_LONG).show()
                setResult(RESULT_CANCELED)
            } else {
                prefs.moodleToken = tokens.token
                prefs.moodlePrivateToken = tokens.privateToken
                prefs.moodleUserId = 0
                setResult(RESULT_OK)
            }
            finish()
        }
        return true // autres schémas (msauth://, intent://…) : ignorés
    }
}
