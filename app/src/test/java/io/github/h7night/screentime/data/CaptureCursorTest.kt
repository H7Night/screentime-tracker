package io.github.h7night.screentime.data

import org.junit.Assert.assertEquals
import org.junit.Test

class CaptureCursorTest {
    @Test fun manualCaptureCannotSkipOfflineGap() {
        assertEquals(100L, CaptureCursor.advance(100, CaptureRange(300, 400), true, false))
    }
    @Test fun incompleteAutomaticCaptureCannotAdvance() {
        assertEquals(100L, CaptureCursor.advance(100, CaptureRange(90, 200), false, true))
    }
    @Test fun automaticCaptureAdvancesOnlyContinuousCoverage() {
        assertEquals(200L, CaptureCursor.advance(100, CaptureRange(90, 200), true, true))
        assertEquals(100L, CaptureCursor.advance(100, CaptureRange(150, 200), true, true))
        assertEquals(200L, CaptureCursor.advance(0, CaptureRange(90, 200), true, true))
    }
}
