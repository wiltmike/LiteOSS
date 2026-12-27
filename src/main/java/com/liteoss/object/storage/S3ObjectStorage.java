package com.liteoss.object.storage;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Base64;
import java.util.HexFormat;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.S3Exception;

public class S3ObjectStorage implements ObjectStorage {

    private final S3Client client;
    private final String bucket;

    public S3ObjectStorage(S3Client client, String bucket) {
        this.client = client;
        this.bucket = bucket;
    }

    @Override
    public void put(String key, Path source, String sha256) throws IOException {
        String checksum = Base64.getEncoder().encodeToString(HexFormat.of().parseHex(sha256));
        try {
            client.putObject(request -> request.bucket(bucket).key(objectKey(key))
                    .checksumSHA256(checksum), RequestBody.fromFile(source));
        } catch (SdkException exception) {
            throw new IOException("Object store PUT failed", exception);
        }
    }

    @Override
    public InputStream open(String key) throws IOException {
        try {
            return client.getObject(request -> request.bucket(bucket).key(objectKey(key)));
        } catch (S3Exception exception) {
            if (exception.statusCode() == 404) {
                throw new NoSuchFileException(key);
            }
            throw new IOException("Object store GET failed", exception);
        } catch (SdkException exception) {
            throw new IOException("Object store GET failed", exception);
        }
    }

    @Override
    public void delete(String key) throws IOException {
        try {
            client.deleteObject(request -> request.bucket(bucket).key(objectKey(key))
                    .overrideConfiguration(config -> config.apiCallTimeout(Duration.ofSeconds(12))
                            .apiCallAttemptTimeout(Duration.ofSeconds(5))));
        } catch (SdkException exception) {
            throw new IOException("Object store DELETE failed", exception);
        }
    }

    @Override
    public void checkHealth() throws IOException {
        try {
            client.headBucket(request -> request.bucket(bucket)
                    .overrideConfiguration(config -> config.apiCallTimeout(Duration.ofSeconds(3))
                            .apiCallAttemptTimeout(Duration.ofSeconds(2))));
        } catch (SdkException exception) {
            throw new IOException("Object store bucket is unavailable", exception);
        }
    }

    private String objectKey(String key) {
        return "objects/" + key;
    }
}
