ALTER TABLE objects
    DROP FOREIGN KEY fk_objects_bucket;

ALTER TABLE objects
    ADD CONSTRAINT fk_objects_bucket_restrict
    FOREIGN KEY (bucket_id) REFERENCES buckets (id) ON DELETE RESTRICT;
