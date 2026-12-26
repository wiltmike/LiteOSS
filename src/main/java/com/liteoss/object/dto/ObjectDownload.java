package com.liteoss.object.dto;

import org.springframework.core.io.InputStreamResource;

public record ObjectDownload(
        String key,
        String contentType,
        long sizeBytes,
        InputStreamResource resource
) {
}
