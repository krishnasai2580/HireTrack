package com.hiretrack.service;

import java.util.Objects;
import java.util.UUID;
import software.amazon.awssdk.core.ResponseBytes;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

/** Private Supabase Storage access through its S3-compatible API. */
public final class SupabasePrivateObjectStore implements PrivateObjectStore {
    private final S3Client client;
    private final String bucket;

    public SupabasePrivateObjectStore(S3Client client, String bucket) {
        this.client = Objects.requireNonNull(client);
        if (bucket == null || bucket.isBlank()) throw new IllegalArgumentException("A private storage bucket is required.");
        this.bucket = bucket.trim();
    }

    @Override
    public void put(String prefix, String key, byte[] content, String contentType) {
        client.putObject(PutObjectRequest.builder()
                .bucket(bucket)
                .key(objectKey(prefix, key))
                .contentType(contentType)
                .build(), RequestBody.fromBytes(content));
    }

    @Override
    public byte[] read(String prefix, String key) {
        ResponseBytes<GetObjectResponse> result = client.getObjectAsBytes(GetObjectRequest.builder()
                .bucket(bucket)
                .key(objectKey(prefix, key))
                .build());
        return result.asByteArray();
    }

    @Override
    public void delete(String prefix, String key) {
        client.deleteObject(DeleteObjectRequest.builder()
                .bucket(bucket)
                .key(objectKey(prefix, key))
                .build());
    }

    private static String objectKey(String prefix, String key) {
        if (!"resumes".equals(prefix) && !"verification-documents".equals(prefix)) {
            throw new IllegalArgumentException("Unsupported private object namespace.");
        }
        UUID.fromString(key);
        return prefix + "/" + key;
    }
}
