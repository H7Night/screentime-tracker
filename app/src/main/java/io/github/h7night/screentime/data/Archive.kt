package io.github.h7night.screentime.data

import org.json.JSONObject
import org.json.JSONArray
import java.io.File
import java.io.OutputStream
import java.security.MessageDigest
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

data class CaptureRange(val startMs: Long, val endMs: Long) {
    init { require(startMs >= 0 && endMs > startMs) { "Invalid capture range" } }
}

object Archive {
    fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) { val n = input.read(buffer); if (n < 0) break; digest.update(buffer, 0, n) }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    fun commit(temp: File, destination: File, metadata: JSONObject): File {
        require(!destination.exists()) { "Batch already exists" }
        require(temp.isDirectory)
        val files = JSONArray()
        temp.listFiles()!!.sortedBy { it.name }.forEach { file ->
            require(file.isFile && file.name != "manifest.json")
            java.io.RandomAccessFile(file, "rw").use { it.fd.sync() }
            files.put(JSONObject().put("path", file.name).put("bytes", file.length()).put("sha256", sha256(file)))
        }
        metadata.put("files", files)
        temp.resolve("manifest.json").outputStream().use { it.write(metadata.toString(2).toByteArray(Charsets.UTF_8)); it.fd.sync() }
        destination.parentFile!!.mkdirs()
        Files.move(temp.toPath(), destination.toPath(), StandardCopyOption.ATOMIC_MOVE)
        return destination
    }

    fun verify(directory: File): JSONObject {
        val manifest = JSONObject(directory.resolve("manifest.json").readText())
        val files = manifest.getJSONArray("files")
        val names = mutableSetOf("manifest.json")
        for (i in 0 until files.length()) {
            val entry = files.getJSONObject(i)
            val name = entry.getString("path")
            require(name.isNotEmpty() && name != "." && name != ".." && '/' !in name && '\\' !in name && names.add(name)) { "Invalid archive path" }
            val file = directory.resolve(name)
            require(file.isFile && file.canonicalFile.parentFile == directory.canonicalFile) { "Missing file: $name" }
            require(file.length() == entry.getLong("bytes") && sha256(file) == entry.getString("sha256")) { "Corrupt file: $name" }
        }
        require(directory.listFiles()!!.map { it.name }.toSet() == names) { "Unlisted archive files" }
        return manifest
    }

    fun zip(directory: File, output: OutputStream) {
        verify(directory)
        ZipOutputStream(output).use { zip ->
            directory.listFiles()!!.sortedBy { it.name }.forEach { file ->
                zip.putNextEntry(ZipEntry(file.name)); file.inputStream().use { it.copyTo(zip) }; zip.closeEntry()
            }
        }
    }
}
