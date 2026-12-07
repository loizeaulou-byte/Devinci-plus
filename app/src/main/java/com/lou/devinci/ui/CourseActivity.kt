package com.lou.devinci.ui

import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.google.android.material.tabs.TabLayout
import com.lou.devinci.R
import com.lou.devinci.core.DocumentCategory
import com.lou.devinci.core.DocumentClassifier
import com.lou.devinci.data.AppLinks
import com.lou.devinci.data.MoodleItem
import com.lou.devinci.data.MoodleRepository
import com.lou.devinci.data.Prefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Un module Moodle, rangé en 4 onglets. Appui long sur un document pour le changer d'onglet. */
class CourseActivity : AppCompatActivity() {
    private lateinit var prefs: Prefs
    private lateinit var moodle: MoodleRepository
    private var items: List<MoodleItem> = emptyList()
    private var selected: DocumentCategory? = DocumentCategory.COURS
    private var revisionSince: Long? = null
    private var courseId = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_course)
        prefs = Prefs(this)
        moodle = MoodleRepository(this, prefs)
        applySystemBarPadding(findViewById(R.id.root))

        courseId = intent.getLongExtra(EXTRA_ID, 0)
        findViewById<TextView>(R.id.courseTitle).text = intent.getStringExtra(EXTRA_NAME) ?: ""
        findViewById<View>(R.id.openMoodle).setOnClickListener {
            lifecycleScope.launch {
                withContext(Dispatchers.IO) { moodle.openOnMoodle(courseId) { url -> runOnUiThread { AppLinks.openUrl(this@CourseActivity, url) } } }
            }
        }

        val tabs = findViewById<TabLayout>(R.id.tabs)
        if (intent.hasExtra(EXTRA_REVISION_SINCE)) {
            revisionSince = intent.getLongExtra(EXTRA_REVISION_SINCE, 0)
            selected = null
            tabs.addTab(tabs.newTab().setText("À réviser").setTag(null))
        }
        DocumentCategory.entries.forEach { tabs.addTab(tabs.newTab().setText(it.label).setTag(it)) }
        tabs.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab) { selected = tab.tag as DocumentCategory?; renderItems() }
            override fun onTabUnselected(tab: TabLayout.Tab) {}
            override fun onTabReselected(tab: TabLayout.Tab) {}
        })

        load()
    }

    private fun load() {
        val status = findViewById<TextView>(R.id.courseStatus)
        status.text = "Chargement…"
        status.visibility = View.VISIBLE
        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) { runCatching { moodle.client()?.contents(courseId) ?: emptyList() } }
            result.onSuccess {
                items = it
                status.visibility = View.GONE
            }.onFailure {
                status.text = "Impossible de charger le module : ${it.message}"
            }
            renderItems()
        }
    }

    private fun categoryOf(item: MoodleItem): DocumentCategory =
        prefs.categoryOverride(item.id) ?: DocumentClassifier.classify(item.name, item.section, item.modName)

    private fun renderItems() {
        val tabs = findViewById<TabLayout>(R.id.tabs)
        val grouped = items.groupBy(::categoryOf)
        val toRevise = revisionSince?.let { since ->
            items.filter { categoryOf(it) in setOf(DocumentCategory.COURS, DocumentCategory.TD) && (it.added == 0L || it.added >= since) }
                .sortedWith(compareBy<MoodleItem> { categoryOf(it) }.thenByDescending { it.added })
        }.orEmpty()
        for (i in 0 until tabs.tabCount) {
            val tab = tabs.getTabAt(i)!!
            val cat = tab.tag as DocumentCategory?
            tab.text = if (cat == null) "À réviser (${toRevise.size})" else "${cat.label} (${grouped[cat]?.size ?: 0})"
        }

        val box = findViewById<LinearLayout>(R.id.itemsContainer)
        box.removeAllViews()
        val list = selected?.let { grouped[it].orEmpty() } ?: toRevise
        if (selected == null && items.isNotEmpty()) box.addView(text(
            if (revisionSince == 0L) "Cours et TD du module, du plus récent au plus ancien."
            else "Cours et TD ajoutés depuis la dernière épreuve de cette matière.",
            R.color.text_secondary, 13f, top = 12,
        ))
        if (list.isEmpty() && items.isNotEmpty()) box.addView(text("Rien dans cette catégorie.", R.color.text_secondary, 14f, top = 16))

        var lastSection: String? = null
        for (item in list) {
            if (item.section != lastSection && item.section.isNotBlank()) {
                box.addView(text(item.section.uppercase(), R.color.text_secondary, 12f, top = 20))
                lastSection = item.section
            }
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundResource(R.drawable.card_bg)
                setPadding(dp(16), dp(12), dp(16), dp(12))
            }
            row.addView(text(item.name, R.color.text_primary, 16f))
            row.addView(text(describe(item), R.color.text_secondary, 12f, top = 2))
            row.setOnClickListener { open(item) }
            row.setOnLongClickListener { chooseCategory(item); true }
            box.addView(row, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) })
        }
    }

    private fun describe(item: MoodleItem): String = when (item.modName) {
        "resource" -> "Fichier"
        "folder" -> "Dossier · ${item.fileCount} fichier(s)"
        "url" -> "Lien"
        "assign" -> "Devoir à rendre"
        "quiz" -> "Quiz"
        "forum" -> "Forum"
        "page" -> "Page"
        else -> item.modName
    }

    private fun open(item: MoodleItem) {
        // Un fichier seul s'ouvre directement ; le reste (dossier, devoir, quiz…) sur la page Moodle.
        val url = if (item.modName in setOf("resource", "url") && item.fileUrl != null) item.fileUrl else item.viewUrl
        if (url != null) AppLinks.openUrl(this, url)
    }

    private fun chooseCategory(item: MoodleItem) {
        val cats = DocumentCategory.entries
        com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
            .setTitle("Ranger « ${item.name} » dans…")
            .setItems(cats.map { it.label }.toTypedArray()) { _, i ->
                prefs.setCategoryOverride(item.id, cats[i])
                renderItems()
            }
            .setNegativeButton("Annuler", null)
            .show()
    }

    private fun text(s: String, color: Int, size: Float, top: Int = 0) = TextView(this).apply {
        text = s
        setTextColor(getColor(color))
        textSize = size
        setPadding(0, dp(top), 0, 0)
    }

    companion object {
        const val EXTRA_ID = "course_id"
        const val EXTRA_NAME = "course_name"
        /** Présent = mode révision : onglet "À réviser" (cours + TD ajoutés depuis cette date, secondes Unix). */
        const val EXTRA_REVISION_SINCE = "revision_since"
    }
}
