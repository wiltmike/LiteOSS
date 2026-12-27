package com.liteoss.object.service;

import com.liteoss.bucket.repository.BucketRepository;
import com.liteoss.object.dto.ObjectDownload;
import com.liteoss.object.dto.ObjectPage;
import com.liteoss.object.dto.ObjectResponse;
import com.liteoss.object.entity.ObjectState;
import com.liteoss.object.entity.StoredObject;
import com.liteoss.object.repository.ObjectRepository;
import com.liteoss.object.storage.FileChecksum;
import com.liteoss.object.storage.StorageBackends;
import io.micrometer.core.instrument.MeterRegistry;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.InputStreamResource;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ObjectService {

    private static final Logger logger = LoggerFactory.getLogger(ObjectService.class);
    private final BucketRepository buckets;
    private final ObjectRepository objects;
    private final StorageBackends storage;
    private final ObjectLifecycle lifecycle;
    private final MeterRegistry metrics;

    public ObjectService(BucketRepository buckets, ObjectRepository objects, StorageBackends storage,
            ObjectLifecycle lifecycle, MeterRegistry metrics) {
        this.buckets = buckets;
        this.objects = objects;
        this.storage = storage;
        this.lifecycle = lifecycle;
        this.metrics = metrics;
    }

    @Transactional(readOnly = true)
    public List<ObjectResponse> list(Long userId, Long bucketId) {
        requireOwnedBucket(userId, bucketId);
        var results = objects.findAllByBucket_IdAndBucket_User_IdAndStateOrderByCreatedAtDesc(
                bucketId, userId, ObjectState.READY, PageRequest.of(0, 1001));
        if (results.size() > 1000) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT, "Use the paginated object list");
        }
        return results.stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public ObjectPage page(Long userId, Long bucketId, Long before, int limit) {
        if (limit < 1 || limit > 200 || (before != null && before < 1)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid object page parameters");
        }
        requireOwnedBucket(userId, bucketId);
        List<StoredObject> results = objects.findAllByBucket_IdAndStateAndIdLessThanOrderByIdDesc(
                bucketId, ObjectState.READY, before == null ? Long.MAX_VALUE : before, PageRequest.of(0, limit + 1));
        Long next = results.size() > limit ? results.get(limit - 1).getId() : null;
        return new ObjectPage(results.stream().limit(limit).map(this::toResponse).toList(), next);
    }

    public ObjectResponse upload(Long userId, Long bucketId, String key, MultipartFile file) {
        validateKey(key);
        if (key.chars().anyMatch(Character::isISOControl)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Object key contains a control character");
        }
        requireOwnedBucket(userId, bucketId);
        String contentType = file.getContentType();
        if (contentType != null && contentType.length() > 255) {
            contentType = null;
        }
        Path stagedFile = null;
        try {
            stagedFile = Files.createTempFile("liteoss-stage-", ".upload");
            FileChecksum checksum;
            try (var input = file.getInputStream(); var output = Files.newOutputStream(stagedFile)) {
                checksum = FileChecksum.copy(input, output);
            }
            Long id = lifecycle.reserve(userId, bucketId, key, contentType, checksum);
            StoredObject object = lifecycle.commitUpload(id, stagedFile);
            metrics.counter("liteoss.objects.uploaded").increment();
            logger.info("Object uploaded userId={} bucketId={} objectId={} bytes={}", userId, bucketId, id, checksum.size());
            return toResponse(object);
        } catch (IOException exception) {
            logger.warn("Upload staging failed userId={} bucketId={}", userId, bucketId, exception);
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Unable to stage object");
        } finally {
            if (stagedFile != null) {
                try {
                    Files.deleteIfExists(stagedFile);
                } catch (IOException exception) {
                    logger.warn("Could not remove a staging file", exception);
                }
            }
        }
    }

    public ObjectDownload download(Long userId, Long bucketId, String key) {
        validateKey(key);
        var object = objects.findByBucket_IdAndBucket_User_IdAndObjectKeyAndState(
                        bucketId, userId, key, ObjectState.READY)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Object not found"));
        try {
            return new ObjectDownload(object.getObjectKey(), object.getContentType(), object.getSizeBytes(),
                    new InputStreamResource(storage.get(object.getStorageBackend()).open(object.getStorageKey())));
        } catch (IOException exception) {
            metrics.counter("liteoss.storage.failures", "operation", "get").increment();
            logger.warn("Object content unavailable objectId={}", object.getId(), exception);
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Object content is unavailable");
        }
    }

    public void delete(Long userId, Long bucketId, String key) {
        validateKey(key);
        Long id = lifecycle.markDeleting(userId, bucketId, key);
        if (!lifecycle.finishDeletion(id)) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Object deletion queued for retry");
        }
        metrics.counter("liteoss.objects.deleted").increment();
        logger.info("Object deleted userId={} bucketId={} objectId={}", userId, bucketId, id);
    }

    private void requireOwnedBucket(Long userId, Long bucketId) {
        buckets.findByIdAndUser_Id(bucketId, userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Bucket not found"));
    }

    private void validateKey(String key) {
        if (key == null || key.isBlank() || key.length() > 512) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid object key");
        }
    }

    private ObjectResponse toResponse(StoredObject object) {
        return new ObjectResponse(
                object.getObjectKey(), object.getContentType(), object.getSizeBytes(),
                object.getEtag(), object.getCreatedAt());
    }
}
