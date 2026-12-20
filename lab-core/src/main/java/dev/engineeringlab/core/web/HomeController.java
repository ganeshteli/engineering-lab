package dev.engineeringlab.core.web;

import dev.engineeringlab.core.navigation.ModuleNavigationLink;
import dev.engineeringlab.core.system.SystemStatus;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.beans.factory.annotation.Value;

@Controller
public class HomeController {
    private final SystemStatus status;
    private final List<ModuleNavigationLink> moduleLinks;
    private final String ownerName;

    public HomeController(SystemStatus status,
                          List<ModuleNavigationLink> moduleLinks,
                          @Value("${lab.app.owner-name:}") String ownerName) {
        this.status = status;
        this.moduleLinks = moduleLinks.stream().sorted(Comparator.comparingInt(ModuleNavigationLink::order)).toList();
        this.ownerName = ownerName;
    }

    @GetMapping("/")
    public String landing(Model model) {
        model.addAttribute("ownerName", ownerName);
        return "landing";
    }

    @GetMapping("/system")
    public String system(Model model) {
        populate(model, "System");
        return "system";
    }

    @GetMapping("/system/status")
    public String statusFragment(Model model) {
        model.addAttribute("status", status.snapshot());
        return "fragments/system-status :: status";
    }

    @GetMapping("/health")
    @ResponseBody
    public Map<String, Object> health() {
        return Map.of("status", "UP");
    }

    private void populate(Model model, String title) {
        model.addAttribute("pageTitle", title);
        model.addAttribute("moduleLinks", moduleLinks);
        model.addAttribute("status", status.snapshot());
    }
}
