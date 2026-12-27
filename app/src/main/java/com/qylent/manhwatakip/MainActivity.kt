package com.qylent.manhwatakip

import android.content.Intent
import android.os.Bundle
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import com.qylent.manhwatakip.Ui.dp

/** Start screen: carry on with the last read series, see what is next, find any other one. */
class MainActivity : LibraryActivity() {
    private lateinit var current: LinearLayout
    private lateinit var next: LinearLayout
    private lateinit var results: LinearLayout
    private lateinit var search: EditText
    private var entries: List<Series>? = null
    private var states = emptyMap<String, SiteState>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        shell(getString(R.string.home_title), back = false)
        (page.getChildAt(0) as LinearLayout).addView(Ui.iconButton(this, R.drawable.ic_plus, "Seri ekle") { add() },
            LinearLayout.LayoutParams(dp(48), dp(48)))
        val column = Ui.scroll(this, page)
        current = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }.also { column.addView(it) }
        next = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }.also { column.addView(it) }
        Ui.section(this, column, "Tüm seriler")
        search = Ui.input(this, "Seri ara", 200).apply { setText(savedInstanceState?.getString("search") ?: "") }
        column.addView(search)
        results = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }.also { column.addView(it) }
        Ui.watch(search) { showResults() }
        LibraryNavigation.attach(this, page, LibraryNavigation.Destination.HOME, column.parent as View) { !busy }
    }
    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("search", search.text.toString())
        super.onSaveInstanceState(outState)
    }
    override fun onResume() { super.onResume(); reload() }

    private fun reload() = io({
        val all = store.all()
        (application as LibraryApplication).rememberSites(all)
        val states = (application as LibraryApplication).watch.states(all)
        val fresh = all.filter { ChapterWatch.unread(it, states[it.id]) > 0 }.mapTo(mutableSetOf()) { it.id }
        Triple(all, states, HomeShelf.from(all, store.lastReadTimes(), store.readingOrder(), fresh))
    }) { (all, found, shelf) ->
        entries = all; states = found
        actionButtons.clear()
        showCurrent(shelf.current); showNext(shelf.next); showWatch(all); showResults()
    }

    private fun add() { if (!busy) startActivity(Intent(this, EditActivity::class.java)) }
    private fun open(entry: Series) { startActivity(Intent(this, DetailActivity::class.java).putExtra("seriesId", entry.id)) }
    private fun chapter(entry: Series) = listOfNotNull(
        ChapterWatch.position(this, entry, states[entry.id]),
        ChapterWatch.unread(entry, states[entry.id]).takeIf { it > 0 && entry.status == ReadingStatus.ONGOING }?.let { "$it yeni" }).joinToString(" · ")
    private fun site(entry: Series) = ReadingSites.host(entry.url)?.let(ReadingSites::name)

    private fun showCurrent(entry: Series?) {
        current.removeAllViews()
        if (entry == null) return
        val card = LinearLayout(this).apply {
            background = Ui.surface(); setPadding(dp(12), dp(12), dp(12), dp(12))
            setOnClickListener { open(entry) }
        }
        card.addView(cover(entry, 40f), LinearLayout.LayoutParams(dp(112), dp(168)))
        val body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        body.addView(Ui.text(this, entry.title, 19f, true).apply { maxLines = 3; ellipsize = TextUtils.TruncateAt.END })
        body.addView(Ui.text(this, listOfNotNull(chapter(entry), site(entry)).joinToString("\n"), 13f).apply {
            setTextColor(Ui.muted); setPadding(0, dp(6), 0, dp(12))
        })
        body.addView(View(this), LinearLayout.LayoutParams(1, 0, 1f))
        val actions = LinearLayout(this)
        val read = if (entry.url.isNotBlank()) Ui.button(this, "Oku", true) { openLink(entry.url) }
            else Ui.button(this, "Bağlantı ekle", true) { startActivity(Intent(this, EditActivity::class.java).putExtra("seriesId", entry.id)) }
        read.contentDescription = "${entry.title}: ${read.text}"
        actionButtons.add(read)
        actions.addView(read, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        actions.addView(advance(entry), LinearLayout.LayoutParams(dp(56), ViewGroup.LayoutParams.MATCH_PARENT).apply { marginStart = dp(8) })
        body.addView(actions)
        card.addView(body, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply { marginStart = dp(14) })
        current.addView(card)
    }

    private fun showNext(items: List<Series>) {
        next.removeAllViews()
        if (items.isEmpty()) return
        Ui.section(this, next, "Sırada")
        val strip = LinearLayout(this)
        items.forEach { entry ->
            strip.addView(LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; isFocusable = true
                addView(cover(entry, 28f), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(138)))
                addView(Ui.text(this@MainActivity, entry.title, 13f, true).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END; setPadding(0, dp(6), 0, 0) })
                addView(Ui.text(this@MainActivity, chapter(entry), 12f).apply { setTextColor(Ui.muted); maxLines = 1; ellipsize = TextUtils.TruncateAt.END })
                setOnClickListener { open(entry) }
            }, LinearLayout.LayoutParams(dp(92), ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(10) })
        }
        next.addView(HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(strip) })
    }

    private fun showWatch(all: List<Series>) {
        val waiting = all.filter { it.status == ReadingStatus.ONGOING }
        if (waiting.isEmpty()) return
        val fresh = waiting.count { ChapterWatch.unread(it, states[it.id]) > 0 }
        Ui.gap(this, next, 14)
        next.addView(Ui.button(this, if (fresh > 0) "Devam ediyor · $fresh seride yeni bölüm" else "Devam ediyor · ${waiting.size} seri takipte") { startActivity(Intent(this, WatchActivity::class.java)) })
    }

    private fun showResults() {
        val all = entries ?: return
        // Buttons of the rows about to go must not pile up while typing.
        for (index in 0 until results.childCount) results.getChildAt(index).let { row -> actionButtons.removeAll { it.parent === row } }
        results.removeAllViews()
        if (all.isEmpty()) {
            Ui.gap(this, results)
            results.addView(Ui.text(this, "Okuma günlüğün burada başlayacak.", 15f).apply { setTextColor(Ui.muted) })
            Ui.gap(this, results)
            results.addView(Ui.button(this, "İlk serini ekle", true) { add() })
            return
        }
        val query = search.text.toString()
        val found = LibraryOrder.sort(all.filter { it.matches(query) }, "title", false)
        if (found.isEmpty()) {
            Ui.gap(this, results)
            results.addView(Ui.text(this, "Sonuç bulunamadı. Başka bir ad dene.", 15f).apply { setTextColor(Ui.muted) })
        }
        found.take(ROWS).forEach { entry -> results.addView(row(entry)) }
        if (found.size > ROWS) {
            Ui.gap(this, results)
            results.addView(Ui.button(this, "Kütüphanede tümünü gör (${all.size})") { LibraryNavigation.open(this, LibraryNavigation.Destination.LIBRARY) })
        }
    }

    private fun row(entry: Series) = LinearLayout(this).apply {
        gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(8), 0, dp(8))
        setOnClickListener { open(entry) }
        addView(cover(entry, 18f), LinearLayout.LayoutParams(dp(44), dp(66)))
        addView(LinearLayout(this@MainActivity).apply {
            orientation = LinearLayout.VERTICAL
            addView(Ui.text(this@MainActivity, entry.title, 15f, true).apply { maxLines = 2; ellipsize = TextUtils.TruncateAt.END })
            addView(Ui.text(this@MainActivity, listOfNotNull(chapter(entry), site(entry)).joinToString(" · "), 13f).apply { setTextColor(Ui.muted); maxLines = 2; ellipsize = TextUtils.TruncateAt.END })
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(12); marginEnd = dp(8) })
        addView(advance(entry), LinearLayout.LayoutParams(dp(56), dp(48)))
    }

    private fun advance(entry: Series): Button = Ui.button(this, "+1") {
        if (!busy) io({ store.applyProposal(AiProposal(entry, entry.copy(lastChapter = ReadingHistory.nextChapter(entry.lastChapter)))) }) { reload() }
    }.apply { contentDescription = "${entry.title}: bir bölüm ilerle"; minWidth = 0; minimumWidth = 0; setPadding(0, 0, 0, 0); isEnabled = !busy; actionButtons.add(this) }

    private fun cover(entry: Series, letter: Float) = FrameLayout(this).apply {
        background = Ui.surface(Ui.userBubble); clipToOutline = true
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        addView(Ui.text(this@MainActivity, entry.title.take(1).uppercase(java.util.Locale.forLanguageTag("tr-TR")), letter, true).apply { gravity = Gravity.CENTER })
        if (entry.coverUrl.isNotEmpty()) {
            val image = ImageView(this@MainActivity).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
            addView(image)
            (application as LibraryApplication).covers.bind(this@MainActivity, image, entry.id)
        }
    }

    private companion object { const val ROWS = 30 }
}
