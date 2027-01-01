package com.pill.island.media

import android.media.session.PlaybackState
import org.junit.Assert.assertEquals
import org.junit.Test

class PhaseTest {
    @Test
    fun `loading and skipping count as playing`() {
        listOf(
            PlaybackState.STATE_PLAYING,
            PlaybackState.STATE_BUFFERING,
            PlaybackState.STATE_SKIPPING_TO_NEXT,
        ).forEach { assertEquals(Phase.PLAYING, phaseOf(it)) }
    }

    @Test
    fun `missing and unknown states count as stopped`() {
        assertEquals(Phase.PAUSED, phaseOf(PlaybackState.STATE_PAUSED))
        listOf(null, PlaybackState.STATE_NONE, PlaybackState.STATE_STOPPED, PlaybackState.STATE_ERROR)
            .forEach { assertEquals(Phase.STOPPED, phaseOf(it)) }
    }
}
