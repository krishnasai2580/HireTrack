package com.hiretrack.config;

import com.hiretrack.service.SupabasePrivateObjectStore;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;

@Configuration
@ConditionalOnProperty(prefix = "hiretrack.storage", name = "provider", havingValue = "supabase")
public class SupabaseStorageConfiguration {

    @Bean(destroyMethod = "close")
    S3Client supabaseS3Client(
            @Value("${hiretrack.supabase.endpoint:}") String configuredEndpoint,
            @Value("${hiretrack.supabase.region:}") String region,
            @Value("${hiretrack.supabase.access-key-id:}") String accessKeyId,
            @Value("${hiretrack.supabase.secret-access-key:}") String secretAccessKey) {
        if (region.isBlank() || accessKeyId.isBlank() || secretAccessKey.isBlank()) {
            throw new IllegalStateException("Supabase storage requires a region and S3 access credentials.");
        }
        URI endpoint = validateEndpoint(configuredEndpoint);
        try {
            return S3Client.builder()
                    .endpointOverride(endpoint)
                    .region(Region.of(region.trim()))
                    .credentialsProvider(StaticCredentialsProvider.create(
                            AwsBasicCredentials.create(accessKeyId, secretAccessKey)))
                    .serviceConfiguration(s3Configuration())
                    .build();
        } catch (RuntimeException exception) {
            // Avoid exposing SDK details that may include request or endpoint metadata.
            throw new IllegalStateException("Supabase S3 client configuration is invalid.");
        }
    }

    @Bean
    SupabasePrivateObjectStore supabasePrivateObjectStore(
            S3Client supabaseS3Client,
            @Value("${hiretrack.supabase.bucket-name:}") String bucketName) {
        if (bucketName.isBlank()) throw new IllegalStateException("Supabase storage requires a bucket name.");
        return new SupabasePrivateObjectStore(supabaseS3Client, bucketName.trim());
    }

    static S3Configuration s3Configuration() {
        return S3Configuration.builder().pathStyleAccessEnabled(true).build();
    }

    static URI validateEndpoint(String value) {
        try {
            URI uri = new URI(value == null ? "" : value.trim());
            String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
            boolean validHost = host.matches("[a-z0-9-]+\\.supabase\\.co")
                    || host.matches("[a-z0-9-]+\\.storage\\.supabase\\.co");
            if (!"https".equalsIgnoreCase(uri.getScheme()) || !validHost
                    || !"/storage/v1/s3".equals(uri.getPath())
                    || (uri.getPort() != -1 && uri.getPort() != 443)
                    || uri.getUserInfo() != null || uri.getQuery() != null || uri.getFragment() != null) {
                throw new IllegalStateException("Supabase endpoint must be the HTTPS S3 endpoint from Storage settings.");
            }
            return uri;
        } catch (URISyntaxException exception) {
            throw new IllegalStateException("Supabase S3 endpoint is invalid.");
        }
    }
}
