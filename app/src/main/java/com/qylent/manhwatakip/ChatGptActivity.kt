package com.qylent.manhwatakip

import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.ProgressBar
import android.widget.RadioButton
import android.widget.TextView
import android.widget.CheckBox
import android.widget.Spinner
import android.widget.AdapterView
import androidx.core.content.FileProvider
import java.io.File
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import java.time.LocalDate
import java.util.concurrent.Executor

class ChatGptActivity : LibraryActivity() {
    private companion object {
        val GOALS = listOf(ChatGptMode.RECOMMEND to "Yeni seri öner", ChatGptMode.SUMMARIZE to "Özet çıkar", ChatGptMode.SERIES to "Listemi ver")
    }
    data class Source(val records: List<Series>, val categories: List<CategoryDefinition>, val history: List<ProgressChange>, val exampleSites: List<String> = emptyList())
    class State : ViewModel() {
        var output: String? = null
        var pendingOutput: String? = null
        var files: Map<String, ByteArray>? = null
        var fields: Set<AiShareField> = emptySet()
        var selectedIds: Set<String>? = null
        var statusFilter = 0
        var mode = ChatGptMode.RECOMMEND
        var sites: List<ReadingSite> = emptyList()
        var siteCounts: Map<String, Int> = emptyMap()
        var shareWhenReady = false
        var pendingZip: ByteArray? = null
        private var outputSource: Source? = null
        var sourceCheckRequested = false
        fun acceptOutput(source: Source, files: Map<String, ByteArray>) {
            outputSource = source; this.files = files
            output = files.getValue("context.json").toString(Charsets.UTF_8)
        }
        fun clearOutput() {
            output = null; files = null; outputSource = null
            pendingOutput = null; pendingZip = null
            sourceCheckRequested = false
        }
        fun observeSource(source: Source): Boolean {
            if (outputSource == null || outputSource == source) return false
            val onlySites = outputSource!!.copy(exampleSites = source.exampleSites) == source
            clearOutput(); message = "${if (onlySites) "Örnek siteler" else "Kütüphane"} değişti; önizlemeyi yeniden oluştur."
            return true
        }
        fun importApplied(count: Int) {
            clearOutput(); message = "$count seri değişikliği uygulandı."
        }
        var draft = ""
        var preview: ChatGptPreview? = null
        var searchNewCovers = false
        var recommendationCovers = RecommendationCovers()
        var busy = false
        var message = "Çıktıyı ChatGPT'ye gönder; dönen seri JSON'unu aşağıdan içe aktar."
        val revision = MutableLiveData(0)
        fun <T> run(executor: Executor, work: () -> T, completed: (T) -> Unit) {
            if (busy) return
            busy = true; revision.value = revision.value!! + 1
            executor.execute {
                val result = runCatching(work)
                Handler(Looper.getMainLooper()).post {
                    busy = false
                    result.fold(completed) { error ->
                        message = if (error is IllegalArgumentException) error.message ?: "JSON geçersiz." else "İşlem tamamlanamadı; kayıtların korunuyor. Tekrar deneyebilirsin."
                    }
                    revision.value = revision.value!! + 1
                }
            }
        }
    }
    private val state by lazy { ViewModelProvider(this)[State::class.java] }
    private val executor get() = (application as LibraryApplication).executor
    private lateinit var input: EditText
    private lateinit var output: EditText
    private lateinit var status: TextView
    private lateinit var selectionSummary: TextView
    private lateinit var goals: List<RadioButton>
    private lateinit var siteList: LinearLayout
    private lateinit var outputPanel: LinearLayout
    private lateinit var shareButton: android.widget.Button
    private var shownSites: Pair<List<String>, Map<String, Int>>? = null
    private var previewDialog: AlertDialog? = null
    private var bindingInput = false
    private val outputButtons = mutableListOf<android.widget.Button>()
    private val optionViews = mutableListOf<View>()
    private val zipFile = registerForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        val bytes = state.pendingZip; state.pendingZip = null
        if (uri != null && bytes != null) state.run(executor, {
            contentResolver.openOutputStream(uri, "wt")?.use { it.write(bytes) } ?: error("Dosya açılamadı")
        }) { state.message = "ZIP dosyası kaydedildi." }
    }
    private val exportFile = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        val snapshot = state.pendingOutput
        state.pendingOutput = null
        if (uri != null && snapshot != null) state.run(executor, {
            contentResolver.openOutputStream(uri, "wt")?.use { it.write(snapshot.toByteArray(Charsets.UTF_8)) }
                ?: error("Dosya açılamadı")
        }) { state.message = "ChatGPT JSON dosyası kaydedildi." }
        else if (uri != null) { state.message = "Çıktıyı yeniden oluşturup dosyaya kaydet."; render() }
    }
    private val importFile = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) state.run(executor, {
            val text = contentResolver.openInputStream(uri)?.use(ChatGptTransfer::read) ?: error("Dosya açılamadı")
            text to ChatGptTransfer.preview(text, store.all())
        }) { (text, preview) -> state.draft = text; state.preview = preview; state.searchNewCovers = false; state.recommendationCovers = RecommendationCovers(); state.message = "Dosya doğrulandı; değişiklikleri incele." }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        shell("AI ile paylaş", back = false)
        if (state.draft.isEmpty()) state.draft = savedInstanceState?.getString("draft") ?: ""
        (page.getChildAt(0) as LinearLayout).addView(Ui.button(this, "Sohbet") { startActivity(Intent(this, AiActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)) }
            .apply { contentDescription = getString(R.string.chat_title); textSize = 13f; actionButtons.add(this) })
        val column = Ui.scroll(this, page)
        var parent = column
        fun action(label: String, primary: Boolean = false, block: () -> Unit) = Ui.button(this, label, primary, block).also { button ->
            parent.addView(button, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = with(Ui) { dp(8) } })
            actionButtons.add(button)
        }
        fun chips(parent: LinearLayout) = WrapLayout(this, with(Ui) { dp(8) }).also { parent.addView(it) }

        column.addView(Ui.text(this, "1. Ne istiyorsun?", 17f, true)); Ui.gap(this, column, 10)
        val goalRow = chips(column)
        goals = GOALS.map { (mode, label) ->
            Ui.chip(this, RadioButton(this), label).apply {
                isSaveEnabled = false; tag = mode
                setOnClickListener { if (state.mode != mode) { state.mode = mode; invalidateOutput() } }
                goalRow.addView(this); optionViews.add(this)
            }
        }

        Ui.section(this, column, "2. Ne paylaşılsın?")
        val fieldRow = chips(column)
        fieldRow.addView(Ui.chip(this, CheckBox(this), "Seri adı (zorunlu)").apply { isChecked = true; isEnabled = false })
        val labels = listOf("Durum", "Son bölüm", "Beğeni", "Kategoriler", "Notlar", "Nedenler", "Bağlantı", "Geçmiş")
        AiShareField.entries.forEachIndexed { index, field ->
            fieldRow.addView(Ui.chip(this, CheckBox(this), labels[index]).apply {
                isSaveEnabled = false; isChecked = field in state.fields
                setOnCheckedChangeListener { _, checked ->
                    state.fields = if (checked) state.fields + field else state.fields - field
                    invalidateOutput()
                }; optionViews.add(this)
            })
        }
        Ui.gap(this, column)
        selectionSummary = Ui.text(this, "", 13f).apply { setTextColor(Ui.muted) }.also { column.addView(it) }
        column.addView(Spinner(this).apply {
            isSaveEnabled = false; minimumHeight = with(Ui) { dp(48) }; contentDescription = "Paylaşılacak okuma durumu"
            adapter = ArrayAdapter(this@ChatGptActivity, android.R.layout.simple_spinner_dropdown_item, listOf("Hepsi") + ReadingStatus.entries.map { it.label })
            setSelection(state.statusFilter)
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onNothingSelected(parent: AdapterView<*>?) = Unit
                override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                    if (state.statusFilter != position) { state.statusFilter = position; invalidateOutput() }
                }
            }; optionViews.add(this)
        })
        action("Seri seç") {
            val rows = store.all()
            val ids = (state.selectedIds ?: rows.map { it.id }.toSet()).toMutableSet()
            AlertDialog.Builder(this).setTitle("Paylaşılacak seriler")
                .setMultiChoiceItems(rows.map { it.title }.toTypedArray(), rows.map { it.id in ids }.toBooleanArray()) { _, index, checked ->
                    if (checked) ids.add(rows[index].id) else ids.remove(rows[index].id)
                }.setNeutralButton("Hepsi") { _, _ -> state.selectedIds = null; invalidateOutput() }
                .setNegativeButton("İptal", null).setPositiveButton("Seçimi uygula") { _, _ -> state.selectedIds = ids; invalidateOutput() }.show()
        }

        Ui.section(this, column, "3. Örnek siteler")
        column.addView(Ui.text(this, "Serilerinin bağlantılarından kaydedildi. Yalnızca site adresi gider.", 13f).apply { setTextColor(Ui.muted) })
        Ui.gap(this, column, 10)
        siteList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }.also { column.addView(it) }
        action("Siteleri düzenle") { LibraryNavigation.open(this, LibraryNavigation.Destination.SITES) }
        Ui.gap(this, column)
        status = Ui.text(this, state.message, 14f).apply { accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE }
        column.addView(status)
        Ui.gap(this, column)
        action("Önizlemeyi oluştur") { createOutput() }
        // Copy, file and ZIP only make sense once there is something to send.
        outputPanel = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; visibility = View.GONE }.also { column.addView(it) }
        parent = outputPanel
        output = Ui.input(this, "ChatGPT JSON çıktısı", 12_000, multiline = true).apply {
            tag = "aiOutput"
            isSaveEnabled = false; isFocusable = false; isCursorVisible = false
            keyListener = null
            setTextIsSelectable(true); minLines = 3; maxLines = 8
        }
        outputPanel.addView(output)
        Ui.gap(this, outputPanel, 8)
        outputButtons.add(action("Çıktıyı kopyala") {
            val text = state.output ?: return@action
            if (text.length > 100_000) { state.message = "Büyük çıktıyı dosyaya kaydet."; render(); return@action }
            getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("ChatGPT JSON", text))
            state.message = "JSON kopyalandı; ChatGPT'ye yapıştırabilirsin."; render()
        })
        outputButtons.add(action("Çıktıyı paylaş") { shareText() })
        outputButtons.add(action("Çıktıyı dosyaya kaydet") {
            state.pendingOutput = state.output
            exportFile.launch("manhwa-chatgpt-${LocalDate.now()}.json")
        })
        outputButtons.add(action("ZIP dosyasına kaydet") {
            state.pendingZip = PortableFiles.zip(state.files ?: return@action)
            zipFile.launch("manhwa-ai-${LocalDate.now()}.zip")
        })
        outputButtons.add(action("JSON paylaş") { sharePackage(false) })
        outputButtons.add(action("ZIP paylaş") { sharePackage(true) })
        parent = column
        Ui.section(this, column, "AI'den geleni içe aktar")
        column.addView(Ui.text(this, "Seri adı, son bölüm ve okuma bağlantısı içeren JSON'u yapıştır. Önizlemede yeni serileri ve mevcut seri değişikliklerini görebilirsin; notların ve diğer bilgilerin korunur.", 14f))
        action("Panodan içe aktar") {
            val clip = getSystemService(ClipboardManager::class.java).primaryClip
            val text = if (clip?.itemCount == 1) clip.getItemAt(0).text?.toString() else null
            if (text == null) { state.message = "Panoda tek bir JSON metni olmalı."; render() } else previewText(text)
        }
        input = Ui.input(this, "ChatGPT JSON'unu yapıştır", ChatGptTransfer.MAX_BYTES, multiline = true).apply {
            isSaveEnabled = false; minLines = 4; maxLines = 12; setText(state.draft)
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                    if (!bindingInput) { state.draft = s.toString(); state.preview = null }
                }
                override fun afterTextChanged(s: Editable?) = Unit
            })
        }
        column.addView(input)
        Ui.gap(this, column, 8)
        column.addView(Ui.text(this, "Örnek: {\"series\":[{\"title\":\"Seri adı\",\"lastChapter\":\"12\",\"url\":\"https://…\"}]}", 13f))
        action("Yapıştırılan JSON'u önizle") { previewText(input.text.toString()) }
        action("Dosya seç") { importFile.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }
        // Short landscape screens need the height, so the button scrolls with the page there.
        shareButton = Ui.button(this, "Paylaş", true) { if (state.output != null) shareText() else { state.shareWhenReady = true; createOutput() } }.also { actionButtons.add(it) }
        val landscape = resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
        (if (landscape) column else page).addView(shareButton, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = with(Ui) { dp(8) } })
        page.addView(LibraryNavigation.create(this, LibraryNavigation.Destination.AI) { !state.busy })
        state.revision.observe(this) { render(); checkResumedSource() }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        // Large JSON stays in memory across rotation; do not exceed Android's saved-state parcel limit.
        if (state.draft.length <= 30_000) outState.putString("draft", state.draft)
        super.onSaveInstanceState(outState)
    }
    override fun onDestroy() { previewDialog?.dismiss(); super.onDestroy() }
    /** Runs on the library executor: export inputs plus the saved site list. */
    private fun source(): Pair<Source, List<ReadingSite>> {
        val records = store.all()
        val sites = (application as LibraryApplication).rememberSites(records)
        return Source(records, store.categoryDefinitions(), store.history(), sites.filter { it.selected }.map { it.host }) to sites
    }
    private fun showSource(source: Source, sites: List<ReadingSite>) {
        state.sites = sites; state.siteCounts = ReadingSites.counts(source.records)
    }
    override fun onResume() {
        super.onResume()
        // A chooser/SAF return is not itself a revision. Compare the actual export inputs.
        state.sourceCheckRequested = true
        checkResumedSource()
    }
    private fun checkResumedSource() {
        // If an operation spans resume, its completion revision performs the deferred check.
        if (!state.sourceCheckRequested || state.busy) return
        state.sourceCheckRequested = false
        state.run(executor, { source() }) { (source, sites) -> showSource(source, sites); state.observeSource(source) }
    }
    private fun selectSite(host: String, selected: Boolean) = state.run(executor, {
        (application as LibraryApplication).changeSites { ReadingSites.select(it, host, selected) }
        source()
    }) { (source, sites) -> showSource(source, sites); state.observeSource(source) }
    private fun createOutput() {
        val mode = state.mode; val fields = state.fields; val ids = state.selectedIds
        val filter = state.statusFilter
        state.run(executor, {
            val (source, sites) = source()
            val options = AiShareOptions(fields, ids, source.exampleSites)
            Triple(source, sites, AiPackage.files(source.records.filter { filter == 0 || it.status == ReadingStatus.entries[filter - 1] }, source.categories, source.history, mode, options))
        }) { (source, sites, files) ->
            showSource(source, sites)
            state.acceptOutput(source, files)
            val text = state.output!!
            state.message = if (text.length > 12_000) "Önizlemede ilk 12.000 karakter gösteriliyor. Kopyalama, paylaşma ve dosya çıktısı tam JSON'u kullanır." else "JSON hazır; kopyalayabilir, paylaşabilir veya dosyaya kaydedebilirsin."
        }
    }
    private fun invalidateOutput() {
        if (state.output != null) state.message = "Seçim değişti; önizlemeyi yeniden oluştur."
        state.clearOutput()
        render()
    }
    private fun shareText() {
        val text = state.output ?: return
        // Longer text does not fit an Android share intent; the same content goes as a file.
        if (text.length > 100_000) { sharePackage(false); return }
        startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), "ChatGPT JSON çıktısını paylaş"))
    }
    private fun renderSites() {
        val shown = state.sites.map { it.host } to state.siteCounts
        if (shown != shownSites) {
            shownSites = shown; siteList.removeAllViews()
            if (state.sites.isEmpty()) siteList.addView(Ui.text(this, "Henüz site yok. Bir seriye okuma bağlantısı eklediğinde sitesi burada görünür.", 14f).apply { setPadding(0, 0, 0, with(Ui) { dp(10) }) })
            state.sites.forEach { site -> siteList.addView(Ui.siteRow(this, site, state.siteCounts[site.host] ?: 0) { selectSite(site.host, it) }) }
        }
        val selected = state.sites.filter { it.selected }.mapTo(mutableSetOf()) { it.host }
        Ui.siteBoxes(siteList).forEach { it.isChecked = it.tag in selected; it.isEnabled = !state.busy }
        shareButton.text = if (selected.isEmpty()) "Paylaş" else "${selected.size} örnek siteyle paylaş"
    }
    private fun sharePackage(zipped: Boolean) {
        val files = state.files ?: return
        val bytes = if (zipped) PortableFiles.zip(files) else files.getValue("context.json")
        state.run(executor, {
            val directory = File(cacheDir, "shared-exports").apply { mkdirs() }
            directory.listFiles()?.filter { it.isFile && it.lastModified() < System.currentTimeMillis() - 86_400_000 }?.forEach { it.delete() }
            File(directory, "${java.util.UUID.randomUUID()}.${if (zipped) "zip" else "json"}").apply { writeBytes(bytes) }
        }) { file ->
            val uri = FileProvider.getUriForFile(this, "$packageName.exports", file)
            val send = Intent(Intent.ACTION_SEND).setType(if (zipped) "application/zip" else "application/json")
                .putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            send.clipData = ClipData.newRawUri("AI paketi", uri)
            startActivity(Intent.createChooser(send, "Dosyayı paylaş"))
        }
    }
    private fun previewText(text: String) {
        state.run(executor, { ChatGptTransfer.preview(text, store.all()) }) { preview ->
            state.draft = text; state.preview = preview; state.searchNewCovers = false; state.recommendationCovers = RecommendationCovers(); state.message = "JSON doğrulandı; değişiklikleri incele."
        }
    }
    private fun render() {
        if (!::input.isInitialized) return
        findViewById<ProgressBar>(R.id.loading).visibility = if (state.busy) View.VISIBLE else View.GONE
        actionButtons.forEach { it.isEnabled = !state.busy }
        optionViews.forEach { it.isEnabled = !state.busy }
        outputButtons.forEach { it.isEnabled = !state.busy && state.output != null }
        input.isEnabled = !state.busy
        outputPanel.visibility = if (state.output != null) View.VISIBLE else View.GONE
        goals.forEach { it.isChecked = it.tag == state.mode }
        renderSites()
        status.text = if (state.busy) "İşlem sürüyor…" else state.message
        selectionSummary.text = "Seri: ${state.selectedIds?.size ?: "Hepsi"} · Durum: ${if (state.statusFilter == 0) "Hepsi" else ReadingStatus.entries[state.statusFilter - 1].label}"
        val display = state.output?.take(12_000).orEmpty()
        if (output.text.toString() != display) output.setText(display)
        if (input.text.toString() != state.draft) {
            bindingInput = true; input.setText(state.draft); bindingInput = false
        }
        if (!state.busy && previewDialog?.isShowing != true) state.preview?.let(::confirmPreview)
        if (!state.busy && state.shareWhenReady) { state.shareWhenReady = false; shareText() }
    }
    private fun confirmPreview(preview: ChatGptPreview) {
        val additions = preview.changes.count { it.before == null }
        val column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(24, 16, 24, 8) }
        column.addView(Ui.text(this, "$additions yeni seri, ${preview.changes.size - additions} güncelleme, ${preview.unchanged} aynı kayıt.\nHer satıra dokunarak değişiklikleri incele. Onay vermeden kayıt yapılmaz.", 14f))
        val list = ListView(this).apply {
            adapter = ArrayAdapter(this@ChatGptActivity, android.R.layout.simple_list_item_1,
                preview.changes.map { "${if (it.before == null) "Yeni" else "Güncellenecek"}: ${it.after.title}" })
            setOnItemClickListener { _, _, position, _ ->
                val proposal = preview.changes[position]
                AlertDialog.Builder(this@ChatGptActivity).setTitle(proposal.after.title).setMessage(AiProtocol.preview(proposal)).setPositiveButton("Kapat", null).show()
            }
        }
        column.addView(list, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, with(Ui) { dp(240) }))
        if (additions > 0) {
            column.addView(CheckBox(this).apply {
                text = "Yeni serilerin eksik kapaklarını ara ve otomatik kaydet"
                isChecked = state.searchNewCovers
                setOnCheckedChangeListener { _, checked -> state.searchNewCovers = checked }
            })
            column.addView(Ui.text(this, "Yalnızca onaylanan yeni seri adları ve bağlantıları Türkçe kataloglarda aranır. Mevcut kapaklar korunur; hatada seri kalır. İlerleme ve Durdur: Kütüphane. Süren kuyruk varsa bu aramalar sıranın sonuna eklenir. AI hizmetine gönderilmez.", 12f))
        }
        previewDialog = AlertDialog.Builder(this).setTitle("ChatGPT içe aktarma önizlemesi").setView(column)
            .setNegativeButton("İptal") { _, _ -> state.preview = null }
            .setPositiveButton(if (preview.changes.isEmpty()) "Kapat" else "Onayla ve içe aktar") { _, _ ->
                state.preview = null
                val searchCovers = state.searchNewCovers
                val coverRequest = state.recommendationCovers
                if (preview.changes.isNotEmpty()) state.run(executor, { store.applyTransfer(preview.changes) }) { result ->
                    state.importApplied(result.size)
                    if (searchCovers) state.message += if (coverRequest.start(application as LibraryApplication, preview, result, true))
                        " Yeni serilerin kapak araması sıraya alındı. İlerleme/Durdur: Kütüphane."
                    else " Kapak işi eklenmedi (yeni seri yok veya bu onay zaten sıraya alındı)."
                }
            }.setOnCancelListener { state.preview = null }.show()
    }
}
