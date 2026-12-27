package com.liteoss.object.storage;

import com.liteoss.object.repository.ObjectRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("!migration")
public class StorageStartupCheck implements ApplicationRunner {

    private final ObjectRepository objects;
    private final StorageBackends storage;
    private final boolean requireShared;

    public StorageStartupCheck(ObjectRepository objects, StorageBackends storage,
            @Value("${liteoss.storage.require-shared:false}") boolean requireShared) {
        this.objects = objects;
        this.storage = storage;
        this.requireShared = requireShared;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (requireShared && (storage.active() != StorageBackend.S3
                || objects.existsByStorageBackend(StorageBackend.LOCAL))) {
            throw new IllegalStateException("Distributed mode requires S3 and all legacy objects migrated");
        }
        if (storage.active() == StorageBackend.LOCAL && objects.existsByStorageBackend(StorageBackend.S3)) {
            throw new IllegalStateException("This database contains S3 objects, enable S3 storage to serve it");
        }
    }
}
