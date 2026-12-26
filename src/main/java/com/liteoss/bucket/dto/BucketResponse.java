package com.liteoss.bucket.dto;

import java.time.LocalDateTime;

public record BucketResponse(Long id, String name, LocalDateTime createdAt) {
}
