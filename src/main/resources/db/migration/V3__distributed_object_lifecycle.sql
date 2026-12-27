ALTER TABLE objects
    ADD COLUMN storage_backend VARCHAR(16) NOT NULL DEFAULT 'LOCAL',
    ADD COLUMN state VARCHAR(16) NOT NULL DEFAULT 'READY',
    ADD COLUMN repair_at DATETIME(6) NULL,
    ADD CONSTRAINT ck_objects_storage_backend CHECK (storage_backend IN ('LOCAL', 'S3')),
    ADD CONSTRAINT ck_objects_state CHECK (state IN ('UPLOADING', 'READY', 'DELETING')),
    ADD CONSTRAINT ck_objects_repair_state CHECK ((state = 'READY') = (repair_at IS NULL)),
    ADD INDEX idx_objects_repair (repair_at, id),
    ADD INDEX idx_objects_page (bucket_id, state, id),
    ADD INDEX idx_objects_backend (storage_backend, id);
