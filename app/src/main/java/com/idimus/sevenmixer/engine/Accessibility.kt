package com.idimus.sevenmixer.engine

/**
 * Turns an accessibility service on or off through the `settings` tool. The shell user may write
 * secure settings, so this skips Android's "restricted settings" gate for sideloaded apps, and the
 * app can switch its service back on when Android has turned it off.
 */
object Accessibility {
    private const val KEY = "enabled_accessibility_services"

    fun set(component: String, on: Boolean) {
        val pkg = component.substringBefore('/')
        val cls = component.substringAfter('/')
        val short = "$pkg/" + cls.removePrefix(pkg)
        val list = run("settings", "get", "secure", KEY).trim().takeIf { it != "null" }.orEmpty()
            .split(':').filter { it.isNotBlank() && it != component && it != short }.toMutableList()
        if (on) list += component
        if (list.isEmpty()) run("settings", "delete", "secure", KEY)
        else run("settings", "put", "secure", KEY, list.joinToString(":"))
        if (on) run("settings", "put", "secure", "accessibility_enabled", "1")
    }

    private fun run(vararg cmd: String): String {
        val p = ProcessBuilder(*cmd).redirectErrorStream(true).start()
        val out = p.inputStream.bufferedReader().readText()
        p.waitFor()
        return out
    }
}
