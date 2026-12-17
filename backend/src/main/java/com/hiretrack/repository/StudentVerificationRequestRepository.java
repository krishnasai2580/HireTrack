package com.hiretrack.repository;

import java.util.List;
import java.util.Optional;

import com.hiretrack.entity.StudentVerificationRequest;
import com.hiretrack.entity.StudentVerificationStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StudentVerificationRequestRepository extends JpaRepository<StudentVerificationRequest, Long> {
    Page<StudentVerificationRequest> findAllByStatus(StudentVerificationStatus status, Pageable pageable);
    @EntityGraph(attributePaths = {"studentProfile", "studentProfile.user", "documents"})
    Page<StudentVerificationRequest> findAllByStatusOrderBySubmittedAtAsc(StudentVerificationStatus status, Pageable pageable);
    @EntityGraph(attributePaths = {"studentProfile", "studentProfile.user", "documents", "reviewer"})
    List<StudentVerificationRequest> findAllByStudentProfile_User_IdOrderBySubmittedAtDescIdDesc(Long userId);
    @EntityGraph(attributePaths = {"studentProfile", "studentProfile.user", "documents", "reviewer"})
    Optional<StudentVerificationRequest> findFirstByStudentProfile_User_IdOrderBySubmittedAtDescIdDesc(Long userId);
    @EntityGraph(attributePaths = {"studentProfile", "studentProfile.user", "documents", "reviewer"})
    Optional<StudentVerificationRequest> findById(Long id);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @EntityGraph(attributePaths = {"studentProfile", "studentProfile.user", "documents", "reviewer"})
    @Query("select request from StudentVerificationRequest request where request.id = :requestId")
    Optional<StudentVerificationRequest> lockById(@Param("requestId") Long requestId);
    @EntityGraph(attributePaths = {"studentProfile", "studentProfile.user", "documents", "reviewer"})
    Optional<StudentVerificationRequest> findFirstByStudentProfile_User_IdAndStatusOrderBySubmittedAtDescIdDesc(
            Long userId, StudentVerificationStatus status);
    boolean existsByStudentProfile_IdAndStatus(Long studentProfileId, StudentVerificationStatus status);
    long countByStatus(StudentVerificationStatus status);
}
