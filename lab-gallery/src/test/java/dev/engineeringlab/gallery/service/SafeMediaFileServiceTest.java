package dev.engineeringlab.gallery.service;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.engineeringlab.gallery.config.GalleryProperties;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.web.server.ResponseStatusException;

class SafeMediaFileServiceTest {
    @TempDir Path temp;

    @Test
    void resolvesPathsWithinRootAndRejectsTraversal() throws Exception {
        Path root = Files.createDirectory(temp.resolve("media"));
        Files.writeString(root.resolve("note.txt"), "hello");
        SafeMediaFileService service = new SafeMediaFileService(new GalleryProperties(root.toString(), temp.resolve("cache").toString()));

        assertTrue(service.resolve("note.txt").startsWith(root));
        assertThrows(ResponseStatusException.class, () -> service.resolve("../outside.txt"));
    }

    @Test
    void rejectsSymlinkThatEscapesRoot() throws Exception {
        Path root = Files.createDirectory(temp.resolve("media"));
        Path outside = Files.writeString(temp.resolve("outside.txt"), "private");
        Files.createSymbolicLink(root.resolve("escape.txt"), outside);
        SafeMediaFileService service = new SafeMediaFileService(new GalleryProperties(root.toString(), temp.resolve("cache").toString()));

        assertThrows(ResponseStatusException.class, () -> service.resolve("escape.txt"));
    }
}
