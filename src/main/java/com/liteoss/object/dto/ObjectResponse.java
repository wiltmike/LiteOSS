package com.liteoss.object.dto;

import java.time.LocalDateTime;

public record ObjectResponse(
        String key,
        String contentType,
        long sizeBytes,
        String etag,
        LocalDateTime createdAt
) {
}
