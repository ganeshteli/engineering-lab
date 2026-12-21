package dev.engineeringlab.devicehealth.config;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class DeviceHealthAlertPropertiesTest {
    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withUserConfiguration(DeviceHealthConfiguration.class)
            .withPropertyValues(
                    "lab.device-health.alerts.battery-temperature-warning-celsius=40",
                    "lab.device-health.alerts.battery-temperature-critical-celsius=45",
                    "lab.device-health.alerts.ram-available-warning-percent=15",
                    "lab.device-health.alerts.ram-available-critical-percent=10",
                    "lab.device-health.alerts.jvm-heap-warning-percent=75",
                    "lab.device-health.alerts.jvm-heap-critical-percent=90",
                    "lab.device-health.alerts.storage-free-warning-percent=15",
                    "lab.device-health.alerts.storage-free-critical-percent=5",
                    "lab.device-health.alerts.battery-level-warning-percent=20",
                    "lab.device-health.alerts.battery-level-critical-percent=10");

    @Test
    void bindsAlertThresholdProperties() {
        contextRunner.run(context -> {
            assertEquals(40, context.getBean(DeviceHealthAlertProperties.class)
                    .batteryTemperatureWarningCelsius());
        });
    }
}
