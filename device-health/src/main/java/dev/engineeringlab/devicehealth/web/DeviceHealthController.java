package dev.engineeringlab.devicehealth.web;

import dev.engineeringlab.devicehealth.service.DeviceHealthService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class DeviceHealthController {
    private final DeviceHealthService deviceHealth;

    public DeviceHealthController(DeviceHealthService deviceHealth) {
        this.deviceHealth = deviceHealth;
    }

    @GetMapping({"/device-health", "/system"})
    public String deviceHealth(Model model) {
        model.addAttribute("pageTitle", "Device Health");
        model.addAttribute("status", deviceHealth.snapshot());
        return "device-health";
    }

    @GetMapping({"/device-health/status", "/system/status"})
    public String statusFragment(Model model) {
        model.addAttribute("status", deviceHealth.snapshot());
        return "fragments/device-health-status :: status";
    }
}
