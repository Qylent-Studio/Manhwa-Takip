package com.qylent.manhwatakip

import android.Manifest
import android.app.AlertDialog
import android.app.NotificationManager
import android.app.TimePickerDialog
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.Switch
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import com.qylent.manhwatakip.Ui.dp
import java.util.Locale

/** Series the reader waits on: daily check time, notifications and what the sites answered. */
class WatchActivity : LibraryActivity() {
    private val app get() = application as LibraryApplication
    private val preferences by lazy { AppPreferences(this) }
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var permission: Button
    private lateinit var time: Button
    private lateinit var checkNow: Button
    private lateinit var checkAll: Button
    private lateinit var progress: TextView
    private lateinit var list: LinearLayout
    private var wasRunning = false
    private val askPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { showPermission() }
    private val poll = object : Runnable {
        override fun run() {
            val state = app.watch.progress
            checkNow.isEnabled = state == null; checkAll.isEnabled = state == null
            progress.text = state?.let { (done, total) -> "Kontrol ediliyor · $done/$total · bu ekrandan çıkabilirsin" }.orEmpty()
            if (wasRunning && state == null) reload()
            wasRunning = state != null
            handler.postDelayed(this, 500)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        shell("Bölüm takibi")
        val column = Ui.scroll(this, page)
        column.addView(Ui.text(this, "Durumu \"Devam ediyor\" olan serilerin sayfasına günde bir kez bakılır; yeni bölüm çıkınca veya seri tamamlanınca bildirim gelir.", 14f).apply { setTextColor(Ui.muted) })
        Ui.gap(this, column)
        column.addView(Switch(this).apply {
            text = "Her gün kontrol et"; textSize = 16f; setTextColor(Ui.ink); minimumHeight = dp(52); isChecked = preferences.watchEnabled
            setOnCheckedChangeListener { _, on -> preferences.watchEnabled = on; app.watch.schedule(); showTime() }
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        time = Ui.button(this, "") {
            val minute = preferences.watchMinute
            TimePickerDialog(this, { _, hour, min -> preferences.watchMinute = hour * 60 + min; app.watch.schedule(); showTime() }, minute / 60, minute % 60, true).show()
        }
        column.addView(time)
        Ui.gap(this, column, 8)
        permission = Ui.button(this, "Bildirimlere izin ver", true) { requestNotifications() }
        column.addView(permission)
        Ui.gap(this, column, 8)
        checkNow = Ui.button(this, "Şimdi kontrol et", true) { checkNow(false) }
        column.addView(checkNow)
        Ui.gap(this, column, 8)
        checkAll = Ui.button(this, "Tüm serilerin bölüm sayısını çek") { checkNow(true) }
        column.addView(checkAll)
        progress = Ui.text(this, "", 13f).apply { setTextColor(Ui.muted) }
        column.addView(progress)
        Ui.section(this, column, "Takip edilenler")
        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }.also { column.addView(it) }
        Ui.gap(this, column)
        column.addView(Ui.button(this, "Kategoriden seri al") { chooseCategory() }.also { actionButtons.add(it) })
        showTime()
    }
    override fun onResume() { super.onResume(); showPermission(); reload(); handler.post(poll) }
    override fun onPause() { handler.removeCallbacks(poll); super.onPause() }

    private fun showTime() {
        time.text = String.format(Locale.ROOT, "Kontrol saati · %02d:%02d", preferences.watchMinute / 60, preferences.watchMinute % 60)
        time.isEnabled = preferences.watchEnabled
    }
    private fun showPermission() {
        permission.visibility = if (getSystemService(NotificationManager::class.java).areNotificationsEnabled()) Button.GONE else Button.VISIBLE
    }
    private fun requestNotifications() {
        // Android shows its own question only the first time; after that the switch is in the system settings.
        if (Build.VERSION.SDK_INT >= 33 && !preferences.notificationsAsked) {
            preferences.notificationsAsked = true
            askPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
    }

    private fun reload() = io({ store.all().filter { it.status == ReadingStatus.ONGOING }.let { it to app.watch.states(it) } }) { (entries, states) ->
        list.removeAllViews()
        if (entries.isEmpty()) list.addView(Ui.text(this, "Henüz seri yok. Bir serinin okuma durumunu \"Devam ediyor\" yap veya aşağıdan bir kategorini seç.", 15f).apply { setTextColor(Ui.muted) })
        else if (Build.VERSION.SDK_INT >= 33 && permission.visibility == Button.VISIBLE && !preferences.notificationsAsked) requestNotifications()
        entries.sortedWith(compareByDescending<Series> { ChapterWatch.unread(it, states[it.id]) }.thenBy { it.title }).forEach { list.addView(row(it, states[it.id])) }
    }

    private fun row(entry: Series, state: SiteState?) = LinearLayout(this).apply {
        gravity = Gravity.CENTER_VERTICAL; background = Ui.surface(); setPadding(dp(16), dp(10), dp(8), dp(10)); minimumHeight = dp(68)
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) }
        val fresh = ChapterWatch.unread(entry, state) > 0
        addView(LinearLayout(this@WatchActivity).apply {
            orientation = LinearLayout.VERTICAL
            addView(Ui.text(this@WatchActivity, entry.title, 15f, true).apply { maxLines = 2; ellipsize = android.text.TextUtils.TruncateAt.END })
            addView(Ui.text(this@WatchActivity, if (entry.url.isBlank()) "Takip için okuma bağlantısı ekle" else ChapterWatch.describe(entry, state), 13f, fresh).apply { setTextColor(if (fresh) Ui.green else Ui.muted) })
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        if (fresh) addView(Ui.button(this@WatchActivity, "Oku") { openLink(entry.url) }.apply { contentDescription = "${entry.title}: Oku" })
        setOnClickListener { startActivity(Intent(this@WatchActivity, DetailActivity::class.java).putExtra("seriesId", entry.id)) }
    }

    private fun checkNow(everything: Boolean) {
        checkNow.isEnabled = false; checkAll.isEnabled = false
        app.networkExecutor.execute {
            val result = runCatching { app.watch.run(app.store.all(), if (everything) ChapterWatch.DAY / 2 else 0, everything) }
            // Nobody may be looking at this screen any more, and a chapter is only reported once.
            if (everything || isDestroyed) result.getOrNull()?.let(app.watch::announce)
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                val news = result.getOrNull()
                notice(when { result.isFailure -> "Kontrol tamamlanamadı."; news == null -> "Kontrol zaten sürüyor."; everything -> "Bölüm sayıları güncellendi."; news.isEmpty() -> "Yeni bir şey yok."; else -> "${news.size} seride yenilik var." })
                reload()
            }
        }
    }

    private fun chooseCategory() = io({ store.all().filter { it.status != ReadingStatus.ONGOING } to store.categories() }) { (entries, names) ->
        val groups = names.map { name -> name to entries.filter { entry -> entry.categories.any { CategoryNames.key(it) == CategoryNames.key(name) } } }.filter { it.second.isNotEmpty() }
        if (groups.isEmpty()) { notice("Alınacak seri olan bir kategori yok."); return@io }
        AlertDialog.Builder(this).setTitle("Hangi kategori?").setItems(groups.map { "${it.first} · ${it.second.size} seri" }.toTypedArray()) { _, which ->
            val (name, chosen) = groups[which]
            AlertDialog.Builder(this).setTitle("${chosen.size} seri \"Devam ediyor\" olsun mu?")
                .setMessage("Okuma durumları değişir; \"$name\" kategorisi ve kayıtlı bölümler olduğu gibi kalır.\n\n" + chosen.joinToString("\n") { "${it.title} (${it.status.label})" })
                .setNegativeButton("Vazgeç", null).setPositiveButton("Taşı") { _, _ ->
                    io({ store.applyBulk(chosen, ReadingStatus.ONGOING, emptyList(), emptyList()) }) { reload() }
                }.show()
        }.setNegativeButton("Vazgeç", null).show()
    }
}
