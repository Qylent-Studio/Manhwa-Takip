package com.qylent.manhwatakip

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.TaskStackBuilder
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.PersistableBundle
import java.math.RoundingMode
import java.time.Duration
import java.time.LocalTime
import java.time.ZonedDateTime
import java.util.concurrent.atomic.AtomicBoolean
import org.json.JSONObject

/** Last answer of a series' own site. It can be fetched again at any time, so it stays out of the library and backups. */
data class SiteState(val url: String, val latest: String = "", val completed: Boolean? = null, val notified: String = "",
    val checkedAt: Long = 0, val error: String = "", val total: Int = 0) {
    fun encode() = JSONObject().put("url", url).put("latest", latest).put("notified", notified).put("checkedAt", checkedAt).put("error", error).put("total", total).apply {
        completed?.let { put("completed", it) }
    }
    companion object {
        fun decode(value: String): SiteState? = runCatching {
            JSONObject(value).let { SiteState(it.getString("url"), it.getString("latest"), it.opt("completed") as? Boolean, it.getString("notified"), it.getLong("checkedAt"), it.getString("error"), it.optInt("total")) }
        }.getOrNull()
    }
}

/** Looks at the sites of "Devam ediyor" series and tells which ones have something new. */
class ChapterWatch(private val context: Context, private val web: PublicWebClient = PublicWebClient()) {
    data class News(val entry: Series, val text: String)
    private val prefs = context.getSharedPreferences("chapter_watch", Context.MODE_PRIVATE)
    private val running = AtomicBoolean(false)
    /** Checked and total while a run is going on. */
    @Volatile var progress: Pair<Int, Int>? = null
        private set

    /** Known site answers; one that belongs to an older link of the series is ignored. */
    fun states(entries: List<Series>): Map<String, SiteState> = entries.mapNotNull { entry ->
        prefs.getString(entry.id, null)?.let(SiteState::decode)?.takeIf { it.url == entry.url }?.let { entry.id to it }
    }.toMap()

    fun check(entry: Series): SiteState {
        val before = states(listOf(entry))[entry.id]
        val after = runCatching {
            val page = web.getPage(ChapterPage.seriesUrl(entry.url))
            val info = ChapterPage.parse(String(page.bytes, Charsets.UTF_8), page.url)
            require(info.latest != null || info.completed != null) { "Sayfada bölüm bilgisi bulunamadı." }
            SiteState(entry.url, info.latest ?: before?.latest.orEmpty(), info.completed ?: before?.completed, total = info.total ?: 0)
        }.getOrElse { problem ->
            (before ?: SiteState(entry.url)).copy(error = (problem as? IllegalArgumentException)?.message ?: "Siteye ulaşılamadı.")
        }
        // Whoever asked sees or is notified about this chapter now, so it is not announced twice.
        return after.copy(checkedAt = System.currentTimeMillis(), notified = after.latest.ifEmpty { before?.notified.orEmpty() })
            .also { check(prefs.edit().putString(entry.id, it.encode().toString()).commit()) }
    }

    /** The page has not been looked at today. */
    fun stale(state: SiteState?) = System.currentTimeMillis() - (state?.checkedAt ?: 0) !in 0 until DAY

    /** One site page per series with a pause in between. Returns null when another run is already going on. */
    fun run(all: List<Series>, minAge: Long, everything: Boolean = false, stopped: () -> Boolean = { false }): List<News>? {
        if (!running.compareAndSet(false, true)) return null
        try {
            val known = states(all)
            val now = System.currentTimeMillis()
            val due = (if (everything) all.filter { it.url.isNotBlank() } else followed(all)).filter { now - (known[it.id]?.checkedAt ?: 0) !in 0 until minAge }
            val news = mutableListOf<News>()
            for ((index, entry) in due.withIndex()) {
                progress = index to due.size
                if (stopped()) break
                if (index > 0) Thread.sleep(PAUSE)
                val after = check(entry)
                if (entry.status == ReadingStatus.ONGOING) news(entry, known[entry.id], after)?.let { news.add(News(entry, it)) }
            }
            val ids = all.mapTo(mutableSetOf()) { it.id }
            prefs.edit().apply { prefs.all.keys.filter { it !in ids }.forEach(::remove) }.apply()
            return news
        } finally { progress = null; running.set(false) }
    }

    fun announce(news: List<News>) {
        val manager = context.getSystemService(NotificationManager::class.java)
        if (news.isEmpty() || !manager.areNotificationsEnabled()) return
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "Yeni bölümler", NotificationManager.IMPORTANCE_DEFAULT))
        fun base(title: String, text: String) = Notification.Builder(context, CHANNEL).setSmallIcon(R.drawable.ic_library)
            .setContentTitle(title).setContentText(text).setAutoCancel(true).setGroup(CHANNEL)
        val home = Intent(context, MainActivity::class.java)
        // shortcut: 20 separate notifications (Android allows 50 per app); the rest are counted in the summary.
        news.take(20).forEach { (entry, text) ->
            val open = TaskStackBuilder.create(context).addNextIntent(home)
                .addNextIntent(Intent(context, DetailActivity::class.java).putExtra("seriesId", entry.id))
                .getPendingIntent(entry.id.hashCode(), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            manager.notify(entry.id, 1, base(entry.title, text).setContentIntent(open).build())
        }
        if (news.size > 1) manager.notify(CHANNEL, 0, base("Yeni bölümler", "${news.size} seride yenilik var").setGroupSummary(true)
            .setContentIntent(PendingIntent.getActivity(context, 0, home, PendingIntent.FLAG_IMMUTABLE)).build())
    }

    /** Keeps one daily job at the chosen time; it survives a restart and waits for a network. */
    fun schedule(renew: Boolean = false) {
        val scheduler = context.getSystemService(JobScheduler::class.java)
        val preferences = AppPreferences(context)
        if (!preferences.watchEnabled) { scheduler.cancel(JOB); return }
        if (!renew && scheduler.getPendingJob(JOB)?.extras?.getInt("minute", -1) == preferences.watchMinute) return
        scheduler.schedule(JobInfo.Builder(JOB, ComponentName(context, ChapterWatchJob::class.java))
            .setMinimumLatency(delay(ZonedDateTime.now(), preferences.watchMinute).toMillis())
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPersisted(true)
            .setExtras(PersistableBundle().apply { putInt("minute", preferences.watchMinute) }).build())
    }

    companion object {
        private const val CHANNEL = "new_chapters"
        private const val JOB = 1
        private const val PAUSE = 1500L
        const val DAY = 24 * 60 * 60_000L

        /** "Bölüm 12 / 103": last read and the newest one on the site. */
        fun position(context: Context, entry: Series, state: SiteState?): String {
            val latest = state?.latest.orEmpty()
            return if (entry.lastChapter.isNotBlank()) context.getString(R.string.chapter_number, entry.lastChapter + if (latest.isEmpty()) "" else " / $latest")
                else if (latest.isNotEmpty()) context.getString(R.string.chapter_on_site, latest) else context.getString(R.string.chapter_missing)
        }

        fun followed(entries: List<Series>) = entries.filter { it.status == ReadingStatus.ONGOING && it.url.isNotBlank() }

        /** Whole chapters published after the last read one; 0 when the reader is up to date or never entered a chapter. */
        fun unread(entry: Series, state: SiteState?): Int = if (state == null || state.latest.isEmpty() || entry.lastChapter.isBlank()) 0
            else ReadingHistory.chapter(state.latest).subtract(ReadingHistory.chapter(entry.lastChapter)).setScale(0, RoundingMode.CEILING).toInt().coerceAtLeast(0)

        /** The first look at a series without a recorded chapter only sets the starting point. */
        internal fun news(entry: Series, before: SiteState?, after: SiteState): String? {
            val known = listOf(entry.lastChapter, before?.notified.orEmpty()).filter(String::isNotBlank).maxOfOrNull(ReadingHistory::chapter)
            val chapter = after.latest.takeIf { it.isNotEmpty() && known != null && ReadingHistory.chapter(it) > known }
            val ended = after.completed == true && before?.completed == false
            val count = unread(entry, after)
            return listOfNotNull(chapter?.let { "Bölüm $it yayımlandı" + if (count > 1) " · okumadığın $count bölüm var" else "" },
                "Seri tamamlandı".takeIf { ended }).takeIf { it.isNotEmpty() }?.joinToString(" · ")
        }

        fun describe(entry: Series, state: SiteState?): String {
            if (state == null || state.latest.isEmpty()) return state?.error?.ifEmpty { null } ?: "Henüz kontrol edilmedi"
            val count = unread(entry, state)
            return listOfNotNull(if (count > 0) "$count yeni bölüm" else if (entry.lastChapter.isBlank()) null else "Güncelsin", "son bölüm ${state.latest}",
                state.total.takeIf { it > 0 }?.let { "toplam $it" },
                "Seri tamamlandı".takeIf { state.completed == true }, "son kontrol başarısız".takeIf { state.error.isNotEmpty() }).joinToString(" · ")
        }

        internal fun delay(now: ZonedDateTime, minute: Int): Duration {
            val today = now.with(LocalTime.of(minute / 60, minute % 60))
            return Duration.between(now, if (today.isAfter(now)) today else today.plusDays(1))
        }
    }
}

class ChapterWatchJob : JobService() {
    @Volatile private var stopped = false
    override fun onStartJob(params: JobParameters): Boolean {
        val app = application as LibraryApplication
        Thread {
            // A run that was cut short continues with the series it had not reached yet.
            runCatching { app.watch.run(app.store.all(), 60 * 60_000L, stopped = { stopped })?.let(app.watch::announce) }
            if (!stopped) { jobFinished(params, false); app.watch.schedule(renew = true) }
        }.start()
        return true
    }
    override fun onStopJob(params: JobParameters): Boolean { stopped = true; return true }
}
