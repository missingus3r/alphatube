package io.github.missingus3r.aatube.car

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.widget.FrameLayout
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoView
import io.github.missingus3r.aatube.GeckoHolder
import io.github.missingus3r.aatube.R
import io.github.missingus3r.aatube.media.PlaybackService
import io.github.missingus3r.aatube.player.PlayerCmd

/**
 * La pantalla del auto. Es una app "para usar estacionado": Android Auto la dibuja en el auto como
 * cualquier pantalla de Android (los toques llegan solos) y la cierra apenas el auto se mueve, así que
 * el bloqueo del video al manejar lo hace Android Auto. El audio sigue gracias a [PlaybackService].
 */
class CarActivity : AppCompatActivity() {
    private lateinit var geckoView: GeckoView
    private lateinit var keyboardBox: FrameLayout
    private val main = Handler(Looper.getMainLooper())
    /** Conexión con el campo de texto que tiene el foco en la página (se renueva en cada foco). */
    private var input: InputConnection? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_car)
        geckoView = findViewById(R.id.gecko)
        keyboardBox = findViewById(R.id.keyboard)
        keyboardBox.addView(CarKeyboard(this,
            onText = { text -> withInput { it.commitText(text, 1) } },
            onKey = { code -> withInput { sendKey(it, code) } },
            onHide = { showKeyboard(false) },
        ))

        // La barra de Android Auto (atrás / salir) va encima de la app: se deja su lugar libre.
        val root = findViewById<View>(R.id.root)
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        // El teclado ocupa algo más de la mitad de la pantalla: arriba sigue a la vista el campo.
        root.addOnLayoutChangeListener { _, _, top, _, bottom, _, oldTop, _, oldBottom ->
            if (bottom - top != oldBottom - oldTop) sizeKeyboard()
        }

        val player = GeckoHolder.player(this)
        val session = GeckoHolder.session(this)
        bind(R.id.rewind) { player.send(PlayerCmd.BACK10) }
        bind(R.id.toggle) { player.send(PlayerCmd.TOGGLE) }
        bind(R.id.forward) { player.send(PlayerCmd.FWD10) }
        bind(R.id.fullscreen) { player.send(PlayerCmd.FULLSCREEN) }
        bind(R.id.reload) { session.reload() }

        // La flecha de Android Auto vuelve en la página; en la primera, sale.
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (keyboardBox.visibility == View.VISIBLE) showKeyboard(false)
                else if (GeckoHolder.canGoBack) session.goBack() else finish()
            }
        })
    }

    /**
     * En el auto, cuando la página pide teclado se muestra el propio en vez del del teléfono.
     * Al volver al teléfono se devuelve el de siempre ([phoneInput], el que trae GeckoView).
     */
    private var phoneInput: GeckoSession.TextInputDelegate? = null

    private val carInput = object : GeckoSession.TextInputDelegate {
        override fun showSoftInput(session: GeckoSession) = showKeyboard(true)
        override fun hideSoftInput(session: GeckoSession) = showKeyboard(false)
        override fun restartInput(session: GeckoSession, reason: Int) {
            input = null
            if (reason == GeckoSession.TextInputDelegate.RESTART_REASON_BLUR) showKeyboard(false)
        }
    }

    private fun showKeyboard(show: Boolean) {
        if (show) sizeKeyboard()
        keyboardBox.visibility = if (show) View.VISIBLE else View.GONE
    }

    private fun sizeKeyboard() {
        val root = findViewById<View>(R.id.root)
        val h = (root.height - root.paddingTop - root.paddingBottom) * 52 / 100
        val lp = keyboardBox.layoutParams
        if (h > 0 && lp.height != h) { lp.height = h; keyboardBox.layoutParams = lp }
    }

    /** Lo que escribe el teclado va por la misma vía que usaría un teclado de Android. */
    private fun withInput(block: (InputConnection) -> Unit) {
        val ic = input ?: geckoView.onCreateInputConnection(EditorInfo())?.also { input = it } ?: return
        (ic.handler ?: main).post { block(ic) }
    }

    private fun sendKey(ic: InputConnection, code: Int) {
        ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
        ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
    }

    private fun bind(id: Int, onClick: () -> Unit) = findViewById<View>(id).setOnClickListener { onClick() }

    override fun onStart() {
        super.onStart()
        // El teléfono suelta la sesión antes de que el auto la tome.
        GeckoHolder.setCarActive(true)
        val session = GeckoHolder.session(this)
        geckoView.setSession(session)
        session.setActive(true)
        session.setFocused(true)
        if (phoneInput == null) phoneInput = session.textInput.delegate
        session.textInput.setDelegate(carInput)
        PlaybackService.start(this)
    }

    override fun onStop() {
        val session = GeckoHolder.session(this)
        showKeyboard(false)
        input = null
        phoneInput?.let { session.textInput.setDelegate(it) }
        geckoView.releaseSession()
        // Sin vista la página sigue "visible" para que YouTube no pause el audio al manejar.
        session.setActive(true)
        GeckoHolder.setCarActive(false)
        super.onStop()
    }
}
