package com.liteoss.object.entity;

import com.liteoss.bucket.entity.Bucket;
import com.liteoss.object.storage.StorageBackend;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.LocalDateTime;

@Entity
@Table(name = "objects", uniqueConstraints = {
        @UniqueConstraint(name = "uq_objects_bucket_key", columnNames = {"bucket_id", "object_key"})
})
public class StoredObject {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "bucket_id", nullable = false)
    private Bucket bucket;

    @Column(name = "object_key", nullable = false, length = 512)
    private String objectKey;

    @Column(name = "content_type", length = 255)
    private String contentType;

    @Column(name = "size_bytes", nullable = false)
    private Long sizeBytes;

    @Column(length = 128)
    private String etag;

    @Column(name = "storage_key", nullable = false, length = 1024)
    private String storageKey;

    @Enumerated(EnumType.STRING)
    @Column(name = "storage_backend", nullable = false, length = 16)
    private StorageBackend storageBackend;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private ObjectState state;

    @Column(name = "repair_at")
    private LocalDateTime repairAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    protected StoredObject() {
    }

    public StoredObject(
            Bucket bucket, String objectKey, String contentType, long sizeBytes, String etag, String storageKey,
            StorageBackend storageBackend, LocalDateTime repairAt) {
        this.bucket = bucket;
        this.objectKey = objectKey;
        this.contentType = contentType;
        this.sizeBytes = sizeBytes;
        this.etag = etag;
        this.storageKey = storageKey;
        this.storageBackend = storageBackend;
        this.state = ObjectState.UPLOADING;
        this.repairAt = repairAt;
    }

    @PrePersist
    void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = LocalDateTime.now();
    }

    public void finishUpload() {
        if (state != ObjectState.UPLOADING) {
            throw new IllegalStateException("Object is not uploading");
        }
        state = ObjectState.READY;
        repairAt = null;
    }

    public void beginDelete(LocalDateTime now) {
        state = ObjectState.DELETING;
        repairAt = now;
    }

    public void retryAt(LocalDateTime time) {
        repairAt = time;
    }

    public void migrateToS3() {
        storageBackend = StorageBackend.S3;
    }

    public StorageBackend getStorageBackend() { return storageBackend; }
    public ObjectState getState() { return state; }
    public LocalDateTime getRepairAt() { return repairAt; }
    public Long getId() { return id; }
    public Bucket getBucket() { return bucket; }
    public String getObjectKey() { return objectKey; }
    public String getContentType() { return contentType; }
    public Long getSizeBytes() { return sizeBytes; }
    public String getEtag() { return etag; }
    public String getStorageKey() { return storageKey; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
