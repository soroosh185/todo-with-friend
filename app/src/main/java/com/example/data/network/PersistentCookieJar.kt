package com.example.data.network

import android.content.Context
import android.content.SharedPreferences
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import org.json.JSONArray
import org.json.JSONObject

/**
 * Thread-safe persistent CookieJar that preserves PHP HttpOnly session cookies
 * across app restarts so users stay signed in seamlessly.
 */
class PersistentCookieJar(context: Context) : CookieJar {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("segah_cookies", Context.MODE_PRIVATE)
    private val lock = Any()
    private val cookieStore = mutableMapOf<String, MutableList<Cookie>>()

    init {
        loadFromPrefs()
    }

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        synchronized(lock) {
            val host = url.host
            val list = cookieStore.getOrPut(host) { mutableListOf() }
            for (cookie in cookies) {
                list.removeAll { it.name == cookie.name && it.path == cookie.path }
                if (cookie.expiresAt > System.currentTimeMillis()) {
                    list.add(cookie)
                }
            }
            persistToPrefs()
        }
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        synchronized(lock) {
            val now = System.currentTimeMillis()
            val list = cookieStore[url.host] ?: return emptyList()
            val removed = list.removeAll { it.expiresAt <= now }
            if (removed) persistToPrefs()
            return list.filter { it.matches(url) }
        }
    }

    fun clearAll() {
        synchronized(lock) {
            cookieStore.clear()
            prefs.edit().clear().apply()
        }
    }

    private fun persistToPrefs() {
        val root = JSONObject()
        for ((host, cookies) in cookieStore) {
            val arr = JSONArray()
            for (c in cookies) {
                arr.put(
                    JSONObject().apply {
                        put("name", c.name)
                        put("value", c.value)
                        put("expiresAt", c.expiresAt)
                        put("domain", c.domain)
                        put("path", c.path)
                        put("secure", c.secure)
                        put("httpOnly", c.httpOnly)
                        put("hostOnly", c.hostOnly)
                    }
                )
            }
            root.put(host, arr)
        }
        prefs.edit().putString("cookies_json", root.toString()).apply()
    }

    private fun loadFromPrefs() {
        val raw = prefs.getString("cookies_json", null) ?: return
        try {
            val root = JSONObject(raw)
            val now = System.currentTimeMillis()
            val keys = root.keys()
            while (keys.hasNext()) {
                val host = keys.next()
                val arr = root.optJSONArray(host) ?: continue
                val list = mutableListOf<Cookie>()
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val expiresAt = obj.optLong("expiresAt", 0L)
                    if (expiresAt <= now) continue
                    val domain = obj.optString("domain", host)
                    val builder = Cookie.Builder()
                        .name(obj.optString("name"))
                        .value(obj.optString("value"))
                        .expiresAt(expiresAt)
                        .path(obj.optString("path", "/"))
                    if (obj.optBoolean("hostOnly", true)) {
                        builder.hostOnlyDomain(domain)
                    } else {
                        builder.domain(domain)
                    }
                    if (obj.optBoolean("secure", false)) builder.secure()
                    if (obj.optBoolean("httpOnly", false)) builder.httpOnly()
                    list.add(builder.build())
                }
                if (list.isNotEmpty()) {
                    cookieStore[host] = list
                }
            }
        } catch (_: Exception) {
            cookieStore.clear()
        }
    }
}
