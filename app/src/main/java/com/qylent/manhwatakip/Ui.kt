package com.qylent.manhwatakip

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.text.InputFilter
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.widget.*
import androidx.activity.ComponentActivity

/** Small shared native view helpers; library behavior lives outside the screens. */
object Ui {
    internal var tokens = ThemeCatalog.resolve(ThemeCatalog.CLASSIC, false, null)
    val dark get() = tokens.dark
    val ink get() = tokens.ink
    val muted get() = tokens.muted
    val accent get() = tokens.accent
    val green get() = tokens.actionInk
    val rule get() = tokens.rule
    val paper get() = tokens.paper
    val panel get() = tokens.panel
    val userBubble get() = tokens.userBubble
    fun categoryColor(id: String): Int = when (id) {
        "blue" -> if (dark) Color.rgb(145, 192, 238) else Color.rgb(38, 85, 132)
        "amber" -> if (dark) Color.rgb(231, 194, 119) else Color.rgb(121, 80, 16)
        "purple" -> if (dark) Color.rgb(197, 173, 233) else Color.rgb(105, 67, 143)
        "rose" -> if (dark) Color.rgb(234, 166, 183) else Color.rgb(152, 55, 80)
        "gray" -> muted
        "red" -> if (dark) Color.rgb(255, 160, 160) else Color.rgb(175, 35, 40)
        "orange" -> if (dark) Color.rgb(255, 183, 110) else Color.rgb(150, 70, 10)
        "yellow" -> if (dark) Color.rgb(240, 218, 120) else Color.rgb(105, 88, 5)
        "teal" -> if (dark) Color.rgb(128, 218, 195) else Color.rgb(0, 100, 80)
        "cyan" -> if (dark) Color.rgb(122, 215, 235) else Color.rgb(0, 98, 120)
        "pink" -> if (dark) Color.rgb(245, 166, 211) else Color.rgb(148, 46, 104)
        "brown" -> if (dark) Color.rgb(202, 175, 154) else Color.rgb(100, 68, 48)
        else -> if (id.startsWith("#") && CategoryDefinition.validColor(id)) Color.parseColor(id) else green
    }
    fun categoryLabel(activity: Activity, name: String, colorId: String) = text(activity, name, 14f, true).apply {
        setTextColor(ink); background = surface()
        setCompoundDrawablesWithIntrinsicBounds(GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(categoryColor(colorId)); setSize(activity.dp(12), activity.dp(12)) }, null, null, null)
        compoundDrawablePadding = activity.dp(8)
        setPadding(activity.dp(12), activity.dp(8), activity.dp(12), activity.dp(8))
    }
    fun Activity.dp(value: Int) = (value * resources.displayMetrics.density).toInt()
    fun watch(input: EditText, changed: () -> Unit) {
        input.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = changed()
            override fun afterTextChanged(s: android.text.Editable?) = Unit
        })
    }

    fun page(activity: Activity): LinearLayout = LinearLayout(activity).apply {
        orientation = LinearLayout.VERTICAL; tag = "libraryPage"
        background = backdrop()
        setPadding(activity.dp(20), activity.dp(12), activity.dp(20), activity.dp(12))
        setOnApplyWindowInsetsListener { view, insets ->
            val left: Int; val right: Int; val top: Int; val bottom: Int
            if (Build.VERSION.SDK_INT >= 30) {
                val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                left = bars.left; right = bars.right; top = bars.top
                bottom = maxOf(bars.bottom, insets.getInsets(WindowInsets.Type.ime()).bottom)
            } else {
                @Suppress("DEPRECATION")
                left = insets.systemWindowInsetLeft
                @Suppress("DEPRECATION")
                right = insets.systemWindowInsetRight
                @Suppress("DEPRECATION")
                top = insets.systemWindowInsetTop
                @Suppress("DEPRECATION")
                bottom = insets.systemWindowInsetBottom
            }
            val keyboard = if (Build.VERSION.SDK_INT >= 30) insets.isVisible(WindowInsets.Type.ime()) else bottom > activity.dp(120)
            val bar = (view as ViewGroup).findViewWithTag<View>("libraryNavigation")
            bar?.let { nav ->
                nav.visibility = if (keyboard || nav.getTag(R.id.navigation_suppressed) == true) View.GONE
                    else if (view.importantForAccessibility == View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS) View.INVISIBLE else View.VISIBLE
            }
            // A floating bar carries the bottom distance itself, so the list can run to the edge of the screen.
            val floating = bar?.getTag(R.id.navigation_floating) == true && bar.visibility != View.GONE
            if (floating) bar!!.layoutParams = (bar.layoutParams as ViewGroup.MarginLayoutParams).apply { bottomMargin = activity.dp(12) + bottom }
            view.setPadding(activity.dp(20) + left, activity.dp(12) + top, activity.dp(20) + right, if (floating) 0 else activity.dp(12) + bottom)
            insets
        }
    }

    fun text(activity: Activity, value: String, size: Float = 16f, bold: Boolean = false) = TextView(activity).apply {
        text = value; textSize = size; setTextColor(ink)
        if (bold) setTypeface(typeface, Typeface.BOLD)
    }

    fun button(activity: Activity, value: String, primary: Boolean = false, action: () -> Unit) = Button(activity).apply {
        text = value; isAllCaps = false; textSize = 15f
        minHeight = activity.dp(48)
        setPadding(activity.dp(16), activity.dp(10), activity.dp(16), activity.dp(10))
        setTextColor(android.content.res.ColorStateList(arrayOf(intArrayOf(-android.R.attr.state_enabled), intArrayOf()), intArrayOf(muted, if (primary) tokens.onAccent else tokens.actionInk)))
        background = android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(userBubble),
            android.graphics.drawable.StateListDrawable().apply {
                addState(intArrayOf(-android.R.attr.state_enabled), surface(panel))
                addState(intArrayOf(), surface(if (primary) accent else panel))
            }, null)
        setOnClickListener { action() }
    }

    fun iconButton(activity: Activity, icon: Int, description: String, action: () -> Unit) = ImageButton(activity).apply {
        contentDescription = description
        setImageResource(icon)
        imageTintList = android.content.res.ColorStateList.valueOf(green)
        background = android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(userBubble), surface(), null)
        setPadding(activity.dp(12), activity.dp(12), activity.dp(12), activity.dp(12))
        minimumWidth = activity.dp(48); minimumHeight = activity.dp(48)
        setOnClickListener { action() }
    }

    internal fun backdrop(tokens: ThemeTokens = this.tokens): android.graphics.drawable.Drawable =
        if (tokens.glass) Glass.Backdrop(tokens) else android.graphics.drawable.ColorDrawable(tokens.paper)

    fun surface(color: Int = panel): android.graphics.drawable.Drawable = surface(color, tokens)
    internal fun surface(color: Int, tokens: ThemeTokens) = if (tokens.glass) Glass.surface(color, tokens) else GradientDrawable().apply {
        setColor(color); cornerRadius = tokens.radius
        setStroke(1, tokens.rule)
    }

    fun input(activity: Activity, hintText: String, limit: Int, multiline: Boolean = false) = EditText(activity).apply {
        hint = hintText; textSize = 16f; setTextColor(ink); setHintTextColor(muted)
        isSingleLine = !multiline
        if (multiline) { minLines = 2; gravity = Gravity.TOP or Gravity.START }
        filters = arrayOf(InputFilter.LengthFilter(limit))
        setPadding(activity.dp(12), activity.dp(12), activity.dp(12), activity.dp(12))
        background = surface()
    }

    fun gap(activity: Activity, parent: LinearLayout, height: Int = 12) {
        parent.addView(View(activity), LinearLayout.LayoutParams(1, activity.dp(height)))
    }

    fun scroll(activity: Activity, parent: LinearLayout): LinearLayout {
        val column = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        parent.addView(ScrollView(activity).apply {
            isFillViewport = true
            addView(column, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        return column
    }

    fun label(activity: Activity, column: LinearLayout, name: String) {
        gap(activity, column)
        column.addView(text(activity, name, 13f, true).apply { setTextColor(muted) })
        gap(activity, column, 6)
    }

    fun section(activity: Activity, column: LinearLayout, name: String): TextView {
        gap(activity, column, 22)
        val heading = text(activity, name, 17f, true).apply { if (Build.VERSION.SDK_INT >= 28) isAccessibilityHeading = true }
        column.addView(heading)
        gap(activity, column, 10)
        return heading
    }

    /** Turns a CheckBox or RadioButton into a filled chip; checked state stays native for accessibility. */
    fun <T : CompoundButton> chip(activity: Activity, button: T, label: String): T = button.apply {
        text = label; textSize = 14f; buttonDrawable = null; gravity = Gravity.CENTER
        minHeight = activity.dp(48); minimumHeight = activity.dp(48)
        setPadding(activity.dp(14), activity.dp(6), activity.dp(14), activity.dp(6))
        setTextColor(android.content.res.ColorStateList(arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()), intArrayOf(tokens.onAccent, ink)))
        background = android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(userBubble),
            android.graphics.drawable.StateListDrawable().apply {
                addState(intArrayOf(android.R.attr.state_checked), surface(accent))
                addState(intArrayOf(), surface(panel))
            }, null)
    }

    /** One saved site: logo (initial until it loads), name, address and a native check box on the right. */
    fun siteRow(activity: Activity, site: ReadingSite, count: Map<ReadingStatus, Int>, toggled: (Boolean) -> Unit) = LinearLayout(activity).apply {
        gravity = Gravity.CENTER_VERTICAL; background = surface()
        setPadding(activity.dp(12), activity.dp(4), activity.dp(8), activity.dp(4))
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = activity.dp(8) }
        val name = ReadingSites.name(site.host)
        addView(FrameLayout(activity).apply {
            background = surface(userBubble); clipToOutline = true; importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            val initial = text(activity, name.take(1).uppercase(java.util.Locale.forLanguageTag("tr-TR")), 15f, true).apply { gravity = Gravity.CENTER }
            val logo = ImageView(activity)
            addView(initial); addView(logo)
            (activity.application as LibraryApplication).siteIcons.bind(activity, site.host) { logo.setImageBitmap(it); initial.visibility = View.GONE }
        }, LinearLayout.LayoutParams(activity.dp(36), activity.dp(36)))
        addView(CheckBox(activity).apply {
            val detail = listOfNotNull(site.host.takeIf { it != name }, ReadingSites.usage(count)).joinToString(" · ")
            text = android.text.SpannableString("$name\n$detail").apply {
                setSpan(android.text.style.StyleSpan(Typeface.BOLD), 0, name.length, 0)
                setSpan(android.text.style.RelativeSizeSpan(0.85f), name.length + 1, length, 0)
                setSpan(android.text.style.ForegroundColorSpan(muted), name.length + 1, length, 0)
            }
            textSize = 15f; setTextColor(ink); minHeight = activity.dp(60); isSaveEnabled = false; tag = site.host
            val box = buttonDrawable?.mutate()
            buttonDrawable = null; setPadding(activity.dp(12), 0, 0, 0)
            box?.setTint(accent)
            setCompoundDrawablesRelativeWithIntrinsicBounds(null, null, box, null)
            isChecked = site.selected
            setOnClickListener { toggled(isChecked) }
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
    }
    fun siteBoxes(rows: LinearLayout): List<CheckBox> = (0 until rows.childCount).mapNotNull { index ->
        (rows.getChildAt(index) as? LinearLayout)?.let { row -> (0 until row.childCount).firstNotNullOfOrNull { row.getChildAt(it) as? CheckBox } }
    }
}

abstract class LibraryActivity : ComponentActivity() {
    private lateinit var createdTokens: ThemeTokens
    private var createdTextSize = "normal"
    private var createdLanguage = "tr"
    override fun attachBaseContext(newBase: android.content.Context) {
        val preferences = AppPreferences(newBase)
        createdTextSize = preferences.textSize
        val configuration = android.content.res.Configuration(newBase.resources.configuration)
        configuration.fontScale *= preferences.textScale
        createdLanguage = AppLocale.current(preferences.language)
        configuration.setLocale(java.util.Locale.forLanguageTag(createdLanguage))
        super.attachBaseContext(newBase.createConfigurationContext(configuration))
    }
    override fun onCreate(savedInstanceState: android.os.Bundle?) {
        createdTokens = AppPreferences(this).themeTokens(this)
        Ui.tokens = createdTokens
        setTheme(if (createdTokens.glass) (if (createdTokens.dark) R.style.AppThemeGlassDark else R.style.AppThemeGlass)
            else if (createdTokens.dark) R.style.AppThemeDark else R.style.AppTheme)
        super.onCreate(savedInstanceState)
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = if (createdTokens.dark) 0 else View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or (if (Build.VERSION.SDK_INT >= 26) View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR else 0)
    }
    override fun onResume() {
        super.onResume()
        val preferences = AppPreferences(this)
        val current = preferences.themeTokens(this)
        if (current != createdTokens || preferences.textSize != createdTextSize || AppLocale.current(preferences.language) != createdLanguage) recreate()
        else { Ui.tokens = current; if (::page.isInitialized) LibraryNavigation.arrive(page) }
    }
    protected lateinit var page: LinearLayout
    private lateinit var loading: ProgressBar
    private var pending = 0
    protected val busy get() = pending > 0
    protected val actionButtons = mutableListOf<Button>()
    protected val store get() = (application as LibraryApplication).store

    protected fun shell(title: String, back: Boolean = true) {
        page = Ui.page(this)
        val heading = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        if (back) heading.addView(Ui.iconButton(this, R.drawable.ic_back, getString(R.string.back)) { onBackPressedDispatcher.onBackPressed() }, LinearLayout.LayoutParams(with(Ui) { dp(48) }, with(Ui) { dp(48) }))
        heading.addView(Ui.text(this, title, 25f, true), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
            if (back) marginStart = with(Ui) { dp(12) }
        })
        loading = ProgressBar(this).apply {
            id = R.id.loading; contentDescription = "İşlem sürüyor"
            visibility = View.INVISIBLE
        }
        showLoading(busy)
        heading.addView(loading, LinearLayout.LayoutParams(with(Ui) { dp(28) }, with(Ui) { dp(28) }))
        page.addView(heading)
        Ui.gap(this, page, 16)
        setContentView(page)
        page.requestApplyInsets()
    }

    protected fun <T> io(work: () -> T, completed: (T) -> Unit) {
        pending++
        updateBusy()
        (application as LibraryApplication).executor.execute {
            val result = runCatching(work)
            runOnUiThread {
                if (!isDestroyed && !isFinishing) {
                    pending--
                    updateBusy()
                    result.fold(completed) { error ->
                        val message = if (error is IllegalArgumentException) error.message ?: "Giriş geçersiz." else "İşlem tamamlanamadı. Kayıtların korunuyor; tekrar deneyebilirsin."
                        notice(message)
                    }
                }
            }
        }
    }

    private fun updateBusy() {
        if (::loading.isInitialized) showLoading(busy)
        actionButtons.forEach { it.isEnabled = !busy }
        onBusyChanged(busy)
    }

    /** Keeps its space, and stays transparent for a moment so quick reads do not flash on every tab change. */
    protected fun showLoading(active: Boolean) {
        if (active == (loading.visibility == View.VISIBLE)) return
        loading.animate().cancel(); loading.alpha = 0f
        loading.visibility = if (active) View.VISIBLE else View.INVISIBLE
        if (active) loading.animate().alpha(1f).setStartDelay(300).setDuration(150)
    }

    protected open fun onBusyChanged(active: Boolean) = Unit

    protected fun openLink(url: String) {
        try { startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url)).addCategory(android.content.Intent.CATEGORY_BROWSABLE)) }
        catch (_: android.content.ActivityNotFoundException) { notice("Bağlantıyı açacak bir tarayıcı bulunamadı.") }
    }

    protected fun notice(message: String) { Toast.makeText(this, message, Toast.LENGTH_LONG).show() }
}
