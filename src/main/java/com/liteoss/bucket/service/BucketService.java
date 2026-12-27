package com.liteoss.bucket.service;

import com.liteoss.bucket.dto.BucketResponse;
import com.liteoss.bucket.dto.CreateBucketRequest;
import com.liteoss.bucket.entity.Bucket;
import com.liteoss.bucket.repository.BucketRepository;
import com.liteoss.object.repository.ObjectRepository;
import com.liteoss.user.entity.User;
import com.liteoss.user.repository.UserRepository;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class BucketService {

    private final BucketRepository bucketRepository;
    private final UserRepository userRepository;
    private final ObjectRepository objectRepository;

    public BucketService(
            BucketRepository bucketRepository,
            UserRepository userRepository,
            ObjectRepository objectRepository) {
        this.bucketRepository = bucketRepository;
        this.userRepository = userRepository;
        this.objectRepository = objectRepository;
    }

    @Transactional
    public BucketResponse create(Long userId, CreateBucketRequest request) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User not found"));
        if (bucketRepository.existsByUser_IdAndName(userId, request.name())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Bucket name already exists for this user");
        }
        try {
            return toResponse(bucketRepository.saveAndFlush(new Bucket(user, request.name())));
        } catch (DataIntegrityViolationException exception) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Bucket name already exists for this user");
        }
    }

    @Transactional(readOnly = true)
    public List<BucketResponse> listForUser(Long userId) {
        return bucketRepository.findAllByUser_IdOrderByCreatedAtDesc(userId).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public void deleteEmptyBucket(Long userId, Long bucketId) {
        Bucket bucket = bucketRepository.findForUpdateByIdAndUser_Id(bucketId, userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Bucket not found"));
        if (objectRepository.existsByBucket_Id(bucketId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Bucket is not empty");
        }
        try {
            bucketRepository.delete(bucket);
            bucketRepository.flush();
        } catch (DataIntegrityViolationException exception) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Bucket is not empty");
        }
    }

    private BucketResponse toResponse(Bucket bucket) {
        return new BucketResponse(bucket.getId(), bucket.getName(), bucket.getCreatedAt());
    }
}
