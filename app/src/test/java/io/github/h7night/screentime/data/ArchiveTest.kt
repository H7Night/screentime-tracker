package io.github.h7night.screentime.data

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.file.Files
import java.util.zip.ZipInputStream

class ArchiveTest {
    @Test fun rejectsEmptyAndNegativeRange() {
        assertThrows(IllegalArgumentException::class.java) { CaptureRange(1, 1) }
        assertThrows(IllegalArgumentException::class.java) { CaptureRange(-1, 1) }
    }
    @Test fun rejectsTraversalInManifest() {
        val parent = Files.createTempDirectory("capture").toFile()
        try {
            parent.resolve("manifest.json").writeText("""{"files":[{"path":"../escape","bytes":0,"sha256":""}]}""")
            assertThrows(IllegalArgumentException::class.java) { Archive.verify(parent) }
        } finally { parent.deleteRecursively() }
    }
    @Test fun rejectsReversedRange() {
        assertThrows(IllegalArgumentException::class.java) { CaptureRange(2, 1) }
    }
    @Test fun detectsCorruptionBeforeExport() {
        val parent = Files.createTempDirectory("capture").toFile()
        try {
            val temp = parent.resolve("temp").apply { mkdir() }
            temp.resolve("events.jsonl").writeText("original")
            val result = Archive.commit(temp, parent.resolve("batch"), JSONObject())
            result.resolve("events.jsonl").writeText("corrupt")
            assertThrows(IllegalArgumentException::class.java) { Archive.zip(result, ByteArrayOutputStream()) }
        } finally { parent.deleteRecursively() }
    }
    @Test fun zipContainsVerifiedManifestAndPayload() {
        val parent = Files.createTempDirectory("capture").toFile()
        try {
            val temp = parent.resolve("temp").apply { mkdir() }
            temp.resolve("events.jsonl").writeText("hello")
            val result = Archive.commit(temp, parent.resolve("batch"), JSONObject())
            val bytes = ByteArrayOutputStream()
            Archive.zip(result, bytes)
            val names = mutableListOf<String>()
            ZipInputStream(bytes.toByteArray().inputStream()).use { zip ->
                while (true) { names += (zip.nextEntry ?: break).name }
            }
            assertEquals(setOf("manifest.json", "events.jsonl"), names.toSet())
            assertThrows(IllegalArgumentException::class.java) {
                Archive.commit(parent.resolve("other").apply { mkdir() }, result, JSONObject())
            }
            result.resolve("events.jsonl").delete()
            assertThrows(IllegalArgumentException::class.java) { Archive.verify(result) }
        } finally { parent.deleteRecursively() }
    }
}
