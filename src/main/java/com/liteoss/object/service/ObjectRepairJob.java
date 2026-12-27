package com.liteoss.object.service;

import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@Profile("!migration")
public class ObjectRepairJob {

    private final ObjectLifecycle lifecycle;

    public ObjectRepairJob(ObjectLifecycle lifecycle) {
        this.lifecycle = lifecycle;
    }

    @Scheduled(fixedDelayString = "${liteoss.storage.repair-interval}")
    public void repair() {
        for (int attempt = 0; attempt < 50; attempt++) {
            if (!lifecycle.repairNext()) {
                return;
            }
        }
    }
}
