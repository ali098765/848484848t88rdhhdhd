package com.example.service

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.provider.Settings
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.core.model.OverlaySettings
import com.example.core.pipeline.SubtitleFormatter
import kotlin.math.roundToInt

/**
 * Real Android WindowManager floating 2-line subtitle overlay.
 *
 * Strictly enforces:
 * - Rectangular rounded container with customizable opacity (0..100%), colors, and font size.
 * - Maximum 2 visible lines, NO ellipsis ("...") — uses SubtitleFormatter sliding window.
 * - Center drag to reposition, edge corner handle drag to resize width & height.
 * - Show/hide text toggle and close button only (zero unnecessary clutter/menus).
 * - Optional FLAG_SECURE to exclude overlay from screen recordings.
 */
class FloatingSubtitleOverlay(
    private val context: Context,
    private val onBoundsChanged: (xPx: Int, yPx: Int, widthDp: Int, heightDp: Int) -> Unit,
    private val onCloseRequested: () -> Unit
) {
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var rootView: FrameLayout? = null
    private var textContainer: LinearLayout? = null
    private var line1View: TextView? = null
    private var line2View: TextView? = null
    private var hideBtn: ImageButton? = null
    private var params: WindowManager.LayoutParams? = null
    private var settings: OverlaySettings = OverlaySettings()
    private var latestRawText: String = ""
    private var isTextVisible: Boolean = true

    private val density get() = context.resources.displayMetrics.density

    private fun dp(value: Int): Int = (value * density).roundToInt()

    fun isShowing(): Boolean = rootView != null

    @SuppressLint("ClickableViewAccessibility")
    fun show(initialSettings: OverlaySettings): Boolean {
        if (!Settings.canDrawOverlays(context)) return false
        settings = initialSettings
        isTextVisible = initialSettings.showText
        if (rootView != null) {
            applySettings(initialSettings)
            return true
        }

        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        var flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        if (initialSettings.secureFlag) {
            flags = flags or WindowManager.LayoutParams.FLAG_SECURE
        }

        val lp = WindowManager.LayoutParams(
            dp(initialSettings.widthDp.coerceIn(180, 520)),
            dp(initialSettings.heightDp.coerceIn(58, 220)),
            type,
            flags,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = initialSettings.xPx
            y = initialSettings.yPx
        }
        params = lp

        val cairo = runCatching { ResourcesCompat.getFont(context, R.font.cairo) }.getOrNull() ?: Typeface.DEFAULT

        val container = FrameLayout(context).apply {
            background = makeBgDrawable(initialSettings)
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }

        val linesBox = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(14), dp(8), dp(14), dp(8))
        }

        val l1 = TextView(context).apply {
            maxLines = 1
            ellipsize = null // STRICT: Never show "..."
            gravity = Gravity.CENTER
            typeface = cairo
            setTextColor(initialSettings.textColorHex.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, initialSettings.fontSizeSp)
        }
        val l2 = TextView(context).apply {
            maxLines = 1
            ellipsize = null // STRICT: Never show "..."
            gravity = Gravity.CENTER
            typeface = cairo
            setTextColor(initialSettings.textColorHex.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, initialSettings.fontSizeSp)
        }
        linesBox.addView(l1, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        linesBox.addView(l2, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        container.addView(linesBox, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))

        // Minimal corner controls: hide/show text + close (no extra menus)
        val btnHide = ImageButton(context).apply {
            setImageResource(android.R.drawable.ic_menu_view)
            setColorFilter(Color.parseColor("#67E8F9"))
            background = null
            alpha = 0.65f
            contentDescription = "إخفاء أو إظهار النص"
            setOnClickListener {
                isTextVisible = !isTextVisible
                linesBox.visibility = if (isTextVisible) View.VISIBLE else View.INVISIBLE
            }
        }
        container.addView(btnHide, FrameLayout.LayoutParams(dp(36), dp(36), Gravity.TOP or Gravity.START))

        val btnClose = ImageButton(context).apply {
            setImageResource(android.R.drawable.ic_menu_close_clear_cancel)
            setColorFilter(Color.parseColor("#FB7185"))
            background = null
            alpha = 0.72f
            contentDescription = "إغلاق النافذة العائمة"
            setOnClickListener { onCloseRequested() }
        }
        container.addView(btnClose, FrameLayout.LayoutParams(dp(36), dp(36), Gravity.TOP or Gravity.END))

        // Resize handle on bottom-end corner
        val resizeHandle = View(context).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#22D3EE"))
                alpha = 180
            }
            contentDescription = "تغيير حجم النافذة"
        }
        container.addView(
            resizeHandle,
            FrameLayout.LayoutParams(dp(14), dp(14), Gravity.BOTTOM or Gravity.END).apply {
                setMargins(dp(4), dp(4), dp(4), dp(4))
            }
        )

        // Center drag to move window
        var downX = 0f
        var downY = 0f
        var startX = 0
        var startY = 0
        container.setOnTouchListener { _, event ->
            val currentLp = params ?: return@setOnTouchListener false
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX
                    downY = event.rawY
                    startX = currentLp.x
                    startY = currentLp.y
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    currentLp.x = (startX + (event.rawX - downX)).toInt().coerceAtLeast(0)
                    currentLp.y = (startY + (event.rawY - downY)).toInt().coerceAtLeast(0)
                    runCatching { windowManager.updateViewLayout(container, currentLp) }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    onBoundsChanged(
                        currentLp.x,
                        currentLp.y,
                        (currentLp.width / density).roundToInt(),
                        (currentLp.height / density).roundToInt()
                    )
                    true
                }
                else -> false
            }
        }

        // Edge/corner drag to resize width & height
        var rDownX = 0f
        var rDownY = 0f
        var startW = lp.width
        var startH = lp.height
        resizeHandle.setOnTouchListener { _, event ->
            val currentLp = params ?: return@setOnTouchListener false
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    rDownX = event.rawX
                    rDownY = event.rawY
                    startW = currentLp.width
                    startH = currentLp.height
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val minW = dp(180)
                    val maxW = context.resources.displayMetrics.widthPixels.coerceAtLeast(dp(260))
                    val minH = dp(58)
                    val maxH = dp(200)
                    currentLp.width = (startW + (event.rawX - rDownX)).toInt().coerceIn(minW, maxW)
                    currentLp.height = (startH + (event.rawY - rDownY)).toInt().coerceIn(minH, maxH)
                    runCatching { windowManager.updateViewLayout(container, currentLp) }
                    renderLines(latestRawText)
                    true
                }
                MotionEvent.ACTION_UP -> {
                    onBoundsChanged(
                        currentLp.x,
                        currentLp.y,
                        (currentLp.width / density).roundToInt(),
                        (currentLp.height / density).roundToInt()
                    )
                    true
                }
                else -> false
            }
        }

        rootView = container
        textContainer = linesBox
        line1View = l1
        line2View = l2
        hideBtn = btnHide
        linesBox.visibility = if (isTextVisible) View.VISIBLE else View.INVISIBLE
        runCatching { windowManager.addView(container, lp) }.onFailure {
            rootView = null
            return false
        }
        renderLines(latestRawText)
        SessionRuntimeBus.setOverlayVisible(true)
        return true
    }

    fun applySettings(newSettings: OverlaySettings) {
        settings = newSettings
        isTextVisible = newSettings.showText
        val view = rootView ?: return
        val lp = params ?: return

        view.background = makeBgDrawable(newSettings)
        line1View?.apply {
            setTextColor(newSettings.textColorHex.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, newSettings.fontSizeSp)
        }
        line2View?.apply {
            setTextColor(newSettings.textColorHex.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, newSettings.fontSizeSp)
        }
        textContainer?.visibility = if (isTextVisible) View.VISIBLE else View.INVISIBLE

        lp.width = dp(newSettings.widthDp.coerceIn(180, 520))
        lp.height = dp(newSettings.heightDp.coerceIn(58, 220))
        lp.flags = if (newSettings.secureFlag) {
            lp.flags or WindowManager.LayoutParams.FLAG_SECURE
        } else {
            lp.flags and WindowManager.LayoutParams.FLAG_SECURE.inv()
        }
        runCatching { windowManager.updateViewLayout(view, lp) }
        renderLines(latestRawText)
    }

    fun updateText(fullText: String) {
        latestRawText = fullText
        renderLines(fullText)
    }

    fun updateTwoLines(line1: String, line2: String) {
        line1View?.post {
            line1View?.text = line1.replace("...", "").replace("…", "")
            line2View?.text = line2.replace("...", "").replace("…", "")
            line2View?.visibility = if (line2.isBlank()) View.GONE else View.VISIBLE
        }
    }

    fun setTemporarilyInteractive(interactive: Boolean) {
        val view = rootView ?: return
        val lp = params ?: return
        if (!interactive) {
            lp.flags = lp.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        } else {
            lp.flags = lp.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
        }
        runCatching { windowManager.updateViewLayout(view, lp) }
    }

    private fun renderLines(raw: String) {
        val lpWidthDp = params?.let { (it.width / density).roundToInt() } ?: settings.widthDp
        val maxChars = SubtitleFormatter.estimateMaxCharsPerLine(lpWidthDp, settings.fontSizeSp)
        val (l1, l2) = SubtitleFormatter.formatTwoLines(raw, maxChars)
        updateTwoLines(l1, l2)
    }

    private fun makeBgDrawable(s: OverlaySettings): GradientDrawable {
        val alpha = (s.backgroundOpacity.coerceIn(0f, 1f) * 255).roundToInt()
        val rgb = s.backgroundColorHex.toInt() and 0x00FFFFFF
        val bgColor = (alpha shl 24) or rgb
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(s.cornerRadiusDp.coerceIn(0, 32)).toFloat()
            setColor(bgColor)
            setStroke(dp(1), Color.argb((alpha * 0.65f).roundToInt().coerceAtLeast(35), 34, 211, 238))
        }
    }

    fun hide() {
        rootView?.let { runCatching { windowManager.removeView(it) } }
        rootView = null
        textContainer = null
        line1View = null
        line2View = null
        hideBtn = null
        params = null
        SessionRuntimeBus.setOverlayVisible(false)
    }
}
