package dev.engineeringlab.devicehealth.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DeviceHealthAuditStoreTest {
    @TempDir
    Path tempDir;

    @Test
    void persistsOnlyMatchedEventsAndDeduplicatesAcrossRestarts() throws Exception {
        var event = new SystemLogHealthProvider.MatchedEvent("STORAGE_ERROR", "I/O error on mmcblk0");
        var firstStore = store(tempDir, 5 * 1024 * 1024);

        assertEquals(1, firstStore.append("android-logcat", List.of(event)));
        assertEquals(0, firstStore.append("android-logcat", List.of(event)));
        assertEquals(0, store(tempDir, 5 * 1024 * 1024).append("android-logcat", List.of(event)));

        String archive = Files.readString(firstAuditFile());
        assertTrue(archive.contains("\"source\":\"android-logcat\""));
        assertTrue(archive.contains("\"category\":\"STORAGE_ERROR\""));
        assertTrue(archive.contains("\"line\":\"I/O error on mmcblk0\""));
        assertTrue(archive.contains("\"recordedAt\""));
    }

    @Test
    void rotatesAndEvictsOldSegmentsToRespectConfiguredSize() throws Exception {
        var store = store(tempDir, 1024);
        var events = java.util.stream.IntStream.range(0, 5)
                .mapToObj(index -> new SystemLogHealthProvider.MatchedEvent(
                        "APP_FAILURE", "failure-" + index + " " + "x".repeat(900)))
                .toList();

        assertEquals(5, store.append("termux-app", events));

        try (var files = Files.list(tempDir)) {
            List<Path> archiveFiles = files.toList();
            long totalBytes = 0;
            for (Path file : archiveFiles) totalBytes += Files.size(file);
            assertTrue(totalBytes <= 1024);
            assertTrue(archiveFiles.size() <= 1);
        }
    }

    @Test
    void removesSegmentsPastRetentionWindow() throws Exception {
        String oldDate = LocalDate.now().minusDays(31).format(DateTimeFormatter.ISO_LOCAL_DATE);
        Path expired = tempDir.resolve("device-health-events-" + oldDate + "-001.jsonl");
        Files.writeString(expired, "{}\n");
        var store = store(tempDir, 5 * 1024 * 1024);

        store.append("android-logcat", List.of(
                new SystemLogHealthProvider.MatchedEvent("KERNEL_CRITICAL", "watchdog: BUG")));

        assertTrue(Files.notExists(expired));
    }

    private DeviceHealthAuditStore store(Path directory, long sizeLimit) {
        return new DeviceHealthAuditStore(directory.toString(), sizeLimit, 30,
                new ObjectMapper().findAndRegisterModules());
    }

    private Path firstAuditFile() throws Exception {
        try (var files = Files.list(tempDir)) {
            return files.findFirst().orElseThrow();
        }
    }
}
