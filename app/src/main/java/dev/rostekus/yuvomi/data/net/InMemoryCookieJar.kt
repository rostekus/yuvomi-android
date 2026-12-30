package dev.rostekus.yuvomi.data.net

import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl

class InMemoryCookieJar : CookieJar {
    private val store = mutableMapOf<String, MutableList<Cookie>>()

    @Synchronized
    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        val hostCookies = store.getOrPut(url.host) { mutableListOf() }
        for (cookie in cookies) {
            hostCookies.removeAll { it.name == cookie.name && it.path == cookie.path }
            if (cookie.expiresAt > System.currentTimeMillis()) {
                hostCookies.add(cookie)
            }
        }
    }

    @Synchronized
    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        val now = System.currentTimeMillis()
        val hostCookies = store[url.host] ?: return emptyList()
        hostCookies.removeAll { it.expiresAt <= now }
        return hostCookies.filter { it.matches(url) }
    }

    @Synchronized
    fun clear() {
        store.clear()
    }
}
