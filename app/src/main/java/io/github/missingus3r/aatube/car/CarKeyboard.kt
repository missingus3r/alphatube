package io.github.missingus3r.aatube.car

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.content.res.ColorStateList
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Teclado propio de la pantalla del auto. El teclado del teléfono (SwiftKey, Gboard…) en el display
 * de Android Auto sale en modo pantalla completa y con las letras diminutas; este se dibuja dentro
 * de la app, con teclas grandes, y escribe directo en la página.
 */
@SuppressLint("ViewConstructor", "ClickableViewAccessibility")
class CarKeyboard(
    ctx: Context,
    private val onText: (String) -> Unit,
    private val onKey: (Int) -> Unit,
    private val onHide: () -> Unit,
) : LinearLayout(ctx) {

    private var shift = false
    private var symbols = false
    private val repeat = Handler(Looper.getMainLooper())

    init {
        orientation = VERTICAL
        setBackgroundColor(BG)
        val pad = dp(3)
        setPadding(pad, pad, pad, pad)
        build()
    }

    private fun dp(v: Int) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt()

    private fun build() {
        removeAllViews()
        if (symbols) {
            row(keys("1234567890"))
            row(keys("@#$%&-+()/"))
            row(keys("áéíóúü¿¡?!") )
            row(listOf(Key("ABC", 1.6f) { symbols = false; build() }) + keys(",.:;'\"_*") + Key("⌫", 1.6f, repeatKey = KeyEvent.KEYCODE_DEL))
        } else {
            val l = { s: String -> if (shift) s.uppercase() else s }
            row(keys(l("qwertyuiop")))
            row(keys(l("asdfghjklñ")))
            row(listOf(Key(if (shift) "⬆" else "⇧", 1.5f, accent = shift) { shift = !shift; build() }) +
                keys(l("zxcvbnm")) + Key("⌫", 1.5f, repeatKey = KeyEvent.KEYCODE_DEL))
        }
        row(listOf(
            Key(if (symbols) "ABC" else "?123", 1.5f) { symbols = !symbols; build() },
            Key(",", 1f) { onText(",") },
            Key("espacio", 5f) { onText(" ") },
            Key(".", 1f) { onText(".") },
            Key("Ir", 1.5f, accent = true) { onKey(KeyEvent.KEYCODE_ENTER) },
            Key("⌄", 1.2f) { onHide() },
        ))
    }

    private fun keys(chars: String) = chars.map { c ->
        Key(c.toString(), 1f) {
            onText(c.toString())
            if (shift) { shift = false; build() }
        }
    }

    private class Key(
        val label: String,
        val weight: Float,
        val accent: Boolean = false,
        val repeatKey: Int? = null,
        val action: () -> Unit = {},
    )

    private fun row(keys: List<Key>) {
        val r = LinearLayout(context).apply { orientation = HORIZONTAL }
        addView(r, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
        for (k in keys) r.addView(keyView(k), LayoutParams(0, LayoutParams.MATCH_PARENT, k.weight).apply {
            val m = dp(2)
            setMargins(m, m, m, m)
        })
    }

    private fun keyView(k: Key): View = TextView(context).apply {
        text = k.label
        gravity = Gravity.CENTER
        setTextColor(Color.WHITE)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, if (k.label.length > 2) 15f else 20f)
        typeface = Typeface.DEFAULT_BOLD
        isSoundEffectsEnabled = true
        val shape = GradientDrawable().apply {
            cornerRadius = dp(6).toFloat()
            setColor(if (k.accent) ACCENT else KEY)
        }
        background = RippleDrawable(ColorStateList.valueOf(0x55FFFFFF), shape, null)
        val rk = k.repeatKey
        if (rk == null) {
            setOnClickListener { k.action() }
        } else {
            // Borrar se repite mientras se mantiene apretado.
            setOnTouchListener { v, e ->
                when (e.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        v.isPressed = true
                        onKey(rk)
                        repeat.postDelayed(object : Runnable {
                            override fun run() { onKey(rk); repeat.postDelayed(this, 70) }
                        }, 450)
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        v.isPressed = false
                        repeat.removeCallbacksAndMessages(null)
                    }
                }
                true
            }
        }
    }

    override fun onDetachedFromWindow() {
        repeat.removeCallbacksAndMessages(null)
        super.onDetachedFromWindow()
    }

    companion object {
        private const val BG = 0xFF202124.toInt()
        private const val KEY = 0xFF3C4043.toInt()
        private const val ACCENT = 0xFF1A73E8.toInt()
    }
}
