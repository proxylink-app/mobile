package dev.proxylink.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SlideGestureTest {
    @Test fun progressIsClamped() {
        assertEquals(0f, SlideGesture.progress(-5f, 100f), 0.0001f)
        assertEquals(0.5f, SlideGesture.progress(50f, 100f), 0.0001f)
        assertEquals(1f, SlideGesture.progress(150f, 100f), 0.0001f)
    }

    @Test fun emptyTrackNeverConfirms() {
        assertEquals(0f, SlideGesture.progress(10f, 0f), 0.0001f)
        assertFalse(SlideGesture.isConfirmed(SlideGesture.progress(10f, 0f)))
    }

    @Test fun confirmsAtAboutNinetyPercent() {
        assertFalse(SlideGesture.isConfirmed(0.89f))
        assertTrue(SlideGesture.isConfirmed(0.9f))
        assertTrue(SlideGesture.isConfirmed(1f))
    }

    @Test fun labelFadesOut() {
        assertEquals(1f, SlideGesture.labelAlpha(0f), 0.0001f)
        assertEquals(0.5f, SlideGesture.labelAlpha(0.45f), 0.0001f)
        assertEquals(0f, SlideGesture.labelAlpha(0.9f), 0.0001f)
        assertEquals(0f, SlideGesture.labelAlpha(1f), 0.0001f)
    }
}
