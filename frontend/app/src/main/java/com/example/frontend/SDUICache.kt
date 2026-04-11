package com.example.frontend

class SDUICache(private val maxSize: Int = 20) {

    private data class CacheEntry(val value: String, val expiresAt: Long)

    private val store = object : java.util.LinkedHashMap<String, CacheEntry>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: Map.Entry<String, CacheEntry>): Boolean {
            return size > maxSize
        }
    }

    @Synchronized
    fun get(key: String): String? {
        val entry = store[key] ?: return null
        if (System.currentTimeMillis() > entry.expiresAt) {
            store.remove(key)
            return null
        }
        return entry.value
    }

    @Synchronized
    fun put(key: String, value: String, ttlMs: Long) {
        store[key] = CacheEntry(
            value = value,
            expiresAt = System.currentTimeMillis() + ttlMs,
        )
    }

    @Synchronized
    fun invalidate(key: String) {
        store.remove(key)
    }

    @Synchronized
    fun clear() {
        store.clear()
    }
}
