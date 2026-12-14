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
 * Android Auto: a list of apps with their levels, and a pick-a-level list per app. Car templates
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
        val list = ItemList.Builder()
        val channels = Mixer.channels
        if (channels.isEmpty()) list.setNoItemsMessage(carContext.getString(R.string.nothing_playing))
        channels.forEach { c ->
            val row = Row.Builder().setTitle(c.label)
                .addText(carContext.getString(if (c.playing) R.string.car_level_playing else R.string.car_level, c.level))
                .setOnClickListener { screenManager.push(LevelScreen(carContext, c.key)) }
            (icon(c) ?:if (c.key == Mixer.NAV) CarIcon.APP_ICON else null)?.let { row.setImage(it) }
            list.addItem(row.build())
        }
        @Suppress("DEPRECATION")
        return ListTemplate.Builder().setTitle(carContext.getString(R.string.app_name)).setHeaderAction(Action.APP_ICON)
            .setSingleList(list.build()).build()
    }
}

class LevelScreen(ctx: CarContext, private val key: String) : Screen(ctx) {
    override fun onGetTemplate(): Template {
        val c = Mixer.channels.firstOrNull { it.key == key }
        val current = Mixer.levels[key] ?: 100
        val list = ItemList.Builder()
        STEPS.forEach { list.addItem(Row.Builder().setTitle("$it%").build()) }
        list.setSelectedIndex(STEPS.indices.minBy { kotlin.math.abs(STEPS[it] - current) })
        list.setOnSelectedListener { i ->
            Mixer.setLevel(key, STEPS[i])
            invalidate()
        }
        @Suppress("DEPRECATION")
        return ListTemplate.Builder().setTitle(c?.label ?: key).setHeaderAction(Action.BACK).setSingleList(list.build()).build()
    }

    private companion object { val STEPS = intArrayOf(100, 80, 60, 40, 20, 0) }
}
