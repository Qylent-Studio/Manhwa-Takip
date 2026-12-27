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
        AI(R.string.ai_title, R.drawable.ic_chat, ChatGptActivity::class.java),
        SITES(R.string.sites_title, R.drawable.ic_globe, SitesActivity::class.java),
        SETTINGS(R.string.settings_title, R.drawable.ic_settings, SettingsActivity::class.java)
    }
    fun create(activity: LibraryActivity, current: Destination, canNavigate: () -> Boolean): View = LinearLayout(activity).apply {
        tag = "libraryNavigation"
        gravity = Gravity.CENTER_VERTICAL
        minimumHeight = with(Ui) { activity.dp(64) }
        Destination.entries.forEach { destination ->
            addView(LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
                minimumHeight = with(Ui) { activity.dp(64) }
                contentDescription = activity.getString(R.string.nav_description, activity.getString(destination.label))
                isFocusable = true; isSelected = destination == current
                background = RippleDrawable(ColorStateList.valueOf(Ui.userBubble), android.graphics.drawable.ColorDrawable(Ui.paper), null)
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
    fun open(activity: LibraryActivity, destination: Destination) =
        activity.startActivity(Intent(activity, destination.target).addFlags(if (destination == Destination.HOME)
            Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP else Intent.FLAG_ACTIVITY_REORDER_TO_FRONT))
}
