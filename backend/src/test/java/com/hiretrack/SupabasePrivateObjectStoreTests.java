package com.hiretrack;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hiretrack.service.SupabasePrivateObjectStore;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import software.amazon.awssdk.core.ResponseBytes;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.DeleteObjectResponse;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectResponse;

class SupabasePrivateObjectStoreTests {
    private final RecordingS3Client recording = new RecordingS3Client();
    private final SupabasePrivateObjectStore storage = new SupabasePrivateObjectStore(recording.client(), "hiretrack-private-files");
    private final String key = UUID.randomUUID().toString();

    @Test
    void writesReadsAndDeletesPrivateNamespacedObjectsWithoutAcl() {
        byte[] content = {1, 2, 3};
        recording.readBytes = content.clone();

        storage.put("resumes", key, content, "application/pdf");
        assertThat(storage.read("resumes", key)).containsExactly(content);
        assertThat(recording.put.bucket()).isEqualTo("hiretrack-private-files");
        assertThat(recording.put.key()).isEqualTo("resumes/" + key);
        assertThat(recording.put.contentType()).isEqualTo("application/pdf");
        assertThat(recording.put.acl()).isNull();
        assertThat(recording.get.key()).isEqualTo("resumes/" + key);

        storage.put("verification-documents", key, content, "image/png");
        assertThat(recording.put.bucket()).isEqualTo("hiretrack-private-files");
        assertThat(recording.put.key()).isEqualTo("verification-documents/" + key);
        assertThat(recording.put.contentType()).isEqualTo("image/png");
        assertThat(recording.put.acl()).isNull();
        recording.readBytes = new byte[] {4, 5};
        assertThat(storage.read("verification-documents", key)).containsExactly(4, 5);
        storage.delete("verification-documents", key);

        assertThat(recording.get.key()).isEqualTo("verification-documents/" + key);
        assertThat(recording.delete.bucket()).isEqualTo("hiretrack-private-files");
        assertThat(recording.delete.key()).isEqualTo("verification-documents/" + key);
    }

    @Test
    void rejectsUnsupportedPrefixesAndNonUuidKeys() {
        assertThatThrownBy(() -> storage.put("public", key, new byte[] {1}, "application/pdf"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> storage.read("resumes", "../file.pdf"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private static final class RecordingS3Client implements InvocationHandler {
        private PutObjectRequest put;
        private GetObjectRequest get;
        private DeleteObjectRequest delete;
        private byte[] readBytes = new byte[0];

        S3Client client() {
            return (S3Client) Proxy.newProxyInstance(S3Client.class.getClassLoader(),
                    new Class<?>[] {S3Client.class}, this);
        }

        @Override
        public Object invoke(Object proxy, java.lang.reflect.Method method, Object[] args) {
            return switch (method.getName()) {
                case "putObject" -> { put = (PutObjectRequest) args[0]; yield PutObjectResponse.builder().build(); }
                case "getObjectAsBytes" -> {
                    get = (GetObjectRequest) args[0];
                    yield ResponseBytes.fromByteArray(GetObjectResponse.builder().build(), readBytes);
                }
                case "deleteObject" -> { delete = (DeleteObjectRequest) args[0]; yield DeleteObjectResponse.builder().build(); }
                case "close" -> null;
                case "toString" -> "RecordingS3Client";
                case "hashCode" -> System.identityHashCode(proxy);
                case "equals" -> proxy == args[0];
                default -> throw new UnsupportedOperationException("Unexpected S3 client method.");
            };
        }
    }
}
