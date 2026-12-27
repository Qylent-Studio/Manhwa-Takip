package com.qylent.manhwatakip

import android.app.AlertDialog
import android.os.Bundle
import android.widget.ArrayAdapter
import android.widget.LinearLayout
import android.widget.ListView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider

class ReadingOrderActivity : LibraryActivity() {
    class State : ViewModel() {
        var output: String? = null
        var preview: Pair<List<String>, List<String>>? = null
    }
    private val state by lazy { ViewModelProvider(this)[State::class.java] }
    private lateinit var list: LinearLayout
    private var records = emptyList<Series>()
    private var ids = emptyList<String>()
    private var dialog: AlertDialog? = null
    private val exportFile = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        val output = state.output; state.output = null
        if (uri != null && output != null) io({
            contentResolver.openOutputStream(uri, "wt")?.use { it.write(output.toByteArray(Charsets.UTF_8)) } ?: error("Dosya açılamadı")
        }) { notice("Okuma sırası JSON kaydedildi.") }
    }
    private val importFile = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) io({
            val text = contentResolver.openInputStream(uri)?.use { PortableFiles.text(PortableFiles.read(it, 4 * 1024 * 1024)) } ?: error("Dosya açılamadı")
            prepareImport(text)
        }) { showPreview() }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState); shell("Okuma sırası")
        val column = Ui.scroll(this, page)
        column.addView(Ui.text(this, "Önce bunu, sonra şunu. Sıradan çıkarmak seriyi silmez veya okuma durumunu değiştirmez. Değişiklikler telefonda hemen kaydedilir.", 14f))
        fun action(title: String, callback: () -> Unit) {
            column.addView(Ui.button(this, title, action = callback).also { actionButtons.add(it) })
        }
        action("Seri ekle", ::chooseSeries)
        action("JSON kaydet") {
            if (!busy) io({ ReadingOrder.encode(store.readingOrder(), store.all()) }) {
                state.output = it; exportFile.launch("okuma-sirasi.json")
            }
        }
        action("JSON içe aktar") { if (!busy) importFile.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }
        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }; column.addView(list)
    }

    override fun onResume() { super.onResume(); reload() }

    private fun reload() = io({ store.all() to store.readingOrder() }) { (library, order) ->
        records = library; ids = order
        while (actionButtons.size > 3) actionButtons.removeAt(actionButtons.lastIndex)
        list.removeAllViews()
        if (ids.isEmpty()) list.addView(Ui.text(this, "Okuma sıran boş. Kütüphaneden bir seri ekle.", 16f))
        val byId = records.associateBy { it.id }
        ids.forEachIndexed { index, id ->
            val entry = byId[id] ?: return@forEachIndexed
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; background = Ui.surface()
                setPadding(with(Ui) { dp(16) }, with(Ui) { dp(12) }, with(Ui) { dp(16) }, with(Ui) { dp(12) })
            }
            row.addView(Ui.text(this, "${index + 1}. ${entry.title}", 18f, true))
            row.addView(Ui.button(this, "Düzenle") {
                if (!busy) {
                    val expected = ids.toList()
                    val actions = buildList {
                        if (index > 0) add("Yukarı taşı")
                        if (index < ids.lastIndex) add("Aşağı taşı")
                        add("Sıradan çıkar")
                    }
                    AlertDialog.Builder(this).setTitle(entry.title).setItems(actions.toTypedArray()) { _, choice ->
                        val updated = expected.toMutableList()
                        when (actions[choice]) {
                            "Yukarı taşı" -> java.util.Collections.swap(updated, index, index - 1)
                            "Aşağı taşı" -> java.util.Collections.swap(updated, index, index + 1)
                            else -> updated.removeAt(index)
                        }
                        replace(expected, updated)
                    }.show()
                }
            }.apply { contentDescription = "Sırayı düzenle: ${entry.title}"; actionButtons.add(this) })
            list.addView(row); Ui.gap(this, list, 10)
        }
        showPreview()
    }

    private fun replace(expected: List<String>, updated: List<String>) {
        if (!busy) io({ store.replaceReadingOrder(expected, updated) }) { state.preview = null; reload() }
    }

    private fun chooseSeries() {
        if (busy) return
        val expected = ids.toList()
        val available = records.filter { it.id !in expected }
        if (available.isEmpty()) { notice("Eklenecek seri yok. Önce kütüphanene seri ekle."); return }
        val column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val search = Ui.input(this, "Seri ara", 300); column.addView(search)
        var shown = available
        val adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, shown.map { it.title }.toMutableList())
        val choices = ListView(this).apply { this.adapter = adapter }
        column.addView(choices, LinearLayout.LayoutParams(-1, with(Ui) { dp(280) }))
        Ui.watch(search) {
            val query = search.text.toString().lowercase(java.util.Locale.forLanguageTag("tr-TR"))
            shown = available.filter { (listOf(it.title) + it.alternativeTitles).any { name -> name.lowercase(java.util.Locale.forLanguageTag("tr-TR")).contains(query) } }
            adapter.clear(); adapter.addAll(shown.map { it.title }); adapter.notifyDataSetChanged()
        }
        val picker = AlertDialog.Builder(this).setTitle("Sıraya seri ekle").setView(column).setNegativeButton("Vazgeç", null).create()
        choices.setOnItemClickListener { _, _, index, _ -> picker.dismiss(); replace(expected, expected + shown[index].id) }
        picker.show()
    }

    fun previewImport(text: String) {
        if (busy) return
        io({ prepareImport(text) }) { showPreview() }
    }

    private fun prepareImport(text: String) {
        val next = ReadingOrder.decode(text)
        ReadingOrder.validate(next, store.all())
        state.preview = store.readingOrder() to next
    }

    private fun showPreview() {
        val preview = state.preview ?: return
        if (dialog?.isShowing == true || busy) return
        val names = records.associate { it.id to it.title }
        val summary = preview.second.take(20).mapIndexed { index, id -> "${index + 1}. ${names[id] ?: "Bulunamayan seri"}" }.joinToString("\n")
        dialog = AlertDialog.Builder(this).setTitle("Okuma sırası önizlemesi")
            .setMessage("${preview.second.size} seri:\n$summary${if (preview.second.size > 20) "\n…" else ""}\n\nMevcut sıra değiştirilecek. Kütüphane ve okuma durumları korunur.")
            .setNegativeButton("Vazgeç") { _, _ -> state.preview = null }
            .setPositiveButton("Sırayı uygula", null)
            .setOnCancelListener { state.preview = null }.show()
        dialog?.getButton(AlertDialog.BUTTON_POSITIVE)?.setOnClickListener {
            if (!busy) {
                state.preview = null; dialog?.dismiss()
                replace(preview.first, preview.second)
            }
        }
    }

    override fun onBusyChanged(active: Boolean) {
        dialog?.getButton(AlertDialog.BUTTON_POSITIVE)?.isEnabled = !active
    }

    override fun onDestroy() { dialog?.dismiss(); super.onDestroy() }
}
