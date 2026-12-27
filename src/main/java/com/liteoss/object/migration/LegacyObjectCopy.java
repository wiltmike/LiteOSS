package com.liteoss.object.migration;

import com.liteoss.object.entity.ObjectState;
import com.liteoss.object.repository.ObjectRepository;
import com.liteoss.object.storage.FileChecksum;
import com.liteoss.object.storage.LocalObjectStorage;
import com.liteoss.object.storage.StorageBackend;
import com.liteoss.object.storage.StorageBackends;
import java.io.IOException;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Profile("migration")
public class LegacyObjectCopy {

    private final ObjectRepository objects;
    private final LocalObjectStorage local;
    private final StorageBackends storage;

    public LegacyObjectCopy(ObjectRepository objects, LocalObjectStorage local, StorageBackends storage) {
        this.objects = objects;
        this.local = local;
        this.storage = storage;
    }

    @Transactional(rollbackFor = IOException.class)
    public boolean copy(Long id) throws IOException {
        var object = objects.findForUpdateById(id).orElse(null);
        if (object == null || object.getStorageBackend() != StorageBackend.LOCAL) {
            return false;
        }
        if (object.getState() != ObjectState.READY) {
            throw new IllegalStateException("Object " + id + " has unfinished operations, run the old backend's repair first");
        }
        var path = local.path(object.getStorageKey());
        var checksum = FileChecksum.read(path);
        if (checksum.size() != object.getSizeBytes()
                || (object.getEtag() != null && !object.getEtag().equalsIgnoreCase(checksum.sha256()))) {
            throw new IOException("Legacy data does not match metadata for object " + id);
        }
        storage.get(StorageBackend.S3).put(object.getStorageKey(), path, checksum.sha256());
        object.migrateToS3();
        return true;
    }
}
