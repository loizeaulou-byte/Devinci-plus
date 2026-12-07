package com.lou.devinci.core

import java.security.MessageDigest
import java.util.Base64

/**
 * Connexion Moodle comme l'appli mobile officielle (SSO école) :
 * 1. on ouvre {site}/admin/tool/mobile/launch.php?service=moodle_mobile_app&passport=X&urlscheme=moodlemobile ;
 * 2. tu te connectes sur la vraie page de l'école ;
 * 3. Moodle redirige vers moodlemobile://token=BASE64("signature:::jeton[:::jeton privé]")
 *    avec signature = md5(adresse du site + passport).
 * Aucun mot de passe ne passe par l'appli.
 */
object MoodleLogin {
    const val SCHEME = "moodlemobile"

    data class Tokens(val token: String, val privateToken: String?)

    fun launchUrl(site: String, passport: String): String =
        "${cleanSite(site)}/admin/tool/mobile/launch.php?service=moodle_mobile_app" +
            "&passport=$passport&urlscheme=$SCHEME"

    fun cleanSite(site: String): String {
        var s = site.trim().trimEnd('/')
        if (!s.startsWith("http://") && !s.startsWith("https://")) s = "https://$s"
        return s
    }

    /** Lit l'adresse de retour. Renvoie null si ce n'est pas un retour de connexion valide pour ce site. */
    fun parseCallback(callbackUrl: String, site: String, passport: String): Tokens? {
        val idx = callbackUrl.indexOf("token=")
        if (idx < 0) return null
        val b64 = callbackUrl.substring(idx + 6).substringBefore('&').trim().trimEnd('/')
        val decoded = try {
            String(Base64.getDecoder().decode(padded(b64)), Charsets.UTF_8)
        } catch (e: IllegalArgumentException) {
            return null
        }
        val parts = decoded.split(":::")
        if (parts.size < 2 || parts[1].isBlank()) return null
        val clean = cleanSite(site)
        val candidates = listOf(clean, "$clean/", clean.replaceFirst("https://", "http://"))
        if (candidates.none { md5(it + passport).equals(parts[0], ignoreCase = true) }) return null
        return Tokens(parts[1], parts.getOrNull(2)?.takeIf { it.isNotBlank() })
    }

    private fun padded(s: String): String {
        val t = s.replace('-', '+').replace('_', '/')
        return t + "=".repeat((4 - t.length % 4) % 4)
    }

    fun md5(s: String): String =
        MessageDigest.getInstance("MD5").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }
}
