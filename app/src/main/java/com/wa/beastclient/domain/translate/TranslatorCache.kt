package com.wa.beastclient.domain.translate

/**
 * Keeps the language engines ML Kit hands out, up to a small fixed number.
 *
 * Each engine holds a downloaded model in native memory. The map used to grow with every language
 * pair a chat happened to need and nothing was ever released, so the app kept them all until the
 * process died. This holds the pairs in use and hands back the ones pushed out, so the caller can
 * close them. Access order is the recency order: reading a pair keeps it.
 */
internal class TranslatorCache<T : Any>(private val maxSize: Int) {

    private val entries = LinkedHashMap<String, T>(8, 0.75f, true)

    fun get(key: String): T? = synchronized(entries) { entries[key] }

    /** Stores [value] and returns whatever was pushed out to stay within [maxSize]. */
    fun put(key: String, value: T): List<T> = synchronized(entries) {
        entries[key] = value
        val evicted = mutableListOf<T>()
        while (entries.size > maxSize) {
            val oldest = entries.keys.firstOrNull() ?: break
            entries.remove(oldest)?.let { evicted += it }
        }
        evicted
    }

    fun size(): Int = synchronized(entries) { entries.size }

    /** Everything held right now, for a caller that wants to release it all. */
    fun clear(): List<T> = synchronized(entries) {
        val all = entries.values.toList()
        entries.clear()
        all
    }
}
