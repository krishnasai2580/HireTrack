package com.hiretrack.repository;

import com.hiretrack.entity.PasswordResetToken;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PasswordResetTokenRepository extends JpaRepository<PasswordResetToken, Long> {
    Optional<PasswordResetToken> findByTokenHash(String tokenHash);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select resetToken from PasswordResetToken resetToken where resetToken.tokenHash = :tokenHash")
    Optional<PasswordResetToken> lockByTokenHash(@Param("tokenHash") String tokenHash);

    List<PasswordResetToken> findAllByUser_IdAndConsumedAtIsNull(Long userId);

    long countByUser_IdAndCreatedAtGreaterThanEqual(Long userId, LocalDateTime since);

    @Modifying
    @Query("update PasswordResetToken reset set reset.consumedAt = :now "
            + "where reset.user.id = :userId and reset.consumedAt is null")
    int consumeAllForUser(@Param("userId") Long userId, @Param("now") LocalDateTime now);
}
