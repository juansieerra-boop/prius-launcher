package com.juandiego.priuslauncher.v4

import android.content.Context
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import kotlin.math.roundToInt

/**
 * Colores del diseño Tesla + Apple (Prius): fondo con luz suave, tarjetas de vidrio, texto casi negro / casi blanco.
 * style: "gray" (día y noche) o "sport" (negro con verde Apple). Los valores salen del render aprobado (opción A).
 */
class Pal(dark: Boolean, val style: String = "gray") {
    val sport = style == "sport"
    val dark = dark || sport
    private fun c(day: Long, night: Long, sp: Long): Int = (if (sport) sp else if (this.dark) night else day).toInt()
    val bg = c(0xFFF1F2F4, 0xFF0B0C0E, 0xFF030504)
    /** Fondo de pantalla: centro, medio y orilla del degradado radial del render. */
    val bgGrad = intArrayOf(c(0xFFFFFFFF, 0xFF1A1C20, 0xFF0B130D), c(0xFFF1F2F4, 0xFF0B0C0E, 0xFF030504), c(0xFFE4E6EA, 0xFF000000, 0xFF000000))
    val bgStops = if (sport) floatArrayOf(0f, 0.55f, 1f) else if (this.dark) floatArrayOf(0f, 0.5f, 1f) else floatArrayOf(0f, 0.45f, 1f)
    val card = c(0xF2FCFCFD, 0xFF16171A, 0xFF0A100C)
    val card2 = card
    val border = c(0xE6FFFFFF, 0x12FFFFFF, 0x2E30D158)
    val tx = c(0xFF111214, 0xFFF5F5F7, 0xFFF5F5F7)
    val sub = c(0xFF6E737B, 0xFF8E939B, 0xFF7C8B80)
    val faint = c(0xFFA3A8B0, 0xFF5D6168, 0xFF4F5A52)
    val line = c(0x14000000, 0x14FFFFFF, 0x2430D158)
    val btn = c(0x12000000, 0x17FFFFFF, 0x2430D158)
    val glass = c(0xD9FFFFFF, 0xD91C1D21, 0xDB0C120E)
    val accent = c(0xFF0A84FF, 0xFF0A84FF, 0xFF30D158)
    val green = 0xFF30D158.toInt()
    val yellow = 0xFFFFD60A.toInt()
    /** Sombra de las tarjetas (opacidad). */
    val shadowA = if (this.dark) 0.45f else 0.10f

    /** (Del v4; el Prius ya no usa pared ni piso: el carro flota sobre el fondo.) */
    val stage: IntArray = if (this.dark) intArrayOf(0xFF121317.toInt(), 0xFF1A1C21.toInt(), 0xFF16171B.toInt(), 0xFF0C0D10.toInt(), 0xFF3A3F48.toInt())
        else intArrayOf(0xFFECEDEF.toInt(), 0xFFE2E4E7.toInt(), 0xFFDCDEE1.toInt(), 0xFFCFD2D6.toInt(), 0xFFFFFFFF.toInt())
}

/** Fondo de toda la pantalla: degradado radial (como el render), con la luz detrás del carro. */
class BgView(ctx: Context, private val pal: Pal) : View(ctx) {
    private val p = android.graphics.Paint()
    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w <= 0 || h <= 0) return
        // radial-gradient(110–120% 85–90% at 30% 55–60%)
        val cx = w * 0.30f
        val cy = h * if (pal.sport) 0.60f else if (pal.dark) 0.58f else 0.55f
        val rx = w * if (pal.dark) 1.10f else 1.20f
        val ry = h * if (pal.dark) 0.85f else 0.90f
        val g = android.graphics.RadialGradient(cx, cy, rx, pal.bgGrad, pal.bgStops, android.graphics.Shader.TileMode.CLAMP)
        g.setLocalMatrix(android.graphics.Matrix().apply { setScale(1f, ry / rx, cx, cy) })
        p.shader = g
    }
    override fun onDraw(c: android.graphics.Canvas) {
        c.drawRect(0f, 0f, width.toFloat(), height.toFloat(), p)
    }
}

/** Tipografía Inter (la misma de los renders). */
object Fonts {
    private val cache = HashMap<String, Typeface>()
    private fun get(c: Context, name: String): Typeface = cache.getOrPut(name) {
        try {
            Typeface.createFromAsset(c.assets, "fonts/inter_$name.otf")
        } catch (e: Exception) {
            Typeface.DEFAULT
        }
    }
    fun w100(c: Context) = get(c, "thin")
    fun w200(c: Context) = get(c, "extralight")
    fun w300(c: Context) = get(c, "light")
    fun w400(c: Context) = get(c, "regular")
    fun w500(c: Context) = get(c, "medium")
    fun w600(c: Context) = get(c, "semibold")
    fun w700(c: Context) = get(c, "bold")
    fun weight(c: Context, w: Int) = when {
        w <= 100 -> w100(c)
        w <= 200 -> w200(c)
        w <= 300 -> w300(c)
        w <= 400 -> w400(c)
        w <= 500 -> w500(c)
        w <= 600 -> w600(c)
        else -> w700(c)
    }
}

/**
 * Medidas del diseño: todo se dibujó en un lienzo de 600 de alto.
 * s = alto real / 600 (1024x600 → 1.0 · 1280x720 → 1.2 · 1920x1080 → 1.8).
 */
class U(val ctx: Context, val s: Float, val pal: Pal) {
    fun px(v: Float): Float = v * s
    fun i(v: Float): Int = (v * s).roundToInt()
    fun i(v: Int): Int = (v * s).roundToInt()

    fun text(size: Float, weight: Int, color: Int, txt: CharSequence = ""): TextView = TextView(ctx).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_PX, size * s)
        typeface = Fonts.weight(ctx, weight)
        setTextColor(color)
        includeFontPadding = false
        isSingleLine = true
        ellipsize = android.text.TextUtils.TruncateAt.END
        text = txt
    }

    fun icon(res: Int, color: Int, w: Float, h: Float): ImageView = ImageView(ctx).apply {
        setImageResource(res)
        setColorFilter(color)
        scaleType = ImageView.ScaleType.FIT_CENTER
        tag = floatArrayOf(w, h)
    }

    fun round(color: Int, radius: Float): GradientDrawable = GradientDrawable().apply {
        setColor(color)
        cornerRadius = radius * s
    }

    /** Tarjeta de vidrio: color del vidrio y una orilla de 1 px (como el render). */
    fun cardBg(radius: Float = 26f): GradientDrawable = GradientDrawable().apply {
        setColor(pal.card)
        cornerRadius = radius * s
        setStroke(kotlin.math.max(1, (s * 0.6f).roundToInt()), pal.border)
    }
}

/** Coloca una vista en (x, y) con tamaño (w, h), en unidades del diseño. */
fun FrameLayout.place(u: U, v: View, x: Float, y: Float, w: Float, h: Float): View {
    val lp = FrameLayout.LayoutParams(
        if (w < 0) ViewGroup.LayoutParams.WRAP_CONTENT else u.i(w),
        if (h < 0) ViewGroup.LayoutParams.WRAP_CONTENT else u.i(h)
    )
    lp.gravity = Gravity.TOP or Gravity.START
    lp.leftMargin = u.i(x)
    lp.topMargin = u.i(y)
    if (v.parent == null) addView(v, lp) else v.layoutParams = lp
    return v
}

/** Igual que place, pero medido desde la derecha (right) del contenedor. */
fun FrameLayout.placeRight(u: U, v: View, right: Float, y: Float, w: Float, h: Float): View {
    val lp = FrameLayout.LayoutParams(
        if (w < 0) ViewGroup.LayoutParams.WRAP_CONTENT else u.i(w),
        if (h < 0) ViewGroup.LayoutParams.WRAP_CONTENT else u.i(h)
    )
    lp.gravity = Gravity.TOP or Gravity.END
    lp.rightMargin = u.i(right)
    lp.topMargin = u.i(y)
    if (v.parent == null) addView(v, lp) else v.layoutParams = lp
    return v
}

/** Tarjeta redondeada con el degradado suave del diseño; recorta su contenido. */
open class Card(val u: U) : FrameLayout(u.ctx) {
    var radius = 26f
        set(v) { field = v; background = u.cardBg(v); invalidateOutline() }

    init {
        background = u.cardBg(radius)
        outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                outline.setRoundRect(0, 0, view.width, view.height, u.px(radius))
            }
        }
        clipToOutline = true
    }
}

fun glassPill(u: U, radius: Float): Drawable = u.round(u.pal.glass, radius)

fun dot(u: U, color: Int, size: Float): View = View(u.ctx).apply {
    background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(color) }
    tag = size
}

fun alpha(c: Int, a: Float): Int = Color.argb((a * 255).roundToInt(), Color.red(c), Color.green(c), Color.blue(c))
