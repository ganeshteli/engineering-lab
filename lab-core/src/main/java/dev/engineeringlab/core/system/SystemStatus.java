package dev.engineeringlab.core.system;

import java.time.Duration;
import java.util.concurrent.TimeUnit;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class SystemStatus {
    private final long startedAtNanos = System.nanoTime();
    private final java.nio.file.Path storageRoot;

    public SystemStatus(@Value("${lab.system.storage-root:./sample-media}") String storageRoot) {
        this.storageRoot = java.nio.file.Path.of(storageRoot).toAbsolutePath().normalize();
    }

    public Snapshot snapshot() {
        Runtime runtime = Runtime.getRuntime();
        long used = runtime.totalMemory() - runtime.freeMemory();
        long max = runtime.maxMemory();
        long free = -1;
        long total = -1;
        try {
            var store = java.nio.file.Files.getFileStore(storageRoot);
            free = store.getUsableSpace();
            total = store.getTotalSpace();
        } catch (Exception ignored) {
            // Report unavailable storage metrics without breaking the health page.
        }
        return new Snapshot(used, max, runtime.availableProcessors(),
                Duration.ofNanos(System.nanoTime() - startedAtNanos).toSeconds(),
                free, total, storageRoot.toString());
    }

    public record Snapshot(long heapUsedBytes, long heapMaxBytes, int processors,
                           long uptimeSeconds, long diskFreeBytes, long diskTotalBytes,
                           String storageRoot) {
        public String uptimeText() {
            long hours = TimeUnit.SECONDS.toHours(uptimeSeconds);
            long minutes = TimeUnit.SECONDS.toMinutes(uptimeSeconds) % 60;
            long seconds = uptimeSeconds % 60;
            return hours + "h " + minutes + "m " + seconds + "s";
        }
    }
}
