package dev.engineeringlab.devicehealth.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

class BatteryStatusProviderTest {
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final BatteryStatusProvider provider = new BatteryStatusProvider(objectMapper);

    @Test
    void parsesBatteryCurrentAndChargeCounterWhenProvided() throws Exception {
        var battery = objectMapper.readTree("""
                {
                  "present": true,
                  "health": "GOOD",
                  "plugged": "PLUGGED_USB",
                  "status": "FULL",
                  "temperature": 33.3,
                  "voltage": 4383,
                  "current": 121700,
                  "percentage": 100,
                  "charge_counter": 2900000
                }
                """);

        var snapshot = provider.parseBatteryStatus(battery);

        assertTrue(snapshot.available());
        assertEquals(121700, snapshot.currentMicroamps());
        assertEquals(2900000, snapshot.chargeCounterMicroampHours());
    }

    @Test
    void leavesOptionalBatteryReadingsUnsetWhenMissing() throws Exception {
        var battery = objectMapper.readTree("""
                {
                  "percentage": 80,
                  "status": "DISCHARGING",
                  "health": "GOOD"
                }
                """);

        var snapshot = provider.parseBatteryStatus(battery);

        assertTrue(snapshot.available());
        assertNull(snapshot.currentMicroamps());
        assertNull(snapshot.chargeCounterMicroampHours());
    }
}
