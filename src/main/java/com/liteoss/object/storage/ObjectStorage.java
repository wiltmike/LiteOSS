package com.liteoss.object.storage;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;

public interface ObjectStorage {

    void put(String key, Path source, String sha256) throws IOException;

    InputStream open(String key) throws IOException;

    void delete(String key) throws IOException;

    void checkHealth() throws IOException;
}
