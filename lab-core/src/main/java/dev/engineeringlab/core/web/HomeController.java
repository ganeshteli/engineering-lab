package dev.engineeringlab.core.web;

import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.ui.Model;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ResponseBody;

@Controller
public class HomeController {
    private final String ownerName;

    public HomeController(@Value("${lab.app.owner-name:}") String ownerName) {
        this.ownerName = ownerName;
    }

    @GetMapping("/")
    public String landing(Model model) {
        model.addAttribute("ownerName", ownerName);
        return "landing";
    }

    @GetMapping("/health")
    @ResponseBody
    public Map<String, Object> health() {
        return Map.of("status", "UP");
    }
}
