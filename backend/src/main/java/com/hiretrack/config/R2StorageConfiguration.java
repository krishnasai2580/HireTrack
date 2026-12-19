package com.hiretrack.config;

import com.hiretrack.service.R2PrivateObjectStore;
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
@ConditionalOnProperty(prefix = "hiretrack.storage", name = "provider", havingValue = "r2")
public class R2StorageConfiguration {

    @Bean(destroyMethod = "close")
    S3Client r2S3Client(
            @Value("${hiretrack.r2.account-id:}") String accountId,
            @Value("${hiretrack.r2.access-key-id:}") String accessKeyId,
            @Value("${hiretrack.r2.secret-access-key:}") String secretAccessKey,
            @Value("${hiretrack.r2.endpoint:}") String configuredEndpoint,
            @Value("${hiretrack.r2.region:auto}") String region) {
        if (accountId.isBlank() || accessKeyId.isBlank() || secretAccessKey.isBlank()) {
            throw new IllegalStateException("R2 storage requires its account ID and access credentials.");
        }
        String endpointText = configuredEndpoint.isBlank()
                ? "https://" + accountId.trim() + ".r2.cloudflarestorage.com"
                : configuredEndpoint.trim();
        URI endpoint = parseSecureR2Endpoint(endpointText, accountId.trim());
        try {
            return S3Client.builder()
                    .endpointOverride(endpoint)
                    .region(Region.of(region.trim()))
                    .credentialsProvider(StaticCredentialsProvider.create(
                            AwsBasicCredentials.create(accessKeyId, secretAccessKey)))
                    .serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(true).build())
                    .build();
        } catch (RuntimeException exception) {
            // Do not include SDK exception details: they may contain endpoint or request metadata.
            throw new IllegalStateException("R2 client configuration is invalid.");
        }
    }

    @Bean
    R2PrivateObjectStore r2PrivateObjectStore(
            S3Client r2S3Client,
            @Value("${hiretrack.r2.bucket-name:}") String bucketName) {
        if (bucketName.isBlank()) throw new IllegalStateException("R2 storage requires a bucket name.");
        return new R2PrivateObjectStore(r2S3Client, bucketName.trim());
    }

    private static URI parseSecureR2Endpoint(String value, String accountId) {
        try {
            URI uri = new URI(value);
            String expectedHost = accountId.toLowerCase(Locale.ROOT) + ".r2.cloudflarestorage.com";
            if (!"https".equalsIgnoreCase(uri.getScheme()) || !expectedHost.equalsIgnoreCase(uri.getHost())
                    || (uri.getPort() != -1 && uri.getPort() != 443)
                    || (uri.getPath() != null && !uri.getPath().isBlank() && !"/".equals(uri.getPath()))
                    || uri.getUserInfo() != null || uri.getQuery() != null || uri.getFragment() != null) {
                throw new IllegalStateException("R2 endpoint must be the HTTPS endpoint for the configured account.");
            }
            return uri;
        } catch (URISyntaxException exception) {
            throw new IllegalStateException("R2 endpoint is invalid.");
        }
    }
}
