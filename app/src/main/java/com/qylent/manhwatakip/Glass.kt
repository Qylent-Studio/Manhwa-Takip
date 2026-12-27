package com.qylent.manhwatakip

import android.app.Activity
import android.content.res.Resources
import android.graphics.*
import android.graphics.drawable.Drawable
import android.os.Build
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout

/** Liquid Glass: coloured light behind the page, translucent panes with a lit rim, and a bar that bends what scrolls under it. */
internal object Glass {
    /** Share of the pane's own colour; the rest is the light behind it. ThemeCatalog checks text against the same mix. */
    const val PANE = 0.58f

    /** Soft light spots, drawn once into a small bitmap because the page is redrawn on every scrolled frame. */
    class Backdrop(private val tokens: ThemeTokens) : Drawable() {
        private var light: Bitmap? = null
        private val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
        override fun onBoundsChange(bounds: Rect) {
            if (bounds.isEmpty) { light = null; return }
            val scale = 160f / maxOf(bounds.width(), bounds.height())
            val w = (bounds.width() * scale).toInt().coerceAtLeast(1); val h = (bounds.height() * scale).toInt().coerceAtLeast(1)
            light = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { bitmap ->
                val canvas = Canvas(bitmap); canvas.drawColor(tokens.paper)
                val spots = listOf(0.05f to 0.06f, 1f to 0.3f, 0f to 0.66f, 0.95f to 0.98f)
                tokens.glow.zip(spots).forEach { (color, spot) ->
                    canvas.drawPaint(Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        shader = RadialGradient(spot.first * w, spot.second * h, maxOf(w, h) * 0.46f, color, color and 0xffffff, Shader.TileMode.CLAMP)
                    })
                }
            }
        }
        override fun draw(canvas: Canvas) { light?.let { canvas.drawBitmap(it, null, bounds, paint) } }
        override fun setAlpha(alpha: Int) = Unit
        override fun setColorFilter(filter: ColorFilter?) = Unit
        @Deprecated("Deprecated in Java") override fun getOpacity() = PixelFormat.OPAQUE
    }

    /** A pane: body, light falling in from above, and a thin rim that is brightest top left and bottom right. */
    class Pane(private val color: Int, private val dark: Boolean, private val corner: Float, private val rim: Boolean = true) : Drawable() {
        private val line = Resources.getSystem().displayMetrics.density
        private val body = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = this@Pane.color }
        private val sheen = Paint(Paint.ANTI_ALIAS_FLAG)
        private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = line }
        private val area = RectF()
        private var radius = 0f
        private fun white(alpha: Int) = Color.argb(alpha, 255, 255, 255)
        override fun onBoundsChange(bounds: Rect) {
            area.set(bounds); area.inset(line / 2, line / 2)
            radius = minOf(corner, area.width() / 2, area.height() / 2).coerceAtLeast(0f)
            sheen.shader = LinearGradient(0f, area.top, 0f, area.bottom, intArrayOf(white(if (dark) 26 else 90), white(0)), floatArrayOf(0f, 0.55f), Shader.TileMode.CLAMP)
            val strong = if (dark) white(120) else white(255); val weak = if (dark) white(22) else Color.argb(46, 60, 50, 110)
            edge.shader = LinearGradient(area.left, area.top, area.right, area.bottom, intArrayOf(strong, weak, weak, if (dark) white(80) else white(220)), floatArrayOf(0f, 0.35f, 0.7f, 1f), Shader.TileMode.CLAMP)
        }
        override fun draw(canvas: Canvas) {
            canvas.drawRoundRect(area, radius, radius, body)
            canvas.drawRoundRect(area, radius, radius, sheen)
            if (rim) canvas.drawRoundRect(area, radius, radius, edge)
        }
        override fun getOutline(outline: Outline) { outline.setRoundRect(bounds, radius); outline.alpha = 0f }
        override fun setAlpha(alpha: Int) = Unit
        override fun setColorFilter(filter: ColorFilter?) = Unit
        @Deprecated("Deprecated in Java") override fun getOpacity() = PixelFormat.TRANSLUCENT
    }

    fun surface(color: Int, tokens: ThemeTokens): Drawable {
        val density = Resources.getSystem().displayMetrics.density
        // Covers and chat bubbles are filled with userBubble; a full capsule would cut into them.
        val corner = density * if (color == tokens.userBubble) 12 else 24
        return Pane(if (color == tokens.accent) color else ThemeCatalog.withAlpha(color, PANE), tokens.dark, corner)
    }

    /** Keeps a second reference to its drawing, so the bar can show the same pixels blurred. */
    class Content(activity: Activity) : FrameLayout(activity) {
        val node: RenderNode? = if (Build.VERSION.SDK_INT >= 31) RenderNode("content") else null
        override fun dispatchDraw(canvas: Canvas) {
            if (Build.VERSION.SDK_INT < 31 || node == null || !canvas.isHardwareAccelerated) { super.dispatchDraw(canvas); return }
            node.setPosition(0, 0, width, height)
            val recording = node.beginRecording()
            try { super.dispatchDraw(recording) } finally { node.endRecording() }
            canvas.drawRenderNode(node)
        }
    }

    class Bar(activity: Activity, current: LibraryNavigation.Destination) : LibraryNavigation.Strip(activity, current) {
        var content: Content? = null
        private val tokens = Ui.tokens
        private val node: RenderNode? = if (Build.VERSION.SDK_INT >= 31) RenderNode("bar") else null
        private val density = resources.displayMetrics.density
        private val clip = Path()
        private var pane = pane(false)
        // Without blur the text below would shine through, so the pane is almost solid there.
        private fun pane(blurred: Boolean) = Pane(ThemeCatalog.withAlpha(tokens.panel, if (blurred) 0.62f else 0.94f), tokens.dark, 34 * density)
        override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
            super.onSizeChanged(w, h, oldw, oldh)
            clip.reset(); clip.addRoundRect(0f, 0f, w.toFloat(), h.toFloat(), minOf(34 * density, h / 2f), minOf(34 * density, h / 2f), Path.Direction.CW)
            pane = pane(node != null && content != null && isHardwareAccelerated)
            pane.setBounds(0, 0, w, h)
            if (Build.VERSION.SDK_INT >= 31) node?.setRenderEffect(effect(w.toFloat(), h.toFloat()))
        }
        @androidx.annotation.RequiresApi(31)
        private fun effect(w: Float, h: Float): RenderEffect {
            val blur = RenderEffect.createBlurEffect(9 * density, 9 * density, Shader.TileMode.CLAMP)
            if (Build.VERSION.SDK_INT < 33) return blur
            val lens = RuntimeShader(LENS).apply { setFloatUniform("size", w, h); setFloatUniform("radius", minOf(34 * density, h / 2)); setFloatUniform("depth", 16 * density) }
            return RenderEffect.createChainEffect(RenderEffect.createRuntimeShaderEffect(lens, "content"), blur)
        }
        override fun onDraw(canvas: Canvas) {
            val behind = content; val page = behind?.parent?.parent as? View
            if (Build.VERSION.SDK_INT >= 31 && node != null && behind?.node != null && page != null && canvas.isHardwareAccelerated) {
                val stack = behind.parent as View
                node.setPosition(0, 0, width, height)
                val recording = node.beginRecording()
                try {
                    recording.translate(-(stack.left + left).toFloat(), -(stack.top + top).toFloat())
                    page.background.draw(recording)
                    recording.translate(stack.left + behind.left + behind.translationX, (stack.top + behind.top).toFloat())
                    recording.drawRenderNode(behind.node)
                } finally { node.endRecording() }
                canvas.save(); canvas.clipPath(clip); canvas.drawRenderNode(node); canvas.restore()
            }
            pane.draw(canvas)
            super.onDraw(canvas)
        }
    }

    /** Lets [content] run to the bottom of the screen with the bar floating above it. */
    fun float(activity: Activity, page: LinearLayout, content: View, bar: Bar, scroller: () -> View) {
        val index = page.indexOfChild(content); val params = content.layoutParams
        page.removeViewAt(index)
        val layer = Content(activity).apply { addView(content, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)) }
        bar.content = layer
        bar.setTag(R.id.navigation_floating, true)
        page.addView(FrameLayout(activity).apply {
            addView(layer, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            addView(bar, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM))
        }, index, params)
        bar.addOnLayoutChangeListener { _, _, top, _, _, _, _, _, _ ->
            val space = (bar.parent as View).height - top + (12 * activity.resources.displayMetrics.density).toInt()
            bar.post { (scroller() as ViewGroup).let { if (it.paddingBottom != space) { it.clipToPadding = false; it.setPadding(0, 0, 0, space) } } }
        }
        page.requestApplyInsets()
    }

    /** Near the rim the picture is taken from further inside, the way a thick glass edge bends it. */
    private const val LENS = """
        uniform shader content;
        uniform float2 size;
        uniform float radius;
        uniform float depth;
        half4 main(float2 p) {
            float2 c = p - size * 0.5;
            float2 q = abs(c) - size * 0.5 + radius;
            float d = min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - radius;
            float2 n = q.x > 0.0 && q.y > 0.0 ? normalize(q) : (q.x > q.y ? float2(1.0, 0.0) : float2(0.0, 1.0));
            float e = 1.0 - clamp(-d / depth, 0.0, 1.0);
            return content.eval(p - n * sign(c) * e * e * depth * 1.4);
        }
    """
}
