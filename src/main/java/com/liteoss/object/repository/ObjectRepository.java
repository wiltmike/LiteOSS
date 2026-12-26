package com.liteoss.object.repository;

import com.liteoss.object.entity.StoredObject;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ObjectRepository extends JpaRepository<StoredObject, Long> {
    boolean existsByBucket_IdAndObjectKey(Long bucketId, String objectKey);
    Optional<StoredObject> findByBucket_IdAndBucket_User_IdAndObjectKey(
            Long bucketId, Long userId, String objectKey);
    List<StoredObject> findAllByBucket_IdAndBucket_User_IdOrderByCreatedAtDesc(Long bucketId, Long userId);
}
