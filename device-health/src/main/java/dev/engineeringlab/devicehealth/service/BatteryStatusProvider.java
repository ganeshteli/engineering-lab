package dev.engineeringlab.devicehealth.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class BatteryStatusProvider {
    private static final Logger logger = LoggerFactory.getLogger(BatteryStatusProvider.class);
    private static final Duration CACHE_TTL = Duration.ofSeconds(30);
    private static final long COMMAND_TIMEOUT_SECONDS = 3;

    private final ObjectMapper objectMapper;
    private BatterySnapshot cached = BatterySnapshot.unavailable("Battery status has not been read yet.");
    private Instant cachedAt = Instant.EPOCH;

    public BatteryStatusProvider(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public synchronized BatterySnapshot snapshot() {
        Instant now = Instant.now();
        if (Duration.between(cachedAt, now).compareTo(CACHE_TTL) < 0) return cached;
        cached = readBatteryStatus();
        cachedAt = now;
        return cached;
    }

    private BatterySnapshot readBatteryStatus() {
        Process process;
        try {
            process = new ProcessBuilder("termux-battery-status").start();
            if (!process.waitFor(COMMAND_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                logger.warn("Termux battery status command timed out");
                return BatterySnapshot.unavailable(
                        "Termux:API did not respond. Install its Android app and grant battery access.");
            }
            String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            if (process.exitValue() != 0) {
                logger.warn("Termux battery status command failed with exit code {}", process.exitValue());
                return BatterySnapshot.unavailable("Termux battery status command failed.");
            }
            return parseBatteryStatus(objectMapper.readTree(output));
        } catch (IOException exception) {
            logger.warn("Termux battery status is unavailable: {}", exception.getMessage());
            return BatterySnapshot.unavailable("Termux:API battery status is unavailable.");
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            logger.warn("Interrupted while reading Termux battery status");
            return BatterySnapshot.unavailable("Battery status request was interrupted.");
        }
    }

    BatterySnapshot parseBatteryStatus(JsonNode battery) {
        Integer percentage = integerValue(battery, "percentage");
        String status = textValue(battery, "status");
        String health = textValue(battery, "health");
        String plugged = textValue(battery, "plugged");
        Double temperatureCelsius = decimalValue(battery, "temperature");
        Integer voltageMillivolts = integerValue(battery, "voltage");
        Integer currentMicroamps = integerValue(battery, "current");
        Integer chargeCounterMicroampHours = integerValue(battery, "charge_counter");
        if (percentage == null && temperatureCelsius == null
                && "Unknown".equals(status) && "Unknown".equals(health)) {
            logger.warn("Termux battery status returned no recognized battery values");
            return BatterySnapshot.unavailable("No battery information was returned.");
        }
        return new BatterySnapshot(true, percentage, status, health, plugged,
                temperatureCelsius, voltageMillivolts, currentMicroamps,
                chargeCounterMicroampHours, "");
    }

    private Integer integerValue(JsonNode root, String field) {
        JsonNode value = root.get(field);
        return value != null && value.canConvertToInt() ? value.intValue() : null;
    }

    private Double decimalValue(JsonNode root, String field) {
        JsonNode value = root.get(field);
        return value != null && value.isNumber() ? value.doubleValue() : null;
    }

    private String textValue(JsonNode root, String field) {
        JsonNode value = root.get(field);
        return value == null || value.isNull() || value.asText().isBlank() ? "Unknown" : value.asText();
    }

    public record BatterySnapshot(boolean available, Integer percentage, String status,
                                  String health, String plugged, Double temperatureCelsius,
                                  Integer voltageMillivolts, Integer currentMicroamps,
                                  Integer chargeCounterMicroampHours, String message) {
        private static BatterySnapshot unavailable(String message) {
            return new BatterySnapshot(false, null, "Unknown", "Unknown", "Unknown",
                    null, null, null, null, message);
        }
    }
}
