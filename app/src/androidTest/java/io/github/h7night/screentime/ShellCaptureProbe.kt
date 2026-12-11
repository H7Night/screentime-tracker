package io.github.h7night.screentime

import android.os.ParcelFileDescriptor
import android.os.Process
import io.github.h7night.screentime.data.ShizukuCaptureService
import java.io.File

/** Run with app_process as ADB shell to verify real OS permissions without restarting Shizuku. */
object ShellCaptureProbe {
    @JvmStatic fun main(args: Array<String>) {
        check(Process.myUid() == 2000) { "This probe must run as ADB shell" }
        val directory = File("/data/local/tmp/screentime-shell-probe-${Process.myPid()}")
        check(directory.mkdir())
        val dump = directory.resolve("dumpsys.txt")
        val snapshot = directory.resolve("snapshot.tar")
        fun output(file: File) = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_CREATE or ParcelFileDescriptor.MODE_TRUNCATE or ParcelFileDescriptor.MODE_WRITE_ONLY)
        try {
            val service = ShizukuCaptureService()
            val dumpError = service.capture("dumpsys-usagestats.txt", 0, output(dump))
            check(dumpError.isEmpty()) { dumpError }
            check(dump.length() > 0 && !dump.useLines { it.take(5).any { line -> line.contains("Permission Denial") } }) { "Shell dumpsys was denied" }
            val rootError = service.capture("root-usagestats.tar", 0, output(snapshot))
            check(rootError.contains("Root is required")) { "Shell snapshot must be rejected: $rootError" }
            check(snapshot.length() == 0L)
            println("Shell UID 2000: dumpsys captured, Root snapshot rejected, no Root fallback")
        } finally {
            dump.delete(); snapshot.delete(); directory.delete()
        }
    }
}
