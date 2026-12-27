package com.liteoss.object.storage;

import java.net.URI;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "liteoss.storage.backend", havingValue = "S3")
public class StorageConfiguration {

    @Bean
    S3Client s3Client(
            @Value("${liteoss.storage.s3.region}") String region,
            @Value("${liteoss.storage.s3.endpoint}") String endpoint,
            @Value("${liteoss.storage.s3.path-style}") boolean pathStyle,
            @Value("${liteoss.storage.s3.allow-insecure:false}") boolean allowInsecure) {
        var wireConfiguration = S3Configuration.builder()
                .pathStyleAccessEnabled(pathStyle)
                .expectContinueEnabled(false)
                .chunkedEncodingEnabled(false)
                .build();
        var builder = S3Client.builder().region(Region.of(region)).serviceConfiguration(wireConfiguration)
                .overrideConfiguration(config -> config
                        .apiCallTimeout(Duration.ofSeconds(90))
                        .apiCallAttemptTimeout(Duration.ofSeconds(40)));
        if (!endpoint.isBlank()) {
            URI uri = URI.create(endpoint);
            if (!"https".equalsIgnoreCase(uri.getScheme())
                    && !(allowInsecure && "http".equalsIgnoreCase(uri.getScheme()))) {
                throw new IllegalArgumentException("The S3 endpoint must use https");
            }
            builder.endpointOverride(uri);
        }
        return builder.build();
    }

    @Bean
    S3ObjectStorage s3ObjectStorage(S3Client client, @Value("${liteoss.storage.s3.bucket}") String bucket) {
        if (bucket.isBlank()) {
            throw new IllegalArgumentException("LITEOSS_S3_BUCKET is required for S3 storage");
        }
        return new S3ObjectStorage(client, bucket);
    }
}
