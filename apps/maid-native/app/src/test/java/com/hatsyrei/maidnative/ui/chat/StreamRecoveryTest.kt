package com.hatsyrei.maidnative.ui.chat

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamRecoveryTest {

    @Test
    fun `a request that failed before acceptance can be retried unchanged`() {
        // Pre-accept failures are handled by the normal retry path, not this resume predicate.
        assertFalse(canResumeAcceptedStream(false, hasPartialText = true, hasPartialToolCalls = false))
    }

    @Test
    fun `accepted text-only partial response can be resumed`() {
        assertTrue(canResumeAcceptedStream(true, hasPartialText = true, hasPartialToolCalls = false))
    }

    @Test
    fun `an accepted stream with no text is not resumed as a prefix`() {
        assertFalse(canResumeAcceptedStream(true, hasPartialText = false, hasPartialToolCalls = false))
    }

    @Test
    fun `a stream with partial tool calls is never replayed`() {
        assertFalse(canResumeAcceptedStream(true, hasPartialText = true, hasPartialToolCalls = true))
    }
}
