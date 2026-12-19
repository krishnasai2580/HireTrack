package com.hiretrack.repository;

import java.util.Optional;

import com.hiretrack.entity.User;
import com.hiretrack.entity.UserRole;
import com.hiretrack.entity.AccountStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserRepository extends JpaRepository<User, Long> {
    Optional<User> findByEmail(String email);
    Optional<User> findByEmailIgnoreCase(String email);
    boolean existsByEmail(String email);
    boolean existsByEmailIgnoreCase(String email);
    long countByRole(UserRole role);
    Page<User> findAllByRole(UserRole role, Pageable pageable);
    java.util.List<User> findAllByRoleAndAccountStatus(UserRole role, AccountStatus accountStatus);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select user from HireTrackUser user where user.id = :userId")
    Optional<User> lockById(@Param("userId") Long userId);
}
