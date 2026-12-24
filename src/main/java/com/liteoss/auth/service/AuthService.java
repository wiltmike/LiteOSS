package com.liteoss.auth.service;

import com.liteoss.auth.dto.AuthResponse;
import com.liteoss.auth.dto.LoginRequest;
import com.liteoss.user.entity.User;
import com.liteoss.user.repository.UserRepository;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AuthService {

    private static final String TOKEN_KEY_PREFIX = "liteoss:auth:token:";
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final StringRedisTemplate redisTemplate;
    private final Duration tokenTtl;

    public AuthService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            StringRedisTemplate redisTemplate,
            @Value("${liteoss.auth.token-ttl:30m}") Duration tokenTtl) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.redisTemplate = redisTemplate;
        this.tokenTtl = tokenTtl;
    }

    public AuthResponse login(LoginRequest request) {
        User user = userRepository.findByUsername(request.username())
                .orElseThrow(this::invalidCredentials);
        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw invalidCredentials();
        }

        byte[] tokenBytes = new byte[32];
        SECURE_RANDOM.nextBytes(tokenBytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(tokenBytes);
        redisTemplate.opsForValue().set(TOKEN_KEY_PREFIX + token, user.getId().toString(), tokenTtl);

        Instant expiresAt = Instant.now().plus(tokenTtl);
        return new AuthResponse(token, "Bearer", tokenTtl.toSeconds(), expiresAt);
    }

    public void logout(String token) {
        if (token != null && !token.isBlank()) {
            redisTemplate.delete(TOKEN_KEY_PREFIX + token);
        }
    }

    public static String tokenKey(String token) {
        return TOKEN_KEY_PREFIX + token;
    }

    private ResponseStatusException invalidCredentials() {
        return new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid username or password");
    }
}
