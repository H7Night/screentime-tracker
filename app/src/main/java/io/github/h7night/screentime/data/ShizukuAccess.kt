package io.github.h7night.screentime.data

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import android.os.ParcelFileDescriptor
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import rikka.shizuku.Shizuku
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

enum class ShizukuStatus { UNAVAILABLE, UNAUTHORIZED, DENIED, ROOT, SHELL }

object ShizukuAccess {
    const val PERMISSION_REQUEST = 417

    fun status(): ShizukuStatus = try {
        when {
            !Shizuku.pingBinder() || Shizuku.isPreV11() -> ShizukuStatus.UNAVAILABLE
            Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED ->
                if (Shizuku.shouldShowRequestPermissionRationale()) ShizukuStatus.DENIED else ShizukuStatus.UNAUTHORIZED
            Shizuku.getUid() == 0 -> ShizukuStatus.ROOT
            else -> ShizukuStatus.SHELL
        }
    } catch (_: Exception) { ShizukuStatus.UNAVAILABLE }

    suspend fun writeSource(context: Context, source: String, androidUser: Int, file: File) {
        check(status() in setOf(ShizukuStatus.ROOT, ShizukuStatus.SHELL)) { "Shizuku is stopped or permission is missing" }
        // Validate capability before binding or creating a misleading empty snapshot.
        PrivilegedSources.command(source, androidUser, Shizuku.getUid())
        val args = Shizuku.UserServiceArgs(ComponentName(context, ShizukuCaptureService::class.java))
            .daemon(false).processNameSuffix("shizuku_capture").version(1)
        var connection: ServiceConnection? = null
        try {
            val service = withContext(Dispatchers.Main.immediate) { withTimeout(15_000) {
                suspendCancellableCoroutine<IPrivilegedCapture> { continuation ->
                    val listener = object : ServiceConnection {
                        override fun onServiceConnected(name: ComponentName, binder: IBinder) {
                            if (continuation.isActive) continuation.resume(IPrivilegedCapture.Stub.asInterface(binder))
                        }
                        override fun onServiceDisconnected(name: ComponentName) {
                            if (continuation.isActive) continuation.resumeWithException(IllegalStateException("Shizuku disconnected"))
                        }
                    }
                    connection = listener
                    try { Shizuku.bindUserService(args, listener) }
                    catch (e: Exception) { if (continuation.isActive) continuation.resumeWithException(e) }
                }
            } }
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_CREATE or ParcelFileDescriptor.MODE_TRUNCATE or ParcelFileDescriptor.MODE_WRITE_ONLY).use {
                val error = service.capture(source, androidUser, it)
                check(error.isEmpty()) { error }
            }
        } finally {
            withContext(NonCancellable + Dispatchers.Main.immediate) {
                connection?.let {
                    // remove=true alone leaves the SDK callback registry alive until Binder death.
                    // Detach it first so a delayed death cannot disconnect the next capture.
                    runCatching { Shizuku.unbindUserService(args, it, false) }
                    runCatching { Shizuku.unbindUserService(args, null, true) }
                }
            }
        }
    }
}
