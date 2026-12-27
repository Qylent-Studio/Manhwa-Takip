package com.qylent.manhwatakip

import android.app.AlertDialog
import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import com.qylent.manhwatakip.Ui.dp
import java.util.Locale

class ThemePickerActivity : LibraryActivity() {
    private lateinit var draft: AppearanceSelection

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        draft = savedInstanceState?.getString("draft")?.let(AppearanceSelection::from) ?: AppPreferences(this).appearance()
        render()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("draft", draft.encode().toString())
        super.onSaveInstanceState(outState)
    }

    private fun render() {
        shell(getString(R.string.theme_title))
        val column = Ui.scroll(this, page)
        val classicDark = AppPreferences(this).isDark(this)
        val available = listOf(ThemeCatalog.CLASSIC to getString(R.string.classic_theme)) + ThemeCatalog.presets.map { it.id to it.name }
        val selected = ThemeCatalog.resolve(draft.themeId, classicDark, draft.accents[draft.themeId], draft.darkVariant)
        column.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(12))
            background = Ui.backdrop(selected)
            addView(Ui.text(this@ThemePickerActivity, "Kütüphane önizlemesi", 18f, true).apply { setTextColor(selected.ink) })
            addView(Ui.text(this@ThemePickerActivity, "Kül Atlası · Bölüm 42", 16f).apply {
                setTextColor(selected.muted); background = Ui.surface(selected.panel, selected); setPadding(dp(12), dp(8), dp(12), dp(8))
            })
            addView(Ui.text(this@ThemePickerActivity, "Okumaya devam et", 14f, true).apply {
                setTextColor(selected.onAccent); background = Ui.surface(selected.accent, selected); setPadding(dp(12), dp(8), dp(12), dp(8))
            })
        })
        if (ThemeCatalog.supportsDarkVariant(draft.themeId)) {
            column.addView(android.widget.Switch(this).apply {
                text = getString(R.string.theme_dark_variant)
                setTextColor(Ui.ink)
                minimumHeight = dp(48)
                isChecked = draft.darkVariant
                setOnCheckedChangeListener { _, checked -> draft = draft.copy(darkVariant = checked); render() }
            })
        }
        Ui.gap(this, column)
        for ((id, name) in available) {
            val tokens = ThemeCatalog.resolve(id, classicDark, draft.accents[id], draft.darkVariant)
            val row = LinearLayout(this).apply { gravity = android.view.Gravity.CENTER_VERTICAL }
            row.addView(View(this).apply { setBackgroundColor(tokens.accent); importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO }, LinearLayout.LayoutParams(dp(16), dp(24)).apply { marginEnd = dp(8) })
            row.addView(Ui.button(this, name, draft.themeId == id) { draft = draft.copy(themeId = id); render() }.apply {
                isSelected = draft.themeId == id
            }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            column.addView(row)
        }
        if (ThemeCatalog.preset(draft.themeId)?.custom == true) {
            column.addView(Ui.button(this, "Vurgu rengi") { chooseAccent() })
            if (draft.themeId in draft.accents) column.addView(Ui.button(this, "Varsayılan rengi kullan") {
                draft = draft.copy(accents = draft.accents - draft.themeId); render()
            })
        }
        page.addView(Ui.button(this, getString(R.string.apply_theme), true) { io({ AppPreferences(this).saveAppearance(draft) }) { finish() } }
            .also { actionButtons.clear(); actionButtons.add(it) })
    }

    private fun chooseAccent() {
        val names = arrayOf("Mor", "Mavi", "Yeşil", "Pembe", "Kehribar", "Özel renk")
        val colors = listOf(0xff9b64ed, 0xff2379d8, 0xff178358, 0xffd54179, 0xffac6909)
        AlertDialog.Builder(this).setTitle("Vurgu rengi").setItems(names) { _, which ->
            if (which < colors.size) applyAccent(colors[which].toInt()) else customAccent()
        }.setNegativeButton("Vazgeç", null).show()
    }

    private fun customAccent() {
        val current = ThemeCatalog.resolve(draft.themeId, true, draft.accents[draft.themeId], draft.darkVariant).accent
        val input = Ui.input(this, "#RRGGBB", 7).apply { setText(String.format(Locale.ROOT, "#%06X", current and 0xffffff)) }
        val dialog = AlertDialog.Builder(this).setTitle("Özel renk (#RRGGBB)").setView(input)
            .setPositiveButton("Seç", null).setNegativeButton("Vazgeç", null).show()
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val text = input.text.toString().trim()
            if (!Regex("#[0-9a-fA-F]{6}").matches(text)) input.error = "#RRGGBB biçiminde renk gir."
            else { dialog.dismiss(); applyAccent(text.drop(1).toInt(16) or 0xff000000.toInt()) }
        }
    }

    private fun applyAccent(color: Int) {
        draft = draft.copy(accents = draft.accents + (draft.themeId to color)); render()
    }
}
