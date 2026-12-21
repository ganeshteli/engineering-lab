package dev.engineeringlab.devicehealth.service;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.thymeleaf.context.Context;
import org.thymeleaf.templatemode.TemplateMode;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

class DeviceHealthStatusTemplateTest {
    @Test
    void rendersBatteryCurrentAndMetricAlert() {
        var battery = new BatteryStatusProvider.BatterySnapshot(true, 100, "FULL", "GOOD",
                "PLUGGED_USB", 33.3, 4383, 121700, 2900000, "");
        var status = new DeviceHealthService.Snapshot(100, 1000, 8, 60,
                100, 1000, "/tmp", 200, 1000,
                AlertLevel.NORMAL, AlertLevel.WARNING, AlertLevel.NORMAL,
                AlertLevel.NORMAL, AlertLevel.CRITICAL, AlertLevel.NORMAL, AlertLevel.NORMAL,
                new SystemLogHealthProvider.LogSnapshot(true, true, 0, 0, 0, true, 0, true, 0, 0), battery);
        var resolver = new ClassLoaderTemplateResolver();
        resolver.setPrefix("templates/");
        resolver.setSuffix(".html");
        resolver.setTemplateMode(TemplateMode.HTML);
        var templateEngine = new SpringTemplateEngine();
        templateEngine.setTemplateResolver(resolver);
        var context = new Context();
        context.setVariable("status", status);

        String rendered = templateEngine.process("fragments/device-health-status", context);

        assertTrue(rendered.contains("121.7 mA"));
        assertTrue(rendered.contains("metric-card--warning"));
        assertTrue(rendered.contains("metric-card--critical"));
    }
}
