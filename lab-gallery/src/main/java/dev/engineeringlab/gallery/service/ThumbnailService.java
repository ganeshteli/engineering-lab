package dev.engineeringlab.gallery.service;

import dev.engineeringlab.gallery.config.GalleryProperties;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javax.imageio.ImageIO;
import javax.imageio.ImageReadParam;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ThumbnailService {
    private static final int SIZE = 320;
    private final SafeMediaFileService files;
    private final Path cacheRoot;
    private final ExecutorService decoder = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "gallery-thumbnail-decoder");
        thread.setDaemon(true);
        return thread;
    });

    public ThumbnailService(SafeMediaFileService files, GalleryProperties properties) {
        this.files = files;
        this.cacheRoot = Path.of(properties.thumbCache()).toAbsolutePath().normalize();
    }

    public Path thumbnail(String relativePath) {
        Path source = files.resolve(relativePath);
        if (!Files.isRegularFile(source) || !SafeMediaFileService.mediaKind(source.getFileName().toString()).equals("image")) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Thumbnail not found.");
        }
        try {
            long modified = Files.getLastModifiedTime(source).toMillis();
            long size = Files.size(source);
            Path target = cacheRoot.resolve(cacheKey(relativePath + '\n' + modified + '\n' + size) + ".jpg");
            if (Files.isRegularFile(target)) return target;
            return decoder.submit(() -> generate(source, target)).get();
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Thumbnail generation was interrupted.");
        } catch (ExecutionException exception) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "This image cannot be previewed.");
        } catch (IOException exception) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Thumbnail cache is unavailable.");
        }
    }

    private Path generate(Path source, Path target) throws IOException {
        if (Files.isRegularFile(target)) return target;
        Files.createDirectories(cacheRoot);
        Path temp = Files.createTempFile(cacheRoot, "thumbnail-", ".tmp");
        try {
            BufferedImage decoded = readSubsampled(source);
            if (decoded == null) throw new IOException("No image reader found");
            BufferedImage scaled = scale(decoded);
            if (!ImageIO.write(scaled, "jpeg", temp.toFile())) throw new IOException("JPEG encoder unavailable");
            try {
                Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE);
            } catch (java.nio.file.FileAlreadyExistsException ignored) {
                Files.deleteIfExists(temp);
            } catch (java.nio.file.AtomicMoveNotSupportedException exception) {
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
            }
            return target;
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    private BufferedImage readSubsampled(Path source) throws IOException {
        try (ImageInputStream input = ImageIO.createImageInputStream(source.toFile())) {
            if (input == null) return null;
            var readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) return null;
            ImageReader reader = readers.next();
            try {
                reader.setInput(input, true, true);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                int sample = Math.max(1, (int) Math.floor((double) Math.max(width, height) / SIZE));
                ImageReadParam param = reader.getDefaultReadParam();
                param.setSourceSubsampling(sample, sample, 0, 0);
                return reader.read(0, param);
            } finally {
                reader.dispose();
            }
        }
    }

    private BufferedImage scale(BufferedImage source) {
        double factor = Math.min(1.0, (double) SIZE / Math.max(source.getWidth(), source.getHeight()));
        int width = Math.max(1, (int) Math.round(source.getWidth() * factor));
        int height = Math.max(1, (int) Math.round(source.getHeight() * factor));
        BufferedImage result = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = result.createGraphics();
        try {
            graphics.setColor(Color.WHITE);
            graphics.fillRect(0, 0, width, height);
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            graphics.drawImage(source, 0, 0, width, height, null);
        } finally {
            graphics.dispose();
            source.flush();
        }
        return result;
    }

    private String cacheKey(String value) throws IOException {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        } catch (java.security.NoSuchAlgorithmException exception) {
            throw new IOException("SHA-256 unavailable", exception);
        }
    }
}
