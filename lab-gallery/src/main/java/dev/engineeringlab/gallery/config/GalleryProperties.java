package dev.engineeringlab.gallery.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "lab.gallery")
public record GalleryProperties(String root, String thumbCache) {
}
