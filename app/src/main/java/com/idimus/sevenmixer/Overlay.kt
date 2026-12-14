package com.idimus.sevenmixer

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner

/**
 * Shows the mixer card when a volume key is pressed. The key is never consumed, so the system
 * volume panel still appears and the volume still changes.
 */
class VolumeKeyService : AccessibilityService() {
    private var overlay: VolumeOverlay? = null

    override fun onServiceConnected() {
        overlay = VolumeOverlay(this)
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        val volumeKey = event.keyCode == KeyEvent.KEYCODE_VOLUME_UP || event.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN
        if (volumeKey && event.action == KeyEvent.ACTION_DOWN && Mixer.keysPanel && Mixer.active in Mixer.enabled) overlay?.show()
        return false
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}

    override fun onDestroy() {
        overlay?.hide()
        super.onDestroy()
    }
}

/**
 * A window of the accessibility overlay type, which needs no "display over other apps" permission.
 * Compose in a window outside an activity needs a lifecycle and saved-state owner of its own.
 */
private class VolumeOverlay(private val service: AccessibilityService) : LifecycleOwner, SavedStateRegistryOwner {
    private val registry = LifecycleRegistry(this)
    private val savedState = SavedStateRegistryController.create(this)
    override val lifecycle: Lifecycle get() = registry
    override val savedStateRegistry get() = savedState.savedStateRegistry

    private val wm = service.getSystemService(WindowManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private val hideLater = Runnable { hide() }
    private var view: ComposeView? = null

    init {
        savedState.performRestore(null)
        registry.currentState = Lifecycle.State.CREATED
    }

    @SuppressLint("ClickableViewAccessibility")
    fun show() {
        if (view == null) {
            val v = ComposeView(service).apply {
                setViewTreeLifecycleOwner(this@VolumeOverlay)
                setViewTreeSavedStateRegistryOwner(this@VolumeOverlay)
                // Only ACTION_OUTSIDE reaches this listener: touches inside go to Compose.
                setOnTouchListener { _, e -> if (e.action == MotionEvent.ACTION_OUTSIDE) { hide(); true } else false }
                setContent { SevenTheme { OverlayCard(::touched) } }
            }
            wm.addView(v, params())
            view = v
            registry.currentState = Lifecycle.State.RESUMED
            Mixer.refresh()
        }
        touched()
    }

    private fun touched() {
        handler.removeCallbacks(hideLater)
        handler.postDelayed(hideLater, HIDE_MS)
    }

    fun hide() {
        handler.removeCallbacks(hideLater)
        view?.let { runCatching { wm.removeView(it) } }
        view = null
        registry.currentState = Lifecycle.State.CREATED
    }

    private fun params(): WindowManager.LayoutParams {
        val density = service.resources.displayMetrics.density
        return WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
            PixelFormat.TRANSLUCENT,
        ).apply {
            // Pixel's volume bar sits at the right edge, mid-height: stand just left of it.
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            x = (84 * density).toInt()
        }
    }

    private companion object { const val HIDE_MS = 4000L }
}

@Composable
private fun OverlayCard(onTouch: () -> Unit) {
    PollWhileVisible()
    val shape = RoundedCornerShape(26.dp)
    Column(
        Modifier.padding(8.dp).shadow(8.dp, shape).clip(shape).background(SevenColors.card())
            // Watches every touch before the sliders take it, to keep the card open while in use.
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        awaitPointerEvent(PointerEventPass.Initial)
                        onTouch()
                    }
                }
            },
    ) {
        if (Mixer.state != Mixer.State.Running) {
            Text(stringResource(R.string.overlay_not_running), color = SevenColors.secondaryText(), fontSize = 15.sp,
                modifier = Modifier.width(220.dp).padding(20.dp))
            return@Column
        }
        val shown = Mixer.channels.filter { it.live }.ifEmpty { Mixer.channels }.take(4)
        if (shown.isEmpty()) Text(stringResource(R.string.nothing_playing), color = SevenColors.secondaryText(), fontSize = 15.sp,
            modifier = Modifier.width(220.dp).padding(20.dp))
        Row(Modifier.padding(horizontal = 6.dp, vertical = 14.dp)) { shown.forEach { VerticalChannel(it) } }
    }
}
