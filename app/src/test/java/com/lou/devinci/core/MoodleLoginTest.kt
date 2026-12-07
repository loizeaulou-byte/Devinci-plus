package com.lou.devinci.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Base64

class MoodleLoginTest {
    private val site = "https://learning.devinci.fr"
    private val passport = "12345.678"

    private fun callback(sig: String, rest: String) =
        "moodlemobile://token=" + Base64.getEncoder().encodeToString("$sig:::$rest".toByteArray())

    @Test fun lienDeConnexion() {
        assertEquals(
            "https://learning.devinci.fr/admin/tool/mobile/launch.php?service=moodle_mobile_app&passport=12345.678&urlscheme=moodlemobile",
            MoodleLogin.launchUrl("learning.devinci.fr/", passport),
        )
    }

    @Test fun retourValideAvecJetonPrive() {
        val sig = MoodleLogin.md5(site + passport)
        val t = MoodleLogin.parseCallback(callback(sig, "abc123:::priv456"), site, passport)
        assertEquals("abc123", t?.token)
        assertEquals("priv456", t?.privateToken)
    }

    @Test fun refuseUneSignatureQuiNeCorrespondPas() {
        assertNull(MoodleLogin.parseCallback(callback("deadbeef", "abc123"), site, passport))
        assertNull(MoodleLogin.parseCallback("moodlemobile://token=%%%", site, passport))
    }
}
