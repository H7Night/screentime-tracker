package io.github.h7night.screentime

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.h7night.screentime.data.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import rikka.shizuku.Shizuku
import java.io.File

@RunWith(AndroidJUnit4::class)
class ShizukuCaptureTest {
    private suspend fun awaitBinder() = withTimeout(10_000) {
        while (!Shizuku.pingBinder()) delay(100)
        // Binder delivery and application attachment complete asynchronously.
        delay(300)
    }

    @Test fun unauthorizedBackupDoesNotInvalidateStandardCapture() = runBlocking {
        awaitBinder()
        assumeTrue("Run this case before granting Shizuku", ShizukuAccess.status() in setOf(ShizukuStatus.UNAUTHORIZED, ShizukuStatus.DENIED))
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val collector = Collector(context)
        val previousMode = collector.settings.privilegeMode
        val cursor = collector.settings.cursor
        try {
            collector.settings.privilegeMode = "shizuku"
            val now = System.currentTimeMillis()
            collector.settings.cursor = now - 30_000
            val batch = collector.capture(CaptureRange(now - 60_000, now), automatic = true)
            assertEquals("complete", batch.status)
            val manifest = Archive.verify(File(batch.path))
            assertEquals("incomplete", manifest.getString("enhanced_backup_status"))
            assertEquals("shizuku", manifest.getString("privilege_backend"))
            val errors = manifest.getJSONObject("source_errors")
            assertTrue(errors.has("root-usagestats.tar"))
            assertTrue(errors.has("dumpsys-usagestats.txt"))
            assertFalse(errors.has("usage-events.jsonl"))
            assertEquals(now, collector.settings.cursor)
        } finally { collector.settings.privilegeMode = previousMode; collector.settings.cursor = cursor }
    }

    @Test fun authorizedCaptureUsesShizukuAndExportsVerifiedEvidence() = runBlocking {
        awaitBinder()
        val status = ShizukuAccess.status()
        assumeTrue("Start and authorize Shizuku before running", status in setOf(ShizukuStatus.ROOT, ShizukuStatus.SHELL))
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val collector = Collector(context)
        val previousMode = collector.settings.privilegeMode
        val cursor = collector.settings.cursor
        try {
            collector.settings.privilegeMode = "shizuku"
            assertEquals("shizuku", DeviceSettings(context).privilegeMode)
            val now = System.currentTimeMillis()
            val batch = collector.capture(CaptureRange(now - 86_400_000, now))
            val manifest = Archive.verify(File(batch.path))
            assertEquals("shizuku", manifest.getString("privilege_backend"))
            assertFalse(batch.error, manifest.getJSONObject("source_errors").has("dumpsys-usagestats.txt"))
            assertTrue(File(batch.path, "dumpsys-usagestats.txt").length() > 0)
            if (status == ShizukuStatus.ROOT) {
                assertEquals(batch.error, "complete", batch.status)
                assertEquals("complete", manifest.getString("enhanced_backup_status"))
                assertTrue(File(batch.path, "root-usagestats.tar").length() > 0)
                assertEquals(5, manifest.getJSONArray("files").length())
            } else {
                assertEquals("complete", batch.status)
                assertEquals("incomplete", manifest.getString("enhanced_backup_status"))
                assertTrue(manifest.getJSONObject("source_errors").has("root-usagestats.tar"))
            }
            assertEquals(cursor, collector.settings.cursor)
            context.getExternalFilesDir(null)!!.resolve("shizuku-acceptance.zip").outputStream().use { collector.export(batch.id, it) }
            val repeat = collector.capture(CaptureRange(now - 60_000, now))
            assertNotEquals(batch.id, repeat.id)
            assertEquals(repeat.error, batch.status, repeat.status)
            assertFalse(repeat.error, Archive.verify(File(repeat.path)).getJSONObject("source_errors").has("dumpsys-usagestats.txt"))
        } finally { collector.settings.privilegeMode = previousMode }
    }
}
