package com.idimus.sevenmixer.engine

import android.media.AudioPlaybackConfiguration
import android.media.VolumeShaper
import android.os.Build
import android.os.IBinder
import org.lsposed.hiddenapibypass.HiddenApiBypass
import java.util.concurrent.ConcurrentHashMap

/**
 * Per-app volume without rerouting audio. Runs as the shell user (Shizuku or adb), which holds
 * MODIFY_AUDIO_ROUTING, so the audio service hands out each player's control proxy. On every
 * player we put a constant VolumeShaper, the same mechanism the system uses for ducking: it
 * multiplies whatever volume the app sets itself and adds no latency. Gains can only go down.
 *
 * Players are polled, not tracked through callbacks: a call, an Android Auto reconnect or an app
 * recreating its track all show up as a new player id, and the next pass shapes it again.
 */
class Engine {
    private val audio: Any
    private val levels = ConcurrentHashMap<String, Float>()
    /** piid -> gain last applied to that player. */
    private val applied = ConcurrentHashMap<Int, Float>()
    @Volatile private var lastError: String? = null
    @Volatile private var passes = 0L
    @Volatile private var running = true

    init {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) HiddenApiBypass.addHiddenApiExemptions("")
        val binder = Class.forName("android.os.ServiceManager").getMethod("getService", String::class.java).invoke(null, "audio") as IBinder
        audio = Class.forName("android.media.IAudioService\$Stub").getMethod("asInterface", IBinder::class.java).invoke(null, binder)!!
    }

    fun setLevels(keys: Array<String>, gains: FloatArray) {
        val next = keys.indices.associate { keys[it] to gains[it].coerceIn(0f, 1f) }
        levels.keys.retainAll(next.keys)
        levels.putAll(next)
    }

    fun start() {
        Thread({
            while (running) {
                runCatching { pass(passes % FORCE_EVERY == 0L) }.onFailure { lastError = it.toString() }
                passes++
                Thread.sleep(POLL_MS)
            }
        }, "7Mixer-engine").apply { isDaemon = true }.start()
    }

    fun stop() { running = false }

    @Suppress("UNCHECKED_CAST")
    fun configs(): List<AudioPlaybackConfiguration> =
        audio.javaClass.getMethod("getActivePlaybackConfigurations").invoke(audio) as List<AudioPlaybackConfiguration>

    /** [force] re-applies to every player, in case something reset shapers without a new player id. */
    private fun pass(force: Boolean) {
        val live = HashSet<Int>()
        for (c in configs()) {
            val piid = c.piid()
            live += piid
            val usage = c.audioAttributes.usage
            if (usage !in SHAPED_USAGES) continue
            val gain = levels[keyOf(c)] ?: 1f
            val before = applied[piid]
            // Players never touched stay untouched at full volume.
            if (before == null && gain >= 1f) continue
            if (!force && before != null && kotlin.math.abs(before - gain) < 0.002f) continue
            if (shape(c, gain)) applied[piid] = gain
        }
        applied.keys.retainAll(live)
    }

    fun players(): String = configs().filter { it.audioAttributes.usage in SHAPED_USAGES }.joinToString("\n") { c ->
        val piid = c.piid()
        "$piid,${c.uid()},${c.audioAttributes.usage},${APC.getMethod("getPlayerState").invoke(c)},${applied[piid] ?: 1f}"
    }

    fun status(): String = "passes=$passes shaped=${applied.size} levels=${levels.size}" + (lastError?.let { " error=$it" } ?: "")

    private fun shape(c: AudioPlaybackConfiguration, gain: Float): Boolean {
        val proxy = APC.getMethod("getPlayerProxy").invoke(c) ?: return false
        val cfg = config(gain)
        val apply = proxy.javaClass.methods.first { it.name == "applyVolumeShaper" && it.parameterCount == 2 }
        return runCatching { apply.invoke(proxy, cfg, VolumeShaper.Operation.PLAY); true }
            .onFailure { lastError = "apply: ${it.cause ?: it}" }.getOrDefault(false)
    }

    private fun AudioPlaybackConfiguration.piid() = APC.getMethod("getPlayerInterfaceId").invoke(this) as Int
    private fun AudioPlaybackConfiguration.uid() = APC.getMethod("getClientUid").invoke(this) as Int

    companion object {
        const val VERSION = 1
        private const val POLL_MS = 700L
        private const val FORCE_EVERY = 15L
        /** Fixed shaper id: a new shaper with the same id replaces ours instead of stacking on it. */
        private const val SHAPER_ID = 0x7A1
        private val APC = AudioPlaybackConfiguration::class.java

        /** Media, navigation guidance, game and assistant. Calls, alarms and ringtones stay untouched. */
        val SHAPED_USAGES = setOf(0, 1, 12, 14, 16)
        const val USAGE_NAVIGATION = 12

        /** Navigation guidance is one channel for all apps: Waze and Maps speak through the TTS engine's uid. */
        fun keyOf(c: AudioPlaybackConfiguration): String =
            if (c.audioAttributes.usage == USAGE_NAVIGATION) "nav" else "uid:" + APC.getMethod("getClientUid").invoke(c)

        private fun config(gain: Float): VolumeShaper.Configuration {
            val b = VolumeShaper.Configuration.Builder()
                .setCurve(floatArrayOf(0f, 1f), floatArrayOf(gain, gain))
                .setInterpolatorType(VolumeShaper.Configuration.INTERPOLATOR_TYPE_LINEAR)
                .setDuration(1)
            VolumeShaper.Configuration.Builder::class.java.getMethod("setId", Int::class.javaPrimitiveType).invoke(b, SHAPER_ID)
            return b.build()
        }
    }
}
