package io.github.h7night.screentime.data

object CaptureCursor {
    fun advance(current: Long, range: CaptureRange, complete: Boolean, automatic: Boolean): Long =
        if (complete && automatic && (current == 0L || range.startMs <= current)) maxOf(current, range.endMs) else current
}
