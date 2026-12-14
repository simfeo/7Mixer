package com.idimus.sevenmixer

import android.app.LocaleManager
import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.IBinder
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.idimus.sevenmixer.engine.Engine
import com.idimus.sevenmixer.engine.EngineService
import rikka.shizuku.Shizuku

/**
 * One slider: navigation voice, or every player of one app. Live means the app has a player right
 * now (maybe paused); controlled means 7Mixer keeps a level for it.
 */
data class Channel(
    val key: String, val label: String, val icon: Drawable?,
    val live: Boolean, val playing: Boolean, val level: Int, val controlled: Boolean,
)

/**
 * App side of the mixer: saved levels, the Shizuku link to the engine, and the channel list the
 * phone screen, the panel and Android Auto all show. Levels are kept per package (uids can change
 * on reinstall) and translated to uids each time they are sent.
 */
object Mixer {
    const val NAV = "nav"
    private const val SHIZUKU = "moe.shizuku.privileged.api"

    enum class State { NoShizuku, ShizukuStopped, NeedPermission, Connecting, Running, Failed }

    var state by mutableStateOf(State.Connecting); private set
    var channels by mutableStateOf<List<Channel>>(emptyList()); private set
    var engineStatus by mutableStateOf(""); private set
    /** The profile of the current output. */
    var active by mutableStateOf(Profile.Speaker); private set
    /** The profile on screen; follows [active], and the main screen may pick another to edit. */
    var selected by mutableStateOf(Profile.Speaker); private set
    var enabled by mutableStateOf(Profile.entries.toSet()); private set
    private var store by mutableStateOf<Map<Profile, Map<String, Int>>>(emptyMap())
    val levels: Map<String, Int> get() = store[selected].orEmpty()
    /** Show the mixer card on volume key presses. */
    var keysPanel by mutableStateOf(false); private set

    private lateinit var app: Context
    private var engine: IMixerEngine? = null
    private var binding = false
    private val labels = HashMap<String, Pair<String, Drawable?>>()

    private fun prefs(p: Profile = selected) = app.getSharedPreferences("levels_${p.id}", Context.MODE_PRIVATE)
    private fun settings() = app.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val keysService by lazy { ComponentName(app, VolumeKeyService::class.java) }

    fun init(context: Context) {
        app = context.applicationContext
        // Before profiles there was one set of levels: it becomes the speaker profile.
        val old = app.getSharedPreferences("levels", Context.MODE_PRIVATE)
        if (old.all.isNotEmpty()) {
            prefs(Profile.Speaker).edit().apply { old.all.forEach { (k, v) -> if (v is Int) putInt(k, v) } }.apply()
            old.edit().clear().apply()
        }
        store = Profile.entries.associateWith { p -> prefs(p).all.mapNotNull { (k, v) -> (v as? Int)?.let { k to it } }.toMap() }
        enabled = Profile.entries.filter { settings().getBoolean("profile_on_${it.id}", true) }.toSet()
        keysPanel = settings().getBoolean("keys_panel", false)
        Output.init(app)
        Shizuku.addBinderReceivedListenerSticky { refresh() }
        Shizuku.addBinderDeadListener { lost() }
        Shizuku.addRequestPermissionResultListener { _, _ -> refresh() }
    }

    fun refresh() {
        if (engine != null) { state = State.Running; return }
        state = when {
            !Shizuku.pingBinder() -> if (installed(SHIZUKU)) State.ShizukuStopped else State.NoShizuku
            Shizuku.isPreV11() -> State.Failed
            Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED -> State.NeedPermission
            else -> { bind(); if (engine != null) State.Running else State.Connecting }
        }
    }

    fun requestPermission() = runCatching { Shizuku.requestPermission(1) }

    fun openShizuku() {
        app.packageManager.getLaunchIntentForPackage(SHIZUKU)?.let { app.startActivity(it.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            binding = false
            if (binder?.pingBinder() != true) return
            engine = IMixerEngine.Stub.asInterface(binder)
            state = State.Running
            push()
            poll()
            // Android turns accessibility services off now and then; the engine puts ours back.
            if (keysPanel && !keysServiceOn()) applyKeysService(true)
        }

        override fun onServiceDisconnected(name: ComponentName?) = lost()
    }

    private fun bind() {
        if (binding) return
        binding = true
        // Version changes with every install, so an updated APK replaces the running engine.
        val stamp = (app.packageManager.getPackageInfo(app.packageName, 0).lastUpdateTime / 1000).toInt()
        val args = Shizuku.UserServiceArgs(ComponentName(app.packageName, EngineService::class.java.name))
            .daemon(true).processNameSuffix("engine").debuggable(BuildConfig.DEBUG).version(stamp)
        runCatching { Shizuku.bindUserService(args, connection) }
            .onFailure { binding = false; engineStatus = it.toString(); state = State.Failed }
    }

    private fun lost() {
        engine = null
        binding = false
        refresh()
    }

    fun keysServiceOn(): Boolean =
        android.provider.Settings.Secure.getString(app.contentResolver, android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            .orEmpty().split(':').any { ComponentName.unflattenFromString(it) == keysService }

    /** Without the engine the user has to switch the service on in Accessibility settings. */
    fun turnKeysPanel(on: Boolean) {
        keysPanel = on
        settings().edit().putBoolean("keys_panel", on).apply()
        if (!applyKeysService(on) && on && !keysServiceOn()) {
            app.startActivity(android.content.Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS)
                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    private fun applyKeysService(on: Boolean): Boolean {
        val e = engine ?: return false
        return runCatching { e.setAccessibility(keysService.flattenToString(), on) }.isSuccess
    }

    /** Perceptual curve: 50% on the slider is about -12 dB. */
    private fun gain(percent: Int) = (percent / 100f).let { it * it }

    fun onOutput(p: Profile) {
        if (p == active && p == selected) return
        active = p
        selected = p
        push()
        poll()
    }

    fun select(p: Profile) {
        selected = p
        poll()
    }

    fun setEnabled(p: Profile, on: Boolean) {
        enabled = if (on) enabled + p else enabled - p
        settings().edit().putBoolean("profile_on_${p.id}", on).apply()
        push()
    }

    /** A switched-off profile sends no levels, which returns every app to full volume. */
    private fun push() {
        val e = engine ?: return
        val pm = app.packageManager
        val current = if (active in enabled) store[active].orEmpty() else emptyMap()
        val sent = current.mapNotNull { (k, p) ->
            val key = if (k == NAV) NAV else runCatching { "uid:" + pm.getPackageUid(k, 0) }.getOrNull()
            key?.let { it to gain(p) }
        }
        runCatching { e.setLevels(sent.map { it.first }.toTypedArray(), sent.map { it.second }.toFloatArray()) }.onFailure { lost() }
    }

    fun setLevel(key: String, percent: Int) {
        val p = percent.coerceIn(0, 100)
        if (levels[key] == p) return
        store = store + (selected to (levels + (key to p)))
        prefs().edit().putInt(key, p).apply()
        if (selected == active) push()
        channels = channels.map { if (it.key == key) it.copy(level = p, controlled = true) else it }
    }

    fun setControlled(key: String, on: Boolean) {
        if (!on) forget(key)
        else if (key !in levels) setLevel(key, channels.firstOrNull { it.key == key }?.level ?: 100)
    }

    fun forget(key: String) {
        store = store + (selected to (levels - key))
        prefs().edit().remove(key).apply()
        if (selected == active) push()
        poll()
    }

    /** Re-reads the players from the engine; screens call it about once a second while visible. */
    fun poll() {
        val e = engine
        if (e == null) { refresh(); channels = saved(emptySet()); return }
        val text = runCatching { e.players() }.getOrElse { lost(); return }
        engineStatus = runCatching { e.status() }.getOrDefault("")
        val playing = LinkedHashMap<String, Boolean>()
        text.lineSequence().filter { it.isNotBlank() }.forEach { line ->
            val f = line.split(',')
            val uid = f.getOrNull(1)?.toIntOrNull() ?: return@forEach
            val usage = f.getOrNull(2)?.toIntOrNull() ?: return@forEach
            // Apps keep idle players around that never played (Facebook preloads, camera shutter):
            // only started (2) and paused (3) ones count.
            val state = f.getOrNull(3)
            if (state != "2" && state != "3") return@forEach
            val started = state == "2"
            val key = if (usage == Engine.USAGE_NAVIGATION) NAV else app.packageManager.getPackagesForUid(uid)?.firstOrNull() ?: return@forEach
            playing[key] = (playing[key] ?: false) || started
        }
        // Navigation speaks only now and then, so its row stays put to be set between prompts.
        if (NAV !in playing) playing[NAV] = false
        val live = playing.map { (k, on) -> channel(k, true, on) }
        channels = (live + saved(playing.keys))
            .sortedWith(compareBy({ !it.live }, { !it.playing }, { it.key != NAV }, { it.label.lowercase() }))
    }

    // The Application context keeps the system language; a per-app language from Settings only reaches activities.
    private fun localized(): Context {
        if (Build.VERSION.SDK_INT < 33) return app
        val locales = app.getSystemService(LocaleManager::class.java).applicationLocales
        if (locales.isEmpty) return app
        return app.createConfigurationContext(Configuration(app.resources.configuration).apply { setLocales(locales) })
    }

    private fun saved(except: Set<String>) = levels.keys.filter { it !in except }.map { channel(it, false, false) }

    private fun channel(key: String, live: Boolean, playing: Boolean): Channel {
        val (label, icon) = if (key == NAV) localized().getString(R.string.navigation_voice) to null else labels.getOrPut(key) {
            runCatching {
                val info = app.packageManager.getApplicationInfo(key, 0)
                info.loadLabel(app.packageManager).toString() to info.loadIcon(app.packageManager)
            }.getOrDefault(key to null)
        }
        return Channel(key, label, icon, live, playing, levels[key] ?: 100, key in levels)
    }

    private fun installed(pkg: String) = runCatching { app.packageManager.getPackageInfo(pkg, 0) }.isSuccess
}
