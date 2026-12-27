package com.liteoss.object.storage;

import java.util.Locale;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class StorageBackends {

    private final StorageBackend active;
    private final LocalObjectStorage local;
    private final ObjectProvider<S3ObjectStorage> s3;

    public StorageBackends(
            @Value("${liteoss.storage.backend}") String active,
            LocalObjectStorage local, ObjectProvider<S3ObjectStorage> s3) {
        this.active = StorageBackend.valueOf(active.toUpperCase(Locale.ROOT));
        this.local = local;
        this.s3 = s3;
    }

    public StorageBackend active() {
        return active;
    }

    public ObjectStorage get(StorageBackend backend) {
        return switch (backend) {
            case LOCAL -> local;
            case S3 -> s3.getObject();
        };
    }
}
