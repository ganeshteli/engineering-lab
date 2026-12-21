package dev.engineeringlab.devicehealth.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.StringReader;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SystemLogHealthProviderTest {
    @TempDir
    Path tempDir;

    @Test
    void dashboardSnapshotDoesNotStartALogScan() {
        Path archiveDirectory = tempDir.resolve("device-health-audit");
        var auditStore = new DeviceHealthAuditStore(archiveDirectory.toString(), 1024, 30,
                new ObjectMapper().findAndRegisterModules());
        var provider = new SystemLogHealthProvider(auditStore);

        assertFalse(provider.snapshot().scanComplete());
        assertFalse(java.nio.file.Files.exists(archiveDirectory));
    }

    @Test
    void countsStorageAndFatalSignalsButIgnoresBlockedDmesgProbe() throws Exception {
        var counts = SystemLogHealthProvider.countSystemLogLines(new StringReader("""
                E/kernel: I/O error, dev mmcblk0
                E/AndroidRuntime: FATAL EXCEPTION: main
                F/libc: Fatal signal 31 (SIGSYS), code 1 (SYS_SECCOMP), pid 12185 (dmesg)
                E/kernel: watchdog: BUG: soft lockup
                """));

        assertEquals(1, counts.storageErrors());
        assertEquals(1, counts.fatalEvents());
        assertEquals(1, counts.criticalKernelEvents());
        assertEquals(3, counts.events().size());
        assertEquals("STORAGE_ERROR", counts.events().get(0).category());
        assertEquals("E/kernel: I/O error, dev mmcblk0", counts.events().get(0).line());
    }

    @Test
    void countsOnlyHighConfidenceAppFailures() throws Exception {
        var counts = SystemLogHealthProvider.countAppLogLines(new StringReader("""
                INFO Started EngineeringLabApplication
                java.lang.OutOfMemoryError: Java heap space
                ERROR No space left on device
                """));

        assertEquals(2, counts.appFailures());
        assertEquals(2, counts.events().size());
        assertEquals("APP_FAILURE", counts.events().get(0).category());
    }

    @Test
    void capsArchivedMatchesAndReportsOmittedEvents() throws Exception {
        String repeatedFailures = "FATAL EXCEPTION: main\n".repeat(101);

        var counts = SystemLogHealthProvider.countSystemLogLines(new StringReader(repeatedFailures));

        assertEquals(101, counts.fatalEvents());
        assertEquals(100, counts.events().size());
        assertEquals(1, counts.omittedEvents());
    }
}
