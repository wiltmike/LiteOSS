package com.liteoss.object.service;

import com.liteoss.bucket.entity.Bucket;
import com.liteoss.bucket.repository.BucketRepository;
import com.liteoss.object.dto.ObjectDownload;
import com.liteoss.object.dto.ObjectResponse;
import com.liteoss.object.dto.StoredFile;
import com.liteoss.object.entity.StoredObject;
import com.liteoss.object.repository.ObjectRepository;
import com.liteoss.object.storage.LocalObjectStorage;
import java.io.IOException;
import java.io.InputStream;
import org.springframework.core.io.InputStreamResource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ObjectService {

    private final BucketRepository bucketRepository;
    private final ObjectRepository objectRepository;
    private final LocalObjectStorage storage;

    public ObjectService(
            BucketRepository bucketRepository, ObjectRepository objectRepository, LocalObjectStorage storage) {
        this.bucketRepository = bucketRepository;
        this.objectRepository = objectRepository;
        this.storage = storage;
    }

    @Transactional(readOnly = true)
    public java.util.List<ObjectResponse> list(Long userId, Long bucketId) {
        findOwnedBucket(userId, bucketId);
        return objectRepository.findAllByBucket_IdAndBucket_User_IdOrderByCreatedAtDesc(bucketId, userId)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public ObjectResponse upload(Long userId, Long bucketId, String objectKey, MultipartFile file) {
        validateKey(objectKey);
        Bucket bucket = findOwnedBucket(userId, bucketId);
        if (objectRepository.existsByBucket_IdAndObjectKey(bucketId, objectKey)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Object key already exists in this bucket");
        }

        StoredFile storedFile;
        try {
            storedFile = storage.store(bucketId, file);
        } catch (IOException exception) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Unable to store object", exception);
        }

        String contentType = file.getContentType();
        if (contentType != null && contentType.length() > 255) {
            contentType = contentType.substring(0, 255);
        }
        StoredObject object = new StoredObject(
                bucket, objectKey, contentType, storedFile.sizeBytes(), storedFile.etag(), storedFile.storageKey());
        try {
            return toResponse(objectRepository.saveAndFlush(object));
        } catch (DataIntegrityViolationException exception) {
            try {
                storage.delete(storedFile.storageKey());
            } catch (IOException cleanupException) {
                exception.addSuppressed(cleanupException);
            }
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Object key already exists in this bucket");
        }
    }

    @Transactional(readOnly = true)
    public ObjectDownload download(Long userId, Long bucketId, String objectKey) {
        validateKey(objectKey);
        StoredObject object = findOwnedObject(userId, bucketId, objectKey);
        try {
            return new ObjectDownload(
                    object.getObjectKey(),
                    object.getContentType(),
                    object.getSizeBytes(),
                    new InputStreamResource(storage.open(object.getStorageKey())));
        } catch (IOException exception) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Stored object file not found", exception);
        }
    }

    @Transactional
    public void delete(Long userId, Long bucketId, String objectKey) {
        validateKey(objectKey);
        StoredObject object = findOwnedObject(userId, bucketId, objectKey);
        try {
            storage.delete(object.getStorageKey());
        } catch (IOException exception) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Unable to delete object file", exception);
        }
        objectRepository.delete(object);
    }

    private Bucket findOwnedBucket(Long userId, Long bucketId) {
        return bucketRepository.findByIdAndUser_Id(bucketId, userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Bucket not found"));
    }

    private StoredObject findOwnedObject(Long userId, Long bucketId, String objectKey) {
        return objectRepository.findByBucket_IdAndBucket_User_IdAndObjectKey(bucketId, userId, objectKey)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Object not found"));
    }

    private void validateKey(String objectKey) {
        if (objectKey == null || objectKey.isBlank() || objectKey.length() > 512) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Object key must be between 1 and 512 characters");
        }
    }

    private ObjectResponse toResponse(StoredObject object) {
        return new ObjectResponse(
                object.getObjectKey(),
                object.getContentType(),
                object.getSizeBytes(),
                object.getEtag(),
                object.getCreatedAt());
    }
}
