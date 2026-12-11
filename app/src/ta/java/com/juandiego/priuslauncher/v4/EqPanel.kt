package com.juandiego.priuslauncher.v4

import android.app.Activity
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.juandiego.priuslauncher.R
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Ecualizador (Ajustes → Sonido → Ecualizador): encendido, presets, 5 bandas que se mueven con el dedo,
 * refuerzo de graves y sonido envolvente. Los cambios se escuchan en vivo; "Guardar" los deja fijos y
 * salir sin guardar regresa al sonido que estaba.
 */
class EqPanel(
    private val u: U,
    private val act: Activity,
    private val onBack: () -> Unit,
    private val onClose: () -> Unit
) : FrameLayout(u.ctx) {

    private val saved = EqEngine.load(act)
    private val st = saved.copy()
    private val body = FrameLayout(u.ctx)
    private val toggle = Toggle(u)
    private var seg: View? = null
    private lateinit var graph: EqGraph
    private lateinit var bassSlider: EqSlider
    private lateinit var surSlider: EqSlider
    private val bassValue = u.text(13f, 700, u.pal.tx, "")
    private val surValue = u.text(13f, 700, u.pal.tx, "")
    private val note = u.text(12f, 500, u.pal.faint, "")
    private var done = false

    init {
        isClickable = true
        setOnClickListener { leave(onClose) }   // tocar afuera: cerrar sin guardar
        val panel = FrameLayout(u.ctx).apply {
            background = u.round(u.pal.card, 26f)
            elevation = u.px(24f)
            isClickable = true
        }
        addView(panel, LayoutParams(u.i(820f), u.i(560f), Gravity.CENTER))
        panel.addView(body, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        build()
        refresh()
    }

    private fun leave(then: () -> Unit) {
        done = true
        EqEngine.apply(saved)   // sin guardar: el sonido regresa a como estaba
        then()
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        // se cerró de otra forma (botón atrás de la pantalla): también regresa al sonido guardado
        if (!done) EqEngine.apply(EqEngine.load(act))
    }

    private fun build() {
        val L = 24f
        // ‹ Ajustes
        val back = LinearLayout(u.ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(u.icon(R.drawable.v4_ic_chev, u.pal.accent, 8f, 13f).apply { rotation = 180f }, LinearLayout.LayoutParams(u.i(8f), u.i(13f)))
            addView(u.text(14f, 600, u.pal.accent, act.getString(R.string.v4_settings)),
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { leftMargin = u.i(7f) })
            setPadding(0, u.i(6f), u.i(10f), u.i(6f))
            setOnClickListener { leave(onBack) }
        }
        body.addView(back, lpAt(u, L, 20f, -1f, -1f))
        body.addView(u.text(20f, 700, u.pal.tx, act.getString(R.string.v4_eq)),
            LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply { topMargin = u.i(22f) })

        // Activado [interruptor]
        val onRow = LinearLayout(u.ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(u.text(12f, 600, u.pal.sub, act.getString(R.string.v4_eq_on)))
            addView(toggle, LinearLayout.LayoutParams(u.i(44f), u.i(26f)).apply { leftMargin = u.i(10f) })
            setOnClickListener {
                st.on = !st.on
                changed()
            }
        }
        body.addView(onRow, LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, u.i(32f), Gravity.TOP or Gravity.END).apply {
            rightMargin = u.i(64f); topMargin = u.i(18f)
        })
        val close = FrameLayout(u.ctx).apply {
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(u.pal.btn) }
            addView(u.icon(R.drawable.v4_ic_close, u.pal.sub, 14f, 14f), LayoutParams(u.i(14f), u.i(14f), Gravity.CENTER))
            setOnClickListener { leave(onClose) }
        }
        body.addView(close, lpTopRight(u, 20f, 18f, 32f, 32f))

        // las 5 bandas
        graph = EqGraph(u, { st.levels }) { band, db ->
            st.edit(band, db)
            if (!st.on) st.on = true   // mover una banda prende el ecualizador
            changed(graphToo = false)
        }
        body.addView(graph, lpAt(u, L, 122f, 772f, 270f))

        // refuerzo de graves · sonido envolvente
        fun sliderBlock(x: Float, title: Int, value: TextView, slider: EqSlider) {
            val head = FrameLayout(u.ctx)
            head.addView(u.text(11f, 700, u.pal.faint, act.getString(title)).apply { letterSpacing = 0.8f / 11f },
                LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.START or Gravity.CENTER_VERTICAL))
            head.addView(value, LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.END or Gravity.CENTER_VERTICAL))
            body.addView(head, lpAt(u, x, 406f, 368f, 18f))
            body.addView(slider, lpAt(u, x - 12f, 428f, 392f, 32f))
        }
        bassSlider = EqSlider(u) { v -> st.bass = v; if (!st.on) st.on = true; changed() }
        surSlider = EqSlider(u) { v -> st.surround = v; if (!st.on) st.on = true; changed() }
        sliderBlock(L, R.string.v4_eq_bassboost, bassValue, bassSlider)
        sliderBlock(428f, R.string.v4_eq_surround, surValue, surSlider)

        // nota (descripción del preset o aviso de la pantalla)
        note.maxLines = 2
        body.addView(note, LayoutParams(u.i(360f), ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM or Gravity.START).apply {
            leftMargin = u.i(L); bottomMargin = u.i(36f)
        })

        fun button(txt: Int, bg: Int, fg: Int, click: () -> Unit) = TextView(u.ctx).apply {
            text = act.getString(txt)
            setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, u.px(15f))
            typeface = Fonts.w600(u.ctx)
            setTextColor(fg)
            gravity = Gravity.CENTER
            includeFontPadding = false
            background = u.round(bg, 14f)
            setOnClickListener { click() }
        }
        body.addView(button(R.string.v4_save, u.pal.accent, Color.WHITE) {
            done = true
            EqEngine.save(act, st)
            EqEngine.apply(st)
            onBack()
        }, LayoutParams(u.i(180f), u.i(46f), Gravity.BOTTOM or Gravity.END).apply { rightMargin = u.i(24f); bottomMargin = u.i(24f) })
        body.addView(button(R.string.v4_eq_reset, u.pal.btn, u.pal.tx) {
            st.reset()
            changed()
        }, LayoutParams(u.i(130f), u.i(46f), Gravity.BOTTOM or Gravity.END).apply { rightMargin = u.i(216f); bottomMargin = u.i(24f) })
    }

    private fun presetName(p: String): String = act.getString(presetRes(p))

    private fun changed(graphToo: Boolean = true) {
        EqEngine.apply(st)   // en vivo
        refresh(graphToo)
    }

    private fun refresh(graphToo: Boolean = true) {
        toggle.on = st.on
        // presets
        seg?.let { body.removeView(it) }
        val box = LinearLayout(u.ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            background = u.round(u.pal.btn, 13f)
            setPadding(u.i(4f), u.i(4f), u.i(4f), u.i(4f))
        }
        EqEngine.PRESETS.forEachIndexed { i, p ->
            val on = p == st.preset
            val cell = TextView(u.ctx).apply {
                text = presetName(p)
                setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, u.px(13f))
                typeface = Fonts.w600(u.ctx)
                setTextColor(if (on) u.pal.tx else u.pal.sub)
                gravity = Gravity.CENTER
                includeFontPadding = false
                if (on) {
                    background = u.round(u.pal.card, 10f)
                    elevation = u.px(1.5f)
                }
                setOnClickListener {
                    st.pick(p)
                    if (!st.on) st.on = true   // elegir un preset prende el ecualizador
                    changed()
                }
            }
            box.addView(cell, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply { if (i > 0) leftMargin = u.i(4f) })
        }
        body.addView(box, lpAt(u, 24f, 70f, 772f, 40f))
        seg = box
        // controles
        bassSlider.value = st.bass
        surSlider.value = st.surround
        bassValue.text = "${st.bass}%"
        surValue.text = "${st.surround}%"
        graph.dim = !st.on
        if (graphToo) graph.invalidate()
        // nota
        note.text = when {
            st.on && EqEngine.status == EqEngine.Status.UNSUPPORTED -> act.getString(R.string.v4_eq_unsupported)
            st.on && EqEngine.status == EqEngine.Status.NO_CONTROL -> act.getString(R.string.v4_eq_no_control)
            st.preset == EqEngine.PREMIUM -> act.getString(R.string.v4_eq_premium_desc)
            else -> ""
        }
    }

    companion object {
        fun presetRes(p: String): Int = when (p) {
            EqEngine.PREMIUM -> R.string.v4_eq_premium
            EqEngine.BASS -> R.string.v4_eq_bass
            EqEngine.ROCK -> R.string.v4_eq_rock
            EqEngine.VOICE -> R.string.v4_eq_voice
            EqEngine.CUSTOM -> R.string.v4_eq_custom
            else -> R.string.v4_eq_normal
        }
    }
}

/** Las 5 bandas (±15 dB): rieles, curva suave con su relleno, perillas, dB arriba y frecuencia abajo. */
class EqGraph(private val u: U, private val levels: () -> FloatArray, private val onEdit: (Int, Float) -> Unit) : View(u.ctx) {

    var dim = false
        set(v) { field = v; invalidate() }

    private val labels = listOf("60 Hz", "230 Hz", "910 Hz", "3.6 kHz", "14 kHz")
    private val grid = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = u.pal.line; strokeWidth = maxOf(1f, u.px(1f)) }
    private val dash = Paint(grid).apply { pathEffect = DashPathEffect(floatArrayOf(u.px(4f), u.px(5f)), 0f) }
    private val rail = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeWidth = u.px(5f); color = alpha(u.pal.tx, 0.14f) }
    private val bar = Paint(rail).apply { color = u.pal.accent }
    private val curve = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = u.px(2.5f); color = u.pal.accent; strokeJoin = Paint.Join.ROUND }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val knob = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val knobEdge = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x33000000 }
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = u.pal.accent }
    private val axis = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = u.pal.faint; textSize = u.px(10f); typeface = Fonts.w600(u.ctx); textAlign = Paint.Align.RIGHT }
    private val dbText = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = u.pal.tx; textSize = u.px(13f); typeface = Fonts.w700(u.ctx); textAlign = Paint.Align.CENTER }
    private val hzText = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = u.pal.sub; textSize = u.px(12f); typeface = Fonts.w600(u.ctx); textAlign = Paint.Align.CENTER }
    private val path = Path()
    private val area = Path()
    private var active = -1

    private val left get() = u.px(40f)
    private val right get() = width - u.px(12f)
    private val top get() = u.px(34f)
    private val bottom get() = height - u.px(34f)
    private fun x(i: Int) = left + (right - left) * (i + 0.5f) / 5f
    private fun y(db: Float) = (top + bottom) / 2f - db / EqEngine.MAX_DB * (bottom - top) / 2f
    private fun fmt(db: Float): String {
        val r = (db * 2f).roundToInt() / 2f
        val s = if (r == r.toInt().toFloat()) r.toInt().toString() else r.toString()
        return (if (r > 0) "+" else "") + s
    }

    override fun onDraw(c: Canvas) {
        if (width <= 0 || height <= 0) return
        val lv = levels()
        val a = if (dim) 0.45f else 1f
        // líneas de +15, 0 y −15
        for (db in floatArrayOf(EqEngine.MAX_DB, 0f, -EqEngine.MAX_DB)) {
            c.drawLine(left, y(db), right, y(db), if (db == 0f) grid else dash)
            c.drawText(fmt(db), left - u.px(10f), y(db) + u.px(3.5f), axis)
        }
        for (i in 0 until 5) c.drawLine(x(i), top, x(i), bottom, rail)
        // curva suave (Catmull-Rom) que pasa por las perillas, de orilla a orilla
        val px = FloatArray(7); val py = FloatArray(7)
        px[0] = left; py[0] = y(lv[0]); px[6] = right; py[6] = y(lv[4])
        for (i in 0 until 5) { px[i + 1] = x(i); py[i + 1] = y(lv[i]) }
        path.reset(); path.moveTo(px[0], py[0])
        for (i in 0 until 6) {
            val i0 = maxOf(i - 1, 0); val i3 = minOf(i + 2, 6)
            path.cubicTo(px[i] + (px[i + 1] - px[i0]) / 6f, py[i] + (py[i + 1] - py[i0]) / 6f,
                px[i + 1] - (px[i3] - px[i]) / 6f, py[i + 1] - (py[i3] - py[i]) / 6f, px[i + 1], py[i + 1])
        }
        area.set(path); area.lineTo(right, y(0f)); area.lineTo(left, y(0f)); area.close()
        fill.shader = LinearGradient(0f, top, 0f, y(0f), alpha(u.pal.accent, 0.28f * a), alpha(u.pal.accent, 0f), Shader.TileMode.CLAMP)
        c.drawPath(area, fill)
        curve.alpha = (255 * a).roundToInt()
        c.drawPath(path, curve)
        bar.alpha = (255 * a).roundToInt()
        dot.alpha = (255 * a).roundToInt()
        for (i in 0 until 5) {
            val xi = x(i); val yi = y(lv[i])
            if (abs(lv[i]) > 0.01f) c.drawLine(xi, y(0f), xi, yi, bar)
            c.drawCircle(xi, yi + u.px(1f), u.px(12.5f), knobEdge)
            c.drawCircle(xi, yi, u.px(12f), knob)
            c.drawCircle(xi, yi, u.px(4f), dot)
            c.drawText("${fmt(lv[i])} dB", xi, top - u.px(14f), dbText)
            c.drawText(labels[i], xi, bottom + u.px(24f), hzText)
        }
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val spacing = (right - left) / 5f
                active = (0 until 5).minByOrNull { abs(x(it) - e.x) }?.takeIf { abs(x(it) - e.x) < spacing / 2f } ?: -1
                if (active < 0) return false
                parent?.requestDisallowInterceptTouchEvent(true)
                drag(e.y)
                return true
            }
            MotionEvent.ACTION_MOVE -> { if (active >= 0) drag(e.y); return active >= 0 }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { active = -1; return true }
        }
        return super.onTouchEvent(e)
    }

    private fun drag(py: Float) {
        val half = (bottom - top) / 2f
        val db = (((top + bottom) / 2f - py) / half * EqEngine.MAX_DB).coerceIn(-EqEngine.MAX_DB, EqEngine.MAX_DB).roundToInt().toFloat()
        if (db != levels()[active]) {
            onEdit(active, db)
            invalidate()
        }
    }
}

/** Barra horizontal 0–100 % con perilla blanca. */
class EqSlider(private val u: U, private val onChange: (Int) -> Unit) : View(u.ctx) {
    var value = 0
        set(v) { field = v.coerceIn(0, 100); invalidate() }
    private val track = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = alpha(u.pal.tx, 0.14f) }
    private val on = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = u.pal.accent }
    private val knob = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x40000000 }
    private val pad get() = u.px(12f)

    override fun onDraw(c: Canvas) {
        val cy = height / 2f
        val h = u.px(5f)
        val x = pad + (width - 2 * pad) * value / 100f
        c.drawRoundRect(pad, cy - h / 2f, width - pad, cy + h / 2f, h / 2f, h / 2f, track)
        c.drawRoundRect(pad, cy - h / 2f, x, cy + h / 2f, h / 2f, h / 2f, on)
        c.drawCircle(x, cy + u.px(1f), u.px(12.5f), edge)
        c.drawCircle(x, cy, u.px(12f), knob)
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                val v = ((e.x - pad) / (width - 2 * pad) * 100f).roundToInt().coerceIn(0, 100)
                if (v != value) { value = v; onChange(v) }
                return true
            }
        }
        return true
    }
}
