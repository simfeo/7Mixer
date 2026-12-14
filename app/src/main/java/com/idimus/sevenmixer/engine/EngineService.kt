package com.idimus.sevenmixer.engine

import com.idimus.sevenmixer.IMixerEngine
import kotlin.system.exitProcess

/** Shizuku user service: Shizuku runs this class in its own process with the shell user's rights. */
class EngineService : IMixerEngine.Stub() {
    private val engine = Engine().also { it.start() }

    override fun destroy() {
        engine.stop()
        exitProcess(0)
    }

    override fun version() = Engine.VERSION

    override fun setLevels(keys: Array<String>, gains: FloatArray) = engine.setLevels(keys, gains)

    override fun players(): String = engine.players()

    override fun status(): String = engine.status()

    override fun setAccessibility(component: String, on: Boolean) = Accessibility.set(component, on)
}
