package com.liteoss.bucket.repository;

import com.liteoss.bucket.entity.Bucket;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BucketRepository extends JpaRepository<Bucket, Long> {
    boolean existsByUser_IdAndName(Long userId, String name);
    List<Bucket> findAllByUser_IdOrderByCreatedAtDesc(Long userId);
    Optional<Bucket> findByIdAndUser_Id(Long id, Long userId);
}
