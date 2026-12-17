package com.hiretrack.repository;

import java.util.List;
import java.util.Optional;

import com.hiretrack.entity.StudentVerificationDocument;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StudentVerificationDocumentRepository extends JpaRepository<StudentVerificationDocument, Long> {
    List<StudentVerificationDocument> findAllByVerificationRequest_IdOrderByUploadedAtAsc(Long verificationRequestId);
    Optional<StudentVerificationDocument> findByIdAndVerificationRequest_Id(Long id, Long verificationRequestId);
}
