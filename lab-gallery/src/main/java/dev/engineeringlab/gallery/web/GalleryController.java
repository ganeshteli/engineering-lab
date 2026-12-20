package dev.engineeringlab.gallery.web;

import dev.engineeringlab.gallery.service.SafeMediaFileService;
import dev.engineeringlab.gallery.service.SafeMediaFileService.Entry;
import dev.engineeringlab.gallery.service.ThumbnailService;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpRange;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.core.io.AbstractResource;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;

@Controller
public class GalleryController {
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
            .withZone(ZoneId.systemDefault());
    private final SafeMediaFileService files;
    private final ThumbnailService thumbnails;

    public GalleryController(SafeMediaFileService files, ThumbnailService thumbnails) {
        this.files = files;
        this.thumbnails = thumbnails;
    }

    @GetMapping("/gallery")
    public String gallery(@RequestParam(defaultValue = "") String path,
                          @RequestHeader(value = "HX-Request", required = false) String hxRequest,
                          Model model) {
        Path directory = files.resolve(path);
        if (!Files.isDirectory(directory)) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Folder not found.");
        List<Entry> entries = files.list(path);
        List<Breadcrumb> breadcrumbs = breadcrumbs(path);
        model.addAttribute("pageTitle", "Gallery");
        model.addAttribute("entries", entries);
        model.addAttribute("breadcrumbs", breadcrumbs);
        model.addAttribute("currentPath", path);
        model.addAttribute("itemCount", entries.size());
        model.addAttribute("formatDate", (java.util.function.Function<java.time.Instant, String>) instant -> DATE.format(instant));
        return hxRequest != null ? "fragments/gallery-listing :: listing" : "gallery";
    }

    @GetMapping("/gallery/thumb")
    public ResponseEntity<Resource> thumbnail(@RequestParam String path) {
        Path thumb = thumbnails.thumbnail(path);
        Resource resource = new FileSystemResource(thumb);
        return ResponseEntity.ok().contentType(MediaType.IMAGE_JPEG)
                .cacheControl(CacheControl.maxAge(java.time.Duration.ofDays(365)).cachePublic().immutable())
                .eTag('"' + thumb.getFileName().toString().replace(".jpg", "") + '"')
                .body(resource);
    }

    @GetMapping("/gallery/view")
    public ResponseEntity<Resource> view(@RequestParam String path) {
        Path media = regularFile(path);
        return ResponseEntity.ok().contentType(contentType(media))
                .cacheControl(CacheControl.noCache())
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.inline()
                        .filename(media.getFileName().toString(), java.nio.charset.StandardCharsets.UTF_8).build().toString())
                .body(new FileSystemResource(media));
    }

    @GetMapping("/gallery/download")
    public ResponseEntity<Resource> download(@RequestParam String path) {
        Path media = regularFile(path);
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_OCTET_STREAM)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(media.getFileName().toString(), java.nio.charset.StandardCharsets.UTF_8).build().toString())
                .header(HttpHeaders.CONTENT_LENGTH, String.valueOf(size(media)))
                .body(new FileSystemResource(media));
    }

    @GetMapping("/gallery/video")
    public ResponseEntity<Resource> video(@RequestParam String path,
                                          @RequestHeader(value = HttpHeaders.RANGE, required = false) String rangeHeader) {
        Path media = regularFile(path);
        if (!SafeMediaFileService.mediaKind(media.getFileName().toString()).equals("video")) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Video not found.");
        }
        FileSystemResource resource = new FileSystemResource(media);
        long length = size(media);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(contentType(media));
        headers.set(HttpHeaders.ACCEPT_RANGES, "bytes");
        headers.setCacheControl(CacheControl.noCache());
        if (rangeHeader == null || rangeHeader.isBlank()) {
            headers.setContentLength(length);
            headers.setContentDisposition(ContentDisposition.inline()
                    .filename(media.getFileName().toString(), java.nio.charset.StandardCharsets.UTF_8).build());
            return new ResponseEntity<>(resource, headers, HttpStatus.OK);
        }
        try {
            List<HttpRange> ranges = HttpRange.parseRanges(rangeHeader);
            if (ranges.size() != 1) return rangeNotSatisfiable(length);
            HttpRange range = ranges.getFirst();
            long start = range.getRangeStart(length);
            long end = range.getRangeEnd(length);
            if (start < 0 || start >= length || end < start) return rangeNotSatisfiable(length);
            long regionLength = end - start + 1;
            headers.set(HttpHeaders.CONTENT_RANGE, "bytes " + start + "-" + end + "/" + length);
            headers.setContentLength(regionLength);
            headers.setContentDisposition(ContentDisposition.inline()
                    .filename(media.getFileName().toString(), java.nio.charset.StandardCharsets.UTF_8).build());
            return new ResponseEntity<>(new FileRegionResource(media, start, regionLength), headers, HttpStatus.PARTIAL_CONTENT);
        } catch (IllegalArgumentException exception) {
            return rangeNotSatisfiable(length);
        }
    }

    private ResponseEntity<Resource> rangeNotSatisfiable(long length) {
        return ResponseEntity.status(HttpStatus.REQUESTED_RANGE_NOT_SATISFIABLE)
                .header(HttpHeaders.CONTENT_RANGE, "bytes */" + length)
                .header(HttpHeaders.ACCEPT_RANGES, "bytes").build();
    }

    private Path regularFile(String relativePath) {
        Path media = files.resolve(relativePath);
        if (!Files.isRegularFile(media)) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "File not found.");
        return media;
    }

    private long size(Path path) {
        try { return Files.size(path); }
        catch (IOException exception) { throw new ResponseStatusException(HttpStatus.NOT_FOUND, "File not found."); }
    }

    private MediaType contentType(Path path) {
        try {
            String detected = Files.probeContentType(path);
            return detected == null ? MediaType.APPLICATION_OCTET_STREAM : MediaType.parseMediaType(detected);
        } catch (IOException | IllegalArgumentException exception) {
            return MediaType.APPLICATION_OCTET_STREAM;
        }
    }

    private List<Breadcrumb> breadcrumbs(String path) {
        List<Breadcrumb> result = new ArrayList<>();
        result.add(new Breadcrumb("All files", ""));
        if (path == null || path.isBlank()) return result;
        String current = "";
        for (String segment : path.replace('\\', '/').split("/")) {
            if (segment.isBlank() || segment.equals(".") || segment.equals("..")) continue;
            current = current.isEmpty() ? segment : current + "/" + segment;
            result.add(new Breadcrumb(segment, current));
        }
        return result;
    }

    private static final class FileRegionResource extends AbstractResource {
        private final Path path;
        private final long position;
        private final long length;

        private FileRegionResource(Path path, long position, long length) {
            this.path = path;
            this.position = position;
            this.length = length;
        }

        @Override public InputStream getInputStream() throws IOException {
            InputStream input = Files.newInputStream(path);
            try {
                input.skipNBytes(position);
                return input;
            } catch (IOException exception) {
                input.close();
                throw exception;
            }
        }

        @Override public long contentLength() { return length; }
        @Override public String getFilename() { return path.getFileName().toString(); }
        @Override public String getDescription() { return "Video byte range from " + path; }
    }

    public record Breadcrumb(String name, String path) { }
}
