package com.idimus.sevenmixer

import android.content.Intent
import android.os.Handler
import android.os.Looper
import androidx.car.app.CarAppService
import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.Session
import androidx.car.app.model.Action
import androidx.car.app.model.CarIcon
import androidx.car.app.model.ItemList
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.MessageTemplate
import androidx.car.app.model.Row
import androidx.car.app.model.Template
import androidx.car.app.validation.HostValidator
import androidx.core.graphics.drawable.IconCompat
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner

/**
 * Android Auto: a list of apps with their levels and minus and plus on each row. Car templates
 * have no sliders, and taps on fixed steps are also what a driver can do safely.
 */
class MixerCarService : CarAppService() {
    // Sideloaded app for personal use; Play's host allowlist does not apply.
    override fun createHostValidator() = HostValidator.ALLOW_ALL_HOSTS_VALIDATOR

    override fun onCreateSession() = object : Session() {
        override fun onCreateScreen(intent: Intent): Screen = ChannelsScreen(carContext)
    }
}

/** Refreshes the template every [ms] while the screen is visible. */
private fun Screen.ticking(ms: Long) {
    val handler = Handler(Looper.getMainLooper())
    val tick = object : Runnable {
        override fun run() {
            Mixer.poll()
            invalidate()
            handler.postDelayed(this, ms)
        }
    }
    lifecycle.addObserver(object : DefaultLifecycleObserver {
        override fun onStart(owner: LifecycleOwner) { handler.post(tick) }
        override fun onStop(owner: LifecycleOwner) { handler.removeCallbacks(tick) }
    })
}

private fun icon(c: Channel): CarIcon? =
    c.icon?.let { runCatching { CarIcon.Builder(IconCompat.createWithBitmap(it.toBitmap(96, 96))).build() }.getOrNull() }

class ChannelsScreen(ctx: CarContext) : Screen(ctx) {
    init { ticking(2000) }

    override fun onGetTemplate(): Template {
        if (Mixer.state != Mixer.State.Running) {
            return MessageTemplate.Builder(carContext.getString(R.string.car_not_running))
                .setTitle(carContext.getString(R.string.app_name)).setHeaderAction(Action.APP_ICON).build()
        }
        val p = Mixer.active
        if (p !in Mixer.enabled) {
            return MessageTemplate.Builder(carContext.getString(R.string.profile_off, carContext.getString(p.label)))
                .setTitle(carContext.getString(R.string.app_name)).setHeaderAction(Action.APP_ICON)
                .addAction(Action.Builder().setTitle(carContext.getString(R.string.profile_turn_on))
                    .setOnClickListener { Mixer.setEnabled(p, true); invalidate() }.build())
                .build()
        }
        val list = ItemList.Builder()
        // Paused apps left alone are clutter while driving.
        val channels = Mixer.channels.filter { it.playing || it.controlled || it.key == Mixer.NAV }
        if (channels.isEmpty()) list.setNoItemsMessage(carContext.getString(R.string.nothing_playing))
        channels.forEach { c ->
            val row = Row.Builder().setTitle(c.label)
                .addText(bar(c.level) + "   " + carContext.getString(if (c.playing) R.string.car_level_playing else R.string.car_level, c.level))
                .addAction(step(c, -STEP, R.drawable.ic_minus))
                .addAction(step(c, STEP, R.drawable.ic_plus))
            (icon(c) ?: if (c.key == Mixer.NAV) CarIcon.APP_ICON else null)?.let { row.setImage(it) }
            list.addItem(row.build())
        }
        @Suppress("DEPRECATION")
        return ListTemplate.Builder().setTitle(carContext.getString(R.string.app_name)).setHeaderAction(Action.APP_ICON)
            .setSingleList(list.build()).build()
    }

    // Icon-only, so the host puts them beside the row instead of as wide buttons under it. A list
    // that only changes content is a refresh, not a new step, so repeated taps are not capped.
    private fun step(c: Channel, by: Int, iconRes: Int) = Action.Builder()
        .setIcon(CarIcon.Builder(IconCompat.createWithResource(carContext, iconRes)).build())
        .setOnClickListener { Mixer.setLevel(c.key, (c.level + by).coerceIn(0, 100)); invalidate() }
        .build()

    private companion object { const val STEP = 10 }
}

/** Ten dots, filled up to the level: the nearest a car template gets to a slider. */
private fun bar(level: Int): String {
    val filled = (level + 5) / 10
    return (0 until 10).joinToString(" ") { if (it < filled) "\u25CF" else "\u25CB" }
}
