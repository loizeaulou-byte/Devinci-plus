package com.lou.devinci.ui

import android.annotation.SuppressLint
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton
import com.lou.devinci.R
import com.lou.devinci.core.CourseEvent
import com.lou.devinci.core.Room
import com.lou.devinci.core.RoomBooking
import com.lou.devinci.core.RoomParser
import com.lou.devinci.data.CalendarRepository
import com.lou.devinci.data.Prefs
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Occupation des salles du campus de Montpellier (MTPL-…), affichée en vrai écran natif.
 *
 * Les données viennent de la page my.devinci.fr/student/salles, ouverte en arrière-plan avec ta session
 * (la même que pour l'appel). L'appli lit le tableau, garde les salles MTPL- et les redessine :
 * « Libres maintenant » puis une frise par salle. Si l'école demande de te connecter, la page s'affiche.
 */
class RoomsActivity : AppCompatActivity() {
    private lateinit var web: WebView
    private lateinit var status: TextView
    private lateinit var scroll: ScrollView
    private lateinit var container: LinearLayout
    private val handler = Handler(Looper.getMainLooper())
    private val zone = ZoneId.of("Europe/Paris")

    private val today get() = LocalDate.now(zone)
    private var day: LocalDate = LocalDate.now(ZoneId.of("Europe/Paris"))
    private var prepared = false
    private var submits = 0
    private var attempts = 0
    private var loading = false
    private val cache = mutableMapOf<LocalDate, List<Room>>()
    private var events: List<CourseEvent> = emptyList()

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_rooms)
        val root = findViewById<LinearLayout>(R.id.root)
        applySystemBarPadding(root)
        BottomNav.setup(this, R.id.nav_rooms)
        status = findViewById(R.id.roomsStatus)
        scroll = findViewById(R.id.roomsScroll)
        container = findViewById(R.id.roomsContainer)
        events = runCatching { CalendarRepository(this, Prefs(this)).cached() }.getOrDefault(emptyList())

        web = WebView(this).apply { visibility = View.GONE }
        root.addView(web, root.indexOfChild(scroll) + 1, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(web, true)
        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        web.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val url = request.url.toString()
                return !(url.startsWith("https://") || url.startsWith("http://"))
            }
            override fun onPageFinished(view: WebView, url: String) {
                CookieManager.getInstance().flush()
                attempts = 0
                schedule(700)
            }
        }
        load(day)
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        web.destroy()
        super.onDestroy()
    }

    private fun load(date: LocalDate, force: Boolean = false) {
        day = date
        if (!force) cache[date]?.let { render(it); return }
        prepared = false
        submits = 0
        loading = true
        attempts = 0
        status.visibility = View.VISIBLE
        status.text = "Chargement des salles du ${label(date).lowercase()}…"
        render(null)
        web.loadUrl(URL)
    }

    private fun schedule(delay: Long) {
        if (!loading) return
        handler.removeCallbacksAndMessages(null)
        handler.postDelayed({ step() }, delay)
    }

    private fun step() {
        val url = web.url ?: return
        if (!url.contains("my.devinci.fr")) {
            // Connexion de l'école (Microsoft…) : c'est toi qui te connectes, la suite reprend toute seule.
            showWeb(true)
            status.text = "Connecte-toi avec ton compte école, les salles s'afficheront ensuite."
            return
        }
        showWeb(false)
        // Avant chaque lecture : la page doit être sur le bon jour ET sur « MTPL - Salles de cours ».
        // Sinon on corrige et on attend le rechargement (au plus 3 fois), pour ne jamais lire l'ancienne page.
        if (!prepared) {
            web.evaluateJavascript(prepareJs(day)) { raw ->
                val res = decode(raw)
                when {
                    res == "ready" -> { prepared = true; step() }
                    res == "submitted" && ++submits <= 3 -> schedule(3000)
                    // Jamais lire la page d'un autre jour : on montre la page de l'école.
                    else -> {
                        loading = false
                        status.text = "Je n'arrive pas à mettre la page de l'école sur le ${label(day).lowercase()}. Voici la page :"
                        showWeb(true)
                    }
                }
            }
            return
        }
        prepared = false
        web.evaluateJavascript(EXTRACT_JS) { raw ->
            val rows = parseRows(decode(raw))
            val rooms = RoomParser.parse(rows)
            if (rooms.isEmpty()) {
                if (++attempts <= 6) schedule(1000)
                else {
                    loading = false
                    status.text = "Je n'ai pas trouvé de salle MTPL- sur la page. Voici la page de l'école :"
                    showWeb(true)
                }
            } else {
                loading = false
                cache[day] = rooms
                render(rooms)
                Anim.cascade(container)
            }
        }
    }

    private fun showWeb(show: Boolean) {
        web.visibility = if (show) View.VISIBLE else View.GONE
        scroll.visibility = if (show) View.GONE else View.VISIBLE
    }

    // ---------- Affichage natif ----------

    private fun render(rooms: List<Room>?) {
        container.removeAllViews()
        container.addView(dayChips())
        if (rooms == null) return
        status.visibility = View.GONE
        val now = LocalTime.now(zone)
        val isToday = day == today

        if (isToday) {
            container.addView(section("Libres maintenant"))
            val free = RoomParser.freeNow(rooms, now)
            val card = card()
            if (free.isEmpty()) card.addView(line("Aucune salle libre en ce moment.", R.color.text_secondary))
            free.take(8).forEach { (room, until) ->
                card.addView(freeRow(room, if (until == null) "libre jusqu'au soir" else "libre jusqu'à ${hm(until)}"))
            }
            if (free.size > 8) card.addView(line("+ ${free.size - 8} autres salles libres", R.color.text_secondary))
            container.addView(card)
        }

        container.addView(section(if (isToday) "Toute la journée" else label(day)))
        val dayEvents = events.filter { it.start.withZoneSameInstant(zone).toLocalDate() == day }
        val mine = dayEvents.mapNotNull { e -> e.code?.let { "$it@${e.start.withZoneSameInstant(zone).toLocalTime()}" } }.toSet()
        val titles = events.filter { it.code != null }.associate { it.code!! to it.title }
        val timeline = RoomTimelineView(this).apply {
            setData(rooms, titles, mine, if (isToday) now else null)
            onBookingClick = { room, b -> showBooking(room, b, titles, "${b.label}@${b.start}" in mine) }
        }
        container.addView(card().apply { setPadding(dp(4), dp(8), dp(4), dp(8)); addView(timeline) })

        container.addView(legendRow())
        container.addView(MaterialButton(this, null, android.R.attr.borderlessButtonStyle).apply {
            text = "Actualiser"
            setTextColor(getColor(R.color.accent))
            setOnClickListener { load(day, force = true) }
        })
    }

    private fun dayChips(): View {
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(4), 0, dp(8)) }
        val fmt = DateTimeFormatter.ofPattern("EEE d", Locale.FRENCH)
        for (i in 0..6) {
            val d = today.plusDays(i.toLong())
            if (d.dayOfWeek.value == 7) continue // pas de cours le dimanche
            val selected = d == day
            row.addView(MaterialButton(this).apply {
                text = when (i) { 0 -> "Aujourd'hui"; 1 -> "Demain"; else -> d.format(fmt).replaceFirstChar { it.uppercase() } }
                isAllCaps = false
                cornerRadius = dp(18)
                minHeight = dp(36); minimumHeight = dp(36)
                insetTop = 0; insetBottom = 0
                setPadding(dp(14), 0, dp(14), 0)
                backgroundTintList = android.content.res.ColorStateList.valueOf(getColor(if (selected) R.color.accent else R.color.card))
                setTextColor(getColor(if (selected) R.color.bg else R.color.text_primary))
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(36)).apply { marginEnd = dp(8) }
                setOnClickListener { if (!selected && !loading) load(d) }
            })
        }
        return HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(row) }
    }

    private fun freeRow(room: Room, until: String) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(4), dp(6), dp(4), dp(6))
        addView(View(context).apply {
            setBackgroundResource(R.drawable.dot)
            backgroundTintList = android.content.res.ColorStateList.valueOf(getColor(R.color.attendance_ok))
            layoutParams = LinearLayout.LayoutParams(dp(10), dp(10)).apply { marginEnd = dp(10) }
        })
        addView(TextView(context).apply {
            text = room.name.removePrefix("MTPL-")
            textSize = 16f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setTextColor(getColor(R.color.text_primary))
            layoutParams = LinearLayout.LayoutParams(dp(64), LinearLayout.LayoutParams.WRAP_CONTENT)
        })
        addView(TextView(context).apply {
            text = until
            textSize = 14f
            setTextColor(getColor(R.color.text_primary))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        room.capacity?.let { cap ->
            addView(TextView(context).apply { text = "$cap places"; textSize = 12f; setTextColor(getColor(R.color.text_secondary)) })
        }
    }

    private fun legendRow() = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        setPadding(dp(8), dp(8), dp(8), 0)
        listOf("Tes cours" to R.color.accent, "Autres cours" to R.color.course_green_edge, "Réservée" to R.color.text_secondary).forEach { (t, c) ->
            addView(View(context).apply {
                setBackgroundResource(R.drawable.dot)
                backgroundTintList = android.content.res.ColorStateList.valueOf(getColor(c))
                layoutParams = LinearLayout.LayoutParams(dp(8), dp(8)).apply { setMargins(dp(6), dp(5), dp(4), 0) }
            })
            addView(TextView(context).apply { text = t; textSize = 11f; setTextColor(getColor(R.color.text_secondary)) })
        }
    }

    private fun showBooking(room: Room, b: RoomBooking, titles: Map<String, String>, mine: Boolean) {
        val what = when {
            b.isReservation -> "Salle réservée (${b.label})"
            titles[b.label] != null -> "${titles[b.label]}\n${b.label}"
            else -> b.label
        }
        val cap = room.capacity?.let { " · $it places" } ?: ""
        val msg = "$what\n\n${hm(b.start)} – ${hm(b.end)}$cap" + if (mine) "\n\nC'est ton cours." else ""
        com.google.android.material.dialog.MaterialAlertDialogBuilder(this).setTitle("Salle ${room.name.removePrefix("MTPL-")}").setMessage(msg).setPositiveButton("OK", null).show()
    }

    private fun section(text: String) = TextView(this).apply {
        this.text = text
        textSize = 13f
        isAllCaps = true
        letterSpacing = 0.08f
        setTextColor(getColor(R.color.text_secondary))
        setPadding(dp(4), dp(14), dp(4), dp(6))
    }

    private fun card() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setBackgroundResource(R.drawable.card_bg)
        setPadding(dp(12), dp(8), dp(12), dp(8))
    }

    private fun line(text: String, color: Int) = TextView(this).apply {
        this.text = text
        setTextColor(getColor(color))
        setPadding(dp(4), dp(6), dp(4), dp(6))
    }

    private fun label(d: LocalDate): String = when (d) {
        today -> "Aujourd'hui"
        today.plusDays(1) -> "Demain"
        else -> d.format(DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.FRENCH)).replaceFirstChar { it.uppercase() }
    }

    private fun hm(t: LocalTime) = if (t.minute == 0) "${t.hour}h" else "${t.hour}h%02d".format(t.minute)

    // ---------- Lecture de la page de l'école ----------

    private fun decode(raw: String?): String? =
        if (raw == null || raw == "null") null else runCatching { JSONObject("{\"v\":$raw}").optString("v") }.getOrNull()

    private fun parseRows(json: String?): List<Pair<String, List<String>>> {
        if (json.isNullOrBlank()) return emptyList()
        val arr = runCatching { org.json.JSONArray(json) }.getOrNull() ?: return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val cells = o.optJSONArray("cells") ?: return@mapNotNull null
            o.optString("room") to (0 until cells.length()).map { cells.optString(it) }
        }
    }

    /**
     * Met la page sur le bon jour et sur « MTPL - Salles de cours ».
     * La page de l'école choisit le jour par l'adresse (?day=…, comme ses boutons « Aujourd'hui », « mardi 8 »…) :
     * on suit le bouton du jour voulu, ou on construit l'adresse dans le même format.
     * Renvoie 'ready' (bonne page), 'submitted' (page en cours de rechargement) ou 'unknown' (jour introuvable).
     */
    private fun prepareJs(date: LocalDate): String {
        val fr = JSONObject.quote(date.format(DateTimeFormatter.ofPattern("dd-MM-yyyy")))
        val iso = JSONObject.quote(date.toString())
        val isToday = if (date == today) "true" else "false"
        return """
            (function(d, iso, isToday){
              function fire(e){ e.dispatchEvent(new Event('input',{bubbles:true})); e.dispatchEvent(new Event('change',{bubbles:true})); }
              var p = iso.split('-');
              var wanted = [d, iso, p[2]+'/'+p[1]+'/'+p[0], p[2]+'.'+p[1]+'.'+p[0]];
              function same(v){ return !!v && wanted.indexOf(String(v).trim()) >= 0; }
              function inFormatOf(v){
                v = String(v || '').trim();
                if (/^\d{4}-\d{2}-\d{2}$/.test(v)) return iso;
                if (/^\d{2}[-\/.]\d{2}[-\/.]\d{4}$/.test(v)) return d.replace(/-/g, v.charAt(2));
                return null;
              }
              function updateBtn(){
                return document.querySelector('#select_day_btn') || Array.prototype.slice.call(document.querySelectorAll('button, input[type=submit], a.btn'))
                  .find(function(b){ return /mettre [aà] jour|actualiser|rechercher|afficher/i.test(b.innerText || b.value || ''); });
              }
              // 1. Catégorie « MTPL - Salles de cours ».
              var deptChanged = false;
              var sels = document.querySelectorAll('#salle_dpt').length ? document.querySelectorAll('#salle_dpt') : document.querySelectorAll('select');
              sels.forEach(function(s){
                var cur = s.options[s.selectedIndex] ? s.options[s.selectedIndex].text : '';
                if (/MTPL.*salles? de cours/i.test(cur)) return;
                var want = -1;
                for (var i = 0; i < s.options.length; i++) if (/MTPL.*salles? de cours/i.test(s.options[i].text)) { want = i; break; }
                if (want < 0 && !/MTPL|Montpellier/i.test(cur))
                  for (var j = 0; j < s.options.length; j++) if (/MTPL|Montpellier/i.test(s.options[j].text)) { want = j; break; }
                if (want >= 0 && s.selectedIndex !== want) { s.selectedIndex = want; fire(s); deptChanged = true; }
              });
              var inp = document.querySelector('#select_day');
              if (deptChanged) {
                if (inp) { var f0 = inFormatOf(inp.value); if (f0 && inp.value !== f0) { inp.value = f0; fire(inp); } }
                var b0 = updateBtn();
                if (b0) { b0.click(); return 'submitted'; }
                var form = document.querySelector('form'); if (form) { form.submit(); return 'submitted'; }
              }
              // 2. Le jour affiché est-il le bon ?
              var urlDay = new URLSearchParams(location.search).get('day');
              if (same(urlDay)) return 'ready';
              if (!urlDay && inp && same(inp.value)) return 'ready';
              if (!urlDay && !inp && isToday) return 'ready';
              // 3. Bouton du jour voulu sur la page.
              var links = Array.prototype.slice.call(document.querySelectorAll('a[href*="day="]'));
              for (var k = 0; k < links.length; k++) {
                var v = null; try { v = new URL(links[k].href, location.href).searchParams.get('day'); } catch (e) {}
                if (same(v)) { location.href = links[k].href; return 'submitted'; }
              }
              // 4. Adresse ?day=… dans le format des boutons ou du champ date.
              var sample = urlDay || (links.length ? (function(){ try { return new URL(links[0].href, location.href).searchParams.get('day'); } catch (e) { return null; } })() : null);
              var fmt = inFormatOf(sample) || (inp ? inFormatOf(inp.value) : null);
              if (fmt && (urlDay || links.length)) {
                var u = new URL(location.href); u.searchParams.set('day', fmt); location.href = u.toString(); return 'submitted';
              }
              // 5. Dernier recours : champ date + « Mettre à jour ».
              if (inp && fmt) {
                inp.value = fmt; fire(inp);
                var b1 = updateBtn();
                if (b1) { b1.click(); return 'submitted'; }
              }
              return 'unknown';
            })($fr, $iso, $isToday)
        """.trimIndent()
    }

    companion object {
        const val URL = "https://my.devinci.fr/student/salles/"

        /** Une entrée par salle MTPL- : le texte de la case du nom et celui des autres cases (créneaux). */
        private val EXTRACT_JS = """
            (function(){
              var out = [];
              function tips(root){
                var t = [];
                root.querySelectorAll('[title],[data-original-title],[data-bs-original-title],[data-content]').forEach(function(e){
                  t.push(e.getAttribute('title') || e.getAttribute('data-original-title') || e.getAttribute('data-bs-original-title') || e.getAttribute('data-content') || '');
                });
                return t;
              }
              document.querySelectorAll('tr').forEach(function(tr){
                var cells = tr.querySelectorAll('th, td');
                if (!cells.length) return;
                var head = cells[0].innerText || '';
                if (!/MTPL-/i.test(head)) return;
                var rest = [];
                for (var i = 1; i < cells.length; i++) rest.push(cells[i].innerText || '');
                out.push({ room: head, cells: rest.concat(tips(tr)) });
              });
              if (!out.length) {
                // Pas de tableau : on remonte depuis chaque nom de salle jusqu'au bloc qui ne contient que cette salle.
                document.querySelectorAll('body *').forEach(function(e){
                  if (e.children.length > 2) return;
                  var t = (e.innerText || '').trim();
                  if (!/^MTPL-[A-Z0-9]+/.test(t) || t.length > 80) return;
                  var row = e;
                  while (row.parentElement && ((row.parentElement.innerText || '').match(/MTPL-/g) || []).length <= 2) row = row.parentElement;
                  out.push({ room: t, cells: [(row.innerText || '').replace(t, ' ')].concat(tips(row)) });
                });
              }
              return JSON.stringify(out);
            })()
        """.trimIndent()
    }
}
