package com.hiretrack.repository;

import java.util.List;
import java.util.Optional;

import com.hiretrack.entity.RecruiterProfile;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RecruiterProfileRepository extends JpaRepository<RecruiterProfile, Long> {
    Optional<RecruiterProfile> findByUser_Id(Long userId);
    List<RecruiterProfile> findAllByCompany_Id(Long companyId);
    @EntityGraph(attributePaths = {"user", "company"})
    Page<RecruiterProfile> findAll(Pageable pageable);
}
