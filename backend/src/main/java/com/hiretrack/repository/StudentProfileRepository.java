package com.hiretrack.repository;

import java.util.Optional;

import com.hiretrack.entity.StudentProfile;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface StudentProfileRepository extends JpaRepository<StudentProfile, Long> {
    Optional<StudentProfile> findByUser_Id(Long userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select profile from StudentProfile profile where profile.user.id = :userId")
    Optional<StudentProfile> lockByUserId(@Param("userId") Long userId);
}
