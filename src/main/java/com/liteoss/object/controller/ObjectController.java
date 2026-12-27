package com.liteoss.object.controller;

import com.liteoss.object.dto.ObjectDownload;
import com.liteoss.object.dto.ObjectPage;
import com.liteoss.object.dto.ObjectResponse;
import com.liteoss.object.service.ObjectService;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/buckets/{bucketId}/objects")
public class ObjectController {

    private final ObjectService objectService;

    public ObjectController(ObjectService objectService) {
        this.objectService = objectService;
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ObjectResponse> upload(
            @AuthenticationPrincipal String userId,
            @PathVariable Long bucketId,
            @RequestParam String key,
            @RequestPart("file") MultipartFile file) {
        ObjectResponse object = objectService.upload(Long.valueOf(userId), bucketId, key, file);
        return ResponseEntity.status(HttpStatus.CREATED).body(object);
    }

    @GetMapping
    public List<ObjectResponse> list(
            @AuthenticationPrincipal String userId,
            @PathVariable Long bucketId) {
        return objectService.list(Long.valueOf(userId), bucketId);
    }

    @GetMapping("/page")
    public ObjectPage page(
            @AuthenticationPrincipal String userId,
            @PathVariable Long bucketId,
            @RequestParam(required = false) Long before,
            @RequestParam(defaultValue = "50") int limit) {
        return objectService.page(Long.valueOf(userId), bucketId, before, limit);
    }

    @GetMapping("/content")
    public ResponseEntity<InputStreamResource> download(
            @AuthenticationPrincipal String userId,
            @PathVariable Long bucketId,
            @RequestParam String key) {
        ObjectDownload download = objectService.download(Long.valueOf(userId), bucketId, key);
        MediaType contentType = resolveContentType(download.contentType());
        ContentDisposition disposition = ContentDisposition.attachment()
                .filename(download.key().replaceAll("\\p{Cc}", "_"), StandardCharsets.UTF_8)
                .build();
        return ResponseEntity.ok()
                .contentType(contentType)
                .contentLength(download.sizeBytes())
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .body(download.resource());
    }

    @DeleteMapping
    public ResponseEntity<Void> delete(
            @AuthenticationPrincipal String userId,
            @PathVariable Long bucketId,
            @RequestParam String key) {
        objectService.delete(Long.valueOf(userId), bucketId, key);
        return ResponseEntity.noContent().build();
    }

    private MediaType resolveContentType(String value) {
        if (value == null || value.isBlank()) {
            return MediaType.APPLICATION_OCTET_STREAM;
        }
        try {
            return MediaType.parseMediaType(value);
        } catch (IllegalArgumentException exception) {
            return MediaType.APPLICATION_OCTET_STREAM;
        }
    }
}
