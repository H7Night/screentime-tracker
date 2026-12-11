package io.github.h7night.screentime

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.core.app.ActivityScenario
import io.github.h7night.screentime.data.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class CaptureTest {
    @Test fun standardCaptureNeedsNoPrivilegedBackend() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val collector = Collector(context)
        val previousMode = collector.settings.privilegeMode
        try {
            collector.settings.privilegeMode = "none"
            val now = System.currentTimeMillis()
            val batch = collector.capture(CaptureRange(now - 86_400_000, now))
            assertEquals(batch.error, "complete", batch.status)
            val manifest = Archive.verify(File(batch.path))
            assertEquals("disabled", manifest.getString("enhanced_backup_status"))
            assertEquals("none", manifest.getString("privilege_backend"))
            assertEquals(3, manifest.getJSONArray("files").length())
            assertFalse(File(batch.path, "root-usagestats.tar").exists())
            assertFalse(File(batch.path, "dumpsys-usagestats.txt").exists())
            context.getExternalFilesDir(null)!!.resolve("standard-acceptance.zip").outputStream().use { collector.export(batch.id, it) }
        } finally { collector.settings.privilegeMode = previousMode }
    }
    @Test fun localExportRemainsVerifiableWhenRootIsUnavailable() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val collector = Collector(context)
        val end = System.currentTimeMillis()
        val batch = collector.capture(CaptureRange(end - 86_400_000, end))
        assertTrue(batch.status == "complete" || batch.status == "incomplete")
        val metadata = Archive.verify(File(batch.path))
        assertFalse(metadata.getJSONObject("source_errors").has("usage-events.jsonl"))
        assertFalse(metadata.getJSONObject("source_errors").has("usage-stats.json"))
        val output = context.getExternalFilesDir(null)!!.resolve("local-export.zip")
        output.outputStream().use { collector.export(batch.id, it) }
        assertTrue(output.length() > 0)
    }

    @Test fun activitySurvivesRecreation() {
        ActivityScenario.launch(MainActivity::class.java).use { it.recreate() }
    }

    @Test fun missingUsagePermissionRetainsEvidenceWithoutAdvancingCursor() = runBlocking {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val collector = Collector(instrumentation.targetContext)
        val previous = collector.settings.cursor
        fun permission(mode: String) {
            instrumentation.uiAutomation.executeShellCommand("appops set io.github.h7night.screentime GET_USAGE_STATS $mode").use {
                java.io.FileInputStream(it.fileDescriptor).use { stream -> stream.readBytes() }
            }
        }
        permission("ignore")
        try {
            val now = System.currentTimeMillis()
            val batch = collector.capture(CaptureRange(now - 60_000, now), automatic = true)
            assertEquals("incomplete", batch.status)
            assertEquals(previous, collector.settings.cursor)
            assertTrue(Archive.verify(File(batch.path)).getJSONObject("source_errors").has("usage-events.jsonl"))
        } finally { permission("allow") }
    }

    @Test fun realCaptureProducesTwoImmutableVerifiedBatches() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val collector = Collector(context)
        collector.recover()
        val previousMode = collector.settings.privilegeMode
        collector.settings.privilegeMode = "root"
        try {
        assertTrue("Allow ScreenTime Tracker Root access in KernelSU", collector.requestRoot())
        val end = System.currentTimeMillis()
        val range = CaptureRange(end - 86_400_000, end)
        val first = collector.capture(range)
        val output = context.getExternalFilesDir(null)!!.resolve("acceptance.zip")
        output.outputStream().use { collector.export(first.id, it) }
        assertEquals(first.error, "complete", first.status)
        val second = collector.capture(range)
        assertEquals(second.error, "complete", second.status)
        assertNotEquals(first.id, second.id)
        val dir = File(first.path)
        val manifest = Archive.verify(dir)
        assertEquals(5, manifest.getJSONArray("files").length())
        assertTrue(dir.resolve("root-usagestats.tar").length() > 0)
        assertTrue(dir.resolve("usage-events.jsonl").length() > 0)
        output.outputStream().use { collector.export(first.id, it) }
        assertTrue(output.length() > 0)
        } finally { collector.settings.privilegeMode = previousMode }
    }
}
