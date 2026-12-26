package com.liteoss.bucket.controller;

import com.liteoss.bucket.dto.BucketResponse;
import com.liteoss.bucket.dto.CreateBucketRequest;
import com.liteoss.bucket.service.BucketService;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/buckets")
public class BucketController {

    private final BucketService bucketService;

    public BucketController(BucketService bucketService) {
        this.bucketService = bucketService;
    }

    @PostMapping
    public ResponseEntity<BucketResponse> create(
            @AuthenticationPrincipal String userId,
            @Valid @RequestBody CreateBucketRequest request) {
        BucketResponse bucket = bucketService.create(Long.valueOf(userId), request);
        return ResponseEntity.created(URI.create("/api/buckets/" + bucket.id())).body(bucket);
    }

    @GetMapping
    public List<BucketResponse> list(@AuthenticationPrincipal String userId) {
        return bucketService.listForUser(Long.valueOf(userId));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(
            @AuthenticationPrincipal String userId,
            @PathVariable Long id) {
        bucketService.deleteEmptyBucket(Long.valueOf(userId), id);
        return ResponseEntity.noContent().build();
    }
}
