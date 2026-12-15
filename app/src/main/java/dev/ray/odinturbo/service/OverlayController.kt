package dev.ray.odinturbo.service

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import dev.ray.odinturbo.R
import dev.ray.odinturbo.engine.Engine
import dev.ray.odinturbo.model.ActionType
import dev.ray.odinturbo.model.AppConfig
import dev.ray.odinturbo.model.ConfigStore
import dev.ray.odinturbo.model.Slot
import dev.ray.odinturbo.model.TurboMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.launch

/**
 * In-game overlay (TYPE_APPLICATION_OVERLAY, plain Views so it needs no Compose lifecycle):
 * a "M1 turbo on · A · 15/s" pill while toggle-turbo runs, a toast when a macro plays,
 * and a slim edge panel (pause all / switch profile) on the right edge.
 */
class OverlayController(private val context: Context) {
    private val wm = context.getSystemService(WindowManager::class.java)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val density = context.resources.displayMetrics.density
    private val grotesk: Typeface? = runCatching { context.resources.getFont(R.font.space_grotesk) }.getOrNull()

    private var pill: View? = null
    private var toast: View? = null
    private var toastJob: Job? = null
    private var handle: View? = null
    private var panel: View? = null

    private fun dp(v: Int) = (v * density).toInt()
    private fun canDraw() = Settings.canDrawOverlays(context)

    fun start() {
        scope.launch {
            combine(Engine.runtime, ConfigStore.config) { rt, cfg -> rt to cfg }.collect { (rt, cfg) ->
                updatePill(rt, cfg)
                updateEdge(cfg)
            }
        }
        scope.launch {
            Engine.runtime.distinctUntilChangedBy { it.macroStarts }.collect { rt ->
                if (rt.macroStarts > 0 && rt.macroPlaying != null) showToast(rt.macroPlaying)
            }
        }
    }

    fun stop() {
        scope.cancel()
        listOf(pill, toast, handle, panel).forEach { v -> v?.let { runCatching { wm.removeView(it) } } }
        pill = null; toast = null; handle = null; panel = null
    }

    // ---- drawing helpers ------------------------------------------------------------------

    private fun brutalBackground(fill: Int, radius: Int = 8, shadow: Int = 4): LayerDrawable {
        val r = dp(radius).toFloat()
        val s = dp(shadow)
        val shadowShape = GradientDrawable().apply { cornerRadius = r; setColor(INK) }
        val face = GradientDrawable().apply { cornerRadius = r; setColor(fill); setStroke(dp(3), INK) }
        return LayerDrawable(arrayOf(shadowShape, face)).apply {
            setLayerInset(0, s, s, 0, 0)
            setLayerInset(1, 0, 0, s, s)
        }
    }

    private fun label(text: String, sizeSp: Float = 16f, bold: Boolean = true) = TextView(context).apply {
        this.text = text
        setTextColor(INK)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
        typeface = if (bold) Typeface.create(grotesk, Typeface.BOLD) else grotesk
    }

    private fun params(gravity: Int, touchable: Boolean) = WindowManager.LayoutParams(
        WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            (if (touchable) 0 else WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE),
        PixelFormat.TRANSLUCENT,
    ).apply { this.gravity = gravity }

    // ---- pill -----------------------------------------------------------------------------

    private fun updatePill(rt: Engine.Runtime, cfg: AppConfig) {
        val profile = cfg.activeProfile
        val toggled = rt.turboOn.filter { profile.slot(it).let { s -> s.action == ActionType.TURBO && s.turbo.mode == TurboMode.TOGGLE } }
        val show = cfg.showPill && toggled.isNotEmpty() && canDraw()
        if (!show) { pill?.let { runCatching { wm.removeView(it) } }; pill = null; return }
        val text = toggled.joinToString("   ") { slot ->
            val t = profile.slot(slot).turbo
            "$slot turbo on · ${t.target.label} · ${t.rate}/s"
        }
        val view = (pill as? TextView) ?: label(text, 15f).also { v ->
            v.background = brutalBackground(ORANGE)
            v.setPadding(dp(14), dp(6), dp(18), dp(10))
            runCatching { wm.addView(v, params(Gravity.TOP or Gravity.CENTER_HORIZONTAL, false).apply { y = dp(10) }) }
            pill = v
        }
        view.text = "●  $text"
    }

    // ---- toast ----------------------------------------------------------------------------

    private fun showToast(slot: Slot) {
        val cfg = ConfigStore.current
        if (!cfg.showToast || !canDraw()) return
        val macro = cfg.activeProfile.slot(slot).macro
        toastJob?.cancel()
        toast?.let { runCatching { wm.removeView(it) } }
        val v = label("▶  $slot macro · ${macro.name}", 15f).apply {
            background = brutalBackground(CYAN)
            setPadding(dp(14), dp(6), dp(18), dp(10))
        }
        runCatching { wm.addView(v, params(Gravity.TOP or Gravity.CENTER_HORIZONTAL, false).apply { y = dp(56) }) }
        toast = v
        toastJob = scope.launch {
            delay(1200)
            runCatching { wm.removeView(v) }
            if (toast === v) toast = null
        }
    }

    // ---- edge panel -----------------------------------------------------------------------

    private fun updateEdge(cfg: AppConfig) {
        val show = cfg.showEdgePanel && cfg.masterEnabled && canDraw()
        if (!show) {
            handle?.let { runCatching { wm.removeView(it) } }; handle = null
            closePanel()
            return
        }
        if (handle == null) {
            val h = View(context).apply {
                background = GradientDrawable().apply {
                    setColor(YELLOW); setStroke(dp(3), INK)
                    cornerRadii = floatArrayOf(dp(8f), dp(8f), 0f, 0f, 0f, 0f, dp(8f), dp(8f))
                }
                setOnClickListener { openPanel() }
                contentDescription = "Odin Turbo panel"
            }
            val p = params(Gravity.END or Gravity.CENTER_VERTICAL, true).apply {
                width = dp(14); height = dp(76)
            }
            runCatching { wm.addView(h, p) }
            handle = h
        }
        if (panel != null) openPanel() // refresh contents
    }

    private fun dp(v: Float) = v * density

    private fun openPanel() {
        closePanel()
        if (!canDraw()) return
        val cfg = ConfigStore.current
        val rt = Engine.runtime.value
        val box = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = brutalBackground(Color.WHITE, shadow = 5)
            setPadding(dp(14), dp(12), dp(19), dp(17))
        }
        box.addView(label("Odin Turbo", 18f))
        box.addView(label(cfg.activeProfile.name, 13f, bold = false).apply { setPadding(0, 0, 0, dp(8)) })

        fun button(text: String, fill: Int, onClick: () -> Unit) = label(text, 15f).apply {
            background = brutalBackground(fill, radius = 6, shadow = 3)
            setPadding(dp(12), dp(8), dp(15), dp(11))
            minHeight = dp(44)
            gravity = Gravity.CENTER_VERTICAL
            setOnClickListener { onClick() }
            layoutParams = LinearLayout.LayoutParams(dp(210), LinearLayout.LayoutParams.WRAP_CONTENT)
                .apply { topMargin = dp(6) }
        }

        box.addView(button(if (rt.paused) "▶  Resume" else "❚❚  Pause all", if (rt.paused) ORANGE else YELLOW) {
            Engine.setPaused(!Engine.runtime.value.paused); openPanel()
        })
        for (p in cfg.profiles) {
            val active = p.id == cfg.activeProfileId
            box.addView(button((if (active) "● " else "○ ") + p.name, if (active) CYAN else Color.WHITE) {
                Engine.stopAll(); ConfigStore.setActiveProfile(p.id); openPanel()
            })
        }
        box.addView(button("✕  Close", Color.WHITE) { closePanel() })

        runCatching { wm.addView(box, params(Gravity.END or Gravity.CENTER_VERTICAL, true).apply { x = dp(20) }) }
        panel = box
    }

    private fun closePanel() {
        panel?.let { runCatching { wm.removeView(it) } }
        panel = null
    }

    companion object {
        private const val INK = 0xFF111111.toInt()
        private const val ORANGE = 0xFFFF8A3D.toInt()
        private const val CYAN = 0xFF4CC9F0.toInt()
        private const val YELLOW = 0xFFFFD23F.toInt()
    }
}
