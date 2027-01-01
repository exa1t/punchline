package com.pill.island.island

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class IslandStateManagerTest {
    private fun item(key: String, kind: IslandKind = IslandKind.NOTIFICATION) =
        IslandItem(key = key, packageName = "app", kind = kind)

    private fun TestScope.manager() = IslandStateManager(backgroundScope)

    private fun IslandStateManager.key() = (state.value as? IslandState.Active)?.item?.key
    private fun IslandStateManager.expanded() =
        (state.value as? IslandState.Active)?.expanded == true

    private fun TestScope.pass(millis: Long) {
        advanceTimeBy(millis)
        runCurrent()
    }

    @Test
    fun `notification collapses after the timeout`() = runTest {
        val manager = manager()
        manager.post(item("a"))
        pass(4_900)
        assertEquals("a", manager.key())
        pass(200)
        assertEquals(IslandState.Idle, manager.state.value)
    }

    @Test
    fun `a newer notification restarts the timeout`() = runTest {
        val manager = manager()
        manager.post(item("a"))
        pass(4_000)
        manager.post(item("b"))
        pass(4_000)
        assertEquals("b", manager.key())
        pass(1_100)
        assertEquals(null, manager.key())
    }

    @Test
    fun `priority is call then notification then timer`() = runTest {
        val manager = manager()
        manager.post(item("timer", IslandKind.TIMER))
        assertEquals("timer", manager.key())
        manager.post(item("note"))
        assertEquals("note", manager.key())
        manager.post(item("call", IslandKind.CALL))
        assertEquals("call", manager.key())
        manager.post(item("late"))
        assertEquals("call", manager.key())
        manager.remove("call")
        assertEquals("timer", manager.key())
    }

    @Test
    fun `expanded notification stays open and a new one waits`() = runTest {
        val manager = manager()
        manager.post(item("a"))
        manager.expand()
        manager.post(item("b"))
        pass(60_000)
        assertEquals("a", manager.key())
        assertTrue(manager.expanded())
        manager.collapse()
        assertEquals("b", manager.key())
        assertFalse(manager.expanded())
        pass(5_100)
        assertEquals(null, manager.key())
    }

    @Test
    fun `a notification waiting behind an expanded timer is shown afterwards`() = runTest {
        val manager = manager()
        manager.post(item("timer", IslandKind.TIMER))
        manager.expand()
        manager.post(item("a"))
        assertEquals("timer", manager.key())
        manager.collapse()
        assertEquals("a", manager.key())
        pass(5_100)
        assertEquals("timer", manager.key())
    }

    @Test
    fun `swiping a timer hides it until it ends`() = runTest {
        val manager = manager()
        manager.post(item("timer", IslandKind.TIMER))
        manager.expand()
        manager.dismiss()
        assertEquals("timer", manager.key())
        manager.dismiss()
        assertEquals(null, manager.key())
        manager.post(item("timer", IslandKind.TIMER))
        assertEquals(null, manager.key())
        manager.remove("timer")
        manager.post(item("timer", IslandKind.TIMER))
        assertEquals("timer", manager.key())
    }

    @Test
    fun `a dismissed call lets notifications through`() = runTest {
        val manager = manager()
        manager.post(item("call", IslandKind.CALL))
        manager.dismiss()
        manager.post(item("a"))
        manager.post(item("call", IslandKind.CALL))
        assertEquals("a", manager.key())
    }

    @Test
    fun `removing a notification closes it even when expanded`() = runTest {
        val manager = manager()
        manager.post(item("a"))
        manager.expand()
        manager.remove("a")
        assertEquals(IslandState.Idle, manager.state.value)
    }

    @Test
    fun `quiet updates never reopen a closed notification`() = runTest {
        val manager = manager()
        manager.post(item("a"))
        pass(3_000)
        manager.update(item("a"))
        pass(2_100)
        assertEquals(null, manager.key())
        manager.update(item("a"))
        assertEquals(null, manager.key())
    }

    @Test
    fun `nothing that arrives on the lock screen pops up later, but calls do`() = runTest {
        val manager = manager()
        manager.post(item("before"))
        manager.setCanShow(false)
        manager.post(item("during"))
        manager.post(item("call", IslandKind.CALL))
        manager.setCanShow(true)
        assertEquals("call", manager.key())
        manager.remove("call")
        assertEquals(null, manager.key())
    }

    private fun media(isMusic: Boolean) = IslandItem(
        key = "media",
        packageName = "app",
        kind = IslandKind.MEDIA,
        media = IslandMedia(null, playing = true, canSkipBack = true, canSkipForward = true, isMusic),
    )

    @Test
    fun `timer beats media and media beats charging`() = runTest {
        val manager = manager()
        manager.post(item("charging", IslandKind.CHARGING))
        assertEquals("charging", manager.key())
        manager.post(media(isMusic = true))
        assertEquals("media", manager.key())
        manager.post(item("timer", IslandKind.TIMER))
        assertEquals("timer", manager.key())
        manager.remove("timer")
        manager.remove("media")
        assertEquals("charging", manager.key())
    }

    @Test
    fun `landscape hides charging and videos but keeps music and timers`() = runTest {
        val manager = manager()
        manager.post(item("charging", IslandKind.CHARGING))
        manager.post(media(isMusic = false))
        manager.setLandscape(true)
        assertEquals(null, manager.key())
        manager.post(media(isMusic = true))
        assertEquals("media", manager.key())
        manager.post(item("timer", IslandKind.TIMER))
        assertEquals("timer", manager.key())
        manager.remove("timer")
        manager.remove("media")
        manager.setLandscape(false)
        assertEquals("charging", manager.key())
    }

    @Test
    fun `positioning shows the idle pill, except during a call`() = runTest {
        val manager = manager()
        manager.post(item("charging", IslandKind.CHARGING))
        manager.post(item("timer", IslandKind.TIMER))
        manager.setPositioning(true)
        assertEquals(null, manager.key())
        manager.post(item("call", IslandKind.CALL))
        assertEquals("call", manager.key())
        manager.remove("call")
        manager.setPositioning(false)
        assertEquals("timer", manager.key())
    }

    @Test
    fun `losing notification access keeps charging`() = runTest {
        val manager = manager()
        manager.post(item("charging", IslandKind.CHARGING))
        manager.post(media(isMusic = true))
        manager.post(item("call", IslandKind.CALL))
        manager.clearNotificationAccess()
        assertEquals("charging", manager.key())
    }

    @Test
    fun `swiped charging stays away until the phone is unplugged`() = runTest {
        val manager = manager()
        manager.post(item("charging", IslandKind.CHARGING))
        manager.dismiss()
        manager.post(item("charging", IslandKind.CHARGING))
        assertEquals(null, manager.key())
        manager.remove("charging")
        manager.post(item("charging", IslandKind.CHARGING))
        assertEquals("charging", manager.key())
    }

    @Test
    fun `a call that becomes a missed call notification stops being a call`() = runTest {
        val manager = manager()
        manager.post(item("x", IslandKind.CALL))
        manager.post(item("x"))
        pass(5_100)
        assertEquals(null, manager.key())
    }
}
