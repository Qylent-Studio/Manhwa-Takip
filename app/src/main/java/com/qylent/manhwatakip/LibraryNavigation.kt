package com.qylent.manhwatakip

import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.drawable.RippleDrawable
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout

/** Lightweight native navigation; active targets never recreate a conversation. */
object LibraryNavigation {
    enum class Destination(val label: Int, val icon: Int, val target: Class<*>) {
        HOME(R.string.home_title, R.drawable.ic_home, MainActivity::class.java),
        LIBRARY(R.string.library_title, R.drawable.ic_library, LibraryListActivity::class.java),
        AI(R.string.ai_title, R.drawable.ic_chat, AiActivity::class.java),
        SITES(R.string.sites_title, R.drawable.ic_globe, SitesActivity::class.java),
        SETTINGS(R.string.settings_title, R.drawable.ic_settings, SettingsActivity::class.java)
    }
    /** The bar's row; the mark behind the open tab slides over from the tab the user came from. */
    open class Strip(activity: android.app.Activity, val current: Destination) : LinearLayout(activity) {
        private val density = resources.displayMetrics.density
        private val mark = if (Ui.tokens.glass) Glass.Pane(ThemeCatalog.withAlpha(Ui.green, 0.14f), Ui.dark, 30 * density)
            else Glass.Pane(ThemeCatalog.withAlpha(Ui.green, 0.1f), Ui.dark, Ui.tokens.radius, rim = false)
        private var from = current
        private var moved = 1f
        init { setWillNotDraw(false) }
        fun prepare(previous: Destination) { from = previous; moved = 0f; invalidate() }
        fun slide() {
            android.animation.ValueAnimator.ofFloat(0f, 1f).apply {
                duration = SLIDE + 60; interpolator = android.view.animation.LinearInterpolator()
                addUpdateListener { moved = it.animatedValue as Float; invalidate() }
            }.start()
        }
        override fun onDraw(canvas: android.graphics.Canvas) {
            val start = getChildAt(from.ordinal) ?: return; val end = getChildAt(current.ordinal) ?: return
            // The front edge runs ahead and the back edge catches up, so the mark stretches like a drop.
            val lead = 1 - (1 - moved) * (1 - moved) * (1 - moved); val trail = moved * moved * (3 - 2 * moved)
            val right = current.ordinal > from.ordinal
            fun at(a: Int, b: Int, share: Float) = (a + (b - a) * share).toInt()
            mark.setBounds(at(start.left, end.left, if (right) trail else lead), end.top, at(start.right, end.right, if (right) lead else trail), end.bottom)
            mark.draw(canvas)
        }
    }

    private const val SLIDE = 300L
    private var shown: Destination? = null
    private fun strip(page: View) = page.findViewWithTag<View>("libraryNavigation") as? Strip
    /** Everything on the page except the bar, which stays where it is. */
    private fun moving(page: LinearLayout, bar: Strip): List<View> = (0 until page.childCount).map(page::getChildAt).filter { it !== bar }
        .map { if (bar.parent === it) (bar as Glass.Bar).content as View else it }
    private fun distance(view: View) = view.resources.displayMetrics.widthPixels * 0.4f

    /** Called whenever a screen comes to the front: tabs to the right come in from the right, tabs to the left from the left. */
    fun arrive(page: LinearLayout) {
        val bar = strip(page) ?: return
        val previous = shown; shown = bar.current
        val views = moving(page, bar)
        views.forEach { it.animate().cancel(); it.translationX = 0f; it.alpha = 1f }
        if (previous == null || previous == bar.current) return
        val side = if (bar.current > previous) 1 else -1
        bar.prepare(previous)
        views.forEach { it.translationX = side * distance(it); it.alpha = 0f }
        // Starts with the first drawn frame, so building the screen does not swallow the beginning.
        page.post {
            bar.slide()
            views.forEach { it.animate().translationX(0f).alpha(1f).setDuration(SLIDE).setInterpolator(android.view.animation.DecelerateInterpolator(2f)) }
        }
    }
    private fun leave(activity: LibraryActivity, destination: Destination) {
        val page = activity.window.decorView.findViewWithTag<View>("libraryPage") as? LinearLayout ?: return
        val bar = strip(page) ?: return
        val side = destination.compareTo(bar.current).coerceIn(-1, 1)
        if (side != 0) moving(page, bar).forEach { it.animate().translationX(-side * distance(it)).setDuration(SLIDE).setInterpolator(android.view.animation.DecelerateInterpolator(2f)) }
    }

    /** Adds the bar below the page; a glass theme lets it float over [content], whose scrolling part is [scroller]. */
    fun attach(activity: LibraryActivity, page: LinearLayout, current: Destination, content: View, scroller: () -> View = { content }, canNavigate: () -> Boolean) {
        val bar = create(activity, current, canNavigate)
        if (bar is Glass.Bar) Glass.float(activity, page, content, bar, scroller) else page.addView(bar)
    }
    fun create(activity: LibraryActivity, current: Destination, canNavigate: () -> Boolean): View = (if (Ui.tokens.glass) Glass.Bar(activity, current) else Strip(activity, current)).apply {
        val glass = Ui.tokens.glass
        if (glass) with(Ui) { activity.dp(5) }.let { setPadding(it, it, it, it) }
        tag = "libraryNavigation"
        gravity = Gravity.CENTER_VERTICAL
        minimumHeight = with(Ui) { activity.dp(64) }
        Destination.entries.forEach { destination ->
            addView(LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
                minimumHeight = with(Ui) { activity.dp(if (glass) 56 else 64) }
                contentDescription = activity.getString(R.string.nav_description, activity.getString(destination.label))
                isFocusable = true; isSelected = destination == current
                val capsule = 30 * activity.resources.displayMetrics.density
                background = RippleDrawable(ColorStateList.valueOf(ThemeCatalog.withAlpha(Ui.green, 0.2f)), null, Glass.Pane(-1, false, if (glass) capsule else Ui.tokens.radius, rim = false))
                addView(ImageView(activity).apply {
                    setImageResource(destination.icon)
                    imageTintList = ColorStateList.valueOf(if (destination == current) Ui.green else Ui.muted)
                    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                }, LinearLayout.LayoutParams(with(Ui) { activity.dp(20) }, with(Ui) { activity.dp(20) }))
                addView(Ui.text(activity, activity.getString(destination.label), 10f, destination == current).apply {
                    gravity = Gravity.CENTER; maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END
                    setTextColor(if (destination == current) Ui.green else Ui.muted)
                    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                    setPadding(0, with(Ui) { activity.dp(4) }, 0, 0)
                })
                setOnClickListener {
                    if (destination != current && canNavigate()) open(activity, destination)
                }
            }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        }
    }
    /** Reuses an open tab. Home closes the others, so Back leaves the app; the rest only come forward and keep their choices. */
    fun open(activity: LibraryActivity, destination: Destination) { leave(activity, destination); open(activity, destination.target) }
    private fun open(activity: LibraryActivity, target: Class<*>) {
        val home = target == MainActivity::class.java
        // Going home closes the screen on top, so that one fades out; otherwise the new screen fades in on top.
        val fade = if (home) android.app.ActivityOptions.makeCustomAnimation(activity, R.anim.screen_hold, R.anim.screen_fade_out)
            else android.app.ActivityOptions.makeCustomAnimation(activity, R.anim.screen_fade_in, R.anim.screen_hold)
        activity.startActivity(Intent(activity, target).addFlags(if (home)
            Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP else Intent.FLAG_ACTIVITY_REORDER_TO_FRONT), fade.toBundle())
    }

    /** Chat and share are two halves of the AI tab. */
    fun aiSwitch(activity: LibraryActivity, sharing: Boolean, canNavigate: () -> Boolean): View = LinearLayout(activity).apply {
        listOf(Triple(R.string.ai_chat_tab, R.string.chat_title, AiActivity::class.java), Triple(R.string.ai_share_tab, R.string.ai_share_title, ChatGptActivity::class.java))
            .forEachIndexed { index, (label, description, target) ->
                val current = sharing == (index == 1)
                addView(Ui.button(activity, activity.getString(label), current) { if (!current && canNavigate()) open(activity, target) }.apply {
                    contentDescription = activity.getString(description); isSelected = current
                }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { if (index == 1) marginStart = with(Ui) { activity.dp(8) } })
            }
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = with(Ui) { activity.dp(10) } }
    }
}
