package com.liteoss.object.storage;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class LocalObjectStorage implements ObjectStorage {

    private final Path root;

    public LocalObjectStorage(@Value("${liteoss.storage.root}") String root) {
        this.root = Path.of(root).toAbsolutePath().normalize();
    }

    @Override
    public void put(String key, Path source, String sha256) throws IOException {
        Path destination = path(key);
        Files.createDirectories(destination.getParent());
        Path temporary = temporaryPath(destination);
        Files.copy(source, temporary, StandardCopyOption.REPLACE_EXISTING);
        Files.move(temporary, destination, StandardCopyOption.ATOMIC_MOVE);
    }

    @Override
    public InputStream open(String key) throws IOException {
        return Files.newInputStream(path(key));
    }

    @Override
    public void delete(String key) throws IOException {
        Path destination = path(key);
        Files.deleteIfExists(temporaryPath(destination));
        Files.deleteIfExists(destination);
    }

    @Override
    public void checkHealth() throws IOException {
        Files.createDirectories(root);
        if (!Files.isReadable(root) || !Files.isWritable(root)) {
            throw new IOException("Local storage is not readable and writable");
        }
    }

    public Path path(String key) {
        Path resolved = root.resolve(key).normalize();
        if (resolved.equals(root) || !resolved.startsWith(root)) {
            throw new IllegalArgumentException("Invalid storage key");
        }
        return resolved;
    }

    private Path temporaryPath(Path destination) {
        return destination.resolveSibling(destination.getFileName() + ".upload");
    }
}
