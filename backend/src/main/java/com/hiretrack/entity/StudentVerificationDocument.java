package com.hiretrack.entity;

import java.time.LocalDateTime;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.hibernate.annotations.CreationTimestamp;

@Entity
@Table(name = "student_verification_documents",
        uniqueConstraints = {
                @UniqueConstraint(name = "uq_student_verification_document_type",
                        columnNames = {"verification_request_id", "document_type"}),
                @UniqueConstraint(name = "uq_student_verification_storage_key", columnNames = "storage_key")
        },
        indexes = @Index(name = "idx_student_verification_documents_uploaded",
                columnList = "verification_request_id, uploaded_at"))
public class StudentVerificationDocument {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false, updatable = false)
    private Long id;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "verification_request_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_student_verification_documents_request"))
    @JsonIgnore
    private StudentVerificationRequest verificationRequest;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "document_type", nullable = false, length = 23)
    private VerificationDocumentType documentType;

    @NotBlank
    @Size(max = 512)
    @Column(name = "storage_key", nullable = false, length = 512)
    private String storageKey;

    @NotBlank
    @Size(max = 255)
    @Column(name = "original_filename", nullable = false, length = 255)
    private String originalFilename;

    @NotBlank
    @Size(max = 100)
    @Column(name = "content_type", nullable = false, length = 100)
    private String contentType;

    @NotNull
    @Positive
    @Column(name = "file_size", nullable = false)
    private Long fileSize;

    @NotBlank
    @Size(min = 64, max = 64)
    @Pattern(regexp = "[0-9A-Fa-f]{64}")
    @Column(name = "checksum", nullable = false, length = 64)
    private String checksum;

    @CreationTimestamp
    @Column(name = "uploaded_at", nullable = false, updatable = false)
    private LocalDateTime uploadedAt;

    protected StudentVerificationDocument() {
        // Required by JPA.
    }

    public StudentVerificationDocument(VerificationDocumentType documentType, String storageKey,
            String originalFilename, String contentType, Long fileSize, String checksum) {
        this.documentType = documentType;
        this.storageKey = storageKey;
        this.originalFilename = originalFilename;
        this.contentType = contentType;
        this.fileSize = fileSize;
        this.checksum = checksum;
    }

    void attachTo(StudentVerificationRequest request) {
        if (verificationRequest != null) throw new IllegalStateException("A document can belong to only one verification request.");
        verificationRequest = request;
    }

    public Long getId() { return id; }
    @JsonIgnore public StudentVerificationRequest getVerificationRequest() { return verificationRequest; }
    public VerificationDocumentType getDocumentType() { return documentType; }
    @JsonIgnore public String getStorageKey() { return storageKey; }
    public String getOriginalFilename() { return originalFilename; }
    public String getContentType() { return contentType; }
    public Long getFileSize() { return fileSize; }
    @JsonIgnore public String getChecksum() { return checksum; }
    public LocalDateTime getUploadedAt() { return uploadedAt; }
}
