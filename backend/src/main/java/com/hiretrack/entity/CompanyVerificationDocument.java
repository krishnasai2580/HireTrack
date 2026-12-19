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
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.hibernate.annotations.CreationTimestamp;

@Entity
@Table(name = "company_verification_documents", indexes = {
        @Index(name = "idx_company_verification_documents_company", columnList = "company_id, uploaded_at"),
        @jakarta.persistence.Index(name = "uq_company_verification_storage_key", columnList = "storage_key", unique = true)
})
public class CompanyVerificationDocument {
    public static final long MAX_FILE_SIZE = 10L * 1024 * 1024;
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false, updatable = false)
    private Long id;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "company_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_company_verification_documents_company"))
    @JsonIgnore
    private Company company;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "document_type", nullable = false, length = 32)
    private CompanyDocumentType documentType;

    @NotBlank
    @Size(max = 36)
    @Column(name = "storage_key", nullable = false, length = 36)
    @JsonIgnore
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
    @Max(10_485_760)
    @Column(name = "file_size", nullable = false)
    private Long fileSize;

    @NotBlank
    @Size(min = 64, max = 64)
    @Pattern(regexp = "[0-9a-f]{64}")
    @Column(name = "checksum", nullable = false, length = 64)
    private String checksum;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "uploaded_by", nullable = false,
            foreignKey = @ForeignKey(name = "fk_company_verification_documents_uploader"))
    @JsonIgnore
    private User uploadedBy;

    @CreationTimestamp
    @Column(name = "uploaded_at", nullable = false, updatable = false)
    private LocalDateTime uploadedAt;

    protected CompanyVerificationDocument() { }

    public CompanyVerificationDocument(Company company, CompanyDocumentType documentType, String storageKey,
            String originalFilename, String contentType, long fileSize, String checksum, User uploadedBy) {
        if (fileSize <= 0 || fileSize > MAX_FILE_SIZE) {
            throw new IllegalArgumentException("Company verification documents must be between 1 byte and 10 MB.");
        }
        if (checksum == null || !checksum.matches("[0-9a-f]{64}")) {
            throw new IllegalArgumentException("Company verification document checksum must be lowercase SHA-256 hex.");
        }
        this.company = company;
        this.documentType = documentType;
        this.storageKey = storageKey;
        this.originalFilename = originalFilename;
        this.contentType = contentType;
        this.fileSize = fileSize;
        this.checksum = checksum;
        this.uploadedBy = uploadedBy;
    }

    public Long getId() { return id; }
    @JsonIgnore public Company getCompany() { return company; }
    public CompanyDocumentType getDocumentType() { return documentType; }
    @JsonIgnore public String getStorageKey() { return storageKey; }
    public String getOriginalFilename() { return originalFilename; }
    public String getContentType() { return contentType; }
    public Long getFileSize() { return fileSize; }
    public String getChecksum() { return checksum; }
    @JsonIgnore public User getUploadedBy() { return uploadedBy; }
    public LocalDateTime getUploadedAt() { return uploadedAt; }
}
