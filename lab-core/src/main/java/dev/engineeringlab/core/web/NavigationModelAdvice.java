package dev.engineeringlab.core.web;

import dev.engineeringlab.core.navigation.ModuleNavigationLink;
import java.util.Comparator;
import java.util.List;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

@ControllerAdvice
public class NavigationModelAdvice {
    private final List<ModuleNavigationLink> links;

    public NavigationModelAdvice(List<ModuleNavigationLink> links) {
        this.links = links.stream().sorted(Comparator.comparingInt(ModuleNavigationLink::order)).toList();
    }

    @ModelAttribute
    public void addNavigation(Model model) {
        model.addAttribute("moduleLinks", links);
    }
}
