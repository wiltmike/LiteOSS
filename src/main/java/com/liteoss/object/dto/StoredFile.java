package com.liteoss.object.dto;

public record StoredFile(String storageKey, long sizeBytes, String etag) {
}
