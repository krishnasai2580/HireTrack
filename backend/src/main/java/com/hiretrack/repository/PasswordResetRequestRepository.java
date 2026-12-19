package com.hiretrack.repository;

import com.hiretrack.entity.AdminPasswordResetRequest;
import com.hiretrack.entity.PasswordResetRequestStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PasswordResetRequestRepository extends JpaRepository<AdminPasswordResetRequest, Long> {
    boolean existsByUser_IdAndStatus(Long userId, PasswordResetRequestStatus status);
    Page<AdminPasswordResetRequest> findAllByStatus(PasswordResetRequestStatus status, Pageable pageable);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select request from AdminPasswordResetRequest request where request.id = :requestId")
    java.util.Optional<AdminPasswordResetRequest> lockById(@Param("requestId") Long requestId);

}
