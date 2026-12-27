package com.liteoss.object.repository;

import com.liteoss.object.entity.ObjectState;
import com.liteoss.object.entity.StoredObject;
import com.liteoss.object.storage.StorageBackend;
import jakarta.persistence.LockModeType;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ObjectRepository extends JpaRepository<StoredObject, Long> {

    boolean existsByBucket_Id(Long bucketId);

    boolean existsByStorageBackend(StorageBackend backend);

    Optional<StoredObject> findByBucket_IdAndBucket_User_IdAndObjectKeyAndState(
            Long bucketId, Long userId, String objectKey, ObjectState state);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<StoredObject> findForUpdateByBucket_IdAndBucket_User_IdAndObjectKey(
            Long bucketId, Long userId, String objectKey);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<StoredObject> findForUpdateById(Long id);

    List<StoredObject> findAllByBucket_IdAndBucket_User_IdAndStateOrderByCreatedAtDesc(
            Long bucketId, Long userId, ObjectState state, Pageable page);

    List<StoredObject> findAllByBucket_IdAndStateAndIdLessThanOrderByIdDesc(
            Long bucketId, ObjectState state, Long before, Pageable page);

    @Query(value = """
            SELECT * FROM objects WHERE repair_at <= :now ORDER BY repair_at, id
            LIMIT 1 FOR UPDATE SKIP LOCKED
            """, nativeQuery = true)
    Optional<StoredObject> lockNextRepair(@Param("now") LocalDateTime now);

    @Query("select o.id from StoredObject o where o.storageBackend = :backend and o.id > :after order by o.id")
    List<Long> findMigrationIds(@Param("backend") StorageBackend backend, @Param("after") Long after, Pageable page);
}
