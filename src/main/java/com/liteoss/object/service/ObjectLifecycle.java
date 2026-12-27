package com.liteoss.object.service;

import com.liteoss.bucket.repository.BucketRepository;
import com.liteoss.object.entity.ObjectState;
import com.liteoss.object.entity.StoredObject;
import com.liteoss.object.repository.ObjectRepository;
import com.liteoss.object.storage.FileChecksum;
import com.liteoss.object.storage.StorageBackends;
import io.micrometer.core.instrument.MeterRegistry;
import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ObjectLifecycle {

    private static final Logger logger = LoggerFactory.getLogger(ObjectLifecycle.class);
    private static final Duration UPLOAD_REPAIR_DELAY = Duration.ofMinutes(15);

    private final ObjectRepository objects;
    private final BucketRepository buckets;
    private final StorageBackends storage;
    private final MeterRegistry metrics;
    private final Duration retryDelay;

    public ObjectLifecycle(
            ObjectRepository objects, BucketRepository buckets, StorageBackends storage, MeterRegistry metrics,
            @Value("${liteoss.storage.failure-retry}") Duration retryDelay) {
        this.objects = objects;
        this.buckets = buckets;
        this.storage = storage;
        this.metrics = metrics;
        this.retryDelay = retryDelay;
    }

    @Transactional
    public Long reserve(Long userId, Long bucketId, String key, String contentType, FileChecksum checksum) {
        var bucket = buckets.findForUpdateByIdAndUser_Id(bucketId, userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Bucket not found"));
        String storageKey = bucketId + "/" + UUID.randomUUID();
        var object = new StoredObject(bucket, key, contentType, checksum.size(), checksum.sha256(),
                storageKey, storage.active(), now().plus(UPLOAD_REPAIR_DELAY));
        try {
            return objects.saveAndFlush(object).getId();
        } catch (DataIntegrityViolationException exception) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Object key already exists in this bucket");
        }
    }

    @Transactional
    public StoredObject commitUpload(Long id, Path stagedFile) {
        var object = objects.findForUpdateById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "Upload reservation expired"));
        if (object.getState() != ObjectState.UPLOADING) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Upload reservation is no longer active");
        }
        try {
            storage.get(object.getStorageBackend()).put(object.getStorageKey(), stagedFile, object.getEtag());
        } catch (IOException exception) {
            metrics.counter("liteoss.storage.failures", "operation", "put").increment();
            logger.warn("Object write failed, repair scheduled objectId={}", id, exception);
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Object storage write failed");
        }
        object.finishUpload();
        return object;
    }

    @Transactional
    public Long markDeleting(Long userId, Long bucketId, String key) {
        var object = objects.findForUpdateByBucket_IdAndBucket_User_IdAndObjectKey(bucketId, userId, key)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Object not found"));
        if (object.getState() == ObjectState.UPLOADING) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Object upload is still being finalized");
        }
        if (object.getState() == ObjectState.READY) {
            object.beginDelete(now());
        }
        return object.getId();
    }

    @Transactional
    public boolean finishDeletion(Long id) {
        var object = objects.findForUpdateById(id).orElse(null);
        return object == null || (object.getState() == ObjectState.DELETING && remove(object));
    }

    @Transactional
    public boolean repairNext() {
        var object = objects.lockNextRepair(now()).orElse(null);
        if (object == null || !remove(object)) {
            return false;
        }
        metrics.counter("liteoss.storage.repairs", "state", object.getState().name()).increment();
        logger.info("Object repair completed objectId={} state={}", object.getId(), object.getState());
        return true;
    }

    private boolean remove(StoredObject object) {
        try {
            storage.get(object.getStorageBackend()).delete(object.getStorageKey());
        } catch (IOException | IllegalStateException exception) {
            metrics.counter("liteoss.storage.failures", "operation", "delete").increment();
            logger.warn("Object cleanup deferred objectId={}", object.getId(), exception);
            object.retryAt(now().plus(retryDelay));
            return false;
        }
        objects.delete(object);
        return true;
    }

    private static LocalDateTime now() {
        return LocalDateTime.now(ZoneOffset.UTC);
    }
}
