package com.hiretrack.service;

import com.hiretrack.entity.CompanyVerificationDocument;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Locale;
import java.util.UUID;

import com.hiretrack.exception.InvalidOperationException;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

/** Private verification document storage backed by the local filesystem or a private object store. */
@Component
public class PrivateCompanyDocumentStorage {
    public static final long MAX_FILE_SIZE = CompanyVerificationDocument.MAX_FILE_SIZE;
    private static final String R2_PREFIX = "verification-documents";
    private final Path root;
    private final PrivateObjectStore remote;

    @Autowired
    public PrivateCompanyDocumentStorage(
            @Value("${hiretrack.company-documents.storage-dir:./private-company-documents}") String storageDirectory,
            @Value("${hiretrack.storage.provider:local}") String provider,
            ObjectProvider<PrivateObjectStore> remoteObjectStore) {
        root = Path.of(storageDirectory).toAbsolutePath().normalize();
        this.remote = selectRemote(provider, remoteObjectStore);
    }

    /** Local-only constructor retained for isolated storage tests and callers. */
    public PrivateCompanyDocumentStorage(String storageDirectory) {
        root = Path.of(storageDirectory).toAbsolutePath().normalize();
        this.remote = null;
    }

    public StoredDocument store(MultipartFile upload) {
        if (upload == null || upload.isEmpty()) throw new InvalidOperationException("Select a non-empty company document.");
        if (upload.getSize() > MAX_FILE_SIZE) throw new InvalidOperationException("Company documents must be 10 MB or smaller.");
        String filename = safeFilename(upload.getOriginalFilename());
        byte[] content;
        try {
            content = upload.getBytes().clone();
        } catch (IOException exception) {
            throw new DocumentStorageException();
        }
        String detectedType = detectType(content);
        String suppliedType = upload.getContentType();
        if (detectedType == null || suppliedType == null || !detectedType.equalsIgnoreCase(suppliedType.trim())) {
            throw new InvalidOperationException("The file content does not match an accepted PDF, JPEG, or PNG MIME type.");
        }
        validateExtension(filename, detectedType);
        String key = UUID.randomUUID().toString();
        try {
            if (remote != null) {
                remote.put(R2_PREFIX, key, content, detectedType);
            } else {
                Files.createDirectories(root);
                Files.write(resolve(key), content, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
            }
            return new StoredDocument(key, filename, detectedType, content.length, checksum(content));
        } catch (IOException exception) {
            throw new DocumentStorageException();
        } catch (RuntimeException exception) {
            throw new DocumentStorageException();
        } finally {
            java.util.Arrays.fill(content, (byte) 0);
        }
    }

    public byte[] read(String key) {
        try {
            UUID.fromString(key);
            return remote != null ? remote.read(R2_PREFIX, key) : Files.readAllBytes(resolve(key));
        } catch (IOException | RuntimeException exception) {
            throw new DocumentStorageException();
        }
    }

    public void delete(String key) {
        try {
            UUID.fromString(key);
            if (remote != null) remote.delete(R2_PREFIX, key);
            else Files.deleteIfExists(resolve(key));
        } catch (IOException | RuntimeException exception) {
            throw new DocumentStorageException();
        }
    }

    private static PrivateObjectStore selectRemote(String provider, ObjectProvider<PrivateObjectStore> store) {
        if ("local".equalsIgnoreCase(provider)) return null;
        if (!"r2".equalsIgnoreCase(provider) && !"supabase".equalsIgnoreCase(provider)) {
            throw new IllegalStateException("FILE_STORAGE_PROVIDER must be local, r2, or supabase.");
        }
        PrivateObjectStore configured = store.getIfAvailable();
        if (configured == null) throw new IllegalStateException("Private object storage is enabled but not configured.");
        return configured;
    }

    private Path resolve(String key) {
        UUID.fromString(key);
        Path file = root.resolve(key).normalize();
        if (!file.startsWith(root)) throw new IllegalArgumentException("Invalid storage key.");
        return file;
    }

    private static String safeFilename(String raw) {
        if (raw == null || raw.isBlank() || raw.length() > 255 || raw.chars().anyMatch(Character::isISOControl)) {
            throw new InvalidOperationException("The uploaded file name is invalid.");
        }
        String basename = raw.replace('\\', '/');
        basename = basename.substring(basename.lastIndexOf('/') + 1);
        if (basename.isBlank() || basename.equals(".") || basename.equals("..")) {
            throw new InvalidOperationException("The uploaded file name is invalid.");
        }
        return basename;
    }

    private static String detectType(byte[] bytes) {
        if (bytes.length >= 5 && bytes[0] == '%' && bytes[1] == 'P' && bytes[2] == 'D' && bytes[3] == 'F' && bytes[4] == '-') {
            return "application/pdf";
        }
        if (bytes.length >= 8 && (bytes[0] & 0xff) == 0x89 && bytes[1] == 'P' && bytes[2] == 'N' && bytes[3] == 'G'
                && (bytes[4] & 0xff) == 0x0d && (bytes[5] & 0xff) == 0x0a && (bytes[6] & 0xff) == 0x1a
                && (bytes[7] & 0xff) == 0x0a) return "image/png";
        if (bytes.length >= 3 && (bytes[0] & 0xff) == 0xff && (bytes[1] & 0xff) == 0xd8
                && (bytes[2] & 0xff) == 0xff) return "image/jpeg";
        return null;
    }

    private static void validateExtension(String filename, String detectedType) {
        String lower = filename.toLowerCase(Locale.ROOT);
        boolean matches = switch (detectedType) {
            case "application/pdf" -> lower.endsWith(".pdf");
            case "image/jpeg" -> lower.endsWith(".jpg") || lower.endsWith(".jpeg");
            case "image/png" -> lower.endsWith(".png");
            default -> false;
        };
        if (!matches) throw new InvalidOperationException("The file extension does not match its content.");
    }

    private static String checksum(byte[] content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
        } catch (java.security.NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available.", exception);
        }
    }

    public record StoredDocument(String storageKey, String originalFilename, String contentType,
            long fileSize, String checksum) { }

    public static final class DocumentStorageException extends RuntimeException {
        public DocumentStorageException() { super("Company document storage is temporarily unavailable."); }
    }
}
