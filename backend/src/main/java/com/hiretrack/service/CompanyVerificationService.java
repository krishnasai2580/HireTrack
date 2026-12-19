package com.hiretrack.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import com.hiretrack.dto.request.CompanyLegalDetailsRequest;
import com.hiretrack.dto.request.CompanyVerificationRequest;
import com.hiretrack.dto.response.AdminCompanyResponse;
import com.hiretrack.dto.response.CompanyVerificationDocumentResponse;
import com.hiretrack.entity.Company;
import com.hiretrack.entity.CompanyDocumentType;
import com.hiretrack.entity.CompanyVerificationDocument;
import com.hiretrack.entity.User;
import com.hiretrack.entity.UserRole;
import com.hiretrack.entity.VerificationStatus;
import com.hiretrack.exception.ConflictException;
import com.hiretrack.exception.InvalidOperationException;
import com.hiretrack.exception.ResourceNotFoundException;
import com.hiretrack.repository.CompanyRepository;
import com.hiretrack.repository.CompanyVerificationDocumentRepository;
import com.hiretrack.repository.RecruiterProfileRepository;
import com.hiretrack.repository.UserRepository;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
public class CompanyVerificationService {
    private final CompanyRepository companies;
    private final CompanyVerificationDocumentRepository documents;
    private final UserRepository users;
    private final RecruiterProfileRepository recruiters;
    private final PrivateCompanyDocumentStorage storage;

    public CompanyVerificationService(CompanyRepository companies, CompanyVerificationDocumentRepository documents,
            UserRepository users, RecruiterProfileRepository recruiters, PrivateCompanyDocumentStorage storage) {
        this.companies = companies;
        this.documents = documents;
        this.users = users;
        this.recruiters = recruiters;
        this.storage = storage;
    }

    @Transactional
    public AdminCompanyResponse review(Long companyId, Long adminUserId, CompanyVerificationRequest request) {
        Company company = companies.lockById(companyId)
                .orElseThrow(() -> new ResourceNotFoundException("Company not found: " + companyId));
        User reviewer = users.findById(adminUserId).orElseThrow(() -> new ResourceNotFoundException("Admin account not found."));
        if (reviewer.getRole() != UserRole.ADMIN) throw new AccessDeniedException("Only administrators can review companies.");
        VerificationStatus status = request.status();
        if (status != VerificationStatus.VERIFIED && status != VerificationStatus.REJECTED) {
            throw new InvalidOperationException("Company verification status must be VERIFIED or REJECTED.");
        }
        if (status == VerificationStatus.REJECTED && (request.reason() == null || request.reason().isBlank())) {
            throw new InvalidOperationException("A reason is required when rejecting a company.");
        }
        if (request.reason() != null && request.reason().trim().length() > 2000) {
            throw new InvalidOperationException("Review reason must be 2000 characters or fewer.");
        }
        if (company.getVerificationStatus() != VerificationStatus.PENDING) {
            throw new ConflictException("Company verification has already been decided.");
        }
        if (status == VerificationStatus.VERIFIED) {
            requireReviewReady(company);
        }
        company.recordVerificationDecision(status, reviewer, LocalDateTime.now(), request.reason());
        companies.save(company);
        return adminResponse(company);
    }

    @Transactional
    public AdminCompanyResponse updateLegalDetails(Long companyId, CompanyLegalDetailsRequest request) {
        Company company = company(companyId);
        updatePendingLegalDetails(company, request);
        return adminResponse(companies.save(company));
    }

    @Transactional(readOnly = true)
    public AdminCompanyResponse myCompanySubmission(Long recruiterUserId) {
        return adminResponse(recruiterCompany(recruiterUserId));
    }

    @Transactional
    public AdminCompanyResponse updateMyCompanyLegalDetails(Long recruiterUserId, CompanyLegalDetailsRequest request) {
        Company company = recruiterCompany(recruiterUserId);
        updatePendingLegalDetails(company, request);
        return adminResponse(companies.save(company));
    }

    @Transactional(readOnly = true)
    public List<CompanyVerificationDocumentResponse> documents(Long companyId) {
        company(companyId);
        return documents.findAllByCompany_IdOrderByUploadedAtDescIdDesc(companyId).stream().map(this::response).toList();
    }

    @Transactional(readOnly = true)
    public List<CompanyVerificationDocumentResponse> myCompanyDocuments(Long recruiterUserId) {
        Company company = recruiterCompany(recruiterUserId);
        return documents.findAllByCompany_IdOrderByUploadedAtDescIdDesc(company.getId()).stream()
                .map(this::response).toList();
    }

    @Transactional
    public CompanyVerificationDocumentResponse upload(Long companyId, Long uploaderId,
            CompanyDocumentType documentType, MultipartFile file) {
        Company company = company(companyId);
        if (company.getVerificationStatus() != VerificationStatus.PENDING) {
            throw new ConflictException("Documents can be added only while company verification is pending.");
        }
        User uploader = users.findById(uploaderId).orElseThrow(() -> new ResourceNotFoundException("Admin account not found."));
        if (uploader.getRole() != UserRole.ADMIN) throw new AccessDeniedException("Only administrators can upload through this endpoint.");
        return uploadDocument(company, uploader, documentType, file);
    }

    @Transactional
    public CompanyVerificationDocumentResponse uploadMyCompanyDocument(Long recruiterUserId,
            CompanyDocumentType documentType, MultipartFile file) {
        Company company = recruiterCompany(recruiterUserId);
        requirePending(company);
        User uploader = users.findById(recruiterUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Recruiter account not found."));
        return uploadDocument(company, uploader, documentType, file);
    }

    private CompanyVerificationDocumentResponse uploadDocument(Company company, User uploader,
            CompanyDocumentType documentType, MultipartFile file) {
        if (company.getVerificationStatus() != VerificationStatus.PENDING) {
            throw new ConflictException("Documents can be added only while company verification is pending.");
        }
        if (documentType == null) throw new InvalidOperationException("A document type is required.");
        PrivateCompanyDocumentStorage.StoredDocument stored = storage.store(file);
        try {
            CompanyVerificationDocument saved = documents.save(new CompanyVerificationDocument(company, documentType,
                    stored.storageKey(), stored.originalFilename(), stored.contentType(), stored.fileSize(),
                    stored.checksum(), uploader));
            return response(saved);
        } catch (RuntimeException exception) {
            storage.delete(stored.storageKey());
            throw exception;
        }
    }

    @Transactional(readOnly = true)
    public DownloadedCompanyDocument download(Long companyId, Long documentId, Long requestingUserId, String claimedRole) {
        CompanyVerificationDocument document = documents.findByIdAndCompany_Id(documentId, companyId)
                .orElseThrow(() -> new ResourceNotFoundException("Company document not found."));
        if (!document.getCompany().getId().equals(companyId)) {
            throw new ResourceNotFoundException("Company document not found.");
        }
        User user = users.findById(requestingUserId).orElseThrow(() -> new ResourceNotFoundException("User not found."));
        if (user.getRole() == UserRole.ADMIN) {
            // Admins may review evidence across companies.
        } else if (user.getRole() == UserRole.RECRUITER && "RECRUITER".equals(claimedRole)) {
            var recruiter = recruiters.findByUser_Id(requestingUserId)
                    .orElseThrow(() -> new AccessDeniedException("Recruiter company ownership could not be verified."));
            if (!recruiter.getCompany().getId().equals(companyId)) {
                throw new AccessDeniedException("Recruiters may download documents only for their own company.");
            }
        } else {
            throw new AccessDeniedException("You do not have access to this company document.");
        }
        return new DownloadedCompanyDocument(storage.read(document.getStorageKey()),
                document.getContentType(), document.getOriginalFilename());
    }

    public ResponseEntity<byte[]> asDownload(DownloadedCompanyDocument file) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.parseMediaType(file.contentType()));
        headers.setContentLength(file.bytes().length);
        headers.setContentDisposition(ContentDisposition.attachment().filename(file.filename()).build());
        headers.set("X-Content-Type-Options", "nosniff");
        headers.setCacheControl("no-store");
        return ResponseEntity.ok().headers(headers).body(file.bytes());
    }

    private void requireReviewReady(Company company) {
        if (company.getLegalName() == null || company.getLegalForm() == null
                || company.getOfficialBusinessEmail() == null || company.getRegisteredAddress() == null) {
            throw new InvalidOperationException("Complete the company legal details before approving verification.");
        }
        validateLegalId(company.getLegalForm(), company.getCinLlpin());
        if (!documents.existsByCompany_Id(company.getId())) {
            throw new InvalidOperationException("Upload at least one verification document before approving the company.");
        }
    }

    private static void validateLegalId(com.hiretrack.entity.CompanyLegalForm legalForm, String identifier) {
        String value = identifier == null ? "" : identifier.trim();
        if (legalForm == com.hiretrack.entity.CompanyLegalForm.LIMITED_LIABILITY_PARTNERSHIP
                && !value.matches("(?i)[A-Z0-9]{7}")) {
            throw new InvalidOperationException("An LLP must provide a valid seven-character LLPIN.");
        }
        if ((legalForm == com.hiretrack.entity.CompanyLegalForm.PRIVATE_LIMITED
                || legalForm == com.hiretrack.entity.CompanyLegalForm.PUBLIC_LIMITED)
                && !value.matches("(?i)[A-Z0-9]{21}")) {
            throw new InvalidOperationException("A limited company must provide a valid 21-character CIN.");
        }
    }

    private static void validateIncorporationDate(LocalDate date) {
        if (date != null && date.isAfter(LocalDate.now())) {
            throw new InvalidOperationException("Incorporation date cannot be in the future.");
        }
    }

    private Company company(Long companyId) {
        return companies.findById(companyId).orElseThrow(() -> new ResourceNotFoundException("Company not found: " + companyId));
    }

    private Company recruiterCompany(Long recruiterUserId) {
        User recruiter = users.findById(recruiterUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Recruiter account not found."));
        if (recruiter.getRole() != UserRole.RECRUITER) {
            throw new AccessDeniedException("Only recruiters can manage company verification submissions.");
        }
        var profile = recruiters.findByUser_Id(recruiterUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Recruiter company profile was not found."));
        return profile.getCompany();
    }

    private static void requirePending(Company company) {
        if (company.getVerificationStatus() != VerificationStatus.PENDING) {
            throw new ConflictException("Company verification submissions can be changed only while status is PENDING.");
        }
    }

    private static void updatePendingLegalDetails(Company company, CompanyLegalDetailsRequest request) {
        if (company.getVerificationStatus() != VerificationStatus.PENDING) {
            throw new ConflictException("Legal details can be changed only while company verification is pending.");
        }
        validateLegalId(request.legalForm(), request.cinLlpin());
        validateIncorporationDate(request.incorporationDate());
        company.updateLegalDetails(request.legalName().trim(), request.legalForm(), normalize(request.cinLlpin()),
                normalize(request.gstin()), request.officialBusinessEmail().trim(), request.registeredAddress().trim(),
                request.incorporationDate());
    }

    private CompanyVerificationDocumentResponse response(CompanyVerificationDocument document) {
        return new CompanyVerificationDocumentResponse(document.getId(), document.getCompany().getId(),
                document.getDocumentType(), document.getOriginalFilename(), document.getContentType(),
                document.getFileSize(), document.getChecksum(), document.getUploadedBy().getId(), document.getUploadedAt());
    }

    private AdminCompanyResponse adminResponse(Company company) {
        return new AdminCompanyResponse(company.getId(), company.getCompanyName(), company.getLegalName(),
                company.getLegalForm(), company.getCinLlpin(), company.getGstin(), company.getOfficialBusinessEmail(),
                company.getRegisteredAddress(), company.getIncorporationDate(), company.getDescription(), company.getWebsite(),
                company.getIndustry(), company.getLocation(), company.getVerificationStatus(),
                company.getReviewer() == null ? null : company.getReviewer().getId(), company.getReviewedAt(),
                company.getReviewReason(), company.getCreatedAt());
    }

    private static String normalize(String value) {
        return value == null || value.isBlank() ? null : value.trim().toUpperCase(java.util.Locale.ROOT);
    }

    public record DownloadedCompanyDocument(byte[] bytes, String contentType, String filename) { }
}
