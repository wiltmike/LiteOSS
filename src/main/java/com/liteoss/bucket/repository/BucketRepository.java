package com.liteoss.bucket.repository;

import com.liteoss.bucket.entity.Bucket;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

public interface BucketRepository extends JpaRepository<Bucket, Long> {
    boolean existsByUser_IdAndName(Long userId, String name);
    List<Bucket> findAllByUser_IdOrderByCreatedAtDesc(Long userId);
    Optional<Bucket> findByIdAndUser_Id(Long id, Long userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Bucket> findForUpdateByIdAndUser_Id(Long id, Long userId);
}
