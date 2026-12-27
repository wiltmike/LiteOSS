package com.liteoss.object.storage;

import java.io.IOException;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.stereotype.Component;

@Component("objectStorage")
public class StorageHealth implements HealthIndicator {

    private final StorageBackends storage;

    public StorageHealth(StorageBackends storage) {
        this.storage = storage;
    }

    @Override
    public Health health() {
        try {
            storage.get(storage.active()).checkHealth();
            return Health.up().build();
        } catch (IOException exception) {
            return Health.down().build();
        }
    }
}
