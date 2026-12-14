package com.idimus.sevenmixer

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** A newer GitHub release than the installed one. */
data class Update(val version: String, val url: String)

object Updates {
    private const val LATEST = "https://api.github.com/repos/simfeo/7Mixer/releases/latest"
    private const val DAY_MS = 24 * 60 * 60 * 1000L

    /** At most once a day; any network or parsing trouble just means no popup. */
    suspend fun check(context: Context): Update? = withContext(Dispatchers.IO) {
        val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        if (now - prefs.getLong("update_checked", 0) < DAY_MS) return@withContext null
        runCatching {
            val conn = URL(LATEST).openConnection() as HttpURLConnection
            conn.connectTimeout = 8000
            conn.readTimeout = 8000
            conn.setRequestProperty("Accept", "application/vnd.github+json")
            val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            prefs.edit().putLong("update_checked", now).apply()
            val tag = json.getString("tag_name").removePrefix("v")
            if (newer(tag, BuildConfig.VERSION_NAME)) Update(tag, json.getString("html_url")) else null
        }.getOrNull()
    }

    /** Numeric parts first; on a tie a final release beats a pre-release such as 1.0.0-alpha. */
    fun newer(candidate: String, current: String): Boolean {
        fun parts(v: String) = v.substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
        val a = parts(candidate)
        val b = parts(current)
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return '-' in current && '-' !in candidate
    }
}
