package io.github.h7night.screentime.data

import android.os.ParcelFileDescriptor
import android.os.Process
import androidx.annotation.Keep
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlin.concurrent.thread

/** Only fixed collection commands are exposed; file data travels through a caller-owned FD. */
@Keep
class ShizukuCaptureService : IPrivilegedCapture.Stub() {
    override fun destroy() { kotlin.system.exitProcess(0) }

    override fun capture(source: String, androidUser: Int, output: ParcelFileDescriptor): String {
        return try {
            ParcelFileDescriptor.AutoCloseOutputStream(output).use { target ->
                val process = ProcessBuilder(PrivilegedSources.command(source, androidUser, Process.myUid())).start()
                val failure = AtomicReference<Throwable?>()
                val errors = StringBuilder()
                val stdout = thread(name = "capture-output", isDaemon = true) {
                    try { process.inputStream.use { it.copyTo(target) } }
                    catch (e: Exception) { failure.set(e) }
                }
                val stderr = thread(name = "capture-errors", isDaemon = true) {
                    try {
                        process.errorStream.bufferedReader().use { reader ->
                            val buffer = CharArray(1024)
                            while (true) {
                                val count = reader.read(buffer)
                                if (count < 0) break
                                if (errors.length < 2048) errors.append(buffer, 0, minOf(count, 2048 - errors.length))
                            }
                        }
                    } catch (e: Exception) { failure.compareAndSet(null, e) }
                }
                try {
                    check(process.waitFor(60, TimeUnit.SECONDS)) { "Shizuku capture timed out" }
                    stdout.join(5000); stderr.join(5000)
                    check(!stdout.isAlive && !stderr.isAlive) { "Shizuku output timed out" }
                    failure.get()?.let { throw IllegalStateException("Shizuku output failed", it) }
                    check(process.exitValue() == 0) { "Shizuku command failed (${process.exitValue()}): $errors" }
                    target.flush()
                } finally {
                    process.destroyForcibly()
                    process.inputStream.close(); process.errorStream.close(); process.outputStream.close()
                    stdout.join(1000); stderr.join(1000)
                }
            }
            ""
        } catch (e: Exception) { e.message ?: e.javaClass.simpleName }
    }
}
