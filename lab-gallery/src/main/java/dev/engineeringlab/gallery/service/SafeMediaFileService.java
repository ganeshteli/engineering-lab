package dev.engineeringlab.gallery.service;

import dev.engineeringlab.gallery.config.GalleryProperties;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class SafeMediaFileService {
    private final Path configuredRoot;

    public SafeMediaFileService(GalleryProperties properties) {
        this.configuredRoot = Path.of(properties.root()).toAbsolutePath().normalize();
    }

    public Path rootPath() {
        return configuredRoot;
    }

    public Path resolve(String relativePath) {
        try {
            Path root = configuredRoot.toRealPath();
            if (relativePath == null || relativePath.isBlank()) return root;
            Path supplied = Path.of(relativePath);
            if (supplied.isAbsolute()) throw notFound();
            Path candidate = root.resolve(supplied).normalize();
            if (!candidate.startsWith(root)) throw notFound();
            Path real = candidate.toRealPath();
            if (!real.startsWith(root)) throw notFound();
            return real;
        } catch (ResponseStatusException exception) {
            throw exception;
        } catch (IOException | RuntimeException exception) {
            throw notFound();
        }
    }

    public List<Entry> list(String relativePath) {
        Path directory = resolve(relativePath);
        if (!Files.isDirectory(directory)) throw notFound();
        List<Entry> folders = new ArrayList<>();
        List<Entry> files = new ArrayList<>();
        try (var stream = Files.list(directory)) {
            stream.forEach(path -> {
                try {
                    Path real = path.toRealPath();
                    if (!real.startsWith(configuredRoot.toRealPath())) return;
                    BasicFileAttributes attrs = Files.readAttributes(real, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
                    if (!attrs.isDirectory() && !attrs.isRegularFile()) return;
                    String rel = configuredRoot.toRealPath().relativize(real).toString().replace('\\', '/');
                    Entry entry = new Entry(path.getFileName().toString(), rel, attrs.isDirectory(),
                            attrs.size(), attrs.lastModifiedTime().toInstant(), mediaKind(path.getFileName().toString()));
                    (attrs.isDirectory() ? folders : files).add(entry);
                } catch (IOException | RuntimeException ignored) {
                    // Skip unreadable entries and symlinks that escape the configured root.
                }
            });
        } catch (IOException exception) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "This folder cannot be read.");
        }
        Comparator<Entry> byName = Comparator.comparing(Entry::name, String.CASE_INSENSITIVE_ORDER);
        folders.sort(byName);
        files.sort(byName);
        folders.addAll(files);
        return List.copyOf(folders);
    }

    public static String mediaKind(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        String ext = lower.contains(".") ? lower.substring(lower.lastIndexOf('.') + 1) : "";
        if (List.of("jpg", "jpeg", "png", "gif", "webp", "bmp", "tif", "tiff").contains(ext)) return "image";
        if (List.of("mp4", "webm", "m4v", "mov", "mkv", "ogv").contains(ext)) return "video";
        return "file";
    }

    private ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "The requested media item was not found.");
    }

    public record Entry(String name, String relativePath, boolean directory, long sizeBytes,
                        Instant modified, String mediaKind) {
    }
}
