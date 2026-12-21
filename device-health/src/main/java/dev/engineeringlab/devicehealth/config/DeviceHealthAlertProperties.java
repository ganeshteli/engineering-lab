package dev.engineeringlab.devicehealth.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "lab.device-health.alerts")
public record DeviceHealthAlertProperties(
        double batteryTemperatureWarningCelsius,
        double batteryTemperatureCriticalCelsius,
        int ramAvailableWarningPercent,
        int ramAvailableCriticalPercent,
        int jvmHeapWarningPercent,
        int jvmHeapCriticalPercent,
        int storageFreeWarningPercent,
        int storageFreeCriticalPercent,
        int batteryLevelWarningPercent,
        int batteryLevelCriticalPercent) {
    public DeviceHealthAlertProperties {
        require(batteryTemperatureWarningCelsius < batteryTemperatureCriticalCelsius,
                "Battery temperature warning must be below critical");
        requireHigherWarningThanCritical(ramAvailableWarningPercent, ramAvailableCriticalPercent,
                "RAM available");
        require(jvmHeapWarningPercent < jvmHeapCriticalPercent,
                "JVM heap warning must be below critical");
        requireHigherWarningThanCritical(storageFreeWarningPercent, storageFreeCriticalPercent,
                "Storage free");
        requireHigherWarningThanCritical(batteryLevelWarningPercent, batteryLevelCriticalPercent,
                "Battery level");
        requirePercent(jvmHeapWarningPercent, "JVM heap warning");
        requirePercent(jvmHeapCriticalPercent, "JVM heap critical");
        requirePercent(ramAvailableWarningPercent, "RAM available warning");
        requirePercent(ramAvailableCriticalPercent, "RAM available critical");
        requirePercent(storageFreeWarningPercent, "Storage free warning");
        requirePercent(storageFreeCriticalPercent, "Storage free critical");
        requirePercent(batteryLevelWarningPercent, "Battery level warning");
        requirePercent(batteryLevelCriticalPercent, "Battery level critical");
    }

    private static void requireHigherWarningThanCritical(int warning, int critical, String metric) {
        require(warning > critical, metric + " warning must be above critical");
    }

    private static void requirePercent(int value, String name) {
        require(value >= 0 && value <= 100, name + " must be between 0 and 100");
    }

    private static void require(boolean valid, String message) {
        if (!valid) throw new IllegalArgumentException(message);
    }
}
