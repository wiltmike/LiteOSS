package com.liteoss.object.migration;

import com.liteoss.object.repository.ObjectRepository;
import com.liteoss.object.storage.StorageBackend;
import com.liteoss.object.storage.StorageBackends;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;

@Component
@Profile("migration")
public class LegacyStorageMigration implements ApplicationRunner {

    private static final Logger logger = LoggerFactory.getLogger(LegacyStorageMigration.class);
    private final ObjectRepository objects;
    private final LegacyObjectCopy copy;
    private final StorageBackends storage;

    public LegacyStorageMigration(ObjectRepository objects, LegacyObjectCopy copy, StorageBackends storage) {
        this.objects = objects;
        this.copy = copy;
        this.storage = storage;
    }

    @Override
    public void run(ApplicationArguments args) throws Exception {
        if (storage.active() != StorageBackend.S3) {
            throw new IllegalStateException("Migration requires S3 storage");
        }
        storage.get(StorageBackend.S3).checkHealth();
        long after = 0;
        long copied = 0;
        List<Long> batch = objects.findMigrationIds(StorageBackend.LOCAL, after, PageRequest.of(0, 100));
        while (!batch.isEmpty()) {
            for (Long id : batch) {
                if (copy.copy(id)) {
                    copied++;
                }
                after = id;
            }
            batch = objects.findMigrationIds(StorageBackend.LOCAL, after, PageRequest.of(0, 100));
        }
        if (objects.existsByStorageBackend(StorageBackend.LOCAL)) {
            throw new IllegalStateException("Local objects remain, stop concurrent writers and run migration again");
        }
        logger.info("Legacy object migration finished copied={}", copied);
    }
}
