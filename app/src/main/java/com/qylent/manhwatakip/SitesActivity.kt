package com.qylent.manhwatakip

import android.app.AlertDialog
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import com.qylent.manhwatakip.Ui.dp

/** Sites saved from series links; the checked ones go to the AI as examples. */
class SitesActivity : LibraryActivity() {
    private lateinit var list: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        shell(getString(R.string.sites_title), back = false)
        val column = Ui.scroll(this, page)
        column.addView(Ui.text(this, "Okuduğun, tamamladığın, ara verdiğin ve bıraktığın serilerin siteleri buraya kendiliğinden eklenir; listen büyüdükçe burası da büyür. İşaretli olanlar AI paylaşımında örnek site olarak gider. Seri bağlantıların, orada \"Bağlantı\" seçeneğini açmadıkça gitmez.", 14f).apply { setTextColor(Ui.muted) })
        Ui.gap(this, column)
        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }.also { column.addView(it) }
        Ui.gap(this, column)
        column.addView(Ui.button(this, "Site ekle") { add() }.also { actionButtons.add(it) })
        LibraryNavigation.attach(this, page, LibraryNavigation.Destination.SITES, column.parent as View) { !busy }
    }
    override fun onResume() { super.onResume(); update { it } }

    private fun update(change: (List<ReadingSite>) -> List<ReadingSite>) {
        val app = application as LibraryApplication
        io({ app.changeSites(change); store.all().let { app.rememberSites(it) to ReadingSites.counts(it) } }) { (sites, counts) -> show(sites, counts) }
    }

    private fun show(sites: List<ReadingSite>, counts: Map<String, Map<ReadingStatus, Int>>) {
        list.removeAllViews()
        if (sites.isEmpty()) list.addView(Ui.text(this, "Henüz kayıtlı site yok.", 16f, true))
        sites.forEach { site ->
            val count = counts[site.host].orEmpty()
            val row = Ui.siteRow(this, site, count) { selected -> update { ReadingSites.select(it, site.host, selected) } }
            // A site that a series still uses would come straight back, so it can only be unchecked.
            if (count.isEmpty()) row.addView(Ui.button(this, "Sil") {
                if (!busy) update { saved -> saved.filter { it.host != site.host } }
            }.apply { contentDescription = "${ReadingSites.name(site.host)}: listeden sil" })
            list.addView(row)
        }
    }

    private fun add() {
        val input = Ui.input(this, "ornek.com veya bağlantı", 2048).apply { inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_URI }
        val body = LinearLayout(this).apply {
            setPadding(dp(20), dp(8), dp(20), 0)
            addView(input, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        val dialog = AlertDialog.Builder(this).setTitle("Site ekle").setView(body).setNegativeButton("Vazgeç", null).setPositiveButton("Ekle", null).show()
        // Set after show so an invalid address keeps the typed text on screen.
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val host = ReadingSites.host(input.text.toString())
            if (host == null) input.error = "Geçerli bir site adresi yaz. Örnek: ornek.com"
            else if (!busy) {
                dialog.dismiss()
                update { ReadingSites.select(ReadingSites.merge(it, listOf(ReadingSite(host))), host, true) }
            }
        }
    }

    override fun onBusyChanged(active: Boolean) {
        if (::list.isInitialized) Ui.siteBoxes(list).forEach { it.isEnabled = !active }
    }
}
