package com.juandiego.priuslauncher.v4

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.audiofx.AudioEffect
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.Virtualizer
import android.util.Log
import kotlin.math.ln
import kotlin.math.roundToInt

/**
 * Ecualizador de sonido de CarGO (el mismo para todos los carros).
 *
 * Usa los efectos de Android (Equalizer, BassBoost, Virtualizer):
 *  - sobre la salida general de audio (sesión 0), que en muchas pantallas cambia todo el sonido;
 *  - y sobre cada app de música que anuncia su sesión (Spotify, YouTube Music, etc.).
 * Si la pantalla no deja crear el ecualizador, [status] queda en UNSUPPORTED y el panel lo dice;
 * no se hace como que funciona.
 *
 * Apagado: se sueltan todos los efectos, así el sonido queda exactamente como el de la pantalla.
 */
object EqEngine {
    private const val TAG = "CarGO-EQ"
    private const val PREFS = "eq"
    private const val PRIORITY = 100

    /** Las 5 bandas del diseño (las mismas que trae Android en casi todas las pantallas). */
    val FREQS = floatArrayOf(60f, 230f, 910f, 3600f, 14000f)
    const val MAX_DB = 15f

    const val NORMAL = "normal"
    const val PREMIUM = "premium"
    const val BASS = "bass"
    const val ROCK = "rock"
    const val VOICE = "voice"
    const val CUSTOM = "custom"
    val PRESETS = listOf(NORMAL, PREMIUM, BASS, ROCK, VOICE, CUSTOM)

    private val CURVES = mapOf(
        NORMAL to floatArrayOf(0f, 0f, 0f, 0f, 0f),
        PREMIUM to floatArrayOf(5f, 2f, -1f, 2f, 4f),     // graves con cuerpo, medios limpios, agudos brillantes
        BASS to floatArrayOf(6f, 4f, 0f, 1f, 2f),
        ROCK to floatArrayOf(5f, 3f, -1f, 3f, 5f),
        VOICE to floatArrayOf(-2f, 0f, 3f, 3f, 1f)
    )
    /** Refuerzo de graves y sonido envolvente (0–100) de cada preset. */
    private val EXTRAS = mapOf(
        NORMAL to (0 to 0), PREMIUM to (50 to 40), BASS to (60 to 20), ROCK to (40 to 30), VOICE to (0 to 10)
    )

    class State(
        var on: Boolean,
        var preset: String,
        val levels: FloatArray,
        val custom: FloatArray,
        var bass: Int,
        var surround: Int
    ) {
        fun copy() = State(on, preset, levels.copyOf(), custom.copyOf(), bass, surround)

        /** Elige un preset: sus bandas y sus extras ("Personal" usa las bandas que el usuario movió). */
        fun pick(p: String) {
            preset = p
            if (p == CUSTOM) {
                custom.copyInto(levels)
            } else {
                (CURVES[p] ?: CURVES.getValue(NORMAL)).copyInto(levels)
                val (b, s) = EXTRAS[p] ?: (0 to 0)
                bass = b; surround = s
            }
        }

        /** El usuario movió una banda: pasa a "Personal". */
        fun edit(band: Int, db: Float) {
            levels[band] = db.coerceIn(-MAX_DB, MAX_DB)
            preset = CUSTOM
            levels.copyInto(custom)
        }

        fun reset() {
            pick(NORMAL)
        }
    }

    enum class Status { UNKNOWN, OK, NO_CONTROL, UNSUPPORTED }

    var status = Status.UNKNOWN
        private set

    private class Fx(val eq: Equalizer?, val bass: BassBoost?, val virt: Virtualizer?) {
        fun release() {
            listOf<AudioEffect?>(eq, bass, virt).forEach { e -> try { e?.release() } catch (_: Exception) {} }
        }
    }

    /** sesión de audio → sus efectos (se guardan aquí para que Android no los suelte). */
    private val fx = LinkedHashMap<Int, Fx>()
    private var app: Context? = null
    private var current: State? = null

    private val sessions = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context, i: Intent) {
            val session = i.getIntExtra(AudioEffect.EXTRA_AUDIO_SESSION, AudioEffect.ERROR_BAD_VALUE)
            if (session <= 0) return
            when (i.action) {
                AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION -> {
                    Log.i(TAG, "sesión abierta $session (${i.getStringExtra(AudioEffect.EXTRA_PACKAGE_NAME)})")
                    val st = current
                    if (st != null && st.on) open(session)?.let { applyTo(it, st) }
                }
                AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION -> {
                    fx.remove(session)?.release()
                }
            }
        }
    }

    // ---------- preferencias ----------

    private fun floats(s: String?, def: FloatArray): FloatArray = try {
        val a = s!!.split(",").map { it.trim().toFloat() }.toFloatArray()
        if (a.size == FREQS.size) a else def.copyOf()
    } catch (e: Exception) {
        def.copyOf()
    }

    fun load(c: Context): State {
        val p = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val preset = p.getString("preset", PREMIUM)?.takeIf { it in PRESETS } ?: PREMIUM
        val custom = floats(p.getString("custom", null), CURVES.getValue(PREMIUM))
        val levels = floats(p.getString("levels", null), if (preset == CUSTOM) custom else (CURVES[preset] ?: CURVES.getValue(PREMIUM)))
        val (b, s) = EXTRAS[preset] ?: (50 to 40)
        // apagado por defecto: el sonido no cambia hasta que el usuario lo prende
        return State(p.getBoolean("on", false), preset, levels, custom, p.getInt("bass", b), p.getInt("surround", s))
    }

    fun save(c: Context, s: State) {
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean("on", s.on)
            .putString("preset", s.preset)
            .putString("levels", s.levels.joinToString(","))
            .putString("custom", s.custom.joinToString(","))
            .putInt("bass", s.bass)
            .putInt("surround", s.surround)
            .apply()
    }

    // ---------- efectos ----------

    /** Al abrir CarGO: escucha las apps de música y aplica lo guardado. */
    fun start(c: Context) {
        if (app != null) return
        val a = c.applicationContext
        app = a
        try {
            a.registerReceiver(sessions, IntentFilter().apply {
                addAction(AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION)
                addAction(AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION)
            })
        } catch (e: Exception) {
            Log.w(TAG, "no se pudo escuchar las apps de música", e)
        }
        apply(load(a))
    }

    /** Aplica un estado en vivo (también para escuchar los cambios antes de guardar). */
    fun apply(s: State) {
        current = s.copy()
        if (!s.on) {
            fx.values.forEach { it.release() }
            fx.clear()
            return
        }
        if (!fx.containsKey(0)) open(0)
        for (f in fx.values) applyTo(f, s)
        val main = fx[0]?.eq
        status = when {
            main == null -> Status.UNSUPPORTED
            !hasControl(main) -> Status.NO_CONTROL
            else -> Status.OK
        }
        Log.i(TAG, "aplicado: preset=${s.preset} bandas=${s.levels.joinToString()} graves=${s.bass} envolvente=${s.surround} estado=$status sesiones=${fx.keys}")
    }

    private fun hasControl(e: AudioEffect): Boolean = try { e.hasControl() } catch (_: Exception) { false }

    private fun open(session: Int): Fx? {
        fx[session]?.let { return it }
        val eq = try { Equalizer(PRIORITY, session) } catch (e: Throwable) { Log.w(TAG, "sin ecualizador en la sesión $session: ${e.message}"); null }
        val bass = try { BassBoost(PRIORITY, session) } catch (e: Throwable) { Log.w(TAG, "sin refuerzo de graves en la sesión $session: ${e.message}"); null }
        val virt = try { Virtualizer(PRIORITY, session) } catch (e: Throwable) { Log.w(TAG, "sin sonido envolvente en la sesión $session: ${e.message}"); null }
        if (eq == null && bass == null && virt == null) return null
        if (eq != null) Log.i(TAG, "sesión $session: ${try { eq.numberOfBands } catch (_: Exception) { 0 }} bandas")
        return Fx(eq, bass, virt).also { fx[session] = it }
    }

    /** dB de la curva en una frecuencia (interpolado en escala logarítmica entre las 5 bandas). */
    fun dbAt(levels: FloatArray, hz: Float): Float {
        if (hz <= FREQS.first()) return levels.first()
        if (hz >= FREQS.last()) return levels.last()
        for (i in 0 until FREQS.size - 1) {
            if (hz <= FREQS[i + 1]) {
                val t = ((ln(hz) - ln(FREQS[i])) / (ln(FREQS[i + 1]) - ln(FREQS[i])))
                return levels[i] + (levels[i + 1] - levels[i]) * t
            }
        }
        return levels.last()
    }

    private fun applyTo(f: Fx, s: State) {
        f.eq?.let { eq ->
            try {
                val range = eq.bandLevelRange   // en milibeles
                for (band in 0 until eq.numberOfBands) {
                    val hz = eq.getCenterFreq(band.toShort()) / 1000f
                    val mb = (dbAt(s.levels, hz) * 100f).roundToInt().coerceIn(range[0].toInt(), range[1].toInt())
                    eq.setBandLevel(band.toShort(), mb.toShort())
                }
                eq.enabled = true
            } catch (e: Exception) {
                Log.w(TAG, "no se pudo ajustar el ecualizador", e)
            }
        }
        f.bass?.let { b ->
            try {
                if (b.strengthSupported) b.setStrength((s.bass * 10).coerceIn(0, 1000).toShort())
                b.enabled = s.bass > 0
            } catch (e: Exception) {
                Log.w(TAG, "no se pudo ajustar el refuerzo de graves", e)
            }
        }
        f.virt?.let { v ->
            try {
                if (v.strengthSupported) v.setStrength((s.surround * 10).coerceIn(0, 1000).toShort())
                v.enabled = s.surround > 0
            } catch (e: Exception) {
                Log.w(TAG, "no se pudo ajustar el sonido envolvente", e)
            }
        }
    }
}
