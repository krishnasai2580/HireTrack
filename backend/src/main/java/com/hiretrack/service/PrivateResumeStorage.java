package com.hiretrack.service;

import com.hiretrack.entity.StudentProfile;

import com.hiretrack.exception.InvalidOperationException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.Locale;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

/** Private PDF resume storage backed by the local filesystem or a private object store. */
@Component
public class PrivateResumeStorage {
    public static final long MAX_FILE_SIZE = StudentProfile.MAX_RESUME_FILE_SIZE;
    private static final String R2_PREFIX = "resumes";
    private final Path root;
    private final PrivateObjectStore remote;

    @Autowired
    public PrivateResumeStorage(
            @Value("${hiretrack.resume.storage-dir:${hiretrack.company-documents.storage-dir:./private-company-documents}/resumes}") String directory,
            @Value("${hiretrack.storage.provider:local}") String provider,
            ObjectProvider<PrivateObjectStore> remoteObjectStore) {
        root = Path.of(directory).toAbsolutePath().normalize();
        this.remote = selectRemote(provider, remoteObjectStore);
    }

    /** Local-only constructor retained for isolated storage tests and callers. */
    public PrivateResumeStorage(String directory) {
        root = Path.of(directory).toAbsolutePath().normalize();
        this.remote = null;
    }

    public StoredResume store(MultipartFile upload) {
        if (upload == null || upload.isEmpty()) throw new InvalidOperationException("Choose a PDF resume to upload.");
        if (upload.getSize() > MAX_FILE_SIZE) throw new InvalidOperationException("Resumes must be 5 MB or smaller.");
        String filename = safeFilename(upload.getOriginalFilename());
        if (!filename.toLowerCase(Locale.ROOT).endsWith(".pdf")) {
            throw new InvalidOperationException("Resume files must use the .pdf extension.");
        }
        byte[] content;
        try {
            content = upload.getBytes().clone();
        } catch (IOException exception) {
            throw new ResumeStorageException();
        }
        try {
            if (content.length == 0 || content.length > MAX_FILE_SIZE) {
                throw new InvalidOperationException("Resumes must be non-empty and 5 MB or smaller.");
            }
            if (upload.getContentType() == null || !"application/pdf".equalsIgnoreCase(upload.getContentType().trim())
                    || !isPdf(content)) {
                throw new InvalidOperationException("The resume must be a valid PDF file.");
            }
            String key = UUID.randomUUID().toString();
            if (remote != null) {
                remote.put(R2_PREFIX, key, content, "application/pdf");
            } else {
                Files.createDirectories(root);
                Files.write(resolve(key), content, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
            }
            return new StoredResume(key, filename, "application/pdf", content.length, checksum(content));
        } catch (InvalidOperationException exception) {
            throw exception;
        } catch (IOException exception) {
            throw new ResumeStorageException();
        } catch (RuntimeException exception) {
            throw new ResumeStorageException();
        } finally {
            Arrays.fill(content, (byte) 0);
        }
    }

    public byte[] read(String key) {
        try {
            UUID.fromString(key);
            return remote != null ? remote.read(R2_PREFIX, key) : Files.readAllBytes(resolve(key));
        } catch (RuntimeException | IOException exception) { throw new ResumeStorageException(); }
    }

    public void delete(String key) {
        try {
            UUID.fromString(key);
            if (remote != null) remote.delete(R2_PREFIX, key);
            else Files.deleteIfExists(resolve(key));
        } catch (RuntimeException | IOException exception) { throw new ResumeStorageException(); }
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
        if (!file.startsWith(root)) throw new IllegalArgumentException("Invalid private storage key.");
        return file;
    }

    private static String safeFilename(String raw) {
        if (raw == null || raw.isBlank() || raw.length() > 255 || raw.chars().anyMatch(Character::isISOControl)) {
            throw new InvalidOperationException("The resume filename is invalid.");
        }
        String basename = raw.replace('\\', '/');
        basename = basename.substring(basename.lastIndexOf('/') + 1);
        if (basename.isBlank() || basename.equals(".") || basename.equals("..")) {
            throw new InvalidOperationException("The resume filename is invalid.");
        }
        return basename;
    }

    /** Rejects signature-only spoofing: require a PDF header, structural markers and a terminal EOF marker. */
    private static boolean isPdf(byte[] content) {
        if (content.length < 16 || content[0] != '%' || content[1] != 'P' || content[2] != 'D'
                || content[3] != 'F' || content[4] != '-') return false;
        String sample = new String(content, StandardCharsets.ISO_8859_1);
        int eof = sample.lastIndexOf("%%EOF");
        return eof > 8 && sample.contains(" obj")
                && (sample.contains("/Type /Page") || sample.contains("/Type/Page") || sample.contains("/Type /Catalog"))
                && sample.substring(eof).trim().equals("%%EOF");
    }

    private static String checksum(byte[] content) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content)); }
        catch (java.security.NoSuchAlgorithmException exception) { throw new IllegalStateException("SHA-256 is unavailable.", exception); }
    }

    public record StoredResume(String storageKey, String filename, String contentType, long fileSize, String checksum) { }
    public static final class ResumeStorageException extends RuntimeException {
        public ResumeStorageException() { super("Resume storage is temporarily unavailable."); }
    }
}
