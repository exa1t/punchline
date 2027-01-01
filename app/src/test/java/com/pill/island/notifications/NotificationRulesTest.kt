package com.pill.island.notifications

import com.pill.island.island.IslandKind
import com.pill.island.notifications.DuplicateFilter.Result
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NotificationRulesTest {
    @Test
    fun `ordinary notifications are shown`() {
        assertEquals(IslandKind.NOTIFICATION, classify(NotificationTraits()))
    }

    @Test
    fun `ongoing, summaries, media and empty ones are ignored`() {
        assertNull(classify(NotificationTraits(ongoing = true)))
        assertNull(classify(NotificationTraits(groupSummary = true)))
        assertNull(classify(NotificationTraits(media = true)))
        assertNull(classify(NotificationTraits(media = true, ongoing = true)))
        assertNull(classify(NotificationTraits(hasText = false)))
    }

    @Test
    fun `calls are shown although they are ongoing`() {
        assertEquals(IslandKind.CALL, classify(NotificationTraits(ongoing = true, callCategory = true)))
        assertEquals(IslandKind.CALL, classify(NotificationTraits(fullScreen = true, callCategory = true)))
        assertEquals(IslandKind.CALL, classify(NotificationTraits(ongoing = true, callStyle = true)))
    }

    @Test
    fun `a finished call is an ordinary notification`() {
        assertEquals(IslandKind.NOTIFICATION, classify(NotificationTraits(callCategory = true)))
    }

    @Test
    fun `timers are shown although they are ongoing`() {
        assertEquals(IslandKind.TIMER, classify(NotificationTraits(ongoing = true, countsDown = true)))
        assertEquals(IslandKind.TIMER, classify(NotificationTraits(ongoing = true, stopwatchCategory = true)))
        assertEquals(
            IslandKind.TIMER,
            classify(NotificationTraits(ongoing = true, fromClockApp = true, hasText = false)),
        )
    }

    @Test
    fun `reposts are duplicates and edits are changes`() {
        val filter = DuplicateFilter()
        assertEquals(Result.NEW, filter.check("a", 1, 0))
        assertEquals(Result.DUPLICATE, filter.check("a", 1, 60_000))
        assertEquals(Result.CHANGED, filter.check("a", 2, 61_000))
    }

    @Test
    fun `the same message under two ids counts once, for a moment`() {
        val filter = DuplicateFilter()
        assertEquals(Result.NEW, filter.check("a", 1, 0))
        assertEquals(Result.DUPLICATE, filter.check("b", 1, 500))
        assertEquals(Result.NEW, filter.check("c", 1, 10_000))
    }

    @Test
    fun `a removed notification can come back`() {
        val filter = DuplicateFilter()
        filter.check("a", 1, 0)
        filter.forget("a")
        assertEquals(Result.NEW, filter.check("a", 1, 10_000))
    }
}
