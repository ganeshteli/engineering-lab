package dev.engineeringlab.devicehealth.service;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

@Service
public class SystemLogHealthProvider {
    private static final Logger logger = LoggerFactory.getLogger(SystemLogHealthProvider.class);
    private static final long COMMAND_TIMEOUT_SECONDS = 3;
    private static final int MAX_MATCHED_EVENTS_PER_SCAN = 100;
    private static final Pattern STORAGE_ERROR = Pattern.compile(
            "(?i)(I/O error|Buffer I/O error|EXT4-fs.*error|F2FS.*error|mmc.*(?:error|timeout)"
                    + "|ufs.*(?:error|timeout)|blk_update_request|No space left on device)");
    private static final Pattern KERNEL_CRITICAL = Pattern.compile(
            "(?i)(kernel panic|BUG: unable to handle|soft lockup|hard lockup|hung task|watchdog: BUG)");
    private static final Pattern FATAL_EVENT = Pattern.compile(
            "(?i)(FATAL EXCEPTION|Fatal signal|ANR in|tombstone)");
    private static final Pattern BLOCKED_SIGNAL = Pattern.compile("(?i)(SIGSYS|SYS_SECCOMP|\\bdmesg\\b)");
    private static final Pattern APP_FAILURE = Pattern.compile(
            "(?i)(OutOfMemoryError|No space left on device|I/O error|Application run failed"
                    + "|Exception in thread|FATAL EXCEPTION)");

    private final DeviceHealthAuditStore auditStore;
    private volatile LogSnapshot cached = LogSnapshot.pending();

    public SystemLogHealthProvider(DeviceHealthAuditStore auditStore) {
        this.auditStore = auditStore;
    }

    public LogSnapshot snapshot() {
        return cached;
    }

    @Scheduled(
            initialDelayString = "${lab.device-health.audit.initial-delay-ms:10000}",
            fixedDelayString = "${lab.device-health.audit.scan-interval-ms:300000}")
    public void scanAndArchiveRecentEvents() {
        ScanResult systemLogs = scan("Android logcat",
                List.of("logcat", "-b", "all", "-d", "-t", "2000", "-v", "threadtime"),
                SystemLogHealthProvider::countSystemLogLines);
        ScanResult appLogs = scan("Termux app session",
                List.of("tmux", "capture-pane", "-p", "-t", "java-app", "-S", "-2000"),
                SystemLogHealthProvider::countAppLogLines);
        LogCounts systemCounts = systemLogs.counts();
        LogCounts appCounts = appLogs.counts();
        int savedEvents = 0;
        boolean auditArchiveAvailable = true;
        try {
            savedEvents += auditStore.append("android-logcat", systemCounts.events());
            savedEvents += auditStore.append("termux-app", appCounts.events());
        } catch (IOException exception) {
            auditArchiveAvailable = false;
            logger.error("Unable to write Device Health audit events: {}", exception.getMessage());
        }
        int omittedEvents = systemCounts.omittedEvents() + appCounts.omittedEvents();
        if (omittedEvents > 0) logger.warn("Device Health audit scan omitted {} matched events", omittedEvents);
        cached = new LogSnapshot(true, systemLogs.available(), systemCounts.storageErrors(),
                systemCounts.criticalKernelEvents(), systemCounts.fatalEvents(),
                appLogs.available(), appCounts.appFailures(), auditArchiveAvailable,
                savedEvents, omittedEvents);
    }

    private ScanResult scan(String source, List<String> command, LineCounter counter) {
        Process process = null;
        FutureTask<LogCounts> readerTask = null;
        try {
            process = new ProcessBuilder(command).redirectErrorStream(true).start();
            Process runningProcess = process;
            readerTask = new FutureTask<>(() -> counter.count(
                    new InputStreamReader(runningProcess.getInputStream(), StandardCharsets.UTF_8)));
            Thread.ofVirtual().start(readerTask);
            if (!process.waitFor(COMMAND_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                readerTask.cancel(true);
                logger.warn("{} log scan timed out", source);
                return ScanResult.unavailable();
            }
            if (process.exitValue() != 0) {
                readerTask.cancel(true);
                logger.warn("{} log scan failed with exit code {}", source, process.exitValue());
                return ScanResult.unavailable();
            }
            return new ScanResult(true, readerTask.get(1, TimeUnit.SECONDS));
        } catch (IOException | InterruptedException | ExecutionException | TimeoutException exception) {
            if (process != null && process.isAlive()) process.destroyForcibly();
            if (readerTask != null) readerTask.cancel(true);
            if (exception instanceof InterruptedException) Thread.currentThread().interrupt();
            logger.warn("{} log scan is unavailable: {}", source, exception.getMessage());
            return ScanResult.unavailable();
        }
    }

    static LogCounts countSystemLogLines(Reader source) throws IOException {
        int storageErrors = 0;
        int criticalKernelEvents = 0;
        int fatalEvents = 0;
        int omittedEvents = 0;
        List<MatchedEvent> events = new ArrayList<>();
        try (BufferedReader reader = source instanceof BufferedReader buffered
                ? buffered : new BufferedReader(source)) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (STORAGE_ERROR.matcher(line).find()) {
                    storageErrors++;
                    omittedEvents += addEvent(events, "STORAGE_ERROR", line);
                }
                if (KERNEL_CRITICAL.matcher(line).find()) {
                    criticalKernelEvents++;
                    omittedEvents += addEvent(events, "KERNEL_CRITICAL", line);
                }
                if (FATAL_EVENT.matcher(line).find() && !BLOCKED_SIGNAL.matcher(line).find()) {
                    fatalEvents++;
                    omittedEvents += addEvent(events, "ANDROID_CRASH", line);
                }
            }
        }
        return new LogCounts(storageErrors, criticalKernelEvents, fatalEvents, 0, events, omittedEvents);
    }

    static LogCounts countAppLogLines(Reader source) throws IOException {
        int appFailures = 0;
        int omittedEvents = 0;
        List<MatchedEvent> events = new ArrayList<>();
        try (BufferedReader reader = source instanceof BufferedReader buffered
                ? buffered : new BufferedReader(source)) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (APP_FAILURE.matcher(line).find()) {
                    appFailures++;
                    omittedEvents += addEvent(events, "APP_FAILURE", line);
                }
            }
        }
        return new LogCounts(0, 0, 0, appFailures, events, omittedEvents);
    }

    private static int addEvent(List<MatchedEvent> events, String category, String line) {
        if (events.size() < MAX_MATCHED_EVENTS_PER_SCAN) {
            String excerpt = line.length() <= 1000 ? line : line.substring(0, 1000);
            events.add(new MatchedEvent(category, excerpt));
            return 0;
        }
        return 1;
    }

    @FunctionalInterface
    private interface LineCounter {
        LogCounts count(Reader source) throws IOException;
    }

    private record ScanResult(boolean available, LogCounts counts) {
        private static ScanResult unavailable() {
            return new ScanResult(false, new LogCounts(0, 0, 0, 0, List.of(), 0));
        }
    }

    record MatchedEvent(String category, String line) { }

    record LogCounts(int storageErrors, int criticalKernelEvents, int fatalEvents,
                     int appFailures, List<MatchedEvent> events, int omittedEvents) { }

    public record LogSnapshot(boolean scanComplete, boolean systemLogsAvailable, int storageErrors,
                              int criticalKernelEvents, int fatalEvents,
                              boolean appLogsAvailable, int appFailures,
                              boolean auditArchiveAvailable, int savedEvents, int omittedEvents) {
        private static LogSnapshot pending() {
            return new LogSnapshot(false, false, 0, 0, 0, false, 0, false, 0, 0);
        }

        public boolean isAvailable() {
            return scanComplete && (systemLogsAvailable || appLogsAvailable);
        }

        public int getMatchCount() {
            return (systemLogsAvailable ? storageErrors + criticalKernelEvents + fatalEvents : 0)
                    + (appLogsAvailable ? appFailures : 0);
        }

        public String getSummary() {
            if (!scanComplete) return "Waiting for first background scan";
            String systemSummary = systemLogsAvailable
                    ? "Storage " + storageErrors + " · kernel " + criticalKernelEvents
                            + " · Android crashes " + fatalEvents
                    : "Android logs unavailable";
            String appSummary = appLogsAvailable ? "App failures " + appFailures : "app logs unavailable";
            String auditSummary = auditArchiveAvailable
                    ? "Audit saved " + savedEvents : "Audit archive unavailable";
            if (omittedEvents > 0) auditSummary += " · " + omittedEvents + " matches omitted (scan limit)";
            return systemSummary + " · " + appSummary + " · " + auditSummary;
        }
    }
}
