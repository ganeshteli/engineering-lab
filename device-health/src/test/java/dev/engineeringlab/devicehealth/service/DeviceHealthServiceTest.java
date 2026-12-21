package dev.engineeringlab.devicehealth.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class DeviceHealthServiceTest {
    @Test
    void highMetricAlertsAtWarningAndCriticalBoundaries() {
        assertEquals(AlertLevel.NORMAL, DeviceHealthService.highAlert(74.9, 75, 90));
        assertEquals(AlertLevel.WARNING, DeviceHealthService.highAlert(75.0, 75, 90));
        assertEquals(AlertLevel.CRITICAL, DeviceHealthService.highAlert(90.0, 75, 90));
    }

    @Test
    void lowMetricAlertsAtWarningAndCriticalBoundaries() {
        assertEquals(AlertLevel.NORMAL, DeviceHealthService.lowAlert(15.1, 15, 10));
        assertEquals(AlertLevel.WARNING, DeviceHealthService.lowAlert(15.0, 15, 10));
        assertEquals(AlertLevel.CRITICAL, DeviceHealthService.lowAlert(10.0, 15, 10));
    }

    @Test
    void logAlertsDistinguishStorageWarningsFromCriticalKernelEvents() {
        assertEquals(AlertLevel.NORMAL, DeviceHealthService.logAlert(
                new SystemLogHealthProvider.LogSnapshot(true, true, 0, 0, 0, true, 0, true, 0, 0)));
        assertEquals(AlertLevel.WARNING, DeviceHealthService.logAlert(
                new SystemLogHealthProvider.LogSnapshot(true, true, 1, 0, 0, true, 0, true, 0, 0)));
        assertEquals(AlertLevel.CRITICAL, DeviceHealthService.logAlert(
                new SystemLogHealthProvider.LogSnapshot(true, true, 0, 1, 0, true, 0, true, 0, 0)));
    }
}
