package com.hiretrack.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hiretrack.config.R2StorageConfiguration;
import com.hiretrack.service.R2PrivateObjectStore;
import com.hiretrack.service.SupabasePrivateObjectStore;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import software.amazon.awssdk.services.s3.S3Client;

class SupabaseStorageConfigurationTests {
    @Test
    void createsSupabaseBeansOnlyWhenSupabaseProviderIsSelected() {
        new ApplicationContextRunner()
                .withUserConfiguration(SupabaseStorageConfiguration.class)
                .withPropertyValues(
                        "hiretrack.storage.provider=supabase",
                        "hiretrack.supabase.endpoint=https://mnjezjsoctkkybaskxdf.storage.supabase.co/storage/v1/s3",
                        "hiretrack.supabase.region=ap-northeast-1",
                        "hiretrack.supabase.bucket-name=hiretrack-private-files",
                        "hiretrack.supabase.access-key-id=test-access-key",
                        "hiretrack.supabase.secret-access-key=test-secret-key")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasSingleBean(S3Client.class);
                    assertThat(context).hasSingleBean(SupabasePrivateObjectStore.class);
                });
    }

    @Test
    void doesNotCreateSupabaseBeansForLocalProvider() {
        new ApplicationContextRunner()
                .withUserConfiguration(SupabaseStorageConfiguration.class)
                .withPropertyValues("hiretrack.storage.provider=local")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).doesNotHaveBean(S3Client.class);
                    assertThat(context).doesNotHaveBean(SupabasePrivateObjectStore.class);
                });
    }

    @Test
    void existingR2FallbackStillActivatesForR2Provider() {
        new ApplicationContextRunner()
                .withUserConfiguration(R2StorageConfiguration.class)
                .withPropertyValues(
                        "hiretrack.storage.provider=r2",
                        "hiretrack.r2.account-id=test-account",
                        "hiretrack.r2.access-key-id=test-access-key",
                        "hiretrack.r2.secret-access-key=test-secret-key",
                        "hiretrack.r2.bucket-name=private-r2-bucket",
                        "hiretrack.r2.region=auto")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasSingleBean(S3Client.class);
                    assertThat(context).hasSingleBean(R2PrivateObjectStore.class);
                    assertThat(context).doesNotHaveBean(SupabasePrivateObjectStore.class);
                });
    }

    @Test
    void acceptsConfiguredSupabaseS3EndpointAndEnablesPathStyle() {
        var endpoint = SupabaseStorageConfiguration.validateEndpoint(
                "https://mnjezjsoctkkybaskxdf.storage.supabase.co/storage/v1/s3");

        assertThat(endpoint.getScheme()).isEqualTo("https");
        assertThat(endpoint.getPath()).isEqualTo("/storage/v1/s3");
        assertThat(SupabaseStorageConfiguration.s3Configuration().pathStyleAccessEnabled()).isTrue();
    }

    @Test
    void acceptsStandardSupabaseProjectEndpoint() {
        assertThat(SupabaseStorageConfiguration.validateEndpoint(
                "https://mnjezjsoctkkybaskxdf.supabase.co/storage/v1/s3").getHost())
                .isEqualTo("mnjezjsoctkkybaskxdf.supabase.co");
    }

    @Test
    void rejectsNonHttpsWrongPathAndNonSupabaseEndpoint() {
        assertThatThrownBy(() -> SupabaseStorageConfiguration.validateEndpoint(
                "http://mnjezjsoctkkybaskxdf.storage.supabase.co/storage/v1/s3"))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> SupabaseStorageConfiguration.validateEndpoint(
                "https://mnjezjsoctkkybaskxdf.storage.supabase.co/other"))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> SupabaseStorageConfiguration.validateEndpoint(
                "https://example.invalid/storage/v1/s3"))
                .isInstanceOf(IllegalStateException.class);
    }
}
