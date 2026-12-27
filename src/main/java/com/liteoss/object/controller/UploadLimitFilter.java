package com.liteoss.object.controller;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.concurrent.Semaphore;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.web.filter.OncePerRequestFilter;

public class UploadLimitFilter extends OncePerRequestFilter {

    private final Semaphore slots;
    private final PathPatternRequestMatcher upload =
            PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.POST, "/api/buckets/{bucketId}/objects");

    public UploadLimitFilter(int maxConcurrentUploads) {
        if (maxConcurrentUploads < 1) {
            throw new IllegalArgumentException("The concurrent upload limit must be positive");
        }
        slots = new Semaphore(maxConcurrentUploads);
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !upload.matches(request);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (!slots.tryAcquire()) {
            response.setHeader("Retry-After", "2");
            response.sendError(HttpStatus.TOO_MANY_REQUESTS.value(), "Too many concurrent uploads");
            return;
        }
        try {
            chain.doFilter(request, response);
        } finally {
            slots.release();
        }
    }
}
