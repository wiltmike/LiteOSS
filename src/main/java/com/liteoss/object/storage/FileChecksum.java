package com.liteoss.object.storage;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

public record FileChecksum(long size, String sha256) {

    public static FileChecksum read(Path path) throws IOException {
        try (InputStream input = Files.newInputStream(path)) {
            return copy(input, OutputStream.nullOutputStream());
        }
    }

    public static FileChecksum copy(InputStream source, OutputStream destination) throws IOException {
        try {
            MessageDigest sha256 = MessageDigest.getInstance("SHA-256");
            long size = new DigestInputStream(source, sha256).transferTo(destination);
            return new FileChecksum(size, HexFormat.of().formatHex(sha256.digest()));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }
}
