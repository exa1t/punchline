package com.pill.island.notifications

import com.pill.island.island.IslandKind

/** What the rules need to know about a notification. Holds no text. */
data class NotificationTraits(
    val ongoing: Boolean = false,
    val groupSummary: Boolean = false,
    val callCategory: Boolean = false,
    val callStyle: Boolean = false,
    val fullScreen: Boolean = false,
    val media: Boolean = false,
    val stopwatchCategory: Boolean = false,
    val countsDown: Boolean = false,
    val fromClockApp: Boolean = false,
    val hasText: Boolean = true,
)

/** Null means the pill ignores it. */
fun classify(traits: NotificationTraits): IslandKind? = with(traits) {
    when {
        callStyle || (callCategory && (ongoing || fullScreen)) -> IslandKind.CALL
        groupSummary || media -> null
        ongoing && (stopwatchCategory || countsDown || fromClockApp) -> IslandKind.TIMER
        ongoing || !hasText -> null
        else -> IslandKind.NOTIFICATION
    }
}

/**
 * Spots the same notification being posted again. Keeps only hashes, never the text, and forgets
 * the oldest ones.
 */
class DuplicateFilter(private val repostWindowMillis: Long = 3_000, private val limit: Int = 100) {
    enum class Result { NEW, CHANGED, DUPLICATE }

    private val byKey = object : LinkedHashMap<String, Int>() {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Int>) = size > limit
    }
    private val recent = HashMap<Int, Long>()

    fun check(key: String, contentHash: Int, now: Long): Result {
        recent.values.removeAll { now - it > repostWindowMillis }
        val previous = byKey.put(key, contentHash)
        val seenRecently = recent.put(contentHash, now) != null
        return when {
            previous == contentHash -> Result.DUPLICATE
            previous != null -> Result.CHANGED
            // Some apps post one message twice under different ids.
            seenRecently -> Result.DUPLICATE
            else -> Result.NEW
        }
    }

    fun forget(key: String) {
        byKey.remove(key)
    }
}
