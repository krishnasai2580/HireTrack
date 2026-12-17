package com.hiretrack.repository;

import java.util.Optional;

import com.hiretrack.entity.StudentEmailOtpChallenge;
import java.time.LocalDateTime;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface StudentEmailOtpChallengeRepository extends JpaRepository<StudentEmailOtpChallenge, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<StudentEmailOtpChallenge> findFirstByStudentProfile_IdAndRegisteredEmailOrderByCreatedAtDescIdDesc(
            Long studentProfileId, String registeredEmail);

    Optional<StudentEmailOtpChallenge> findFirstByStudentProfile_IdAndRegisteredEmailAndVerifiedAtIsNotNullOrderByVerifiedAtDescIdDesc(
            Long studentProfileId, String registeredEmail);

    long countByStudentProfile_IdAndCreatedAtGreaterThanEqual(Long studentProfileId, LocalDateTime since);

    @Modifying
    @Query("update StudentEmailOtpChallenge challenge set challenge.consumedAt = :now "
            + "where challenge.studentProfile.id = :studentId and challenge.consumedAt is null "
            + "and challenge.expiresAt > :now")
    int consumeOlderActiveChallenges(@Param("studentId") Long studentId, @Param("now") LocalDateTime now);
}
