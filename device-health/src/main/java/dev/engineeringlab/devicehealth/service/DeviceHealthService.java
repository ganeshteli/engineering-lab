package dev.engineeringlab.devicehealth.service;

import dev.engineeringlab.devicehealth.config.DeviceHealthAlertProperties;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class DeviceHealthService {
    private static final Logger logger = LoggerFactory.getLogger(DeviceHealthService.class);
    private final long startedAtNanos = System.nanoTime();
    private final Path storageRoot;
    private final BatteryStatusProvider batteryStatusProvider;
    private final SystemLogHealthProvider systemLogHealthProvider;
    private final DeviceHealthAlertProperties alertProperties;

    public DeviceHealthService(@Value("${lab.system.storage-root:./sample-media}") String storageRoot,
                               BatteryStatusProvider batteryStatusProvider,
                               SystemLogHealthProvider systemLogHealthProvider,
                               DeviceHealthAlertProperties alertProperties) {
        this.storageRoot = Path.of(storageRoot).toAbsolutePath().normalize();
        this.batteryStatusProvider = batteryStatusProvider;
        this.systemLogHealthProvider = systemLogHealthProvider;
        this.alertProperties = alertProperties;
    }

    public Snapshot snapshot() {
        Runtime runtime = Runtime.getRuntime();
        long used = runtime.totalMemory() - runtime.freeMemory();
        long free = -1;
        long total = -1;
        try {
            var store = Files.getFileStore(storageRoot);
            free = store.getUsableSpace();
            total = store.getTotalSpace();
        } catch (java.io.IOException exception) {
            logger.warn("Storage metrics unavailable for configured root {}: {}",
                    storageRoot, exception.getMessage());
        }
        MemorySnapshot memory = memorySnapshot();
        BatteryStatusProvider.BatterySnapshot battery = batteryStatusProvider.snapshot();
        SystemLogHealthProvider.LogSnapshot logs = systemLogHealthProvider.snapshot();
        return new Snapshot(used, runtime.maxMemory(), runtime.availableProcessors(),
                Duration.ofNanos(System.nanoTime() - startedAtNanos).toSeconds(),
                free, total, storageRoot.toString(), memory.availableBytes(), memory.totalBytes(),
                highAlert(percent(used, runtime.maxMemory()),
                        alertProperties.jvmHeapWarningPercent(), alertProperties.jvmHeapCriticalPercent()),
                lowAlert(percent(memory.availableBytes(), memory.totalBytes()),
                        alertProperties.ramAvailableWarningPercent(), alertProperties.ramAvailableCriticalPercent()),
                lowAlert(percent(free, total),
                        alertProperties.storageFreeWarningPercent(), alertProperties.storageFreeCriticalPercent()),
                lowAlert(validBatteryPercentage(battery),
                        alertProperties.batteryLevelWarningPercent(), alertProperties.batteryLevelCriticalPercent()),
                highAlert(battery.temperatureCelsius(),
                        alertProperties.batteryTemperatureWarningCelsius(),
                        alertProperties.batteryTemperatureCriticalCelsius()),
                batteryHealthAlert(battery),
                logAlert(logs),
                logs,
                battery);
    }

    static AlertLevel highAlert(Double value, double warning, double critical) {
        if (value == null) return AlertLevel.NORMAL;
        if (value >= critical) return AlertLevel.CRITICAL;
        if (value >= warning) return AlertLevel.WARNING;
        return AlertLevel.NORMAL;
    }

    static AlertLevel lowAlert(Double value, double warning, double critical) {
        if (value == null) return AlertLevel.NORMAL;
        if (value <= critical) return AlertLevel.CRITICAL;
        if (value <= warning) return AlertLevel.WARNING;
        return AlertLevel.NORMAL;
    }

    private static Double percent(long value, long total) {
        return value >= 0 && total > 0 ? 100.0 * value / total : null;
    }

    private static Double validBatteryPercentage(BatteryStatusProvider.BatterySnapshot battery) {
        Integer percentage = battery.percentage();
        return battery.available() && percentage != null && percentage >= 0 && percentage <= 100
                ? percentage.doubleValue() : null;
    }

    private static AlertLevel batteryHealthAlert(BatteryStatusProvider.BatterySnapshot battery) {
        if (!battery.available() || battery.health().equalsIgnoreCase("GOOD")
                || battery.health().equalsIgnoreCase("UNKNOWN")) {
            return AlertLevel.NORMAL;
        }
        return AlertLevel.CRITICAL;
    }

    static AlertLevel logAlert(SystemLogHealthProvider.LogSnapshot logs) {
        if (logs.systemLogsAvailable() && logs.criticalKernelEvents() > 0) return AlertLevel.CRITICAL;
        if ((logs.systemLogsAvailable()
                && (logs.storageErrors() > 0 || logs.fatalEvents() > 0))
                || (logs.appLogsAvailable() && logs.appFailures() > 0)) {
            return AlertLevel.WARNING;
        }
        return AlertLevel.NORMAL;
    }

    private MemorySnapshot memorySnapshot() {
        try {
            long totalBytes = -1;
            long availableBytes = -1;
            List<String> lines = Files.readAllLines(Path.of("/proc/meminfo"), StandardCharsets.US_ASCII);
            for (String line : lines) {
                if (line.startsWith("MemTotal:")) totalBytes = parseMeminfoBytes(line);
                if (line.startsWith("MemAvailable:")) availableBytes = parseMeminfoBytes(line);
            }
            if (totalBytes < 0 || availableBytes < 0) {
                logger.warn("System RAM metrics unavailable: /proc/meminfo lacks MemTotal or MemAvailable");
                return new MemorySnapshot(-1, -1);
            }
            return new MemorySnapshot(availableBytes, totalBytes);
        } catch (IOException | NumberFormatException exception) {
            logger.warn("System RAM metrics unavailable: {}", exception.getMessage());
            return new MemorySnapshot(-1, -1);
        }
    }

    private long parseMeminfoBytes(String line) {
        String[] fields = line.trim().split("\\s+");
        return Long.parseLong(fields[1]) * 1024;
    }

    public record Snapshot(long heapUsedBytes, long heapMaxBytes, int processors,
                           long uptimeSeconds, long diskFreeBytes, long diskTotalBytes,
                           String storageRoot, long ramAvailableBytes, long ramTotalBytes,
                           AlertLevel heapAlert, AlertLevel ramAlert, AlertLevel storageAlert,
                           AlertLevel batteryLevelAlert, AlertLevel batteryTemperatureAlert,
                           AlertLevel batteryHealthAlert, AlertLevel logAlert,
                           SystemLogHealthProvider.LogSnapshot logs,
                           BatteryStatusProvider.BatterySnapshot battery) {
        public String uptimeText() {
            long hours = TimeUnit.SECONDS.toHours(uptimeSeconds);
            long minutes = TimeUnit.SECONDS.toMinutes(uptimeSeconds) % 60;
            long seconds = uptimeSeconds % 60;
            return hours + "h " + minutes + "m " + seconds + "s";
        }
    }

    private record MemorySnapshot(long availableBytes, long totalBytes) { }
}
