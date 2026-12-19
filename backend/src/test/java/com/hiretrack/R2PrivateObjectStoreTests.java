package com.hiretrack;

import com.hiretrack.service.R2PrivateObjectStore;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import software.amazon.awssdk.core.ResponseBytes;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.DeleteObjectResponse;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectResponse;

class R2PrivateObjectStoreTests {
    private final RecordingS3Client recording = new RecordingS3Client();
    private final R2PrivateObjectStore storage = new R2PrivateObjectStore(recording.client(), "private-test-bucket");
    private final String key = UUID.randomUUID().toString();

    @Test
    void writesReadsAndDeletesOnlyNamespacedPrivateObjects() {
        byte[] bytes = {1, 2, 3, 4};
        recording.setReadBytes(bytes);

        storage.put("resumes", key, bytes, "application/pdf");
        assertThat(storage.read("resumes", key)).containsExactly(bytes);
        storage.delete("resumes", key);

        assertThat(recording.put.bucket()).isEqualTo("private-test-bucket");
        assertThat(recording.put.key()).isEqualTo("resumes/" + key);
        assertThat(recording.put.contentType()).isEqualTo("application/pdf");
        assertThat(recording.put.acl()).isNull();
        assertThat(recording.get.bucket()).isEqualTo("private-test-bucket");
        assertThat(recording.get.key()).isEqualTo("resumes/" + key);
        assertThat(recording.delete.bucket()).isEqualTo("private-test-bucket");
        assertThat(recording.delete.key()).isEqualTo("resumes/" + key);
    }

    @Test
    void rejectsUnapprovedPrefixesAndNonOpaqueKeys() {
        assertThatThrownBy(() -> storage.put("public", key, new byte[] {1}, "application/pdf"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> storage.read("resumes", "../public.pdf"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private static final class RecordingS3Client implements InvocationHandler {
        private PutObjectRequest put;
        private GetObjectRequest get;
        private DeleteObjectRequest delete;
        private byte[] readBytes = new byte[0];

        software.amazon.awssdk.services.s3.S3Client client() {
            return (software.amazon.awssdk.services.s3.S3Client) Proxy.newProxyInstance(
                    software.amazon.awssdk.services.s3.S3Client.class.getClassLoader(),
                    new Class<?>[] { software.amazon.awssdk.services.s3.S3Client.class }, this);
        }

        void setReadBytes(byte[] bytes) { readBytes = bytes.clone(); }
        PutObjectRequest put() { return put; }
        GetObjectRequest get() { return get; }
        DeleteObjectRequest delete() { return delete; }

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
