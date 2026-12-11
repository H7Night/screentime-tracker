package io.github.h7night.screentime.data

import org.junit.Assert.*
import org.junit.Test

class CaptureOutcomeTest {
    @Test fun ordinaryCaptureDoesNotRequireEnhancedFiles() {
        assertEquals("complete", CaptureOutcome.collection(emptySet()))
        assertEquals("disabled", CaptureOutcome.backup("none", emptySet()))
    }
    @Test fun enhancedFailureDoesNotInvalidateOrdinaryCapture() {
        val errors = setOf("root-usagestats.tar", "dumpsys-usagestats.txt")
        assertEquals("complete", CaptureOutcome.collection(errors))
        assertEquals("incomplete", CaptureOutcome.backup("shizuku", errors))
    }
    @Test fun usageFailureStillInvalidatesCollection() {
        assertEquals("incomplete", CaptureOutcome.collection(setOf("usage-events.jsonl")))
        assertEquals("complete", CaptureOutcome.backup("root", setOf("usage-events.jsonl")))
    }
    @Test fun packageMappingFailureIsNotHiddenBySuccessfulBackup() {
        assertEquals("incomplete", CaptureOutcome.collection(setOf("packages.json")))
    }
}
