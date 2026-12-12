package io.github.h7night.screentime

import io.github.h7night.screentime.data.webDavBatchPath
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

class WebDavPathTest {
    @Test fun usesCaptureDateInDeviceTimezone() {
        val manifest = JSONObject()
            .put("platform", "android").put("device_id", "phone").put("batch_id", "batch")
            .put("capture_started", "2026-12-10T16:05:00Z").put("timezone", "Asia/Shanghai")
        assertEquals("/raw/android/phone/2026/12/11/batch", webDavBatchPath(manifest))
    }
}
