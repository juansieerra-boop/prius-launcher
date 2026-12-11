package com.juandiego.priuslauncher.v4

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.os.SystemClock
import android.view.View
import com.juandiego.priuslauncher.Prefs
import com.juandiego.priuslauncher.R
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * El carro del diseño Tesla + Apple: flota sobre el fondo de la pantalla (sin pared ni piso), con un brillo
 * suave en el piso y la sombra de la huella de las 4 llantas. Faros de 5 PM a 6 AM (o según Ajustes).
 *
 * De la v3 (aprobado): los rines dibujados que giran (solo los rayos; aparecen solo con el carro en movimiento)
 * y, en Sport, la carretera HUD debajo del carro, que avanza con la velocidad del GPS.
 * Todas las medidas salen del dibujo del carro (909x454), igual que en los renders.
 */
class CarStageView(ctx: Context, private val u: U) : View(ctx) {

    private val car: Bitmap? = load(R.drawable.v4_car)
    /** Medidas del carro en su dibujo (res/values/v4_car.xml). */
    private val g: FloatArray = floats(R.string.v4_geom, floatArrayOf(909f, 454f, 444f, 425f, 844f, 321f, -229.5f, -34f, 0.72f, 40f, 25f, 0f))
    /** Rines: cx, cy, rx, ry, inclinación (de cada rin), en el dibujo. */
    private val rimSpec: FloatArray = floats(R.string.v4_rims, floatArrayOf(444f, 364f, 41f, 61f, 6f, 844f, 275f, 24f, 46f, 6f))
    /** Posición del carro: altura mínima (0 = centrado, como el Prius), piso bajo las llantas en el dibujo, haz con orilla de abajo suave (1/0). */
    private val pos: FloatArray = floats(R.string.v4_car_pos, floatArrayOf(0f, 410f, 0f)).let { if (it.size >= 3) it else floatArrayOf(0f, 410f, 0f) }
    private val imgW get() = g[0]
    private val imgH get() = g[1]
    private var galleryFocusX = 0.5f
    private val lights: Bitmap? = load(R.drawable.v4_lights)
    private var scene: Bitmap? = null
    private var gallery: Bitmap? = null
    private val sport = u.pal.sport

    private val bmpPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val lightPaint = Paint(Paint.FILTER_BITMAP_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.ADD) }
    private val carDst = RectF()
    private var lightLevel = 0f
    private var lightAnim: ValueAnimator? = null

    var lightsOn = false
        set(v) {
            if (field == v) return
            field = v
            fadeLights(v)
        }

    /** Velocidad del GPS (m/s): mueve los rines y la carretera. */
    var speedMps = 0f
        set(v) {
            field = v
            kick()
        }

    private fun load(res: Int): Bitmap? = try {
        BitmapFactory.decodeResource(resources, res, BitmapFactory.Options().apply { inScaled = false })
    } catch (e: OutOfMemoryError) {
        null
    }

    private fun floats(res: Int, def: FloatArray): FloatArray = try {
        context.getString(res).split(",").map { it.trim().toFloat() }.toFloatArray()
    } catch (e: Exception) {
        def
    }

    /** Foto de la galería a pantalla completa (o null para mostrar el carro). */
    fun setGallery(b: Bitmap?, focusX: Float = 0.5f) {
        gallery = b
        galleryFocusX = focusX
        invalidate()
    }

    fun showLightsNow(on: Boolean) {
        lightAnim?.cancel()
        lightsOn = on
        lightAnim?.cancel()
        lightLevel = if (on) 1f else 0f
        buildScene()
    }

    private fun fadeLights(on: Boolean) {
        lightAnim?.cancel()
        lightAnim = ValueAnimator.ofFloat(lightLevel, if (on) 1f else 0f).apply {
            duration = 1200
            addUpdateListener { lightLevel = it.animatedValue as Float; invalidate() }
            start()
        }
        if (sport) buildScene()   // el haz de los faros sobre la carretera
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        buildScene()
        buildRoadFade()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        running = true
        kick()
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        running = false
        lightAnim?.cancel()
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        running = visibility == VISIBLE
        kick()
    }

    /**
     * Donde va el carro (en píxeles): el ancho de la tarjeta menos 50 y la llanta trasera sobre la línea del piso
     * (60 % del alto), igual que en el render (carro de 590 en la tarjeta de 640).
     */
    private fun layoutCar(w: Float, h: Float): FloatArray {
        val floor = h * 0.60f
        val cw = w - u.px(50f)
        val sc = cw / imgW
        val ch = imgH * sc
        var ct = max((h - ch) / 2f - u.px(10f), floor - g[5] * sc + u.px(12f))
        // altura mínima del carro (v4_car_pos): el Jeep es más alto y si no taparía la velocidad; el Prius usa 0 (sin cambio)
        if (pos[0] > 0f) ct = min(max(ct, u.px(pos[0])), max(0f, h - ch - u.px(4f)))
        return floatArrayOf((w - cw) / 2f, ct, cw, ch, sc, floor)
    }

    // ---------- Escena fija: brillo del piso, sombra (día/noche) y haz de los faros (Sport) ----------

    private fun buildScene() {
        val w = width
        val h = height
        if (w <= 0 || h <= 0) return
        val bmp = try {
            Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        } catch (e: OutOfMemoryError) {
            null
        } ?: return
        val c = Canvas(bmp)
        val dark = u.pal.dark
        val L = layoutCar(w.toFloat(), h.toFloat())
        val ox = L[0]; val ct = L[1]; val cw = L[2]; val sc = L[4]
        if (!sport) {
            // brillo del piso bajo el carro: elipse de 0.5 × ancho del carro por 64 de alto
            val cy = ct + pos[1] * sc   // piso bajo las llantas, en el dibujo del carro
            val rx = cw * 0.5f
            val ry = u.px(64f)
            val col = if (dark) 0xFF2A2D33.toInt() else Color.WHITE
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            p.shader = RadialGradient(0f, 0f, rx, alpha(col, if (dark) 0.55f else 0.9f), alpha(col, 0f), Shader.TileMode.CLAMP)
            c.save(); c.translate(w / 2f, cy); c.scale(1f, ry / rx); c.drawCircle(0f, 0f, rx, p); c.restore()
            drawShadow(c, ox, ct, sc, dark)
        } else if (lightsOn) {
            drawBeam(c, ox, ct, sc)
        }
        scene?.recycle()
        scene = bmp
        invalidate()
    }

    private fun blur(designSigma: Float): Float = max(0.5f, u.px(designSigma) * 1.73f)

    /** Sombra: huella de las 4 llantas en el piso (difusa) + el contacto de cada llanta visible. */
    private fun drawShadow(c: Canvas, ox: Float, ct: Float, sc: Float, dark: Boolean) {
        fun P(x: Float, y: Float) = floatArrayOf(ox + x * sc, ct + y * sc)
        val k = sc * imgW / 909f / (0.47f * u.s)            // 1.0 en el tamaño del render
        val fr = floatArrayOf(g[2], g[3])
        val rr = floatArrayOf(g[4], g[5])
        val latX = g[6]
        val latY = g[7]
        val fl = floatArrayOf(fr[0] + latX, fr[1] + latY)
        val rl = floatArrayOf(rr[0] + latX * g[8], rr[1] + latY * g[8])
        val quad = listOf(P(fr[0], fr[1]), P(rr[0], rr[1]), P(rl[0], rl[1]), P(fl[0], fl[1]))
        val cx = quad.sumOf { it[0].toDouble() }.toFloat() / 4f
        val cy = quad.sumOf { it[1].toDouble() }.toFloat() / 4f
        fun poly(f: Float): Path = Path().apply {
            quad.forEachIndexed { i, q ->
                val x = cx + (q[0] - cx) * f
                val y = cy + (q[1] - cy) * f
                if (i == 0) moveTo(x, y) else lineTo(x, y)
            }
            close()
        }
        val o1 = if (dark) 0.70f else 0.50f
        val o2 = if (dark) 0.60f else 0.45f
        val o3 = if (dark) 0.85f else 0.62f
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK }
        p.alpha = (o1 * 255).toInt(); p.maskFilter = BlurMaskFilter(blur(9f * k), BlurMaskFilter.Blur.NORMAL)
        c.drawPath(poly(1.15f), p)
        p.alpha = (o2 * 255).toInt(); p.maskFilter = BlurMaskFilter(blur(4f * k), BlurMaskFilter.Blur.NORMAL)
        c.drawPath(poly(0.80f), p)
        val ang = Math.toDegrees(atan2((rr[1] - fr[1]).toDouble(), (rr[0] - fr[0]).toDouble())).toFloat()
        p.alpha = (o3 * 255).toInt(); p.maskFilter = BlurMaskFilter(blur(2f * k), BlurMaskFilter.Blur.NORMAL)
        val tires = mutableListOf(P(fr[0], fr[1]) to g[9], P(rr[0], rr[1]) to g[10])
        if (g[11] > 0f) tires.add(P(fl[0], fl[1]) to g[11])
        for ((pt, wd) in tires) {
            c.save()
            c.rotate(ang, pt[0], pt[1])
            val rx = wd * sc
            val ry = u.px(4f) * k
            c.drawOval(RectF(pt[0] - rx, pt[1] - ry, pt[0] + rx, pt[1] + ry), p)
            c.restore()
        }
    }

    // ---------- Carretera HUD (Sport), igual que la v3 ----------

    /**
     * Carretera de cada carro (res/values/v4_car.xml, v4_road): dirección hacia atrás del carro (ax,ay), a lo ancho (bx,by),
     * contacto de la llanta delantera en el dibujo, escala a lo largo / a lo ancho, carril y raya lejanos,
     * desvanecido (dx,dy,rx,ry,giro) y origen del haz de los faros en el dibujo + ancho del haz.
     * El valor por defecto es el del Prius (el aprobado de la v3).
     */
    private val rd: FloatArray = floats(R.string.v4_road, floatArrayOf(0.966f, -0.257f, 0.988f, 0.154f, 440f, 446f, 1f, 1f, -350f, -560f, 110f, -55f, 470f, 190f, -8f, 230f, 430f, 1f))
        .let { if (it.size >= 18) it else floatArrayOf(0.966f, -0.257f, 0.988f, 0.154f, 440f, 446f, 1f, 1f, -350f, -560f, 110f, -55f, 470f, 190f, -8f, 230f, 430f, 1f) }
    private val ax = rd[0]    // dirección "hacia atrás del carro" sobre el piso
    private val ay = rd[1]
    private val bx = rd[2]    // dirección "a lo ancho"
    private val by = rd[3]
    private var k = 1f        // escala: el diseño de la carretera se hizo con el carro a 735 px
    private var kA = 1f       // escala a lo largo del carro
    private var kB = 1f       // escala a lo ancho
    private var p0x = 0f
    private var p0y = 0f
    private var roadDist = 0f
    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(24, 62, 34) }
    private val lanePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND; color = u.pal.accent }
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND; color = u.pal.accent }
    private val dashPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND; color = u.pal.accent }
    private val arrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = u.pal.accent }
    private val fadePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN) }
    private val bottomFadePaint = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN) }
    private val arrowPath = Path()

    private fun buildRoadFade() {
        if (width <= 0 || height <= 0) return
        val L = layoutCar(width.toFloat(), height.toFloat())
        val cw = L[2]
        val sc = L[4]
        k = cw / 735f
        kA = k * rd[6]
        kB = k * rd[7]
        p0x = L[0] + rd[4] * sc
        p0y = L[1] + rd[5] * sc
        // la carretera se ve alrededor del carro y se apaga hacia las orillas (elipse girada -8°, como el render)
        val fx = p0x + rd[10] * k
        val fy = p0y + rd[11] * k
        val rx = rd[12] * k
        val ry = rd[13] * k
        val fg = RadialGradient(fx, fy, rx, intArrayOf(Color.BLACK, Color.BLACK, 0x60000000, Color.TRANSPARENT), floatArrayOf(0f, 0.55f, 0.8f, 1f), Shader.TileMode.CLAMP)
        fg.setLocalMatrix(Matrix().apply { setScale(1f, ry / rx, fx, fy); postRotate(rd[14], fx, fy) })
        fadePaint.shader = fg
        // y se apaga antes de los textos de abajo (viaje y nombre)
        bottomFadePaint.shader = LinearGradient(0f, u.px(416f), 0f, u.px(477f), Color.BLACK, Color.TRANSPARENT, Shader.TileMode.CLAMP)
        gridPaint.strokeWidth = max(1f, 1.1f * k)
        lanePaint.strokeWidth = 4f * k
        glowPaint.strokeWidth = 14f * k
        dashPaint.strokeWidth = 5f * k
    }

    private fun line(c: Canvas, px: Float, py: Float, dx: Float, dy: Float, a0: Float, a1: Float, p: Paint) {
        c.drawLine(px + dx * a0, py + dy * a0, px + dx * a1, py + dy * a1, p)
    }

    private fun drawRoad(c: Canvas) {
        val save = c.saveLayer(0f, 0f, width.toFloat(), height.toFloat(), null)
        val far = 1600f * k
        val cellB = 40f * kB
        val cell = 40f * kA
        for (j in -30..30) line(c, p0x + j * cellB * bx, p0y + j * cellB * by, ax, ay, -far, far, gridPaint)
        val off = roadDist % cell
        for (j in -40..40) {
            val t = j * cell + off
            line(c, p0x + t * ax, p0y + t * ay, bx, by, -far, far, gridPaint)
        }
        for (lat in floatArrayOf(60f, rd[8])) {
            val x = p0x + lat * kB * bx; val y = p0y + lat * kB * by
            glowPaint.alpha = 0x40
            line(c, x, y, ax, ay, -far, far, glowPaint)
            line(c, x, y, ax, ay, -far, far, lanePaint)
        }
        val period = 120f * kA
        val ds = (roadDist * 1.6f) % period
        for (lat in floatArrayOf(190f, rd[9])) {
            for (j in -12..12) {
                val t = j * period + ds
                val x = p0x + lat * kB * bx + t * ax; val y = p0y + lat * kB * by + t * ay
                glowPaint.alpha = 0x3C
                line(c, x, y, ax, ay, 0f, 55f * kA, glowPaint)
                line(c, x, y, ax, ay, 0f, 55f * kA, dashPaint)
            }
        }
        val ap = 260f * kA
        val ao = (roadDist * 3.2f) % ap
        for (j in -4..4) {
            val t = j * ap + ao
            val cx = p0x + 330f * kB * bx + t * ax; val cy = p0y + 330f * kB * by + t * ay
            arrowPath.reset()
            arrowPath.moveTo(cx - 38f * kA * ax, cy - 38f * kA * ay)
            arrowPath.lineTo(cx + 20f * kA * ax - 26f * kB * bx, cy + 20f * kA * ay - 26f * kB * by)
            arrowPath.lineTo(cx, cy)
            arrowPath.lineTo(cx + 20f * kA * ax + 26f * kB * bx, cy + 20f * kA * ay + 26f * kB * by)
            arrowPath.close()
            c.drawPath(arrowPath, arrowPaint)
        }
        c.drawRect(0f, 0f, width.toFloat(), height.toFloat(), fadePaint)
        c.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bottomFadePaint)
        c.restoreToCount(save)
    }

    /** Haz de los faros sobre la carretera (Sport, de noche): luz cálida muy suave hacia adelante. */
    private fun drawBeam(c: Canvas, ox: Float, ct: Float, sc: Float) {
        val kk = (cwOf(sc)) / 735f
        val ka = kk * rd[6]
        val kb = kk * rd[7] * rd[17]
        val fx = ox + rd[15] * sc
        val fy = ct + rd[16] * sc
        val pts = floatArrayOf(
            fx - 30f * kb * bx, fy - 30f * kb * by,
            fx + 60f * kb * bx, fy + 60f * kb * by,
            fx + 90f * kb * bx - 420f * ka * ax, fy + 90f * kb * by - 420f * ka * ay,
            fx - 120f * kb * bx - 420f * ka * ax, fy - 120f * kb * by - 420f * ka * ay
        )
        val path = Path().apply { moveTo(pts[0], pts[1]); lineTo(pts[2], pts[3]); lineTo(pts[4], pts[5]); lineTo(pts[6], pts[7]); close() }
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb((0.22f * 255).toInt(), 255, 240, 225)
            maskFilter = BlurMaskFilter(max(1f, 40f * kk), BlurMaskFilter.Blur.NORMAL)
        }
        val save = c.saveLayer(0f, 0f, width.toFloat(), height.toFloat(), null)
        c.drawPath(path, p)
        // sin borde duro en la orilla izquierda de la pantalla
        val edge = Paint().apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
            shader = LinearGradient(0f, 0f, u.px(145f), 0f, Color.TRANSPARENT, Color.BLACK, Shader.TileMode.CLAMP)
        }
        c.drawRect(0f, 0f, width.toFloat(), height.toFloat(), edge)
        if (pos[2] > 0f) {
            // el haz se apaga antes de la orilla de abajo (Jeep: sus faros miran hacia abajo a la derecha)
            val bottom = Paint().apply {
                xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
                shader = LinearGradient(0f, u.px(400f), 0f, u.px(470f), Color.BLACK, Color.TRANSPARENT, Shader.TileMode.CLAMP)
            }
            c.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bottom)
        }
        c.restoreToCount(save)
    }

    private fun cwOf(sc: Float) = imgW * sc

    // ---------- Rines que giran (de la v3) ----------

    private val rimR = 128f
    private var rimBase: Bitmap? = null
    private var rimSpokes: Bitmap? = null
    private var rimLight: Bitmap? = null
    private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private var rimAngle = 0f
    private var rimAlpha = 0f

    private fun buildRim() {
        val s = (rimR * 2).toInt()
        val c = rimR
        val base = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        Canvas(base).apply {
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            p.color = Color.rgb(32, 33, 34); drawCircle(c, c, rimR, p)
            p.color = Color.rgb(66, 68, 70); drawCircle(c, c, rimR * 0.925f, p)
            p.color = Color.rgb(15, 15, 16); drawCircle(c, c, rimR * 0.90f, p)
        }
        val spokes = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        Canvas(spokes).apply {
            val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(59, 61, 64) }
            val hl = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(90, 92, 96); style = Paint.Style.STROKE; strokeWidth = rimR * 0.016f; strokeCap = Paint.Cap.ROUND
            }
            fun bar(r0: Float, a0: Float, r1: Float, a1: Float, w0: Float, w1: Float) {
                val A0 = Math.toRadians(a0.toDouble()); val A1 = Math.toRadians(a1.toDouble())
                val x0 = c + cos(A0).toFloat() * rimR * r0; val y0 = c + sin(A0).toFloat() * rimR * r0
                val x1 = c + cos(A1).toFloat() * rimR * r1; val y1 = c + sin(A1).toFloat() * rimR * r1
                val l = hypot(x1 - x0, y1 - y0)
                val nx = -(y1 - y0) / l; val ny = (x1 - x0) / l
                val p = Path().apply {
                    moveTo(x0 + nx * w0, y0 + ny * w0); lineTo(x1 + nx * w1, y1 + ny * w1)
                    lineTo(x1 - nx * w1, y1 - ny * w1); lineTo(x0 - nx * w0, y0 - ny * w0); close()
                }
                drawPath(p, fill)
                drawLine(x0 + nx * w0, y0 + ny * w0, x1 + nx * w1, y1 + ny * w1, hl)
            }
            for (i in 0 until 5) {
                val a = i * 72f
                bar(0.2f, a, 0.52f, a, rimR * 0.085f, rimR * 0.07f)
                bar(0.48f, a, 0.9f, a - 11f, rimR * 0.05f, rimR * 0.045f)
                bar(0.48f, a, 0.9f, a + 11f, rimR * 0.05f, rimR * 0.045f)
            }
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            p.color = Color.rgb(53, 55, 58); drawCircle(c, c, rimR * 0.24f, p)
            p.style = Paint.Style.STROKE; p.strokeWidth = rimR * 0.016f; p.color = Color.rgb(84, 86, 90); drawCircle(c, c, rimR * 0.24f, p)
            p.style = Paint.Style.FILL; p.color = Color.rgb(37, 38, 40); drawCircle(c, c, rimR * 0.10f, p)
            p.color = Color.rgb(144, 146, 150)
            for (i in 0 until 5) {
                val a = Math.toRadians((36 + i * 72).toDouble())
                drawCircle(c + cos(a).toFloat() * rimR * 0.165f, c + sin(a).toFloat() * rimR * 0.165f, rimR * 0.03f, p)
            }
        }
        val px = IntArray(s * s)
        for (y in 0 until s) for (x in 0 until s) {
            val dx = x - c; val dy = y - c
            if (sqrt(dx * dx + dy * dy) > rimR) continue
            val f = (1f + 0.35f * (-dx - dy) / (rimR * 1.4f)).coerceIn(0.75f, 1.35f)
            px[y * s + x] = if (f >= 1f) Color.argb(((f - 1f) * 0.33f * 255).toInt(), 255, 255, 255)
            else Color.argb(((1f - f) * 255).toInt(), 0, 0, 0)
        }
        rimBase = base
        rimSpokes = spokes
        rimLight = Bitmap.createBitmap(px, s, s, Bitmap.Config.ARGB_8888)
    }

    private fun drawRims(c: Canvas, ox: Float, ct: Float, sc: Float) {
        if (rimBase == null) buildRim()
        val base = rimBase ?: return
        val spokes = rimSpokes ?: return
        val light = rimLight ?: return
        val a = (rimAlpha * 255).toInt()
        val trail = min(8f, mph * 0.2f)
        var i = 0
        while (i + 4 < rimSpec.size) {
            c.save()
            c.translate(ox + rimSpec[i] * sc, ct + rimSpec[i + 1] * sc)
            c.rotate(rimSpec[i + 4])
            c.scale(rimSpec[i + 2] * sc / rimR, rimSpec[i + 3] * sc / rimR)
            rimPaint.alpha = a
            c.drawBitmap(base, -rimR, -rimR, rimPaint)
            for (j in 2 downTo 0) {
                c.save()
                c.rotate(-rimAngle + j * trail)
                rimPaint.alpha = if (j == 0) a else a * 60 / 255
                c.drawBitmap(spokes, -rimR, -rimR, rimPaint)
                c.restore()
            }
            rimPaint.alpha = a
            c.drawBitmap(light, -rimR, -rimR, rimPaint)
            c.restore()
            i += 5
        }
    }

    // ---------- Animación (solo mientras el carro se mueve) ----------

    private var running = false
    private var lastFrame = 0L
    private var mph = 0f

    private fun targetMph() = (speedMps * 2.23694f).coerceIn(0f, 90f)
    private fun moving() = mph > 1.5f || targetMph() > 2f

    private fun kick() {
        lastFrame = 0L
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val gal = gallery
        if (gal != null) {
            val s = max(width / gal.width.toFloat(), height / gal.height.toFloat())
            val m = Matrix()
            m.setScale(s, s)
            val tx = (width / 2f - gal.width * s * galleryFocusX).coerceIn(width - gal.width * s, 0f)
            m.postTranslate(tx, (height - gal.height * s) / 2f)
            canvas.drawBitmap(gal, m, bmpPaint)
            return
        }
        val now = SystemClock.uptimeMillis()
        val dt = if (lastFrame == 0L) 0f else ((now - lastFrame) / 1000f).coerceAtMost(0.1f)
        lastFrame = now
        // velocidad suavizada (el GPS cambia cada segundo; así no da brincos)
        val target = targetMph()
        mph += (target - mph) * min(1f, dt * 2.5f)
        if (target == 0f && mph < 0.3f) mph = 0f
        val isMoving = running && moving()
        if (isMoving) {
            roadDist += dt * mph * 6f * kA
            rimAngle = (rimAngle + dt * mph * 7f) % 360f
        }
        val rimTarget = if (isMoving && mph > 1.5f) 1f else 0f
        if (rimAlpha != rimTarget) {
            rimAlpha = if (rimAlpha < rimTarget) min(rimTarget, rimAlpha + dt * 2.5f) else max(rimTarget, rimAlpha - dt * 2.5f)
            if (!running) rimAlpha = rimTarget
        }

        scene?.let { canvas.drawBitmap(it, 0f, 0f, null) }
        if (sport) drawRoad(canvas)
        val b = car ?: return
        val L = layoutCar(width.toFloat(), height.toFloat())
        carDst.set(L[0], L[1], L[0] + L[2], L[1] + L[3])
        canvas.drawBitmap(b, null, carDst, bmpPaint)
        if (rimAlpha > 0.01f) drawRims(canvas, L[0], L[1], L[4])
        val lb = lights
        if (lb != null && lightLevel > 0.01f) {
            lightPaint.alpha = (lightLevel * 255).toInt().coerceIn(0, 255)
            canvas.drawBitmap(lb, Rect(0, 0, lb.width, lb.height), carDst, lightPaint)
        }
        if (running && (isMoving || rimAlpha != rimTarget || mph > 0f)) postInvalidateOnAnimation()
    }

    /** km/h o mph según Ajustes (para el texto de la velocidad). */
    fun useKmh(): Boolean = Prefs.useKmh(context)
}
