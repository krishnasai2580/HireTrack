package com.hiretrack.service;

import com.hiretrack.dto.response.StudentResumeResponse;
import com.hiretrack.entity.StudentProfile;
import com.hiretrack.entity.User;
import com.hiretrack.entity.UserRole;
import com.hiretrack.entity.VerificationStatus;
import com.hiretrack.exception.ResourceNotFoundException;
import com.hiretrack.repository.ApplicationRepository;
import com.hiretrack.repository.RecruiterProfileRepository;
import com.hiretrack.repository.StudentProfileRepository;
import com.hiretrack.repository.UserRepository;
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
public class StudentResumeService {
    private final StudentProfileRepository profiles;
    private final ApplicationRepository applications;
    private final RecruiterProfileRepository recruiters;
    private final UserRepository users;
    private final PrivateResumeStorage storage;

    public StudentResumeService(StudentProfileRepository profiles, ApplicationRepository applications,
            RecruiterProfileRepository recruiters, UserRepository users, PrivateResumeStorage storage) {
        this.profiles = profiles;
        this.applications = applications;
        this.recruiters = recruiters;
        this.users = users;
        this.storage = storage;
    }

    @Transactional(readOnly = true)
    public StudentResumeResponse metadataForStudent(Long userId) {
        return metadata(student(userId));
    }

    @Transactional
    public StudentResumeResponse replaceForStudent(Long userId, MultipartFile file) {
        StudentProfile profile = profiles.lockByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Student profile not found."));
        PrivateResumeStorage.StoredResume stored = storage.store(file);
        String previousKey = profile.getResumeStorageKey();
        String previousFilename = profile.getResumeOriginalFilename();
        String previousContentType = profile.getResumeContentType();
        Long previousSize = profile.getResumeFileSize();
        String previousChecksum = profile.getResumeChecksum();
        profile.replaceResume(stored.storageKey(), stored.filename(), stored.contentType(), stored.fileSize(), stored.checksum());
        try {
            profiles.saveAndFlush(profile);
        } catch (RuntimeException failure) {
            profile.replaceResume(previousKey, previousFilename, previousContentType, previousSize, previousChecksum);
            storage.delete(stored.storageKey());
            throw failure;
        }
        afterCommit(() -> { if (previousKey != null) storage.delete(previousKey); });
        afterRollback(() -> storage.delete(stored.storageKey()));
        return metadata(profile);
    }

    @Transactional(readOnly = true)
    public ResumeFile ownResume(Long userId) {
        return read(student(userId));
    }

    @Transactional(readOnly = true)
    public ResumeFile resumeForRecruiter(Long recruiterUserId, Long applicationId) {
        var recruiter = recruiters.findByUser_Id(recruiterUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Recruiter profile not found."));
        if (recruiter.getCompany().getVerificationStatus() != VerificationStatus.VERIFIED) {
            throw new AccessDeniedException("Only recruiters for verified companies can access applicant resumes.");
        }
        var application = applications.findById(applicationId)
                .orElseThrow(() -> new ResourceNotFoundException("Application not found."));
        if (!application.getJob().getCompany().getId().equals(recruiter.getCompany().getId())) {
            throw new AccessDeniedException("You may access resumes only for applicants to your company's jobs.");
        }
        return read(application.getStudent());
    }

    @Transactional(readOnly = true)
    public ResumeFile resumeForAdmin(Long adminUserId, Long studentProfileId) {
        User admin = users.findById(adminUserId).orElseThrow(() -> new ResourceNotFoundException("Admin account not found."));
        if (admin.getRole() != UserRole.ADMIN) throw new AccessDeniedException("Only administrators can access student resumes.");
        StudentProfile profile = profiles.findById(studentProfileId)
                .orElseThrow(() -> new ResourceNotFoundException("Student profile not found."));
        return read(profile);
    }

    public ResponseEntity<byte[]> asDownload(ResumeFile file) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_PDF);
        headers.setContentLength(file.bytes().length);
        headers.setContentDisposition(ContentDisposition.attachment().filename(file.filename()).build());
        headers.set("X-Content-Type-Options", "nosniff");
        headers.setCacheControl("no-store");
        return ResponseEntity.ok().headers(headers).body(file.bytes());
    }

    private ResumeFile read(StudentProfile profile) {
        if (profile.getResumeStorageKey() == null) throw new ResourceNotFoundException("A resume has not been uploaded.");
        return new ResumeFile(storage.read(profile.getResumeStorageKey()), profile.getResumeOriginalFilename());
    }

    private StudentProfile student(Long userId) {
        return profiles.findByUser_Id(userId).orElseThrow(() -> new ResourceNotFoundException("Student profile not found."));
    }

    private StudentResumeResponse metadata(StudentProfile profile) {
        if (profile.getResumeStorageKey() == null) return null;
        return new StudentResumeResponse(profile.getResumeOriginalFilename(), profile.getResumeContentType(), profile.getResumeFileSize());
    }

    private static void afterCommit(Runnable action) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) return;
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override public void afterCommit() { action.run(); }
        });
    }

    private static void afterRollback(Runnable action) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) { action.run(); return; }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override public void afterCompletion(int status) {
                if (status != STATUS_COMMITTED) action.run();
            }
        });
    }

    public record ResumeFile(byte[] bytes, String filename) { }
}
