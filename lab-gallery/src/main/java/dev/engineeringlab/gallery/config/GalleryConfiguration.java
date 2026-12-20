package dev.engineeringlab.gallery.config;

import dev.engineeringlab.core.navigation.ModuleNavigationLink;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(GalleryProperties.class)
public class GalleryConfiguration {
    @Bean
    ModuleNavigationLink galleryNavigationLink() {
        return new ModuleNavigationLink() {
            @Override public String label() { return "Gallery & Files"; }
            @Override public String href() { return "/gallery"; }
            @Override public int order() { return 10; }
        };
    }
}
