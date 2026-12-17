package com.hiretrack.service;

import com.hiretrack.dto.request.StudentVerificationDecisionRequest;
import com.hiretrack.dto.request.StudentVerificationSubmissionRequest;
import com.hiretrack.dto.response.AdminPagedResponse;
import com.hiretrack.dto.response.StudentVerificationDocumentResponse;
import com.hiretrack.dto.response.StudentVerificationResponse;
import com.hiretrack.dto.response.StudentVerificationStateResponse;
import com.hiretrack.entity.ProfileCategory;
import com.hiretrack.entity.StudentProfile;
import com.hiretrack.entity.StudentVerificationDocument;
import com.hiretrack.entity.StudentVerificationRequest;
import com.hiretrack.entity.StudentVerificationStatus;
import com.hiretrack.entity.User;
import com.hiretrack.entity.UserRole;
import com.hiretrack.entity.VerificationDocumentType;
import com.hiretrack.exception.ConflictException;
import com.hiretrack.exception.InvalidOperationException;
import com.hiretrack.exception.ResourceNotFoundException;
import com.hiretrack.repository.StudentProfileRepository;
import com.hiretrack.repository.StudentVerificationDocumentRepository;
import com.hiretrack.repository.StudentVerificationRequestRepository;
import com.hiretrack.repository.UserRepository;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

@Service
public class StudentEducationalVerificationService {
    private final StudentProfileRepository profiles;
    private final StudentVerificationRequestRepository requests;
    private final StudentVerificationDocumentRepository documents;
    private final StudentEmailOtpService otpService;
    private final UserRepository users;
    private final PrivateCompanyDocumentStorage storage;

    public StudentEducationalVerificationService(StudentProfileRepository profiles,
            StudentVerificationRequestRepository requests, StudentVerificationDocumentRepository documents,
            StudentEmailOtpService otpService, UserRepository users,
            PrivateCompanyDocumentStorage storage) {
        this.profiles = profiles;
        this.requests = requests;
        this.documents = documents;
        this.otpService = otpService;
        this.users = users;
        this.storage = storage;
    }

    @Transactional(readOnly = true)
    public StudentVerificationStateResponse state(Long userId) {
        StudentProfile profile = student(userId);
        var verifiedAt = otpService.verifiedAtForCurrentRegisteredEmail(userId);
        boolean emailVerified = verifiedAt.isPresent() && (profile.getProfileCategoryChangedAt() == null
                || verifiedAt.get().isAfter(profile.getProfileCategoryChangedAt()));
        StudentVerificationRequest latestRequest = requests.findFirstByStudentProfile_User_IdOrderBySubmittedAtDescIdDesc(userId)
                .orElse(null);
        boolean verifiedForCurrentCategory = latestRequest != null
                && latestRequest.getStatus() == StudentVerificationStatus.VERIFIED
                && latestRequest.getProfileCategory() == profile.getProfileCategory()
                && profile.getUser().getEmail().equalsIgnoreCase(latestRequest.getVerifiedPersonalEmail())
                && latestRequest.hasValidCategoryDocuments()
                && (profile.getProfileCategoryChangedAt() == null
                    || latestRequest.getEmailVerifiedAt().isAfter(profile.getProfileCategoryChangedAt()));
        StudentVerificationResponse latest = latestRequest == null ? null : response(latestRequest, false);
        return new StudentVerificationStateResponse(profile.getProfileCategory(), emailVerified,
                verifiedForCurrentCategory, latest);
    }

    @Transactional
    public StudentVerificationStateResponse updateCategory(Long userId, ProfileCategory category) {
        if (category == null) throw new InvalidOperationException("Select a student profile category.");
        StudentProfile profile = profiles.lockByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Student profile not found."));
        profile.changeProfileCategory(category);
        profiles.save(profile);
        return state(userId);
    }

    @Transactional(readOnly = true)
    public List<StudentVerificationResponse> history(Long userId) {
        student(userId);
        return requests.findAllByStudentProfile_User_IdOrderBySubmittedAtDescIdDesc(userId).stream()
                .map(request -> response(request, false)).toList();
    }

    @Transactional
    public StudentVerificationResponse submit(Long userId, StudentVerificationSubmissionRequest submission,
            List<VerificationDocumentType> types, List<MultipartFile> uploads) {
        StudentProfile profile = profiles.lockByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Student profile not found."));
        if (submission.profileCategory() != profile.getProfileCategory()) {
            throw new InvalidOperationException("Choose and save the current profile category before submitting verification.");
        }
        if (requests.existsByStudentProfile_IdAndStatus(profile.getId(), StudentVerificationStatus.PENDING)) {
            throw new ConflictException("A verification request is already pending review.");
        }
        LocalDateTime emailVerifiedAt = otpService.verifiedAtForCurrentRegisteredEmail(userId)
                .orElseThrow(() -> new InvalidOperationException("Verify the registered account email before submitting."));
        if (profile.getProfileCategoryChangedAt() != null
                && !emailVerifiedAt.isAfter(profile.getProfileCategoryChangedAt())) {
            throw new InvalidOperationException("Verify your registered email again after changing your profile category.");
        }
        validateDocumentSelection(submission.profileCategory(), types, uploads);

        List<String> keys = new ArrayList<>();
        try {
            List<StudentVerificationDocument> submittedDocuments = new ArrayList<>();
            for (int i = 0; i < types.size(); i++) {
                PrivateCompanyDocumentStorage.StoredDocument stored = storage.store(uploads.get(i));
                keys.add(stored.storageKey());
                submittedDocuments.add(new StudentVerificationDocument(types.get(i), stored.storageKey(),
                        stored.originalFilename(), stored.contentType(), stored.fileSize(), stored.checksum()));
            }
            profile.updateProfile(submission.registrationNumber().trim(), submission.department().trim(),
                    submission.graduationYear(), profile.getCgpa(), profile.getResumeUrl(), profile.getBio());
            StudentVerificationRequest request = new StudentVerificationRequest(profile, submission.profileCategory(),
                    submission.institutionName().trim(), profile.getUser().getEmail(),
                    submission.registrationNumber().trim(), submission.department().trim(),
                    submission.graduationYear(), emailVerifiedAt, submittedDocuments);
            StudentVerificationResponse result = response(requests.save(request), false);
            cleanupOnRollback(keys);
            return result;
        } catch (RuntimeException exception) {
            keys.forEach(storage::delete);
            throw exception;
        }
    }

    @Transactional(readOnly = true)
    public AdminPagedResponse<StudentVerificationResponse> pending(Pageable pageable) {
        Page<StudentVerificationRequest> page = requests.findAllByStatusOrderBySubmittedAtAsc(
                StudentVerificationStatus.PENDING, pageable);
        return page(page, true);
    }

    @Transactional(readOnly = true)
    public StudentVerificationResponse adminDetail(Long requestId) {
        return response(request(requestId), true);
    }

    @Transactional
    public StudentVerificationResponse review(Long requestId, Long adminUserId,
            StudentVerificationDecisionRequest decision) {
        StudentVerificationRequest request = requests.lockById(requestId)
                .orElseThrow(() -> new ResourceNotFoundException("Verification request not found."));
        User reviewer = users.findById(adminUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Admin account not found."));
        if (reviewer.getRole() != UserRole.ADMIN) throw new AccessDeniedException("Only administrators can review student verification.");
        if (decision.status() != StudentVerificationStatus.VERIFIED
                && decision.status() != StudentVerificationStatus.REJECTED
                && decision.status() != StudentVerificationStatus.NEEDS_RESUBMISSION) {
            throw new InvalidOperationException("Choose VERIFIED, REJECTED, or NEEDS_RESUBMISSION.");
        }
        if (decision.status() == StudentVerificationStatus.VERIFIED) {
            StudentProfile studentProfile = request.getStudentProfile();
            boolean emailStillCurrent = studentProfile.getUser().getEmail() != null
                    && studentProfile.getUser().getEmail().equalsIgnoreCase(request.getVerifiedPersonalEmail());
            boolean categoryStillCurrent = studentProfile.getProfileCategory() == request.getProfileCategory();
            boolean categoryWasVerifiedAfterChange = studentProfile.getProfileCategoryChangedAt() == null
                    || request.getEmailVerifiedAt().isAfter(studentProfile.getProfileCategoryChangedAt());
            if (!emailStillCurrent || !categoryStillCurrent || !categoryWasVerifiedAfterChange
                    || !request.hasValidCategoryDocuments()) {
                throw new InvalidOperationException("This request no longer matches the student's current category, email, or required documents.");
            }
        }
        try {
            request.recordReview(reviewer, decision.status(), LocalDateTime.now(), decision.reason());
        } catch (IllegalArgumentException | IllegalStateException exception) {
            throw new InvalidOperationException(exception.getMessage());
        }
        return response(requests.save(request), true);
    }

    @Transactional(readOnly = true)
    public StudentDocument downloadForStudent(Long userId, Long documentId) {
        StudentProfile profile = student(userId);
        StudentVerificationDocument document = documents.findById(documentId)
                .orElseThrow(() -> new ResourceNotFoundException("Verification document not found."));
        StudentVerificationRequest request = document.getVerificationRequest();
        if (!request.getStudentProfile().getId().equals(profile.getId())) {
            throw new AccessDeniedException("You may access documents only from your own verification history.");
        }
        return new StudentDocument(storage.read(document.getStorageKey()), document.getContentType(), document.getOriginalFilename());
    }

    @Transactional(readOnly = true)
    public StudentDocument downloadForAdmin(Long requestId, Long documentId) {
        return readDocument(documentsRequest(requestId, documentId), documentId);
    }

    public ResponseEntity<byte[]> asDownload(StudentDocument document) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.parseMediaType(document.contentType()));
        headers.setContentLength(document.bytes().length);
        headers.setContentDisposition(ContentDisposition.attachment().filename(document.filename()).build());
        headers.set("X-Content-Type-Options", "nosniff");
        headers.setCacheControl("no-store");
        return ResponseEntity.ok().headers(headers).body(document.bytes());
    }

    private StudentDocument readDocument(StudentVerificationRequest request, Long documentId) {
        var document = documents.findByIdAndVerificationRequest_Id(documentId, request.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Verification document not found."));
        return new StudentDocument(storage.read(document.getStorageKey()), document.getContentType(), document.getOriginalFilename());
    }

    private StudentVerificationRequest documentsRequest(Long requestId, Long documentId) {
        StudentVerificationRequest request = request(requestId);
        if (documents.findByIdAndVerificationRequest_Id(documentId, requestId).isEmpty()) {
            throw new ResourceNotFoundException("Verification document not found.");
        }
        return request;
    }

    private StudentVerificationRequest request(Long requestId) {
        return requests.findById(requestId).orElseThrow(() -> new ResourceNotFoundException("Verification request not found."));
    }

    private StudentProfile student(Long userId) {
        return profiles.findByUser_Id(userId).orElseThrow(() -> new ResourceNotFoundException("Student profile not found."));
    }

    private StudentVerificationResponse response(StudentVerificationRequest request, boolean includeStudentIdentity) {
        StudentProfile profile = request.getStudentProfile();
        User student = profile.getUser();
        List<StudentVerificationDocumentResponse> safeDocuments = request.getDocuments().stream()
                .map(document -> new StudentVerificationDocumentResponse(document.getId(), document.getDocumentType(),
                        document.getOriginalFilename(), document.getContentType(), document.getFileSize(), document.getUploadedAt()))
                .toList();
        return new StudentVerificationResponse(request.getId(), profile.getId(),
                includeStudentIdentity ? student.getFullName() : null,
                includeStudentIdentity ? student.getEmail() : null,
                request.getProfileCategory(), request.getInstitutionName(), request.getVerifiedPersonalEmail(),
                request.getSubmittedRegistrationNumber(), request.getSubmittedDepartment(),
                request.getSubmittedGraduationYear(), request.getStatus(), request.getEmailVerifiedAt(),
                request.getSubmittedAt(), !includeStudentIdentity || request.getReviewer() == null
                        ? null : request.getReviewer().getId(),
                request.getReviewedAt(), request.getReviewReason(), safeDocuments);
    }

    private AdminPagedResponse<StudentVerificationResponse> page(Page<StudentVerificationRequest> page, boolean includeStudentIdentity) {
        return new AdminPagedResponse<>(page.getContent().stream().map(item -> response(item, includeStudentIdentity)).toList(),
                page.getNumber(), page.getSize(), page.getTotalElements(), page.getTotalPages(), page.isFirst(), page.isLast());
    }

    private static void validateDocumentSelection(ProfileCategory category, List<VerificationDocumentType> types,
            List<MultipartFile> uploads) {
        if (category == null || types == null || uploads == null || types.isEmpty() || types.size() != uploads.size()) {
            throw new InvalidOperationException("Submit matching document types and files for the selected category.");
        }
        Set<VerificationDocumentType> unique = new HashSet<>(types);
        if (unique.size() != types.size() || types.stream().anyMatch(java.util.Objects::isNull)) {
            throw new InvalidOperationException("Each document type may be submitted only once.");
        }
        if (category == ProfileCategory.CURRENT_STUDENT
                && (types.size() != 1 || !unique.contains(VerificationDocumentType.COLLEGE_ID))) {
            throw new InvalidOperationException("Current students must submit a college ID only.");
        }
        if (category == ProfileCategory.GRADUATE_JOB_SEEKER
                && (unique.contains(VerificationDocumentType.COLLEGE_ID)
                    || unique.stream().noneMatch(StudentEducationalVerificationService::isGraduateDocument))) {
            throw new InvalidOperationException("Graduates must submit at least one degree certificate, provisional certificate, or final marksheet.");
        }
    }

    private static boolean isGraduateDocument(VerificationDocumentType type) {
        return type == VerificationDocumentType.DEGREE_CERTIFICATE
                || type == VerificationDocumentType.PROVISIONAL_CERTIFICATE
                || type == VerificationDocumentType.FINAL_MARKSHEET;
    }

    private void cleanupOnRollback(List<String> keys) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            List<String> savedKeys = List.copyOf(keys);
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override public void afterCompletion(int status) {
                    if (status != STATUS_COMMITTED) savedKeys.forEach(storage::delete);
                }
            });
        }
    }

    public record StudentDocument(byte[] bytes, String contentType, String filename) { }
}
