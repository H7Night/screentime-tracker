package io.github.h7night.screentime.data

import org.junit.Assert.*
import org.junit.Test

class PrivilegedSourcesTest {
    @Test fun shellCanCollectDumpsys() {
        assertEquals(listOf("/system/bin/dumpsys", "usagestats"), PrivilegedSources.command("dumpsys-usagestats.txt", 0, 2000))
    }
    @Test fun rootSnapshotUsesRequestedAndroidUser() {
        assertEquals(listOf("/system/bin/tar", "-cf", "-", "-C", "/", "data/system/usagestats", "data/system_ce/10/usagestats"), PrivilegedSources.command("root-usagestats.tar", 10, 0))
    }
    @Test fun shellCannotClaimRootSnapshot() {
        assertThrows(IllegalStateException::class.java) { PrivilegedSources.command("root-usagestats.tar", 0, 2000) }
    }
    @Test fun rejectsUnknownSourcesAndInvalidUsers() {
        assertThrows(IllegalArgumentException::class.java) { PrivilegedSources.command("sh -c id", 0, 0) }
        assertThrows(IllegalArgumentException::class.java) { PrivilegedSources.command("dumpsys-usagestats.txt", -1, 0) }
        assertThrows(IllegalStateException::class.java) { PrivilegedSources.command("dumpsys-usagestats.txt", 0, 10000) }
    }
}
