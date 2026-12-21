package dev.engineeringlab.devicehealth.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.BufferedReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class DeviceHealthAuditStore {
    private static final Logger logger = LoggerFactory.getLogger(DeviceHealthAuditStore.class);
    private static final String FILE_PREFIX = "device-health-events-";
    private static final Pattern AUDIT_FILE = Pattern.compile(
            "device-health-events-(\\d{4}-\\d{2}-\\d{2})-(\\d{3})\\.jsonl");
    private static final long MAX_SEGMENT_BYTES = 1024 * 1024;
    private static final int MAX_LINE_LENGTH = 1000;
    private static final int MAX_SEEN_IDS = 10_000;

    private final Path directory;
    private final long maxSizeBytes;
    private final int retentionDays;
    private final ObjectMapper objectMapper;
    private final LinkedHashSet<String> seenIds = new LinkedHashSet<>();
    private boolean initialized;

    public DeviceHealthAuditStore(
            @Value("${lab.device-health.audit.directory:./device-health-audit}") String directory,
            @Value("${lab.device-health.audit.max-size-bytes:5242880}") long maxSizeBytes,
            @Value("${lab.device-health.audit.retention-days:30}") int retentionDays,
            ObjectMapper objectMapper) {
        if (maxSizeBytes < 1024) throw new IllegalArgumentException("Audit size limit must be at least 1024 bytes");
        if (retentionDays < 1) throw new IllegalArgumentException("Audit retention must be at least one day");
        this.directory = Path.of(directory).toAbsolutePath().normalize();
        this.maxSizeBytes = maxSizeBytes;
        this.retentionDays = retentionDays;
        this.objectMapper = objectMapper;
    }

    public synchronized int append(String source, List<SystemLogHealthProvider.MatchedEvent> events)
            throws IOException {
        initialize();
        pruneExpiredFiles();
        int saved = 0;
        for (SystemLogHealthProvider.MatchedEvent event : events) {
            String line = truncate(event.line());
            String id = fingerprint(source + '\0' + event.category() + '\0' + line);
            if (seenIds.contains(id)) continue;
            byte[] content = serializeEvent(id, source, event.category(), line);
            Path file = fileForAppend(content.length);
            makeRoom(file, content.length);
            Files.write(file, content, StandardOpenOption.CREATE, StandardOpenOption.APPEND,
                    LinkOption.NOFOLLOW_LINKS);
            remember(id);
            saved++;
        }
        return saved;
    }

    private void initialize() throws IOException {
        if (initialized) return;
        Files.createDirectories(directory);
        pruneExpiredFiles();
        pruneToSizeLimit();
        for (Path file : auditFiles()) {
            try (BufferedReader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                String line;
                while ((line = reader.readLine()) != null) {
                    try {
                        JsonNode event = objectMapper.readTree(line);
                        JsonNode id = event == null ? null : event.get("id");
                        if (id != null && id.isTextual()) remember(id.asText());
                    } catch (JsonProcessingException exception) {
                        logger.warn("Skipping malformed Device Health audit record in {}", file);
                    }
                }
            }
        }
        initialized = true;
    }

    private void pruneExpiredFiles() throws IOException {
        LocalDate cutoff = LocalDate.now().minusDays(retentionDays);
        for (Path file : auditFiles()) {
            Matcher matcher = AUDIT_FILE.matcher(file.getFileName().toString());
            if (matcher.matches()) {
                try {
                    if (LocalDate.parse(matcher.group(1)).isBefore(cutoff)) Files.delete(file);
                } catch (java.time.format.DateTimeParseException exception) {
                    logger.warn("Skipping Device Health audit file with invalid date: {}", file.getFileName());
                }
            }
        }
    }

    private void pruneToSizeLimit() throws IOException {
        List<Path> files = auditFiles();
        long totalBytes = 0;
        for (Path file : files) totalBytes += Files.size(file);
        for (Path file : files) {
            if (totalBytes <= maxSizeBytes) break;
            totalBytes -= Files.size(file);
            Files.delete(file);
        }
    }

    private byte[] serializeEvent(String id, String source, String category, String line)
            throws JsonProcessingException, IOException {
        String excerpt = line;
        while (true) {
            String json = objectMapper.writeValueAsString(new AuditEvent(
                    id, Instant.now(), source, category, excerpt)) + System.lineSeparator();
            byte[] content = json.getBytes(StandardCharsets.UTF_8);
            if (content.length <= maxSizeBytes) return content;
            if (excerpt.isEmpty()) {
                throw new IOException("Device Health audit record exceeds configured size limit");
            }
            excerpt = excerpt.substring(0, excerpt.length() / 2);
        }
    }

    private Path fileForAppend(int incomingBytes) throws IOException {
        long segmentLimit = Math.min(MAX_SEGMENT_BYTES, maxSizeBytes);
        List<Path> todaysFiles = auditFiles().stream()
                .filter(file -> file.getFileName().toString().startsWith(FILE_PREFIX + LocalDate.now()))
                .toList();
        if (!todaysFiles.isEmpty()) {
            Path latest = todaysFiles.get(todaysFiles.size() - 1);
            if (Files.size(latest) + incomingBytes <= segmentLimit) return latest;
            Matcher matcher = AUDIT_FILE.matcher(latest.getFileName().toString());
            if (!matcher.matches()) throw new IOException("Invalid Device Health audit filename");
            int nextPart = Integer.parseInt(matcher.group(2)) + 1;
            return directory.resolve(FILE_PREFIX + LocalDate.now() + "-" + "%03d".formatted(nextPart) + ".jsonl");
        }
        return directory.resolve(FILE_PREFIX + LocalDate.now() + "-001.jsonl");
    }

    private void makeRoom(Path activeFile, int incomingBytes) throws IOException {
        List<Path> files = auditFiles();
        long totalBytes = 0;
        for (Path file : files) totalBytes += Files.size(file);
        while (totalBytes + incomingBytes > maxSizeBytes) {
            Path oldest = files.stream().filter(file -> !file.equals(activeFile)).findFirst().orElse(null);
            if (oldest == null) throw new IOException("Unable to keep Device Health audit within configured size limit");
            totalBytes -= Files.size(oldest);
            Files.delete(oldest);
            files = new ArrayList<>(files);
            files.remove(oldest);
        }
    }

    private List<Path> auditFiles() throws IOException {
        try (var paths = Files.list(directory)) {
            return paths.filter(path -> Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS))
                    .filter(path -> AUDIT_FILE.matcher(path.getFileName().toString()).matches())
                    .sorted()
                    .toList();
        }
    }

    private void remember(String id) {
        seenIds.add(id);
        while (seenIds.size() > MAX_SEEN_IDS) {
            seenIds.remove(seenIds.iterator().next());
        }
    }

    private String truncate(String line) {
        return line.length() <= MAX_LINE_LENGTH ? line : line.substring(0, MAX_LINE_LENGTH) + " [truncated]";
    }

    private String fingerprint(String event) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(event.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }

    private record AuditEvent(String id, Instant recordedAt, String source, String category, String line) { }
}
